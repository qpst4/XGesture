package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 库 hub 自己的图标（不属于动作类型，所以不能从 `ThinActionIcons` / 动作目录里取）。
 *
 * 「内置动作」用产品给的填充形四瓣十字；填充色写白色，实际着色由 `Icon(tint = …)` 决定，
 * 深色模式才不会是死黑。
 */
internal object LibraryHubIcons {
    private const val BuiltinActionsPath =
        "M6.5,20.75q-1.35,0-2.3-0.95T3.25,17.5T4.2,15.2t2.3-0.95H8.25V9.75H6.5q-1.35,0-2.3-0.95T3.25," +
            "6.5T4.2,4.2T6.5,3.25T8.8,4.2T9.75,6.5V8.25h4.5V6.5q0-1.35 0.95-2.3t2.3-0.95T19.8,4.2t0.95," +
            "2.3T19.8,8.8T17.5,9.75H15.75v4.5H17.5q1.35,0 2.3,0.95t0.95,2.3T19.8,19.8t-2.3,0.95T15.2," +
            "19.8t-0.95-2.3V15.75H9.75V17.5q0,1.35-0.95,2.3T6.5,20.75Zm0-1.5q0.72,0 1.24-0.51T8.25,17.5V15.75H6.5q-0.72," +
            "0-1.24,0.51T4.75,17.5t0.51,1.24T6.5,19.25Zm11,0q0.72,0 1.24-0.51t0.51-1.24t-0.51-1.24T17.5,15.75H15.75V17.5q0," +
            "0.72 0.51,1.24t1.24,0.51Zm-7.75-5h4.5V9.75H9.75v4.5Zm-3.25-6H8.25V6.5q0-0.72-0.51-1.24T6.5,4.75T5.26," +
            "5.26T4.75,6.5T5.26,7.74T6.5,8.25Zm9.25,0H17.5q0.72,0 1.24-0.51T19.25,6.5T18.74,5.26T17.5,4.75T16.26," +
            "5.26T15.75,6.5V8.25Z"

    private fun filled(name: String, pathData: String): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(Color.White),
        )
    }.build()

    /** 库 → 内置动作。 */
    val BuiltinActions: ImageVector by lazy { filled("LibraryBuiltinActions", BuiltinActionsPath) }
}
