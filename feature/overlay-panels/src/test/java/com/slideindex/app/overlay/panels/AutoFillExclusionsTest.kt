package com.slideindex.app.overlay.panels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFillExclusionsTest {

    private val excluded = setOf("com.example.bank", "com.example.work")
    private val hidden = setOf("com.example.game")

    @Test
    fun `self is never auto filled`() {
        assertTrue(
            isAutoFillExcluded(
                packageName = "com.slideindex.app",
                selfPackageName = "com.slideindex.app",
                excludedPackages = emptySet(),
                hiddenPackages = emptySet(),
            ),
        )
    }

    @Test
    fun `blacklisted package is skipped`() {
        assertTrue(
            isAutoFillExcluded("com.example.bank", "com.slideindex.app", excluded, hidden),
        )
    }

    @Test
    fun `hidden package is skipped`() {
        assertTrue(
            isAutoFillExcluded("com.example.game", "com.slideindex.app", excluded, hidden),
        )
    }

    @Test
    fun `normal package is kept`() {
        assertFalse(
            isAutoFillExcluded("com.example.chat", "com.slideindex.app", excluded, hidden),
        )
    }

    @Test
    fun `blank package is skipped`() {
        assertTrue(isAutoFillExcluded("", "com.slideindex.app", emptySet(), emptySet()))
    }
}
