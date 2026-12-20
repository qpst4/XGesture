@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.overlay.searchpanel.FilePermissionTrampolineActivity
import com.slideindex.app.search.SearchEngineImporter
import com.slideindex.app.search.SearchEngineShareCodec
import com.slideindex.app.search.contacts.ContactSearchIndex
import com.slideindex.app.search.files.FileSearchIndex
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.settings.SearchMatchFeature
import com.slideindex.app.settings.SearchPanelAppDisplayStyle
import com.slideindex.app.settings.SearchPanelBarPosition
import com.slideindex.app.settings.SearchPanelEnterAction
import com.slideindex.app.settings.SearchPanelHistoryCapacity
import com.slideindex.app.settings.SearchPanelInputBehavior
import com.slideindex.app.settings.SearchPanelListOrder
import com.slideindex.app.settings.SearchPanelSectionAliasSettings
import com.slideindex.app.ui.link.LinkDataManagementSheet
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.searchengine.defaultSearchEngineCandidates
import com.slideindex.app.ui.searchengine.defaultSearchEngineItemLabel
import com.slideindex.app.ui.settings.components.SectionAliasCodeDisplay
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsHintText
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.viewmodel.SearchEngineImportPreviewState
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SearchPanelSettingsScreen(
    settings: AppSettings,
    searchHistoryEntryCount: Int,
    onBack: () -> Unit,
    onSetSearchPanelContactSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelFileSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelAppSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelSettingsSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelShortcutSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelLibrarySearchEnabled: (Boolean) -> Unit,
    onOpenLibrarySettings: () -> Unit = {},
    onSetSearchPanelClipboardSearchEnabled: (Boolean) -> Unit,
    onSetSearchPanelSectionAliases: (SearchPanelSectionAliasSettings) -> Unit,
    onOpenAppSearchSettings: () -> Unit,
    onOpenShortcutSearchSettings: () -> Unit,
    onOpenClipboardSearchSettings: () -> Unit,
    onOpenContactSearchSettings: () -> Unit,
    onOpenFileSearchSettings: () -> Unit,
    onOpenSystemSettingsSearchSettings: () -> Unit,
    onSetSearchPanelCalculatorEnabled: (Boolean) -> Unit,
    onSetSearchPanelWebSuggestionsEnabled: (Boolean) -> Unit,
    onSetSearchPanelWebSuggestionsCount: (Int) -> Unit,
    onSetSearchPanelHistoryMaxEntries: (Int) -> Unit,
    onSetSearchMatchFeature: (SearchMatchFeature) -> Unit,
    onClearSearchHistory: () -> Unit,
    onOpenPresentationLayoutSettings: () -> Unit,
    onOpenTextSearchEngines: () -> Unit,
    onOpenImageSearchEngines: () -> Unit,
    importPreviewState: SearchEngineImportPreviewState? = null,
    onImportBackup: (android.net.Uri) -> Unit = {},
    onDismissImportPreview: () -> Unit = {},
    onConfirmImport: (Boolean) -> Unit = {},
    onImportParsed: (List<SearchEngineConfig>) -> Unit = {},
    onSetDefaultEngineId: (String?) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showDataManagementSheet by remember { mutableStateOf(false) }
    var pendingSearchRaw by remember { mutableStateOf<String?>(null) }
    var showJsonImport by remember { mutableStateOf(false) }

    val openDataDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingSearchRaw = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }.getOrNull()
            if (pendingSearchRaw.isNullOrBlank()) {
                Toast.makeText(context, resources.getString(R.string.search_panel_settings_read_file_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val createDataDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            val json = SearchEngineShareCodec.encode(settings.searchEngines)
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } != null
            }.getOrDefault(false)
            Toast.makeText(context, if (ok) resources.getString(R.string.search_panel_settings_backup_saved) else resources.getString(R.string.search_panel_settings_save_failed), Toast.LENGTH_SHORT).show()
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    val engines = remember(settings.searchEngines) {
        SearchEngineStore.textSettingsEngines(settings.searchEngines)
    }
    val sectionAliases = settings.searchPanelSectionAliases.normalized()
    val historyCapacityPresets = SearchPanelHistoryCapacity.presets
    val historyCapacityIndex = historyCapacityPresets
        .indexOf(settings.searchPanelHistoryMaxEntries)
        .let { if (it >= 0) it else historyCapacityPresets.indexOf(SearchPanelHistoryCapacity.DEFAULT).coerceAtLeast(0) }
    val matchFeatureEntries = SearchMatchFeature.entries
    val matchFeatureLabels = listOf(
        stringResource(R.string.search_panel_match_feature_follow_app),
        stringResource(R.string.settings_app_language_label_zh),
    )

    val contactPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (isGranted) {
            ContactSearchIndex.invalidateCache()
        }
    }
    val requestFilePermission: () -> Unit = {
        if (!FileSearchIndex.hasPermission(context)) {
            FilePermissionTrampolineActivity.launch(context) { /* result handled on next search */ }
        }
    }

    val presentationLayoutTitle = stringResource(R.string.search_panel_settings_section_layout)
    val presentationLayoutSubtitle = stringResource(R.string.search_panel_presentation_layout_entry_desc)
    val enginesSectionTitle = stringResource(R.string.search_panel_settings_section_engines)
    val defaultEngineCandidates = remember(settings.searchEngines) {
        defaultSearchEngineCandidates(settings.searchEngines)
    }
    val noneEngineLabel = stringResource(R.string.search_panel_default_engine_none)
    val defaultEngineItems = listOf(noneEngineLabel) +
        defaultEngineCandidates.map { defaultSearchEngineItemLabel(it) }
    val defaultEngineIndex = if (settings.searchPanelDefaultEngineId == null) {
        0
    } else {
        defaultEngineCandidates.indexOfFirst { it.id == settings.searchPanelDefaultEngineId }
            .let { idx -> if (idx >= 0) idx + 1 else 0 }
    }
    val localCandidatesSectionTitle = stringResource(R.string.search_panel_settings_section_local_search)
    val smartCandidatesSectionTitle = stringResource(R.string.search_panel_settings_section_smart_candidates)
    val appsTitle = stringResource(R.string.search_panel_section_apps)
    val shortcutsTitle = stringResource(R.string.search_panel_section_shortcuts)
    val contactsTitle = stringResource(R.string.search_panel_section_contacts)
    val filesTitle = stringResource(R.string.search_panel_section_files)
    val settingsSearchTitle = stringResource(R.string.search_panel_settings_search_title)
    val clipboardTitle = stringResource(R.string.search_panel_section_clipboard)
    val historyHint = stringResource(R.string.search_panel_history_hint)

    SettingsScreenScaffold(
        title = stringResource(R.string.search_panel_settings_title),
        subtitle = stringResource(R.string.search_panel_settings_subtitle),
        onBack = onBack,
        actions = {
            GlassIconButton(onClick = { showDataManagementSheet = true }) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Backup.at(330f),
                    contentDescription = stringResource(R.string.search_panel_settings_data_management),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        },
    ) {
        groupedCardItems(
            keyPrefix = "search_panel_presentation_layout",
            items = buildList {
                add(
                    settingsCardScopeItem("presentation-layout") {
                        SettingNavigationRow(
                            icon = { label -> MiuixSymbolIcon(MiuixIcons.Symbol.Settings.at(330f), contentDescription = label) },
                            title = presentationLayoutTitle,
                            subtitle = presentationLayoutSubtitle,
                            onClick = onOpenPresentationLayoutSettings,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "engines_section", title = enginesSectionTitle)
        groupedCardItems(
            keyPrefix = "search_panel_engines",
            items = buildList {
                add(
                    settingsCardScopeItem("text-engines") {
                        SettingNavigationRow(
                            icon = { label -> MiuixSymbolIcon(MiuixIcons.Symbol.Search.at(330f), contentDescription = label) },
                            title = stringResource(R.string.search_engine_settings_title),
                            subtitle = stringResource(R.string.search_panel_text_engines_entry_desc),
                            onClick = onOpenTextSearchEngines,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("default-engine") {
                        SettingDropdownRow(
                            icon = { label -> SymbolsIcon("StarBorder", contentDescription = label) },
                            title = stringResource(R.string.search_panel_default_engine_title),
                            subtitle = stringResource(R.string.search_panel_default_engine_desc),
                            items = defaultEngineItems,
                            selectedIndex = defaultEngineIndex,
                            enabled = defaultEngineCandidates.isNotEmpty(),
                            onSelectedIndexChange = { index ->
                                onSetDefaultEngineId(
                                    if (index == 0) null else defaultEngineCandidates[index - 1].id,
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("image-engines") {
                        SettingNavigationRow(
                            icon = { label -> MiuixSymbolIcon(MiuixIcons.Symbol.Image.at(330f), contentDescription = label) },
                            title = stringResource(R.string.image_search_engine_settings_title),
                            subtitle = stringResource(R.string.search_panel_image_engines_entry_desc),
                            onClick = onOpenImageSearchEngines,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "local_candidates_section", title = localCandidatesSectionTitle)
        groupedCardItems(
            keyPrefix = "search_panel_candidates",
            items = buildList {
                add(
                    settingsCardScopeItem("apps-search") {
                        SettingSwitchNavigationRow(
                            title = appsTitle,
                            subtitle = stringResource(R.string.search_panel_app_search_desc),
                            icon = { label -> SymbolsIcon("Apps", contentDescription = label) },
                            checked = settings.searchPanelAppSearchEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelAppSearchEnabled,
                            onNavigate = onOpenAppSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.apps,
                                    sectionTitle = appsTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_APPS,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_APPS,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(apps = it))
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-search") {
                        SettingSwitchNavigationRow(
                            title = stringResource(R.string.search_panel_library_search_title),
                            subtitle = stringResource(R.string.search_panel_library_search_desc),
                            icon = { label -> Icon(LibraryHubIcons.BuiltinActions, contentDescription = label) },
                            checked = settings.searchPanelLibrarySearchEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelLibrarySearchEnabled,
                            onNavigate = onOpenLibrarySettings,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("shortcuts-search") {
                        SettingSwitchNavigationRow(
                            title = shortcutsTitle,
                            subtitle = stringResource(R.string.search_panel_shortcut_search_desc),
                            icon = { label -> SymbolsIcon("Bolt", contentDescription = label) },
                            checked = settings.searchPanelShortcutSearchEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelShortcutSearchEnabled,
                            onNavigate = onOpenShortcutSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.shortcuts,
                                    sectionTitle = shortcutsTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_SHORTCUTS,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_SHORTCUTS,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(shortcuts = it))
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("contacts-search") {
                        SettingSwitchNavigationRow(
                            title = contactsTitle,
                            subtitle = stringResource(R.string.search_panel_contact_search_desc),
                            icon = { label -> MiuixSymbolIcon(MiuixIcons.Symbol.Contacts.at(330f), contentDescription = label) },
                            checked = settings.searchPanelContactSearchEnabled,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                if (enabled && !ContactSearchIndex.hasPermission(context)) {
                                    contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                }
                                onSetSearchPanelContactSearchEnabled(enabled)
                            },
                            onNavigate = onOpenContactSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.contacts,
                                    sectionTitle = contactsTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_CONTACTS,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_CONTACTS,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(contacts = it))
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("files-search") {
                        SettingSwitchNavigationRow(
                            title = filesTitle,
                            subtitle = stringResource(R.string.search_panel_file_search_desc),
                            icon = { label ->
                                MiuixSymbolIcon(MiuixIcons.Symbol.File.at(330f), contentDescription = label)
                            },
                            checked = settings.searchPanelFileSearchEnabled,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    requestFilePermission()
                                }
                                onSetSearchPanelFileSearchEnabled(enabled)
                            },
                            onNavigate = onOpenFileSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.files,
                                    sectionTitle = filesTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_FILES,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_FILES,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(files = it))
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("settings-search") {
                        SettingSwitchNavigationRow(
                            title = settingsSearchTitle,
                            subtitle = stringResource(R.string.search_panel_settings_search_desc),
                            icon = { label -> MiuixSymbolIcon(MiuixIcons.Symbol.Settings.at(330f), contentDescription = label) },
                            checked = settings.searchPanelSettingsSearchEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelSettingsSearchEnabled,
                            onNavigate = onOpenSystemSettingsSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.settings,
                                    sectionTitle = settingsSearchTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_SETTINGS,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_SETTINGS,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(settings = it))
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("clipboard-search") {
                        SettingSwitchNavigationRow(
                            title = clipboardTitle,
                            subtitle = stringResource(R.string.search_panel_clipboard_search_desc),
                            icon = { label -> SymbolsIcon("ContentPaste", contentDescription = label) },
                            checked = settings.searchPanelClipboardSearchEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelClipboardSearchEnabled,
                            onNavigate = onOpenClipboardSearchSettings,
                            subtitleContent = {
                                SectionAliasCodeDisplay(
                                    aliasCode = sectionAliases.clipboard,
                                    sectionTitle = clipboardTitle,
                                    defaultAlias = SearchPanelSectionAliasSettings.DEFAULT_CLIPBOARD,
                                    sectionAliases = sectionAliases,
                                    engines = engines,
                                    excludeSectionKey = SearchPanelSectionAliasSettings.SECTION_CLIPBOARD,
                                    onAliasChange = {
                                        onSetSearchPanelSectionAliases(sectionAliases.copy(clipboard = it))
                                    },
                                )
                            },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "smart_candidates_section", title = smartCandidatesSectionTitle)
        groupedCardItems(
            keyPrefix = "search_panel_smart_candidates",
            items = buildList {
                add(
                    settingsCardScopeItem("calculator") {
                        SettingSwitchRow(
                            title = stringResource(R.string.search_panel_calculator_title),
                            subtitle = stringResource(R.string.search_panel_calculator_desc),
                            checked = settings.searchPanelCalculatorEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelCalculatorEnabled,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("web-suggestions") {
                        SettingSwitchRow(
                            title = stringResource(R.string.search_panel_web_suggestions_title),
                            subtitle = stringResource(R.string.search_panel_web_suggestions_desc),
                            checked = settings.searchPanelWebSuggestionsEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelWebSuggestionsEnabled,
                        )
                    },
                )
                if (settings.searchPanelWebSuggestionsEnabled) {
                    add(
                        settingsCardScopeItem("web-suggestions-count") {
                            SettingsSliderRow(
                                title = stringResource(R.string.search_panel_web_suggestions_count_title),
                                value = settings.searchPanelWebSuggestionsCount.toFloat(),
                                valueRange = AppSettings.SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MIN.toFloat()..
                                    AppSettings.SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MAX.toFloat(),
                                steps = 3,
                                enabled = true,
                                label = settings.searchPanelWebSuggestionsCount.toString(),
                                onValueChange = { onSetSearchPanelWebSuggestionsCount(it.roundToInt()) },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("history-hint") {
                        SettingsHintText(historyHint)
                    },
                )
                add(
                    settingsCardScopeItem("history-capacity") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_history_capacity_title),
                            items = historyCapacityPresets.map {
                                stringResource(R.string.search_panel_history_capacity_value, it)
                            },
                            selectedIndex = historyCapacityIndex,
                            onSelectedIndexChange = { onSetSearchPanelHistoryMaxEntries(historyCapacityPresets[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("history-clear") {
                        SettingLinkRow(
                            title = stringResource(R.string.search_panel_history_clear),
                            subtitle = pluralStringResource(
                                R.plurals.search_panel_history_count,
                                searchHistoryEntryCount,
                                searchHistoryEntryCount,
                            ),
                            enabled = searchHistoryEntryCount > 0,
                            onClick = { showClearHistoryDialog = true },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("match-feature") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_match_feature_title),
                            items = matchFeatureLabels,
                            selectedIndex = matchFeatureEntries.indexOf(settings.searchMatchFeature)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchMatchFeature(matchFeatureEntries[it]) },
                        )
                    },
                )
            },
        )
    }

    LinkDataManagementSheet(
        show = showDataManagementSheet,
        onDismiss = { showDataManagementSheet = false },
        onImportClipboard = {
            showDataManagementSheet = false
            val text = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            if (text.isBlank()) {
                Toast.makeText(context, resources.getString(R.string.search_panel_settings_clipboard_empty), Toast.LENGTH_SHORT).show()
            } else {
                pendingSearchRaw = text
            }
        },
        onImportFile = {
            showDataManagementSheet = false
            openDataDocumentLauncher.launch(arrayOf("application/json", "text/plain"))
        },
        onManualImport = {
            showDataManagementSheet = false
            pendingSearchRaw = null
            showJsonImport = true
        },
        onExportClipboard = {
            showDataManagementSheet = false
            val json = SearchEngineShareCodec.encode(settings.searchEngines)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("SearchEngines", json))
            Toast.makeText(
                context,
                if (cm != null) resources.getString(R.string.search_panel_settings_exported) else resources.getString(R.string.search_panel_settings_export_failed),
                Toast.LENGTH_SHORT,
            ).show()
        },
        onExportFile = {
            showDataManagementSheet = false
            createDataDocumentLauncher.launch("search_engines_backup.json")
        },
    )

    SearchEngineJsonImportHost(
        show = pendingSearchRaw != null || showJsonImport,
        existingEngines = settings.searchEngines,
        initialRaw = pendingSearchRaw,
        onDismissRequest = {
            pendingSearchRaw = null
            showJsonImport = false
        },
        onImport = { imported ->
            onImportParsed(imported)
            pendingSearchRaw = null
            showJsonImport = false
        },
    )

    if (importPreviewState != null) {
        SearchEngineImportPreviewDialog(
            preview = importPreviewState,
            onDismiss = onDismissImportPreview,
            onConfirmMerge = { onConfirmImport(false) },
            onConfirmReplace = { onConfirmImport(true) },
        )
    }

    MiuixConfirmDialog(
        show = showClearHistoryDialog,
        onDismissRequest = { showClearHistoryDialog = false },
        title = stringResource(R.string.search_panel_history_clear_confirm_title),
        message = stringResource(R.string.search_panel_history_clear_confirm_message),
        onConfirm = onClearSearchHistory,
    )
}

@Composable
fun SettingsCardScope.SearchPanelEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit,
) {
    SettingNavigationRow(
        icon = { label ->
            Icon(HubLeadingIcons.searchPanel(outlinedLeadingIcons), contentDescription = label)
        },
        title = stringResource(R.string.search_panel_entry_title),
        subtitle = stringResource(R.string.search_panel_entry_desc),
        onClick = onClick,
    )
}

@Composable
internal fun searchPanelInputBehaviorLabel(behavior: SearchPanelInputBehavior): String = when (behavior) {
    SearchPanelInputBehavior.SELECT_ALL -> stringResource(R.string.search_panel_input_behavior_select_all)
    SearchPanelInputBehavior.CLEAR -> stringResource(R.string.search_panel_input_behavior_clear)
    SearchPanelInputBehavior.KEEP -> stringResource(R.string.search_panel_input_behavior_keep)
}

@Composable
internal fun searchPanelEnterActionLabel(action: SearchPanelEnterAction): String = when (action) {
    SearchPanelEnterAction.SEARCH_ENGINE ->
        stringResource(R.string.search_panel_enter_action_search_engine)
    SearchPanelEnterAction.FIRST_CANDIDATE ->
        stringResource(R.string.search_panel_enter_action_first_candidate)
}

@Composable
internal fun searchPanelListOrderLabel(order: SearchPanelListOrder): String = when (order) {
    SearchPanelListOrder.TOP_DOWN -> stringResource(R.string.search_panel_list_order_top_down)
    SearchPanelListOrder.BOTTOM_UP -> stringResource(R.string.search_panel_list_order_bottom_up)
}

@Composable
internal fun searchPanelBarPositionLabel(position: SearchPanelBarPosition): String = when (position) {
    SearchPanelBarPosition.TOP -> stringResource(R.string.search_panel_bar_position_top)
    SearchPanelBarPosition.BOTTOM -> stringResource(R.string.search_panel_bar_position_bottom)
}

@Composable
internal fun searchPanelAppDisplayStyleLabel(style: SearchPanelAppDisplayStyle): String = when (style) {
    SearchPanelAppDisplayStyle.ICONS -> stringResource(R.string.search_panel_app_display_style_icons)
    SearchPanelAppDisplayStyle.LIST -> stringResource(R.string.search_panel_app_display_style_list)
}
