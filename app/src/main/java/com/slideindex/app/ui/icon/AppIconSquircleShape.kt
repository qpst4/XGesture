package com.slideindex.app.ui.icon

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * App 图标底板的方圆形状：和 `ic_launcher_preview_*` 的底板、`art/logo.svg` 是**同一条**
 * 三次贝塞尔（108 画布：角起点 30，控制点 (98,0) / (108,10)）。
 *
 * 为什么需要它：Compose 侧原来用 `RoundedCornerShape(24.dp)` 近似（25%），而资源自身是这条曲线，
 * 两者不相等 → `Modifier.shadow()` 的"投影体"比可见图标大一圈，四个角出现
 * "图标边缘 → 空隙 → 阴影"，看起来阴影和图标脱开了（欢迎页就是这样）。
 * 让 shadow / clip 都用这一条曲线后，投影体与图标轮廓是同一个形状，四角严丝合缝。
 *
 * 改曲线时**三处必须一起改**：本文件、`art/logo.svg`、`ic_launcher_preview_lime/hole/arm.xml`
 * （`blue/green/violet/monet` 已经在用这条曲线）。
 */
object AppIconSquircleShape : Shape {

    /** 矢量画布边长；下面的顶点坐标与 path 数据一一对应，别改成百分比，免得两头对不上。 */
    private const val CANVAS = 108f

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Generic(pathFor(size))

    /** 非正方形时按短边居中（图标位一直是正方形，这里只是兜底）。 */
    fun pathFor(size: Size): Path {
        val path = Path()
        val side = minOf(size.width, size.height)
        if (side <= 0f) return path
        val scale = side / CANVAS
        val ox = (size.width - side) / 2f
        val oy = (size.height - side) / 2f

        fun x(v: Float) = ox + v * scale
        fun y(v: Float) = oy + v * scale

        path.moveTo(x(30f), y(0f))
        path.lineTo(x(78f), y(0f))
        path.cubicTo(x(98f), y(0f), x(108f), y(10f), x(108f), y(30f))
        path.lineTo(x(108f), y(78f))
        path.cubicTo(x(108f), y(98f), x(98f), y(108f), x(78f), y(108f))
        path.lineTo(x(30f), y(108f))
        path.cubicTo(x(10f), y(108f), x(0f), y(98f), x(0f), y(78f))
        path.lineTo(x(0f), y(30f))
        path.cubicTo(x(0f), y(10f), x(10f), y(0f), x(30f), y(0f))
        path.close()
        return path
    }
}
