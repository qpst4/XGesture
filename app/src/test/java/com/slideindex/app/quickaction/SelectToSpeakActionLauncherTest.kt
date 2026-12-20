package com.slideindex.app.quickaction

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectToSpeakActionLauncherTest {

    @Test
    fun entryTargetsTheSelectToSpeakOverlayActivity() {
        assertEquals("com.google.android.marvin.talkback", SelectToSpeakActionLauncher.PACKAGE_NAME)
        assertEquals(
            "com.google.android.accessibility.selecttospeak.activities.ShowOverlayActivity",
            SelectToSpeakActionLauncher.SHOW_OVERLAY_ACTIVITY,
        )
    }
}
