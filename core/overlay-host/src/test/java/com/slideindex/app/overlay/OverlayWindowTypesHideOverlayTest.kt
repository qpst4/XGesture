package com.slideindex.app.overlay

import android.view.Gravity
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class OverlayWindowTypesHideOverlayTest {

    @Before
    fun setUp() {
        OverlayWindowTypes.clearHideOverlayCacheForTest()
        OverlayWindowTypes.clearOplusDetectorCacheForTest()
    }

    @Test
    fun returnsFalseForNullBlankAndSelfPackage() {
        var calls = 0
        val check: (String) -> Boolean = {
            calls++
            true
        }

        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays(null, "com.slideindex.app", check))
        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("", "com.slideindex.app", check))
        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("   ", "com.slideindex.app", check))
        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("com.slideindex.app", "com.slideindex.app", check))
        assertEquals(0, calls)
    }

    @Test
    fun returnsTrueAndCachesPermissionGrant() {
        var calls = 0
        val check: (String) -> Boolean = {
            calls++
            true
        }

        assertTrue(OverlayWindowTypes.packageHidesApplicationOverlays("com.robinhood.android", "com.slideindex.app", check))
        assertTrue(OverlayWindowTypes.packageHidesApplicationOverlays("com.robinhood.android", "com.slideindex.app", check))
        assertEquals(1, calls)
    }

    @Test
    fun returnsFalseAndCachesPermissionDenial() {
        var calls = 0
        val check: (String) -> Boolean = {
            calls++
            false
        }

        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("com.example.normal", "com.slideindex.app", check))
        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("com.example.normal", "com.slideindex.app", check))
        assertEquals(1, calls)
    }

    @Test
    fun failedPermissionLookupIsRetriedRatherThanCached() {
        var calls = 0
        val check: (String) -> Boolean = {
            calls++
            if (calls == 1) throw SecurityException("transient lookup failure")
            true
        }

        assertFalse(OverlayWindowTypes.packageHidesApplicationOverlays("com.example.protected", "self", check))
        assertTrue(OverlayWindowTypes.packageHidesApplicationOverlays("com.example.protected", "self", check))
        assertTrue(OverlayWindowTypes.packageHidesApplicationOverlays("com.example.protected", "self", check))
        assertEquals(2, calls)
    }

    @Test
    fun detectsOplusAntiFraudDetectorByPackageOnApi35AndAbove() {
        assertTrue(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 35,
                isPackageInstalled = { it == "com.oplus.safecenter" },
                fallbackBrandCheck = { false },
            ),
        )
        assertTrue(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 36,
                isPackageInstalled = { it == "com.coloros.safecenter" },
                fallbackBrandCheck = { false },
            ),
        )
        assertFalse(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 36,
                isPackageInstalled = { false },
                fallbackBrandCheck = { true },
            ),
        )
        assertTrue(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 36,
                isPackageInstalled = { null },
                fallbackBrandCheck = { true },
            ),
        )
        assertFalse(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 36,
                isPackageInstalled = { null },
                fallbackBrandCheck = { false },
            ),
        )
        assertFalse(
            OverlayWindowTypes.hasOplusAntiFraudDetector(
                sdkInt = 34,
                isPackageInstalled = { true },
                fallbackBrandCheck = { true },
            ),
        )
    }

    @Test
    fun detectsOplusAntiFraudRomsOnApi35AndAbove() {
        assertTrue(OverlayWindowTypes.isOplusAntiFraudRom("OPPO", "OPPO", 35))
        assertTrue(OverlayWindowTypes.isOplusAntiFraudRom("OnePlus", "OnePlus", 36))
        assertTrue(OverlayWindowTypes.isOplusAntiFraudRom("realme", "realme", 37))
        assertTrue(OverlayWindowTypes.isOplusAntiFraudRom("oplus", "oppo", 35))
        assertFalse(OverlayWindowTypes.isOplusAntiFraudRom("OPPO", "OPPO", 34))
        assertFalse(OverlayWindowTypes.isOplusAntiFraudRom("Google", "google", 36))
        assertFalse(OverlayWindowTypes.isOplusAntiFraudRom("samsung", "samsung", 36))
    }

    @Test
    fun clampsAlphaOnlyForFullScreenA11yAndInteractiveAppOverlaysOnOplusRom() {
        val a11yParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            0,
        ).apply {
            alpha = 1.0f
            gravity = 0
        }

        assertTrue(
            OverlayWindowTypes.sanitizeOplusAntiFraudParams(
                params = a11yParams,
                displayWidthPx = 1140,
                displayHeightPx = 2616,
                isOplusRom = true,
            ),
        )
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, a11yParams.width)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, a11yParams.height)
        assertEquals(0, a11yParams.gravity)
        assertEquals(0.94f, a11yParams.alpha, 0.0001f)
        // Calling a second time when alpha is already <= 0.94f is a no-op.
        assertFalse(
            OverlayWindowTypes.sanitizeOplusAntiFraudParams(
                params = a11yParams,
                displayWidthPx = 1140,
                displayHeightPx = 2616,
                isOplusRom = true,
            ),
        )

        val interactiveAppOverlay = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            0,
        ).apply {
            alpha = 1.0f
            gravity = Gravity.TOP or Gravity.START
        }
        assertTrue(
            OverlayWindowTypes.sanitizeOplusAntiFraudParams(
                params = interactiveAppOverlay,
                displayWidthPx = 1140,
                displayHeightPx = 2616,
                isOplusRom = true,
            ),
        )
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, interactiveAppOverlay.width)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, interactiveAppOverlay.height)
        assertEquals(Gravity.TOP or Gravity.START, interactiveAppOverlay.gravity)
        assertEquals(0.94f, interactiveAppOverlay.alpha, 0.0001f)
    }

    @Test
    fun leavesSmallOverlaysAndNonOplusUntouched() {
        val smallStrip = WindowManager.LayoutParams(
            55,
            1364,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            0,
        ).apply { alpha = 1.0f }
        assertFalse(OverlayWindowTypes.sanitizeOplusAntiFraudParams(smallStrip, 1140, 2616, isOplusRom = true))
        assertEquals(1364, smallStrip.height)
        assertEquals(1.0f, smallStrip.alpha, 0.0001f)

        val nonOplusA11y = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            0,
        ).apply { alpha = 1.0f }
        assertFalse(OverlayWindowTypes.sanitizeOplusAntiFraudParams(nonOplusA11y, 1140, 2616, isOplusRom = false))
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, nonOplusA11y.height)
        assertEquals(1.0f, nonOplusA11y.alpha, 0.0001f)
    }
}
