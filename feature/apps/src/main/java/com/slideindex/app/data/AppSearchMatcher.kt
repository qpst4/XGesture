package com.slideindex.app.data

import com.slideindex.app.search.NameSearchMatch
import com.slideindex.app.search.NameSearchMatcher

/**
 * 应用搜索匹配。
 *
 * 与搜索面板「库」共用 [NameSearchMatcher]：子序列命中、字段优先级（原名/别名 >
 * 汉字首字母）、起点与跳字数；单字符只做前缀匹配。**设置了别名后只匹配别名**，这是搜索面板
 * 「应用别名」与「库别名」统一的语义。包名不参与搜索（应用多、包名噪声大）。
 */
object AppSearchMatcher {

    fun search(
        apps: List<AppInfo>,
        query: String,
        limit: Int = Int.MAX_VALUE,
        /** 应用别名（反馈 #375）：非空时既能按标签搜到，也能按别名搜到。 */
        aliasOf: (AppInfo) -> String? = { null },
    ): List<AppInfo> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return apps
        if (limit <= 0) return emptyList()
        return apps
            .mapNotNull { app -> score(app, normalized, aliasOf(app))?.let { app to it } }
            .sortedWith(
                compareBy<Pair<AppInfo, NameSearchMatch>> { it.second }
                    .thenBy { it.first.label.length }
                    .thenBy { it.first.pinyinKey },
            )
            .map { it.first }
            .take(limit)
    }

    /** 单条应用命中；查询必须已 [NameSearchMatcher.normalize]。 */
    fun score(
        app: AppInfo,
        normalizedQuery: String,
        alias: String? = null,
    ): NameSearchMatch? {
        val label = app.label.trim()
        if (label.isEmpty()) return null
        return NameSearchMatcher.score(
            normalizedQuery,
            NameSearchMatcher.targets(title = label, alias = alias),
        )
    }
}
