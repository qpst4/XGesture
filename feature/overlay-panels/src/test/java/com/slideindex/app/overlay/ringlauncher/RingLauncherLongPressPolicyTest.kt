package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.launcher.QuickLauncherItemType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingLauncherLongPressPolicyTest {

    @Test
    fun onlyAppsAndShortcutsHaveLongPressWindowModes() {
        assertTrue(ringLauncherLongPressLaunchEligible(QuickLauncherItemType.APP))
        assertTrue(ringLauncherLongPressLaunchEligible(QuickLauncherItemType.SHORTCUT))
        assertFalse(ringLauncherLongPressLaunchEligible(QuickLauncherItemType.ACTION))
        assertFalse(ringLauncherLongPressLaunchEligible(QuickLauncherItemType.WIDGET))
        assertFalse(ringLauncherLongPressLaunchEligible(QuickLauncherItemType.FOLDER))
    }
}
