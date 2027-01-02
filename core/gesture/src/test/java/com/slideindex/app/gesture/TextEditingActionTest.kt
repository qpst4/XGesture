package com.slideindex.app.gesture

import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.overlay.PanelSide
import org.junit.Assert.*
import org.junit.Test

class TextEditingActionTest {
    @Test fun cursorBindingsRetainTheirConfiguredMeaning() {
        for (movement in CursorMovement.entries) {
            val action = GestureAction.MoveCursor(movement)
            assertEquals(action, GestureAction.from(action.type, action.payload))
        }
        assertEquals(GestureAction.MoveCursor(), GestureAction.from(GestureActionType.MOVE_CURSOR, "unknown"))
    }

    @Test fun textActionsRoundTripWithoutChangingExistingIds() {
        val actions = listOf(GestureAction.TextUndo, GestureAction.TextRedo, GestureAction.TextCopy,
            GestureAction.TextCut, GestureAction.TextSelectAll, GestureAction.TextDelete,
            GestureAction.SelectWordAtCursor, GestureAction.EditToolbar)
        for (action in actions) assertEquals(action, GestureAction.from(action.type, action.payload))
        val ids = GestureActionType.entries.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(86, GestureAction.ClipboardPaste.type.id)
    }

    @Test fun legacyTextPasteIdDecodesAsClipboardPasteEverywhere() {
        assertEquals(GestureActionType.CLIPBOARD_PASTE, GestureActionType.fromId(158))
        assertEquals(GestureActionType.CLIPBOARD_PASTE, GestureActionType.fromStoredId(158))
        assertEquals(
            GestureAction.ClipboardPaste,
            GestureAction.from(GestureActionType.fromId(158), ""),
        )
        val composite = GestureAction.Composite.parse("158\u001E0\u001E")
        assertEquals(listOf(GestureAction.ClipboardPaste), composite.actions)
        val snapshot = GestureSlotClipboardCodec.decode("xgesture-slot:1:158|DEFAULT|eA")
        assertEquals(GestureAction.ClipboardPaste, snapshot?.action)
        assertEquals(GestureTriggerMode.DEFAULT, snapshot?.triggerMode)
        val rule = GestureRule.slot(
            side = PanelSide.entries.first(),
            trigger = GestureTriggerType.entries.first(),
            action = GestureAction.ClipboardPaste,
        )
        val legacyRule = GestureRuleCodec.encode(rule).replace("\u001F86\u001F", "\u001F158\u001F")
        assertEquals(GestureAction.ClipboardPaste, GestureRuleCodec.decode(legacyRule)?.action)
        val legacyLauncherPayload = "158${QuickLauncherItemCodec.SHORTCUT_PAYLOAD_SEP}"
        assertEquals(
            GestureAction.ClipboardPaste,
            QuickLauncherItemCodec.parseActionPayload(legacyLauncherPayload),
        )
    }

    @Test fun retiredActionIdsAreReservedAndDecodeAsNone() {
        listOf(179, 180).forEach { id ->
            assertTrue(GestureActionType.entries.none { it.id == id })
            assertEquals(GestureActionType.NONE, GestureActionType.fromId(id))
            assertEquals(
                GestureAction.None,
                GestureAction.from(GestureActionType.fromId(id), ""),
            )
        }
    }
}
