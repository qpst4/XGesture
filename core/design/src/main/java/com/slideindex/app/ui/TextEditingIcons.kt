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
    /** 剪贴板（历史 / 小窗入口），不用于“粘贴”动作。 */
    const val CLIPBOARD = "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1Z"
    const val CLIPBOARD_TYPE = "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1ZM9 12v-1h6v1M11 17h2M12 11v6"
    const val SCAN_TEXT = "M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M7 8h8M7 12h10M7 16h6"
    const val SELECT = "M3.73,4.88Q3.5,4.65 3.5,4.31T3.73,3.73T4.31,3.5T4.88,3.73T5.12,4.31T4.88,4.88T4.31,5.12T3.73,4.88Zm3.85,0Q7.35,4.65 7.35,4.31T7.58,3.73T8.15,3.5T8.73,3.73T8.96,4.31T8.73,4.88T8.15,5.12T7.58,4.88Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,3.5t0.57,0.23t0.23,0.57T12.57,4.88T12,5.12T11.43,4.88Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T15.85,3.5t0.57,0.23t0.23,0.57T16.42,4.88T15.85,5.12T15.27,4.88Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T19.69,3.5t0.57,0.23T20.5,4.31T20.27,4.88T19.69,5.12T19.12,4.88ZM3.73,8.73Q3.5,8.49 3.5,8.15T3.73,7.58T4.31,7.35T4.88,7.58T5.12,8.15T4.88,8.73T4.31,8.96T3.73,8.73Zm15.38,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23T20.5,8.15T20.27,8.73T19.69,8.96T19.12,8.73ZM3.73,12.57Q3.5,12.34 3.5,12t0.23-0.57t0.57-0.23t0.57,0.23T5.12,12T4.88,12.57T4.31,12.81T3.73,12.57Zm15.38,0Q18.88,12.34 18.88,12t0.23-0.57t0.57-0.23t0.57,0.23T20.5,12t-0.23,0.57t-0.57,0.23t-0.57-0.23ZM3.73,16.42Q3.5,16.18 3.5,15.85t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T4.88,16.42T4.31,16.65T3.73,16.42Zm15.38,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57t-0.57,0.23t-0.57-0.23ZM3.73,20.27Q3.5,20.03 3.5,19.69t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T4.88,20.27T4.31,20.5T3.73,20.27Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T8.73,20.27T8.15,20.5T7.58,20.27Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,18.88t0.57,0.23t0.23,0.57t-0.23,0.57T12,20.5t-0.57-0.23Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57T15.85,20.5t-0.57-0.23Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57T19.69,20.5t-0.57-0.23ZM9.15,16.65q-0.75,0-1.28-0.53T7.35,14.85V9.15q0-0.75 0.53-1.28T9.15,7.35h5.69q0.75,0 1.28,0.53t0.53,1.28v5.69q0,0.75-0.53,1.28t-1.28,0.53H9.15Zm0-1.5h5.69q0.13,0 0.22-0.09t0.09-0.22V9.15q0-0.13-0.09-0.22T14.85,8.85H9.15q-0.13,0-0.22,0.09T8.85,9.15v5.69q0,0.13 0.09,0.22t0.22,0.09Z"
    /** Material Symbols text_select_jump_to_beginning：选中到文档开头（光标前）。 */
    const val SELECT_BEFORE = "M19.12,20.27q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57T19.69,20.5t-0.57-0.23Zm-3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57T15.85,20.5t-0.57-0.23Zm-3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,18.88t0.57,0.23t0.23,0.57t-0.23,0.57T12,20.5t-0.57-0.23Zm-3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T8.73,20.27T8.15,20.5T7.58,20.27ZM19.12,4.88q-0.23-0.23-0.23-0.57t0.23-0.57T19.69,3.5t0.57,0.23T20.5,4.31T20.27,4.88T19.69,5.12T19.12,4.88Zm-3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T15.85,3.5t0.57,0.23t0.23,0.57T16.42,4.88T15.85,5.12T15.27,4.88Zm-3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,3.5t0.57,0.23t0.23,0.57T12.57,4.88T12,5.12T11.43,4.88Zm-3.85,0Q7.35,4.65 7.35,4.31T7.58,3.73T8.15,3.5T8.73,3.73T8.96,4.31T8.73,4.88T8.15,5.12T7.58,4.88ZM3.72,20.28Q3.5,20.07 3.5,19.75V4.25q0-0.32 0.22-0.53T4.25,3.5T4.78,3.72T5,4.25v15.5q0,0.32-0.22,0.53T4.25,20.5T3.72,20.28Zm9.23-7.53l1.31,1.32q0.21,0.21 0.21,0.52t-0.23,0.53q-0.21,0.21-0.53,0.2t-0.53-0.21l-2.48-2.48Q10.44,12.36 10.44,12t0.27-0.63l2.48-2.48q0.21-0.21 0.53-0.21t0.53,0.2q0.23,0.22 0.23,0.53T14.26,9.93l-1.31,1.32h6.8q0.32,0 0.53,0.22T20.5,12t-0.22,0.53t-0.53,0.22h-6.8Z"
    /** Material Symbols text_select_jump_to_end：选中到文档结尾（光标后）。 */
    const val SELECT_AFTER = "M3.73,4.88Q3.5,4.65 3.5,4.31T3.73,3.73T4.31,3.5T4.88,3.73T5.12,4.31T4.88,4.88T4.31,5.12T3.73,4.88Zm3.85,0Q7.35,4.65 7.35,4.31T7.58,3.73T8.15,3.5T8.73,3.73T8.96,4.31T8.73,4.88T8.15,5.12T7.58,4.88Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,3.5t0.57,0.23t0.23,0.57T12.57,4.88T12,5.12T11.43,4.88Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T15.85,3.5t0.57,0.23t0.23,0.57T16.42,4.88T15.85,5.12T15.27,4.88ZM3.73,20.27Q3.5,20.03 3.5,19.69t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T4.88,20.27T4.31,20.5T3.73,20.27Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57T8.73,20.27T8.15,20.5T7.58,20.27Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57T12,18.88t0.57,0.23t0.23,0.57t-0.23,0.57T12,20.5t-0.57-0.23Zm3.85,0q-0.23-0.23-0.23-0.57t0.23-0.57t0.57-0.23t0.57,0.23t0.23,0.57t-0.23,0.57T15.85,20.5t-0.57-0.23ZM19,19.75V4.25q0-0.32 0.22-0.53T19.75,3.5t0.53,0.22T20.5,4.25v15.5q0,0.32-0.22,0.53T19.75,20.5t-0.53-0.22T19,19.75Zm-14.75-7q-0.32,0-0.53-0.22T3.5,12t0.22-0.53t0.53-0.22h6.8L9.74,9.93Q9.53,9.72 9.52,9.41T9.75,8.87q0.21-0.21 0.53-0.2t0.53,0.21l2.48,2.48q0.27,0.27 0.27,0.63t-0.27,0.63l-2.48,2.48q-0.21,0.21-0.53,0.21t-0.53-0.2Q9.52,14.9 9.52,14.59t0.21-0.52l1.31-1.32H4.25Z"
    const val BACKSPACE = "M13.83,13.05l2.07,2.07q0.21,0.21 0.52,0.21t0.53-0.21t0.22-0.53t-0.22-0.53L14.88,12l2.07-2.07q0.21-0.21 0.21-0.52T16.95,8.87T16.43,8.66T15.9,8.87l-2.07,2.07L11.75,8.87q-0.21-0.21-0.52-0.21T10.7,8.87T10.48,9.4T10.7,9.93L12.77,12L10.7,14.07q-0.21,0.21-0.21,0.52t0.21,0.53t0.53,0.22t0.53-0.22l2.07-2.07ZM9.09,19.5q-0.43,0-0.81-0.19T7.64,18.79L3.32,13.09Q2.95,12.61 2.95,12t0.37-1.09L7.64,5.21Q7.89,4.88 8.27,4.69T9.09,4.5H19.69q0.75,0 1.28,0.53T21.5,6.31V17.69q0,0.75-0.53,1.28T19.69,19.5H9.09Zm0-1.5H19.69q0.13,0 0.22-0.09T20,17.69V6.31q0-0.13-0.09-0.22T19.69,6H9.09Q9.01,6 8.95,6.03T8.84,6.12L4.52,11.81Q4.45,11.89 4.45,12t0.07,0.19l4.32,5.69q0.05,0.06 0.11,0.09T9.09,18Zm3.13-6Z"
    const val CLEAR_ALL = "M4.25,16.44q-0.32,0-0.53-0.22T3.5,15.69t0.22-0.53t0.53-0.22H15.87q0.32,0 0.53,0.22t0.22,0.53t-0.22,0.53t-0.53,0.22H4.25Zm1.93-3.69q-0.32,0-0.53-0.22T5.43,12t0.22-0.53t0.53-0.22H17.81q0.32,0 0.53,0.22T18.56,12t-0.22,0.53t-0.53,0.22H6.18ZM8.13,9.06q-0.32,0-0.53-0.22T7.38,8.31T7.59,7.77T8.13,7.56H19.75q0.32,0 0.53,0.22T20.5,8.31T20.28,8.84T19.75,9.06H8.13Z"
    /** 自绘：左侧叉掉光标前内容，中间 I-beam 光标，右侧保留光标后的文本行。 */
    const val CLEAR_BEFORE = "M15,4V20 M13,4H17 M13,20H17 M4,8L10,16 M10,8L4,16 M19,7H23 M19,12H23 M19,17H23"
    const val CURSOR = "M9,3 L15,3 M12,3 L12,21 M9,21 L15,21 M6,9 L3,12 L6,15 M18,9 L21,12 L18,15"
    const val WORD = "M3,19 L21,19 M5,15 L8,5 L11,15 M6,12 L10,12 M14,5 L14,15 M14,11 C21,5 23,18 14,15"
    /** 文本编辑入口：Lucide text-cursor-input。 */
    const val TOOLBAR = "M12 20h-1a2 2 0 0 1-2-2 2 2 0 0 1-2 2H6M13 8h7a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2h-7M5 16H4a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2h1M6 4h1a2 2 0 0 1 2 2 2 2 0 0 1 2-2h1M9 6v12"

    fun vector(name: String, data: String): ImageVector = ImageVector.Builder(
        name, 24.dp, 24.dp, 24f, 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(data).toNodes(),
            stroke = SolidColor(Color.White), strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    private fun filledVector(name: String, data: String): ImageVector = ImageVector.Builder(
        name, 24.dp, 24.dp, 24f, 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(data).toNodes(),
            fill = SolidColor(Color.White),
        )
    }.build()

    val Undo by lazy { vector("TextUndo", UNDO) }
    val Redo by lazy { vector("TextRedo", REDO) }
    val Copy by lazy { vector("TextCopy", COPY) }
    val Cut by lazy { vector("TextCut", CUT) }
    val Paste by lazy { vector("TextPaste", PASTE) }
    val Clipboard by lazy { vector("TextClipboard", CLIPBOARD) }
    val ClipboardType by lazy { vector("TextClipboardType", CLIPBOARD_TYPE) }
    val ScanText by lazy { vector("TextScanText", SCAN_TEXT) }
    val SelectAll by lazy { filledVector("TextSelectAll", SELECT) }
    val SelectBefore by lazy { filledVector("TextSelectBeforeCursor", SELECT_BEFORE) }
    val SelectAfter by lazy { filledVector("TextSelectAfterCursor", SELECT_AFTER) }
    val Delete by lazy { filledVector("TextBackspace", BACKSPACE) }
    val ClearAll by lazy { filledVector("TextClearAll", CLEAR_ALL) }
    val ClearBeforeCursor by lazy { vector("TextClearBeforeCursor", CLEAR_BEFORE) }
    val Cursor by lazy { vector("TextCursor", CURSOR) }
    val Word by lazy { vector("TextWord", WORD) }
    val Toolbar by lazy { vector("TextEditingCursorInput", TOOLBAR) }
}
