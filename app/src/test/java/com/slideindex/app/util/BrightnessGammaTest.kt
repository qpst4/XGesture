package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrightnessGammaTest {

    @Test
    fun endpointsAreStable() {
        assertEquals(0f, BrightnessGamma.gammaToLinear(0f), 1e-6f)
        assertEquals(1f, BrightnessGamma.gammaToLinear(1f), 1e-5f)
        assertEquals(0f, BrightnessGamma.linearToGamma(0f), 1e-6f)
        assertEquals(1f, BrightnessGamma.linearToGamma(1f), 1e-5f)
    }

    @Test
    fun hlgMidpointMatchesAosp() {
        // AOSP: gamma 0.5 -> (0.5 / R)^2 = 1，归一化到 [0,12] 后为 1/12。
        assertEquals(1f / 12f, BrightnessGamma.gammaToLinear(0.5f), 1e-6f)
        assertEquals(0.5f, BrightnessGamma.linearToGamma(1f / 12f), 1e-6f)
    }

    @Test
    fun isMonotonic() {
        var previousGamma = -1f
        var previousLinear = -1f
        for (step in 0..100) {
            val value = step / 100f
            val linear = BrightnessGamma.gammaToLinear(value)
            val gamma = BrightnessGamma.linearToGamma(value)
            assertTrue("gammaToLinear monotonic at $value", linear >= previousGamma)
            assertTrue("linearToGamma monotonic at $value", gamma >= previousLinear)
            previousGamma = linear
            previousLinear = gamma
        }
    }

    @Test
    fun roundTripIsStable() {
        for (step in 0..100) {
            val value = step / 100f
            assertEquals(
                value,
                BrightnessGamma.linearToGamma(BrightnessGamma.gammaToLinear(value)),
                2e-4f,
            )
            assertEquals(
                value,
                BrightnessGamma.gammaToLinear(BrightnessGamma.linearToGamma(value)),
                2e-3f,
            )
        }
    }
}
