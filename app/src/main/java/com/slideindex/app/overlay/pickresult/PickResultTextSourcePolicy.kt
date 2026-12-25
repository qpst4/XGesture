package com.slideindex.app.overlay.pickresult

import com.slideindex.app.overlay.PickResultTextSource

/**
 * 取词结果文本来源的纯策略：初始选中谁、异步结果回来后是否切换来源。
 *
 * 用户手动选过来源后，异步 OCR / 扫码只能补充内容，不能再改来源。
 */
internal object PickResultTextSourcePolicy {
    /** 是否满足「文本区优先扫码」：开关打开，且扫码结果确实有可显示的文本。 */
    fun preferBarcode(settingEnabled: Boolean, barcodeText: String?): Boolean =
        settingEnabled && !barcodeText.isNullOrBlank()

    fun initialSource(
        settingEnabled: Boolean,
        barcodeText: String?,
        fallback: PickResultTextSource,
    ): PickResultTextSource =
        if (preferBarcode(settingEnabled, barcodeText)) {
            PickResultTextSource.BARCODE
        } else {
            fallback
        }

    fun shouldAdoptBarcodeResult(
        prefersBarcode: Boolean,
        currentSource: PickResultTextSource,
        sourceChosenByUser: Boolean,
    ): Boolean = prefersBarcode &&
        !sourceChosenByUser &&
        currentSource != PickResultTextSource.BARCODE

    fun shouldAdoptOcrResult(
        ocrText: String,
        currentSource: PickResultTextSource,
        sourceChosenByUser: Boolean,
        barcodeFirstEnabled: Boolean,
        barcodeText: String?,
        switchToOcrOnComplete: Boolean,
    ): Boolean {
        if (ocrText.isBlank()) return false
        // 当前已经在看 OCR：延迟结果只刷新文字，不改来源。
        if (currentSource == PickResultTextSource.OCR) return true
        // 用户手动切到别的来源：不抢回来。
        if (sourceChosenByUser) return false
        // 已启用扫码优先且扫码有可显示文本：延迟 OCR 只补内容，不改来源。
        if (preferBarcode(barcodeFirstEnabled, barcodeText)) return false
        return switchToOcrOnComplete
    }
}
