package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.unit.Dp

/**
 * 取词面板的**键盘让位量**。
 *
 * 非编辑态窗口已改为 FLAG_NOT_FOCUSABLE（见 FloatBallPickResultPanel.updateWindowFocusable），
 * 面板显示时不会再抢焦点把底层 App 的输入法收掉，因此 [imeBottom] 在各模式下都是真实键盘高度：
 * 点词 / 多选 / 图片模式也据此上浮，键盘收起时它回到 0，面板自动回落。
 *
 * [isEditMode] 保留在签名里：调用方仍按模式调用，当前两种模式采用同一让位口径。
 */
internal fun pickResultPanelImeBottom(
    imeBottom: Dp,
    @Suppress("UNUSED_PARAMETER") isEditMode: Boolean,
): Dp = imeBottom
