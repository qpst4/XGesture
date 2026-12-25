package com.slideindex.app.overlay.quickwheel

import com.slideindex.app.gesture.QuickWheelAnchorMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 轮盘圆心锚点选择：三档语义与「非手势入口取不到几何」时的回退链。 */
class QuickWheelAnchorTest {

    private fun anchor(
        mode: QuickWheelAnchorMode,
        touchDown: Pair<Float?, Float?> = null to null,
        center: Pair<Float?, Float?> = null to null,
        screen: Pair<Float, Float> = 1080f to 2400f,
    ) = resolveWheelAnchor(
        mode = mode,
        triggerX = 900f,
        triggerY = 1800f,
        touchDownX = touchDown.first,
        touchDownY = touchDown.second,
        triggerCenterX = center.first,
        triggerCenterY = center.second,
        screenWidthPx = screen.first,
        screenHeightPx = screen.second,
    )

    @Test
    fun touchDown_usesDownPoint_andFallsBackToTrigger() {
        assertEquals(10f to 700f, anchor(QuickWheelAnchorMode.TOUCH_DOWN, touchDown = 10f to 700f))
        // 外部调用 / 快捷方式：没有按下点。
        assertEquals(900f to 1800f, anchor(QuickWheelAnchorMode.TOUCH_DOWN))
    }

    @Test
    fun followFinger_ignoresDownPointAndCenter() {
        assertEquals(
            900f to 1800f,
            anchor(
                QuickWheelAnchorMode.FOLLOW_FINGER,
                touchDown = 10f to 700f,
                center = 12f to 800f,
            ),
        )
    }

    @Test
    fun triggerCenter_isIndependentOfDownPointAndTrigger() {
        // 同一触钮内换按下点、换滑动距离，圆心始终是条带中心。
        listOf(10f to 300f, 14f to 1200f, 8f to 2000f).forEach { down ->
            assertEquals(
                12f to 800f,
                anchor(QuickWheelAnchorMode.TRIGGER_CENTER, touchDown = down, center = 12f to 800f),
            )
        }
    }

    @Test
    fun triggerCenter_fallsBackWhenGeometryMissing() {
        // 非手势入口：无条带中心但有按下点 → 退回按下点。
        assertEquals(
            10f to 700f,
            anchor(QuickWheelAnchorMode.TRIGGER_CENTER, touchDown = 10f to 700f),
        )
        // 两者都没有 → 退回触发点。
        assertEquals(900f to 1800f, anchor(QuickWheelAnchorMode.TRIGGER_CENTER))
    }

    @Test
    fun anchor_isClampedToScreen() {
        assertEquals(
            1080f to 0f,
            anchor(QuickWheelAnchorMode.TRIGGER_CENTER, center = 2000f to -50f),
        )
        assertEquals(
            1080f to 2400f,
            anchor(QuickWheelAnchorMode.TRIGGER_CENTER, center = 2000f to 9999f),
        )
    }
}
