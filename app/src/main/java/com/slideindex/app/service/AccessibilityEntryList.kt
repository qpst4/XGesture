package com.slideindex.app.service

/**
 * `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` 的纯字符串操作与重绑判定。
 *
 * 单独抽出来的原因：这一段决定「要不要改写系统无障碍列表」。2026-12 的现场是
 * 用户在无障碍“已开启”和“已关闭”之间反复跳，而代码里没有任何地方能说清
 * 一次写入是“自愈”还是“和系统守护对打”。纯函数才好测，也才好往诊断报告里带。
 */
internal object AccessibilityEntryList {

    /** 系统里以 `:` 分隔；空串要当空列表，不能产出 `[""]`。 */
    fun entries(raw: String?): List<String> =
        raw.orEmpty().split(':').filter { it.isNotBlank() }

    fun contains(raw: String?, ids: Collection<String>): Boolean =
        entries(raw).any { entry -> ids.any { it.equals(entry, ignoreCase = true) } }

    /** 只摘掉自己那一条；其它无障碍服务的条目必须原样保留。 */
    fun without(raw: String?, ids: Collection<String>): String =
        entries(raw)
            .filterNot { entry -> ids.any { it.equals(entry, ignoreCase = true) } }
            .joinToString(":")

    /** 补回自己那一条；已经存在时不重复添加。 */
    fun withEntry(raw: String?, id: String): String {
        val list = entries(raw).toMutableList()
        if (list.none { it.equals(id, ignoreCase = true) }) list.add(id)
        return list.joinToString(":")
    }
}

/** 一次重绑检查该做什么。 */
internal enum class RebindAction {
    /** 服务已连接，什么都不用做。 */
    Noop,

    /** 条目还在、但连接死了：这才是真正该改写列表强制重绑的情况。 */
    Nudge,

    /** 条目不见了，而且是我们自己摘掉后被打断：补回去。 */
    RestorePendingEntry,

    /** 条目不见了，不是我们摘的（用户关了 / 系统或安全中心删了）：不写回。 */
    SkipExternalRemoval,
}

/**
 * @param hasPendingRestore 上一次“先删后写回”被中断（进程被杀）。
 *   只有这一种情况下，条目缺失才允许自动补回 —— 否则就是在和用户/系统对抗。
 */
internal fun decideRebind(
    raw: String?,
    selfIds: Collection<String>,
    connected: Boolean,
    hasPendingRestore: Boolean,
): RebindAction = when {
    AccessibilityEntryList.contains(raw, selfIds) && connected -> RebindAction.Noop
    AccessibilityEntryList.contains(raw, selfIds) -> RebindAction.Nudge
    hasPendingRestore -> RebindAction.RestorePendingEntry
    else -> RebindAction.SkipExternalRemoval
}
