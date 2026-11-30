package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageDecodeGuardTest {

    @Test
    fun sampleSize_keepsSmallImageAtOriginalSize() {
        assertEquals(1, ImageDecodeGuard.sampleSize(512, 512, 512))
        assertEquals(1, ImageDecodeGuard.sampleSize(320, 800, 1024))
    }

    @Test
    fun sampleSize_halvesUntilWithinBudget() {
        assertEquals(2, ImageDecodeGuard.sampleSize(1024, 1024, 512))
        assertEquals(16, ImageDecodeGuard.sampleSize(7168, 7168, 512))
        assertEquals(2, ImageDecodeGuard.sampleSize(7168, 7168, 4096))
    }

    @Test
    fun sampleSize_handlesNonSquareAndInvalidDimensions() {
        assertEquals(16, ImageDecodeGuard.sampleSize(8000, 1000, 512))
        assertEquals(1, ImageDecodeGuard.sampleSize(0, 1000, 512))
        assertEquals(1, ImageDecodeGuard.sampleSize(1000, 1000, 0))
    }

    @Test
    fun sampleSizeForPixels_keepsLongScreenshotWidth() {
        // A 7000-row capture already fits the 16MP editor budget at full resolution.
        assertEquals(1, ImageDecodeGuard.sampleSizeForPixels(1080, 7000, 16_000_000L))
        // A 50000-row capture only needs one halving, so the width stays 540px.
        assertEquals(2, ImageDecodeGuard.sampleSizeForPixels(1080, 50_000, 16_000_000L))
        assertEquals(16, ImageDecodeGuard.sampleSizeForPixels(40_000, 40_000, 16_000_000L))
    }

    @Test
    fun sampleSizeForPixels_handlesInvalidInput() {
        assertEquals(1, ImageDecodeGuard.sampleSizeForPixels(0, 1000, 16_000_000L))
        assertEquals(1, ImageDecodeGuard.sampleSizeForPixels(1000, 1000, 0L))
    }
}
