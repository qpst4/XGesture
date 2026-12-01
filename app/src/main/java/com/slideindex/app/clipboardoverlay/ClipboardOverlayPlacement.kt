package com.slideindex.app.clipboardoverlay

import kotlin.math.roundToInt

/**
 * 「已复制」浮窗的位置换算（纯逻辑，无 Android 依赖，便于单测）。
 *
 * **锚点语义（这次修 bug 的关键）**：存的是**顶边 + 靠近的那条竖边**，不是"可移动范围内的比例"。
 * 旧实现把位置归一化到 `屏高 − 窗口高` 上，而窗口高会随内容（文本行数/图片高度/insets）变，
 * 于是同一个比例在第二次显示时换算成不同的 y，表现为"重新触发后比拖到的位置更高"。
 *
 * 现在：
 * - x ∈ [0, 1]：左边缘紧贴屏幕左侧的比例（`left / 屏宽`）；
 * - x ∈ [-1, 0)：右边缘紧贴屏幕右侧的比例（`(屏宽 − right) / 屏宽`，取负号），
 *   镜像侧换宽度时**近边不动**，卡片只会往左长；
 * - y ∈ [0, 1]：顶边相对屏幕高度的比例（`top / 屏高`），窗口变高只影响底边。
 *
 * 越界只在落地时夹回屏内，**不做任何按窗口尺寸的反算**。
 */
object ClipboardOverlayPlacement {

    /** 可见卡片离屏幕边缘至少留这么多（dp）；窗口内缩会由调用点另行补偿。 */
    const val EDGE_MARGIN_DP = 2f

    /**
     * 判"内容要不要左右镜像"的迟滞（dp）：窗口中心越过屏幕中线 ± 这个值才换边，
     * 否则拖到中线附近会来回翻面。
     */
    const val MIRROR_HYSTERESIS_DP = 24f

    /** 水平可移动范围（px）。 */
    fun movableRangeXPx(screenPx: Int, windowPx: Int, marginPx: Int): Int =
        (screenPx - windowPx - 2 * marginPx).coerceAtLeast(0)

    /** 竖直可移动范围（px）。 */
    fun movableRangeYPx(screenPx: Int, windowPx: Int, marginPx: Int): Int =
        (screenPx - windowPx - 2 * marginPx).coerceAtLeast(0)

    /** 水平落地：左锚定取 `frac × 屏宽`；右锚定取 `屏宽 − 窗口宽 − |frac| × 屏宽`，再夹回屏内。 */
    fun decodeX(stored: Float, screenPx: Int, windowPx: Int, marginPx: Int): Int {
        val safe = if (stored.isNaN()) 0f else stored.coerceIn(-1f, 1f)
        val raw = if (safe < 0f) {
            (screenPx - windowPx - (-safe) * screenPx).roundToInt()
        } else {
            (safe * screenPx).roundToInt()
        }
        return raw.coerceIn(marginPx, marginPx + movableRangeXPx(screenPx, windowPx, marginPx))
    }

    /** 竖直落地：`frac × 屏高` 就是顶边，窗口高度只参与最后的夹取。 */
    fun decodeY(stored: Float, screenPx: Int, windowPx: Int, marginPx: Int): Int {
        val safe = if (stored.isNaN()) 1f else stored.coerceIn(0f, 1f)
        val raw = (safe * screenPx).roundToInt()
        return raw.coerceIn(marginPx, marginPx + movableRangeYPx(screenPx, windowPx, marginPx))
    }

    /** 水平入栈：靠近右侧时返回负值（距右边缘的比例），否则返回左边缘比例。 */
    fun encodeX(leftPx: Int, screenPx: Int, windowPx: Int, rightAnchored: Boolean): Float {
        if (screenPx <= 0) return 0f
        return if (rightAnchored) {
            val rightDistance = (screenPx - (leftPx + windowPx)).coerceAtLeast(0)
            -(rightDistance.toFloat() / screenPx).coerceIn(0f, 1f)
        } else {
            (leftPx.toFloat() / screenPx).coerceIn(0f, 1f)
        }
    }

    /** 竖直入栈：顶边占屏幕高度的比例。 */
    fun encodeY(topPx: Int, screenPx: Int): Float {
        if (screenPx <= 0) return 0f
        return (topPx.toFloat() / screenPx).coerceIn(0f, 1f)
    }

    /** 把窗口坐标夹回可移动范围（转屏、改字号后窗口尺寸变了也要过一遍）。 */
    fun clampX(offsetPx: Int, screenPx: Int, windowPx: Int, marginPx: Int): Int =
        offsetPx.coerceIn(marginPx, marginPx + movableRangeXPx(screenPx, windowPx, marginPx))

    fun clampY(offsetPx: Int, screenPx: Int, windowPx: Int, marginPx: Int): Int =
        offsetPx.coerceIn(marginPx, marginPx + movableRangeYPx(screenPx, windowPx, marginPx))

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
