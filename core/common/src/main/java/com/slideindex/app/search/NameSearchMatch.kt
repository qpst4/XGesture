package com.slideindex.app.search

import com.slideindex.app.util.PinyinHelper

/**
 * 搜索名称时的一条命中结果。
 *
 * 排序口径与搜索面板「应用」「库」一致：
 * 1. 命中方式：完整命中 > 前缀 > 连续包含 > 跳字子序列；
 * 2. 同一命中方式下，字段优先级（原名 > 首字母 > 同义词）；
 * 3. 命中起点越小越好；
 * 4. 跳过的字符越少越好。
 *
 * 为什么命中方式优先于字段：输入「bd」时，「百度地图」的首字母前缀比把一个英文名
 * 拆成 b…d 的跳字子序列更接近用户意图。
 */
enum class NameMatchTier(val rank: Int) {
    EXACT(0),
    PREFIX(1),
    CONTAINS(2),
    SUBSEQUENCE(3),
}

data class NameSearchMatch(
    val tier: NameMatchTier,
    val field: Int,
    val start: Int,
    val gaps: Int,
) : Comparable<NameSearchMatch> {
    override fun compareTo(other: NameSearchMatch): Int = compareValuesBy(
        this,
        other,
        { it.tier.rank },
        { it.field },
        { it.start },
        { it.gaps },
    )
}

/**
 * 搜索面板与圆环手写检索共用的名称匹配器。
 *
 * - 应用、内置动作、微件组件、组合动作、手势宏、我的直达都使用这一份规则；
 * - 查询必须整体命中（子序列允许跳字），因此「wx」能命中「微信」的首字母；
 * - 单字符查询只认前缀，避免「B」去命中首字母串中间的字；
 * - **设过别名就只匹配别名**（含别名的首字母），不再匹配原名；
 * - 未设别名时匹配原名、**汉字逐字首字母串**以及可选的同义词原文
 *   （同义词不生成首字母，避免「截屏」因同义词「截图」被 JT 搜出来）；
 * - **不做全拼匹配**：例如「床前明月光」只生成 CQMYG，输入 chuangqian、mingyue
 *   这类全拼片段不会命中，输入 CG 可以按首字母串的跳字规则命中。
 */
object NameSearchMatcher {

    fun normalize(raw: String): String = raw.trim().lowercase()

    /**
     * 按「原名 / 别名 + 汉字首字母串 + 可选的同义词」生成匹配目标。
     *
     * 字段顺序就是优先级：字段下标越小越优先。设了别名时只生成别名的两个字段，
     * 同义词也不会绕过别名限制。
     */
    fun targets(
        title: String,
        alias: String?,
        synonyms: List<String> = emptyList(),
    ): List<String> {
        val cleanAlias = alias?.trim().orEmpty()
        val source = if (cleanAlias.isNotEmpty()) cleanAlias else title.trim()
        if (source.isEmpty()) return emptyList()
        return buildList {
            add(source.lowercase())
            add(PinyinHelper.initialKey(source).lowercase())
            if (cleanAlias.isEmpty()) {
                synonyms.forEach { synonym ->
                    val clean = synonym.trim()
                    if (clean.isNotEmpty()) add(clean.lowercase())
                }
            }
        }
    }

    /**
     * @param query 已 [normalize] 的查询（空串不命中）
     * @param targets 按优先级排列的可匹配文本（需已转小写）
     */
    fun score(query: String, targets: List<String>): NameSearchMatch? {
        if (query.isEmpty()) return null
        var best: NameSearchMatch? = null
        targets.forEachIndexed { index, target ->
            val hit = scoreOne(query, target, index) ?: return@forEachIndexed
            val current = best
            if (current == null || hit < current) best = hit
        }
        return best
    }

    /** 单条名称的便捷入口：查询会在内部先 [normalize]。 */
    fun scoreTitle(
        query: String,
        title: String,
        alias: String? = null,
        synonyms: List<String> = emptyList(),
    ): NameSearchMatch? =
        score(normalize(query), targets(title, alias, synonyms))

    private fun scoreOne(query: String, target: String, field: Int): NameSearchMatch? {
        if (target.isEmpty()) return null
        // 单字符：只认前缀（目标本身只有一个字符时算完整命中），避免拼音中间音节噪声。
        if (query.length == 1) {
            return when {
                target == query -> NameSearchMatch(NameMatchTier.EXACT, field, 0, 0)
                target.startsWith(query) -> NameSearchMatch(NameMatchTier.PREFIX, field, 0, 0)
                else -> null
            }
        }
        if (target == query) return NameSearchMatch(NameMatchTier.EXACT, field, 0, 0)
        val start = target.indexOf(query)
        if (start == 0) return NameSearchMatch(NameMatchTier.PREFIX, field, 0, 0)
        if (start > 0) return NameSearchMatch(NameMatchTier.CONTAINS, field, start, 0)

        // 子序列匹配：逐个吃掉查询字符，记起点与跳字数。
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
        return NameSearchMatch(NameMatchTier.SUBSEQUENCE, field, first, gaps)
    }
}
