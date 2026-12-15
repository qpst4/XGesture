package com.slideindex.app.clipboard

import kotlinx.serialization.Serializable

/** 一条剪贴板历史。 */
@Serializable
data class ClipboardEntry(
    val id: String,
    val type: ClipboardEntryType = ClipboardEntryType.TEXT,
    val text: String,
    val uri: String? = null,
    val intentUri: String? = null,
    val htmlText: String? = null,
    val mimeType: String? = null,
    val imageFileName: String? = null,
    val imageFileNames: List<String> = emptyList(),
    val contentBlocks: List<ClipboardContentBlock> = emptyList(),
    val createdAtEpochMs: Long,
    /**
     * 是否置顶。放在末尾且带默认值：旧版本写进 `entry_json` 的数据没有这个字段，
     * 反序列化时必须落回 false（`ClipboardHistoryStore` 还会用 `pinned` 列覆盖它）。
     */
    val pinned: Boolean = false,
    /**
     * 是否已收藏（星标）。
     *
     * 与 [pinned] 是两件事：置顶改展示排序，收藏只影响「收藏」筛选。
     * 同样放末尾且带默认值：旧版本写进 `entry_json` 的数据没有这个字段，反序列化落回 false
     * （`ClipboardHistoryStore` 用 `starred` 列覆盖它，列是唯一真相）。
     */
    val starred: Boolean = false,
    /**
     * 来源应用包名；null = 未知，或本应用自身（[ClipboardSourceKind.SELF] 不记包名）。
     * 放末尾且带默认值，兼容旧版本写进 `entry_json` 的数据。
     */
    val sourcePackage: String? = null,
    /** 来源方式；旧数据缺省落回 [ClipboardSourceKind.UNKNOWN]。 */
    val sourceKind: ClipboardSourceKind = ClipboardSourceKind.UNKNOWN,
) {
    fun contentKey(): String = ClipboardContentKey.forEntry(this)

    fun matchesQuery(query: String): Boolean {
        val lower = query.lowercase()
        return text.contains(lower, ignoreCase = true) ||
            uri?.contains(lower, ignoreCase = true) == true ||
            intentUri?.contains(lower, ignoreCase = true) == true
    }
}
