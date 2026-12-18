package com.slideindex.app.textediting

/**
 * Position bounds for the edge-draggable text editing toolbar.
 *
 * Horizontal movement can leave part of the window off-screen, but the specified
 * visible strip must remain reachable. Vertical movement may push the bottom part
 * below the screen, matching floating components; the top is never pushed above 0.
 */
internal object TextEditingToolbarGeometry {
    fun clampX(desired: Int, width: Int, screenWidth: Int, minVisibleWidth: Int): Int {
        if (width <= 0) return desired
        val visible = minVisibleWidth.coerceIn(1, width)
        val minX = -(width - visible)
        val maxX = (screenWidth - visible).coerceAtLeast(minX)
        return desired.coerceIn(minX, maxX)
    }

    fun clampY(desired: Int, height: Int, screenHeight: Int, minVisibleHeight: Int): Int {
        if (height <= 0) return desired.coerceAtLeast(0)
        val visible = minVisibleHeight.coerceIn(1, height)
        return desired.coerceIn(0, (screenHeight - visible).coerceAtLeast(0))
    }
}
