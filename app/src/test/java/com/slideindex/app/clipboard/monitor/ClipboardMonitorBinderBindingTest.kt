package com.slideindex.app.clipboard.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardMonitorBinderBindingTest {

    @Test
    fun binderScope_onlyShizukuModeObservesBinder() {
        assertTrue(
            ClipboardMonitorForegroundService.shouldObserveShizukuBinder(
                useRoot = false,
                useStandard = false,
                useLsposed = false,
            ),
        )
        assertFalse(
            ClipboardMonitorForegroundService.shouldObserveShizukuBinder(
                useRoot = true,
                useStandard = false,
                useLsposed = false,
            ),
        )
        assertFalse(
            ClipboardMonitorForegroundService.shouldObserveShizukuBinder(
                useRoot = false,
                useStandard = true,
                useLsposed = false,
            ),
        )
        assertFalse(
            ClipboardMonitorForegroundService.shouldObserveShizukuBinder(
                useRoot = false,
                useStandard = false,
                useLsposed = true,
            ),
        )
    }

    @Test
    fun switchingFromShizukuToRoot_unregistersStaleCallbackOnce() {
        var registerCalls = 0
        var unregisterCalls = 0
        val binding = ShizukuBinderBinding(
            register = { registerCalls++ },
            unregister = { unregisterCalls++ },
        )

        binding.sync(shouldObserve = true)
        binding.sync(shouldObserve = false)
        binding.sync(shouldObserve = false)

        assertEquals(1, registerCalls)
        assertEquals(1, unregisterCalls)
    }

    @Test
    fun repeatedShizukuStarts_doNotDuplicateCallbacks() {
        var registerCalls = 0
        var unregisterCalls = 0
        val binding = ShizukuBinderBinding(
            register = { registerCalls++ },
            unregister = { unregisterCalls++ },
        )

        binding.sync(shouldObserve = true)
        binding.sync(shouldObserve = true)

        assertEquals(1, registerCalls)
        assertEquals(0, unregisterCalls)
    }

    @Test
    fun switchingBackToShizuku_reRegistersCallback() {
        var registerCalls = 0
        var unregisterCalls = 0
        val binding = ShizukuBinderBinding(
            register = { registerCalls++ },
            unregister = { unregisterCalls++ },
        )

        binding.sync(shouldObserve = true)
        binding.sync(shouldObserve = false)
        binding.sync(shouldObserve = true)

        assertEquals(2, registerCalls)
        assertEquals(1, unregisterCalls)
    }

    @Test
    fun clear_unregistersOnlyWhenRegistered() {
        var unregisterCalls = 0
        val binding = ShizukuBinderBinding(
            register = {},
            unregister = { unregisterCalls++ },
        )

        binding.clear()
        assertEquals(0, unregisterCalls)

        binding.sync(shouldObserve = true)
        binding.clear()
        binding.clear()
        assertEquals(1, unregisterCalls)
    }
}
