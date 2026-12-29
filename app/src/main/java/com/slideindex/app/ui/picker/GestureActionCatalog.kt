package com.slideindex.app.ui.picker

import android.content.Context
import androidx.annotation.StringRes
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.gesture.isEligibleForSlotPicker
import com.slideindex.app.gesture.requiresContinuousTriggerOnly
import com.slideindex.app.gesture.slotPickerKindOrNull
import com.slideindex.app.gesture.supportsContinuousTracking
import com.slideindex.app.ui.gesturepicker.filterGestureActions

enum class GestureActionCatalogScope {
    GesturePicker,
    QuickLauncher,
}

enum class GestureActionCategory(@StringRes val titleRes: Int) {
    Navigation(R.string.action_category_navigation),
    Controls(R.string.action_category_controls),
    Intelligence(R.string.action_category_intelligence),
    Panel(R.string.action_category_panel),
    Pointer(R.string.action_category_pointer),
    TextEditing(R.string.text_editing_category),
    Other(R.string.action_category_other),
}

data class GestureActionSection(
    val category: GestureActionCategory,
    val actions: List<GestureAction>,
)

object GestureActionCatalog {
    fun build(
        scope: GestureActionCatalogScope,
        trigger: GestureTriggerType = GestureTriggerType.SHORT_SWIPE_IN,
        includePointerGestureActions: Boolean = false,
        includeCornerInnerZoneActions: Boolean = false,
        catalogPolicy: ActionPickerCatalogPolicy,
    ): List<GestureAction> {
        val actions = when (scope) {
            GestureActionCatalogScope.GesturePicker -> buildGesturePickerActions(
                trigger = trigger,
                includePointerGestureActions = includePointerGestureActions,
                includeCornerInnerZoneActions = includeCornerInnerZoneActions,
            )
            GestureActionCatalogScope.QuickLauncher -> buildQuickLauncherActions()
        }
        val slotPickerKind = catalogPolicy.slotPickerKindOrNull()
        val base = if (slotPickerKind == null) {
            // EdgeGesture 场景：侧滑手势不包含晃动专用的「晃动菜单」
            actions.filterNot { it is GestureAction.OpenShakeMenu }
        } else {
            actions.filter { it.isEligibleForSlotPicker(slotPickerKind) }
        }
        // 「只能持续触发」的动作需要按住拖动阶段；按该动作在当前触发类型下是否真的支持持续
        // 跟踪来过滤，避免长按类槽位仍能绑定一个永远跑不起来的动作。
        if (slotPickerKind != null) return base
        return base.filterNot {
            it.requiresContinuousTriggerOnly() && !it.supportsContinuousTracking(trigger)
        }
    }

    fun filter(
        context: Context,
        actions: List<GestureAction>,
        query: String,
        pinNoneAtTop: Boolean = false,
        includeCornerInnerZoneActions: Boolean = false,
    ): List<GestureAction> {
        val sorted = filterGestureActions(context, actions, query)
        val pinnedTop = buildList {
            if (pinNoneAtTop) add(GestureAction.None)
            if (includeCornerInnerZoneActions) {
                add(GestureAction.CornerInnerPinWheel)
                add(GestureAction.CornerInnerCancel)
            }
        }
        if (pinnedTop.isEmpty()) return sorted
        val pinnedSet = pinnedTop.toSet()
        return pinnedTop.filter { it in sorted } + sorted.filter { it !in pinnedSet }
    }

    fun groupIntoSections(actions: List<GestureAction>): List<GestureActionSection> {
        if (actions.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<GestureActionCategory, MutableList<GestureAction>>()
        for (category in GestureActionCategory.entries) {
            buckets[category] = mutableListOf()
        }
        for (action in actions) {
            buckets.getValue(categoryOf(action)).add(action)
        }
        return buckets
            .mapNotNull { (category, list) ->
                if (list.isEmpty()) null else GestureActionSection(category, list)
            }
    }

    /**
     * 库页（内置动作）用的显示顺序：与选择器**同一份手排顺序**，且覆盖全部类型
     * （不做槽位策略过滤）。同族动作因此天然相邻（音量一族等）。
     *
     * 不另维护第二份清单：新增动作加进 [buildGesturePickerActions] 后两处自动一致；
     * 没进选择器列表的类型追加在末尾，不会丢。
     */
    fun actionDisplayOrder(
        trigger: GestureTriggerType = GestureTriggerType.SHORT_SWIPE_IN,
    ): List<GestureActionType> {
        val ordered = buildList {
            // 角落内圈两个动作只在角落手势里出现，选择器按参数决定是否前置，这里固定放最前。
            add(GestureAction.CornerInnerPinWheel.type)
            add(GestureAction.CornerInnerCancel.type)
            addAll(
                buildGesturePickerActions(
                    trigger = trigger,
                    includePointerGestureActions = true,
                    includeCornerInnerZoneActions = false,
                ).map { it.type },
            )
        }.distinct()
        val known = ordered.toSet()
        return ordered + GestureActionType.entries.filterNot { it in known }
    }

    fun categoryOf(action: GestureAction): GestureActionCategory = when (action.type) {
        GestureActionType.TEXT_UNDO,
        GestureActionType.TEXT_REDO,
        GestureActionType.TEXT_COPY,
        GestureActionType.TEXT_CUT,
        GestureActionType.CLIPBOARD_PASTE,
        GestureActionType.SELECT_BEFORE_CURSOR,
        GestureActionType.TEXT_SELECT_ALL,
        GestureActionType.SELECT_AFTER_CURSOR,
        GestureActionType.TEXT_DELETE,
        GestureActionType.TEXT_CLEAR_ALL,
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR,
        GestureActionType.SELECT_WORD_AT_CURSOR,
        GestureActionType.EDIT_TOOLBAR,
        GestureActionType.MOVE_CURSOR,
        -> GestureActionCategory.TextEditing
        // 1. 导航与系统 (Navigation & System)
        GestureActionType.NONE,
        GestureActionType.CORNER_INNER_PIN_WHEEL,
        GestureActionType.CORNER_INNER_CANCEL,
        GestureActionType.BACK,
        GestureActionType.HOME,
        GestureActionType.RECENTS,
        GestureActionType.FLOAT_NAV,
        GestureActionType.PREVIOUS_APP,
        GestureActionType.FREE_WINDOW_CURRENT_APP,
        GestureActionType.XIAOMI_MINI_WINDOW,
        GestureActionType.CLOSE_CURRENT_APP,
        GestureActionType.FORCE_STOP_CURRENT_APP,
        GestureActionType.CURRENT_APP_INFO,
        GestureActionType.LOCK_SCREEN,
        GestureActionType.LOCK_SCREEN_AND_SILENCE_RING,
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL,
        GestureActionType.POWER_MENU,
        GestureActionType.OPEN_NOTIFICATIONS,
        GestureActionType.OPEN_QUICK_SETTINGS,
        GestureActionType.READ_LATEST_MESSAGE,
        GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW,
        GestureActionType.CLEAR_NOTIFICATIONS,
        GestureActionType.KEEP_SCREEN_ON,
        GestureActionType.SCREEN_OFF_KEEP_AWAKE,
        GestureActionType.TOUCH_BLOCK,
        GestureActionType.SCROLL_TO_TOP,
        GestureActionType.SCROLL_TO_BOTTOM,
        GestureActionType.PAGE_SCROLL,
        GestureActionType.QUICK_SHARE,
        -> GestureActionCategory.Navigation

        // 2. 开关与调节 (Controls & Media)
        GestureActionType.TOGGLE_WIFI,
        GestureActionType.TOGGLE_MOBILE_DATA,
        GestureActionType.TOGGLE_AIRPLANE,
        GestureActionType.TOGGLE_BLUETOOTH,
        GestureActionType.TOGGLE_HOTSPOT,
        GestureActionType.TOGGLE_LOCATION,
        GestureActionType.TOGGLE_NFC,
        GestureActionType.TOGGLE_SYNC,
        GestureActionType.OPEN_INTERNET_PANEL,
        GestureActionType.FLASHLIGHT,
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS,
        GestureActionType.TOGGLE_DARK_MODE,
        GestureActionType.TOGGLE_DND,
        GestureActionType.TIMED_DND,
        GestureActionType.TOGGLE_AUTO_ROTATE,
        GestureActionType.FORCE_PORTRAIT,
        GestureActionType.FORCE_LANDSCAPE,
        GestureActionType.ADJUST_BRIGHTNESS,
        GestureActionType.ADJUST_VOLUME,
        GestureActionType.VOLUME_UP,
        GestureActionType.VOLUME_DOWN,
        GestureActionType.OPEN_VOLUME_SLIDER,
        GestureActionType.OPEN_VOLUME_PANEL,
        GestureActionType.TOGGLE_MUTE,
        GestureActionType.RINGER_RING,
        GestureActionType.RINGER_VIBRATE,
        GestureActionType.RINGER_SILENT,
        GestureActionType.MICROPHONE_MENU,
        GestureActionType.MEDIA_PLAY_PAUSE,
        GestureActionType.MEDIA_PREVIOUS,
        GestureActionType.MEDIA_NEXT,
        GestureActionType.MEDIA_MUTE,
        GestureActionType.MUSIC_RECOGNITION,
        GestureActionType.TOGGLE_SHAKE_GESTURE,
        GestureActionType.TOGGLE_FLOAT_BALL,
        GestureActionType.TOGGLE_DOCK,
        GestureActionType.TOGGLE_DOCK_ENABLED,
        GestureActionType.DOCK_APP_DRAWER,
        GestureActionType.TOGGLE_MULTI_TOUCH,
        GestureActionType.MOVE_FLOAT_BALL,
        GestureActionType.SWITCH_INPUT_METHOD,
        GestureActionType.CYCLE_INPUT_METHOD,
        -> GestureActionCategory.Controls

        // 3. 截屏与识别 (Capture, OCR & Assistant)
        GestureActionType.SCREENSHOT,
        GestureActionType.REGIONAL_SCREENSHOT_PICK,
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK,
        GestureActionType.CLIPBOARD_PICK,
        GestureActionType.SMART_SCREENSHOT,
        GestureActionType.LONG_SCREENSHOT,
        GestureActionType.SCREEN_DRAW,
        GestureActionType.PIN_TO_SCREEN,
        GestureActionType.GALLERY_IMAGE_EDIT,
        GestureActionType.SCREEN_RECORD,
        GestureActionType.SCREEN_SEARCH,
        GestureActionType.SCREEN_TRANSLATE,
        GestureActionType.SCREEN_COLOR_PICKER,
        GestureActionType.UNIVERSAL_COPY,
        GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR,
        GestureActionType.MAGNIFIER,
        GestureActionType.SELECT_TO_SPEAK,
        // 「扫码与付款码」一族（系统 / 微信 / 支付宝）：在「截屏与识别」tab 内单独成组。
        GestureActionType.QR_SCAN,
        GestureActionType.WECHAT_SCAN,
        GestureActionType.ALIPAY_SCAN,
        GestureActionType.WECHAT_PAY_CODE,
        GestureActionType.ALIPAY_PAY_CODE,
        GestureActionType.VOICE_SEARCH,
        GestureActionType.VOICE_ASSISTANT,
        GestureActionType.VOICE_TODO,
        GestureActionType.LAUNCH_ASSISTANT,
        GestureActionType.CIRCLE_TO_SEARCH,
        -> GestureActionCategory.Intelligence

        // 4. 面板与启动 (Panels & Launchers)
        GestureActionType.OPEN_INDEX,
        GestureActionType.QUICK_LAUNCHER,
        GestureActionType.FINGERTIP_RING,
        GestureActionType.APP_RING_LAUNCHER,
        GestureActionType.QUICK_WHEEL,
        GestureActionType.TASK_SWITCHER,
        GestureActionType.APP_CAROUSEL_SWITCHER,
        GestureActionType.HONEYCOMB_LAUNCHER,
        GestureActionType.HOLOGRAPHIC_LAUNCHER,
        GestureActionType.QUICK_MENU,
        GestureActionType.QUICK_TOOLS_OVERLAY,
        GestureActionType.WIDGET_POPUP_OVERLAY,
        GestureActionType.FLOAT_COMPONENT,
        GestureActionType.OPEN_STASH_PANEL,
        GestureActionType.PIN_COLLAGE,
        GestureActionType.QUICK_TODO,
        GestureActionType.TODO_SIDEBAR,
        GestureActionType.TODO_RECOGNIZE,
        GestureActionType.OPEN_CLIPBOARD_PANEL,
        GestureActionType.OPEN_CLIPBOARD_FLOAT,
        GestureActionType.FILE_BROWSER,
        GestureActionType.SEARCH_PANEL,
        GestureActionType.VOLUME_PANEL,
        GestureActionType.AV_CONTROL_CENTER,
        GestureActionType.DUAL_RING_LAUNCHER,
        GestureActionType.MASTER_CLOAK,
        GestureActionType.SHAKE_MENU,
        GestureActionType.OPEN_LINK,
        -> GestureActionCategory.Panel

        // 5. 指针与高级 (Pointer & Advanced)
        GestureActionType.FLOATING_POINTER,
        GestureActionType.SCREEN_CONTROL,
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU,
        GestureActionType.POINTER_GESTURE_RECORDER,
        GestureActionType.POINTER_REALTIME_GESTURE,
        GestureActionType.REALTIME_PINCH,
        GestureActionType.REALTIME_SCROLL,
        GestureActionType.SIMULATE_POINTER_SWIPE,
        GestureActionType.SHELL_COMMAND_PANEL,
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.INJECT_TEXT,
        GestureActionType.COMPOSITE,
        GestureActionType.RUN_MACRO,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.FREEZER_PANEL,
        GestureActionType.REFREEZE,
        GestureActionType.REMIND,
        GestureActionType.REMIND_1M,
        GestureActionType.REMIND_3M,
        GestureActionType.REMIND_5M,
        GestureActionType.REMIND_10M,
        GestureActionType.REMIND_15M,
        GestureActionType.SNOOZE_OVERLAYS,
        GestureActionType.CLICK_PASSTHROUGH,
        GestureActionType.MOVE_SCREEN,
        -> GestureActionCategory.Pointer

        else -> GestureActionCategory.Other
    }

    private fun buildGesturePickerActions(
        trigger: GestureTriggerType,
        includePointerGestureActions: Boolean,
        includeCornerInnerZoneActions: Boolean,
    ): List<GestureAction> = buildList {
        if (includeCornerInnerZoneActions) {
            add(GestureAction.CornerInnerPinWheel)
            add(GestureAction.CornerInnerCancel)
        }
        if (!includeCornerInnerZoneActions) {
            add(GestureAction.None)
        }
        add(GestureAction.QuickLauncher())
        add(GestureAction.OpenIndex)
        add(GestureAction.RingLauncher)
        add(GestureAction.FingertipRing)
        add(GestureAction.QuickWheel())
        add(GestureAction.TaskSwitcher)
        add(GestureAction.HoneycombLauncher)
        add(GestureAction.HolographicLauncher)
        addAll(sharedCoreActions())
        if (includePointerGestureActions) {
            add(GestureAction.OpenFloatingPointerRadialMenu)
            add(GestureAction.PointerGestureRecorder)
            add(GestureAction.PointerRealtimeGesture)
            add(GestureAction.PointerPinchZoom)
            add(GestureAction.PointerRealtimeScroll)
            add(GestureAction.SimulatePointerSwipe())
        }
        add(GestureAction.SnoozeOverlays)
        // 「运行宏」：选中后由选择器弹二级列表挑一条宏（见 MacroPickDialog）。
        add(GestureAction.RunMacro())
        if (trigger == GestureTriggerType.SHORT_SINGLE_TAP) add(GestureAction.ClickPassthrough)
    }

    private fun buildQuickLauncherActions(): List<GestureAction> = buildList {
        add(GestureAction.QuickLauncher())
        add(GestureAction.OpenIndex)
        add(GestureAction.RingLauncher)
        add(GestureAction.FingertipRing)
        add(GestureAction.QuickWheel())
        add(GestureAction.TaskSwitcher)
        add(GestureAction.HoneycombLauncher)
        add(GestureAction.HolographicLauncher)
        addAll(sharedCoreActions())
        add(GestureAction.SnoozeOverlays)
        add(GestureAction.RunMacro())
    }

    private fun sharedCoreActions(): List<GestureAction> = listOf(
        // 1. 导航与系统 (Navigation & System)
        GestureAction.Back,
        GestureAction.Home,
        GestureAction.Recents,
        GestureAction.FloatNav,
        GestureAction.PreviousApp,
        GestureAction.FreeWindowCurrentApp(),
        GestureAction.XiaomiMiniWindow(),
        GestureAction.LongScreenshot,
        GestureAction.CloseCurrentApp,
        GestureAction.ForceStopCurrentApp,
        GestureAction.CurrentAppInfo,
        GestureAction.LockScreen,
        GestureAction.LockScreenAndSilenceRing,
        GestureAction.LockScreenAndMuteAll,
        GestureAction.PowerMenu,
        GestureAction.OpenNotifications,
        GestureAction.OpenQuickSettings,
        // 通知三件套：阅读最新一条 / 小窗阅读 / 清空通知栏，紧跟「打开通知栏与控制中心」。
        GestureAction.ReadLatestMessage,
        GestureAction.ReadLatestMessageInSmallWindow,
        GestureAction.ClearNotifications,
        GestureAction.KeepScreenOn,
        GestureAction.ScreenOffKeepAwake,
        GestureAction.TouchBlock,
        GestureAction.QuickShare,
        GestureAction.ScrollToTop,
        GestureAction.ScrollToBottom,
        GestureAction.PageScroll,

        // 「组合动作」：按顺序执行多个动作（自由组合）。
        GestureAction.Composite(),

        // 2. 开关与调节 (Controls & Media)
        GestureAction.ToggleWifi(),
        GestureAction.ToggleMobileData(),
        GestureAction.ToggleAirplane(),
        GestureAction.ToggleBluetooth(),
        GestureAction.ToggleHotspot(),
        GestureAction.ToggleLocation(),
        GestureAction.ToggleNfc(),
        GestureAction.ToggleSync(),
        GestureAction.OpenInternetPanel,
        GestureAction.Flashlight(),
        GestureAction.ToggleAutoBrightness(),
        GestureAction.ToggleDarkMode(),
        GestureAction.ToggleDnd(),
        GestureAction.TimedDnd,
        GestureAction.ToggleAutoRotate(),
        GestureAction.ForcePortrait,
        GestureAction.ForceLandscape,
        GestureAction.AdjustBrightness(),
        GestureAction.AdjustVolume,
        GestureAction.VolumeUp,
        GestureAction.VolumeDown,
        GestureAction.OpenVolumeSlider,
        GestureAction.OpenVolumePanel,
        GestureAction.AvControlCenter(),
        GestureAction.DualRingLauncher,
        GestureAction.MasterCloak,
        GestureAction.ToggleMute(),
        GestureAction.RingerRing(),
        GestureAction.RingerVibrate(),
        GestureAction.RingerSilent(),
        GestureAction.MicrophoneMenu,
        GestureAction.MediaPlayPause,
        GestureAction.MediaPrevious,
        GestureAction.MediaNext,
        GestureAction.MediaMute(),
        GestureAction.MusicRecognition,
        GestureAction.ToggleShakeGesture(),
        GestureAction.ToggleFloatBall(),
        GestureAction.ToggleDock,
        GestureAction.ToggleDockEnabled,
        GestureAction.DockAppDrawer,
        GestureAction.ToggleMultiTouch(),
        GestureAction.MoveFloatBall,
        GestureAction.SwitchInputMethod,
        GestureAction.CycleInputMethod,

        // 3. 截屏与识别 (Capture, OCR & Assistant)
        GestureAction.Screenshot,
        GestureAction.RegionalScreenshotPick,
        GestureAction.FullscreenScreenshotPick,
        GestureAction.ClipboardPick,
        GestureAction.SmartScreenshot,
        GestureAction.ScreenDraw,
        GestureAction.PinToScreen,
        GestureAction.GalleryImageEdit,
        GestureAction.ScreenRecord,
        GestureAction.ScreenSearch,
        GestureAction.ScreenTranslate,
        // 「屏幕取色」原先只藏在快捷菜单里，提成动作后与其它取词/识图动作同类相邻。
        GestureAction.ScreenColorPicker,
        GestureAction.UniversalCopy,
        GestureAction.ForegroundActivityInspector,
        GestureAction.Magnifier,
        GestureAction.SelectToSpeak,
        GestureAction.VoiceSearch,
        GestureAction.VoiceAssistant,
        GestureAction.VoiceTodo,
        GestureAction.LaunchAssistant,
        GestureAction.CircleToSearch,
        // 「扫码与付款码」一族（系统 / 微信 / 支付宝）相邻，放在「截屏与识别」末尾。
        GestureAction.QrScan,
        GestureAction.WechatScan,
        GestureAction.AlipayScan,
        GestureAction.WechatPayCode,
        GestureAction.AlipayPayCode,

        // 4. 面板与启动器 (Panels & Launchers)
        GestureAction.QuickMenu,
        GestureAction.QuickToolsOverlay,
        GestureAction.WidgetPopupOverlay(),
        GestureAction.FloatComponent(),
        GestureAction.StashPanel,
        GestureAction.PinCollage,
        GestureAction.QuickTodo,
        GestureAction.TodoSidebar,
        GestureAction.TodoRecognize,
        GestureAction.FileBrowser,
        GestureAction.SearchPanel,
        GestureAction.VolumePanel,
        GestureAction.OpenShakeMenu(),
        GestureAction.AppCarouselSwitcher,
        GestureAction.OpenLink(url = ""),

        // 5. 指针与高级工具 (Pointer & Advanced)
        GestureAction.FloatingPointer,
        GestureAction.MoveScreen,
        GestureAction.ScreenControl,
        GestureAction.ShellCommandPanel,
        GestureAction.ExecuteShellCommand(),
        // 「注入文本」：面板或单条绑定。原来只进了动作库树、没进这张选择器清单，
        // 所以手势 / 轮盘里根本选不到它。
        GestureAction.InjectText(),
        GestureAction.TextUndo,
        GestureAction.TextRedo,
        GestureAction.TextCopy,
        GestureAction.TextCut,
        GestureAction.ClipboardPaste,
        GestureAction.SelectBeforeCursor,
        GestureAction.TextSelectAll,
        GestureAction.SelectAfterCursor,
        GestureAction.TextDelete,
        GestureAction.TextClearAll,
        GestureAction.TextClearBeforeCursor,
        GestureAction.SelectWordAtCursor,
        GestureAction.EditToolbar,
        GestureAction.MoveCursor(),

        GestureAction.SimulateKeyEvent(),
        GestureAction.FreezerPanel,
        GestureAction.Refreeze,
        GestureAction.Remind,
    )
}

/**
 * 把「无」放到列表头（已存在则不重复）。
 *
 * 快捷启动器目录不含 [GestureAction.None]：多选「添加条目」页面没有“无”的语义。
 * 槽位单选页需要它，所以由调用方在**过滤前**补进来 —— 这样搜索时它和其它动作一样
 * 走标签 / 拼音匹配（例如「wu」），而不是单独判一次文案。
 */
fun List<GestureAction>.withNonePinnedAtTop(): List<GestureAction> =
    if (any { it.type == GestureActionType.NONE }) this else listOf(GestureAction.None) + this
