package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CircleToSearchSettingsTest {
    @Test
    fun normalizeDelay_roundsToFiftyMsAndClamps() {
        assertEquals(0L, CircleToSearchSettings.normalizeDelay(-1L))
        assertEquals(50L, CircleToSearchSettings.normalizeDelay(26L))
        assertEquals(2000L, CircleToSearchSettings.normalizeDelay(9999L))
        assertEquals(400L, CircleToSearchSettings.normalizeDelay(400L))
    }

    @Test
    fun triggerService_fromOrdinalRejectsUnknownValues() {
        assertEquals(CircleToSearchTriggerService.VIS, CircleToSearchTriggerService.fromOrdinal(0))
        assertNull(CircleToSearchTriggerService.fromOrdinal(99))
        assertNull(CircleToSearchTriggerService.fromOrdinal(null))
    }
}
