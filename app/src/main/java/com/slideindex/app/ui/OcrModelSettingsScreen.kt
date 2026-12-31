package com.slideindex.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import com.slideindex.app.R
import com.slideindex.app.nativeengine.NativeEnginePackVersionState
import com.slideindex.app.ocr.OcrModelDownloadPhase
import com.slideindex.app.ocr.OcrModelDownloadState
import com.slideindex.app.ocr.OcrModelDownloadStep
import com.slideindex.app.ocr.OcrModelEntry
import com.slideindex.app.ocr.vlm.VlmFormulaOcrEngine
import com.slideindex.app.ocr.vlm.VlmOcrConfigManager
import com.slideindex.app.ocr.vlm.VlmProvider
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixListSettingsCard
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.miuix.miuixGroupedRowInsets
import com.slideindex.app.ui.miuix.MiuixGlassSegmentedTabRow
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

private data class PendingOcrModelDelete(
    val modelId: String,
    val title: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OcrModelSettingsScreen(
    settings: AppSettings,
    catalogModels: List<OcrModelEntry>,
    installedModelIds: Set<String>,
    downloadState: OcrModelDownloadState?,
    ocrEngineInstalled: Boolean,
    ocrEngineSizeBytes: Long,
    ocrEngineVersionState: NativeEnginePackVersionState? = null,
    onBack: () -> Unit,
    onSelectModel: (String) -> Unit,
    onClearSelectedModel: () -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onDeleteOcrEngine: () -> Unit,
    onOpenEngineManagement: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    vlmConfigManager: VlmOcrConfigManager? = null,
    onNavigateToVlmSettings: (providerId: String?) -> Unit = {},
    onSelectProviderAndModel: (provider: VlmProvider) -> Unit = {},
) {
    val context = LocalContext.current
    val defaultSystemPrompt = remember(context) {
        VlmFormulaOcrEngine.defaultSystemPrompt(context)
    }
    val clearSelectionText = stringResource(R.string.ocr_models_clear_selection)
    val localSectionTitle = stringResource(R.string.ocr_models_section_available)
    val localHint = stringResource(R.string.ocr_models_hint)
    val cloudHint = stringResource(R.string.ocr_models_cloud_hint)
    // VlmOcrConfigManager 直接读写 SharedPreferences，不参与 Compose 的观察体系：
    // 改 prefs 不会让界面重组。订阅 configVersion 并在其变化时重新读取，勾号 /
    // 「已就绪」/「当前模型」才能即时刷新。
    //
    // 不订阅的话，界面只在"别的写操作恰好触发了重组"时才更新——在云端各家之间切换时，
    // selectProviderAndModel 里 selectModel 写入的是同一个常量 "vlm-formula-qwen"，
    // DataStore 去重后不发射，于是勾号会滞后到重进页面才更新。
    val configVersion = if (vlmConfigManager == null) {
        0L
    } else {
        vlmConfigManager.configVersion.collectAsState().value
    }
    val activeProviderId = remember(vlmConfigManager, configVersion) {
        vlmConfigManager?.activeProviderId
    }
    val isVlmSelected = settings.floatBallOcrModelId == "vlm-formula-qwen"

    var selectedTabIndex by rememberSaveable {
        mutableIntStateOf(if (isVlmSelected) 1 else 0)
    }

    var showPromptDialog by remember { mutableStateOf(false) }
    var editingPrompt by remember(showPromptDialog) {
        mutableStateOf(vlmConfigManager?.commonPrompt ?: defaultSystemPrompt)
    }
    var pendingDelete by remember { mutableStateOf<PendingOcrModelDelete?>(null) }
    var lastPendingDelete by remember { mutableStateOf<PendingOcrModelDelete?>(null) }

    val tabs = listOf(
        stringResource(R.string.ocr_tab_local),
        stringResource(R.string.ocr_tab_cloud),
    )

    val localModels = remember(catalogModels) {
        catalogModels.filter { it.engine != "vlm_formula" && it.id != "vlm-formula-qwen" }
    }

    val cloudCommonConfigTitle = stringResource(R.string.ocr_common_config_title)
    val wifiOnlyTitle = stringResource(R.string.ocr_download_wifi_only)
    val wifiOnlyDesc = stringResource(R.string.ocr_download_wifi_only_desc)
    val commonPromptCustomized = stringResource(R.string.ocr_common_prompt_customized)
    val commonPromptDefault = stringResource(R.string.ocr_common_prompt_default)
    val pagerState = rememberPagerState(
        initialPage = selectedTabIndex,
        pageCount = { tabs.size },
    )
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(pagerState.settledPage) {
        selectedTabIndex = pagerState.settledPage
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.ocr_models_title),
        subtitle = stringResource(R.string.ocr_models_subtitle),
        onBack = onBack,

        bottomContent = {
            MiuixGlassSegmentedTabRow(
                tabs = tabs,
                selectedTabIndex = pagerState.targetPage,
                onTabSelected = { index ->
                    pagerScope.launch {
                        pagerState.springAnimateToPage(index)
                    }
                },
                contentHorizontalPadding = 12.dp,
                verticalPadding = 6.dp,
            )
        },
    ) {
        item(key = "ocr-models-pager") {
            val flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                userScrollEnabled = true,
                verticalAlignment = Alignment.Top,
                pageSpacing = 12.dp,
                flingBehavior = flingBehavior,
                key = { it },
            ) { page ->
                if (page == 0) {
                    // ==================== 本地 (离线) TAB ====================
                    val anyDownloading = downloadState != null &&
                        downloadState.modelId != "vlm-formula-qwen" &&
                        downloadState.phase != OcrModelDownloadPhase.READY &&
                        downloadState.phase != OcrModelDownloadPhase.FAILED &&
                        downloadState.phase != OcrModelDownloadPhase.CANCELLED
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CardSegment(isFirst = true, isLast = false) {
                            OcrEngineStatusRow(
                                ocrEngineInstalled = ocrEngineInstalled,
                                ocrEngineSizeBytes = ocrEngineSizeBytes,
                                ocrEngineVersionState = ocrEngineVersionState,
                                onOpenEngineManagement = onOpenEngineManagement,
                            )
                        }
                        CardSegment(isFirst = false, isLast = true, outerBottomPadding = 12.dp) {
                            SwitchPreference(
                                title = wifiOnlyTitle,
                                summary = wifiOnlyDesc,
                                checked = settings.ocrDownloadWifiOnly,
                                enabled = true,
                                onCheckedChange = onWifiOnlyChange,
                            )
                        }
                        top.yukonga.miuix.kmp.basic.SmallTitle(text = localSectionTitle)
                        localModels.forEachIndexed { index, model ->
                            val modelTitle = ocrModelDisplayName(model.id)
                            CardSegment(
                                isFirst = index == 0,
                                isLast = index == localModels.lastIndex,
                                outerBottomPadding = if (index == localModels.lastIndex) 12.dp else 0.dp,
                            ) {
                                OcrModelRow(
                                    model = model,
                                    title = modelTitle,
                                    index = index,
                                    count = localModels.size,
                                    installed = model.id in installedModelIds,
                                    selected = settings.floatBallOcrModelId == model.id,
                                    downloadState = downloadState?.takeIf { it.modelId == model.id },
                                    anyDownloading = anyDownloading,
                                    onSelect = { onSelectModel(model.id) },
                                    onDownload = { onDownloadModel(model.id) },
                                    onRequestDelete = {
                                        val target = PendingOcrModelDelete(modelId = model.id, title = modelTitle)
                                        pendingDelete = target
                                        lastPendingDelete = target
                                    },
                                )
                            }
                        }
                        if (settings.floatBallOcrModelId.isNotBlank() && !isVlmSelected) {
                            TextButton(
                                text = clearSelectionText,
                                onClick = onClearSelectedModel,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        Text(
                            text = localHint,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    // ==================== 云端 (多厂商大模型) TAB ====================
                    val providers = VlmProvider.entries.sortedWith(
                        compareByDescending<VlmProvider> { it.id == activeProviderId }
                            .thenByDescending { vlmConfigManager?.isProviderConfigured(it) == true },
                    )
                    val commonPromptSummary = if (vlmConfigManager?.isCommonPromptCustomized() == true) {
                        vlmConfigManager.commonPrompt.trim()
                            .lineSequence()
                            .firstOrNull()
                            .orEmpty()
                            .take(64)
                            .ifBlank { commonPromptCustomized }
                    } else {
                        commonPromptDefault
                    }
                    val activeVlmProvider = VlmProvider.entries.firstOrNull { it.id == activeProviderId }
                    val activeVlmModel = activeVlmProvider?.let {
                        vlmConfigManager?.getModel(it) ?: it.defaultModel
                    }.orEmpty()
                    val localModelId = settings.floatBallOcrModelId.takeIf {
                        it.isNotBlank() && it != "vlm-formula-qwen"
                    }
                    val localModelName = if (localModelId != null) {
                        ocrModelDisplayName(localModelId)
                    } else {
                        null
                    }
                    val inactiveSubtitle = if (localModelName != null) {
                        stringResource(R.string.ocr_cloud_inactive_sub_local, localModelName)
                    } else {
                        stringResource(R.string.ocr_cloud_inactive_sub_none)
                    }
                    val providersTitle = stringResource(R.string.ocr_providers_title)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CardSegment(isFirst = true, isLast = true, outerBottomPadding = 12.dp) {
                            OcrCloudActiveSummary(
                                active = isVlmSelected,
                                providerName = activeVlmProvider?.displayName(context).orEmpty(),
                                modelName = activeVlmModel,
                                inactiveSubtitle = inactiveSubtitle,
                            )
                        }
                        top.yukonga.miuix.kmp.basic.SmallTitle(text = providersTitle)
                        providers.forEachIndexed { index, provider ->
                            val isProviderConfigured = vlmConfigManager?.isProviderConfigured(provider) == true
                            val isProviderActive = isVlmSelected && activeProviderId == provider.id
                            val currentProviderModel = vlmConfigManager?.getModel(provider) ?: provider.defaultModel
                            val isCustomPromptEnabled = vlmConfigManager?.isProviderPromptEnabled(provider) == true
                            CardSegment(
                                isFirst = index == 0,
                                isLast = index == providers.lastIndex,
                                outerBottomPadding = if (index == providers.lastIndex) 12.dp else 0.dp,
                            ) {
                                OcrCloudProviderRow(
                                    provider = provider,
                                    isConfigured = isProviderConfigured,
                                    isActive = isProviderActive,
                                    currentModel = currentProviderModel,
                                    isCustomPromptEnabled = isCustomPromptEnabled,
                                    onSelect = { onSelectProviderAndModel(provider) },
                                    onOpenSettings = { onNavigateToVlmSettings(provider.id) },
                                )
                            }
                        }
                        if (isVlmSelected) {
                            TextButton(
                                text = clearSelectionText,
                                onClick = onClearSelectedModel,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        top.yukonga.miuix.kmp.basic.SmallTitle(text = cloudCommonConfigTitle)
                        CardSegment(isFirst = true, isLast = true, outerBottomPadding = 12.dp) {
                            OcrCommonPromptRow(
                                summary = commonPromptSummary,
                                onEdit = {
                                    editingPrompt = vlmConfigManager?.commonPrompt ?: defaultSystemPrompt
                                    showPromptDialog = true
                                },
                            )
                        }
                        Text(
                            text = cloudHint,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }

    val isDefault = editingPrompt.trim() == defaultSystemPrompt.trim()
    MiuixFormDialog(
        show = showPromptDialog,
        onDismissRequest = { showPromptDialog = false },
        title = stringResource(R.string.ocr_global_system_prompt),
        confirmText = stringResource(R.string.gesture_angle_save),
        onConfirm = {
            vlmConfigManager?.commonPrompt = editingPrompt.trim()
        },
        dismissText = stringResource(R.string.cancel),
        secondaryConfirmText = stringResource(R.string.ocr_restore_default),
        onSecondaryConfirm = {
            editingPrompt = defaultSystemPrompt
        },
        secondaryConfirmEnabled = !isDefault,
        secondaryDismissOnConfirm = false,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MiuixLabeledTextField(
                value = editingPrompt,
                onValueChange = { editingPrompt = it },
                label = stringResource(R.string.ocr_global_system_prompt_field),
                singleLine = false,
                minLines = 6,
                maxLines = 14,
            )
        }
    }

    val deleteTarget = pendingDelete ?: lastPendingDelete
    if (deleteTarget != null) {
        MiuixAdaptiveDialog(
            show = pendingDelete != null,
            title = stringResource(R.string.native_engine_delete_confirm_title, deleteTarget.title),
            summary = stringResource(R.string.native_engine_delete_confirm_message),
            onDismissRequest = { pendingDelete = null },
            onDismissFinished = { lastPendingDelete = null },
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.cancel),
                    onClick = { pendingDelete = null },
                ),
                MiuixDialogAction(
                    text = stringResource(R.string.ocr_model_delete),
                    destructive = true,
                    onClick = {
                        onDeleteModel(deleteTarget.modelId)
                        pendingDelete = null
                    },
                ),
            ),
            content = {},
        )
    }
}

@Composable
private fun OcrEngineStatusRow(
    ocrEngineInstalled: Boolean,
    ocrEngineSizeBytes: Long,
    ocrEngineVersionState: NativeEnginePackVersionState?,
    onOpenEngineManagement: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenEngineManagement)
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.native_engine_pack_ocr),
                    style = MiuixTheme.textStyles.title4,
                )
                val statusText = if (ocrEngineInstalled) {
                    stringResource(R.string.ocr_engine_status_ready)
                } else {
                    stringResource(R.string.ocr_engine_status_not_installed)
                }
                val statusColor = if (ocrEngineInstalled) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.error
                }
                Text(
                    text = statusText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = statusColor,
                    modifier = Modifier
                        .background(
                            color = statusColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            val revisionStr = ocrEngineVersionState?.installedRevision?.let { " (v$it)" } ?: ""
            Text(
                text = if (ocrEngineInstalled) {
                    stringResource(
                        R.string.ocr_engine_installed_summary,
                        formatMegabytes(ocrEngineSizeBytes),
                        revisionStr,
                    )
                } else {
                    stringResource(
                        R.string.ocr_engine_not_installed_summary,
                        formatMegabytes(ocrEngineSizeBytes),
                    )
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
        }
        EngineActionPillButton(
            label = if (ocrEngineInstalled) {
                stringResource(R.string.ocr_engine_manage)
            } else {
                stringResource(R.string.ocr_engine_install)
            },
            primary = !ocrEngineInstalled,
            onClick = onOpenEngineManagement,
        )
    }
}

@Composable
private fun OcrCommonPromptRow(
    summary: String,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ocr_global_system_prompt),
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = summary,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        EngineActionPillButton(
            label = stringResource(R.string.ocr_edit),
            primary = false,
            onClick = onEdit,
        )
    }
}

@Composable
private fun OcrModelRow(
    model: OcrModelEntry,
    title: String,
    index: Int,
    count: Int,
    installed: Boolean,
    selected: Boolean,
    downloadState: OcrModelDownloadState?,
    anyDownloading: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val rowDownloading = downloadState != null &&
        downloadState.phase != OcrModelDownloadPhase.READY &&
        downloadState.phase != OcrModelDownloadPhase.FAILED &&
        downloadState.phase != OcrModelDownloadPhase.CANCELLED
    val rowError = downloadState?.takeIf { it.phase == OcrModelDownloadPhase.FAILED }
    val desc = ocrModelDisplayDescription(model.id)
    val summary = when {
        rowError != null -> ocrDownloadProgressLabel(rowError)
        rowDownloading -> ocrDownloadProgressLabel(downloadState)
        selected -> "✓ ${stringResource(R.string.ocr_model_status_selected)} · $desc"
        installed -> "${stringResource(R.string.native_engine_pack_stt_inactive)} · $desc"
        else -> desc
    }
    val summaryColor = when {
        rowError != null -> BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.error)
        selected && !rowDownloading -> BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.primary)
        else -> BasicComponentDefaults.summaryColor()
    }
    val rowOnClick: (() -> Unit)? = when {
        rowDownloading -> null
        installed && !selected -> onSelect
        !installed && !anyDownloading -> onDownload
        else -> null
    }

    BasicComponent(
        modifier = Modifier.miuixGroupedCardItem(index, count, outerHorizontalPadding = 0.dp),
        insideMargin = BasicComponentDefaults.InsideMargin,
        title = title,
        summary = summary,
        summaryColor = summaryColor,
        onClick = rowOnClick,
        endActions = {
            when {
                rowDownloading -> {
                    val pctText = downloadState.progress?.let { "${(it.coerceIn(0f, 1f) * 100f).roundToInt()}%" } ?: "…"
                    EngineStatusPill(text = pctText, active = true)
                }
                installed -> {
                    EngineDeleteIconButton(
                        onClick = onRequestDelete,
                        enabled = !anyDownloading,
                    )
                }
                else -> {
                    EngineDownloadPillButton(
                        label = formatCompactMegabytes(model.totalDownloadBytes),
                        enabled = !anyDownloading,
                        onClick = onDownload,
                    )
                }
            }
        },
        bottomAction = if (rowDownloading) {
            {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = downloadState.progress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = progress.coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun OcrCloudActiveSummary(
    active: Boolean,
    providerName: String,
    modelName: String,
    inactiveSubtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .miuixGroupedRowInsets(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(
                if (active) R.string.ocr_cloud_active_title else R.string.ocr_cloud_inactive_title,
            ),
            style = MiuixTheme.textStyles.title4,
        )
        Text(
            text = if (active) "$providerName · $modelName" else inactiveSubtitle,
            style = MiuixTheme.textStyles.body2,
            color = if (active) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceSecondary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OcrCloudProviderRow(
    provider: VlmProvider,
    isConfigured: Boolean,
    isActive: Boolean,
    currentModel: String,
    isCustomPromptEnabled: Boolean,
    onSelect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val configuredLabel = stringResource(R.string.ai_models_configured)
    val selectedLabel = stringResource(R.string.ocr_model_status_selected)
    val notConfiguredLabel = stringResource(R.string.ocr_model_status_not_configured)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = isActive,
            onClick = { if (!isActive) onSelect() },
            enabled = isConfigured,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = provider.displayName(context),
                    style = MiuixTheme.textStyles.title4,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val badgeText = when {
                    isActive -> selectedLabel
                    isConfigured -> configuredLabel
                    else -> notConfiguredLabel
                }
                val badgeColor = when {
                    isActive -> MiuixTheme.colorScheme.primary
                    isConfigured -> MiuixTheme.colorScheme.onSurfaceSecondary
                    else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                }
                Text(
                    text = badgeText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = badgeColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .background(
                            color = badgeColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    isConfigured && isCustomPromptEnabled -> stringResource(
                        R.string.ocr_model_summary_custom_prompt,
                        currentModel,
                    )
                    isConfigured -> stringResource(
                        R.string.ocr_model_summary_inherit_global,
                        currentModel,
                    )
                    else -> provider.description(context)
                },
                style = MiuixTheme.textStyles.body2,
                color = if (isActive) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        EngineActionPillButton(
            label = if (isConfigured) {
                stringResource(R.string.ocr_settings)
            } else {
                stringResource(R.string.ocr_configure)
            },
            primary = !isConfigured,
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun ocrModelDisplayName(modelId: String): String = when (modelId) {
    "mlkit-chinese" -> stringResource(R.string.ocr_model_mlkit_chinese)
    "tesseract-chi-sim-eng" -> stringResource(R.string.ocr_model_tesseract_chi_sim_eng)
    "ppocrv5-arabic" -> stringResource(R.string.ocr_model_ppocrv5_arabic)
    "ppocrv6-tiny" -> stringResource(R.string.ocr_model_ppocrv6_tiny)
    "ppocrv6-small" -> stringResource(R.string.ocr_model_ppocrv6_small)
    "ppocrv6-medium" -> stringResource(R.string.ocr_model_ppocrv6_medium)
    else -> modelId
}

@Composable
private fun ocrModelDisplayDescription(modelId: String): String = when (modelId) {
    "mlkit-chinese" -> stringResource(R.string.ocr_model_mlkit_chinese_desc)
    "tesseract-chi-sim-eng" -> stringResource(R.string.ocr_model_tesseract_chi_sim_eng_desc)
    "ppocrv5-arabic" -> stringResource(R.string.ocr_model_ppocrv5_arabic_desc)
    "ppocrv6-tiny" -> stringResource(R.string.ocr_model_ppocrv6_tiny_desc)
    "ppocrv6-small" -> stringResource(R.string.ocr_model_ppocrv6_small_desc)
    "ppocrv6-medium" -> stringResource(R.string.ocr_model_ppocrv6_medium_desc)
    else -> ""
}

@Composable
private fun ocrDownloadProgressLabel(state: OcrModelDownloadState): String {
    val modelName = ocrModelDisplayName(state.modelId)
    val stepPrefix = when (state.step) {
        OcrModelDownloadStep.ENGINE ->
            stringResource(R.string.ocr_download_step_engine, state.stepIndex, state.stepCount)
        OcrModelDownloadStep.MODEL ->
            stringResource(R.string.ocr_download_step_model, state.stepIndex, state.stepCount)
    }
    return when (state.phase) {
        OcrModelDownloadPhase.DOWNLOADING -> {
            val downloaded = formatMegabytes(state.bytesDownloaded)
            val total = state.totalBytes?.let(::formatMegabytes)
            val detail = if (total != null) {
                stringResource(R.string.ocr_download_progress_bytes, modelName, downloaded, total)
            } else {
                stringResource(R.string.ocr_download_progress_indeterminate, modelName, downloaded)
            }
            if (state.stepCount > 1) "$stepPrefix $detail" else detail
        }
        OcrModelDownloadPhase.VERIFYING ->
            stringResource(R.string.ocr_download_verifying, modelName)
        OcrModelDownloadPhase.FINALIZING ->
            stringResource(R.string.ocr_download_finalizing, modelName)
        OcrModelDownloadPhase.FAILED ->
            stringResource(R.string.ocr_download_failed, state.errorMessage.orEmpty())
        OcrModelDownloadPhase.CANCELLED ->
            stringResource(R.string.ocr_download_cancelled)
        OcrModelDownloadPhase.READY ->
            stringResource(R.string.ocr_download_ready, modelName)
    }
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb < 10.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${mb.roundToInt()} MB"
    }
}
