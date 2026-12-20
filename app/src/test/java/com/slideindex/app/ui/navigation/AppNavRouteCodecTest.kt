package com.slideindex.app.ui.navigation

import com.slideindex.app.ui.search.SettingsSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class AppNavRouteCodecTest {

    @Test
    fun everyIndexedSettingsPageCanBeEncodedAndDecoded() {
        SettingsSearchIndex.pages.forEach { page ->
            val encoded = AppNavRouteCodec.encode(page.key)
            assertEquals(page.key, AppNavRouteCodec.decode(encoded))
        }
    }

    @Test
    fun nonSettingsKeysRoundTripAsWell() {
        val keys = listOf(
            AppNavKey.CompositePresetEditor("preset-1"),
            AppNavKey.ActivityShortcutEdit("shortcut-1"),
            AppNavKey.MacroEdit("macro-1"),
        )
        keys.forEach { key ->
            assertEquals(key, AppNavRouteCodec.decode(AppNavRouteCodec.encode(key)))
        }
    }
}
