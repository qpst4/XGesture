package com.slideindex.app.ui

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.settings.SearchLibraryPrefs
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixGlassIconDropdown
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.searchlibrary.SearchLibraryAction
import com.slideindex.app.ui.searchlibrary.SearchLibraryActions
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 搜索面板 →「动作与组件」设置页。
 *
 * 与「应用」那页同一套交互：行尾「…」里 **设置别名 / 隐藏 / 打开配置**；
 * 设了别名后只能按别名搜到，但结果里仍显示原名；隐藏后不再进搜索结果；
 * 「打开配置」只在搜索结果里生效（点了打开配置页而不是立即执行）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchPanelLibrarySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 资源读取走 LocalResources（跟随 Configuration），避免 LocalContext 缓存旧资源。
    val resources = LocalResources.current
    val settingsRepository = com.slideindex.app.ui.compose.rememberSettingsRepository()
    val appSettings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = settingsRepository.readSnapshot(),
    )
    var query by remember { mutableStateOf("") }
    var aliasTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var aliasText by remember { mutableStateOf("") }
    // 0 = 全部，1 = 已隐藏，2 = 配置&编辑
    var filter by remember { mutableIntStateOf(0) }

    val actions = remember { SearchLibraryActions.build(context) }
    var aliases by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var hidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    var opensConfig by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 与本页其它入口保持一致：偏好变更后主动重读，而不是靠局部版本号刷新
    //（AGENTS 5.5：列表必须订阅可观察数据或主动重新加载）。
    fun reloadPrefs() {
        aliases = SearchLibraryPrefs.aliases(context)
        hidden = SearchLibraryPrefs.hiddenKeys(context)
        opensConfig = SearchLibraryPrefs.opensConfigKeys(context)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { reloadPrefs() }

    // 组合动作库 / 手势宏 / 微件组件 / 我的直达：与内置动作共用别名、隐藏偏好，
    // 每类都支持「打开配置」（直达打开对应编辑页，组合打开对应预设编辑器）。
    val activityShortcuts = appSettings.activityShortcuts
    val extras = remember(context, resources, activityShortcuts) {
        buildList {
            com.slideindex.app.ui.composite.CompositeActionPresetStore.load(context).forEach {
                add(Triple("composite:${it.id}", it.name, ""))
            }
            com.slideindex.app.macro.MacroStore.all(context).forEach {
                add(Triple("macro:${it.id}", it.name.ifBlank { it.id }, ""))
            }
            com.slideindex.app.widget.component.BuiltinComponentCatalog.ALL.forEach {
                add(
                    Triple(
                        "component:${it.type}",
                        resources.getString(it.titleRes),
                        resources.getString(it.subtitleRes),
                    ),
                )
            }
            activityShortcuts.forEach { shortcut ->
                add(
                    Triple(
                        SearchLibraryPrefs.directKey(shortcut.id),
                        shortcut.label,
                        resources.getString(R.string.activity_shortcut_mine_title),
                    ),
                )
            }
        }
    }

    val allKeys = remember(actions, extras) {
        actions.map { SearchLibraryPrefs.actionKey(it.type) } + extras.map { it.first }
    }
    val hiddenCount = allKeys.count { SearchLibraryPrefs.isHidden(context, it) }
    val configCount = allKeys.count { SearchLibraryPrefs.opensConfig(context, it) }
    val normalizedQuery = query.trim().lowercase()
    val visible = remember(actions, aliases, normalizedQuery, filter, hidden, opensConfig) {
        val byFilter = actions.filter { item ->
            val key = SearchLibraryPrefs.actionKey(item.type)
            when (filter) {
                1 -> key in hidden
                2 -> key in opensConfig
                else -> true
            }
        }
        if (normalizedQuery.isEmpty()) {
            byFilter
        } else {
            byFilter.filter { item ->
                val alias = aliases[SearchLibraryPrefs.actionKey(item.type)].orEmpty()
                item.label.lowercase().contains(normalizedQuery) ||
                    alias.lowercase().contains(normalizedQuery) ||
                    com.slideindex.app.util.PinyinHelper.sortKey(item.label).contains(normalizedQuery) ||
                    com.slideindex.app.util.PinyinHelper.initialKey(item.label).contains(normalizedQuery)
            }
        }
    }

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.search_panel_library_search_title),
        searchQuery = query,
        onSearchQueryChange = { query = it },
        onBack = onBack,
        pageHint = stringResource(R.string.search_panel_library_search_desc),
        hintResId = R.string.search_app_settings_search_label,
    ) {
        item(key = "library-filter-tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                LibraryFilterPill(
                    label = stringResource(R.string.search_app_settings_filter_all),
                    selected = filter == 0,
                    onClick = { filter = 0 },
                )
                LibraryFilterPill(
                    label = stringResource(R.string.search_app_settings_filter_hidden, hiddenCount),
                    selected = filter == 1,
                    onClick = { filter = 1 },
                )
                LibraryFilterPill(
                    label = stringResource(R.string.search_app_settings_filter_config, configCount),
                    selected = filter == 2,
                    onClick = { filter = 2 },
                )
            }
        }
        if (visible.isEmpty()) {
            item(key = "library-settings-empty") {
                SmallTitle(stringResource(R.string.search_app_settings_empty))
            }
        } else {
            groupedCardItems(
                keyPrefix = "search-library-settings",
                items = visible.map { item ->
                    settingsCardScopeItem("library-${item.type.name}") {
                        SearchLibraryActionRow(
                            item = item,
                            alias = aliases[SearchLibraryPrefs.actionKey(item.type)].orEmpty(),
                            hidden = SearchLibraryPrefs.actionKey(item.type) in hidden,
                            opensConfig = SearchLibraryPrefs.actionKey(item.type) in opensConfig,
                            opensConfigAvailable = item.needsConfig,
                            onEditAlias = {
                                val key = SearchLibraryPrefs.actionKey(item.type)
                                aliasTarget = key to item.label
                                aliasText = aliases[key].orEmpty()
                            },
                            onToggleHidden = { hide ->
                                SearchLibraryPrefs.setHidden(context, item.type, hide)
                                reloadPrefs()
                            },
                            onToggleOpensConfig = { enabled ->
                                SearchLibraryPrefs.setOpensConfig(context, item.type, enabled)
                                reloadPrefs()
                            },
                        )
                    }
                },
            )
        }
        val visibleExtras = extras.filter { (key, title, subtitle) ->
            val matchFilter = when (filter) {
                1 -> SearchLibraryPrefs.isHidden(context, key)
                2 -> SearchLibraryPrefs.opensConfig(context, key)
                else -> true
            }
            if (!matchFilter) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true
            val alias = aliases[key].orEmpty()
            title.lowercase().contains(normalizedQuery) ||
                subtitle.lowercase().contains(normalizedQuery) ||
                alias.lowercase().contains(normalizedQuery) ||
                com.slideindex.app.util.PinyinHelper.sortKey(title).contains(normalizedQuery) ||
                com.slideindex.app.util.PinyinHelper.initialKey(title).contains(normalizedQuery)
        }
        if (visibleExtras.isNotEmpty()) {
            groupedCardItems(
                keyPrefix = "search-library-extras",
                items = visibleExtras.map { (key, title, subtitle) ->
                    settingsCardScopeItem("extra-$key") {
                        SearchLibraryExtraRow(
                            key = key,
                            title = title,
                            subtitle = subtitle,
                            alias = aliases[key].orEmpty(),
                            hidden = SearchLibraryPrefs.isHidden(context, key),
                            opensConfig = SearchLibraryPrefs.opensConfig(context, key),
                            opensConfigAvailable = key.startsWith("component:") ||
                                key.startsWith("macro:") ||
                                key.startsWith("composite:") ||
                                key.startsWith("direct:"),
                            onEditAlias = {
                                aliasTarget = key to title
                                aliasText = aliases[key].orEmpty()
                            },
                            onToggleHidden = { hide ->
                                SearchLibraryPrefs.setHidden(context, key, hide)
                                reloadPrefs()
                            },
                            onToggleOpensConfig = { enabled ->
                                SearchLibraryPrefs.setOpensConfig(context, key, enabled)
                                reloadPrefs()
                            },
                        )
                    }
                },
            )
        }
    }

    val editing = aliasTarget
    MiuixFormDialog(
        show = editing != null,
        title = stringResource(R.string.search_app_settings_alias_title),
        onDismissRequest = { aliasTarget = null },
        onConfirm = {
            editing?.let { (key, _) ->
                SearchLibraryPrefs.setAlias(context, key, aliasText)
                reloadPrefs()
            }
        },
        confirmEnabled = true,
    ) {
        MiuixLabeledTextField(
            value = aliasText,
            onValueChange = { aliasText = it },
            label = stringResource(R.string.search_app_settings_alias_label),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        editing?.let { (_, label) ->
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun SearchLibraryActionRow(
    item: SearchLibraryAction,
    alias: String,
    hidden: Boolean,
    opensConfig: Boolean,
    opensConfigAvailable: Boolean,
    onEditAlias: () -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onToggleOpensConfig: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = com.slideindex.app.ui.gestureActionTypeOutlinedIcon(item.type),
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .background(
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                    RoundedCornerShape(10.dp),
                )
                .padding(8.dp),
            tint = MiuixTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.label,
                    style = MiuixTheme.textStyles.title4,
                    color = if (hidden) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceContainer
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (alias.isNotBlank()) {
                Text(
                    text = stringResource(R.string.search_app_settings_alias_summary, alias),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (hidden) {
            Text(
                text = stringResource(R.string.search_app_settings_hidden_tag),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        if (opensConfig) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.search_app_settings_opens_config_tag),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(6.dp))
        MiuixGlassIconDropdown(
            entries = listOf(
                DropdownEntry(
                    items = buildList {
                        add(
                            DropdownItem(
                                text = stringResource(R.string.search_app_settings_alias_title),
                                onClick = onEditAlias,
                            ),
                        )
                        add(
                            DropdownItem(
                                text = if (hidden) {
                                    stringResource(R.string.search_app_settings_show)
                                } else {
                                    stringResource(R.string.search_app_settings_hide)
                                },
                                onClick = { onToggleHidden(!hidden) },
                            ),
                        )
                        if (opensConfigAvailable) {
                            add(
                                DropdownItem(
                                    text = stringResource(R.string.search_app_settings_opens_config),
                                    onClick = { onToggleOpensConfig(!opensConfig) },
                                ),
                            )
                        }
                    },
                ),
            ),
            icon = materialSymbol("MoreVert"),
            contentDescription = item.label,
            capsule = false,
        )
    }
}

@Composable
private fun SearchLibraryExtraRow(
    key: String,
    title: String,
    subtitle: String,
    alias: String,
    hidden: Boolean,
    opensConfig: Boolean,
    opensConfigAvailable: Boolean,
    onEditAlias: () -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onToggleOpensConfig: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.title4,
                color = if (hidden) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    MiuixTheme.colorScheme.onSurfaceContainer
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = alias.ifBlank { subtitle }
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (hidden) {
            Text(
                text = stringResource(R.string.search_app_settings_hidden_tag),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        if (opensConfig) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.search_app_settings_opens_config_tag),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(6.dp))
        MiuixGlassIconDropdown(
            entries = listOf(
                DropdownEntry(
                    items = buildList {
                        add(
                            DropdownItem(
                                text = stringResource(R.string.search_app_settings_alias_title),
                                onClick = onEditAlias,
                            ),
                        )
                        add(
                            DropdownItem(
                                text = if (hidden) {
                                    stringResource(R.string.search_app_settings_show)
                                } else {
                                    stringResource(R.string.search_app_settings_hide)
                                },
                                onClick = { onToggleHidden(!hidden) },
                            ),
                        )
                        if (opensConfigAvailable) {
                            add(
                                DropdownItem(
                                    text = stringResource(R.string.search_app_settings_opens_config),
                                    onClick = { onToggleOpensConfig(!opensConfig) },
                                ),
                            )
                        }
                    },
                ),
            ),
            icon = materialSymbol("MoreVert"),
            contentDescription = title,
            capsule = false,
        )
    }
}

/** 「全部 / 已隐藏 / 配置&编辑」的筛选标签。 */
@Composable
private fun LibraryFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (selected) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSecondaryContainer
    }
    Text(
        text = label,
        style = MiuixTheme.textStyles.footnote1,
        color = contentColor,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
