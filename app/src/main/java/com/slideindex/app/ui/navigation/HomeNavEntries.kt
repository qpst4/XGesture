package com.slideindex.app.ui.navigation

import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.gesture.InwardCompoundBranch
import com.slideindex.app.gesture.directionFamily
import com.slideindex.app.gesture.TriggerHandleDesign
import com.slideindex.app.gesture.TriggerRectanglePresetLogic
import com.slideindex.app.gesture.preferredTriggerMode
import com.slideindex.app.multitouch.encodePathStrokes
import com.slideindex.app.ui.MultiTouchGestureSettingsScreen
import com.slideindex.app.ui.OverlayAdvancedShimmerSettingsScreen
import com.slideindex.app.ui.OverlayMaterialSettingsScreen
import com.slideindex.app.ui.viewmodel.MultiTouchGestureViewModel
import com.slideindex.app.gesture.supportsAction
import com.slideindex.app.launcher.QuickLauncherPanelDefaults
import com.slideindex.app.overlay.LayoutPreviewContent
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.AppLaunchPolicy
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.settings.FreeWindowMode
import com.slideindex.app.settings.FreeWindowUiSettings
import com.slideindex.app.settings.GestureHintStyle
import com.slideindex.app.settings.slotAction
import com.slideindex.app.settings.activeBubbleStyle
import com.slideindex.app.settings.activeCapsuleStyle
import com.slideindex.app.settings.activeWaveStyle
import com.slideindex.app.settings.androidBackColorSource
import com.slideindex.app.settings.defaultTriggerModeFor
import com.slideindex.app.settings.descRes
import com.slideindex.app.settings.displayTriggerMode
import com.slideindex.app.settings.slotTriggerMode
import com.slideindex.app.settings.gestureConfigSide
import com.slideindex.app.settings.resolvedFreeWindowMode
import com.slideindex.app.settings.resolvedLaunchPolicy
import com.slideindex.app.settings.titleRes
import com.slideindex.app.settings.toMinimalAppSettings
import com.slideindex.app.settings.triggerHandle
import com.slideindex.app.settings.withAddedBottomTriggerHandle
import com.slideindex.app.settings.withAddedTopTriggerHandle
import com.slideindex.app.settings.withAddedTriggerHandlePair
import com.slideindex.app.settings.withDefaultTriggerModeSynced
import com.slideindex.app.settings.withGestureSlotsMirroredFromSide
import com.slideindex.app.settings.withRemovedTriggerHandle
import com.slideindex.app.settings.withSlotConfigSynced
import com.slideindex.app.settings.withSyncedTriggerHandle
import com.slideindex.app.settings.withSyncedTriggerHandleDesignState
import com.slideindex.app.settings.withTriggerAlignOppositeDesign
import com.slideindex.app.settings.withTriggerAlignOppositeGestures
import com.slideindex.app.settings.withTriggerAlignOppositeSide
import com.slideindex.app.settings.withUpdatedTriggerHandle
import com.slideindex.app.settings.withUpdatedTriggerHandleDistances
import com.slideindex.app.settings.withUpdatedTriggerHandleEdgeWidth
import com.slideindex.app.settings.withUpdatedTriggerHandleEnabled
import com.slideindex.app.ui.HapticSettingsScreen
import com.slideindex.app.ui.InteractionAppearanceSettingsScreen
import com.slideindex.app.ui.InterfaceThemeSettingsScreen
import com.slideindex.app.ui.BackgroundPermissionsScreen
import com.slideindex.app.ui.CornerGestureInteractionScreen
import com.slideindex.app.ui.CornerGestureSettingsScreen
import com.slideindex.app.ui.CornerGestureSlotsSettingsScreen
import com.slideindex.app.ui.ExcludedAppPickScreen
import com.slideindex.app.ui.ExcludedAppsScreen
import com.slideindex.app.ui.FreeWindowLayoutEditorSession
import com.slideindex.app.ui.FreeWindowSettingsScreen
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureAngleSettingsScreen
import com.slideindex.app.ui.SystemBackGestureWidthSettingsScreen
import com.slideindex.app.gesture.PointerSwipeConfig
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.PointerSwipeConfigScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.HiddenAppsScreen
import com.slideindex.app.ui.LayoutSettingsScreen
import com.slideindex.app.ui.MainScreen
import com.slideindex.app.ui.QuickLauncherPanelPickScreen
import com.slideindex.app.ui.SettingRadioRow
import com.slideindex.app.ui.SettingsRadioPickerScreen
import com.slideindex.app.ui.ShakeGestureBlacklistScreen
import com.slideindex.app.ui.SideGestureSettingsScreen
import com.slideindex.app.ui.FingertipRingSettingsScreen
import com.slideindex.app.ui.SideGestureSlotConfigScreen
import com.slideindex.app.ui.SideGestureTriggerModePickerScreen
import com.slideindex.app.ui.TriggerAppearanceSettingsScreen
import com.slideindex.app.ui.TriggerCollectionScreen
import com.slideindex.app.ui.TriggerDesignSettingsScreen
import com.slideindex.app.ui.animationstyle.AndroidBackStyleSettingsScreen
import com.slideindex.app.ui.animationstyle.AnimationStyleSelectScreen
import com.slideindex.app.ui.animationstyle.BubbleStyleSettingsScreen
import com.slideindex.app.ui.animationstyle.CapsuleStyleSettingsScreen
import com.slideindex.app.ui.animationstyle.WaveStyleSettingsScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.requestPermissionForAdjustAction
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.trigger.TriggerLandscapeOrientationEffect
import com.slideindex.app.ui.trigger.TriggerSettingsLandscapeSession
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import com.slideindex.app.ui.viewmodel.HomeDetailSettingsViewModel
import com.slideindex.app.ui.viewmodel.HomeViewModel
import com.slideindex.app.ui.viewmodel.KeepAliveSettingsViewModel
import com.slideindex.app.ui.viewmodel.MainNavHomeEffects
import com.slideindex.app.ui.viewmodel.MainNavKeepAliveEffects

fun NavEntryBuilder.homeNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.HomeMain> {
        val permissions = ctx.collectPermissions()
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val extensionHubSettings by viewModel.extensionHubSettings.collectAsStateWithLifecycle()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val keyboardTriggerBehavior = if (isLandscape) {
            gestureSettings.keyboardTriggerBehaviorLandscape
        } else {
            gestureSettings.keyboardTriggerBehaviorPortrait
        }
        val keyboardTriggerNarrowPercent = if (isLandscape) {
            gestureSettings.keyboardTriggerNarrowPercentLandscape
        } else {
            gestureSettings.keyboardTriggerNarrowPercentPortrait
        }
        // 用 rememberSaveable：旋转/配置变更重建 Activity 时保留上次判定结果，
        // 否则 `remember { false }` 会先渲染一帧「Root 未就绪」红卡片，再等 IO 检查回填。
        var privilegedAccessGranted by rememberSaveable { mutableStateOf(false) }
        var rootAccessGranted by rememberSaveable { mutableStateOf(false) }
        var privilegeStateKnown by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(appSettings.privilegeMode, permissions.shizukuGranted) {
            withContext(Dispatchers.IO) {
                // 重建 Activity 后第一次查询经常赶上 root 服务/守护进程重建，会瞬时返回 false。
                // 这里重试几次，并且「已就绪」不因单次 false 回退，避免红卡片闪一下又消失。
                var privileged = privilegedAccessGranted
                if (!privileged) {
                    repeat(3) { attempt ->
                        if (com.slideindex.app.util.TaskManagerUtil.hasPrivilegedAccess()) {
                            privileged = true
                            return@repeat
                        }
                        if (attempt < 2) Thread.sleep(200)
                    }
                }
                privilegedAccessGranted = privileged
                privilegeStateKnown = true
                rootAccessGranted = when (appSettings.privilegeMode) {
                    com.slideindex.app.settings.PrivilegeMode.ROOT -> privileged
                    com.slideindex.app.settings.PrivilegeMode.SHIZUKU -> true
                }
            }
        }
        MainScreen(
            settings = settings,
            cornerGestureSettings = overlaySettings.cornerGestureSettings,
            privilegeMode = appSettings.privilegeMode,
            privilegedAccessGranted = privilegedAccessGranted,
            rootAccessGranted = rootAccessGranted,
            privilegeStateKnown = privilegeStateKnown,
            notificationGranted = permissions.notificationGranted,
            shizukuGranted = permissions.shizukuGranted,
            accessibilityGranted = permissions.accessibilityGranted,
            overlayGranted = permissions.overlayGranted,
            batteryOptimizationExempt = permissions.batteryOptimizationExempt,
            onRequestNotification = { viewModel.requestNotificationPermission() },
            onRequestShizuku = { viewModel.requestShizuku() },
            onRequestRootAccess = { ctx.navigate(AppNavKey.HomeBackgroundPermissions) },
            onRequestAccessibility = { viewModel.openAccessibilitySettings() },
            onRequestOverlay = { ctx.openOverlaySettings() },
            onRequestBatteryOptimization = { ctx.requestBatteryOptimization() },
            onGestureEnabledChange = { enabled -> viewModel.setServiceEnabled(enabled) },
            onOpenBackgroundPermissions = { ctx.navigate(AppNavKey.HomeBackgroundPermissions) },
            onOpenAiServiceModels = { ctx.navigate(AppNavKey.AiServiceModels) },
            onOpenAiRecognition = { ctx.navigate(AppNavKey.AiServiceRecognition) },
            onOpenAiOcrRules = { ctx.navigate(AppNavKey.AiServiceOcrRules) },
            onOpenFloatBallSettings = { ctx.navigate(AppNavKey.FloatBall) },
            onOpenPickSettings = { ctx.navigate(AppNavKey.FloatBallPick) },
            pickOcrFallbackEnabled = appSettings.floatBallOcrFallbackEnabled,
            extensionHubSettings = extensionHubSettings,
            onOpenSearchPanel = { ctx.navigate(AppNavKey.SearchPanel) },
            onOpenDock = { ctx.navigate(AppNavKey.DockSettings) },
            onOpenFloatingPointer = { ctx.navigate(AppNavKey.FloatingPointer) },
            onOpenFreeWindowSettings = { ctx.navigate(AppNavKey.HomeFreeWindow) },
            onOpenExcludedAppsSettings = { ctx.navigate(AppNavKey.HomeExcludedApps) },
            onOpenPreviousAppBlacklist = { ctx.navigate(AppNavKey.HomePreviousAppBlacklist) },
            onOpenInteractionAppearanceSettings = { ctx.navigate(AppNavKey.HomeInteractionAppearance) },
            onOpenTriggerCollection = { ctx.navigate(AppNavKey.HomeTriggerCollection) },
            onOpenGestureAppProfiles = { ctx.navigate(AppNavKey.HomeGestureAppProfiles) },
            gestureAppProfileCount = appSettings.gestureProfiles.size,
            onOpenCornerWheel = { ctx.navigate(AppNavKey.HomeCornerGesture) },
            onOpenMultiTouchGesture = { ctx.navigate(AppNavKey.ExtensionMultiTouchGesture) },
            onOpenPhysicalKeySettings = { ctx.navigate(AppNavKey.PhysicalKeySettings) },
            onOpenGestureAngle = { ctx.navigate(AppNavKey.HomeGestureAngle) },
            onOpenSystemBackGestureWidth = { ctx.navigate(AppNavKey.HomeSystemBackGestureWidth) },
            onOpenAnimationStyleSelect = { ctx.navigate(AppNavKey.HomeAnimationStyleSelect) },
            onGestureHintEnabledChange = { enabled -> viewModel.setGestureHintEnabled(enabled) },
            onHideTriggerInLandscapeChange = { enabled -> viewModel.setHideTriggerInLandscape(enabled) },
            onHideTriggerOnLockScreenChange = { enabled -> viewModel.setHideTriggerOnLockScreen(enabled) },
            onHideTriggerOnLauncherChange = { enabled -> viewModel.setHideTriggerOnLauncher(enabled) },
            keyboardTriggerBehavior = keyboardTriggerBehavior,
            keyboardTriggerNarrowPercent = keyboardTriggerNarrowPercent,
            onKeyboardTriggerBehaviorChange = { behavior ->
                viewModel.setKeyboardTriggerBehavior(behavior, isLandscape)
            },
            onKeyboardTriggerNarrowPercentChange = { percent ->
                viewModel.setKeyboardTriggerNarrowPercent(percent, isLandscape)
            },
            bottomContentPadding = ctx.rootBottomContentPadding,
            bottomNavReselectCount = ctx.bottomNavReselectCount,
            onNavigateSettingsPage = { tab, key -> ctx.navigateToSettingsPage(tab, key) },
        )
    }

    hiltEntry<AppNavKey.HomeInteractionAppearance> {
        val permissions = ctx.collectPermissions()
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val keyboardTriggerBehavior = if (isLandscape) {
            gestureSettings.keyboardTriggerBehaviorLandscape
        } else {
            gestureSettings.keyboardTriggerBehaviorPortrait
        }
        val keyboardTriggerNarrowPercent = if (isLandscape) {
            gestureSettings.keyboardTriggerNarrowPercentLandscape
        } else {
            gestureSettings.keyboardTriggerNarrowPercentPortrait
        }
        val gestureActive = settings.serviceEnabled &&
            permissions.accessibilityGranted &&
            permissions.notificationGranted
        InteractionAppearanceSettingsScreen(
            settings = settings,
            gestureActive = gestureActive,
            keyboardTriggerBehavior = keyboardTriggerBehavior,
            keyboardTriggerNarrowPercent = keyboardTriggerNarrowPercent,
            onKeyboardTriggerBehaviorChange = { behavior ->
                viewModel.setKeyboardTriggerBehavior(behavior, isLandscape)
            },
            onKeyboardTriggerNarrowPercentChange = { percent ->
                viewModel.setKeyboardTriggerNarrowPercent(percent, isLandscape)
            },
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onOpenInterfaceTheme = { ctx.navigate(AppNavKey.HomeInterfaceTheme) },
            onIconPlateModeChange = viewModel::setIconPlateMode,
            onGlobalIconShapeChange = viewModel::setGlobalIconShape,
            onGlobalIconFillScaleChange = viewModel::setGlobalIconFillScale,
            onShowShortcutBadgeChange = viewModel::setShowShortcutBadge,
            showToggleStateDots = com.slideindex.app.overlay.rememberOverlayMaterialSpec().showToggleStateDots,
            onShowToggleStateDotsChange = viewModel::setShowToggleStateDots,
            showToggleStateToast = com.slideindex.app.overlay.rememberOverlayMaterialSpec().showToggleStateToast,
            onShowToggleStateToastChange = viewModel::setShowToggleStateToast,
            iconPlateMode = com.slideindex.app.settings.IconPlateMode.fromId(settings.iconPlateModeId),
            onOpenHapticSettings = { ctx.navigate(AppNavKey.HomeHapticSettings) },
            onSwipeDismissEnabledChange = viewModel::setSwipeDismissEnabled,
            onPageTransitionStyleChange = viewModel::setPageTransitionStyle,
            onPredictiveBackEnabledChange = { enabled ->
                viewModel.setPredictiveBackEnabled(enabled)
                // ⚠️ 这里**只写 true、绝不写 false**：flag 写成 false 会让系统退回"兼容注入 KEYCODE_BACK"，
                // 而那条路在真机上到不了 Activity 的返回分发器 → 边缘手势返回彻底失效（§0.16.26）。
                // 但**写 true + 重建这一次不能省**：真机实测"开关一开、跟手就回来"靠的就是这两下
                // （写完之后必须重建，新窗口才会按新 flag 记账）。
                ctx.activity.applyPredictiveBackEnabled(true)
                ctx.activity.recreateWithoutTransition()
            },
            onAppUiLanguageChange = { language ->
                viewModel.setAppUiLanguage(language)
                com.slideindex.app.util.AppLocaleApplier.apply(ctx.activity, language, refreshOverlays = true)
                ctx.activity.recreateWithoutTransition()
            },
            onOpenOverlayMaterialSettings = { ctx.navigate(AppNavKey.HomeOverlayMaterial) },
        )
    }

    hiltEntry<AppNavKey.HomeInterfaceTheme> {
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        InterfaceThemeSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeInteractionAppearance) },
            onThemeModeChange = viewModel::setThemeMode,
            onCustomColorChange = viewModel::setCustomColorEnabled,
            onDarkBackgroundStyleChange = viewModel::setDarkBackgroundStyle,
            onDynamicColorChange = viewModel::setDynamicColorEnabled,
            onThemeColorChange = viewModel::setThemeColor,
            onCmfSeedColorChange = viewModel::setCmfSeedArgb,
            onThemePaletteStyleChange = viewModel::setThemePaletteStyle,
            onThemeColorSpecChange = viewModel::setThemeColorSpec,
            onBottomNavStyleChange = viewModel::setBottomNavStyle,
            onBottomNavModeChange = viewModel::setBottomNavMode,
            onBottomNavGlassEnabledChange = viewModel::setBottomNavGlassEnabled,
            onBottomNavBlurRadiusChange = viewModel::setBottomNavBlurRadiusDp,
            onTopAppBarBlurStyleChange = viewModel::setTopAppBarBlurStyle,
            onUiDensityScaleChange = viewModel::setUiDensityScale,
            onSettingIconPlateEnabledChange = viewModel::setSettingIconPlateEnabled,
            onBottomNavBlurPreviewChange = ctx.onBottomNavBlurPreviewChange,
            onBottomNavBlurPreviewStop = ctx.onBottomNavBlurPreviewStop,
        )
    }

    hiltEntry<AppNavKey.HomeOverlayMaterial> {
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        OverlayMaterialSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.HomeInteractionAppearance) },
            backdropBlurEnabled = settings.backdropBlurEnabled,
            onBackdropBlurEnabledChange = viewModel::setBackdropBlurEnabled,
            backdropBlurRadiusDp = settings.backdropBlurRadiusDp,
            onBackdropBlurRadiusChange = viewModel::setBackdropBlurRadiusDp,
            backdropDimPercent = settings.backdropDimPercent,
            onBackdropDimPercentChange = viewModel::setBackdropDimPercent,
            overlayBlurEnabled = settings.overlayBlurEnabled,
            onOverlayBlurEnabledChange = viewModel::setOverlayBlurEnabled,
            overlayBlurRadiusDp = settings.overlayBlurRadiusDp,
            onOverlayBlurRadiusChange = viewModel::setOverlayBlurRadiusDp,
            overlayOpacityPercent = settings.overlayOpacityPercent,
            onOverlayOpacityPercentChange = viewModel::setOverlayOpacityPercent,
            overlayCornerRadiusDp = settings.overlayCornerRadiusDp,
            onOverlayCornerRadiusChange = viewModel::setOverlayCornerRadiusDp,
            overlayShadowEnabled = settings.overlayShadowEnabled,
            onOverlayShadowEnabledChange = viewModel::setOverlayShadowEnabled,
            overlayAdvancedShimmerEnabled = settings.overlayAdvancedShimmerEnabled,
            onOverlayAdvancedShimmerEnabledChange = viewModel::setOverlayAdvancedShimmerEnabled,
            onOpenAdvancedShimmerSettings = { ctx.navigate(AppNavKey.HomeOverlayAdvancedShimmer) },
            searchPanelBlurModeId = settings.searchPanelBlurModeId,
            onSearchPanelBlurModeChange = viewModel::setSearchPanelBlurMode,
            expandPanelBlurModeId = settings.expandPanelBlurModeId,
            onExpandPanelBlurModeChange = viewModel::setExpandPanelBlurMode,
            pickResultBlurModeId = settings.pickResultBlurModeId,
            onPickResultBlurModeChange = viewModel::setPickResultBlurMode,
            widgetPanelBlurModeId = settings.widgetPanelBlurModeId,
            onWidgetPanelBlurModeChange = viewModel::setWidgetPanelBlurMode,
            stashPanelBlurModeId = settings.stashPanelBlurModeId,
            onStashPanelBlurModeChange = viewModel::setStashPanelBlurMode,
        )
    }

    hiltEntry<AppNavKey.HomeOverlayAdvancedShimmer> {
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        OverlayAdvancedShimmerSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.HomeOverlayMaterial) },
            overlayBorderHighlightPercent = settings.overlayBorderHighlightPercent,
            onOverlayBorderHighlightPercentChange = viewModel::setOverlayBorderHighlightPercent,
            overlayRadialGlossPercent = settings.overlayRadialGlossPercent,
            onOverlayRadialGlossPercentChange = viewModel::setOverlayRadialGlossPercent,
            overlayVerticalGlossPercent = settings.overlayVerticalGlossPercent,
            onOverlayVerticalGlossPercentChange = viewModel::setOverlayVerticalGlossPercent,
        )
    }

    hiltEntry<AppNavKey.HomeBackgroundPermissions> {
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val homeViewModel: HomeViewModel =
            hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
                factory.create(homeEffects)
            }
        val keepAliveEffects = remember(ctx) { MainNavKeepAliveEffects(ctx) }
        val keepAliveViewModel: KeepAliveSettingsViewModel =
            hiltViewModel<KeepAliveSettingsViewModel, KeepAliveSettingsViewModel.Factory> { factory ->
                factory.create(keepAliveEffects)
            }
        val appSettings by homeViewModel.settings.collectAsStateWithLifecycle()
        val keepAliveSettings by keepAliveViewModel.keepAliveUiSettings.collectAsStateWithLifecycle()
        val permissions = ctx.collectPermissions()
        var rootAvailable by remember { mutableStateOf(false) }
        var shizukuReady by remember { mutableStateOf(false) }
        val privilegeScope = rememberCoroutineScope()
        // 用 LifecycleResumeEffect 而不是 LaunchedEffect：从 KernelSU / Magisk 授权回来时
        // 页面仍在组合里，LaunchedEffect 的 key 不变就不会重跑，状态会一直停在“未就绪”。
        LifecycleResumeEffect(appSettings.privilegeMode) {
            privilegeScope.launch {
                withContext(Dispatchers.IO) {
                    shizukuReady = com.slideindex.app.util.TaskManagerUtil.hasShizukuPermission()
                    rootAvailable =
                        if (appSettings.privilegeMode == com.slideindex.app.settings.PrivilegeMode.ROOT) {
                            com.slideindex.app.util.TaskManagerUtil.hasPrivilegedAccess()
                        } else {
                            false
                        }
                }
            }
            onPauseOrDispose { }
        }
        BackgroundPermissionsScreen(
            privilegeMode = appSettings.privilegeMode,
            shizukuGranted = shizukuReady,
            rootAvailable = rootAvailable,
            permissions = permissions,
            hideFromRecents = keepAliveSettings.hideFromRecents,
            accessibilityKeepAliveEnabled = keepAliveSettings.accessibilityKeepAliveEnabled,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onPrivilegeModeChange = homeViewModel::setPrivilegeMode,
            onRequestShizuku = { ctx.requestShizuku() },
            onRequestNotification = { homeViewModel.requestNotificationPermission() },
            onRequestBatteryOptimization = { ctx.requestBatteryOptimization() },
            onRequestAutoStart = { ctx.openAutoStartSettings() },
            onHideFromRecentsChange = keepAliveViewModel::setHideFromRecents,
            onAccessibilityKeepAliveChange = keepAliveViewModel::setAccessibilityKeepAliveEnabled,
            onRequestSecureSettingsGrant = { ctx.requestSecureSettingsGrant() },
            onRequestReadLogsGrant = { ctx.requestReadLogsGrant() },
        )
    }

    hiltEntry<AppNavKey.HomeHapticSettings> {
        val homeEffects = remember(ctx) { MainNavHomeEffects(ctx) }
        val viewModel: HomeViewModel = hiltViewModel<HomeViewModel, HomeViewModel.Factory> { factory ->
            factory.create(homeEffects)
        }
        val settings by viewModel.homeMainSettings.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LaunchedEffect(Unit) { DockSettingsStore.read(context) }
        val dockConfig by DockSettingsStore.config.collectAsStateWithLifecycle()
        HapticSettingsScreen(
            settings = settings,
            dockHapticEnabled = dockConfig.dockHapticEnabled,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeInteractionAppearance) },
            onHapticEnabledChange = viewModel::setHapticEnabled,
            onHapticStrengthChange = viewModel::setHapticStrength,
            onHapticShortThresholdEnabledChange = viewModel::setHapticShortThresholdEnabled,
            onHapticCompoundTurnEnabledChange = viewModel::setHapticCompoundTurnEnabled,
            onHapticReturnSwipeEnabledChange = viewModel::setHapticReturnSwipeEnabled,
            onHapticHoverEnabledChange = viewModel::setHapticHoverEnabled,
            onHapticLongPressEnabledChange = viewModel::setHapticLongPressEnabled,
            onHapticLongThresholdEnabledChange = viewModel::setHapticLongThresholdEnabled,
            onHapticSlotLetterEnabledChange = viewModel::setHapticSlotLetterEnabled,
            onHapticSlotAppEnabledChange = viewModel::setHapticSlotAppEnabled,
            onHapticConfirmLaunchEnabledChange = viewModel::setHapticConfirmLaunchEnabled,
            onHapticActionConfirmEnabledChange = viewModel::setHapticActionConfirmEnabled,
            onDockHapticEnabledChange = { enabled ->
                DockSettingsStore.update(context) { it.copy(dockHapticEnabled = enabled) }
            },
        )
    }

    hiltEntry<AppNavKey.HomeExcludedApps> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        ExcludedAppsScreen(
            settings = settings,
            usageAccessGranted = permissions.usageAccessGranted,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onRequestUsageAccess = { ctx.openUsageAccessSettings() },
            onOpenAddApp = { ctx.navigate(AppNavKey.HomeExcludedAppsPick) },
            onRemoveExcludedApp = { packageName -> viewModel.removeExcludedTriggerApp(packageName) },
            onExcludedAppScopesChange = { packageName, scopes ->
                viewModel.setExcludedAppScopes(packageName, scopes)
            },
        )
    }

    hiltEntry<AppNavKey.HomeExcludedAppsPick> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ExcludedAppPickScreen(
            excludedPackages = settings.excludedAppScopes.keys,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeExcludedApps) },
            onConfirmAdd = { packageName, scopes ->
                viewModel.addExcludedTriggerApp(packageName)
                viewModel.setExcludedAppScopes(packageName, scopes)
            },
        )
    }

    hiltEntry<AppNavKey.HomeFreeWindow> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val freeWindowSettings by viewModel.freeWindowUiSettings.collectAsStateWithLifecycle()
        val settings = freeWindowSettings.toMinimalAppSettings()
        FreeWindowSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onEnabledChange = viewModel::setFreeWindowEnabled,
            onLongPressDurationChange = viewModel::setLongPressLaunchDurationMs,
            onLaunchPolicyChange = viewModel::setAppLaunchPolicyId,
            onFollowTriggerSideChange = viewModel::setFreeWindowFollowTriggerSide,
            onOpenMode = { ctx.navigate(AppNavKey.HomeFreeWindowMode) },
            onOpenLayoutEditor = { FreeWindowLayoutEditorSession.open() },
        )
    }

    hiltEntry<AppNavKey.HomeFreeWindowMode> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val freeWindowSettings by viewModel.freeWindowUiSettings.collectAsStateWithLifecycle()
        val settings = freeWindowSettings.toMinimalAppSettings()
        val selectedMode = settings.resolvedFreeWindowMode()
        val freeWindowModeItems = buildList {
            FreeWindowMode.entries.forEach { mode ->
                add(
                    settingsCardScopeItem("mode-${mode.id}") {
                        SettingRadioRow(
                            title = ctx.activity.getString(mode.titleRes),
                            subtitle = ctx.activity.getString(mode.descRes),
                            selected = mode.id == selectedMode.id,
                            onClick = {
                                viewModel.setFreeWindowModeId(mode.id)
                                ctx.navigateBackTo(AppNavKey.HomeFreeWindow)
                            },
                        )
                    },
                )
            }
        }
        SettingsRadioPickerScreen(
            title = ctx.activity.getString(com.slideindex.app.R.string.free_window_mode_dialog_title),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeFreeWindow) },
            items = freeWindowModeItems,
        )
    }

    hiltEntry<AppNavKey.HomeTriggerCollection> {
        HomeTriggerCollectionRoute(ctx, AppNavKey.HomeTriggerCollection)
    }

    hiltEntry<AppNavKey.HomeTriggerCollectionLandscape> {
        HomeTriggerCollectionRoute(ctx, AppNavKey.HomeTriggerCollectionLandscape, initialManualLandscapeOverride = true)
    }

    gestureAppProfileNavEntries(ctx)

    multiTouchNavEntries(ctx, AppNavKey.HomeMain)
    physicalKeyNavEntries(ctx, AppNavKey.HomeMain)

    hiltEntry<AppNavKey.HomeCornerGesture> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings().copy(
            cornerGestureSettings = overlaySettings.cornerGestureSettings,
        )
        val permissions = ctx.collectPermissions()
        CornerGestureSettingsScreen(
            settings = settings,
            serviceEnabled = ctx.gestureActive(gestureSettings.serviceEnabled, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onEnabledChange = viewModel::setCornerGestureEnabled,
            onLeftEnabledChange = viewModel::setCornerGestureLeftEnabled,
            onRightEnabledChange = viewModel::setCornerGestureRightEnabled,
            onOpenInteractionAppearance = { ctx.navigate(AppNavKey.HomeCornerGestureInteraction) },
            onOpenSlots = { ctx.navigate(AppNavKey.HomeCornerGestureSlots) },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInteraction> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings().copy(
            cornerGestureSettings = overlaySettings.cornerGestureSettings,
        )
        val permissions = ctx.collectPermissions()
        CornerGestureInteractionScreen(
            settings = settings,
            serviceEnabled = ctx.gestureActive(gestureSettings.serviceEnabled, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeCornerGesture) },
            onVerticalEdgeWidthChange = viewModel::setCornerGestureVerticalEdgeWidthDp,
            onVerticalEdgeHeightChange = viewModel::setCornerGestureVerticalEdgeHeightDp,
            onHorizontalEdgeWidthChange = viewModel::setCornerGestureHorizontalEdgeWidthDp,
            onHorizontalEdgeHeightChange = viewModel::setCornerGestureHorizontalEdgeHeightDp,
            onZonePreviewStart = { ctx.startCornerZonePreview() },
            onZonePreviewStop = { ctx.stopCornerZonePreview() },
            onZonePreviewDimensionsChange = { vWidth, vHeight, hWidth, hHeight ->
                ctx.updateCornerZonePreview(vWidth, vHeight, hWidth, hHeight)
            },
            onTriggerSlopChange = viewModel::setCornerGestureTriggerSlopDp,
            onHideInLandscapeChange = viewModel::setCornerGestureHideInLandscape,
            onLandscapePreventFalseTouchChange = viewModel::setCornerGestureLandscapePreventFalseTouch,
            onOverrideSystemNavChange = viewModel::setCornerGestureOverrideSystemNav,
            onInnerDiameterChange = viewModel::setCornerGestureInnerDiameterDp,
            onCornerOffsetXChange = viewModel::setCornerGestureOffsetXDp,
            onCornerOffsetYChange = viewModel::setCornerGestureOffsetYDp,
            onRingSpacingChange = viewModel::setCornerGestureRingSpacingDp,
            onBubbleSizeChange = viewModel::setCornerGestureBubbleSizeDp,
            onSlotIconShapeChange = viewModel::setCornerGestureSlotIconShape,
            onCancelOutsideWheelChange = viewModel::setCornerGestureCancelOutsideWheel,
            onProgressiveLayersChange = viewModel::setCornerGestureProgressiveLayers,
            onSlotHapticChange = viewModel::setCornerGestureSlotHaptic,
            onShowSelectedNameChange = viewModel::setCornerGestureShowSelectedName,
            onShowEditButtonChange = viewModel::setCornerGestureShowEditButton,
            onSelectedHintIconSizeChange = viewModel::setCornerGestureSelectedHintIconSizeDp,
            onBackgroundStyleChange = viewModel::setCornerGestureBackgroundStyle,
            onBlurDpChange = viewModel::setCornerGestureBlurDp,
            onDimPercentChange = viewModel::setCornerGestureDimPercent,
            onFollowGlobalMaterialChange = viewModel::setCornerGestureFollowGlobalMaterial,
            onBlurWheelOnlyChange = viewModel::setCornerGestureBlurWheelOnly,
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureSlots> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings().copy(
            cornerGestureSettings = overlaySettings.cornerGestureSettings,
        )
        val permissions = ctx.collectPermissions()
        CornerGestureSlotsSettingsScreen(
            settings = settings,
            serviceEnabled = ctx.gestureActive(gestureSettings.serviceEnabled, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeCornerGesture) },
            onUnifiedSlotsChange = viewModel::setCornerGestureUnifiedSlots,
            onLayerCountChange = viewModel::setCornerGestureWheelLayerCount,
            onLayerSlotCountsChange = viewModel::setCornerLayerSlotCounts,
            onOpenInnerZoneActionPick = { ctx.navigate(AppNavKey.HomeCornerGestureInnerZoneActionPick) },
            onOpenLeftSlotActionPick = { slotIndex ->
                ctx.navigate(AppNavKey.HomeCornerGestureSlotEditor("left", slotIndex))
            },
            onOpenRightSlotActionPick = { slotIndex ->
                ctx.navigate(AppNavKey.HomeCornerGestureSlotEditor("right", slotIndex))
            },
            onEmptySlotBehaviorChange = viewModel::setCornerGestureEmptySlotBehavior,
            onOpenAutoFillBlacklist = { ctx.navigate(AppNavKey.LauncherAutoFillBlacklist) },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZoneActionPick> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val corner = overlaySettings.cornerGestureSettings
        val returnKey = AppNavKey.HomeCornerGestureSlots
        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SWIPE_IN,
            current = corner.innerZoneAction,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.CornerInnerZone),
            onDismiss = { ctx.navigateBackTo(returnKey) },
            onSelect = { action ->
                viewModel.setCornerGestureInnerZoneAction(action)
                ctx.navigateBackTo(returnKey)
            },
            onOpenMyShortcuts = { ctx.navigate(AppNavKey.HomeCornerGestureInnerZoneMyShortcuts) },
            onOpenPresetShortcuts = { ctx.navigate(AppNavKey.HomeCornerGestureInnerZonePresetShortcuts) },
            onOpenPickApp = { ctx.navigate(AppNavKey.HomeCornerGestureInnerZonePickApp) },
            onOpenExecuteShellCommand = { cmd -> ctx.navigate(AppNavKey.HomeCornerGestureInnerZoneShellCommand(cmd)) },
            onOpenSimulateKeyEvent = { keyEvent ->
                ctx.navigate(
                    AppNavKey.HomeCornerGestureInnerZoneSimulateKeyEvent(
                        initialKeyCode = keyEvent.keyCode,
                        initialKeyName = keyEvent.keyName,
                        initialIsLongPress = keyEvent.isLongPress,
                    ),
                )
            },
            includeCornerInnerZoneActions = true,
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZoneMyShortcuts> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val corner = overlaySettings.cornerGestureSettings
        val returnKey = AppNavKey.HomeCornerGestureInnerZoneActionPick
        MyShortcutsFolderScreen(
            activityShortcuts = appSettings.activityShortcuts,
            onBack = { ctx.navigateBackTo(returnKey) },
            onBrowseNewShortcut = { ctx.navigate(AppNavKey.HomeCornerGestureInnerZonePickApp) },
            currentAction = corner.innerZoneAction,
            onSelectRadio = { action ->
                viewModel.setCornerGestureInnerZoneAction(action)
                ctx.navigateBackTo(AppNavKey.HomeCornerGestureSlots)
            },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZonePresetShortcuts> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val corner = overlaySettings.cornerGestureSettings
        val returnKey = AppNavKey.HomeCornerGestureInnerZoneActionPick
        PresetShortcutsFolderScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            currentAction = corner.innerZoneAction,
            onSelectRadio = { action ->
                viewModel.setCornerGestureInnerZoneAction(action)
                ctx.navigateBackTo(AppNavKey.HomeCornerGestureSlots)
            },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZonePickApp> {
        val returnKey = AppNavKey.HomeCornerGestureInnerZoneActionPick
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                ctx.navigate(AppNavKey.HomeCornerGestureInnerZonePickActivity(app.packageName))
            },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZonePickActivity> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        ActivityShortcutPickActivityScreen(
            packageName = key.packageName,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelectActivity = { activity ->
                viewModel.setCornerGestureInnerZoneAction(
                    GestureAction.LaunchShortcut.component(
                        "${activity.packageName}/${activity.className}",
                        activity.label,
                    ),
                )
                ctx.navigateBackTo(AppNavKey.HomeCornerGestureSlots)
            },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZoneShellCommand> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.HomeCornerGestureSlots
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = appSettings.shellCommands,
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { command ->
                viewModel.setCornerGestureInnerZoneAction(GestureAction.ExecuteShellCommand(command))
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    cornerGestureSlotNavEntries(ctx)

    hiltEntry<AppNavKey.HomeSideGestures> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val canChangePassthrough = side.isHorizontalEdge && key.profileId == null
        SideGestureSettingsScreen(
            side = side,
            handleId = key.handleId,
            settings = settings,
            layoutPreviewVisible = ctx.backStack.currentAppNavKey() == key,
            serviceEnabled = true,
            onPassthroughChange = if (canChangePassthrough) {
                { enabled -> viewModel.setTriggerPassthrough(side, key.handleId, enabled) }
            } else {
                null
            },
            onBack = {
                ctx.stopTriggerPreview()
                ctx.navigateBackTo(triggerScope.collectionKey)
            },
            onPreviewStart = {
                ctx.startFocusedTriggerPreview(side, key.handleId, drawInOverlay = !canChangePassthrough)
            },
            onPreviewStop = {
                ctx.releaseFocusedTriggerPreview()
            },
            onOpenAppearanceSettings = {
                ctx.navigate(
                    AppNavKey.HomeSideGesturesAppearance(key.side, key.handleId, key.profileId),
                )
            },
            onOpenDesignSettings = {
                ctx.navigate(
                    AppNavKey.HomeSideGesturesDesign(key.side, key.handleId, key.profileId),
                )
            },
            onOpenDefaultModePick = {
                ctx.navigate(
                    AppNavKey.HomeSideGesturesDefaultMode(key.side, key.handleId, key.profileId),
                )
            },
            onOpenSlotConfig = { trigger ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotConfig(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = trigger.id,
                        profileId = key.profileId,
                    ),
                )
            },
            // 长按「粘贴」：复制来的「操作类型 + 触发模式」写进目标槽位。
            // 档内与全局各写一份（两种实现必须逐字对齐，见 TriggerEditScope.mutate）。
            onApplySlotConfig = { trigger, action, mode ->
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, mode, key.handleId) }
            },
            onAlignOppositeGesturesChange = { enabled, mirrorSourceSide ->
                if (enabled && mirrorSourceSide != null) {
                    triggerScope.mutate(
                        optimistic = true,
                        global = {
                            viewModel.setTriggerAlignOppositeGestures(
                                key.handleId,
                                mirrorSourceSide,
                                true,
                            )
                        },
                    ) { working ->
                        var updated = working.withTriggerAlignOppositeGestures(key.handleId, true)
                        if (mirrorSourceSide.isHorizontalEdge) {
                            // 镜像本身已包含"把该侧默认触发模式同步过去"，与 EdgeSettingsMutator 一致。
                            updated = updated.withGestureSlotsMirroredFromSide(
                                mirrorSourceSide,
                                key.handleId,
                            )
                        }
                        updated
                    }
                } else if (!enabled) {
                    triggerScope.mutate(
                        optimistic = true,
                        global = {
                            viewModel.setTriggerAlignOppositeGestures(key.handleId, side, false)
                        },
                    ) { it.withTriggerAlignOppositeGestures(key.handleId, false) }
                }
            },
            onSwipeHoverDurationChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setSwipeHoverDurationMs(value) },
                ) { it.withSwipeHoverDurationMs(value) }
            },
            onEdgeLongPressChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setEdgeLongPressMs(value) },
                ) { it.copy(edgeTrigger = it.edgeTrigger.copy(edgeLongPressMs = value)) }
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGesturesDefaultMode> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val gesturesKey = AppNavKey.HomeSideGestures(key.side, key.handleId, key.profileId)
        SideGestureTriggerModePickerScreen(
            title = ctx.activity.getString(com.slideindex.app.R.string.default_trigger_mode),
            current = settings.defaultTriggerModeFor(configSide),
            action = GestureAction.None,
            trigger = GestureTriggerType.SHORT_SWIPE_IN,
            includeDefaultOption = false,
            onBack = { ctx.navigateBackTo(gesturesKey) },
            onSelect = { mode ->
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setDefaultTriggerMode(side, mode, key.handleId) },
                ) { it.withDefaultTriggerModeSynced(side, mode, key.handleId) }
                ctx.navigateBackTo(gesturesKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotConfig> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val gesturesKey = AppNavKey.HomeSideGestures(key.side, key.handleId, key.profileId)
        SideGestureSlotConfigScreen(
            side = side,
            handleId = key.handleId,
            trigger = trigger,
            settings = settings,
            profileId = key.profileId,
            onBack = { ctx.navigateBackTo(gesturesKey) },
            onOpenActionPick = { tierTrigger ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotActionPick(
                        key.side,
                        key.handleId,
                        tierTrigger.id,
                        key.profileId,
                    ),
                )
            },
            onOpenModePick = { tierTrigger ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotModePick(
                        key.side,
                        key.handleId,
                        tierTrigger.id,
                        key.profileId,
                    ),
                )
            },
            onTriggerModeChange = { tierTrigger, mode ->
                val configSide = settings.gestureConfigSide(side, key.handleId)
                val currentAction = settings.slotAction(configSide, tierTrigger, key.handleId)
                triggerScope.mutate(
                    optimistic = true,
                    global = {
                        viewModel.setSlotConfig(side, tierTrigger, currentAction, mode, key.handleId)
                    },
                ) {
                    it.withSlotConfigSynced(side, tierTrigger, currentAction, mode, key.handleId)
                }
            },
            onClearAction = { tierTrigger ->
                val noneAction = GestureAction.None
                val releaseMode = GestureTriggerMode.ON_RELEASE
                triggerScope.mutate(
                    optimistic = true,
                    global = {
                        viewModel.setSlotConfig(side, tierTrigger, noneAction, releaseMode, key.handleId)
                    },
                ) {
                    it.withSlotConfigSynced(side, tierTrigger, noneAction, releaseMode, key.handleId)
                }
            },
            onOpenShellCommand = { tierTrigger, command ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotShellCommand(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = tierTrigger.id,
                        initialCommand = command,
                        profileId = key.profileId,
                    ),
                )
            },
            onOpenQuickLauncherPanel = { tierTrigger, panelId ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotQuickLauncherPanel(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = tierTrigger.id,
                        panelId = panelId,
                        profileId = key.profileId,
                    ),
                )
            },
            onOpenFingertipRingConfig = { tierTrigger ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureFingertipRing(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = tierTrigger.id,
                        profileId = key.profileId,
                    ),
                )
            },
            onTriggerDoubleTapIntervalChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerDoubleTapIntervalMs(value) },
                ) { it.withTriggerDoubleTapIntervalMs(value) }
            },
            appCarouselSettings = settings.appCarouselSwitcher,
            onAppCarouselSettingsChange = viewModel::setAppCarouselSwitcherSettings,
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotQuickLauncherPanel> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        QuickLauncherPanelPickScreen(
            settings = settings,
            currentPanelId = key.panelId,
            onBack = { ctx.navigateBackTo(slotConfigKey) },
            onSelect = { panel ->
                val action = GestureAction.QuickLauncher(panel.id)
                val mode = settings.slotTriggerMode(configSide, trigger, key.handleId)
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, mode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    /*
     * 指环的槽位动作（`fingertipRingSlotActions` / 半径 / 图标尺寸 / 槽位数）**不在档快照里**：
     * 它们是全局设置。所以档内那四页一律不可达——槽位配置页里对应的入口在档内被置灰并注明
     * 「全局设置，档内不适用」（见 `SideGestureSlotConfigScreen`）；这里再兜一道，万一被走到
     * 就直接退回触钮集合页，绝不在档内改到全局。
     */
    hiltEntry<AppNavKey.HomeSideGestureFingertipRing> { key ->
        if (key.profileId != null) {
            GestureProfileGlobalOnlyRedirect(ctx, key.profileId)
            return@hiltEntry
        }
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        FingertipRingSettingsScreen(
            settings = appSettings,
            onBack = {
                ctx.navigateBackTo(
                    AppNavKey.HomeSideGestureSlotConfig(key.side, key.handleId, key.triggerId),
                )
            },
            onSlotCountChange = viewModel::setFingertipRingSlotCount,
            onOrbitRadiusChange = viewModel::setFingertipRingOrbitRadiusPx,
            onIconSizeChange = viewModel::setFingertipRingIconSizePx,
            onOpenSlotActionPick = { slotIndex ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureFingertipRingSlotActionPick(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = key.triggerId,
                        slotIndex = slotIndex,
                    ),
                )
            },
            onOpenShellCommand = { slotIndex, command ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureFingertipRingShellCommand(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = key.triggerId,
                        slotIndex = slotIndex,
                        initialCommand = command,
                    ),
                )
            },
            onOpenSwipeConfig = { slotIndex ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureFingertipRingSwipeConfig(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = key.triggerId,
                        slotIndex = slotIndex,
                    ),
                )
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureFingertipRingSlotActionPick> { key ->
        if (key.profileId != null) {
            GestureProfileGlobalOnlyRedirect(ctx, key.profileId)
            return@hiltEntry
        }
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.HomeSideGestureFingertipRing(key.side, key.handleId, key.triggerId)
        val current = appSettings.fingertipRingSlotActions.getOrElse(key.slotIndex) { GestureAction.None }
        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SWIPE_IN,
            current = current,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.FingertipRing),
            onDismiss = { ctx.navigateBackTo(returnKey) },
            onSelect = { action ->
                if (action is GestureAction.SimulatePointerSwipe) {
                    ctx.navigate(
                        AppNavKey.HomeSideGestureFingertipRingSwipeConfig(
                            key.side, key.handleId, key.triggerId, key.slotIndex,
                        ),
                    )
                } else {
                    viewModel.setFingertipRingSlotAction(key.slotIndex, action)
                    ctx.navigateBackTo(returnKey)
                }
            },
            onOpenExecuteShellCommand = { cmd ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureFingertipRingShellCommand(
                        key.side, key.handleId, key.triggerId, key.slotIndex, cmd,
                    ),
                )
            },
            onOpenMyShortcuts = {},
            onOpenPresetShortcuts = {},
            onOpenPickApp = {},
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureFingertipRingShellCommand> { key ->
        if (key.profileId != null) {
            GestureProfileGlobalOnlyRedirect(ctx, key.profileId)
            return@hiltEntry
        }
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.HomeSideGestureFingertipRing(key.side, key.handleId, key.triggerId)
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = appSettings.shellCommands,
            onBack = { ctx.navigateBackTo(returnKey) },
            onConfirm = { command ->
                viewModel.setFingertipRingSlotAction(key.slotIndex, GestureAction.ExecuteShellCommand(command))
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureFingertipRingSwipeConfig> { key ->
        if (key.profileId != null) {
            GestureProfileGlobalOnlyRedirect(ctx, key.profileId)
            return@hiltEntry
        }
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val appSettings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.HomeSideGestureFingertipRing(key.side, key.handleId, key.triggerId)
        val current = appSettings.fingertipRingSlotActions.getOrElse(key.slotIndex) {
            GestureAction.SimulatePointerSwipe()
        }
        val initial = (current as? GestureAction.SimulatePointerSwipe)?.config
            ?: PointerSwipeConfig()
        PointerSwipeConfigScreen(
            initialConfig = initial,
            onBack = { ctx.navigateBackTo(returnKey) },
            onConfirm = { config ->
                viewModel.setFingertipRingSlotAction(
                    key.slotIndex,
                    GestureAction.SimulatePointerSwipe(config),
                )
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotActionPick> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val context = LocalContext.current
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val currentAction = settings.slotAction(configSide, trigger, key.handleId)
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        val resolvedMode = settings.displayTriggerMode(configSide, trigger, key.handleId)
        GestureActionPickerScreen(
            trigger = trigger,
            current = currentAction,
            catalogPolicy = ActionPickerCatalogPolicy.EdgeGesture,
            onDismiss = { ctx.navigateBackTo(slotConfigKey) },
            onSelect = { action ->
                requestPermissionForAdjustAction(context, action)
                val resolved = when (action) {
                    is GestureAction.QuickLauncher -> {
                        val panelId = action.panelId.ifBlank {
                            QuickLauncherPanelDefaults.effectivePanels(settings.quickLauncherPanels).first().id
                        }
                        action.copy(panelId = panelId)
                    }
                    else -> action
                }
                val mode = if (!resolvedMode.supportsAction(resolved, trigger)) {
                    resolved.preferredTriggerMode(trigger) ?: GestureTriggerMode.ON_RELEASE
                } else {
                    storedMode
                }
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, resolved, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, resolved, mode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
            onOpenMyShortcuts = {
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotMyShortcuts(
                        key.side, key.handleId, key.triggerId, key.profileId,
                    ),
                )
            },
            onOpenPresetShortcuts = {
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotPresetShortcuts(
                        key.side, key.handleId, key.triggerId, key.profileId,
                    ),
                )
            },
            onOpenPickApp = {
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotPickApp(
                        key.side, key.handleId, key.triggerId, key.profileId,
                    ),
                )
            },
            onOpenExecuteShellCommand = { cmd ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotShellCommand(
                        key.side, key.handleId, key.triggerId, cmd, key.profileId,
                    ),
                )
            },
            onOpenSimulateKeyEvent = { keyEvent ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotSimulateKeyEvent(
                        key.side,
                        key.handleId,
                        key.triggerId,
                        keyEvent.keyCode,
                        keyEvent.keyName,
                        keyEvent.isLongPress,
                        key.profileId,
                    ),
                )
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotMyShortcuts> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val currentAction = settings.slotAction(configSide, trigger, key.handleId)
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        val resolvedMode = settings.displayTriggerMode(configSide, trigger, key.handleId)
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val returnKey = AppNavKey.HomeSideGestureSlotActionPick(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        MyShortcutsFolderScreen(
            activityShortcuts = settings.activityShortcuts,
            onBack = { ctx.navigateBackTo(returnKey) },
            onBrowseNewShortcut = {
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotPickApp(
                        key.side, key.handleId, key.triggerId, key.profileId,
                    ),
                )
            },
            currentAction = currentAction,
            onSelectRadio = { action ->
                val mode = if (!resolvedMode.supportsAction(action, trigger)) {
                    action.preferredTriggerMode(trigger) ?: GestureTriggerMode.ON_RELEASE
                } else {
                    storedMode
                }
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, mode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotPresetShortcuts> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val currentAction = settings.slotAction(configSide, trigger, key.handleId)
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        val resolvedMode = settings.displayTriggerMode(configSide, trigger, key.handleId)
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val returnKey = AppNavKey.HomeSideGestureSlotActionPick(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        PresetShortcutsFolderScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            currentAction = currentAction,
            onSelectRadio = { action ->
                val mode = if (!resolvedMode.supportsAction(action, trigger)) {
                    action.preferredTriggerMode(trigger) ?: GestureTriggerMode.ON_RELEASE
                } else {
                    storedMode
                }
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, mode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotPickApp> { key ->
        val returnKey = AppNavKey.HomeSideGestureSlotActionPick(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                ctx.navigate(
                    AppNavKey.HomeSideGestureSlotPickActivity(
                        side = key.side,
                        handleId = key.handleId,
                        triggerId = key.triggerId,
                        packageName = app.packageName,
                        profileId = key.profileId,
                    ),
                )
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotPickActivity> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        val resolvedMode = settings.displayTriggerMode(configSide, trigger, key.handleId)
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        ActivityShortcutPickActivityScreen(
            packageName = key.packageName,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelectActivity = { activity ->
                val action = GestureAction.LaunchShortcut.component(
                    "${activity.packageName}/${activity.className}",
                    activity.label,
                )
                val mode = if (!resolvedMode.supportsAction(action, trigger)) {
                    action.preferredTriggerMode(trigger) ?: GestureTriggerMode.ON_RELEASE
                } else {
                    storedMode
                }
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, mode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, mode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotModePick> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val currentAction = settings.slotAction(configSide, trigger, key.handleId)
        SideGestureTriggerModePickerScreen(
            title = ctx.activity.getString(com.slideindex.app.R.string.slot_pick_trigger_mode),
            current = settings.slotTriggerMode(configSide, trigger, key.handleId),
            action = currentAction,
            trigger = trigger,
            sideDefaultMode = settings.defaultTriggerModeFor(configSide),
            // 触钮不再提供「默认」模式：每个动作初始就是具体模式
            includeDefaultOption = false,
            onBack = { ctx.navigateBackTo(slotConfigKey) },
            onSelect = { mode ->
                triggerScope.mutate(
                    optimistic = true,
                    global = {
                        viewModel.setSlotConfig(side, trigger, currentAction, mode, key.handleId)
                    },
                ) {
                    it.withSlotConfigSynced(side, trigger, currentAction, mode, key.handleId)
                }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotShellCommand> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val slotConfigKey = AppNavKey.HomeSideGestureSlotConfig(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = settings.shellCommands,
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { command ->
                val action = GestureAction.ExecuteShellCommand(command)
                triggerScope.mutate(
                    optimistic = true,
                    global = { viewModel.setSlotConfig(side, trigger, action, storedMode, key.handleId) },
                ) { it.withSlotConfigSynced(side, trigger, action, storedMode, key.handleId) }
                ctx.navigateBackTo(slotConfigKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGestureSlotSimulateKeyEvent> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val configSide = settings.gestureConfigSide(side, key.handleId)
        val trigger = GestureTriggerType.fromId(key.triggerId) ?: GestureTriggerType.SHORT_SWIPE_IN
        val returnKey = AppNavKey.HomeSideGestureSlotActionPick(
            key.side,
            key.handleId,
            key.triggerId,
            key.profileId,
        )
        val storedMode = settings.slotTriggerMode(configSide, trigger, key.handleId)
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.initialKeyCode,
                keyName = key.initialKeyName,
                isLongPress = key.initialIsLongPress,
            ),
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { keyEventAction ->
                triggerScope.mutate(
                    optimistic = true,
                    global = {
                        viewModel.setSlotConfig(side, trigger, keyEventAction, storedMode, key.handleId)
                    },
                ) {
                    it.withSlotConfigSynced(side, trigger, keyEventAction, storedMode, key.handleId)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeCornerGestureInnerZoneSimulateKeyEvent> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val returnKey = AppNavKey.HomeCornerGestureInnerZoneActionPick
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.initialKeyCode,
                keyName = key.initialKeyName,
                isLongPress = key.initialIsLongPress,
            ),
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { keyEventAction ->
                viewModel.setCornerGestureInnerZoneAction(keyEventAction)
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGesturesAppearance> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val gesturesKey = AppNavKey.HomeSideGestures(key.side, key.handleId, key.profileId)
        val useFocusedPreview = (side.isHorizontalEdge && key.profileId == null) ||
            settings.triggerHandle(side, key.handleId)?.passthrough == true
        val showNativePreview = !settings.triggerLayoutPreviewEnabled && !useFocusedPreview
        TriggerAppearanceSettingsScreen(
            side = side,
            handleId = key.handleId,
            settings = settings,
            layoutPreviewVisible = ctx.backStack.currentAppNavKey() == key,
            serviceEnabled = true,
            profileId = key.profileId,
            onBack = { ctx.navigateBackTo(gesturesKey) },
            onShortSwipeDistanceChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setShortSwipeDistanceDp(side, key.handleId, value) },
                ) { it.withUpdatedTriggerHandleDistances(side, key.handleId, shortSwipeDistanceDp = value) }
            },
            onLongSwipeDistanceChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setLongSwipeDistanceDp(side, key.handleId, value) },
                ) { it.withUpdatedTriggerHandleDistances(side, key.handleId, longSwipeDistanceDp = value) }
            },
            onEdgeWidthChange = { value ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerEdgeWidthDp(side, key.handleId, value) },
                ) { it.withUpdatedTriggerHandleEdgeWidth(side, key.handleId, value) }
                if (showNativePreview) ctx.refreshFocusedTriggerPreview(side, key.handleId)
            },
            onTriggerVerticalRangeChange = { handleId, top, bottom ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerVerticalRange(side, handleId, top, bottom) },
                ) { working ->
                    // 与 EdgeSettingsMutator.setTriggerVerticalRange 同规则：先夹取交换，左右对齐时镜像到对侧。
                    val newTop = top.coerceIn(0f, 1f)
                    val newBottom = bottom.coerceIn(0f, 1f)
                    val start = minOf(newTop, newBottom)
                    val height = maxOf(newTop, newBottom) - start
                    val sourceHandle = working.triggerHandle(side, handleId)
                    var updated = working.withUpdatedTriggerHandle(side, handleId, start, height)
                    if (side.isHorizontalEdge && sourceHandle?.alignOppositeSide != false) {
                        val otherSide = side.opposite()
                        if (otherSide.isHorizontalEdge &&
                            updated.triggerHandle(otherSide, handleId) != null
                        ) {
                            updated = updated.withUpdatedTriggerHandle(
                                otherSide,
                                handleId,
                                start,
                                height,
                            )
                        }
                    }
                    updated
                }
            },
            onEdgeWidthPreviewChange = { value ->
                ctx.previewTriggerHandleEdgeWidth(side, key.handleId, value)
            },
            onTriggerVerticalRangePreviewChange = { top, bottom ->
                ctx.previewTriggerHandleVerticalRange(side, key.handleId, top, bottom)
            },
            onShortSwipeDistancePreviewChange = { value ->
                ctx.previewTriggerHandleSwipeDistances(
                    side,
                    key.handleId,
                    shortSwipeDistanceDp = value,
                )
            },
            onLongSwipeDistancePreviewChange = { value ->
                ctx.previewTriggerHandleSwipeDistances(
                    side,
                    key.handleId,
                    longSwipeDistanceDp = value,
                )
            },
            // 松手只提交，不当场撤掉临时值：写入是异步的，立刻撤会先回到旧值再跳新值。
            onTriggerLayoutPreviewStop = { ctx.commitTriggerHandleLayoutPreview() },
            onAlignHandlesChange = { enabled ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerAlignOppositeSide(key.handleId, side, enabled) },
                ) { working ->
                    var updated = working.withTriggerAlignOppositeSide(key.handleId, enabled)
                    if (enabled && side.isHorizontalEdge) {
                        val source = updated.triggerHandle(side, key.handleId)
                        if (source != null) {
                            val otherSide = side.opposite()
                            if (otherSide.isHorizontalEdge &&
                                updated.triggerHandle(otherSide, key.handleId) != null
                            ) {
                                updated = updated.withUpdatedTriggerHandle(
                                    side = otherSide,
                                    handleId = key.handleId,
                                    topFraction = source.topFraction,
                                    heightFraction = source.heightFraction,
                                )
                                updated = updated.withSyncedTriggerHandle(
                                    sourceSide = side,
                                    handleId = key.handleId,
                                    handle = source,
                                )
                            }
                        }
                    }
                    updated
                }
                if (showNativePreview) ctx.refreshFocusedTriggerPreview(side, key.handleId)
            },
            onInterceptBackChange = viewModel::setInterceptSystemBackGesture,
            onLimitInterceptLengthChange = viewModel::setLimitMaxInterceptLength,
            onApplyBackGestureRecommendation = {
                viewModel.setInterceptSystemBackGesture(true)
                viewModel.setLimitMaxInterceptLength(true)
            },
            onPreviewStart = {
                ctx.startFocusedTriggerPreview(side, key.handleId, drawInOverlay = !useFocusedPreview)
            },
            onPreviewStop = {
                ctx.clearTriggerHandleLayoutPreview()
                ctx.releaseFocusedTriggerPreview()
            },
            onLayoutPreviewStart = {
                ctx.refreshFocusedTriggerPreview(side, key.handleId)
            },
            onSwipeDistancePreviewStart = {
                ctx.refreshSwipeDistancePreview(side, key.handleId)
            },
            onSwipeDistancePreviewStop = {
                ctx.refreshFocusedTriggerPreview(side, key.handleId)
            },
        )
    }

    hiltEntry<AppNavKey.HomeSideGesturesDesign> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val triggerScope = rememberTriggerEditScope(viewModel, key.profileId)
        val settings = triggerScope.settings
        TriggerLandscapeOrientationEffect(triggerScope.landscapeEditing)
        val side = key.side.toPanelSide()
        val gesturesKey = AppNavKey.HomeSideGestures(key.side, key.handleId, key.profileId)
        TriggerDesignSettingsScreen(
            side = side,
            handleId = key.handleId,
            settings = settings,
            serviceEnabled = true,
            layoutPreviewVisible = ctx.backStack.currentAppNavKey() == key,
            onBack = { ctx.navigateBackTo(gesturesKey) },
            onDesignChange = { design ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerHandleDesign(side, key.handleId, design) },
                ) { working ->
                    // 与 EdgeSettingsMutator.setTriggerHandleDesign 同规则：先过矩形预设逻辑再同步对侧。
                    val sourceHandle = working.triggerHandle(side, key.handleId)
                    if (sourceHandle == null) {
                        working
                    } else {
                        working.withSyncedTriggerHandleDesignState(
                            sourceSide = side,
                            handleId = key.handleId,
                            sourceHandle = TriggerRectanglePresetLogic.updateDesign(sourceHandle, design),
                        )
                    }
                }
            },
            onPresetApply = { preset ->
                triggerScope.mutate(
                    global = { viewModel.applyTriggerDesignPreset(side, key.handleId, preset) },
                ) { working ->
                    val sourceHandle = working.triggerHandle(side, key.handleId)
                    if (sourceHandle == null) {
                        working
                    } else {
                        working.withSyncedTriggerHandleDesignState(
                            sourceSide = side,
                            handleId = key.handleId,
                            sourceHandle = TriggerRectanglePresetLogic.switchPreset(sourceHandle, preset),
                        )
                    }
                }
            },
            onAlignOppositeDesignChange = { enabled ->
                triggerScope.mutate(
                    global = { viewModel.setTriggerAlignOppositeDesign(key.handleId, side, enabled) },
                ) { working ->
                    var updated = working.withTriggerAlignOppositeDesign(key.handleId, enabled)
                    if (enabled) {
                        val source = updated.triggerHandle(side, key.handleId)
                        if (source != null) {
                            updated = updated.withSyncedTriggerHandleDesignState(
                                sourceSide = side,
                                handleId = key.handleId,
                                sourceHandle = source,
                            )
                        }
                    }
                    updated
                }
            },
            onResetDefaults = {
                val design = TriggerHandleDesign()
                triggerScope.mutate(
                    global = { viewModel.setTriggerHandleDesign(side, key.handleId, design) },
                ) { working ->
                    val sourceHandle = working.triggerHandle(side, key.handleId)
                    if (sourceHandle == null) {
                        working
                    } else {
                        working.withSyncedTriggerHandleDesignState(
                            sourceSide = side,
                            handleId = key.handleId,
                            sourceHandle = TriggerRectanglePresetLogic.updateDesign(sourceHandle, design),
                        )
                    }
                }
            },
            onPreviewStart = {
                ctx.startFocusedTriggerPreview(side, key.handleId, drawInOverlay = false)
            },
            onPreviewStop = {
                ctx.releaseFocusedTriggerPreview()
            },
        )
    }

    hiltEntry<AppNavKey.HomeGestureAngle> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        GestureAngleSettingsScreen(
            angles = settings.gestureAngles,
            livePreviewEnabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onSave = { angles -> viewModel.saveGestureAngles(angles) },
            onPreviewStart = { ctx.startGestureAnglesPreview(it) },
            onPreviewAnglesChange = { ctx.updateGestureAnglesPreview(it) },
            onPreviewStop = { ctx.stopGestureAnglesPreview() },
        )
    }

    hiltEntry<AppNavKey.HomeSystemBackGestureWidth> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val nativeTakeoverStatus by viewModel.nativeTouchTakeoverStatus.collectAsStateWithLifecycle()
        val permissions = ctx.collectPermissions()
        var privilegedAccessGranted by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                privilegedAccessGranted = com.slideindex.app.util.TaskManagerUtil.hasPrivilegedAccess()
            }
            viewModel.refreshNativeTouchTakeoverStatus()
        }
        SystemBackGestureWidthSettingsScreen(
            takeoverTop = settings.systemGestureTakeoverTop,
            takeoverSides = settings.systemGestureTakeoverSides,
            takeoverBottom = settings.systemGestureTakeoverBottom,
            onTakeoverTopChange = viewModel::setSystemGestureTakeoverTop,
            onTakeoverSidesChange = viewModel::setSystemGestureTakeoverSides,
            onTakeoverBottomChange = viewModel::setSystemGestureTakeoverBottom,
            nativeTakeoverEnabled = settings.nativeTouchTakeoverEnabled,
            nativeTakeoverTop = settings.nativeTouchTakeoverTop,
            nativeTakeoverSides = settings.nativeTouchTakeoverSides,
            nativeTakeoverBottom = settings.nativeTouchTakeoverBottom,
            nativeTakeoverDock = settings.nativeTouchTakeoverDock,
            nativeTakeoverStatus = nativeTakeoverStatus,
            onNativeTakeoverEnabledChange = viewModel::setNativeTouchTakeoverEnabled,
            onNativeTakeoverTopChange = viewModel::setNativeTouchTakeoverTop,
            onNativeTakeoverSidesChange = viewModel::setNativeTouchTakeoverSides,
            onNativeTakeoverBottomChange = viewModel::setNativeTouchTakeoverBottom,
            onNativeTakeoverDockChange = viewModel::setNativeTouchTakeoverDock,
            onRefreshNativeTakeoverStatus = viewModel::refreshNativeTouchTakeoverStatus,
            onEmergencyReleaseNativeTakeover = viewModel::emergencyReleaseNativeTouchTakeover,
            writeSecureSettingsGranted = permissions.writeSecureSettingsGranted,
            privilegedAccessGranted = privilegedAccessGranted,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onRequestSecureSettingsGrant = { ctx.requestSecureSettingsGrant() },
            onRefreshPermissions = { ctx.refreshPermissionState() },
        )
    }

    hiltEntry<AppNavKey.HomeAnimationStyleSelect> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        AnimationStyleSelectScreen(
            settings = settings,
            enabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onStyleSelected = viewModel::setGestureHintStyle,
            onGestureHintFingerOffsetDpChange = viewModel::setGestureHintFingerOffsetDp,
            onOpenStyleConfig = { style ->
                val dest = when (style) {
                    GestureHintStyle.WAVE -> AppNavKey.HomeWaveAnimationStyle
                    GestureHintStyle.CAPSULE -> AppNavKey.HomeCapsuleAnimationStyle
                    GestureHintStyle.BUBBLE -> AppNavKey.HomeBubbleAnimationStyle
                    GestureHintStyle.ANDROID -> AppNavKey.HomeAndroidAnimationStyle
                }
                ctx.navigate(dest)
            },
        )
    }

    hiltEntry<AppNavKey.HomeWaveAnimationStyle> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        WaveStyleSettingsScreen(
            style = settings.activeWaveStyle(),
            enabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeAnimationStyleSelect) },
            onStyleChange = viewModel::updateWaveStyle,
        )
    }

    hiltEntry<AppNavKey.HomeCapsuleAnimationStyle> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        CapsuleStyleSettingsScreen(
            style = settings.activeCapsuleStyle(),
            enabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeAnimationStyleSelect) },
            onStyleChange = viewModel::updateCapsuleStyle,
        )
    }

    hiltEntry<AppNavKey.HomeBubbleAnimationStyle> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        BubbleStyleSettingsScreen(
            style = settings.activeBubbleStyle(),
            enabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeAnimationStyleSelect) },
            onStyleChange = viewModel::updateBubbleStyle,
        )
    }

    hiltEntry<AppNavKey.HomeAndroidAnimationStyle> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        AndroidBackStyleSettingsScreen(
            colorSource = settings.androidBackColorSource(),
            enabled = ctx.gestureActive(settings, permissions),
            onBack = { ctx.navigateBackTo(AppNavKey.HomeAnimationStyleSelect) },
            onColorSourceChange = viewModel::setAndroidBackColorSource,
        )
    }

    hiltEntry<AppNavKey.HomePreviousAppBlacklist> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ShakeGestureBlacklistScreen(
            blacklistedPackages = settings.previousAppExcludedPackages,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onOpenAddApp = { ctx.navigate(AppNavKey.HomePreviousAppBlacklistPick) },
            onRemoveBlacklistedApp = { packageName ->
                viewModel.removePreviousAppExcludedApp(packageName)
            },
            titleRes = R.string.previous_app_blacklist_title,
            descriptionRes = R.string.previous_app_blacklist_desc,
            blockedSectionTitleRes = R.string.previous_app_blacklist_section_blocked,
            emptyRes = R.string.previous_app_blacklist_empty,
            removeActionDescriptionRes = R.string.previous_app_blacklist_remove,
            addSectionTitleRes = R.string.previous_app_blacklist_section_add,
            addSectionSubtitleRes = R.string.previous_app_blacklist_section_add_desc,
        )
    }

    hiltEntry<AppNavKey.LauncherAutoFillBlacklist> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ShakeGestureBlacklistScreen(
            blacklistedPackages = settings.autoFillExcludedPackages,
            onBack = { ctx.navigateBack() },
            onOpenAddApp = { ctx.navigate(AppNavKey.LauncherAutoFillBlacklistPick) },
            onRemoveBlacklistedApp = { packageName ->
                viewModel.removeAutoFillExcludedApp(packageName)
            },
            titleRes = R.string.auto_fill_blacklist_title,
            descriptionRes = R.string.auto_fill_blacklist_desc,
            blockedSectionTitleRes = R.string.auto_fill_blacklist_section_blocked,
            emptyRes = R.string.auto_fill_blacklist_empty,
            removeActionDescriptionRes = R.string.auto_fill_blacklist_remove,
            addSectionTitleRes = R.string.auto_fill_blacklist_section_add,
            addSectionSubtitleRes = R.string.auto_fill_blacklist_section_add_desc,
        )
    }

    hiltEntry<AppNavKey.LauncherAutoFillBlacklistPick> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ActivityShortcutPickAppScreen(
            titleResId = R.string.auto_fill_blacklist_section_add,
            excludePackageNames = settings.autoFillExcludedPackages,
            // 自动填充按包名匹配，无法区分分身：显示但不可选。
            cloneMode = com.slideindex.app.ui.picker.AppClonePickMode.DISABLED,
            onBack = { ctx.navigateBackTo(AppNavKey.LauncherAutoFillBlacklist) },
            onSelectApp = { app ->
                viewModel.addAutoFillExcludedApp(app.packageName)
                ctx.navigateBackTo(AppNavKey.LauncherAutoFillBlacklist)
            },
        )
    }

    hiltEntry<AppNavKey.HomePreviousAppBlacklistPick> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ActivityShortcutPickAppScreen(
            titleResId = R.string.previous_app_blacklist_section_add,
            excludePackageNames = settings.previousAppExcludedPackages,
            // 上一应用黑名单按包名匹配前台，无法区分分身：显示但不可选。
            cloneMode = com.slideindex.app.ui.picker.AppClonePickMode.DISABLED,
            onBack = { ctx.navigateBackTo(AppNavKey.HomePreviousAppBlacklist) },
            onSelectApp = { app ->
                viewModel.addPreviousAppExcludedApp(app.packageName)
                ctx.navigateBackTo(AppNavKey.HomePreviousAppBlacklist)
            },
        )
    }

    aiServiceNavEntries(ctx)
}

@Composable
private fun HomeTriggerCollectionRoute(
    ctx: MainNavContext,
    key: AppNavKey,
    initialManualLandscapeOverride: Boolean? = null,
) {
    val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
    val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
    val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
    val settings = gestureSettings.toMinimalAppSettings().copy(
        cornerGestureSettings = overlaySettings.cornerGestureSettings,
    )
    // 手势/系统返回不会走 onBack 回调，这里兜底：离开触钮编辑流时释放方向锁。
    // 释放前会检查「还有没有触钮页面在场」，因此转屏 / 换外壳布局引起的销毁重建不会误释放。
    DisposableEffect(Unit) {
        TriggerSettingsLandscapeSession.onEditorScreenEnter()
        onDispose { TriggerSettingsLandscapeSession.onEditorScreenExit(ctx.activity) }
    }
    TriggerCollectionScreen(
        settings = settings,
        serviceEnabled = true,
        layoutPreviewVisible = ctx.backStack.currentAppNavKey() == key,
        onLayoutPreviewEnabledChange = viewModel::setTriggerLayoutPreviewEnabled,
        initialManualLandscapeOverride = initialManualLandscapeOverride,
        onEnsureLandscapeInitialized = viewModel::ensureLandscapeTriggerHandlesInitialized,
        onCopyPortraitToLandscape = viewModel::copyPortraitToLandscape,
        onBack = {
            TriggerSettingsLandscapeSession.releaseForExit(ctx.activity)
            ctx.navigateBackTo(AppNavKey.HomeMain)
        },
        onOpenLeftTrigger = { handleId ->
            ctx.navigate(AppNavKey.HomeSideGestures(PanelSide.LEFT.toNavSide(), handleId))
        },
        onOpenRightTrigger = { handleId ->
            ctx.navigate(AppNavKey.HomeSideGestures(PanelSide.RIGHT.toNavSide(), handleId))
        },
        onOpenBottomTrigger = { handleId ->
            ctx.navigate(AppNavKey.HomeSideGestures(PanelSide.BOTTOM.toNavSide(), handleId))
        },
        onOpenTopTrigger = { handleId ->
            ctx.navigate(AppNavKey.HomeSideGestures(PanelSide.TOP.toNavSide(), handleId))
        },
        onAddTriggerPair = viewModel::addTriggerHandlePair,
        onAddBottomTrigger = viewModel::addBottomTriggerHandle,
        onAddTopTrigger = viewModel::addTopTriggerHandle,
        onRemoveTriggerHandle = viewModel::removeTriggerHandle,
        onTriggerHandleEnabledChange = viewModel::setTriggerHandleEnabled,
    )
}

fun NavEntryBuilder.layoutSettingsNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.HomeLayout> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        LayoutSettingsScreen(
            settings = settings,
            serviceEnabled = ctx.gestureActive(gestureSettings.serviceEnabled, permissions),
            onBack = {
                ctx.clearOverlayLayoutPreview()
                ctx.stopLayoutPreview()
                ctx.navigateBackTo(AppNavKey.ExtensionHub)
            },
            onIndexHeightChange = viewModel::setIndexHeightFraction,
            onIndexVerticalPositionChange = viewModel::setIndexVerticalPositionFraction,
            onAppsPerRowChange = viewModel::setAppsPerRow,
            onPanelOpacityChange = viewModel::setPanelOpacity,
            onHideEmptyIndexLettersChange = viewModel::setHideEmptyIndexLetters,
            onOpenHiddenAppsSettings = { ctx.navigate(AppNavKey.HomeHiddenApps) },
            onOpenIndexCustomization = { ctx.navigate(AppNavKey.HomeIndexCustomization) },
            onLayoutPreviewStart = {
                ctx.startLayoutPreview(LayoutPreviewContent.INDEX_ONLY)
            },
            onLayoutPreviewStop = {
                ctx.commitIndexSliderPreviews()
                ctx.stopLayoutPreview()
            },
            onIndexHeightPreviewChange = { fraction ->
                ctx.previewIndexHeightFraction(fraction)
            },
            onIndexVerticalPositionPreviewChange = { fraction ->
                ctx.previewIndexVerticalPositionFraction(fraction)
            },
        )
    }

    hiltEntry<AppNavKey.HomeHiddenApps> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        HiddenAppsScreen(
            hiddenPackages = settings.hiddenAppPackages,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeLayout) },
            onHideApp = viewModel::addHiddenApp,
            onUnhideApp = viewModel::removeHiddenApp,
        )
    }

    hiltEntry<AppNavKey.HomeIndexCustomization> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.IndexCustomizationScreen(
            settings = settings,
            onUpdate = viewModel::updateIndexCustomization,
            onPickNewAction = { ctx.navigate(AppNavKey.HomeIndexCustomizationPickAction(editingItemId = null)) },
            onRepickAction = { itemId -> ctx.navigate(AppNavKey.HomeIndexCustomizationPickAction(editingItemId = itemId)) },
            onBack = { ctx.navigateBackTo(AppNavKey.HomeLayout) },
        )
    }

    hiltEntry<AppNavKey.HomeIndexCustomizationPickShortcut> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val returnKey = AppNavKey.HomeIndexCustomization
        MyShortcutsFolderScreen(
            activityShortcuts = settings.activityShortcuts,
            onBack = { ctx.navigateBackTo(returnKey) },
            onBrowseNewShortcut = { ctx.navigate(AppNavKey.HomeIndexCustomizationPickApp) },
            currentAction = GestureAction.None,
            onSelectRadio = { action ->
                val autoLabel = com.slideindex.app.ui.gesturepicker
                    .gestureActionLabelText(context, action)
                viewModel.updateIndexCustomization { current ->
                    current.copy(
                        items = current.items + com.slideindex.app.settings.CustomIndexItem(
                            id = java.util.UUID.randomUUID().toString(),
                            label = autoLabel,
                            actionType = action.type.name,
                            payload = action.payload,
                        ),
                    )
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.HomeIndexCustomizationPickAction> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val returnKey = AppNavKey.HomeIndexCustomization
        val existingItem = remember(settings.customIndexJson, key.editingItemId) {
            key.editingItemId?.let { id ->
                com.slideindex.app.settings.IndexCustomizationCodec
                    .decode(settings.customIndexJson)
                    .items
                    .firstOrNull { it.id == id }
            }
        }
        val currentAction = remember(existingItem) {
            existingItem?.let { item ->
                val type = com.slideindex.app.gesture.GestureActionType.entries.firstOrNull {
                    it.name.equals(item.actionType, ignoreCase = true)
                }
                type?.let { runCatching { GestureAction.from(it, item.payload) }.getOrNull() }
            } ?: GestureAction.None
        }
        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SWIPE_IN,
            current = currentAction,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.CornerInnerZone),
            onDismiss = { ctx.navigateBackTo(returnKey) },
            onSelect = { action ->
                if (action !is GestureAction.None) {
                    val autoLabel = com.slideindex.app.ui.gesturepicker
                        .gestureActionLabelText(context, action)
                    val payload = action.payload
                    viewModel.updateIndexCustomization { current ->
                        if (key.editingItemId == null) {
                            current.copy(
                                items = current.items + com.slideindex.app.settings.CustomIndexItem(
                                    id = java.util.UUID.randomUUID().toString(),
                                    label = autoLabel,
                                    actionType = action.type.name,
                                    payload = payload,
                                ),
                            )
                        } else {
                            current.copy(
                                items = current.items.map { item ->
                                    if (item.id == key.editingItemId) {
                                        item.copy(
                                            label = item.label.ifBlank { autoLabel },
                                            actionType = action.type.name,
                                            payload = payload,
                                        )
                                    } else {
                                        item
                                    }
                                },
                            )
                        }
                    }
                }
                ctx.navigateBackTo(returnKey)
            },
            onOpenMyShortcuts = { ctx.navigate(AppNavKey.HomeIndexCustomizationPickShortcut) },
            onOpenPresetShortcuts = { ctx.navigateBackTo(returnKey) },
            onOpenPickApp = { ctx.navigate(AppNavKey.HomeIndexCustomizationPickApp) },
            onOpenExecuteShellCommand = { cmd ->
                val action = GestureAction.ExecuteShellCommand(cmd)
                viewModel.updateIndexCustomization { current ->
                    val autoLabel = com.slideindex.app.ui.gesturepicker
                        .gestureActionLabelText(context, action)
                    current.copy(
                        items = current.items + com.slideindex.app.settings.CustomIndexItem(
                            id = java.util.UUID.randomUUID().toString(),
                            label = autoLabel,
                            actionType = action.type.name,
                            payload = action.payload,
                        ),
                    )
                }
                ctx.navigateBackTo(returnKey)
            },
            pinNoneAtTop = false,
        )
    }

    hiltEntry<AppNavKey.HomeIndexCustomizationPickApp> {
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val returnKey = AppNavKey.HomeIndexCustomization
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                viewModel.updateIndexCustomization { current ->
                    val map = current.appOverrides.toMutableMap()
                    val existing = map[app.packageName]
                    map[app.packageName] = com.slideindex.app.settings.IndexAppOverride(
                        label = existing?.label?.takeIf { it.isNotBlank() } ?: app.label,
                        iconKey = existing?.iconKey,
                    )
                    current.copy(appOverrides = map)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }
}
