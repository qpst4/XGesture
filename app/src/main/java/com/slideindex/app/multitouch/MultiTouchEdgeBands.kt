package com.slideindex.app.multitouch

/**
 * 「避开屏幕边缘」的四边留白。
 *
 * 留白宽度由用户在全局触控页控制（默认 5mm），但该边有启用中的触钮时会自动加宽到
 * 「该侧最宽触钮 + 4dp」：默认 20dp 的触钮按用户滑条值算，36dp / 顶部 72dp 的
 * 触钮会被完整覆盖，用户改触钮宽度后不需要再回来改留白。
 *
 * 只取「当前屏幕方向」下的触钮；横屏布局未初始化时由调用方先回退到竖屏。
 */
object MultiTouchEdgeBands {

    /** 用户滑条的默认值：GMD 的 5mm。 */
    const val DEFAULT_BASE_MM = 5f

    /** 用户可调范围。 */
    const val MIN_BASE_MM = 0f
    const val MAX_BASE_MM = 20f

    /** 在触钮宽度之外再留一点余量，避免指尖落点在边界上。 */
    const val MARGIN_DP = 4f

    fun compute(
        leftWidthDp: Float,
        topWidthDp: Float,
        rightWidthDp: Float,
        bottomWidthDp: Float,
        density: Float,
        densityDpi: Int,
        baseMm: Float = DEFAULT_BASE_MM,
    ): MultiTouchTriggerFilter.EdgeBands {
        val safeDpi = densityDpi.coerceAtLeast(1)
        val basePx = (baseMm.coerceIn(MIN_BASE_MM, MAX_BASE_MM) / 25.4f * safeDpi)
            .toInt()
            .coerceAtLeast(0)
        val safeDensity = density.takeIf { it > 0f } ?: 1f
        val marginPx = (MARGIN_DP * safeDensity).toInt()
        fun band(widthDp: Float): Int {
            if (widthDp <= 0f) return basePx
            return maxOf(basePx, (widthDp * safeDensity).toInt() + marginPx)
        }
        return MultiTouchTriggerFilter.EdgeBands(
            leftPx = band(leftWidthDp),
            topPx = band(topWidthDp),
            rightPx = band(rightWidthDp),
            bottomPx = band(bottomWidthDp),
        )
    }
}
