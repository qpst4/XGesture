package com.slideindex.app.overlay

/*
 * Portions derived from SideGesture (https://github.com/aaronzzx/gulugulu)
 * Licensed under Apache-2.0. Modified for com.slideindex.app.
 */

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.gesture.GestureAnglesPreviewStore
import com.slideindex.app.monitoring.OverlayPerformanceMonitorBinding
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.GestureProfileCatalog
import com.slideindex.app.settings.withActiveGestureProfile
import com.slideindex.app.settings.withActiveFloatBallAppGestures
import android.util.Log
import com.slideindex.app.overlay.corner.CornerGestureHost
import com.slideindex.app.overlay.dragdrop.DragDropFlowController
import com.slideindex.app.service.AccessibilityRecoverNotifier
import com.slideindex.app.service.AccessibilityRecoverOutcome
import com.slideindex.app.service.ForegroundTargetTracker
import com.slideindex.app.service.OverlayService
import com.slideindex.app.service.OverlayServiceLifecycle
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.util.OverlaySuppression
import com.slideindex.app.util.OverlaySuppressionScope
import com.slideindex.app.util.OverlaySnoozeController
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.TaskManagerUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hosts edge gesture overlays on the accessibility service process (SideGesture-style).
 */
class EdgeOverlayHost(
    private val context: Context,
    private val scope: CoroutineScope,
    private val deps: AppDependencies
) {
    private var overlayManager: OverlayManager? = null
    private var floatBallController: FloatBallController? = null
    private var dockController: com.slideindex.app.overlay.dock.DockController? = null
    private var cornerGestureHost: CornerGestureHost? = null
    private var dragDropFlowController: DragDropFlowController? = null
    private var globalPressDragSource: com.slideindex.app.dragpress.GlobalPressDragSource? = null
    private var settingsJob: Job? = null
    private var capsuleLongPressSettingsJob: Job? = null
    private var appsJob: Job? = null
    /** 冰箱冻结/解冻后强制重算索引列表的订阅。 */
    private var freezerRefreshJob: Job? = null
    private var previewActive = false
    private var previewContent: LayoutPreviewContent = LayoutPreviewContent.TRIGGER_ONLY
    private var previewFocus: LayoutPreviewFocus? = null
    /** 当前已生效的「按应用分档」档 id：换档才重排，同一个档反复回调不做事。 */
    private var appliedProfileId: String? = null
    private val profileSettleHandler = Handler(Looper.getMainLooper())
    private var displayRotationMonitor: OverlayDisplayRotationMonitor? = null
    private var triggerHealJob: Job? = null
    private var linkProbeJob: Job? = null
    /** 长按文本触发规则胶囊的设置快照（触摸流回调是同步的，不能临时 suspend 读 DataStore）。 */
    @Volatile private var capsuleLongPressEnabled = false
    @Volatile private var capsuleLongPressMs =
        com.slideindex.app.link.LinkCapsuleLongPressSettings.DEFAULT_DURATION_MS

    /**
     * 是否已经用“真实设置快照”跑过一次 apply。
     *
     * 真机故障：进程/服务重建后，设置回流的第一帧可能早于宿主就绪而被丢掉，之后设置没有变化
     * 就不会再有回流 —— `OverlayManager.currentSettings` 一直停在默认值（`serviceEnabled=false`），
     * 表现是**触钮永远不挂、面板专用宿主建不出来（快速启动器点了没反应）**，
     * 只有用户手动改一次设置才恢复。这里用“主动补一次”替代等回流。
     */
    private var settingsApplied = false

    /** 最近一次真正应用出去的 serviceEnabled（用于识别“只应用过默认值”的假健康）。 */
    private var appliedServiceEnabled = false
    /** 宿主被显式 stop 后不再自动重建；租约兜底拆卸不属于此列。 */
    private var stopRequested = false

    fun start() {
        // 进程内只允许一份浮层宿主。系统重绑 / 重复 onServiceConnected 时，新宿主不能只是
        // 把旧引用覆盖掉：旧宿主的触钮捕获窗与协程会继续活着，和新宿主叠成两套完全重合的
        // 窗口（点击穿透注入的那一下会被旧层吞掉，真机表现就是「触钮消失底下还有一层」）。
        stopPreviousHostOnStart()
        stopRequested = false
        AccessibilityLink.noteAlive("host.start")
        AccessibilityLink.attachRecovery(::onAccessibilityLinkBroken)
        Log.d("XGStartup", "host.start cachedServiceEnabled=" +
            deps.settingsRepository.readSnapshot().serviceEnabled)
        startCollectorsAndLease()
        ensureStarted()
        Log.d("XGStartup", "host.start done overlayManager=${overlayManager != null}")
    }

    /**
     * 新宿主启动前回收进程内上一代宿主。
     *
     * 这是「同一进程出现两套触钮窗口」的最后一道防线：即使服务侧漏了 stop，
     * 新宿主也会在这里把旧宿主的窗口/订阅停干净，保证屏幕上永远只有一套触钮。
     */
    private fun stopPreviousHostOnStart() {
        val previous = synchronized(hostLock) {
            val existing = activeHost
            activeHost = this
            existing
        }
        if (previous == null || previous === this) return
        Log.w(TAG, "start: 上一代 EdgeOverlayHost 仍存活 → 先 stop，避免两套触钮窗口叠加")
        EdgeDiag.log("host", "start: 上一代 host 仍存活，先 stop 再启动新宿主") // i18n-ignore
        runCatching { previous.stop() }
            .onFailure { Log.e(TAG, "stop previous host failed", it) }
    }

    /**
     * 幂等创建窗口宿主。
     *
     * 租约兜底或"服务未连接"拆掉窗口后，下一次设置回流 / 预览入口会调到这里重建，
     * 避免出现"窗口被拆掉但没有任何路径重挂"的半死状态（表现为触钮、悬浮球、
     * 边角轮盘全部失灵，只能靠用户手动开关或重启恢复）。
     */
    private fun ensureStarted() {
        if (stopRequested || overlayManager != null) return
        if (!PermissionHelper.isAccessibilityServiceEnabled(context)) return
        OverlayPerformanceMonitorBinding.onOverlayShown(
            deps.settingsRepository.readSnapshot(),
            context
        )
        overlayManager = OverlayManager(
            context = context,
            appRepository = deps.appRepository,
            scope = scope,
            onShellCommandsPersist = { commands ->
                scope.launch { deps.settingsRepository.setShellCommands(commands) }
            },
            onQuickLauncherPanelItemsPersist = { panelId, items ->
                scope.launch { deps.settingsRepository.updateQuickLauncherPanelItems(panelId, items) }
            }
        )
        scope.launch(Dispatchers.Default) {
            deps.appRepository.loadApps()
        }
        // 启动期只做被动探测：不因为"预热"就把 Shizuku binder 抢过来。
        // 取 binder 会顺带拉起主进程，并让 :overlay 依赖主进程里的 provider ——
        // 覆盖安装后主进程启动慢被判死时，:overlay 会被系统连带杀掉（悬浮球消失）。
        if (TaskManagerUtil.peekPrivilegedAccess()) {
            TaskManagerUtil.warmUpPrivilegedBackend()
            // 最近任务查询的「探测」只做一次（十几种候选各跑一遍挑出最小集合）。放到启动后
            // 空闲时做，用户第一次打开任务切换器就走稳定路径；这里只预热查询方案，不缓存任务。
            TaskManagerUtil.warmRecentTasksAsync()
        }
        floatBallController = FloatBallController(context, scope, deps.settingsRepository)
        val cornerExecutor = com.slideindex.app.gesture.ActionExecutor(
            context = context,
            appRepository = deps.appRepository,
            onShellCommandsPersist = { commands ->
                scope.launch { deps.settingsRepository.setShellCommands(commands) }
            },
        )
        val cornerRunner = com.slideindex.app.overlay.panels.GestureActionRunner {
            action, settings, armed, ax, ay, side ->
            cornerExecutor.execute(
                action = action,
                settings = settings,
                longPressArmed = armed,
                anchorRawX = ax,
                anchorRawY = ay,
                panelSide = side,
            )
        }
        cornerGestureHost = CornerGestureHost(context, scope, deps.appRepository, cornerRunner).also { it.start() }
        dockController = com.slideindex.app.overlay.dock.DockController(
            hostContext = context,
            scope = scope,
            foregroundTargetFlow = ForegroundTargetTracker.target,
            onExecuteAction = { action, rawX, rawY ->
                cornerExecutor.execute(
                    action = action,
                    settings = deps.settingsRepository.readSnapshot(),
                    anchorRawX = rawX,
                    anchorRawY = rawY,
                )
            },
            onLaunchApp = { packageName, cloneUserId ->
                cornerExecutor.launchAppInUser(
                    packageName = packageName,
                    userId = cloneUserId,
                    settings = deps.settingsRepository.readSnapshot(),
                    fullscreen = true,
                )
            },
            onLaunchAppFreeform = { packageName, cloneUserId ->
                cornerExecutor.launchAppInUser(
                    packageName = packageName,
                    userId = cloneUserId,
                    settings = deps.settingsRepository.readSnapshot(),
                    fullscreen = false,
                )
            },
            onCloseApp = { packageName ->
                Thread { com.slideindex.app.util.TaskManagerUtil.removeTaskByPackage(packageName) }.start()
            },
            onForceStopApp = { packageName ->
                Thread { com.slideindex.app.util.TaskManagerUtil.forceStopPackage(packageName) }.start()
            },
            onOpenAppInfo = { packageName ->
                val intent = android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            },
            onOpenDockSettings = {
                val intent = android.content.Intent(context, com.slideindex.app.MainActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { context.startActivity(intent) }
            },
            onResolveActionLabel = { action, customLabel ->
                customLabel.takeIf { it.isNotBlank() }
                    ?: com.slideindex.app.ui.gesturepicker.gestureActionLabelText(context, action)
            },
            hasBrightnessAccess = { com.slideindex.app.util.BrightnessControlHelper.hasAccess(context) },
            readBrightnessFraction = { com.slideindex.app.util.BrightnessControlHelper.readBrightnessFraction(context) },
            writeBrightnessFraction = { fraction, duringGesture, commitAutoAdj ->
                com.slideindex.app.util.BrightnessControlHelper.writeBrightnessFraction(
                    context = context,
                    fraction = fraction,
                    duringGesture = duringGesture,
                    commitAutoAdj = commitAutoAdj,
                )
            },
            readAutoBrightnessEnabled = { com.slideindex.app.util.BrightnessControlHelper.readAutoBrightnessEnabled(context) },
            toggleAutoBrightness = { com.slideindex.app.util.BrightnessControlHelper.toggleAutoBrightness(context) },
            onQueryAppShortcuts = { packageName ->
                val merged = linkedMapOf<String, String>()
                com.slideindex.app.util.AppShortcutLoader.loadMenuShortcuts(context, packageName)
                    .forEach { item ->
                        val id = item.shortcutId?.takeIf { it.isNotBlank() } ?: return@forEach
                        com.slideindex.app.util.AppShortcutLoader.cacheShortcutForLaunch(packageName, item)
                        merged.putIfAbsent(id, item.label.ifBlank { id })
                    }
                com.slideindex.app.util.TaskManagerUtil.getPublishedShortcuts(packageName)
                    .forEach { (id, label) ->
                        if (id.isNotBlank()) {
                            merged.putIfAbsent(id, label.ifBlank { id })
                        }
                    }
                merged.entries.map { it.key to it.value }
            },
            onLaunchAppShortcut = { packageName, shortcutId ->
                Thread {
                    val resolved = com.slideindex.app.util.AppShortcutLoader.resolveShortcutForLaunch(
                        context = context,
                        packageName = packageName,
                        shortcutId = shortcutId,
                        label = shortcutId,
                    )
                    val intent = resolved.shortcutIntent
                    if (intent != null) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            com.slideindex.app.util.ShortcutLaunchDispatcher.launch(
                                context = context,
                                packageName = packageName,
                                intent = intent,
                                exportedLaunch = { target ->
                                    runCatching {
                                        context.startActivity(
                                            com.slideindex.app.service.LaunchTrampolineActivity.createIntent(
                                                context,
                                                target,
                                            ),
                                        )
                                        true
                                    }.getOrDefault(false)
                                },
                                onFailure = { failure ->
                                    com.slideindex.app.util.ShortcutLaunchDispatcher.showFailure(
                                        context,
                                        failure,
                                    )
                                },
                            )
                        }
                    } else if (!resolved.intentUris.isNullOrEmpty() || resolved.isServiceShortcut) {
                        com.slideindex.app.util.AppShortcutLoader.launchShortcut(
                            context = context,
                            packageName = packageName,
                            item = resolved,
                        )
                    } else {
                        val ok = com.slideindex.app.util.TaskManagerUtil.startPublishedShortcut(
                            packageName,
                            shortcutId,
                        )
                        if (!ok) {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                android.widget.Toast.makeText(
                                    context,
                                    com.slideindex.app.R.string.float_ball_action_failed,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                }.start()
            },
            notEnabledToastText = { context.getString(com.slideindex.app.R.string.dock_not_enabled) },
            onTakeoverHitBoxChanged = {
                com.slideindex.app.service.SlideIndexAccessibilityService.notifyDockTakeoverHitBoxChanged()
            },
        ).also { it.start() }
        dragDropFlowController = DragDropFlowController(context, scope, deps.settingsRepository).also { it.start() }
        val service = context as? android.accessibilityservice.AccessibilityService
        if (service != null) {
            val dragTarget = object : com.slideindex.app.dragpress.ContentDragTarget {
                override fun beginContentDrag(
                    clip: android.content.ClipData,
                    x: Float,
                    y: Float,
                    stillCurrent: () -> Boolean,
                    onReady: () -> Unit,
                    onFailed: (String) -> Unit
                ): Boolean = dragDropFlowController?.beginContentDrag(clip, x, y, stillCurrent, onReady, onFailed) == true

                override fun updateContentDrag(x: Float, y: Float, release: Boolean) {
                    dragDropFlowController?.updateContentDrag(x, y, release)
                }

                override fun cancelContentDrag() {
                    dragDropFlowController?.cancelContentDrag()
                }

                override fun toggleContentConversion(): Boolean =
                    dragDropFlowController?.toggleContentConversion() == true

                override fun setOnContentConvertedListener(listener: ((android.content.ClipData, android.graphics.Bitmap?) -> Unit)?) {
                    dragDropFlowController?.onContentConverted = listener
                }
            }
            globalPressDragSource = com.slideindex.app.dragpress.GlobalPressDragSource(
                service = service,
                scope = scope,
                isEnabled = {
                    val s = deps.settingsRepository.readSnapshot()
                    (s.dragDropFlowEnabled && s.dragDropFlowGlobalPressEnabled) ||
                        (capsuleLongPressEnabled && s.clipboardLinkCapsuleEnabled)
                },
                getTimeoutMs = {
                    deps.settingsRepository.readSnapshot().dragDropFlowGlobalPressTimeoutMs
                },
                isCapsuleEnabled = {
                    capsuleLongPressEnabled &&
                        deps.settingsRepository.readSnapshot().clipboardLinkCapsuleEnabled
                },
                getCapsuleTimeoutMs = { capsuleLongPressMs },
                isDragEnabled = {
                    val s = deps.settingsRepository.readSnapshot()
                    s.dragDropFlowEnabled && s.dragDropFlowGlobalPressEnabled
                },
                onLongPressText = { text, sourcePackage ->
                    val snapshot = deps.settingsRepository.readSnapshot()
                    if (snapshot.clipboardLinkCapsuleEnabled) {
                        // 开关关闭时仍走旧的单节点匹配/去重/同步时序，避免影响原有长按胶囊用户。
                        com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleCoordinator
                            .onLongPressText(
                                context.applicationContext,
                                text,
                                sourcePackage,
                                snapshot,
                            )
                    }
                },
                onReleasePickCapsuleMatch = { text, sourcePackage ->
                    val snapshot = deps.settingsRepository.readSnapshot()
                    if (!snapshot.clipboardLinkCapsuleEnabled) {
                        false
                    } else {
                        // 返回是否弹出了胶囊：命中链接/文本规则时优先留胶囊，未命中再走松手取词。
                        com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleCoordinator
                            .tryLongPressCapsule(
                                context.applicationContext,
                                text,
                                sourcePackage,
                                snapshot,
                            )
                    }
                },
                onReleasePickLoading = { x, y ->
                    val hostContext = com.slideindex.app.di.OverlayDependencyAccess.overlayHostContext() ?: context
                    FloatBallPickResultPanel.showLoading(
                        hostContext,
                        x,
                        y,
                        PickResultTextSource.A11Y,
                    )
                },
                onReleasePickDismiss = {
                    FloatBallPickResultPanel.dismiss()
                },
                onReleasePick = { x, y, origin ->
                    val snapshot = deps.settingsRepository.readSnapshot()
                    val hostContext = com.slideindex.app.di.OverlayDependencyAccess.overlayHostContext() ?: context
                    // 走与悬浮球一致的取词管线：点到控件就按控件选区，否则点周边扩小矩形；
                    // 无障碍取不到字时按设置回退 OCR，并异步识码（二维码 / 条形码）。
                    // 加载态已在松手当下弹出（onReleasePickLoading）；点选取词把 OCR 延后，面板先出、OCR 回填。
                    SlideIndexAccessibilityService.pickFloatBallOnRelease(
                        context = hostContext,
                        startX = x,
                        startY = y,
                        endX = x,
                        endY = y,
                        regionalRect = false,
                        ocrFallbackEnabled = snapshot.floatBallOcrFallbackEnabled,
                        ocrModelId = snapshot.floatBallOcrModelId,
                        preferDeferredOcr = true,
                        preferWholeTextBlock = true,
                    ) { result ->
                        // 识别期间切走应用或关掉开关：这次结果作废，避免把面板盖到别的界面。
                        val stillSameApp = SlideIndexAccessibilityService.currentForegroundPackage()
                            ?.let { it == origin } ?: true
                        val stillEnabled = deps.settingsRepository.readSnapshot().let {
                            it.dragDropFlowEnabled &&
                                it.dragDropFlowGlobalPressEnabled &&
                                it.dragDropFlowGlobalPressReleasePick
                        }
                        if (stillSameApp && stillEnabled) {
                            FloatBallPickResultPanel.showResult(
                                context = hostContext,
                                anchorX = x,
                                anchorY = y,
                                result = result,
                                initialTextMode = com.slideindex.app.overlay.pickresult.PickResultTextMode.WORD_TAP,
                            )
                        } else {
                            FloatBallPickResultPanel.dismiss()
                        }
                    }
                },
                isVibrateEnabled = {
                    deps.settingsRepository.readSnapshot().dragDropFlowGlobalPressVibrate
                },
                isImmediateEnabled = {
                    deps.settingsRepository.readSnapshot().dragDropFlowGlobalPressImmediate
                },
                isReleasePickEnabled = {
                    val s = deps.settingsRepository.readSnapshot()
                    s.dragDropFlowEnabled &&
                        s.dragDropFlowGlobalPressEnabled &&
                        s.dragDropFlowGlobalPressReleasePick
                },
                isEarlyTextEnabled = {
                    deps.settingsRepository.readSnapshot().dragDropFlowGlobalPressEarlyText
                },
                getWhitelist = {
                    val raw = deps.settingsRepository.readSnapshot().dragDropFlowGlobalPressWhitelist
                    if (raw.isBlank() || raw == "*") emptySet()
                    else raw.split('|', ',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                },
                panel = { dragTarget }
            ).also { it.start() }
        }
        displayRotationMonitor = OverlayDisplayRotationMonitor(context) {
            overlayManager?.relayoutTriggersForDisplayRotation()
            refreshOverlaySuppression()
        }.also { it.start() }
        OverlaySnoozeController.onStateChanged = {
            refreshOverlaySuppression()
        }
        // 宿主刚建好就立刻用当前快照跑一次：不能只等设置回流（首帧可能已被丢掉，
        // 见 [settingsApplied] 的说明），否则触钮/面板宿主会一直缺席到用户改一次设置。
        if (!settingsApplied) {
            runCatching { applySettingsToHosts(deps.settingsRepository.readSnapshot()) }
                .onFailure { Log.e(TAG, "initial applySettings after host start failed", it) }
        }
    }

    /** 设置 → 各宿主的唯一应用口径（设置回流与宿主首次创建共用）。 */
    private fun applySettingsToHosts(settings: AppSettings) {
        // 「按应用分档」：把前台命中的那一档贴到全局之上（没命中就是原样）。
        appliedProfileId = activeGestureProfileId(settings)
        val effectiveSettings = settings
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        floatBallController?.apply(effectiveSettings)
        dockController?.updateExcludedRecentPackages(settings.previousAppExcludedPackages)
        dockController?.setGlobalHapticEnabled(effectiveSettings.hapticEnabled)
        dockController?.setForegroundAppSuppressed(shouldSuppressDock(effectiveSettings))
        dockController?.setLockScreenActive(com.slideindex.app.util.TriggerEnvironmentState.lockScreenActive)
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.onSettingsChanged(effectiveSettings)
        updatePerformanceMonitor(effectiveSettings.debugPerformanceMonitorEnabled)
        overlayManager?.applySettings(effectiveSettings)
        settingsApplied = true
        appliedServiceEnabled = settings.serviceEnabled
        OverlayStatePort.noteSettingsApplied()
        if (KeyboardTriggerImeState.imeVisible) {
            FloatBallOverlay.onKeyboardImeChanged()
        }
        if (previewActive) {
            overlayManager?.setPreviewMode(true, previewContent, previewFocus)
        }
        // 拖拽开关不在 Gesture/Overlay 切片里（见 OverlaySettingsFlow），这里必须用
        // 同一帧快照显式传入；让它回读 readSnapshot() 会撞上仓库缓存尚未刷新的窗口。
        globalPressDragSource?.onSettingsChanged(
            enabled = (effectiveSettings.dragDropFlowEnabled &&
                effectiveSettings.dragDropFlowGlobalPressEnabled) ||
                (capsuleLongPressEnabled && effectiveSettings.clipboardLinkCapsuleEnabled),
        )
    }

    /** 一次性资源：设置/应用订阅与失联租约。窗口宿主拆掉后这些订阅仍需存活，用于触发重建。 */
    private fun startCollectorsAndLease() {
        if (triggerHealJob == null) {
            // 周期自愈：触钮"设置里开着、屏幕上没有"时自己挂回来。
            // 只发生在事件丢失/半重建之后，正常路径下是一次很便宜的判断。
            triggerHealJob = scope.launch {
                val startedAtMs = android.os.SystemClock.elapsedRealtime()
                while (isActive) {
                    // 启动期用更密的节奏：设置在进程冷启动后 1~10s 才加载完是常态，
                    // 12s 一次的节奏会让触钮比悬浮球晚十几秒才出现（真机实测 9~11s）。
                    // 启动窗口内 1.5s 一次，加载完立刻补 apply；之后恢复 12s 的日常节奏。
                    val warmingUp = android.os.SystemClock.elapsedRealtime() - startedAtMs <
                        STARTUP_WARMUP_MS
                    delay(if (warmingUp) STARTUP_HEAL_INTERVAL_MS else TRIGGER_HEAL_INTERVAL_MS)
                    if (stopRequested) return@launch
                    if (!PermissionHelper.isAccessibilityServiceEnabled(context)) continue
                    ensureStarted()
                    // 兜底：只应用过默认设置（全 false）时，用当前快照补一次。
                    // 覆盖“宿主创建时设置还没加载完、之后又没有任何设置变化”的启动窗口。
                    val snapshot = deps.settingsRepository.readSnapshot()
                    if (!settingsApplied || (snapshot.serviceEnabled && !appliedServiceEnabled)) {
                        runCatching { applySettingsToHosts(snapshot) }
                            .onFailure { Log.e(TAG, "heal fallback applySettings failed", it) }
                    }
                    runCatching { overlayManager?.healTriggerAttachments() }
                    // 悬浮球没有触钮那条“窗口没了就重挂”的路径：这里按服务代次再 apply 一次，
                    // 命中代次变化时它会自己 dismiss + 重建（幂等，正常路径下只是一次设置比对）。
                    // 必须走「全局 + 当前档」的生效设置：直接用 readSnapshot() 会在档内把悬浮球
                    // 按全局重刷（球手势/显隐/位置全部被重置），表现为档内设置隔十几秒自己变回去。
                    runCatching {
                        floatBallController?.apply(
                            deps.settingsRepository.readSnapshot()
                                .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
                                .withGestureAnglesPreview()
                                .withOverlayLayoutPreview(),
                        )
                    }
                }
            }
        }
        if (linkProbeJob == null) {
            // 进程内探活：系统摘连接**不会**回调 onUnbind，只能自己定期问一次。
            // `Service.windows` 是少数几个“连接没了就返回空列表”的只读接口，代价是一次 binder 调用。
            // 连续两次为空才判掉线，避免锁屏/窗口过渡的瞬间误伤。
            linkProbeJob = scope.launch {
                var consecutiveFailures = 0
                while (isActive) {
                    delay(LINK_PROBE_INTERVAL_MS)
                    if (stopRequested) return@launch
                    val service = SlideIndexAccessibilityService.accessibilityInstance() ?: continue
                    val windowsAlive = withContext(Dispatchers.Default) {
                        runCatching { service.windows?.isNotEmpty() == true }.getOrDefault(false)
                    }
                    if (windowsAlive) {
                        consecutiveFailures = 0
                        AccessibilityLink.noteAlive("probe")
                    } else {
                        consecutiveFailures++
                        if (consecutiveFailures >= LINK_PROBE_FAILURES_TO_BROKEN) {
                            AccessibilityLink.noteBroken(
                                "probe",
                                "windows empty for ${consecutiveFailures * LINK_PROBE_INTERVAL_MS / 1000}s",
                            )
                        }
                    }
                }
            }
        }
        if (appsJob == null) {
            appsJob = scope.launch {
                deps.appRepository.apps.collectLatest { apps ->
                    overlayManager?.syncApps(apps)
                }
            }
        }
        if (freezerRefreshJob == null) {
            freezerRefreshJob = scope.launch {
                OverlayRefreshBus.freezerChanged.collectLatest {
                    // 冻结/解冻不一定会让可启动列表立刻变化：这里强制重算索引里的冻结项。
                    overlayManager?.reloadApps()
                    overlayManager?.refreshIndexApps()
                }
            }
        }
        if (settingsJob == null) {
            settingsJob = scope.launch {
                deps.settingsRepository.settings.distinctOverlaySettings().collectLatest { settings ->
                    Log.d("XGStartup", "settings emission serviceEnabled=" +
                        settings.serviceEnabled + " manager=" + (overlayManager != null))
                    if (!PermissionHelper.isAccessibilityServiceEnabled(context)) {
                        // 服务不可用：拆掉窗口，但保留订阅，恢复后由 ensureStarted() 重建。
                        teardownOverlayWindows()
                        return@collectLatest
                    }
                    ensureStarted()
                    applySettingsToHosts(settings)
                    // 应用索引自定义（#3）存在设置里；变更后要重算索引，而不是等下次重启。
                    overlayManager?.refreshIndexApps()
                }
            }
        }
        if (capsuleLongPressSettingsJob == null) {
            capsuleLongPressSettingsJob = scope.launch(Dispatchers.Main.immediate) {
                com.slideindex.app.link.LinkRuleRepository
                    .observeCapsuleLongPressSettings(context)
                    .collectLatest { settings ->
                        capsuleLongPressEnabled = settings.enabled
                        capsuleLongPressMs = settings.durationMs
                        // 开关/时长变化时重新评估触摸流是否需要运行。
                        globalPressDragSource?.onSettingsChanged()
                    }
            }
        }
        // 租约兜底：无障碍服务被系统解绑/回收时，即使 stop() 没走到，
        // 也会由 OverlayHostLease 把这里的窗口摘掉，避免全屏直触窗留下吞触摸。
        OverlayHostLease.register(
            key = HOST_LEASE_KEY,
            // 同进程内直接看“链路是否可用”，而不是“实例还在不在”：
            // 系统摘连接时实例不会消失，只看实例就会把半死状态当成健康，永远不拆窗。
            isOwnerAlive = { SlideIndexAccessibilityService.isConnected() },
            teardown = ::teardownOverlayWindows,
        )
    }

    fun stop() {
        stopRequested = true
        AccessibilityLink.detachRecovery()
        triggerHealJob?.cancel()
        triggerHealJob = null
        linkProbeJob?.cancel()
        linkProbeJob = null
        OverlaySnoozeController.onStateChanged = null
        OverlaySnoozeController.cancel()
        OverlayPerformanceMonitorBinding.onOverlayHidden(context)
        settingsJob?.cancel()
        settingsJob = null
        capsuleLongPressSettingsJob?.cancel()
        capsuleLongPressSettingsJob = null
        appsJob?.cancel()
        appsJob = null
        freezerRefreshJob?.cancel()
        freezerRefreshJob = null
        teardownOverlayWindows()
        OverlayCompose.clearWindowContextCache()
        // 放在最后：万一上面的拆卸半途失败，租约超时还能兜底把残留窗口再摘一次。
        OverlayHostLease.unregister(HOST_LEASE_KEY)
        synchronized(hostLock) {
            if (activeHost === this) activeHost = null
        }
    }

    /**
     * 无障碍链路失效时的唯一恢复入口（由 [AccessibilityLink] 调用，已做 60s 节流）。
     *
     * 顺序刻意是“先拆、再重绑、最后提示”：
     * 1. 拆窗：当前所有浮层都建在这一代连接上，连接没了它们要么是僵尸窗口、要么再也挂不上；
     * 2. 重绑：有 WRITE_SECURE_SETTINGS（Shizuku / adb）时改写系统条目强制重绑；
     * 3. 提示：重绑失败就发一条可点击的通知 —— ColorOS 上这是唯一 100% 可靠的出路。
     */
    private fun onAccessibilityLinkBroken(reason: String) {
        scope.launch {
            Log.e(TAG, "accessibility link broken: $reason → verify before teardown")
            // 拆家之前先做一次**真实探活**。
            //
            // 单次建窗失败 / 一次动作被拒都不代表连接已经断了，而拆掉整批窗口的代价极高：
            // 触钮、悬浮球、轮盘同时消失，重绑又需要 WRITE_SECURE_SETTINGS，没有权限的用户
            // 只能手动开关一次无障碍才能恢复。探活（`Service.windows` 为空才是真断）能把
            // 绝大多数误判挡在拆窗之前。
            val service = SlideIndexAccessibilityService.accessibilityInstance()
            val windowsAlive = if (service == null) {
                false
            } else {
                withContext(Dispatchers.Default) {
                    runCatching { service.windows?.isNotEmpty() == true }.getOrDefault(false)
                }
            }
            if (windowsAlive) {
                Log.w(TAG, "link probe says alive (reason=$reason) → 撤销掉线判定，不拆窗")
                AccessibilityLink.noteAlive("recover-probe")
                AccessibilityLink.noteRecoveryResult("ok")
                return@launch
            }

            Log.e(TAG, "link probe says dead (reason=$reason) → teardown + rebind")
            runCatching { teardownOverlayWindows() }
                .onFailure { Log.e(TAG, "teardown after link broken failed", it) }
            val settings = deps.settingsRepository.readSnapshot()
            val outcome = runCatching {
                OverlayServiceLifecycle.recoverAccessibilityBindingWithRetries(context, settings)
            }.getOrNull()
            if (outcome == AccessibilityRecoverOutcome.Connected) {
                AccessibilityLink.noteAlive("recover")
                AccessibilityLink.noteRecoveryResult("ok")
                // 拆掉的窗口立刻按当前设置重挂，不等 12s 自愈巡检：
                // 否则用户看到的是"触钮没了十几秒"，很容易以为"再也回不来了"。
                runCatching { ensureStarted() }
                    .onFailure { Log.e(TAG, "rebuild overlays after recovery failed", it) }
            } else {
                Log.w(TAG, "accessibility recovery failed (outcome=$outcome), notifying user")
                AccessibilityLink.noteRecoveryResult("failed($outcome)")
                // 条目被外部删除时 notifyOffline 会因为“未启用”直接 return，用户什么都收不到；
                // 这里与 OverlayGuard / 看门狗共用同一套状态机分流。
                val decision = com.slideindex.app.service.AccessibilityRecoveryPolicy.decide(
                    com.slideindex.app.service.AccessibilityObservation(
                        nowMs = android.os.SystemClock.elapsedRealtime(),
                        appEnabled = true,
                        entryPresent = com.slideindex.app.util.PermissionHelper.isAccessibilityServiceEnabled(context),
                        connected = false,
                        stateFresh = false,
                        hasWritePermission = com.slideindex.app.util.SecureSettingsHelper.hasWriteSecureSettings(context),
                        pendingSelfRemoval = com.slideindex.app.service.AccessibilityRebindLedger.isPending(context),
                    ),
                )
                when (decision.action) {
                    com.slideindex.app.service.RecoveryAction.NotifyDisabled ->
                        runCatching { AccessibilityRecoverNotifier.notifyDisabled(context) }
                    else -> runCatching { AccessibilityRecoverNotifier.notifyOffline(context) }
                }
            }
        }
    }

    /**
     * 幂等：把本宿主创建的所有浮层窗口摘掉。
     *
     * 正常拆卸由 [stop] 调用；服务失联时由 [OverlayHostLease] 兜底调用，
     * 所以每一步都必须自己吞异常，不能因为某一步失败就漏掉后面的窗口。
     */
    private fun teardownOverlayWindows() {
        EdgeDiag.logStack(
            "host",
            "teardownOverlayWindows：拆掉整个浮层宿主（面板/触钮全没，且在重挂前不会再出现）" // i18n-ignore
        )
        runCatching { com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.dismiss() }
        runCatching { com.slideindex.app.overlay.movescreen.MoveScreenOverlay.cancel() }
        runCatching { floatBallController?.stop() }
        floatBallController = null
        runCatching { dockController?.stop() }
        dockController = null
        runCatching { cornerGestureHost?.stop() }
        cornerGestureHost = null
        runCatching { dragDropFlowController?.stop() }
        dragDropFlowController = null
        runCatching { globalPressDragSource?.close() }
        globalPressDragSource = null
        runCatching { displayRotationMonitor?.stop() }
        displayRotationMonitor = null
        runCatching { overlayManager?.destroy() }
        overlayManager = null
        OverlayService.foregroundPackage = null
        appliedProfileId = null
        settingsApplied = false
        appliedServiceEnabled = false
        profileSettleHandler.removeCallbacks(leaveProfileRunnable)
        previewActive = false
    }

    /** 输入层接管转发的触摸事件入口（system_server 模块 → app 现有手势引擎）。 */
    fun handleForwardedTouch(side: PanelSide, event: MotionEvent): Boolean =
        overlayManager?.handleForwardedTouch(side, event) ?: false

    fun cancelForwardedTouch(side: PanelSide) {
        overlayManager?.cancelForwardedTouch(side)
    }

    fun isForwardingCapable(side: PanelSide): Boolean =
        overlayManager?.isForwardingCapable(side) == true

    fun recoverTriggerInteraction(forceReAddChrome: Boolean = false) {
        overlayManager?.recoverTriggerInteraction(forceReAddChrome)
    }

    /** 硬复位取消所有侧边交互：熄屏/锁屏等硬边界与失联兜底使用。 */
    fun forceRecoverInteractionState() {
        overlayManager?.forceRecoverInteractionState()
    }

    fun onKeyboardImeChanged(visibilityChanged: Boolean = false) {
        overlayManager?.onKeyboardImeChanged(visibilityChanged)
        dockController?.setImeVisible(KeyboardTriggerImeState.imeVisible)
    }

    fun toggleDock() {
        dockController?.handleGlobalToggleDock()
    }

    fun currentDockTakeoverHitBox(): com.slideindex.app.overlay.dock.DockTakeoverHitBox? =
        dockController?.currentTakeoverHitBox()

    fun canAcceptForwardedDockTouchAt(x: Float, y: Float): Boolean =
        dockController?.canAcceptForwardedTouchAt(x, y) == true

    fun handleForwardedDockTouch(event: android.view.MotionEvent): Boolean =
        dockController?.handleForwardedTouch(event) == true

    fun cancelForwardedDockTouch() {
        dockController?.cancelForwardedTouch()
    }

    fun recreateDockForLocaleChange() {
        dockController?.recreateForLocaleChange()
    }

    fun onConfigurationChanged() {
        floatBallController?.onConfigurationChanged()
        dockController?.onConfigurationChanged()
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.onConfigurationChanged()
        RegionalPickOverlay.onConfigurationChanged()
        com.slideindex.app.overlay.movescreen.MoveScreenOverlay.onConfigurationChanged()
        overlayManager?.relayoutTriggersForConfigurationChange()
        cornerGestureHost?.onConfigurationChanged()
        refreshOverlaySuppression()
    }

    fun reloadApps() {        overlayManager?.reloadApps()
    }

    fun setPreviewMode(
        enabled: Boolean,
        content: LayoutPreviewContent = LayoutPreviewContent.TRIGGER_ONLY,
        focus: LayoutPreviewFocus? = null
    ) {
        previewActive = enabled
        previewContent = content
        previewFocus = if (enabled) focus else null
        overlayManager?.setPreviewMode(enabled, content, previewFocus)
    }

    fun setGestureAnglesPreview(angles: com.slideindex.app.gesture.GestureAngles?) {
        GestureAnglesPreviewStore.current = angles
        val settings = deps.settingsRepository.readSnapshot()
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        overlayManager?.applySettings(settings)
    }

    /** Immediate overlay response for QS tile toggles; does not wait for DataStore propagation. */
    fun applyServiceEnabledImmediate(enabled: Boolean) {
        if (overlayManager == null) {
            Log.w(TAG, "applyServiceEnabledImmediate: overlayManager null, enabled=$enabled")
            return
        }
        Log.i(TAG, "applyServiceEnabledImmediate: enabled=$enabled")
        val settings = deps.settingsRepository.readSnapshot()
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .copy(serviceEnabled = enabled)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        floatBallController?.apply(settings)
        updatePerformanceMonitor(settings.debugPerformanceMonitorEnabled)
        overlayManager?.applySettings(settings)
        cornerGestureHost?.applySettings(settings)
    }

    fun setCornerZonePreviewActive(active: Boolean) {
        ensureStarted()
        cornerGestureHost?.setZonePreviewActive(active)
    }

    fun applyCornerZonePreviewDimensions(
        verticalEdgeWidthDp: Float,
        verticalEdgeHeightDp: Float,
        horizontalEdgeWidthDp: Float,
        horizontalEdgeHeightDp: Float
    ) {
        ensureStarted()
        cornerGestureHost?.applyZonePreviewDimensions(
            verticalEdgeWidthDp,
            verticalEdgeHeightDp,
            horizontalEdgeWidthDp,
            horizontalEdgeHeightDp
        )
    }

    fun updateForegroundPackage(packageName: String?) {
        onForegroundPackageChanged(packageName)
    }

    private fun onForegroundPackageChanged(packageName: String?) {
        if (packageName.isNullOrBlank()) return
        // 同一 App 内部切页面 / 查看图片 / 弹窗会连续产生 WINDOW_STATE_CHANGED 与 WINDOWS_CHANGED：
        // 包名没变时不再穿透刷 refreshOverlaySuppression()（会连带触发锁屏查询与悬浮球重排）。
        if (OverlayService.foregroundPackage == packageName) return
        OverlayService.foregroundPackage = packageName
        overlayManager?.updateForegroundPackage(packageName)
        refreshOverlaySuppression()
        // 前台换 App = 可能换档：命中档立刻生效，离开档迟滞一下（见 syncActiveGestureProfile）。
        syncActiveGestureProfile()
    }

    /** 当前前台命中的档 id（没命中/总开关关 = null）。 */
    private fun activeGestureProfileId(settings: AppSettings = deps.settingsRepository.readSnapshot()): String? =
        GestureProfileCatalog.profileIdOfPackage(
            profiles = settings.gestureProfiles,
            enabled = settings.independentAppGestureEnabled,
            foregroundPackage = OverlayService.foregroundPackage,
        )

    /**
     * 前台 App 变化后同步「按应用分档」。
     *
     * - **进入**某个档：立刻生效（用户确实切到了那个 App，晚一点用户就会看到触钮没变）；
     * - **离开**档：迟滞 [PROFILE_SETTLE_MS] 再落回全局 —— 拉通知栏、弹键盘、Activity 过渡态的
     *   一瞬间前台包名会闪成 SystemUI/输入法，不迟滞的话触钮会跟着来回重排（肉眼可见的跳）。
     */
    private fun syncActiveGestureProfile() {
        val target = activeGestureProfileId()
        if (target == appliedProfileId) {
            profileSettleHandler.removeCallbacks(leaveProfileRunnable)
            return
        }
        profileSettleHandler.removeCallbacks(leaveProfileRunnable)
        if (target != null) {
            appliedProfileId = target
            applyEffectiveGestureSettings()
        } else {
            profileSettleHandler.postDelayed(leaveProfileRunnable, PROFILE_SETTLE_MS)
        }
    }

    /** 离开档的迟滞到点：真的落回全局。 */
    private val leaveProfileRunnable = Runnable {
        if (appliedProfileId == null) return@Runnable
        appliedProfileId = null
        applyEffectiveGestureSettings()
    }

    /** 把"全局 + 当前档"那一份重新下发给浮层（触钮几何/外观/动作与横屏那套都会跟着走）。 */
    private fun applyEffectiveGestureSettings() {
        if (!PermissionHelper.isAccessibilityServiceEnabled(context)) return
        ensureStarted()
        val settings = deps.settingsRepository.readSnapshot()
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        floatBallController?.apply(settings)
        overlayManager?.applySettings(settings)
        cornerGestureHost?.applySettings(settings)
    }

    fun refreshOverlaySuppression() {
        val settings = deps.settingsRepository.readSnapshot()
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        dockController?.setForegroundAppSuppressed(shouldSuppressDock(settings))
        dockController?.setLockScreenActive(com.slideindex.app.util.TriggerEnvironmentState.lockScreenActive)
        cornerGestureHost?.refreshSuppression()
        if (!FloatBallPickResultPanel.isShowing) {
            floatBallController?.apply(settings)
        }
        overlayManager?.onEnvironmentChanged()
        // 环境（前台应用/熄屏/桌面）变化是触钮最容易被收掉的时机：顺手检查有没有该挂没挂的边。
        overlayManager?.healTriggerAttachments()
    }

    /**
     * Dock 的按应用隐藏只查 excludedAppScopes，不沿用其它浮层的暂停/锁屏/横屏规则。
     * 其它浮层的这些规则在 OverlaySuppression 内按 scope 分流。
     */
    private fun shouldSuppressDock(settings: AppSettings): Boolean =
        OverlaySuppression.shouldSuppress(
            settings = settings,
            context = context,
            foregroundPackage = OverlayService.foregroundPackage,
            scope = OverlaySuppressionScope.DOCK,
        )

    fun recoverOverlaysIfIdle() {
        overlayManager?.recoverOverlaysIfIdle()
    }

    fun refreshTriggerVisibility() {
        overlayManager?.onEnvironmentChanged()
    }

    fun refreshTriggerVisuals() {
        overlayManager?.refreshTriggerVisuals()
    }

    fun bringEdgeChromeAbovePanels(forceReAdd: Boolean = true, sides: Set<PanelSide>? = null) {
        overlayManager?.bringEdgeChromeAbovePanels(forceReAdd, sides)
    }

    fun edgePresentationNeedsChromeRaise(): Boolean =
        overlayManager?.edgePresentationNeedsChromeRaise() == true

    fun edgePresentationHasAdjustPanel(): Boolean =
        overlayManager?.edgePresentationHasAdjustPanel() == true

    fun notifyEdgeChromeBelowPanel() {
        overlayManager?.notifyEdgeChromeBelowPanel()
    }

    fun suspendAllEdgeOverlays() {
        overlayManager?.suspendAllEdgeOverlays()
    }

    fun resumeAllEdgeOverlays() {
        overlayManager?.resumeAllEdgeOverlays()
    }

    fun suppressCaptureVisuals() {
        overlayManager?.suppressCaptureVisuals()
    }

    fun resumeCaptureVisuals() {
        overlayManager?.resumeCaptureVisuals()
    }

    fun suspendEdgeCapturesForPassthrough() {
        overlayManager?.suspendEdgeCapturesForPassthrough()
    }

    fun resumeEdgeCapturesAfterPassthrough() {
        overlayManager?.resumeEdgeCapturesAfterPassthrough()
    }

    fun dispatchExternalGestureAction(
        action: com.slideindex.app.gesture.GestureAction,
        anchorRawY: Float,
        panelSide: com.slideindex.app.overlay.PanelSide? = null
    ): Boolean =
        overlayManager?.dispatchExternalGestureAction(action, anchorRawY, panelSide) == true

    /** 手势里的「返回」在落到系统中之前，先问当前显示的边缘面板有没有自己的返回层级。 */
    fun requestEdgePanelBackIfShowing(): Boolean =
        overlayManager?.requestEdgePanelBackIfShowing() == true

    private fun updatePerformanceMonitor(enabled: Boolean) {
        OverlayPerformanceMonitorBinding.syncUserPreference(enabled, context)
    }

    fun applyOverlayLayoutPreviewSettings() {
        if (!PermissionHelper.isAccessibilityServiceEnabled(context)) return
        ensureStarted()
        val settings = deps.settingsRepository.readSnapshot()
            .withActiveGestureProfile(OverlayService.foregroundPackage)
            .withActiveFloatBallAppGestures(OverlayService.foregroundPackage)
            .withGestureAnglesPreview()
            .withOverlayLayoutPreview()
        overlayManager?.applySettings(settings)
        overlayManager?.refreshTriggerVisuals()
    }

    fun previewIndexHeightFraction(fraction: Float) {
        OverlayLayoutPreviewStore.previewIndexHeightFraction(fraction)
        applyOverlayLayoutPreviewSettings()
    }

    fun clearIndexHeightPreview() {
        OverlayLayoutPreviewStore.clearIndexSliderPreview()
        applyOverlayLayoutPreviewSettings()
    }

    /**
     * 松手提交索引高度预览：把临时值转成"待确认"，等设置落盘回流追上再撤，
     * 避免松手瞬间先按旧值重画一次。
     */
    fun commitIndexHeightPreview() {
        OverlayLayoutPreviewStore.commitIndexHeightPreview()
        applyOverlayLayoutPreviewSettings()
    }

    fun previewIndexVerticalPositionFraction(fraction: Float) {
        OverlayLayoutPreviewStore.previewIndexVerticalPositionFraction(fraction)
        applyOverlayLayoutPreviewSettings()
    }

    fun clearIndexVerticalPositionPreview() {
        OverlayLayoutPreviewStore.clearIndexSliderPreview()
        applyOverlayLayoutPreviewSettings()
    }

    /** 松手提交索引位置预览：语义同 [commitIndexHeightPreview]。 */
    fun commitIndexVerticalPositionPreview() {
        OverlayLayoutPreviewStore.commitIndexVerticalPositionPreview()
        applyOverlayLayoutPreviewSettings()
    }

    /** 索引页滑条松手（长度/位置共用）：只提交最近拖过的那一个。 */
    fun commitIndexSliderPreviews() {
        OverlayLayoutPreviewStore.commitIndexSliderPreviews()
        applyOverlayLayoutPreviewSettings()
    }

    fun mergeTriggerHandleLayoutPreview(
        side: PanelSide,
        handleId: String,
        edgeWidthDp: Float? = null,
        topFraction: Float? = null,
        bottomFraction: Float? = null,
        shortSwipeDistanceDp: Float? = null,
        longSwipeDistanceDp: Float? = null,
        design: com.slideindex.app.gesture.TriggerHandleDesign? = null
    ) {
        OverlayLayoutPreviewStore.mergeTriggerHandlePreview(
            side = side,
            handleId = handleId,
            edgeWidthDp = edgeWidthDp,
            topFraction = topFraction,
            bottomFraction = bottomFraction,
            shortSwipeDistanceDp = shortSwipeDistanceDp,
            longSwipeDistanceDp = longSwipeDistanceDp,
            design = design
        )
        applyOverlayLayoutPreviewSettings()
    }

    fun clearTriggerHandleLayoutPreview() {
        OverlayLayoutPreviewStore.clearTriggerHandlePreview()
        applyOverlayLayoutPreviewSettings()
    }

    /** 松手提交触钮预览：同 [commitIndexHeightPreview]。 */
    fun commitTriggerHandleLayoutPreview() {
        OverlayLayoutPreviewStore.commitTriggerHandlePreview()
        applyOverlayLayoutPreviewSettings()
    }

    fun clearOverlayLayoutPreview() {
        OverlayLayoutPreviewStore.clear()
        applyOverlayLayoutPreviewSettings()
    }

    private fun AppSettings.withGestureAnglesPreview(): AppSettings {
        val preview = GestureAnglesPreviewStore.current ?: return this
        return copy(edgeTrigger = edgeTrigger.copy(gestureAngles = preview))
    }

    fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent) {
        globalPressDragSource?.onWindowEvent(event)
    }

    /**
     * 屏幕/锁屏状态变化：Shizuku 触摸流是被动 evdev 流，不会随无障碍事件自动恢复。
     * 由 [com.slideindex.app.service.SlideIndexAccessibilityWatchdog] 的屏幕广播显式转达，
     * 否则锁屏后再解锁，源会一直停着（只有重建宿主才能恢复）。
     */
    fun onScreenChanged() {
        globalPressDragSource?.onScreenChanged()
    }

    private companion object {
        const val TAG = "EdgeOverlayHost"
        const val HOST_LEASE_KEY = "edge-overlay-host"

        /** 进程内当前唯一存活的浮层宿主；新宿主 start 时用它回收上一代（见 [stopPreviousHostOnStart]）。 */
        val hostLock = Any()
        var activeHost: EdgeOverlayHost? = null

        /** 触钮自愈巡检间隔：足够快（用户几乎察觉不到）又足够便宜。 */
        const val TRIGGER_HEAL_INTERVAL_MS = 12_000L

        /** 启动期自愈的加速窗口：这段时间内用 [STARTUP_HEAL_INTERVAL_MS] 的节奏。 */
        const val STARTUP_WARMUP_MS = 20_000L

        /** 启动期自愈间隔：只用来尽快补上“设置加载完但还没应用”的那一帧。 */
        const val STARTUP_HEAL_INTERVAL_MS = 1_500L

        /** 无障碍链路探活间隔（连续两次失败才判掉线，见 [LINK_PROBE_FAILURES_TO_BROKEN]）。 */
        const val LINK_PROBE_INTERVAL_MS = 15_000L

        /** 探活连续失败几次才判掉线：一次空窗口可能只是锁屏/窗口过渡的瞬态。 */
        const val LINK_PROBE_FAILURES_TO_BROKEN = 2

        /** 离开「按应用分档」的迟滞：拉通知栏/弹键盘/过渡态的前台抖动短于此值时不动触钮。 */
        const val PROFILE_SETTLE_MS = 400L
    }
}
