/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/**
 * 「即圈即搜」动作图标。
 *
 * 闭环轮廓取自 MiCTS 的启动图标前景（https://github.com/parallelcc/MiCTS，GPL-3.0）。
 * 上游是 108dp 的非方形 viewport（639×360）加两层 group 变换；这里折算成单个统一的
 * 24×24 viewport 变换，使 Compose Icon 与 GestureActionIconBitmap 两条渲染路径都保持同形。
 * 这里只提供单色形状：填充用黑色作为源色，实际显示跟随 XGesture 现有 Icon tint / 主题，
 * 不固定白色，也不带 MiCTS 启动图标的蓝色底板。
 */
object CircleToSearchActionIcon {
    private const val GLYPH_PATH =
        "M258.1,11c-21.2,2.1 -46.5,7.4 -51,10.8 -6.4,4.7 -6.2,15.3 0.2,19.2 3.9,2.4 8.4,2.5 23.7,0.5 99.4,-12.8 201.8,10.6 260,59.3 10.5,8.8 17.7,16.9 25.7,29 10.7,16.1 15.3,31.6 15.3,51.1 0,33.9 -15.3,64 -46.4,91.3 -42.5,37.3 -105.2,58.9 -175.8,60.5 -42.2,1 -77.5,-4 -114.3,-16.2 -28.4,-9.5 -49,-21.9 -66.6,-40.2 -22,-22.8 -31.1,-46.4 -28.7,-74.1 3.5,-40.3 38.5,-85 89.1,-113.9 38.5,-21.9 97,-36.1 145.3,-35.2 8.8,0.1 11.5,-0.3 10.2,-1.6 -0.3,-0.3 -3.8,-1.3 -7.9,-2.2 -10.8,-2.5 -55.7,-2.5 -71.9,-0 -52.5,8.1 -83.5,21.2 -119.7,50.4 -56.8,45.8 -78.2,103.5 -57.3,154.3 17.8,43.3 64.5,78.2 126.1,94.5 25.3,6.6 62.8,11.5 88.4,11.5 15.1,-0 43,-2.5 61.1,-5.5 95.4,-15.9 166.7,-66.4 189.9,-134.5 4.7,-13.7 5.9,-22.4 5.9,-40 -0.1,-14.4 -0.4,-17.7 -2.7,-26.1 -7,-26.4 -19.9,-48.2 -40.3,-67.9 -40,-38.7 -100.8,-64.2 -175.4,-73.6 -14.8,-1.8 -68.6,-2.7 -82.9,-1.4z"

    val Glyph: ImageVector by lazy {
        ImageVector.Builder(
            name = "CircleToSearchGlyph",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            group(
                scaleX = 0.03661972f,
                scaleY = 0.03661972f,
                translationX = 0.3f,
                translationY = 5.4084504f,
            ) {
                addPath(
                    pathData = PathParser().parsePathString(GLYPH_PATH).toNodes(),
                    fill = SolidColor(Color.Black),
                )
            }
        }.build()
    }
}
