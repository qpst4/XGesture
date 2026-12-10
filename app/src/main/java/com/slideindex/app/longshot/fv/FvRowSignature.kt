package com.slideindex.app.longshot.fv

import kotlin.math.abs

/**
 * The per-row signature FV's `ImageStitcher` compares pages by.
 *
 * A row is reduced to the sum of R+G+B over a horizontal window, which is enough to tell
 * one row of content from another while staying insensitive to a moving clock or a spinner
 * (their pixels cover a tiny part of the window). Ported verbatim from FV 1.7.0
 * `o5/f.java#d(Bitmap)`:
 *
 * - the window starts at x = [START_X] (a fixed 150 *pixels*, not dp — FV's odd choice,
 *   kept so the signatures match FV's numbers on the same screen);
 * - it ends at `width - width/4`, i.e. the right quarter of the image is ignored
 *   (scrollbars, edge decorations);
 * - a row sums `(r + g + b)` for every pixel in the window, in the 0..765 range per pixel.
 */
object FvRowSignature {

    /** First column sampled; FV uses a literal 150 (was `FTPReply.FILE_STATUS_OK`). */
    const val START_X = 150

    /**
     * Two rows whose sums differ by less than this count as the same row. FV uses 4000
     * against sums in the hundreds of thousands, which tolerates anti-aliasing and
     * re-sampling after a fractional scroll.
     */
    const val SAME_ROW_DELTA = 4000

    /** Whether two row sums count as the same row. */
    fun sameRow(a: Int, b: Int): Boolean = abs(a - b) < SAME_ROW_DELTA

    /**
     * Signs every row of an ARGB pixel buffer. [pixels] must hold `width * height` pixels
     * in row-major order, as produced by `Bitmap.getPixels`.
     */
    fun of(pixels: IntArray, width: Int, height: Int): IntArray {
        require(width > 0 && height > 0) { "empty frame" }
        require(pixels.size >= width * height) { "pixels shorter than $width x $height" }
        val signature = IntArray(height)
        for (y in 0 until height) {
            signature[y] = sumRow(pixels, y * width, width)
        }
        return signature
    }

    /** Signs one row that starts at [offset] in [pixels] and is [width] pixels wide. */
    fun sumRow(pixels: IntArray, offset: Int, width: Int): Int {
        val quarter = width / 4
        val skipLeft = width >= quarter * 2
        val fromX = if (skipLeft) START_X else 0
        val toX = if (skipLeft) width - quarter else width
        if (fromX >= toX) return 0
        var sum = 0
        for (x in fromX until toX) {
            val pixel = pixels[offset + x]
            sum += ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
        }
        return sum
    }
}
