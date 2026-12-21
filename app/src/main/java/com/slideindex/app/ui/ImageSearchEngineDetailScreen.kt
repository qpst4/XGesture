@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.search.ImageSearchEngine
import com.slideindex.app.settings.AggregatedImageSearchEngineConfig
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.settings.SearchIconType
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSearchEngineDetailScreen(
    engine: ImageSearchEngine,
    config: AggregatedImageSearchEngineConfig,
    onBack: () -> Unit,
    onShowInPanelChange: (Boolean) -> Unit,
    onPreloadChange: (Boolean) -> Unit,
    onIconChange: (SearchIconType, String?, String?, String?) -> Unit,
) {
    val modeHint = "${imageSearchEngineModeLabel(engine)} · ${imageSearchEngineModeDescription(engine)}"

    SettingsScreenScaffold(
        title = engine.displayName,
        onBack = onBack,
    ) {
        settingsLazyHint(key = "image-search-engine-mode-hint", text = modeHint)
        groupedCardItems(
            keyPrefix = "image-search-engine-options",
            items = buildList {
                add(
                    settingsCardScopeItem("custom-icon") {
                        val preview = SearchEngineConfig(
                            id = "imgagg:${engine.name}",
                            name = engine.displayName,
                            engineType = SearchEngineType.EXTERN_JUMP_LINK,
                            iconType = config.iconType,
                            iconPath = config.iconPath,
                            iconSourcePackage = config.iconSourcePackage,
                            textIcon = config.textIcon,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SearchEngineIconPickerHost(
                                engine = preview,
                                size = 44.dp,
                                onIconPath = { path ->
                                    onIconChange(
                                        if (path != null) SearchIconType.URI else SearchIconType.OTHER,
                                        path, null, null,
                                    )
                                },
                                onTextIcon = { text ->
                                    onIconChange(
                                        if (!text.isNullOrBlank()) SearchIconType.TEXT else SearchIconType.OTHER,
                                        null, null, text,
                                    )
                                },
                                onIconSourcePackage = { packageName ->
                                    onIconChange(SearchIconType.OTHER, null, packageName, null)
                                },
                                onReset = {
                                    onIconChange(SearchIconType.OTHER, null, null, null)
                                },
                            )
                            Text(
                                text = stringResource(R.string.image_search_engine_icon_title),
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    },
                )
                add(
                    settingsCardScopeItem("show-in-panel") {
                        SettingSwitchRow(
                            title = stringResource(R.string.image_search_engine_show_in_panel),
                            checked = config.showInPanel,
                            enabled = true,
                            onCheckedChange = onShowInPanelChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("preload-on-open") {
                        SettingSwitchRow(
                            title = stringResource(R.string.image_search_engine_preload_on_open),
                            subtitle = stringResource(R.string.image_search_engine_preload_on_open_desc),
                            checked = config.preloadOnOpen,
                            enabled = config.showInPanel,
                            onCheckedChange = onPreloadChange,
                        )
                    },
                )
            },
        )
    }
}
