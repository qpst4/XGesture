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

}
