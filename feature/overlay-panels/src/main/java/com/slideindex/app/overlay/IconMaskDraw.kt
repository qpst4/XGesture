package com.slideindex.app.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.slideindex.app.overlay.layout.FvIconShape

/**
 * 按面板掩膜画图标：**等比缩放、长边贴住遮罩外接方框、居中、再裁切**。
 *
 * 缩放口径（与用户确认过的方案）：
 * - 方形图标：边长 = 遮罩直径；
 * - 异形图标：长边 = 遮罩直径（短边方向和遮罩之间留白，不裁内容）。
 *
 * 也就是 "contain"：绝不把图标的边画出遮罩之外，只在四个**角**上被圆形吃掉一点 ——
 * 与系统启动器的观感一致。
 *
 * 与 [IconMaskFill] 的分工：
 * - 本类只保证"图标位图与遮罩外框同尺寸"，解决**四条边被裁**（位图比遮罩大时）；
 * - 系统自适应图标"108dp 里只画 72dp"的留白，需要先放大再裁，那是 [IconMaskFill] 的取舍，
 *   由各面板自己决定要不要用（圆环启动器用了、其余面板暂未用）。
 */
object IconMaskDraw {

    private val clipPath = Path()
    private val dstRect = RectF()

    fun draw(
        canvas: Canvas,
        bitmap: Bitmap,
        bounds: RectF,
        shape: FvIconShape,
        paint: Paint?,
    ) {
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        if (width <= 0f || height <= 0f || bounds.width() <= 0f || bounds.height() <= 0f) return
        // contain：长边贴住外框
        val scale = if (width >= height) {
            bounds.width() / width
        } else {
            bounds.height() / height
        }
        val drawWidth = width * scale
        val drawHeight = height * scale
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        dstRect.set(cx - drawWidth / 2f, cy - drawHeight / 2f, cx + drawWidth / 2f, cy + drawHeight / 2f)

        if (shape == FvIconShape.ORIGINAL) {
            canvas.drawBitmap(bitmap, null, dstRect, paint)
            return
        }
        clipPath.reset()
        QuickLauncherIconMask.outlinePathFor(shape, bounds, clipPath)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bitmap, null, dstRect, paint)
        canvas.restoreToCount(save)
    }
}
