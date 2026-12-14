package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.nativeengine.OcrEnginePackMigrationNotice
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.viewmodel.OcrEnginePackMigrationViewModel

@Composable
fun OcrEnginePackMigrationHost(
    onOpenNativeEnginePacks: () -> Unit,
    viewModel: OcrEnginePackMigrationViewModel = hiltViewModel(),
) {
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    // 退场动画期间内容不能先变空：记住最后一个非空通知，用它继续填文案。
    var lastNotice by remember { mutableStateOf<OcrEnginePackMigrationNotice?>(null) }
    LaunchedEffect(notice) { if (notice != null) lastNotice = notice }

    LaunchedEffect(Unit) {
        viewModel.checkOnLaunch()
    }

    // 两个弹窗都常驻组合、只传 show：以前包在 when 分支里，条件一变假就直接离开组合，
    // 退场动画播不出来（2026-12 门锁扫出的历史遗留之一）。
    val shown = notice ?: lastNotice
    val versionLabel = shown?.displayVersion?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.ocr_engine_migration_version_fallback)

    MiuixConfirmDialog(
        show = notice is OcrEnginePackMigrationNotice.Upgraded,
        onDismissRequest = viewModel::acknowledgeNotice,
        title = stringResource(R.string.ocr_engine_migration_success_title),
        message = stringResource(R.string.ocr_engine_migration_success_message, versionLabel),
        confirmText = stringResource(R.string.ocr_engine_migration_download_action),
        onConfirm = {
            viewModel.acknowledgeNotice()
            onOpenNativeEnginePacks()
        },
        onDismissFinished = { if (notice == null) lastNotice = null },
    )

    MiuixConfirmDialog(
        show = notice is OcrEnginePackMigrationNotice.DownloadRequired,
        onDismissRequest = viewModel::deferNotice,
        title = stringResource(R.string.ocr_engine_migration_download_title),
        message = stringResource(R.string.ocr_engine_migration_download_message, versionLabel),
        confirmText = stringResource(R.string.ocr_engine_migration_download_action),
        onConfirm = {
            viewModel.deferNotice()
            onOpenNativeEnginePacks()
        },
        dismissText = stringResource(R.string.ocr_engine_migration_later),
        onDismissFinished = { if (notice == null) lastNotice = null },
    )
}
