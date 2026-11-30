package com.slideindex.app.overlay.dragdrop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingFlowGeometryTest {

    @Test
    fun singleRingTopAndRightHitExpectedSectors() {
        val count = 4
        val radius = 100f
        val top = RingFlowGeometry.targetIndexAt(
            x = 0f,
            y = -radius,
            centerX = 0f,
            centerY = 0f,
            count = count,
            innerRadiusPx = 50f,
            outerRadiusPx = 150f,
        )
        val right = RingFlowGeometry.targetIndexAt(
            x = radius,
            y = 0f,
            centerX = 0f,
            centerY = 0f,
            count = count,
            innerRadiusPx = 50f,
            outerRadiusPx = 150f,
        )
        assertEquals(0, top)
        assertEquals(1, right)
    }

    @Test
    fun multiRingUsesInnerThenOuterSectorIndexes() {
        val counts = RingFlowGeometry.ringItemCounts(total = 10, ringCount = 2)
        val radii = listOf(100f, 200f)
        assertEquals(listOf(5, 5), counts)

        val innerTop = RingFlowGeometry.targetIndexAt(
            x = 0f,
            y = -100f,
            centerX = 0f,
            centerY = 0f,
            ringItemCounts = counts,
            ringRadiiPx = radii,
            bandHalfPx = 40f,
        )
        val outerTop = RingFlowGeometry.targetIndexAt(
            x = 0f,
            y = -200f,
            centerX = 0f,
            centerY = 0f,
            ringItemCounts = counts,
            ringRadiiPx = radii,
            bandHalfPx = 40f,
        )
        assertEquals(0, innerTop)
        assertEquals(5, outerTop)
    }

    @Test
    fun outsideBandIsNotAimed() {
        val result = RingFlowGeometry.targetIndexAt(
            x = 0f,
            y = -10f,
            centerX = 0f,
            centerY = 0f,
            ringItemCounts = listOf(6),
            ringRadiiPx = listOf(100f),
            bandHalfPx = 40f,
        )
        assertNull(result)
    }

    @Test
    fun ringDistributionNeverDropsItems() {
        listOf(1, 5, 10, 35).forEach { total ->
            (1..3).forEach { rings ->
                val counts = RingFlowGeometry.ringItemCounts(total, rings)
                assertEquals(total, counts.sum())
                assertEquals(rings.coerceAtMost(total), counts.size)
            }
        }
    }
}
