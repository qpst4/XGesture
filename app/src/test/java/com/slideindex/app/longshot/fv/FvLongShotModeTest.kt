package com.slideindex.app.longshot.fv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** FV's mode resolution rules: accessibility gates the semi-automatic mode, horizontal kills both. */
class FvLongShotModeTest {

    @Test
    fun noAutomaticPreferenceStaysManual() {
        val resolved = FvLongShotMode.resolve(
            prefs = FvLongShotPrefs(),
            accessibilityAvailable = true,
            vertical = true,
            smartStitchStored = null,
        )

        assertEquals(FvLongShotMode.MANUAL, resolved.mode)
        assertFalse(resolved.semiAuto)
        assertFalse(resolved.smartStitch)
    }

    @Test
    fun semiAutomaticNeedsAccessibility() {
        val prefs = FvLongShotPrefs(autoScroll = true)

        val withoutAccessibility = FvLongShotMode.resolve(prefs, false, vertical = true, smartStitchStored = null)
        assertEquals(FvLongShotMode.MANUAL, withoutAccessibility.mode)
        assertFalse(withoutAccessibility.semiAuto)

        val withAccessibility = FvLongShotMode.resolve(prefs, true, vertical = true, smartStitchStored = null)
        assertEquals(FvLongShotMode.SEMI_AUTO, withAccessibility.mode)
        assertTrue(withAccessibility.semiAuto)
        // FV turns smart stitching on whenever an automatic mode is on.
        assertTrue(withAccessibility.smartStitch)
    }

    @Test
    fun fullAutomaticWinsOverSemiAutomatic() {
        val resolved = FvLongShotMode.resolve(
            prefs = FvLongShotPrefs(autoScroll = true, autoCapture = true),
            accessibilityAvailable = true,
            vertical = true,
            smartStitchStored = null,
        )

        assertEquals(FvLongShotMode.FULL_AUTO, resolved.mode)
        assertTrue(resolved.fullAuto)
    }

    @Test
    fun explicitSmartStitchingPreferenceWins() {
        val on = FvLongShotMode.resolve(
            prefs = FvLongShotPrefs(),
            accessibilityAvailable = true,
            vertical = true,
            smartStitchStored = true,
        )
        assertTrue(on.smartStitch)

        val off = FvLongShotMode.resolve(
            prefs = FvLongShotPrefs(autoCapture = true),
            accessibilityAvailable = true,
            vertical = true,
            smartStitchStored = false,
        )
        assertFalse(off.smartStitch)
    }

    @Test
    fun horizontalStitchDisablesEveryAutomaticBehaviour() {
        val resolved = FvLongShotMode.resolve(
            prefs = FvLongShotPrefs(vertical = false, autoScroll = true, autoCapture = true),
            accessibilityAvailable = true,
            vertical = false,
            smartStitchStored = true,
        )

        assertEquals(FvLongShotMode.MANUAL, resolved.mode)
        assertFalse(resolved.semiAuto)
        assertFalse(resolved.fullAuto)
        assertFalse(resolved.smartStitch)
    }
}
