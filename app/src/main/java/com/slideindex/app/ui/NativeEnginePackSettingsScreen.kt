package com.slideindex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.nativeengine.NativeEnginePackDownloadPhase
import com.slideindex.app.nativeengine.NativeEnginePackDownloadState
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardItems
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.viewmodel.NativeEnginePackRowState
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class PendingEngineDelete(
    val title: String,
    val onConfirm: () -> Unit,
)

@Composable
fun NativeEnginePackSettingsScreen(
    settings: AppSettings,
    packRows: List<NativeEnginePackRowState>,
    downloadState: NativeEnginePackDownloadState?,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onDownloadPack: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onSelectSttModel: (String) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
) {
    val enginesSectionTitle = stringResource(R.string.native_engine_section_engines)
    val sttModelsSectionTitle = stringResource(R.string.native_engine_section_stt_models)
    val handwritingSectionTitle = stringResource(R.string.native_engine_section_handwriting_model)
    val packsHint = stringResource(R.string.native_engine_packs_hint)
    val handwritingTitle = stringResource(R.string.native_engine_handwriting_model_title)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handwritingModelState by RingHandwritingRecognizer.modelState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<PendingEngineDelete?>(null) }
    var lastPendingDelete by remember { mutableStateOf<PendingEngineDelete?>(null) }

    fun requestDelete(title: String, onConfirm: () -> Unit) {
        val target = PendingEngineDelete(title = title, onConfirm = onConfirm)
        pendingDelete = target
        lastPendingDelete = target
    }

    LifecycleResumeEffect(Unit) {
        onRefresh()
        scope.launch { RingHandwritingRecognizer.refreshModelState() }
        onPauseOrDispose { }
    }

    val downloadHeaderCard = settingsCardItems(settings.ocrDownloadWifiOnly) {
        SettingSwitchRow(
            title = stringResource(R.string.ocr_download_wifi_only),
            subtitle = stringResource(R.string.ocr_download_wifi_only_desc),
            checked = settings.ocrDownloadWifiOnly,
            enabled = true,
            onCheckedChange = onWifiOnlyChange,
        )
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.native_engine_packs_title),
        subtitle = stringResource(R.string.native_engine_packs_subtitle),
        onBack = onBack,
    ) {
        LazySettingsItem(key = "native-engine-download-header") {
            downloadHeaderCard.RenderRows()
        }

        settingsLazySmallTitle(key = "native-engine-packs-section", title = enginesSectionTitle)

        settingsLazyTipCard(key = "native-engine-packs-tip", text = packsHint)

        val (models, engines) = packRows.partition { it.isSttModel }
        val anyDownloading = downloadState != null &&
            downloadState.phase != NativeEnginePackDownloadPhase.READY &&
            downloadState.phase != NativeEnginePackDownloadPhase.FAILED &&
            downloadState.phase != NativeEnginePackDownloadPhase.CANCELLED

        fun packItems(rows: List<NativeEnginePackRowState>, count: Int): List<CardItem> =
            rows.mapIndexed { index, row ->
                CardItem("pack-${row.entry.id}") {
                    val title = packTitle(row.entry.id)
                    NativeEnginePackRow(
                        row = row,
                        title = title,
                        index = index,
                        count = count,
                        downloadState = downloadState?.takeIf { it.packId == row.entry.id },
                        anyDownloading = anyDownloading,
                        onDownload = { onDownloadPack(row.entry.id) },
                        onRequestDelete = {
                            requestDelete(title = title) { onDeletePack(row.entry.id) }
                        },
                        onSelectSttModel = { onSelectSttModel(row.entry.id) },
                    )
                }
            }

        groupedCardItems(
            keyPrefix = "native-engine-packs",
            items = packItems(engines, engines.size),
        )

        settingsLazySmallTitle(key = "native-engine-stt-models-section", title = sttModelsSectionTitle)

        groupedCardItems(
            keyPrefix = "native-engine-stt-models",
            items = packItems(models, models.size),
        )

        settingsLazySmallTitle(key = "native-engine-handwriting-section", title = handwritingSectionTitle)

        val handwriting = CardItem("handwriting-model-row") {
            HandwritingModelRow(
                title = handwritingTitle,
                state = handwritingModelState,
                onDownload = {
                    RingHandwritingRecognizer.launchDownload(context)
                },
                onDelete = {
                    requestDelete(title = handwritingTitle) {
                        RingHandwritingRecognizer.launchDelete()
                    }
                },
            )
        }
        groupedCardItems(
            keyPrefix = "handwriting-model",
            items = listOf(handwriting),
        )
    }

    val dialogTarget = pendingDelete ?: lastPendingDelete
    if (dialogTarget != null) {
        MiuixAdaptiveDialog(
            show = pendingDelete != null,
            title = stringResource(R.string.native_engine_delete_confirm_title, dialogTarget.title),
            summary = stringResource(R.string.native_engine_delete_confirm_message),
            onDismissRequest = { pendingDelete = null },
            onDismissFinished = { lastPendingDelete = null },
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.cancel),
                    onClick = { pendingDelete = null },
                ),
                MiuixDialogAction(
                    text = stringResource(R.string.native_engine_pack_delete),
                    destructive = true,
                    onClick = {
                        dialogTarget.onConfirm()
                        pendingDelete = null
                    },
                ),
            ),
            content = {},
        )
    }
}

@Composable
private fun NativeEnginePackRow(
    row: NativeEnginePackRowState,
    title: String,
    index: Int,
    count: Int,
    downloadState: NativeEnginePackDownloadState?,
    anyDownloading: Boolean,
    onDownload: () -> Unit,
    onRequestDelete: () -> Unit,
    onSelectSttModel: () -> Unit,
) {
    val pack = row.entry
    val rowDownloading = downloadState != null &&
        downloadState.phase != NativeEnginePackDownloadPhase.READY &&
        downloadState.phase != NativeEnginePackDownloadPhase.FAILED &&
        downloadState.phase != NativeEnginePackDownloadPhase.CANCELLED
    val rowError = downloadState?.takeIf { it.phase == NativeEnginePackDownloadPhase.FAILED }?.errorMessage
    val version = nativeEnginePackVersionStatusText(
        installed = row.installed,
        installedRevision = row.installedRevision,
        installedDisplayVersion = row.installedDisplayVersion,
        latestRevision = pack.packRevision,
        latestDisplayVersion = pack.displayVersion,
        updateAvailable = row.updateAvailable,
    )
    val localInstall = !row.installed && row.downloadBytes == 0L
    val isActiveStt = row.isSttModel && row.installed && row.isActiveSttModel
    val canSwitchSttModel = row.isSttModel && row.installed && !row.isActiveSttModel
    val installedVersionShort = formatNativeEnginePackVersion(
        revision = row.installedRevision ?: pack.packRevision,
        displayVersion = row.installedDisplayVersion ?: pack.displayVersion,
    )
    val summary = when {
        rowError != null -> rowError
        rowDownloading -> {
            val pct = downloadState.progress?.let { "${(it * 100f).roundToInt()}%" }
            if (pct != null) "$version · $pct" else version
        }
        isActiveStt -> "✓ ${stringResource(R.string.native_engine_pack_stt_active)} · $installedVersionShort"
        canSwitchSttModel -> "${stringResource(R.string.native_engine_pack_stt_inactive)} · $installedVersionShort"
        localInstall -> stringResource(R.string.native_engine_pack_bundled)
        else -> version
    }
    val summaryColor = when {
        rowError != null -> BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.error)
        isActiveStt && !rowDownloading -> BasicComponentDefaults.summaryColor(color = MiuixTheme.colorScheme.primary)
        else -> BasicComponentDefaults.summaryColor()
    }

    BasicComponent(
        // 分组已提供页面的 12dp，行只负责内部边距。
        modifier = Modifier.miuixGroupedCardItem(index, count, outerHorizontalPadding = 0.dp),
        insideMargin = BasicComponentDefaults.InsideMargin,
        title = title,
        summary = summary,
        summaryColor = summaryColor,
        onClick = if (canSwitchSttModel && !anyDownloading) onSelectSttModel else null,
        endActions = {
            when {
                rowDownloading -> {
                    val pctText = downloadState.progress?.let { "${(it * 100f).roundToInt()}%" } ?: "…"
                    EngineStatusPill(text = pctText, active = true)
                }
                row.installed -> {
                    EngineDeleteIconButton(
                        onClick = onRequestDelete,
                        enabled = !anyDownloading,
                    )
                }
                else -> {
                    val label = if (localInstall) {
                        stringResource(R.string.native_engine_pack_install)
                    } else {
                        formatCompactMegabytes(row.downloadBytes)
                    }
                    EngineDownloadPillButton(
                        label = label,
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
                        LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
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
internal fun EngineDownloadPillButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val primary = MiuixTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(primary.copy(alpha = 0.12f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Download.at(330f),
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = primary,
        )
    }
}

@Composable
internal fun EngineDeleteIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Delete.at(330f),
            contentDescription = stringResource(R.string.native_engine_pack_delete),
            tint = MiuixTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun EngineActionPillButton(
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val bg = if (primary) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (primary) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
internal fun EngineStatusPill(text: String, active: Boolean) {
    val primary = MiuixTheme.colorScheme.primary
    val bg = if (active) primary.copy(alpha = 0.12f) else MiuixTheme.colorScheme.surfaceContainerHigh
    val fg = if (active) primary else MiuixTheme.colorScheme.onSurfaceSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun packTitle(packId: String): String = when (packId) {
    NativeEnginePackIds.OCR -> stringResource(R.string.native_engine_pack_ocr)
    NativeEnginePackIds.TRANSLATE -> stringResource(R.string.native_engine_pack_translate)
    NativeEnginePackIds.SHERPA -> stringResource(R.string.native_engine_pack_stt)
    NativeEnginePackIds.STT_MODEL -> stringResource(R.string.native_engine_pack_stt_model)
    NativeEnginePackIds.STT_MODEL_SENSEVOICE -> stringResource(R.string.native_engine_pack_stt_model_sensevoice)
    else -> packId
}

internal fun formatCompactMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / 1_000_000.0
    return if (mb >= 100.0) {
        String.format(Locale.getDefault(), "%.0f MB", mb)
    } else {
        String.format(Locale.getDefault(), "%.1f MB", mb)
    }
}
