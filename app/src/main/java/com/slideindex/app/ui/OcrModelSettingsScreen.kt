package com.slideindex.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.slideindex.app.ui.ai.CloudModelTestResult
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.nativeengine.NativeEnginePackVersionState
import com.slideindex.app.ocr.OcrModelDownloadPhase
import com.slideindex.app.ocr.OcrModelDownloadState
import com.slideindex.app.ocr.OcrModelDownloadStep
import com.slideindex.app.ocr.OcrModelEntry
import com.slideindex.app.ocr.OcrEngines
import com.slideindex.app.ocr.OcrModelSelection
import com.slideindex.app.ocr.OcrRecognizeResult
import com.slideindex.app.ocr.vlm.VlmFormulaOcrEngine
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixGlassSegmentedTabRow
import com.slideindex.app.ui.miuix.miuixGroupedRowInsets
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.ai.aiModuleBindingSubtitle
import com.slideindex.app.ui.ai.rememberAiModuleBindingState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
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
    onOpenCloudModelPicker: () -> Unit = {},
    onCloudOcrChange: (Boolean) -> Unit,
    onTestCloudOcr: suspend (Bitmap) -> OcrRecognizeResult,
) {
    val context = LocalContext.current
    val defaultSystemPrompt = remember(context) {
        VlmFormulaOcrEngine.defaultSystemPrompt(context)
    }
    val clearSelectionText = stringResource(R.string.ocr_models_clear_selection)
    val localHint = stringResource(R.string.ocr_models_hint)
    val cloudHint = stringResource(R.string.ocr_models_cloud_hint)
    val cloudBinding = rememberAiModuleBindingState(AiModule.CLOUD_OCR)
    val cloudOcrSelected = OcrModelSelection.isCloud(settings.floatBallOcrModelId)
    var cloudTesting by remember { mutableStateOf(false) }
    var cloudTestResult by remember { mutableStateOf<String?>(null) }
    var cloudTestError by remember { mutableStateOf<String?>(null) }
    var testImageUri by remember { mutableStateOf<Uri?>(null) }
    var testImage by remember { mutableStateOf<Bitmap?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        testImageUri = uri
        cloudTestResult = null
        cloudTestError = null
    }
    LaunchedEffect(testImageUri) {
        val uri = testImageUri
        if (uri == null) {
            testImage = null
            return@LaunchedEffect
        }
        testImage = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeStream(input, null, options)
                }
            }.getOrNull()
        }
        if (testImage == null) {
            cloudTestError = context.getString(R.string.ai_recognition_image_read_failed)
        }
    }

    var showPromptDialog by remember { mutableStateOf(false) }
    var editingPrompt by remember(showPromptDialog) {
        mutableStateOf(
            AiServiceStore.loadCloudOcrPrompt(context).ifBlank { defaultSystemPrompt },
        )
    }
    var pendingDelete by remember { mutableStateOf<PendingOcrModelDelete?>(null) }
    var lastPendingDelete by remember { mutableStateOf<PendingOcrModelDelete?>(null) }

    val localModels = remember(catalogModels, installedModelIds) {
        catalogModels.filter {
            it.engine != OcrEngines.VLM_FORMULA && !OcrModelSelection.isCloud(it.id)
        }.sortedByDescending { it.id in installedModelIds }
    }

    val wifiOnlyTitle = stringResource(R.string.ocr_download_wifi_only)
    val wifiOnlyDesc = stringResource(R.string.ocr_download_wifi_only_desc)
    val commonPromptCustomized = stringResource(R.string.ocr_common_prompt_customized)
    val commonPromptDefault = stringResource(R.string.ocr_common_prompt_default)
    val scope = rememberCoroutineScope()
    val anyDownloading = downloadState != null &&
        downloadState.modelId != OcrModelSelection.CLOUD_MODEL_ID &&
        downloadState.phase != OcrModelDownloadPhase.READY &&
        downloadState.phase != OcrModelDownloadPhase.FAILED &&
        downloadState.phase != OcrModelDownloadPhase.CANCELLED
    val cloudPrompt = AiServiceStore.loadCloudOcrPrompt(context)
    val commonPromptSummary = if (cloudPrompt.isNotBlank()) {
        cloudPrompt.trim()
            .lineSequence()
            .firstOrNull()
            .orEmpty()
            .take(64)
            .ifBlank { commonPromptCustomized }
    } else {
        commonPromptDefault
    }
    val activeLocalModelId = settings.floatBallOcrModelId
        .takeIf { it.isNotBlank() && !OcrModelSelection.isCloud(it) }
        .orEmpty()
    val activeLocalModelName = activeLocalModelId
        .takeIf { it.isNotBlank() }
        ?.let { ocrModelDisplayName(it) }
    val cloudModelSummary = aiModuleBindingSubtitle(cloudBinding)
    val fallbackLocal = localModels.firstOrNull {
        it.id == settings.floatBallOcrLocalModelId && it.id in installedModelIds
    } ?: localModels.firstOrNull { it.id in installedModelIds }
    val enableSummary = when {
        !cloudBinding.isReady -> stringResource(R.string.ocr_cloud_enable_sub_unready)
        fallbackLocal == null -> stringResource(R.string.ocr_cloud_enable_sub_no_local)
        else -> stringResource(R.string.ocr_cloud_enable_sub_ready) + " · " + ocrModelDisplayName(fallbackLocal.id)
    }
    val testTitle = stringResource(R.string.ai_cloud_model_test_title)
    val activePage = if (cloudOcrSelected) 1 else 0
    val pagerState = rememberPagerState(initialPage = activePage, pageCount = { 2 })
    val localListState = rememberLazyListState()
    val cloudListState = rememberLazyListState()
    // 只在实际引擎变化时定位，浏览分页不写入模型设置。
    LaunchedEffect(activePage) {
        pagerState.scrollToPage(activePage)
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.ocr_models_title),
        onBack = onBack,
        listState = if (pagerState.currentPage == 0) localListState else cloudListState,
        bottomContent = {
            MiuixTabRowBottomContent {
                MiuixGlassSegmentedTabRow(
                    tabs = listOf(
                        stringResource(R.string.ocr_tab_local),
                        stringResource(R.string.ocr_tab_cloud),
                    ),
                    selectedTabIndex = pagerState.targetPage,
                    onTabSelected = { index ->
                        scope.launch { pagerState.springAnimateToPage(index) }
                    },
                    verticalPadding = 0.dp,
                )
            }
        },
        body = { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    outerBottomPadding = 12.dp,
                ) {
                    OcrCurrentModelStatus(
                        cloudSelected = cloudOcrSelected,
                        modelName = if (cloudOcrSelected) cloudModelSummary else activeLocalModelName,
                    )
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    pageSpacing = 12.dp,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapAnimationSpec = PagerNavigationSpringSpec,
                    ),
                ) { page ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = if (page == 0) localListState else cloudListState,
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        if (page == 0) {
                            groupedCardItems(
                                keyPrefix = "ocr-local",
                                items = localModels.map { model ->
                                    settingsCardScopeItem(model.id) {
                                        val modelTitle = ocrModelDisplayName(model.id)
                                        OcrModelRow(
                                            model = model,
                                            title = modelTitle,
                                            installed = model.id in installedModelIds,
                                            selected = activeLocalModelId == model.id,
                                            downloadState = downloadState?.takeIf { it.modelId == model.id },
                                            anyDownloading = anyDownloading,
                                            onSelect = { onSelectModel(model.id) },
                                            onDownload = { onDownloadModel(model.id) },
                                            onRequestDelete = {
                                                val target = PendingOcrModelDelete(model.id, modelTitle)
                                                pendingDelete = target
                                                lastPendingDelete = target
                                            },
                                        )
                                    }
                                },
                            )
                            if (activeLocalModelId.isNotBlank()) {
                                item(key = "ocr-clear") {
                                    TextButton(
                                        text = clearSelectionText,
                                        onClick = onClearSelectedModel,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                }
                            }
                            groupedCardItems(
                                keyPrefix = "ocr-download",
                                items = listOf(
                                    settingsCardScopeItem("wifi") {
                                        SwitchPreference(
                                            title = wifiOnlyTitle,
                                            summary = wifiOnlyDesc,
                                            checked = settings.ocrDownloadWifiOnly,
                                            onCheckedChange = onWifiOnlyChange,
                                        )
                                    },
                                    settingsCardScopeItem("engine") {
                                        OcrEngineStatusRow(
                                            ocrEngineInstalled = ocrEngineInstalled,
                                            ocrEngineSizeBytes = ocrEngineSizeBytes,
                                            ocrEngineVersionState = ocrEngineVersionState,
                                            onOpenEngineManagement = onOpenEngineManagement,
                                        )
                                    },
                                ),
                            )
                            item(key = "ocr-local-hint") {
                                Text(
                                    text = localHint,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        } else {
                            groupedCardItems(
                                keyPrefix = "ocr-cloud",
                                items = listOf(
                                    settingsCardScopeItem("enable") {
                                        SwitchPreference(
                                            title = stringResource(R.string.ocr_cloud_enable_title),
                                            summary = enableSummary,
                                            checked = cloudOcrSelected,
                                            enabled = cloudOcrSelected || cloudBinding.isReady,
                                            onCheckedChange = onCloudOcrChange,
                                        )
                                    },
                                    settingsCardScopeItem("model") {
                                        MiuixNavigationRow(
                                            title = stringResource(R.string.ocr_cloud_model_title),
                                            summary = cloudModelSummary,
                                            onClick = onOpenCloudModelPicker,
                                        )
                                    },
                                    settingsCardScopeItem("prompt") {
                                        MiuixNavigationRow(
                                            title = stringResource(R.string.ocr_cloud_prompt_section),
                                            summary = commonPromptSummary,
                                            onClick = {
                                                editingPrompt = AiServiceStore
                                                    .loadCloudOcrPrompt(context)
                                                    .ifBlank { defaultSystemPrompt }
                                                showPromptDialog = true
                                            },
                                        )
                                    },
                                ),
                            )
                            settingsLazySmallTitle(key = "ocr-test-title", title = testTitle)
                            item(key = "ocr-test") {
                                OcrCloudTestCard(
                                    bindingReady = cloudBinding.isReady,
                                    bindingLoading = cloudBinding.isLoading,
                                    testing = cloudTesting,
                                    image = testImage,
                                    result = cloudTestResult,
                                    error = cloudTestError,
                                    onPickImage = {
                                        imagePicker.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                                            ),
                                        )
                                    },
                                    onStartTest = {
                                        val bitmap = testImage
                                        if (!cloudTesting && bitmap != null) {
                                            cloudTesting = true
                                            cloudTestResult = null
                                            cloudTestError = null
                                            scope.launch {
                                                val outcome = onTestCloudOcr(bitmap)
                                                cloudTesting = false
                                                when (outcome) {
                                                    is OcrRecognizeResult.Success -> {
                                                        cloudTestResult = outcome.text
                                                    }
                                                    is OcrRecognizeResult.Failure -> {
                                                        cloudTestError = context.getString(
                                                            R.string.ai_recognition_error,
                                                            outcome.reason,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onClear = {
                                        testImageUri = null
                                        testImage = null
                                        cloudTestResult = null
                                        cloudTestError = null
                                    },
                                )
                            }
                            item(key = "ocr-cloud-hint") {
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
        },
    )

    val isDefault = editingPrompt.trim() == defaultSystemPrompt.trim()
    MiuixFormDialog(
        show = showPromptDialog,
        onDismissRequest = { showPromptDialog = false },
        title = stringResource(R.string.ocr_global_system_prompt),
        confirmText = stringResource(R.string.gesture_angle_save),
        onConfirm = {
            AiServiceStore.saveCloudOcrPrompt(context, editingPrompt)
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
private fun OcrCurrentModelStatus(cloudSelected: Boolean, modelName: String?) {
    val colors = MiuixTheme.colorScheme
    val accent = when {
        cloudSelected -> Color(0xFF7264EF)
        modelName != null -> Color(0xFF009987)
        else -> colors.onSurfaceVariantSummary
    }
    val secondary = if (cloudSelected) Color(0xFF4087F6) else Color(0xFF3BB9C0)
    val background = if (modelName == null) {
        Modifier
    } else {
        Modifier.background(
            Brush.horizontalGradient(listOf(accent.copy(alpha = 0.16f), secondary.copy(alpha = 0.05f))),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().then(background).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolsIcon(
            name = if (cloudSelected) "Cloud" else "Memory",
            size = 26.dp,
            tint = accent,
        )
        Column(modifier = Modifier.weight(1f)) {
            if (modelName != null) {
                val mode = stringResource(if (cloudSelected) R.string.ocr_tab_cloud else R.string.ocr_tab_local)
                Text(
                    text = stringResource(R.string.ocr_current_model_label, mode),
                    style = MiuixTheme.textStyles.footnote1,
                    color = colors.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = modelName ?: stringResource(R.string.ocr_local_not_selected),
                color = colors.onSurface,
                style = MiuixTheme.textStyles.title4,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
private fun OcrModelRow(
    model: OcrModelEntry,
    title: String,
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
private fun OcrCloudTestCard(
    bindingReady: Boolean,
    bindingLoading: Boolean,
    testing: Boolean,
    image: Bitmap?,
    result: String?,
    error: String?,
    onPickImage: () -> Unit,
    onStartTest: () -> Unit,
    onClear: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        outerBottomPadding = 12.dp,
        insidePadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onPickImage,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(),
            ) {
                Text(
                    text = if (image == null) {
                        stringResource(R.string.ocr_cloud_choose_test_image)
                    } else {
                        stringResource(R.string.ai_recognition_replace_image)
                    },
                )
            }
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = stringResource(R.string.ocr_cloud_test_image_desc),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Text(
                    text = stringResource(R.string.ocr_cloud_test_hint),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
            Button(
                onClick = onStartTest,
                enabled = image != null && bindingReady && !testing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (testing) {
                        stringResource(R.string.ai_recognition_testing)
                    } else {
                        stringResource(R.string.ocr_cloud_start_test)
                    },
                )
            }
            if (!bindingReady) {
                Text(
                    text = if (bindingLoading) {
                        stringResource(R.string.ai_module_loading)
                    } else {
                        stringResource(R.string.ocr_cloud_enable_sub_unready)
                    },
                    style = MiuixTheme.textStyles.body2,
                    color = if (bindingLoading) {
                        MiuixTheme.colorScheme.onSurfaceSecondary
                    } else {
                        MiuixTheme.colorScheme.error
                    },
                )
            }
            error?.let { message ->
                Text(
                    text = message,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            result?.let { text ->
                Text(
                    text = stringResource(R.string.ai_recognition_result),
                    style = MiuixTheme.textStyles.title4,
                )
                CloudModelTestResult(text, onClear)
            }
        }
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
