package com.slideindex.app.longshot.fv

/**
 * The rectangle a long capture is taken from, in screen coordinates (the same space as
 * [android.view.MotionEvent.getRawX] / [android.view.MotionEvent.getRawY]).
 *
 * Ported from FV's `MultiCapturePanel.N` editing rules:
 * - every edge may be dragged, but the rectangle never becomes thinner than [MIN_SIZE_DP]
 *   on either axis;
 * - the whole rectangle may be moved, clamped per axis so it never leaves the screen;
 * - the default rectangle starts below the status bar (unless the caller keeps the
 *   notification bar), spans the full width, and stops at the bottom of the screen.
 *
 * The type is intentionally plain (no Android `Rect`) so the editing rules can be unit
 * tested on the JVM; the overlay converts to `android.graphics.Rect` at the edges.
 */
data class FvRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {

    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0

    fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom

    /** Moves the whole rectangle by ([dx], [dy]), clamped so it stays inside [bounds]. */
    fun moveBy(dx: Int, dy: Int, bounds: FvRegion): FvRegion {
        val clampedDx = dx.coerceIn(bounds.left - left, bounds.right - right)
        val clampedDy = dy.coerceIn(bounds.top - top, bounds.bottom - bottom)
        return FvRegion(left + clampedDx, top + clampedDy, right + clampedDx, bottom + clampedDy)
    }

    /** Drags the left edge to [x]; the right edge and the minimum width are respected. */
    fun dragLeft(x: Int, minSize: Int, bounds: FvRegion): FvRegion =
        copy(left = x.coerceIn(bounds.left, right - minSize))

    fun dragRight(x: Int, minSize: Int, bounds: FvRegion): FvRegion =
        copy(right = x.coerceIn(left + minSize, bounds.right))

    fun dragTop(y: Int, minSize: Int, bounds: FvRegion): FvRegion =
        copy(top = y.coerceIn(bounds.top, bottom - minSize))

    fun dragBottom(y: Int, minSize: Int, bounds: FvRegion): FvRegion =
        copy(bottom = y.coerceIn(top + minSize, bounds.bottom))

    /** Clamps the whole rectangle into [bounds], shrinking it if it does not fit. */
    fun clampedTo(bounds: FvRegion): FvRegion = FvRegion(
        left = left.coerceIn(bounds.left, bounds.right),
        top = top.coerceIn(bounds.top, bounds.bottom),
        right = right.coerceIn(bounds.left, bounds.right),
        bottom = bottom.coerceIn(bounds.top, bounds.bottom),
    )

    companion object {
        /** FV refuses to shrink a capture region below 25dp on either axis. */
        const val MIN_SIZE_DP = 25

        /**
         * The rectangle a capture starts with: full width, top at [topInset] (the status
         * bar, or zero when the notification bar is kept) and bottom at [screenHeight].
         * [sideInset] is the 4dp/6dp inset FV applies for WeChat, QQ and the fully
         * automatic mode (so a stray edge swipe does not eat the page margin).
         */
        fun default(screenWidth: Int, screenHeight: Int, topInset: Int, sideInset: Int = 0): FvRegion {
            val inset = sideInset.coerceAtLeast(0)
            return FvRegion(
                left = inset,
                top = topInset.coerceAtLeast(0),
                right = (screenWidth - inset).coerceAtLeast(inset + 1),
                bottom = screenHeight.coerceAtLeast(topInset + 1),
            )
        }
    }
}
