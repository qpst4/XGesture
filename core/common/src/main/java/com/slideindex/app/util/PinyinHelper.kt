package com.slideindex.app.util

import net.sourceforge.pinyin4j.PinyinHelper as Pinyin4j
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import java.util.concurrent.ConcurrentHashMap

object PinyinHelper {
    private val format = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    /**
     * 单字拼音缓存。
     *
     * pinyin4j 每次调用都要查表，而列表排序 / 搜索会对同一批汉字重复调用上千次
     * （应用抽屉、克隆应用、冻结列表、设置搜索、系统设置匹配都走这里）。汉字在 BMP 内
     * 数量有限（约 2 万），按字符缓存不设淘汰也不会失控；用 [ConcurrentHashMap] 是因为
     * 调用点分布在 Repository、Compose 与后台排序线程。
     *
     * 多音字仍取**第一个**读音，与缓存前完全一致；这里只省重复计算，不改排序语义。
     */
    private val pinyinCache = ConcurrentHashMap<Char, String>()

    private fun pinyinOf(char: Char): String = pinyinCache.getOrPut(char) {
        runCatching { Pinyin4j.toHanyuPinyinStringArray(char, format) }
            .getOrNull()
            ?.firstOrNull()
            .orEmpty()
    }

    fun firstLetter(label: String): Char {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return '#'
        val c = trimmed.first()
        return when {
            c in 'A'..'Z' -> c
            c in 'a'..'z' -> c.uppercaseChar()
            isChinese(c) -> pinyinOf(c).firstOrNull()?.uppercaseChar() ?: '#'
            c.isDigit() -> '#'
            else -> '#'
        }
    }

    fun sortKey(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "#"
        val builder = StringBuilder()
        trimmed.forEach { ch ->
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> builder.append(ch.lowercaseChar())
                isChinese(ch) -> builder.append(pinyinOf(ch))
                ch.isDigit() -> builder.append(ch)
            }
        }
        return builder.toString().ifEmpty { "#" }
    }

    fun initialKey(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "#"
        val builder = StringBuilder()
        trimmed.forEach { ch ->
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> builder.append(ch.lowercaseChar())
                isChinese(ch) -> pinyinOf(ch).firstOrNull()?.let(builder::append)
                ch.isDigit() -> builder.append(ch)
            }
        }
        return builder.toString().ifEmpty { "#" }
    }

    private fun isChinese(c: Char): Boolean {
        val block = Character.UnicodeBlock.of(c)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
    }
}
