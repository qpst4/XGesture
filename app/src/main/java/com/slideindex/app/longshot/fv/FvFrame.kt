package com.slideindex.app.longshot.fv

import android.graphics.Bitmap
import android.graphics.Canvas

/**
 * Bitmap plumbing for the FV capture loop: cropping the frame to the selected region,
 * signing rows, joining pages and cutting the overlapping strips.
 *
 * Kept separate from [FvImageStitcher] so the stitching rules stay unit-testable and the
 * pixel work stays in one place.
 */
internal object FvFrame {

    /** The frame cropped to [region], clamped to the bitmap. Null when nothing is left. */
    fun cropRegion(full: Bitmap, region: FvRegion): Bitmap? {
        val left = region.left.coerceIn(0, full.width)
        val top = region.top.coerceIn(0, full.height)
        val right = region.right.coerceIn(left, full.width)
        val bottom = region.bottom.coerceIn(top, full.height)
        if (right - left <= 0 || bottom - top <= 0) return null
        return Bitmap.createBitmap(full, left, top, right - left, bottom - top)
    }

    /** FV's row signature of a bitmap (`o5/f.d`). */
    fun signature(bitmap: Bitmap): IntArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return FvRowSignature.of(pixels, width, height)
    }

    /** Keeps the top [rows] rows. */
    fun cropTop(bitmap: Bitmap, rows: Int): Bitmap {
        val keep = rows.coerceIn(1, bitmap.height)
        if (keep == bitmap.height) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, keep)
    }

    /** Drops the top [rows] rows. */
    fun cropFromTop(bitmap: Bitmap, rows: Int): Bitmap {
        val cut = rows.coerceIn(0, bitmap.height - 1)
        if (cut == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, cut, bitmap.width, bitmap.height - cut)
    }

    /** Drops the bottom [rows] rows. */
    fun cropFromBottom(bitmap: Bitmap, rows: Int): Bitmap {
        val cut = rows.coerceIn(0, bitmap.height - 1)
        if (cut == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height - cut)
    }

    /** Drops the left [columns] columns. */
    fun cropFromLeft(bitmap: Bitmap, columns: Int): Bitmap {
        val cut = columns.coerceIn(0, bitmap.width - 1)
        if (cut == 0) return bitmap
        return Bitmap.createBitmap(bitmap, cut, 0, bitmap.width - cut, bitmap.height)
    }

    /** Drops the right [columns] columns. */
    fun cropFromRight(bitmap: Bitmap, columns: Int): Bitmap {
        val cut = columns.coerceIn(0, bitmap.width - 1)
        if (cut == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width - cut, bitmap.height)
    }

    /** Joins two pages vertically (or horizontally), as FV's `w0.f`. */
    fun join(
        first: Bitmap,
        second: Bitmap,
        vertical: Boolean,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888,
    ): Bitmap {
        val width = if (vertical) maxOf(first.width, second.width) else first.width + second.width
        val height = if (vertical) first.height + second.height else maxOf(first.height, second.height)
        val out = Bitmap.createBitmap(width, height, config)
        val canvas = Canvas(out)
        canvas.drawBitmap(first, 0f, 0f, null)
        if (vertical) {
            canvas.drawBitmap(second, 0f, first.height.toFloat(), null)
        } else {
            canvas.drawBitmap(second, first.width.toFloat(), 0f, null)
        }
        return out
    }

    /**
     * Scales the bitmap down so its measured edge ([vertical] -> width, else height) fits
     * [limit]. Returns the same instance when it already fits.
     */
    fun fitEdge(bitmap: Bitmap, vertical: Boolean, limit: Int): Bitmap {
        val edge = if (vertical) bitmap.width else bitmap.height
        if (edge <= limit || limit <= 0) return bitmap
        val scale = limit.toFloat() / edge
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}
