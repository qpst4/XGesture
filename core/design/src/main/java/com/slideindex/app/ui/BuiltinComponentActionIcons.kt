package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 内置微件动作的定稿图标：24×24、1.5 单色描边，供 Compose 和 Canvas 渲染共用。 */
object BuiltinComponentActionIcons {
    /** 太阳、喇叭与双滑条。 */
    val BrightnessVolume: ImageVector by lazy {
        icon(
            "BuiltinBrightnessVolume",
            "M4.75 6.2a1.45 1.45 0 1 0 2.9 0a1.45 1.45 0 1 0 -2.9 0Z",
            "M9.7000 6.2000L10.6000 6.2000",
            "M7.9500 9.2311L8.4000 10.0105",
            "M4.4500 9.2311L4.0000 10.0105",
            "M2.7000 6.2000L1.8000 6.2000",
            "M4.4500 3.1689L4.0000 2.3895",
            "M7.9500 3.1689L8.4000 2.3895",
            "M13 6.2H15.2M20.3 6.2H21.5",
            "M15.95 6.2a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0Z",
            "M3.1 15.55H4.3Q4.5 15.55 4.65 15.4L6.75 13.7Q7.25 13.3 7.25 13.95V21.05Q7.25 21.7 6.75 21.3" +
                "L4.65 19.6Q4.5 19.45 4.3 19.45H3.1Q2.5 19.45 2.5 18.85V16.15Q2.5 15.55 3.1 15.55Z",
            "M9.4 15.3C10.85 16.55 10.85 18.45 9.4 19.7",
            "M13 17.5H13.7M18.8 17.5H21.5",
            "M14.45 17.5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0Z",
        )
    }

    /** 套餐卡、余额与用量仪表。 */
    val CarrierUsage: ImageVector by lazy {
        icon(
            "BuiltinCarrierUsage",
            "M6.5 3H13.85Q14.35 3 14.7 3.35L19.65 8.3Q20 8.65 20 9.15V18.5A2.5 2.5 0 0 1 17.5 21H6.5" +
                "A2.5 2.5 0 0 1 4 18.5V5.5A2.5 2.5 0 0 1 6.5 3Z",
            "M6.7 6.3L8.8 8.65L10.9 6.3M6.9 9.25H10.7M8.8 8.65V11.25",
            "M14.2 9.25H16.8",
            "M7.5 17.9A4.5 4.5 0 0 1 16.5 17.9M12 17.9L13.7 16.2",
        )
    }

    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { pathData ->
                addPath(
                    pathData = PathParser().parsePathString(pathData).toNodes(),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.5f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
