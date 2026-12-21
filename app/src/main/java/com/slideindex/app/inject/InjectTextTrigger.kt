package com.slideindex.app.inject

import java.util.concurrent.ConcurrentHashMap

/** 「快速输入」触发词匹配：每行一个正则，任意一行命中输入框文本即算匹配。 */
object InjectTextTrigger {
    private data class Compiled(val regex: Regex?)

    /** 预编译缓存：避免每次按键都重新编译正则（正则可能很多，也防止同一行反复解析）。 */
    private val compiledCache = ConcurrentHashMap<String, Compiled>()

    private fun compiled(line: String): Compiled {
        compiledCache[line]?.let { return it }
        if (compiledCache.size > 512) compiledCache.clear()
        val compiled = Compiled(runCatching { Regex(line) }.getOrNull())
        compiledCache[line] = compiled
        return compiled
    }

    fun patterns(triggerWords: String): List<Regex> = triggerWords.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { compiled(it).regex }

    /** 合法正则；非法正则按普通子串匹配。 */
    fun matches(entry: InjectTextEntry, input: String): Boolean {
        if (input.isEmpty()) return false
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        return lines.any { line ->
            val regex = compiled(line).regex
            if (regex != null) regex.containsMatchIn(input) else input.contains(line)
        }
    }

    fun matchingEntries(entries: List<InjectTextEntry>, input: String): List<InjectTextEntry> {
        if (input.isEmpty()) return emptyList()
        return entries.filter { it.triggerWords.isNotBlank() && matches(it, input) }
    }

    /** 替换结果：替换后的文本 + 替换后应放置的光标位置。 */
    data class TriggerReplacement(val text: String, val cursor: Int)

    /** 命中的一次触发词：起止下标（end 不含）+ 命中原文。 */
    data class TriggerMatch(val start: Int, val end: Int, val text: String)

    private fun findMatch(entry: InjectTextEntry, input: String, cursor: Int?, firstOnly: Boolean): TriggerMatch? {
        if (input.isEmpty()) return null
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var bestStart = -1
        var bestEnd = -1
        val safeCursor = cursor?.coerceIn(0, input.length)
        for (line in lines) {
            val regex = compiled(line).regex
            if (regex != null) {
                regex.findAll(input).forEach { m ->
                    val s = m.range.first
                    val e = m.range.last + 1
                    if (firstOnly) return TriggerMatch(s, e, input.substring(s, e))
                    if (safeCursor != null && e <= safeCursor &&
                        (e > bestEnd || (e == bestEnd && s > bestStart))
                    ) {
                        bestStart = s
                        bestEnd = e
                    }
                }
            } else {
                var from = 0
                while (true) {
                    val idx = input.indexOf(line, from)
                    if (idx < 0) break
                    val e = idx + line.length
                    if (firstOnly) return TriggerMatch(idx, e, input.substring(idx, e))
                    if (safeCursor != null && e <= safeCursor &&
                        (e > bestEnd || (e == bestEnd && idx > bestStart))
                    ) {
                        bestStart = idx
                        bestEnd = e
                    }
                    from = idx + 1
                }
            }
        }
        if (bestStart < 0 || bestEnd < bestStart) return null
        return TriggerMatch(bestStart, bestEnd, input.substring(bestStart, bestEnd))
    }

    /** 文本中任意位置第一次命中的触发词（按触发词行顺序）。 */
    fun findFirstTriggerMatch(entry: InjectTextEntry, input: String): TriggerMatch? =
        findMatch(entry, input, cursor = null, firstOnly = true)

    /** 光标左侧最近的一次触发词匹配；找不到返回 null。 */
    fun findNearestTriggerBeforeCursor(entry: InjectTextEntry, input: String, cursor: Int): TriggerMatch? =
        findMatch(entry, input, cursor = cursor, firstOnly = false)

    fun replaceMatch(input: String, match: TriggerMatch, replacement: String): TriggerReplacement {
        val out = input.substring(0, match.start) + replacement + input.substring(match.end)
        return TriggerReplacement(out, match.start + replacement.length)
    }

    /** 只替换「光标左侧最近的」一次触发词匹配，返回替换后的文本与光标位置；找不到返回 null。 */
    fun replaceNearestTriggerBeforeCursor(
        entry: InjectTextEntry,
        input: String,
        cursor: Int,
        replacement: String,
    ): TriggerReplacement? {
        val match = findNearestTriggerBeforeCursor(entry, input, cursor) ?: return null
        return replaceMatch(input, match, replacement)
    }
}
