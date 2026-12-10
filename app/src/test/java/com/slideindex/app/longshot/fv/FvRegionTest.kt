package com.slideindex.app.longshot.fv

import org.junit.Assert.assertEquals
import org.junit.Test

/** The editing rules of the capture rectangle, checked against FV's 25dp minimum and clamps. */
class FvRegionTest {

    private val screen = FvRegion(0, 0, 1080, 2400)

    @Test
    fun defaultRegionStartsBelowTheStatusBarAndSpansTheWidth() {
        val region = FvRegion.default(screenWidth = 1080, screenHeight = 2400, topInset = 96)

        assertEquals(0, region.left)
        assertEquals(96, region.top)
        assertEquals(1080, region.right)
        assertEquals(2400, region.bottom)
    }

    @Test
    fun defaultRegionCanBeInsetForWechatAndFullAuto() {
        val region = FvRegion.default(1080, 2400, topInset = 96, sideInset = 12)

        assertEquals(12, region.left)
        assertEquals(1068, region.right)
    }

    @Test
    fun edgesCannotShrinkTheRegionBelowTheMinimum() {
        val region = FvRegion(100, 100, 500, 800)
        val min = 25

        assertEquals(475, region.dragLeft(1_000, min, screen).left)
        assertEquals(125, region.dragRight(0, min, screen).right)
        assertEquals(775, region.dragTop(2_400, min, screen).top)
        assertEquals(125, region.dragBottom(0, min, screen).bottom)
    }

    @Test
    fun edgesAreClampedToTheScreen() {
        val region = FvRegion(100, 100, 500, 800)

        assertEquals(0, region.dragLeft(-50, 25, screen).left)
        assertEquals(1080, region.dragRight(2_000, 25, screen).right)
        assertEquals(0, region.dragTop(-50, 25, screen).top)
        assertEquals(2400, region.dragBottom(9_999, 25, screen).bottom)
    }

    @Test
    fun movingKeepsTheRegionInsideTheScreen() {
        val region = FvRegion(100, 200, 500, 900)

        val moved = region.moveBy(10_000, 10_000, screen)
        assertEquals(680, moved.left)
        assertEquals(1080, moved.right)
        assertEquals(1700, moved.top)
        assertEquals(2400, moved.bottom)

        val back = region.moveBy(-10_000, -10_000, screen)
        assertEquals(0, back.left)
        assertEquals(0, back.top)
    }
}
