package com.slideindex.app.multitouch

import org.junit.Assert.assertEquals
import org.junit.Test

class MultiTouchEdgeBandsTest {

    @Test
    fun `no trigger keeps the five millimetre base`() {
        val bands = MultiTouchEdgeBands.compute(
            leftWidthDp = 0f,
            topWidthDp = 0f,
            rightWidthDp = 0f,
            bottomWidthDp = 0f,
            density = 3f,
            densityDpi = 480,
        )

        // 5mm at 480dpi = 94.48px -> 94px，四边一致。
        assertEquals(94, bands.leftPx)
        assertEquals(94, bands.topPx)
        assertEquals(94, bands.rightPx)
        assertEquals(94, bands.bottomPx)
    }

    @Test
    fun `wide trigger only widens its own edge`() {
        val bands = MultiTouchEdgeBands.compute(
            leftWidthDp = 36f,
            topWidthDp = 72f,
            rightWidthDp = 20f,
            bottomWidthDp = 0f,
            density = 3f,
            densityDpi = 480,
        )

        // 36dp * 3 + 4dp * 3 = 120px，已超过 5mm 的 94px。
        assertEquals(120, bands.leftPx)
        // 72dp * 3 + 12 = 228px。
        assertEquals(228, bands.topPx)
        // 20dp * 3 + 12 = 72px，仍小于 5mm。
        assertEquals(94, bands.rightPx)
        assertEquals(94, bands.bottomPx)
    }

    @Test
    fun `custom base width is respected`() {
        val bands = MultiTouchEdgeBands.compute(
            leftWidthDp = 0f,
            topWidthDp = 0f,
            rightWidthDp = 0f,
            bottomWidthDp = 0f,
            density = 3f,
            densityDpi = 480,
            baseMm = 10f,
        )

        // 10mm at 480dpi = 188.97px -> 188px。
        assertEquals(188, bands.leftPx)
        assertEquals(188, bands.topPx)
        assertEquals(188, bands.rightPx)
        assertEquals(188, bands.bottomPx)
    }

    @Test
    fun `zero base leaves no margin without triggers`() {
        val bands = MultiTouchEdgeBands.compute(
            leftWidthDp = 20f,
            topWidthDp = 0f,
            rightWidthDp = 20f,
            bottomWidthDp = 0f,
            density = 3f,
            densityDpi = 480,
            baseMm = 0f,
        )

        // 20dp * 3 + 4dp * 3 = 72px；没触钮的边就是 0。
        assertEquals(72, bands.leftPx)
        assertEquals(0, bands.topPx)
        assertEquals(72, bands.rightPx)
        assertEquals(0, bands.bottomPx)
    }

    @Test
    fun `invalid density still yields a usable base`() {
        val bands = MultiTouchEdgeBands.compute(
            leftWidthDp = 20f,
            topWidthDp = 20f,
            rightWidthDp = 20f,
            bottomWidthDp = 20f,
            density = 0f,
            densityDpi = 0,
        )

        // densityDpi 0 -> 至少 1dpi，base = 1px；density 0 -> 按 1f 计（20 + 4）。
        assertEquals(24, bands.leftPx)
        assertEquals(24, bands.topPx)
        assertEquals(24, bands.rightPx)
        assertEquals(24, bands.bottomPx)
    }
}
