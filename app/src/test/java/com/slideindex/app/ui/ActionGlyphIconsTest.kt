package com.slideindex.app.ui

import com.slideindex.app.gesture.GestureActionType
import org.junit.Assert.assertNotNull
import org.junit.Test

class ActionGlyphIconsTest {
    @Test fun replacedActionIconsParseForBothIconVariants() {
        val replaced = listOf(
            GestureActionType.SCREENSHOT,
            GestureActionType.FULLSCREEN_SCREENSHOT_PICK,
            GestureActionType.SCREEN_SEARCH,
            GestureActionType.OPEN_VOLUME_PANEL,
            GestureActionType.OPEN_VOLUME_SLIDER,
            GestureActionType.CURRENT_APP_INFO,
            GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR,
            GestureActionType.SMART_SCREENSHOT,
            GestureActionType.INJECT_TEXT,
        )
        for (type in replaced) {
            val outlined = gestureActionTypeOutlinedIcon(type)
            val thin = gestureActionTypeThinIcon(type)
            assertNotNull("outlined $type", outlined)
            assertNotNull("thin $type", thin)
        }
    }
}
