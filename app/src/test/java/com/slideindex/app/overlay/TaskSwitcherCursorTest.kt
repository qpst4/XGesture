package com.slideindex.app.overlay

import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class TaskSwitcherCursorTest {

    private val panel = RectF(100f, 200f, 400f, 600f)

    @Test
    fun resolve_movesCursorByScaledFingerDelta() {
        val point = resolveTaskSwitcherCursorPoint(
            anchorX = 200f,
            anchorY = 300f,
            fingerDeltaX = 10f,
            fingerDeltaY = -15f,
            scale = 2f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(220f, point.x, 0.01f)
        assertEquals(270f, point.y, 0.01f)
    }

    @Test
    fun resolve_scaleOneTracksFingerOneToOne() {
        val point = resolveTaskSwitcherCursorPoint(
            anchorX = 250f,
            anchorY = 400f,
            fingerDeltaX = 30f,
            fingerDeltaY = 20f,
            scale = 1f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(280f, point.x, 0.01f)
        assertEquals(420f, point.y, 0.01f)
    }

    @Test
    fun resolve_clampsCursorUpTo20DpOutsidePanel() {
        val rightBottom = resolveTaskSwitcherCursorPoint(
            anchorX = 200f,
            anchorY = 300f,
            fingerDeltaX = 500f,
            fingerDeltaY = 500f,
            scale = 3f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(panel.right + 20f, rightBottom.x, 0.01f)
        assertEquals(panel.bottom + 20f, rightBottom.y, 0.01f)

        val leftTop = resolveTaskSwitcherCursorPoint(
            anchorX = 200f,
            anchorY = 300f,
            fingerDeltaX = -500f,
            fingerDeltaY = -500f,
            scale = 3f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(panel.left - 20f, leftTop.x, 0.01f)
        assertEquals(panel.top - 20f, leftTop.y, 0.01f)
    }

    @Test
    fun resolve_clampsCursorWithInset() {
        val point = resolveTaskSwitcherCursorPoint(
            anchorX = 200f,
            anchorY = 300f,
            fingerDeltaX = 500f,
            fingerDeltaY = 500f,
            scale = 2f,
            panelRect = panel,
            inset = 14f,
            outsideAllowance = 0f,
        )
        assertEquals(panel.right - 14f, point.x, 0.01f)
        assertEquals(panel.bottom - 14f, point.y, 0.01f)
    }

    @Test
    fun resolve_fallsBackToPanelCenterWhenInsetCollapsesArea() {
        val tiny = RectF(100f, 200f, 110f, 205f)
        val point = resolveTaskSwitcherCursorPoint(
            anchorX = 105f,
            anchorY = 202f,
            fingerDeltaX = 100f,
            fingerDeltaY = 100f,
            scale = 2f,
            panelRect = tiny,
            inset = 14f,
            outsideAllowance = 0f,
        )
        assertEquals(tiny.centerX(), point.x, 0.01f)
        assertEquals(tiny.centerY(), point.y, 0.01f)
    }

    @Test
    fun clampPoint_allowsUpTo20DpOutsidePanel() {
        val inside = clampTaskSwitcherCursorPoint(200f, 300f, panel, outsideAllowance = 20f)
        assertEquals(200f, inside.x, 0.01f)
        assertEquals(300f, inside.y, 0.01f)

        val outside = clampTaskSwitcherCursorPoint(-50f, 900f, panel, outsideAllowance = 20f)
        assertEquals(panel.left - 20f, outside.x, 0.01f)
        assertEquals(panel.bottom + 20f, outside.y, 0.01f)
    }

    @Test
    fun classifyOutside_leftPanel_closeOnLeftHideOnOtherSides() {
        assertEquals(
            TaskSwitcherCursorOutsideZone.NONE,
            classifyTaskSwitcherCursorOutside(200f, 300f, panel, PanelSide.LEFT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            classifyTaskSwitcherCursorOutside(panel.left - 5f, 300f, panel, PanelSide.LEFT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(panel.right + 5f, 300f, panel, PanelSide.LEFT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(200f, panel.top - 5f, panel, PanelSide.LEFT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(200f, panel.bottom + 5f, panel, PanelSide.LEFT),
        )
        // 角落优先归入收起面板区。
        assertEquals(
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            classifyTaskSwitcherCursorOutside(panel.left - 5f, panel.bottom + 5f, panel, PanelSide.LEFT),
        )
    }

    @Test
    fun classifyOutside_rightPanel_isMirrored() {
        assertEquals(
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            classifyTaskSwitcherCursorOutside(panel.right + 5f, 300f, panel, PanelSide.RIGHT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            classifyTaskSwitcherCursorOutside(panel.right + 5f, panel.top - 5f, panel, PanelSide.RIGHT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(panel.left - 5f, 300f, panel, PanelSide.RIGHT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(200f, panel.top - 5f, panel, PanelSide.RIGHT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR,
            classifyTaskSwitcherCursorOutside(200f, panel.bottom + 5f, panel, PanelSide.RIGHT),
        )
        assertEquals(
            TaskSwitcherCursorOutsideZone.NONE,
            classifyTaskSwitcherCursorOutside(200f, 300f, panel, PanelSide.RIGHT),
        )
    }

    @Test
    fun triggerPoint_mapsRawFingerPositionToLocalAndClampsIntoPanel() {
        // 视图在屏幕上的偏移 (0, 100)：raw (260, 460) → local (260, 360)，落在面板内。
        val inside = resolveTaskSwitcherCursorTriggerPoint(
            rawX = 260f,
            rawY = 460f,
            viewLocationX = 0f,
            viewLocationY = 100f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(260f, inside.x, 0.01f)
        assertEquals(360f, inside.y, 0.01f)

        // 触发点在屏幕左缘（面板左侧外）：夹到面板左边外 20dp，纵向保持手指高度。
        val edge = resolveTaskSwitcherCursorTriggerPoint(
            rawX = 10f,
            rawY = 500f,
            viewLocationX = 0f,
            viewLocationY = 100f,
            panelRect = panel,
            outsideAllowance = 20f,
        )
        assertEquals(panel.left - 20f, edge.x, 0.01f)
        assertEquals(400f, edge.y, 0.01f)
    }
    @Test
    fun armedAtStart_falseWhenCursorStartsOutsidePanel_untilItEntersPanel() {
        // 从左侧手势栏呼出：初始光标落在面板左边缘外的收起面板区，先不计时。
        val leftTrigger = panel.left - 5f
        assertFalse(
            isTaskSwitcherCursorArmedAtStart(leftTrigger, 300f, panel, PanelSide.LEFT),
        )
        // 光标首次进入面板内后启用。
        assertTrue(
            advanceTaskSwitcherCursorArmed(
                armed = false,
                zone = TaskSwitcherCursorOutsideZone.NONE,
            ),
        )
        // 启用后再滑回触发侧外缘，保持启用并开始计时。
        assertTrue(
            advanceTaskSwitcherCursorArmed(
                armed = true,
                zone = TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            ),
        )
        // 未启用前即使位于边缘区也不启用。
        assertFalse(
            advanceTaskSwitcherCursorArmed(
                armed = false,
                zone = TaskSwitcherCursorOutsideZone.CLOSE_PANEL,
            ),
        )
        // 初始落在其他外侧（隐藏光标区）同样先不计时。
        assertFalse(
            isTaskSwitcherCursorArmedAtStart(panel.right + 5f, 300f, panel, PanelSide.LEFT),
        )
        // 初始就在面板内（如立即触发后点按面板）：立即启用。
        assertTrue(
            isTaskSwitcherCursorArmedAtStart(250f, 300f, panel, PanelSide.LEFT),
        )
    }
}