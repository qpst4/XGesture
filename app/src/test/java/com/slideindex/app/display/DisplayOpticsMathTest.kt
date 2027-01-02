package com.slideindex.app.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DisplayOpticsMathTest {

    @Test
    fun kelvinRoundTripsThroughNativeRange() {
        val minNative = 2596
        val maxNative = 4082
        val target = DisplayEyeCareEngine.DEFAULT_KELVIN
        val nativeTemp = DisplayEyeCareEngine.nativeTempFromKelvin(target, minNative, maxNative)
        val restored = DisplayEyeCareEngine.kelvinFromNativeTemp(nativeTemp, minNative, maxNative)
        assertTrue(kotlin.math.abs(restored - target) <= 10)
    }

    @Test
    fun extraDimAlphaStaysWithinSafeRange() {
        assertEquals(0.072f, DisplayEyeCareEngine.extraDimOverlayAlpha(10), 0.001f)
        assertTrue(DisplayEyeCareEngine.extraDimOverlayAlpha(90) <= 0.72f)
    }

    @Test
    fun smartPixelsPhaseTurnsOffExpectedFraction() {
        var off = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                if (SmartPixelsOverlay.shouldTurnOffPixel(x, y, offCount = 16, phase = 7)) {
                    off++
                }
            }
        }
        assertEquals(16, off)
    }

    @Test
    fun belowZeroTargetsProgressContinuouslyWithScrubSteps() {
        assertEquals(10, DisplayEyeCareEngine.belowZeroExtraDimLevel(40, wasEnabled = false, downwardSteps = 1))
        assertEquals(60, DisplayEyeCareEngine.belowZeroExtraDimLevel(40, wasEnabled = true, downwardSteps = 2))
        assertEquals(90, DisplayEyeCareEngine.belowZeroExtraDimLevel(85, wasEnabled = true, downwardSteps = 4))

        assertEquals(3200, DisplayEyeCareEngine.belowZeroEyeCareKelvin(3400, downwardSteps = 1))
        assertEquals(2200, DisplayEyeCareEngine.belowZeroEyeCareKelvin(2300, downwardSteps = 2))

        assertEquals(35, DisplayEyeCareEngine.belowZeroSmartPixelsPct(25, downwardSteps = 1))
        assertEquals(80, DisplayEyeCareEngine.belowZeroSmartPixelsPct(75, downwardSteps = 2))
    }

    @Test
    fun extraDimUpwardScrubReducesBeforeTurningOff() {
        assertEquals(30, DisplayEyeCareEngine.reducedExtraDimLevel(40, upwardSteps = 1))
        assertEquals(0, DisplayEyeCareEngine.reducedExtraDimLevel(20, upwardSteps = 3))
    }
}
