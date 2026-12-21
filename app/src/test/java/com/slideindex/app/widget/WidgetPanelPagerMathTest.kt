package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPanelPagerMathTest {

    @Test
    fun wrapIndex_wrapsBothDirections() {
        assertEquals(0, WidgetPanelPagerMath.wrapIndex(3, 3))
        assertEquals(2, WidgetPanelPagerMath.wrapIndex(-1, 3))
        assertEquals(0, WidgetPanelPagerMath.wrapIndex(0, 0))
    }

    @Test
    fun commitDelta_halfPageThreshold() {
        // 正好半页不翻（等于阈值），过半才翻。
        assertEquals(0, WidgetPanelPagerMath.commitDelta(-100f, 200f))
        assertEquals(1, WidgetPanelPagerMath.commitDelta(-101f, 200f))
        assertEquals(0, WidgetPanelPagerMath.commitDelta(100f, 200f))
        assertEquals(-1, WidgetPanelPagerMath.commitDelta(101f, 200f))
        // 极窄页宽也不抛异常：按 1px 页宽算，超过半页翻、不足半页不翻。
        assertEquals(0, WidgetPanelPagerMath.commitDelta(-0.4f, 1f))
        assertEquals(1, WidgetPanelPagerMath.commitDelta(-0.6f, 1f))
    }

    @Test
    fun neighborFix_directionsAndTwoPageCase() {
        // 3 页：向左露出下一页，向右露出上一页。
        assertEquals(Pair(1, 1), WidgetPanelPagerMath.neighborFix(0, 3, 1))
        assertEquals(Pair(2, -1), WidgetPanelPagerMath.neighborFix(0, 3, -1))
        // 2 页：另一页同时是下一页和上一页，按方向落到 +1 或 -1。
        assertEquals(Pair(1, 1), WidgetPanelPagerMath.neighborFix(0, 2, 1))
        assertEquals(Pair(1, -1), WidgetPanelPagerMath.neighborFix(0, 2, -1))
        assertEquals(Pair(0, 1), WidgetPanelPagerMath.neighborFix(1, 2, 1))
        assertEquals(Pair(0, -1), WidgetPanelPagerMath.neighborFix(1, 2, -1))
    }

    @Test
    fun initialBases_currentPageAtZeroAndNeighboursAdjacent() {
        // 3 页当前第 1 页：当前页 0、下一页 +1、上一页 -1。
        assertEquals(listOf(-1, 0, 1), WidgetPanelPagerMath.initialBases(3, 1))
        assertEquals(listOf(1, -1, 0), WidgetPanelPagerMath.initialBases(3, 2))
        assertEquals(listOf(0, 1, -1), WidgetPanelPagerMath.initialBases(3, 0))
        // 2 页：另一页在 +1（反向拖动时由邻居修正切换到 -1）。
        assertEquals(listOf(0, 1), WidgetPanelPagerMath.initialBases(2, 0))
        assertEquals(listOf(1, 0), WidgetPanelPagerMath.initialBases(2, 1))
        // 4 页：相邻页紧贴 ±1，远处页也按环距离落位。
        assertEquals(listOf(0, 1, 2, -1), WidgetPanelPagerMath.initialBases(4, 0))
        assertEquals(listOf(-1, 0, 1, 2), WidgetPanelPagerMath.initialBases(4, 1))
        // 空列表与单页。
        assertTrue(WidgetPanelPagerMath.initialBases(0, 0).isEmpty())
        assertEquals(listOf(0), WidgetPanelPagerMath.initialBases(1, 0))
        // 越界页号先取模。
        assertEquals(listOf(-1, 0, 1), WidgetPanelPagerMath.initialBases(3, 4))
    }
}
