package com.slideindex.app.overlay

import com.slideindex.app.settings.AppSettings

/**
 * 把取词提示的三态样式一次性套到 [FloatBallCursorPreviewView] 上。
 *
 * 为什么不各写一份：指针（[FloatingPointerDisplay]）、悬浮球（[FloatBallOverlay]）、
 * 区域取词/截图（[RegionalPickOverlay]）各自 new 了一个同类 View。2026-12 之前只有指针
 * 那条接了设置，另外两条永远吃类默认值——徽标里的字母和底色同为 `#FFC107`，看上去就是
 * 一个纯黄圆点。三态参数要「三处一致」，赋值就必须只有这一处。
 */
internal fun FloatBallCursorPreviewView.applyHintChrome(settings: AppSettings) {
    if (!settings.floatingPointerHintStyleCustom) {
        applyOriginHintChrome()
        return
    }
    // 文本识别态
    textModePointerColor = settings.floatingPointerTextPointerColorArgb
    textModeIconColor = settings.floatingPointerTextIconColorArgb
    textModeIconBackgroundColor = settings.floatingPointerTextIconBgColorArgb
    textModeIconText = settings.floatingPointerTextIconText
    textModeIconBackgroundEnabled = settings.floatingPointerTextIconBackgroundEnabled
    textModeBorderColor = settings.floatingPointerTextBorderColorArgb
    textModeFillColor = settings.floatingPointerTextFillColorArgb
    textModeBorderStyleId = settings.floatingPointerTextBorderStyleId
    textModeBorderFlow = settings.floatingPointerTextBorderFlowEnabled
    textModeBorderFlowSpeed = settings.floatingPointerTextBorderFlowSpeed
    textModeBorderCornerDp = settings.floatingPointerTextBorderCornerDp
    // 控件高亮
    hoverBorderColor = settings.floatingPointerHoverBorderColorArgb
    hoverFillColor = settings.floatingPointerHoverFillColorArgb
    hoverBorderStyleId = settings.floatingPointerHoverBorderStyleId
    hoverBorderFlow = settings.floatingPointerHoverBorderFlowEnabled
    hoverBorderFlowSpeed = settings.floatingPointerHoverBorderFlowSpeed
    hoverBorderCornerDp = settings.floatingPointerHoverBorderCornerDp
    // 截图态框选
    captureBorderColor = settings.floatingPointerCaptureBorderColorArgb
    captureFillColor = settings.floatingPointerCaptureFillColorArgb
    captureBorderStyleId = settings.floatingPointerCaptureBorderStyleId
    captureBorderFlow = settings.floatingPointerCaptureBorderFlowEnabled
    captureBorderFlowSpeed = settings.floatingPointerCaptureBorderFlowSpeed
    captureBorderCornerDp = settings.floatingPointerCaptureBorderCornerDp
}
