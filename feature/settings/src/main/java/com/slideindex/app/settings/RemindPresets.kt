package com.slideindex.app.settings

/**
 * 「N 分钟后闹钟提醒」的自定义预设。
 *
 * 存成逗号分隔的字符串（DataStore 里没有"整数列表"这种类型），读的时候做去重、
 * 排序与范围收敛：上限 24 小时、下限 1 分钟。解析失败一律回落默认值，坏数据不该让
 * 设置快照崩掉。
 */
object RemindPresets {

    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 24 * 60

    val DEFAULT: List<Int> = listOf(1, 3, 5, 10, 15, 30, 60)

    fun parse(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return DEFAULT
        val parsed = raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in MIN_MINUTES..MAX_MINUTES }
            .distinct()
            .sorted()
        return parsed.ifEmpty { DEFAULT }
    }

    fun encode(minutes: List<Int>): String = normalize(minutes).joinToString(",")

    fun normalize(minutes: List<Int>): List<Int> {
        val cleaned = minutes
            .filter { it in MIN_MINUTES..MAX_MINUTES }
            .distinct()
            .sorted()
        return cleaned.ifEmpty { DEFAULT }
    }
}
