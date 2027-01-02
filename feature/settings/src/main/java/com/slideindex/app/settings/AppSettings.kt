package com.slideindex.app.settings

import com.slideindex.app.message.MessageSettings
import com.slideindex.app.otp.OtpKeywords
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.shake.FaceDownGestureSettings
import com.slideindex.app.shake.ShakeGestureSettings
import com.slideindex.app.backtap.BackTapSettings

/**
 * 全量设置快照。
 *
 * 主构造参数数量受 DEX 硬性约束：带默认值的构造器/`copy()` 调用点走 range 形式 invoke 指令，
 * 其寄存器计数字段仅 8 位，要求 `1 + P + ceil(P/32) + 1 <= 255`（即 P <= 245）。
 * 超限时 D8 不报错，运行期才由 ART 抛 VerifyError。因此高基数的域一律拆进
 * [AppSettingsSlices] 中的分片，此处仅以派生属性保持扁平读取 API。
 * 新增字段请放进对应分片，不要直接加在主构造上。
 */
data class AppSettings(
    val serviceEnabled: Boolean = false,
    val edgeTrigger: EdgeTriggerSettings = EdgeTriggerSettings(),
    val indexHeightFraction: Float = 0.6f,
    /** 字母索引条顶边位置比例：0 = 顶部、1 = 底部；0.5 即旧版的「垂直居中」。 */
    val indexVerticalPositionFraction: Float = 0.5f,
    /** 为 true 时字母索引栏仅显示有应用的分组字母。 */
    val hideEmptyIndexLetters: Boolean = true,
    val appsPerRow: Int = 3,
    /** Fixed grid columns per quick-launcher page. */
    val quickLauncherColumnsPerPage: Int = 3,
    /** Fixed grid rows per quick-launcher page (panel height). */
    val quickLauncherRowsPerPage: Int = 4,
    val panelOpacity: Float = 0.95f,
    /** 任务切换器面板宽度（dp）。默认 226 与旧版固定值一致。 */
    val taskSwitcherPanelWidthDp: Int = 226,
    /** 任务切换器“X”按钮的结束模式（划掉后台卡片 / 强行停止 / 两者同时）。 */
    val taskSwitcherCloseMode: TaskSwitcherCloseMode = TaskSwitcherCloseMode.DISMISS_RECENTS,
    /** 任务切换器面板相对默认位置的固定水平偏移（dp，-100..100，0 为默认位置）。 */
    val taskSwitcherOffsetXDp: Int = TaskSwitcherSettingsLimits.DEFAULT_OFFSET_DP,
    /** 任务切换器面板相对默认位置的固定垂直偏移（dp，-100..100，0 为默认位置）。 */
    val taskSwitcherOffsetYDp: Int = TaskSwitcherSettingsLimits.DEFAULT_OFFSET_DP,
    /** 任务切换器触控光标：开启后显示虚拟光标，滑动按放大比例移动。 */
    val taskSwitcherCursorEnabled: Boolean = false,
    /** 触控光标放大比例（1.0–5.0）。 */
    val taskSwitcherCursorScale: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_SCALE,
    /** 光标持续处在收起侧（面板左/右边缘外）多久后收起面板（秒，0–1.5）。 */
    val taskSwitcherCursorDismissSec: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_TIMEOUT_SEC,
    /** 光标持续处在其余面板外侧多久后隐藏光标（秒，0–1.5）。 */
    val taskSwitcherCursorCancelSec: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_TIMEOUT_SEC,
    /** 「上一个应用程序」动作的切换方式，见 [PreviousAppMode]。 */
    val previousAppMode: PreviousAppMode = PreviousAppMode.AUTO,
    /** 「上一个应用程序」动作是否以小窗模式打开目标应用。 */
    val previousAppSmallWindow: Boolean = false,
    /** 「音乐识别」动作的识别方式，见 [MusicRecognitionEngine]。 */
    val musicRecognitionEngine: MusicRecognitionEngine = MusicRecognitionEngine.AUTO,
    /**
     * 「截屏」动作是否裁掉状态栏。
     *
     * 只对"自取帧"路径有效（系统截屏不返回位图，见 `GestureAction.Screenshot` 的执行分支）。
     */
    val screenshotTrimStatusBar: Boolean = false,
    /** 「锁屏」动作：锁屏前是否先播 3 秒收暗过渡动画。 */
    val screenOffAnimationEnabled: Boolean = false,
    /** 锁屏过渡动画样式：0 四周收暗 / 1 自上而下 / 2 上下合拢 / 3 百叶窗 / 4 圆窗收缩。 */
    val screenOffAnimationStyle: Int = 0,
    /** 锁屏过渡动画时长（毫秒，1000–3000）。 */
    val screenOffAnimationDurationMs: Int = 2600,
    /** 「N 分钟后闹钟提醒」的可编辑预设（分钟）。 */
    val remindPresetMinutes: List<Int> = listOf(1, 3, 5, 10, 15, 30, 60),
    /** 「N 分钟后闹钟提醒」：勾选后改为拉起系统自带倒计时。 */
    val remindUseSystemTimer: Boolean = false,
    /**
     * 悬浮球距屏幕边缘的距离（dp）。
     *
     * - 0 = 贴边（旧版 100% 显示）；
     * - 正数 = 往屏幕内挪（离边）；
     * - 负数 = 往屏幕外挪（露出一部分，等价旧版 50%–99% 的"半隐藏"）。
     *
     * 球本身的大小不变，"变小"只是被屏幕边缘裁掉的视觉。
     */
    val floatBallEdgeInsetDp: Int = 0,
    val hapticEnabled: Boolean = true,
    val hapticStrengthLevel: Int = HapticStrength.MEDIUM.level,
    val hapticGestureTriggerEnabled: Boolean = true,
    /** 越过长距阈值时的额外一次震动；关掉后长滑只响首声（issue #57）。 */
    val hapticLongThresholdEnabled: Boolean = true,
    /** 越过短距阈值那一声。 */
    val hapticShortThresholdEnabled: Boolean = true,
    /** 组合手势第二段转向成立那一声。 */
    val hapticCompoundTurnEnabled: Boolean = true,
    /** 折返（滑出又缩回）成立那一声。 */
    val hapticReturnSwipeEnabled: Boolean = true,
    /** 越过短距后悬停满足那一声。 */
    val hapticHoverEnabled: Boolean = true,
    /** 按住不动判定为长按那一声。 */
    val hapticLongPressEnabled: Boolean = true,
    /** 面板/轮盘里划过「字母索引」条目那一声。 */
    val hapticSlotLetterEnabled: Boolean = true,
    /** 面板/轮盘里划过「应用图标」条目那一声。 */
    val hapticSlotAppEnabled: Boolean = true,
    /** 保存/复制/删除/菜单点按这类通用确认。 */
    val hapticActionConfirmEnabled: Boolean = true,
    val hapticSlotSelectionEnabled: Boolean = true,
    val hapticConfirmLaunchEnabled: Boolean = true,
    val hideFromRecents: Boolean = false,
    val privilegeMode: PrivilegeMode = PrivilegeMode.SHIZUKU,
    /** Android 14+ 侧滑返回跟手动画（需系统预测性返回可用）。 */
    val predictiveBackEnabled: Boolean = false,
    /** 应用界面语言；空字符串表示跟随系统。 */
    val appUiLanguageTag: String = "",
    /** 页内横移返回上一页（miuix-nav swipeDismiss）。 */
    val swipeDismissEnabled: Boolean = true,
    /** 应用内页面转场样式，见 [PageTransitionStyle]。 */
    val pageTransitionStyleId: Int = PageTransitionStyle.MIUIX.id,
    /** 设置项行首图标是否显示底板；false 表示全 app 使用裸图标。 */
    val settingIconPlateEnabled: Boolean = false,
    val accessibilityKeepAliveEnabled: Boolean = false,
    val hideTriggerInLandscape: Boolean = false,
    val hideTriggerOnLockScreen: Boolean = false,
    val hideTriggerOnLauncher: Boolean = false,
    val dynamicColorEnabled: Boolean = true,
    val freeWindow: FreeWindowSettings = FreeWindowSettings(),
    val launcher: LauncherSettings = LauncherSettings(),
    val iconPlateModeId: Int = IconPlateMode.SYSTEM_DARK.id,
    val globalIconShape: FvIconShape = FvIconShape.SQUIRCLE,
    val globalIconFillScale: Float = IconFillScaleLimits.DEFAULT_SCALE,
    /** 全局隐藏所有快捷方式图标右下角的蓝白闪电角标（不是 Shell/宏角标）。 */
    val showShortcutBadge: Boolean = true,
    val themeColorArgb: Int = 0xFF6750A4.toInt(),
    /** CMF 配色风格的第二个种子色（仅 CMF 使用）。 */
    val cmfSeedArgb: Int = DEFAULT_CMF_SEED_COLOR,
    val themePaletteStyleId: Int = ThemePaletteStyle.TONAL_SPOT.id,
    val themeModeId: Int = AppThemeMode.SYSTEM.id,
    /** 开启后使用种子色/壁纸 Monet 配色；关闭则使用 Miuix 默认蓝。 */
    val customColorEnabled: Boolean = false,
    val darkBackgroundStyleId: Int = DarkBackgroundStyle.QUIET_BLUE.id,
    val themeColorSpecId: Int = AppColorSpec.SPEC_2025.id,
    /** 应用内 Compose 界面密度缩放（0.8–1.1，不含系统字体大小）。 */
    val uiDensityScale: Float = UiDensityScaleLimits.DEFAULT_SCALE,
    /** 底栏内容模式（图标+文字 / 仅图标）。 */
    val bottomNavStyleId: Int = BottomNavStyle.FLOATING_NAV.id,
    /** 宽屏玻璃侧栏是否展开（上次状态）。 */
    val bottomNavRailExpanded: Boolean = false,
    val bottomNavModeId: Int = BottomNavMode.ICON_AND_TEXT.id,
    /** 是否启用底部导航液态玻璃（backdrop 采样）；关闭时底栏为纯色。 */
    val bottomNavGlassEnabled: Boolean = true,
    val topAppBarBlurStyleId: Int = TopAppBarBlurStyle.PROGRESSIVE.id,
    val bottomNavClassicBlurRadiusDp: Float = BottomNavBlurDefaults.DEFAULT_RADIUS_DP,
    /** 液态玻璃底栏模糊强度（dp，用于是否启用 haze 阈值）。 */
    val bottomNavLiquidGlassBlurRadiusDp: Float = BottomNavBlurDefaults.LIQUID_GLASS_DEFAULT_RADIUS_DP,
    val bottomNavFloatingNavBlurRadiusDp: Float = BottomNavBlurDefaults.FLOATING_NAV_DEFAULT_RADIUS_DP,
    val widgetPanel: WidgetPanelSettings = WidgetPanelSettings(),
    val floatingPointer: FloatingPointerSettings = FloatingPointerSettings(),
    val otp: OtpSettings = OtpSettings(),
    val circleToSearch: CircleToSearchSettings = CircleToSearchSettings(),
    val cornerGestureSettings: CornerGestureSettings = CornerGestureSettings(),
    val fingertipRing: FingertipRingSettings = FingertipRingSettings(),
    val shakeGestureSettings: ShakeGestureSettings = ShakeGestureSettings(),
    val backTapSettings: BackTapSettings = BackTapSettings(),
    val faceDownGestureSettings: FaceDownGestureSettings = FaceDownGestureSettings(),
    val messageReminderSettings: MessageSettings = MessageSettings(),
    val debugPerformanceMonitorEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val floatBall: FloatBallSettings = FloatBallSettings(),
    val clipboard: ClipboardSettings = ClipboardSettings(),
    val defaultImageViewerPackage: String? = null,
    /** 单击图片执行的动作（[PickImageTapAction.id]）。 */
    val pickImageTapActionId: String = PickImageTapAction.VIEW.id,
    val imageEditorDelayDeleteEnabled: Boolean = false,
    /** 图片编辑器背景：true = 随图渐变，false = 原棋盘格。 */
    val imageEditorGradientBackgroundEnabled: Boolean = false,
    val searchPanel: SearchPanelSettings = SearchPanelSettings(),
    val overlayBlur: OverlayBlurSettings = OverlayBlurSettings(),
    val dragDropFlow: DragDropFlowSettings = DragDropFlowSettings(),
    /**
     * 侧滑手势「按应用分档」总开关。
     *
     * 只有它为 true 且能拿到前台包名时，[gestureProfiles] 才会参与解析
     * （见 `AppSettings.withActiveGestureProfile`）。
     */
    val independentAppGestureEnabled: Boolean = false,
    /**
     * 各档位：每档一份**独立**的触钮集合快照（建档时整份复制全局，之后不跟随）。
     *
     * 一个 App 最多属于一个档；前台命中哪一档，运行时就把哪一档那一片"贴"到全局之上。
     */
    val gestureProfiles: List<GestureProfile> = emptyList(),
) {
    /** 单击图片执行的动作（派生字段）。 */
    val pickImageTapAction: PickImageTapAction
        get() = PickImageTapAction.fromId(pickImageTapActionId)

    /** 当前底栏样式的生效模糊半径（派生，不落盘）。 */
    val bottomNavBlurRadiusDp: Float
        get() = when (BottomNavStyle.fromId(bottomNavStyleId)) {
            BottomNavStyle.CLASSIC -> bottomNavClassicBlurRadiusDp
            BottomNavStyle.LIQUID_GLASS -> bottomNavLiquidGlassBlurRadiusDp
            BottomNavStyle.FLOATING_NAV -> bottomNavFloatingNavBlurRadiusDp
        }

    // region 分片字段的扁平别名：保持拆分前的读取 API 不变。

    val freeWindowEnabled get() = freeWindow.freeWindowEnabled
    val freeWindowModeId get() = freeWindow.freeWindowModeId
    val freeWindowWidthFraction get() = freeWindow.freeWindowWidthFraction
    val freeWindowHeightFraction get() = freeWindow.freeWindowHeightFraction
    val freeWindowLeftFraction get() = freeWindow.freeWindowLeftFraction
    val freeWindowTopFraction get() = freeWindow.freeWindowTopFraction
    val freeWindowFollowTriggerSide get() = freeWindow.freeWindowFollowTriggerSide
    val freeWindowSwapExisting get() = freeWindow.freeWindowSwapExisting
    val freeWindowLandWidthFraction get() = freeWindow.freeWindowLandWidthFraction
    val freeWindowLandHeightFraction get() = freeWindow.freeWindowLandHeightFraction
    val freeWindowLandLeftFraction get() = freeWindow.freeWindowLandLeftFraction
    val freeWindowLandTopFraction get() = freeWindow.freeWindowLandTopFraction

    val widgetPanelPages get() = widgetPanel.widgetPanelPages
    val widgetPanelWidthFraction get() = widgetPanel.widgetPanelWidthFraction
    val widgetPanelHeightFraction get() = widgetPanel.widgetPanelHeightFraction
    val widgetPanelTopFraction get() = widgetPanel.widgetPanelTopFraction
    val widgetPanelBlurEnabled get() = widgetPanel.widgetPanelBlurEnabled
    val widgetPanelFollowGlobalMaterial get() = widgetPanel.widgetPanelFollowGlobalMaterial
    val widgetPanelBlurRadiusDp get() = widgetPanel.widgetPanelBlurRadiusDp
    val widgetPanelDimPercent get() = widgetPanel.widgetPanelDimPercent
    val widgetPanelCloseOnClickMode get() = widgetPanel.widgetPanelCloseOnClickMode
    val widgetPanelShowLabels get() = widgetPanel.widgetPanelShowLabels
    val widgetPanelIconShape get() = widgetPanel.widgetPanelIconShape

    val otpCopyToClipboard get() = otp.otpCopyToClipboard
    val otpKeywordsRegex get() = otp.otpKeywordsRegex
    val otpUserMatchRules get() = otp.otpUserMatchRules
    val otpDisabledOfficialRuleIds get() = otp.otpDisabledOfficialRuleIds
    val otpAutoInputEnabled get() = otp.otpAutoInputEnabled
    val otpAutoConfirmEnabled get() = otp.otpAutoConfirmEnabled
    val otpAutoInputDelayMs get() = otp.otpAutoInputDelayMs
    val otpAutoInputIntervalMs get() = otp.otpAutoInputIntervalMs
    val otpLsposedSmsCaptureEnabled get() = otp.otpLsposedSmsCaptureEnabled
    val otpLsposedSystemInjectEnabled get() = otp.otpLsposedSystemInjectEnabled
    val otpCodeNotificationEnabled get() = otp.otpCodeNotificationEnabled
    val otpCodeNotificationRetentionSeconds get() = otp.otpCodeNotificationRetentionSeconds
    val otpShowCodeToast get() = otp.otpShowCodeToast
    val otpSmsBlacklist get() = otp.otpSmsBlacklist
    val otpBlockCodeSmsEnabled get() = otp.otpBlockCodeSmsEnabled
    val otpMarkSmsReadEnabled get() = otp.otpMarkSmsReadEnabled
    val otpDeleteSmsAfterExtractEnabled get() = otp.otpDeleteSmsAfterExtractEnabled
    val otpRecordCodeEnabled get() = otp.otpRecordCodeEnabled
    val otpRecordPlainSmsEnabled get() = otp.otpRecordPlainSmsEnabled
    val otpRecordAppNotifyEnabled get() = otp.otpRecordAppNotifyEnabled
    val otpRecordCodeLimit get() = otp.otpRecordCodeLimit
    val otpRecordPlainSmsLimit get() = otp.otpRecordPlainSmsLimit
    val otpRecordAppNotifyLimit get() = otp.otpRecordAppNotifyLimit
    val otpBlockedPackages get() = otp.otpBlockedPackages

    val leftEdgeEnabled get() = edgeTrigger.leftEdgeEnabled
    val rightEdgeEnabled get() = edgeTrigger.rightEdgeEnabled
    val leftEdgeTriggerWidthDp get() = edgeTrigger.leftEdgeTriggerWidthDp
    val rightEdgeTriggerWidthDp get() = edgeTrigger.rightEdgeTriggerWidthDp
    val bottomEdgeTriggerWidthDp get() = edgeTrigger.bottomEdgeTriggerWidthDp
    val topEdgeTriggerWidthDp get() = edgeTrigger.topEdgeTriggerWidthDp
    val leftTriggerTopFraction get() = edgeTrigger.leftTriggerTopFraction
    val rightTriggerTopFraction get() = edgeTrigger.rightTriggerTopFraction
    val leftTriggerHeightFraction get() = edgeTrigger.leftTriggerHeightFraction
    val rightTriggerHeightFraction get() = edgeTrigger.rightTriggerHeightFraction
    val leftTriggerHandles get() = edgeTrigger.leftTriggerHandles
    val rightTriggerHandles get() = edgeTrigger.rightTriggerHandles
    val bottomTriggerHandles get() = edgeTrigger.bottomTriggerHandles
    val topTriggerHandles get() = edgeTrigger.topTriggerHandles
    val leftTriggerHandlesLandscape get() = edgeTrigger.leftTriggerHandlesLandscape
    val rightTriggerHandlesLandscape get() = edgeTrigger.rightTriggerHandlesLandscape
    val bottomTriggerHandlesLandscape get() = edgeTrigger.bottomTriggerHandlesLandscape
    val topTriggerHandlesLandscape get() = edgeTrigger.topTriggerHandlesLandscape
    val landscapeTriggersInitialized get() = edgeTrigger.landscapeTriggersInitialized
    val gestureRulesLandscape get() = edgeTrigger.gestureRulesLandscape
    val leftDefaultTriggerModeLandscape get() = edgeTrigger.leftDefaultTriggerModeLandscape
    val rightDefaultTriggerModeLandscape get() = edgeTrigger.rightDefaultTriggerModeLandscape
    val bottomDefaultTriggerModeLandscape get() = edgeTrigger.bottomDefaultTriggerModeLandscape
    val topDefaultTriggerModeLandscape get() = edgeTrigger.topDefaultTriggerModeLandscape
    val interceptSystemBackGesture get() = edgeTrigger.interceptSystemBackGesture
    val systemGestureTakeoverTop get() = edgeTrigger.systemGestureTakeoverTop
    val systemGestureTakeoverSides get() = edgeTrigger.systemGestureTakeoverSides
    val systemGestureTakeoverBottom get() = edgeTrigger.systemGestureTakeoverBottom
    val nativeTouchTakeoverEnabled get() = edgeTrigger.nativeTouchTakeoverEnabled
    val nativeTouchTakeoverTop get() = edgeTrigger.nativeTouchTakeoverTop
    val nativeTouchTakeoverSides get() = edgeTrigger.nativeTouchTakeoverSides
    val nativeTouchTakeoverBottom get() = edgeTrigger.nativeTouchTakeoverBottom
    val nativeTouchTakeoverDock get() = edgeTrigger.nativeTouchTakeoverDock
    val triggerLayoutPreviewEnabled get() = edgeTrigger.triggerLayoutPreviewEnabled
    val limitMaxInterceptLength get() = edgeTrigger.limitMaxInterceptLength
    val leftDefaultTriggerMode get() = edgeTrigger.leftDefaultTriggerMode
    val rightDefaultTriggerMode get() = edgeTrigger.rightDefaultTriggerMode
    val bottomDefaultTriggerMode get() = edgeTrigger.bottomDefaultTriggerMode
    val topDefaultTriggerMode get() = edgeTrigger.topDefaultTriggerMode
    val shortSwipeDistanceDp get() = edgeTrigger.shortSwipeDistanceDp
    val longSwipeDistanceDp get() = edgeTrigger.longSwipeDistanceDp
    /** 触钮长按判定时长（毫秒），与悬浮球的长按时长相互独立。 */
    val edgeLongPressMs get() = edgeTrigger.edgeLongPressMs
    val gestureHintEnabled get() = edgeTrigger.gestureHintEnabled
    val gestureHintStyleId get() = edgeTrigger.gestureHintStyleId
    val gestureHintFingerOffsetDp get() = edgeTrigger.gestureHintFingerOffsetDp
    val androidBackColorSourceId get() = edgeTrigger.androidBackColorSourceId
    val swipeHoverDurationMs get() = edgeTrigger.swipeHoverDurationMs
    val triggerDoubleTapIntervalMs get() = edgeTrigger.triggerDoubleTapIntervalMs
    val animationStyles get() = edgeTrigger.animationStyles
    val gestureAngles get() = edgeTrigger.gestureAngles
    val keyboardTriggerBehaviorPortrait get() = edgeTrigger.keyboardTriggerBehaviorPortrait
    val keyboardTriggerBehaviorLandscape get() = edgeTrigger.keyboardTriggerBehaviorLandscape
    val keyboardTriggerNarrowPercentPortrait get() = edgeTrigger.keyboardTriggerNarrowPercentPortrait
    val keyboardTriggerNarrowPercentLandscape get() = edgeTrigger.keyboardTriggerNarrowPercentLandscape

    val appLaunchPolicyId get() = launcher.appLaunchPolicyId
    val longPressLaunchDurationMs get() = launcher.longPressLaunchDurationMs
    val hiddenAppPackages get() = launcher.hiddenAppPackages
    val freezerAppPackages get() = launcher.freezerAppPackages
    val freezerBootstrapExcludedPackages get() = launcher.freezerBootstrapExcludedPackages
    val freezerShowInLauncher get() = launcher.freezerShowInLauncher
    val freezerShowSystemApps get() = launcher.freezerShowSystemApps
    val freezerWorkModeId get() = launcher.freezerWorkModeId
    val freezerWorkMode: FreezerWorkMode get() = FreezerWorkMode.fromId(launcher.freezerWorkModeId)
    val freezerAppIntents get() = launcher.freezerAppIntents
    val expandPanelSlotActions get() = launcher.expandPanelSlotActions
    val previousAppExcludedPackages get() = launcher.previousAppExcludedPackages
    val autoFillExcludedPackages get() = launcher.autoFillExcludedPackages
    val excludedAppScopes get() = launcher.excludedAppScopes
    val excludedAppDefaultScopes get() = launcher.excludedAppDefaultScopes
    val gestureRules get() = launcher.gestureRules
    val quickLauncherPanels get() = launcher.quickLauncherPanels
    val quickLauncherDisplay get() = launcher.quickLauncherDisplay
    val honeycombLauncher get() = launcher.honeycombLauncher
    val honeycombDisplay get() = launcher.honeycombDisplay
    val appCarouselSwitcher get() = launcher.appCarouselSwitcher
    val fvRingLauncher get() = launcher.fvRingLauncherVertical
    val fvRingLauncherVertical get() = launcher.fvRingLauncherVertical
    val fvRingLauncherHorizontal get() = launcher.fvRingLauncherHorizontal
    val fvRingLauncherLinkAppearanceAxes get() = launcher.fvRingLauncherLinkAppearanceAxes
    val fvRingLauncherLinkSlotAxes get() = launcher.fvRingLauncherLinkSlotAxes
    val holographicLauncher get() = launcher.holographicLauncher
    val shellCommands get() = launcher.shellCommands
    val activityShortcuts get() = launcher.activityShortcuts
    val launcherShortcutMenuOrder get() = launcher.launcherShortcutMenuOrder
    val launcherShortcutMenuDisabled get() = launcher.launcherShortcutMenuDisabled

    val floatingPointerSensitivityFraction get() = floatingPointer.floatingPointerSensitivityFraction
    val floatingPointerJoystickDiameterPx get() = floatingPointer.floatingPointerJoystickDiameterPx
    val floatingPointerPointerDiameterPx get() = floatingPointer.floatingPointerPointerDiameterPx
    val floatingPointerDesignId get() = floatingPointer.floatingPointerDesignId
    val floatingPointerRingThicknessPx get() = floatingPointer.floatingPointerRingThicknessPx
    val floatingPointerDotDiameterPx get() = floatingPointer.floatingPointerDotDiameterPx
    val floatingPointerRingColorArgb get() = floatingPointer.floatingPointerRingColorArgb
    val floatingPointerFillColorArgb get() = floatingPointer.floatingPointerFillColorArgb
    val floatingPointerDotColorArgb get() = floatingPointer.floatingPointerDotColorArgb
    val floatingPointerClickVisualFeedbackEnabled get() = floatingPointer.floatingPointerClickVisualFeedbackEnabled
    val floatingPointerClickHapticEnabled get() = floatingPointer.floatingPointerClickHapticEnabled
    val floatingPointerRippleColorArgb get() = floatingPointer.floatingPointerRippleColorArgb
    val floatingPointerTextPointerColorArgb
        get() = floatingPointer.floatingPointerTextPointerColorArgb
    val floatingPointerTextIconColorArgb
        get() = floatingPointer.floatingPointerTextIconColorArgb
    val floatingPointerTextIconBgColorArgb
        get() = floatingPointer.floatingPointerTextIconBgColorArgb
    val floatingPointerTextBorderColorArgb
        get() = floatingPointer.floatingPointerTextBorderColorArgb
    val floatingPointerTextFillColorArgb
        get() = floatingPointer.floatingPointerTextFillColorArgb
    val floatingPointerTextBorderStyleId
        get() = floatingPointer.floatingPointerTextBorderStyleId
    val floatingPointerTextIconText
        get() = floatingPointer.floatingPointerTextIconText
    val floatingPointerTextIconBackgroundEnabled
        get() = floatingPointer.floatingPointerTextIconBackgroundEnabled
    val floatingPointerHintStyleCustom
        get() = floatingPointer.floatingPointerHintStyleCustom
    val floatingPointerHoverBorderColorArgb
        get() = floatingPointer.floatingPointerHoverBorderColorArgb
    val floatingPointerHoverBorderStyleId
        get() = floatingPointer.floatingPointerHoverBorderStyleId
    val floatingPointerHoverFillColorArgb
        get() = floatingPointer.floatingPointerHoverFillColorArgb
    val floatingPointerCaptureBorderColorArgb
        get() = floatingPointer.floatingPointerCaptureBorderColorArgb
    val floatingPointerCaptureBorderStyleId
        get() = floatingPointer.floatingPointerCaptureBorderStyleId
    val floatingPointerCaptureFillColorArgb
        get() = floatingPointer.floatingPointerCaptureFillColorArgb
    val floatingPointerTextBorderFlowEnabled
        get() = floatingPointer.floatingPointerTextBorderFlowEnabled
    val floatingPointerHoverBorderFlowEnabled
        get() = floatingPointer.floatingPointerHoverBorderFlowEnabled
    val floatingPointerCaptureBorderFlowEnabled
        get() = floatingPointer.floatingPointerCaptureBorderFlowEnabled
    val floatingPointerTextBorderFlowSpeed
        get() = floatingPointer.floatingPointerTextBorderFlowSpeed
    val floatingPointerHoverBorderFlowSpeed
        get() = floatingPointer.floatingPointerHoverBorderFlowSpeed
    val floatingPointerCaptureBorderFlowSpeed
        get() = floatingPointer.floatingPointerCaptureBorderFlowSpeed
    val floatingPointerTextBorderCornerDp
        get() = floatingPointer.floatingPointerTextBorderCornerDp
    val floatingPointerHoverBorderCornerDp
        get() = floatingPointer.floatingPointerHoverBorderCornerDp
    val floatingPointerCaptureBorderCornerDp
        get() = floatingPointer.floatingPointerCaptureBorderCornerDp
    val floatingPointerRippleSizeDp get() = floatingPointer.floatingPointerRippleSizeDp
    val floatingPointerRippleDurationMs get() = floatingPointer.floatingPointerRippleDurationMs
    val floatingPointerTrailTypeId get() = floatingPointer.floatingPointerTrailTypeId
    val floatingPointerTrailDurationMs get() = floatingPointer.floatingPointerTrailDurationMs
    val floatingPointerTrailColorArgb get() = floatingPointer.floatingPointerTrailColorArgb
    val floatingPointerHideWhenJoystickReleased get() = floatingPointer.floatingPointerHideWhenJoystickReleased
    val floatingPointerClickDistanceThresholdDp get() = floatingPointer.floatingPointerClickDistanceThresholdDp
    val floatingPointerJoystickInnerColorArgb get() = floatingPointer.floatingPointerJoystickInnerColorArgb
    val floatingPointerJoystickOuterColorArgb get() = floatingPointer.floatingPointerJoystickOuterColorArgb
    val floatingPointerJoystickGradientRadiusFraction
        get() = floatingPointer.floatingPointerJoystickGradientRadiusFraction
    val floatingPointerHideOnOutsideClick get() = floatingPointer.floatingPointerHideOnOutsideClick
    val floatingPointerHideOnQuickSwipe get() = floatingPointer.floatingPointerHideOnQuickSwipe
    val floatingPointerHideWhenIdle get() = floatingPointer.floatingPointerHideWhenIdle
    val floatingPointerIdleHideDelayMs get() = floatingPointer.floatingPointerIdleHideDelayMs
    val floatingPointerReleaseClickAndDismiss get() = floatingPointer.floatingPointerReleaseClickAndDismiss
    val floatingPointerReleaseClickKeepJoystick get() = floatingPointer.floatingPointerReleaseClickKeepJoystick
    val floatingPointerReleaseClickMode: FloatingPointerReleaseClickMode
        get() = when {
            floatingPointer.floatingPointerReleaseClickKeepJoystick ->
                FloatingPointerReleaseClickMode.CLICK_KEEP

            floatingPointer.floatingPointerReleaseClickAndDismiss ->
                FloatingPointerReleaseClickMode.CLICK_AND_DISMISS

            else -> FloatingPointerReleaseClickMode.OFF
        }
    val floatingPointerHoverEnterSelect get() = floatingPointer.floatingPointerHoverEnterSelect
    val floatingPointerJoystickLongPressAction get() = floatingPointer.floatingPointerJoystickLongPressAction
    val floatingPointerRadialAlwaysVisible get() = floatingPointer.floatingPointerRadialAlwaysVisible
    val floatingPointerRadialLongPressMs get() = floatingPointer.floatingPointerRadialLongPressMs
    val floatingPointerRadialOuterDiameterPx get() = floatingPointer.floatingPointerRadialOuterDiameterPx
    val floatingPointerRadialInnerDiameterPx get() = floatingPointer.floatingPointerRadialInnerDiameterPx
    val floatingPointerRadialOuterColorArgb get() = floatingPointer.floatingPointerRadialOuterColorArgb
    val floatingPointerRadialInnerColorArgb get() = floatingPointer.floatingPointerRadialInnerColorArgb
    val floatingPointerRadialDividerThicknessPx get() = floatingPointer.floatingPointerRadialDividerThicknessPx
    val floatingPointerRadialDividerColorArgb get() = floatingPointer.floatingPointerRadialDividerColorArgb
    val floatingPointerRadialIconSizeFraction get() = floatingPointer.floatingPointerRadialIconSizeFraction
    val floatingPointerRadialIconColorArgb get() = floatingPointer.floatingPointerRadialIconColorArgb
    val floatingPointerRadialSlotActions get() = floatingPointer.floatingPointerRadialSlotActions
    val floatingPointerEdgeThresholdDp get() = floatingPointer.floatingPointerEdgeThresholdDp
    val floatingPointerEdgePreviewSensitivity get() = floatingPointer.floatingPointerEdgePreviewSensitivity
    val floatingPointerEdgePreviewGlowSize get() = floatingPointer.floatingPointerEdgePreviewGlowSize
    val floatingPointerEdgePreviewShowIcon get() = floatingPointer.floatingPointerEdgePreviewShowIcon
    val floatingPointerEdgeVisualSizeDp get() = floatingPointer.floatingPointerEdgeVisualSizeDp
    val floatingPointerEdgeVisualOpacity get() = floatingPointer.floatingPointerEdgeVisualOpacity
    val floatingPointerEdgeVisualColorArgb get() = floatingPointer.floatingPointerEdgeVisualColorArgb
    val floatingPointerEdgeActionsConfig get() = floatingPointer.floatingPointerEdgeActionsConfig

    val fingertipRingSlotCount get() = fingertipRing.slotCount
    val fingertipRingSlotActions get() = fingertipRing.slotActions
    val fingertipRingOrbitRadiusPx get() = fingertipRing.orbitRadiusPx
    val fingertipRingIconSizePx get() = fingertipRing.iconSizePx

    val floatBallEnabled get() = floatBall.floatBallEnabled
    val floatBallSizeDp get() = floatBall.floatBallSizeDp
    val floatBallPickCrossArmDp get() = floatBall.floatBallPickCrossArmDp
    val floatBallOpacity get() = floatBall.floatBallOpacity
    val floatBallHideWhenIdle get() = floatBall.floatBallHideWhenIdle
    val floatBallIdleFreezeGif get() = floatBall.floatBallIdleFreezeGif
    val floatBallIdleOpacity get() = floatBall.floatBallIdleOpacity
    val floatBallIdleDelayMs get() = floatBall.floatBallIdleDelayMs
    val floatBallVisibleFraction get() = floatBall.floatBallVisibleFraction
    val floatBallCustomCenterXFraction get() = floatBall.floatBallCustomCenterXFraction
    val floatBallPositionYFraction get() = floatBall.floatBallPositionYFraction
    val floatBallOcrFallbackEnabled get() = floatBall.floatBallOcrFallbackEnabled
    val floatBallOcrModelId get() = floatBall.floatBallOcrModelId
    val floatBallOcrLocalModelId get() = floatBall.floatBallOcrLocalModelId
    val ocrDownloadWifiOnly get() = floatBall.ocrDownloadWifiOnly
    val sttModelPackId get() = floatBall.sttModelPackId
    val floatBallPointerSpeedFraction get() = floatBall.floatBallPointerSpeedFraction
    val floatBallPointerSpeedVerticalFraction get() = floatBall.floatBallPointerSpeedVerticalFraction
    val floatBallPickAccelZoneFraction get() = floatBall.floatBallPickAccelZoneFraction
    val floatBallPositionMode get() = floatBall.floatBallPositionMode
    val floatBallActiveSide get() = floatBall.floatBallActiveSide
    val floatBallLineHeightFraction get() = floatBall.floatBallLineHeightFraction
    val floatBallLineWidthDp get() = floatBall.floatBallLineWidthDp
    val floatBallLineOpacity get() = floatBall.floatBallLineOpacity
    val floatBallGestureActions get() = floatBall.floatBallGestureActions
    val floatBallAppGestureActions get() = floatBall.floatBallAppGestureActions
    val floatBallStyleType get() = floatBall.floatBallStyleType
    val floatBallCustomImageUri get() = floatBall.floatBallCustomImageUri
    val floatBallCustomImageNoCrop get() = floatBall.floatBallCustomImageNoCrop
    val floatBallCustomImageAspect get() = floatBall.floatBallCustomImageAspect
    val floatBallSlideshowUris get() = floatBall.floatBallSlideshowUris
    val floatBallSlideshowIntervalSeconds get() = floatBall.floatBallSlideshowIntervalSeconds
    val floatBallGifUri get() = floatBall.floatBallGifUri
    val floatBallPickOffsetDp get() = floatBall.floatBallPickOffsetDp
    val floatBallPickTextSizeSp get() = floatBall.floatBallPickTextSizeSp
    val floatBallPickBottomTransitionFraction get() = floatBall.floatBallPickBottomTransitionFraction
    val floatBallPickTextFirstPanel get() = floatBall.floatBallPickTextFirstPanel
    val floatBallPickPanelStyle get() = floatBall.floatBallPickPanelStyle
    val floatBallPickSourceChipStyle get() = floatBall.floatBallPickSourceChipStyle
    val floatBallPickTabHeaderPlain get() = floatBall.floatBallPickTabHeaderPlain
    val floatBallPickTextSourcePreference get() = floatBall.floatBallPickTextSourcePreference
    val floatBallPickPanelPlacement get() = floatBall.floatBallPickPanelPlacement
    val floatBallPickPanelCustomBottomInsetDp get() = floatBall.floatBallPickPanelCustomBottomInsetDp
    val floatBallPickSearchGridDefaultState get() = floatBall.floatBallPickSearchGridDefaultState
    val floatBallPickSearchGridLastExpanded get() = floatBall.floatBallPickSearchGridLastExpanded
    val floatBallPickTextModeDefault get() = floatBall.floatBallPickTextModeDefault
    val floatBallPickTextModeLastMode get() = floatBall.floatBallPickTextModeLastMode
    val floatBallPickWordTapGranularity get() = floatBall.floatBallPickWordTapGranularity
    val floatBallPickMergeLinks get() = floatBall.floatBallPickMergeLinks
    val floatBallPickDefaultSearchEngineId get() = floatBall.floatBallPickDefaultSearchEngineId
    val floatBallPickAutoSelectAll get() = floatBall.floatBallPickAutoSelectAll
    val floatBallPickCopyDismissPanel get() = floatBall.floatBallPickCopyDismissPanel
    val floatBallPickClearSelectionOnCopy get() = floatBall.floatBallPickClearSelectionOnCopy
    val floatBallPickBarcodeFirst get() = floatBall.floatBallPickBarcodeFirst
    val floatBallPickCopyButtonPosition get() = floatBall.floatBallPickCopyButtonPosition
    val floatBallPickImageToolbarPosition get() = floatBall.floatBallPickImageToolbarPosition
    val floatBallPickIconBarEnabled get() = floatBall.floatBallPickIconBarEnabled
    val floatBallPickTextBarOrder get() = floatBall.floatBallPickTextBarOrder
    val floatBallPickTextBarHidden get() = floatBall.floatBallPickTextBarHidden
    val floatBallPickImageBarOrder get() = floatBall.floatBallPickImageBarOrder
    val floatBallPickImageBarHidden get() = floatBall.floatBallPickImageBarHidden
    val floatBallPickHapticEnabled get() = floatBall.floatBallPickHapticEnabled
    val floatBallDragPickEnabled get() = floatBall.floatBallDragPickEnabled
    val floatBallDragPasteEnabled get() = floatBall.floatBallDragPasteEnabled
    val floatBallPickPanelEnterAnimationMs get() = floatBall.floatBallPickPanelEnterAnimationMs
    val floatBallPickPanelExitAnimationMs get() = floatBall.floatBallPickPanelExitAnimationMs
    val floatBallPointerSlopDp get() = floatBall.floatBallPointerSlopDp
    val floatBallHoverPauseDelayMs get() = floatBall.floatBallHoverPauseDelayMs
    val floatBallLongPressMs get() = floatBall.floatBallLongPressMs
    val floatBallRegionalCancelSlopDp get() = floatBall.floatBallRegionalCancelSlopDp
    val floatBallDownSwipeShortPercent get() = floatBall.floatBallDownSwipeShortPercent
    val floatBallSideSwipeShortPercent get() = floatBall.floatBallSideSwipeShortPercent
    val floatBallUpSwipeShortPercent get() = floatBall.floatBallUpSwipeShortPercent
    val floatBallOverlayAnchorAtTouchDown get() = floatBall.floatBallOverlayAnchorAtTouchDown
    val floatBallGestureHapticEnabled get() = floatBall.floatBallGestureHapticEnabled
    val floatBallBackGestureHapticEnabled get() = floatBall.floatBallBackGestureHapticEnabled
    val floatBallLongPressAutoSelectRingSlot get() = floatBall.floatBallLongPressAutoSelectRingSlot
    val floatBallInstantTranslate get() = floatBall.floatBallInstantTranslate
    val floatBallTranslateEngine get() = floatBall.floatBallTranslateEngine
    val floatBallTranslateTargetLang get() = floatBall.floatBallTranslateTargetLang
    val floatBallTranslateAppPackage get() = floatBall.floatBallTranslateAppPackage
    val floatBallImageSearchPickPanelTransparency get() = floatBall.floatBallImageSearchPickPanelTransparency
    val shareImageOcrHistoryEnabled get() = floatBall.shareImageOcrHistoryEnabled
    val shareSheetEnabled get() = floatBall.shareSheetEnabled

    val clipboardBackgroundMonitoring get() = clipboard.clipboardBackgroundMonitoring
    val clipboardBackgroundMonitoringMode get() = clipboard.clipboardBackgroundMonitoringMode
    val clipboardMonitoringChannel get() = clipboard.clipboardMonitoringChannel
    val clipboardMonitoringCapture get() = clipboard.clipboardMonitoringCapture
    val clipboardLsposedWhitelist get() = clipboard.clipboardLsposedWhitelist
    val clipboardOverlayEnabled get() = clipboard.clipboardOverlayEnabled
    val clipboardOverlayScalePercent get() = clipboard.clipboardOverlayScalePercent
    val clipboardOverlayPosXFraction get() = clipboard.clipboardOverlayPosXFraction
    val clipboardOverlayPosYFraction get() = clipboard.clipboardOverlayPosYFraction
    val clipboardOverlayLandscapePosXFraction get() = clipboard.clipboardOverlayLandscapePosXFraction
    val clipboardOverlayLandscapePosYFraction get() = clipboard.clipboardOverlayLandscapePosYFraction
    val clipboardOverlayGlassEnabled get() = clipboard.clipboardOverlayGlassEnabled
    val clipboardLinkCapsuleEnabled get() = clipboard.clipboardLinkCapsuleEnabled
    val clipboardLinkCapsuleAutoDismissSeconds get() = clipboard.clipboardLinkCapsuleAutoDismissSeconds
    val clipboardLinkCapsuleMaxItems get() = clipboard.clipboardLinkCapsuleMaxItems
    val clipboardLinkCapsuleDismissOnTouchOutside get() =
        clipboard.clipboardLinkCapsuleDismissOnTouchOutside
    val clipboardLinkCapsuleEdge get() = clipboard.clipboardLinkCapsuleEdge
    val clipboardLinkCapsuleYRatio get() = clipboard.clipboardLinkCapsuleYRatio
    val clipboardLinkCapsuleNotifyEnabled get() = clipboard.clipboardLinkCapsuleNotifyEnabled
    val clipboardLinkCapsuleSizeDp get() = clipboard.clipboardLinkCapsuleSizeDp
    val clipboardLinkCapsuleSpacingDp get() = clipboard.clipboardLinkCapsuleSpacingDp
    val clipboardLinkCapsuleDisplayStyle get() = clipboard.clipboardLinkCapsuleDisplayStyle
    val clipboardLinkCapsuleHideWhenUnmatched get() = clipboard.clipboardLinkCapsuleHideWhenUnmatched
    val clipboardScreenshotMonitoring get() = clipboard.clipboardScreenshotMonitoring
    val clipboardHistoryMaxEntries get() = clipboard.clipboardHistoryMaxEntries
    val clipboardHistoryFloatEnabled get() = clipboard.clipboardHistoryFloatEnabled
    val clipboardHistoryFloatEnabledLandscape get() = clipboard.clipboardHistoryFloatEnabledLandscape
    val clipboardHistoryFloatLockPosition get() = clipboard.clipboardHistoryFloatLockPosition
    val clipboardHistoryFloatHandleSide get() = clipboard.clipboardHistoryFloatHandleSide
    val clipboardHistoryFloatHandleYPortrait get() = clipboard.clipboardHistoryFloatHandleYPortrait
    val clipboardHistoryFloatHandleYLandscape get() = clipboard.clipboardHistoryFloatHandleYLandscape
    val clipboardHistoryFloatHandleWidthDp get() = clipboard.clipboardHistoryFloatHandleWidthDp
    val clipboardHistoryFloatHandleHeightDp get() = clipboard.clipboardHistoryFloatHandleHeightDp
    val clipboardHistoryFloatHandleAlpha get() = clipboard.clipboardHistoryFloatHandleAlpha
    val clipboardFloatShowChip get() = clipboard.clipboardFloatShowChip
    val clipboardImeAutoShow get() = clipboard.clipboardImeAutoShow
    val clipboardFloatChipFollowIme get() = clipboard.clipboardFloatChipFollowIme
    val clipboardFloatChipX get() = clipboard.clipboardFloatChipX
    val clipboardFloatChipY get() = clipboard.clipboardFloatChipY
    val clipboardFloatListStyleId get() = clipboard.clipboardFloatListStyleId
    val clipboardFloatListStyle get() = ClipboardFloatListStyle.fromId(clipboardFloatListStyleId)
    /** 「最新记录放在底部」：倒序渲染开关（默认开）。 */
    val clipboardFloatNewestAtBottom get() = clipboard.clipboardFloatNewestAtBottom
    /** 「类型栏放在底部」：分类 tab 行位置开关（默认关）。 */
    val clipboardFloatTabsAtBottom get() = clipboard.clipboardFloatTabsAtBottom
    /** 单击条目动作（菜单 / 粘贴 / 复制并粘贴）；默认菜单 = 上游现状。 */
    val clipboardEntryClickAction
        get() = ClipboardFloatEntryClickAction.fromStorage(clipboard.clipboardFloatEntryClickAction)
    val clipboardFloatPortraitGeometry get() = clipboard.clipboardFloatPortraitGeometry
    val clipboardFloatLandscapeGeometry get() = clipboard.clipboardFloatLandscapeGeometry
    val clipboardFloatPanelWidthDp get() = clipboard.clipboardFloatPanelWidthDp
    val clipboardFloatPanelHeightDp get() = clipboard.clipboardFloatPanelHeightDp
    val clipboardFloatPanelX get() = clipboard.clipboardFloatPanelX
    val clipboardFloatPanelY get() = clipboard.clipboardFloatPanelY
    val clipboardFloatBlockedPackages get() = clipboard.clipboardFloatBlockedPackages
    val clipboardPasteFvStyleEnabled get() = clipboard.clipboardPasteFvStyleEnabled
    val clipboardFloatPasteSuccessCount get() = clipboard.clipboardFloatPasteSuccessCount
    val clipboardFloatPasteFailCount get() = clipboard.clipboardFloatPasteFailCount
    val clipboardFloatAutoDimWhenUnfocused get() = clipboard.clipboardFloatAutoDimWhenUnfocused
    val clipboardFloatAutoCloseSeconds get() = clipboard.clipboardFloatAutoCloseSeconds
    val stashPanelHandleOpenTab get() = clipboard.stashPanelHandleOpenTab
    val customIndexJson get() = launcher.customIndexJson
    val customWidgetsJson get() = launcher.customWidgetsJson
    val stashPanelWidthMode get() = clipboard.stashPanelWidthMode
    val stashPanelHeightMode get() = clipboard.stashPanelHeightMode
    val stashPanelCustomWidthFraction get() = clipboard.stashPanelCustomWidthFraction
    val stashPanelCustomHeightFraction get() = clipboard.stashPanelCustomHeightFraction

    val searchEngines get() = searchPanel.searchEngines
    val searchEngineGridColumns get() = searchPanel.searchEngineGridColumns
    val searchEngineGridRows get() = searchPanel.searchEngineGridRows
    val searchEngineShowLabels get() = searchPanel.searchEngineShowLabels
    val searchEngineIconShape get() = searchPanel.searchEngineIconShape
    val searchPanelDefaultEngineId get() = searchPanel.searchPanelDefaultEngineId
    val searchPanelInputBehavior get() = searchPanel.searchPanelInputBehavior
    val searchPanelEnterAction get() = searchPanel.searchPanelEnterAction
    val searchPanelSelectAllToolbar get() = searchPanel.searchPanelSelectAllToolbar
    val searchPanelShowEngines get() = searchPanel.searchPanelShowEngines
    val searchPanelContactSearchEnabled get() = searchPanel.searchPanelContactSearchEnabled
    val searchPanelFileSearchEnabled get() = searchPanel.searchPanelFileSearchEnabled
    val searchPanelAppSearchEnabled get() = searchPanel.searchPanelAppSearchEnabled
    val searchPanelSettingsSearchEnabled get() = searchPanel.searchPanelSettingsSearchEnabled
    val searchPanelShortcutSearchEnabled get() = searchPanel.searchPanelShortcutSearchEnabled
    val searchPanelLibrarySearchEnabled get() = searchPanel.searchPanelLibrarySearchEnabled
    val searchPanelLibraryDisplayStyle get() = searchPanel.searchPanelLibraryDisplayStyle
    val searchPanelClipboardSearchEnabled get() = searchPanel.searchPanelClipboardSearchEnabled
    val searchPanelFileTypesEnabled get() = searchPanel.searchPanelFileTypesEnabled
    val searchPanelFileShowFolders get() = searchPanel.searchPanelFileShowFolders
    val searchPanelFileShowSystemFiles get() = searchPanel.searchPanelFileShowSystemFiles
    val searchPanelFilePreviewsEnabled get() = searchPanel.searchPanelFilePreviewsEnabled
    val searchPanelFileFolderWhitelist get() = searchPanel.searchPanelFileFolderWhitelist
    val searchPanelFileFolderBlacklist get() = searchPanel.searchPanelFileFolderBlacklist
    val searchPanelBarPosition get() = searchPanel.searchPanelBarPosition
    val searchPanelFollowTriggerSide get() = searchPanel.searchPanelFollowTriggerSide
    val searchPanelListOrder get() = searchPanel.searchPanelListOrder
    val searchPanelAppDisplayStyle get() = searchPanel.searchPanelAppDisplayStyle
    val searchPanelCalculatorEnabled get() = searchPanel.searchPanelCalculatorEnabled
    val searchPanelBackgroundStyle get() = searchPanel.searchPanelBackgroundStyle
    val searchPanelBlurRadiusDp get() = searchPanel.searchPanelBlurRadiusDp
    val searchPanelDimPercent get() = searchPanel.searchPanelDimPercent
    val searchPanelWebSuggestionsEnabled get() = searchPanel.searchPanelWebSuggestionsEnabled
    val searchPanelWebSuggestionsCount get() = searchPanel.searchPanelWebSuggestionsCount
    val searchPanelHistoryMaxEntries get() = searchPanel.searchPanelHistoryMaxEntries
    val searchMatchFeature get() = searchPanel.searchMatchFeature
    val searchPanelSectionAliases get() = searchPanel.searchPanelSectionAliases
    val aggregatedImageSearchEngines get() = searchPanel.aggregatedImageSearchEngines
    val searchPanelShowAggregatedImageEntry get() = searchPanel.searchPanelShowAggregatedImageEntry
    val searchPanelPinnedAppsEnabled get() = searchPanel.searchPanelPinnedAppsEnabled
    val searchPanelPinnedApps get() = searchPanel.searchPanelPinnedApps

    val overlayBlurEnabled get() = overlayBlur.overlayBlurEnabled
    /** 浮窗阴影总开关。 */
    val overlayShadowEnabled get() = overlayBlur.overlayShadowEnabled
    val overlayBlurRadiusDp get() = overlayBlur.overlayBlurRadiusDp
    val overlayOpacityPercent get() = overlayBlur.overlayOpacityPercent
    val overlayCornerRadiusDp get() = overlayBlur.overlayCornerRadiusDp
    val overlayBorderShimmerPercent get() = overlayBlur.overlayBorderShimmerPercent
    val overlayAdvancedShimmerEnabled get() = overlayBlur.overlayAdvancedShimmerEnabled
    val overlayBorderHighlightPercent get() = overlayBlur.overlayBorderHighlightPercent
    val overlayRadialGlossPercent get() = overlayBlur.overlayRadialGlossPercent
    val overlayVerticalGlossPercent get() = overlayBlur.overlayVerticalGlossPercent
    val backdropBlurEnabled get() = overlayBlur.backdropBlurEnabled
    val backdropBlurRadiusDp get() = overlayBlur.backdropBlurRadiusDp
    val backdropDimPercent get() = overlayBlur.backdropDimPercent
    val searchPanelBlurModeId get() = overlayBlur.searchPanelBlurModeId
    val searchPanelBlurMode get() = OverlayBlurMode.fromId(overlayBlur.searchPanelBlurModeId)
    val expandPanelBlurModeId get() = overlayBlur.expandPanelBlurModeId
    val expandPanelBlurMode get() = OverlayBlurMode.fromId(overlayBlur.expandPanelBlurModeId)
    val expandPanelCentered get() = overlayBlur.expandPanelCentered
    val expandPanelBottomMarginDp get() = overlayBlur.expandPanelBottomMarginDp
    val showToggleStateDots get() = overlayBlur.showToggleStateDots
    val showToggleStateToast get() = overlayBlur.showToggleStateToast
    val pickResultBlurModeId get() = overlayBlur.pickResultBlurModeId
    val pickResultBlurMode get() = OverlayBlurMode.fromId(overlayBlur.pickResultBlurModeId)
    val widgetPanelBlurModeId get() = overlayBlur.widgetPanelBlurModeId
    val widgetPanelBlurMode get() = OverlayBlurMode.fromId(overlayBlur.widgetPanelBlurModeId)
    val stashPanelBlurModeId get() = overlayBlur.stashPanelBlurModeId
    val stashPanelBlurMode get() = OverlayBlurMode.fromId(overlayBlur.stashPanelBlurModeId)

    val dragDropFlowEnabled get() = dragDropFlow.dragDropFlowEnabled
    val dragDropFlowPositionId get() = dragDropFlow.dragDropFlowPositionId
    val dragDropFlowPosition: DragDropFlowPosition get() = DragDropFlowPosition.fromId(dragDropFlow.dragDropFlowPositionId)
    val dragDropFlowRingPlateStyle get() = dragDropFlow.dragDropFlowRingPlateStyle
    val dragDropFlowRingCount get() = dragDropFlow.dragDropFlowRingCount
    val dragDropFlowRing1Capacity get() = dragDropFlow.dragDropFlowRing1Capacity
    val dragDropFlowRing2Capacity get() = dragDropFlow.dragDropFlowRing2Capacity
    val dragDropFlowRing3Capacity get() = dragDropFlow.dragDropFlowRing3Capacity
    /** 内置操作图标配色（ARGB，0 = 跟随主题）。 */
    val dragDropFlowActionTint get() = dragDropFlow.dragDropFlowActionTint
    val dragDropFlowHandleLengthDp get() = dragDropFlow.dragDropFlowHandleLengthDp
    val dragDropFlowHandleOffsetDp get() = dragDropFlow.dragDropFlowHandleOffsetDp
    val dragDropFlowGridColumns get() = dragDropFlow.dragDropFlowGridColumns
    val dragDropFlowMaxColumns get() = dragDropFlow.dragDropFlowMaxColumns
    val dragDropFlowExpandByDefault get() = dragDropFlow.dragDropFlowExpandByDefault
    val dragDropFlowAutoTrack get() = dragDropFlow.dragDropFlowAutoTrack
    val dragDropFlowItemAnimation get() = dragDropFlow.dragDropFlowItemAnimation
    val dragDropFlowTransitionZone get() = dragDropFlow.dragDropFlowTransitionZone
    val dragDropFlowTransitionMs get() = dragDropFlow.dragDropFlowTransitionMs
    val dragDropFlowShowLabels get() = dragDropFlow.dragDropFlowShowLabels
    val dragDropFlowRingAnchorMode get() = dragDropFlow.dragDropFlowRingAnchorMode
    val dragDropFlowRingOffsetYDp get() = dragDropFlow.dragDropFlowRingOffsetYDp
    val dragDropFlowRingRadiusDp get() = dragDropFlow.dragDropFlowRingRadiusDp
    val dragDropFlowRingIconSizeDp get() = dragDropFlow.dragDropFlowRingIconSizeDp
    val dragDropFlowHapticEnabled get() = dragDropFlow.dragDropFlowHapticEnabled
    val dragDropFlowActionsInline get() = dragDropFlow.dragDropFlowActionsInline
    val dragDropFlowActionOrder: List<String> get() = dragDropFlow.dragDropFlowActionOrder
    val dragDropFlowGlobalPressEnabled get() = dragDropFlow.dragDropFlowGlobalPressEnabled
    val dragDropFlowGlobalPressTimeoutMs get() = dragDropFlow.dragDropFlowGlobalPressTimeoutMs
    val dragDropFlowGlobalPressVibrate get() = dragDropFlow.dragDropFlowGlobalPressVibrate
    val dragDropFlowGlobalPressImmediate get() = dragDropFlow.dragDropFlowGlobalPressImmediate
    val dragDropFlowGlobalPressReleasePick get() = dragDropFlow.dragDropFlowGlobalPressReleasePick
    val dragDropFlowGlobalPressEarlyText get() = dragDropFlow.dragDropFlowGlobalPressEarlyText
    val dragDropFlowGlobalPressWhitelist get() = dragDropFlow.dragDropFlowGlobalPressWhitelist
    val dragFlowTextEngines: List<SearchEngineConfig> get() = dragDropFlow.dragFlowTextEngines

    // endregion

    companion object {
        const val DEFAULT_CMF_SEED_COLOR: Int = 0xFF7D5260.toInt()

        /**
         * 取词面板「自定义落位」的底部间距范围（dp）：0 = 等同贴底。
         *
         * 这里只是**存储/滑杆**的护栏；运行时还会按「屏幕可用高度 − 间距」再夹一次面板高度，
         * 保证顶边永远不超出屏幕顶部。
         */
        const val FLOAT_BALL_PICK_PANEL_CUSTOM_INSET_MIN_DP = 0f
        const val FLOAT_BALL_PICK_PANEL_CUSTOM_INSET_MAX_DP = 600f
        const val SEARCH_PANEL_BLUR_RADIUS_MIN_DP = HoneycombDisplaySettings.MIN_BLUR_DP
        const val SEARCH_PANEL_BLUR_RADIUS_MAX_DP = HoneycombDisplaySettings.MAX_BLUR_DP
        const val SEARCH_PANEL_BLUR_RADIUS_DEFAULT_DP = HoneycombDisplaySettings.DEFAULT_BLUR_DP
        const val WIDGET_PANEL_BLUR_RADIUS_MIN_DP = 10
        const val WIDGET_PANEL_BLUR_RADIUS_MAX_DP = 150
        const val WIDGET_PANEL_BLUR_RADIUS_DEFAULT_DP = 19

        /** 小组件面板自己的暗色遮罩浓度（关掉「跟随全局材质」后生效）。 */
        const val WIDGET_PANEL_DIM_MIN_PERCENT = 0
        const val WIDGET_PANEL_DIM_MAX_PERCENT = 60
        const val WIDGET_PANEL_DIM_DEFAULT_PERCENT = 22
        const val SEARCH_PANEL_DIM_MIN_PERCENT = HoneycombDisplaySettings.MIN_DIM_PERCENT
        const val SEARCH_PANEL_DIM_MAX_PERCENT = HoneycombDisplaySettings.MAX_DIM_PERCENT
        const val SEARCH_PANEL_DIM_DEFAULT_PERCENT = HoneycombDisplaySettings.DEFAULT_DIM_PERCENT
        const val SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MIN = 1
        const val SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MAX = 5

        val knownAggregatedImageSearchEngineIds: List<String> = listOf(
            "Google",
            "Yandex",
            "TinEye",
            "Iqdb",
            "SauceNao",
            "Iqdb3D",
            "Ascii2d",
            "TraceMoe",
            "AnimeTrace",
            "Copyseeker",
            "Sogou",
        )

        /**
         * 新增已知引擎补进旧配置时也走这里。
         *
         * 搜狗需要额外把图片上传到搜狗自有接口，属于新的数据外发行为；默认让它出现在
         * 标签页里，但不在面板打开时自动预加载，等用户点开搜狗标签再上传。
         */
        fun defaultAggregatedImageSearchEngineConfig(
            engineId: String,
            sortOrder: Int,
        ): AggregatedImageSearchEngineConfig = AggregatedImageSearchEngineConfig(
            engineId = engineId,
            sortOrder = sortOrder,
            showInPanel = true,
            preloadOnOpen = engineId != "Sogou",
        )

        fun defaultAggregatedImageSearchEngines(): List<AggregatedImageSearchEngineConfig> =
            knownAggregatedImageSearchEngineIds.mapIndexed { index, engineId ->
                defaultAggregatedImageSearchEngineConfig(engineId, index)
            }
    }
}
