package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessSensorOffsetTest {

    @Test
    fun zeroOffsetIsIdentity() {
        assertEquals(0.5f, BrightnessControlHelper.applySensorOffset(0.5f, 0), 0.0001f)
        assertEquals(0.5f, BrightnessControlHelper.removeSensorOffset(0.5f, 0), 0.0001f)
    }

    @Test
    fun writeAndReadBiasAreSymmetricInsideRange() {
        val samples = listOf(
            Triple(0.2f, -10, 0.1f),
            Triple(0.5f, 0, 0.5f),
            Triple(0.5f, 20, 0.7f),
            Triple(0.8f, 20, 1.0f),
        )
        for ((base, offset, expected) in samples) {
            val effective = BrightnessControlHelper.applySensorOffset(base, offset)
            assertEquals(expected, effective, 0.0001f)
            assertEquals(base, BrightnessControlHelper.removeSensorOffset(effective, offset), 0.0001f)
        }
    }

    @Test
    fun biasClampsAtHardwareBounds() {
        assertEquals(1f, BrightnessControlHelper.applySensorOffset(0.95f, 20), 0.0001f)
        assertEquals(0f, BrightnessControlHelper.applySensorOffset(0.05f, -10), 0.0001f)
        assertEquals(0f, BrightnessControlHelper.removeSensorOffset(0.05f, 20), 0.0001f)
        assertEquals(1f, BrightnessControlHelper.removeSensorOffset(0.95f, -10), 0.0001f)
    }
}
