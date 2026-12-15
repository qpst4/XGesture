package com.slideindex.app.ui.icon

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppIconThemeTest {

    @Test
    fun defaultSelectedThemeIsArm() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(AppIconTheme.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        assertEquals(AppIconTheme.ARM, AppIconTheme.getSelected(context))
    }

    @Test
    fun defaultAndLimeUseTheirExpectedEntries() {
        assertEquals("MainActivity", AppIconTheme.ARM.componentSimpleName)
        assertEquals("MainActivityLime", AppIconTheme.LIME.componentSimpleName)
        assertEquals(AppIconTheme.ARM, AppIconTheme.fromId(999))
    }
}
