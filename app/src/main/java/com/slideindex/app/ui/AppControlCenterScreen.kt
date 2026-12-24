@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.appcontrol.AppDrainParsers
import com.slideindex.app.data.AppInfo
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixGlassSegmentedTabRow
import com.slideindex.app.ui.miuix.MiuixScaffoldTabRowBottomContent
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.viewmodel.AppControlCenterViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 应用管控中心（应用规则 / 后台耗电）。
 *
 * 页面区域 → 组件 → 理由：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 页头搜索 | SettingsLazyScreenScaffoldWithExpandableSearch | 复用标准设置页框架，应用名/包名过滤 |
 * | 两个一级页签 | MiuixGlassSegmentedTabRow + MiuixScaffoldTabRowBottomContent | 同一路由内切换规则与诊断，不伪造子页面导航 |
 * | 无特权/失败/空状态 | settingsLazyTipCard | 说明卡片而非裸 Text，保持 12dp 边距 |
 * | 应用联网开关 | groupedCardItems + SettingSwitchRow | 标准虚拟化设置行，逐应用开/关 |
 * | 耗电诊断三组排行 | AppPackageListRow | 复用既有应用行/图标/分段样式；点击进入操作弹窗 |
 * | 冻结/强停操作弹窗 | MiuixAdaptiveDialog + MiuixDialogActionsRow | 系统动作，统一玻璃/非玻璃材质与危险色；每个动作独占一行 |
 */
@Composable
fun AppControlCenterScreen(
    viewModel: AppControlCenterViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var actionApp by remember { mutableStateOf<AppInfo?>(null) }

    // collect 不会返回；放在这里让 ViewModel 只负责产出一行行结果，不直接持有 Activity/Toast。
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(selectedTab, state.privileged, state.loading) {
        if (selectedTab == 1 && state.privileged && !state.loading) viewModel.ensureDrainScan()
    }

    val networkTabText = stringResource(R.string.app_control_tab_network, state.blockedPackages.size)
    val drainTabText = stringResource(R.string.app_control_tab_drain)
    val refreshDescription = stringResource(R.string.app_control_refresh)
    val actionDescription = stringResource(R.string.app_control_actions)
    val permissionText = stringResource(R.string.app_control_permission_required)
    val networkUnsupportedText = stringResource(R.string.app_control_network_unsupported)
    val networkLoadingText = stringResource(R.string.app_control_network_loading)
    val networkFailedText = stringResource(R.string.app_control_network_error)
    val networkHintText = stringResource(R.string.app_control_network_hint)
    val noAppsText = stringResource(R.string.no_apps)
    val drainHintText = stringResource(R.string.app_control_drain_hint)
    val drainLoadingText = stringResource(R.string.app_control_drain_loading)
    val drainFailedText = stringResource(R.string.app_control_drain_failed)
    val drainPartialText = stringResource(R.string.app_control_drain_partial)
    val drainEmptyText = stringResource(R.string.app_control_drain_empty)
    val cpuSectionTitle = stringResource(R.string.app_control_section_cpu)
    val wakeSectionTitle = stringResource(R.string.app_control_section_wakelock)
    val batterySectionTitle = stringResource(R.string.app_control_section_battery)
    val scanTimeLabel = state.drainReport?.let { report ->
        val time = remember(report.scannedAtMs) {
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(report.scannedAtMs))
        }
        stringResource(R.string.app_control_scan_time, time)
    }

    val filteredNetworkApps = remember(state.networkApps, searchQuery) {
        state.networkApps.filter { app -> appMatchesQuery(app, searchQuery) }
    }

    val report = state.drainReport
    val cpuRows = mutableListOf<DrainDisplayRow>()
    if (report != null && report.cpuAvailable) {
        val entries = report.cpu.asSequence()
            .filter { row -> state.appsByPackage[row.packageName]?.let { appMatchesQuery(it, searchQuery) } == true }
            .take(DRAIN_ROW_LIMIT)
            .toList()
        for (row in entries) {
            val app = state.appsByPackage[row.packageName] ?: continue
            cpuRows += DrainDisplayRow(
                app = app,
                summary = stringResource(
                    R.string.app_control_cpu_value,
                    formatPercent(row.percent),
                    row.processCount,
                ),
            )
        }
    }
    val wakeRows = mutableListOf<DrainDisplayRow>()
    if (report != null && report.wakeLocksAvailable) {
        val entries = report.wakeLocks.asSequence()
            .filter { row -> state.appsByPackage[row.packageName]?.let { appMatchesQuery(it, searchQuery) } == true }
            .take(DRAIN_ROW_LIMIT)
            .toList()
        for (row in entries) {
            val app = state.appsByPackage[row.packageName] ?: continue
            wakeRows += DrainDisplayRow(
                app = app,
                summary = stringResource(
                    R.string.app_control_wakelock_value,
                    row.lockCount,
                    AppDrainParsers.formatDurationCompact(row.longestHeldMs),
                )
            )
        }
    }
    val batteryRows = mutableListOf<DrainDisplayRow>()
    if (report != null && report.batteryAvailable) {
        val entries = report.battery.asSequence()
            .filter { row -> state.appsByPackage[row.packageName]?.let { appMatchesQuery(it, searchQuery) } == true }
            .take(DRAIN_ROW_LIMIT)
            .toList()
        for (row in entries) {
            val app = state.appsByPackage[row.packageName] ?: continue
            batteryRows += DrainDisplayRow(
                app = app,
                summary = stringResource(
                    R.string.app_control_battery_value,
                    formatDecimal(row.estimatedMah),
                    AppDrainParsers.formatDurationCompact(row.foregroundMs),
                    AppDrainParsers.formatDurationCompact(row.backgroundMs),
                )
            )
        }
    }
    val hasDrainRows = cpuRows.isNotEmpty() || wakeRows.isNotEmpty() || batteryRows.isNotEmpty()

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.app_control_title),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        hintResId = R.string.app_control_search_hint,
        onBack = onBack,
        extraActions = {
            MiuixTopBarIconButton(
                onClick = {
                    if (selectedTab == 0) viewModel.refreshNetworkRules() else viewModel.refreshDrain()
                },
            ) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Refresh.at(430f),
                    contentDescription = refreshDescription,
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
        },
        extraBottomContent = {
            MiuixScaffoldTabRowBottomContent {
                MiuixGlassSegmentedTabRow(
                    tabs = listOf(networkTabText, drainTabText),
                    selectedTabIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                )
            }
        },
    ) {
        if (selectedTab == 0) {
            when {
                state.loading -> {
                    item(key = "app-control-network-loading") {
                        LoadingContent(
                            message = networkLoadingText,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                !state.networkSupported -> {
                    settingsLazyTipCard(key = "app-control-network-unsupported", text = networkUnsupportedText)
                }
                !state.privileged -> {
                    settingsLazyTipCard(key = "app-control-network-permission", text = permissionText)
                }
                state.networkRulesLoading -> {
                    item(key = "app-control-network-loading") {
                        LoadingContent(
                            message = networkLoadingText,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                state.networkRulesFailed -> {
                    settingsLazyTipCard(key = "app-control-network-failed", text = networkFailedText)
                }
                else -> {
                    settingsLazyHint(key = "app-control-network-hint", text = networkHintText)
                    if (filteredNetworkApps.isEmpty()) {
                        settingsLazyTipCard(key = "app-control-network-empty", text = noAppsText)
                    } else {
                        groupedCardItems(
                            keyPrefix = "app-control-network-apps",
                            items = filteredNetworkApps.map { app ->
                                settingsCardScopeItem("app-control-network-${app.packageName}") {
                                    val blocked = app.packageName in state.blockedPackages
                                    val busy = app.packageName in state.busyPackages
                                    val protected = app.packageName in state.protectedPackages
                                    SettingSwitchRow(
                                        title = app.label,
                                        subtitle = if (protected) {
                                            stringResource(R.string.app_control_protected_app)
                                        } else {
                                            stringResource(
                                                if (blocked) R.string.app_control_network_blocked_summary
                                                else R.string.app_control_network_allowed_summary,
                                            )
                                        },
                                        icon = { _ -> Md3PickerAppLeading(app) },
                                        checked = blocked,
                                        enabled = !protected && !busy,
                                        onCheckedChange = { desired ->
                                            viewModel.setNetworkBlocked(app, desired)
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        } else {
            if (!state.privileged) {
                settingsLazyTipCard(key = "app-control-drain-permission", text = permissionText)
            } else {
                settingsLazyTipCard(key = "app-control-drain-hint", text = drainHintText)
                if (state.drainLoading) {
                    item(key = "app-control-drain-loading") {
                        LoadingContent(
                            message = drainLoadingText,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (state.drainFailed) {
                    settingsLazyTipCard(key = "app-control-drain-failed", text = drainFailedText)
                }
                if (report != null) {
                    if (report.partial) {
                        settingsLazyTipCard(key = "app-control-drain-partial", text = drainPartialText)
                    }
                    if (scanTimeLabel != null) {
                        settingsLazyHint(key = "app-control-drain-scan-time", text = scanTimeLabel)
                    }
                    if (!hasDrainRows && !state.drainLoading) {
                        settingsLazyTipCard(key = "app-control-drain-empty", text = drainEmptyText)
                    }
                    drainRowsSection(
                        keyPrefix = "app-control-drain-cpu",
                        title = cpuSectionTitle,
                        rows = cpuRows,
                        actionDescription = actionDescription,
                        onAppAction = { actionApp = it },
                    )
                    drainRowsSection(
                        keyPrefix = "app-control-drain-wake",
                        title = wakeSectionTitle,
                        rows = wakeRows,
                        actionDescription = actionDescription,
                        onAppAction = { actionApp = it },
                    )
                    drainRowsSection(
                        keyPrefix = "app-control-drain-battery",
                        title = batterySectionTitle,
                        rows = batteryRows,
                        actionDescription = actionDescription,
                        onAppAction = { actionApp = it },
                    )
                }
            }
        }
    }

    val dialogApp = actionApp
    if (dialogApp != null) {
        val busy = dialogApp.packageName in state.busyPackages
        val protected = dialogApp.packageName in state.protectedPackages
        val appState = remember(dialogApp.packageName, state.revision) {
            FreezerOperations.stateOf(context, dialogApp)
        }
        val blocked = dialogApp.packageName in state.blockedPackages
        val canModify = state.privileged && !protected && !busy
        val networkLabel = stringResource(
            if (blocked) R.string.app_control_action_allow_network
            else R.string.app_control_action_block_network,
        )
        val freezeLabel = stringResource(
            if (appState.isFrozen) R.string.app_control_action_unfreeze
            else R.string.app_control_action_freeze,
        )
        val forceStopLabel = stringResource(R.string.app_control_action_force_stop)
        val closeLabel = stringResource(R.string.app_control_action_close)
        MiuixAdaptiveDialog(
            onDismissRequest = { actionApp = null },
            title = dialogApp.label,
            summary = if (protected) {
                stringResource(R.string.app_control_protected_app)
            } else {
                dialogApp.packageName
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = networkLabel,
                            enabled = canModify &&
                                dialogApp.packageName in state.internetPackages &&
                                state.networkSupported,
                            onClick = {
                                viewModel.setNetworkBlocked(dialogApp, !blocked)
                                actionApp = null
                            },
                        ),
                    ),
                )
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = freezeLabel,
                            enabled = canModify,
                            onClick = {
                                viewModel.setFrozen(dialogApp, !appState.isFrozen)
                                actionApp = null
                            },
                        ),
                    ),
                )
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = forceStopLabel,
                            enabled = canModify && !appState.isFrozen,
                            destructive = true,
                            onClick = {
                                viewModel.forceStop(dialogApp)
                                actionApp = null
                            },
                        ),
                    ),
                )
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = closeLabel,
                            onClick = { actionApp = null },
                        ),
                    ),
                )
            }
        }
    }
}

private data class DrainDisplayRow(
    val app: AppInfo,
    val summary: String,
)

private fun LazyListScope.drainRowsSection(
    keyPrefix: String,
    title: String,
    rows: List<DrainDisplayRow>,
    actionDescription: String,
    onAppAction: (AppInfo) -> Unit,
) {
    if (rows.isEmpty()) return
    settingsLazySmallTitle(key = "$keyPrefix-title", title = title)
    items(count = rows.size, key = { "$keyPrefix-${rows[it].app.packageName}" }) { index ->
        val row = rows[index]
        AppPackageListRow(
            entry = AppPackageEntry.Installed(row.app),
            segmentIndex = index,
            segmentCount = rows.size,
            actionIcon = Icons.Default.MoreVert,
            actionDescription = actionDescription,
            missingIcon = Icons.Default.TouchApp,
            subtitle = row.summary,
            onAction = { onAppAction(row.app) },
            onRowClick = { onAppAction(row.app) },
        )
    }
    item(key = "$keyPrefix-spacer") { Spacer(Modifier.height(12.dp)) }
}

private fun appMatchesQuery(app: AppInfo, query: String): Boolean {
    val normalized = query.trim().lowercase()
    if (normalized.isEmpty()) return true
    return app.label.contains(normalized, ignoreCase = true) ||
        app.packageName.contains(normalized, ignoreCase = true) ||
        app.pinyinKey.contains(normalized, ignoreCase = true)
}

private fun formatPercent(value: Float): String =
    String.format(Locale.getDefault(), "%.1f%%", value)

private fun formatDecimal(value: Float): String =
    String.format(Locale.getDefault(), "%.1f", value)

private const val DRAIN_ROW_LIMIT = 8
