package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.nativeengine.NativeEnginePackDownloadPhase
import com.slideindex.app.nativeengine.NativeEnginePackDownloadState
import com.slideindex.app.ui.viewmodel.NativeEnginePackRowState
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixProgressCard
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardItems
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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
    val packsSectionTitle = stringResource(R.string.native_engine_packs_section)
    val packsHint = stringResource(R.string.native_engine_packs_hint)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handwritingModelState by RingHandwritingRecognizer.modelState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        onRefresh()
        scope.launch { RingHandwritingRecognizer.refreshModelState() }
        onPauseOrDispose { }
    }

    val downloadHeaderCard = settingsCardItems(settings.ocrDownloadWifiOnly, downloadState) {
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                downloadHeaderCard.RenderRows()

                downloadState?.let { state ->
                    if (state.phase != NativeEnginePackDownloadPhase.READY) {
                        NativeEnginePackDownloadProgressCard(state = state)
                    }
                }
            }
        }

        settingsLazySmallTitle(key = "native-engine-packs-section", title = packsSectionTitle)

        settingsLazyTipCard(key = "native-engine-packs-tip", text = packsHint)

        val (models, engines) = packRows.partition { it.isSttModel }
        val downloading = downloadState != null &&
            downloadState.phase != NativeEnginePackDownloadPhase.READY &&
            downloadState.phase != NativeEnginePackDownloadPhase.FAILED &&
            downloadState.phase != NativeEnginePackDownloadPhase.CANCELLED

        fun packItems(rows: List<NativeEnginePackRowState>, count: Int): List<CardItem> =
            rows.mapIndexed { index, row ->
                CardItem("pack-${row.entry.id}") {
                    NativeEnginePackRow(
                        row = row,
                        index = index,
                        count = count,
                        downloading = downloading,
                        onDownload = { onDownloadPack(row.entry.id) },
                        onDelete = { onDeletePack(row.entry.id) },
                        onSelectSttModel = { onSelectSttModel(row.entry.id) },
                    )
                }
            }

        groupedCardItems(
            keyPrefix = "native-engine-packs",
            items = packItems(engines, engines.size),
        )

        val handwriting = CardItem("handwriting-model-row") {
            HandwritingModelRow(
                title = stringResource(R.string.native_engine_handwriting_model_title),
                state = handwritingModelState,
                onDownload = {
                    scope.launch {
                        RingHandwritingRecognizer.ensureReady(context, force = true)
                    }
                },
                onDelete = {
                    scope.launch { RingHandwritingRecognizer.deleteModel() }
                },
            )
        }
        groupedCardItems(
            keyPrefix = "handwriting-model",
            items = packItems(models, models.size + 1) + handwriting,
        )
    }
}

@Composable
private fun NativeEnginePackRow(
    row: NativeEnginePackRowState,
    index: Int,
    count: Int,
    downloading: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onSelectSttModel: () -> Unit,
) {
    val pack = row.entry
    val version = nativeEnginePackVersionStatusText(
        installed = row.installed,
        installedRevision = row.installedRevision,
        installedDisplayVersion = row.installedDisplayVersion,
        latestRevision = pack.packRevision,
        latestDisplayVersion = pack.displayVersion,
        updateAvailable = row.updateAvailable,
    )
    val localInstall = !row.installed && row.downloadBytes == 0L
    val canSwitchSttModel = row.isSttModel && row.installed && !row.isActiveSttModel
    val summary = when {
        row.installed && row.isSttModel && row.isActiveSttModel ->
            stringResource(R.string.native_engine_pack_stt_active) + "\n" + version
        canSwitchSttModel ->
            stringResource(R.string.native_engine_pack_stt_inactive) + "\n" + version
        row.installed -> version
        localInstall -> stringResource(R.string.native_engine_pack_bundled)
        else -> stringResource(R.string.native_engine_pack_required, formatMegabytes(row.downloadBytes)) + "\n" + version
    }
    BasicComponent(
        // 分组已提供页面的 12dp，行只负责内部边距。
        modifier = Modifier.miuixGroupedCardItem(index, count, outerHorizontalPadding = 0.dp),
        insideMargin = BasicComponentDefaults.InsideMargin,
        title = packTitle(pack.id),
        summary = summary,
        onClick = if (canSwitchSttModel && !downloading) onSelectSttModel else null,
        endActions = {
            if (row.installed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canSwitchSttModel) {
                        Button(
                            onClick = onSelectSttModel,
                            minWidth = 48.dp,
                            insideMargin = PaddingValues(horizontal = 10.dp),
                            enabled = !downloading,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(stringResource(R.string.native_engine_pack_use))
                        }
                    }
                    EngineDeleteButton(onClick = onDelete, enabled = !downloading)
                }
            } else {
                Button(
                    onClick = onDownload,
                    enabled = !downloading,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(if (localInstall) R.string.native_engine_pack_install else R.string.native_engine_pack_download))
                }
            }
        },
    )
}

@Composable
internal fun EngineDeleteButton(onClick: () -> Unit, enabled: Boolean) {
    Button(
        onClick = onClick,
        enabled = enabled,
        minWidth = 48.dp,
        insideMargin = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            color = Color.Transparent,
            disabledColor = Color.Transparent,
            contentColor = MiuixTheme.colorScheme.onSurfaceSecondary,
        ),
    ) {
        Text(stringResource(R.string.native_engine_pack_delete))
    }
}

@Composable
private fun NativeEnginePackDownloadProgressCard(state: NativeEnginePackDownloadState) {
    MiuixProgressCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = packTitle(state.packId),
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val progress = state.progress
            if (progress != null) {
                LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "${(progress * 100f).roundToInt()}%",
                    style = MiuixTheme.textStyles.subtitle,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            state.errorMessage?.let { message ->
                Text(
                    text = message,
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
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

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / 1_000_000.0
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}
