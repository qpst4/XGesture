package com.slideindex.app.longshot.port

/**
 * Portions derived from ScreenShot Dachshund
 * (https://github.com/aiya000/Android-ScreenShot-Dachshund), MIT License,
 * Copyright (c) 2026 aiya000. Trimmed and adapted for com.slideindex.app.
 */

import com.slideindex.app.longshot.port.image.ArrayPixelRows
import com.slideindex.app.longshot.port.join.FixedEdge
import com.slideindex.app.longshot.port.join.Joiner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class JoinerTest {

    private val width = 64
    private val height = 100

    /** A page whose content is a row-varying gradient; shifting the offset scrolls it. */
    private fun page(offset: Int): ArrayPixelRows {
        val pixels = IntArray(width * height) { index ->
            val y = index / width
            val x = index % width
            val contentRow = y + offset
            val value = (contentRow * 37 + x * 11) and 0xFF
            (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
        return ArrayPixelRows(width, height, pixels)
    }

    @Test
    fun findsTheRowsByWhichTheSecondPageScrolled() {
        val previous = page(0)
        val next = page(40)
        assertEquals(40, Joiner.findOverlap(previous, next, FixedEdge(0, 0)))
    }

    @Test
    fun layoutCutsTheOverlapOutOfTheNextPage() {
        val previous = page(0)
        val next = page(40)
        val cuts = Joiner.layout(listOf(previous, next), FixedEdge(0, 0))
        assertEquals(2, cuts.size)
        assertEquals(0, cuts[0].fromRow)
        assertEquals(height, cuts[0].toRow)
        assertEquals(60, cuts[1].fromRow)
        assertEquals(height, cuts[1].toRow)
        assertNotNull(Joiner.findOverlap(previous, next, FixedEdge(0, 0)))
    }
}
