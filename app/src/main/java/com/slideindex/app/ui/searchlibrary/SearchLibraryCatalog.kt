package com.slideindex.app.ui.searchlibrary

import android.content.Context
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.macro.MacroStore
import com.slideindex.app.search.NameSearchMatch
import com.slideindex.app.search.NameSearchMatcher
import com.slideindex.app.service.SearchLibraryConfigTrampolineActivity
import com.slideindex.app.settings.SearchLibraryPrefs
import com.slideindex.app.ui.composite.CompositeActionPresetStore
import com.slideindex.app.widget.component.BuiltinComponentCatalog

/**
 * 搜索面板「库」与圆环手写检索共用的一条候选。
 *
 * [action] / [shortcut] 二选一：内置动作、微件组件、组合动作、手势宏用动作执行；
 * 「我的直达」用 [shortcut] 在面板/圆环里启动。
 */
data class SearchLibraryHit(
    val key: String,
    val title: String,
    val subtitle: String,
    val opensConfig: Boolean,
    val match: NameSearchMatch,
    val action: GestureAction? = null,
    val shortcut: ActivityShortcut? = null,
)

/**
 * 搜索范围里的「库」：
 * - 内置动作（不含必须先配参数才能在库里跑起来的动作）；
 * - 微件组件；
 * - 组合动作库；
 * - 手势宏；
 * - 应用内直达 → 我的直达。
 *
 * 偏好统一走 [SearchLibraryPrefs]：隐藏的不出现；设别名后只匹配别名；别名支持首字母匹配。
 * 搜索面板和圆环调用同一个目录，避免两边对「能搜到什么」「别名怎么生效」各说各话。
 */
object SearchLibraryCatalog {

    fun search(
        context: Context,
        query: String,
        activityShortcuts: List<ActivityShortcut> = emptyList(),
        limit: Int = 8,
    ): List<SearchLibraryHit> {
        val normalized = NameSearchMatcher.normalize(query)
        if (normalized.isEmpty() || limit <= 0) return emptyList()
        val aliases = SearchLibraryPrefs.aliases(context)
        val hidden = SearchLibraryPrefs.hiddenKeys(context)
        val opensConfig = SearchLibraryPrefs.opensConfigKeys(context)
        val hits = mutableListOf<SearchLibraryHit>()

        fun addHit(
            key: String,
            title: String,
            subtitle: String,
            opensConfigAvailable: Boolean,
            synonyms: List<String> = emptyList(),
            action: GestureAction? = null,
            shortcut: ActivityShortcut? = null,
        ) {
            if (key in hidden) return
            val alias = aliases[key].orEmpty()
            val score = NameSearchMatcher.score(
                normalized,
                NameSearchMatcher.targets(title, alias, synonyms),
            ) ?: return
            hits += SearchLibraryHit(
                key = key,
                title = title,
                subtitle = alias.ifBlank { subtitle },
                opensConfig = opensConfigAvailable && key in opensConfig,
                match = score,
                action = action,
                shortcut = shortcut,
            )
        }

        // 内置动作
        SearchLibraryActions.build(context).forEach { item ->
            val key = SearchLibraryPrefs.actionKey(item.type)
            addHit(
                key = key,
                title = item.label,
                subtitle = "",
                opensConfigAvailable = item.needsConfig,
                synonyms = SearchLibrarySynonyms.keywords(item.type),
                action = item.action,
            )
        }

        // 组合动作库
        CompositeActionPresetStore.load(context).forEach { preset ->
            addHit(
                key = "composite:${preset.id}",
                title = preset.name,
                subtitle = "",
                opensConfigAvailable = true,
                action = GestureAction.CompositeRef(preset.id),
            )
        }

        // 手势宏
        MacroStore.all(context).forEach { macro ->
            val key = "macro:${macro.id}"
            addHit(
                key = key,
                title = macro.name.ifBlank { macro.id },
                subtitle = "",
                opensConfigAvailable = true,
                action = GestureAction.RunMacro(macro.id),
            )
        }

        // 微件组件（组件说明不参与搜索，太长，容易误命中）
        BuiltinComponentCatalog.ALL.forEach { spec ->
            addHit(
                key = "component:${spec.type}",
                title = context.getString(spec.titleRes),
                subtitle = context.getString(spec.subtitleRes),
                opensConfigAvailable = true,
                action = GestureAction.FloatComponent(spec.type),
            )
        }

        // 应用内直达 → 我的直达
        activityShortcuts.forEach { shortcut ->
            val key = SearchLibraryPrefs.directKey(shortcut.id)
            addHit(
                key = key,
                title = shortcut.label,
                subtitle = context.getString(R.string.activity_shortcut_mine_title),
                opensConfigAvailable = true,
                shortcut = shortcut,
            )
        }

        return hits
            .sortedWith(
                compareBy<SearchLibraryHit> { it.match }
                    // 同名同分时，组件/组合/宏/直达优先于动作目录展开的条目，
                    // 保持与搜索面板原有展示习惯一致。
                    .thenBy { if (it.key.startsWith("action:")) 1 else 0 }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.key },
            )
            .distinctBy { it.key }
            .take(limit)
    }

    /** 动作类条目的可执行动作；「我的直达」返回 null。 */
    fun actionForKey(context: Context, key: String): GestureAction? = when {
        key.startsWith("action:") -> SearchLibraryActions.build(context)
            .firstOrNull { "action:${it.type.name}" == key }
            ?.action
        key.startsWith("composite:") -> GestureAction.CompositeRef(key.removePrefix("composite:"))
        key.startsWith("macro:") -> GestureAction.RunMacro(key.removePrefix("macro:"))
        key.startsWith("component:") -> GestureAction.FloatComponent(key.removePrefix("component:"))
        else -> null
    }

    /**
     * 打开库条目配置页；没有配置页或用户没勾「打开配置」时返回 false（调用方应立即执行）。
     * 与搜索面板原来的判断保持一致：是否打开配置必须**当场**按偏好判断。
     */
    fun openConfig(context: Context, key: String): Boolean {
        if (!SearchLibraryPrefs.opensConfig(context, key)) return false
        return when {
            key.startsWith("component:") -> runCatching {
                context.startActivity(
                    SearchLibraryConfigTrampolineActivity.createComponentDetailIntent(
                        context,
                        key.removePrefix("component:"),
                    ),
                )
            }.isSuccess
            key.startsWith("composite:") -> runCatching {
                context.startActivity(
                    SearchLibraryConfigTrampolineActivity.createNavRouteIntent(
                        context,
                        com.slideindex.app.MainActivity.NAV_ROUTE_COMPOSITE_PRESET_PREFIX +
                            key.removePrefix("composite:"),
                    ),
                )
            }.isSuccess
            key.startsWith("direct:") -> runCatching {
                context.startActivity(
                    SearchLibraryConfigTrampolineActivity.createNavRouteIntent(
                        context,
                        com.slideindex.app.MainActivity.NAV_ROUTE_ACTIVITY_SHORTCUT_EDIT_PREFIX +
                            key.removePrefix("direct:"),
                    ),
                )
            }.isSuccess
            key.startsWith("macro:") -> runCatching {
                context.startActivity(
                    SearchLibraryConfigTrampolineActivity.createNavRouteIntent(
                        context,
                        com.slideindex.app.MainActivity.NAV_ROUTE_MACRO_EDIT_PREFIX +
                            key.removePrefix("macro:"),
                    ),
                )
            }.isSuccess
            key.startsWith("action:") -> {
                val item = SearchLibraryActions.build(context)
                    .firstOrNull { "action:${it.type.name}" == key }
                val action = item?.action
                if (action == null || !item.needsConfig) {
                    false
                } else {
                    when (val target = searchLibraryActionConfigTarget(item.type)) {
                        SearchLibraryActionConfigTarget.None -> false
                        SearchLibraryActionConfigTarget.Params -> runCatching {
                            context.startActivity(
                                SearchLibraryConfigTrampolineActivity.createIntent(context, action),
                            )
                        }.isSuccess
                        is SearchLibraryActionConfigTarget.SettingsPage -> runCatching {
                            context.startActivity(
                                SearchLibraryConfigTrampolineActivity.createAppNavKeyIntent(
                                    context,
                                    target.route,
                                ),
                            )
                        }.isSuccess
                        SearchLibraryActionConfigTarget.ActionDetail -> runCatching {
                            context.startActivity(
                                SearchLibraryConfigTrampolineActivity.createForcePageIntent(
                                    context,
                                    item.type.name,
                                ),
                            )
                        }.isSuccess
                    }
                }
            }
            else -> false
        }
    }
}
