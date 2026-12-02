package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatBallPositionModeTest {

    @Test
    fun customMode_roundTripsThroughStorageKey() {
        // 长按挪球抬手写 CUSTOM；读盘必须还原成 CUSTOM，否则设置回流/重启就把球打回边缘。
        assertEquals(FloatBallPositionMode.CUSTOM, FloatBallPositionMode.fromStorageKey("custom"))
    }

    @Test
    fun customMode_isSelectable() {
        // 设置页下拉必须能显示/切走自由位置，否则当前模式会被错显示成「左边」。
        assertTrue(FloatBallPositionMode.CUSTOM in FloatBallPositionMode.selectable)
    }

    @Test
    fun unknownStorageKey_fallsBackToRight() {
        assertEquals(FloatBallPositionMode.RIGHT, FloatBallPositionMode.fromStorageKey("nope"))
        assertEquals(FloatBallPositionMode.RIGHT, FloatBallPositionMode.fromStorageKey(null))
    }
}
