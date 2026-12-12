package com.slideindex.app.overlay.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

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

    // ── 超椭圆（SQUIRCLE）────────────────────────────────────────────────────────

    private fun boundary(
        exponent: Float,
        left: Float = 0f,
        top: Float = 0f,
        right: Float = 200f,
        bottom: Float = 200f,
        segments: Int = 128,
    ): FloatArray {
        val out = FloatArray(segments * 2)
        assertEquals(segments, IconShapeGeometry.superEllipseBoundary(exponent, left, top, right, bottom, segments, out))
        return out
    }

    /** `|x/a|^n + |y/b|^n = 1` 是超椭圆的定义式，采样点必须落在它上面。 */
    @Test
    fun superEllipseBoundary_liesOnImplicitCurve() {
        val n = 4f
        val pts = boundary(n)
        val a = 100f
        for (i in 0 until pts.size / 2) {
            val x = pts[2 * i]
            val y = pts[2 * i + 1]
            val lattice = abs((x - 100f) / a).toDouble().pow(n.toDouble()) +
                abs((y - 100f) / a).toDouble().pow(n.toDouble())
            assertEquals("点 ($x,$y) 不在超椭圆上", 1.0, lattice, 0.01)
        }
    }

    @Test
    fun superEllipseBoundary_touchesFourEdgeMidpoints() {
        val pts = boundary(4f)
        val xs = (0 until pts.size / 2).map { pts[2 * it] }
        val ys = (0 until pts.size / 2).map { pts[2 * it + 1] }
        assertEquals(0f, xs.min(), 0.01f)
        assertEquals(200f, xs.max(), 0.01f)
        assertEquals(0f, ys.min(), 0.01f)
        assertEquals(200f, ys.max(), 0.01f)
    }

    /** 折线要贴着曲线（否则圆角会被切成多边形）：相邻两点连线的中点，代入定义式应仍接近 1。 */
    @Test
    fun superEllipseBoundary_polylineHugsCurve() {
        val pts = boundary(4f, segments = 128)
        val count = pts.size / 2
        for (i in 0 until count) {
            val j = (i + 1) % count
            val mx = (pts[2 * i] + pts[2 * j]) / 2f
            val my = (pts[2 * i + 1] + pts[2 * j + 1]) / 2f
            val lattice = abs((mx - 100f) / 100f).toDouble().pow(4.0) +
                abs((my - 100f) / 100f).toDouble().pow(4.0)
            assertTrue("弦中点偏离曲线过多: $lattice", lattice > 0.995)
        }
    }

    /** n = 2 必须退化成正圆（用来验证参数方程本身没写错）。 */
    @Test
    fun superEllipseBoundary_exponentTwoIsACircle() {
        val pts = boundary(2f, segments = 64)
        for (i in 0 until pts.size / 2) {
            val r = hypot(pts[2 * i] - 100f, pts[2 * i + 1] - 100f)
            assertEquals("半径应恒为 100", 100f, r, 0.05f)
        }
    }

    @Test
    fun squircleExponent_isDocumentedValue() {
        // 改这个常量等于改 7 个面板的观感，必须显式改这里（不是随手调数值）。
        assertEquals(4f, IconShapeGeometry.SQUIRCLE_EXPONENT, 0.0001f)
    }
}
