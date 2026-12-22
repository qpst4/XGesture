package com.slideindex.app.ui.composite

import com.slideindex.app.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CompositeEditorDraftTest {

    @Test
    fun draftFor_keepsTheSameDraftAcrossEntryRecomposition() {
        val initial = CompositeActionPreset(
            id = "preset-a",
            name = "初始名称",
            actions = listOf(GestureAction.Home),
        )
        val viewModel = CompositeEditorDraftViewModel()

        val draft = viewModel.draftFor(initial)
        draft.name = "修改后的名称"
        draft.addStep(GestureAction.Back)

        assertSame(draft, viewModel.draftFor(initial))
        assertEquals("修改后的名称", draft.name)
        assertEquals(listOf(GestureAction.Home, GestureAction.Back), draft.steps.map { it.action })
    }

    @Test
    fun draft_mutations_preserveOrderAndStableIds() {
        val initial = CompositeActionPreset(
            id = "preset-b",
            name = "preset",
            actions = listOf(GestureAction.Home, GestureAction.Back, GestureAction.Recents),
        )
        val draft = CompositeEditorDraft(initial)
        val originalIds = draft.steps.map { it.id }

        draft.addStep(GestureAction.LockScreen)
        val added = draft.steps.last()
        assertEquals(originalIds.maxOrNull()!! + 1, added.id)

        draft.moveStep(fromId = added.id, toId = originalIds.first())
        assertEquals(
            listOf(GestureAction.LockScreen, GestureAction.Home, GestureAction.Back, GestureAction.Recents),
            draft.steps.map { it.action },
        )
        assertEquals(listOf(added.id) + originalIds, draft.steps.map { it.id })

        draft.removeStep(originalIds[1])
        assertEquals(
            listOf(added.id, originalIds[0], originalIds[2]),
            draft.steps.map { it.id },
        )
    }
}
