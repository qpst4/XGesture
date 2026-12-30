package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.roundToInt

class BrightnessScaleResolverTest {

    @Test
    fun parseTransitionPoint_extractsFromOnePlus15Dumpsys() {
        val sample = """
            BrightnessDefault=0.399951
            Display Brightness=0.858262
            Display SdrBrightness=0.858262
            HbmMode=off
            TransitionPoint=0.858262
            brightnessDefault 0.399951
            brightnessMaximum 1.0
            brightnessMinimum 0.0
            hbmMode=0
            transitionPoint: 0.858262
        """.trimIndent()

        val tp = BrightnessScaleResolver.parseTransitionPoint(sample)
        assertEquals(0.858262f, tp ?: -1f, 1e-6f)
        val effMax = BrightnessScaleResolver.effectiveMax(min = 1, rawMax = 255, transitionPoint = tp)
        assertEquals(219, effMax)

        // 对齐 OnePlus 15 实测：系统 0% = 1, 50% = 110, 100% = 219
        assertEquals(1, (1 + (effMax - 1) * 0f).roundToInt())
        assertEquals(110, (1 + (effMax - 1) * 0.5f).roundToInt())
        assertEquals(219, (1 + (effMax - 1) * 1.0f).roundToInt())
    }

    @Test
    fun parseTransitionPoint_ignoresUnitOrInvalidValues() {
        assertNull(BrightnessScaleResolver.parseTransitionPoint("TransitionPoint=1.0\n"))
        assertNull(BrightnessScaleResolver.parseTransitionPoint("transitionPoint: 0.0\n"))
        assertNull(BrightnessScaleResolver.parseTransitionPoint("no brightness info"))
        assertEquals(255, BrightnessScaleResolver.effectiveMax(1, 255, null))
        assertEquals(255, BrightnessScaleResolver.effectiveMax(1, 255, 1.0f))
    }

    @Test
    fun effectiveMax_supportsMultiLevelHighRangePanel() {
        // 类似小米多级调光（如 4095 全量程，SDR 上限约 40%）
        val effMax = BrightnessScaleResolver.effectiveMax(min = 12, rawMax = 4095, transitionPoint = 0.40f)
        assertEquals(1645, effMax)
    }
}
