package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.nativeengine.NativeEnginePackDownloadPhase
import com.slideindex.app.nativeengine.NativeEnginePackDownloadState
import com.slideindex.app.ui.viewmodel.NativeEnginePackRowState
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.MiuixProgressCard
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedRowInsets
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
    onBack: () -> Unit,
    onDownloadPack: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
) {
    val packsSectionTitle = stringResource(R.string.native_engine_packs_section)
    val packsHint = stringResource(R.string.native_engine_packs_hint)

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

        groupedCardItems(
            keyPrefix = "native-engine-packs",
            items = packRows.map { row ->
                com.slideindex.app.ui.miuix.CardItem("pack-${row.entry.id}") {
                    NativeEnginePackRow(
                        row = row,
                        downloading = downloadState?.packId == row.entry.id &&
                            downloadState.phase != NativeEnginePackDownloadPhase.READY &&
                            downloadState.phase != NativeEnginePackDownloadPhase.FAILED &&
                            downloadState.phase != NativeEnginePackDownloadPhase.CANCELLED,
                        onDownload = { onDownloadPack(row.entry.id) },
                        onDelete = { onDeletePack(row.entry.id) },
                    )
                }
            },
        )

        // 手写识别模型：ML Kit 数字墨水（en-US）的模型不在 APK 里，首次使用才下载。
        // 按需求排在「离线翻译引擎」下面，并提供下载/删除两个动作。
        groupedCardItems(
            keyPrefix = "handwriting-model",
            items = listOf(
                com.slideindex.app.ui.miuix.CardItem("handwriting-model-row") {
                    HandwritingModelRow()
                },
            ),
        )
    }
}

@Composable
private fun NativeEnginePackRow(
    row: NativeEnginePackRowState,
    downloading: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val pack = row.entry
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = packTitle(pack.id),
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.native_engine_pack_size,
                    formatMegabytes(pack.sizeBytes),
                ),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
            Text(
                text = nativeEnginePackVersionStatusText(
                    installed = row.installed,
                    installedRevision = row.installedRevision,
                    installedDisplayVersion = row.installedDisplayVersion,
                    latestRevision = pack.packRevision,
                    latestDisplayVersion = pack.displayVersion,
                    updateAvailable = row.updateAvailable,
                ),
                style = MiuixTheme.textStyles.body2,
                color = when {
                    row.updateAvailable -> MiuixTheme.colorScheme.primary
                    row.installed -> MiuixTheme.colorScheme.primary
                    else -> MiuixTheme.colorScheme.onSurfaceSecondary
                },
            )
        }
        if (!row.installed) {
            Button(
                onClick = onDownload,
                enabled = !downloading,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.native_engine_pack_download))
            }
        } else {
            Button(
                onClick = onDelete,
                enabled = !downloading,
            ) {
                Text(stringResource(R.string.native_engine_pack_delete))
            }
        }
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

/**
 * 手写识别模型（ML Kit 数字墨水 en-US）的下载入口。
 *
 * 圆环手写检索默认走这个模型；模型没下载时识别会回退到 OCR（准确率差很多），
 * 所以给它一个显式入口，并把状态显示出来。
 */
@Composable
private fun HandwritingModelRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloaded by remember { mutableStateOf<Boolean?>(null) }
    var action by remember { mutableStateOf(HandwritingModelAction.IDLE) }
    var failure by remember { mutableStateOf(HandwritingModelFailure.NONE) }

    LaunchedEffect(Unit) {
        downloaded = com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer.isModelDownloaded()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.native_engine_handwriting_model_title),
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    action == HandwritingModelAction.DOWNLOADING ->
                        stringResource(R.string.native_engine_handwriting_model_downloading)

                    action == HandwritingModelAction.DELETING ->
                        stringResource(R.string.native_engine_handwriting_model_deleting)

                    failure == HandwritingModelFailure.DOWNLOAD ->
                        stringResource(R.string.native_engine_handwriting_model_failed)

                    failure == HandwritingModelFailure.DELETE ->
                        stringResource(R.string.native_engine_handwriting_model_delete_failed)

                    downloaded == true -> stringResource(R.string.native_engine_handwriting_model_installed)
                    else -> stringResource(R.string.native_engine_handwriting_model_desc)
                },
                style = MiuixTheme.textStyles.body2,
                color = when {
                    failure != HandwritingModelFailure.NONE -> MiuixTheme.colorScheme.error
                    downloaded == true && action == HandwritingModelAction.IDLE ->
                        MiuixTheme.colorScheme.primary

                    else -> MiuixTheme.colorScheme.onSurfaceSecondary
                },
            )
            if (action != HandwritingModelAction.IDLE) {
                Spacer(modifier = Modifier.height(6.dp))
                // RemoteModelManager 只回调成功/失败，没有百分比进度；用不确定进度条给出反馈。
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        if (downloaded != true) {
            Button(
                onClick = {
                    scope.launch {
                        action = HandwritingModelAction.DOWNLOADING
                        failure = HandwritingModelFailure.NONE
                        val ok = com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
                            .ensureReady(context)
                        downloaded = ok ||
                            com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer.isModelDownloaded()
                        action = HandwritingModelAction.IDLE
                        failure = if (ok) {
                            HandwritingModelFailure.NONE
                        } else {
                            HandwritingModelFailure.DOWNLOAD
                        }
                    }
                },
                enabled = action == HandwritingModelAction.IDLE,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.native_engine_handwriting_model_download))
            }
        } else {
            // 已下载：给「删除」，与上面两个运行时引擎的行保持一致。
            Button(
                onClick = {
                    scope.launch {
                        action = HandwritingModelAction.DELETING
                        failure = HandwritingModelFailure.NONE
                        val ok = com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
                            .deleteModel()
                        downloaded = if (ok) {
                            false
                        } else {
                            com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
                                .isModelDownloaded()
                        }
                        action = HandwritingModelAction.IDLE
                        failure = if (ok) {
                            HandwritingModelFailure.NONE
                        } else {
                            HandwritingModelFailure.DELETE
                        }
                    }
                },
                enabled = action == HandwritingModelAction.IDLE,
            ) {
                Text(stringResource(R.string.native_engine_pack_delete))
            }
        }
    }
}

private enum class HandwritingModelAction { IDLE, DOWNLOADING, DELETING }

private enum class HandwritingModelFailure { NONE, DOWNLOAD, DELETE }

@Composable
private fun packTitle(packId: String): String = when (packId) {
    NativeEnginePackIds.OCR -> stringResource(R.string.native_engine_pack_ocr)
    NativeEnginePackIds.TRANSLATE -> stringResource(R.string.native_engine_pack_translate)
    else -> packId
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}
