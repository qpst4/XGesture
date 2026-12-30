package com.slideindex.app.overlay.quickwheel

import com.slideindex.app.overlay.layout.QuickWheelLayout
import com.slideindex.app.overlay.layout.QuickWheelPlacedSlot
import com.slideindex.app.overlay.layout.QuickWheelRectCorner
import com.slideindex.app.overlay.layout.QuickWheelShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 背景（色调浓度）圆形区域：始终以轮盘圆心为圆心、半径只由轮盘容器决定。
 *
 * 贴边 / 屏外触发时圆可以超出屏幕，由窗口边界自然裁成扇形 / 弓形 —— 不缩半径、
 * 不平移圆心，否则背景圆会脱离轮盘圆心，看起来变成非圆形 / 椭圆。
 */
class QuickWheelBackdropRegionTest {

    @Test
    fun centerTrigger_centeredOnWheelWithIdealRadius() {
        val slot = slotAt(centerX = 340f, centerY = 1200f, sizePx = 120f)
        val layout = layoutWith(centerX = 540f, centerY = 1200f, slot = slot)
        // 最远容器右边缘 = 340 + 60 = 400，到圆心距离 200 + 60 = 260；pad 24 → 284
        val region = layout.backdropRegion(shape = QuickWheelShape.CIRCLE, paddingPx = 24f)
        assertSameWheelCircle(layout, region, expectedRadius = 284f)
    }

    @Test
    fun rightEdgeTrigger_keepsWheelCenterAndAllowsOutOfScreenCircle() {
        // 圆心贴在屏幕右边缘（1080），自适应求解把容器摆到左侧；背景圆仍以锚点为圆心，
        // 右半圆被屏幕裁掉，屏内显示为扇形，而不是把圆心搬进屏幕变成小圆。
        val slot = slotAt(centerX = 860f, centerY = 1200f, sizePx = 120f)
        val layout = layoutWith(centerX = 1080f, centerY = 1200f, slot = slot)
        val region = layout.backdropRegion(shape = QuickWheelShape.CIRCLE, paddingPx = 24f)
        // hypot(220, 0) + 60 + 24 = 304
        assertSameWheelCircle(layout, region, expectedRadius = 304f)
        assertTrue("圆应允许超出屏幕右侧，由屏幕裁成扇形", region is QuickWheelBackdropRegion.Circle &&
            region.centerX + region.radiusPx > 1080f)
    }

    @Test
    fun offScreenTrigger_keepsWheelCenterAndNeverShrinksRadius() {
        // 圆心在屏幕外（左侧），半径大于屏幕短边一半：依然不约束进屏幕。
        val slot = slotAt(centerX = -120f, centerY = -40f, sizePx = 120f)
        val layout = layoutWith(centerX = -120f, centerY = -40f, slot = slot)
        val region = layout.backdropRegion(shape = QuickWheelShape.CIRCLE, paddingPx = 24f)
        // hypot(0,0) + 60 + 24 = 84；用 centerSizePx/2=100 兜底 + 24 = 124
        assertSameWheelCircle(layout, region, expectedRadius = 124f)
    }

    @Test
    fun secondaryExpansion_growsCircleAroundSameCenter() {
        // 二级展开时半径随最远容器自动变大，圆心仍严格等于轮盘圆心；
        // 绘制端据此取边长 = radiusPx * 2 的正方形画 CircleShape，保证是正圆而非椭圆。
        val primary = slotAt(centerX = 340f, centerY = 1200f, sizePx = 120f)
        val secondary = QuickWheelPlacedSlot(
            index = 0,
            centerX = 540f,
            centerY = 900f,
            sizePx = 100f,
            cornerPx = 50f,
            ringIndex = 1,
            indexInRing = 0,
            startAngleDeg = 0f,
            endAngleDeg = 90f,
            minRadiusPx = 200f,
            maxRadiusPx = 200f,
        )
        val layout = layoutWith(centerX = 540f, centerY = 1200f, slot = primary)
            .copy(secondarySlots = listOf(secondary))
        val region = layout.backdropRegion(shape = QuickWheelShape.CIRCLE, paddingPx = 24f)
        // 一级最远边缘 260，二级最远边缘 hypot(0, 300) + 50 = 350，+ pad 24 → 374
        assertSameWheelCircle(layout, region, expectedRadius = 374f)
    }

    private fun assertSameWheelCircle(
        layout: QuickWheelLayout,
        region: QuickWheelBackdropRegion,
        expectedRadius: Float,
    ) {
        assertTrue(region is QuickWheelBackdropRegion.Circle)
        region as QuickWheelBackdropRegion.Circle
        assertEquals(layout.centerX, region.centerX, 0.01f)
        assertEquals(layout.centerY, region.centerY, 0.01f)
        assertEquals(expectedRadius, region.radiusPx, 0.01f)
    }

    private fun slotAt(centerX: Float, centerY: Float, sizePx: Float): QuickWheelPlacedSlot =
        QuickWheelPlacedSlot(
            index = 0,
            centerX = centerX,
            centerY = centerY,
            sizePx = sizePx,
            cornerPx = sizePx / 2f,
            ringIndex = 0,
            indexInRing = 0,
            startAngleDeg = 90f,
            endAngleDeg = 270f,
            minRadiusPx = 220f,
            maxRadiusPx = 220f,
        )

    private fun layoutWith(centerX: Float, centerY: Float, slot: QuickWheelPlacedSlot): QuickWheelLayout =
        QuickWheelLayout(
            centerX = centerX,
            centerY = centerY,
            centerSizePx = 200f,
            centerCornerPx = 100f,
            primarySlots = listOf(slot),
            secondarySlots = emptyList(),
            expandedPrimaryIndex = -1,
            outerRadiusPx = 340f,
            rectCorner = QuickWheelRectCorner.CENTER_TOP,
        )
}
