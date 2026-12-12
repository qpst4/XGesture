package com.slideindex.app.overlay.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形状几何的口径表。
 *
 * 这里只锁"几何契约"（比例 / ORIGINAL 语义），路径的像素级形状需要真机或 Robolectric 图形栈才能验；
 * 但历史上出问题的正是口径本身：同一个"圆"按 width 还是按 min(width, height) 算，两边给出不同轮廓。
 */
class IconShapeGeometryTest {

    @Test
    fun cornerRadiusRatio_matchesDocumentedShapeTable() {
        assertEquals(0.35f, IconShapeGeometry.cornerRadiusRatio(FvIconShape.SQUIRCLE), 0.0001f)
        assertEquals(0.50f, IconShapeGeometry.cornerRadiusRatio(FvIconShape.CIRCLE), 0.0001f)
        assertEquals(0.22f, IconShapeGeometry.cornerRadiusRatio(FvIconShape.ROUNDED_RECT), 0.0001f)
        assertEquals(0.08f, IconShapeGeometry.cornerRadiusRatio(FvIconShape.SQUARE), 0.0001f)
    }

    @Test
    fun cornerRadiusRatio_isIndependentOfGlobalDefault() {
        // 默认形状是方圆，但每个形状的比例必须是它自己的：以前"跟随全局"解析完只剩一个枚举，
        // 容易把比例也一起用成默认值。
        assertEquals(FvIconShape.SQUIRCLE, FvIconShape.DEFAULT)
        assertEquals(0.50f, IconShapeGeometry.cornerRadiusRatio(FvIconShape.CIRCLE), 0.0001f)
    }

    @Test
    fun original_isTheOnlyShapeThatSkipsClipping() {
        assertTrue(FvIconShape.ORIGINAL.isOriginal)
        FvIconShape.entries.filter { it != FvIconShape.ORIGINAL }.forEach {
            assertFalse("$it 不该走 ORIGINAL 分支", it.isOriginal)
        }
    }

    @Test
    fun panelIconShape_resolvesToExpectedGeometry() {
        assertEquals(FvIconShape.SQUIRCLE, PanelIconShape.SQUIRCLE.resolve(FvIconShape.CIRCLE))
        assertEquals(FvIconShape.CIRCLE, PanelIconShape.CIRCLE.resolve(FvIconShape.SQUIRCLE))
        assertEquals(FvIconShape.ROUNDED_RECT, PanelIconShape.ROUNDED_RECT.resolve(FvIconShape.CIRCLE))
        assertEquals(FvIconShape.ORIGINAL, PanelIconShape.ORIGINAL.resolve(FvIconShape.CIRCLE))
        // FOLLOW_GLOBAL 必须原样透传全局值，不能被面板默认值覆盖。
        assertEquals(FvIconShape.SQUIRCLE, PanelIconShape.FOLLOW_GLOBAL.resolve(FvIconShape.SQUIRCLE))
        assertEquals(FvIconShape.CIRCLE, PanelIconShape.FOLLOW_GLOBAL.resolve(FvIconShape.CIRCLE))
    }
}
