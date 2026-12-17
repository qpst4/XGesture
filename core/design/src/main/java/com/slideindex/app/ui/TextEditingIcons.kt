package com.slideindex.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Shared path data for Compose action cells and the native non-focusable toolbar. */
object TextEditingIcons {
    const val UNDO = "M8,5 L3,10 L8,15 M3,10 L14,10 C22,10 22,21 14,21 L9,21"
    const val REDO = "M16,5 L21,10 L16,15 M21,10 L10,10 C2,10 2,21 10,21 L15,21"
    const val COPY = "M8,8 L20,8 L20,21 L8,21 Z M16,4 L4,4 L4,17"
    const val CUT = "M9,8 L20,20 M9,16 L20,4 M9,6 A3,3 0,1 1,3,6 A3,3 0,1 1,9,6 M9,18 A3,3 0,1 1,3,18 A3,3 0,1 1,9,18"
    const val PASTE = "M9,5 L5,5 L5,21 L19,21 L19,5 L15,5 M9,3 L15,3 L15,7 L9,7 Z"
    const val SELECT = "M3,6 L3,3 L6,3 M10,3 L14,3 M18,3 L21,3 L21,6 M21,10 L21,14 M21,18 L21,21 L18,21 M14,21 L10,21 M6,21 L3,21 L3,18 M3,14 L3,10 M8,8 L16,8 L16,16 L8,16 Z"
    const val DELETE = "M4,6 L20,6 M9,6 L9,3 L15,3 L15,6 M6,6 L7,21 L17,21 L18,6 M10,10 L10,17 M14,10 L14,17"
    const val CURSOR = "M9,3 L15,3 M12,3 L12,21 M9,21 L15,21 M6,9 L3,12 L6,15 M18,9 L21,12 L18,15"
    const val WORD = "M3,19 L21,19 M5,15 L8,5 L11,15 M6,12 L10,12 M14,5 L14,15 M14,11 C21,5 23,18 14,15"
    const val TOOLBAR = "M3,4 L21,4 L21,20 L3,20 Z M3,12 L21,12 M9,4 L9,20 M15,4 L15,20"

    fun vector(name: String, data: String): ImageVector = ImageVector.Builder(
        name, 24.dp, 24.dp, 24f, 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(data).toNodes(),
            stroke = SolidColor(Color.White), strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    val Undo by lazy { vector("TextUndo", UNDO) }
    val Redo by lazy { vector("TextRedo", REDO) }
    val Copy by lazy { vector("TextCopy", COPY) }
    val Cut by lazy { vector("TextCut", CUT) }
    val Paste by lazy { vector("TextPaste", PASTE) }
    val SelectAll by lazy { vector("TextSelectAll", SELECT) }
    val Delete by lazy { vector("TextDelete", DELETE) }
    val Cursor by lazy { vector("TextCursor", CURSOR) }
    val Word by lazy { vector("TextWord", WORD) }
    val Toolbar by lazy { vector("TextToolbar", TOOLBAR) }
}
