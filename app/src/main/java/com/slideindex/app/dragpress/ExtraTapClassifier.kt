package com.slideindex.app.dragpress

/**
 * 拖拽挡层上的「另一根手指轻点」判定。
 *
 * 挡层收到的是**独立的新手势**：主指在 Shizuku 那边被掐断、事件从来不在这个窗里，
 * 所以第二指落下时是 `ACTION_DOWN` + `pointerCount=1`；只要没有超时/超位移、也没有第三指加入，
 * 松手就是一次轻点。这类边界（300ms、16dp、多指、一次性）真机拖一次看不出差别，只有单测能守住。
 */
internal class ExtraTapClassifier(
    private val maxDurationMs: Long,
    private val maxDistancePx: Float,
) {
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var tracking = false
    private var multiPointer = false

    /** 新的手指按下：开始一次新的判定。 */
    fun onDown(x: Float, y: Float, timeMs: Long) {
        downX = x
        downY = y
        downTimeMs = timeMs
        tracking = true
        multiPointer = false
    }

    /** 又有一根手指加入：这次接触不再算轻点，避免双指误触。 */
    fun onPointerDown() {
        if (tracking) multiPointer = true
    }

    /** 先抬起的是其中一根（而不是最后一根）：同样不再算轻点。 */
    fun onPointerUp() {
        if (tracking) multiPointer = true
    }

    /**
     * 最后一根手指抬起。
     *
     * @return true = 构成一次轻点，调用方应触发一次动作；一次按下最多返回一次 true。
     */
    fun onUp(x: Float, y: Float, timeMs: Long, pointerCount: Int): Boolean {
        if (!tracking) return false
        tracking = false
        if (multiPointer || pointerCount != 1) return false
        if (timeMs - downTimeMs !in 0..maxDurationMs) return false
        val dx = x - downX
        val dy = y - downY
        return dx * dx + dy * dy <= maxDistancePx * maxDistancePx
    }

    /** 手势被系统取消 / 挡层撤除：丢弃这次判定。 */
    fun cancel() {
        tracking = false
        multiPointer = false
    }
}
