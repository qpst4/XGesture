package com.slideindex.app.clipboardoverlay

import kotlin.math.roundToInt

/**
 * 「已复制」浮窗的位置换算（纯逻辑，无 Android 依赖，便于单测）。
 *
 * 存的是"可移动范围内的归一化比例"：0 = 贴左边/上边，1 = 贴右边/下边。
 * 窗口是每次复制都重新建的，屏幕尺寸、横竖屏、字号一变像素值就全变，
 * 所以只存比例，落地时按实测宽高换算并夹回屏内。
 */
object ClipboardOverlayPlacement {

    /** 离屏幕边缘至少留这么多（dp），避免卡片贴边被圆角/导航栏切到。 */
    const val EDGE_MARGIN_DP = 8f

    /**
     * 判"内容要不要左右镜像"的迟滞（dp）：窗口中心越过屏幕中线 ± 这个值才换边，
     * 否则拖到中线附近会来回翻面。
     */
    const val MIRROR_HYSTERESIS_DP = 24f

    /** 可移动范围（px）：屏宽/屏高减去窗口自身尺寸与左右边距。 */
    fun movableRangePx(screenPx: Int, windowPx: Int, marginPx: Int): Int =
        (screenPx - windowPx - 2 * marginPx).coerceAtLeast(0)

    /** 比例 → 屏幕坐标；越界比例夹回 0..1，NaN 按 0 处理。 */
    fun denormalize(fraction: Float, screenPx: Int, windowPx: Int, marginPx: Int): Int {
        val span = movableRangePx(screenPx, windowPx, marginPx)
        val safe = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
        return marginPx + (span * safe).roundToInt()
    }

    /** 屏幕坐标 → 比例（用于松手后落盘）。 */
    fun normalize(offsetPx: Int, screenPx: Int, windowPx: Int, marginPx: Int): Float {
        val span = movableRangePx(screenPx, windowPx, marginPx)
        if (span <= 0) return 0f
        return ((offsetPx - marginPx).toFloat() / span).coerceIn(0f, 1f)
    }

    /** 把窗口坐标夹回可移动范围（转屏、改字号后窗口尺寸变了也要过一遍）。 */
    fun clamp(offsetPx: Int, screenPx: Int, windowPx: Int, marginPx: Int): Int {
        val span = movableRangePx(screenPx, windowPx, marginPx)
        return offsetPx.coerceIn(marginPx, marginPx + span)
    }

    /**
     * 内容是否镜像（从右往左排）：窗口中心落在屏幕中线右侧 → true。
     *
     * [current] 传当前方向，靠 ±[hysteresisPx] 迟滞避免拖动过程中抖动翻转。
     */
    fun shouldMirror(
        windowLeftPx: Int,
        windowWidthPx: Int,
        screenWidthPx: Int,
        hysteresisPx: Int,
        current: Boolean,
    ): Boolean {
        val center = windowLeftPx + windowWidthPx / 2f
        val screenCenter = screenWidthPx / 2f
        return when {
            center > screenCenter + hysteresisPx -> true
            center < screenCenter - hysteresisPx -> false
            else -> current
        }
    }
}
