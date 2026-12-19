package com.slideindex.app.settings

/**
 * 内置操作图标的配色模式。
 *
 * 存的是 ARGB（`Long`），另外用两个**哨兵值**表示特殊模式：
 * - [FOLLOW_THEME]：跟随主题强调色（渲染层回落 `MaterialTheme.colorScheme.primary`）；
 * - [MULTI_COLOR]：每个动作各自一种颜色（改造前的观感）。
 *
 * 真实颜色都带 alpha（0xFF......），不可能等于这两个哨兵，所以不会冲突。
 */
object DragDropFlowActionTint {
    const val FOLLOW_THEME = 0L

    /** -1：彩色（每个动作一种颜色）。 */
    const val MULTI_COLOR = -1L
}
