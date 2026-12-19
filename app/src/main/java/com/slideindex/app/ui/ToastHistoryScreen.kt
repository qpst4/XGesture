package com.slideindex.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.toast.ToastRecord
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「Toast 记录」页（通知滤盒 → 右上角三点菜单 → Toast 记录）。
 *
 * 数据来自 [com.slideindex.app.toast.ToastHistoryRecorder]：只包含无障碍事件
 * `TYPE_NOTIFICATION_STATE_CHANGED` 抓到的标准文本 Toast；记录保存在本地，进程重启后仍保留。
 */
@Composable
fun ToastHistoryScreen(
    records: List<ToastRecord>,
    onBack: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    SettingsScreenScaffold(
        title = stringResource(R.string.toast_history_title),
        subtitle = stringResource(R.string.toast_history_subtitle),
        onBack = onBack,
        actions = {
            if (records.isNotEmpty()) {
                MiuixTopBarIconButton(onClick = { showClearConfirm = true }) {
                    MiuixSymbolIcon(
                        icon = MiuixIcons.Symbol.Delete.at(305f),
                        contentDescription = stringResource(R.string.toast_history_clear_title),
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }
        },
    ) {
        if (records.isEmpty()) {
            groupedCardItems(
                keyPrefix = "toast-history-empty",
                items = listOf(
                    settingsCardScopeItem("empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.toast_history_empty_title),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurfaceContainer,
                            )
                            MiuixText(
                                text = stringResource(R.string.toast_history_empty_summary),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    },
                ),
            )
        } else {
            groupedCardItems(
                keyPrefix = "toast-history-records",
                items = records.map { record ->
                    settingsCardScopeItem("record-${record.id}") {
                        val appLabel = remember(record.packageName) {
                            resolveToastAppLabel(context, record.packageName)
                        }
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = record.text,
                            summary = stringResource(
                                R.string.toast_history_row_summary,
                                appLabel,
                                timeFormat.format(Date(record.timestampMs)),
                            ),
                        )
                    }
                },
            )
        }
    }

    MiuixConfirmDialog(
        show = showClearConfirm,
        onDismissRequest = { showClearConfirm = false },
        title = stringResource(R.string.toast_history_clear_confirm_title),
        message = stringResource(R.string.toast_history_clear_confirm_message),
        confirmText = stringResource(R.string.toast_history_clear_action),
        dismissText = stringResource(R.string.toast_history_cancel),
        onConfirm = {
            showClearConfirm = false
            onClear()
        },
    )
}

private fun resolveToastAppLabel(context: Context, packageName: String): String {
    if (packageName.isBlank()) return packageName
    return runCatching {
        context.packageManager.getApplicationLabel(
            context.packageManager.getApplicationInfo(packageName, 0),
        ).toString()
    }.getOrDefault(packageName)
}
