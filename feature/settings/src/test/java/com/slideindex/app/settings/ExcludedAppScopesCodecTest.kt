package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludedAppScopesCodecTest {
    @Test
    fun roundTripsScopesMap() {
        val input = mapOf(
            "com.example.one" to ExcludedAppScopes(true, false, true, false, true, true),
            "com.example.two" to ExcludedAppScopes(false, true, false, true, false, false),
        )
        val encoded = ExcludedAppScopesCodec.encode(input)
        assertEquals(input, ExcludedAppScopesCodec.decode(encoded))
    }

    @Test
    fun legacyEntryWithoutDockFlagDoesNotSuppressDock() {
        val decoded = ExcludedAppScopesCodec.decode(setOf("com.legacy|1,0,1,1,0"))
        val scopes = decoded.getValue("com.legacy")

        assertEquals(
            ExcludedAppScopes(
                suppressTriggers = true,
                suppressCornerWheel = false,
                suppressFloatBall = true,
                suppressMultiTouch = true,
                suppressPhysicalKey = false,
                suppressDock = false,
            ),
            scopes,
        )
    }

    @Test
    fun dockOnlyScopeCountsAsConfigured() {
        val dockOnly = ExcludedAppScopes(
            suppressTriggers = false,
            suppressCornerWheel = false,
            suppressFloatBall = false,
            suppressMultiTouch = false,
            suppressPhysicalKey = false,
            suppressDock = true,
        )

        assertTrue(dockOnly.hasAny())
    }

    @Test
    fun ignoresInvalidEntries() {
        val decoded = ExcludedAppScopesCodec.decode(
            setOf(
                "com.valid|1,0,1",
                "invalid",
                "|1,0,1",
            ),
        )
        assertEquals(1, decoded.size)
        assertTrue(decoded.containsKey("com.valid"))
    }
}
