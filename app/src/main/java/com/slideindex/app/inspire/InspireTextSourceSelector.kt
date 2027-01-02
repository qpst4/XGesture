package com.slideindex.app.inspire

import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.settings.PickResultTextSourcePreference

/**
 * 计算取词面板打开时的初始文字来源（纯函数，不依赖 Android 运行时）。
 *
 * 用户选择 [PickResultTextSourcePreference.OCR_FIRST] 且 `deferOcr=true` 时，
 * OCR 文本尚未返回，不得提前把来源切到空的 OCR（否则会触发“未识别到文字”并关面板）。
 *
 * [preferDeferredPointA11y] 只由开启后的松手取词整块文本路径传入：点选且无障碍拿到了文字时
 * 先展示无障碍文本。旧入口默认 false，保持原来的 previewBoundsPick 判定不变。
 */
internal fun resolveInspireActiveTextSource(
    sourcePreference: PickResultTextSourcePreference,
    a11yText: String?,
    ocrText: String?,
    deferOcr: Boolean,
    previewBoundsPick: Boolean,
    regionalRectPick: Boolean,
    ocrOnly: Boolean,
    preferDeferredPointA11y: Boolean = false,
): PickResultTextSource {
    val hasA11yText = !a11yText.isNullOrBlank()
    val hasOcrText = !ocrText.isNullOrBlank()
    return when {
        sourcePreference == PickResultTextSourcePreference.ACCESSIBILITY_FIRST &&
            hasA11yText -> PickResultTextSource.A11Y
        sourcePreference == PickResultTextSourcePreference.OCR_FIRST &&
            hasOcrText -> PickResultTextSource.OCR
        sourcePreference == PickResultTextSourcePreference.OCR_FIRST &&
            deferOcr && hasA11yText -> PickResultTextSource.A11Y
        deferOcr && (previewBoundsPick || preferDeferredPointA11y) && hasA11yText -> PickResultTextSource.A11Y
        deferOcr && regionalRectPick -> PickResultTextSource.OCR
        deferOcr -> PickResultTextSource.OCR
        ocrOnly && hasOcrText -> PickResultTextSource.OCR
        !hasOcrText -> PickResultTextSource.A11Y
        !hasA11yText -> PickResultTextSource.OCR
        else -> {
            val a11yLongest = a11yText.lines().maxOfOrNull { it.trim().length } ?: 0
            val ocrLongest = ocrText.lines().maxOfOrNull { it.trim().length } ?: 0
            if (ocrLongest > a11yLongest) PickResultTextSource.OCR else PickResultTextSource.A11Y
        }
    }
}
