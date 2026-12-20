package com.slideindex.app.inject

/** 「快速输入」触发词匹配：每行一个正则，任意一行命中输入框文本即算匹配。 */
object InjectTextTrigger {
    fun patterns(triggerWords: String): List<Regex> = triggerWords.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            runCatching { Regex(line) }.getOrNull()
        }

    /** 合法正则；非法正则按普通子串匹配。 */
    fun matches(entry: InjectTextEntry, input: String): Boolean {
        if (input.isEmpty()) return false
        val lines = entry.triggerWords.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        return lines.any { line ->
            val regex = runCatching { Regex(line) }.getOrNull()
            if (regex != null) regex.containsMatchIn(input) else input.contains(line)
        }
    }

    fun matchingEntries(entries: List<InjectTextEntry>, input: String): List<InjectTextEntry> {
        if (input.isEmpty()) return emptyList()
        return entries.filter { it.triggerWords.isNotBlank() && matches(it, input) }
    }
}
