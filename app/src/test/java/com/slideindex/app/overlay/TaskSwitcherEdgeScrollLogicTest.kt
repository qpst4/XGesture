package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskSwitcherEdgeScrollLogicTest {

    private fun scroll(
        currentOffset: Float,
        pointerY: Float,
        maxOffset: Float = 400f,
        listTop: Float = 100f,
        listBottom: Float = 500f,
        edgePx: Float = 20f,
        stepPx: Float = 10f
    ): Float? = TaskSwitcherScrollHandler.resolveEdgeAutoScrollOffset(
        currentOffset = currentOffset,
        maxOffset = maxOffset,
        pointerY = pointerY,
        listTop = listTop,
        listBottom = listBottom,
        edgePx = edgePx,
        stepPx = stepPx
    )

    @Test
    fun `cursor at top edge scrolls up by step`() {
        assertEquals(40f, scroll(currentOffset = 50f, pointerY = 110f)!!, 0.01f)
    }

    @Test
    fun `cursor at bottom edge scrolls down by step`() {
        assertEquals(60f, scroll(currentOffset = 50f, pointerY = 490f)!!, 0.01f)
    }

    @Test
    fun `cursor in middle does not scroll`() {
        assertNull(scroll(currentOffset = 50f, pointerY = 300f))
    }

    @Test
    fun `cursor at top edge with zero offset does not scroll`() {
        assertNull(scroll(currentOffset = 0f, pointerY = 100f))
    }

    @Test
    fun `cursor at bottom edge when fully scrolled does not scroll`() {
        assertNull(scroll(currentOffset = 400f, pointerY = 500f))
    }

    @Test
    fun `scroll step is clamped at both ends`() {
        assertEquals(0f, scroll(currentOffset = 4f, pointerY = 100f)!!, 0.01f)
        assertEquals(400f, scroll(currentOffset = 396f, pointerY = 500f)!!, 0.01f)
    }

    @Test
    fun `no scrolling when list content fits`() {
        assertNull(scroll(currentOffset = 0f, pointerY = 500f, maxOffset = 0f))
    }
}
