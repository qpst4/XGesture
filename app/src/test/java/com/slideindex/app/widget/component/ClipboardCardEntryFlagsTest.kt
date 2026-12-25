package com.slideindex.app.widget.component

import com.slideindex.app.clipboard.ClipboardEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏 / 置顶写成功后的本地即时同步（见 [ClipboardCardEntryFlags]）。
 *
 * 锁定「收藏后立刻重开工具条能拿到新状态」这条链路：动作集由 entry.starred 现算，
 * 所以当前帧必须同步，不能只等 revision 异步重拉。
 */
class ClipboardCardEntryFlagsTest {

    private fun entry(
        id: String,
        createdAt: Long,
        starred: Boolean = false,
        pinned: Boolean = false,
    ) = ClipboardEntry(
        id = id,
        text = id,
        createdAtEpochMs = createdAt,
        starred = starred,
        pinned = pinned,
    )

    private val base = ClipboardCardEntrySnapshot(
        entries = listOf(
            entry("a", createdAt = 300),
            entry("b", createdAt = 200),
            entry("c", createdAt = 100),
        ),
        favoriteEntries = emptyList(),
    )

    @Test
    fun applyStarred_updatesBothStreamsImmediately() {
        val starred = ClipboardCardEntryFlags.applyStarred(base, "b", true, favoriteLimit = 20)
        assertTrue(starred.entries.single { it.id == "b" }.starred)
        assertEquals(listOf("b"), starred.favoriteEntries.map { it.id })
        assertTrue(starred.favoriteEntries.single().starred)

        val unstarred = ClipboardCardEntryFlags.applyStarred(starred, "b", false, favoriteLimit = 20)
        assertFalse(unstarred.entries.single { it.id == "b" }.starred)
        assertTrue(unstarred.favoriteEntries.isEmpty())
    }

    @Test
    fun applyStarred_doesNotDuplicateExistingFavorite() {
        val once = ClipboardCardEntryFlags.applyStarred(base, "a", true, favoriteLimit = 20)
        val twice = ClipboardCardEntryFlags.applyStarred(once, "a", true, favoriteLimit = 20)
        assertEquals(1, twice.favoriteEntries.size)
    }

    @Test
    fun applyStarred_keepsDataLayerOrderAndRespectsFavoriteLimit() {
        val pinned = base.copy(
            entries = listOf(
                entry("old-pinned", createdAt = 10, pinned = true),
                entry("a", createdAt = 300),
                entry("b", createdAt = 200),
                entry("c", createdAt = 100),
            ),
        )
        var snapshot = pinned
        listOf("a", "b", "c", "old-pinned").forEach { id ->
            snapshot = ClipboardCardEntryFlags.applyStarred(snapshot, id, true, favoriteLimit = 3)
        }
        // 与 SQL 的 pinned DESC, created DESC 一致，且不超过当前收藏页已请求条数。
        assertEquals(listOf("old-pinned", "a", "b"), snapshot.favoriteEntries.map { it.id })
    }

    @Test
    fun applyStarred_doesNotInsertWhenTargetIsNotLoaded() {
        val result = ClipboardCardEntryFlags.applyStarred(base, "missing", true, favoriteLimit = 20)
        assertTrue(result.favoriteEntries.isEmpty())
    }

    @Test
    fun applyPinned_updatesBothStreamsWithoutReordering() {
        val favorite = ClipboardCardEntryFlags.applyStarred(base, "c", true, favoriteLimit = 20)
        val pinned = ClipboardCardEntryFlags.applyPinned(favorite, "c", true)
        assertEquals(listOf("a", "b", "c"), pinned.entries.map { it.id })
        assertTrue(pinned.entries.last().pinned)
        assertTrue(pinned.favoriteEntries.single().pinned)
    }
}

class ClipboardPageSelectionTest {
    @Test
    fun switchingSourceExcludesOldIdsFromSelectAllAndDelete() = runBlocking {
        val sourceA = ClipboardPageSelection(setOf("a"), emptySet()).toggleAll()
        val sourceB = setOf("b", "c")
        val switched = ClipboardPageSelection(sourceB, sourceA)
        assertTrue(switched.selectedIds.isEmpty())
        val selected = ClipboardPageSelection(sourceB, switched.toggleAll())
        assertTrue(selected.allSelected)
        assertTrue(selected.toggleAll().isEmpty())

        val deleted = mutableListOf<String>()
        deleteClipboardSelection(selected.selectedIds) { deleted.add(it) }
        assertEquals(sourceB, deleted.toSet())
    }

    @Test
    fun refreshDropsHiddenIdsAndKeepsVisibleSelections() {
        val selection = ClipboardPageSelection(setOf("b", "c"), setOf("a", "b"))
        assertEquals(setOf("b"), selection.selectedIds)
        assertEquals(setOf("b", "c"), selection.toggle("c"))
        assertFalse(selection.allSelected)
    }

    @Test
    fun failedDeleteIsExcludedAndRemainingItemsAreProcessed() = runBlocking {
        val deleted = deleteClipboardSelection(setOf("a", "b", "c")) {
            if (it == "b") throw IllegalStateException()
        }
        assertEquals(2, deleted)
    }

    @Test(expected = CancellationException::class)
    fun cancellationStopsDeletion() {
        runBlocking {
            deleteClipboardSelection(setOf("a")) { throw CancellationException() }
        }
    }
}
