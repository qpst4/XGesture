package com.slideindex.app.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioAppDiscoveryTest {

    @Test
    fun mergeKeepsLiveFirstThenMediaThenConfigured() {
        val merged = AudioAppDiscovery.mergePackages(
            activePackages = listOf("com.b", "com.a", "com.b"),
            discoveredPackages = listOf("com.d", "com.c", "com.a", "com.ignored"),
            configuredPackages = listOf("com.e", "com.c", "com.ignored2"),
            ignored = setOf("com.ignored", "com.ignored2"),
        )

        assertEquals(
            listOf("com.b", "com.a", "com.c", "com.d", "com.e"),
            merged,
        )
    }

    @Test
    fun mergeDropsBlankAndIgnoredPackagesFromEverySource() {
        val merged = AudioAppDiscovery.mergePackages(
            activePackages = listOf("", "android", "com.live"),
            discoveredPackages = listOf("com.android.systemui", "com.session"),
            configuredPackages = listOf("com.slideindex.app", "com.saved"),
            ignored = setOf(
                "android",
                "com.android.systemui",
                "com.slideindex.app",
            ),
        )

        assertEquals(listOf("com.live", "com.session", "com.saved"), merged)
    }
}
