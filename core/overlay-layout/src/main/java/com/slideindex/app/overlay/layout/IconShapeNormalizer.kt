package com.slideindex.app.overlay.layout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * 全局图标形状规范引擎。
 *
 * 统一处理 7 大启动面板（应用索引、边角轮盘、快速启动器、小组件面板、圆环启动器、蜂窝启动器、全息启动器）
 * 的图标轮廓裁切，实现：
 * - 方圆（Squircle，35% 圆角超椭圆）
 * - 正圆（Circle，50% 圆形）
 * - 圆角矩形（RoundedRect，22% 标准圆角）
 * - 原始自适应（Original，不进行二次几何遮罩，原样呈现）
 *
 * ⚠️ 几何只实现一次：真正的路径在这里**没有**，全部在 [IconShapeGeometry]。
 * 本对象保留下来只是因为它的名字已经散落在 6 个调用点；新增调用请直接用 [IconShapeGeometry]，
 * 不要再往这里加第二套算法（历史上就是两份实现口径不一致，同一个"圆"在两边一个按宽、一个按短边）。
 */
object IconShapeNormalizer {

    /**
     * 构建裁切路径。若形状为 [FvIconShape.ORIGINAL] 则返回 null（调用方无需 clip）。
     */
    @JvmStatic
    fun createClipPath(
        shape: FvIconShape,
        bounds: RectF,
        out: Path = Path(),
    ): Path? = IconShapeGeometry.createClipPath(shape, bounds, out)

    /**
     * 将位图按目标形状规范裁切。若为 [FvIconShape.ORIGINAL]，直接返回原图。
     */
    @JvmStatic
    fun normalizeBitmap(source: Bitmap, shape: FvIconShape): Bitmap {
        if (shape.isOriginal) return source
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val path = createClipPath(shape, bounds) ?: return source
        canvas.clipPath(path)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }
}
