@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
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
import com.slideindex.app.appcontrol.AppHygieneScanner
import com.slideindex.app.appcontrol.AppSpaceScanner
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
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingSwitchNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.viewmodel.AppControlCenterViewModel
import com.slideindex.app.ui.viewmodel.AppPrivacyRow
import com.slideindex.app.util.PermissionHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val TAB_NETWORK = 0
private const val TAB_CPU = 1
private const val TAB_WAKELOCK = 2
private const val TAB_BATTERY = 3
private const val TAB_RAM = 4
private const val TAB_STORAGE = 5
private const val TAB_TRAFFIC = 6
private const val TAB_PRIVACY = 7
private const val TAB_OLD_APPS = 8
private const val LIST_LIMIT = 40

/**
 * 应用管控中心：原版 Lightspeed 的 FIREWALL MANAGER + VITALS 全部页签的 Miuix 化实现。
 *
 * 页面区域 → 组件 → 理由：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 页头搜索 | SettingsLazyScreenScaffoldWithExpandableSearch | 标准设置页框架，按应用名/包名过滤 |
 * | 九个一级页签 | MiuixScaffoldTabRowBottomContent + MiuixGlassSegmentedTabRow(scrollable) | 原版 VITALS 全部子页搬到一个路由，溢出可横滑 |
 * | 无特权/失败/空状态 | settingsLazyTipCard | 标准说明卡片而非裸 Text |
 * | 诊断子页筛选/排序 | MiuixGlassSegmentedTabRow(scrollable) | 原版每页的排序/时段/传输方式切换 |
 * | 应用行 | AppPackageListRow / SettingSwitchNavigationRow | 复用既有应用图标、分段令牌与标准开关 |
 * | 冻结/强停/防火墙/隐私/卸载操作 | MiuixAdaptiveDialog + MiuixDialogActionsRow | 统一玻璃/非玻璃材质与危险色 |
 */
@Composable
fun AppControlCenterScreen(
    viewModel: AppControlCenterViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_NETWORK) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var actionApp by remember { mutableStateOf<AppInfo?>(null) }
    var uninstallTarget by remember { mutableStateOf<AppInfo?>(null) }
    var privacyDetail by remember { mutableStateOf<AppPrivacyRow?>(null) }
    var showSystemDiagnostics by rememberSaveable { mutableStateOf(false) }
    var showSystemPrivacy by rememberSaveable { mutableStateOf(false) }
    var cpuSort by rememberSaveable { mutableIntStateOf(0) }
    var wakeSort by rememberSaveable { mutableIntStateOf(0) }
    var ramSort by rememberSaveable { mutableIntStateOf(0) }
    var storageSort by rememberSaveable { mutableIntStateOf(0) }
    var batteryHistoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var trafficTransport by rememberSaveable { mutableIntStateOf(0) }
    var oldAppFilter by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(selectedTab, state.privileged, state.loading) {
        if (state.loading) return@LaunchedEffect
        when (selectedTab) {
            TAB_CPU, TAB_WAKELOCK, TAB_BATTERY ->
                if (state.privileged) viewModel.ensureDrainScan()
            TAB_RAM -> if (state.ram.isEmpty() && !state.ramLoading) viewModel.refreshRam()
            TAB_STORAGE -> if (state.storage == null && !state.storageLoading) viewModel.refreshStorage()
            TAB_TRAFFIC -> if (state.traffic == null && !state.trafficLoading) viewModel.refreshTraffic()
            TAB_PRIVACY -> if (state.privacyApps.isEmpty() && !state.privacyLoading) viewModel.refreshPrivacy()
            TAB_OLD_APPS -> if (state.oldApps == null && !state.oldAppsLoading) viewModel.refreshOldApps()
        }
    }

    val report = state.drainReport
    val scanTimeLabel = report?.let { value ->
        val time = remember(value.scannedAtMs) {
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(value.scannedAtMs))
        }
        stringResource(R.string.app_control_scan_time, time)
    }
    val permissionText = stringResource(R.string.app_control_permission_required)
    val actionDescription = stringResource(R.string.app_control_actions)
    val networkTabText = stringResource(R.string.app_control_tab_network, state.blockedPackages.size)
    val tabLabels = listOf(
        networkTabText,
        stringResource(R.string.app_control_section_cpu),
        stringResource(R.string.app_control_section_wakelock),
        stringResource(R.string.app_control_section_battery),
        stringResource(R.string.app_control_tab_ram),
        stringResource(R.string.app_control_tab_storage),
        stringResource(R.string.app_control_tab_traffic),
        stringResource(R.string.app_control_tab_privacy),
        stringResource(R.string.app_control_tab_old_apps),
    )

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.app_control_title),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        hintResId = R.string.app_control_search_hint,
        onBack = onBack,
        extraActions = {
            MiuixTopBarIconButton(
                onClick = {
                    when (selectedTab) {
                        TAB_NETWORK -> viewModel.refreshNetworkRules()
                        TAB_CPU, TAB_WAKELOCK, TAB_BATTERY -> viewModel.refreshDrain()
                        TAB_RAM -> viewModel.refreshRam()
                        TAB_STORAGE -> viewModel.refreshStorage()
                        TAB_TRAFFIC -> viewModel.refreshTraffic()
                        TAB_PRIVACY -> viewModel.refreshPrivacy()
                        TAB_OLD_APPS -> viewModel.refreshOldApps()
                    }
                },
            ) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Refresh.at(430f),
                    contentDescription = stringResource(R.string.app_control_refresh),
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
        },
        extraBottomContent = {
            MiuixScaffoldTabRowBottomContent {
                MiuixGlassSegmentedTabRow(
                    tabs = tabLabels,
                    selectedTabIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    scrollable = true,
                )
            }
        },
    ) {
        when (selectedTab) {
            TAB_NETWORK -> networkRulesContent(
                context = context,
                viewModel = viewModel,
                state = state,
                searchQuery = searchQuery,
                permissionText = permissionText,
                onOpenApp = { actionApp = it },
            )
            TAB_CPU -> cpuContent(
                context = context,
                state = state,
                report = report,
                scanTimeLabel = scanTimeLabel,
                searchQuery = searchQuery,
                showSystem = showSystemDiagnostics,
                onShowSystem = { showSystemDiagnostics = it },
                sortMode = cpuSort,
                onSortMode = { cpuSort = it },
                onOpenApp = { actionApp = it },
            )
            TAB_WAKELOCK -> wakeLockContent(
                context = context,
                state = state,
                report = report,
                scanTimeLabel = scanTimeLabel,
                searchQuery = searchQuery,
                showSystem = showSystemDiagnostics,
                onShowSystem = { showSystemDiagnostics = it },
                sortMode = wakeSort,
                onSortMode = { wakeSort = it },
                onOpenApp = { actionApp = it },
            )
            TAB_BATTERY -> batteryContent(
                context = context,
                state = state,
                report = report,
                scanTimeLabel = scanTimeLabel,
                searchQuery = searchQuery,
                showSystem = showSystemDiagnostics,
                onShowSystem = { showSystemDiagnostics = it },
                historyIndex = batteryHistoryIndex,
                onHistoryIndex = { batteryHistoryIndex = it },
                onOpenApp = { actionApp = it },
            )
            TAB_RAM -> ramContent(
                context = context,
                state = state,
                searchQuery = searchQuery,
                showSystem = showSystemDiagnostics,
                onShowSystem = { showSystemDiagnostics = it },
                sortMode = ramSort,
                onSortMode = { ramSort = it },
                onOpenApp = { actionApp = it },
            )
            TAB_STORAGE -> storageContent(
                context = context,
                viewModel = viewModel,
                state = state,
                searchQuery = searchQuery,
                sortMode = storageSort,
                onSortMode = { storageSort = it },
                onOpenApp = { actionApp = it },
            )
            TAB_TRAFFIC -> trafficContent(
                context = context,
                viewModel = viewModel,
                state = state,
                searchQuery = searchQuery,
                transport = trafficTransport,
                onTransport = { trafficTransport = it },
                onOpenApp = { actionApp = it },
            )
            TAB_PRIVACY -> privacyContent(
                context = context,
                viewModel = viewModel,
                state = state,
                searchQuery = searchQuery,
                showSystem = showSystemPrivacy,
                onShowSystem = { showSystemPrivacy = it },
                onOpenApp = { actionApp = it },
                onOpenDetail = { privacyDetail = it },
            )
            TAB_OLD_APPS -> oldAppsContent(
                context = context,
                state = state,
                searchQuery = searchQuery,
                filter = oldAppFilter,
                onFilter = { oldAppFilter = it },
                onOpenApp = { actionApp = it },
            )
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
        val backgroundDataBlocked = dialogApp.packageName in state.firewallRules.backgroundDataBlocked
        val allBackgroundBlocked = dialogApp.packageName in state.firewallRules.allBackgroundBlocked
        val lanBlocked = dialogApp.packageName in state.firewallRules.lanBlocked
        val canModify = state.privileged && !protected && !busy
        val unrestrictedBackground = canModify && !appState.isFrozen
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
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(if (blocked) R.string.app_control_action_allow_network else R.string.app_control_action_block_network),
                    enabled = canModify && dialogApp.packageName in state.internetPackages && state.networkSupported,
                    onClick = { viewModel.setNetworkBlocked(dialogApp, !blocked); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(if (backgroundDataBlocked) R.string.app_control_action_allow_background_data else R.string.app_control_action_block_background_data),
                    enabled = unrestrictedBackground && state.backgroundDataSupported,
                    onClick = { viewModel.setBackgroundDataBlocked(dialogApp, !backgroundDataBlocked); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(if (allBackgroundBlocked) R.string.app_control_action_allow_all_background else R.string.app_control_action_block_all_background),
                    enabled = unrestrictedBackground,
                    onClick = { viewModel.setAllBackgroundBlocked(dialogApp, !allBackgroundBlocked); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(if (lanBlocked) R.string.app_control_action_allow_lan else R.string.app_control_action_block_lan),
                    enabled = unrestrictedBackground && state.lanSupported,
                    onClick = { viewModel.setLanBlocked(dialogApp, !lanBlocked); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(if (appState.isFrozen) R.string.app_control_action_unfreeze else R.string.app_control_action_freeze),
                    enabled = canModify,
                    onClick = { viewModel.setFrozen(dialogApp, !appState.isFrozen); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(R.string.app_control_action_force_stop),
                    enabled = canModify && !appState.isFrozen,
                    destructive = true,
                    onClick = { viewModel.forceStop(dialogApp); actionApp = null },
                )))
                MiuixDialogActionsRow(actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(R.string.app_control_action_app_info),
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${dialogApp.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            actionApp = null
                        },
                    ),
                    MiuixDialogAction(
                        text = stringResource(R.string.app_control_action_uninstall),
                        enabled = canModify && !dialogApp.isSystem,
                        destructive = true,
                        onClick = {
                            uninstallTarget = dialogApp
                            actionApp = null
                        },
                    ),
                ))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(R.string.app_control_action_close),
                    onClick = { actionApp = null },
                )))
            }
        }
    }

    val pendingUninstall = uninstallTarget
    if (pendingUninstall != null) {
        val busy = pendingUninstall.packageName in state.busyPackages
        MiuixAdaptiveDialog(
            onDismissRequest = { if (!busy) uninstallTarget = null },
            title = stringResource(R.string.app_control_uninstall_confirm_title, pendingUninstall.label),
            summary = stringResource(
                R.string.app_control_uninstall_confirm_summary,
                pendingUninstall.label,
                pendingUninstall.packageName,
            ),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(R.string.app_control_uninstall_confirm_action),
                    enabled = !busy,
                    destructive = true,
                    onClick = {
                        viewModel.uninstallApp(pendingUninstall)
                        uninstallTarget = null
                    },
                )))
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(R.string.cancel),
                    enabled = !busy,
                    onClick = { uninstallTarget = null },
                )))
            }
        }
    }

    val detail = privacyDetail
    if (detail != null) {
        MiuixAdaptiveDialog(
            onDismissRequest = { privacyDetail = null },
            title = detail.app.label,
            summary = stringResource(
                R.string.app_control_privacy_detail_summary,
                detail.profile.score,
                detail.profile.flags.joinToString("+").ifBlank { "OFFLINE" },
            ),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (detail.profile.checks.isEmpty()) {
                        Text(stringResource(R.string.app_control_privacy_no_checks))
                    } else {
                        for (check in detail.profile.checks) {
                            val deduction = if (check.deduction > 0) "  −${check.deduction}" else ""
                            Text(
                                "${check.label} · ${check.status.name}$deduction\n${check.rationale}",
                            )
                        }
                    }
                }
                MiuixDialogActionsRow(actions = listOf(MiuixDialogAction(
                    text = stringResource(R.string.app_control_action_close),
                    onClick = { privacyDetail = null },
                )))
            }
        }
    }
}

private fun LazyListScope.networkRulesContent(
    context: android.content.Context,
    viewModel: AppControlCenterViewModel,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    permissionText: String,
    onOpenApp: (AppInfo) -> Unit,
) {
    when {
        state.loading -> item(key = "app-control-network-loading") {
            LoadingContent(
                message = context.getString(R.string.app_control_network_loading),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        !state.networkSupported -> settingsLazyTipCard(
            key = "app-control-network-unsupported",
            text = context.getString(R.string.app_control_network_unsupported),
        )
        !state.privileged -> settingsLazyTipCard(
            key = "app-control-network-permission",
            text = permissionText,
        )
        state.networkRulesLoading -> item(key = "app-control-network-loading") {
            LoadingContent(
                message = context.getString(R.string.app_control_network_loading),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        state.networkRulesFailed -> settingsLazyTipCard(
            key = "app-control-network-failed",
            text = context.getString(R.string.app_control_network_error),
        )
        else -> {
            settingsLazyTipCard(
                key = "app-control-network-hint",
                text = context.getString(R.string.app_control_network_hint) +
                    "\n\n" +
                    context.getString(R.string.app_control_firewall_hint),
            )
            val activeRules = state.blockedPackages.size + state.firewallRules.activeCount
            if (activeRules > 0) {
                groupedCardItems(
                    keyPrefix = "app-control-restore-rules",
                    items = listOf(
                        settingsCardScopeItem("app-control-restore-all") {
                            SettingLinkRow(
                                title = context.getString(R.string.app_control_restore_all),
                                subtitle = context.getString(
                                    R.string.app_control_restore_all_summary,
                                    activeRules,
                                ),
                                enabled = state.privileged && !state.restoreRulesRunning,
                                onClick = viewModel::restoreAllFirewallRules,
                            )
                        },
                    ),
                )
            }
            val apps = state.networkApps.filter { appMatchesQuery(it, searchQuery) }
            if (apps.isEmpty()) {
                settingsLazyTipCard(
                    key = "app-control-network-empty",
                    text = context.getString(R.string.no_apps),
                )
            } else {
                groupedCardItems(
                    keyPrefix = "app-control-network-apps",
                    items = apps.map { app ->
                        settingsCardScopeItem("app-control-network-${app.packageName}") {
                            val blocked = app.packageName in state.blockedPackages
                            val busy = app.packageName in state.busyPackages
                            val protected = app.packageName in state.protectedPackages
                            SettingSwitchNavigationRow(
                                title = app.label,
                                subtitle = if (protected) {
                                    context.getString(R.string.app_control_protected_app)
                                } else {
                                    context.getString(
                                        if (blocked) R.string.app_control_network_blocked_summary
                                        else R.string.app_control_network_allowed_summary,
                                    )
                                },
                                icon = { label -> Md3PickerAppLeading(app) },
                                checked = blocked,
                                enabled = !protected && !busy,
                                onCheckedChange = { desired ->
                                    viewModel.setNetworkBlocked(app, desired)
                                },
                                onNavigate = { onOpenApp(app) },
                            )
                        }
                    },
                )
            }
        }
    }
}

private fun LazyListScope.drainStatusHeader(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    report: com.slideindex.app.appcontrol.AppDrainReport?,
    scanTimeLabel: String?,
    loadingMessage: String,
    failedMessage: String,
) {
    if (!state.privileged) {
        settingsLazyTipCard(key = "drain-permission-${loadingMessage}", text = context.getString(R.string.app_control_permission_required))
        return
    }
    if (report != null) {
        if (report.partial) settingsLazyTipCard(key = "drain-partial", text = context.getString(R.string.app_control_drain_partial))
        if (scanTimeLabel != null) settingsLazyHint(key = "drain-scan-time", text = scanTimeLabel)
    }
    if (state.drainLoading && report == null) {
        item(key = "drain-loading") {
            LoadingContent(message = loadingMessage, modifier = Modifier.fillMaxWidth())
        }
    }
    if (state.drainFailed && report == null) {
        settingsLazyTipCard(key = "drain-failed", text = failedMessage)
    }
}

private fun LazyListScope.showSystemSwitch(
    context: android.content.Context,
    key: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    groupedCardItems(
        keyPrefix = "app-control-$key",
        items = listOf(
            settingsCardScopeItem("app-control-$key-row") {
                SettingSwitchRow(
                    title = context.getString(R.string.app_control_show_system_apps),
                    subtitle = context.getString(R.string.app_control_show_system_apps_summary),
                    checked = checked,
                    enabled = true,
                    onCheckedChange = onCheckedChange,
                )
            },
        ),
    )
}

private fun LazyListScope.sortTabs(
    context: android.content.Context,
    key: String,
    tabs: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    item(key = key) {
        MiuixGlassSegmentedTabRow(
            tabs = tabs,
            selectedTabIndex = selectedIndex,
            onTabSelected = onSelected,
            scrollable = true,
        )
    }
}

private fun LazyListScope.cpuContent(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    report: com.slideindex.app.appcontrol.AppDrainReport?,
    scanTimeLabel: String?,
    searchQuery: String,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    if (state.privileged) settingsLazyTipCard(
        key = "app-control-cpu-hint",
        text = context.getString(R.string.app_control_cpu_hint),
    )
    drainStatusHeader(context,
        state, report, scanTimeLabel,
        context.getString(R.string.app_control_drain_loading),
        context.getString(R.string.app_control_drain_failed),
    )
    if (!state.privileged) return
    showSystemSwitch(context, "cpu-show-system", showSystem, onShowSystem)
    sortTabs(context, "cpu-sort", listOf("CPU %", "TIME", "BG HOG"), sortMode, onSortMode)
    val apps = state.appsByPackage
    val rows = report?.cpu.orEmpty()
        .asSequence()
        .filter { row ->
            val app = apps[row.packageName]
            app != null && (showSystem || !app.isSystem) && appMatchesQuery(app, searchQuery)
        }
        .let { seq ->
            when (sortMode) {
                1 -> seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.CpuAppLoad> { it.cpuTimeSec }.thenByDescending { it.percent })
                2 -> seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.CpuAppLoad> { it.backgroundHog }.thenByDescending { it.percent })
                else -> seq.sortedByDescending { it.percent }
            }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isEmpty()) {
        if (report != null && !state.drainLoading) settingsLazyTipCard(key = "cpu-empty", text = context.getString(R.string.app_control_drain_empty))
    } else {
        settingsLazySmallTitle(key = "cpu-section-title", title = context.getString(R.string.app_control_section_cpu))
        items(count = rows.size, key = { "cpu-${rows[it].packageName}" }) { index ->
            val row = rows[index]
            val app = apps[row.packageName] ?: return@items
            val timeText = if (row.cpuTimeSec > 0L) AppDrainParsers.formatDurationCompact(row.cpuTimeSec * 1000L) else "--"
            var summary = context.getString(R.string.app_control_cpu_detail, formatPercent(row.percent), row.processCount, timeText)
            if (row.backgroundHog) summary += " · " + context.getString(R.string.app_control_bg_heat_hog)
            else row.foregroundMinutes?.let { summary += " · " + context.getString(R.string.app_control_foreground_minutes, it) }
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = summary,
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
        item(key = "cpu-spacer") { Spacer(Modifier.height(12.dp)) }
    }
}

private fun LazyListScope.wakeLockContent(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    report: com.slideindex.app.appcontrol.AppDrainReport?,
    scanTimeLabel: String?,
    searchQuery: String,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    if (state.privileged) settingsLazyTipCard(
        key = "app-control-wake-hint",
        text = context.getString(R.string.app_control_wakelock_hint),
    )
    drainStatusHeader(context,
        state, report, scanTimeLabel,
        context.getString(R.string.app_control_drain_loading),
        context.getString(R.string.app_control_drain_failed),
    )
    if (!state.privileged) return
    showSystemSwitch(context, "wake-show-system", showSystem, onShowSystem)
    sortTabs(context, "wake-sort", listOf("LOCKS", "AWAKE"), sortMode, onSortMode)
    val apps = state.appsByPackage
    val rows = report?.wakeLocks.orEmpty()
        .asSequence()
        .filter { row ->
            val app = apps[row.packageName]
            app != null && (showSystem || !app.isSystem) && appMatchesQuery(app, searchQuery)
        }
        .let { seq ->
            if (sortMode == 1) {
                seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.WakeLockAppLoad> { it.totalHeldMs }.thenByDescending { it.lockCount })
            } else {
                seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.WakeLockAppLoad> { it.lockCount }.thenByDescending { it.totalHeldMs })
            }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isEmpty()) {
        if (report != null && !state.drainLoading) settingsLazyTipCard(key = "wake-empty", text = context.getString(R.string.app_control_drain_empty))
    } else {
        settingsLazySmallTitle(key = "wake-section-title", title = context.getString(R.string.app_control_section_wakelock))
        items(count = rows.size, key = { "wake-${rows[it].packageName}" }) { index ->
            val row = rows[index]
            val app = apps[row.packageName] ?: return@items
            val summary = if (row.estimatedFromCpu) {
                context.getString(R.string.app_control_wakelock_estimated, AppDrainParsers.formatDurationCompact(row.totalHeldMs))
            } else {
                context.getString(
                    R.string.app_control_wakelock_detail,
                    row.lockCount,
                    AppDrainParsers.formatDurationCompact(row.totalHeldMs),
                    row.names.take(2).joinToString(" · "),
                )
            }
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = summary,
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
        item(key = "wake-spacer") { Spacer(Modifier.height(12.dp)) }
    }
}

private fun LazyListScope.batteryContent(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    report: com.slideindex.app.appcontrol.AppDrainReport?,
    scanTimeLabel: String?,
    searchQuery: String,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    historyIndex: Int,
    onHistoryIndex: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    if (state.privileged) settingsLazyTipCard(
        key = "app-control-battery-hint",
        text = context.getString(R.string.app_control_battery_hint),
    )
    drainStatusHeader(context,
        state, report, scanTimeLabel,
        context.getString(R.string.app_control_drain_loading),
        context.getString(R.string.app_control_drain_failed),
    )
    if (!state.privileged) return
    showSystemSwitch(context, "battery-show-system", showSystem, onShowSystem)
    val apps = state.appsByPackage
    val currentRows = report?.battery.orEmpty()
        .asSequence()
        .filter { row ->
            val app = apps[row.packageName]
            app != null && (showSystem || !app.isSystem) && appMatchesQuery(app, searchQuery)
        }
        .take(LIST_LIMIT)
        .toList()
    if (currentRows.isNotEmpty()) {
        settingsLazySmallTitle(key = "battery-current-title", title = context.getString(R.string.app_control_section_battery))
        items(count = currentRows.size, key = { "battery-${currentRows[it].packageName}" }) { index ->
            val row = currentRows[index]
            val app = apps[row.packageName] ?: return@items
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = currentRows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = context.getString(
                    R.string.app_control_battery_value,
                    formatDecimal(row.estimatedMah),
                    AppDrainParsers.formatDurationCompact(row.foregroundMs),
                    AppDrainParsers.formatDurationCompact(row.backgroundMs),
                ),
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
        item(key = "battery-current-spacer") { Spacer(Modifier.height(12.dp)) }
    }
    settingsLazySmallTitle(key = "battery-history-title", title = context.getString(R.string.app_control_battery_history))
    sortTabs(context,
        key = "battery-history-tabs",
        tabs = listOf(
            context.getString(R.string.app_control_battery_history_last_charge),
            context.getString(R.string.app_control_battery_history_today),
            context.getString(R.string.app_control_battery_history_week),
        ),
        selectedIndex = historyIndex,
        onSelected = onHistoryIndex,
    )
    val historyEntries = when (historyIndex) {
        0 -> state.batteryHistory.lastCharge
        1 -> state.batteryHistory.today
        else -> state.batteryHistory.week
    }.filter { entry ->
        searchQuery.isBlank() || entry.label.contains(searchQuery.trim(), ignoreCase = true) ||
            entry.packageName.contains(searchQuery.trim(), ignoreCase = true)
    }.take(LIST_LIMIT)
    if (historyEntries.isNotEmpty()) {
        items(count = historyEntries.size, key = { "battery-history-${it}-${historyEntries[it].packageName}" }) { index ->
            val entry = historyEntries[index]
            val app = appFromState(apps, entry.packageName, entry.label)
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = historyEntries.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = context.getString(
                    R.string.app_control_battery_history_value,
                    formatDecimal(entry.drainMah),
                    formatDecimal(entry.drainPct),
                ),
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
    }
}

private fun LazyListScope.ramContent(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    if (!state.privileged) {
        settingsLazyTipCard(key = "ram-permission", text = context.getString(R.string.app_control_permission_required))
        return
    }
    settingsLazyTipCard(key = "ram-hint", text = context.getString(R.string.app_control_ram_hint))
    if (state.ramRssFallback) {
        settingsLazyTipCard(key = "ram-rss-fallback", text = context.getString(R.string.app_control_ram_rss_fallback))
    }
    if (state.ramLoading) item(key = "ram-loading") {
        LoadingContent(message = context.getString(R.string.app_control_ram_loading), modifier = Modifier.fillMaxWidth())
    }
    if (state.ramFailed) settingsLazyTipCard(key = "ram-failed", text = context.getString(R.string.app_control_ram_failed))
    showSystemSwitch(context, "ram-show-system", showSystem, onShowSystem)
    sortTabs(context, "ram-sort", listOf("RAM", "SWAP"), sortMode, onSortMode)
    val apps = state.appsByPackage
    val rows = state.ram.asSequence()
        .filter { row ->
            val app = apps[row.packageName]
            app != null && (showSystem || !app.isSystem) && appMatchesQuery(app, searchQuery)
        }
        .let { seq ->
            if (sortMode == 1) seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.AppRamUse> { it.swapMb }.thenByDescending { it.ramMb })
            else seq.sortedByDescending { it.ramMb }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isNotEmpty()) {
        settingsLazySmallTitle(key = "ram-title", title = context.getString(R.string.app_control_tab_ram))
        items(count = rows.size, key = { "ram-${rows[it].packageName}" }) { index ->
            val row = rows[index]
            val app = apps[row.packageName] ?: return@items
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = if (state.ramRssFallback) {
                    context.getString(
                        R.string.app_control_ram_value,
                        String.format(Locale.getDefault(), "%.1f", row.ramMb),
                        String.format(Locale.getDefault(), "%.1f", row.swapMb),
                    )
                } else {
                    context.getString(
                        R.string.app_control_ram_value_pss,
                        String.format(Locale.getDefault(), "%.1f", row.pssMb),
                        String.format(Locale.getDefault(), "%.1f", row.swapMb),
                    )
                },
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
    } else if (!state.ramLoading && !state.ramFailed) {
        settingsLazyTipCard(key = "ram-empty", text = context.getString(R.string.app_control_ram_empty))
    }
}

private fun LazyListScope.storageContent(
    context: android.content.Context,
    viewModel: AppControlCenterViewModel,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    settingsLazyTipCard(key = "storage-hint", text = context.getString(R.string.app_control_storage_hint))
    if (state.storageLoading) item(key = "storage-loading") {
        LoadingContent(message = context.getString(R.string.app_control_storage_loading), modifier = Modifier.fillMaxWidth())
    }
    if (state.storageFailed) settingsLazyTipCard(key = "storage-failed", text = context.getString(R.string.app_control_storage_failed))
    showSystemSwitch(context, "storage-show-system", state.storageIncludeSystem) { viewModel.setStorageIncludeSystem(it) }
    val storage = state.storage
    if (storage != null && !storage.hasUsageAccess) {
        settingsLazyTipCard(key = "storage-no-usage", text = context.getString(R.string.app_control_storage_no_usage))
        groupedCardItems(
            keyPrefix = "storage-usage",
            items = listOf(settingsCardScopeItem("storage-usage-open") {
                SettingLinkRow(
                    title = context.getString(R.string.app_control_storage_usage_action),
                    onClick = { PermissionHelper.requestUsageAccess(context) },
                )
            }),
        )
    }
    sortTabs(context,
        "storage-sort",
        listOf("TOTAL", "APP", "DATA", "CACHE"),
        sortMode,
        onSortMode,
    )
    val rows = storage?.entries.orEmpty().asSequence()
        .filter { entry ->
            searchQuery.isBlank() || entry.label.contains(searchQuery.trim(), ignoreCase = true) ||
                entry.packageName.contains(searchQuery.trim(), ignoreCase = true)
        }
        .let { seq ->
            when (sortMode) {
                1 -> seq.sortedByDescending { it.appBytes }
                2 -> seq.sortedByDescending { it.userDataBytes }
                3 -> seq.sortedByDescending { it.cacheBytes }
                else -> seq.sortedByDescending { it.totalBytes }
            }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isNotEmpty()) {
        settingsLazySmallTitle(key = "storage-title", title = context.getString(R.string.app_control_tab_storage))
        items(count = rows.size, key = { "storage-${rows[it].packageName}" }) { index ->
            val entry = rows[index]
            val app = appFromState(state.appsByPackage, entry.packageName, entry.label, entry.isSystemApp)
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = context.getString(
                    R.string.app_control_storage_value,
                    AppSpaceScanner.formatBytes(entry.totalBytes),
                    AppSpaceScanner.formatBytes(entry.appBytes),
                    if (entry.userDataBytes < 0) "--" else AppSpaceScanner.formatBytes(entry.userDataBytes),
                    if (entry.cacheBytes < 0) "--" else AppSpaceScanner.formatBytes(entry.cacheBytes),
                ),
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
    } else if (!state.storageLoading && storage != null && !state.storageFailed) {
        settingsLazyTipCard(key = "storage-empty", text = context.getString(R.string.app_control_storage_empty))
    }
}

private fun LazyListScope.trafficContent(
    context: android.content.Context,
    viewModel: AppControlCenterViewModel,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    transport: Int,
    onTransport: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    settingsLazyTipCard(key = "traffic-hint", text = context.getString(R.string.app_control_traffic_hint))
    sortTabs(context,
        key = "traffic-span-tabs",
        tabs = listOf("1H", "TODAY", "7D", "30D"),
        selectedIndex = com.slideindex.app.appcontrol.AppNetworkUsageScanner.SPAN_OPTIONS.indexOf(state.trafficSpan).coerceAtLeast(0),
        onSelected = { index -> viewModel.refreshTraffic(com.slideindex.app.appcontrol.AppNetworkUsageScanner.SPAN_OPTIONS[index]) },
    )
    sortTabs(context,
        key = "traffic-transport-tabs",
        tabs = listOf("ALL", "WIFI", "CELL"),
        selectedIndex = transport,
        onSelected = onTransport,
    )
    if (state.trafficLoading && state.traffic == null) item(key = "traffic-loading") {
        LoadingContent(message = context.getString(R.string.app_control_traffic_loading), modifier = Modifier.fillMaxWidth())
    }
    if (state.trafficFailed) settingsLazyTipCard(key = "traffic-failed", text = context.getString(R.string.app_control_traffic_failed))
    val snapshot = state.traffic
    if (snapshot != null && !snapshot.hasUsageAccess) {
        settingsLazyTipCard(key = "traffic-no-access", text = context.getString(R.string.app_control_traffic_no_access))
        groupedCardItems(
            keyPrefix = "traffic-usage",
            items = listOf(settingsCardScopeItem("traffic-usage-open") {
                SettingLinkRow(
                    title = context.getString(R.string.app_control_storage_usage_action),
                    onClick = { PermissionHelper.requestUsageAccess(context) },
                )
            }),
        )
        return
    }
    if (snapshot != null) {
        val wifi = if (transport != 2) snapshot.deviceWifiTotal else 0L
        val cell = if (transport != 1) snapshot.deviceCellTotal else 0L
        settingsLazyHint(
            key = "traffic-totals",
            text = context.getString(
                R.string.app_control_traffic_device,
                AppSpaceScanner.formatBytes(wifi),
                AppSpaceScanner.formatBytes(cell),
            ),
        )
    }
    val rows = snapshot?.entries.orEmpty().asSequence()
        .filter { entry ->
            val matchesTransport = when (transport) {
                1 -> entry.wifiTotalBytes > 0L
                2 -> entry.cellTotalBytes > 0L
                else -> entry.totalBytes > 0L
            }
            matchesTransport && (searchQuery.isBlank() ||
                entry.label.contains(searchQuery.trim(), ignoreCase = true) ||
                entry.packageName.contains(searchQuery.trim(), ignoreCase = true))
        }
        .sortedByDescending {
            when (transport) {
                1 -> it.wifiTotalBytes
                2 -> it.cellTotalBytes
                else -> it.totalBytes
            }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isNotEmpty()) {
        items(count = rows.size, key = { "traffic-${rows[it].packageName}" }) { index ->
            val entry = rows[index]
            val app = appFromState(state.appsByPackage, entry.packageName, entry.label, entry.isSystemSpecial)
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = context.getString(
                    R.string.app_control_traffic_value,
                    AppSpaceScanner.formatBytes(entry.totalBytes),
                    AppSpaceScanner.formatBytes(entry.wifiTotalBytes),
                    AppSpaceScanner.formatBytes(entry.cellTotalBytes),
                ),
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
    } else if (snapshot != null && !state.trafficLoading) {
        settingsLazyTipCard(key = "traffic-empty", text = context.getString(R.string.app_control_traffic_empty))
    }
}

private fun LazyListScope.privacyContent(
    context: android.content.Context,
    viewModel: AppControlCenterViewModel,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
    onOpenDetail: (AppPrivacyRow) -> Unit,
) {
    settingsLazyTipCard(key = "privacy-hint", text = context.getString(R.string.app_control_privacy_hint))
    if (state.privacyLoading && state.privacyApps.isEmpty()) item(key = "privacy-loading") {
        LoadingContent(message = context.getString(R.string.app_control_privacy_loading), modifier = Modifier.fillMaxWidth())
    }
    if (state.privacyFailed) settingsLazyTipCard(key = "privacy-failed", text = context.getString(R.string.app_control_privacy_failed))
    val activeRules = state.blockedPackages.size + state.firewallRules.activeCount
    if (activeRules > 0) {
        groupedCardItems(
            keyPrefix = "privacy-restore-rules",
            items = listOf(settingsCardScopeItem("privacy-restore-all") {
                SettingLinkRow(
                    title = context.getString(R.string.app_control_restore_all),
                    subtitle = context.getString(R.string.app_control_restore_all_summary, activeRules),
                    enabled = state.privileged && !state.restoreRulesRunning,
                    onClick = viewModel::restoreAllFirewallRules,
                )
            }),
        )
    }
    showSystemSwitch(context, "privacy-show-system", showSystem, onShowSystem)
    val rows = state.privacyApps.asSequence()
        .filter { row ->
            (showSystem || !row.app.isSystem) && appMatchesQuery(row.app, searchQuery)
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isNotEmpty()) {
        settingsLazySmallTitle(key = "privacy-title", title = context.getString(R.string.app_control_tab_privacy))
        items(count = rows.size, key = { "privacy-${rows[it].app.packageName}" }) { index ->
            val row = rows[index]
            val profile = row.profile
            val summary = if (profile.score < 0) {
                context.getString(R.string.app_control_privacy_unknown)
            } else {
                context.getString(
                    R.string.app_control_privacy_value,
                    profile.score,
                    profile.privacyFlagsLabel(),
                    profile.grantedCount,
                    profile.requestedSensitiveCount,
                )
            }
            AppPackageListRow(
                entry = AppPackageEntry.Installed(row.app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.Info,
                actionDescription = context.getString(R.string.app_control_privacy_checks_title),
                missingIcon = Icons.Default.TouchApp,
                subtitle = summary,
                onAction = { onOpenDetail(row) },
                onRowClick = { onOpenApp(row.app) },
            )
        }
    } else if (!state.privacyLoading && !state.privacyFailed) {
        settingsLazyTipCard(key = "privacy-empty", text = context.getString(R.string.app_control_privacy_empty))
    }
}

private fun LazyListScope.oldAppsContent(
    context: android.content.Context,
    state: com.slideindex.app.ui.viewmodel.AppControlUiState,
    searchQuery: String,
    filter: Int,
    onFilter: (Int) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
) {
    settingsLazyTipCard(key = "oldapps-hint", text = context.getString(R.string.app_control_oldapps_hint))
    if (state.oldAppsLoading && state.oldApps == null) item(key = "oldapps-loading") {
        LoadingContent(message = context.getString(R.string.app_control_oldapps_loading), modifier = Modifier.fillMaxWidth())
    }
    if (state.oldAppsFailed) settingsLazyTipCard(key = "oldapps-failed", text = context.getString(R.string.app_control_oldapps_failed))
    val scan = state.oldApps
    if (scan != null && !scan.hasUsageAccess) {
        settingsLazyTipCard(key = "oldapps-no-usage", text = context.getString(R.string.app_control_oldapps_no_usage))
        groupedCardItems(
            keyPrefix = "oldapps-usage",
            items = listOf(settingsCardScopeItem("oldapps-usage-open") {
                SettingLinkRow(
                    title = context.getString(R.string.app_control_storage_usage_action),
                    onClick = { PermissionHelper.requestUsageAccess(context) },
                )
            }),
        )
    }
    val all = scan?.entries.orEmpty()
    val allLabel = context.getString(R.string.app_control_oldapps_filter_all)
    val sdkLabel = context.getString(R.string.app_control_oldapps_filter_sdk)
    val staleLabel = context.getString(R.string.app_control_oldapps_filter_stale)
    val dormantLabel = context.getString(R.string.app_control_oldapps_filter_dormant)
    sortTabs(context,
        key = "oldapps-filter",
        tabs = listOf(
            "$allLabel ${all.size}",
            "$sdkLabel ${all.count { it.isLowSdk }}",
            "$staleLabel ${all.count { it.isStale }}",
            "$dormantLabel ${all.count { it.isDormant }}",
        ),
        selectedIndex = filter,
        onSelected = onFilter,
    )
    val normalized = searchQuery.trim()
    val rows = all.asSequence()
        .filter {
            when (filter) {
                1 -> it.isLowSdk
                2 -> it.isStale
                3 -> it.isDormant
                else -> true
            }
        }
        .filter { normalized.isBlank() || it.label.contains(normalized, true) || it.packageName.contains(normalized, true) }
        .let { seq ->
            when (filter) {
                1 -> seq.sortedWith(compareBy<com.slideindex.app.appcontrol.AppHygieneEntry> { it.targetSdk }.thenBy { it.label.lowercase() })
                2 -> seq.sortedBy { it.lastUpdateTime }
                3 -> seq.sortedWith(compareByDescending<com.slideindex.app.appcontrol.AppHygieneEntry> { it.noUsageRecord }.thenByDescending { it.daysSinceUsed ?: Int.MAX_VALUE })
                else -> seq
            }
        }
        .take(LIST_LIMIT)
        .toList()
    if (rows.isNotEmpty()) {
        val now = System.currentTimeMillis()
        items(count = rows.size, key = { "oldapps-${rows[it].packageName}" }) { index ->
            val entry = rows[index]
            val app = appFromState(state.appsByPackage, entry.packageName, entry.label)
            val lowSdkText = if (entry.isLowSdk) context.getString(R.string.app_control_oldapps_low_sdk, entry.targetSdk) else null
            val staleText = if (entry.isStale) {
                context.getString(
                    R.string.app_control_oldapps_stale,
                    ((now - entry.lastUpdateTime) / 2_629_800_000L).toInt().coerceAtLeast(0),
                )
            } else {
                null
            }
            val dormantText = if (entry.isDormant) {
                when {
                    entry.daysSinceUsed != null -> context.getString(R.string.app_control_oldapps_days, entry.daysSinceUsed)
                    entry.noUsageRecord -> context.getString(R.string.app_control_oldapps_never)
                    else -> null
                }
            } else {
                null
            }
            val flags = listOfNotNull(lowSdkText, staleText, dormantText)
            AppPackageListRow(
                entry = AppPackageEntry.Installed(app),
                segmentIndex = index,
                segmentCount = rows.size,
                actionIcon = Icons.Default.MoreVert,
                actionDescription = context.getString(R.string.app_control_actions),
                missingIcon = Icons.Default.TouchApp,
                subtitle = flags.joinToString(" · "),
                onAction = { onOpenApp(app) },
                onRowClick = { onOpenApp(app) },
            )
        }
    } else if (scan != null && !state.oldAppsLoading) {
        settingsLazyTipCard(key = "oldapps-empty", text = context.getString(R.string.app_control_oldapps_empty))
    }
}

private fun appFromState(
    apps: Map<String, AppInfo>,
    packageName: String,
    label: String,
    isSystem: Boolean = false,
): AppInfo = apps[packageName] ?: AppInfo(
    packageName = packageName,
    label = label,
    letter = label.firstOrNull()?.uppercaseChar() ?: '?',
    pinyinKey = label.lowercase(),
    isSystem = isSystem,
)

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

private fun com.slideindex.app.appcontrol.AppPrivacyProfile.privacyFlagsLabel(): String =
    flags.joinToString("+").ifBlank { "OFFLINE" }
