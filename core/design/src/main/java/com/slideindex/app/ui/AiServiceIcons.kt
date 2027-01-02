package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * AI 服务功能行复用的共享图标。
 *
 * [TextScanAi] 取自 Tabler Icons `text-scan-ai`（MIT）；[InjectText] 与扩展页
 * 「注入文本」同源，均为 24 视口、1.5 圆头描边，避免和同页的 Material Symbols 混排时过粗。
 */
object AiServiceIcons {
    private fun stroked(name: String, vararg pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            pathData.forEach { data ->
                addPath(
                    pathData = PathParser().parsePathString(data).toNodes(),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.5f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val TextScanAi: ImageVector by lazy {
        stroked(
            "AiTextScanAi",
            "M8 12h4.5",
            "M8 8h6",
            "M8 16h2",
            "M3 7v-2a2 2 0 0 1 2 -2h2",
            "M3 17v2a2 2 0 0 0 2 2h2",
            "M17 3h2a2 2 0 0 1 2 2v2",
            "M14 21v-4a2 2 0 1 1 4 0v4",
            "M14 19h4",
            "M21 15v6",
        )
    }

    /** Tabler `text-plus`，与扩展页注入文本行共用 [ActionGlyphIcons.TextPlus]。 */
    val InjectText: ImageVector get() = ActionGlyphIcons.TextPlus
}
