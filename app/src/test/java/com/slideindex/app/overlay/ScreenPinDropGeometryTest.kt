package com.slideindex.app.overlay

import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 拖拽钉图的投放口几何。
 *
 * 这套算术的三条隐式约定（半隐矩形跨安全线、命中容错只往屏内外扩、删除区更高）
 * 出错都不会编译失败，只会表现成"拖到删除区没反应"或"贴着状态栏误触"，所以逐条钉住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ScreenPinDropGeometryTest {

    private val density = 3f
    private val width = 1080
    private val height = 2400
    private val insets = DropTargetInsets(topPx = 100, bottomPx = 120, rightPx = 80)

    private fun rectOf(rect: Rect) = listOf(rect.left, rect.top, rect.right, rect.bottom)

    @Test
    fun usableAreaWithoutInsetsIsTheWholeScreen() {
        assertEquals(
            listOf(0, 0, width, height),
            rectOf(computeUsableDropArea(width, height, DropTargetInsets())),
        )
    }

    @Test
    fun usableAreaSubtractsTheSafeLines() {
        assertEquals(listOf(0, 100, 1000, 2280), rectOf(computeUsableDropArea(width, height, insets)))
    }

    @Test
    fun usableAreaClampsNegativeInsetsToTheScreen() {
        val negative = DropTargetInsets(topPx = -50, bottomPx = -20, rightPx = -30)
        assertEquals(listOf(0, 0, width, height), rectOf(computeUsableDropArea(width, height, negative)))
    }

    @Test
    fun fallbackBoundsAreHalfHiddenAcrossTheSafeLines() {
        val bounds = fallbackDropBounds(width, height, density, insets)
        // 通知：水平居中、竖直跨过顶部安全线一半（露出屏内一半）。
        assertEquals(listOf(288, 4, 792, 196), rectOf(bounds.notifyBounds))
        // 删除：水平居中、竖直跨过底部安全线一半。
        assertEquals(listOf(276, 2136, 804, 2424), rectOf(bounds.deleteBounds))
        // 收藏：竖直居中、水平跨过右侧安全线一半。
        assertEquals(listOf(796, 1044, 1204, 1356), rectOf(bounds.stashBounds))
        assertEquals(listOf(0, 100, 1000, 2280), rectOf(bounds.usable))
    }

    @Test
    fun fallbackBoundsScaleWithDensity() {
        val oneX = fallbackDropBounds(360, 800, 1f, DropTargetInsets())
        assertEquals(listOf(180 - 84, -32, 180 + 84, 32), rectOf(oneX.notifyBounds))
        assertEquals(listOf(180 - 88, 800 - 48, 180 + 88, 800 + 48), rectOf(oneX.deleteBounds))
    }

    @Test
    fun hitTargetExpandsInwardBySlop() {
        val target = Rect(100, 200, 300, 400)
        val usable = computeUsableDropArea(width, height, DropTargetInsets())
        // slop = 4dp * 3 = 12px
        assertTrue(isInsideDropTarget(target, 88, 188, density, usable))
        assertFalse(isInsideDropTarget(target, 87, 200, density, usable))
        // 右/下边界是开区间
        assertTrue(isInsideDropTarget(target, 311, 411, density, usable))
        assertFalse(isInsideDropTarget(target, 312, 400, density, usable))
    }

    @Test
    fun emptyTargetNeverHits() {
        val usable = computeUsableDropArea(width, height, DropTargetInsets())
        assertFalse(isInsideDropTarget(Rect(), 10, 10, density, usable))
    }

    @Test
    fun slopIsClampedToTheUsableArea() {
        val target = Rect(0, 100, 100, 200)
        val usable = Rect(0, 100, width, height)
        // 顶部安全线以下才算命中：外扩被夹在 usable.top 上。
        assertFalse(isInsideDropTarget(target, 10, 99, density, usable))
        assertTrue(isInsideDropTarget(target, 10, 100, density, usable))
    }

    @Test
    fun targetOutsideTheUsableAreaNeverHits() {
        val usable = Rect(0, 100, width, height)
        val behindStatusBar = Rect(0, 0, 100, 50)
        assertFalse(isInsideDropTarget(behindStatusBar, 50, 25, density, usable))
    }

    @Test
    fun classifyPicksDeleteThenNotificationThenStash() {
        val usable = Rect(0, 0, width, height)
        val delete = Rect(400, 2000, 680, 2200)
        val notify = Rect(300, 0, 800, 200)
        val stash = Rect(700, 1000, 1000, 1400)

        assertEquals(ScreenPinDropZone.DELETE, classifyDropZone(500, 2100, delete, notify, stash, density, usable))
        assertEquals(ScreenPinDropZone.NOTIFICATION, classifyDropZone(500, 100, delete, notify, stash, density, usable))
        assertEquals(ScreenPinDropZone.STASH, classifyDropZone(850, 1200, delete, notify, stash, density, usable))
        assertEquals(ScreenPinDropZone.NONE, classifyDropZone(50, 600, delete, notify, stash, density, usable))
    }

    @Test
    fun overlappingTargetsResolveByPriority() {
        val usable = Rect(0, 0, width, height)
        val same = Rect(400, 1000, 680, 1200)
        assertEquals(
            ScreenPinDropZone.DELETE,
            classifyDropZone(500, 1100, same, same, same, density, usable),
        )
    }

    @Test
    fun missingBoundsAreIgnored() {
        val usable = Rect(0, 0, width, height)
        val stash = Rect(700, 1000, 1000, 1400)
        assertEquals(
            ScreenPinDropZone.STASH,
            classifyDropZone(850, 1200, null, null, stash, density, usable),
        )
        assertEquals(
            ScreenPinDropZone.NONE,
            classifyDropZone(850, 1200, null, null, null, density, usable),
        )
    }
}
