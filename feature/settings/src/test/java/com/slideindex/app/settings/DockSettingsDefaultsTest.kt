package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockSettingsDefaultsTest {

    @Test
    fun defaults_matchProductDecision() {
        val config = DockConfig()
        assertEquals(DockThemeMode.PATTERN, config.themeMode)
        assertEquals(
            DockConfig.PATTERN_PREFIX + DockConfig.DEFAULT_BACKGROUND_PATTERN,
            config.backgroundColor,
        )
        assertTrue(config.showPinnedActions)
        assertEquals(DockConfig.DEFAULT_MAX_PINNED_ITEMS, config.maxPinnedItems)
        assertTrue(config.showRecentApps)
        assertEquals(DockConfig.DEFAULT_MAX_RECENT_APPS, config.maxRecentApps)
        assertTrue(config.showStatusBar)
        assertTrue(config.showToolbar)
        assertTrue(config.appLongPressMenuEnabled)
        assertFalse(config.collapseOnOutsideTouch)
    }
}
