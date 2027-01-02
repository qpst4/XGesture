package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickLauncherPinnedPanelGeometryTest {

    @Test
    fun widerPanelOnRight_keepsRightEdgeAndTop() {
        val resized = resize(
            targetWidth = 420f,
            targetHeight = 500f,
            keepRightEdge = true,
        )
        assertEquals(580f, resized.left, 0.01f)
        assertEquals(1000f, resized.right, 0.01f)
        assertEquals(400f, resized.top, 0.01f)
        assertEquals(900f, resized.bottom, 0.01f)
    }

    @Test
    fun widerPanelOnLeft_keepsLeftEdgeAndTop() {
        val resized = resize(
            frozenLeft = 40f,
            frozenRight = 340f,
            targetWidth = 420f,
            targetHeight = 500f,
            keepRightEdge = false,
        )
        assertEquals(40f, resized.left, 0.01f)
        assertEquals(460f, resized.right, 0.01f)
        assertEquals(400f, resized.top, 0.01f)
    }

    @Test
    fun tallerPanel_recentersVerticallyAroundFrozenCenter() {
        val resized = resize(
            frozenTop = 600f,
            frozenBottom = 900f,
            targetWidth = 300f,
            targetHeight = 500f,
            keepRightEdge = true,
        )
        assertEquals(500f, resized.top, 0.01f)
        assertEquals(1000f, resized.bottom, 0.01f)
    }

    @Test
    fun tallerPanelNearTop_clampsToTopMargin() {
        val resized = resize(
            frozenTop = 40f,
            frozenBottom = 240f,
            targetWidth = 300f,
            targetHeight = 400f,
            keepRightEdge = false,
        )
        assertEquals(50f, resized.top, 0.01f)
    }

    @Test
    fun tallerPanelNearBottom_clampsToBottomMargin() {
        val resized = resize(
            frozenTop = 1500f,
            frozenBottom = 1800f,
            targetWidth = 300f,
            targetHeight = 500f,
            keepRightEdge = false,
        )
        assertEquals(1370f, resized.top, 0.01f)
    }

    @Test
    fun panelWiderThanScreen_staysAtLeftMarginWithoutCrashing() {
        val resized = resize(
            targetWidth = 1200f,
            targetHeight = 500f,
            keepRightEdge = true,
        )
        assertEquals(20f, resized.left, 0.01f)
        assertEquals(1220f, resized.right, 0.01f)
    }

    private fun resize(
        frozenLeft: Float = 700f,
        frozenTop: Float = 400f,
        frozenRight: Float = 1000f,
        frozenBottom: Float = 900f,
        targetWidth: Float,
        targetHeight: Float,
        keepRightEdge: Boolean,
    ): PinnedPanelBounds = resizePinnedPanelBounds(
        frozenLeft = frozenLeft,
        frozenTop = frozenTop,
        frozenRight = frozenRight,
        frozenBottom = frozenBottom,
        targetWidth = targetWidth,
        targetHeight = targetHeight,
        keepRightEdge = keepRightEdge,
        viewWidth = 1080f,
        viewHeight = 1920f,
        horizontalMargin = 20f,
        verticalMargin = 50f,
    )
}
