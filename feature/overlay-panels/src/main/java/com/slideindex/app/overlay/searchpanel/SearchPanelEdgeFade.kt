package com.slideindex.app.overlay.searchpanel

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** 贴住悬浮 chrome 的一侧渐隐高度：底部要让出引擎坞的圆角与阴影。 */
val SearchPanelEdgeFadeBottom = 28.dp

/** 列表另一侧的渐隐高度（顶部对着面板边缘，不需要那么长）。 */
val SearchPanelEdgeFadeTop = 16.dp

/**
 * 滚动列表的"软边"：把内容本身按竖向渐隐**擦掉**（DstIn），露出真实背景。
 *
 * 为什么需要：候选列表与引擎坞/搜索框之间只有 10dp 间距，滚动容器的可视区就止步在那里，
 * 半张卡片会被容器 bounds 裁成一条直线（用户看到的是"被搜索引擎区域顶边切断"）。
 * 这一层让内容在到达边界前淡出，切口消失，同时保住背后真实的毛玻璃/压暗背景
 * （不是画一条底色渐变，避免色块感）。
 *
 * [topPx] / [bottomPx] 传 0 表示该侧不做渐隐；调用点必须只在"该侧还有内容没露出"时给值，
 * 否则短列表的最后一张卡会被凭空淡掉一半。
 */
fun Modifier.verticalEdgeFade(topPx: Float, bottomPx: Float): Modifier {
    if (topPx <= 0f && bottomPx <= 0f) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val height = size.height
            if (height <= 0f) return@drawWithContent
            // 两侧各自最多吃掉一半，保证渐变停靠点单调递增。
            val top = topPx.coerceIn(0f, height / 2f)
            val bottom = bottomPx.coerceIn(0f, height / 2f)
            val stops = ArrayList<Pair<Float, Color>>(4)
            fun addStop(position: Float, color: Color) {
                val clamped = position.coerceIn(0f, 1f)
                if (stops.isEmpty() || clamped > stops.last().first) {
                    stops.add(clamped to color)
                }
            }
            if (top > 0f) {
                addStop(0f, Color.Transparent)
                addStop(top / height, Color.Black)
            } else {
                addStop(0f, Color.Black)
            }
            if (bottom > 0f) {
                addStop(1f - bottom / height, Color.Black)
                addStop(1f, Color.Transparent)
            } else {
                addStop(1f, Color.Black)
            }
            drawRect(
                brush = Brush.verticalGradient(colorStops = stops.toTypedArray()),
                blendMode = BlendMode.DstIn,
            )
        }
}
