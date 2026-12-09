package com.slideindex.app.widget.component.launcher

/**
 * 应用启动器分层打分搜索引擎。
 *
 * 支持：
 * 1. T9 数字键序列（如 `7'9'7` → `p/q/r/s` + `w/x/y/z` + `p/q/r/s` 匹配 `扫一扫` `sys`）；
 * 2. 双拼复合键（如 `QW` → `q` 或 `w`）；
 * 3. 普通文本关键词（整串 > 前缀 > 拼音首字母 > 全拼 > 子串 > 子序列）；
 * 4. 多关键词顺序连按；二级排序依次为：是否常用 > 点击次数 > 名称字典序。
 */
object AppLauncherSearchEngine {

    private val t9Map = mapOf(
        '0' to "0",
        '1' to "1",
        '2' to "abc2",
        '3' to "def3",
        '4' to "ghi4",
        '5' to "jkl5",
        '6' to "mno6",
        '7' to "pqrs7",
        '8' to "tuv8",
        '9' to "wxyz9",
    )

    /**
     * 过滤并排序应用列表；[tokens] 为空时直接返回原列表。
     */
    fun filterApps(
        apps: List<LauncherAppEntry>,
        tokens: List<String>,
    ): List<LauncherAppEntry> {
        val cleaned = normalizeTokens(tokens)
        if (cleaned.isEmpty()) return apps

        return apps.mapNotNull { app ->
            val score = scoreCandidate(
                name = app.name,
                pinyinFirst = app.pinyinFirst,
                pinyinFull = app.pinyinFull,
                tokens = cleaned,
            )
            if (score > 0) Scored(app, score) else null
        }.sortedWith(
            compareByDescending<Scored<LauncherAppEntry>> { it.score }
                .thenByDescending { it.item.isFavorite }
                .thenByDescending { it.item.clickCount }
                .thenBy { it.item.name.lowercase() },
        ).map { it.item }
    }

    fun filterShortcuts(
        shortcuts: List<LauncherShortcutEntry>,
        tokens: List<String>,
    ): List<LauncherShortcutEntry> {
        val cleaned = normalizeTokens(tokens)
        if (cleaned.isEmpty()) return shortcuts

        return shortcuts.mapNotNull { item ->
            val score = scoreCandidate(
                name = item.name,
                pinyinFirst = item.pinyinFirst,
                pinyinFull = item.pinyinFull,
                tokens = cleaned,
            )
            if (score > 0) Scored(item, score) else null
        }.sortedByDescending { it.score }.map { it.item }
    }

    fun filterSystemShortcuts(
        groups: List<LauncherSystemShortcutGroup>,
        tokens: List<String>,
    ): List<LauncherSystemShortcutGroup> {
        val cleaned = normalizeTokens(tokens)
        if (cleaned.isEmpty()) return groups

        val result = ArrayList<LauncherSystemShortcutGroup>()
        for (group in groups) {
            val matched = group.shortcuts.mapNotNull { entry ->
                val itemScore = scoreCandidate(
                    name = entry.label,
                    pinyinFirst = entry.pinyinFirst,
                    pinyinFull = entry.pinyinFull,
                    tokens = cleaned,
                )
                val combinedScore = if (itemScore > 0) {
                    itemScore
                } else {
                    scoreCandidate(
                        name = "${group.appName} ${entry.label}",
                        pinyinFirst = entry.pinyinFirst,
                        pinyinFull = entry.pinyinFull,
                        tokens = cleaned,
                    ) / 2
                }
                if (combinedScore > 0) Scored(entry, combinedScore) else null
            }.sortedByDescending { it.score }.map { it.item }
            if (matched.isNotEmpty()) {
                result.add(group.copy(shortcuts = matched))
            }
        }
        return result
    }

    private fun normalizeTokens(tokens: List<String>): List<String> =
        tokens.map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /**
     * 计算候选项的综合匹配分（0 = 不命中）。
     */
    internal fun scoreCandidate(
        name: String,
        pinyinFirst: String,
        pinyinFull: String,
        tokens: List<String>,
    ): Int {
        val lowerName = name.lowercase().replace(" ", "")
        val lowerFirst = pinyinFirst.lowercase()
        val lowerFull = pinyinFull.lowercase()

        // 1. 尝试按按键 token 序列（T9 数字键 / 双拼键位如 "qw"）做键位匹配
        val keyMatchScore = scoreKeyTokens(lowerName, lowerFirst, lowerFull, tokens)

        // 2. 尝试把 tokens 拼成连续串做文本/拼音匹配（兼容单字、多字母长按输入）
        val joined = tokens.joinToString("")
        val textMatchScore = scoreJoinedText(lowerName, lowerFirst, lowerFull, joined)

        return maxOf(keyMatchScore, textMatchScore)
    }

    private fun scoreJoinedText(
        lowerName: String,
        lowerFirst: String,
        lowerFull: String,
        query: String,
    ): Int {
        if (query.isEmpty()) return 0
        if (lowerName == query) return 1000
        if (lowerName.startsWith(query)) return 950
        if (lowerFirst == query) return 900
        if (lowerFirst.startsWith(query)) return 850
        if (lowerFull.startsWith(query)) return 800

        val nameIdx = lowerName.indexOf(query)
        if (nameIdx >= 0) return (600 - nameIdx.coerceAtMost(99)).coerceAtLeast(501)

        if (isSubsequence(query, lowerFirst)) return 500
        if (isSubsequence(query, lowerFull)) return 400
        if (isSubsequence(query, lowerName)) return 350
        return 0
    }

    private fun scoreKeyTokens(
        lowerName: String,
        lowerFirst: String,
        lowerFull: String,
        tokens: List<String>,
    ): Int {
        val tokenCharSets = tokens.map { token ->
            if (token.length == 1) {
                val ch = token[0]
                t9Map[ch] ?: token
            } else {
                token
            }
        }
        if (tokenCharSets.isEmpty()) return 0

        // 拼音首字母精确/前缀匹配
        if (lowerFirst.length >= tokenCharSets.size &&
            matchesPrefixBySets(lowerFirst, tokenCharSets)
        ) {
            return if (lowerFirst.length == tokenCharSets.size) 880 else 840
        }
        // 名称前缀匹配（英文/数字应用名，如 12306、ChatGPT）
        if (lowerName.length >= tokenCharSets.size &&
            matchesPrefixBySets(lowerName, tokenCharSets)
        ) {
            return 830
        }
        // 全拼前缀匹配
        if (lowerFull.length >= tokenCharSets.size &&
            matchesPrefixBySets(lowerFull, tokenCharSets)
        ) {
            return 780
        }
        // 首字母子串/子序列匹配
        if (containsSubstringBySets(lowerFirst, tokenCharSets)) return 620
        if (isSubsequenceBySets(lowerFirst, tokenCharSets)) return 490
        if (isSubsequenceBySets(lowerFull, tokenCharSets)) return 390
        if (isSubsequenceBySets(lowerName, tokenCharSets)) return 340
        return 0
    }

    private fun matchesPrefixBySets(target: String, sets: List<String>): Boolean {
        for (i in sets.indices) {
            if (target[i] !in sets[i]) return false
        }
        return true
    }

    private fun containsSubstringBySets(target: String, sets: List<String>): Boolean {
        if (sets.size > target.length) return false
        for (start in 0..(target.length - sets.size)) {
            var matched = true
            for (i in sets.indices) {
                if (target[start + i] !in sets[i]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    private fun isSubsequenceBySets(target: String, sets: List<String>): Boolean {
        var setIdx = 0
        for (ch in target) {
            if (ch in sets[setIdx]) {
                setIdx++
                if (setIdx == sets.size) return true
            }
        }
        return false
    }

    private fun isSubsequence(query: String, target: String): Boolean {
        if (query.isEmpty()) return true
        var qi = 0
        for (ch in target) {
            if (ch == query[qi]) {
                qi++
                if (qi == query.length) return true
            }
        }
        return false
    }

    private data class Scored<T>(val item: T, val score: Int)
}
