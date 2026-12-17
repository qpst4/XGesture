package com.slideindex.app.ui.searchlibrary

/**
 * 搜索面板「库」的名称匹配打分。
 *
 * 规则（与设计稿一致）：
 * 1. 命中**长度**：查询必须整体命中（子序列），因此长度恒等于查询长度，无需再比；
 * 2. **起点**越小越好（从名称开头开始匹配优先）；
 * 3. **跳字数**越少越好（连续匹配优于跳字）；
 * 4. 以上相同再按字段优先级（原名 > 全拼 > 首字母）与标题排序。
 *
 * 单字符查询只做前缀匹配，避免「A」去命中 `kuang`、`dian` 这类中间音节。
 */
object SearchLibraryMatch {

    /** 越小越靠前：起点、跳字数、字段优先级。 */
    data class Hit(
        val start: Int,
        val gaps: Int,
        val field: Int,
    ) : Comparable<Hit> {
        override fun compareTo(other: Hit): Int = compareValuesBy(
            this,
            other,
            // 字段优先级（原名 > 全拼 > 首字母）在前，再看起点与跳字
            { it.field },
            { it.start },
            { it.gaps },
        )
    }

    /**
     * @param query 已 trim + lowercase 的查询
     * @param targets 按优先级排列的可匹配文本（原名 / 全拼 / 首字母 / 同义词），同样 lowercase
     */
    fun score(query: String, targets: List<String>): Hit? {
        if (query.isEmpty()) return null
        var best: Hit? = null
        targets.forEachIndexed { index, target ->
            val hit = scoreOne(query, target, index) ?: return@forEachIndexed
            if (best == null || hit < best!!) best = hit
        }
        return best
    }

    private fun scoreOne(query: String, target: String, field: Int): Hit? {
        if (target.isEmpty()) return null
        // 单字符：只认前缀，避免拼音中间音节/英文单词中间的噪声
        if (query.length == 1) {
            return if (target.startsWith(query)) Hit(0, 0, field) else null
        }
        if (target == query) return Hit(0, 0, field)
        val start = target.indexOf(query)
        if (start >= 0) return Hit(start, 0, field)

        // 子序列匹配：逐个吃掉查询字符，记起点与跳字数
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
