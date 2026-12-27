package com.slideindex.app.overlay.pickresult

import com.slideindex.app.overlay.PickResultTextSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「文本区优先扫码」与异步来源到达时的取词来源决策。 */
class PickResultTextSourcePolicyTest {

    @Test
    fun initialSource_onlyPrefersNonBlankBarcodeWhenEnabled() {
        assertEquals(
            PickResultTextSource.BARCODE,
            PickResultTextSourcePolicy.initialSource(true, "barcode", PickResultTextSource.A11Y),
        )
        assertEquals(
            PickResultTextSource.A11Y,
            PickResultTextSourcePolicy.initialSource(false, "barcode", PickResultTextSource.A11Y),
        )
        assertEquals(
            PickResultTextSource.OCR,
            PickResultTextSourcePolicy.initialSource(true, "  \n", PickResultTextSource.OCR),
        )
        assertEquals(
            PickResultTextSource.OCR,
            PickResultTextSourcePolicy.initialSource(true, null, PickResultTextSource.OCR),
        )
    }

    @Test
    fun asyncBarcode_autoAdoptsWhenSourceWasNotChosenByUser() {
        assertTrue(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = true,
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
            ),
        )
        assertTrue(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = true,
                currentSource = PickResultTextSource.OCR,
                sourceChosenByUser = false,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = true,
                currentSource = PickResultTextSource.BARCODE,
                sourceChosenByUser = false,
            ),
        )
    }

    @Test
    fun asyncBarcode_doesNotOverrideManualSourceOrDisabledSetting() {
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = true,
                currentSource = PickResultTextSource.OCR,
                sourceChosenByUser = true,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = true,
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = true,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = false,
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
            ),
        )
    }

    @Test
    fun preferBarcode_requiresEnabledSettingAndNonBlankText() {
        assertTrue(PickResultTextSourcePolicy.preferBarcode(true, "barcode"))
        assertFalse(PickResultTextSourcePolicy.preferBarcode(false, "barcode"))
        assertFalse(PickResultTextSourcePolicy.preferBarcode(true, ""))
        assertFalse(PickResultTextSourcePolicy.preferBarcode(true, " \n "))
        assertFalse(PickResultTextSourcePolicy.preferBarcode(true, null))
    }

    @Test
    fun delayedOcr_doesNotReplaceAvailableBarcodeFirstResult() {
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
                barcodeFirstEnabled = true,
                barcodeText = "barcode",
                switchToOcrOnComplete = true,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.BARCODE,
                sourceChosenByUser = false,
                barcodeFirstEnabled = true,
                barcodeText = "barcode",
                switchToOcrOnComplete = false,
            ),
        )
    }

    @Test
    fun delayedOcr_refreshesTextWhenOcrAlreadySelected() {
        assertTrue(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.OCR,
                sourceChosenByUser = true,
                barcodeFirstEnabled = true,
                barcodeText = "barcode",
                switchToOcrOnComplete = false,
            ),
        )
    }

    @Test
    fun delayedOcr_respectsManualAlternativeSource() {
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = true,
                barcodeFirstEnabled = false,
                barcodeText = null,
                switchToOcrOnComplete = true,
            ),
        )
    }

    @Test
    fun delayedOcr_autoAdoptsOnlyWhenSwitchWasRequested() {
        assertTrue(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
                barcodeFirstEnabled = true,
                barcodeText = " ",
                switchToOcrOnComplete = true,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = "ocr",
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
                barcodeFirstEnabled = false,
                barcodeText = null,
                switchToOcrOnComplete = false,
            ),
        )
        assertFalse(
            PickResultTextSourcePolicy.shouldAdoptOcrResult(
                ocrText = " ",
                currentSource = PickResultTextSource.A11Y,
                sourceChosenByUser = false,
                barcodeFirstEnabled = false,
                barcodeText = null,
                switchToOcrOnComplete = true,
            ),
        )
    }
}
