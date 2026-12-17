package com.slideindex.app.data

import com.slideindex.app.util.PinyinHelper

/**
 * 应用搜索匹配。
 *
 * 与搜索面板「库」共用同一套名称规则：
 * 1. 子序列命中（允许跳字），查询必须整体被命中；
 * 2. 起点越小越好；3. 跳字数越少越好；4. 字段优先级：原名 > 全拼 > 首字母 > 别名 > 包名。
 * 单字符查询只做前缀匹配，避免「B」去命中拼音中间音节。
 */
object AppSearchMatcher {

    internal data class Hit(val start: Int, val gaps: Int, val field: Int) : Comparable<Hit> {
        override fun compareTo(other: Hit): Int = compareValuesBy(
            this,
            other,
            // 字段优先级在前：原名命中永远比包名/别名命中更靠前
            { it.field },
            { it.start },
            { it.gaps },
        )
    }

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
                compareBy<Pair<AppInfo, Hit>> { it.second }
                    .thenBy { it.first.label.length }
                    .thenBy { it.first.pinyinKey },
            )
            .map { it.first }
            .take(limit)
    }

    internal fun score(app: AppInfo, normalizedQuery: String, alias: String? = null): Hit? {
        val label = app.label.trim()
        if (label.isEmpty()) return null
        val targets = buildList {
            add(label.lowercase())
            add(app.pinyinKey)
            add(PinyinHelper.initialKey(label))
            val aliasClean = alias?.trim().orEmpty()
            if (aliasClean.isNotEmpty()) {
                add(aliasClean.lowercase())
                add(PinyinHelper.sortKey(aliasClean))
                add(PinyinHelper.initialKey(aliasClean))
            }
            add(app.packageName.lowercase())
        }
        val lastField = targets.lastIndex
        return targets.mapIndexedNotNull { index, target ->
            // 包名允许单字符包含（保持“按包名也能搜到”的既有行为），其余字段只认前缀
            scoreOne(normalizedQuery, target, index, allowSingleCharContains = index == lastField)
        }.minOrNull()
    }

    private fun scoreOne(
        query: String,
        target: String,
        field: Int,
        allowSingleCharContains: Boolean = false,
    ): Hit? {
        if (target.isEmpty()) return null
        if (query.length == 1) {
            if (target.startsWith(query)) return Hit(0, 0, field)
            if (!allowSingleCharContains) return null
            val index = target.indexOf(query)
            return if (index >= 0) Hit(index, 0, field) else null
        }
        if (target == query) return Hit(0, 0, field)
        val start = target.indexOf(query)
        if (start >= 0) return Hit(start, 0, field)

        var cursor = 0
        var first = -1
        var last = -1
        var gaps = 0
        query.forEach { ch ->
            val idx = target.indexOf(ch, cursor)
            if (idx < 0) return null
            if (first < 0) first = idx
            if (last >= 0) gaps += idx - last - 1
            last = idx
            cursor = idx + 1
        }
        return Hit(first, gaps, field)
    }
}
