package com.slideindex.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InjectTextInjectionPolicyTest {

    @Test
    fun defaultSettingsOnlyEnableAccessibility() {
        val settings = InjectTextPanelSettings()
        assertEquals(
            listOf(InjectTextInjectionPolicy.Method.ACCESSIBILITY_SET_TEXT),
            InjectTextInjectionPolicy.nonClipboardMethods(settings),
        )
    }

    @Test
    fun enabledMethodsFollowPriorityOrder() {
        val settings = InjectTextPanelSettings(
            injectMethodAccessibility = false,
            injectMethodShellInput = true,
            injectMethodKeyEvents = true,
        )
        assertEquals(
            listOf(
                InjectTextInjectionPolicy.Method.SHELL_INPUT_TEXT,
                InjectTextInjectionPolicy.Method.SHELL_KEY_EVENTS,
            ),
            InjectTextInjectionPolicy.nonClipboardMethods(settings),
        )
    }

    @Test
    fun deadlineStopsFurtherAttempts() {
        assertTrue(InjectTextInjectionPolicy.canContinue(nowUptimeMs = 100, deadlineUptimeMs = 200))
        assertFalse(InjectTextInjectionPolicy.canContinue(nowUptimeMs = 200, deadlineUptimeMs = 200))
        assertFalse(InjectTextInjectionPolicy.canContinue(nowUptimeMs = 201, deadlineUptimeMs = 200))
        assertEquals(100L, InjectTextInjectionPolicy.remainingMillis(100, 200))
        assertEquals(0L, InjectTextInjectionPolicy.remainingMillis(201, 200))
    }

    @Test
    fun shellResultNeedsReadableBeforeAndAfterTextThatActuallyChanged() {
        assertTrue(InjectTextInjectionPolicy.shellTextChanged("", "x"))
        assertFalse(InjectTextInjectionPolicy.shellTextChanged("x", "x"))
        assertFalse(InjectTextInjectionPolicy.shellTextChanged(null, "x"))
        assertFalse(InjectTextInjectionPolicy.shellTextChanged("x", null))
        assertFalse(InjectTextInjectionPolicy.shellTextChanged(null, null))
    }

    @Test
    fun clipboardRequiresEnabledMethodServiceAndRemainingTime() {
        val enabled = InjectTextPanelSettings(injectMethodClipboard = true)
        assertTrue(InjectTextInjectionPolicy.shouldAttemptClipboard(enabled, true, 100, 200))
        assertFalse(InjectTextInjectionPolicy.shouldAttemptClipboard(enabled, false, 100, 200))
        assertFalse(InjectTextInjectionPolicy.shouldAttemptClipboard(enabled, true, 200, 200))
        assertFalse(
            InjectTextInjectionPolicy.shouldAttemptClipboard(
                InjectTextPanelSettings(injectMethodClipboard = false),
                true,
                100,
                200,
            ),
        )
    }
}
