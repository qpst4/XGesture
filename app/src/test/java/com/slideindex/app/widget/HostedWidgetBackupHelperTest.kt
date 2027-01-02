package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HostedWidgetBackupHelperTest {

    @Test
    fun roundTripManifestJsonPreservesFields() {
        val input = listOf(
            HostedWidgetBackupHelper.ManifestEntry(
                pageId = 3L,
                oldWidgetId = 42,
                packageName = "com.example.clock",
                className = "com.example.clock.ClockWidgetProvider",
                label = "Clock",
                spanX = 4,
                spanY = 2,
            ),
        )
        val encoded = HostedWidgetBackupHelper.encodeManifestEntries(input)
        val decoded = HostedWidgetBackupHelper.parseManifestJson(encoded)
        assertEquals(input, decoded)
    }

    @Test
    fun parseBlankOrMalformedJsonReturnsEmpty() {
        assertTrue(HostedWidgetBackupHelper.parseManifestJson("").isEmpty())
        assertTrue(HostedWidgetBackupHelper.parseManifestJson("{bad json").isEmpty())
    }
}
