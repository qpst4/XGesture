package com.slideindex.app.overlay.dragdrop

import android.content.ClipData
import android.graphics.Bitmap
import android.os.SystemClock

/**
 * 一次系统拖拽的"源"会话。
 *
 * 背景：侧边面板 / 剪贴板浮窗 / 文件浏览器 / 屏幕绘制 / 全局复制起拖时都会把自己藏起来，
 * 过去各自在 `ACTION_DRAG_ENDED` 里**无条件**恢复。于是"拖到恢复"和"拖到目标应用"
 * 对源来说没有任何区别，恢复按钮对它们等于空操作。
 *
 * 这里把"拖拽结束后源怎么办"的决策权收给流转栏：
 * 1. 源在 `startDragAndDrop` **之前** [DragFlowSession.begin] 一次，带上
 *    [DragFlowSource.restore]（原样放回）与 [DragFlowSource.discard]（关掉）；
 * 2. 流转栏在 `ACTION_DRAG_STARTED` 时 [DragFlowSession.claim]；被认领后，
 *    源自己的 drag-end 不再自动恢复；
 * 3. 流转栏按落点调用 `restore()` / `discard()`：
 *    恢复药丸 → restore，取消药丸 / 命中目标 / 被别的应用接收 → discard，
 *    拖拽被取消（没有接收方）→ restore；
 * 4. 任一方的拖拽结束都调 [DragFlowSession.end]，避免残留会话被下一次拖拽误认领。
 *
 * ⚠️ 目前所有宿主都在同一进程，所以进程级单例就够；将来若再把浮层拆进程，
 * 这里必须换成 binder / 广播，不能继续用静态字段。
 */
class DragFlowSource(
    private val onRestore: () -> Unit,
    private val onDiscard: () -> Unit,
) {
    /** 已被流转栏接管：源自己的 drag-end 必须让位。 */
    @Volatile
    var claimed: Boolean = false
        private set

    fun claim() {
        claimed = true
    }

    fun restore() = onRestore()

    fun discard() = onDiscard()
}

object DragFlowSession {

    /**
     * 会话只在一次拖拽期间有效。超过这个时长还没被认领，说明流转栏没开/没收到，
     * 当作陈旧会话丢掉，避免下一次外部拖拽误领上一个源的恢复动作。
     */
    private const val MAX_AGE_MS = 60_000L

    private var current: DragFlowSource? = null
    private var currentClip: ClipData? = null
    private var shadowUpdater: ((ClipData, Bitmap?) -> Unit)? = null

    /**
     * 指针位置观察者（屏幕坐标）。
     *
     * 系统原生拖拽只会把 `ACTION_DRAG_LOCATION` 派给**手指所在的那个窗口**，
     * 所以流转栏窗口之外的移动我们收不到（例如设置页「试一试」）。
     * 源应用（同进程、全屏窗口）可以在自己的 DragListener 里把位置报过来，
     * 补上窗口外的这一段，自适应/动态追踪才完整。
     */
    private var pointerObserver: ((Float, Float) -> Unit)? = null
    private var begunAtMs = 0L

    fun begin(source: DragFlowSource, clipData: ClipData? = null) {
        current = source
        currentClip = clipData
        begunAtMs = SystemClock.elapsedRealtime()
    }

    fun setClipData(clipData: ClipData?) {
        currentClip = clipData
        begunAtMs = SystemClock.elapsedRealtime()
    }

    fun setShadowUpdater(updater: ((ClipData, Bitmap?) -> Unit)?) {
        shadowUpdater = updater
    }

    /** 注册/取消指针位置观察者（拖拽结束要置 null，避免泄漏控制器）。 */
    fun setPointerObserver(observer: ((Float, Float) -> Unit)?) {
        pointerObserver = observer
    }

    /** 源应用把当前指针的屏幕坐标报过来。 */
    fun reportPointer(x: Float, y: Float) {
        pointerObserver?.invoke(x, y)
    }

    fun updateDragShadow(newClip: ClipData, bitmap: Bitmap?) {
        currentClip = newClip
        shadowUpdater?.invoke(newClip, bitmap)
    }

    fun peekClipData(): ClipData? {
        if (SystemClock.elapsedRealtime() - begunAtMs > MAX_AGE_MS) {
            currentClip = null
            return null
        }
        return currentClip
    }

    /** 流转栏认领；返回 null = 这次拖拽不是本应用注册过的源。 */
    fun claim(): DragFlowSource? {
        val source = current ?: return null
        if (SystemClock.elapsedRealtime() - begunAtMs > MAX_AGE_MS) {
            current = null
            currentClip = null
            shadowUpdater = null
            return null
        }
        source.claim()
        return source
    }

    fun end(source: DragFlowSource?) {
        if (source != null && current === source) {
            current = null
            currentClip = null
            shadowUpdater = null
        } else if (source == null) {
            currentClip = null
            shadowUpdater = null
        }
    }
}
