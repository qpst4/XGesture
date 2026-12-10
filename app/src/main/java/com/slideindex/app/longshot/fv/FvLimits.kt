package com.slideindex.app.longshot.fv

/**
 * FV's length limits for a long capture, ported from `MultiCapturePanel#getMaxLength()` and
 * `#G1()`.
 *
 * Two different limits are in play, and FV derives them from opposite axes:
 *
 * - **per page** ([pageEdgeLimit]): a page is scaled down when its long edge exceeds this
 *   value, so the accumulated bitmap never grows beyond what the GPU and memory tolerate;
 *   FV applies it to the *width* of a vertical stitch and to the *height* of a horizontal one;
 * - **total** ([totalLimit]): the capture stops (with a toast) once the accumulated length
 *   reaches `base * 30`.
 *
 * The 720P ("high definition") profile caps the page width at 720 for a portrait vertical
 * stitch and the page height at 1280 otherwise; the "original" profile uses the screen
 * size instead. The total limit uses the mirror-image choice, which is what FV does even
 * though it reads oddly: a portrait vertical stitch is capped at `1280 * 30`.
 */
object FvLimits {

    /** FV's page-count factor: the total limit is `base * 30` rows. */
    const val MAX_PAGES = 30

    /** The "720P" profile's page edge. */
    const val HD_EDGE = 720

    /** The "720P" profile's cross edge (and the total base for vertical stitches). */
    const val FHD_EDGE = 1280

    /**
     * The longest edge one page may have before it is scaled down.
     *
     * @param portrait whether the device is currently in portrait
     * @param vertical whether pages are stitched vertically
     * @param highRes true for the 720P profile, false for "original size"
     */
    fun pageEdgeLimit(
        portrait: Boolean,
        vertical: Boolean,
        highRes: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): Int = if (portrait && vertical) {
        if (highRes) HD_EDGE else screenWidth
    } else {
        if (highRes) FHD_EDGE else screenHeight
    }

    /**
     * The total length at which the capture reports "reached the maximum limit".
     * FV: vertical uses the 1280/screen-height base, horizontal the 720/screen-width base.
     */
    fun totalLimit(
        vertical: Boolean,
        highRes: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): Int {
        val base = if (vertical) {
            if (highRes) FHD_EDGE else screenHeight
        } else {
            if (highRes) HD_EDGE else screenWidth
        }
        return base * MAX_PAGES
    }

    /** The edge a page is measured on for scaling: the width when vertical, the height otherwise. */
    fun measuredEdge(width: Int, height: Int, vertical: Boolean): Int =
        if (vertical) width else height

    /** Whether [width] x [height] exceeds the per-page edge limit. */
    fun exceedsPageLimit(
        width: Int,
        height: Int,
        vertical: Boolean,
        portrait: Boolean,
        highRes: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        val limit = pageEdgeLimit(portrait, vertical, highRes, screenWidth, screenHeight)
        return measuredEdge(width, height, vertical) > limit
    }
}
