/*
 * 移植自 GestureEVO（https://github.com/LumiaGG/GestureEVO，GPL-3.0-only）
 *   源文件：drop/BackgroundTouchBlocker.kt
 * 已按本项目的包结构、设置体系与流转栏集成层改写（部分逻辑为本项目新增）；
 * 版权与许可声明见 THIRD_PARTY_NOTICES.md，文件级映射见 docs/ATTRIBUTIONS.md。
 */

package com.slideindex.app.dragpress

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * 触摸屏蔽窗：在 Shizuku 打断底层应用后挂载，吞掉后续单指和多指触摸，防止拖拽过程中误点到底层应用的按钮或列表。
 *
 * 拖拽期间主指走 Shizuku 的 evdev 流，事件不在任何窗里；这个全屏窗收到的 `ACTION_DOWN`
 * 只可能是**另一根手指**（与 `PickTouchGuard` 同一套机制）。因此它同时是「第二指轻点」
 * 的唯一可靠来源：命中 [ExtraTapClassifier] 就回调一次，其余事件照旧全部吞掉。
 */
internal class BackgroundTouchBlocker(
    private val context: Context,
) {
    private companion object {
        private const val TAG = "BackgroundTouchBlocker"

        /** 轻点判定上限：超过 300ms 或位移超过 16dp 都按「按住/滑动」处理，不触发转换。 */
        private const val EXTRA_TAP_MAX_MS = 300L
        private const val EXTRA_TAP_MAX_DP = 16f
    }

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val attachment = com.slideindex.app.overlay.WindowAttachment("background-touch-blocker")
    private val tapClassifier = ExtraTapClassifier(
        maxDurationMs = EXTRA_TAP_MAX_MS,
        maxDistancePx = EXTRA_TAP_MAX_DP * context.resources.displayMetrics.density,
    )
    private var current: View? = null
    private var closed = false
    private var onExtraTap: (() -> Unit)? = null

    fun start(stillCurrent: () -> Boolean, onExtraTap: (() -> Unit)? = null) {
        this.onExtraTap = onExtraTap
        if (closed || !stillCurrent() || current != null) return
        val view = View(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            setOnTouchListener { _, event ->
                handleTouch(event)
                // 全部吞掉：拖拽期间不该有任何触摸漏到下面的 App。
                true
            }
        }
        val params = WindowManager.LayoutParams().apply {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            format = PixelFormat.TRANSLUCENT
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            gravity = Gravity.TOP or Gravity.START
            title = "SlideIndex drag touch shield"
        }
        val accepted = windowManager?.let { manager ->
            attachment.attach(
                com.slideindex.app.overlay.WindowAttachment.fromWindowManager(manager),
                view,
                params,
            )
        } ?: false

        if (accepted) {
            current = view
        } else {
            Log.w(TAG, "Shield attach rejected")
        }
    }

    /**
     * 挡层上的触摸只做两件事：判定「另一根手指轻点」、其余全部吞掉。
     *
     * 主指不在这里，所以第一个 `ACTION_DOWN` 不可能是主指；`pointerCount` 打出来是为了
     * 真机核对 OEM 的派发行为（曾出现"窗口建了但第二指落到下层"的机型差异）。
     */
    private fun handleTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (onExtraTap != null) {
                    Log.d(TAG, "extra finger down pointerCount=${event.pointerCount}")
                }
                tapClassifier.onDown(event.rawX, event.rawY, event.eventTime)
            }
            MotionEvent.ACTION_POINTER_DOWN -> tapClassifier.onPointerDown()
            MotionEvent.ACTION_POINTER_UP -> tapClassifier.onPointerUp()
            MotionEvent.ACTION_UP -> {
                if (tapClassifier.onUp(event.rawX, event.rawY, event.eventTime, event.pointerCount)) {
                    Log.i(TAG, "extra tap → toggle content conversion")
                    onExtraTap?.invoke()
                }
            }
            MotionEvent.ACTION_CANCEL -> tapClassifier.cancel()
        }
    }

    fun stop() {
        tapClassifier.cancel()
        onExtraTap = null
        val view = current ?: return
        current = null
        attachment.detach()
    }

    fun close() {
        closed = true
        stop()
    }
}
