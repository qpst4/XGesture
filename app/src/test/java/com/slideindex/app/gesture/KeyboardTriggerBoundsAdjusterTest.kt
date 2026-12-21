package com.slideindex.app.gesture

import android.graphics.Rect
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.KeyboardTriggerBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTriggerBoundsAdjusterTest {
    private fun rect(left: Int, top: Int, right: Int, bottom: Int): Rect =
        Rect().apply {
            this.left = left
            this.top = top
            this.right = right
            this.bottom = bottom
        }

    @Test
    fun moveUp_shiftsStripAboveKeyboard() {
        val rect = rect(0, 1800, 80, 2200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.MOVE_UP,
            imeTop = 2000,
            density = 3f,
        )
        assertTrue(adjusted.bottom < rect.bottom)
        assertTrue(adjusted.bottom <= 2000 - (8f * 3f).toInt())
    }

    @Test
    fun moveUp_keepsMovingWhenTopMayLeaveScreen() {
        val rect = rect(0, 200, 80, 1800)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.MOVE_UP,
            imeTop = 800,
            density = 3f,
        )
        // 整体上移：不改高度、不把 top 夹回 0，底边必须仍在键盘上方。
        assertTrue(adjusted.top < 0)
        assertEquals(rect.bottom - rect.top, adjusted.bottom - adjusted.top)
        assertTrue(adjusted.bottom <= 800 - (8f * 3f).toInt())
    }

    @Test
    fun narrow_reducesFloatBallLineWidth() {
        val rect = rect(0, 1800, 160, 2200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 2000,
            density = 1f,
        )
        assertTrue(adjusted.right - adjusted.left < rect.right - rect.left)
        assertEquals(rect.bottom - rect.top, adjusted.bottom - adjusted.top)
    }

    @Test
    fun narrow_reducesWidthEvenWhenTriggerDoesNotOverlapKeyboard() {
        val rect = rect(0, 400, 80, 1200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 1800,
            density = 1f,
        )
        assertTrue(adjusted.right - adjusted.left < rect.right - rect.left)
        assertEquals(rect.bottom - rect.top, adjusted.bottom - adjusted.top)
    }

    @Test
    fun narrow_reducesLeftRightEdgeTriggerWidth() {
        val rect = rect(0, 1800, 80, 2200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 2000,
            density = 1f,
        )
        assertTrue(adjusted.right - adjusted.left < rect.right - rect.left)
        assertEquals(rect.bottom - rect.top, adjusted.bottom - adjusted.top)
    }

    @Test
    fun narrow_honorsOnePercentWithoutMinimumWidthFloor() {
        val rect = rect(0, 0, 240, 100)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 1800,
            density = 3f,
            narrowScale = 0.01f,
        )
        assertEquals(2, adjusted.right - adjusted.left)
    }

    @Test
    fun narrow_from_right_edge_keeps_strip_flush_with_right_edge() {
        val rect = rect(1000, 1800, 1080, 2200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 2000,
            density = 3f,
            narrowScale = 0.5f,
            narrowFromRightEdge = true,
        )
        // 贴右边缘的触发条收窄后必须仍贴右，否则会整条被推离屏幕边缘。
        assertEquals(1080, adjusted.right)
        assertEquals(40, adjusted.right - adjusted.left)
    }

    @Test
    fun narrow_without_right_anchor_keeps_legacy_left_flush_behaviour() {
        val rect = rect(1000, 1800, 1080, 2200)
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 2000,
            density = 3f,
            narrowScale = 0.5f,
        )
        assertEquals(1000, adjusted.left)
        assertEquals(40, adjusted.right - adjusted.left)
    }

    @Test
    fun disable_zeroesTouchStrip() {
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
            rect = rect(0, 1800, 80, 2200),
            behavior = KeyboardTriggerBehavior.DISABLE,
            imeTop = 2000,
            density = 3f,
        )
        assertEquals(0, adjusted.right - adjusted.left)
    }

    @Test
    fun adjustCollapsedBounds_skipsTopBottomTriggers() {
        val bounds = listOf(
            CollapsedWindowBounds(widthPx = 400, heightPx = 48, xPx = 100, yPx = 0),
        )
        val adjusted = KeyboardTriggerBoundsAdjuster.adjustCollapsedBounds(
            bounds = bounds,
            side = PanelSide.TOP,
            behavior = KeyboardTriggerBehavior.NARROW,
            imeTop = 2000,
            density = 3f,
        )
        assertEquals(bounds, adjusted)
    }
}
