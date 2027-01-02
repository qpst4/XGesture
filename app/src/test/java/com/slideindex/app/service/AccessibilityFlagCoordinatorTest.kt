package com.slideindex.app.service

import android.accessibilityservice.AccessibilityServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AccessibilityFlagCoordinatorTest {

    @Test
    fun idleFlagsExcludeDeepScanAndKeyFilter() {
        val flags = AccessibilityFlagCoordinator.computeDesiredFlags(
            nowUptimeMs = 10_000L,
            keyFilter = false,
            hasActiveHolders = false,
            leaseUntilMs = 0L,
        )
        assertEquals(AccessibilityFlagCoordinator.BASE_FLAGS, flags)
        assertFalse((flags and AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS) != 0)
        assertFalse((flags and AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS) != 0)
        assertFalse((flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0)
    }

    @Test
    fun keyFilterAndActiveLeaseEnableCorrespondingFlags() {
        val flags = AccessibilityFlagCoordinator.computeDesiredFlags(
            nowUptimeMs = 10_000L,
            keyFilter = true,
            hasActiveHolders = false,
            leaseUntilMs = 15_000L,
        )
        assertTrue((flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0)
        assertTrue((flags and AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS) != 0)
        assertTrue((flags and AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS) != 0)
    }

    @Test
    fun expiredLeaseDropsDeepScanUnlessHolderPresent() {
        val expired = AccessibilityFlagCoordinator.computeDesiredFlags(
            nowUptimeMs = 16_000L,
            keyFilter = false,
            hasActiveHolders = false,
            leaseUntilMs = 15_000L,
        )
        assertFalse((expired and AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS) != 0)

        val held = AccessibilityFlagCoordinator.computeDesiredFlags(
            nowUptimeMs = 16_000L,
            keyFilter = false,
            hasActiveHolders = true,
            leaseUntilMs = 15_000L,
        )
        assertTrue((held and AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS) != 0)
    }
}
