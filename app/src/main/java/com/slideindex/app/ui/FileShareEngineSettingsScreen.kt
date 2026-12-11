package com.slideindex.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.pickresult.SearchEngineIcon
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsVerticalReorderList
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileShareEngineSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onAddTarget: () -> Unit,
    onDeleteEngine: (String) -> Unit,
    onReorderEngines: (List<SearchEngineConfig>) -> Unit,
) {
    val fileEngines = remember(settings.searchEngines) {
        SearchEngineStore.fileSharePanelEngines(settings.searchEngines)
    }
    var deletingEngine by remember { mutableStateOf<SearchEngineConfig?>(null) }

    // Hoisted: the settingsLazy* helpers take a plain String, not a composable lambda.
    val addSectionTitle = stringResource(R.string.file_share_engine_screen_add_section)
    val existingEnginesTitle = stringResource(
        R.string.file_share_engine_screen_existing_title, fileEngines.size,
    )
    val shareEngineTip = stringResource(R.string.file_share_engine_screen_tip)
    val shareEngineEmpty = stringResource(R.string.file_share_engine_screen_empty)

    SettingsScreenScaffold(
        title = stringResource(R.string.drag_drop_flow_file_engines_title),
        subtitle = stringResource(R.string.file_share_engine_screen_subtitle),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "file-share-add-section",
            title = addSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "file-share-add-group",
            items = listOf(
                settingsCardScopeItem("add-share-target") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                MiuixIcons.Symbol.Add.at(330f),
                                contentDescription = label,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = stringResource(R.string.file_share_engine_add_target),
                        subtitle = stringResource(R.string.file_share_engine_screen_add_subtitle),
                        onClick = onAddTarget,
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "file-share-list-section",
            title = existingEnginesTitle,
        )
        settingsLazyTipCard(
            key = "file-share-tip",
            text = shareEngineTip,
        )

        if (fileEngines.isEmpty()) {
            settingsLazyHint(key = "file-share-empty", text = shareEngineEmpty)
        } else {
            LazySettingsItem(key = "file-share-list") {
                SettingsVerticalReorderList(
                    items = fileEngines,
                    key = { it.id },
                    onReorder = onReorderEngines,
                ) { engine, _, segmentIndex, segmentCount, dragModifier ->
                    val summaryText = engine.targetActivity?.takeIf { it.isNotBlank() }?.let { act ->
                        "${engine.targetPackage} · ${act.substringAfterLast('.')}"
                    } ?: engine.targetPackage ?: stringResource(R.string.file_share_engine_screen_installed_app)
                    BasicComponent(
                        modifier = dragModifier.miuixGroupedCardItem(segmentIndex, segmentCount),
                        title = engine.name,
                        summary = summaryText,
                        startAction = {
                            SearchEngineIcon(engine = engine, modifier = Modifier.size(24.dp))
                        },
                        endActions = {
                            IconButton(onClick = { deletingEngine = engine }) {
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Delete.at(330f),
                                    contentDescription = stringResource(R.string.search_engine_delete_confirm),
                                    tint = MiuixTheme.colorScheme.error,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    val engineToDelete = deletingEngine
    MiuixConfirmDialog(
        show = engineToDelete != null,
        onDismissRequest = { deletingEngine = null },
        title = stringResource(R.string.search_engine_delete_title),
        message = engineToDelete?.let {
            stringResource(R.string.search_engine_delete_message, it.name)
        },
        confirmText = stringResource(R.string.search_engine_delete_confirm),
        onConfirm = {
            engineToDelete?.let { engine ->
                onDeleteEngine(engine.id)
                deletingEngine = null
            }
        },
    )
}
