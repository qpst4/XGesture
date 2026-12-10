package com.slideindex.app.longshot.fv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The five capture shapes FV offers, ported from `x4.a` / FV's shape menu:
 * rectangle, circle, triangle, heart and star.
 *
 * A shape crop keeps only the inside of the path and leaves the outside transparent, the
 * way FV does it in `o5/w0.e`: fill the path, then blend the bitmap with `SRC_IN`.
 * The geometry is expressed as a fraction of the shorter side so a shape keeps its
 * proportions when the region is resized, as in FV.
 */
enum class FvShape {
    RECT,
    CIRCLE,
    TRIANGLE,
    HEART,
    STAR,
    ;

    /** Cycles through the shapes in FV's menu order. */
    fun next(): FvShape = entries[(ordinal + 1) % entries.size]

    /** The path of this shape inside a [width] x [height] box, or null for [RECT]. */
    fun path(width: Int, height: Int): Path? {
        if (this == RECT || width <= 0 || height <= 0) return null
        val side = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val path = Path()
        when (this) {
            CIRCLE -> {
                // FV: radius = short side * 0.75 / 2.
                val radius = side * 0.75f / 2f
                path.addCircle(cx, cy, radius, Path.Direction.CW)
            }

            TRIANGLE -> {
                // FV: equilateral triangle with side = short side * 1.5.
                val triangleSide = side * 1.5f
                val half = triangleSide / 2f
                val triangleHeight = triangleSide * 0.8660254f
                path.moveTo(cx, cy - triangleHeight * 2f / 3f)
                path.lineTo(cx - half, cy + triangleHeight / 3f)
                path.lineTo(cx + half, cy + triangleHeight / 3f)
                path.close()
            }

            HEART -> {
                val width2 = side * 0.8f
                val height2 = width2 * 0.9f
                val left = cx - width2 / 2f
                val top = cy - height2 / 2f
                path.moveTo(cx, top + height2 * 0.28f)
                path.cubicTo(
                    cx - width2 * 0.5f, top - height2 * 0.12f,
                    left, top + height2 * 0.42f,
                    cx, top + height2,
                )
                path.cubicTo(
                    left + width2, top + height2 * 0.42f,
                    cx + width2 * 0.5f, top - height2 * 0.12f,
                    cx, top + height2 * 0.28f,
                )
                path.close()
            }

            STAR -> {
                val radius = side * 0.8f / 2f
                val inner = radius * 0.382f
                for (i in 0 until 10) {
                    val angle = (-90f + i * 36f) * Math.PI.toFloat() / 180f
                    val r = if (i % 2 == 0) radius else inner
                    val x = cx + r * cos(angle)
                    val y = cy + r * sin(angle)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }

            RECT -> return null
        }
        return path
    }

    /** Crops [bitmap] to this shape; returns the bitmap itself for [RECT]. */
    fun crop(bitmap: Bitmap): Bitmap {
        val shapePath = path(bitmap.width, bitmap.height) ?: return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.isFilterBitmap = true
        paint.isDither = true
        canvas.drawColor(0)
        canvas.drawPath(shapePath, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val rect = Rect(0, 0, bitmap.width, bitmap.height)
        canvas.drawBitmap(bitmap, rect, rect, paint)
        return out
    }
}
