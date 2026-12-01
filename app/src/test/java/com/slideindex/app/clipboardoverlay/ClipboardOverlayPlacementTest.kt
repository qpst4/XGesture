package com.slideindex.app.clipboardoverlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardOverlayPlacementTest {

    @Test
    fun decodeX_leftAnchored() {
        // 1080 宽屏、窗口 400、边距 20px：0 → 左边距，1 → 右边距
        assertEquals(20, ClipboardOverlayPlacement.decodeX(0f, 1080, 400, 20))
        assertEquals(20 + (1080 - 400 - 40), ClipboardOverlayPlacement.decodeX(1f, 1080, 400, 20))
        // 0.5 是"屏幕宽度的一半"，不是"可移动范围的一半"
        assertEquals(540, ClipboardOverlayPlacement.decodeX(0.5f, 1080, 400, 20))
    }

    @Test
    fun decodeX_rightAnchored_keepsNearEdgeFixed() {
        // 右锚定编码：-0.55 = 距右边缘 10%（(0.55-0.5)*2 = 0.1）→ left = 1080 - 400 - 108 = 572
        assertEquals(572, ClipboardOverlayPlacement.decodeX(-0.55f, 1080, 400, 20))
        // 窗口变窄（宽度 300）时，右边缘仍贴同一位置：left = 1080 - 300 - 108
        assertEquals(672, ClipboardOverlayPlacement.decodeX(-0.55f, 1080, 300, 20))
    }

    @Test
    fun encode_rightAnchored_isNeverNegativeZero() {
        // 贴右边缘（距离 0）时不能编码成 -0.0f，否则解码会被当成左锚定
        val flushRight = ClipboardOverlayPlacement.encodeX(880, 1080, 200, rightAnchored = true)
        assertEquals(-0.5f, flushRight, 0.0001f)
        assertTrue(ClipboardOverlayPlacement.isRightAnchored(flushRight))
        // 解码先按窗口范围夹到最右允许位置（可见卡片贴边由上层按内缩补偿）
        assertEquals(860, ClipboardOverlayPlacement.decodeX(flushRight, 1080, 200, 20))
    }

    @Test
    fun decodeY_usesScreenFractionOnly() {
        assertEquals(1200, ClipboardOverlayPlacement.decodeY(0.5f, 2400, 500, 20))
        // 窗口变高只影响夹取，不改变顶边比例：1200 仍在范围内
        assertEquals(1200, ClipboardOverlayPlacement.decodeY(0.5f, 2400, 900, 20))
        // 贴底会被夹回屏内
        assertEquals(2400 - 500 - 20, ClipboardOverlayPlacement.decodeY(1f, 2400, 500, 20))
    }

    @Test
    fun decode_clampsAndFallsBackOnNaN() {
        assertEquals(20, ClipboardOverlayPlacement.decodeX(-9f, 1080, 400, 20))
        assertEquals(20, ClipboardOverlayPlacement.decodeX(Float.NaN, 1080, 400, 20))
        // y 的 NaN 兜底成"贴底"，再被夹回屏内
        assertEquals(1880, ClipboardOverlayPlacement.decodeY(Float.NaN, 2400, 500, 20))
        assertEquals(20, ClipboardOverlayPlacement.decodeY(-3f, 2400, 500, 20))
    }

    @Test
    fun encode_decode_roundTrip() {
        val left = 300
        val x = ClipboardOverlayPlacement.encodeX(left, 1080, 400, rightAnchored = false)
        assertEquals(left, ClipboardOverlayPlacement.decodeX(x, 1080, 400, 20))

        val top = 1500
        val y = ClipboardOverlayPlacement.encodeY(top, 2400)
        assertEquals(top, ClipboardOverlayPlacement.decodeY(y, 2400, 500, 20))

        val rightAnchored = ClipboardOverlayPlacement.encodeX(572, 1080, 400, rightAnchored = true)
        assertTrue(rightAnchored <= -0.5f)
        assertEquals(572, ClipboardOverlayPlacement.decodeX(rightAnchored, 1080, 400, 20))
    }

    @Test
    fun clamp_keepsWindowOnScreen() {
        assertEquals(20, ClipboardOverlayPlacement.clampX(-500, 1080, 400, 20))
        assertEquals(660, ClipboardOverlayPlacement.clampX(5000, 1080, 400, 20))
        assertEquals(20, ClipboardOverlayPlacement.clampY(-500, 2400, 500, 20))
        assertEquals(1880, ClipboardOverlayPlacement.clampY(5000, 2400, 500, 20))
    }

    @Test
    fun movableRange_neverNegativeOnTinyScreen() {
        assertEquals(0, ClipboardOverlayPlacement.movableRangeXPx(320, 400, 20))
        assertEquals(0, ClipboardOverlayPlacement.movableRangeYPx(300, 500, 20))
    }

    @Test
    fun shouldMirror_usesHysteresis() {
        val screen = 1000
        val width = 200
        assertTrue(ClipboardOverlayPlacement.shouldMirror(500, width, screen, 60, current = false))
        assertFalse(ClipboardOverlayPlacement.shouldMirror(300, width, screen, 60, current = true))
        assertTrue(ClipboardOverlayPlacement.shouldMirror(420, width, screen, 60, current = true))
        assertFalse(ClipboardOverlayPlacement.shouldMirror(420, width, screen, 60, current = false))
    }
}
