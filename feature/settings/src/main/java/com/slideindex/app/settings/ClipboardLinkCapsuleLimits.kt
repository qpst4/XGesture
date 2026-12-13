package com.slideindex.app.settings

/**
 * 「剪贴板链接悬浮胶囊」的取值域与默认值。
 *
 * 从 LinkGo-X 的 `ClipboardCapsuleOverlay` 移植：那边自动消失时长是 2–30 秒、多链接阵列上限 1–10 条、
 * 停靠位置只记「贴哪条竖边 + 归一化纵向比例」。这些数字在设置页、读写层与浮层三处都要用，
 * 集中在这里，避免三份 `coerceIn` 各写各的。
 */
object ClipboardLinkCapsuleLimits {
    const val AUTO_DISMISS_MIN_SECONDS = 2
    const val AUTO_DISMISS_MAX_SECONDS = 30
    const val AUTO_DISMISS_DEFAULT_SECONDS = 5

    const val MAX_ITEMS_MIN = 1
    const val MAX_ITEMS_MAX = 10
    const val MAX_ITEMS_DEFAULT = 3

    const val EDGE_LEFT = "left"
    const val EDGE_RIGHT = "right"
    const val EDGE_DEFAULT = EDGE_RIGHT

    /** 没拖动过时的纵向位置：胶囊中心落在屏幕高度 2/3 处（与 LinkGo-X 默认一致）。 */
    const val Y_RATIO_DEFAULT = 2f / 3f

    fun coerceAutoDismissSeconds(seconds: Int): Int =
        seconds.coerceIn(AUTO_DISMISS_MIN_SECONDS, AUTO_DISMISS_MAX_SECONDS)

    fun coerceMaxItems(count: Int): Int = count.coerceIn(MAX_ITEMS_MIN, MAX_ITEMS_MAX)

    /** 只认 left/right；脏值（老备份、手改配置）一律回落到默认右边。 */
    fun normalizeEdge(raw: String?): String =
        if (raw == EDGE_LEFT) EDGE_LEFT else EDGE_RIGHT

    fun coerceYRatio(ratio: Float): Float =
        if (ratio.isNaN()) Y_RATIO_DEFAULT else ratio.coerceIn(0f, 1f)

    /** 胶囊高度（dp）：图标、字号、内边距都按“基准 40dp”等比派生，默认值与改造前一致。 */
    const val SIZE_MIN_DP = 32f
    const val SIZE_MAX_DP = 56f
    const val SIZE_DEFAULT_DP = 40f

    /** 多链接阵列的纵向间距（dp），默认 6dp 与改造前一致。 */
    const val SPACING_MIN_DP = 0f
    const val SPACING_MAX_DP = 24f
    const val SPACING_DEFAULT_DP = 6f

    /** 胶囊文字样式：默认「图标 + 在 X 中打开」；其余三档见名称。 */
    const val DISPLAY_SENTENCE = "sentence"
    const val DISPLAY_ICON_AND_NAME = "icon_and_name"
    const val DISPLAY_NAME = "name"
    const val DISPLAY_ICON = "icon"

    fun coerceSizeDp(value: Float): Float =
        if (value.isNaN()) SIZE_DEFAULT_DP else value.coerceIn(SIZE_MIN_DP, SIZE_MAX_DP)

    fun coerceSpacingDp(value: Float): Float =
        if (value.isNaN()) SPACING_DEFAULT_DP else value.coerceIn(SPACING_MIN_DP, SPACING_MAX_DP)

    fun normalizeDisplayStyle(raw: String?): String = when (raw) {
        DISPLAY_ICON, DISPLAY_NAME, DISPLAY_ICON_AND_NAME, DISPLAY_SENTENCE -> raw
        else -> DISPLAY_SENTENCE
    }
}
