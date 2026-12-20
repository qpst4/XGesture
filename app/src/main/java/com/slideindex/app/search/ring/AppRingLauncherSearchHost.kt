package com.slideindex.app.search.ring

import android.content.Context
import com.slideindex.app.activity.toQuickLauncherItem
import com.slideindex.app.data.AppSearchMatcher
import com.slideindex.app.data.SearchAppPrefs
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.overlay.ringlauncher.RingLauncherSearchCandidate
import com.slideindex.app.overlay.ringlauncher.RingLauncherSearchHost
import com.slideindex.app.overlay.ringlauncher.RingLauncherSearchRequest
import com.slideindex.app.search.NameSearchMatch
import com.slideindex.app.search.NameSearchMatcher
import com.slideindex.app.ui.searchlibrary.SearchLibraryCatalog
import com.slideindex.app.util.AppLocaleApplier

/**
 * 圆环手写检索在 `:app` 侧的实现。
 *
 * 每次检索把两类来源按同一套 [NameSearchMatcher] 打分后混排：
 * 1. 已安装应用（受搜索面板「应用」开关、隐藏与别名约束）；
 * 2. 搜索面板「库」：内置动作、微件组件、组合动作、手势宏与「我的直达」
 *    （受搜索面板「动作与组件」开关、隐藏、别名与「打开配置」约束）。
 *
 * 条目是否「打开配置」由调用时的偏好决定，圆环只负责展示与分派。
 */
class AppRingLauncherSearchHost(context: Context) : RingLauncherSearchHost {

    private val launchContext = context.applicationContext
    /** 复用应用界面语言设置，避免圆环里的动作/组件/直达名称跟随系统语言。 */
    private val searchContext = AppLocaleApplier.wrapOverlayContext(launchContext)

    override fun search(request: RingLauncherSearchRequest): List<RingLauncherSearchCandidate> {
        val normalized = NameSearchMatcher.normalize(request.query)
        if (normalized.isEmpty() || request.maxResults <= 0) return emptyList()

        val ranked = mutableListOf<Pair<NameSearchMatch, RingLauncherSearchCandidate>>()

        if (request.settings.searchPanelAppSearchEnabled) {
            val hidden = SearchAppPrefs.hiddenTargets(searchContext)
            val aliases = SearchAppPrefs.aliases(searchContext)
            request.apps
                .distinctBy { AppTarget.encode(it.packageName, it.cloneUserId) }
                .forEach { app ->
                    val target = AppTarget.encode(app.packageName, app.cloneUserId)
                    val alias = aliases[target].orEmpty().trim().ifEmpty { null }
                    // 隐藏优先于别名：隐藏后的应用不再参与任何检索（包括别名）。
                    if (target in hidden) return@forEach
                    val match = AppSearchMatcher.score(app, normalized, alias) ?: return@forEach
                    ranked += match to RingLauncherSearchCandidate(
                        key = "app:$target",
                        title = app.label,
                        subtitle = alias.orEmpty(),
                        item = QuickLauncherItem.app(app.packageName, app.label, app.cloneUserId),
                    )
                }
        }

        if (request.settings.searchPanelLibrarySearchEnabled) {
            SearchLibraryCatalog.search(
                context = searchContext,
                query = normalized,
                activityShortcuts = request.activityShortcuts,
                limit = request.maxResults,
            ).forEach { hit ->
                val item = hit.action
                    ?.let { action -> QuickLauncherItem.action(action, hit.title) }
                    ?: hit.shortcut?.toQuickLauncherItem()
                    ?: return@forEach
                ranked += hit.match to RingLauncherSearchCandidate(
                    key = hit.key,
                    title = hit.title,
                    subtitle = hit.subtitle,
                    item = item,
                    opensConfig = hit.opensConfig,
                )
            }
        }

        return ranked
            .sortedWith(
                compareBy<Pair<NameSearchMatch, RingLauncherSearchCandidate>> { it.first }
                    // 同名同分时不按来源分先后：应用与动作/组件真正同级。
                    .thenBy { it.second.title.length }
                    .thenBy { it.second.title.lowercase() }
                    .thenBy { it.second.key },
            )
            .distinctBy { it.second.key }
            .take(request.maxResults)
            .map { it.second }
    }

    override fun openConfig(key: String): Boolean =
        SearchLibraryCatalog.openConfig(launchContext, key)
}
