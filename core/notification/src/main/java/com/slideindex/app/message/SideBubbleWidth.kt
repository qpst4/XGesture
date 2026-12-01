package com.slideindex.app.message

/**
 * 侧边气泡的**最大宽度**规范（唯一口径）。
 *
 * 气泡宽度是"按内容自适应、到这个值封顶"，不是固定宽度：
 * `widthIn(max = ...)` + 内容自然宽，短消息窄、长消息顶到上限。
 *
 * 写入（Mutator）、读取（SnapshotReader）、渲染（SideBubbleOverlayWindow）三处必须共用这里，
 * 否则会出现"设置成功但显示被另一处夹掉"（历史上 Mutator 夹 120..320、渲染夹 100..280）。
 */
object SideBubbleWidth {
    /** 滑块与存储的允许范围（dp）。 */
    const val MIN_DP = 120f
    const val MAX_DP = 280f

    /** 滑块步进（dp）：粗一点，避免拖动时每帧都触发浮窗重测量。 */
    const val STEP_DP = 10f

    /** 气泡左右各留的屏幕边距（dp），与 `MessageOverlayLayout.SIDE_BUBBLE_EDGE_MARGIN_DP` 同值。 */
    const val EDGE_MARGIN_DP = 12f

    /** 渲染时给投影/圆角留的余量（dp）。 */
    private const val RENDER_SAFETY_DP = 8f

    fun coerce(widthDp: Float): Float =
        if (widthDp.isNaN()) MAX_DP else widthDp.coerceIn(MIN_DP, MAX_DP)

    /**
     * 渲染用的实际上限：先按规范夹取，再按屏幕宽夹一次，避免横屏/分屏下气泡顶出屏幕。
     */
    fun renderMaxDp(widthDp: Float, screenWidthDp: Int): Float {
        val bySpec = coerce(widthDp)
        if (screenWidthDp <= 0) return bySpec
        val byScreen = screenWidthDp - 2 * EDGE_MARGIN_DP - RENDER_SAFETY_DP
        // 屏幕过窄时不要低到 MIN 以下，否则气泡会被压成一条；此时宁可贴边。
        return minOf(bySpec, byScreen.coerceAtLeast(MIN_DP / 2f))
    }
}
