package com.slideindex.app.longshot.fv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks the ported [FvImageStitcher] against the behaviour FV's `o5/f.java` has on
 * synthetic pages: a known scroll must be found exactly, a page that did not scroll must
 * cover itself completely, and a forced header must be cut from the page before matching.
 */
class FvImageStitcherTest {

    /**
     * A page whose rows are far enough apart that [FvRowSignature.sameRow] never mistakes
     * one for another (FV compares sums in the hundreds of thousands; 10 000 apart is
     * above its 4 000 tolerance and still inside Int).
     */
    private fun page(startRow: Int, rows: Int): IntArray =
        IntArray(rows) { (startRow + it + 1) * 10_000 }

    @Test
    fun scrollOverlapIsFound() {
        val stitcher = FvImageStitcher()
        val first = page(startRow = 0, rows = 1_000)
        val firstAnalysis = stitcher.analyze(first, pageIndex = 1, scrollRows = 0)
        assertEquals(0, firstAnalysis.overlapRows)

        // Second page: the last 700 rows of the first one, then 300 new rows.
        val second = IntArray(1_000) { index ->
            if (index < 700) first[300 + index] else (200_000 + index) * 10_000
        }
        val analysis = stitcher.analyze(second, pageIndex = 2, scrollRows = 0)

        assertEquals(0, analysis.headerRows)
        assertEquals(0, analysis.tailRows)
        assertEquals(700, analysis.overlapRows)
        assertFalse(analysis.coversWholePage())
    }

    @Test
    fun pageThatDidNotScrollCoversItself() {
        val stitcher = FvImageStitcher()
        val first = page(startRow = 0, rows = 800)
        stitcher.analyze(first, pageIndex = 1, scrollRows = 0)

        val analysis = stitcher.analyze(first, pageIndex = 2, scrollRows = 0)

        assertEquals(800, analysis.overlapRows)
        assertTrue(analysis.coversWholePage())
    }

    @Test
    fun forcedHeaderIsCutBeforeMatching() {
        val stitcher = FvImageStitcher()
        // 100 rows of app bar, 900 rows of content.
        val bar = IntArray(100) { (1_000_000 + it) * 10_000 }
        val body = page(startRow = 0, rows = 900)
        val first = bar + body
        stitcher.analyze(first, pageIndex = 1, scrollRows = 0)
        stitcher.lockHeaderHeight(100)

        val scrolledBody = IntArray(900) { index ->
            if (index < 600) body[300 + index] else (300_000 + index) * 10_000
        }
        val second = bar + scrolledBody
        val analysis = stitcher.analyze(second, pageIndex = 2, scrollRows = 0)

        assertEquals(100, analysis.headerRows)
        assertEquals(600, analysis.overlapRows)
        // 1000 rows of page minus the 100-row app bar.
        assertEquals(900, analysis.rows.size)
    }

    @Test
    fun commitDropsTheOverlapFromTheAccumulatedRows() {
        val stitcher = FvImageStitcher()
        val first = page(startRow = 0, rows = 100)
        stitcher.analyze(first, pageIndex = 1, scrollRows = 0)

        val second = IntArray(100) { index ->
            if (index < 40) first[60 + index] else (9_000 + index) * 10_000
        }
        val analysis = stitcher.analyze(second, pageIndex = 2, scrollRows = 0)
        assertEquals(40, analysis.overlapRows)

        stitcher.commit(analysis)
        // 100 accumulated + 100 new - 40 shared rows.
        assertEquals(160, stitcher.accumulatedRows?.size)
    }

    @Test
    fun accessibilityScrollRowsSkipThePixelSearch() {
        val stitcher = FvImageStitcher()
        val first = page(startRow = 0, rows = 500)
        stitcher.analyze(first, pageIndex = 1, scrollRows = 0)

        // Content scrolled by 120 rows; the signature is deliberately unrelated so only
        // the accessibility hint can produce an overlap.
        val unrelated = IntArray(500) { (7_000 + it) * 10_000 }
        val analysis = stitcher.analyze(unrelated, pageIndex = 2, scrollRows = 120)

        assertEquals(500 - 120, analysis.overlapRows)
    }
}
