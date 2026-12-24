package com.slideindex.app.overlay.searchpanel

import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.settings.SearchPanelPinnedAppsCodec

/** 搜索面板引擎坞里的单个「固定项」：应用，或动作 / 快捷方式。 */
sealed interface SearchPanelPinnedItem {
    val key: String

    data class App(
        override val key: String,
        val app: AppInfo,
    ) : SearchPanelPinnedItem

    data class Action(
        override val key: String,
        val action: GestureAction,
        val label: String,
    ) : SearchPanelPinnedItem
}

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
 * 把设置里的「固定项」目标键解析成有序的 [SearchPanelPinnedItem] 列表（应用 + 动作 + 快捷方式）。
 *
 * 顺序严格按用户配置；失效的应用键或无法解码的动作键直接丢弃。
 */
fun resolvePinnedItems(
    apps: List<AppInfo>,
    targets: List<String>,
    labelOfAction: (GestureAction) -> String,
): List<SearchPanelPinnedItem> {
    if (targets.isEmpty()) return emptyList()
    val byTarget = apps.associateBy { AppTarget.encode(it.packageName, it.cloneUserId) }
    return targets.mapNotNull { target ->
        if (SearchPanelPinnedAppsCodec.isActionTarget(target)) {
            val action = SearchPanelPinnedAppsCodec.decodeAction(target) ?: return@mapNotNull null
            SearchPanelPinnedItem.Action(
                key = target,
                action = action,
                label = labelOfAction(action).ifBlank { action.type.name },
            )
        } else {
            val app = byTarget[target] ?: return@mapNotNull null
            SearchPanelPinnedItem.App(key = target, app = app)
        }
    }
}

/**
 * 引擎坞什么时候换成「固定应用 / 固定项」。
 *
 * 只认三件事：文本模式、搜索框为空、开关打开且至少有一个能解析的条目。
 * 图片模式（引擎坞显示的是搜图引擎）、锁定分区、搜索历史模式都不受影响。
 */
fun shouldShowPinnedAppsDock(
    mode: SearchMode,
    query: String,
    enabled: Boolean,
    pinnedApps: List<AppInfo>,
): Boolean = enabled && mode == SearchMode.TEXT && query.isBlank() && pinnedApps.isNotEmpty()

/** 与 [shouldShowPinnedAppsDock] 同口径，面向包含动作 / 快捷方式的混合列表。 */
fun shouldShowPinnedItemsDock(
    mode: SearchMode,
    query: String,
    enabled: Boolean,
    pinnedItems: List<SearchPanelPinnedItem>,
): Boolean = enabled && mode == SearchMode.TEXT && query.isBlank() && pinnedItems.isNotEmpty()
