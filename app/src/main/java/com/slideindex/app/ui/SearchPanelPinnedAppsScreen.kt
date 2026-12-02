package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.settings.SearchPanelPinnedAppsCodec
import com.slideindex.app.ui.compose.appChecklistItems
import com.slideindex.app.ui.compose.collectPickerAppsAsState
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 搜索面板「固定应用」选择页。
 *
 * 只做一件事：从完整应用清单里勾选一批应用，顺序就是它们将来在搜索面板引擎区里的顺序。
 * 列表行复用 [appChecklistItems]（与全息启动器的应用页同一份实现），因此搜索、分身、
 * 加载/空态行为与既有选择器完全一致，不引入第二套精简列表。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchPanelPinnedAppsScreen(
    selectedTargets: List<String>,
    onBack: () -> Unit,
    onSetSelection: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val allApps by collectPickerAppsAsState(includeClones = true)
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(allApps) {
        if (allApps.isNotEmpty()) isLoading = false
    }

    val selectedKeys = remember(selectedTargets) { selectedTargets.toSet() }
    val visibleApps = remember(allApps, searchQuery) {
        val query = searchQuery.trim().lowercase()
        allApps
            .filter { app ->
                if (query.isEmpty()) return@filter true
                app.label.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query) ||
                    app.pinyinKey.contains(query)
            }
            .sortedBy { it.pinyinKey }
    }
    val visibleKeys = remember(visibleApps) {
        visibleApps.map { AppTarget.encode(it.packageName, it.cloneUserId) }
    }
    val limitText = stringResource(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES)
    val sectionTitle = stringResource(
        R.string.search_panel_pinned_apps_section_count,
        selectedKeys.size,
        allApps.size,
    )
    // `LazyListScope` 里的 lambda 不是 composable，文案必须在组合期先取好。
    val loadingText = stringResource(R.string.loading)
    val emptyAppsText = stringResource(R.string.no_apps)

    fun toggle(target: String, selected: Boolean) {
        if (selected) {
            onSetSelection(selectedTargets.filterNot { it == target })
            return
        }
        if (selectedTargets.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
            Toast.makeText(context, limitText, Toast.LENGTH_SHORT).show()
            return
        }
        onSetSelection(SearchPanelPinnedAppsCodec.normalize(selectedTargets + target))
    }

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.search_panel_pinned_apps_pick_title),
        pageHint = stringResource(R.string.search_panel_pinned_apps_pick_hint),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onBack = onBack,
        extraActions = {
            if (visibleApps.isNotEmpty() && selectedKeys.size < SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                MiuixTopBarIconButton(
                    onClick = {
                        onSetSelection(
                            SearchPanelPinnedAppsCodec.normalize(selectedTargets + visibleKeys),
                        )
                    },
                ) {
                    Icon(
                        Icons.Default.SelectAll,
                        contentDescription = stringResource(R.string.holographic_apps_select_all),
                    )
                }
            }
        },
    ) {
        settingsLazySmallTitle(
            key = "section-pinned-apps",
            title = sectionTitle,
        )
        appChecklistItems(
            apps = visibleApps,
            selectedKeys = selectedKeys,
            isLoading = isLoading,
            loadingText = loadingText,
            emptyText = emptyAppsText,
            keyOf = { AppTarget.encode(it.packageName, it.cloneUserId) },
            onToggle = { _, target -> toggle(target, target in selectedKeys) },
        )
    }
}
