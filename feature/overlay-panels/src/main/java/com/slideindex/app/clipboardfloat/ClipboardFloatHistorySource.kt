package com.slideindex.app.clipboardfloat

import android.content.Context
import com.slideindex.app.clipboard.ClipboardEntry
import kotlinx.coroutines.flow.Flow

/**
 * 剪贴板浮窗的数据源端口。
 *
 * 历史仓库（`ClipboardHistoryRepository`）是 `:app` 的 dagger 单例，模块侧只消费这 3 个入口。
 */
interface ClipboardFloatHistorySource {
    /** 历史变更版本号。 */
    val revision: Flow<Long>

    /** 取最新一页（置顶优先，其余时间倒序；`ClipboardEntry.pinned` 已回填）。 */
    suspend fun loadPage(limit: Int): List<ClipboardEntry>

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
}

/** 模块内服务定位点：`:app` 启动时注入。 */
object ClipboardFloatHistoryAccess {

    @Volatile
    var source: ((Context) -> ClipboardFloatHistorySource?)? = null
}
