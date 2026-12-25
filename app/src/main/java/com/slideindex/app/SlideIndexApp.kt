package com.slideindex.app

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.clipboard.DragFileMirror
import com.slideindex.app.clipboard.monitor.ClipboardMonitorStartup
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.di.OtpAutoFillStatsInstaller
import com.slideindex.app.di.OtpRecordLimitsInstaller
import com.slideindex.app.di.OcrEnginePackMigrationStartup
import com.slideindex.app.di.OcrInstalledModelStartupVerifier
import com.slideindex.app.di.ModuleHookConfigSync
import com.slideindex.app.multitouch.MultiTouchGestureCoordinator
import com.slideindex.app.di.PrivilegeModeInitializer
import com.slideindex.app.freezer.FreezerLauncherHelper
import com.slideindex.app.fvgesture.FvGestureLibrary
import com.slideindex.app.di.ShizukuInitializer
import com.slideindex.app.nativeengine.NativeEnginePackCoordinator
import com.slideindex.app.todo.TodoLegacyActionMigration
import com.slideindex.app.nativeengine.NativeEngineRuntime
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.clipboardfloat.ClipboardFloatImeCoordinator
import com.slideindex.app.service.GestureToggleTileWarmup
import com.slideindex.app.service.HistoryFloatLifecycle
import com.slideindex.app.service.OverlayServiceLifecycle
import com.slideindex.app.util.HiddenApiBootstrap
import com.slideindex.app.util.AppProcess
import com.slideindex.app.util.AppLocaleApplier
import com.slideindex.app.util.ForegroundNotificationChannels
import com.slideindex.app.util.ServiceEnabledStore
import com.slideindex.app.settings.AppUiLanguage
import com.slideindex.app.settings.toThemeSpec
import com.slideindex.app.update.UpdateCheckScheduler
import com.slideindex.app.update.UpdatePreferencesStore
import com.slideindex.app.widget.WidgetPanelPage
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltAndroidApp
class SlideIndexApp : Application(), androidx.work.Configuration.Provider {
    /**
     * 进程级权限状态：放在 Application 而不是 Activity。
     *
     * 之前它是 `MainActivity` 的字段，旋转/配置变更重建 Activity 时会重新初始化为 false，
     * 首页的「待完成授权」红色卡片会先闪一下，等 `refreshPermissionState()` 回填后再消失。
     * 提到进程级后，重建复用同一份已授权状态。
     */
    val permissionStates = com.slideindex.app.ui.navigation.NavPermissionStates(
        overlayGranted = androidx.compose.runtime.mutableStateOf(false),
        notificationGranted = androidx.compose.runtime.mutableStateOf(true),
        usageAccessGranted = androidx.compose.runtime.mutableStateOf(false),
        shizukuGranted = androidx.compose.runtime.mutableStateOf(false),
        accessibilityGranted = androidx.compose.runtime.mutableStateOf(false),
        batteryOptimizationExempt = androidx.compose.runtime.mutableStateOf(false),
        writeSecureSettingsGranted = androidx.compose.runtime.mutableStateOf(false),
        notificationListenerEnabled = androidx.compose.runtime.mutableStateOf(false),
    )

    private companion object {
        /** 启动期重活延后时间，给前台服务 startForeground 留出窗口。 */
        const val STARTUP_HEAVY_TASK_DELAY_MS = 1_500L

        /**
         * 非默认进程延后初始化 Shizuku 的等待时间。
         *
         * 取 binder 会把主进程拉起来并让本进程依赖它，所以要等主进程稳定后再做
         * （覆盖安装后主进程启动慢、被 AMS 判成 attach 超时杀掉时，本进程会被连带杀掉）。
         */
        const val SHIZUKU_DEFERRED_START_DELAY_MS = 20_000L

        /**
         * 给 WorkManager 声明的 JobScheduler id 范围（lint: SpecifyJobSchedulerIdRange）。
         *
         * 本应用除了 WorkManager，还自己直接用 JobScheduler（[com.slideindex.app.service.OverlayWatchdogJobService]
         * 的 id 是 0x5101 = 20737，必须落在下面这个范围之外，否则两边编号可能撞车）。
         * WorkManager 默认范围是 [0, Int.MAX_VALUE]，等于"整段都可以用"，所以必须显式收窄；
         * 收窄后老的 WorkManager 任务仍落在新范围内（它们用的是很小的自增编号），不会被漏掉。
         */
        const val WORK_MANAGER_JOB_ID_MIN = 0
        const val WORK_MANAGER_JOB_ID_MAX = 20_000
    }

    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder()
            .setJobSchedulerJobIdRange(WORK_MANAGER_JOB_ID_MIN, WORK_MANAGER_JOB_ID_MAX)
            .build()

    @Inject lateinit var deps: AppDependencies
    @Inject lateinit var shizukuInitializer: ShizukuInitializer
    @Inject lateinit var privilegeModeInitializer: PrivilegeModeInitializer
    @Inject lateinit var otpAutoFillStatsInstaller: OtpAutoFillStatsInstaller
    @Inject lateinit var otpRecordLimitsInstaller: OtpRecordLimitsInstaller
    @Inject lateinit var ocrInstalledModelStartupVerifier: OcrInstalledModelStartupVerifier
    @Inject lateinit var nativeEnginePackCoordinator: NativeEnginePackCoordinator
    @Inject lateinit var todoLegacyActionMigration: TodoLegacyActionMigration
    @Inject lateinit var ocrEnginePackMigrationStartup: OcrEnginePackMigrationStartup
    @Inject lateinit var updatePreferencesStore: UpdatePreferencesStore
    @Inject lateinit var moduleHookConfigSync: ModuleHookConfigSync
    @Inject lateinit var multiTouchGestureCoordinator: MultiTouchGestureCoordinator
    @Inject lateinit var physicalKeyGestureCoordinator: com.slideindex.app.physicalkey.PhysicalKeyGestureCoordinator

    override fun attachBaseContext(base: Context) {
        // 先把上次的应用语言从 SharedPreferences 同步镜像读回来（只读一个键，不碰 DataStore），
        // 再包 Configuration——否则 API<33 上冷启动首帧会先用系统语言渲染一次再被 onCreate 纠正。
        AppLocaleApplier.primeFromContext(base)
        super.attachBaseContext(AppLocaleApplier.wrapContextIfNeeded(base))
        // §0.16.25：**故意不在这里写"预测性返回"flag**。
        // 试过在这里按"同步镜像"写入，但踩到两个坑：① 这一阶段 `Application` 还没 attach 完，
        // 用 `applicationContext` 会直接 NPE（启动即崩）；② 这个时点反射调
        // `setEnableOnBackInvokedCallback` 偶发 `NoSuchMethodException`，一旦按"失败=按 false 处理"
        // 就会把 flag 写成关，而窗口若在那一瞬间创建，反而**亲手制造**出"系统按 OnBackInvoked 派发、
        // 浮窗却只等注入按键"的不一致（正是闪退事故的成因）。
        // 现在的分工：flag 保持 manifest 的 `true`（= 系统走 OnBackInvoked），运行时由
        // MainActivity.applyPredictiveBackEnabled 按**真实设置快照**写入；而
        // OverlayViewBackHandler 一律按系统真实口径装路（见 PredictiveBackHelper.resolveAppBackDispatch），
        // 所以即使这次写入被 ROM 拦掉，两边也不会再对不上。
    }

    private val hookScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
    )

    private val themeIconChangeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            clearThemeIconCaches()
        }
    }

    private fun clearThemeIconCaches() {
        com.slideindex.app.ui.IconThemeRevision.bump()
        com.slideindex.app.ui.AppIconOverride.clear()
        com.slideindex.app.ui.link.linkAppIconCache.clear()
        com.slideindex.app.util.QuickLauncherIconResolver.clear()
        com.slideindex.app.util.PickerAppIconBitmap.clear()
        com.slideindex.app.util.GestureActionIconBitmap.evictAll()
        com.slideindex.app.widget.WidgetAppIconCache.clear()
        com.slideindex.app.overlay.ringlauncher.RingLauncherSlotIconBitmap.clear()
        refreshFogGlyphAfterThemeChange()
        val repository = com.slideindex.app.di.OverlayDependencyAccess
            .overlayDependencies(this)?.appRepository ?: return
        repository.clearIconCache()
        hookScope.launch { runCatching { repository.loadApps(force = true) } }
    }

    /** 系统深浅色 / ROM 主题广播后，用最新设置快照重算「雾」底板的图标线条色。 */
    private fun refreshFogGlyphAfterThemeChange() {
        if (!AppProcess.isMain) return
        hookScope.launch {
            runCatching {
                val snapshot = deps.settingsRepository.readFreshSnapshot()
                com.slideindex.app.ui.IconPlateModeState.fogGlyphArgb =
                    com.slideindex.app.ui.miuix.theme.resolveAppAccentArgb(
                        this@SlideIndexApp,
                        snapshot,
                    )
            }
        }
    }

    /**
     * 「雾」「霾」的线条色 = 主题强调色。它烘焙进位图，必须跟着主题设置走。
     *
     * 之前在各 HomeViewModel setter 里用 readSnapshot() 立刻刷新：那个缓存由独立 IO 协程更新，
     * 写完 DataStore 时可能还是旧值。这里订阅共享快照派生出的 overlaySettings，拿到新快照再刷新；
     * 系统深浅色切换不写设置，由 [refreshFogGlyphAfterThemeChange] 负责。
     */
    private fun startFogGlyphThemeSync() {
        deps.applicationScope.launch(Dispatchers.IO) {
            deps.settingsRepository.overlaySettings
                .map { overlay ->
                    val systemDark =
                        (resources.configuration.uiMode and
                            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                            android.content.res.Configuration.UI_MODE_NIGHT_YES
                    overlay.toThemeSpec(systemDark)
                }
                .distinctUntilChanged()
                .collect { spec ->
                    runCatching {
                        com.slideindex.app.ui.IconPlateModeState.fogGlyphArgb =
                            com.slideindex.app.ui.miuix.theme.resolveAppAccentArgb(
                                this@SlideIndexApp,
                                spec,
                            )
                    }
                }
        }
    }

    override fun onCreate() {
        super.onCreate()
        hookScope.launch { runCatching { todoLegacyActionMigration.run() } }
        com.slideindex.app.util.SelfAppForeground.install(this)
        val themeFilter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_CONFIGURATION_CHANGED)
            addAction("android.intent.action.THEME_CHANGED")
            addAction("miui.intent.action.THEME_CHANGED")
            addAction("com.meizu.intent.action.THEME_CHANGED")
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                themeIconChangeReceiver,
                themeFilter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }
        // 系统跨窗模糊会随省电模式/ROM 策略变化，而 isCrossWindowBlurEnabled 没有回调。
        // 这里只注册一个进程级监听：变化时 bump 一次（Compose 快照状态），让浮层在下次组合时
        // 重新求值，不必重启 App。（诊断见 OverlayBlurGate / LocalCrashHandler。）
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                object : android.content.BroadcastReceiver() {
                    override fun onReceive(
                        context: android.content.Context?,
                        intent: android.content.Intent?,
                    ) {
                        com.slideindex.app.overlay.OverlayBlurGate.bumpSystemBlurRevision()
                    }
                },
                android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        // perf 包已下沉到 :core:common，构建标记由这里注入。
        com.slideindex.app.perf.PerfBuildFlags.debugBuild = com.slideindex.app.BuildConfig.DEBUG
        com.slideindex.app.perf.PerfBuildFlags.appVersionName = com.slideindex.app.BuildConfig.VERSION_NAME
        com.slideindex.app.perf.PerfBuildFlags.appVersionCode = com.slideindex.app.BuildConfig.VERSION_CODE
        // 调试出口（仅 debug 包）：一条广播把 EdgeDiag 落盘，详见 DebugDiagDump。
        com.slideindex.app.diagnostic.DebugDiagDump.register(this)
        // 渠道必须先于任何 startForeground 存在：AMS 在 ServiceRecord.postNotification() 里
        // 查不到渠道就直接 killMisbehavingService()（Bad notification for startForeground），
        // 而这个判定发生在 AMS 的 handler 线程，服务侧 try/catch 抓不住。
        // 这里在进程最早期、任何 Service 被拉起之前幂等预建一遍。
        ForegroundNotificationChannels.preCreatePersistentChannels(this)
        // 抢在首帧之前把常驻服务前台化：覆盖安装后 AMS 会立刻重启 OverlayService 并要求
        // 5 秒内 startForeground()，而这段时间主线程正被首帧/图标装载占着，排在后面就会撞超时。
        // 详见 OverlayServiceLifecycle.warmStartEarly。
        if (AppProcess.isMain) {
            com.slideindex.app.service.OverlayServiceLifecycle.warmStartEarly(this)
        }
        // TaskManagerUtil 只是"存一下 app context"，不做任何跨进程动作，必须在每个进程一开始就喂上。
        // 它此前只被 ShizukuInitializer 顺带初始化，而 :overlay 侧的 Shizuku 初始化现在是"延后且
        // 主进程活着才做"——只要没走到那一步，:overlay 里所有特权调用都会抛
        // "TaskManagerUtil.initialize() must be called before use"：任务切换器空、小窗动作失效
        // （真机 01:01 日志）。惰性化只该针对"取 Shizuku binder"，不该连这个纯赋值初始化一起拖。
        com.slideindex.app.util.TaskManagerUtil.initialize(this)
        // 分身枚举（clone profile / 999）需要 LauncherApps + UserManager：只在这里喂一次 context。
        // 搜索列表的分身条目由 app 侧注入，feature 模块的 AppRepository 不认识 CloneAppsIndex。
        com.slideindex.app.overlay.CloneAppsIndex.initialize(this)
        com.slideindex.app.service.ForegroundTargetTracker.initialize(this)
        deps.appRepository.installCloneAppProvider(
            com.slideindex.app.data.CloneAppProvider { base ->
                com.slideindex.app.overlay.CloneAppsIndex.searchEntries(base)
            }
        )
        // Shizuku 的 binder 只会投递给声明了 ShizukuProvider 的进程（这里是默认进程）。
        // 注意 enableMultiProcessSupport(flag) 的 flag 含义是"**当前进程**是不是 provider 进程"，
        // 传 true 会被 Shizuku 当成 provider 进程，紧接着的 requestBinderForNonProviderProcess 会直接 return。
        //
        // 历史上这里还给非主进程准备过"向主进程请求 binder"的通道：那会让本进程依赖主进程里的
        // provider，覆盖安装后主进程启动慢、被 AMS 判成 attach 超时杀掉时，本进程会被连带杀掉
        // （表现为"装完悬浮球半天不出来"）。`:overlay` 合并回默认进程后已经没有任何进程需要它，
        // 所以那条通道整个删掉了，这里只保留默认进程的 provider 声明。
        runCatching {
            if (AppProcess.isMain) {
                rikka.shizuku.ShizukuProvider.enableMultiProcessSupport(true)
            }
        }
        // 所有进程共有：崩溃记录 + Hidden API 放行 + 引擎运行时接入。
        com.slideindex.app.util.LocalCrashHandler.install(this)
        HiddenApiBootstrap.install()
        NativeEngineRuntime.coordinator = nativeEnginePackCoordinator
        NativeEngineRuntime.onOcrEnginePackInvalidated = {
            OcrDependencyAccess.inferenceService(this)?.invalidateEngineBlocking()
        }
        // 浮层宿主的失联诊断：overlay-host 模块不认识 :app 的诊断日志，这里把两者接起来。
        com.slideindex.app.overlay.OverlayHostLease.onHostLost = { message ->
            com.slideindex.app.diagnostic.EdgeDiag.logStack("host", message)
        }
        // overlay-host 选窗口类型时要知道"无障碍服务是否启用"和它的宿主 context。
        com.slideindex.app.overlay.OverlayHostRuntime.isAccessibilityServiceEnabled = { ctx ->
            com.slideindex.app.util.PermissionHelper.isAccessibilityServiceEnabled(ctx)
        }
        // 权限工具（已下沉到 :core:overlay-host）要用服务类拼 ComponentName。
        com.slideindex.app.overlay.OverlayHostRuntime.accessibilityServiceClass =
            com.slideindex.app.service.SlideIndexAccessibilityService::class.java
        // 浮层 Compose 的透明主题与应用内语言：资源 id 与 locale 包装器都在 :app，注入给模块。
        com.slideindex.app.overlay.OverlayHostRuntime.overlayThemeResId =
            com.slideindex.app.R.style.Theme_SlideIndex_Transparent
        com.slideindex.app.overlay.OverlayHostRuntime.wrapOverlayLocale = { ctx ->
            com.slideindex.app.util.AppLocaleApplier.wrapOverlayContext(ctx)
        }
        // 全局模糊开关：模块里的 rememberOverlayBlurEnabled() 从这里取流。
        com.slideindex.app.overlay.OverlayHostRuntime.overlayBlurEnabledFlow = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository
                ?.settings
                ?.let { flow -> flow.map { it.overlayBlurEnabled } }
        }
        // 全局材质规范响应式流
        com.slideindex.app.overlay.OverlayHostRuntime.overlayMaterialSpecFlow = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository
                ?.settings
                ?.let { flow ->
                    flow.map {
                        com.slideindex.app.overlay.OverlayMaterialSpec(
                            blurEnabled = it.overlayBlurEnabled,
                            shadowEnabled = it.overlayShadowEnabled,
                            showShortcutBadge = it.showShortcutBadge,
                            showToggleStateDots = it.showToggleStateDots,
                            showToggleStateToast = it.showToggleStateToast,
                            expandPanelCentered = it.expandPanelCentered,
                            expandPanelBottomMarginDp = it.expandPanelBottomMarginDp,
                            blurRadiusDp = it.overlayBlurRadiusDp,
                            opacityPercent = it.overlayOpacityPercent,
                            cornerRadiusDp = it.overlayCornerRadiusDp,
                            borderShimmerPercent = it.overlayBorderShimmerPercent,
                            advancedShimmerEnabled = it.overlayAdvancedShimmerEnabled,
                            borderHighlightPercent = it.overlayBorderHighlightPercent,
                            radialGlossPercent = it.overlayRadialGlossPercent,
                            verticalGlossPercent = it.overlayVerticalGlossPercent,
                            backdropBlurEnabled = it.backdropBlurEnabled,
                            backdropBlurRadiusDp = it.backdropBlurRadiusDp,
                            backdropDimPercent = it.backdropDimPercent,
                            searchPanelBlurModeId = it.searchPanelBlurModeId,
                            expandPanelBlurModeId = it.expandPanelBlurModeId,
                            pickResultBlurModeId = it.pickResultBlurModeId,
                            widgetPanelBlurModeId = it.widgetPanelBlurModeId,
                        )
                    }
                }
        }
        // 读取此刻的材质规范快照
        com.slideindex.app.overlay.OverlayHostRuntime.currentOverlayMaterialSpec = { ctx ->
            val settings = com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository
                ?.readSnapshot()
            if (settings != null) {
                com.slideindex.app.overlay.OverlayMaterialSpec(
                    blurEnabled = settings.overlayBlurEnabled,
                    shadowEnabled = settings.overlayShadowEnabled,
                    showShortcutBadge = settings.showShortcutBadge,
                    showToggleStateDots = settings.showToggleStateDots,
                    showToggleStateToast = settings.showToggleStateToast,
                    expandPanelCentered = settings.expandPanelCentered,
                    expandPanelBottomMarginDp = settings.expandPanelBottomMarginDp,
                    blurRadiusDp = settings.overlayBlurRadiusDp,
                    opacityPercent = settings.overlayOpacityPercent,
                    cornerRadiusDp = settings.overlayCornerRadiusDp,
                    borderShimmerPercent = settings.overlayBorderShimmerPercent,
                    advancedShimmerEnabled = settings.overlayAdvancedShimmerEnabled,
                    borderHighlightPercent = settings.overlayBorderHighlightPercent,
                    radialGlossPercent = settings.overlayRadialGlossPercent,
                    verticalGlossPercent = settings.overlayVerticalGlossPercent,
                    backdropBlurEnabled = settings.backdropBlurEnabled,
                    backdropBlurRadiusDp = settings.backdropBlurRadiusDp,
                    backdropDimPercent = settings.backdropDimPercent,
                    searchPanelBlurModeId = settings.searchPanelBlurModeId,
                    expandPanelBlurModeId = settings.expandPanelBlurModeId,
                    pickResultBlurModeId = settings.pickResultBlurModeId,
                    widgetPanelBlurModeId = settings.widgetPanelBlurModeId,
                )
            } else {
                com.slideindex.app.overlay.OverlayMaterialSpec.DEFAULT
            }
        }
        // 跨模块只读热点状态端口：让面板层也能通过特权服务（root / Shizuku）读取热点状态。
        com.slideindex.app.overlay.HotspotStatePort.attach {
            com.slideindex.app.util.QuickToolsHelper.readHotspotEnabled()
        }
        // 浮层内容主题包装：模块里的 OverlayToastWindow 等用它套 Miuix 主题。
        com.slideindex.app.overlay.OverlayHostRuntime.themeWrapper =
            object : com.slideindex.app.overlay.OverlayThemeWrapper {
                @androidx.compose.runtime.Composable
                override fun wrap(content: @androidx.compose.runtime.Composable () -> Unit) {
                    com.slideindex.app.ui.theme.OverlayAwareModuleTheme { content() }
                }
            }
        // 主题层已下沉到 :feature:settings，设置流由这里注入。
        com.slideindex.app.settings.SettingsFlowHolder.provider = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository
                ?.settings
        }
        // 诊断（EdgeDiag 已下沉到 :core:overlay-host）：服务状态与模块回执由这里注入。`n        com.slideindex.app.overlay.OverlayHostRuntime.diagnosticsInfo = {`n            com.slideindex.app.overlay.OverlayHostRuntime.DiagnosticsInfo(`n                serviceConnected = com.slideindex.app.service.SlideIndexAccessibilityService.isConnected(),`n                overlayReady = com.slideindex.app.service.SlideIndexAccessibilityService.isOverlayReady(),`n                foregroundPackage = com.slideindex.app.service.SlideIndexAccessibilityService.currentForegroundPackageName(),`n            )`n        }`n        com.slideindex.app.overlay.OverlayHostRuntime.moduleBridgeText = { ctx ->`n            runCatching {`n                val snapshot = com.slideindex.app.xposed.bridge.ModuleBridgeStatusStore.read(ctx)`n                val ageSeconds = (System.currentTimeMillis() - snapshot.updatedAtMs) / 1000L`n                "active=${snapshot.active} state=${snapshot.state.ifBlank { "-" }} " +`n                    "detail=${snapshot.detail.ifBlank { "-" }} (${ageSeconds}s 前回执)"`n            }.getOrDefault("-")`n        }`n        // 面板模块（:feature:overlay-panels）要的特权/任务/小窗/图标能力，全部回调注入。
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.accessibilityService = {
            com.slideindex.app.service.SlideIndexAccessibilityService.accessibilityInstance()
        }
        // 面板（应用切换器里的分身卡等）也要能执行手势动作；与悬浮球/圆环共用同一套 ActionExecutor。
        val panelGestureExecutor = com.slideindex.app.gesture.ActionExecutor(
            context = this,
            appRepository = deps.appRepository,
            onShellCommandsPersist = { commands ->
                deps.applicationScope.launch {
                    deps.settingsRepository.setShellCommands(commands)
                }
            },
        )
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionRunner =
            object : com.slideindex.app.overlay.panels.GestureActionRunner {
                override fun run(
                    action: com.slideindex.app.gesture.GestureAction,
                    settings: com.slideindex.app.settings.AppSettings,
                    longPressArmed: Boolean,
                    anchorRawX: Float?,
                    anchorRawY: Float?,
                    panelSide: com.slideindex.app.overlay.PanelSide?,
                ) {
                    panelGestureExecutor.execute(
                        action = action,
                        settings = settings,
                        longPressArmed = longPressArmed,
                        anchorRawX = anchorRawX,
                        anchorRawY = anchorRawY,
                        panelSide = panelSide,
                    )
                }
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.recentTaskIdentifiers = {
            runCatching {
                com.slideindex.app.util.TaskManagerUtil.refreshRecentTasks().map { it.identifier }
            }.getOrNull()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchFreeWindow = { ctx, pkg, settings, onEnd ->
            com.slideindex.app.util.TaskSwitcherMenuActions.launchFreeWindow(
                context = ctx,
                packageName = pkg,
                settings = settings,
                onSessionEnd = onEnd,
            )
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconOverrideBitmap = { ctx, pkg, size ->
            com.slideindex.app.ui.AppIconOverride.bitmap(ctx, pkg, size)
        }
        // 搜索面板的宿主能力整体注入（见 SearchPanelDependencies）：20 个槽位收敛成一个对象。
        val searchPanelDepsImpl = com.slideindex.app.overlay.searchpanel.SearchPanelDependencies()
        com.slideindex.app.overlay.searchpanel.SearchPanelDependencyProvider.current = searchPanelDepsImpl
        // 搜索面板「库（动作与组件）」：动作中文名与执行入口都在本模块，面板只负责渲染。
        searchPanelDepsImpl.searchLibraryEntries = { ctx, query ->
            runCatching {
                val normalized = query.trim().lowercase()
                if (normalized.isEmpty()) return@runCatching emptyList()
                val aliases = com.slideindex.app.settings.SearchLibraryPrefs.aliases(ctx)
                val hidden = com.slideindex.app.settings.SearchLibraryPrefs.hiddenKeys(ctx)
                val opensConfig = com.slideindex.app.settings.SearchLibraryPrefs.opensConfigKeys(ctx)
                fun scoreOf(texts: List<String>): com.slideindex.app.ui.searchlibrary.SearchLibraryMatch.Hit? =
                    com.slideindex.app.ui.searchlibrary.SearchLibraryMatch.score(normalized, texts)

                val hits = mutableListOf<Pair<com.slideindex.app.overlay.searchpanel.SearchPanelLibraryEntry, com.slideindex.app.ui.searchlibrary.SearchLibraryMatch.Hit>>()
                // 内置动作
                com.slideindex.app.ui.searchlibrary.SearchLibraryActions.build(ctx).forEach { item ->
                    if (com.slideindex.app.settings.SearchLibraryPrefs.isHidden(ctx, com.slideindex.app.settings.SearchLibraryPrefs.actionKey(item.type))) return@forEach
                    val alias = aliases[com.slideindex.app.settings.SearchLibraryPrefs.actionKey(item.type)].orEmpty()
                    // 设过别名 = 只匹配别名；否则原名 + 全拼 + 首字母 + 口语同义词
                    val texts = if (alias.isNotBlank()) {
                        // 别名同样支持全拼 / 首字母：别名「火山」→ hs / huoshan
                        listOf(
                            alias.lowercase(),
                            com.slideindex.app.util.PinyinHelper.sortKey(alias).lowercase(),
                            com.slideindex.app.util.PinyinHelper.initialKey(alias).lowercase(),
                        )
                    } else {
                        buildList {
                            add(item.label.lowercase())
                            add(com.slideindex.app.util.PinyinHelper.sortKey(item.label).lowercase())
                            add(com.slideindex.app.util.PinyinHelper.initialKey(item.label).lowercase())
                            com.slideindex.app.ui.searchlibrary.SearchLibrarySynonyms
                                .keywords(item.type)
                                .forEach { add(it.lowercase()) }
                        }
                    }
                    val score = scoreOf(texts) ?: return@forEach
                    hits += com.slideindex.app.overlay.searchpanel.SearchPanelLibraryEntry(
                        key = "action:${item.type.name}",
                        title = item.label,
                        subtitle = alias,
                        opensConfig = item.needsConfig && (com.slideindex.app.settings.SearchLibraryPrefs.actionKey(item.type) in opensConfig),
                    ) to score
                }
                // 组合动作库（默认打开编辑 → opensConfig = true）
                com.slideindex.app.ui.composite.CompositeActionPresetStore.load(ctx).forEach { preset ->
                    val key = "composite:${preset.id}"
                    if (com.slideindex.app.settings.SearchLibraryPrefs.isHidden(ctx, key)) return@forEach
                    val alias = aliases[key].orEmpty()
                    val texts = if (alias.isNotBlank()) {
                        listOf(
                            alias.lowercase(),
                            com.slideindex.app.util.PinyinHelper.sortKey(alias).lowercase(),
                            com.slideindex.app.util.PinyinHelper.initialKey(alias).lowercase(),
                        )
                    } else {
                        listOf(
                            preset.name.lowercase(),
                            com.slideindex.app.util.PinyinHelper.sortKey(preset.name).lowercase(),
                            com.slideindex.app.util.PinyinHelper.initialKey(preset.name).lowercase(),
                        )
                    }
                    val score = scoreOf(texts) ?: return@forEach
                    hits += com.slideindex.app.overlay.searchpanel.SearchPanelLibraryEntry(
                        key = key,
                        title = preset.name,
                        subtitle = alias,
                        opensConfig = false,
                    ) to score
                }
                // 手势宏（默认打开编辑 → opensConfig = true）
                com.slideindex.app.macro.MacroStore.all(ctx).forEach { macro ->
                    val key = "macro:${macro.id}"
                    if (com.slideindex.app.settings.SearchLibraryPrefs.isHidden(ctx, key)) return@forEach
                    val name = macro.name.ifBlank { macro.id }
                    val alias = aliases[key].orEmpty()
                    val texts = if (alias.isNotBlank()) {
                        listOf(
                            alias.lowercase(),
                            com.slideindex.app.util.PinyinHelper.sortKey(alias).lowercase(),
                            com.slideindex.app.util.PinyinHelper.initialKey(alias).lowercase(),
                        )
                    } else {
                        listOf(
                            name.lowercase(),
                            com.slideindex.app.util.PinyinHelper.sortKey(name).lowercase(),
                            com.slideindex.app.util.PinyinHelper.initialKey(name).lowercase(),
                        )
                    }
                    val score = scoreOf(texts) ?: return@forEach
                    hits += com.slideindex.app.overlay.searchpanel.SearchPanelLibraryEntry(
                        key = key,
                        title = name,
                        subtitle = alias,
                        opensConfig = com.slideindex.app.settings.SearchLibraryPrefs.opensConfig(ctx, key),
                    ) to score
                }
                // 微件组件（T9 启动器 / 热点资讯 / 通知聚合 / 剪贴板 / 运行情况 / 以图搜图 / AI 翻译）
                com.slideindex.app.widget.component.BuiltinComponentCatalog.ALL.forEach { spec ->
                    val key = "component:${spec.type}"
                    if (com.slideindex.app.settings.SearchLibraryPrefs.isHidden(ctx, key)) return@forEach
                    val title = ctx.getString(spec.titleRes)
                    val alias = aliases[key].orEmpty()
                    val score = scoreOf(
                        if (alias.isNotBlank()) {
                            listOf(
                                alias.lowercase(),
                                com.slideindex.app.util.PinyinHelper.sortKey(alias).lowercase(),
                                com.slideindex.app.util.PinyinHelper.initialKey(alias).lowercase(),
                            )
                        } else {
                            // 组件说明不参与搜索（太长，容易误命中）
                            listOf(
                                title.lowercase(),
                                com.slideindex.app.util.PinyinHelper.sortKey(title).lowercase(),
                                com.slideindex.app.util.PinyinHelper.initialKey(title).lowercase(),
                            )
                        },
                    ) ?: return@forEach
                    hits += com.slideindex.app.overlay.searchpanel.SearchPanelLibraryEntry(
                        key = key,
                        title = title,
                        subtitle = alias.ifBlank { ctx.getString(spec.subtitleRes) },
                        opensConfig = com.slideindex.app.settings.SearchLibraryPrefs.opensConfig(ctx, key),
                    ) to score
                }
                hits.sortedWith(
                    compareBy(
                        { it.second },
                        // 同名时优先保留组件 / 组合 / 宏，其次才是动作目录展开的条目
                        { if (it.first.key.startsWith("action:")) 1 else 0 },
                        { it.first.title },
                    ),
                )
                    // 兜底去重：动作目录里有可能与组件同名（例如「热点资讯」）
                    .distinctBy { it.first.title }
                    .take(8)
                    .map { it.first }
            }.getOrDefault(emptyList())
        }
        searchPanelDepsImpl.searchLibraryRun = { ctx, key ->
            if (key.startsWith("component:")) {
                // 浮层组件（尤其剪贴板）在服务 context 下窗口拿不到焦点，改用 Activity 中转执行
                runCatching {
                    ctx.startActivity(
                        com.slideindex.app.service.SearchLibraryConfigTrampolineActivity.createRunIntent(
                            ctx,
                            com.slideindex.app.gesture.GestureAction.FloatComponent(
                                key.removePrefix("component:"),
                            ),
                        ),
                    )
                }
            } else {
                val action = when {
                    key.startsWith("action:") ->
                        com.slideindex.app.ui.searchlibrary.SearchLibraryActions.build(ctx)
                            .firstOrNull { "action:${it.type.name}" == key }?.action
                    key.startsWith("composite:") ->
                        com.slideindex.app.gesture.GestureAction.CompositeRef(key.removePrefix("composite:"))
                    key.startsWith("macro:") ->
                        com.slideindex.app.gesture.GestureAction.RunMacro(key.removePrefix("macro:"))
                    else -> null
                }
                if (action != null) {
                    com.slideindex.app.gesture.ActionInvocation.invoke(
                        ctx,
                        action,
                        deps.settingsRepository.readSnapshot(),
                    )
                }
            }
        }
        searchPanelDepsImpl.searchLibraryOpenConfig = { ctx, key ->
            // 返回 true = 已接管（打开了配置页）；false = 交给调用方立即执行。
            val wantsConfig = com.slideindex.app.settings.SearchLibraryPrefs.opensConfig(ctx, key)
            when {
                !wantsConfig -> false
                key.startsWith("component:") -> {
                    // 每个组件有自己的详情/配置页（BuiltinComponentDetail）
                    runCatching {
                        ctx.startActivity(
                            com.slideindex.app.service.SearchLibraryConfigTrampolineActivity
                                .createComponentDetailIntent(ctx, key.removePrefix("component:")),
                        )
                    }.isSuccess
                }
                key.startsWith("composite:") -> false
                key.startsWith("macro:") -> {
                    // 组合动作 / 手势宏没有独立编辑 Activity：落到对应动作详情页，
                    // 页面里的「打开配置」再进库/宏编辑器。
                    val type = if (key.startsWith("composite:")) "COMPOSITE" else "RUN_MACRO"
                    runCatching {
                        ctx.startActivity(
                            com.slideindex.app.service.SearchLibraryConfigTrampolineActivity
                                .createForcePageIntent(ctx, type),
                        )
                    }.isSuccess
                }
                else -> {
                    val item = com.slideindex.app.ui.searchlibrary.SearchLibraryActions.build(ctx)
                        .firstOrNull { "action:${it.type.name}" == key }
                    val action = item?.action
                    if (action == null || !item.needsConfig) {
                        false
                    } else {
                        runCatching {
                            ctx.startActivity(
                                com.slideindex.app.service.SearchLibraryConfigTrampolineActivity
                                    .createIntent(ctx, action),
                            )
                        }.isSuccess
                    }
                }
            }
        }
        searchPanelDepsImpl.setSearchPanelShowEngines = { _, enabled ->
            deps.settingsRepository.setSearchPanelShowEngines(enabled)
        }
        searchPanelDepsImpl.pinnedActionLabel = { ctx, action ->
            runCatching {
                com.slideindex.app.ui.gesturepicker.gestureActionLabelText(ctx, action)
            }.getOrDefault(action.type.name)
        }
        searchPanelDepsImpl.runPinnedAction = { ctx, action, longPressArmed ->
            if (action is com.slideindex.app.gesture.GestureAction.FloatComponent) {
                runCatching {
                    ctx.startActivity(
                        com.slideindex.app.service.SearchLibraryConfigTrampolineActivity
                            .createRunIntent(ctx, action),
                    )
                }
            } else {
                com.slideindex.app.gesture.ActionInvocation.invoke(
                    ctx,
                    action,
                    deps.settingsRepository.readSnapshot(),
                    longPressArmed = longPressArmed,
                )
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.dispatchTapAsync = { x, y, onFinished ->
            com.slideindex.app.util.InputTapUtil.dispatchTapAsync(x, y, onFinished = onFinished)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.cornerSlotPickIntent = { ctx, corner, slotIndex ->
            com.slideindex.app.service.CornerGestureSlotPickTrampolineActivity
                .createIntent(ctx, corner, slotIndex)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.suppressTrigger = { settings: com.slideindex.app.settings.AppSettings, ctx: Context, cornerWheel: Boolean ->
            com.slideindex.app.util.OverlaySuppression.shouldSuppress(
                settings = settings,
                context = ctx,
                foregroundPackage = com.slideindex.app.service.OverlayService.foregroundPackage,
                scope = if (cornerWheel) com.slideindex.app.util.OverlaySuppressionScope.CORNER_WHEEL else com.slideindex.app.util.OverlaySuppressionScope.TRIGGER,
            )
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.dismissStashPanel = {
            com.slideindex.app.overlay.FloatBallStashPanel.dismiss()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.enterFreeMoveMode = {
            com.slideindex.app.overlay.FloatBallOverlay.enterFreeMoveMode()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.hideChromeForRingLauncher = {
            com.slideindex.app.overlay.FloatBallOverlay.hideChromeForRingLauncher()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.restoreChromeAfterRingLauncher = {
            com.slideindex.app.overlay.FloatBallOverlay.restoreChromeAfterRingLauncher()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.suppressTouchHostsForActiveLauncherOverlay = {
            com.slideindex.app.overlay.FloatBallOverlay.suppressTouchHostsForActiveLauncherOverlay()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.layoutDensityHint = { settings ->
            // 只交密度提示：屏宽由圆环按当前方向自己算，钩子没有口子能塞进假宽度。
            // 拿不到（球窗没建起来）就是 null，圆环退回真实屏幕度量。
            com.slideindex.app.overlay.FloatBallOverlay.ballDensityHint(settings)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.registerScreenOffDismiss = { ctx, onScreenOff ->
            val receiver = com.slideindex.app.overlay.ScreenOffDismissReceiver(onScreenOff)
            receiver.register(ctx)
            val unregister: () -> Unit = { receiver.unregister() }
            unregister
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.onContentPanelShown = {
            com.slideindex.app.overlay.compositor.OverlaySceneController.onContentPanelShown()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.onContentPanelHidden = {
            com.slideindex.app.overlay.compositor.OverlaySceneController.onContentPanelHidden()
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.scheduleChromeAbovePanels = { delayMs ->
            com.slideindex.app.overlay.FloatBallOverlay.scheduleChromeAbovePanels(delayMs = delayMs)
        }
        com.slideindex.app.overlay.panels.PanelFloatBallHooks.isShowing = {
            com.slideindex.app.overlay.FloatBallOverlay.isShowing
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.appDependenciesWrapper =
            object : com.slideindex.app.overlay.panels.PanelComposeWrapper {
                @androidx.compose.runtime.Composable
                override fun content(inner: @androidx.compose.runtime.Composable () -> Unit) {
                    val deps = dagger.hilt.android.EntryPointAccessors.fromApplication(
                        this@SlideIndexApp,
                        com.slideindex.app.di.AppGraphEntryPoint::class.java,
                    ).dependencies()
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.slideindex.app.ui.compose.LocalAppDependencies provides deps,
                    ) {
                        inner()
                    }
                }
            }
        com.slideindex.app.overlay.volumepanel.PanelSlotPickerHook.picker =
            com.slideindex.app.overlay.volumepanel.PanelSlotPicker { request ->
                val context = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.runtime.LaunchedEffect(request) {
                    context.startActivity(
                        com.slideindex.app.service.ExpandPanelSlotEditActivity.createIntent(
                            context = context,
                            slotIndex = request.slotIndex,
                            current = request.current,
                        ),
                    )
                    com.slideindex.app.overlay.volumepanel.VolumePanelOverlayWindow.dismiss()
                }
            }
        com.slideindex.app.overlay.pickresult.PickResultHostAccess.host =
            object : com.slideindex.app.overlay.pickresult.PickResultHost {
                override fun show(
                    context: android.content.Context,
                    anchorX: Float,
                    anchorY: Float,
                    result: com.slideindex.app.overlay.FloatBallPickResult,
                    textMode: com.slideindex.app.overlay.pickresult.PickResultTextMode,
                ) {
                    com.slideindex.app.overlay.FloatBallPickResultPanel.showResult(
                        context = context,
                        anchorX = anchorX,
                        anchorY = anchorY,
                        result = result,
                        initialTextMode = textMode,
                    )
                }

                override fun showToken(): Int =
                    com.slideindex.app.overlay.FloatBallPickResultPanel.showToken

                override fun isStillShowing(token: Int): Boolean =
                    com.slideindex.app.overlay.FloatBallPickResultPanel.isStillShowing(token)

                override fun updateBarcodeResults(
                    results: List<com.slideindex.app.barcode.BarcodeScanResult>,
                    token: Int,
                ) {
                    com.slideindex.app.overlay.FloatBallPickResultPanel
                        .updateBarcodeResults(results, token)
                }

                override fun updateOcrText(
                    text: String,
                    switchToOcr: Boolean,
                    textMode: com.slideindex.app.overlay.pickresult.PickResultTextMode,
                ) {
                    com.slideindex.app.overlay.FloatBallPickResultPanel.updateOcrText(
                        ocrText = text,
                        switchToOcr = switchToOcr,
                        initialTextMode = textMode,
                    )
                }

                override fun finishOcrPending() {
                    com.slideindex.app.overlay.FloatBallPickResultPanel.finishOcrPending()
                }

                override fun showOcrError(context: android.content.Context, reason: String) {
                    com.slideindex.app.overlay.FloatBallPickResultPanel.showOcrError(context, reason)
                }
            }
        com.slideindex.app.shell.ShellRuntimeHooks.stringResolver = { ctx, name ->
            val id = ctx.resources.getIdentifier(name, "string", ctx.packageName)
            if (id == 0) null else ctx.getString(id)
        }
        com.slideindex.app.shell.ShellRuntimeHooks.rootModeProvider = {
            com.slideindex.app.privilege.PrivilegeGateway.isRootMode()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.suppressChromeForCapture = {
            com.slideindex.app.overlay.FloatingPointerOverlayWindow.suppressForScreenshotCapture()
            com.slideindex.app.overlay.FloatBallOverlay.suppressForScreenshotCapture()
            com.slideindex.app.service.SlideIndexAccessibilityService.suppressEdgeChromeForCapture()
            // 贴边收纳把手是 HistoryFloatService 的常驻窗，漏了它冻结帧里就会多一条把手。
            com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility.suppress()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.restoreChromeAfterCapture = {
            com.slideindex.app.service.SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture()
            com.slideindex.app.overlay.FloatBallOverlay.restoreAfterScreenshotCapture()
            com.slideindex.app.overlay.FloatingPointerOverlayWindow.restoreAfterScreenshotCapture()
            com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility.restore()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsFlow = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository?.settings
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.overlayHostContext = {
            com.slideindex.app.di.OverlayDependencyAccess.overlayHostContext()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsRepository = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)?.settingsRepository
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.refreshRecentTasks = { repo, onDone ->
            com.slideindex.app.tasks.TaskSwitcherRepository.refreshAsync(repo) { entries ->
                onDone(entries)
            }
        }
        com.slideindex.app.overlay.searchpanel.SearchPanelContentAccess.content =
            object : com.slideindex.app.overlay.searchpanel.SearchPanelContent {
                @androidx.compose.runtime.Composable
                override fun content(
                    visibilityState: androidx.compose.animation.core.MutableTransitionState<Boolean>,
                    onDismiss: () -> Unit,
                ) {
                    com.slideindex.app.overlay.searchpanel.SearchPanelScreen(
                        visibilityState = visibilityState,
                        onDismiss = onDismiss,
                    )
                }
            }
        searchPanelDepsImpl.pickerIconBitmap = { ctx: android.content.Context, pkg: String ->
            com.slideindex.app.util.PickerAppIconBitmap.load(ctx, pkg)
        }
        searchPanelDepsImpl.peekPickerIconBitmap = { pkg: String ->
            com.slideindex.app.util.PickerAppIconBitmap.peek(pkg)
        }
        searchPanelDepsImpl.freezerStateOfApp = { ctx, app ->
            com.slideindex.app.freezer.FreezerOperations.stateOf(ctx, app)
        }
        searchPanelDepsImpl.launchAppFromSearch = { ctx, app, fullscreen ->
            com.slideindex.app.freezer.FreezerOperations.launchAndRestore(
                ctx,
                dagger.hilt.android.EntryPointAccessors.fromApplication(
                    this@SlideIndexApp,
                    com.slideindex.app.di.AppGraphEntryPoint::class.java,
                ).dependencies().appRepository,
                this@SlideIndexApp.deps.settingsRepository.readSnapshot(),
                app,
                fullscreen,
            )
        }
        searchPanelDepsImpl.isAppFrozen = { ctx, app ->
            com.slideindex.app.freezer.FreezerOperations.isFrozen(ctx, app)
        }
        searchPanelDepsImpl.setAppFrozen = { ctx, app, frozen ->
            com.slideindex.app.freezer.FreezerOperations.setFrozen(ctx, app, frozen)
        }
        searchPanelDepsImpl.isAppPaused = { ctx, app ->
            com.slideindex.app.freezer.FreezerOperations.isPaused(ctx, app)
        }
        searchPanelDepsImpl.setAppPaused = { ctx, app, paused ->
            com.slideindex.app.freezer.FreezerOperations.setPaused(ctx, app, paused)
        }
        searchPanelDepsImpl.ensureSystemSettingsIndex = { ctx ->
            com.slideindex.app.search.settings.SystemSettingsSearchIndex.ensureLoaded(ctx)
            Unit
        }
        searchPanelDepsImpl.ensureShortcutIndex = { ctx, apps ->
            com.slideindex.app.search.shortcuts.ShortcutSearchIndex.ensureLoaded(ctx, apps)
            Unit
        }
        searchPanelDepsImpl.searchSystemSettings = { ctx, query, limit ->
            com.slideindex.app.search.settings.SystemSettingsSearchIndex.search(ctx, query, limit)
        }
        searchPanelDepsImpl.searchShortcuts = { ctx, apps, query, limit ->
            com.slideindex.app.search.shortcuts.ShortcutSearchIndex.search(
                context = ctx,
                apps = apps,
                query = query,
                limit = limit,
            )
        }
        searchPanelDepsImpl.searchClipboardHistory = { query, limit ->
            com.slideindex.app.search.clipboard.ClipboardSearchIndex.search(query, limit)
        }
        searchPanelDepsImpl.webSuggestions = { query ->
            com.slideindex.app.search.websuggestions.WebSuggestionsUtils.getSuggestions(query)
        }
        searchPanelDepsImpl.launchSystemSetting =
            { ctx, entry, settings, longPress ->
                com.slideindex.app.search.settings.SystemSettingsSearchLauncher.launch(
                    ctx,
                    entry,
                    settings,
                    longPress,
                )
            }
        searchPanelDepsImpl.openFileEntry = { ctx, entry ->
            com.slideindex.app.search.files.FileSearchLauncher.open(ctx, entry)
        }
        searchPanelDepsImpl.shareFileEntry = { ctx, entry, onDismiss ->
            com.slideindex.app.search.files.FileSearchLauncher.share(ctx, entry, onDismiss)
        }
        searchPanelDepsImpl.searchHistoryQueries = {
            com.slideindex.app.search.SearchHistoryAccess.repository?.entries
                ?.map { entries ->
                    entries.map {
                        com.slideindex.app.overlay.searchpanel.SearchHistoryItem(
                            query = it.query,
                            engineId = it.engineId,
                        )
                    }
                }
        }
        searchPanelDepsImpl.recordSearchHistory = { ctx, q, engineId ->
            com.slideindex.app.search.SearchHistoryRecorder.record(ctx, q, engineId)
        }
        searchPanelDepsImpl.deleteSearchHistory = { ctx, q ->
            com.slideindex.app.search.SearchHistoryAccess.repository?.deleteByQueryAsync(q)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrlWithLongPress = { ctx, url, settings, longPress ->
            com.slideindex.app.overlay.FloatBallTextPick.openUrl(ctx, url, settings, longPress)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchTextSearchWithLongPress =
            { ctx, engine, text, settings, longPress ->
                com.slideindex.app.search.SearchEngineLauncher.launchText(
                    ctx,
                    engine as com.slideindex.app.settings.SearchEngineConfig,
                    text,
                    settings,
                    longPress,
                )
            }
        searchPanelDepsImpl.launchTaskShortcut = { ctx, pkg, item, longPressArmed ->
            val shortcutItem = item as com.slideindex.app.overlay.TaskSwitcherMenuItem
            val settings = deps.settingsRepository.readSnapshot()
            if (!settings.shouldLaunchFullscreen(longPressTriggered = longPressArmed) &&
                com.slideindex.app.util.FreeWindowBootstrap.run(ctx, pkg, settings) {
                    com.slideindex.app.util.AppShortcutLoader.launchShortcut(ctx, pkg, shortcutItem)
                }
            ) {
                Unit
            } else {
                com.slideindex.app.util.AppShortcutLoader.launchShortcut(ctx, pkg, shortcutItem)
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.closeCNoticePanel = {
            com.slideindex.app.overlay.CNoticeOverlayWindow.closePanel()
        }
        com.slideindex.app.overlay.searchpanel.SearchPanelHostAccess.host =
            object : com.slideindex.app.overlay.searchpanel.SearchPanelHost {
                override fun freezerState(
                    context: android.content.Context,
                    app: com.slideindex.app.data.AppInfo,
                ): com.slideindex.app.freezer.FreezerAppState =
                    com.slideindex.app.freezer.FreezerOperations.stateOf(context, app)

                override fun freezerStateOfTarget(
                    context: android.content.Context,
                    packageName: String,
                    cloneUserId: Int,
                ): com.slideindex.app.freezer.FreezerAppState =
                    com.slideindex.app.freezer.FreezerOperations.stateOf(
                        context,
                        com.slideindex.app.launcher.AppTarget(packageName, cloneUserId),
                    )

                override suspend fun launchAndRestore(
                    context: android.content.Context,
                    app: com.slideindex.app.data.AppInfo,
                    fullscreen: Boolean,
                ): Boolean = com.slideindex.app.freezer.FreezerOperations.launchAndRestore(
                    context,
                    dagger.hilt.android.EntryPointAccessors.fromApplication(
                        this@SlideIndexApp,
                        com.slideindex.app.di.AppGraphEntryPoint::class.java,
                    ).dependencies().appRepository,
                    this@SlideIndexApp.deps.settingsRepository.readSnapshot(),
                    app,
                    fullscreen,
                )

                override fun isPaused(
                    context: android.content.Context,
                    app: com.slideindex.app.data.AppInfo,
                ): Boolean = com.slideindex.app.freezer.FreezerOperations.isPaused(context, app)

                override suspend fun setPaused(
                    context: android.content.Context,
                    app: com.slideindex.app.data.AppInfo,
                    paused: Boolean,
                ): Boolean = com.slideindex.app.freezer.FreezerOperations.setPaused(context, app, paused)

                override suspend fun setFrozen(
                    context: android.content.Context,
                    app: com.slideindex.app.data.AppInfo,
                    frozen: Boolean,
                ): Boolean = com.slideindex.app.freezer.FreezerOperations.setFrozen(context, app, frozen)
            }
        com.slideindex.app.overlay.quickmenu.QuickMenuHostAccess.host =
            object : com.slideindex.app.overlay.quickmenu.QuickMenuHost {
                override fun runEntry(
                    context: android.content.Context,
                    tool: com.slideindex.app.overlay.quickmenu.QuickMenuTool,
                    settings: com.slideindex.app.settings.AppSettings,
                ): Boolean = com.slideindex.app.overlay.quickmenu.quickMenuRunEntry(context, tool, settings)

                override fun setReminderAlarm(
                    alarmManager: android.app.AlarmManager,
                    triggerAtMillis: Long,
                    operation: android.app.PendingIntent,
                ) {
                    com.slideindex.app.stash.StashReminderScheduler.setAlarmDegradingToInexact(
                        alarmManager,
                        triggerAtMillis,
                        operation,
                    )
                }

                override suspend fun captureScreenshot(): com.slideindex.app.service.ScreenshotCaptureOutcome? =
                    com.slideindex.app.overlay.quickmenu.QuickMenuScreenshot.capture()

                override fun runMacro(context: android.content.Context, macroId: String): Boolean =
                    com.slideindex.app.macro.MacroActionRunner.run(
                        context,
                        com.slideindex.app.gesture.GestureAction.RunMacro(macroId),
                    )
            }
        com.slideindex.app.overlay.filebrowser.FileBrowserHostAccess.host =
            object : com.slideindex.app.overlay.filebrowser.FileBrowserHost {
                override fun isRootMode(): Boolean =
                    com.slideindex.app.privilege.PrivilegeGateway.isRootMode()

                override fun hasPrivilegedAccess(): Boolean =
                    com.slideindex.app.util.TaskManagerUtil.hasPrivilegedAccess()

                override fun hasShizukuPermission(): Boolean =
                    com.slideindex.app.util.TaskManagerUtil.hasShizukuPermission()

                override fun requestShizukuPermission(context: android.content.Context) {
                    com.slideindex.app.util.TaskManagerUtil.requestPermission(context)
                }

                override fun runShellCommandLine(
                    command: String,
                    useRoot: Boolean,
                    timeoutMs: Long,
                ): com.slideindex.app.shizuku.TaskManagerShellExecutor.ShellExecResult {
                    val result = com.slideindex.app.util.TaskManagerUtil.runShellCommandLine(
                        command = command,
                        useRoot = useRoot,
                        timeoutMs = timeoutMs,
                    )
                    return com.slideindex.app.shizuku.TaskManagerShellExecutor.ShellExecResult(
                        exitCode = result.exitCode,
                        output = result.output,
                    )
                }

                override fun pinImageToScreen(
                    context: android.content.Context,
                    bitmap: android.graphics.Bitmap,
                ) {
                    com.slideindex.app.stash.StashCoordinator.pinImageToScreen(context, bitmap)
                }

                override fun showPinFailedToast(context: android.content.Context) {
                    com.slideindex.app.overlay.filebrowser.FileBrowserLauncherHelper
                        .showPinFailedToast(context)
                }

                override fun requestPinShortcut(context: android.content.Context): Boolean =
                    com.slideindex.app.overlay.filebrowser.FileBrowserLauncherHelper
                        .requestPinShortcut(context)

                override fun launchImageEditor(
                    context: android.content.Context,
                    bitmap: android.graphics.Bitmap,
                ): Boolean {
                    val editorPath = com.slideindex.app.imageeditor.ImageEditorLaunchCache
                        .put(context, bitmap)
                    com.slideindex.app.imageeditor.SlideIndexImageEditorActivity
                        .launch(context, editorPath)
                    return true
                }

                override fun showSearchPanel(context: android.content.Context): Boolean =
                    com.slideindex.app.overlay.searchpanel.SearchPanelOverlayWindow.show(context)

                override fun launchTrampoline(context: android.content.Context, path: String?) {
                    com.slideindex.app.service.FileBrowserTrampolineActivity
                        .intent(context, path)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        .let(context::startActivity)
                }
            }
        com.slideindex.app.clipboardfloat.ClipboardFloatHistoryAccess.source = { ctx: android.content.Context ->
            val repo = dagger.hilt.android.EntryPointAccessors.fromApplication(
                ctx.applicationContext,
                com.slideindex.app.di.AppGraphEntryPoint::class.java,
            ).dependencies().clipboardHistoryRepository
            if (repo == null) {
                null
            } else {
                object : com.slideindex.app.clipboardfloat.ClipboardFloatHistorySource {
                    override val revision = repo.revision
                    override suspend fun loadPage(
                        limit: Int,
                        starredOnly: Boolean,
                        sourcePackage: String?,
                    ): List<com.slideindex.app.clipboard.ClipboardEntry> =
                        repo.loadHistoryPage(
                            limit = limit,
                            starredOnly = starredOnly,
                            sourcePackage = sourcePackage,
                        ).entries

                    override suspend fun distinctSourcePackages(): List<String> =
                        repo.distinctSourcePackages()

                    override suspend fun search(
                        query: String,
                    ): List<com.slideindex.app.clipboard.ClipboardEntry> =
                        repo.searchHistory(query)

                    override suspend fun delete(id: String) {
                        repo.delete(id)
                    }

                    override suspend fun setPinned(id: String, pinned: Boolean) {
                        repo.setPinned(id, pinned)
                    }

                    override suspend fun setStarred(
                        ids: Collection<String>,
                        starred: Boolean,
                    ) {
                        repo.setStarred(ids, starred)
                    }

                    override suspend fun previewCleanup(
                        types: Set<com.slideindex.app.clipboard.ClipboardCleanupType>,
                        scope: com.slideindex.app.clipboard.ClipboardCleanupScope,
                    ): com.slideindex.app.clipboard.ClipboardCleanupPreview =
                        repo.previewCleanup(types, scope)

                    override suspend fun deleteCleanup(
                        types: Set<com.slideindex.app.clipboard.ClipboardCleanupType>,
                        scope: com.slideindex.app.clipboard.ClipboardCleanupScope,
                    ): List<com.slideindex.app.clipboard.ClipboardEntry> =
                        repo.deleteCleanup(types, scope)
                }
            }
        }
        com.slideindex.app.clipboardfloat.ClipboardFloatHostAccess.host =
            object : com.slideindex.app.clipboardfloat.ClipboardFloatHost {
                override fun accessibilityService(): android.accessibilityservice.AccessibilityService? =
                    com.slideindex.app.service.SlideIndexAccessibilityService.accessibilityInstance()

                override fun showForIme(
                    context: android.content.Context,
                    imeTop: Int,
                    showChip: Boolean,
                ) {
                    // 输入法上方的剪贴板浮窗已由内置组件接管。新组件这条路径上有一道
                    // 开关 + 一层过滤，来自「浮动剪贴板」页的键盘入口设置：
                    //   1) 键盘弹出时显示（clipboardImeAutoShow）= 允许跟随 IME 自动弹；
                    //   2) 应用黑名单（clipboardFloatBlockedPackages）= 前台包名命中就不弹。
                    val snapshot = deps.settingsRepository.readSnapshot()
                    if (!snapshot.clipboardImeAutoShow) return
                    if (com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isShowing &&
                        !com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isComponentShowing(
                            com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                        )
                    ) {
                        return
                    }
                    val foregroundPackage = com.slideindex.app.service.SlideIndexAccessibilityService
                        .accessibilityInstance()
                        ?.let { resolveForegroundPackage(it) }
                    if (foregroundPackage != null &&
                        foregroundPackage in snapshot.clipboardFloatBlockedPackages
                    ) {
                        return
                    }
                    if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            showForIme(context, imeTop, showChip)
                        }
                        return
                    }
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context.applicationContext,
                        componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                        // 「先显示入口按钮」勾上时首帧就是 chip 态；不勾就直接展开大窗。
                        startCollapsed = showChip,
                    ) {
                        com.slideindex.app.widget.component.ClipboardCard(resetCategoryOnEnter = true)
                    }
                }

                override fun editableBounds(
                    service: android.accessibilityservice.AccessibilityService,
                ): List<android.graphics.Rect> =
                    com.slideindex.app.service.AccessibilityTextExtractor
                        .collectEditableBoundsCache(service)
                        .map { android.graphics.Rect(it.rect) }

                override fun dispatchTap(
                    service: android.accessibilityservice.AccessibilityService,
                    x: Float,
                    y: Float,
                ) {
                    com.slideindex.app.service.SlideIndexAccessibilityGestureInjector
                        .dispatchTapSync(service, x, y)
                }

                override fun resolveForegroundPackage(
                    service: android.accessibilityservice.AccessibilityService,
                ): String? = com.slideindex.app.util.AccessibilityForegroundResolver.resolve(service)

                override fun hide(context: android.content.Context) {
                    // IME 收起时只收起新组件浮窗。
                    if (com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isComponentShowing(
                            com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                        )
                    ) {
                        com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                    }
                }

                override fun updateImeTop(context: android.content.Context, top: Int) {
                    // IME 顶缘不再转发：新组件浮窗按自身记忆定位。
                }
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.quickLauncherIconBitmap =
            { item, appsByPackage, sizePx, ctx, shortcuts, shells, fvShape ->
                com.slideindex.app.util.QuickLauncherIconResolver.iconBitmap(
                    item = item,
                    appsByPackage = appsByPackage,
                    size = sizePx,
                    context = ctx,
                    actionIconTintArgb = android.graphics.Color.WHITE,
                    activityShortcuts = shortcuts,
                    shellCommands = shells,
                    fvShape = fvShape,
                )
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.cachedRecentTasks = {
            com.slideindex.app.tasks.TaskSwitcherRepository.getCachedEntries()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.createShareImageUri = { ctx, bmp ->
            com.slideindex.app.overlay.FloatBallTextPick.createShareImageUri(ctx, bmp)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.showImageSearchPanel = { ctx, bmp ->
            com.slideindex.app.overlay.FloatBallImageSearchPanel.show(ctx, bmp)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchImageShareSearch = { ctx, engine, bmp, engines, longPressTriggered ->
            // 图片分享也走「应用启动方式」：分享分支以前是裸 startActivity，永远全屏。
            val shareSettings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(ctx)
            com.slideindex.app.search.SearchEngineLauncher.launchImageShare(
                ctx,
                engine as com.slideindex.app.settings.SearchEngineConfig,
                bmp,
                engines,
                settings = shareSettings,
                fullscreen = shareSettings?.shouldLaunchFullscreen(longPressTriggered) ?: true,
            )
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.showSearchPanelWindow = { ctx ->
            com.slideindex.app.overlay.searchpanel.SearchPanelOverlayWindow.show(ctx)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pushSearchPanelImage = { bmp ->
            com.slideindex.app.overlay.searchpanel.SearchPanelSessionState.pushImage(bmp)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.translateFromExternalEntry =
            { ctx, text, openTextPanel ->
                com.slideindex.app.overlay.FloatBallTranslateCoordinator
                    .translateFromExternalEntry(ctx, text, openTextPanel)
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.suspendPickResultForDrag = {
            com.slideindex.app.overlay.FloatBallPickResultPanel.suspendForDrag()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.resumePickResultFromDrag = {
            com.slideindex.app.overlay.FloatBallPickResultPanel.resumeFromDrag()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.dismissPickResultPanel = {
            com.slideindex.app.overlay.FloatBallPickResultPanel.dismiss()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.setPickSearchGridExpanded = { expanded ->
            hookScope.launch {
                com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(this@SlideIndexApp)
                    ?.settingsRepository
                    ?.setFloatBallPickSearchGridLastExpanded(expanded)
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.imageSearchPanelVisible = {
            com.slideindex.app.overlay.FloatBallImageSearchPanel.panelVisible
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.requestPickResultPanelFocus = {
            com.slideindex.app.overlay.FloatBallPickResultPanel.requestPanelFocus()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.rememberSearchQuery = { ctx, url ->
            com.slideindex.app.overlay.searchpanel.SearchPanelQueryBridge.rememberQuery(ctx, url)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrl = { ctx, url, settings ->
            com.slideindex.app.overlay.FloatBallTextPick.openUrl(ctx, url, settings)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.isOcrModelInstalled = { ctx, modelId ->
            com.slideindex.app.ocr.OcrDependencyAccess.modelRepository(ctx)?.isInstalled(modelId) == true
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.recognizeBitmap = { ctx, modelId, bmp ->
            com.slideindex.app.service.RegionalScreenshotOcr.recognizeBitmapPublic(ctx, modelId, bmp)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.viewScreenshot = { ctx, bmp, target, rect ->
            com.slideindex.app.overlay.FloatBallTextPick.viewScreenshot(
                context = ctx,
                bitmap = bmp,
                targetPackage = target,
                screenRect = rect,
            )
        }
        com.slideindex.app.overlay.panels.PanelVolumeHooks.readBrightness = {
            val ctx = com.slideindex.app.overlay.overlayHostContext()
            if (ctx == null) 0f else com.slideindex.app.util.BrightnessControlHelper.readBrightnessFraction(ctx)
        }
        com.slideindex.app.overlay.panels.PanelVolumeHooks.applyBrightness = { fraction ->
            com.slideindex.app.overlay.overlayHostContext()?.let { ctx ->
                com.slideindex.app.util.BrightnessControlHelper.applyBrightnessFraction(ctx, fraction)
            }
        }
        com.slideindex.app.overlay.panels.PanelVolumeHooks.setVolume = { stream, fraction ->
            com.slideindex.app.overlay.overlayHostContext()?.let { ctx ->
                val targetStream = when (stream) {
                    com.slideindex.app.overlay.panels.PanelAudioStream.MEDIA ->
                        com.slideindex.app.util.VolumeControlHelper.Stream.MEDIA
                    com.slideindex.app.overlay.panels.PanelAudioStream.RING ->
                        com.slideindex.app.util.VolumeControlHelper.Stream.RING
                    com.slideindex.app.overlay.panels.PanelAudioStream.NOTIFICATION ->
                        com.slideindex.app.util.VolumeControlHelper.Stream.NOTIFICATION
                    com.slideindex.app.overlay.panels.PanelAudioStream.ALARM ->
                        com.slideindex.app.util.VolumeControlHelper.Stream.ALARM
                }
                com.slideindex.app.util.VolumeControlHelper.setFraction(
                    ctx,
                    targetStream,
                    fraction,
                )
            }
        }
        com.slideindex.app.overlay.panels.ExpandPanelSliderActionsHolder.attach(
            object : com.slideindex.app.overlay.panels.ExpandPanelSliderActions {
                override fun showSystemVolumeUi(stream: com.slideindex.app.overlay.panels.PanelAudioStream) {
                    val ctx = com.slideindex.app.overlay.overlayHostContext() ?: return
                    val audio = ctx.getSystemService(android.content.Context.AUDIO_SERVICE)
                        as android.media.AudioManager
                    val target = when (stream) {
                        com.slideindex.app.overlay.panels.PanelAudioStream.MEDIA ->
                            android.media.AudioManager.STREAM_MUSIC
                        com.slideindex.app.overlay.panels.PanelAudioStream.RING ->
                            android.media.AudioManager.STREAM_RING
                        com.slideindex.app.overlay.panels.PanelAudioStream.NOTIFICATION ->
                            android.media.AudioManager.STREAM_NOTIFICATION
                        com.slideindex.app.overlay.panels.PanelAudioStream.ALARM ->
                            android.media.AudioManager.STREAM_ALARM
                    }
                    // 少数 ROM 会把 ADJUST_SAME 当 no-op 吞掉（见 SystemGestureActions.openNativeVolumeHud）。
                    runCatching {
                        audio.adjustStreamVolume(
                            target,
                            android.media.AudioManager.ADJUST_SAME,
                            android.media.AudioManager.FLAG_SHOW_UI,
                        )
                    }
                }

                override fun toggleAutoBrightness(): Boolean? {
                    val ctx = com.slideindex.app.overlay.overlayHostContext() ?: return null
                    if (!com.slideindex.app.util.BrightnessControlHelper.hasAccess(ctx)) {
                        // 权限门：不静默失败——打开「修改系统设置」授权页，面板侧另有提示。
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    android.net.Uri.parse("package:" + ctx.packageName),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        return null
                    }
                    return com.slideindex.app.util.BrightnessControlHelper.toggleAutoBrightness(ctx)
                }

                override fun isAutoBrightnessEnabled(): Boolean {
                    val ctx = com.slideindex.app.overlay.overlayHostContext() ?: return false
                    return com.slideindex.app.util.BrightnessControlHelper.readAutoBrightnessEnabled(ctx)
                }
            }
        )
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.setExpandPanelSlotAction = { index, action ->
            hookScope.launch {
                com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(this@SlideIndexApp)
                    ?.settingsRepository
                    ?.setExpandPanelSlotAction(index, action)
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickerAppsLoad = { ctx, repo, freezer ->
            if (repo == null) emptyList()
            else com.slideindex.app.ui.picker.PickerApps.load(ctx, repo, freezer)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.defaultGestureRunner =
            com.slideindex.app.overlay.panels.GestureActionRunner {
                action, settings, armed, ax, ay, side ->
                val ctx = com.slideindex.app.overlay.overlayHostContext()
                val deps = ctx?.let {
                    com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(it)
                }
                val repo = deps?.appRepository
                if (ctx != null && repo != null) {
                    com.slideindex.app.gesture.ActionExecutor(
                        context = ctx,
                        appRepository = repo,
                        onShellCommandsPersist = { commands ->
                            hookScope.launch { deps.settingsRepository.setShellCommands(commands) }
                        },
                    ).execute(
                        action = action,
                        settings = settings,
                        longPressArmed = armed,
                        anchorRawX = ax,
                        anchorRawY = ay,
                        panelSide = side,
                    )
                }
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.globalIconKey = { key ->
            // 动作类型覆盖优先，其次应用覆盖（两者前缀不同，不会互相命中）
            com.slideindex.app.ui.GlobalIconStore.actionIcon(this@SlideIndexApp, key)
                ?: com.slideindex.app.ui.GlobalIconStore.appIcon(this@SlideIndexApp, key)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconView =
            object : com.slideindex.app.overlay.panels.PanelActionIconView {
                @androidx.compose.runtime.Composable
                override fun content(
                    action: com.slideindex.app.gesture.GestureAction,
                    iconKey: String?,
                    sizeDp: Int,
                    showBackground: Boolean,
                ) {
                    com.slideindex.app.ui.ActionIconView(
                        action = action,
                        iconKey = iconKey,
                        sizeDp = sizeDp,
                        showBackground = showBackground,
                    )
                }
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconSlot =
            object : com.slideindex.app.overlay.panels.PanelActionIconSlot {
                @androidx.compose.runtime.Composable
                override fun content(
                    action: com.slideindex.app.gesture.GestureAction,
                    sizeDp: Int,
                ) {
                    com.slideindex.app.ui.ActionIconSlot(action = action, sizeDp = sizeDp)
                }
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.activityShortcutsCatalog = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess
                .overlayDependencies(ctx)
                ?.settingsRepository
                ?.readSnapshot()
                ?.activityShortcuts
                .orEmpty()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickerAppIconPeek = { pkg ->
            com.slideindex.app.util.PickerAppIconBitmap.peek(pkg)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickerActivityIconPeek = { pkg, cls ->
            com.slideindex.app.util.PickerAppIconBitmap.peekActivity(pkg, cls)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickerAppIcon = { ctx, pkg ->
            com.slideindex.app.util.PickerAppIconBitmap.load(ctx, pkg)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickerActivityIcon = { ctx, pkg, cls ->
            com.slideindex.app.util.PickerAppIconBitmap.loadActivity(ctx, pkg, cls)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutManagedDrawable = { ctx, shortcut ->
            com.slideindex.app.activity.ManagedShortcutIconResolver.drawableForManaged(ctx, shortcut)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.quickLauncherIconDrawable =
            { item, apps, ctx, shortcuts, shells, shape ->
                com.slideindex.app.util.QuickLauncherIconResolver.iconDrawable(
                    item = item,
                    appsByPackage = apps,
                    context = ctx,
                    activityShortcuts = shortcuts,
                    shellCommands = shells,
                    fvShape = shape,
                )
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.quickLauncherLabel = { ctx, item, apps ->
            com.slideindex.app.launcher.QuickLauncherLabels.resolveLabel(ctx, item, apps)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.reminderCancel = com.slideindex.app.overlay.panels.ReminderCancelHook { ctx, id ->
            com.slideindex.app.stash.StashReminderScheduler.cancel(ctx, id)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.reminderSchedule = com.slideindex.app.overlay.panels.ReminderScheduleHook { ctx, id, at, text ->
            com.slideindex.app.stash.StashReminderScheduler.schedule(ctx, id, at, text)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.reminderRescheduleAll = com.slideindex.app.overlay.panels.ReminderRescheduleAllHook { ctx, reminders, textOf ->
            com.slideindex.app.stash.StashReminderScheduler.rescheduleAll(ctx, reminders, textOf)
        }
        com.slideindex.app.stash.StashReminderScheduling.rescheduleAll = { ctx, reminders, textOf ->
            com.slideindex.app.stash.StashReminderScheduler.rescheduleAll(ctx, reminders, textOf)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.setStashDragHidden = { hidden ->
            com.slideindex.app.overlay.FloatBallStashPanel.setDragHidden(hidden)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.shareText = { ctx, text, onDone ->
            com.slideindex.app.overlay.FloatBallTextPick.shareText(ctx, text, onDone)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.shareScreenshot = { ctx, bitmap, onDone ->
            com.slideindex.app.overlay.FloatBallTextPick.shareScreenshot(ctx, bitmap, onDone)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.saveScreenshot = { ctx, bitmap ->
            com.slideindex.app.overlay.FloatBallTextPick.saveScreenshot(ctx, bitmap)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.openPickResultFromClipboard = { ctx, entry, index ->
            com.slideindex.app.overlay.PickResultFromHistoryCoordinator.openFromClipboard(ctx, entry, index)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.openPickResultFromStash = { ctx, entry, index ->
            com.slideindex.app.overlay.PickResultFromHistoryCoordinator.openFromStash(ctx, entry, index)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.setStashPanelWidthMode = { mode ->
            hookScope.launch {
                com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(this@SlideIndexApp)
                    ?.settingsRepository
                    ?.setStashPanelWidthMode(
                        com.slideindex.app.settings.StashPanelWidthMode.entries[mode],
                    )
            }
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.setStashPanelCustomWidthFraction = { f ->
            hookScope.launch {
                com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(this@SlideIndexApp)
                    ?.settingsRepository
                    ?.setStashPanelCustomWidthFraction(f)
            }
        }
        com.slideindex.app.stash.StashReminderScheduling.schedule = { ctx, entryId, atEpochMs, text ->
            com.slideindex.app.stash.StashReminderScheduler.schedule(ctx, entryId, atEpochMs, text)
        }
        com.slideindex.app.stash.StashReminderScheduling.cancel = { ctx, entryId ->
            com.slideindex.app.stash.StashReminderScheduler.cancel(ctx, entryId)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.editStashImage = { ctx, path, onResult ->
            com.slideindex.app.service.StashEditImageTrampolineActivity.markEditInFlight(true)
            com.slideindex.app.service.StashEditImageTrampolineActivity.launch(ctx, path) { edited ->
                com.slideindex.app.service.StashEditImageTrampolineActivity.markEditInFlight(false)
                onResult(edited)
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.isStashImageEditing = {
            com.slideindex.app.service.StashEditImageTrampolineActivity.editInFlight
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.stashImageEditLogTag =
            com.slideindex.app.service.StashEditImageTrampolineActivity.LOG_TAG
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.buildClipForEntry = { ctx, entry ->
            com.slideindex.app.clipboard.ClipboardWriter.buildClipForEntry(ctx, entry)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.writeClipboardForPaste = { ctx, entry ->
            com.slideindex.app.clipboard.ClipboardWriter.writeForPaste(ctx, entry)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.writeClipboardEntry = { ctx, entry ->
            com.slideindex.app.clipboard.ClipboardWriter.write(ctx, entry)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.writeRichBlocks =
            { ctx, blocks, html, dataUri, contentUri, dims ->
                com.slideindex.app.clipboard.ClipboardWriter.writeBlocks(
                    context = ctx,
                    blocks = blocks,
                    htmlText = html,
                    resolveDataUri = dataUri,
                    resolveContentUri = { name -> contentUri(name) },
                    resolveDimensions = dims,
                )
            }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.beginHandleReveal = { ctx, tab, side ->
            com.slideindex.app.overlay.FloatBallStashPanel.beginDragReveal(
                ctx,
                com.slideindex.app.overlay.StashPanelInitialTab.entries[tab],
                side,
            )
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.endHandleReveal = { commit ->
            com.slideindex.app.overlay.FloatBallStashPanel.endDragReveal(commit)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText = { ctx, text, kind ->
            com.slideindex.app.overlay.FloatBallTextPick.copyText(ctx, text, kind)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyImage = { ctx, bitmap ->
            com.slideindex.app.overlay.FloatBallTextPick.copyImage(ctx, bitmap)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.showStashPanel = { ctx, side ->
            com.slideindex.app.overlay.FloatBallStashPanel.show(ctx, panelSide = side)
        }
        // 「把手打开到剪贴板」这条路（HistoryFloatService.openPanelFromHandle）依赖它；
        // 迁移时只接了 showStashPanel，漏了这一条，表现为拖把手完全没反应。
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.showClipboardPanel = { ctx, side ->
            com.slideindex.app.overlay.FloatBallStashPanel.show(
                ctx,
                initialTab = com.slideindex.app.overlay.StashPanelInitialTab.Clipboard,
                panelSide = side,
            )
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinText = { ctx, text ->
            com.slideindex.app.overlay.ScreenPinManager.pinText(ctx, text)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinImage = { ctx, bitmap, rect, meta ->
            com.slideindex.app.overlay.ScreenPinManager.pinImage(
                ctx,
                bitmap,
                rect,
                meta as? com.slideindex.app.overlay.ScreenshotLayoutMeta,
            )
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinClipboardEntry = { ctx, entry ->
            com.slideindex.app.overlay.ScreenPinManager.pinClipboardEntry(ctx, entry)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinFromStashImage = { ctx, entry, bitmap ->
            com.slideindex.app.overlay.ScreenPinManager.pinFromStashImage(ctx, bitmap)
        }
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinStashRich = { ctx, entry ->
            com.slideindex.app.overlay.ScreenPinManager.pinStashRich(ctx, entry)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.addStashRich =
            { parts, html, source, onDone, onSaved ->
                com.slideindex.app.stash.StashCoordinator.addRich(
                    parts = parts,
                    htmlText = html,
                    source = source,
                    onDone = onDone,
                    onSaved = onSaved,
                )
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.pickStashComposerImages = { ctx, onPicked ->
            com.slideindex.app.service.StashComposerImageTrampolineActivity.launch(ctx) { picked ->
                onPicked(picked)
            }
        }
        com.slideindex.app.voice.StashVoiceRecorderAccess.recorder =
            object : com.slideindex.app.voice.StashVoiceRecorder {
                override fun isRecording(): Boolean =
                    com.slideindex.app.voice.StashAudioRecorderController.isRecording()

                override fun toggle(context: Context) =
                    com.slideindex.app.voice.StashAudioRecorderController.toggle(context)

                override fun start(context: Context) =
                    com.slideindex.app.voice.StashAudioRecorderController.start(context)

                override fun stop(context: Context) =
                    com.slideindex.app.voice.StashAudioRecorderController.stop(context)

                override fun hasRecordAudioPermission(context: Context): Boolean =
                    com.slideindex.app.voice.StashAudioRecorderController
                        .hasRecordAudioPermission(context)
            }
        com.slideindex.app.clipboard.ClipboardForeground.resolvePackage = { ctx ->
            com.slideindex.app.util.AccessibilityForegroundResolver.resolve(ctx)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.switchInputMethod = { ctx ->
            com.slideindex.app.util.InputMethodHelper.switchInputMethod(ctx)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.addIconChangeListener = { listener ->
            com.slideindex.app.ui.GlobalIconStore.addIconChangeListener(listener)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.removeIconChangeListener = { listener ->
            com.slideindex.app.ui.GlobalIconStore.removeIconChangeListener(listener)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconCacheRevision = {
            // 底板模式 / 雾面线条色 / 全局图标覆盖都烤在图标位图里，任何一个变了都要换 key
            "${com.slideindex.app.ui.GlobalIconStore.revision}:" +
                com.slideindex.app.ui.IconPlateModeState.plateCacheStamp
        }
        // 环形启动器工具栏按钮的底板配色（RingLauncherRenderer.drawToolbarButton）。
        // 槽位一直是 null，深色主题下那几个按钮仍按浅色玻璃画。
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconPlateCurrentDark = {
            com.slideindex.app.ui.IconPlateModeState.currentDark()
        }
        // 圆环槽位编辑只保留「整页编辑器」一种形态（与边角轮盘一致）；浮层 sheet 兜底已删除。
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.ringSlotEditorLaunch = { context, axis, slotIndex ->
            runCatching {
                context.startActivity(
                    com.slideindex.app.service.RingLauncherSlotConfigActivity
                        .createIntent(context, axis, slotIndex)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)
                ?.settingsRepository
                ?.readSnapshot()
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.persistShellCommands = { commands ->
            hookScope.launch {
                com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(this@SlideIndexApp)
                    ?.settingsRepository
                    ?.setShellCommands(commands)
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionLabel = { ctx, action ->
            com.slideindex.app.ui.gesturepicker.gestureActionLabelText(ctx, action)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchShortcutLabel = { action ->
            com.slideindex.app.ui.gesturepicker.launchShortcutDisplayLabel(action)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutBitmap = { ctx, action, size, catalog ->
            com.slideindex.app.activity.ManagedShortcutIconResolver
                .bitmapForLaunchShortcut(ctx, action, catalog, size)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutHostPackage = { payloadKey ->
            com.slideindex.app.activity.ManagedShortcutIconResolver
                .hostPackageForLaunchShortcut(payloadKey)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconOverrideDrawable = { ctx, pkg, size ->
            com.slideindex.app.ui.AppIconOverride.drawable(ctx, pkg, size)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.appRepository = { ctx ->
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(ctx)?.appRepository
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.cloneAppLabel = { ctx, userId, base ->
            com.slideindex.app.overlay.CloneAppsIndex.labelForUser(ctx, userId, base)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconBitmapFull =
            { ctx, action, sizePx, tint, outlined, withPlate, plateShapeOrdinal ->
                // 全局图标覆盖优先（扩展 → 图标库）：边角轮盘 / 指尖环 / 悬浮指针都走这里，
                // 不先查覆盖就会一直画默认图标（快速启动器那边是查的，两边会不一致）。
                com.slideindex.app.ui.ActionIconBitmap.load(
                    context = ctx,
                    action = action,
                    sizePx = sizePx,
                    tintArgb = tint,
                    withPlate = withPlate,
                ) ?: com.slideindex.app.util.GestureActionIconBitmap.get(
                    action = action,
                    sizePx = sizePx,
                    tintArgb = tint,
                    outlined = outlined,
                    withPlate = withPlate,
                    plateShape = com.slideindex.app.util.GestureActionPlateShape.entries[plateShapeOrdinal],
                )
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconBitmap = { ctx, action, sizePx, tint ->
            com.slideindex.app.ui.ActionIconBitmap.load(
                context = ctx,
                action = action,
                sizePx = sizePx,
                tintArgb = tint,
            ) ?: com.slideindex.app.util.GestureActionIconBitmap.get(action, sizePx, tint)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.cornerSlotIconBitmap =
            { ctx, action, sizePx, tint, shortcuts, shellCommands ->
                com.slideindex.app.overlay.corner.CornerSlotIconBitmap.get(
                    context = ctx,
                    action = action,
                    sizePx = sizePx,
                    tintArgb = tint,
                    activityShortcuts = shortcuts,
                    shellCommands = shellCommands,
                )
            }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.peekActivityIcon = { pkg, cls ->
            com.slideindex.app.util.PickerAppIconBitmap.peekActivity(pkg, cls)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.loadActivityIcon = { ctx, pkg, cls ->
            com.slideindex.app.util.PickerAppIconBitmap.loadActivity(ctx, pkg, cls)
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.appDependenciesComposition =
            object : com.slideindex.app.overlay.panels.AppDependenciesComposition {
                @androidx.compose.runtime.Composable
                override fun provide(content: @androidx.compose.runtime.Composable () -> Unit) {
                    val deps = androidx.compose.runtime.remember {
                        runCatching {
                            dagger.hilt.android.EntryPointAccessors.fromApplication(
                                this@SlideIndexApp,
                                com.slideindex.app.di.AppGraphEntryPoint::class.java,
                            ).dependencies()
                        }.getOrNull()
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        *(listOfNotNull(deps?.let { com.slideindex.app.ui.compose.LocalAppDependencies provides it }).toTypedArray()),
                    ) {
                        content()
                    }
                }
            }
        com.slideindex.app.overlay.OverlayHostRuntime.accessibilityHostContext = {
            com.slideindex.app.service.SlideIndexAccessibilityService.overlayHostContext()
        }
        // compositor 的 z-order 联动：浮球/指针窗口与无障碍呈现层都在 :app，用它四个回调接回去。
        com.slideindex.app.overlay.OverlayZOrderHooks.scheduleChromeAbovePanels = {
            com.slideindex.app.overlay.FloatBallOverlay.scheduleChromeAbovePanels()
        }
        com.slideindex.app.overlay.OverlayZOrderHooks.restoreChromeZOrderIfIdle = {
            com.slideindex.app.overlay.FloatBallOverlay.restoreChromeZOrderIfIdle()
        }
        com.slideindex.app.overlay.OverlayZOrderHooks.bringFloatingPointerToFront = {
            com.slideindex.app.overlay.FloatingPointerOverlayWindow.bringToFront(forceReAdd = false)
        }
        com.slideindex.app.overlay.OverlayZOrderHooks.edgePresentationNeedsChromeRaise = {
            com.slideindex.app.service.SlideIndexAccessibilityService.edgePresentationNeedsChromeRaise()
        }
        com.slideindex.app.overlay.OverlayZOrderHooks.isFloatBallShowing = {
            com.slideindex.app.overlay.FloatBallOverlay.isShowing
        }
        com.slideindex.app.overlay.OverlayZOrderHooks.notifyPanelAttachedAboveChrome = {
            com.slideindex.app.overlay.FloatBallOverlay.notifyPanelAttachedAboveChrome()
        }
        if (AppProcess.isEngine) return

        // 预测性返回（§0.16.26）：这里**故意不写** `enableOnBackInvokedCallback`。
        // 通用做法就是"只靠 manifest 声明 true、运行时不碰它"——单一事实来源，没有时序竞争。
        // 之前按用户设置写（默认 true）会把它写成 false，于是系统退回"兼容注入 KEYCODE_BACK"，
        // 而那条注入路在魅族 21 / Android 16 上到不了 Activity 的返回分发器 → 边缘手势返回彻底失效。
        // 现在唯一的写入点是设置页那个开关（恒定写 true + 重建），冷启动不写任何东西。

        // OCR 推理固定在 :engine 进程：主进程同时也会加载 sherpa 的 ONNX Runtime，
        // 与 OCR 引擎包自带的 ONNX Runtime 同 soname，放在同一进程会互相抢占加载结果。
        // 通过 binder 把位图交给独立引擎进程，两边的 native 库互不影响。
        if (AppProcess.isMain) {
            com.slideindex.app.ocr.OcrRemoteBridge.transport =
                com.slideindex.app.engine.EngineOcrTransport(this)
        }

        // 剪贴板监听状态镜像：监听进程发布，其它进程（设置页）读。
        com.slideindex.app.clipboard.monitor.ClipboardMonitorStatusPort.start(this)

        // —— 主进程与 :overlay 共有：常驻交互（无障碍/浮层/模块桥/系统监听）需要用到的部分 ——
        deps.launcherAppsCallbackBridge.register()
        if (AppProcess.isMain) {
            // 应用语言走同步镜像，不再在主线程 runBlocking 等一次 DataStore 全量读 + 快照解析：
            // attachBaseContext 里已经 prime 过（只读一个 SharedPreferences 键），首帧语言是对的；
            // 这里这次异步读只做"对账"（LocaleManager 上一般已生效），读失败也保持已 prime 的语言，
            // 不会像旧代码那样 getOrDefault("") 把用户设置的语言重置成系统。
            deps.applicationScope.launch(Dispatchers.IO) {
                val snapshot = runCatching { deps.settingsRepository.readFreshSnapshot() }.getOrNull()
                if (snapshot != null) {
                    com.slideindex.app.ui.IconPlateModeState.init(this@SlideIndexApp)
                    com.slideindex.app.ui.IconPlateModeState.mode =
                        com.slideindex.app.settings.IconPlateMode.fromId(snapshot.iconPlateModeId)
                    // 「雾」底板的线条色 = 主题强调色，后台烘焙图标时要用
                    runCatching {
                        com.slideindex.app.ui.IconPlateModeState.fogGlyphArgb =
                            com.slideindex.app.ui.miuix.theme.resolveAppAccentArgb(
                                this@SlideIndexApp,
                                snapshot,
                            )
                    }
                }
                val language = snapshot
                    ?.let { AppUiLanguage.fromStorageTag(it.appUiLanguageTag) }
                    ?: AppLocaleApplier.currentLanguage()
                AppLocaleApplier.apply(this@SlideIndexApp, language)
            }
            startFogGlyphThemeSync()
            shizukuInitializer.start()
            moduleHookConfigSync.start()
        } else {
            // :overlay 等进程：启动期只做廉价操作，把可能阻塞的初始化挪到后台，
            // 保证前台服务的 startForeground 窗口不被挤掉。
            AppLocaleApplier.primeFromStorage(this)
            // shizukuInitializer.start() 会立刻去取 binder（= 拉起主进程并形成依赖），
            // 非主进程要等主进程稳定后再做，否则会把本进程一起搭进去。
            deps.applicationScope.launch {
                delay(SHIZUKU_DEFERRED_START_DELAY_MS)
                if (isMainProcessAlive(this@SlideIndexApp)) {
                    shizukuInitializer.start()
                }
            }
            deps.applicationScope.launch { moduleHookConfigSync.start() }
        }
        otpAutoFillStatsInstaller.install()
        otpRecordLimitsInstaller.install()
        // 「录制宏」的接线：把录制实现塞进界面侧定义的窄接口（不接线时界面会提示尚未接入）。
        com.slideindex.app.macro.MacroRecordingInstaller.install(this)
        ClipboardMonitorStartup.applicationReady = true
        // FV「自定义手势」参考实现：只注入 appContext，不读盘（手势库文件在首次访问时惰性加载）。
        FvGestureLibrary.init(this)

        // —— 仅主进程：启动期重活、调度、拉起常驻服务 ——
        // :overlay 进程不跑这些，否则它自己就成了"启动期卡顿"的下一个受害者。
        if (AppProcess.isMain) {
        // 多指手势（Shizuku evdev 观察）：只在主进程启动，避免子进程重复观察导致一次手势执行多次。
        multiTouchGestureCoordinator.start()
        // 实体按键助手（Shizuku / Root evdev 观察）：底层硬件按键监听
        physicalKeyGestureCoordinator.start()
        com.slideindex.app.ui.icon.AppIconTheme.ensureSelectedThemeEnabled(this)
        // 首帧后再做 OCR 校验与应用列表扫描，减轻装后首开卡顿
        // 延迟执行启动期重活：开机瞬间主线程若被 OCR 校验 / 应用列表扫描占住，
        // 剪贴板监听前台服务会来不及在 5 秒内 startForeground（实测过一次
        // ForegroundServiceDidNotStartInTimeException）。
        ClipboardMonitorStartup.runOnMainWhenReady {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            // 引擎包校验 + OCR 冒烟改到 :engine 进程执行（native 库与解压消耗不再压在本进程）
            com.slideindex.app.service.EngineBootService.start(this@SlideIndexApp)
            if (deps.settingsRepository.readSnapshot().onboardingCompleted) {
                deps.applicationScope.launch(Dispatchers.IO) {
                    deps.appRepository.loadApps()
                }
            }
            }, STARTUP_HEAVY_TASK_DELAY_MS)
        }
        deps.stashRepository
        deps.clipboardHistoryRepository
        // 常驻巡检：用户不开 App 时，overlay 掉线/进程被杀也能被自己拉回来。
        com.slideindex.app.service.OverlayWatchdogJobService.schedule(this)
        deps.applicationScope.launch(Dispatchers.IO) {
            val enabled = deps.settingsRepository.settings.first().serviceEnabled
            ServiceEnabledStore.write(this@SlideIndexApp, enabled)
        }
        deps.applicationScope.launch(Dispatchers.IO) {
            // 兜底清理进程被杀留下的拖拽镜像；按年龄判定，任何进程调用都安全。
            DragFileMirror.purgeOrphans(this@SlideIndexApp)
        }
        deps.applicationScope.launch {
            HistoryFloatLifecycle.syncFromSettings(this@SlideIndexApp, deps.settingsRepository)
            // 同步 IME 跟随状态：只有 clipboard_ime_auto_show=true 时才武装 IME 协调器；
            // 无障碍窗口监听服务照常运行。
            ClipboardFloatImeCoordinator.syncFromSettings(this@SlideIndexApp, deps.settingsRepository)
            OverlayServiceLifecycle.syncFromSettings(
                this@SlideIndexApp,
                deps.settingsRepository,
                accessibilityRecoverRetries = true,
            )
        }
        GestureToggleTileWarmup.requestListening(this, "appOnCreate")
        deps.applicationScope.launch {
            if (updatePreferencesStore.read().autoCheckUpdate) {
                UpdateCheckScheduler.schedule(this@SlideIndexApp)
            }
        }
        // §0.16.25：这里曾经还写一次"预测性返回"flag（读 settingsRepository.readSnapshot()），
        // 已**整段删除** —— 那个读的是异步填充的缓存，进程刚起时还是默认值 false，
        // 会把"用户其实开着"（本机就是开着）写成关；而这正是魅族返回键注入死循环的成因。
        // 现在唯一权威写入点是 attachBaseContext（读同步镜像），运行时翻转仍走
        // MainActivity.applyPredictiveBackEnabled。
            ocrEnginePackMigrationStartup.start()
            FreezerLauncherHelper.cleanupLegacyAlias(this)
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_UI_HIDDEN) {
            com.slideindex.app.clipboard.ClipboardThumbnailCache.evictAll()
            com.slideindex.app.util.GestureActionIconBitmap.evictAll()
            com.slideindex.app.util.PickerAppIconBitmap.clear()
            com.slideindex.app.ui.AppIconOverride.clear()
            com.slideindex.app.util.QuickLauncherIconResolver.clear()
            com.slideindex.app.widget.WidgetAppIconCache.clear()
            runCatching {
                if (::deps.isInitialized) {
                    deps.appRepository.clearIconCache()
                }
            }
        }
    }

    /** 主进程此刻是否活着（用 ActivityManager 查进程列表，不依赖任何跨进程通道）。 */
    private fun isMainProcessAlive(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return@runCatching false
        manager.runningAppProcesses?.any { it.processName == context.packageName } ?: false
    }.getOrDefault(false)

    fun schedulePersistWidgetPanelPages(pages: List<WidgetPanelPage>) {
        deps.widgetPanelPersistence.schedulePersist(pages)
    }

    suspend fun persistWidgetPanelPagesNow(pages: List<WidgetPanelPage>) {
        deps.widgetPanelPersistence.persistNow(pages)
    }
}
