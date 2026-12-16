package com.slideindex.app.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    var query by remember { mutableStateOf("") }
    var aliasTarget by remember { mutableStateOf<SearchLibraryAction?>(null) }
    var aliasText by remember { mutableStateOf("") }

    val actions = remember { SearchLibraryActions.build(context) }
    var aliases by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var hidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    var opensConfig by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 与本页其它入口保持一致：偏好变更后主动重读，而不是靠局部版本号刷新
    //（AGENTS 5.5：列表必须订阅可观察数据或主动重新加载）。
    fun reloadPrefs() {
        aliases = SearchLibraryPrefs.aliases(context)
        hidden = SearchLibraryPrefs.hiddenTypes(context)
        opensConfig = SearchLibraryPrefs.opensConfigTypes(context)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { reloadPrefs() }

    val normalizedQuery = query.trim().lowercase()
    val visible = remember(actions, aliases, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            actions
        } else {
            actions.filter { item ->
                val alias = aliases[item.type.name].orEmpty()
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
                            alias = aliases[item.type.name].orEmpty(),
                            hidden = item.type.name in hidden,
                            opensConfig = item.type.name in opensConfig,
                            onEditAlias = {
                                aliasTarget = item
                                aliasText = aliases[item.type.name].orEmpty()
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
    }

    val editing = aliasTarget
    MiuixFormDialog(
        show = editing != null,
        title = stringResource(R.string.search_app_settings_alias_title),
        onDismissRequest = { aliasTarget = null },
        onConfirm = {
            editing?.let { target ->
                SearchLibraryPrefs.setAlias(context, target.type, aliasText)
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
        editing?.let { target ->
            Text(
                text = target.label,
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
                if (hidden) {
                    Spacer(Modifier.width(6.dp))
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
        MiuixGlassIconDropdown(
            entries = listOf(
                DropdownEntry(
                    items = listOf(
                        DropdownItem(
                            text = stringResource(R.string.search_app_settings_alias_title),
                            onClick = onEditAlias,
                        ),
                        DropdownItem(
                            text = if (hidden) {
                                stringResource(R.string.search_app_settings_show)
                            } else {
                                stringResource(R.string.search_app_settings_hide)
                            },
                            onClick = { onToggleHidden(!hidden) },
                        ),
                        DropdownItem(
                            text = stringResource(R.string.search_app_settings_opens_config),
                            onClick = { onToggleOpensConfig(!opensConfig) },
                        ),
                    ),
                ),
            ),
            icon = materialSymbol("MoreVert"),
            contentDescription = item.label,
            capsule = false,
        )
    }
}
