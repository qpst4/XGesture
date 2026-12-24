package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskSwitcherSettingsLimitsTest {

    @Test
    fun coerceOffsetDp_keepsValuesWithinMinus100To100() {
        assertEquals(-100, TaskSwitcherSettingsLimits.coerceOffsetDp(-500))
        assertEquals(0, TaskSwitcherSettingsLimits.coerceOffsetDp(0))
        assertEquals(42, TaskSwitcherSettingsLimits.coerceOffsetDp(42))
        assertEquals(100, TaskSwitcherSettingsLimits.coerceOffsetDp(500))
    }

    @Test
    fun coerceCursorScale_clampsAndRoundsToOneDecimal() {
        assertEquals(1f, TaskSwitcherSettingsLimits.coerceCursorScale(0.2f), 0.0001f)
        assertEquals(5f, TaskSwitcherSettingsLimits.coerceCursorScale(9f), 0.0001f)
        assertEquals(2.3f, TaskSwitcherSettingsLimits.coerceCursorScale(2.34f), 0.0001f)
        assertEquals(2.4f, TaskSwitcherSettingsLimits.coerceCursorScale(2.36f), 0.0001f)
        assertEquals(2f, TaskSwitcherSettingsLimits.coerceCursorScale(2f), 0.0001f)
        assertEquals(4.7f, TaskSwitcherSettingsLimits.coerceCursorScale(4.7f), 0.0001f)
    }

    @Test
    fun coerceCursorTimeoutSec_clampsTo0Through1Point5AndRoundsToOneDecimal() {
        assertEquals(0f, TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(-1f), 0.0001f)
        assertEquals(1.5f, TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(3f), 0.0001f)
        assertEquals(0.5f, TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(0.46f), 0.0001f)
        assertEquals(0.6f, TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(0.56f), 0.0001f)
        assertEquals(1.2f, TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(1.2f), 0.0001f)
    }
}
