package com.slideindex.app.clipboardfloat

import android.content.Context
import com.slideindex.app.clipboard.ClipboardCleanupPreview
import com.slideindex.app.clipboard.ClipboardCleanupScope
import com.slideindex.app.clipboard.ClipboardCleanupType
import com.slideindex.app.clipboard.ClipboardEntry
import kotlinx.coroutines.flow.Flow

/**
 * 剪贴板浮窗的数据源端口。
 *
 * 历史仓库（`ClipboardHistoryRepository`）是 `:app` 的 dagger 单例，模块侧只消费这几个入口。
 */
interface ClipboardFloatHistorySource {
    /** 历史变更版本号。 */
    val revision: Flow<Long>

    /**
     * 取最新一页（置顶优先，其余时间倒序；`pinned` / `starred` 已回填）。
     *
     * [starredOnly] 让「收藏」页走 SQL 分页（`starred = 1`），而不是只过滤已加载的几页。
     * 它与内容形态无关，是收藏这条独立轴的表达；不影响这个接口原有的分页语义。
     */
    suspend fun loadPage(
        limit: Int,
        starredOnly: Boolean = false,
        sourcePackage: String? = null,
    ): List<ClipboardEntry>

    /**
     * 「按来源筛选」的来源列表（按最近一次出现倒序去重）。
     *
     * 默认空实现：测试替身 / 旧装配不接这个能力时保持可编译。
     */
    suspend fun distinctSourcePackages(): List<String> = emptyList()

    /** 搜索历史。 */
    suspend fun search(query: String): List<ClipboardEntry>

    /** 删除一条（多选批量删除用）。 */
    suspend fun delete(id: String)

    /**
     * 置顶 / 取消置顶。
     *
     * 默认空实现：接口在 `:feature:overlay-panels`，历史仓库在 `:app`，由宿主注入的实现类覆盖；
     * 其它实现（测试替身 / 旧装配）不接这个能力时保持可编译、调用无副作用。
     */
    suspend fun setPinned(id: String, pinned: Boolean) {}

    /**
     * 收藏 / 取消收藏（单条与批量共用）。
     *
     * 与 [setPinned] 同样是可选能力：没接线时调用无副作用。
     */
    suspend fun setStarred(ids: Collection<String>, starred: Boolean) {}

    /**
     * 清理预览（类型 × 范围）：命中条数与占用字节。
     *
     * 与 [deleteCleanup] 必须使用同一份谓词；未接线的实现默认返回 0 条，面板据此禁用清理按钮。
     */
    suspend fun previewCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): ClipboardCleanupPreview = ClipboardCleanupPreview(0, 0L)

    /** 按条件批量删除，返回被删除的条目。默认空实现（未接线时无副作用）。 */
    suspend fun deleteCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): List<ClipboardEntry> = emptyList()
}

/** 模块内服务定位点：`:app` 启动时注入。 */
object ClipboardFloatHistoryAccess {

    @Volatile
    var source: ((Context) -> ClipboardFloatHistorySource?)? = null
}
