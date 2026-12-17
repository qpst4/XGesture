package com.slideindex.app.overlay

import android.graphics.RectF

/**
 * 快速启动器不再收掉输入法后，如果按触钮位置算出的面板下半截落进键盘区域，就只上移到
 * 键盘顶缘之上，不改变横向位置与高度。没有键盘时原样返回，不动已有落位/钉住冻结值。
 *
 * 用真实 IME 顶缘而不是高度：悬浮窗自身窗口被限制时，键盘高度不等于它遮挡的面板坐标。
 */
internal object QuickLauncherImeAvoider {
    fun shiftAboveIme(panel: RectF, imeTopPx: Int?, gapPx: Float, topLimitPx: Float): RectF {
        val offsetY = shiftOffsetY(
            topPx = panel.top,
            bottomPx = panel.bottom,
            imeTopPx = imeTopPx,
            gapPx = gapPx,
            topLimitPx = topLimitPx,
        )
        val adjusted = RectF(panel)
        if (offsetY != 0f) adjusted.offset(0f, offsetY)
        return adjusted
    }

    /** 纯数值部分（便于不依赖 Android RectF 桩的单测）。返回值是要应用的纵向偏移。 */
    fun shiftOffsetY(
        topPx: Float,
        bottomPx: Float,
        imeTopPx: Int?,
        gapPx: Float,
        topLimitPx: Float,
    ): Float {
        if (imeTopPx == null || imeTopPx <= 0) return 0f
        val maxBottom = imeTopPx - gapPx
        val overlap = bottomPx - maxBottom
        if (overlap <= 0f) return 0f
        val desiredOffset = -overlap
        return if (topPx + desiredOffset < topLimitPx) {
            topLimitPx - topPx
        } else {
            desiredOffset
        }
    }
}
