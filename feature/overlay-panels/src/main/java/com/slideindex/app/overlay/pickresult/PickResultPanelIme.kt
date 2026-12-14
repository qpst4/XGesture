package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 取词面板的**键盘让位量**：只有编辑态才认 IME 高度。
 *
 * 只有 [PickResultTextMode.EDIT] 的键盘是面板自己的（用户点正文开始改字，输入法由本窗拉起）。
 * 其余模式下如果底层 App 的键盘正开着，面板一露头就会因为窗口变可聚焦把它收掉；而 IME 高度是
 * 面板**打开那一刻**采的（[com.slideindex.app.overlay.rememberOverlayImeBottomHeight] 只在首帧
 * 与"本窗 insets / 布局变化"时刷新），键盘被自己收掉之后这个值并不保证回到 0。
 *
 * 拿它落位的结果就是：先开输入法再指针取词时，面板被永久顶在上方，不再回到居中 / 贴底。
 * （居中落位是外层 `padding(bottom = ime)` 把卡片抬高 ime/2；贴底落位是内层同样的 padding
 * 把卡片撑高一条键盘高的空带。）
 *
 * 因此落位只信"面板自己的键盘"：非编辑态一律返回 0，编辑态才实际避让。
 */
internal fun pickResultPanelImeBottom(
    imeBottom: Dp,
    @Suppress("UNUSED_PARAMETER") isEditMode: Boolean,
): Dp = imeBottom
