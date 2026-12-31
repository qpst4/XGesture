package com.slideindex.app.overlay.quickwheel

import com.slideindex.app.overlay.layout.QuickWheelLayout
import com.slideindex.app.overlay.layout.QuickWheelPlacedSlot
import com.slideindex.app.overlay.layout.QuickWheelShape
import org.junit.Assert.assertEquals
import org.junit.Test

/** 背景区域计算：一级 / 二级独立、形态各算各的、二级锚定被展开的一级容器。 */
class QuickWheelBackdropRegionTest {

    @Test
    fun primaryRegionStaysUnchangedWhenSecondaryExpanded() {
        val primary = listOf(slot(index = 0, x = 180f, y = 100f))
        val collapsed = layout(primarySlots = primary)
        val expanded = layout(
            primarySlots = primary,
            secondarySlots = listOf(slot(index = 0, x = 180f, y = 200f)),
            expandedPrimaryIndex = 0,
        )

        val collapsedRegions = collapsed.backdropRegion(
            primaryShape = QuickWheelShape.CIRCLE,
            secondaryShape = QuickWheelShape.CIRCLE,
            paddingPx = 10f,
        )
        val expandedRegions = expanded.backdropRegion(
            primaryShape = QuickWheelShape.CIRCLE,
            secondaryShape = QuickWheelShape.CIRCLE,
            paddingPx = 10f,
        )

        assertEquals(
            listOf(QuickWheelBackdropRegion.Circle(centerX = 100f, centerY = 100f, radiusPx = 110f)),
            collapsedRegions,
        )
        assertEquals(2, expandedRegions.size)
        assertEquals(collapsedRegions.single(), expandedRegions.first())
    }

    @Test
    fun mixedShapes_useEachLevelShape_andSecondaryCircleAnchorsAtExpandedParent() {
        val result = layout(
            primarySlots = listOf(
                slot(index = 0, x = 100f, y = 100f),
                slot(index = 1, x = 300f, y = 100f),
            ),
            secondarySlots = listOf(slot(index = 0, x = 300f, y = 180f)),
            expandedPrimaryIndex = 1,
        ).backdropRegion(
            primaryShape = QuickWheelShape.RECT,
            secondaryShape = QuickWheelShape.CIRCLE,
            paddingPx = 10f,
        )

        assertEquals(
            listOf(
                QuickWheelBackdropRegion.RoundedBox(
                    left = 70f,
                    top = 70f,
                    right = 330f,
                    bottom = 130f,
                    cornerPx = 13f,
                ),
                QuickWheelBackdropRegion.Circle(centerX = 300f, centerY = 100f, radiusPx = 110f),
            ),
            result,
        )
    }

    @Test
    fun secondaryRect_usesItsOwnBoundingBox() {
        val result = layout(
            primarySlots = listOf(slot(index = 0, x = 180f, y = 100f)),
            secondarySlots = listOf(
                slot(index = 0, x = 300f, y = 200f),
                slot(index = 1, x = 380f, y = 220f),
            ),
            expandedPrimaryIndex = 0,
        ).backdropRegion(
            primaryShape = QuickWheelShape.CIRCLE,
            secondaryShape = QuickWheelShape.RECT,
            paddingPx = 10f,
        )

        assertEquals(
            listOf(
                QuickWheelBackdropRegion.Circle(centerX = 100f, centerY = 100f, radiusPx = 110f),
                QuickWheelBackdropRegion.RoundedBox(
                    left = 270f,
                    top = 170f,
                    right = 410f,
                    bottom = 250f,
                    cornerPx = 13f,
                ),
            ),
            result,
        )
    }

    @Test
    fun secondaryAbsent_returnsOnlyPrimaryRegion() {
        val result = layout(
            centerX = 50f,
            centerY = 60f,
            primarySlots = listOf(slot(index = 0, x = 150f, y = 60f)),
        ).backdropRegion(
            primaryShape = QuickWheelShape.CIRCLE,
            secondaryShape = QuickWheelShape.RECT,
            paddingPx = 10f,
        )

        assertEquals(
            listOf(QuickWheelBackdropRegion.Circle(centerX = 50f, centerY = 60f, radiusPx = 130f)),
            result,
        )
    }

    @Test
    fun emptyRectPrimary_returnsNoRegion() {
        val result = layout(primarySlots = emptyList()).backdropRegion(
            primaryShape = QuickWheelShape.RECT,
            secondaryShape = QuickWheelShape.CIRCLE,
            paddingPx = 10f,
        )

        assertEquals(emptyList<QuickWheelBackdropRegion>(), result)
    }

    private fun slot(
        index: Int,
        x: Float,
        y: Float,
        size: Float = 40f,
        corner: Float = 8f,
    ) = QuickWheelPlacedSlot(
        index = index,
        centerX = x,
        centerY = y,
        sizePx = size,
        cornerPx = corner,
        ringIndex = 0,
        indexInRing = index,
        startAngleDeg = 0f,
        endAngleDeg = 0f,
        minRadiusPx = 0f,
        maxRadiusPx = 0f,
    )

    private fun layout(
        centerX: Float = 100f,
        centerY: Float = 100f,
        centerSizePx: Float = 80f,
        primarySlots: List<QuickWheelPlacedSlot>,
        secondarySlots: List<QuickWheelPlacedSlot> = emptyList(),
        expandedPrimaryIndex: Int = -1,
    ) = QuickWheelLayout(
        centerX = centerX,
        centerY = centerY,
        centerSizePx = centerSizePx,
        centerCornerPx = centerSizePx / 2f,
        primarySlots = primarySlots,
        secondarySlots = secondarySlots,
        expandedPrimaryIndex = expandedPrimaryIndex,
        outerRadiusPx = 0f,
    )
}
