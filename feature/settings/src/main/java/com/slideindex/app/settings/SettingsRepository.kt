package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureAngles
import com.slideindex.app.gesture.GestureRule
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.TriggerHandle
import com.slideindex.app.gesture.TriggerHandleDesign
import com.slideindex.app.gesture.TriggerDesignPreset
import com.slideindex.app.message.MessageAction
import com.slideindex.app.message.MessageAppFilterRule
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.shake.ShakeGestureType
import com.slideindex.app.shake.ShakeWorkMode
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.util.PredictiveBackStartupStore
import com.slideindex.app.util.ServiceEnabledStore
import com.slideindex.app.util.ShakeEnabledStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val editor: SettingsPreferencesEditor,
    private val backupManager: SettingsBackupManager,
    private val edge: EdgeSettingsMutator,
    private val overlay: OverlaySettingsMutator,
    private val shake: ShakeSettingsMutator,
    private val gestureProfiles: GestureProfileSettingsMutator,
    private val message: MessageSettingsMutator,
    private val otp: OtpSettingsMutator,
) {
    @Volatile
    private var cachedSettings: AppSettings = AppSettings()

    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: Flow<AppSettings> = editor.settings

    val themeSettings: Flow<ThemeSettings> = editor.themeSettings

    val appRootSettings: Flow<AppRootSettings> = editor.appRootSettings

    val gestureSettings: Flow<GestureSettings> = editor.gestureSettings

    val overlaySettings: Flow<OverlaySettings> = editor.overlaySettings

    val homeMainSettings: Flow<HomeMainSettings> = editor.homeMainSettings

    val extensionHubSettings: Flow<ExtensionHubSettings> = editor.extensionHubSettings

    val keepAliveUiSettings: Flow<KeepAliveUiSettings> = editor.keepAliveUiSettings

    val shakeUiSettings: Flow<ShakeUiSettings> = editor.shakeUiSettings

    val freeWindowUiSettings: Flow<FreeWindowUiSettings> = editor.freeWindowUiSettings

    val otpUiSettings: Flow<OtpUiSettings> = editor.otpUiSettings

    val messageReminderSettings: Flow<MessageSettings> = editor.messageReminderSettings

    init {
        cacheScope.launch {
            // 修复动作失败不能拖死快照收集：否则 readSnapshot() 永远停在默认值
            // （历史上表现为 overlay 进程按默认手势动作执行，例如短滑=返回）。
            runCatching {
                runSettingsSchemaMigrations()
                editor.cleanupLegacyClipboardKeysOnce()
                overlay.migrateFvRingLauncherPreferenceKeysOnce()
                overlay.migrateFloatBallInstantTranslateDefaultOnOnce()
                edge.persistOppositeGestureSlotRepairIfNeeded()
                migrateSearchEngineIconSourcesOnce().getOrThrow()
            }.onFailure {
                android.util.Log.w(
                    "SettingsRepository",
                    "repair failed (${com.slideindex.app.util.AppProcess.name()})",
                    it,
                )
            }
            runCatching {
                // 缓存与三个同步镜像都走共享快照：它们常驻不取消，用冷流的话每次写盘
                // 会各自完整解析一遍（这正是切片化要消掉的重复）。
                editor.snapshotFlow.collect { snapshot ->
                    cachedSettings = snapshot
                }
            }.onFailure {
                android.util.Log.e(
                    "SettingsRepository",
                    "collect failed (${com.slideindex.app.util.AppProcess.name()})",
                    it,
                )
            }
        }
        cacheScope.launch {
            editor.snapshotFlow
                .map { it.serviceEnabled }
                .distinctUntilChanged()
                .collect { enabled -> ServiceEnabledStore.write(context, enabled) }
        }
        // 晃动总开关也落一份同步镜像：XShake 磁贴可能被 SystemUI 冷启动绑起，不能等 DataStore。
        cacheScope.launch {
            editor.snapshotFlow
                .map { it.shakeGestureSettings.enabled }
                .distinctUntilChanged()
                .collect { enabled -> ShakeEnabledStore.write(context, enabled) }
        }
        // §0.16.25：预测性返回开关也落一个同步镜像：它在 Application.attachBaseContext
        // 就要被读到（用来写 ApplicationInfo 的 FLAG_ENABLE_ON_BACK_INVOKED_CALLBACK），
        // 而那个时点**不能**同步读 DataStore。详见 PredictiveBackStartupStore 的 KDoc。
        cacheScope.launch {
            editor.snapshotFlow
                .map { it.predictiveBackEnabled }
                .distinctUntilChanged()
                .collect { enabled -> PredictiveBackStartupStore.write(context, enabled) }
        }
        // 圆环槽位面板引用的一次性归一化：只碰自己的键，不阻塞快照收集（上面那批修复会先写盘，
        // 若把这条也串进去会推迟 collect 启动，readSnapshot() 读到旧值的窗口跟着变大）。
        cacheScope.launch {
            runCatching {
                overlay.migrateFvRingLauncherQuickLauncherPanelsOnce()
            }.onFailure {
                android.util.Log.w(
                    "SettingsRepository",
                    "fv panel migration failed (${com.slideindex.app.util.AppProcess.name()})",
                    it,
                )
            }
        }
    }

    fun readSnapshot(): AppSettings = cachedSettings

    suspend fun readFreshSnapshot(): AppSettings =
        SettingsSnapshotReader.read(editor.readRawPreferences(), context)

    suspend fun exportSettings(
        appVersionName: String,
        sensitive: SensitiveBackupSections? = null,
        outputStream: java.io.OutputStream,
        modules: Set<SettingsModule>? = null,
    ): Result<Unit> =
        backupManager.exportToZip(appVersionName, sensitive, outputStream, modules)

    suspend fun importSettings(
        inputStream: java.io.InputStream,
        replaceExisting: Boolean = true,
        modules: Set<SettingsModule>? = null,
    ): Result<SettingsBackupImportResult> =
        backupManager.importFromZip(inputStream, replaceExisting, modules)

    /** 只把选中的模块恢复默认值；其它模块的数据原样保留。 */
    suspend fun resetModules(modules: Set<SettingsModule>): Result<Int> =
        backupManager.resetModules(modules)

    suspend fun previewImport(
        inputStream: java.io.InputStream,
    ): Result<SettingsBackupPreview> =
        backupManager.previewZipImport(inputStream)



    suspend fun setOnboardingCompleted(completed: Boolean) = edge.setOnboardingCompleted(completed)

    suspend fun setServiceEnabled(enabled: Boolean) = edge.setServiceEnabled(enabled)
    suspend fun setLeftEdgeEnabled(enabled: Boolean) = edge.setLeftEdgeEnabled(enabled)
    suspend fun setRightEdgeEnabled(enabled: Boolean) = edge.setRightEdgeEnabled(enabled)
    suspend fun setEdgeTriggerWidthDp(side: PanelSide, value: Float) = edge.setEdgeTriggerWidthDp(side, value)
    suspend fun setTriggerEdgeWidthDp(side: PanelSide, handleId: String, value: Float, landscape: Boolean = false) =
        edge.setTriggerEdgeWidthDp(side, handleId, value, landscape)
    suspend fun setTriggerTopFraction(side: PanelSide, value: Float) = edge.setTriggerTopFraction(side, value)
    suspend fun setTriggerHeightFraction(side: PanelSide, value: Float) = edge.setTriggerHeightFraction(side, value)
    suspend fun setTriggerVerticalRange(
        side: PanelSide,
        handleId: String,
        topFraction: Float,
        bottomFraction: Float,
        landscape: Boolean = false,
    ) = edge.setTriggerVerticalRange(side, handleId, topFraction, bottomFraction, landscape)
    suspend fun setTriggerHandleEnabled(
        side: PanelSide,
        handleId: String,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = edge.setTriggerHandleEnabled(side, handleId, enabled, landscape)
    suspend fun addBottomTriggerHandle(landscape: Boolean = false) = edge.addBottomTriggerHandle(landscape)
    suspend fun addTopTriggerHandle(landscape: Boolean = false) = edge.addTopTriggerHandle(landscape)
    suspend fun addTriggerHandlePair(landscape: Boolean = false) = edge.addTriggerHandlePair(landscape)
    suspend fun removeTriggerHandle(side: PanelSide, handleId: String, landscape: Boolean = false) =
        edge.removeTriggerHandle(side, handleId, landscape)
    suspend fun ensureLandscapeTriggerHandlesInitialized() = edge.ensureLandscapeTriggerHandlesInitialized()
    suspend fun copyPortraitToLandscape() = edge.copyPortraitToLandscape()
    suspend fun setTriggerAlignOppositeSide(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = edge.setTriggerAlignOppositeSide(handleId, sourceSide, enabled, landscape)
    suspend fun setTriggerAlignOppositeDesign(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = edge.setTriggerAlignOppositeDesign(handleId, sourceSide, enabled, landscape)
    suspend fun setTriggerAlignOppositeGestures(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = edge.setTriggerAlignOppositeGestures(handleId, sourceSide, enabled, landscape)
    suspend fun setTriggerHandleDesign(
        side: PanelSide,
        handleId: String,
        design: TriggerHandleDesign,
        landscape: Boolean = false,
    ) = edge.setTriggerHandleDesign(side, handleId, design, landscape)
    suspend fun applyTriggerDesignPreset(
        side: PanelSide,
        handleId: String,
        preset: TriggerDesignPreset,
        landscape: Boolean = false,
    ) = edge.applyTriggerDesignPreset(side, handleId, preset, landscape)
    suspend fun setInterceptSystemBackGesture(enabled: Boolean) = edge.setInterceptSystemBackGesture(enabled)
    suspend fun setTriggerLayoutPreviewEnabled(enabled: Boolean) = edge.setTriggerLayoutPreviewEnabled(enabled)

    suspend fun setTriggerPassthrough(side: PanelSide, handleId: String, enabled: Boolean, landscape: Boolean) =
        edge.setTriggerPassthrough(side, handleId, enabled, landscape)

    suspend fun setSystemGestureTakeoverTop(enabled: Boolean) = edge.setSystemGestureTakeoverTop(enabled)

    suspend fun setSystemGestureTakeoverSides(enabled: Boolean) = edge.setSystemGestureTakeoverSides(enabled)

    suspend fun setSystemGestureTakeoverBottom(enabled: Boolean) = edge.setSystemGestureTakeoverBottom(enabled)

    suspend fun setNativeTouchTakeoverEnabled(enabled: Boolean) = edge.setNativeTouchTakeoverEnabled(enabled)

    suspend fun setNativeTouchTakeoverTop(enabled: Boolean) = edge.setNativeTouchTakeoverTop(enabled)

    suspend fun setNativeTouchTakeoverSides(enabled: Boolean) = edge.setNativeTouchTakeoverSides(enabled)

    suspend fun setNativeTouchTakeoverBottom(enabled: Boolean) = edge.setNativeTouchTakeoverBottom(enabled)

    suspend fun setNativeTouchTakeoverDock(enabled: Boolean) = edge.setNativeTouchTakeoverDock(enabled)
    suspend fun setLimitMaxInterceptLength(enabled: Boolean) = edge.setLimitMaxInterceptLength(enabled)
    suspend fun setDefaultTriggerMode(
        side: PanelSide,
        mode: GestureTriggerMode,
        handleId: String = TriggerHandle.DEFAULT_ID,
        landscape: Boolean = false,
    ) = edge.setDefaultTriggerMode(side, mode, handleId, landscape)
    suspend fun setShortSwipeDistanceDp(
        side: PanelSide,
        handleId: String,
        value: Float,
        landscape: Boolean = false,
    ) = edge.setShortSwipeDistanceDp(side, handleId, value, landscape)
    suspend fun setLongSwipeDistanceDp(
        side: PanelSide,
        handleId: String,
        value: Float,
        landscape: Boolean = false,
    ) = edge.setLongSwipeDistanceDp(side, handleId, value, landscape)
    suspend fun setGestureHintEnabled(enabled: Boolean) = edge.setGestureHintEnabled(enabled)
    suspend fun setGestureHintStyle(style: GestureHintStyle) = edge.setGestureHintStyle(style)
    suspend fun setGestureHintFingerOffsetDp(value: Float) = edge.setGestureHintFingerOffsetDp(value)
    suspend fun setAndroidBackColorSource(source: AndroidBackColorSource) =
        edge.setAndroidBackColorSource(source)
    suspend fun setSwipeHoverDurationMs(value: Int) = edge.setSwipeHoverDurationMs(value)

    suspend fun setTriggerDoubleTapIntervalMs(value: Int) = edge.setTriggerDoubleTapIntervalMs(value)
    suspend fun setAnimationStyles(styles: AnimationStyles) = edge.setAnimationStyles(styles)
    suspend fun updateWaveStyle(style: WaveStyle) = edge.updateWaveStyle(style)
    suspend fun updateCapsuleStyle(style: CapsuleStyle) = edge.updateCapsuleStyle(style)
    suspend fun updateBubbleStyle(style: BubbleStyle) = edge.updateBubbleStyle(style)
    suspend fun setGestureAngles(angles: GestureAngles) = edge.setGestureAngles(angles)
    suspend fun setIndexHeightFraction(value: Float) = edge.setIndexHeightFraction(value)
    suspend fun setIndexVerticalPositionFraction(value: Float) =
        edge.setIndexVerticalPositionFraction(value)
    suspend fun setHideEmptyIndexLetters(enabled: Boolean) = edge.setHideEmptyIndexLetters(enabled)
    suspend fun setAppsPerRow(value: Int) = edge.setAppsPerRow(value)
    suspend fun setQuickLauncherColumnsPerPage(value: Int) = edge.setQuickLauncherColumnsPerPage(value)
    suspend fun setQuickLauncherRowsPerPage(value: Int) = edge.setQuickLauncherRowsPerPage(value)
    suspend fun setPanelOpacity(value: Float) = edge.setPanelOpacity(value)
    suspend fun setTaskSwitcherPanelWidthDp(value: Int) = edge.setTaskSwitcherPanelWidthDp(value)
    suspend fun setTaskSwitcherCloseMode(mode: TaskSwitcherCloseMode) = edge.setTaskSwitcherCloseMode(mode)
    suspend fun setTaskSwitcherOffsetXDp(value: Int) = edge.setTaskSwitcherOffsetXDp(value)
    suspend fun setTaskSwitcherOffsetYDp(value: Int) = edge.setTaskSwitcherOffsetYDp(value)
    suspend fun setTaskSwitcherCursorEnabled(enabled: Boolean) = edge.setTaskSwitcherCursorEnabled(enabled)
    suspend fun setTaskSwitcherCursorScale(scale: Float) = edge.setTaskSwitcherCursorScale(scale)
    suspend fun setTaskSwitcherCursorDismissSec(seconds: Float) =
        edge.setTaskSwitcherCursorDismissSec(seconds)
    suspend fun setTaskSwitcherCursorCancelSec(seconds: Float) =
        edge.setTaskSwitcherCursorCancelSec(seconds)
    suspend fun setPreviousAppMode(mode: PreviousAppMode) = edge.setPreviousAppMode(mode)

    suspend fun setPreviousAppSmallWindow(enabled: Boolean) = edge.setPreviousAppSmallWindow(enabled)

    suspend fun setMusicRecognitionEngine(engine: MusicRecognitionEngine) =
        edge.setMusicRecognitionEngine(engine)

    suspend fun setScreenshotTrimStatusBar(enabled: Boolean) = edge.setScreenshotTrimStatusBar(enabled)

    suspend fun setCircleToSearchSettings(settings: CircleToSearchSettings) =
        edge.setCircleToSearchSettings(settings)

    suspend fun setScreenOffAnimationEnabled(enabled: Boolean) = edge.setScreenOffAnimationEnabled(enabled)

    suspend fun setScreenOffAnimationStyle(style: Int) = edge.setScreenOffAnimationStyle(style)

    suspend fun setScreenOffAnimationDurationMs(durationMs: Int) =
        edge.setScreenOffAnimationDurationMs(durationMs)

    suspend fun setRemindPresetMinutes(minutes: List<Int>) = edge.setRemindPresetMinutes(minutes)

    suspend fun setRemindUseSystemTimer(enabled: Boolean) = edge.setRemindUseSystemTimer(enabled)
    suspend fun setFloatBallEdgeInsetDp(value: Int) = edge.setFloatBallEdgeInsetDp(value)
    suspend fun setEdgeLongPressMs(value: Int) = edge.setEdgeLongPressMs(value)
    suspend fun setHapticEnabled(enabled: Boolean) = edge.setHapticEnabled(enabled)
    suspend fun setHideFromRecents(enabled: Boolean) = edge.setHideFromRecents(enabled)

    suspend fun setPrivilegeMode(mode: PrivilegeMode): Result<Unit> =
        editor.edit { prefs ->
            prefs[SettingsPreferenceKeys.PRIVILEGE_MODE] = mode.storageValue
        }
    suspend fun setPredictiveBackEnabled(enabled: Boolean) = edge.setPredictiveBackEnabled(enabled)
    suspend fun setAppUiLanguage(language: AppUiLanguage) = edge.setAppUiLanguage(language)
    suspend fun setSwipeDismissEnabled(enabled: Boolean) = edge.setSwipeDismissEnabled(enabled)
    suspend fun setPageTransitionStyle(style: PageTransitionStyle) = edge.setPageTransitionStyle(style)
    suspend fun setSettingIconPlateEnabled(enabled: Boolean) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.SETTING_ICON_PLATE_ENABLED] = enabled
    }
    suspend fun setAccessibilityKeepAliveEnabled(enabled: Boolean) = edge.setAccessibilityKeepAliveEnabled(enabled)
    suspend fun setHapticStrengthLevel(level: Int) = edge.setHapticStrengthLevel(level)
    suspend fun setHapticGestureTriggerEnabled(enabled: Boolean) = edge.setHapticGestureTriggerEnabled(enabled)
    suspend fun setHapticLongThresholdEnabled(enabled: Boolean) = edge.setHapticLongThresholdEnabled(enabled)
    suspend fun setHapticShortThresholdEnabled(enabled: Boolean) = edge.setHapticShortThresholdEnabled(enabled)
    suspend fun setHapticCompoundTurnEnabled(enabled: Boolean) = edge.setHapticCompoundTurnEnabled(enabled)
    suspend fun setHapticReturnSwipeEnabled(enabled: Boolean) = edge.setHapticReturnSwipeEnabled(enabled)
    suspend fun setHapticHoverEnabled(enabled: Boolean) = edge.setHapticHoverEnabled(enabled)
    suspend fun setHapticLongPressEnabled(enabled: Boolean) = edge.setHapticLongPressEnabled(enabled)
    suspend fun setHapticSlotLetterEnabled(enabled: Boolean) = edge.setHapticSlotLetterEnabled(enabled)
    suspend fun setHapticSlotAppEnabled(enabled: Boolean) = edge.setHapticSlotAppEnabled(enabled)
    suspend fun setHapticActionConfirmEnabled(enabled: Boolean) = edge.setHapticActionConfirmEnabled(enabled)
    suspend fun setHapticSlotSelectionEnabled(enabled: Boolean) = edge.setHapticSlotSelectionEnabled(enabled)
    suspend fun setHapticConfirmLaunchEnabled(enabled: Boolean) = edge.setHapticConfirmLaunchEnabled(enabled)
    suspend fun addHiddenApp(packageName: String) = edge.addHiddenApp(packageName)
    suspend fun addFreezerApp(packageName: String) = edge.addFreezerApp(packageName)
    suspend fun removeFreezerApp(packageName: String) = edge.removeFreezerApp(packageName)
    suspend fun setFreezerShowInLauncher(enabled: Boolean) = edge.setFreezerShowInLauncher(enabled)
    suspend fun setFreezerWorkMode(modeId: Int) = edge.setFreezerWorkMode(modeId)
    suspend fun setFreezerShowSystemApps(enabled: Boolean) = edge.setFreezerShowSystemApps(enabled)
    suspend fun setFreezerAppPackages(packages: Set<String>) = edge.setFreezerAppPackages(packages)
    suspend fun setFreezerAppIntent(packageName: String, intent: FreezerAppIntent?) =
        edge.setFreezerAppIntent(packageName, intent)
    suspend fun clearFreezerAppIntents(packageNames: Set<String>) =
        edge.clearFreezerAppIntents(packageNames)
    suspend fun setExpandPanelSlotAction(index: Int, action: com.slideindex.app.gesture.GestureAction?) =
        edge.setExpandPanelSlotAction(index, action)

    suspend fun trimExpandPanelTrailingEmptySlots(minKeep: Int = 4) =
        edge.trimExpandPanelTrailingEmptySlots(minKeep)
    suspend fun removeHiddenApp(packageName: String) = edge.removeHiddenApp(packageName)
    suspend fun addPreviousAppExcludedPackage(packageName: String) =
        edge.addPreviousAppExcludedPackage(packageName)
    suspend fun removePreviousAppExcludedPackage(packageName: String) =
        edge.removePreviousAppExcludedPackage(packageName)
    suspend fun addAutoFillExcludedPackage(packageName: String) =
        edge.addAutoFillExcludedPackage(packageName)
    suspend fun removeAutoFillExcludedPackage(packageName: String) =
        edge.removeAutoFillExcludedPackage(packageName)
    suspend fun addExcludedTriggerApp(packageName: String) = edge.addExcludedTriggerApp(packageName)
    suspend fun removeExcludedTriggerApp(packageName: String) = edge.removeExcludedTriggerApp(packageName)
    suspend fun setExcludedAppSuppressTriggers(enabled: Boolean) = edge.setExcludedAppDefaultSuppressTriggers(enabled)
    suspend fun setExcludedAppSuppressCornerWheel(enabled: Boolean) = edge.setExcludedAppDefaultSuppressCornerWheel(enabled)
    suspend fun setExcludedAppSuppressFloatBall(enabled: Boolean) = edge.setExcludedAppDefaultSuppressFloatBall(enabled)
    suspend fun setExcludedAppScopes(packageName: String, scopes: ExcludedAppScopes) =
        edge.setExcludedAppScopes(packageName, scopes)
    suspend fun setKeyboardTriggerBehaviorPortrait(behavior: KeyboardTriggerBehavior) =
        edge.setKeyboardTriggerBehaviorPortrait(behavior)

    suspend fun setKeyboardTriggerBehaviorLandscape(behavior: KeyboardTriggerBehavior) =
        edge.setKeyboardTriggerBehaviorLandscape(behavior)

    suspend fun setKeyboardTriggerNarrowPercentPortrait(percent: Int) =
        edge.setKeyboardTriggerNarrowPercentPortrait(percent)

    suspend fun setKeyboardTriggerNarrowPercentLandscape(percent: Int) =
        edge.setKeyboardTriggerNarrowPercentLandscape(percent)

    suspend fun setHideTriggerInLandscape(enabled: Boolean) = edge.setHideTriggerInLandscape(enabled)
    suspend fun setHideTriggerOnLockScreen(enabled: Boolean) = edge.setHideTriggerOnLockScreen(enabled)
    suspend fun setHideTriggerOnLauncher(enabled: Boolean) = edge.setHideTriggerOnLauncher(enabled)
    suspend fun upsertGestureRule(rule: GestureRule) = edge.upsertGestureRule(rule)
    suspend fun removeGestureRule(id: String) = edge.removeGestureRule(id)

    /** 整体替换竖屏规则表；调用方负责把出厂默认补进 [rules]（见 EdgeSettingsMutator.setGestureRules）。 */
    suspend fun setGestureRules(rules: List<GestureRule>) = edge.setGestureRules(rules)
    suspend fun setSlotAction(
        side: PanelSide,
        trigger: GestureTriggerType,
        action: GestureAction,
        landscape: Boolean = false,
    ) = edge.setSlotAction(side, trigger, action, landscape)
    suspend fun setSlotTriggerMode(
        side: PanelSide,
        trigger: GestureTriggerType,
        triggerMode: GestureTriggerMode,
        landscape: Boolean = false,
    ) = edge.setSlotTriggerMode(side, trigger, triggerMode, landscape)
    suspend fun setSlotConfig(
        side: PanelSide,
        trigger: GestureTriggerType,
        action: GestureAction,
        triggerMode: GestureTriggerMode,
        handleId: String = TriggerHandle.DEFAULT_ID,
        landscape: Boolean = false,
    ) = edge.setSlotConfig(side, trigger, action, triggerMode, handleId, landscape)

    suspend fun setThemeColor(argb: Int) = overlay.setThemeColor(argb)
    suspend fun setCmfSeedArgb(argb: Int) = overlay.setCmfSeedArgb(argb)
    suspend fun setOverlayShadowEnabled(enabled: Boolean) = overlay.setOverlayShadowEnabled(enabled)
    suspend fun setDynamicColorEnabled(enabled: Boolean) = overlay.setDynamicColorEnabled(enabled)
    suspend fun setThemePaletteStyle(style: ThemePaletteStyle) = overlay.setThemePaletteStyle(style)
    suspend fun setThemeMode(mode: AppThemeMode) = overlay.setThemeMode(mode)
    suspend fun setCustomColorEnabled(enabled: Boolean) = overlay.setCustomColorEnabled(enabled)
    suspend fun setDarkBackgroundStyle(style: DarkBackgroundStyle) = overlay.setDarkBackgroundStyle(style)
    suspend fun setIconPlateMode(mode: IconPlateMode) = overlay.setIconPlateMode(mode)
    suspend fun setGlobalIconShape(shape: FvIconShape) = overlay.setGlobalIconShape(shape)
    suspend fun setGlobalIconFillScale(scale: Float) = overlay.setGlobalIconFillScale(scale)
    suspend fun setShowShortcutBadge(shown: Boolean) = overlay.setShowShortcutBadge(shown)
    suspend fun setSearchPanelIconShape(shape: PanelIconShape) = overlay.setSearchPanelIconShape(shape)
    suspend fun setQuickLauncherIconShape(shape: PanelIconShape) = overlay.setQuickLauncherIconShape(shape)
    suspend fun setWidgetPanelIconShape(shape: PanelIconShape) = overlay.setWidgetPanelIconShape(shape)
    suspend fun setHoneycombIconShape(shape: PanelIconShape) = overlay.setHoneycombIconShape(shape)
    suspend fun setHolographicLauncherIconShape(shape: PanelIconShape) = overlay.setHolographicLauncherIconShape(shape)
    suspend fun setThemeColorSpec(spec: AppColorSpec) = overlay.setThemeColorSpec(spec)
    suspend fun setBottomNavStyle(style: BottomNavStyle) = overlay.setBottomNavStyle(style)

    suspend fun setBottomNavRailExpanded(expanded: Boolean) = overlay.setBottomNavRailExpanded(expanded)
    suspend fun setBottomNavMode(mode: BottomNavMode) = overlay.setBottomNavMode(mode)
    suspend fun setBottomNavGlassEnabled(enabled: Boolean) = overlay.setBottomNavGlassEnabled(enabled)
    suspend fun setTopAppBarBlurStyle(style: TopAppBarBlurStyle) = overlay.setTopAppBarBlurStyle(style)
    suspend fun setUiDensityScale(scale: Float) = overlay.setUiDensityScale(scale)

    suspend fun setBottomNavBlurRadiusDp(value: Float) =
        overlay.setBottomNavBlurRadiusDp(value)
    suspend fun setFreeWindowEnabled(enabled: Boolean) = overlay.setFreeWindowEnabled(enabled)
    suspend fun setFreeWindowModeId(id: Int) = overlay.setFreeWindowModeId(id)
    suspend fun setFreeWindowLayout(
        portrait: FreeWindowLayoutFractions,
        landscape: FreeWindowLayoutFractions,
    ) = overlay.setFreeWindowLayout(portrait = portrait, landscape = landscape)
    suspend fun setFreeWindowLayoutDp(
        portrait: FreeWindowLayoutDp,
        landscape: FreeWindowLayoutDp,
    ) = overlay.setFreeWindowLayoutDp(portrait = portrait, landscape = landscape)
    suspend fun setFreeWindowFollowTriggerSide(enabled: Boolean) =
        overlay.setFreeWindowFollowTriggerSide(enabled)

    suspend fun setFreeWindowSwapExisting(enabled: Boolean) =
        overlay.setFreeWindowSwapExisting(enabled)
    suspend fun setAppLaunchPolicyId(id: Int) = overlay.setAppLaunchPolicyId(id)
    suspend fun setLongPressLaunchDurationMs(value: Int) = overlay.setLongPressLaunchDurationMs(value)
    suspend fun setFloatingPointerSensitivityFraction(value: Float) =
        overlay.setFloatingPointerSensitivityFraction(value)
    suspend fun setFloatingPointerJoystickDiameterPx(value: Float) = overlay.setFloatingPointerJoystickDiameterPx(value)
    suspend fun setFloatingPointerPointerDiameterPx(value: Float) = overlay.setFloatingPointerPointerDiameterPx(value)
    suspend fun setFloatingPointerDesignId(designId: String) = overlay.setFloatingPointerDesignId(designId)
    suspend fun setFloatingPointerRingThicknessPx(value: Float) = overlay.setFloatingPointerRingThicknessPx(value)
    suspend fun setFloatingPointerDotDiameterPx(value: Float) = overlay.setFloatingPointerDotDiameterPx(value)
    suspend fun setFloatingPointerRingColor(argb: Int) = overlay.setFloatingPointerRingColor(argb)
    suspend fun setFloatingPointerFillColor(argb: Int) = overlay.setFloatingPointerFillColor(argb)
    suspend fun setFloatingPointerDotColor(argb: Int) = overlay.setFloatingPointerDotColor(argb)
    suspend fun setFloatingPointerClickVisualFeedbackEnabled(enabled: Boolean) =
        overlay.setFloatingPointerClickVisualFeedbackEnabled(enabled)
    suspend fun setFloatingPointerClickHapticEnabled(enabled: Boolean) = overlay.setFloatingPointerClickHapticEnabled(enabled)
    suspend fun setFloatingPointerRippleColor(argb: Int) = overlay.setFloatingPointerRippleColor(argb)
    suspend fun setFloatingPointerTextPointerColor(argb: Int) =
        overlay.setFloatingPointerTextPointerColor(argb)
    suspend fun setFloatingPointerTextIconColor(argb: Int) =
        overlay.setFloatingPointerTextIconColor(argb)
    suspend fun setFloatingPointerTextIconBgColor(argb: Int) =
        overlay.setFloatingPointerTextIconBgColor(argb)
    suspend fun setFloatingPointerTextBorderColor(argb: Int) =
        overlay.setFloatingPointerTextBorderColor(argb)
    suspend fun setFloatingPointerTextFillColor(argb: Int) =
        overlay.setFloatingPointerTextFillColor(argb)
    suspend fun setFloatingPointerTextBorderStyle(styleId: Int) =
        overlay.setFloatingPointerTextBorderStyle(styleId)
    suspend fun setFloatingPointerTextIconText(text: String) =
        overlay.setFloatingPointerTextIconText(text)
    suspend fun setFloatingPointerTextIconBackgroundEnabled(enabled: Boolean) =
        overlay.setFloatingPointerTextIconBackgroundEnabled(enabled)
    suspend fun setFloatingPointerHintStyleCustom(enabled: Boolean) =
        overlay.setFloatingPointerHintStyleCustom(enabled)
    suspend fun setFloatingPointerHoverBorderColor(argb: Int) =
        overlay.setFloatingPointerHoverBorderColor(argb)
    suspend fun setFloatingPointerHoverBorderStyle(styleId: Int) =
        overlay.setFloatingPointerHoverBorderStyle(styleId)
    suspend fun setFloatingPointerHoverFillColor(argb: Int) =
        overlay.setFloatingPointerHoverFillColor(argb)
    suspend fun setFloatingPointerCaptureBorderColor(argb: Int) =
        overlay.setFloatingPointerCaptureBorderColor(argb)
    suspend fun setFloatingPointerCaptureBorderStyle(styleId: Int) =
        overlay.setFloatingPointerCaptureBorderStyle(styleId)
    suspend fun setFloatingPointerCaptureFillColor(argb: Int) =
        overlay.setFloatingPointerCaptureFillColor(argb)
    suspend fun setFloatingPointerTextBorderFlow(enabled: Boolean) =
        overlay.setFloatingPointerTextBorderFlow(enabled)
    suspend fun setFloatingPointerHoverBorderFlow(enabled: Boolean) =
        overlay.setFloatingPointerHoverBorderFlow(enabled)
    suspend fun setFloatingPointerCaptureBorderFlow(enabled: Boolean) =
        overlay.setFloatingPointerCaptureBorderFlow(enabled)
    suspend fun setFloatingPointerTextBorderFlowSpeed(speed: Int) =
        overlay.setFloatingPointerTextBorderFlowSpeed(speed)
    suspend fun setFloatingPointerHoverBorderFlowSpeed(speed: Int) =
        overlay.setFloatingPointerHoverBorderFlowSpeed(speed)
    suspend fun setFloatingPointerCaptureBorderFlowSpeed(speed: Int) =
        overlay.setFloatingPointerCaptureBorderFlowSpeed(speed)
    suspend fun setFloatingPointerTextBorderCorner(dp: Int) =
        overlay.setFloatingPointerTextBorderCorner(dp)
    suspend fun setFloatingPointerHoverBorderCorner(dp: Int) =
        overlay.setFloatingPointerHoverBorderCorner(dp)
    suspend fun setFloatingPointerCaptureBorderCorner(dp: Int) =
        overlay.setFloatingPointerCaptureBorderCorner(dp)
    suspend fun setFloatingPointerRippleSizeDp(value: Float) = overlay.setFloatingPointerRippleSizeDp(value)
    suspend fun setFloatingPointerRippleDurationMs(value: Int) = overlay.setFloatingPointerRippleDurationMs(value)
    suspend fun setFloatingPointerTrailType(type: FloatingPointerTrailType) = overlay.setFloatingPointerTrailType(type)
    suspend fun setFloatingPointerTrailDurationMs(value: Int) = overlay.setFloatingPointerTrailDurationMs(value)
    suspend fun setFloatingPointerTrailColor(argb: Int) = overlay.setFloatingPointerTrailColor(argb)
    suspend fun setFloatingPointerHideWhenJoystickReleased(enabled: Boolean) =
        overlay.setFloatingPointerHideWhenJoystickReleased(enabled)

    suspend fun setFloatingPointerClickDistanceThresholdDp(value: Float) =
        overlay.setFloatingPointerClickDistanceThresholdDp(value)
    suspend fun setFloatingPointerJoystickInnerColor(argb: Int) = overlay.setFloatingPointerJoystickInnerColor(argb)
    suspend fun setFloatingPointerJoystickOuterColor(argb: Int) = overlay.setFloatingPointerJoystickOuterColor(argb)
    suspend fun setFloatingPointerJoystickGradientRadiusFraction(value: Float) =
        overlay.setFloatingPointerJoystickGradientRadiusFraction(value)
    suspend fun setFloatingPointerHideOnOutsideClick(enabled: Boolean) = overlay.setFloatingPointerHideOnOutsideClick(enabled)
    suspend fun setFloatingPointerHideOnQuickSwipe(enabled: Boolean) = overlay.setFloatingPointerHideOnQuickSwipe(enabled)
    suspend fun setFloatingPointerHideWhenIdle(enabled: Boolean) = overlay.setFloatingPointerHideWhenIdle(enabled)
    suspend fun setFloatingPointerIdleHideDelayMs(value: Int) = overlay.setFloatingPointerIdleHideDelayMs(value)
    suspend fun setFloatingPointerReleaseClickAndDismiss(enabled: Boolean) =
        overlay.setFloatingPointerReleaseClickAndDismiss(enabled)
    suspend fun setFloatingPointerReleaseClickKeepJoystick(enabled: Boolean) =
        overlay.setFloatingPointerReleaseClickKeepJoystick(enabled)
    suspend fun setFloatingPointerReleaseClickMode(mode: FloatingPointerReleaseClickMode) =
        overlay.setFloatingPointerReleaseClickMode(mode)
    suspend fun setFloatingPointerHoverEnterSelect(enabled: Boolean) =
        overlay.setFloatingPointerHoverEnterSelect(enabled)
    suspend fun setFloatingPointerJoystickLongPressAction(action: GestureAction) = overlay.setFloatingPointerJoystickLongPressAction(action)
    suspend fun setFloatingPointerRadialAlwaysVisible(enabled: Boolean) = overlay.setFloatingPointerRadialAlwaysVisible(enabled)
    suspend fun setFloatingPointerRadialLongPressMs(value: Int) = overlay.setFloatingPointerRadialLongPressMs(value)
    suspend fun setFloatingPointerRadialOuterDiameterPx(value: Float) = overlay.setFloatingPointerRadialOuterDiameterPx(value)
    suspend fun setFloatingPointerRadialInnerDiameterPx(value: Float) = overlay.setFloatingPointerRadialInnerDiameterPx(value)
    suspend fun setFloatingPointerRadialOuterColor(argb: Int) = overlay.setFloatingPointerRadialOuterColor(argb)
    suspend fun setFloatingPointerRadialInnerColor(argb: Int) = overlay.setFloatingPointerRadialInnerColor(argb)
    suspend fun setFloatingPointerRadialDividerThicknessPx(value: Float) =
        overlay.setFloatingPointerRadialDividerThicknessPx(value)
    suspend fun setFloatingPointerRadialDividerColor(argb: Int) = overlay.setFloatingPointerRadialDividerColor(argb)
    suspend fun setFloatingPointerRadialIconSizeFraction(value: Float) = overlay.setFloatingPointerRadialIconSizeFraction(value)
    suspend fun setFloatingPointerRadialIconColor(argb: Int) = overlay.setFloatingPointerRadialIconColor(argb)
    suspend fun setFloatingPointerRadialSlotAction(index: Int, action: GestureAction) =
        overlay.setFloatingPointerRadialSlotAction(index, action)
    suspend fun resetFloatingPointerRadialDesignDefaults() = overlay.resetFloatingPointerRadialDesignDefaults()

    suspend fun setFingertipRingSlotCount(count: Int) = overlay.setFingertipRingSlotCount(count)
    suspend fun setFingertipRingSlotAction(index: Int, action: GestureAction) =
        overlay.setFingertipRingSlotAction(index, action)
    suspend fun setFingertipRingOrbitRadiusPx(value: Float) = overlay.setFingertipRingOrbitRadiusPx(value)
    suspend fun setFingertipRingIconSizePx(value: Float) = overlay.setFingertipRingIconSizePx(value)

    suspend fun setFloatingPointerEdgeThresholdDp(value: Float) = overlay.setFloatingPointerEdgeThresholdDp(value)
    suspend fun setFloatingPointerEdgePreviewSensitivity(value: Int) =
        overlay.setFloatingPointerEdgePreviewSensitivity(value)
    suspend fun setFloatingPointerEdgePreviewGlowSize(value: Int) = overlay.setFloatingPointerEdgePreviewGlowSize(value)
    suspend fun setFloatingPointerEdgePreviewShowIcon(enabled: Boolean) =
        overlay.setFloatingPointerEdgePreviewShowIcon(enabled)
    suspend fun setFloatingPointerEdgeVisualSizeDp(value: Float) = overlay.setFloatingPointerEdgeVisualSizeDp(value)
    suspend fun setFloatingPointerEdgeVisualOpacity(value: Int) = overlay.setFloatingPointerEdgeVisualOpacity(value)
    suspend fun setFloatingPointerEdgeVisualColor(argb: Int) = overlay.setFloatingPointerEdgeVisualColor(argb)
    suspend fun setFloatingPointerEdgeBarEnabled(side: FloatingPointerEdgeSide, enabled: Boolean) =
        overlay.setFloatingPointerEdgeBarEnabled(side, enabled)
    suspend fun setFloatingPointerEdgeBarSlotAction(
        side: FloatingPointerEdgeSide,
        slotIndex: Int,
        action: GestureAction,
    ) = overlay.setFloatingPointerEdgeBarSlotAction(side, slotIndex, action)
    suspend fun addFloatingPointerEdgeBarSlot(side: FloatingPointerEdgeSide) =
        overlay.addFloatingPointerEdgeBarSlot(side)
    suspend fun removeFloatingPointerEdgeBarSlot(side: FloatingPointerEdgeSide, slotIndex: Int) =
        overlay.removeFloatingPointerEdgeBarSlot(side, slotIndex)
    suspend fun resetFloatingPointerEdgeDefaults() = overlay.resetFloatingPointerEdgeDefaults()
    suspend fun resetFloatingPointerVisualDefaults() = overlay.resetFloatingPointerVisualDefaults()
    suspend fun resetFloatingPointerJoystickVisualDefaults() = overlay.resetFloatingPointerJoystickVisualDefaults()
    suspend fun resetFloatingPointerJoystickBehaviorDefaults() = overlay.resetFloatingPointerJoystickBehaviorDefaults()
    suspend fun setQuickLauncherPanels(
        panels: List<com.slideindex.app.launcher.QuickLauncherPanel>,
    ) = overlay.setQuickLauncherPanels(panels)

    suspend fun updateQuickLauncherPanelItems(
        panelId: String,
        items: List<com.slideindex.app.launcher.QuickLauncherItem>,
    ) = overlay.updateQuickLauncherPanelItems(panelId, items)

    suspend fun setQuickLauncherItems(items: List<com.slideindex.app.launcher.QuickLauncherItem>) =
        overlay.setQuickLauncherItems(items)
    suspend fun setHoneycombLauncherItems(items: List<com.slideindex.app.launcher.QuickLauncherItem>) =
        overlay.setHoneycombLauncherItems(items)

    suspend fun setQuickWheels(wheels: List<QuickWheel>) = overlay.setQuickWheels(wheels)

    suspend fun setFvRingLauncherSettings(
        axis: FvRingLauncherAxis,
        settings: FvRingLauncherSettings,
    ) = overlay.setFvRingLauncherSettings(axis, settings)

    suspend fun setFvRingLauncherSlot(
        axis: FvRingLauncherAxis,
        index: Int,
        item: com.slideindex.app.launcher.QuickLauncherItem,
    ) = overlay.setFvRingLauncherSlot(axis, index, item)

    suspend fun removeFvRingLauncherSlot(axis: FvRingLauncherAxis, index: Int) =
        overlay.removeFvRingLauncherSlot(axis, index)

    suspend fun setFvRingLauncherSlotIconOverride(
        axis: FvRingLauncherAxis,
        index: Int,
        override: FvRingLauncherSlotIconOverride?,
    ) = overlay.setFvRingLauncherSlotIconOverride(axis, index, override)

    suspend fun swapFvRingLauncherSlots(
        axis: FvRingLauncherAxis,
        fromIndex: Int,
        toIndex: Int,
    ) = overlay.swapFvRingLauncherSlots(axis, fromIndex, toIndex)

    suspend fun setFvRingLauncherCircleCount(
        axis: FvRingLauncherAxis,
        circleCount: Int,
    ) = overlay.setFvRingLauncherCircleCount(axis, circleCount)

    suspend fun setFvRingLauncherLinkAppearanceAxes(
        enabled: Boolean,
        activeAxis: FvRingLauncherAxis,
        mergeDirection: FvRingLauncherAxisMergeDirection?,
    ) = overlay.setFvRingLauncherLinkAppearanceAxes(enabled, activeAxis, mergeDirection)

    suspend fun setFvRingLauncherLinkSlotAxes(
        enabled: Boolean,
        activeAxis: FvRingLauncherAxis,
        mergeDirection: FvRingLauncherAxisMergeDirection?,
    ) = overlay.setFvRingLauncherLinkSlotAxes(enabled, activeAxis, mergeDirection)

    suspend fun setQuickLauncherDisplaySettings(settings: QuickLauncherDisplaySettings) =
        overlay.setQuickLauncherDisplaySettings(settings)

    suspend fun setHoneycombDisplaySettings(settings: HoneycombDisplaySettings) =
        overlay.setHoneycombDisplaySettings(settings)

    suspend fun setAppCarouselSwitcherSettings(settings: AppCarouselSwitcherSettings) =
        overlay.setAppCarouselSwitcherSettings(settings)
    suspend fun setCustomIndexJson(json: String) = overlay.setCustomIndexJson(json)
    suspend fun setCustomWidgetsJson(json: String) = overlay.setCustomWidgetsJson(json)

    suspend fun setHolographicLauncherTimeoutSeconds(value: Int) =
        overlay.setHolographicLauncherTimeoutSeconds(value)

    suspend fun setHolographicRotationSensitivity(value: Float) =
        overlay.setHolographicRotationSensitivity(value)

    suspend fun setHolographicHapticLevel(value: Int) =
        overlay.setHolographicHapticLevel(value)

    suspend fun setHolographicBackgroundStyle(value: Int) =
        overlay.setHolographicBackgroundStyle(value)

    suspend fun setHolographicBlurDp(value: Int) =
        overlay.setHolographicBlurDp(value)

    suspend fun setHolographicDimPercent(value: Int) =
        overlay.setHolographicDimPercent(value)

    suspend fun addHolographicHiddenApp(packageName: String) =
        overlay.addHolographicHiddenApp(packageName)

    suspend fun removeHolographicHiddenApp(packageName: String) =
        overlay.removeHolographicHiddenApp(packageName)

    suspend fun addHolographicLauncherApp(packageName: String) =
        overlay.addHolographicLauncherApp(packageName)

    suspend fun setHolographicAppMode(mode: HolographicAppMode) =
        overlay.setHolographicAppMode(mode)

    /**
     * 一次性迁移：把旧的「隐藏应用」黑名单并进选中列表并切到「排除选中应用」。
     * 返回 true 表示这次真的搬了（调用方可据此刷新一次界面）。
     */
    suspend fun migrateHolographicHiddenAppsOnce(installedPackages: Collection<String>): Boolean =
        overlay.migrateHolographicHiddenAppsOnce(installedPackages)

    suspend fun setHolographicLauncherApps(packageNames: List<String>) =
        overlay.setHolographicLauncherApps(packageNames)

    suspend fun removeHolographicLauncherApp(packageName: String) =
        overlay.removeHolographicLauncherApp(packageName)

    suspend fun setShellCommands(items: List<ShellCommand>) = overlay.setShellCommands(items)
    suspend fun setActivityShortcuts(items: List<com.slideindex.app.activity.ActivityShortcut>) =
        overlay.setActivityShortcuts(items)
    suspend fun setWidgetPanelPages(pages: List<com.slideindex.app.widget.WidgetPanelPage>) = overlay.setWidgetPanelPages(pages)
    suspend fun setWidgetPanelBlurEnabled(enabled: Boolean) = overlay.setWidgetPanelBlurEnabled(enabled)

    suspend fun setWidgetPanelFollowGlobalMaterial(enabled: Boolean) =
        overlay.setWidgetPanelFollowGlobalMaterial(enabled)

    suspend fun setWidgetPanelDimPercent(percent: Int) = overlay.setWidgetPanelDimPercent(percent)
    suspend fun setWidgetPanelBlurRadiusDp(radiusDp: Int) = overlay.setWidgetPanelBlurRadiusDp(radiusDp)
    suspend fun setWidgetPanelCloseOnClickMode(mode: Int) = overlay.setWidgetPanelCloseOnClickMode(mode)
    suspend fun setWidgetPanelShowLabels(show: Boolean) = overlay.setWidgetPanelShowLabels(show)
    suspend fun setWidgetPanelWidthFraction(fraction: Float) = overlay.setWidgetPanelWidthFraction(fraction)
    suspend fun setDebugPerformanceMonitorEnabled(enabled: Boolean) = overlay.setDebugPerformanceMonitorEnabled(enabled)

    suspend fun setFloatBallEnabled(enabled: Boolean) = overlay.setFloatBallEnabled(enabled)
    suspend fun setFloatBallSizeDp(value: Float) = overlay.setFloatBallSizeDp(value)
    suspend fun setFloatBallPickCrossArmDp(value: Float) = overlay.setFloatBallPickCrossArmDp(value)
    suspend fun setFloatBallOpacity(value: Float) = overlay.setFloatBallOpacity(value)
    suspend fun setFloatBallHideWhenIdle(enabled: Boolean) = overlay.setFloatBallHideWhenIdle(enabled)
    suspend fun setFloatBallIdleFreezeGif(enabled: Boolean) = overlay.setFloatBallIdleFreezeGif(enabled)
    suspend fun setFloatBallIdleOpacity(value: Float) = overlay.setFloatBallIdleOpacity(value)
    suspend fun setFloatBallIdleDelayMs(value: Int) = overlay.setFloatBallIdleDelayMs(value)
    suspend fun setFloatBallPosition(customCenterXFraction: Float, yFraction: Float) =
        overlay.setFloatBallPosition(customCenterXFraction, yFraction)

    suspend fun setFloatBallFreePosition(customCenterXFraction: Float, yFraction: Float) =
        overlay.setFloatBallFreePosition(customCenterXFraction, yFraction)

    suspend fun setFloatBallCustomCenterXFraction(fraction: Float) =
        overlay.setFloatBallCustomCenterXFraction(fraction)

    suspend fun setFloatBallPositionYFraction(yFraction: Float) =
        overlay.setFloatBallPositionYFraction(yFraction)

    suspend fun setFloatBallVisibleFraction(visibleFraction: Float) =
        overlay.setFloatBallVisibleFraction(visibleFraction)

    suspend fun setFloatBallOcrFallbackEnabled(enabled: Boolean) =
        overlay.setFloatBallOcrFallbackEnabled(enabled)

    suspend fun setFloatBallOcrModelId(modelId: String) =
        overlay.setFloatBallOcrModelId(modelId)

    suspend fun setFloatBallOcrLocalModelId(modelId: String) =
        overlay.setFloatBallOcrLocalModelId(modelId)

    suspend fun setOcrDownloadWifiOnly(enabled: Boolean) =
        overlay.setOcrDownloadWifiOnly(enabled)

    suspend fun setSttModelPackId(packId: String) =
        overlay.setSttModelPackId(packId)

    suspend fun setFloatBallPointerSpeedFraction(value: Float) =
        overlay.setFloatBallPointerSpeedFraction(value)

    suspend fun setFloatBallPointerSpeedVerticalFraction(value: Float) =
        overlay.setFloatBallPointerSpeedVerticalFraction(value)

    suspend fun setFloatBallPickAccelZoneFraction(value: Float) =
        overlay.setFloatBallPickAccelZoneFraction(value)

    suspend fun setFloatBallPositionMode(mode: FloatBallPositionMode) =
        overlay.setFloatBallPositionMode(mode)

    suspend fun setFloatBallActiveSide(side: FloatBallSide) =
        overlay.setFloatBallActiveSide(side)

    suspend fun setFloatBallLineHeightFraction(value: Float) =
        overlay.setFloatBallLineHeightFraction(value)

    suspend fun setFloatBallLineWidthDp(value: Float) =
        overlay.setFloatBallLineWidthDp(value)

    suspend fun setFloatBallLineOpacity(value: Float) =
        overlay.setFloatBallLineOpacity(value)

    suspend fun setFloatBallGestureAction(type: FloatBallGestureType, action: GestureAction) =
        overlay.setFloatBallGestureAction(type, action)

    suspend fun setFloatBallAppGestureAction(
        packageName: String,
        type: FloatBallGestureType,
        action: GestureAction,
    ) = overlay.setFloatBallAppGestureAction(packageName, type, action)

    suspend fun addFloatBallAppGestureOverride(packageName: String) =
        overlay.addFloatBallAppGestureOverride(packageName)

    suspend fun removeFloatBallAppGestureOverride(packageName: String) =
        overlay.removeFloatBallAppGestureOverride(packageName)

    suspend fun setFloatBallStyleType(type: FloatBallStyleType) =
        overlay.setFloatBallStyleType(type)

    suspend fun setFloatBallCustomImageUri(uri: String) =
        overlay.setFloatBallCustomImageUri(uri)

    suspend fun setFloatBallCustomImageNoCrop(enabled: Boolean) =
        overlay.setFloatBallCustomImageNoCrop(enabled)

    suspend fun setFloatBallCustomImageAspect(aspect: Float) =
        overlay.setFloatBallCustomImageAspect(aspect)

    suspend fun setFloatBallSlideshowUris(uris: List<String>) =
        overlay.setFloatBallSlideshowUris(uris)

    suspend fun setFloatBallSlideshowIntervalSeconds(seconds: Int) =
        overlay.setFloatBallSlideshowIntervalSeconds(seconds)

    suspend fun setFloatBallGifUri(uri: String) =
        overlay.setFloatBallGifUri(uri)

    suspend fun setFloatBallPickOffsetDp(value: Float) =
        overlay.setFloatBallPickOffsetDp(value)

    suspend fun setFloatBallPickTextSizeSp(value: Float) =
        overlay.setFloatBallPickTextSizeSp(value)

    suspend fun setFloatBallPickBottomTransitionFraction(value: Float) =
        overlay.setFloatBallPickBottomTransitionFraction(value)

    suspend fun setFloatBallPickTextFirstPanel(enabled: Boolean) =
        overlay.setFloatBallPickTextFirstPanel(enabled)

    suspend fun setFloatBallPickPanelStyle(style: PickResultPanelStyle) =
        overlay.setFloatBallPickPanelStyle(style)

    suspend fun setFloatBallPickSourceChipStyle(style: PickResultSourceChipStyle) =
        overlay.setFloatBallPickSourceChipStyle(style)
    suspend fun setFloatBallPickTabHeaderPlain(plain: Boolean) =
        overlay.setFloatBallPickTabHeaderPlain(plain)
    suspend fun setFloatBallPickTextSourcePreference(preference: PickResultTextSourcePreference) =
        overlay.setFloatBallPickTextSourcePreference(preference)

    suspend fun setFloatBallPickPanelPlacement(placement: PickResultPanelPlacement) =
        overlay.setFloatBallPickPanelPlacement(placement)

    suspend fun setFloatBallPickPanelCustomBottomInsetDp(value: Float) =
        overlay.setFloatBallPickPanelCustomBottomInsetDp(value)

    suspend fun setFloatBallPickSearchGridDefaultState(state: PickResultSearchGridDefaultState) =
        overlay.setFloatBallPickSearchGridDefaultState(state)

    suspend fun setFloatBallPickSearchGridLastExpanded(expanded: Boolean) =
        overlay.setFloatBallPickSearchGridLastExpanded(expanded)

    suspend fun setFloatBallPickTextModeDefault(state: PickResultTextModeDefault) =
        overlay.setFloatBallPickTextModeDefault(state)

    suspend fun setFloatBallPickTextModeLastMode(storageKey: String) =
        overlay.setFloatBallPickTextModeLastMode(storageKey)

    suspend fun setFloatBallPickWordTapGranularity(
        granularity: PickResultWordTapGranularity,
    ) = overlay.setFloatBallPickWordTapGranularity(granularity)

    suspend fun setFloatBallPickDefaultSearchEngineId(id: String?) =
        overlay.setFloatBallPickDefaultSearchEngineId(id)

    suspend fun setFloatBallPickAutoSelectAll(enabled: Boolean) =
        overlay.setFloatBallPickAutoSelectAll(enabled)

    suspend fun setFloatBallPickCopyDismissPanel(enabled: Boolean) =
        overlay.setFloatBallPickCopyDismissPanel(enabled)

    suspend fun setFloatBallPickClearSelectionOnCopy(enabled: Boolean) =
        overlay.setFloatBallPickClearSelectionOnCopy(enabled)

    suspend fun setFloatBallPickBarcodeFirst(enabled: Boolean) =
        overlay.setFloatBallPickBarcodeFirst(enabled)

    suspend fun setFloatBallPickCopyButtonPosition(position: PickResultCopyButtonPosition) =
        overlay.setFloatBallPickCopyButtonPosition(position)

    suspend fun setFloatBallPickImageToolbarPosition(position: PickResultImageToolbarPosition) =
        overlay.setFloatBallPickImageToolbarPosition(position)

    suspend fun setFloatBallPickIconBarEnabled(enabled: Boolean) =
        overlay.setFloatBallPickIconBarEnabled(enabled)

    suspend fun setFloatBallPickTextBarOrder(order: List<String>) =
        overlay.setFloatBallPickTextBarOrder(order)

    suspend fun setFloatBallPickTextBarHidden(hidden: Set<String>) =
        overlay.setFloatBallPickTextBarHidden(hidden)

    suspend fun setFloatBallPickImageBarOrder(order: List<String>) =
        overlay.setFloatBallPickImageBarOrder(order)

    suspend fun setFloatBallPickImageBarHidden(hidden: Set<String>) =
        overlay.setFloatBallPickImageBarHidden(hidden)

    suspend fun setFloatBallPickHapticEnabled(enabled: Boolean) =
        overlay.setFloatBallPickHapticEnabled(enabled)

    suspend fun setFloatBallPickMergeLinks(enabled: Boolean) =
        overlay.setFloatBallPickMergeLinks(enabled)

    suspend fun setFloatBallDragPickEnabled(enabled: Boolean) =
        overlay.setFloatBallDragPickEnabled(enabled)

    suspend fun setFloatBallDragPasteEnabled(enabled: Boolean) =
        overlay.setFloatBallDragPasteEnabled(enabled)

    suspend fun setFloatBallPickPanelEnterAnimationMs(value: Int) =
        overlay.setFloatBallPickPanelEnterAnimationMs(value)

    suspend fun setFloatBallPickPanelExitAnimationMs(value: Int) =
        overlay.setFloatBallPickPanelExitAnimationMs(value)

    suspend fun setFloatBallPointerSlopDp(value: Float) =
        overlay.setFloatBallPointerSlopDp(value)

    suspend fun setFloatBallHoverPauseDelayMs(value: Int) =
        overlay.setFloatBallHoverPauseDelayMs(value)

    suspend fun setFloatBallLongPressMs(value: Int) =
        overlay.setFloatBallLongPressMs(value)

    suspend fun setFloatBallRegionalCancelSlopDp(value: Float) =
        overlay.setFloatBallRegionalCancelSlopDp(value)

    suspend fun setFloatBallDownSwipeShortPercent(value: Float) =
        overlay.setFloatBallDownSwipeShortPercent(value)

    suspend fun setFloatBallSideSwipeShortPercent(value: Float) =
        overlay.setFloatBallSideSwipeShortPercent(value)

    suspend fun setFloatBallUpSwipeShortPercent(value: Float) =
        overlay.setFloatBallUpSwipeShortPercent(value)

    suspend fun setFloatBallOverlayAnchorAtTouchDown(enabled: Boolean) =
        overlay.setFloatBallOverlayAnchorAtTouchDown(enabled)

    suspend fun setFloatBallGestureHapticEnabled(enabled: Boolean) =
        overlay.setFloatBallGestureHapticEnabled(enabled)

    suspend fun setFloatBallBackGestureHapticEnabled(enabled: Boolean) =
        overlay.setFloatBallBackGestureHapticEnabled(enabled)

    suspend fun setFloatBallLongPressAutoSelectRingSlot(enabled: Boolean) =
        overlay.setFloatBallLongPressAutoSelectRingSlot(enabled)

    suspend fun setFloatBallInstantTranslate(enabled: Boolean) =
        overlay.setFloatBallInstantTranslate(enabled)

    suspend fun setFloatBallTranslateEngine(engine: FloatBallTranslateEngine) =
        overlay.setFloatBallTranslateEngine(engine)

    suspend fun setFloatBallTranslateTargetLang(languageCode: String) =
        overlay.setFloatBallTranslateTargetLang(languageCode)

    suspend fun setFloatBallTranslateAppPackage(packageName: String) =
        overlay.setFloatBallTranslateAppPackage(packageName)

    suspend fun setFloatBallImageSearchPickPanelTransparency(value: Float) =
        overlay.setFloatBallImageSearchPickPanelTransparency(value)

    suspend fun setShareImageOcrHistoryEnabled(enabled: Boolean) = overlay.setShareImageOcrHistoryEnabled(enabled)

    suspend fun setShareSheetEnabled(enabled: Boolean) = overlay.setShareSheetEnabled(enabled)

    suspend fun setClipboardBackgroundMonitoring(enabled: Boolean) = overlay.setClipboardBackgroundMonitoring(enabled)

    suspend fun setClipboardBackgroundMonitoringMode(mode: ClipboardMonitoringMode) =
        overlay.setClipboardBackgroundMonitoringMode(mode)

    suspend fun setClipboardOverlayEnabled(enabled: Boolean) =
        overlay.setClipboardOverlayEnabled(enabled)

    suspend fun setClipboardOverlayScalePercent(percent: Int) =
        overlay.setClipboardOverlayScalePercent(percent)

    suspend fun setClipboardOverlayPosition(
        xFraction: Float,
        yFraction: Float,
        landscape: Boolean,
    ) = overlay.setClipboardOverlayPosition(xFraction, yFraction, landscape)

    suspend fun setClipboardOverlayGlassEnabled(enabled: Boolean) =
        overlay.setClipboardOverlayGlassEnabled(enabled)

    suspend fun setClipboardLinkCapsuleEnabled(enabled: Boolean) =
        overlay.setClipboardLinkCapsuleEnabled(enabled)

    suspend fun setClipboardLinkCapsuleAutoDismissSeconds(seconds: Int) =
        overlay.setClipboardLinkCapsuleAutoDismissSeconds(seconds)

    suspend fun setClipboardLinkCapsuleMaxItems(count: Int) =
        overlay.setClipboardLinkCapsuleMaxItems(count)

    suspend fun setClipboardLinkCapsuleDismissOnTouchOutside(enabled: Boolean) =
        overlay.setClipboardLinkCapsuleDismissOnTouchOutside(enabled)

    suspend fun setClipboardLinkCapsuleAnchor(edge: String, yRatio: Float) =
        overlay.setClipboardLinkCapsuleAnchor(edge, yRatio)

    suspend fun setClipboardLinkCapsuleNotifyEnabled(enabled: Boolean) =
        overlay.setClipboardLinkCapsuleNotifyEnabled(enabled)

    suspend fun setClipboardLinkCapsuleSizeDp(value: Float) =
        overlay.setClipboardLinkCapsuleSizeDp(value)

    suspend fun setClipboardLinkCapsuleSpacingDp(value: Float) =
        overlay.setClipboardLinkCapsuleSpacingDp(value)

    suspend fun setClipboardLinkCapsuleDisplayStyle(style: String) =
        overlay.setClipboardLinkCapsuleDisplayStyle(style)

    suspend fun setClipboardLinkCapsuleHideWhenUnmatched(enabled: Boolean) =
        overlay.setClipboardLinkCapsuleHideWhenUnmatched(enabled)

    suspend fun setClipboardScreenshotMonitoring(enabled: Boolean) =
        overlay.setClipboardScreenshotMonitoring(enabled)

    suspend fun setClipboardHistoryMaxEntries(maxEntries: Int) =
        overlay.setClipboardHistoryMaxEntries(maxEntries)

    suspend fun setClipboardHistoryFloatEnabled(enabled: Boolean) =
        overlay.setClipboardHistoryFloatEnabled(enabled)

    suspend fun setClipboardHistoryFloatEnabledLandscape(enabled: Boolean) =
        overlay.setClipboardHistoryFloatEnabledLandscape(enabled)

    suspend fun setClipboardHistoryFloatLockPosition(lock: Boolean) =
        overlay.setClipboardHistoryFloatLockPosition(lock)

    suspend fun setClipboardHistoryFloatHandleSide(side: HistoryFloatHandleSide) =
        overlay.setClipboardHistoryFloatHandleSide(side)

    suspend fun setClipboardHistoryFloatHandleY(y: Int, landscape: Boolean) =
        overlay.setClipboardHistoryFloatHandleY(y, landscape)

    suspend fun setClipboardHistoryFloatHandleWidthDp(widthDp: Float) =
        overlay.setClipboardHistoryFloatHandleWidthDp(widthDp)

    suspend fun setClipboardHistoryFloatHandleHeightDp(heightDp: Float) =
        overlay.setClipboardHistoryFloatHandleHeightDp(heightDp)

    suspend fun setClipboardHistoryFloatHandleAlpha(alpha: Float) =
        overlay.setClipboardHistoryFloatHandleAlpha(alpha)


    suspend fun setClipboardFloatShowChip(showChip: Boolean) =
        overlay.setClipboardFloatShowChip(showChip)

    suspend fun setClipboardImeAutoShow(enabled: Boolean) =
        overlay.setClipboardImeAutoShow(enabled)

    suspend fun setClipboardFloatListStyle(style: ClipboardFloatListStyle) =
        overlay.setClipboardFloatListStyle(style)

    suspend fun setClipboardFloatNewestAtBottom(enabled: Boolean) =
        overlay.setClipboardFloatNewestAtBottom(enabled)

    suspend fun setClipboardFloatTabsAtBottom(enabled: Boolean) =
        overlay.setClipboardFloatTabsAtBottom(enabled)

    suspend fun setClipboardFloatEntryClickAction(action: ClipboardFloatEntryClickAction) =
        overlay.setClipboardFloatEntryClickAction(action)

    suspend fun setClipboardFloatAutoDimWhenUnfocused(autoDim: Boolean) =
        overlay.setClipboardFloatAutoDimWhenUnfocused(autoDim)

    suspend fun setClipboardFloatAutoCloseSeconds(seconds: Int) =
        overlay.setClipboardFloatAutoCloseSeconds(seconds)

    suspend fun setClipboardFloatGeometry(
        x: Int,
        y: Int,
        widthDp: Int,
        heightDp: Int,
        landscape: Boolean,
    ) = overlay.setClipboardFloatGeometry(x, y, widthDp, heightDp, landscape)

    suspend fun setClipboardFloatChipGeometry(
        x: Int,
        y: Int,
        followIme: Boolean,
        landscape: Boolean,
    ) = overlay.setClipboardFloatChipGeometry(x, y, followIme, landscape)

    suspend fun setClipboardFloatOrientationGeometry(
        landscape: Boolean,
        geometry: ClipboardFloatOrientationGeometry,
        chipFollowIme: Boolean,
    ) = overlay.setClipboardFloatOrientationGeometry(landscape, geometry, chipFollowIme)

    suspend fun addClipboardFloatBlockedPackage(packageName: String) =
        overlay.addClipboardFloatBlockedPackage(packageName)

    suspend fun removeClipboardFloatBlockedPackage(packageName: String) =
        overlay.removeClipboardFloatBlockedPackage(packageName)

    suspend fun addClipboardLsposedWhitelistPackage(packageName: String) =
        overlay.addClipboardLsposedWhitelistPackage(packageName)

    suspend fun setClipboardMonitoringChannel(channel: ClipboardMonitoringChannel) =
        overlay.setClipboardMonitoringChannel(channel)

    suspend fun setClipboardMonitoringCapture(capture: ClipboardMonitoringCapture) =
        overlay.setClipboardMonitoringCapture(capture)

    suspend fun removeClipboardLsposedWhitelistPackage(packageName: String) =
        overlay.removeClipboardLsposedWhitelistPackage(packageName)

    suspend fun setClipboardPasteFvStyleEnabled(enabled: Boolean) =
        overlay.setClipboardPasteFvStyleEnabled(enabled)

    suspend fun recordClipboardFloatPasteResult(success: Boolean) =
        overlay.recordClipboardFloatPasteResult(success)

    suspend fun setStashPanelHandleOpenTab(tab: StashPanelHandleOpenTab) =
        overlay.setStashPanelHandleOpenTab(tab)

    suspend fun setStashPanelWidthMode(mode: StashPanelWidthMode) =
        overlay.setStashPanelWidthMode(mode)

    suspend fun setStashPanelCustomWidthFraction(fraction: Float?) =
        overlay.setStashPanelCustomWidthFraction(fraction)

    suspend fun setStashPanelHeightMode(mode: StashPanelHeightMode) =
        overlay.setStashPanelHeightMode(mode)

    suspend fun setStashPanelCustomHeightFraction(fraction: Float?) =
        overlay.setStashPanelCustomHeightFraction(fraction)

    suspend fun setOverlayBlurEnabled(enabled: Boolean) =
        overlay.setOverlayBlurEnabled(enabled)

    suspend fun setOverlayBlurRadiusDp(radiusDp: Int) =
        overlay.setOverlayBlurRadiusDp(radiusDp)

    suspend fun setOverlayOpacityPercent(percent: Int) =
        overlay.setOverlayOpacityPercent(percent)

    suspend fun setOverlayCornerRadiusDp(cornerRadiusDp: Int) =
        overlay.setOverlayCornerRadiusDp(cornerRadiusDp)

    suspend fun setOverlayBorderShimmerPercent(percent: Int) =
        overlay.setOverlayBorderShimmerPercent(percent)

    suspend fun setOverlayAdvancedShimmerEnabled(enabled: Boolean) =
        overlay.setOverlayAdvancedShimmerEnabled(enabled)

    suspend fun setOverlayBorderHighlightPercent(percent: Int) =
        overlay.setOverlayBorderHighlightPercent(percent)

    suspend fun setOverlayRadialGlossPercent(percent: Int) =
        overlay.setOverlayRadialGlossPercent(percent)

    suspend fun setOverlayVerticalGlossPercent(percent: Int) =
        overlay.setOverlayVerticalGlossPercent(percent)

    suspend fun setBackdropBlurEnabled(enabled: Boolean) =
        overlay.setBackdropBlurEnabled(enabled)

    suspend fun setBackdropBlurRadiusDp(radiusDp: Int) =
        overlay.setBackdropBlurRadiusDp(radiusDp)

    suspend fun setBackdropDimPercent(percent: Int) =
        overlay.setBackdropDimPercent(percent)

    suspend fun setSearchPanelBlurModeId(modeId: Int) =
        overlay.setSearchPanelBlurModeId(modeId)

    suspend fun setExpandPanelBlurModeId(modeId: Int) =
        overlay.setExpandPanelBlurModeId(modeId)
    suspend fun setExpandPanelCentered(centered: Boolean) =
        overlay.setExpandPanelCentered(centered)
    suspend fun setExpandPanelBottomMarginDp(marginDp: Int) =
        overlay.setExpandPanelBottomMarginDp(marginDp)
    suspend fun setShowToggleStateDots(enabled: Boolean) =
        overlay.setShowToggleStateDots(enabled)
    suspend fun setShowToggleStateToast(enabled: Boolean) =
        overlay.setShowToggleStateToast(enabled)

    suspend fun setStashPanelBlurModeId(modeId: Int) =
        overlay.setStashPanelBlurModeId(modeId)

    suspend fun setPickResultBlurModeId(modeId: Int) =
        overlay.setPickResultBlurModeId(modeId)

    suspend fun setWidgetPanelBlurModeId(modeId: Int) =
        overlay.setWidgetPanelBlurModeId(modeId)

    suspend fun setDefaultImageViewerPackage(packageName: String?) = overlay.setDefaultImageViewerPackage(packageName)
    suspend fun setPickImageTapAction(action: PickImageTapAction) = overlay.setPickImageTapAction(action)
    suspend fun setImageEditorDelayDeleteEnabled(enabled: Boolean) = overlay.setImageEditorDelayDeleteEnabled(enabled)
    suspend fun setImageEditorGradientBackgroundEnabled(enabled: Boolean) =
        overlay.setImageEditorGradientBackgroundEnabled(enabled)

    suspend fun setSearchEngines(engines: List<SearchEngineConfig>) =
        overlay.setSearchEngines(engines)

    /**
     * 引擎列表的原子「读 → 改 → 写」。
     *
     * 基线取自 DataStore 事务内部的原始 prefs，而不是 ViewModel 的 `settings.value`：
     * 后者是 `stateIn(WhileSubscribed)` 的快照，页面没有订阅者时不会更新，拿它拼新列表
     * 会把别处刚落库的引擎整表覆盖掉（图片分享批量添加曾因此每次只留下最后一条）。
     */
    suspend fun updateSearchEngines(
        transform: (List<SearchEngineConfig>) -> List<SearchEngineConfig>,
    ): Result<Unit> = editor.edit { prefs ->
        val updated = transform(SearchEngineStore.readFromPreferences(prefs, context))
        prefs[SettingsPreferenceKeys.SEARCH_ENGINES_JSON] = SearchEngineStore.encode(updated)
        prefs[SettingsPreferenceKeys.SEARCH_ENGINES_INITIALIZED] = true
    }

    /**
     * 一次性迁移：旧版本把分享 / 外部跳转引擎的图标落成了快照，这里补上「跟随的应用包名」。
     *
     * 只在首次执行（标记见 [SettingsPreferenceKeys.SEARCH_ENGINE_ICON_SOURCE_MIGRATED]）：
     * 备份导入的旧数据不会被反复改写，用户手动切回固定图标的结果也不会被覆盖。
     */
    /**
     * 按 [SettingsSchemaMigrations] 的版本表执行未完成的 schema 迁移。
     *
     * 与下面那些 `*Once` 一次性修复的区别：这里由**版本号**驱动，顺序由表定义，
     * 不再依赖「每个键一个布尔标记 + init 里的排列顺序」。失败时不写版本号，下次启动整批重跑。
     */
    private suspend fun runSettingsSchemaMigrations() {
        val current = editor.readRawPreferences()[SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION] ?: 0
        if (current >= SettingsSchemaMigrations.CURRENT_VERSION) return
        SettingsSchemaMigrations.pending(current).forEach { migration ->
            editor.edit { prefs -> migration.block(prefs) }.getOrThrow()
        }
        editor.edit { prefs ->
            prefs[SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION] =
                SettingsSchemaMigrations.CURRENT_VERSION
        }.getOrThrow()
    }

    private suspend fun migrateSearchEngineIconSourcesOnce() = editor.edit { prefs ->
        if (prefs[SettingsPreferenceKeys.SEARCH_ENGINE_ICON_SOURCE_MIGRATED] == true) return@edit
        prefs[SettingsPreferenceKeys.SEARCH_ENGINE_ICON_SOURCE_MIGRATED] = true
        if (prefs[SettingsPreferenceKeys.SEARCH_ENGINES_INITIALIZED] != true) return@edit
        val raw = prefs[SettingsPreferenceKeys.SEARCH_ENGINES_JSON] ?: return@edit
        val engines = SearchEngineStore.decodeOrEmpty(raw)
        if (engines.isEmpty()) return@edit
        val migrated = SearchEngineIconSourceMigration.migrate(engines)
        if (migrated != engines) {
            prefs[SettingsPreferenceKeys.SEARCH_ENGINES_JSON] = SearchEngineStore.encode(migrated)
        }
    }

    suspend fun setLauncherShortcutMenuOrder(ids: List<String>) =
        overlay.setLauncherShortcutMenuOrder(ids)

    suspend fun setLauncherShortcutMenuDisabled(ids: Set<String>) =
        overlay.setLauncherShortcutMenuDisabled(ids)

    suspend fun setSearchEngineGridColumns(value: Int) =
        overlay.setSearchEngineGridColumns(value)

    suspend fun setSearchEngineGridRows(value: Int) =
        overlay.setSearchEngineGridRows(value)

    suspend fun setSearchEngineShowLabels(enabled: Boolean) =
        overlay.setSearchEngineShowLabels(enabled)

    suspend fun setSearchEngineIconShape(shape: SearchEngineIconShape) =
        overlay.setSearchEngineIconShape(shape)

    suspend fun setSearchPanelDefaultEngineId(id: String?) =
        overlay.setSearchPanelDefaultEngineId(id)

    suspend fun setSearchPanelInputBehavior(behavior: SearchPanelInputBehavior) =
        overlay.setSearchPanelInputBehavior(behavior)

    suspend fun setSearchPanelEnterAction(action: SearchPanelEnterAction) =
        overlay.setSearchPanelEnterAction(action)

    suspend fun setSearchPanelSelectAllToolbar(enabled: Boolean) =
        overlay.setSearchPanelSelectAllToolbar(enabled)

    suspend fun setSearchPanelShowEngines(enabled: Boolean) =
        overlay.setSearchPanelShowEngines(enabled)

    suspend fun setSearchPanelContactSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelContactSearchEnabled(enabled)

    suspend fun setSearchPanelFileSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelFileSearchEnabled(enabled)

    suspend fun setSearchPanelAppSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelAppSearchEnabled(enabled)

    suspend fun setSearchPanelSettingsSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelSettingsSearchEnabled(enabled)

    suspend fun setSearchPanelShortcutSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelShortcutSearchEnabled(enabled)
    suspend fun setSearchPanelLibrarySearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelLibrarySearchEnabled(enabled)

    suspend fun setSearchPanelLibraryDisplayStyle(style: SearchPanelAppDisplayStyle) =
        overlay.setSearchPanelLibraryDisplayStyle(style)

    suspend fun setSearchPanelClipboardSearchEnabled(enabled: Boolean) =
        overlay.setSearchPanelClipboardSearchEnabled(enabled)

    suspend fun setSearchPanelFileTypesEnabled(types: Set<String>) =
        overlay.setSearchPanelFileTypesEnabled(types)

    suspend fun setSearchPanelFileShowFolders(enabled: Boolean) =
        overlay.setSearchPanelFileShowFolders(enabled)

    suspend fun setSearchPanelFileShowSystemFiles(enabled: Boolean) =
        overlay.setSearchPanelFileShowSystemFiles(enabled)

    suspend fun setSearchPanelFilePreviewsEnabled(enabled: Boolean) =
        overlay.setSearchPanelFilePreviewsEnabled(enabled)

    suspend fun setSearchPanelFileFolderWhitelist(patterns: Set<String>) =
        overlay.setSearchPanelFileFolderWhitelist(patterns)

    suspend fun setSearchPanelFileFolderBlacklist(patterns: Set<String>) =
        overlay.setSearchPanelFileFolderBlacklist(patterns)

    suspend fun setSearchPanelBarPosition(position: SearchPanelBarPosition) =
        overlay.setSearchPanelBarPosition(position)

    suspend fun setSearchPanelFollowTriggerSide(enabled: Boolean) =
        overlay.setSearchPanelFollowTriggerSide(enabled)

    suspend fun setSearchPanelListOrder(order: SearchPanelListOrder) =
        overlay.setSearchPanelListOrder(order)

    suspend fun setSearchPanelAppDisplayStyle(style: SearchPanelAppDisplayStyle) =
        overlay.setSearchPanelAppDisplayStyle(style)

    suspend fun setSearchPanelCalculatorEnabled(enabled: Boolean) =
        overlay.setSearchPanelCalculatorEnabled(enabled)

    suspend fun setSearchPanelBackgroundStyle(style: Int) =
        overlay.setSearchPanelBackgroundStyle(style)

    suspend fun setSearchPanelBlurRadiusDp(value: Int) =
        overlay.setSearchPanelBlurRadiusDp(value)

    suspend fun setSearchPanelDimPercent(value: Int) =
        overlay.setSearchPanelDimPercent(value)

    suspend fun setSearchPanelWebSuggestionsEnabled(enabled: Boolean) =
        overlay.setSearchPanelWebSuggestionsEnabled(enabled)

    suspend fun setSearchPanelWebSuggestionsCount(count: Int) =
        overlay.setSearchPanelWebSuggestionsCount(count)

    suspend fun setSearchPanelHistoryMaxEntries(maxEntries: Int) =
        overlay.setSearchPanelHistoryMaxEntries(maxEntries)

    suspend fun setSearchMatchFeature(feature: SearchMatchFeature) =
        overlay.setSearchMatchFeature(feature)

    suspend fun setSearchPanelSectionAliases(aliases: SearchPanelSectionAliasSettings) =
        overlay.setSearchPanelSectionAliases(aliases)

    suspend fun setAggregatedImageSearchEngines(configs: List<AggregatedImageSearchEngineConfig>) =
        overlay.setAggregatedImageSearchEngines(configs)

    suspend fun setSearchPanelShowAggregatedImageEntry(enabled: Boolean) =
        overlay.setSearchPanelShowAggregatedImageEntry(enabled)

    suspend fun setSearchPanelPinnedAppsEnabled(enabled: Boolean) =
        overlay.setSearchPanelPinnedAppsEnabled(enabled)

    suspend fun setSearchPanelPinnedApps(targets: List<String>) =
        overlay.setSearchPanelPinnedApps(targets)

    suspend fun setOtpCopyToClipboard(enabled: Boolean) = otp.setOtpCopyToClipboard(enabled)
    suspend fun setOtpKeywordsRegex(value: String) = otp.setOtpKeywordsRegex(value)
    suspend fun setOtpUserMatchRules(rules: List<com.slideindex.app.otp.OtpMatchRule>) = otp.setOtpUserMatchRules(rules)
    suspend fun setOtpDisabledOfficialRuleIds(ids: Set<String>) = otp.setOtpDisabledOfficialRuleIds(ids)
    suspend fun setOtpOfficialRuleEnabled(ruleId: String, enabled: Boolean) = otp.setOtpOfficialRuleEnabled(ruleId, enabled)
    suspend fun setOtpAutoInputEnabled(enabled: Boolean) = otp.setOtpAutoInputEnabled(enabled)
    suspend fun setOtpAutoConfirmEnabled(enabled: Boolean) = otp.setOtpAutoConfirmEnabled(enabled)
    suspend fun setOtpAutoInputDelayMs(value: Int) = otp.setOtpAutoInputDelayMs(value)
    suspend fun setOtpAutoInputIntervalMs(value: Int) = otp.setOtpAutoInputIntervalMs(value)
    suspend fun setOtpLsposedSmsCaptureEnabled(enabled: Boolean) = otp.setOtpLsposedSmsCaptureEnabled(enabled)
    suspend fun setOtpLsposedSystemInjectEnabled(enabled: Boolean) = otp.setOtpLsposedSystemInjectEnabled(enabled)
    suspend fun setOtpCodeNotificationEnabled(enabled: Boolean) = otp.setOtpCodeNotificationEnabled(enabled)
    suspend fun setOtpCodeNotificationRetentionSeconds(value: Int) =
        otp.setOtpCodeNotificationRetentionSeconds(value)
    suspend fun setOtpShowCodeToast(enabled: Boolean) = otp.setOtpShowCodeToast(enabled)
    suspend fun setOtpSmsBlacklist(rules: com.slideindex.app.otp.SmsBlacklistRuleSet) =
        otp.setOtpSmsBlacklist(rules)
    suspend fun setOtpBlockCodeSmsEnabled(enabled: Boolean) = otp.setOtpBlockCodeSmsEnabled(enabled)
    suspend fun setOtpMarkSmsReadEnabled(enabled: Boolean) = otp.setOtpMarkSmsReadEnabled(enabled)
    suspend fun setOtpDeleteSmsAfterExtractEnabled(enabled: Boolean) =
        otp.setOtpDeleteSmsAfterExtractEnabled(enabled)
    suspend fun setOtpRecordCodeEnabled(enabled: Boolean) = otp.setOtpRecordCodeEnabled(enabled)
    suspend fun setOtpRecordPlainSmsEnabled(enabled: Boolean) = otp.setOtpRecordPlainSmsEnabled(enabled)
    suspend fun setOtpRecordAppNotifyEnabled(enabled: Boolean) = otp.setOtpRecordAppNotifyEnabled(enabled)
    suspend fun setOtpRecordCodeLimit(value: Int) = otp.setOtpRecordCodeLimit(value)
    suspend fun setOtpRecordPlainSmsLimit(value: Int) = otp.setOtpRecordPlainSmsLimit(value)
    suspend fun setOtpRecordAppNotifyLimit(value: Int) = otp.setOtpRecordAppNotifyLimit(value)
    suspend fun setOtpBlockedPackages(packages: Set<String>) = otp.setOtpBlockedPackages(packages)

    suspend fun setShakeGesturesEnabled(enabled: Boolean) = shake.setShakeGesturesEnabled(enabled)
    suspend fun setShakeWorkModes(modes: Set<ShakeWorkMode>) = shake.setShakeWorkModes(modes)
    suspend fun setShakeGestureAction(type: ShakeGestureType, action: GestureAction) = shake.setShakeGestureAction(type, action)
    suspend fun addShakeMenu(menu: com.slideindex.app.shake.ShakeMenu) = shake.addShakeMenu(menu)
    suspend fun updateShakeMenu(menu: com.slideindex.app.shake.ShakeMenu) = shake.updateShakeMenu(menu)
    suspend fun setShakeMenuAction(
        menuId: String,
        type: ShakeGestureType,
        action: GestureAction,
    ) = shake.setShakeMenuAction(menuId, type, action)
    suspend fun removeShakeMenu(menuId: String) = shake.removeShakeMenu(menuId)
    suspend fun setShakeMenuGuardMs(valueMs: Long) = shake.setShakeMenuGuardMs(valueMs)
    suspend fun setShakeMenuDisplayDelayMs(valueMs: Long) = shake.setShakeMenuDisplayDelayMs(valueMs)
    suspend fun setShowShakeMenuOverlay(enabled: Boolean) = shake.setShowShakeMenuOverlay(enabled)
    suspend fun setLockScreenShakeAction(type: ShakeGestureType, action: GestureAction) = shake.setLockScreenShakeAction(type, action)
    suspend fun setPerAppShakeAction(packageName: String, type: ShakeGestureType, action: GestureAction) =
        shake.setPerAppShakeAction(packageName, type, action)
    suspend fun addPerAppShakeConfig(packageName: String) = shake.addPerAppShakeConfig(packageName)
    suspend fun removePerAppShakeConfig(packageName: String) = shake.removePerAppShakeConfig(packageName)
    suspend fun setShakeDirectionSensitivity(type: ShakeGestureType, value: Float) =
        shake.setShakeDirectionSensitivity(type, value)
    suspend fun setIndependentAppShakeEnabled(enabled: Boolean) = shake.setIndependentAppShakeEnabled(enabled)
    suspend fun setShakeGlobalSensitivity(value: Float) = shake.setShakeGlobalSensitivity(value)
    suspend fun setShakeIndependentSensitivityEnabled(enabled: Boolean) = shake.setShakeIndependentSensitivityEnabled(enabled)
    suspend fun setShakeVibrationFeedbackEnabled(enabled: Boolean) = shake.setShakeVibrationFeedbackEnabled(enabled)
    suspend fun setShakeAnimationFeedbackEnabled(enabled: Boolean) = shake.setShakeAnimationFeedbackEnabled(enabled)
    suspend fun setShakeAnimationColor(argb: Int) = shake.setShakeAnimationColor(argb)
    suspend fun setShakeDisableInLandscape(enabled: Boolean) = shake.setShakeDisableInLandscape(enabled)
    suspend fun setBackTapEnabled(enabled: Boolean) = shake.setBackTapEnabled(enabled)
    suspend fun setBackTapSensitivity(value: Int) = shake.setBackTapSensitivity(value)
    suspend fun setBackTapRange(value: Int) = shake.setBackTapRange(value)
    suspend fun setBackTapMode(mode: com.slideindex.app.backtap.BackTapMode) = shake.setBackTapMode(mode)
    suspend fun setBackTapPauseWhileCharging(enabled: Boolean) = shake.setBackTapPauseWhileCharging(enabled)
    suspend fun setBackTapVibrationFeedbackEnabled(enabled: Boolean) = shake.setBackTapVibrationFeedbackEnabled(enabled)
    suspend fun setBackTapAction(action: GestureAction) = shake.setBackTapAction(action)
    suspend fun addShakeBlacklistedApp(packageName: String) = shake.addShakeBlacklistedApp(packageName)
    suspend fun removeShakeBlacklistedApp(packageName: String) = shake.removeShakeBlacklistedApp(packageName)

    // 侧滑手势「按应用分档」（GitHub issue #26）：档 = 一整片独立的触钮集合快照。
    suspend fun setIndependentAppGestureEnabled(enabled: Boolean) =
        gestureProfiles.setIndependentAppGestureEnabled(enabled)

    suspend fun upsertGestureProfile(profile: GestureProfile) =
        gestureProfiles.upsertGestureProfile(profile)

    suspend fun updateGestureProfile(profile: GestureProfile) =
        gestureProfiles.updateGestureProfile(profile)

    suspend fun removeGestureProfile(id: String) = gestureProfiles.removeGestureProfile(id)

    suspend fun setGestureProfileSnapshot(id: String, snapshot: GestureProfileSnapshot) =
        gestureProfiles.setGestureProfileSnapshot(id, snapshot)

    suspend fun setCornerGestureEnabled(enabled: Boolean) = overlay.setCornerGestureEnabled(enabled)
    suspend fun setCornerGestureLeftEnabled(enabled: Boolean) = overlay.setCornerGestureLeftEnabled(enabled)
    suspend fun setCornerGestureRightEnabled(enabled: Boolean) = overlay.setCornerGestureRightEnabled(enabled)
    suspend fun setCornerGestureVerticalEdgeWidthDp(value: Float) =
        overlay.setCornerGestureVerticalEdgeWidthDp(value)
    suspend fun setCornerGestureVerticalEdgeHeightDp(value: Float) =
        overlay.setCornerGestureVerticalEdgeHeightDp(value)
    suspend fun setCornerGestureHorizontalEdgeWidthDp(value: Float) =
        overlay.setCornerGestureHorizontalEdgeWidthDp(value)
    suspend fun setCornerGestureHorizontalEdgeHeightDp(value: Float) =
        overlay.setCornerGestureHorizontalEdgeHeightDp(value)
    suspend fun setCornerGestureTriggerSlopDp(value: Float) = overlay.setCornerGestureTriggerSlopDp(value)
    suspend fun setCornerGestureHideInLandscape(enabled: Boolean) = overlay.setCornerGestureHideInLandscape(enabled)
    suspend fun setCornerGestureLandscapePreventFalseTouch(enabled: Boolean) =
        overlay.setCornerGestureLandscapePreventFalseTouch(enabled)
    suspend fun setCornerGestureOverrideSystemNav(enabled: Boolean) = overlay.setCornerGestureOverrideSystemNav(enabled)
    suspend fun setCornerGestureInnerDiameterDp(value: Float) = overlay.setCornerGestureInnerDiameterDp(value)
    suspend fun setCornerGestureRingSpacingDp(value: Float) = overlay.setCornerGestureRingSpacingDp(value)
    suspend fun setCornerGestureBubbleSizeDp(value: Float) = overlay.setCornerGestureBubbleSizeDp(value)
    suspend fun setCornerGestureSlotIconShape(shape: PanelIconShape) =
        overlay.setCornerGestureSlotIconShape(shape)
    suspend fun setCornerGestureWheelLayerCount(value: Int) =
        overlay.setCornerGestureWheelLayerCount(value)
    suspend fun setCornerLayerSlotCounts(counts: List<Int>) =
        overlay.setCornerLayerSlotCounts(counts)
    suspend fun setCornerGestureCancelOutsideWheel(enabled: Boolean) =
        overlay.setCornerGestureCancelOutsideWheel(enabled)
    suspend fun setCornerGestureProgressiveLayers(enabled: Boolean) =
        overlay.setCornerGestureProgressiveLayers(enabled)
    suspend fun setCornerGestureSlotHaptic(enabled: Boolean) =
        overlay.setCornerGestureSlotHaptic(enabled)

    suspend fun setCornerGestureOffsetXDp(value: Float) =
        overlay.setCornerGestureOffsetXDp(value)

    suspend fun setCornerGestureOffsetYDp(value: Float) =
        overlay.setCornerGestureOffsetYDp(value)
    suspend fun setCornerGestureShowSelectedName(enabled: Boolean) =
        overlay.setCornerGestureShowSelectedName(enabled)
    suspend fun setCornerGestureShowEditButton(enabled: Boolean) =
        overlay.setCornerGestureShowEditButton(enabled)

    suspend fun setCornerGestureSelectedHintIconSizeDp(value: Int) =
        overlay.setCornerGestureSelectedHintIconSizeDp(value)
    suspend fun setCornerGestureBackgroundStyle(style: Int) =
        overlay.setCornerGestureBackgroundStyle(style)
    suspend fun setCornerGestureBlurDp(value: Int) =
        overlay.setCornerGestureBlurDp(value)

    suspend fun setCornerGestureBlurWheelOnly(enabled: Boolean) =
        overlay.setCornerGestureBlurWheelOnly(enabled)

    suspend fun setCornerGestureFollowGlobalMaterial(enabled: Boolean) =
        overlay.setCornerGestureFollowGlobalMaterial(enabled)
    suspend fun setCornerGestureDimPercent(value: Int) =
        overlay.setCornerGestureDimPercent(value)
    suspend fun setCornerGestureUnifiedSlots(enabled: Boolean) =
        overlay.setCornerGestureUnifiedSlots(enabled)

    suspend fun setCornerGestureEmptySlotBehavior(behavior: CornerEmptySlotBehavior) =
        overlay.setCornerGestureEmptySlotBehavior(behavior)
    suspend fun setCornerGestureInnerZoneAction(action: GestureAction) =
        overlay.setCornerGestureInnerZoneAction(action)
    suspend fun setCornerGestureLeftSlotAction(index: Int, action: GestureAction) =
        overlay.setCornerGestureLeftSlotAction(index, action)
    suspend fun setCornerGestureRightSlotAction(index: Int, action: GestureAction) =
        overlay.setCornerGestureRightSlotAction(index, action)
    suspend fun setCornerGestureSlots(isLeft: Boolean, actions: List<GestureAction>) =
        overlay.setCornerGestureSlots(isLeft, actions)

    suspend fun setCornerGestureSlotsAndSubMenus(
        isLeft: Boolean,
        actions: List<GestureAction>,
        subMenus: List<CornerSlotSubMenuConfig>,
    ) = overlay.setCornerGestureSlotsAndSubMenus(isLeft, actions, subMenus)
    suspend fun setCornerSlotSubMenu(isLeft: Boolean, index: Int, config: CornerSlotSubMenuConfig) =
        overlay.setCornerSlotSubMenu(isLeft, index, config)

    suspend fun setFaceDownGestureEnabled(enabled: Boolean) = shake.setFaceDownGestureEnabled(enabled)
    suspend fun setFaceDownGestureAction(action: GestureAction) = shake.setFaceDownGestureAction(action)
    suspend fun setFaceDownHoldDurationMs(value: Long) = shake.setFaceDownHoldDurationMs(value)
    suspend fun setFaceDownRequireProximity(enabled: Boolean) = shake.setFaceDownRequireProximity(enabled)
    suspend fun setFaceDownCooldownMs(value: Long) = shake.setFaceDownCooldownMs(value)
    suspend fun setFaceDownDisableInLandscape(enabled: Boolean) = shake.setFaceDownDisableInLandscape(enabled)
    suspend fun setFaceDownVibrationFeedbackEnabled(enabled: Boolean) = shake.setFaceDownVibrationFeedbackEnabled(enabled)

    suspend fun setFaceDownAudioFeedbackEnabled(enabled: Boolean) = shake.setFaceDownAudioFeedbackEnabled(enabled)
    suspend fun setFaceDownAudioFeedbackVolume(value: Int) = shake.setFaceDownAudioFeedbackVolume(value)

    suspend fun setMessageReminderEnabled(enabled: Boolean) = message.setMessageReminderEnabled(enabled)
    suspend fun setMessageInterceptNotifications(enabled: Boolean) =
        message.setMessageInterceptNotifications(enabled)
    suspend fun setMessageFloatIconEnabled(enabled: Boolean) = message.setMessageFloatIconEnabled(enabled)
    suspend fun setMessageSideBubbleEnabled(enabled: Boolean) = message.setMessageSideBubbleEnabled(enabled)
    suspend fun setMessageStyleId(styleId: String) = message.setMessageStyleId(styleId)
    suspend fun setMessagePrimaryStyleEnabled(enabled: Boolean) = message.setMessagePrimaryStyleEnabled(enabled)
    suspend fun setMessageDanmakuEnabled(enabled: Boolean) = message.setMessageDanmakuEnabled(enabled)
    suspend fun setMessageCNoticeEnabled(enabled: Boolean) = message.setMessageCNoticeEnabled(enabled)
    suspend fun setMessageCNoticeOpacity(opacity: Float) = message.setMessageCNoticeOpacity(opacity)
    suspend fun setMessageCNoticeDimmedOpacity(opacity: Float) = message.setMessageCNoticeDimmedOpacity(opacity)
    suspend fun setMessageCNoticeGhostOpacity(opacity: Float) = message.setMessageCNoticeGhostOpacity(opacity)
    suspend fun setMessageCNoticeIconSizeDp(sizeDp: Float) = message.setMessageCNoticeIconSizeDp(sizeDp)
    suspend fun setMessageCNoticeMaxCount(count: Int) = message.setMessageCNoticeMaxCount(count)
    suspend fun setMessageCNoticeAutoDismissSeconds(seconds: Int) =
        message.setMessageCNoticeAutoDismissSeconds(seconds)
    suspend fun setMessageCNoticeHorizontalEdge(edge: String) = message.setMessageCNoticeHorizontalEdge(edge)
    suspend fun setMessageCNoticeYFraction(fraction: Float) = message.setMessageCNoticeYFraction(fraction)
    suspend fun setMessageCNoticeEdgeMarginDp(marginDp: Float) = message.setMessageCNoticeEdgeMarginDp(marginDp)
    suspend fun setMessageCNoticeDimDelayMs(delayMs: Int) = message.setMessageCNoticeDimDelayMs(delayMs)
    suspend fun setMessageCNoticeGhostDelayMs(delayMs: Int) = message.setMessageCNoticeGhostDelayMs(delayMs)
    suspend fun setMessageCNoticeDefaultCollapsed(collapsed: Boolean) =
        message.setMessageCNoticeDefaultCollapsed(collapsed)

    suspend fun setMessageCNoticePeekBannerEnabled(enabled: Boolean) =
        message.setMessageCNoticePeekBannerEnabled(enabled)

    suspend fun setMessageCNoticeLandscapeEnabled(enabled: Boolean) =
        message.setMessageCNoticeLandscapeEnabled(enabled)
    suspend fun setMessageEdgeCardEnabled(enabled: Boolean) = message.setMessageEdgeCardEnabled(enabled)
    suspend fun setMessageEdgeCardOpacity(opacity: Float) = message.setMessageEdgeCardOpacity(opacity)
    suspend fun setMessageEdgeCardAutoCollapseMs(collapseMs: Int) =
        message.setMessageEdgeCardAutoCollapseMs(collapseMs)
    suspend fun setMessageEdgeCardHorizontalEdge(edge: String) =
        message.setMessageEdgeCardHorizontalEdge(edge)
    suspend fun setMessageEdgeCardKeepAcrossLock(keep: Boolean) =
        message.setMessageEdgeCardKeepAcrossLock(keep)
    suspend fun setMessageEdgeCardCollapseWhenScrollDone(collapse: Boolean) =
        message.setMessageEdgeCardCollapseWhenScrollDone(collapse)
    suspend fun setMessageEdgeCardGlass(enabled: Boolean) = message.setMessageEdgeCardGlass(enabled)
    suspend fun setMessageEdgeCardYFraction(fraction: Float) =
        message.setMessageEdgeCardYFraction(fraction)
    suspend fun setMessageEdgeCardMaxCount(count: Int) = message.setMessageEdgeCardMaxCount(count)
    suspend fun setMessageEdgeCardMaxLines(lines: Int) = message.setMessageEdgeCardMaxLines(lines)
    suspend fun setMessageThemeId(themeId: String) = message.setMessageThemeId(themeId)
    suspend fun setMessageSideThemeId(themeId: String) = message.setMessageSideThemeId(themeId)
    suspend fun setMessageDanmakuThemeId(themeId: String) = message.setMessageDanmakuThemeId(themeId)
    suspend fun setMessageFloatIconOpacity(opacity: Float) = message.setMessageFloatIconOpacity(opacity)
    suspend fun setMessageSideBubbleOpacity(opacity: Float) = message.setMessageSideBubbleOpacity(opacity)
    suspend fun setMessageFloatIconSizeDp(sizeDp: Float) = message.setMessageFloatIconSizeDp(sizeDp)
    suspend fun setMessageDanmakuOpacity(opacity: Float) = message.setMessageDanmakuOpacity(opacity)
    suspend fun setMessageDanmakuMaxLines(lines: Int) = message.setMessageDanmakuMaxLines(lines)
    suspend fun setMessageSideMaxCount(count: Int) = message.setMessageSideMaxCount(count)
    suspend fun setMessageSideMaxWidthDp(widthDp: Float) = message.setMessageSideMaxWidthDp(widthDp)
    suspend fun setMessageSideMaxLines(lines: Int) = message.setMessageSideMaxLines(lines)
    suspend fun setMessageSideTapToExpand(enabled: Boolean) =
        message.setMessageSideTapToExpand(enabled)
    suspend fun setMessageSideMarquee(enabled: Boolean) =
        message.setMessageSideMarquee(enabled)
    suspend fun setMessageSideBubbleGlass(enabled: Boolean) = message.setMessageSideBubbleGlass(enabled)

    suspend fun setMessageSmallWindowAnchorFromSource(enabled: Boolean) =
        message.setMessageSmallWindowAnchorFromSource(enabled)
    suspend fun setMessageFloatIconAutoDismissSeconds(seconds: Int) =
        message.setMessageFloatIconAutoDismissSeconds(seconds)

    suspend fun setMessageSideBubbleAutoDismissSeconds(seconds: Int) =
        message.setMessageSideBubbleAutoDismissSeconds(seconds)
    suspend fun setMessageSideBubbleShowOnLockScreen(enabled: Boolean) =
        message.setMessageSideBubbleShowOnLockScreen(enabled)
    suspend fun setMessageReturnChipEnabled(enabled: Boolean) =
        message.setMessageReturnChipEnabled(enabled)
    suspend fun setMessageReturnChipAutoDismissSeconds(seconds: Int) =
        message.setMessageReturnChipAutoDismissSeconds(seconds)

    suspend fun setMessageReturnChipPosition(onRightEdge: Boolean, yFraction: Float) =
        message.setMessageReturnChipPosition(onRightEdge, yFraction)
    suspend fun setMessageHideInLandscape(enabled: Boolean) = message.setMessageHideInLandscape(enabled)
    suspend fun setMessagePortraitDanmaku(enabled: Boolean) = message.setMessagePortraitDanmaku(enabled)
    suspend fun setMessageLandscapeDanmaku(enabled: Boolean) = message.setMessageLandscapeDanmaku(enabled)
    suspend fun setMessageSideHorizontalEdge(edge: String) = message.setMessageSideHorizontalEdge(edge)
    suspend fun setMessageSideVerticalAnchor(anchor: String) = message.setMessageSideVerticalAnchor(anchor)
    suspend fun setMessageSideBubbleYFraction(fraction: Float) = message.setMessageSideBubbleYFraction(fraction)
    suspend fun setMessageFloatIconCorner(corner: String) = message.setMessageFloatIconCorner(corner)
    suspend fun setMessageFloatIconYFraction(fraction: Float) = message.setMessageFloatIconYFraction(fraction)
    suspend fun setMessageSideFontSizeLevel(level: Int) = message.setMessageSideFontSizeLevel(level)
    suspend fun setMessageDanmakuSpeedLevel(level: Int) = message.setMessageDanmakuSpeedLevel(level)
    suspend fun setMessageGestureAction(slot: String, action: MessageAction) = message.setMessageGestureAction(slot, action)
    suspend fun addMessageEnabledPackage(packageName: String) = message.addMessageEnabledPackage(packageName)
    suspend fun removeMessageEnabledPackage(packageName: String) = message.removeMessageEnabledPackage(packageName)
    suspend fun addMessageDisabledPackage(packageName: String) = message.addMessageDisabledPackage(packageName)
    suspend fun removeMessageDisabledPackage(packageName: String) = message.removeMessageDisabledPackage(packageName)
    suspend fun addMessageDndPackage(packageName: String) = message.addMessageDndPackage(packageName)
    suspend fun removeMessageDndPackage(packageName: String) = message.removeMessageDndPackage(packageName)
    suspend fun setMessageSuppressWhenSystemDnd(enabled: Boolean) = message.setMessageSuppressWhenSystemDnd(enabled)
    suspend fun setMessageOpenLastOnUnlock(enabled: Boolean) = message.setMessageOpenLastOnUnlock(enabled)
    suspend fun setMessageKeepFloatIconAfterUnlock(enabled: Boolean) =
        message.setMessageKeepFloatIconAfterUnlock(enabled)
    suspend fun setMessageUnlockConfirmationAutoDismissSeconds(seconds: Int) =
        message.setMessageUnlockConfirmationAutoDismissSeconds(seconds)
    suspend fun setMessageUnlockOpenDelayMs(millis: Int) =
        message.setMessageUnlockOpenDelayMs(millis)
    suspend fun setMessageOpenLastAlways(packageName: String, enabled: Boolean) =
        message.setMessageOpenLastAlways(packageName, enabled)
    suspend fun upsertMessageAppFilterRule(rule: MessageAppFilterRule) = message.upsertMessageAppFilterRule(rule)
    suspend fun removeMessageAppFilterRule(packageName: String) = message.removeMessageAppFilterRule(packageName)

    suspend fun setDragDropFlowEnabled(enabled: Boolean) = overlay.setDragDropFlowEnabled(enabled)
    suspend fun setDragDropFlowPosition(position: DragDropFlowPosition) = overlay.setDragDropFlowPosition(position)
    suspend fun setDragDropFlowRingPlateStyle(style: RingPlateStyle) =
        overlay.setDragDropFlowRingPlateStyle(style)
    suspend fun setDragDropFlowRingCount(count: Int) =
        overlay.setDragDropFlowRingCount(count)
    suspend fun setDragDropFlowRing1Capacity(count: Int) =
        overlay.setDragDropFlowRing1Capacity(count)
    suspend fun setDragDropFlowActionTint(argb: Long) =
        overlay.setDragDropFlowActionTint(argb)
    suspend fun setDragDropFlowHandleLengthDp(value: Float) =
        overlay.setDragDropFlowHandleLengthDp(value)
    suspend fun setDragDropFlowGridColumns(count: Int) =
        overlay.setDragDropFlowGridColumns(count)
    suspend fun setDragDropFlowMaxColumns(count: Int) =
        overlay.setDragDropFlowMaxColumns(count)
    suspend fun setDragDropFlowExpandByDefault(enabled: Boolean) =
        overlay.setDragDropFlowExpandByDefault(enabled)
    suspend fun setDragDropFlowAutoTrack(enabled: Boolean) =
        overlay.setDragDropFlowAutoTrack(enabled)
    suspend fun setDragDropFlowItemAnimation(enabled: Boolean) =
        overlay.setDragDropFlowItemAnimation(enabled)
    suspend fun setDragDropFlowTransitionZone(enabled: Boolean) =
        overlay.setDragDropFlowTransitionZone(enabled)
    suspend fun setDragDropFlowTransitionMs(ms: Int) =
        overlay.setDragDropFlowTransitionMs(ms)
    suspend fun setDragDropFlowHandleOffsetDp(value: Float) =
        overlay.setDragDropFlowHandleOffsetDp(value)
    suspend fun setDragDropFlowRing2Capacity(count: Int) =
        overlay.setDragDropFlowRing2Capacity(count)
    suspend fun setDragDropFlowRing3Capacity(count: Int) =
        overlay.setDragDropFlowRing3Capacity(count)
    suspend fun setDragDropFlowShowLabels(enabled: Boolean) =
        overlay.setDragDropFlowShowLabels(enabled)
    suspend fun setDragDropFlowRingAnchorMode(mode: RingAnchorMode) =
        overlay.setDragDropFlowRingAnchorMode(mode)
    suspend fun setDragDropFlowRingOffsetYDp(value: Float) =
        overlay.setDragDropFlowRingOffsetYDp(value)
    suspend fun setDragDropFlowRingRadiusDp(value: Float) =
        overlay.setDragDropFlowRingRadiusDp(value)
    suspend fun setDragDropFlowRingIconSizeDp(value: Float) =
        overlay.setDragDropFlowRingIconSizeDp(value)
    suspend fun setDragDropFlowHapticEnabled(enabled: Boolean) = overlay.setDragDropFlowHapticEnabled(enabled)
    suspend fun setDragDropFlowActionsInline(enabled: Boolean) = overlay.setDragDropFlowActionsInline(enabled)

    suspend fun setDragDropFlowActionOrder(order: List<String>) =
        overlay.setDragDropFlowActionOrder(order)
    suspend fun setDragDropFlowGlobalPressEnabled(enabled: Boolean) = overlay.setDragDropFlowGlobalPressEnabled(enabled)
    suspend fun setDragDropFlowGlobalPressTimeout(timeoutMs: Int) = overlay.setDragDropFlowGlobalPressTimeout(timeoutMs)
    suspend fun setDragDropFlowGlobalPressVibrate(vibrate: Boolean) = overlay.setDragDropFlowGlobalPressVibrate(vibrate)
    suspend fun setDragDropFlowGlobalPressImmediate(immediate: Boolean) = overlay.setDragDropFlowGlobalPressImmediate(immediate)
    suspend fun setDragDropFlowGlobalPressReleasePick(enabled: Boolean) = overlay.setDragDropFlowGlobalPressReleasePick(enabled)
    suspend fun setDragDropFlowGlobalPressEarlyText(earlyText: Boolean) = overlay.setDragDropFlowGlobalPressEarlyText(earlyText)
    suspend fun setDragDropFlowGlobalPressWhitelist(whitelist: String) = overlay.setDragDropFlowGlobalPressWhitelist(whitelist)
    suspend fun setDragFlowTextEngines(engines: List<SearchEngineConfig>) = overlay.setDragFlowTextEngines(engines)
}
