package com.slideindex.app.widget.component

import com.slideindex.app.clipboard.ClipboardEntry

/**
 * 浮动剪贴板「收藏 / 置顶」写成功后的**本地即时状态同步**。
 *
 * 背景：动作写库后由 `ClipboardHistoryRepository` 的 revision Flow 触发重拉，但这是一条异步链
 * （写 → 版本号 → 两次 loadPage）。工具条在点完动作后会立刻 `dismiss()`，用户马上再点三点
 * 重开工具条时，拿到的可能还是旧快照（`starred = false`），于是动作集里仍是「收藏」而不是
 * 「取消收藏」，看上去就是"收藏后无法立即取消、要重开剪贴板才行"。
 *
 * 这里在写成功后就地更新当前帧的两条数据流，让重开工具条立刻看到新状态；revision 重拉仍是
 * 最终真相（收藏页的 SQL 分页、置顶排序以重拉结果为准）。纯函数，便于单测。
 */
internal data class ClipboardCardEntrySnapshot(
    val entries: List<ClipboardEntry>,
    val favoriteEntries: List<ClipboardEntry>,
)

internal object ClipboardCardEntryFlags {

    /**
     * 同步一条记录的收藏状态。
     *
     * - 「全部」流：就地改 `starred`；
     * - 「收藏」流：取消收藏时立刻移除（用户就在这一页操作，条目应当消失）；
     *   收藏时按数据层同样的顺序（`pinned DESC, created DESC`）插入并夹到 [favoriteLimit]，
     *   避免出现重复项或超出当前分页。该条不在已加载的「全部」流里时不插，等重拉即可。
     */
    fun applyStarred(
        snapshot: ClipboardCardEntrySnapshot,
        id: String,
        starred: Boolean,
        favoriteLimit: Int,
    ): ClipboardCardEntrySnapshot {
        val entries = snapshot.entries.map { if (it.id == id) it.copy(starred = starred) else it }
        val favoriteEntries = when {
            !starred -> snapshot.favoriteEntries.filterNot { it.id == id }
            snapshot.favoriteEntries.any { it.id == id } -> snapshot.favoriteEntries
            else -> {
                val target = entries.firstOrNull { it.id == id }
                if (target == null) {
                    snapshot.favoriteEntries
                } else {
                    (snapshot.favoriteEntries + target)
                        .sortedWith(favoriteOrder())
                        .take(favoriteLimit.coerceAtLeast(1))
                }
            }
        }
        return ClipboardCardEntrySnapshot(entries, favoriteEntries)
    }

    /** 同步一条记录的置顶状态；排序变化交给 revision 重拉，避免本地重排造成跳动。 */
    fun applyPinned(
        snapshot: ClipboardCardEntrySnapshot,
        id: String,
        pinned: Boolean,
    ): ClipboardCardEntrySnapshot {
        fun update(list: List<ClipboardEntry>) =
            list.map { if (it.id == id) it.copy(pinned = pinned) else it }
        return ClipboardCardEntrySnapshot(
            entries = update(snapshot.entries),
            favoriteEntries = update(snapshot.favoriteEntries),
        )
    }

    /** 与 `ClipboardHistoryStore.queryPageBefore` 的 ORDER BY 一致。 */
    private fun favoriteOrder(): Comparator<ClipboardEntry> =
        compareByDescending<ClipboardEntry> { it.pinned }
            .thenByDescending { it.createdAtEpochMs }
}
