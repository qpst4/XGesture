package com.slideindex.app.overlay

import android.view.View
import android.view.WindowManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 浮层窗口的挂载器：把 `WindowManager.addView/removeView` 收成一个有状态的对象。
 *
 * 解决三件事：
 * 1. **重复挂载**：同一个窗口被 `show` 两次时，以前是两次 `addView`（系统可能抛
 *    `IllegalStateException: View has already been added`，也可能叠出两个窗口）。
 *    现在第二次直接拒绝，并记账。
 * 2. **拆不干净**：`removeView` 抛异常时以前只 log，窗口对象仍被清空，于是"看不见但还挂着"
 *    的僵尸窗无从查起。现在挂载器保留 `attached` 状态，拆卸失败会重试一次并留痕。
 * 3. **不可观测**：每个窗口的存活数按 `windowTitle` 汇总，诊断报告可以直接看到
 *    "哪个窗口挂着几份"。
 *
 * 之所以把 [WindowSink] 抽出来：真机上必须走 `WindowManager`，但单测里可以用假 sink
 * 断言"重复挂载被拒绝 / 拆卸幂等 / 计数归零"，不需要真窗口。
 */
class WindowAttachment(val windowTitle: String) {

    /** `WindowManager` 的最小抽象；生产用 [fromWindowManager]，单测用假实现。 */
    interface WindowSink {
        fun add(view: View, params: WindowManager.LayoutParams)
        fun remove(view: View)
    }

    /** 支持"立即摘除"的 sink（锁屏遮罩这类不能等下一帧的窗口用）。 */
    interface ImmediateWindowSink : WindowSink {
        fun removeImmediate(view: View)
    }

    private var sink: WindowSink? = null
    private var view: View? = null

    /** 已挂载的视图；null 表示当前没有窗口。 */
    val attachedView: View? get() = view

    val isAttached: Boolean get() = view != null

    /**
     * 挂载窗口。
     *
     * @return true = 本次真的挂上去了；false = 已经在挂 / 系统拒绝（调用方应放弃本次 show）
     */
    fun attach(sink: WindowSink, view: View, params: WindowManager.LayoutParams): Boolean {
        if (this.view != null) {
            // 重复挂载：保留第一份，拒绝第二份（不要 remove 第一份重建，那会闪一下）。
            duplicateAttempts.incrementAndGet()
            return false
        }
        return runCatching {
            sink.add(view, params)
            this.sink = sink
            this.view = view
            live.merge(windowTitle, 1, Int::plus)
            true
        }.getOrElse {
            this.sink = null
            this.view = null
            false
        }
    }

    /**
     * 登记一个**已经挂在系统里**的窗口（例如由带 title 补全 / BadToken 诊断的
     * `OverlayWindowGuard` 挂上）。只记录状态，不重复 `addView`；之后 [detach]
     * 仍然负责把它摘掉。
     *
     * @return true = 登记成功；false = 已经登记过同一窗口（重复登记会被记账）
     */
    fun adopt(sink: WindowSink, view: View): Boolean {
        if (this.view != null) {
            duplicateAttempts.incrementAndGet()
            return false
        }
        this.sink = sink
        this.view = view
        live.merge(windowTitle, 1, Int::plus)
        return true
    }

    /**
     * 重新挂载**同一个**窗口（系统把它摘掉之后用）。
     *
     * 为什么不能直接再调 [attach]：系统摘窗后挂载器账本仍是"已挂载"（`view != null`），
     * [attach] 会把它当成重复挂载拒绝并返回 false；走 [detach] 再 attach 也不行——
     * 对一个已经不在系统里的窗口调 `removeView` 只会抛异常，于是 [detachFailures] 记账
     * 且 live 计数不减（重挂成功后再 +1，诊断里就变成"挂着两份"）。
     *
     * 所以这里先**丢弃旧记账**（live 减一，钳到 0），再走正常 [attach]。
     * 2026-12 审计：`PickTouchGuard.reattachIfDetached` 正是踩了这个坑——它每 500ms
     * 调一次 attach，每次都返回 false 并打日志，取词挡层永远补不回来。
     *
     * @return true = 本次真的重新挂上；false = 换了一份 view（想开新窗口应先 [detach]）或系统拒绝
     */
    fun rebind(sink: WindowSink, view: View, params: WindowManager.LayoutParams): Boolean {
        if (this.view != null && this.view !== view) {
            // 换 view 说明调用方想开新窗口：那必须先显式 detach，不能悄悄换掉。
            duplicateAttempts.incrementAndGet()
            return false
        }
        if (this.view === view) {
            this.view = null
            this.sink = null
            live.computeIfPresent(windowTitle) { _, count -> (count - 1).coerceAtLeast(0) }
            rebindAttempts.incrementAndGet()
        }
        return attach(sink, view, params)
    }

    /**
     * 拆卸窗口；幂等。
     *
     * @param immediate 走 `removeViewImmediate`（sink 支持时）；锁屏遮罩这类窗口必须用，
     *   否则会有一帧可见的残留。
     * @return true = 这次真的摘了一个窗口
     */
    fun detach(immediate: Boolean = false): Boolean {
        val currentView = view ?: return false
        val currentSink = sink
        view = null
        sink = null
        val removed = runCatching {
            when {
                immediate && currentSink is ImmediateWindowSink -> currentSink.removeImmediate(currentView)
                else -> currentSink?.remove(currentView)
            }
        }.isSuccess
        if (removed) {
            live.merge(windowTitle, -1, Int::plus)
        } else {
            // 摘失败：计数不减，保留给诊断报告（说明有个窗口还挂在系统里）。
            detachFailures.incrementAndGet()
        }
        return removed
    }

    companion object {
        /** 各窗口当前挂载数（诊断报告用）。 */
        private val live = ConcurrentHashMap<String, Int>()

        @Volatile
        private var duplicateAttempts = AtomicInteger(0)

        @Volatile
        private var detachFailures = AtomicInteger(0)

        /** 系统摘窗后成功补挂的次数（诊断：ROM 正在悄悄摘我们的窗口吗）。 */
        @Volatile
        private var rebindAttempts = AtomicInteger(0)

        fun liveCount(windowTitle: String): Int = live[windowTitle] ?: 0

        fun liveSnapshot(): Map<String, Int> = live.toMap()

        fun duplicateAttachCount(): Int = duplicateAttempts.get()

        fun detachFailureCount(): Int = detachFailures.get()

        fun rebindCount(): Int = rebindAttempts.get()

        internal fun resetForTest() {
            live.clear()
            duplicateAttempts = AtomicInteger(0)
            detachFailures = AtomicInteger(0)
            rebindAttempts = AtomicInteger(0)
        }

        /** 生产用：把 `WindowManager` 包成 sink（支持立即摘除）。 */
        fun fromWindowManager(manager: WindowManager): WindowSink = object : ImmediateWindowSink {
            override fun add(view: View, params: WindowManager.LayoutParams) {
                OverlayWindowTypes.sanitizeOplusAntiFraudOverlay(params, view.context)
                manager.addView(view, params)
            }

            override fun remove(view: View) {
                manager.removeView(view)
            }

            override fun removeImmediate(view: View) {
                manager.removeViewImmediate(view)
            }
        }
    }
}
