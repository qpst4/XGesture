package com.slideindex.app.overlay

import com.slideindex.app.settings.AppSettings

/**
 * 「自定义取词提示样式」关闭时套用的**旧版原样**。
 *
 * 这些值就是合并 PR #129 之前写死在 [FloatBallCursorPreviewView] 里的常量：
 * 文本态/截图态黄 `#FFC107`、控件高亮红 `#E53935`、截图填充 20% 黄 `#33FFC107`、
 * 徽标黄底 + 白字、实线、直角、不流动。
 *
 * 注意：这里必须是“旧版默认”，不能换成当前设置项的默认值——关掉开关的语义是
 * “回到原样”，用户之前调过的值要能被这一层彻底忽略。
 */
internal fun FloatBallCursorPreviewView.applyOriginHintChrome() {
    textModePointerColor = 0xFFFFC107.toInt()
    textModeIconColor = 0xFFFFFFFF.toInt()
    textModeIconBackgroundColor = 0xFFFFC107.toInt()
    textModeIconText = "A"
    textModeIconBackgroundEnabled = true
    textModeBorderColor = 0xFFFFC107.toInt()
    textModeFillColor = 0x00000000
    textModeBorderStyleId = 0
    textModeBorderFlow = false
    textModeBorderFlowSpeed = 3
    textModeBorderCornerDp = 0

    hoverBorderColor = 0xFFE53935.toInt()
    hoverFillColor = 0x00000000
    hoverBorderStyleId = 0
    hoverBorderFlow = false
    hoverBorderFlowSpeed = 3
    hoverBorderCornerDp = 0

    captureBorderColor = 0xFFFFC107.toInt()
    captureFillColor = 0x33FFC107
    captureBorderStyleId = 0
    captureBorderFlow = false
    captureBorderFlowSpeed = 3
    captureBorderCornerDp = 0
}
