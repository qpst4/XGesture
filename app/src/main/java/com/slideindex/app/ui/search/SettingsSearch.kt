package com.slideindex.app.ui.search

import android.content.res.Resources
import com.slideindex.app.R
import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.ui.navigation.isRootDestination
import com.slideindex.app.util.PinyinHelper

/**
 * 一条可搜索项：页面命中或行命中。两者都跳到 [page]，行命中只是把标题亮出来，
 * 本轮不做"滚到那一行"（Compose 的 LazyList 没有 scrollToKey，逐页接线成本另算）。
 *
 * @param path 副标题用的完整路径，形如 `首页 › 交互与外观 › 悬浮窗材质`。
 *   页面命中时是"到父页面为止"的路径（标题本身就是当前页），行命中时连页面一起带上。
 */
internal data class SettingsSearchItem(
    val title: String,
    val pageTitle: String,
    val path: String,
    val page: SettingsSearchPage,
    val isPage: Boolean,
) {
    /**
     * 全拼 / 首字母检索键。
     *
     * 懒算而不是构造时算：索引有 600+ 条，`PinyinHelper` 按字符调 pinyin4j，构造时算会让
     * 每次打开设置搜索都付一遍全量转换；放进 [matchTier] 又会每次击键重付一遍。懒值只在该
     * 条目真正走到第 3 档时算一次，之后所有击键复用。
     *
     * `lazy` 委托不进 data class 的 equals / hashCode（只比较构造参数），
     * 索引一致性测试里的比较语义不受影响。
     */
    val pinyinKey: String by lazy(LazyThreadSafetyMode.NONE) { PinyinHelper.sortKey(title) }
    val initialsKey: String by lazy(LazyThreadSafetyMode.NONE) { PinyinHelper.initialKey(title) }
}

/** 结果分成「设置页面」与「页面下的设置项」两段。 */
internal data class SettingsSearchResults(
    val pageHits: List<SettingsSearchItem>,
    val rowHits: List<SettingsSearchItem>,
) {
    val isEmpty: Boolean get() = pageHits.isEmpty() && rowHits.isEmpty()
}

/** 结果上限：再多的命中用户也只会看前几屏，截断能省掉一整个长列表的组合开销。 */
internal const val SettingsSearchResultLimit = 80

/**
 * 从搜索结果进页面时要补进返回栈的链（根在前、目标页最后，**不含 tab 根页**——它由 tab 栈自带）。
 *
 * 搜索结果直接 `add(key)` 会让返回落到 tab 根；带上 parent 链后，返回落回父页。链上的
 * `parent` 只影响返回栈，不影响结果副标题（那条走 [settingsSearchAncestors]）。
 * 带防环上限：parent 填错也不该让导航卡死。
 */
internal fun settingsSearchBackStackChain(
    page: SettingsSearchPage,
    byKey: Map<AppNavKey, SettingsSearchPage>,
): List<AppNavKey> {
    val chain = ArrayDeque<AppNavKey>()
    val seen = mutableSetOf<AppNavKey>()
    var cursor: SettingsSearchPage? = page
    var depth = 0
    while (cursor != null && depth++ < 8) {
        if (!seen.add(cursor.key)) break
        if (chain.isNotEmpty() && cursor.key.isRootDestination()) break
        chain.addFirst(cursor.key)
        if (cursor.key.isRootDestination()) break
        cursor = cursor.parent?.let(byKey::get)
    }
    return chain.toList()
}

/**
 * 把索引摊平成可搜索项：每页一条「页面」，再加上它登记的每一行。
 *
 * 抽成普通函数（而不是留在 composable 的 `remember` 里）是为了让单测能直接校验
 * "每一行都搜得到"——索引有 600+ 条行，靠人眼 review 一定会漏。
 */
internal fun buildSettingsSearchItems(resources: Resources): List<SettingsSearchItem> {
    val byKey = SettingsSearchIndex.byKey
    return SettingsSearchIndex.pages.flatMap { page ->
        val pageTitle = resources.getString(page.title)
        // 副标题走完整路径：`首页 › 交互与外观 › 悬浮窗材质`，而不是只报一个 tab 名。
        val ancestors = settingsSearchAncestors(page, byKey).map { resources.getString(it.title) }
        val pagePath = (listOf(resources.getString(settingsSearchTabLabel(page.tab))) + ancestors)
            .joinToString(SettingsSearchPathSeparator)
        val pageHitSummary = pagePath
        val rowHitSummary = if (pagePath == pageTitle) {
            pageTitle
        } else {
            "$pagePath$SettingsSearchPathSeparator$pageTitle"
        }
        buildList {
            add(SettingsSearchItem(pageTitle, pageTitle, pageHitSummary, page, isPage = true))
            page.rows.forEach { row ->
                add(
                    SettingsSearchItem(
                        title = resources.getString(row.title),
                        pageTitle = pageTitle,
                        path = rowHitSummary,
                        page = page,
                        isPage = false,
                    ),
                )
            }
        }
    }
}

/** tab 名资源 id：拼路径时在非 composable 上下文里用。 */
private fun settingsSearchTabLabel(tab: MainBottomNavDestination): Int = when (tab) {
    MainBottomNavDestination.Home -> R.string.main_nav_home
    MainBottomNavDestination.Shake -> R.string.main_nav_shake
    MainBottomNavDestination.Library -> R.string.main_nav_library
    MainBottomNavDestination.Extension -> R.string.main_nav_extension
}

/** 路径分隔符：与系统"面包屑"同款，避免和文案里的顿号混在一起。 */
private const val SettingsSearchPathSeparator = " › "

/**
 * 从 [page] 往上数祖先页（根在前、父页在后），遇到 tab 根页就停。
 *
 * 只用于拼副标题路径，所以带防环上限：`parent` 是导航推断出来的，理论上不该成环，
 * 但填错了也不该让搜索卡死。
 */
internal fun settingsSearchAncestors(
    page: SettingsSearchPage,
    byKey: Map<AppNavKey, SettingsSearchPage>,
): List<SettingsSearchPage> {
    val chain = ArrayDeque<SettingsSearchPage>()
    var cursor = page.parent?.let(byKey::get)
    var depth = 0
    while (cursor != null && depth++ < 8) {
        if (cursor.key.isRootDestination()) break
        chain.addFirst(cursor)
        cursor = cursor.parent?.let(byKey::get)
    }
    return chain.toList()
}

/**
 * 四档排序：全等 > 前缀 > 包含 > 全拼（`xuanfuqiu` 命中「悬浮球」）> 首字母（`xfq` 同样命中）。
 * 首字母排最后，且只对 2 个字符以上的查询生效：单字母的首字母命中和「包含」一样宽，
 * 会把真正的短标题挤下去。
 *
 * 不抄 miuix 示例里那套「词边界」档：它靠大写字母与非字母数字判边界，中文永远不命中，
 * 照搬只会多一档死代码。
 */
internal fun rankSettingsSearch(
    items: List<SettingsSearchItem>,
    query: String,
    limit: Int = SettingsSearchResultLimit,
): List<SettingsSearchItem> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return items
        .mapNotNull { item -> matchTier(item, q)?.let { item to it } }
        .sortedWith(
            compareBy<Pair<SettingsSearchItem, Int>> { it.second }
                .thenBy { if (it.first.isPage) 0 else 1 }
                // 同一行可能挂在多个"共用同一个 Screen 文件"的页面上（剪贴板浮窗那一家四口），
                // 路径短的先留下，结果里就不会出现四条一模一样的「背景模糊」。
                .thenBy { it.first.path.length }
                .thenBy { it.first.title.length }
                .thenBy { it.first.title },
        )
        .map { it.first }
        .distinctBy { it.title }
        .take(limit)
}

/** 供 UI 直接消费：页面命中与行命中各成一段。 */
internal fun buildSettingsSearchResults(results: List<SettingsSearchItem>): SettingsSearchResults =
    SettingsSearchResults(
        pageHits = results.filter { it.isPage },
        rowHits = results.filterNot { it.isPage },
    )

/**
 * 页面命中的列表 key：**必须带标题**。索引允许多个标题共用同一路由
 * （「内置动作」与「应用内直达」都落 ActionCenter，剪贴板浮窗一家四口同理），
 * 只按 page.key 做 key 会在查询同时命中它们时撞 LazyColumn 重复 key 崩溃。
 */
internal fun settingsSearchPageItemKey(hit: SettingsSearchItem): String =
    "page:${hit.page.key}:${hit.title}"

/** 首字母命中的最短查询长度：单字母放进第 4 档会让结果被首字母命中刷满。 */
private const val InitialsMinQueryLength = 2

private fun matchTier(item: SettingsSearchItem, q: String): Int? {
    val lower = item.title.lowercase()
    return when {
        lower == q -> 0
        lower.startsWith(q) -> 1
        lower.contains(q) -> 2
        item.pinyinKey.contains(q) -> 3
        q.length >= InitialsMinQueryLength && item.initialsKey.contains(q) -> 4
        else -> null
    }
}
