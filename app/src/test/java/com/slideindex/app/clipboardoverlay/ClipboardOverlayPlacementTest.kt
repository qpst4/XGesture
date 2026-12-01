package com.slideindex.app.clipboardoverlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardOverlayPlacementTest {

    @Test
    fun denormalize_defaultBottomLeft() {
        // 1080x2400 屏、窗口 400x200、边距 8dp(=20px)：0 → 左边，1 → 右边/下边
        assertEquals(20, ClipboardOverlayPlacement.denormalize(0f, 1080, 400, 20))
        assertEquals(20 + (1080 - 400 - 40), ClipboardOverlayPlacement.denormalize(1f, 1080, 400, 20))
    }

    @Test
    fun denormalize_clampsAndTreatsNaNAsZero() {
        assertEquals(20, ClipboardOverlayPlacement.denormalize(-3f, 1080, 400, 20))
        assertEquals(660, ClipboardOverlayPlacement.denormalize(9f, 1080, 400, 20))
        assertEquals(20, ClipboardOverlayPlacement.denormalize(Float.NaN, 1080, 400, 20))
    }

    @Test
    fun normalize_roundTrips() {
        val x = ClipboardOverlayPlacement.denormalize(0.42f, 1080, 400, 20)
        val fraction = ClipboardOverlayPlacement.normalize(x, 1080, 400, 20)
        assertEquals(0.42f, fraction, 0.01f)
    }

    @Test
    fun clamp_keepsWindowOnScreen() {
        assertEquals(20, ClipboardOverlayPlacement.clamp(-500, 1080, 400, 20))
        assertEquals(660, ClipboardOverlayPlacement.clamp(5000, 1080, 400, 20))
        assertEquals(300, ClipboardOverlayPlacement.clamp(300, 1080, 400, 20))
    }

    @Test
    fun movableRange_neverNegativeOnTinyScreen() {
        assertEquals(0, ClipboardOverlayPlacement.movableRangePx(320, 400, 20))
        assertEquals(0f, ClipboardOverlayPlacement.normalize(50, 320, 400, 20), 0.001f)
    }

    @Test
    fun shouldMirror_usesHysteresis() {
        val screen = 1000
        val width = 200
        // 中心 600 > 500+60 → 镜像
        assertTrue(ClipboardOverlayPlacement.shouldMirror(500, width, screen, 60, current = false))
        // 中心 400 < 500-60 → 不镜像
        assertFalse(ClipboardOverlayPlacement.shouldMirror(300, width, screen, 60, current = true))
        // 中心 520 落在迟滞带内 → 保持当前
        assertTrue(ClipboardOverlayPlacement.shouldMirror(420, width, screen, 60, current = true))
        assertFalse(ClipboardOverlayPlacement.shouldMirror(420, width, screen, 60, current = false))
    }
}
