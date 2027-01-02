package com.slideindex.app.inspire

import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.settings.PickResultTextSourcePreference
import org.junit.Assert.assertEquals
import org.junit.Test

class InspireTextSourceSelectionTest {
    @Test
    fun ocrFirst_withDeferOcrAndA11yText_usesA11yInsteadOfEmptyOcr() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.OCR_FIRST,
            a11yText = "屏幕上的无障碍文字",
            ocrText = null,
            deferOcr = true,
            previewBoundsPick = true,
            regionalRectPick = false,
            ocrOnly = false,
        )
        assertEquals(PickResultTextSource.A11Y, result)
    }

    @Test
    fun auto_withDeferOcr_a11yTextAndNoPreviewBounds_withReleasePickFlag_usesA11y() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.AUTO,
            a11yText = "整段推文正文",
            ocrText = null,
            deferOcr = true,
            previewBoundsPick = false,
            regionalRectPick = false,
            ocrOnly = false,
            preferDeferredPointA11y = true,
        )
        assertEquals(PickResultTextSource.A11Y, result)
    }

    @Test
    fun auto_withDeferOcr_a11yTextAndNoPreviewBounds_withoutFlag_keepsOcr() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.AUTO,
            a11yText = "整段推文正文",
            ocrText = null,
            deferOcr = true,
            previewBoundsPick = false,
            regionalRectPick = false,
            ocrOnly = false,
        )
        assertEquals(PickResultTextSource.OCR, result)
    }

    @Test
    fun auto_withDeferOcr_regionalRectStillUsesOcr() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.AUTO,
            a11yText = "选区内已有文字",
            ocrText = null,
            deferOcr = true,
            previewBoundsPick = false,
            regionalRectPick = true,
            ocrOnly = false,
        )
        assertEquals(PickResultTextSource.OCR, result)
    }

    @Test
    fun ocrFirst_withOcrTextReady_prefersOcrOverA11y() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.OCR_FIRST,
            a11yText = "很长的无障碍文字内容测试",
            ocrText = "短",
            deferOcr = false,
            previewBoundsPick = false,
            regionalRectPick = false,
            ocrOnly = false,
        )
        assertEquals(PickResultTextSource.OCR, result)
    }

    @Test
    fun ocrFirst_whenOcrEmpty_fallsBackToA11y() {
        val result = resolveInspireActiveTextSource(
            sourcePreference = PickResultTextSourcePreference.OCR_FIRST,
            a11yText = "有内容",
            ocrText = "   ",
            deferOcr = false,
            previewBoundsPick = false,
            regionalRectPick = false,
            ocrOnly = false,
        )
        assertEquals(PickResultTextSource.A11Y, result)
    }
}
