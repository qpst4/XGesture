package com.slideindex.app.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 手写检索条按钮位置：水平 0 = 左、1 = 右（左手基准）；垂直 0 = 下、1 = 上。
 */
class FvRingLauncherSearchButtonPositionTest {

    @Test
    fun defaults_areLeftBottomOrigin() {
        val read = FvRingLauncherSettings.fromPreferences(
            mutablePreferencesOf(),
            FvRingLauncherAxis.VERTICAL,
        )
        assertEquals(0f, read.searchButtonsHorizontalFraction, 0.0001f)
        assertEquals(0.2f, read.searchButtonsVerticalFraction, 0.0001f)
    }

    @Test
    fun writeAxis_roundTripsNewPosition() {
        val prefs = mutablePreferencesOf()
        FvRingLauncherSettings.writeAxis(
            prefs,
            FvRingLauncherAxis.VERTICAL,
            FvRingLauncherSettings(
                searchButtonsHorizontalFraction = 0.25f,
                searchButtonsVerticalFraction = 0.75f,
            ),
        )

        val read = FvRingLauncherSettings.fromPreferences(prefs, FvRingLauncherAxis.VERTICAL)
        assertEquals(0.25f, read.searchButtonsHorizontalFraction, 0.0001f)
        assertEquals(0.75f, read.searchButtonsVerticalFraction, 0.0001f)
    }

    @Test
    fun legacySideAndOffsets_convertToNewCoordinates() {
        // 旧版：距离从手侧边缘起，垂直比例自顶向下（旧默认 0.8）。
        val leftPrefs = mutablePreferencesOf()
        leftPrefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE] = 0
        leftPrefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X] = 0.25f
        leftPrefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_Y] = 0.8f

        val leftRead = FvRingLauncherSettings.fromPreferences(leftPrefs, FvRingLauncherAxis.VERTICAL)
        assertEquals(0.25f, leftRead.searchButtonsHorizontalFraction, 0.0001f)
        assertEquals(0.2f, leftRead.searchButtonsVerticalFraction, 0.0001f)

        val rightPrefs = mutablePreferencesOf()
        rightPrefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE] = 1
        rightPrefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X] = 0.3f

        val rightRead = FvRingLauncherSettings.fromPreferences(rightPrefs, FvRingLauncherAxis.VERTICAL)
        assertEquals(0.3f, rightRead.searchButtonsHorizontalFraction, 0.0001f)
    }

    @Test
    fun newPositionWinsOverLegacyValues() {
        val prefs = mutablePreferencesOf()
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE] = 0
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X] = 0.2f
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_Y] = 0.9f
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_POSITION_X] = 0.4f
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_POSITION_Y] = 0.6f

        val read = FvRingLauncherSettings.fromPreferences(prefs, FvRingLauncherAxis.VERTICAL)
        assertEquals(0.4f, read.searchButtonsHorizontalFraction, 0.0001f)
        assertEquals(0.6f, read.searchButtonsVerticalFraction, 0.0001f)
    }

    @Test
    fun writeAxis_cleansLegacyPositionKeys() {
        val prefs = mutablePreferencesOf()
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE] = 1
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X] = 0.2f
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_Y] = 0.8f

        FvRingLauncherSettings.writeAxis(
            prefs,
            FvRingLauncherAxis.VERTICAL,
            FvRingLauncherSettings(
                searchButtonsHorizontalFraction = 0.1f,
                searchButtonsVerticalFraction = 0.3f,
            ),
        )

        assertNull(prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE])
        assertNull(prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X])
        assertNull(prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_Y])
    }
}
