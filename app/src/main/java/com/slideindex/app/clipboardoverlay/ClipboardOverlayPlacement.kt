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
 * - x ∈ [-1, -0.5]：右边缘紧贴屏幕右侧的比例（`[-0.5, -1]` 线性映射 `distance / 屏宽`），
 *   镜像侧换宽度时**近边不动**，卡片只会往左长；
 * - y ∈ [0, 1]：顶边相对屏幕高度的比例（`top / 屏高`），窗口变高只影响底边。
 *
 * 右锚定**不用 `-fraction`** 而是映射到 `[-0.5, -1]`：贴右边缘时距离会被夹成 0，
 * 那样编码出来是 `-0.0f`，而 `-0.0f < 0f == false` —— 解码会当成左锚定，于是"下次又出现在左边"。
 * 映射之后右锚定永远 ≤ -0.5，与"0 = 左锚定"彻底分开。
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

    /** 右锚定的编码下界：`x <= RIGHT_ANCHOR_MAX` 一律按"贴右边缘"解释。 */
    private const val RIGHT_ANCHOR_MAX = -0.5f

    /** 水平落地：左锚定取 `frac × 屏宽`；右锚定取 `屏宽 − 窗口宽 − |frac| × 屏宽`，再夹回屏内。 */
    fun decodeX(stored: Float, screenPx: Int, windowPx: Int, marginPx: Int): Int {
        var safe = if (stored.isNaN()) 0f else stored.coerceIn(-1f, 1f)
        // 旧格式（-1..0 且不在右锚定区间）当左边距处理，避免历史值把人甩到奇怪位置。
        if (safe < 0f && safe > RIGHT_ANCHOR_MAX) safe = 0f
        val raw = if (safe <= RIGHT_ANCHOR_MAX) {
            val distanceFraction = ((-safe - 0.5f) * 2f).coerceIn(0f, 1f)
            (screenPx - windowPx - distanceFraction * screenPx).roundToInt()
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

    /**
     * 水平入栈：靠近右侧时映射到 `[-0.5, -1]`（永远是负、且不会出现 -0.0），否则返回左边缘比例。
     */
    fun encodeX(leftPx: Int, screenPx: Int, windowPx: Int, rightAnchored: Boolean): Float {
        if (screenPx <= 0) return 0f
        return if (rightAnchored) {
            val rightDistance = (screenPx - (leftPx + windowPx)).coerceAtLeast(0)
            val fraction = (rightDistance.toFloat() / screenPx).coerceIn(0f, 1f)
            -(0.5f + fraction * 0.5f)
        } else {
            (leftPx.toFloat() / screenPx).coerceIn(0f, 1f)
        }
    }

    /** 存的 x 是不是右锚定（`<= -0.5`）。 */
    fun isRightAnchored(storedX: Float): Boolean = !storedX.isNaN() && storedX <= RIGHT_ANCHOR_MAX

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
