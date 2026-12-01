package com.slideindex.app.message

import org.junit.Assert.assertEquals
import org.junit.Test

class SideBubbleWidthTest {

    @Test
    fun coerce_clampsIntoSliderRange() {
        assertEquals(SideBubbleWidth.MIN_DP, SideBubbleWidth.coerce(0f), 0.001f)
        assertEquals(SideBubbleWidth.MIN_DP, SideBubbleWidth.coerce(-40f), 0.001f)
        assertEquals(SideBubbleWidth.MAX_DP, SideBubbleWidth.coerce(10_000f), 0.001f)
        assertEquals(200f, SideBubbleWidth.coerce(200f), 0.001f)
    }

    @Test
    fun coerce_fallsBackToMaxForNaN() {
        assertEquals(SideBubbleWidth.MAX_DP, SideBubbleWidth.coerce(Float.NaN), 0.001f)
    }

    @Test
    fun renderMax_neverExceedsSpecCap() {
        assertEquals(
            SideBubbleWidth.MAX_DP,
            SideBubbleWidth.renderMaxDp(400f, screenWidthDp = 1080),
            0.001f,
        )
    }

    @Test
    fun renderMax_clampsToNarrowScreen() {
        // 320dp 宽屏：320 - 2*12 - 8 = 288 > 280，仍按规范上限。
        assertEquals(280f, SideBubbleWidth.renderMaxDp(280f, 320), 0.001f)
        // 260dp 宽屏（分屏）：260 - 32 = 228，必须夹到 228，否则气泡顶出屏幕。
        assertEquals(228f, SideBubbleWidth.renderMaxDp(280f, 260), 0.001f)
    }

    @Test
    fun renderMax_keepsUsableFloorOnTinyScreen() {
        // 极窄屏也不允许把上限压到 MIN/2 以下，否则气泡被压成一条。
        assertEquals(SideBubbleWidth.MIN_DP / 2f, SideBubbleWidth.renderMaxDp(280f, 80), 0.001f)
    }

    @Test
    fun renderMax_unknownScreenWidthFallsBackToSpec() {
        assertEquals(200f, SideBubbleWidth.renderMaxDp(200f, screenWidthDp = 0), 0.001f)
    }
}
