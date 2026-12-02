package com.slideindex.app.overlay.searchpanel

import com.slideindex.app.data.AppInfo
import com.slideindex.app.launcher.AppTarget

/**
 * 把设置里的「固定应用」目标键解析成当前可启动的应用。
 *
 * 顺序严格按用户配置；解析不出来的条目（已卸载 / 被隐藏 / 分身已删除）直接丢弃，
 * 不让一个失效条目把后面的应用顶掉。
 */
fun resolvePinnedApps(apps: List<AppInfo>, targets: List<String>): List<AppInfo> {
    if (apps.isEmpty() || targets.isEmpty()) return emptyList()
    val byTarget = apps.associateBy { AppTarget.encode(it.packageName, it.cloneUserId) }
    return targets.mapNotNull { byTarget[it] }
}

/**
 * 引擎坞什么时候换成「固定应用」。
 *
 * 只认三件事：文本模式、搜索框为空、开关打开且至少有一个能解析的应用。
 * 图片模式（引擎坞显示的是搜图引擎）、锁定分区、搜索历史模式都不受影响。
 */
fun shouldShowPinnedAppsDock(
    mode: SearchMode,
    query: String,
    enabled: Boolean,
    pinnedApps: List<AppInfo>,
): Boolean = enabled && mode == SearchMode.TEXT && query.isBlank() && pinnedApps.isNotEmpty()
