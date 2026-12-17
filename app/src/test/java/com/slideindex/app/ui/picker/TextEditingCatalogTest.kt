package com.slideindex.app.ui.picker

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionCenterTab
import org.junit.Assert.*
import org.junit.Test

class TextEditingCatalogTest {
    private val textEditingTypes = setOf(
        GestureActionType.TEXT_UNDO,
        GestureActionType.TEXT_REDO,
        GestureActionType.TEXT_COPY,
        GestureActionType.TEXT_CUT,
        GestureActionType.TEXT_SELECT_ALL,
        GestureActionType.TEXT_DELETE,
        GestureActionType.TEXT_CLEAR_ALL,
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR,
        GestureActionType.SELECT_BEFORE_CURSOR,
        GestureActionType.SELECT_AFTER_CURSOR,
        GestureActionType.SELECT_WORD_AT_CURSOR,
        GestureActionType.EDIT_TOOLBAR,
        GestureActionType.MOVE_CURSOR,
        GestureActionType.CLIPBOARD_PASTE,
    )

    @Test fun allTextEditingActionsAreClassifiedAndExposedInTheLibrary() {
        assertEquals(14, textEditingTypes.size)
        for (type in textEditingTypes) {
            assertEquals(GestureActionCategory.TextEditing, GestureActionCatalog.categoryOf(GestureAction.from(type, "")))
            assertTrue(GestureActionCatalog.actionDisplayOrder().contains(type))
            assertEquals(ActionCenterTab.ADVANCED, ActionCenterCatalog.tabFor(type))
        }
        assertTrue(GestureActionType.MOVE_CURSOR.needsConfigOnBind)
        assertFalse(GestureActionType.TEXT_COPY.needsConfigOnBind)
        // 粘贴只保留旧动作（ID 86）；158 仅作历史别名解析。
        assertEquals(1, GestureActionCatalog.actionDisplayOrder().count { it == GestureActionType.CLIPBOARD_PASTE })
        assertEquals(1, ActionCenterCatalog.entries.count { it.type == GestureActionType.CLIPBOARD_PASTE })
        assertFalse(GestureActionType.entries.any { it.id == 158 })
    }

    @Test fun bothCatalogsExposeTextActionsForEverySlotPolicy() {
        val policies = listOf(ActionPickerCatalogPolicy.EdgeGesture) + SlotPickerKind.entries.map { ActionPickerCatalogPolicy.Slot(it) }
        for (scope in GestureActionCatalogScope.entries) for (policy in policies) {
            val actual = GestureActionCatalog.build(scope = scope, catalogPolicy = policy).map { it.type }.toSet()
            assertTrue("$scope / $policy", actual.containsAll(textEditingTypes))
            assertTrue(GestureActionType.CLIPBOARD_PASTE in actual)
        }
    }
}
