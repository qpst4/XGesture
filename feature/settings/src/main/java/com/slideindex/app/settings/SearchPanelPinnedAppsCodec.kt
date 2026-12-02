package com.slideindex.app.settings

/**
 * 搜索面板「固定应用」列表的编解码。
 *
 * 与 [HolographicLauncherAppPackagesCodec] 同一套做法：DataStore 的 `stringSetPreferencesKey`
 * 不保证顺序，而固定应用**按用户排列的顺序显示**，所以存成「单元素 Set 的一根编码串」。
 *
 * 条目是目标键：主实例 = 裸包名，分身 = `包名\u0002userId`（与冰箱 / 全息 / 快速启动器一致）。
 * 包名不可能包含 [ENTRY_SEPARATOR]（ASCII RS），因此不需要转义。
 */
object SearchPanelPinnedAppsCodec {

    /** 固定应用数量上限：一屏 dock 再多也只能横向滑动，超过这个数没有意义。 */
    const val MAX_ENTRIES = 20

    /** ASCII RS，包名里不可能出现。 */
    private const val ENTRY_SEPARATOR = '\u001E'

    fun encode(targets: List<String>): Set<String> {
        val normalized = normalize(targets)
        if (normalized.isEmpty()) return emptySet()
        return setOf(normalized.joinToString(ENTRY_SEPARATOR.toString()))
    }

    fun decode(encoded: Set<String>?): List<String> {
        val raw = encoded?.firstOrNull() ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return normalize(raw.split(ENTRY_SEPARATOR))
    }

    /** 去掉空项与重复项（保留首次出现的顺序），并夹住长度上限。 */
    fun normalize(targets: List<String>): List<String> {
        val seen = LinkedHashSet<String>(targets.size)
        targets.forEach { target ->
            val trimmed = target.trim()
            if (trimmed.isNotEmpty()) seen += trimmed
        }
        return seen.take(MAX_ENTRIES)
    }
}
