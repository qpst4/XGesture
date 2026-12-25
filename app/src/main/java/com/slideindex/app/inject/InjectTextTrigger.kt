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

    /** 命中的一次触发词：起止下标（end 不含）+ 命中原文。 */
    data class TriggerMatch(val start: Int, val end: Int, val text: String)

    /** 只找光标左侧最近的一次触发词匹配。 */
    fun findNearestTriggerBeforeCursor(
        entry: InjectTextEntry,
        input: String,
        cursor: Int,
    ): TriggerMatch? {
        if (input.isEmpty()) return null
        val safeCursor = cursor.coerceIn(0, input.length)
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var best: TriggerMatch? = null
        for (line in lines) {
            val regex = compiled(line).regex
            if (regex != null) {
                regex.findAll(input).forEach { m ->
                    val s = m.range.first
                    val e = m.range.last + 1
                    if (e <= safeCursor) {
                        val current = best
                        if (current == null || e > current.end ||
                            (e == current.end && s > current.start)
                        ) {
                            best = TriggerMatch(s, e, m.value)
                        }
                    }
                }
            } else {
                var from = 0
                while (true) {
                    val idx = input.indexOf(line, from)
                    if (idx < 0) break
                    val e = idx + line.length
                    if (e <= safeCursor) {
                        val current = best
                        if (current == null || e > current.end ||
                            (e == current.end && idx > current.start)
                        ) {
                            best = TriggerMatch(idx, e, line)
                        }
                    }
                    from = idx + 1
                }
            }
        }
        return best
    }

    /** 文本中任意位置第一次命中的触发词（长按注入等没有光标约束场景用）。 */
    fun findFirstTriggerMatch(entry: InjectTextEntry, input: String): TriggerMatch? {
        if (input.isEmpty()) return null
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val regex = compiled(line).regex
            if (regex != null) {
                val m = regex.find(input) ?: continue
                return TriggerMatch(m.range.first, m.range.last + 1, m.value)
            }
            val idx = input.indexOf(line)
            if (idx >= 0) return TriggerMatch(idx, idx + line.length, line)
        }
        return null
    }

    /** 只删光标左侧最近的一次触发词，其余文本和同名触发词都保留。 */
    fun removeNearestTriggerBeforeCursor(
        entry: InjectTextEntry,
        input: String,
        cursor: Int,
    ): String? {
        val match = findNearestTriggerBeforeCursor(entry, input, cursor) ?: return null
        return input.removeRange(match.start, match.end)
    }

    /**
     * 从输入文本中删掉该条目命中的所有触发词，返回剩余文本。
     * 没有任何一行触发词命中时返回 null，调用方据此决定是否改写输入框。
     */
    fun textWithoutTrigger(entry: InjectTextEntry, input: String): String? {
        if (input.isEmpty()) return null
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val regex = compiled(line).regex
            val matched = if (regex != null) regex.containsMatchIn(input) else input.contains(line)
            if (matched) {
                return if (regex != null) regex.replace(input, "") else input.replace(line, "")
            }
        }
        return null
    }

    /** 快速输入专用：触发词必须恰好结束在光标处。 */
    fun matchesAtCursor(entry: InjectTextEntry, input: String, cursor: Int): Boolean {
        if (input.isEmpty()) return false
        val c = cursor.coerceIn(0, input.length)
        if (c <= 0) return false
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        return lines.any { line ->
            val regex = compiled(line).regex
            if (regex != null) {
                regex.findAll(input).any { m ->
                    m.value.isNotEmpty() && m.range.last + 1 == c
                }
            } else {
                c >= line.length && input.regionMatches(c - line.length, line, 0, line.length)
            }
        }
    }

    fun matchingEntriesAtCursor(
        entries: List<InjectTextEntry>,
        input: String,
        cursor: Int,
    ): List<InjectTextEntry> {
        if (input.isEmpty()) return emptyList()
        return entries.filter { it.triggerWords.isNotBlank() && matchesAtCursor(it, input, cursor) }
    }

    fun matchingEntries(entries: List<InjectTextEntry>, input: String): List<InjectTextEntry> {
        if (input.isEmpty()) return emptyList()
        return entries.filter { it.triggerWords.isNotBlank() && matches(it, input) }
    }
}
