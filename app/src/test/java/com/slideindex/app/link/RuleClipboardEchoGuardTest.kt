package com.slideindex.app.link

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleClipboardEchoGuardTest {

    @Test
    fun writtenContentIsSuppressedWithinWindowAndTrimmed() {
        var now = 100L
        val guard = RuleClipboardEchoGuard(windowMs = 3_000L) { now }
        guard.markWritten("  rule text\n")
        assertTrue(guard.shouldSuppress("rule text"))
        assertFalse(guard.shouldSuppress("other text"))
        now += 3_001L
        assertFalse(guard.shouldSuppress("rule text"))
    }

    @Test
    fun clearStopsSuppressing() {
        val guard = RuleClipboardEchoGuard { 0L }
        guard.markWritten("rule text")
        guard.clear()
        assertFalse(guard.shouldSuppress("rule text"))
    }
}
