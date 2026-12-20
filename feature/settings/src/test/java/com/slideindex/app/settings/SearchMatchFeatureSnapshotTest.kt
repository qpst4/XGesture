package com.slideindex.app.settings

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 搜索匹配特性的落盘 / 读取 / 浮层投影链路。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SearchMatchFeatureSnapshotTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun freshInstall_defaultsToFollowApp() {
        val settings = SettingsSnapshotReader.read(emptyPreferences(), context)
        assertEquals(SearchMatchFeature.FOLLOW_APP, settings.searchMatchFeature)
    }

    @Test
    fun storedFeature_isReadBack() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.SEARCH_MATCH_FEATURE to SearchMatchFeature.SIMPLIFIED_CHINESE.name,
        )
        val settings = SettingsSnapshotReader.read(prefs, context)
        assertEquals(SearchMatchFeature.SIMPLIFIED_CHINESE, settings.searchMatchFeature)
    }

    @Test
    fun unknownStoredFeature_fallsBackToFollowApp() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.SEARCH_MATCH_FEATURE to "LEGACY_FEATURE",
        )
        val settings = SettingsSnapshotReader.read(prefs, context)
        assertEquals(SearchMatchFeature.FOLLOW_APP, settings.searchMatchFeature)
    }

    @Test
    fun overlayRoundTrip_keepsFeature() {
        val app = AppSettings(
            searchPanel = SearchPanelSettings(
                searchMatchFeature = SearchMatchFeature.SIMPLIFIED_CHINESE,
            ),
        )
        val overlay = OverlaySettings.from(app)
        assertEquals(SearchMatchFeature.SIMPLIFIED_CHINESE, overlay.searchMatchFeature)
        assertEquals(
            SearchMatchFeature.SIMPLIFIED_CHINESE,
            overlay.toMinimalAppSettings().searchMatchFeature,
        )
    }
}
