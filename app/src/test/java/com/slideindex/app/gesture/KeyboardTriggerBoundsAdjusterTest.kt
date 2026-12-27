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
    fun moveUp_shiftsAllCollapsedBoundsUniformlyOnSideEdges() {
        val upper = CollapsedWindowBounds(widthPx = 80, heightPx = 300, yPx = 100, xPx = 0)
        val lower = CollapsedWindowBounds(widthPx = 80, heightPx = 400, yPx = 1800, xPx = 0)
        val expectedShift = (2200 - 2000) + (8f * 3f).toInt()
        for (side in listOf(PanelSide.LEFT, PanelSide.RIGHT)) {
            val adjusted = KeyboardTriggerBoundsAdjuster.adjustCollapsedBounds(
                bounds = listOf(upper, lower),
                side = side,
                behavior = KeyboardTriggerBehavior.MOVE_UP,
                imeTop = 2000,
                density = 3f,
            )
            assertEquals(upper.yPx - expectedShift, adjusted[0].yPx)
            assertEquals(lower.yPx - expectedShift, adjusted[1].yPx)
            assertEquals(upper.heightPx, adjusted[0].heightPx)
            assertEquals(lower.heightPx, adjusted[1].heightPx)
            assertTrue(adjusted[0].yPx < 0)
        }
    }

    @Test
    fun moveUp_doesNotShiftTopOrBottomEdge() {
        val bottomEdge = CollapsedWindowBounds(widthPx = 400, heightPx = 60, yPx = 2200, xPx = 300)
        // 人为构造底部超出键盘顶边的顶部触钮，防止仅因顶部通常不重叠而漏测。
        val topEdge = CollapsedWindowBounds(widthPx = 400, heightPx = 2100, yPx = 0, xPx = 300)
        for ((side, bounds) in listOf(PanelSide.BOTTOM to bottomEdge, PanelSide.TOP to topEdge)) {
            val adjusted = KeyboardTriggerBoundsAdjuster.adjustCollapsedBounds(
                bounds = listOf(bounds),
                side = side,
                behavior = KeyboardTriggerBehavior.MOVE_UP,
                imeTop = 2000,
                density = 3f,
            )
            assertEquals(listOf(bounds), adjusted)
        }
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
    fun isHiddenByKeyboard_trueForAllButTopTriggersWhenDisableIsActive() {
        for (side in listOf(PanelSide.LEFT, PanelSide.RIGHT, PanelSide.BOTTOM)) {
            assertTrue(
                KeyboardTriggerBoundsAdjuster.isHiddenByKeyboard(
                    side = side,
                    behavior = KeyboardTriggerBehavior.DISABLE,
                    imeTop = 2000,
                ),
            )
            assertTrue(
                !KeyboardTriggerBoundsAdjuster.isHiddenByKeyboard(
                    side = side,
                    behavior = KeyboardTriggerBehavior.DISABLE,
                    imeTop = null,
                ),
            )
            for (behavior in listOf(
                KeyboardTriggerBehavior.OVERLAY,
                KeyboardTriggerBehavior.MOVE_UP,
                KeyboardTriggerBehavior.NARROW,
            )) {
                assertTrue(
                    !KeyboardTriggerBoundsAdjuster.isHiddenByKeyboard(
                        side = side,
                        behavior = behavior,
                        imeTop = 2000,
                    ),
                )
            }
        }
        assertTrue(
            !KeyboardTriggerBoundsAdjuster.isHiddenByKeyboard(
                side = PanelSide.TOP,
                behavior = KeyboardTriggerBehavior.DISABLE,
                imeTop = 2000,
            ),
        )
    }

    @Test
    fun disable_zeroesBottomTriggerOnlyWhileKeyboardIsVisible() {
        val bounds = listOf(
            CollapsedWindowBounds(widthPx = 400, heightPx = 60, yPx = 2340, xPx = 300),
        )
        fun adjusted(side: PanelSide, imeTop: Int?) = KeyboardTriggerBoundsAdjuster.adjustCollapsedBounds(
            bounds = bounds,
            side = side,
            behavior = KeyboardTriggerBehavior.DISABLE,
            imeTop = imeTop,
            density = 3f,
        )
        assertEquals(0, adjusted(PanelSide.BOTTOM, imeTop = 2000).single().widthPx)
        assertEquals(bounds, adjusted(PanelSide.BOTTOM, imeTop = null))
        assertEquals(bounds, adjusted(PanelSide.TOP, imeTop = 2000))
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
