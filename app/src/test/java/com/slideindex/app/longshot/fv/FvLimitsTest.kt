package com.slideindex.app.longshot.fv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The per-page and total length limits, checked against FV's two mirror-image formulas. */
class FvLimitsTest {

    private val width = 1080
    private val height = 2400

    @Test
    fun portraitVerticalPageEdgeIs720InTheHighResolutionProfile() {
        assertEquals(
            720,
            FvLimits.pageEdgeLimit(
                portrait = true, vertical = true, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
        assertEquals(
            width,
            FvLimits.pageEdgeLimit(
                portrait = true, vertical = true, highRes = false,
                screenWidth = width, screenHeight = height,
            ),
        )
    }

    @Test
    fun horizontalAndLandscapePagesUse1280() {
        assertEquals(
            1280,
            FvLimits.pageEdgeLimit(
                portrait = true, vertical = false, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
        assertEquals(
            1280,
            FvLimits.pageEdgeLimit(
                portrait = false, vertical = true, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
    }

    @Test
    fun totalLimitUsesTheMirrorImageBase() {
        // Vertical: 1280 * 30, horizontal: 720 * 30 — FV's asymmetry, kept on purpose.
        assertEquals(
            1280 * FvLimits.MAX_PAGES,
            FvLimits.totalLimit(vertical = true, highRes = true, screenWidth = width, screenHeight = height),
        )
        assertEquals(
            720 * FvLimits.MAX_PAGES,
            FvLimits.totalLimit(vertical = false, highRes = true, screenWidth = width, screenHeight = height),
        )
        assertEquals(
            height * FvLimits.MAX_PAGES,
            FvLimits.totalLimit(vertical = true, highRes = false, screenWidth = width, screenHeight = height),
        )
    }

    @Test
    fun pageLimitMeasuresTheStitchAxisOnly() {
        assertTrue(
            FvLimits.exceedsPageLimit(
                width = 1080, height = 2400, vertical = true, portrait = true, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
        // A vertical stitch does not care how tall one page is, only how wide.
        assertFalse(
            FvLimits.exceedsPageLimit(
                width = 700, height = 2400, vertical = true, portrait = true, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
        // A horizontal stitch cares about height.
        assertTrue(
            FvLimits.exceedsPageLimit(
                width = 700, height = 1400, vertical = false, portrait = true, highRes = true,
                screenWidth = width, screenHeight = height,
            ),
        )
    }
}
