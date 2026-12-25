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

    fun matchingEntries(entries: List<InjectTextEntry>, input: String): List<InjectTextEntry> {
        if (input.isEmpty()) return emptyList()
        return entries.filter { it.triggerWords.isNotBlank() && matches(it, input) }
    }
}
