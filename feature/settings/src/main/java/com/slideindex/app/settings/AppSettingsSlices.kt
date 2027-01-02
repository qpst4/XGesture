package com.slideindex.app.settings

import com.slideindex.app.floatball.FloatBallGestureCodec
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureAngles
import com.slideindex.app.gesture.GestureRule
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.SideGestureDefaults
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.translate.TranslateTargetLanguages

/**
 * [AppSettings] 按域拆出的分片。
 *
 * 拆分原因是硬性约束而非风格偏好：Kotlin 为带默认值的构造器/`copy()` 生成的合成方法，
 * 其调用点走 DEX 的 range 形式 invoke 指令，而该指令的寄存器计数字段只有 8 位（上限 255）。
 * 单个 data class 的参数数 P 必须满足 `1(this) + P + ceil(P/32) + 1(marker) <= 255`，
 * 即 P <= 245，超出后 D8 不报错但会生成非法指令，运行期由 ART 抛 VerifyError。
 *
 * 每个分片的字段名与拆分前 [AppSettings] 的扁平字段名保持一致，
 * [AppSettings] 侧以派生属性原样暴露，因此读取方无需改动。
 */

/** 边缘触钮几何、横竖屏触钮、手势规则与手势提示。 */
data class EdgeTriggerSettings(
    val leftEdgeEnabled: Boolean = true,
    val rightEdgeEnabled: Boolean = true,
    val leftEdgeTriggerWidthDp: Float = 20f,
    val rightEdgeTriggerWidthDp: Float = 20f,
    val bottomEdgeTriggerWidthDp: Float = 20f,
    val topEdgeTriggerWidthDp: Float = 20f,
    val leftTriggerTopFraction: Float = 0.30f,
    val rightTriggerTopFraction: Float = 0.30f,
    val leftTriggerHeightFraction: Float = 0.38f,
    val rightTriggerHeightFraction: Float = 0.38f,
    val leftTriggerHandles: List<com.slideindex.app.gesture.TriggerHandle> =
        listOf(com.slideindex.app.gesture.TriggerHandle.default(0.30f, 0.38f)),
    val rightTriggerHandles: List<com.slideindex.app.gesture.TriggerHandle> =
        listOf(com.slideindex.app.gesture.TriggerHandle.default(0.30f, 0.38f)),
    val bottomTriggerHandles: List<com.slideindex.app.gesture.TriggerHandle> =
        listOf(com.slideindex.app.gesture.TriggerHandle.bottomDefault()),
    val topTriggerHandles: List<com.slideindex.app.gesture.TriggerHandle> =
        listOf(com.slideindex.app.gesture.TriggerHandle.topDefault()),
    val leftTriggerHandlesLandscape: List<com.slideindex.app.gesture.TriggerHandle> = emptyList(),
    val rightTriggerHandlesLandscape: List<com.slideindex.app.gesture.TriggerHandle> = emptyList(),
    val bottomTriggerHandlesLandscape: List<com.slideindex.app.gesture.TriggerHandle> = emptyList(),
    val topTriggerHandlesLandscape: List<com.slideindex.app.gesture.TriggerHandle> = emptyList(),
    /** 横屏触钮已从竖屏完成一次性复制；为 true 后横屏布局/手势与竖屏完全独立。 */
    val landscapeTriggersInitialized: Boolean = false,
    val gestureRulesLandscape: List<GestureRule> = SideGestureDefaults.defaultRules(),
    val leftDefaultTriggerModeLandscape: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val rightDefaultTriggerModeLandscape: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val bottomDefaultTriggerModeLandscape: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val topDefaultTriggerModeLandscape: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val interceptSystemBackGesture: Boolean = false,
    /** 由 LSPosed 模块在输入层接管顶部触钮区域，覆盖状态栏下拉等系统手势。 */
    val systemGestureTakeoverTop: Boolean = false,
    /** 由 LSPosed 模块在输入层接管左右触钮区域，覆盖系统返回手势。 */
    val systemGestureTakeoverSides: Boolean = false,
    /** 由 LSPosed 模块在输入层接管底部触钮区域，覆盖上滑回桌面等系统手势。 */
    val systemGestureTakeoverBottom: Boolean = false,
    /** 原生触摸接管总开关（Shizuku / Root，evdev EVIOCGRAB + uinput 中继，免 LSPosed）。 */
    val nativeTouchTakeoverEnabled: Boolean = false,
    /** 原生触摸接管：顶部触钮区域。 */
    val nativeTouchTakeoverTop: Boolean = false,
    /** 原生触摸接管：左右两侧触钮区域。 */
    val nativeTouchTakeoverSides: Boolean = false,
    /** 原生触摸接管：底部触钮区域。 */
    val nativeTouchTakeoverBottom: Boolean = false,
    /** 原生触摸接管：Dock 栏区域（默认关闭，仅在对应边缘开关已勾选时生效）。 */
    val nativeTouchTakeoverDock: Boolean = false,
    val triggerLayoutPreviewEnabled: Boolean = false,
    val limitMaxInterceptLength: Boolean = false,
    val leftDefaultTriggerMode: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val rightDefaultTriggerMode: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val bottomDefaultTriggerMode: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val topDefaultTriggerMode: GestureTriggerMode = GestureTriggerMode.ON_RELEASE,
    val shortSwipeDistanceDp: Float = 60f,
    val longSwipeDistanceDp: Float = 120f,
    /** 触钮「按住不动」判定为长按时长（毫秒）。独立于悬浮球的长按时长。 */
    val edgeLongPressMs: Int = 450,
    val gestureHintEnabled: Boolean = true,
    val gestureHintStyleId: Int = GestureHintStyle.BUBBLE.id,
    /** 手势动画相对手指的垂直偏移（dp）；0 为贴在手指高度，增大则远离指腹（侧/底向上，顶向下）。 */
    val gestureHintFingerOffsetDp: Float = 0f,
    val androidBackColorSourceId: Int = AndroidBackColorSource.APP_THEME.id,
    val swipeHoverDurationMs: Int = SwipeHoverDurationLimits.DEFAULT_MS,
    /** 触钮双击判定间隔；0 表示无法构成双击。 */
    val triggerDoubleTapIntervalMs: Int = 300,
    val animationStyles: AnimationStyles = AnimationStyles(),
    val gestureAngles: GestureAngles = GestureAngles(),
    /** 竖屏下软键盘弹出时如何影响触发器（悬浮球 + 侧边触钮）。 */
    val keyboardTriggerBehaviorPortrait: KeyboardTriggerBehavior = KeyboardTriggerBehavior.OVERLAY,
    /** 横屏下软键盘弹出时如何影响触发器（悬浮球 + 侧边触钮）。 */
    val keyboardTriggerBehaviorLandscape: KeyboardTriggerBehavior = KeyboardTriggerBehavior.OVERLAY,
    /** 竖屏下键盘「收窄」时触发器缩至初始宽度的百分比（1–99）。 */
    val keyboardTriggerNarrowPercentPortrait: Int = KeyboardTriggerNarrowPercents.DEFAULT,
    /** 横屏下键盘「收窄」时触发器缩至初始宽度的百分比（1–99）。 */
    val keyboardTriggerNarrowPercentLandscape: Int = KeyboardTriggerNarrowPercents.DEFAULT,
)

/** 启动策略、应用过滤、快捷启动 / 蜂窝 / 圆环启动器槽位与命令。 */
data class LauncherSettings(
    val appLaunchPolicyId: Int = AppLaunchPolicy.ALWAYS_FULLSCREEN.id,
    val longPressLaunchDurationMs: Int = 450,
    val hiddenAppPackages: Set<String> = emptySet(),
    val freezerAppPackages: Set<String> = emptySet(),
    val freezerBootstrapExcludedPackages: Set<String> = emptySet(),
    val freezerShowInLauncher: Boolean = false,
    /** 「管理应用」的「全部」是否也列出系统应用；原先是页面内的临时状态，挪到设置页后必须持久化。 */
    val freezerShowSystemApps: Boolean = false,
    /** 冰箱工作模式：面板底部按钮默认执行冻结还是暂停，见 [FreezerWorkMode]。 */
    val freezerWorkModeId: Int = FreezerWorkMode.DEFAULT.id,
    /** 每个成员上次被设成的目标态；批量动作优先按它还原，见 [FreezerAppIntent]。 */
    val freezerAppIntents: Map<String, FreezerAppIntent> = emptyMap(),
    val expandPanelSlotActions: List<com.slideindex.app.gesture.GestureAction?> = List(8) { null },
    /** “切换上一应用”动作忽略的包名黑名单。 */
    val previousAppExcludedPackages: Set<String> = emptySet(),
    /** 启动器空槽自动填充「最近应用」时排除的包名（角轮/圆环共用）。 */
    val autoFillExcludedPackages: Set<String> = emptySet(),
    val excludedAppScopes: Map<String, ExcludedAppScopes> = emptyMap(),
    val excludedAppDefaultScopes: ExcludedAppScopes = ExcludedAppScopes.ALL,
    val gestureRules: List<GestureRule> = SideGestureDefaults.defaultRules(),
    val quickLauncherPanels: List<com.slideindex.app.launcher.QuickLauncherPanel> = emptyList(),
    val quickLauncherDisplay: QuickLauncherDisplaySettings = QuickLauncherDisplaySettings(),
    val honeycombLauncher: List<com.slideindex.app.launcher.QuickLauncherItem> = emptyList(),
    val honeycombDisplay: HoneycombDisplaySettings = HoneycombDisplaySettings(),
    val appCarouselSwitcher: AppCarouselSwitcherSettings = AppCarouselSwitcherSettings(),
    val fvRingLauncherVertical: FvRingLauncherSettings = FvRingLauncherSettings(),
    val fvRingLauncherHorizontal: FvRingLauncherSettings = FvRingLauncherSettings(),
    /** 为 true 时顶/底与左/右共用同一套外观（圈数、尺寸、半径等）。 */
    val fvRingLauncherLinkAppearanceAxes: Boolean = FvRingLauncherLinkFlags.DEFAULT_LINK_APPEARANCE_AXES,
    /** 为 true 时顶/底与左/右共用同一套槽位。 */
    val fvRingLauncherLinkSlotAxes: Boolean = FvRingLauncherLinkFlags.DEFAULT_LINK_SLOT_AXES,
    val holographicLauncher: HolographicLauncherSettings = HolographicLauncherSettings(),
    /** 「快速启动轮盘」：可创建多个自定义轮盘。 */
    val quickWheels: List<QuickWheel> = emptyList(),
    val shellCommands: List<com.slideindex.app.shell.ShellCommand> = emptyList(),
    val activityShortcuts: List<com.slideindex.app.activity.ActivityShortcut> = emptyList(),
    /** 桌面图标长按菜单顺序；空表示用默认顺序。 */
    val launcherShortcutMenuOrder: List<String> = emptyList(),
    /** 桌面图标长按菜单里被关闭的条目。 */
    val launcherShortcutMenuDisabled: Set<String> = emptySet(),
    /** JSON: IndexCustomization（应用索引自定义项目/应用改名改图标）。 */
    val customIndexJson: String = "",
    /** JSON: List<CustomWidgetConfig>（用户创建的自定义微件组件列表）。 */
    val customWidgetsJson: String = "",
)

/** 边缘手势接力指针：指针、摇杆、轮盘与边缘动作。 */
data class FloatingPointerSettings(
    /**
     * Pointer speed shown in settings (0.2–0.75 ≈ 20%–75%). Higher = faster pointer.
     */
    val floatingPointerSensitivityFraction: Float = 0.52f,
    /** Virtual joystick diameter in screen pixels (QC default 275). */
    val floatingPointerJoystickDiameterPx: Float = 275f,
    /** Ring pointer outer diameter in screen pixels. */
    val floatingPointerPointerDiameterPx: Float = 100f,
    /** Pointer design id; ring style by default for backward compatibility. */
    val floatingPointerDesignId: String = FloatingPointerDesignIds.RING,
    /** Ring pointer band thickness in screen pixels. */
    val floatingPointerRingThicknessPx: Float = 12f,
    /** Ring pointer center dot diameter in screen pixels. */
    val floatingPointerDotDiameterPx: Float = 15f,
    val floatingPointerRingColorArgb: Int = 0xFFFFFFFF.toInt(),
    val floatingPointerFillColorArgb: Int = 0x19000000,
    val floatingPointerDotColorArgb: Int = 0xFFFFFFFF.toInt(),
    val floatingPointerClickVisualFeedbackEnabled: Boolean = true,
    val floatingPointerClickHapticEnabled: Boolean = true,
    val floatingPointerRippleColorArgb: Int = 0xFFFD746C.toInt(),
    /** 指针进入文本识别态时的指针（十字/圆点）颜色。 */
    val floatingPointerTextPointerColorArgb: Int = 0xFFFFC107.toInt(),
    /** 文本标识图标的**图标本身**颜色（滑过输入框时那个小图标）。默认白色，对齐旧版白色矢量图标。 */
    val floatingPointerTextIconColorArgb: Int = 0xFFFFFFFF.toInt(),
    /** 文本标识图标的**背景**（徽标圆底）颜色。 */
    val floatingPointerTextIconBgColorArgb: Int = 0xFFFFC107.toInt(),
    /** 文本控件边框颜色（识别到的输入框四周描边）。 */
    val floatingPointerTextBorderColorArgb: Int = 0xFFFFC107.toInt(),
    /** 文本控件填充颜色；默认全透明 = 不填充。 */
    val floatingPointerTextFillColorArgb: Int = 0x00000000,
    /** 文本控件边框风格：0 实线 / 1 虚线 / 2 长虚线 / 3 点线。 */
    val floatingPointerTextBorderStyleId: Int = 0,
    /** 文本标识图标里显示的内容（文本或 emoji），默认「A」。 */
    val floatingPointerTextIconText: String = "A",
    /** 文本标识图标的圆形底是否绘制。 */
    val floatingPointerTextIconBackgroundEnabled: Boolean = true,
    /**
     * 自定义取词提示样式（三态颜色 / 边框风格 / 圆角 / 流动）。
     *
     * 关闭时三处消费方（指针、悬浮球、区域取词）一律走旧版写死的默认值——
     * 这不是“仅隐藏界面”，取值点也会忽略下面那些自定义值。
     */
    val floatingPointerHintStyleCustom: Boolean = false,
    /** 普通控件高亮边框颜色（指针滑过任意控件时）。 */
    val floatingPointerHoverBorderColorArgb: Int = 0xFFE53935.toInt(),
    /** 普通控件高亮边框风格：0 实线 / 1 虚线 / 2 长虚线 / 3 点线。 */
    val floatingPointerHoverBorderStyleId: Int = 0,
    /** 普通控件高亮填充颜色；默认全透明。 */
    val floatingPointerHoverFillColorArgb: Int = 0x00000000,
    /** 截图态框选边框颜色（默认沿用原来的黄）。 */
    val floatingPointerCaptureBorderColorArgb: Int = 0xFFFFC107.toInt(),
    /** 截图态框选边框风格：0 实线 / 1 虚线 / 2 长虚线 / 3 点线。 */
    val floatingPointerCaptureBorderStyleId: Int = 0,
    /** 截图态框选填充颜色（默认半透明黄）。 */
    val floatingPointerCaptureFillColorArgb: Int = 0x33FFC107,
    /** 文本态虚线边框是否流动（蚂蚁线）。 */
    val floatingPointerTextBorderFlowEnabled: Boolean = true,
    /** 控件高亮虚线边框是否流动。 */
    val floatingPointerHoverBorderFlowEnabled: Boolean = true,
    /** 截图态虚线边框是否流动。 */
    val floatingPointerCaptureBorderFlowEnabled: Boolean = true,
    /** 文本态虚线流动速度（1–10）。 */
    val floatingPointerTextBorderFlowSpeed: Int = 3,
    /** 控件高亮虚线流动速度（1–10）。 */
    val floatingPointerHoverBorderFlowSpeed: Int = 3,
    /** 截图态虚线流动速度（1–10）。 */
    val floatingPointerCaptureBorderFlowSpeed: Int = 3,
    /** 框选圆角（dp，0 = 直角）。 */
    val floatingPointerTextBorderCornerDp: Int = 0,
    val floatingPointerHoverBorderCornerDp: Int = 0,
    val floatingPointerCaptureBorderCornerDp: Int = 0,
    /** Click ripple diameter in dp (QC default 80dp). */
    val floatingPointerRippleSizeDp: Float = 80f,
    /** Click ripple animation duration in ms (QC default 500). */
    val floatingPointerRippleDurationMs: Int = 500,
    val floatingPointerTrailTypeId: Int = FloatingPointerTrailType.HIGH_DETAIL.id,
    val floatingPointerTrailDurationMs: Int = 150,
    val floatingPointerTrailColorArgb: Int = 0x66FF5252,
    val floatingPointerHideWhenJoystickReleased: Boolean = false,
    /** QC `clickDistanceThreshold`: max tracker travel to still count as click/long-press (dp). */
    val floatingPointerClickDistanceThresholdDp: Float = 6f,
    val floatingPointerJoystickInnerColorArgb: Int = 0x80FFFFFF.toInt(),
    val floatingPointerJoystickOuterColorArgb: Int = 0x80C0C0C0.toInt(),
    val floatingPointerJoystickGradientRadiusFraction: Float = 1f,
    val floatingPointerHideOnOutsideClick: Boolean = true,
    val floatingPointerHideOnQuickSwipe: Boolean = true,
    val floatingPointerHideWhenIdle: Boolean = true,
    val floatingPointerIdleHideDelayMs: Int = 3000,
    /**
     * Continued edge handoff: on finger-up, click at pointer then dismiss the overlay.
     * Does not affect resident joystick tap-to-click.
     *
     * 默认关：新手拖出指针只是想"把指针拿出来用"，松手立刻在指针处点一下并关掉，
     * 看起来就像"什么都没发生"，反而让人以为功能没生效。需要这个手势的人在设置里自己开。
     */
    val floatingPointerReleaseClickAndDismiss: Boolean = false,
    /** 松手在指针处点一下后**保留摇杆**，可继续拖动并循环点击。 */
    val floatingPointerReleaseClickKeepJoystick: Boolean = false,
    /**
     * Continued edge handoff: dwell ~280ms on the pointer to enter element/region pick mode.
     */
    val floatingPointerHoverEnterSelect: Boolean = false,
    /** Action executed when the joystick is long-pressed. Defaults to opening the radial action ring. */
    val floatingPointerJoystickLongPressAction: com.slideindex.app.gesture.GestureAction = GestureAction.OpenFloatingPointerRadialMenu,
    /** Keep the radial action ring visible around the joystick without long-press. */
    val floatingPointerRadialAlwaysVisible: Boolean = false,
    val floatingPointerRadialLongPressMs: Int = 500,
    val floatingPointerRadialOuterDiameterPx: Float = 440f,
    val floatingPointerRadialInnerDiameterPx: Float = 192f,
    val floatingPointerRadialOuterColorArgb: Int = 0xE62B3D4F.toInt(),
    val floatingPointerRadialInnerColorArgb: Int = 0xE61A1A28.toInt(),
    val floatingPointerRadialDividerThicknessPx: Float = 4f,
    val floatingPointerRadialDividerColorArgb: Int = 0x22FFFFFF,
    val floatingPointerRadialIconSizeFraction: Float = 0.85f,
    val floatingPointerRadialIconColorArgb: Int = 0xFFFFFFFF.toInt(),
    val floatingPointerRadialSlotActions: List<com.slideindex.app.gesture.GestureAction> =
        FloatingPointerRadialMenuCodec.defaultSlots(),
    /** QC edge actions: pointer pushed past screen edge triggers configured shortcuts. */
    val floatingPointerEdgeThresholdDp: Float = 30f,
    val floatingPointerEdgePreviewSensitivity: Int = 3,
    val floatingPointerEdgePreviewGlowSize: Int = 4,
    val floatingPointerEdgePreviewShowIcon: Boolean = true,
    val floatingPointerEdgeVisualSizeDp: Float = 0f,
    val floatingPointerEdgeVisualOpacity: Int = 75,
    val floatingPointerEdgeVisualColorArgb: Int = 0xFFFD746C.toInt(),
    val floatingPointerEdgeActionsConfig: FloatingPointerEdgeActionsConfig =
        FloatingPointerEdgeActionsCodec.defaultConfig(),
)

/** 触钮手势「指尖轮盘」：围绕手指圆形分布的快捷图标。 */
data class FingertipRingSettings(
    val slotCount: Int = FingertipRingCodec.DEFAULT_SLOT_COUNT,
    val slotActions: List<com.slideindex.app.gesture.GestureAction> = FingertipRingCodec.defaultSlots(),
    val orbitRadiusPx: Float = FingertipRingCodec.DEFAULT_ORBIT_RADIUS_PX,
    val iconSizePx: Float = FingertipRingCodec.DEFAULT_ICON_SIZE_PX,
)

/** FV 风格常驻悬浮球：外观、取词、滑动阈值与翻译。 */
data class FloatBallSettings(
    /** FV-style persistent float ball; independent from edge-gesture floating pointer. */
    val floatBallEnabled: Boolean = false,
    val floatBallSizeDp: Float = 48f,
    /** Pick cross arm length from center to tip in dp. */
    val floatBallPickCrossArmDp: Float = 7.5f,
    val floatBallOpacity: Float = 0.88f,
    /**
     * 闲置隐身：超过 [floatBallIdleDelayMs] 没有触摸球区后，球改按 [floatBallIdleOpacity] 绘制。
     *
     * 只说"看不见"，不影响命中：隐身期间球窗照常接收单击/滑动/长按。
     */
    val floatBallHideWhenIdle: Boolean = true,
    /** 闲置时停止 GIF 出帧（保留当前帧，触摸后恢复播放）。 */
    val floatBallIdleFreezeGif: Boolean = true,
    /** 闲置隐身生效时球的不透明度（0–1，0 = 完全看不见）。 */
    val floatBallIdleOpacity: Float = 0.38f,
    /** 距最后一次触摸多久算闲置（ms，0 = 松手后立即隐身）。 */
    val floatBallIdleDelayMs: Int = 3000,
    /** Fraction of ball width visible on screen when docked to an edge (0.5–1). */
    val floatBallVisibleFraction: Float = 1f,
    /** CUSTOM mode only: ball center X as fraction of screen width. */
    val floatBallCustomCenterXFraction: Float = 0.92f,
    /** Ball center Y as fraction of screen height (0–1). */
    val floatBallPositionYFraction: Float = 0.55f,
    /** When a11y text pick fails, capture screen region and run on-device OCR. */
    val floatBallOcrFallbackEnabled: Boolean = true,
    /** Selected downloadable OCR model id; empty means OCR fallback is unavailable until a model is installed. */
    val floatBallOcrModelId: String = "",
    /** Last selected local OCR model; kept while cloud OCR is active so switching back can restore it. */
    val floatBallOcrLocalModelId: String = "",
    /** Download OCR models on Wi-Fi only. */
    val ocrDownloadWifiOnly: Boolean = true,
    /** Selected offline STT model pack id; empty uses the default lightweight pack. */
    val sttModelPackId: String = "",
    /**
     * Float-ball pick pointer horizontal speed (0–0.75, higher = faster).
     * Independent from [FloatingPointerSettings.floatingPointerSensitivityFraction].
     */
    val floatBallPointerSpeedFraction: Float = 0.35f,
    /**
     * Float-ball pick pointer vertical speed (0–0.75, higher = faster).
     * Independent from [floatBallPointerSpeedFraction].
     */
    val floatBallPointerSpeedVerticalFraction: Float = 0.35f,
    /**
     * 取词光标「起步加速区」宽度（0–1，占屏幕该轴尺寸的比例；0 = 关闭）。
     *
     * 区内光标至少按 2 倍速移动（见 `FloatingPointerBounds.PICK_ACCEL_GAIN`）：从边缘起手时先把
     * 十字甩到前面，低速档也能在一屏行程内够到对侧；区外回到用户自己的倍率做精调。
     */
    val floatBallPickAccelZoneFraction: Float = 0.5f,
    val floatBallPositionMode: FloatBallPositionMode = FloatBallPositionMode.RIGHT,
    /** Which side shows the ball when [floatBallPositionMode] is [FloatBallPositionMode.BOTH_EDGES]. */
    val floatBallActiveSide: FloatBallSide = FloatBallSide.RIGHT,
    /** Edge line / capture strip height as fraction of screen height. */
    val floatBallLineHeightFraction: Float = 0.08f,
    /**
     * 边缘线触发带宽度（dp）。
     *
     * 以前是「屏宽百分比」（1%–50%），横屏 / 折叠展开时窗口一宽，触发带就成倍变宽，
     * 与球体的 dp 尺寸对不上。改成 dp 后同一设置在竖屏、横屏、展开态下保持同一物理宽度。
     */
    val floatBallLineWidthDp: Float = DEFAULT_LINE_WIDTH_DP,
    val floatBallLineOpacity: Float = 0.9f,
    /** 悬浮球手势 → 动作绑定。 */
    val floatBallGestureActions: Map<FloatBallGestureType, GestureAction> =
        FloatBallGestureCodec.defaultActions(),
    /**
     * 按 App 独立的悬浮球手势：包名 → 该 App 的整套动作绑定。
     *
     * 没有记录的 App 跟随全局 [floatBallGestureActions]；一旦有记录就整份独立、不跟随全局
     * （首次配置时复制当前全局，可在列表里删除以恢复跟随）。
     * 只收动作绑定，位置 / 外观 / 显隐 / 取词面板仍是全局设置。
     */
    val floatBallAppGestureActions: Map<String, Map<FloatBallGestureType, GestureAction>> = emptyMap(),
    /** 悬浮球外观样式。 */
    val floatBallStyleType: FloatBallStyleType = FloatBallStyleType.DEFAULT,
    /** 自定义图片 URI（[floatBallStyleType] 为 CUSTOM_IMAGE 时使用）。 */
    val floatBallCustomImageUri: String = "",
    /**
     * 自定义图片「不处理」开关：开启后球窗口按**原图宽高比**生成，既不居中裁剪、也不套圆形蒙版。
     * 仅 [floatBallStyleType] 为 CUSTOM_IMAGE 时生效；其余样式仍按圆球显示。
     */
    val floatBallCustomImageNoCrop: Boolean = false,
    /**
     * 自定义图片原图宽高比（width / height）。
     *
     * 在「导入图片」时与 [floatBallCustomImageUri] 一起落盘，布局期只需同步读一个 Float，
     * 不必在窗口布局前解码整张图。`0f` 表示未知（旧数据或读取失败）：此时
     * [floatBallCustomImageNoCrop] 退化为正方形窗口 + 完整显示（会留透明边）。
     */
    val floatBallCustomImageAspect: Float = 0f,
    /** 幻灯片图片 URI 列表（[floatBallStyleType] 为 SLIDESHOW 时使用）。 */
    val floatBallSlideshowUris: List<String> = emptyList(),
    /** 幻灯片切换间隔（秒）；1 秒 ~ 7 天，默认 3 秒 = 历史固定值。 */
    val floatBallSlideshowIntervalSeconds: Int = DEFAULT_SLIDESHOW_INTERVAL_SECONDS,
    /** GIF 图片 URI（[floatBallStyleType] 为 GIF 时使用）。 */
    val floatBallGifUri: String = "",
    /** Gap between ball edge and pick crosshair in dp (above / below). */
    val floatBallPickOffsetDp: Float = 48f,
    /** Body text size for pick-result panel in sp. */
    val floatBallPickTextSizeSp: Float = 15f,
    /** Screen-height fraction for smooth above→below pick transition near bottom. */
    val floatBallPickBottomTransitionFraction: Float = 0f,
    /** Pick panel: show text + search by default; image section stays collapsed until the image row is tapped. */
    val floatBallPickTextFirstPanel: Boolean = false,
    /** Pick panel presentation style: INTEGRATED_SCROLL vs TAB_PAGED. */
    val floatBallPickPanelStyle: PickResultPanelStyle = PickResultPanelStyle.TAB_PAGED,
    /** 取词文本工具条来源芯片：胶囊（默认）/ 极简。 */
    val floatBallPickSourceChipStyle: PickResultSourceChipStyle = PickResultSourceChipStyle.PILL,
    /** 取词面板顶部“文本 / 截图”页签：默认胶囊底；开启后只保留图标与文字。 */
    val floatBallPickTabHeaderPlain: Boolean = false,
    /** 无障碍 / OCR 同时可用时的取词来源偏好。 */
    val floatBallPickTextSourcePreference: PickResultTextSourcePreference =
        PickResultTextSourcePreference.AUTO,
    /** 取词面板在屏幕上的落位方式：贴底（默认）、屏幕中间或自定义。 */
    val floatBallPickPanelPlacement: PickResultPanelPlacement = PickResultPanelPlacement.BOTTOM_DOCKED,
    val floatBallPickPanelCustomBottomInsetDp: Float = 0f,
    /** Pick panel: default search grid display state (REMEMBER_LAST, ALWAYS_EXPANDED, ALWAYS_COLLAPSED). */
    val floatBallPickSearchGridDefaultState: PickResultSearchGridDefaultState = PickResultSearchGridDefaultState.REMEMBER_LAST,
    /** Pick panel: last search grid expanded state for REMEMBER_LAST mode. */
    val floatBallPickSearchGridLastExpanded: Boolean = false,
    /** Pick panel: 文本区「点词」进入面板时的默认状态（REMEMBER_LAST / ALWAYS_ON / ALWAYS_OFF）。 */
    val floatBallPickTextModeDefault: PickResultTextModeDefault = PickResultTextModeDefault.REMEMBER_LAST,
    /**
     * Pick panel: 上次退出面板时「点词」的状态，仅 REMEMBER_LAST 生效。
     *
     * 存 overlay 的 `PickResultTextMode` 存储键（见 PickResultTextModeStore）；
     * 空串表示还没有记录过，读取方需回落默认值。
     */
    val floatBallPickTextModeLastMode: String = "",
    /** 点词粒度：分词（可见 chip）或不分词（按字符选、无 chip）。 */
    val floatBallPickWordTapGranularity: PickResultWordTapGranularity =
        PickResultWordTapGranularity.WORD,
    /**
     * 分词时把网址/链接收成一个词块（默认开）。
     *
     * 关掉后链接会按 `:` `/` `.` 等标点拆成小词块，适合只想取链接里某一段的场景；
     * 开着时长按词块仍可拆成单字。只作用于「分词」，「按字」本来就是逐字选。
     */
    val floatBallPickMergeLinks: Boolean = true,
    /** Pick panel: engine used by search-button long-press quick search (null = long press idle). */
    val floatBallPickDefaultSearchEngineId: String? = null,
    /** Pick panel: auto-select all text when the panel opens after word pick or screenshot. */
    val floatBallPickAutoSelectAll: Boolean = false,
    /** Pick panel: tap copy dismisses when on / keeps when off; long-press copy mirrors it. */
    val floatBallPickCopyDismissPanel: Boolean = false,
    /** Pick panel: clear the current selection after a copy that keeps the panel open. */
    val floatBallPickClearSelectionOnCopy: Boolean = false,
    /** Pick panel: when barcode/QR results exist, show the scan result first in the text area. */
    val floatBallPickBarcodeFirst: Boolean = false,
    /** Pick panel: primary copy chip on the left or right of the bottom action bar. */
    val floatBallPickCopyButtonPosition: PickResultCopyButtonPosition = PickResultCopyButtonPosition.LEFT,
    val floatBallPickImageToolbarPosition: PickResultImageToolbarPosition = PickResultImageToolbarPosition.LEFT,
    /** Pick panel: 底栏纯图标模式（文本区 + 图片区一起切换）。开启后两项「位置」设置不再生效。 */
    val floatBallPickIconBarEnabled: Boolean = false,
    /** 文本区底栏按钮顺序（空 = 默认顺序）。 */
    val floatBallPickTextBarOrder: List<String> = emptyList(),
    /** 文本区底栏被隐藏的按钮 id。 */
    val floatBallPickTextBarHidden: Set<String> = emptySet(),
    /** 图片区底栏按钮顺序（空 = 默认顺序）。 */
    val floatBallPickImageBarOrder: List<String> = emptyList(),
    /** 图片区底栏被隐藏的按钮 id。 */
    val floatBallPickImageBarHidden: Set<String> = emptySet(),
    /** Pick panel: enable subtle haptic feedback for copy and word tap drag selection. */
    val floatBallPickHapticEnabled: Boolean = true,
    /**
     * 拖动悬浮球时是否进入取词（红十字光标 + 悬停预览 + 松手弹取词面板）。
     *
     * 关闭后这条拖动只剩"球跟手"，不显示光标/选区、不弹面板；滑动手势与线条换边照旧，
     * 挪球仍走圆环工具栏「移动」。默认开 = 保持历史行为。
     */
    val floatBallDragPickEnabled: Boolean = true,
    /** FV enable_main_icon_paste: drag float ball over an input field and release to paste latest history. */
    val floatBallDragPasteEnabled: Boolean = true,
    /** Bottom pick panel slide-in duration in ms (0 = no animation). */
    val floatBallPickPanelEnterAnimationMs: Int = PickPanelSlideAnimationDefaults.DEFAULT_ENTER_MS,
    /** Bottom pick panel slide-out duration in ms (0 = no animation). */
    val floatBallPickPanelExitAnimationMs: Int = PickPanelSlideAnimationDefaults.DEFAULT_EXIT_MS,
    /** Finger travel before full-screen pointer mode activates. */
    val floatBallPointerSlopDp: Float = 12f,
    /** Hover dwell time before cursor locks start position for text pick or screenshot (ms). */
    val floatBallHoverPauseDelayMs: Int = 400,
    /** 悬浮球/侧边条长按手势的触发时长（ms）。 */
    val floatBallLongPressMs: Int = 500,
    /** Deadzone distance from pause origin to cancel screenshot / enter drag (dp). */
    val floatBallRegionalCancelSlopDp: Float = 16f,
    /** FV down_swipe_short_distance_2：短滑阈值 = percent × 40dp / 100。 */
    val floatBallDownSwipeShortPercent: Float = 200f,
    /** FV side_swipe_short_distance_2：短滑阈值 = percent × 40dp / 100。 */
    val floatBallSideSwipeShortPercent: Float = 320f,
    /** 上滑短滑阈值 = percent × 40dp / 100；超过即为长滑。 */
    val floatBallUpSwipeShortPercent: Float = 256f,
    /**
     * 悬浮球手势打开的浮层（快速启动器 / 圆环启动器）对齐手指**按下**位置。
     *
     * false = 沿用历史行为：对齐手势判定成立时（滑动为松手时）手指所在位置。
     * 只影响悬浮球触发的这两个浮层，边滑手势与其它浮层不受影响。
     */
    val floatBallOverlayAnchorAtTouchDown: Boolean = false,
    /** 悬浮球专属手势振动：判定成立与松手执行时振动（仍受首页「震动」总开关约束）。 */
    val floatBallGestureHapticEnabled: Boolean = true,
    /**
     * 悬浮球手势绑定「返回」时，是否**额外**由我们震一下。
     *
     * 部分机型（如 Flyme）在返回真正生效时系统自己会震一次，这时再震就是"两下"；
     * 关掉只保留系统那一下。系统不给返回震动的机型保持开启即可（默认开）。
     */
    val floatBallBackGestureHapticEnabled: Boolean = true,
    /**
     * 长按悬浮球呼出圆环启动器时，自动选中球正下方的第一个槽位；
     * 松手即启动该槽位，不必先滑过去（默认关，保持「不动松手 = 取消」的旧行为）。
     */
    val floatBallLongPressAutoSelectRingSlot: Boolean = false,
    /** When false, translate opens Google Translate in browser; when true, shows in-app overlay. */
    val floatBallInstantTranslate: Boolean = true,
    val floatBallTranslateEngine: FloatBallTranslateEngine = FloatBallTranslateEngine.GOOGLE,
    /** BCP-47 style target language code, or [TranslateTargetLanguages.FOLLOW_APP] to follow app UI language. */
    val floatBallTranslateTargetLang: String = TranslateTargetLanguages.FOLLOW_APP,
    /** Engine [FloatBallTranslateEngine.LOCAL_APP]: 用户指定的翻译 App 包名；空 = 未选择。 */
    val floatBallTranslateAppPackage: String = "",
    /** Pick-result card transparency while the in-app translate overlay is open (0=opaque, 1=transparent). */
    val floatBallImageSearchPickPanelTransparency: Float = 0.65f,
    /** Save shared long-image OCR results for later re-open from pick settings. */
    val shareImageOcrHistoryEnabled: Boolean = true,
    /**
     * 浮窗里的「分享」是否改用内置分享面板（网格 + 长按钉住 + 直发目标）。
     *
     * 默认关：老行为是弹系统分享面板。开启后从浮窗发起分享不再离开浮层，
     * 也顺带解决"系统面板被自家浮层盖住"的问题（见 `ShareSheetOverlayWindow`）。
     */
    val shareSheetEnabled: Boolean = false,
) {
    companion object {
        /**
         * 自定义图片宽高比的可信区间。
         *
         * 只防"退化的歪图"（1px 宽/高的坏文件、除零与溢出），**不是**限宽策略：
         * 用户明确要求不处理模式下不限制球宽，所以 20:1 的图仍然按 20:1 呈现。
         */
        const val IMAGE_ASPECT_MIN = 0.05f
        const val IMAGE_ASPECT_MAX = 20f

        /** 幻灯片默认切换间隔（秒）。与 FV 一致，默认 10 秒。 */
        const val DEFAULT_SLIDESHOW_INTERVAL_SECONDS = 10

        /** FV 同款固定选项：10 秒 ~ 7 天。 */
        val SLIDESHOW_INTERVAL_OPTIONS_SECONDS: List<Int> = listOf(
            10,
            60,
            3 * 60,
            5 * 60,
            10 * 60,
            30 * 60,
            60 * 60,
            12 * 60 * 60,
            24 * 60 * 60,
            7 * 24 * 60 * 60,
        )

        /** 只接受 FV 选项；旧值/脏值按最接近的选项归一。 */
        fun normalizeSlideshowIntervalSeconds(value: Int): Int =
            SLIDESHOW_INTERVAL_OPTIONS_SECONDS.minByOrNull { option ->
                kotlin.math.abs(option - value)
            } ?: DEFAULT_SLIDESHOW_INTERVAL_SECONDS

        /** 触发带宽度的默认值：与旧默认 4%（在 1080px / density 3 的竖屏上被 24dp 下限顶住）一致。 */
        const val DEFAULT_LINE_WIDTH_DP = 24f
        /** 下限 0 = 该侧线条只显示、不接收触摸。 */
        const val MIN_LINE_WIDTH_DP = 0f
        const val MAX_LINE_WIDTH_DP = 96f

        /**
         * 旧「屏宽百分比」→ dp 的迁移基准（dp）。
         *
         * 用固定常量而不是当前窗口宽度：迁移结果必须与横竖屏 / 折叠展开无关，
         * 否则同一个旧值在展开态会被放大。取普通手机竖屏的典型宽度，保留用户原来的观感。
         */
        const val LEGACY_LINE_WIDTH_REFERENCE_WIDTH_DP = 400f

        /**
         * 老数据迁移下限。
         *
         * 旧实现里 4% 屏宽在普通竖屏上会被 24dp 下限顶住，迁移时沿用这条下限，
         * 避免默认用户升级后触发带反而变窄；新设置允许用户自己调到 0。
         */
        private const val LEGACY_MIN_LINE_WIDTH_DP = DEFAULT_LINE_WIDTH_DP

        /** 把旧的屏宽百分比换算成 dp（带范围夹取），只用于迁移老数据。 */
        fun legacyLineWidthDp(fraction: Float): Float =
            (fraction * LEGACY_LINE_WIDTH_REFERENCE_WIDTH_DP)
                .coerceIn(LEGACY_MIN_LINE_WIDTH_DP, MAX_LINE_WIDTH_DP)
    }
}

/**
 * 「已复制」浮窗位置未设置（没拖动过）的哨兵值。
 *
 * 正常取值域是 x ∈ [-1, 1]（负数 = 右边缘锚定）、y ∈ [0, 1]，所以哨兵放在取值域之外。
 */
const val CLIPBOARD_OVERLAY_POS_UNSET = -9f

/** 剪贴板监听、历史浮标、输入浮窗与暂存面板。 */
data class ClipboardSettings(
    /** Background clipboard monitoring via Shizuku/Root privileged listener. */
    val clipboardBackgroundMonitoring: Boolean = true,
    val clipboardBackgroundMonitoringMode: ClipboardMonitoringMode = ClipboardMonitoringMode.FOLLOW_PRIVILEGE,
    /** 提权通道（UI 主选项）：跟随全局特权 / Shizuku / Root / LSPosed / 标准。 */
    val clipboardMonitoringChannel: ClipboardMonitoringChannel = ClipboardMonitoringChannel.FOLLOW_PRIVILEGE,
    /** 采集方式（UI 次选项）：隐藏 API / 系统日志。 */
    val clipboardMonitoringCapture: ClipboardMonitoringCapture = ClipboardMonitoringCapture.LOGCAT,
    /**
     * LSPosed 模式的白名单：这些包会被系统当作默认输入法放行，可在后台直接读剪贴板。
     * 默认含本应用自身，用户可在设置里移除或添加其它应用。
     */
    val clipboardLsposedWhitelist: Set<String> = setOf(CLIPBOARD_LSPOSED_SELF_PACKAGE),
    /** Show AOSP-style clipboard preview overlay when a copy is captured. */
    val clipboardOverlayEnabled: Boolean = false,
    /** Uniform overlay scale, in percent (50–100). */
    val clipboardOverlayScalePercent: Int = ClipboardOverlayScale.DEFAULT_PERCENT,
    /**
     * 「已复制」浮窗位置：可移动范围内的归一化比例（0..1）；[CLIPBOARD_OVERLAY_POS_UNSET] = 没拖过，用默认左下角。
     * 横竖屏各一套，转屏不会跑到屏幕外。
     */
    val clipboardOverlayPosXFraction: Float = CLIPBOARD_OVERLAY_POS_UNSET,
    val clipboardOverlayPosYFraction: Float = CLIPBOARD_OVERLAY_POS_UNSET,
    val clipboardOverlayLandscapePosXFraction: Float = CLIPBOARD_OVERLAY_POS_UNSET,
    val clipboardOverlayLandscapePosYFraction: Float = CLIPBOARD_OVERLAY_POS_UNSET,
    /** 「已复制」浮窗改用悬浮窗面板毛玻璃材质（跟随全局「面板毛玻璃」总开关）。 */
    val clipboardOverlayGlassEnabled: Boolean = false,
    /**
     * 剪贴板链接悬浮胶囊：后台监听到链接时在屏幕边缘弹出「在 X 中打开」。
     *
     * 默认开：它是链接类复制的主反馈；与默认关闭的「已复制」预览浮窗互不取代。
     */
    val clipboardLinkCapsuleEnabled: Boolean = true,
    /** 胶囊与配套的实时活动通知无操作时自动收起/撤回的时长（秒，2–30）。 */
    val clipboardLinkCapsuleAutoDismissSeconds: Int =
        ClipboardLinkCapsuleLimits.AUTO_DISMISS_DEFAULT_SECONDS,
    /** 多链接时纵向阵列最多展示几条具体链接（1–10）；超出部分收进末尾的汇总胶囊。 */
    val clipboardLinkCapsuleMaxItems: Int = ClipboardLinkCapsuleLimits.MAX_ITEMS_DEFAULT,
    /** 点击胶囊外的屏幕区域是否立即收起（关掉后只能等倒计时或手动划走）。 */
    val clipboardLinkCapsuleDismissOnTouchOutside: Boolean = true,
    /** 停靠边：[ClipboardLinkCapsuleLimits.EDGE_LEFT] / [ClipboardLinkCapsuleLimits.EDGE_RIGHT]。 */
    val clipboardLinkCapsuleEdge: String = ClipboardLinkCapsuleLimits.EDGE_DEFAULT,
    /** 停靠纵向比例（胶囊中心占屏幕高度，0..1）；拖动松手后写回。 */
    val clipboardLinkCapsuleYRatio: Float = ClipboardLinkCapsuleLimits.Y_RATIO_DEFAULT,
    /** 弹胶囊时是否同时发状态栏「实时活动」通知。 */
    val clipboardLinkCapsuleNotifyEnabled: Boolean = true,
    /** 胶囊高度（dp，32–56）；图标、字号、内边距按基准 40dp 等比缩放。 */
    val clipboardLinkCapsuleSizeDp: Float = ClipboardLinkCapsuleLimits.SIZE_DEFAULT_DP,
    /** 多链接阵列的纵向间距（dp，0–24）。 */
    val clipboardLinkCapsuleSpacingDp: Float = ClipboardLinkCapsuleLimits.SPACING_DEFAULT_DP,
    /** 胶囊显示样式，见 [ClipboardLinkCapsuleLimits.DISPLAY_SENTENCE]。 */
    val clipboardLinkCapsuleDisplayStyle: String = ClipboardLinkCapsuleLimits.DISPLAY_SENTENCE,
    /** 未命中任何分发规则时是否直接收起胶囊（false = 显示「手动选择」）。 */
    val clipboardLinkCapsuleHideWhenUnmatched: Boolean = false,
    /** Monitor MediaStore for system/third-party screenshots and add to clipboard history. */
    val clipboardScreenshotMonitoring: Boolean = false,
    /** Max clipboard history entries; [ClipboardHistoryCapacity.UNLIMITED] means no limit. */
    val clipboardHistoryMaxEntries: Int = 100,
    /** Persistent edge handle showing clipboard history overlay. */
    val clipboardHistoryFloatEnabled: Boolean = false,
    /** When true, the history float handle is shown in landscape orientation. */
    val clipboardHistoryFloatEnabledLandscape: Boolean = false,
    /** When true, the history float handle cannot be dragged vertically. */
    val clipboardHistoryFloatLockPosition: Boolean = true,
    /** Which screen edge the history float handle sticks to (dragging it across the middle switches sides). */
    val clipboardHistoryFloatHandleSide: HistoryFloatHandleSide = HistoryFloatHandleSide.DEFAULT,
    /** Saved handle top offset in px for portrait; [HistoryFloatHandlePosition.UNSET_POSITION] = default. */
    val clipboardHistoryFloatHandleYPortrait: Int = HistoryFloatHandlePosition.UNSET_POSITION,
    /** Saved handle top offset in px for landscape; [HistoryFloatHandlePosition.UNSET_POSITION] = default. */
    val clipboardHistoryFloatHandleYLandscape: Int = HistoryFloatHandlePosition.UNSET_POSITION,
    /** 贴边把手视觉粗细（dp），见 [HistoryFloatHandleAppearance]。 */
    val clipboardHistoryFloatHandleWidthDp: Float = HistoryFloatHandleAppearance.DEFAULT_WIDTH_DP,
    /** 贴边把手视觉长度（dp）。 */
    val clipboardHistoryFloatHandleHeightDp: Float = HistoryFloatHandleAppearance.DEFAULT_HEIGHT_DP,
    /** 贴边把手静止态不透明度（0..1）。 */
    val clipboardHistoryFloatHandleAlpha: Float = HistoryFloatHandleAppearance.DEFAULT_ALPHA,
    /** When true, show a chip above the keyboard before expanding the full window. */
    val clipboardFloatShowChip: Boolean = true,
    /**
     * 键盘弹出时自动显示内置剪贴板组件浮窗（旧剪贴板浮窗已下线）。
     * 默认 false：需要用户显式打开后才会跟随键盘自动出现。
     */
    val clipboardImeAutoShow: Boolean = false,
    /** When true, the chip follows the keyboard top edge instead of a saved position. */
    val clipboardFloatChipFollowIme: Boolean = true,
    val clipboardFloatChipX: Int = ClipboardFloatWindowMetrics.UNSET_POSITION,
    val clipboardFloatChipY: Int = ClipboardFloatWindowMetrics.UNSET_POSITION,
    /** 列表样式（单行 / 多行卡片 / 多行列表），见 [ClipboardFloatListStyle]；未设置时为单行。 */
    val clipboardFloatListStyleId: Int = ClipboardFloatListStyle.SINGLE_LINE.id,
    /** 「最新记录放在底部」：倒序渲染（默认开）。 */
    val clipboardFloatNewestAtBottom: Boolean = true,
    /** 「类型栏放在底部」：分类 tab 行移到卡片最底部（默认关）。 */
    val clipboardFloatTabsAtBottom: Boolean = false,
    /** 单击条目动作（存储值，见 [ClipboardFloatEntryClickAction]）；默认菜单 = 上游现状。 */
    val clipboardFloatEntryClickAction: String = ClipboardFloatEntryClickAction.MENU.storageValue,
    val clipboardFloatPortraitGeometry: ClipboardFloatOrientationGeometry = ClipboardFloatOrientationGeometry(),
    val clipboardFloatLandscapeGeometry: ClipboardFloatOrientationGeometry = ClipboardFloatOrientationGeometry(),
    /** @deprecated Use [clipboardFloatPortraitGeometry]; kept for legacy readers. */
    val clipboardFloatPanelWidthDp: Int = ClipboardFloatWindowMetrics.DEFAULT_WIDTH_DP,
    /** @deprecated Use [clipboardFloatPortraitGeometry]. */
    val clipboardFloatPanelHeightDp: Int = ClipboardFloatWindowMetrics.DEFAULT_HEIGHT_DP,
    /** @deprecated Use [clipboardFloatPortraitGeometry]. */
    val clipboardFloatPanelX: Int = ClipboardFloatWindowMetrics.UNSET_POSITION,
    /** @deprecated Use [clipboardFloatPortraitGeometry]. */
    val clipboardFloatPanelY: Int = ClipboardFloatWindowMetrics.UNSET_POSITION,
    val clipboardFloatBlockedPackages: Set<String> = emptySet(),
    /** When true: scan targets / multi-field picker / rect paste; when false: paste into focused field only. */
    val clipboardPasteFvStyleEnabled: Boolean = false,
    val clipboardFloatPasteSuccessCount: Int = 0,
    val clipboardFloatPasteFailCount: Int = 0,
    val clipboardFloatAutoDimWhenUnfocused: Boolean = false,
    val clipboardFloatAutoCloseSeconds: Int = 0,
    /**
     * 从贴边指示条打开收纳面板时先显示哪个页签。
     * 默认 [StashPanelHandleOpenTab.CLIPBOARD] = 加这条设置之前的历史行为（点指示条一直开剪贴板）。
     */
    val stashPanelHandleOpenTab: StashPanelHandleOpenTab = StashPanelHandleOpenTab.CLIPBOARD,
    /** 侧拉面板宽度档位，见 [StashPanelWidthMode]。默认保持设计稿规格。 */
    val stashPanelWidthMode: StashPanelWidthMode = StashPanelWidthMode.STANDARD,
    /** 收纳面板高度档位；默认满屏。 */
    val stashPanelHeightMode: StashPanelHeightMode = StashPanelHeightMode.FULL,
    /** 侧拉面板用户直接拖拽的自定义宽度比例。 */
    val stashPanelCustomWidthFraction: Float? = null,
    /** 侧拉面板自定义高度比例（0.4..1.0）；null = 用档位。 */
    val stashPanelCustomHeightFraction: Float? = null,
)

/** 搜索面板与搜索引擎。 */
data class SearchPanelSettings(
    /** Configured text/image search engines for pick panel. */
    val searchEngines: List<SearchEngineConfig> = emptyList(),
    val searchEngineGridColumns: Int = 5,
    val searchEngineGridRows: Int = 2,
    val searchEngineShowLabels: Boolean = true,
    /** 应用图标裁切形状规范；默认跟随全局。 */
    val iconShape: PanelIconShape = PanelIconShape.FOLLOW_GLOBAL,
    /** 引擎区图标的裁切形状；默认跟随全局。 */
    val searchEngineIconShape: SearchEngineIconShape = SearchEngineIconShape.FOLLOW_GLOBAL,
    val searchPanelDefaultEngineId: String? = null,
    val searchPanelInputBehavior: SearchPanelInputBehavior = SearchPanelInputBehavior.KEEP,
    val searchPanelEnterAction: SearchPanelEnterAction = SearchPanelEnterAction.SEARCH_ENGINE,

    /** 全选搜索框文本时弹出编辑胶囊（复制/剪切/粘贴/全选）。 */
    val searchPanelSelectAllToolbar: Boolean = true,

    /** 搜索面板是否显示底部搜索引擎区。 */
    val searchPanelShowEngines: Boolean = true,
    val searchPanelContactSearchEnabled: Boolean = true,
    val searchPanelFileSearchEnabled: Boolean = true,
    val searchPanelAppSearchEnabled: Boolean = true,
    val searchPanelSettingsSearchEnabled: Boolean = true,
    /** 应用快捷方式（清单 android.app.shortcuts）搜索。 */
    val searchPanelShortcutSearchEnabled: Boolean = true,
    val searchPanelLibrarySearchEnabled: Boolean = true,
    val searchPanelLibraryDisplayStyle: SearchPanelAppDisplayStyle = SearchPanelAppDisplayStyle.ICONS,
    /** 剪贴板历史内容搜索。 */
    val searchPanelClipboardSearchEnabled: Boolean = true,
    /** Enum names of enabled file types; empty means all. */
    val searchPanelFileTypesEnabled: Set<String> = emptySet(),
    val searchPanelFileShowFolders: Boolean = false,
    val searchPanelFileShowSystemFiles: Boolean = false,
    val searchPanelFilePreviewsEnabled: Boolean = true,
    val searchPanelFileFolderWhitelist: Set<String> = emptySet(),
    val searchPanelFileFolderBlacklist: Set<String> = emptySet(),
    val searchPanelBarPosition: SearchPanelBarPosition = SearchPanelBarPosition.TOP,
    /** 搜索面板横向跟随触发侧（默认关）。 */
    val searchPanelFollowTriggerSide: Boolean = false,
    val searchPanelListOrder: SearchPanelListOrder = SearchPanelListOrder.TOP_DOWN,
    val searchPanelAppDisplayStyle: SearchPanelAppDisplayStyle = SearchPanelAppDisplayStyle.ICONS,
    val searchPanelCalculatorEnabled: Boolean = true,
    val searchPanelBackgroundStyle: Int = SearchPanelBackgroundStyle.DEFAULT,
    val searchPanelBlurRadiusDp: Int = AppSettings.SEARCH_PANEL_BLUR_RADIUS_DEFAULT_DP,
    val searchPanelDimPercent: Int = AppSettings.SEARCH_PANEL_DIM_DEFAULT_PERCENT,
    val searchPanelWebSuggestionsEnabled: Boolean = true,
    val searchPanelWebSuggestionsCount: Int = 5,
    val searchPanelHistoryMaxEntries: Int = SearchPanelHistoryCapacity.DEFAULT,
    /** 搜索面板与圆环启动器手写共用的名称匹配特性。 */
    val searchMatchFeature: SearchMatchFeature = SearchMatchFeature.FOLLOW_APP,
    val searchPanelSectionAliases: SearchPanelSectionAliasSettings = SearchPanelSectionAliasSettings(),
    val aggregatedImageSearchEngines: List<AggregatedImageSearchEngineConfig> =
        AppSettings.defaultAggregatedImageSearchEngines(),
    /** 搜图面板的引擎区是否显示合成的「聚合搜图」入口。 */
    val searchPanelShowAggregatedImageEntry: Boolean = true,
    /**
     * 搜索框为空时，把引擎区换成一行「固定应用」（快速启动用途）。
     *
     * 默认关：这是新增的可选呈现方式，不能改变老用户打开面板的第一眼。
     */
    val searchPanelPinnedAppsEnabled: Boolean = false,
    /**
     * 固定应用目标键，顺序即显示顺序：`包名` 或 `包名\u0002userId`。
     * 解析不出来的条目（已卸载 / 被隐藏）在面板侧过滤。
     */
    val searchPanelPinnedApps: List<String> = emptyList(),
)

/** 自由小窗模式与尺寸。 */
data class FreeWindowSettings(
    val freeWindowEnabled: Boolean = false,
    val freeWindowModeId: Int = FreeWindowMode.detectDefault().id,
    /**
     * 跟随触发位置：小窗水平贴到本次手势/轮盘触发的那一侧、竖直以触发高度居中。
     * 拿不到触发信息（或已过期）时仍用上面的固定坐标。
     */
    val freeWindowFollowTriggerSide: Boolean = false,
    /** 已有小窗时先恢复全屏，再把当前前台转小窗；内置动作详情页统一设置。 */
    val freeWindowSwapExisting: Boolean = false,

    // 竖屏预置 (dp 体系，对齐 GestureEVO 默认尺寸与边距)
    val freeWindowWidthDp: Int = 230,
    val freeWindowHeightDp: Int = 380,
    val freeWindowLeftDp: Int = 70,
    val freeWindowTopDp: Int = 250,
    val freeWindowEdgeMarginDp: Int = 70,

    // 横屏预置 (dp 体系，与竖屏完全独立)
    val freeWindowLandWidthDp: Int = 200,
    val freeWindowLandHeightDp: Int = 300,
    val freeWindowLandLeftDp: Int = 550,
    val freeWindowLandTopDp: Int = 30,
    val freeWindowLandEdgeMarginDp: Int = 90,

    // 存量百分比字段（保留供向后兼容）
    val freeWindowWidthFraction: Float = 0.8f,
    val freeWindowHeightFraction: Float = 0.55f,
    val freeWindowLeftFraction: Float = 0.1f,
    val freeWindowTopFraction: Float = 0.15f,
    val freeWindowLandWidthFraction: Float = 0.68f,
    val freeWindowLandHeightFraction: Float = 0.4f,
    val freeWindowLandLeftFraction: Float = 0.16f,
    val freeWindowLandTopFraction: Float = 0.05f,
)

/** 小部件面板尺寸、模糊与页面。 */
data class WidgetPanelSettings(
    val widgetPanelPages: List<com.slideindex.app.widget.WidgetPanelPage> = emptyList(),
    val widgetPanelWidthFraction: Float = 0.8f,
    val widgetPanelHeightFraction: Float = 0.55f,
    val widgetPanelTopFraction: Float = 0.15f,
    val widgetPanelBlurEnabled: Boolean = true,
    /** 是否跟随「悬浮窗材质」；关掉后面板外观完全用自己的模糊/透明度设置。 */
    val widgetPanelFollowGlobalMaterial: Boolean = true,
    val widgetPanelBlurRadiusDp: Int = AppSettings.WIDGET_PANEL_BLUR_RADIUS_DEFAULT_DP,
    /** 面板自己的暗色遮罩浓度（0–60）；仅在关掉「跟随全局材质」后生效。 */
    val widgetPanelDimPercent: Int = AppSettings.WIDGET_PANEL_DIM_DEFAULT_PERCENT,
    /** 图标裁切形状规范；默认跟随全局。 */
    val widgetPanelIconShape: PanelIconShape = PanelIconShape.FOLLOW_GLOBAL,
    /** 点击小组件后收起面板的策略：0=仅外部 Activity，1=总是，2=从不。 */
    val widgetPanelCloseOnClickMode: Int = 0,
    /**
     * 是否在应用/快捷方式/动作图标下方显示名称。
     *
     * 关掉后只显示图标、图标垂直居中；名称仍用于无障碍朗读与点击命中区域。
     * 开着时如果格子小到放不下（图标压缩到下限仍然越界），也会自动只画图标，
     * 避免文字被下一行图标裁掉。
     */
    val widgetPanelShowLabels: Boolean = true,
)

/** 验证码提取与自动填充规则。 */
data class OtpSettings(
    val otpCopyToClipboard: Boolean = false,
    val otpKeywordsRegex: String = com.slideindex.app.otp.OtpKeywords.DEFAULT_KEYWORDS_REGEX,
    val otpUserMatchRules: List<com.slideindex.app.otp.OtpMatchRule> = emptyList(),
    val otpDisabledOfficialRuleIds: Set<String> = emptySet(),
    val otpAutoInputEnabled: Boolean = false,
    val otpAutoConfirmEnabled: Boolean = false,
    val otpAutoInputDelayMs: Int = 0,
    val otpAutoInputIntervalMs: Int = 0,
    val otpLsposedSmsCaptureEnabled: Boolean = false,
    val otpLsposedSystemInjectEnabled: Boolean = true,
    val otpCodeNotificationEnabled: Boolean = false,
    val otpCodeNotificationRetentionSeconds: Int = com.slideindex.app.otp.OtpCodeAlertPolicy.DEFAULT_RETENTION_SECONDS,
    val otpShowCodeToast: Boolean = false,
    val otpSmsBlacklist: com.slideindex.app.otp.SmsBlacklistRuleSet =
        com.slideindex.app.otp.SmsBlacklistRuleSet.DISABLED,
    val otpBlockCodeSmsEnabled: Boolean = false,
    val otpMarkSmsReadEnabled: Boolean = false,
    val otpDeleteSmsAfterExtractEnabled: Boolean = false,
    val otpRecordCodeEnabled: Boolean = true,
    val otpRecordPlainSmsEnabled: Boolean = false,
    val otpRecordAppNotifyEnabled: Boolean = true,
    val otpRecordCodeLimit: Int = com.slideindex.app.otp.OtpRecordLimits.DEFAULT,
    val otpRecordPlainSmsLimit: Int = com.slideindex.app.otp.OtpRecordLimits.DEFAULT,
    val otpRecordAppNotifyLimit: Int = com.slideindex.app.otp.OtpRecordLimits.DEFAULT,
    /** 这些应用的验证码不处理（既不提取也不自动填充）。 */
    val otpBlockedPackages: Set<String> = emptySet(),
)

/**
 * 全局悬浮窗外观：所有浮层窗口与面板的模糊总开关。
 *
 * 只管"窗口跨窗模糊"与"面板内 backdrop"两条路，**不含**壁纸/截图模糊
 * （那条链路已于 2026-11-25 的材质重构移除）。关闭后各处一律降级为实色底，
 * 不允许只剩半透明 tint。
 */
data class OverlayBlurSettings(
    /** 悬浮窗模糊总开关；关闭时全部降级为实色底。 */
    val overlayBlurEnabled: Boolean = true,
    /** 浮窗阴影总开关；关闭时浮窗（含内部投影）不再绘制投影。 */
    val overlayShadowEnabled: Boolean = true,
    /** 全局悬浮窗背景模糊半径（dp）；默认 40dp，区间 0..100。 */
    val overlayBlurRadiusDp: Int = 40,
    /** 全局悬浮窗面板不透明度百分比（%）；默认 61%，区间 0..100。 */
    val overlayOpacityPercent: Int = 61,
    /** 全局悬浮窗卡片圆角（dp）；默认 18dp，区间 12..28。 */
    val overlayCornerRadiusDp: Int = 18,
    /** 全局悬浮窗微光反光强度百分比（%）；默认 0%，区间 0..100。 */
    val overlayBorderShimmerPercent: Int = 0,
    /** 高级光影独立微调总开关；开启后接管主滑块，由独立 3 维参数控制。默认开。 */
    val overlayAdvancedShimmerEnabled: Boolean = true,
    /** 外缘高光细边百分比（%）；默认 100%，区间 0..100。 */
    val overlayBorderHighlightPercent: Int = 100,
    /** 角落定向聚光百分比（%）；默认 30%，区间 0..100。 */
    val overlayRadialGlossPercent: Int = 30,
    /** 顶部垂直微光百分比（%）；默认 0%，区间 0..100。 */
    val overlayVerticalGlossPercent: Int = 0,
    /** 轮盘与圆环全屏背景虚化总开关；开启时在圆环/边角呼出时全屏高斯模糊，关闭时仅暗化背景。默认开。 */
    val backdropBlurEnabled: Boolean = true,
    /** 全屏背景模糊半径（dp）；默认 80dp，区间 0..100。 */
    val backdropBlurRadiusDp: Int = 80,
    /** 全屏背景暗化百分比（%）；默认 15%，区间 0..100。 */
    val backdropDimPercent: Int = 15,
    /** 搜索面板模糊模式：0=关闭, 1=仅背景, 2=仅面板。默认仅背景(1)。 */
    val searchPanelBlurModeId: Int = OverlayBlurMode.BACKDROP_ONLY.id,
    /** 扩展面板模糊模式：0=关闭, 1=仅背景, 2=仅面板。默认仅背景(1)。 */
    val expandPanelBlurModeId: Int = OverlayBlurMode.BACKDROP_ONLY.id,
    /** 扩展面板垂直位置：默认贴底，开启后居中（按键盘上方可用区域居中）。 */
    val expandPanelCentered: Boolean = false,
    /** 扩展面板底部边距（dp，0=贴底，仅非居中时生效）。 */
    val expandPanelBottomMarginDp: Int = 0,
    /** 全局开关动作左上角状态小圆点（默认关；开=绿，关=橙红）。 */
    val showToggleStateDots: Boolean = false,
    /** 开关动作触发后在底部显示状态提示（默认开）。 */
    val showToggleStateToast: Boolean = true,
    /** 分词浮层模糊模式：0=关闭, 1=仅背景, 2=仅面板。默认关闭(0)。 */
    val pickResultBlurModeId: Int = OverlayBlurMode.DISABLED.id,
    /** 小组件面板模糊模式：0=关闭, 1=仅背景, 2=仅面板。默认仅背景(1)。 */
    val widgetPanelBlurModeId: Int = OverlayBlurMode.BACKDROP_ONLY.id,
    /**
     * 侧边面板（暂存/剪贴板）模糊模式：0=关闭, 1=仅背景, 2=仅面板, 3=全部。
     *
     * 默认仅面板(2)：自绘磨砂只糊面板那块，不动整屏。老用户升级后因为从未写过这个 key，
     * 读到的就是默认值 → 自动开（面板不再透明）。
     */
    val stashPanelBlurModeId: Int = OverlayBlurMode.PANEL_ONLY.id,
)

/**
 * 全局拖拽流转栏（Drag & Drop Flow Bar）设置。
 */
data class DragDropFlowSettings(
    /** 全局拖拽流转总开关。 */
    val dragDropFlowEnabled: Boolean = false,
    /** 流转栏出现位置（底边横向 / 左侧纵向 / 右侧纵向）。 */
    val dragDropFlowPositionId: Int = DragDropFlowPosition.BOTTOM.id,
    /** 环形罗盘底板：分格（默认）/ 整块圆盘。 */
    val dragDropFlowRingPlateStyle: RingPlateStyle = RingPlateStyle.SEPARATE,
    /** 罗盘最多圈数：默认 1；只有上一圈满了才会真正创建下一圈。 */
    val dragDropFlowRingCount: Int = 1,
    /** 各圈容量（第一圈最里）：调大后该圈按设定个数均匀分布。 */
    val dragDropFlowRing1Capacity: Int = 8,
    val dragDropFlowRing2Capacity: Int = 8,
    val dragDropFlowRing3Capacity: Int = 10,
    /** 内置操作图标配色（ARGB，0 = 跟随主题）。 */
    val dragDropFlowActionTint: Long = 0L,
    /** 底栏拉杆：轴向尺寸（长度，dp）。 */
    val dragDropFlowHandleLengthDp: Float = 64f,
    /** 底栏拉杆：轴向偏移（dp，正数向右）。 */
    val dragDropFlowHandleOffsetDp: Float = 0f,
    /** 底栏抬升后网格每行的个数（2–15）。 */
    val dragDropFlowGridColumns: Int = 5,
    /** 侧栏展开时的列数上限（2–8）。 */
    val dragDropFlowMaxColumns: Int = 4,
    /** 自适应位置：拖动过程中是否持续跟踪最近的一条边（换边就换面板）。 */
    val dragDropFlowAutoTrack: Boolean = false,
    /** 面板内引擎格子的入场动画（false = 关闭）。 */
    val dragDropFlowItemAnimation: Boolean = true,
    /** 自适应：过渡区（两条边的分界带内不显示任何流转栏）。 */
    val dragDropFlowTransitionZone: Boolean = true,
    /** 自适应：切边过渡时长（ms），默认 300。 */
    val dragDropFlowTransitionMs: Int = 300,
    /** 底栏是否默认展开成网格。 */
    val dragDropFlowExpandByDefault: Boolean = false,
    /** 流转栏图标下方是否显示文字标签。 */
    val dragDropFlowShowLabels: Boolean = true,
    /** 环形罗盘圆心：屏幕中心（默认）/ 跟随触点。 */
    val dragDropFlowRingAnchorMode: RingAnchorMode = RingAnchorMode.CENTER,
    /** 圆心的竖直偏移（dp）。 */
    val dragDropFlowRingOffsetYDp: Float = 0f,
    /** 环形罗盘半径（dp），默认沿用旧版固定的 132dp。 */
    val dragDropFlowRingRadiusDp: Float = DragDropFlowRingLimits.DEFAULT_RADIUS_DP,
    /** 图标大小（dp，图标方块边长）。底板、命中环带都按它等比缩放。 */
    val dragDropFlowRingIconSizeDp: Float = 44f,
    /** 拖拽至引擎或取消时是否震动。 */
    val dragDropFlowHapticEnabled: Boolean = true,
    /**
     * 内置动作（分词 / 复制 / 搜索 / 翻译 / 分享 / 钉住）是否直接平铺在流转栏上。
     *
     * 开着时收起态就是「动作 + 用户目标」，没有再收进「操作」枢纽的一层；
     * 关掉则回到「枢纽 + 用户目标」，动作要压住枢纽 400ms 才展开。
     * 文件拖拽没有动作菜单，不受这个开关影响。
     */
    val dragDropFlowActionsInline: Boolean = true,
    /** 全局长按触摸监听强行拖拽（需要 Shizuku 或 Root 特权）。 */
    val dragDropFlowGlobalPressEnabled: Boolean = false,
    /** 全局长按确认阈值（毫秒）。 */
    val dragDropFlowGlobalPressTimeoutMs: Int = 450,
    /** 全局长按触发时是否轻微震动反馈。 */
    val dragDropFlowGlobalPressVibrate: Boolean = true,
    /** 全局长按超时后直接开始识别并展开流转栏（无需手指移动）。与 [dragDropFlowGlobalPressReleasePick] 互斥。 */
    val dragDropFlowGlobalPressImmediate: Boolean = false,
    /**
     * 全局长按就绪后松手（不移动）直接打开取词分词；长按后拖动仍进入流转栏。
     *
     * 开启时会自动关闭 [dragDropFlowGlobalPressImmediate]：两者分别占用「原地长按」的
     * 松手与超时两个判定点，同时开着会在按住期间直接进入拖拽，松手取词就永远轮不到。
     */
    val dragDropFlowGlobalPressReleasePick: Boolean = false,
    /** 提前读取应用长按文字。 */
    val dragDropFlowGlobalPressEarlyText: Boolean = false,
    /** 全局长按拖放白名单应用（空表示全部应用）。 */
    val dragDropFlowGlobalPressWhitelist: String = "",
    /**
     * 拖拽流转栏里「文字」这一类目标。
     *
     * 存的是从搜索引擎卡片拖进来的**独立副本**：改原引擎不联动、删原引擎也不影响这里。
     * 空列表 = 拖文字时只剩翻译 / 复制 / 分享三个内置动作。
     */
    val dragFlowTextEngines: List<SearchEngineConfig> = emptyList(),
    /**
     * 流转栏内置动作的展示顺序（action id 列表）。
     *
     * 空 = 代码里的默认顺序。用户在「流转栏预览」里上移/下移后写入；排序只影响显示，
     * 不影响动作本身。
     */
    val dragDropFlowActionOrder: List<String> = emptyList(),
)
