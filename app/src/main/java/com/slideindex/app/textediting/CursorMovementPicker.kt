package com.slideindex.app.textediting

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.CursorMovement
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import top.yukonga.miuix.kmp.basic.BasicComponent

fun cursorMovementLabelRes(movement: CursorMovement): Int = when (movement) {
    CursorMovement.PREVIOUS_CHARACTER -> R.string.cursor_previous_character
    CursorMovement.NEXT_CHARACTER -> R.string.cursor_next_character
    CursorMovement.PREVIOUS_WORD -> R.string.cursor_previous_word
    CursorMovement.NEXT_WORD -> R.string.cursor_next_word
    CursorMovement.PREVIOUS_LINE -> R.string.cursor_previous_line
    CursorMovement.NEXT_LINE -> R.string.cursor_next_line
    CursorMovement.PARAGRAPH_START -> R.string.cursor_paragraph_start
    CursorMovement.PARAGRAPH_END -> R.string.cursor_paragraph_end
    CursorMovement.TEXT_START -> R.string.cursor_text_start
    CursorMovement.TEXT_END -> R.string.cursor_text_end
}

@Composable
fun CursorMovementOptions(onPick: (CursorMovement) -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
        CursorMovement.entries.forEach { movement ->
            BasicComponent(
                title = stringResource(cursorMovementLabelRes(movement)),
                summary = stringResource(R.string.text_editing_move_summary),
                onClick = { onPick(movement) },
                insideMargin = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            )
        }
    }
}

/** Value chooser inside an existing overlay; does not create an Activity dialog window. */
@Composable
fun CursorMovementInlinePicker(
    onCancel: () -> Unit,
    onPick: (CursorMovement) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        MiuixDialogActionsRow(listOf(MiuixDialogAction(stringResource(android.R.string.cancel), onCancel)))
        CursorMovementOptions(onPick)
    }
}

/** Lives in the shared grid cell, so every host receives the configured action. */
@Composable
fun rememberCursorMovementPicker(): ((GestureAction) -> Unit) -> Unit {
    var pending by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
    if (pending != null) {
        MiuixAdaptiveDialog(
            title = stringResource(R.string.action_move_cursor),
            summary = stringResource(R.string.text_editing_move_summary),
            onDismissRequest = { pending = null },
            actions = listOf(MiuixDialogAction(stringResource(android.R.string.cancel), { pending = null })),
        ) {
            CursorMovementOptions { movement ->
                val callback = pending
                pending = null
                callback?.invoke(GestureAction.MoveCursor(movement))
            }
        }
    }
    return remember { { callback -> pending = callback } }
}
