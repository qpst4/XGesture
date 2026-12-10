package com.slideindex.app.longshot.fv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FV's row signature: the window is x in [150, width - width/4), summed as R+G+B.
 * The numbers below are the arithmetic of that definition, not tuned expectations.
 */
class FvRowSignatureTest {

    private fun whiteRow(width: Int): IntArray = IntArray(width) { 0xFFFFFFFF.toInt() }

    @Test
    fun sumsTheWindowFrom150ToThreeQuarters() {
        val width = 400
        val pixels = whiteRow(width)

        // width/4 = 100, so the window is [150, 300): 150 pixels, 765 each.
        assertEquals(150 * 765, FvRowSignature.sumRow(pixels, offset = 0, width = width))
    }

    @Test
    fun signsEveryRowSeparately() {
        val width = 400
        val pixels = IntArray(width * 2)
        for (x in 0 until width) pixels[x] = 0xFFFFFFFF.toInt()
        // The second row stays black.

        val signature = FvRowSignature.of(pixels, width, height = 2)

        assertEquals(2, signature.size)
        assertEquals(150 * 765, signature[0])
        assertEquals(0, signature[1])
    }

    @Test
    fun narrowFramesHaveAnEmptyWindow() {
        // width 100: quarter 25, window would be [150, 75) -> no samples, as in FV.
        assertEquals(0, FvRowSignature.sumRow(whiteRow(100), 0, 100))
    }

    @Test
    fun rowsWithinFourThousandCountAsTheSameRow() {
        assertTrue(FvRowSignature.sameRow(100_000, 103_999))
        assertFalse(FvRowSignature.sameRow(100_000, 104_000))
    }
}
