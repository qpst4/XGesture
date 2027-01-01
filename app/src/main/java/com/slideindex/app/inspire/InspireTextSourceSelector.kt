package com.slideindex.app.inspire

import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.settings.PickResultTextSourcePreference

/**
 * 计算取词面板打开时的初始文字来源（纯函数，不依赖 Android 运行时）。
 *
 * 用户选择 [PickResultTextSourcePreference.OCR_FIRST] 且 `deferOcr=true` 时，
 * OCR 文本尚未返回，不得提前把来源切到空的 OCR（否则会触发“未识别到文字”并关面板）。
 *
 * 点选（非拖框选区）只要无障碍拿到了文字就先展示无障碍文本：它可能是整块聚合后的正文，
 * 而延后 OCR 的截图范围只是按压点周围的小矩形，先显示 OCR 会让面板看起来“只有按的那一块”。
 * 拖框选区（`regionalRectPick`）本来就以 OCR 为主，保持原行为。
 */
internal fun resolveInspireActiveTextSource(
    sourcePreference: PickResultTextSourcePreference,
    a11yText: String?,
    ocrText: String?,
    deferOcr: Boolean,
    previewBoundsPick: Boolean,
    regionalRectPick: Boolean,
    ocrOnly: Boolean,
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
        deferOcr && !regionalRectPick && hasA11yText -> PickResultTextSource.A11Y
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
