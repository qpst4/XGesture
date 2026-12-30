package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackGateTest {

    @Test
    fun newScheduleReplacesOlderTarget() {
        val gate = FallbackGate()
        val first = gate.schedule(60)
        assertEquals(60, gate.takeIfCurrent(first))

        val second = gate.schedule(75)
        assertNull(gate.takeIfCurrent(first))
        assertEquals(75, gate.takeIfCurrent(second))
    }

    @Test
    fun cancelInvalidatesRunningFallback() {
        val gate = FallbackGate()
        val token = gate.schedule(80)

        gate.cancel()

        assertNull(gate.takeIfCurrent(token))
        assertFalse(gate.isCurrent(token, 80))
        assertFalse(gate.clearIfCurrent(token, 80))
    }

    @Test
    fun staleWorkerCannotClearNewTarget() {
        val gate = FallbackGate()
        val oldToken = gate.schedule(80)
        val newToken = gate.schedule(50)

        assertFalse(gate.clearIfCurrent(oldToken, 80))
        assertEquals(50, gate.takeIfCurrent(newToken))
        assertTrue(gate.clearIfCurrent(newToken, 50))
        assertNull(gate.takeIfCurrent(newToken))
    }

    @Test
    fun clearRequiresMatchingTokenAndTarget() {
        val gate = FallbackGate()
        val token = gate.schedule(40)

        assertFalse(gate.clearIfCurrent(token, 41))
        assertTrue(gate.isCurrent(token, 40))
        assertTrue(gate.clearIfCurrent(token, 40))
        assertFalse(gate.isCurrent(token, 40))
    }
}
