package com.slideindex.app.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ExcludedAppScopesSnapshotCompatibilityTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun legacyFiveFlagEntryDoesNotSuppressDock() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.EXCLUDED_APP_SCOPES to setOf("com.legacy|1,0,1,0,1"),
        )

        val scopes = SettingsSnapshotReader.read(prefs, context)
            .excludedAppScopes
            .getValue("com.legacy")

        assertTrue(scopes.suppressTriggers)
        assertFalse(scopes.suppressDock)
    }

    @Test
    fun legacyDefaultScopesStringWithoutDockFlagDoesNotSuppressDock() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES to "1,1,1,1",
            SettingsPreferenceKeys.EXCLUDED_TRIGGER_APP_PACKAGES to setOf("com.legacy"),
        )

        val scopes = SettingsSnapshotReader.read(prefs, context)
            .excludedAppScopes
            .getValue("com.legacy")

        assertTrue(scopes.suppressTriggers)
        assertTrue(scopes.suppressMultiTouch)
        assertTrue(scopes.suppressPhysicalKey)
        assertFalse(scopes.suppressDock)
    }

    @Test
    fun legacyPackageListWithoutDefaultsDoesNotSuppressDock() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.EXCLUDED_TRIGGER_APP_PACKAGES to setOf("com.legacy"),
        )

        val scopes = SettingsSnapshotReader.read(prefs, context)
            .excludedAppScopes
            .getValue("com.legacy")

        assertTrue(scopes.suppressTriggers)
        assertFalse(scopes.suppressDock)
    }
}
