package com.slideindex.app.ui

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.QuickWheelIconSource
import com.slideindex.app.settings.QuickWheelLaunchMode
import com.slideindex.app.settings.QuickWheelSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 容器编辑页动作选择与「打开方式」选项门控的纯逻辑回归。 */
class QuickWheelSlotEditorActionTest {

    @Test
    fun pickingTapAction_keepsExistingLaunchModes() {
        val original = QuickWheelSlot(
            tapAction = GestureAction.LaunchApp("com.example.old"),
            tapLaunchMode = QuickWheelLaunchMode.FULLSCREEN,
            longPressAction = GestureAction.Back,
            longPressLaunchMode = QuickWheelLaunchMode.FREE_WINDOW,
            name = "自定义名称",
            iconSource = QuickWheelIconSource.APP_ICON,
            iconValue = "com.example.old",
        )

        val updated = original.withPickedAction(
            action = GestureAction.LaunchApp("com.example.new"),
            target = QuickWheelSlotActionTarget.TAP,
            previousLabel = "旧动作",
            newLabel = "新应用",
            newIconSource = QuickWheelIconSource.APP_ICON,
            newIconValue = "com.example.new",
        )

        assertEquals(GestureAction.LaunchApp("com.example.new"), updated.tapAction)
        assertEquals("com.example.new", updated.iconValue)
        assertEquals(QuickWheelLaunchMode.FULLSCREEN, updated.tapLaunchMode)
        assertEquals(QuickWheelLaunchMode.FREE_WINDOW, updated.longPressLaunchMode)
        assertEquals("自定义名称", updated.name)
    }

    @Test
    fun pickingTapAction_whenLongPressEmpty_fillsActionButKeepsModes() {
        val original = QuickWheelSlot(
            tapAction = GestureAction.LaunchApp("com.example.old"),
            tapLaunchMode = QuickWheelLaunchMode.FULLSCREEN,
            longPressAction = GestureAction.None,
            longPressLaunchMode = QuickWheelLaunchMode.INHERIT,
        )

        val updated = original.withPickedAction(
            action = GestureAction.LaunchApp("com.example.new"),
            target = QuickWheelSlotActionTarget.TAP,
            previousLabel = "旧动作",
            newLabel = "新应用",
            newIconSource = QuickWheelIconSource.APP_ICON,
            newIconValue = "com.example.new",
        )

        assertEquals(updated.tapAction, updated.longPressAction)
        assertEquals(QuickWheelLaunchMode.FULLSCREEN, updated.tapLaunchMode)
        assertEquals(QuickWheelLaunchMode.INHERIT, updated.longPressLaunchMode)
    }

    @Test
    fun pickingLongPressAction_onlyChangesLongPressAction() {
        val original = QuickWheelSlot(
            tapAction = GestureAction.LaunchApp("com.example.app"),
            tapLaunchMode = QuickWheelLaunchMode.FULLSCREEN,
            longPressAction = GestureAction.Back,
            longPressLaunchMode = QuickWheelLaunchMode.FREE_WINDOW,
            name = "自定义名称",
            iconSource = QuickWheelIconSource.APP_ICON,
            iconValue = "com.example.app",
        )

        val updated = original.withPickedAction(
            action = GestureAction.Home,
            target = QuickWheelSlotActionTarget.LONG,
            previousLabel = "返回",
            newLabel = "主屏幕",
            newIconSource = QuickWheelIconSource.NONE,
            newIconValue = "",
        )

        assertEquals(original.copy(longPressAction = GestureAction.Home), updated)
    }

    @Test
    fun freeWindowOff_keepsOnlyInheritSelectable() {
        assertTrue(
            quickWheelLaunchModeOptionEnabled(
                QuickWheelLaunchMode.INHERIT,
                launchesSomething = true,
                freeWindowEnabled = false,
            ),
        )
        assertFalse(
            quickWheelLaunchModeOptionEnabled(
                QuickWheelLaunchMode.FULLSCREEN,
                launchesSomething = true,
                freeWindowEnabled = false,
            ),
        )
        assertFalse(
            quickWheelLaunchModeOptionEnabled(
                QuickWheelLaunchMode.FREE_WINDOW,
                launchesSomething = true,
                freeWindowEnabled = false,
            ),
        )
    }

    @Test
    fun freeWindowOn_enablesAllModes_forLaunchingAction() {
        QuickWheelLaunchMode.entries.forEach { option ->
            assertTrue(
                "$option",
                quickWheelLaunchModeOptionEnabled(
                    option,
                    launchesSomething = true,
                    freeWindowEnabled = true,
                ),
            )
        }
    }

    @Test
    fun nonLaunchingAction_disablesAllModes() {
        QuickWheelLaunchMode.entries.forEach { option ->
            assertFalse(
                "$option",
                quickWheelLaunchModeOptionEnabled(
                    option,
                    launchesSomething = false,
                    freeWindowEnabled = true,
                ),
            )
        }
    }
}
