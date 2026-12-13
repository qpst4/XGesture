package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钉图边缘停靠的整数几何。
 *
 * 纯 JVM 测试（不碰 Android 类）：这几条判定全是 Int 运算，坑都在边界与截断上——
 * 阈值是 `-width/3`、半个出屏量用严格不等号、吸附优先级固定。任何一条改错，
 * 表现都只是「拖到边没吸上」或「吸上了但位置差一截」，不会编译失败。
 */
class ScreenPinEdgeDockingTest {

    private val screenW = 1080
    private val screenH = 2400

    // ---- edgeDockSizePx ----

    @Test
    fun dockSizeScalesWithDensity() {
        assertEquals(150, edgeDockSizePx(3f))
        assertEquals(75, edgeDockSizePx(1.5f))
    }

    @Test
    fun dockSizeNeverCollapsesToZero() {
        assertEquals(1, edgeDockSizePx(0f))
    }

    // ---- isSubstantiallyOnScreen ----

    @Test
    fun exactlyHalfOffScreenIsNotSubstantiallyOnScreen() {
        // x == -width/2 时严格大于不成立，仍算贴边。
        assertFalse(isSubstantiallyOnScreen(-150, 100, 300, 600, screenW, screenH))
        assertTrue(isSubstantiallyOnScreen(-149, 100, 300, 600, screenW, screenH))
    }

    @Test
    fun rightAndBottomUseTheSameHalfOffRule() {
        assertFalse(isSubstantiallyOnScreen(screenW - 150, 100, 300, 600, screenW, screenH))
        assertTrue(isSubstantiallyOnScreen(screenW - 151, 100, 300, 600, screenW, screenH))
        assertFalse(isSubstantiallyOnScreen(100, screenH - 300, 300, 600, screenW, screenH))
        assertTrue(isSubstantiallyOnScreen(100, screenH - 301, 300, 600, screenW, screenH))
    }

    @Test
    fun panelInsideTheScreenIsSubstantial() {
        assertTrue(isSubstantiallyOnScreen(100, 200, 300, 600, screenW, screenH))
    }

    // ---- edgeSnapFor ----

    @Test
    fun snapsLeftWhenPastOneThirdOffScreen() {
        // width=300 -> 阈值 -100；-101 吸、-100 不吸（严格小于）。
        assertEquals(EdgeSnap(horizontal = true, toStart = true), edgeSnapFor(-101, 500, 300, 600, screenW, screenH))
        assertNull(edgeSnapFor(-100, 500, 300, 600, screenW, screenH))
    }

    @Test
    fun snapsRightWhenPastOneThirdOffScreen() {
        // rightGap < -100  <=> x + width > screenW + 100
        assertEquals(
            EdgeSnap(horizontal = true, toStart = false),
            edgeSnapFor(screenW - 300 + 101, 500, 300, 600, screenW, screenH),
        )
        assertNull(edgeSnapFor(screenW - 300 + 100, 500, 300, 600, screenW, screenH))
    }

    @Test
    fun snapsTopAndBottom() {
        assertEquals(EdgeSnap(horizontal = false, toStart = true), edgeSnapFor(400, -101, 300, 600, screenW, screenH))
        assertEquals(
            EdgeSnap(horizontal = false, toStart = false),
            edgeSnapFor(400, screenH - 600 + 101, 300, 600, screenW, screenH),
        )
    }

    @Test
    fun integerTruncationMatchesTheLegacyThreshold() {
        // width=100 -> -100/3 == -33（向零截断）；-34 吸、-33 不吸。
        assertEquals(EdgeSnap(horizontal = true, toStart = true), edgeSnapFor(-34, 500, 100, 600, screenW, screenH))
        assertNull(edgeSnapFor(-33, 500, 100, 600, screenW, screenH))
    }

    @Test
    fun snapPriorityIsLeftRightTopBottom() {
        // 同时满足左与上：左侧优先。
        assertEquals(EdgeSnap(horizontal = true, toStart = true), edgeSnapFor(-500, -500, 300, 600, screenW, screenH))
    }

    @Test
    fun centredPanelDoesNotSnap() {
        assertNull(edgeSnapFor(400, 900, 300, 600, screenW, screenH))
    }

    // ---- dockedPinLayout ----

    @Test
    fun dockLeftLeavesHalfTheHandleOnScreen() {
        val layout = dockedPinLayout(
            horizontal = true,
            toStart = true,
            currentX = 400,
            currentY = 2350,
            expandedWidth = 500,
            expandedHeight = 800,
            screenW = screenW,
            screenH = screenH,
            dockSizePx = 150,
        )
        assertEquals(-75, layout.targetX)
        // 竖直方向夹进屏幕：2400 - 800 = 1600 是上限。
        assertEquals(1600, layout.targetY)
        assertEquals(150, layout.displayWidth)
        assertEquals(800, layout.displayHeight)
    }

    @Test
    fun dockRightPutsTheHandleAtTheRightEdge() {
        val layout = dockedPinLayout(
            horizontal = true,
            toStart = false,
            currentX = 400,
            currentY = 100,
            expandedWidth = 500,
            expandedHeight = 800,
            screenW = screenW,
            screenH = screenH,
            dockSizePx = 150,
        )
        assertEquals(screenW - 75, layout.targetX)
        assertEquals(100, layout.targetY)
    }

    @Test
    fun dockTopAndBottomUseTheVerticalAxis() {
        val top = dockedPinLayout(
            horizontal = false,
            toStart = true,
            currentX = 900,
            currentY = 100,
            expandedWidth = 500,
            expandedHeight = 800,
            screenW = screenW,
            screenH = screenH,
            dockSizePx = 150,
        )
        assertEquals(-75, top.targetY)
        assertEquals(580, top.targetX) // 1080 - 500
        assertEquals(500, top.displayWidth)
        assertEquals(150, top.displayHeight)

        val bottom = dockedPinLayout(
            horizontal = false,
            toStart = false,
            currentX = 100,
            currentY = 100,
            expandedWidth = 500,
            expandedHeight = 800,
            screenW = screenW,
            screenH = screenH,
            dockSizePx = 150,
        )
        assertEquals(screenH - 75, bottom.targetY)
        assertEquals(100, bottom.targetX)
    }

    @Test
    fun oversizePanelIsClampedToTheScreenOrigin() {
        val layout = dockedPinLayout(
            horizontal = false,
            toStart = true,
            currentX = 900,
            currentY = 100,
            expandedWidth = 2000,
            expandedHeight = 800,
            screenW = screenW,
            screenH = screenH,
            dockSizePx = 150,
        )
        assertEquals(0, layout.targetX)
    }

    // ---- restoredPinPosition ----

    @Test
    fun restoreClampsOverflowBackIntoTheScreen() {
        assertEquals(0 to 100, restoredPinPosition(-75, 100, 300, 600, screenW, screenH))
        assertEquals(
            screenW - 300 to screenH - 600,
            restoredPinPosition(screenW - 100, screenH - 100, 300, 600, screenW, screenH),
        )
    }

    @Test
    fun restoreKeepsAnOnScreenPosition() {
        assertEquals(400 to 900, restoredPinPosition(400, 900, 300, 600, screenW, screenH))
    }

    @Test
    fun restoreClampsAPanelLargerThanTheScreenToZero() {
        assertEquals(0 to 0, restoredPinPosition(-10, -10, 2000, 3000, screenW, screenH))
    }
}
