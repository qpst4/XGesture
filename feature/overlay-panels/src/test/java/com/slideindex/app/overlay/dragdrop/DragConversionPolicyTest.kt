package com.slideindex.app.overlay.dragdrop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragConversionPolicyTest {

    @Test
    fun imageConvertsToText() {
        assertEquals(DragConversionPolicy.CONVERT_TO_TEXT, DragConversionPolicy.targetFor(hasImage = true, hasText = false))
    }

    @Test
    fun textConvertsToImage() {
        assertEquals(DragConversionPolicy.CONVERT_TO_IMAGE, DragConversionPolicy.targetFor(hasImage = false, hasText = true))
    }

    @Test
    fun imageWinsWhenClipCarriesBoth() {
        assertEquals(DragConversionPolicy.CONVERT_TO_TEXT, DragConversionPolicy.targetFor(hasImage = true, hasText = true))
    }

    @Test
    fun fileDragIsNotConvertible() {
        assertNull(DragConversionPolicy.targetFor(hasImage = false, hasText = false))
    }

    @Test
    fun conversionTargetsAreRecognised() {
        assertTrue(DragConversionPolicy.isConversionTarget("convert_to_text"))
        assertTrue(DragConversionPolicy.isConversionTarget("convert_to_image"))
        assertFalse(DragConversionPolicy.isConversionTarget("copy_text"))
        assertFalse(DragConversionPolicy.isConversionTarget(null))
    }
}
