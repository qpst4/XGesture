package com.slideindex.app.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slideindex.app.R
import com.slideindex.app.appcontrol.AppDrainReport
import com.slideindex.app.appcontrol.AppDrainScanner
import com.slideindex.app.appcontrol.AppBatteryHistorySnapshot
import com.slideindex.app.appcontrol.AppBatteryHistoryStore
import com.slideindex.app.appcontrol.AppFirewallControl
import com.slideindex.app.appcontrol.AppFirewallRules
import com.slideindex.app.appcontrol.AppHygieneScan
import com.slideindex.app.appcontrol.AppHygieneScanner
import com.slideindex.app.appcontrol.AppNetworkControl
import com.slideindex.app.appcontrol.AppNetworkUsageScanner
import com.slideindex.app.appcontrol.AppNetworkUsageSnapshot
import com.slideindex.app.appcontrol.AppPrivacyProfile
import com.slideindex.app.appcontrol.AppPrivacyProfiler
import com.slideindex.app.appcontrol.AppRamScanResult
import com.slideindex.app.appcontrol.AppRamUse
import com.slideindex.app.appcontrol.AppSpaceScanner
import com.slideindex.app.appcontrol.AppStorageScanResult
import com.slideindex.app.appcontrol.FirewallActionResult
import com.slideindex.app.appcontrol.NetworkChangeFailure
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.AppRepository
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.util.TaskManagerUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AppControlUiState(
    val loading: Boolean = true,
    val privileged: Boolean = false,
    val networkSupported: Boolean = true,
    /** 只列可启动且申请了 INTERNET 权限的应用，避免把上百个无界面系统服务塞进规则页。 */
    val networkApps: List<AppInfo> = emptyList(),
    /** 诊断结果可来自非启动器后台进程，因而保存所有已安装包。 */
    val appsByPackage: Map<String, AppInfo> = emptyMap(),
    /** 所有已安装包中真正申请到 INTERNET 权限的集合，用于判断「断网」按钮是否有意义。 */
    val internetPackages: Set<String> = emptySet(),
    /** 本应用、系统核心、桌面等不可冻结/强停/断网的包；页面只为一行判断，不重复查 PackageManager。 */
    val protectedPackages: Set<String> = emptySet(),
    val blockedPackages: Set<String> = emptySet(),
    val networkRulesLoading: Boolean = false,
    val networkRulesFailed: Boolean = false,
    val firewallRules: AppFirewallRules = AppFirewallRules(),
    val backgroundDataSupported: Boolean = false,
    val lanSupported: Boolean = false,
    val restoreRulesRunning: Boolean = false,
    val drainReport: AppDrainReport? = null,
    val drainLoading: Boolean = false,
    val drainFailed: Boolean = false,
    val batteryHistory: AppBatteryHistorySnapshot = AppBatteryHistorySnapshot(),
    val ram: List<AppRamUse> = emptyList(),
    val ramLoading: Boolean = false,
    val ramFailed: Boolean = false,
    /** 原版 PSS 不可用时降级到运行情况微件 RSS，界面必须明确标注。 */
    val ramRssFallback: Boolean = false,
    val storage: AppStorageScanResult? = null,
    val storageLoading: Boolean = false,
    val storageFailed: Boolean = false,
    val storageIncludeSystem: Boolean = false,
    val traffic: AppNetworkUsageSnapshot? = null,
    val trafficLoading: Boolean = false,
    val trafficFailed: Boolean = false,
    val trafficSpan: String = "7D",
    val privacyApps: List<AppPrivacyRow> = emptyList(),
    val privacyLoading: Boolean = false,
    val privacyFailed: Boolean = false,
    val oldApps: AppHygieneScan? = null,
    val oldAppsLoading: Boolean = false,
    val oldAppsFailed: Boolean = false,
    val busyPackages: Set<String> = emptySet(),
    /** 冻结/解冻后让 Compose 重新查一次实时 PackageManager 状态。 */
    val revision: Int = 0,
)

internal data class AppPrivacyRow(
    val app: AppInfo,
    val profile: AppPrivacyProfile,
)

@HiltViewModel
class AppControlCenterViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AppControlUiState())
    internal val state: StateFlow<AppControlUiState> = _state.asStateFlow()

    /** 一次性操作结果，由页面 Toast 消费；不进入可恢复状态。 */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    internal val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var loadJob: Job? = null

    init {
        load(force = false)
    }

    fun refreshNetworkRules() {
        if (loadJob?.isActive == true) return
        load(force = true)
    }

    fun ensureDrainScan() {
        if (!_state.value.privileged) return
        if (_state.value.drainReport != null || _state.value.drainLoading) return
        refreshDrain()
    }

    fun refreshDrain() {
        if (_state.value.drainLoading) return
        if (!_state.value.privileged) {
            // 用户可能是刚去补了 Shizuku/Root 权限再回来点刷新；重新走一次权限探测。
            refreshNetworkRules()
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(drainLoading = true, drainFailed = false, drainReport = null)
            }
            val apps = _state.value.appsByPackage.values.toList()
            val report = withContext(Dispatchers.IO) {
                runCatching { AppDrainScanner.scan(context, apps) }
            }.getOrNull()
            val labels = _state.value.appsByPackage.mapValues { it.value.label }
            val history = if (report != null && report.batteryAvailable) {
                withContext(Dispatchers.IO) {
                    runCatching { AppBatteryHistoryStore.ingest(context, report.battery, labels) }.getOrNull()
                }
            } else {
                null
            }
            _state.update {
                it.copy(
                    drainLoading = false,
                    drainReport = report?.takeIf { result -> result.anyAvailable },
                    drainFailed = report == null || !report.anyAvailable,
                    batteryHistory = history ?: it.batteryHistory,
                )
            }
        }
    }

    fun setNetworkBlocked(app: AppInfo, blocked: Boolean) {
        val packageName = app.packageName
        if (packageName in _state.value.busyPackages) return
        viewModelScope.launch {
            setBusy(packageName, true)
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { AppNetworkControl.setBlocked(packageName, blocked) }
                        .getOrElse {
                            com.slideindex.app.appcontrol.NetworkToggleResult(
                                success = false,
                                blocked = blocked,
                                failure = NetworkChangeFailure.COMMAND_FAILED,
                                detail = it.message.orEmpty(),
                            )
                        }
                }
                if (result.success) {
                    _state.update { state ->
                        val next = state.blockedPackages.toMutableSet()
                        if (blocked) next += packageName else next -= packageName
                        state.copy(blockedPackages = next)
                    }
                    _messages.tryEmit(
                        context.getString(
                            if (blocked) R.string.app_control_network_blocked_toast
                            else R.string.app_control_network_allowed_toast,
                            app.label,
                        ),
                    )
                } else {
                    Log.w(TAG, "network ${if (blocked) "block" else "allow"} failed for $packageName: ${result.detail}")
                    _messages.tryEmit(
                        when (result.failure) {
                            NetworkChangeFailure.UNSUPPORTED ->
                                context.getString(R.string.app_control_network_unsupported)
                            NetworkChangeFailure.NO_PRIVILEGE ->
                                context.getString(R.string.app_control_permission_required)
                            else -> context.getString(
                                R.string.app_control_network_toggle_failed,
                                app.label,
                            )
                        },
                    )
                }
            } finally {
                setBusy(packageName, false)
            }
        }
    }

    fun setBackgroundDataBlocked(app: AppInfo, blocked: Boolean) {
        mutateExtraFirewall(
            app = app,
            blocked = blocked,
            action = { AppFirewallControl.toggleBackgroundData(context, app.packageName, blocked) },
        ) { rules, pkg, value ->
            rules.copy(
                backgroundDataBlocked = updateRuleSet(rules.backgroundDataBlocked, pkg, value),
                allBackgroundBlocked = if (value) rules.allBackgroundBlocked - pkg else rules.allBackgroundBlocked,
            )
        }
    }

    fun setAllBackgroundBlocked(app: AppInfo, blocked: Boolean) {
        mutateExtraFirewall(
            app = app,
            blocked = blocked,
            action = { AppFirewallControl.toggleAllBackground(context, app.packageName, blocked) },
        ) { rules, pkg, value ->
            rules.copy(
                allBackgroundBlocked = updateRuleSet(rules.allBackgroundBlocked, pkg, value),
                backgroundDataBlocked = if (value) rules.backgroundDataBlocked - pkg else rules.backgroundDataBlocked,
            )
        }
    }

    fun setLanBlocked(app: AppInfo, blocked: Boolean) {
        mutateExtraFirewall(
            app = app,
            blocked = blocked,
            action = { AppFirewallControl.toggleLan(context, app.packageName, blocked) },
        ) { rules, pkg, value ->
            rules.copy(lanBlocked = updateRuleSet(rules.lanBlocked, pkg, value))
        }
    }

    private fun mutateExtraFirewall(
        app: AppInfo,
        blocked: Boolean,
        action: () -> FirewallActionResult,
        update: (AppFirewallRules, String, Boolean) -> AppFirewallRules,
    ) {
        val packageName = app.packageName
        if (packageName in _state.value.busyPackages) return
        viewModelScope.launch {
            setBusy(packageName, true)
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching(action).getOrElse {
                        FirewallActionResult(false, blocked, it.message.orEmpty())
                    }
                }
                if (result.success) {
                    _state.update {
                        it.copy(firewallRules = update(it.firewallRules, packageName, blocked))
                    }
                    _messages.tryEmit(
                        context.getString(R.string.app_control_rule_changed_toast, app.label),
                    )
                } else {
                    Log.w(TAG, "firewall rule change failed for $packageName: ${result.detail}")
                    _messages.tryEmit(
                        context.getString(R.string.app_control_rule_change_failed_toast, app.label),
                    )
                }
            } finally {
                setBusy(packageName, false)
            }
        }
    }

    fun restoreAllFirewallRules() {
        if (_state.value.restoreRulesRunning) return
        if (!_state.value.privileged) {
            _messages.tryEmit(context.getString(R.string.app_control_permission_required))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(restoreRulesRunning = true) }
            try {
                val internetBlocked = _state.value.blockedPackages
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        AppFirewallControl.restoreAll(context, internetBlocked)
                    }.getOrNull()
                }
                if (result == null) {
                    _messages.tryEmit(context.getString(R.string.app_control_restore_all_failed))
                } else {
                    val remaining = AppFirewallControl.readRules(context)
                    _state.update { it.copy(firewallRules = remaining) }
                    // Internet rules mirror the system; re-read after the restore commands.
                    readNetworkRules()
                    _messages.tryEmit(
                        context.getString(
                            R.string.app_control_restore_all_result,
                            result.restoredCount,
                            result.failedCount,
                        ),
                    )
                }
            } finally {
                _state.update { it.copy(restoreRulesRunning = false) }
            }
        }
    }

    /**
     * 在现有冰箱之上做「加入成员 → 冻结」；冻结失败不回滚成员，方便用户到冰箱页重试或批量处理。
     * 解除冻结仍保留冰箱成员身份，与冰箱页的语义一致。
     */
    fun setFrozen(app: AppInfo, frozen: Boolean) {
        val packageName = app.packageName
        if (packageName in _state.value.busyPackages) return
        if (!_state.value.privileged) {
            _messages.tryEmit(context.getString(R.string.app_control_permission_required))
            return
        }
        if (FreezerOperations.isProtectedPackage(context, packageName)) {
            _messages.tryEmit(context.getString(R.string.app_control_protected_app))
            return
        }
        viewModelScope.launch {
            setBusy(packageName, true)
            try {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        if (frozen &&
                            packageName !in settingsRepository.readSnapshot().freezerAppPackages
                        ) {
                            settingsRepository.addFreezerApp(packageName)
                        }
                        FreezerOperations.setFrozen(context, app, frozen)
                    }.getOrElse {
                        Log.w(TAG, "freezer action failed for $packageName", it)
                        false
                    }
                }
                if (ok) {
                    _state.update { it.copy(revision = it.revision + 1) }
                    _messages.tryEmit(
                        context.getString(
                            if (frozen) R.string.app_control_toast_frozen
                            else R.string.app_control_toast_unfrozen,
                            app.label,
                        ),
                    )
                } else {
                    // FreezerOperations 失败时已有面向用户的提示；这里只记日志，避免双 Toast。
                    Log.w(TAG, "freezer action returned false for $packageName (frozen=$frozen)")
                }
            } finally {
                setBusy(packageName, false)
            }
        }
    }

    fun forceStop(app: AppInfo) {
        val packageName = app.packageName
        if (packageName in _state.value.busyPackages) return
        if (!_state.value.privileged) {
            _messages.tryEmit(context.getString(R.string.app_control_permission_required))
            return
        }
        if (FreezerOperations.isProtectedPackage(context, packageName)) {
            _messages.tryEmit(context.getString(R.string.app_control_protected_app))
            return
        }
        viewModelScope.launch {
            setBusy(packageName, true)
            try {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { TaskManagerUtil.forceStopPackage(packageName) }.getOrDefault(false)
                }
                if (ok) {
                    _state.update { it.copy(revision = it.revision + 1) }
                    _messages.tryEmit(
                        context.getString(R.string.app_control_toast_force_stopped, app.label),
                    )
                } else {
                    _messages.tryEmit(
                        context.getString(R.string.app_control_toast_action_failed, app.label),
                    )
                }
            } finally {
                setBusy(packageName, false)
            }
        }
    }

    /**
     * 卸载用确认弹窗之后的特权通道直接执行 `pm uninstall --user 0`（原 ACTION_DELETE
     * 在部分 ROM 上没有任何反馈）。命令成功后用 PackageManager 再确认包确实不存在，并清掉
     * 该包的防火墙规则镜像；随后重载应用列表，避免已卸载条目残留。
     */
    fun uninstallApp(app: AppInfo) {
        val packageName = app.packageName
        if (packageName in _state.value.busyPackages) return
        if (!_state.value.privileged) {
            _messages.tryEmit(context.getString(R.string.app_control_permission_required))
            return
        }
        if (FreezerOperations.isProtectedPackage(context, packageName)) {
            _messages.tryEmit(context.getString(R.string.app_control_protected_app))
            return
        }
        viewModelScope.launch {
            setBusy(packageName, true)
            try {
                val ok = withContext(Dispatchers.IO) {
                    val result = runCatching {
                        TaskManagerUtil.runShellCommandLine(
                            command = "pm uninstall --user 0 $packageName",
                            useRoot = PrivilegeGateway.isRootMode(),
                            timeoutMs = 20_000L,
                        )
                    }.getOrNull()
                    if (result == null) {
                        Log.w(TAG, "uninstall command threw for $packageName")
                        false
                    } else {
                        val removed = runCatching {
                            context.packageManager.getApplicationInfo(packageName, 0)
                        }.isFailure
                        if (!result.success || !removed) {
                            Log.w(
                                TAG,
                                "uninstall failed for $packageName exit=${result.exitCode} removed=$removed " +
                                    "output=${result.output.take(200)}",
                            )
                        }
                        result.success && removed
                    }
                }
                if (ok) {
                    withContext(Dispatchers.IO) {
                        runCatching { AppFirewallControl.forgetPackage(context, packageName) }
                    }
                    _state.update { current ->
                        current.copy(
                            networkApps = current.networkApps.filterNot { it.packageName == packageName },
                            appsByPackage = current.appsByPackage - packageName,
                            internetPackages = current.internetPackages - packageName,
                            blockedPackages = current.blockedPackages - packageName,
                            firewallRules = current.firewallRules.copy(
                                backgroundDataBlocked = current.firewallRules.backgroundDataBlocked - packageName,
                                allBackgroundBlocked = current.firewallRules.allBackgroundBlocked - packageName,
                                lanBlocked = current.firewallRules.lanBlocked - packageName,
                            ),
                            ram = current.ram.filterNot { it.packageName == packageName },
                            privacyApps = current.privacyApps.filterNot { it.app.packageName == packageName },
                            oldApps = null,
                            revision = current.revision + 1,
                        )
                    }
                    load(force = true)
                    _messages.tryEmit(
                        context.getString(R.string.app_control_toast_uninstalled, app.label),
                    )
                } else {
                    _messages.tryEmit(
                        context.getString(R.string.app_control_toast_action_failed, app.label),
                    )
                }
            } finally {
                setBusy(packageName, false)
            }
        }
    }

    fun refreshRam() {
        if (_state.value.ramLoading) return
        viewModelScope.launch {
            _state.update { it.copy(ramLoading = true, ramFailed = false) }
            val known = _state.value.appsByPackage.keys
            val result = withContext(Dispatchers.IO) {
                runCatching { AppSpaceScanner.scanRam(context, known) }.getOrNull()
            }
            _state.update {
                it.copy(
                    ramLoading = false,
                    ram = result?.entries.orEmpty(),
                    ramFailed = result == null || !result.available,
                    ramRssFallback = result?.usingRssFallback == true,
                )
            }
        }
    }

    fun refreshStorage() {
        if (_state.value.storageLoading) return
        viewModelScope.launch {
            _state.update { it.copy(storageLoading = true, storageFailed = false) }
            val apps = _state.value.appsByPackage.values.toList()
            val includeSystem = _state.value.storageIncludeSystem
            val result = withContext(Dispatchers.IO) {
                runCatching { AppSpaceScanner.scanStorage(context, apps, includeSystem) }.getOrNull()
            }
            _state.update {
                it.copy(
                    storageLoading = false,
                    storage = result,
                    storageFailed = result == null || !result.available,
                )
            }
        }
    }

    fun setStorageIncludeSystem(include: Boolean) {
        if (_state.value.storageIncludeSystem == include) return
        _state.update { it.copy(storageIncludeSystem = include, storage = null) }
        refreshStorage()
    }

    fun refreshTraffic(span: String = _state.value.trafficSpan) {
        if (_state.value.trafficLoading) return
        viewModelScope.launch {
            _state.update { it.copy(trafficLoading = true, trafficFailed = false, trafficSpan = span) }
            val apps = _state.value.appsByPackage.values.toList()
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { AppNetworkUsageScanner.scan(context, span, apps) }.getOrNull()
            }
            _state.update {
                it.copy(
                    trafficLoading = false,
                    traffic = snapshot,
                    trafficFailed = snapshot == null,
                )
            }
        }
    }

    fun refreshPrivacy() {
        if (_state.value.privacyLoading) return
        viewModelScope.launch {
            _state.update { it.copy(privacyLoading = true, privacyFailed = false) }
            val snapshot = _state.value
            val rules = snapshot.firewallRules
            val privileged = snapshot.privileged
            val blocked = snapshot.blockedPackages
            val rows = withContext(Dispatchers.IO) {
                runCatching {
                    snapshot.appsByPackage.values
                        .asSequence()
                        .filter { it.packageName != context.packageName }
                        .map { app ->
                            AppPrivacyRow(
                                app = app,
                                profile = AppPrivacyProfiler.profile(
                                    context = context,
                                    packageName = app.packageName,
                                    privilegeActive = privileged,
                                    rules = rules,
                                    internetBlocked = app.packageName in blocked,
                                ),
                            )
                        }
                        .sortedWith(compareBy<AppPrivacyRow> { it.profile.score }.thenBy { it.app.label.lowercase() })
                        .toList()
                }.getOrNull()
            }
            _state.update {
                it.copy(
                    privacyLoading = false,
                    privacyApps = rows.orEmpty(),
                    privacyFailed = rows == null,
                )
            }
        }
    }

    fun refreshOldApps() {
        if (_state.value.oldAppsLoading) return
        viewModelScope.launch {
            _state.update { it.copy(oldAppsLoading = true, oldAppsFailed = false) }
            val result = withContext(Dispatchers.IO) {
                runCatching { AppHygieneScanner.scan(context) }.getOrNull()
            }
            _state.update {
                it.copy(
                    oldAppsLoading = false,
                    oldApps = result,
                    oldAppsFailed = result == null,
                )
            }
        }
    }

    private fun load(force: Boolean) {
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val privileged = withContext(Dispatchers.IO) {
                runCatching { TaskManagerUtil.hasPrivilegedAccess() }.getOrDefault(false)
            }
            val launcherApps = withContext(Dispatchers.IO) {
                runCatching { appRepository.loadApps(force = force) }
            }.getOrNull()
            val allInstalled = withContext(Dispatchers.IO) {
                runCatching { appRepository.loadFreezerApps(force = force) }
            }.getOrNull()
            val previous = _state.value
            val appsForRules = launcherApps ?: previous.networkApps
            val baseInstalled = allInstalled ?: previous.appsByPackage.values.toList()
            val allAppsForPermission = (baseInstalled + appsForRules).associateBy { it.packageName }.values
            val internetPackages = withContext(Dispatchers.IO) {
                allAppsForPermission
                    .asSequence()
                    .filter { hasInternetPermission(it.packageName) }
                    .mapTo(mutableSetOf()) { it.packageName }
            }
            val homePackage = withContext(Dispatchers.IO) {
                runCatching {
                    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.resolveActivity(
                            intent,
                            PackageManager.ResolveInfoFlags.of(0L),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.resolveActivity(intent, 0)
                    }
                    resolved?.activityInfo?.packageName
                }.getOrNull()
            }
            val protectedPackages = buildSet {
                add(context.packageName)
                add("android")
                add("com.android.systemui")
                homePackage?.let(::add)
            }
            val networkApps = withContext(Dispatchers.IO) {
                appsForRules
                    .asSequence()
                    .filter { it.packageName in internetPackages }
                    .sortedWith(compareBy<AppInfo> { it.isSystem }.thenBy { it.pinyinKey })
                    .toList()
            }
            val appsByPackage = (baseInstalled + appsForRules).associateBy { it.packageName }
            val networkReady = privileged && AppNetworkControl.isSupported()
            val firewallRules = withContext(Dispatchers.IO) {
                runCatching { AppFirewallControl.readRules(context) }.getOrDefault(AppFirewallRules())
            }
            _state.update {
                it.copy(
                    loading = false,
                    privileged = privileged,
                    networkSupported = AppNetworkControl.isSupported(),
                    networkApps = networkApps,
                    appsByPackage = appsByPackage,
                    internetPackages = internetPackages,
                    protectedPackages = protectedPackages,
                    firewallRules = firewallRules,
                    backgroundDataSupported = AppFirewallControl.hasCellularCapability(context),
                    lanSupported = AppFirewallControl.isLanSupported(),
                    networkRulesLoading = networkReady,
                    networkRulesFailed = false,
                )
            }
            if (networkReady) {
                readNetworkRules()
            }
        }
    }

    private fun readNetworkRules() {
        val packages = _state.value.networkApps.map { it.packageName }
        viewModelScope.launch {
            _state.update { it.copy(networkRulesLoading = true, networkRulesFailed = false) }
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { AppNetworkControl.readBlockedPackages(packages) }
            }.getOrNull()
            if (snapshot == null || snapshot.failure != null) {
                Log.w(TAG, "read network rules failed: ${snapshot?.detail.orEmpty().take(240)}")
                _state.update { it.copy(networkRulesLoading = false, networkRulesFailed = true) }
            } else {
                if (snapshot.detail.isNotBlank()) Log.w(TAG, "read network rules partial: ${snapshot.detail}")
                _state.update {
                    it.copy(
                        networkRulesLoading = false,
                        networkRulesFailed = false,
                        blockedPackages = snapshot.blockedPackages,
                    )
                }
            }
        }
    }

    private fun hasInternetPermission(packageName: String): Boolean = runCatching {
        context.packageManager.checkPermission(
            Manifest.permission.INTERNET,
            packageName,
        ) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun setBusy(packageName: String, busy: Boolean) {
        _state.update { state ->
            val next = state.busyPackages.toMutableSet()
            if (busy) next += packageName else next -= packageName
            state.copy(busyPackages = next)
        }
    }

    private fun updateRuleSet(existing: Set<String>, packageName: String, blocked: Boolean): Set<String> =
        if (blocked) existing + packageName else existing - packageName

    private companion object {
        const val TAG = "AppControlCenterVM"
    }
}
