package com.slideindex.app.ui.navigation

import top.yukonga.miuix.kmp.nav.core.NavKey
import com.slideindex.app.ui.MainBottomNavDestination
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppNavKey : NavKey {
    // Home tab
    @Serializable data object HomeMain : AppNavKey
    @Serializable data object HomeInteractionAppearance : AppNavKey
    @Serializable data object HomeInterfaceTheme : AppNavKey
    @Serializable data object HomeOverlayMaterial : AppNavKey
    @Serializable data object HomeOverlayAdvancedShimmer : AppNavKey
    @Serializable data object HomeHapticSettings : AppNavKey
    @Serializable data object HomeBackgroundPermissions : AppNavKey
    @Serializable data object HomeLayout : AppNavKey
    @Serializable data object HomeIndexCustomization : AppNavKey
    @Serializable data class HomeIndexCustomizationPickAction(val editingItemId: String? = null) : AppNavKey
    @Serializable data object HomeIndexCustomizationPickShortcut : AppNavKey
    @Serializable data object HomeIndexCustomizationPickApp : AppNavKey
    @Serializable data object HomeHiddenApps : AppNavKey
    @Serializable data object HomePreviousAppBlacklist : AppNavKey
    @Serializable data object HomePreviousAppBlacklistPick : AppNavKey

    /** 启动器空槽自动填充黑名单（角轮/圆环共用）。 */
    @Serializable data object LauncherAutoFillBlacklist : AppNavKey
    @Serializable data object LauncherAutoFillBlacklistPick : AppNavKey
    @Serializable data object HomeExcludedApps : AppNavKey
    @Serializable data object HomeExcludedAppsPick : AppNavKey
    @Serializable data object HomeFreeWindow : AppNavKey
    @Serializable data object HomeFreeWindowLaunchPolicy : AppNavKey
    @Serializable data object HomeFreeWindowMode : AppNavKey
    /**
     * 侧滑触钮集合与档内触钮集合的路由。
     *
     * [profileId]：null = 正在编**全局**（既有调用点一行都不用改）；非 null = 正在编「按应用分档」
     * 里的某个档位（issue #26 v2）。两种作用域共用同一批页面与同一套读写逻辑，只是读的来源
     * （全局设置 / `materializeGestureProfile`）与写的目的地（全局仓库 / 该档整片快照）不同。
     */
    @Serializable data object HomeTriggerCollection : AppNavKey
    @Serializable data object HomeTriggerCollectionLandscape : AppNavKey
    @Serializable data class HomeSideGestures(
        val side: String,
        val handleId: String,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGesturesDefaultMode(
        val side: String,
        val handleId: String,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotConfig(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotActionPick(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotMyShortcuts(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotPresetShortcuts(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotPickApp(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotPickActivity(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val packageName: String,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotModePick(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotQuickLauncherPanel(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val panelId: String = "",
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotShellCommand(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val initialCommand: String = "",
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureFingertipRing(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureFingertipRingSlotActionPick(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val slotIndex: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureFingertipRingShellCommand(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val slotIndex: Int,
        val initialCommand: String = "",
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureFingertipRingSwipeConfig(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val slotIndex: Int,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGestureSlotSimulateKeyEvent(
        val side: String,
        val handleId: String,
        val triggerId: Int,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGesturesAppearance(
        val side: String,
        val handleId: String,
        val profileId: String? = null,
    ) : AppNavKey
    @Serializable data class HomeSideGesturesDesign(
        val side: String,
        val handleId: String,
        val profileId: String? = null,
    ) : AppNavKey

    // 侧滑手势「按应用分档」（issue #26 v2）：档管理页 / 档内触钮集合页 / 档内绑定应用。
    // 档内更深的路由见上面那批带 profileId 的触钮 key（页面完全复用全局那套）。
    @Serializable data object HomeGestureAppProfiles : AppNavKey
    @Serializable data class HomeGestureAppProfileDetail(val profileId: String) : AppNavKey
    @Serializable data class HomeGestureAppProfileBind(val profileId: String) : AppNavKey
    @Serializable data object HomeGestureAngle : AppNavKey
    @Serializable data object HomeSystemBackGestureWidth : AppNavKey
    @Serializable data object HomeAnimationStyleSelect : AppNavKey
    @Serializable data object HomeWaveAnimationStyle : AppNavKey
    @Serializable data object HomeCapsuleAnimationStyle : AppNavKey
    @Serializable data object HomeBubbleAnimationStyle : AppNavKey
    @Serializable data object HomeAndroidAnimationStyle : AppNavKey

    @Serializable data object HomeCornerGesture : AppNavKey
    @Serializable data object HomeCornerGestureInteraction : AppNavKey
    @Serializable data object HomeCornerGestureSlots : AppNavKey
    @Serializable data class HomeCornerGestureSlotEditor(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotActionPick(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotMyShortcuts(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotPresetShortcuts(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotPickApp(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotPickActivity(
        val corner: String,
        val slotIndex: Int,
        val packageName: String,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotShellCommand(
        val corner: String,
        val slotIndex: Int,
        val initialCommand: String = "",
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSimulateKeyEvent(
        val corner: String,
        val slotIndex: Int,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSubMenuPick(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSubMenuMyShortcuts(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSubMenuPresetShortcuts(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSubMenuPickApp(
        val corner: String,
        val slotIndex: Int,
    ) : AppNavKey
    @Serializable data class HomeCornerGestureSlotSubMenuPickActivity(
        val corner: String,
        val slotIndex: Int,
        val packageName: String,
    ) : AppNavKey

    @Serializable data object HomeCornerGestureInnerZoneActionPick : AppNavKey
    @Serializable data object HomeCornerGestureInnerZoneMyShortcuts : AppNavKey
    @Serializable data object HomeCornerGestureInnerZonePresetShortcuts : AppNavKey
    @Serializable data object HomeCornerGestureInnerZonePickApp : AppNavKey
    @Serializable data class HomeCornerGestureInnerZonePickActivity(val packageName: String) : AppNavKey
    @Serializable data class HomeCornerGestureInnerZoneShellCommand(val initialCommand: String = "") : AppNavKey
    @Serializable data class HomeCornerGestureInnerZoneSimulateKeyEvent(
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey

    // Shake tab
    @Serializable data object ShakeGestures : AppNavKey
    @Serializable data object ShakeGestureBlacklist : AppNavKey
    @Serializable data object ShakeGestureBlacklistPick : AppNavKey
    @Serializable data object ShakeLockScreenSettings : AppNavKey
    @Serializable data object ShakeFaceDownSettings : AppNavKey
    @Serializable data object ShakeIndependentSensitivity : AppNavKey
    @Serializable data object ShakeIndependentAppSettings : AppNavKey
    @Serializable data object ShakeIndependentAppPick : AppNavKey
    @Serializable data class ShakePerAppActions(val packageName: String) : AppNavKey

    /** 「晃动菜单」管理页：菜单列表 + 菜单级参数（生效时间 / 延迟显示 / 显示菜单状态）。 */
    @Serializable data object ShakeMenuSettings : AppNavKey

    /** 单个菜单的编辑页：名称 + 6 个方向的第二套动作。 */
    @Serializable data class ShakeMenuEdit(val menuId: String) : AppNavKey
    @Serializable data class ShakeGestureActionPick(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
    ) : AppNavKey
    @Serializable data class ShakeGestureActionMyShortcuts(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
    ) : AppNavKey
    @Serializable data class ShakeGestureActionPresetShortcuts(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
    ) : AppNavKey
    @Serializable data class ShakeGestureActionPickApp(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
    ) : AppNavKey
    @Serializable data class ShakeGestureActionPickActivity(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
        val appPackageName: String,
    ) : AppNavKey
    @Serializable data class ShakeGestureActionShellCommand(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
        val initialCommand: String = "",
    ) : AppNavKey
    @Serializable data class ShakeGestureActionSimulateKeyEvent(
        val target: ShakeActionPickTarget,
        val gestureTypeId: Int,
        val packageName: String = "",
        val menuId: String = "",
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey

    // Notification tab
    @Serializable data object NotificationHub : AppNavKey
    @Serializable data object NotificationHistory : AppNavKey
    @Serializable data object NotificationFilterRules : AppNavKey
    @Serializable data class NotificationFilterRuleEditor(val ruleId: String = "") : AppNavKey
    @Serializable data object NotificationFilterSettings : AppNavKey
    @Serializable data object MessageReminder : AppNavKey
    @Serializable data object MessageReminderUnlockRules : AppNavKey
    @Serializable data object MessageReminderAllowedApps : AppNavKey
    @Serializable data class MessageReminderAppFilterEdit(val packageName: String) : AppNavKey
    @Serializable data class MessageReminderGestureActionPick(val slot: String) : AppNavKey
    @Serializable data class MessageReminderGestureMyShortcuts(val slot: String) : AppNavKey
    @Serializable data class MessageReminderGesturePresetShortcuts(val slot: String) : AppNavKey
    @Serializable data class MessageReminderGesturePickApp(val slot: String) : AppNavKey
    @Serializable data class MessageReminderGesturePickActivity(val slot: String, val packageName: String) : AppNavKey
    @Serializable data class MessageReminderGestureShellCommand(val slot: String, val initialCommand: String = "") : AppNavKey
    @Serializable data class MessageReminderGestureSimulateKeyEvent(
        val slot: String,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data object MessageReminderDndApps : AppNavKey
    @Serializable data class MessageStyleDetail(val styleId: String) : AppNavKey
    @Serializable data object MessageStyleSideBubbleCount : AppNavKey
    @Serializable data object OtpHub : AppNavKey
    @Serializable data object OtpExtraction : AppNavKey
    @Serializable data object OtpAutoFill : AppNavKey
    @Serializable data object OtpRules : AppNavKey
    @Serializable data object OtpRecords : AppNavKey
    @Serializable data object OtpSmsBlacklist : AppNavKey
    @Serializable data object OtpBlockedApps : AppNavKey
    @Serializable data object OtpBlockedAppsPick : AppNavKey

    // Extension tab
    @Serializable data object ExtensionHub : AppNavKey
    /** 扩展 → 消息 → Toast 记录：查看无障碍事件抓到的标准文本 Toast。 */
    @Serializable data object ToastHistory : AppNavKey

    // Library tab
    /**
     * 库 tab 根页：四个入口的导航页（内置动作 / 微件组件 / 快捷方式 / 应用内直达）。
     *
     * 2026-12-13 从「分段切换」改回「hub + 正常页面」：四个分段各有自己的返回箭头与
     * 路由，返回栈里才有它们；否则搜索只能落到 [ActionCenter]（库根）而落在错误的段上。
     */
    @Serializable data object LibraryHub : AppNavKey
    /** 内置动作浏览页：按动作类型全量列出（原库根页）。 */
    @Serializable data object ActionCenter : AppNavKey
    /** 库「微件组件」画廊页：实时预览 + 进入单组件详情。 */
    @Serializable data object LibraryBuiltinComponents : AppNavKey
    /** 库「快捷方式」页：扫描系统快捷方式，支持执行 / 固化 / 添加到应用内直达。 */
    @Serializable data object LibraryShortcuts : AppNavKey
    /** 库「应用内直达」列表页：自定义直达条目 + 添加 FAB。 */
    @Serializable data object LibraryDirectLinks : AppNavKey
    /**
     * 动作详情页。
     *
     * @param actionType `GestureActionType.name`
     * @param componentType 「微件组件」展开后选中的组件类型；其它动作 / 旧深链为 null（用默认组件）
     */
    @Serializable data class ActionDetail(
        val actionType: String,
        val componentType: String? = null,
    ) : AppNavKey
    /** 库「微件组件」单组件详情页（实时可交互组件 + 上拉设置抽屉）。 */
    @Serializable data class BuiltinComponentDetail(
        val componentType: String,
    ) : AppNavKey
    /** 多指手势设置（Shizuku evdev 观察模式）。 */
    @Serializable data object ExtensionMultiTouchGesture : AppNavKey
    /** 路径手势录制页；`entryId` 非空表示重录已有条目（只覆盖轨迹）。 */
    @Serializable data class ExtensionMultiTouchPathRecord(
        val entryId: String = "",
        val initialStrokes: String = "",
    ) : AppNavKey
    /**
     * 多指手势的动作选择页。
     *
     * @param kind `MultiPointerGesture.ordinal`
     * @param fingerCount 接触点数（1–5）
     * @param pendingStrokes 路径草稿（`x,y;x,y|x,y`），`kind=PATH` 时使用
     * @param entryId 非空表示编辑已有条目（绘制手势按 id 定位，避免覆盖同触点数的其它条目）
     */
    @Serializable data class ExtensionMultiTouchActionPick(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val entryId: String = "",
    ) : AppNavKey
    @Serializable data class ExtensionMultiTouchActionMyShortcuts(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val entryId: String = "",
    ) : AppNavKey
    @Serializable data class ExtensionMultiTouchActionPresetShortcuts(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val entryId: String = "",
    ) : AppNavKey
    @Serializable data class ExtensionMultiTouchActionPickApp(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val entryId: String = "",
    ) : AppNavKey
    @Serializable data class ExtensionMultiTouchActionPickActivity(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val appPackageName: String = "",
        val entryId: String = "",
    ) : AppNavKey
    @Serializable data class ExtensionMultiTouchActionShellCommand(
        val kind: Int,
        val fingerCount: Int,
        val pendingStrokes: String = "",
        val initialCommand: String = "",
        val entryId: String = "",
    ) : AppNavKey
    /** 实体按键助手设置页。 */
    @Serializable data object PhysicalKeySettings : AppNavKey
    // screenOff：本次动作选择写的是「熄屏时动作」还是「亮屏动作」（反馈 #395），
    // 选择页内部的二级路由都要把它一路带下去，否则选完会写回亮屏那套。
    @Serializable data class PhysicalKeyActionPick(
        val gestureOrdinal: Int,
        val screenOff: Boolean = false,
    ) : AppNavKey
    @Serializable data class PhysicalKeyActionMyShortcuts(
        val gestureOrdinal: Int,
        val screenOff: Boolean = false,
    ) : AppNavKey
    @Serializable data class PhysicalKeyActionPresetShortcuts(
        val gestureOrdinal: Int,
        val screenOff: Boolean = false,
    ) : AppNavKey
    @Serializable data class PhysicalKeyActionPickApp(
        val gestureOrdinal: Int,
        val screenOff: Boolean = false,
    ) : AppNavKey
    @Serializable data class PhysicalKeyActionPickActivity(
        val gestureOrdinal: Int,
        val appPackageName: String = "",
        val screenOff: Boolean = false,
    ) : AppNavKey
    @Serializable data class PhysicalKeyActionShellCommand(
        val gestureOrdinal: Int,
        val initialCommand: String = "",
        val screenOff: Boolean = false,
    ) : AppNavKey
    // 手势宏（宏列表 / 新建-编辑 / 目标 App 选择）
    @Serializable data object MacroList : AppNavKey
    /** 「页面滚动」设置（滚动方式 / 默认速度 / 控制条配色）。 */
    @Serializable data object PageScrollSettings : AppNavKey
    @Serializable data class MacroEdit(val macroId: String) : AppNavKey
    @Serializable data class MacroTargetApp(val macroId: String) : AppNavKey
    @Serializable data object QuickWheelList : AppNavKey
    @Serializable data class QuickWheelConfig(val wheelId: String) : AppNavKey

/** 动作列表 →「快捷轮盘」动作参数配置页。 */
@Serializable data class QuickWheelActionConfig(
    val wheelId: String,
    val shape: String,
    val sectorMask: Int,
    val anchorMode: String,
) : AppNavKey

/** 动作列表 →「快速启动器」动作参数配置页。 */
@Serializable data class QuickLauncherActionConfig(
    val panelId: String,
    val pinned: Boolean,
    val pinCurrentApp: Boolean,
) : AppNavKey
/** 共享动作选择器在宿主没有专用路由时，用来打开「模拟按键」配置页的通用路由。 */
@Serializable data class SimulateKeyEventActionConfig(
    val keyCode: Int,
    val keyName: String,
    val isLongPress: Boolean,
) : AppNavKey
    @Serializable data class QuickWheelSlotEditor(
        val wheelId: String,
        /** `C` 中心容器 / `0:<i>` 一级 / `0:<i>>1:<j>` 二级。 */
        val path: String,
        /** 直接从动作选择开始（点「+」/ 空容器）；选完仍进容器编辑页。 */
        val startAtActionPick: Boolean = false,
    ) : AppNavKey
    @Serializable data object AppCarouselSwitcherSettings : AppNavKey
    @Serializable data object ExtensionExternalInvocations : AppNavKey
    @Serializable data object ExtensionLauncherShortcutMenu : AppNavKey
    @Serializable data object ExtensionAbout : AppNavKey

/** 组合动作库（命名保存的组合）。 */
@Serializable data object ExtensionCompositePresets : AppNavKey

/** 「AI 服务」模型连接列表。 */
    @Serializable data object AiServiceHub : AppNavKey
    @Serializable data object AiServiceModels : AppNavKey
    /** 统一模型选择器；module 为空表示编辑全局默认模型。 */
    @Serializable data class AiServiceModelPicker(val moduleKey: String? = null) : AppNavKey

/** 「AI 服务」连接编辑；null 表示新建。 */
@Serializable data class AiServiceConnectionEdit(val connectionId: String? = null) : AppNavKey

/** Eta 模型提供商页的新建入口（按 NewProviderType 名称创建）。 */
@Serializable data class AiProviderNew(val newType: String = "Custom") : AppNavKey

/** Eta 模型编辑页；modelId 为空表示新增。 */
@Serializable data class AiProviderModelEdit(
    val providerId: String,
    val modelId: String? = null,
) : AppNavKey

/** models.dev 社区目录浏览。 */
@Serializable data object AiCommunityCatalog : AppNavKey

/** models.dev 目录中的某个提供商模型选择页。 */
@Serializable data class AiCommunityCatalogProvider(val catalogId: String) : AppNavKey

/** Magpie 本机网关安装、启停与 Provider 接入页。 */
@Serializable data object AiMagpieGateway : AppNavKey

/** 「AI 服务」AI 识别设置与测试。 */
@Serializable data object AiServiceRecognition : AppNavKey

/** 「AI 服务」识别场景列表。 */
@Serializable data object AiServiceScenes : AppNavKey

/** 「AI 服务」识别场景编辑；null 表示新建，可携带识别测试的示例草稿。 */
@Serializable data class AiServiceSceneEdit(
    val sceneId: String? = null,
    val initialInput: String? = null,
    val initialOutput: String? = null,
) : AppNavKey

/** 「AI 服务」OCR 规则配置。 */
@Serializable data object AiServiceOcrRules : AppNavKey

/** 「注入文本」管理页（面板外观 + 分组/条目库）。 */
@Serializable data object InjectTextSettings : AppNavKey

/** 「注入文本」某个分组内部的条目列表。 */
@Serializable data class InjectTextGroupEntries(val groupId: String) : AppNavKey

/** 组合动作新建/编辑页；[presetId] 为空表示新建。 */
@Serializable data class CompositePresetEditor(val presetId: String?) : AppNavKey

/**
 * 组合动作编辑页的“选择操作类型”页；选择结果回写到当前导航上下文。
 *
 * [presetId] 只用于「执行 Shell 命令」「模拟按键」这类**需要子页面配置**的动作：
 * 子页确认后要直接回到编辑器（而不是退回选择页再点一次），所以得知道是哪个组合。
 */
@Serializable data class CompositePresetActionPick(val presetId: String? = null) : AppNavKey

/** 组合动作里的「执行 Shell 命令」：填完命令直接回到编辑器并作为待添加动作。 */
@Serializable data class CompositePresetShellCommand(
    val presetId: String? = null,
    val initialCommand: String = "",
) : AppNavKey

/** 组合动作里的「模拟按键 (KeyEvent)」：选完按键直接回到编辑器并作为待添加动作。 */
@Serializable data class CompositePresetSimulateKeyEvent(
    val presetId: String? = null,
    val initialKeyCode: Int = 82,
    val initialKeyName: String = "",
    val initialIsLongPress: Boolean = false,
) : AppNavKey
    @Serializable data object DragDropFlowSettings : AppNavKey
    @Serializable data object DragDropFlowAppearanceSettings : AppNavKey
    @Serializable data object DragDropFlowGlobalPressAdvancedSettings : AppNavKey
    @Serializable data object FileShareEngineSettings : AppNavKey
    @Serializable data object FileSharePickApp : AppNavKey
    @Serializable data object ShareSheetSettings : AppNavKey

@Serializable data object GlobalIconLibrary : AppNavKey
@Serializable data object IconThemeSettings : AppNavKey
    @Serializable data object TodoReminders : AppNavKey

    @Serializable data object TodoPreferences : AppNavKey

    @Serializable data object TodoNotificationSettings : AppNavKey

    @Serializable data object TodoRecognitionSettings : AppNavKey

    @Serializable data object TodoSidebarSettings : AppNavKey

    @Serializable data object ExtensionDiagnosticLogs : AppNavKey
    @Serializable data class ExtensionDiagnosticLogDetail(val fileName: String) : AppNavKey
    @Serializable data object ExtensionFreezer : AppNavKey
    @Serializable data object ExtensionFreezerApps : AppNavKey

    /** 冰箱全局设置（工作模式 / 系统应用 / 启动器图标 / 导入），从「管理应用」顶栏的齿轮进入。 */
    @Serializable data object ExtensionFreezerSettings : AppNavKey
    @Serializable data object ExtensionBackTap : AppNavKey
    @Serializable data object ExtensionBackTapActionPick : AppNavKey
    @Serializable data object ExtensionBackTapActionMyShortcuts : AppNavKey
    @Serializable data object ExtensionBackTapActionPresetShortcuts : AppNavKey
    @Serializable data object ExtensionBackTapActionPickApp : AppNavKey
    @Serializable data class ExtensionBackTapActionPickActivity(val appPackageName: String) : AppNavKey
    @Serializable data class ExtensionBackTapActionShellCommand(val initialCommand: String = "") : AppNavKey
    @Serializable data class ExtensionBackTapActionSimulateKeyEvent(
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data object ExtensionBackup : AppNavKey
    @Serializable data object ExtensionCloudBackup : AppNavKey
    @Serializable data object ExtensionCloudStorageSettings : AppNavKey

    /** [configId] 为空串表示新建配置。 */
    @Serializable data class ExtensionCloudStorageEditor(val configId: String) : AppNavKey
    @Serializable data object ExtensionMissingPermissions : AppNavKey
    @Serializable data object ExtensionPrivacy : AppNavKey
    @Serializable data object ExtensionThirdPartyNotices : AppNavKey
    @Serializable data class ExtensionLicenseText(val assetFileName: String) : AppNavKey
    @Serializable data object QuickLauncher : AppNavKey
    @Serializable data class QuickLauncherAdd(
        val panelId: String,
        /** 目标文件夹在面板根列表中的索引；-1 表示加到面板根。 */
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherEdit(val panelId: String) : AppNavKey
    @Serializable data class QuickLauncherPickApp(
        val panelId: String,
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherPickActivity(
        val panelId: String,
        val packageName: String,
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherMyShortcuts(
        val panelId: String,
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherPresetShortcuts(
        val panelId: String,
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherShellCommand(
        val panelId: String,
        val initialCommand: String = "",
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherSimulateKeyEvent(
        val panelId: String,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherOpenLink(
        val panelId: String,
        val initialUrl: String = "",
        val initialLabel: String = "",
        val fromCreateFolder: Boolean = false,
        val folderIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class QuickLauncherCreateFolder(val panelId: String) : AppNavKey

    @Serializable data object HoneycombLauncher : AppNavKey
    @Serializable data object HoneycombLauncherAdd : AppNavKey
    @Serializable data object HoneycombLauncherPickApp : AppNavKey
    @Serializable data class HoneycombLauncherPickActivity(val packageName: String) : AppNavKey
    @Serializable data object HoneycombLauncherMyShortcuts : AppNavKey
    @Serializable data object HoneycombLauncherPresetShortcuts : AppNavKey
    @Serializable data class HoneycombLauncherShellCommand(val initialCommand: String = "") : AppNavKey
    @Serializable data class HoneycombLauncherSimulateKeyEvent(
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data class HoneycombLauncherOpenLink(
        val initialUrl: String = "",
        val initialLabel: String = "",
    ) : AppNavKey
    @Serializable data object HoneycombDisplaySettings : AppNavKey
    @Serializable data object RingLauncherSettings : AppNavKey
    @Serializable data object HolographicLauncherSettings : AppNavKey
    @Serializable data object HolographicLauncherHiddenApps : AppNavKey
    /** 全息启动器「自添加应用」列表（用户自己挑球面上显示哪些应用）。 */
    @Serializable data object HolographicLauncherApps : AppNavKey
    @Serializable data object ShellCommands : AppNavKey
    @Serializable data object ActivityShortcutPresets : AppNavKey
    @Serializable data class ActivityShortcutEdit(val shortcutId: String) : AppNavKey
    @Serializable data class ActivityShortcutEditPickApp(
        val shortcutId: String,
    ) : AppNavKey
    @Serializable data class ActivityShortcutEditPickActivity(
        val shortcutId: String,
        val packageName: String,
    ) : AppNavKey
    @Serializable data class ActivityShortcutEditPickIconApp(
        val shortcutId: String,
    ) : AppNavKey
    @Serializable data object ActivityShortcutPickApp : AppNavKey
    @Serializable data class ActivityShortcutPickActivity(val packageName: String) : AppNavKey
    @Serializable data object ActivityShortcutPickAppShortcut : AppNavKey
    @Serializable data object LinkDispatchSettings : AppNavKey
    @Serializable data object LinkExtractionRules : AppNavKey
    @Serializable data object LinkRules : AppNavKey
    @Serializable data object LinkDispatchHistory : AppNavKey
    @Serializable data class EditLinkRule(
        val ruleId: String? = null,
        /** 从选择器「规则」模式进来时的预填：原始链接。 */
        val prefillUrl: String? = null,
        /** 从选择器「规则」模式进来时的预填：目标应用包名。 */
        val prefillPackage: String? = null,
        /** 从选择器「规则」模式进来时的预填：目标应用名（拿来当规则名）。 */
        val prefillLabel: String? = null,
    ) : AppNavKey
    @Serializable data object ActivityShortcutPickAppShortcutPresets : AppNavKey
    @Serializable data object ActivityShortcutPickShell : AppNavKey
    @Serializable data object ActivityShortcutAddImage : AppNavKey
    @Serializable data class ActivityShortcutEditImage(val shortcutId: String) : AppNavKey
    @Serializable data object ActivityShortcutAddFile : AppNavKey
    @Serializable data class ActivityShortcutEditFile(val shortcutId: String) : AppNavKey
    @Serializable data class ActivityShortcutPickFileApp(
        val mimeType: String = "*/*",
        val isShareMode: Boolean = false,
        val currentPackage: String = "",
        val currentActivity: String = "",
    ) : AppNavKey
    @Serializable data object ShellCommandHistory : AppNavKey
    @Serializable data class ShellCommandEditor(val commandId: String = "") : AppNavKey
    @Serializable data object ShellCommandResult : AppNavKey
    @Serializable data object WidgetPanel : AppNavKey
    /** 编辑指定小组件面板（列表页点进来）。 */
    @Serializable data class WidgetPanelEdit(val pageId: Long = 0L) : AppNavKey
    /** 编辑指定格子的单击/长按双槽配置。 */
    @Serializable data class WidgetPanelItemEdit(val pageId: Long, val appWidgetId: Int) : AppNavKey
    /** 为格子单击/长按槽复用现有「选择操作类型」页面。 */
    @Serializable data class WidgetPanelItemActionPicker(
        val pageId: Long,
        val appWidgetId: Int,
        val isLongPress: Boolean,
    ) : AppNavKey
    @Serializable data object FloatingPointer : AppNavKey
    @Serializable data object StashClipboard : AppNavKey
    @Serializable data object ClipboardMonitoringSettings : AppNavKey
    @Serializable data object StashPanelSettings : AppNavKey
    @Serializable data object ClipboardFloatSettings : AppNavKey
    @Serializable data object ClipboardFloatBlacklist : AppNavKey
    @Serializable data object ClipboardFloatBlacklistPick : AppNavKey
    @Serializable data object ClipboardLsposedWhitelist : AppNavKey
    @Serializable data object ClipboardLsposedWhitelistPick : AppNavKey
    @Serializable data object SearchPanel : AppNavKey
    @Serializable data object SearchPanelPresentationLayout : AppNavKey
    @Serializable data object SearchPanelPinnedApps : AppNavKey
    @Serializable data object SearchPanelPinnedActionPick : AppNavKey
    @Serializable data object SearchPanelPinnedActionMyShortcuts : AppNavKey
    @Serializable data object SearchPanelPinnedActionPresetShortcuts : AppNavKey
    @Serializable data object SearchPanelPinnedActionPickApp : AppNavKey
    @Serializable data class SearchPanelPinnedActionPickActivity(
        val appPackageName: String,
    ) : AppNavKey
    @Serializable data class SearchPanelPinnedActionShellCommand(
        val initialCommand: String = "",
    ) : AppNavKey
    @Serializable data class SearchPanelPinnedActionSimulateKeyEvent(
        val initialKeyCode: Int = 0,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data object SearchPanelFileSearch : AppNavKey
    @Serializable data object SearchPanelAppSearch : AppNavKey
    @Serializable data object SearchPanelShortcutSearch : AppNavKey
    @Serializable data object SearchPanelLibrarySettings : AppNavKey
    @Serializable data object SearchPanelClipboardSearch : AppNavKey
    @Serializable data object SearchPanelContactSearch : AppNavKey
    @Serializable data object SearchPanelSystemSettingsSearch : AppNavKey
    @Serializable data object FloatBall : AppNavKey
    @Serializable data object OcrModels : AppNavKey
    @Serializable data object NativeEnginePacks : AppNavKey
    @Serializable data object FloatBallAppearance : AppNavKey
    @Serializable data object FloatBallStyle : AppNavKey
    @Serializable data object FloatBallGesture : AppNavKey
    /** 悬浮球手势的「按应用」覆盖：列表 / 单个 App 编辑 / 选择 App。 */
    @Serializable data object FloatBallGestureApps : AppNavKey
    @Serializable data class FloatBallGestureAppEdit(val packageName: String) : AppNavKey
    @Serializable data object FloatBallGestureAppPick : AppNavKey
    /**
     * 悬浮球手势页的「识别与定位」子页：滑动距离、长按触发时长、启动器位置。
     *
     * 这三段原先放在手势页最上面，把 8 个方向手势挤到第二屏；它们属于低频参数，收到子页后
     * 手势列表就能直接顶到页面最上面（入口留在手势页最底下，副标题带当前值摘要）。
     */
    @Serializable data object FloatBallGestureTuning : AppNavKey
    /**
     * 悬浮球手势页里的「自定义手势」列表（FV 的 `v_setting_custom_gesture` → `FooSettingCustomGuesture`）。
     *
     * 只有列表页需要导航键：录入弹窗是 View 版 Dialog，动作选择与它的子选择页都在列表页内部
     * 按阶段切换（原因见 `ui/FvCustomGestureScreen.kt` 的文件头注释）。
     */
    @Serializable data object FvCustomGesture : AppNavKey
    @Serializable data class FloatBallGestureActionPick(
        val gestureTypeId: Int,
        /** 非 null = 正在编某个 App 的独立球手势；动作写回该 App 的覆盖表。 */
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGestureMyShortcuts(
        val gestureTypeId: Int,
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGesturePresetShortcuts(
        val gestureTypeId: Int,
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGesturePickApp(
        val gestureTypeId: Int,
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGesturePickActivity(
        val gestureTypeId: Int,
        val packageName: String,
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGestureShellCommand(
        val gestureTypeId: Int,
        val initialCommand: String = "",
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data class FloatBallGestureSimulateKeyEvent(
        val gestureTypeId: Int,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
        val appPackage: String? = null,
    ) : AppNavKey
    /**
     * 悬浮球手势绑的是「快速启动器」时，选它打开**哪一个**面板。
     *
     * 快速启动器可以有多个面板（页面）；以前悬浮球只能打开默认面板，而侧滑触钮早就能指定
     * （见 `HomeSideGestureSlotQuickLauncherPanel`），这个键就是把这个能力补齐给悬浮球。
     */
    @Serializable data class FloatBallGestureQuickLauncherPanel(
        val gestureTypeId: Int,
        val panelId: String = "",
        val appPackage: String? = null,
    ) : AppNavKey
    @Serializable data object FloatBallPick : AppNavKey
    /** 「取词 → 拾取与手感」：拾取十字与指针手感参数（原「取词拾取配置」页）。 */
    @Serializable data object FloatBallPickHandfeel : AppNavKey
    @Serializable data object FloatBallPickPanelLayoutBehavior : AppNavKey
    /** 「取词 → 提示样式」：三态颜色/边框/圆角/流动，指针、悬浮球、区域取词共用。 */
    @Serializable data object FloatBallPickHintStyle : AppNavKey
    @Serializable data object ShareImageOcrHistory : AppNavKey
    @Serializable data object FloatBallTranslation : AppNavKey
    @Serializable data object CloudTranslateSettings : AppNavKey
    @Serializable data object HotNews : AppNavKey
    @Serializable data object HotNewsSettings : AppNavKey

    /** 「库 → 微件组件 · 通知聚合」的配置页（排序方式 / 单击打开方式）。 */
    @Serializable data object NotificationCenterSettings : AppNavKey

    /** 「库 → 微件组件 · 应用启动器」的配置页。 */
    @Serializable data object AppLauncherSettings : AppNavKey

    /** 「应用启动器 → 常用应用」多选与排序页。 */
    @Serializable data object AppLauncherFavoriteApps : AppNavKey

    /** 「库 → 微件组件 · 运行情况」的配置页。 */
    @Serializable data object RunningStatusSettings : AppNavKey
    /** 「库 → 微件组件 → 自定义组件编辑器」及应用/动作/快捷方式复用选择流。 */
    @Serializable data class CustomWidgetEditor(val componentId: String) : AppNavKey
    @Serializable data class CustomWidgetPickAction(val componentId: String) : AppNavKey
    @Serializable data class CustomWidgetPickShortcut(val componentId: String) : AppNavKey
    @Serializable data class CustomWidgetPickApp(val componentId: String) : AppNavKey
    @Serializable data class CustomWidgetItemEdit(val componentId: String, val appWidgetId: Int) : AppNavKey
    @Serializable data class CustomWidgetItemActionPicker(
        val componentId: String,
        val appWidgetId: Int,
        val isLongPress: Boolean,
    ) : AppNavKey
    @Serializable data object FloatBallSearchEngine : AppNavKey
    @Serializable data object FloatBallSearchEnginePresetPicker : AppNavKey
    @Serializable data class FloatBallSearchEngineEditor(val engineId: String = "") : AppNavKey
    @Serializable data class FloatBallSearchGroupEditor(
        val groupId: String = "",
        val kind: String = "TEXT",
    ) : AppNavKey
    @Serializable data class FloatBallSearchGroupMemberPicker(
        val kind: String = "TEXT",
    ) : AppNavKey
    @Serializable data object FloatBallSearchEnginePreviewSort : AppNavKey
    @Serializable data object FloatBallImageSearchEngine : AppNavKey
    @Serializable data class FloatBallImageSearchEngineEditor(val engineId: String = "") : AppNavKey
    @Serializable data class FloatBallImageSearchEngineDetail(val engineId: String) : AppNavKey
    @Serializable data class SearchEnginePickApp(
        val isImageSearch: Boolean = false,
        val target: String,
        val titleResId: Int,
        val selectedPackageName: String,
    ) : AppNavKey
    @Serializable data class SearchEnginePickActivity(
        val isImageSearch: Boolean = false,
        val packageName: String,
        val selectedClassName: String,
    ) : AppNavKey
    @Serializable data class SearchEnginePickShareTarget(
        val isImageSearch: Boolean = false,
        val selectedPackageName: String,
        val selectedActivityClassName: String,
        /**
         * true = 「批量添加图片分享引擎」模式：勾选多个入口后一次创建多条引擎，
         * 不进编辑器；false = 编辑器里的单选目标选择。
         */
        val batchMode: Boolean = false,
    ) : AppNavKey
    @Serializable data object TranslateModels : AppNavKey
    /** 「选择翻译 App」：引擎选「本地 App」时挑一个能接收取词文本的应用。 */
    @Serializable data object TranslateAppPicker : AppNavKey
    @Serializable data object FloatingPointerPointer : AppNavKey
    @Serializable data object FloatingPointerJoystick : AppNavKey
    @Serializable data object FloatingPointerRadialMenu : AppNavKey
    @Serializable data class FloatingPointerRadialActionPick(
        val target: FloatingPointerRadialActionTarget,
        val slotIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialMyShortcuts(
        val target: FloatingPointerRadialActionTarget,
        val slotIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialPresetShortcuts(
        val target: FloatingPointerRadialActionTarget,
        val slotIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialPickApp(
        val target: FloatingPointerRadialActionTarget,
        val slotIndex: Int = -1,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialPickActivity(
        val target: FloatingPointerRadialActionTarget,
        val slotIndex: Int = -1,
        val packageName: String,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialShellCommand(
        val slotIndex: Int,
        val initialCommand: String = "",
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialSimulateKeyEvent(
        val slotIndex: Int,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    @Serializable data class FloatingPointerRadialSwipeConfig(val slotIndex: Int) : AppNavKey
    @Serializable data object FloatingPointerEdgeActions : AppNavKey
    @Serializable data class FloatingPointerEdgeSideSettings(val side: String) : AppNavKey
    @Serializable data class FloatingPointerEdgeActionPick(val side: String, val slotIndex: Int) : AppNavKey
    @Serializable data class FloatingPointerEdgeMyShortcuts(val side: String, val slotIndex: Int) : AppNavKey
    @Serializable data class FloatingPointerEdgePresetShortcuts(val side: String, val slotIndex: Int) : AppNavKey
    @Serializable data class FloatingPointerEdgePickApp(val side: String, val slotIndex: Int) : AppNavKey
    @Serializable data class FloatingPointerEdgePickActivity(val side: String, val slotIndex: Int, val packageName: String) : AppNavKey
    @Serializable data class FloatingPointerEdgeShellCommand(
        val side: String,
        val slotIndex: Int,
        val initialCommand: String = "",
    ) : AppNavKey
    @Serializable data class FloatingPointerEdgeSimulateKeyEvent(
        val side: String,
        val slotIndex: Int,
        val initialKeyCode: Int = 82,
        val initialKeyName: String = "",
        val initialIsLongPress: Boolean = false,
    ) : AppNavKey
    // Dock 栏设置与固定功能选择器
    @Serializable data object DockSettings : AppNavKey
    @Serializable data object DockPinnedActions : AppNavKey
    @Serializable data class DockPinnedActionPick(val itemId: String? = null) : AppNavKey
    @Serializable data class DockPinnedActionMyShortcuts(val itemId: String? = null) : AppNavKey
    @Serializable data class DockPinnedActionPresetShortcuts(val itemId: String? = null) : AppNavKey
    @Serializable data class DockPinnedActionPickApp(val itemId: String? = null) : AppNavKey
    @Serializable data class DockPinnedActionPickActivity(
        val itemId: String? = null,
        val appPackageName: String,
    ) : AppNavKey
    @Serializable data class DockPinnedActionShellCommand(
        val itemId: String? = null,
        val initialCommand: String = "",
    ) : AppNavKey

    @Serializable data object MasterCloakSettings : AppNavKey
    @Serializable data object DualRingLauncherSettings : AppNavKey
}

@Serializable
enum class FloatingPointerRadialActionTarget {
    LONG_PRESS,
    SLOT,
}

fun AppNavKey.isRootDestination(): Boolean = when (this) {
    AppNavKey.HomeMain,
    AppNavKey.ShakeGestures,
    AppNavKey.LibraryHub,
    AppNavKey.ExtensionHub,
    -> true
    else -> false
}

fun AppNavKey.toBottomNavDestination(): MainBottomNavDestination = when (this) {
    AppNavKey.ShakeGestures -> MainBottomNavDestination.Shake
    AppNavKey.LibraryHub,
    AppNavKey.ActionCenter,
    AppNavKey.LibraryBuiltinComponents,
    AppNavKey.LibraryShortcuts,
    AppNavKey.LibraryDirectLinks,
    -> MainBottomNavDestination.Library
    AppNavKey.ExtensionHub,
    AppNavKey.NotificationHub,
    AppNavKey.ToastHistory,
    -> MainBottomNavDestination.Extension
    else -> MainBottomNavDestination.Home
}

fun MainBottomNavDestination.toRootNavKey(): AppNavKey = when (this) {
    MainBottomNavDestination.Home -> AppNavKey.HomeMain
    MainBottomNavDestination.Shake -> AppNavKey.ShakeGestures
    MainBottomNavDestination.Library -> AppNavKey.LibraryHub
    MainBottomNavDestination.Extension -> AppNavKey.ExtensionHub
}

internal fun AppNavKey?.focusedTriggerPreviewKey(): AppNavKey.HomeSideGestures? = when (this) {
    is AppNavKey.HomeSideGestures -> this
    is AppNavKey.HomeSideGesturesAppearance -> AppNavKey.HomeSideGestures(side, handleId, profileId)
    is AppNavKey.HomeSideGesturesDesign -> AppNavKey.HomeSideGestures(side, handleId, profileId)
    else -> null
}
