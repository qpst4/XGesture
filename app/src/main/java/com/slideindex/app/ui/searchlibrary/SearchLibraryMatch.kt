package com.slideindex.app.ui.searchlibrary

import com.slideindex.app.search.NameSearchMatch
import com.slideindex.app.search.NameSearchMatcher

/**
 * 搜索面板「库」的名称匹配入口。
 *
 * 规则已收口到 [NameSearchMatcher]，与「应用」检索和圆环手写检索共用同一套：
 * 先比命中方式（完整 > 前缀 > 连续包含 > 跳字），再比字段优先级（原名/别名 >
 * 汉字首字母 > 同义词）、起点与跳字数。
 */
object SearchLibraryMatch {
    /**
     * @param query 已 trim + lowercase 的查询
     * @param targets 按优先级排列的可匹配文本（原名 / 汉字首字母 / 同义词），同样 lowercase
     */
    fun score(query: String, targets: List<String>): NameSearchMatch? =
        NameSearchMatcher.score(query, targets)
}
