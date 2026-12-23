/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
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
 * 尾笔局部下移约 0.2 个视口单位，为加粗后的重叠笔画保留间隙。
 */
object CircleToSearchActionIcon {
    private const val GLYPH_SCALE = 0.03661972f

    // 24×24 网格上的轮廓描边宽度：将原图最粗处约 1.08 加到约 1.5，保留粗细变化。
    private const val OUTLINE_STROKE_WIDTH = 0.42f

    private const val GLYPH_PATH =
        "M258.1 11C236.9 13.1 211.6 18.4 207.1 21.8C200.7 26.5 200.9 37.1 207.3 41C211.2 43.4 215.7 43.5 231 41.5C330.4" +
            " 28.7 432.8 52.1 491 100.8C501.5 109.6 508.7 117.7 516.7 129.8C527.4 145.9 532 161.4 532 180.9C532 214.8 516.7" +
            " 244.9 485.6 272.2C443.1 309.5 380.4 331.1 309.8 332.7C267.6 333.7 232.3 328.7 195.5 316.5C167.1 307 146.5 " +
            "294.6 128.9 276.3C106.9 253.5 97.8 229.9 100.2 202.2C103.7 161.9 138.7 117.2 189.3 88.3C227.8 68.5846 286.3 " +
            "56.5692 334.6 58.5615C343.4 58.6615 346.1 58.2615 344.8 56.9615C344.5 56.6615 341 55.6615 336.9 54.7615C326.1 " +
            "52.2615 281.2 52.2615 265 54.7615C212.5 60.6769 181.5 71.5923 145.3 99.7C88.5 145.5 67.1 203.2 88 254C105.8 " +
            "297.3 152.5 332.2 214.1 348.5C239.4 355.1 276.9 360 302.5 360C317.6 360 345.5 357.5 363.6 354.5C459 338.6 " +
            "530.3 288.1 553.5 220C558.2 206.3 559.4 197.6 559.4 180C559.3 165.6 559 162.3 556.7 153.9C549.7 127.5 536.8 " +
            "105.7 516.4 86C476.4 47.3 415.6 21.8 341 12.4C326.2 10.6 272.4 9.7 258.1 11Z"

    val Glyph: ImageVector by lazy {
        ImageVector.Builder(
            name = "CircleToSearchGlyph",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            group(
                scaleX = GLYPH_SCALE,
                scaleY = GLYPH_SCALE,
                translationX = 0.3f,
                translationY = 5.4084504f,
            ) {
                addPath(
                    pathData = PathParser().parsePathString(GLYPH_PATH).toNodes(),
                    fill = SolidColor(Color.Black),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = OUTLINE_STROKE_WIDTH / GLYPH_SCALE,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }
}
