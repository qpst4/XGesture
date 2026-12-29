package com.slideindex.app.ui

import androidx.annotation.StringRes
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.picker.GestureActionCatalog
import com.slideindex.app.ui.picker.GestureActionCategory
import com.slideindex.app.ui.picker.needsConfigOnBind
import com.slideindex.app.ui.picker.hasInlineDetailSettings
import com.slideindex.app.ui.navigation.actionDetailSettingsRoute
import com.slideindex.app.widget.component.BuiltinComponentCatalog

/** 动作只在某个入口里才有意义的标记；详情页据此禁用测试并给提示。 */
enum class ActionSpecialMark(@StringRes val badgeRes: Int) {
    POINTER(R.string.action_center_badge_pointer),
    CORNER(R.string.action_center_badge_corner),
    SINGLE_TAP(R.string.action_center_badge_single_tap),
    SHAKE(R.string.action_center_badge_shake),
}

/** 详情页“测试”区怎么渲染。 */
enum class ActionTestKind {
    DIRECT,
    OPEN_LINK,
    SHELL,
    KEY,
    REMIND,
    DISABLED,
}

/** 「启动与面板」白名单：有独立配置页的 8 个启动器 / 面板（与动作详情的「打开配置」一致）。 */
internal val LaunchPanelTypes: Set<GestureActionType> = setOf(
    GestureActionType.OPEN_INDEX,
    GestureActionType.QUICK_LAUNCHER,
    GestureActionType.HONEYCOMB_LAUNCHER,
    GestureActionType.APP_RING_LAUNCHER,
    GestureActionType.HOLOGRAPHIC_LAUNCHER,
    GestureActionType.WIDGET_POPUP_OVERLAY,
    GestureActionType.QUICK_WHEEL,
    GestureActionType.SHELL_COMMAND_PANEL,
)

/**
 * 库「动作」页的分段：六个分类 + 一个「仅特定入口」。
 *
 * 面板排第一是产品判断：它的开头正是那批启动器 / 面板，等于“面板置顶”。
 * [ADVANCED] 对应 [GestureActionCategory.Pointer] 去掉指针专属动作后的剩余内容，故改名。
 */
enum class ActionCenterTab(
    @StringRes val labelRes: Int,
    val category: GestureActionCategory?,
) {
    PANEL(R.string.action_category_panel, GestureActionCategory.Panel),
    NAVIGATION(R.string.action_category_navigation, GestureActionCategory.Navigation),
    CONTROLS(R.string.action_category_controls, GestureActionCategory.Controls),
    INTELLIGENCE(R.string.action_category_intelligence, GestureActionCategory.Intelligence),
    ADVANCED(R.string.action_category_advanced_tools, GestureActionCategory.Pointer),
    OTHER(R.string.action_category_other, GestureActionCategory.Other),
    ENTRY_ONLY(R.string.action_center_section_special, null),
    ;

    fun contains(entry: BuiltInActionEntry): Boolean = when (this) {
        ENTRY_ONLY -> entry.isEntryOnly
        // 白名单里的启动器 / 面板只出现在面板 tab（Shell 命令面板虽然分类属指针）。
        ADVANCED -> !entry.isEntryOnly && (entry.category == GestureActionCategory.Pointer || entry.category == GestureActionCategory.TextEditing) && entry.type !in LaunchPanelTypes
        PANEL -> entry.type in LaunchPanelTypes ||
            (entry.category == GestureActionCategory.Panel && !entry.isEntryOnly)
        else -> entry.type !in LaunchPanelTypes &&
            entry.category == category &&
            !entry.isEntryOnly
    }
}

/**
 * 动作中心的一格。
 *
 * 这里刻意不维护“动作清单”：从 [GestureActionType] 全量生成，新增动作类型会自动出现；
 * sample 用 [GestureAction.from] 的默认值，只用于展示与测试，不写回绑定。
 */
data class BuiltInActionEntry(
    val type: GestureActionType,
    val sample: GestureAction,
    val category: GestureActionCategory,
    val special: ActionSpecialMark?,
    val needsParams: Boolean,
    val testKind: ActionTestKind,
    @StringRes val testDisabledReasonRes: Int? = null,
    /**
     * 「微件组件」按 [BuiltinComponentCatalog.ALL] 展开后的组件类型；其它动作为 null。
     *
     * 同一个 [type] 因此可能对应多条 entry，凡是以 type 当 key 的集合都必须改用 [key]，
     * 否则两条「微件组件」会互相覆盖（只剩最后一条）。
     */
    val componentType: String? = null,
) {
    /** 列表 / 映射的唯一键：type 之外还要带 componentType。 */
    val key: String
        get() = componentType?.let { "${type.name}::$it" } ?: type.name

    /** 只能在某个入口里执行的动作：指针专属、角落内圈、晃动菜单。 */
    val isEntryOnly: Boolean
        get() = special == ActionSpecialMark.POINTER ||
            special == ActionSpecialMark.CORNER ||
            special == ActionSpecialMark.SHAKE
}


/** 导航 tab 的分区。 */
private val NavigationGroups: List<Pair<Int, List<GestureActionType>>> = listOf(
    R.string.action_group_nav_window to listOf(
        // 「无」与「点击穿透」放第一张卡最前面，最好找。
        GestureActionType.NONE, GestureActionType.CLICK_PASSTHROUGH,
        GestureActionType.BACK, GestureActionType.HOME, GestureActionType.RECENTS,
        GestureActionType.FLOAT_NAV, GestureActionType.PREVIOUS_APP,
        GestureActionType.FREE_WINDOW_CURRENT_APP, GestureActionType.XIAOMI_MINI_WINDOW,
        GestureActionType.CLOSE_CURRENT_APP, GestureActionType.FORCE_STOP_CURRENT_APP,
        GestureActionType.CURRENT_APP_INFO,
    ),
    R.string.action_group_nav_system to listOf(
        GestureActionType.LOCK_SCREEN, GestureActionType.LOCK_SCREEN_AND_SILENCE_RING,
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL, GestureActionType.POWER_MENU,
        GestureActionType.OPEN_NOTIFICATIONS, GestureActionType.OPEN_QUICK_SETTINGS,
        GestureActionType.READ_LATEST_MESSAGE, GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW,
        GestureActionType.CLEAR_NOTIFICATIONS, GestureActionType.KEEP_SCREEN_ON,
        GestureActionType.SCREEN_OFF_KEEP_AWAKE, GestureActionType.TOUCH_BLOCK,
        GestureActionType.QUICK_SHARE,
    ),
    R.string.action_group_nav_scroll to listOf(
        GestureActionType.SCROLL_TO_TOP, GestureActionType.SCROLL_TO_BOTTOM,
        GestureActionType.PAGE_SCROLL,
    ),
)

/** 开关 tab 的分区。 */
private val ControlsGroups: List<Pair<Int, List<GestureActionType>>> = listOf(
    R.string.action_group_ctrl_network to listOf(
        GestureActionType.TOGGLE_WIFI, GestureActionType.TOGGLE_MOBILE_DATA,
        GestureActionType.TOGGLE_AIRPLANE, GestureActionType.TOGGLE_BLUETOOTH,
        GestureActionType.TOGGLE_HOTSPOT, GestureActionType.TOGGLE_LOCATION,
        GestureActionType.TOGGLE_NFC, GestureActionType.TOGGLE_SYNC,
        GestureActionType.OPEN_INTERNET_PANEL,
    ),
    R.string.action_group_ctrl_display to listOf(
        GestureActionType.ADJUST_BRIGHTNESS, GestureActionType.TOGGLE_AUTO_BRIGHTNESS,
        GestureActionType.TOGGLE_DARK_MODE, GestureActionType.TOGGLE_AUTO_ROTATE,
        GestureActionType.FORCE_PORTRAIT, GestureActionType.FORCE_LANDSCAPE,
        GestureActionType.FLASHLIGHT,
    ),
    R.string.action_group_ctrl_volume to listOf(
        GestureActionType.ADJUST_VOLUME, GestureActionType.VOLUME_UP, GestureActionType.VOLUME_DOWN,
        GestureActionType.OPEN_VOLUME_SLIDER, GestureActionType.OPEN_VOLUME_PANEL,
        GestureActionType.AV_CONTROL_CENTER,
        GestureActionType.TOGGLE_MUTE, GestureActionType.RINGER_RING,
        GestureActionType.RINGER_VIBRATE, GestureActionType.RINGER_SILENT,
        GestureActionType.MICROPHONE_MENU, GestureActionType.MEDIA_PLAY_PAUSE,
        GestureActionType.MEDIA_PREVIOUS, GestureActionType.MEDIA_NEXT, GestureActionType.MEDIA_MUTE,
        GestureActionType.MUSIC_RECOGNITION,
        // 勿扰与闹钟提醒按用户要求归到这里（都跟声音/提醒相关）。
        GestureActionType.TOGGLE_DND, GestureActionType.TIMED_DND, GestureActionType.REMIND,
    ),
    R.string.action_group_ctrl_input to listOf(
        // 顺序由用户指定：输入法 → 悬浮球 → 晃动 → 全局触控。
        GestureActionType.SWITCH_INPUT_METHOD, GestureActionType.CYCLE_INPUT_METHOD,
        GestureActionType.TOGGLE_FLOAT_BALL, GestureActionType.MOVE_FLOAT_BALL,
        GestureActionType.TOGGLE_DOCK, GestureActionType.TOGGLE_DOCK_ENABLED,
        GestureActionType.DOCK_APP_DRAWER,
        GestureActionType.TOGGLE_SHAKE_GESTURE, GestureActionType.TOGGLE_MULTI_TOUCH,
    ),
)

/** 截屏 tab 的分区。 */
private val CaptureGroups: List<Pair<Int, List<GestureActionType>>> = listOf(
    R.string.action_group_cap_capture to listOf(
        GestureActionType.SCREENSHOT, GestureActionType.SMART_SCREENSHOT,
        GestureActionType.SCREEN_DRAW, GestureActionType.SCREEN_RECORD,
        GestureActionType.PIN_TO_SCREEN, GestureActionType.LONG_SCREENSHOT,
    ),
    R.string.action_group_cap_ocr to listOf(
        // 区域 / 全屏截图取词本质是识别，跟截图放在一起会让人以为只是截图。
        GestureActionType.REGIONAL_SCREENSHOT_PICK, GestureActionType.FULLSCREEN_SCREENSHOT_PICK,
        // 剪贴板取词与两个截图取词共用一套取词面板。
        GestureActionType.CLIPBOARD_PICK,
        GestureActionType.SCREEN_SEARCH, GestureActionType.SCREEN_TRANSLATE,
        // 「屏幕取色」：从快捷菜单里提出来，跟取词/翻译放在同一张「识别与翻译」卡。
        GestureActionType.SCREEN_COLOR_PICKER,
        GestureActionType.UNIVERSAL_COPY, GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR,
        GestureActionType.MAGNIFIER, GestureActionType.SELECT_TO_SPEAK,
        GestureActionType.GALLERY_IMAGE_EDIT,
    ),
    R.string.action_group_cap_assistant to listOf(
        GestureActionType.VOICE_SEARCH, GestureActionType.VOICE_ASSISTANT,
        GestureActionType.VOICE_TODO,
        GestureActionType.LAUNCH_ASSISTANT, GestureActionType.CIRCLE_TO_SEARCH,
    ),
    R.string.action_group_cap_scan to listOf(
        // 扫码与付款码：系统 / 微信 / 支付宝；扫码在前、付款码在后。放最下面，不打扰既有分组。
        GestureActionType.QR_SCAN, GestureActionType.WECHAT_SCAN, GestureActionType.ALIPAY_SCAN,
        GestureActionType.WECHAT_PAY_CODE, GestureActionType.ALIPAY_PAY_CODE,
    ),
)

/** 高级工具 tab 的分区。 */
private val AdvancedGroups: List<Pair<Int, List<GestureActionType>>> = listOf(
    R.string.text_editing_category to listOf(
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
    ),
    R.string.action_group_adv_exec to listOf(
        GestureActionType.EXECUTE_SHELL_COMMAND, GestureActionType.INJECT_TEXT,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.COMPOSITE, GestureActionType.RUN_MACRO,
        GestureActionType.SNOOZE_OVERLAYS,
    ),
    R.string.action_group_adv_system to listOf(
        GestureActionType.FLOATING_POINTER, GestureActionType.SCREEN_CONTROL,
        GestureActionType.FREEZER_PANEL, GestureActionType.REFREEZE,
        GestureActionType.MOVE_SCREEN,
    ),
)

object ActionCenterCatalog {

    /** 明确不进动作中心的类型：无操作、需要目标选择器的启动动作、提醒的旧变体。 */
    private val excludedTypes: Set<GestureActionType> = buildSet {
        add(GestureActionType.LAUNCH_APP)
        add(GestureActionType.LAUNCH_SHORTCUT)
        // 组合动作的构建块与失效引用：单独存在没有意义（引用删掉后标签会显示「已删除」）。
        add(GestureActionType.COMPOSITE_REF)
        add(GestureActionType.DELAY)
        // 旧「剪贴板小窗」已被微件剪贴板替代，从动作列表隐藏（保留 enum 与执行兼容老配置）。
        add(GestureActionType.OPEN_CLIPBOARD_FLOAT)
        // 侧边面板统一为「侧边面板」动作；旧的直开剪贴板页签保留执行但不再作为可选项。
        add(GestureActionType.OPEN_CLIPBOARD_PANEL)
        addAll(GestureAction.legacyRemindTypes)
    }


    /** 只在特定入口里有意义的动作。 */
    private val specialMarks: Map<GestureActionType, ActionSpecialMark> = mapOf(
        GestureActionType.SIMULATE_POINTER_SWIPE to ActionSpecialMark.POINTER,
        GestureActionType.POINTER_GESTURE_RECORDER to ActionSpecialMark.POINTER,
        GestureActionType.POINTER_REALTIME_GESTURE to ActionSpecialMark.POINTER,
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU to ActionSpecialMark.POINTER,
        GestureActionType.REALTIME_PINCH to ActionSpecialMark.POINTER,
        GestureActionType.REALTIME_SCROLL to ActionSpecialMark.POINTER,
        GestureActionType.CORNER_INNER_CANCEL to ActionSpecialMark.CORNER,
        GestureActionType.CORNER_INNER_PIN_WHEEL to ActionSpecialMark.CORNER,
        GestureActionType.CLICK_PASSTHROUGH to ActionSpecialMark.SINGLE_TAP,
        GestureActionType.SHAKE_MENU to ActionSpecialMark.SHAKE,
    )

    /** 只能由特定入口执行、通用执行器会直接返回 false 的动作。 */
    private val contextOnlyTypes: Set<GestureActionType> = setOf(
        GestureActionType.FINGERTIP_RING,
        GestureActionType.REGIONAL_SCREENSHOT_PICK,
        GestureActionType.MOVE_SCREEN,
    )

    /**
     * 全量条目，顺序与「选择操作类型」页同一份手排顺序（[GestureActionCatalog.actionDisplayOrder]）：
     * 同类动作相邻（如音量一族），新增动作只需加进选择器列表，两处自动一致。
     *
     * 「微件组件」会按 [BuiltinComponentCatalog.ALL] 原地展开成多条（「微件组件 · 热点资讯」/
     * 「微件组件 · 通知聚合」…），与选择器的展开规则一致，不必再进二级选择框。
     */
    val entries: List<BuiltInActionEntry> = run {
        val orderIndex = GestureActionCatalog.actionDisplayOrder()
            .withIndex()
            .associate { (index, type) -> type to index }
        GestureActionType.entries
            .asSequence()
            .filterNot { it in excludedTypes }
            .sortedBy { orderIndex[it] ?: Int.MAX_VALUE }
            .flatMap { type -> buildEntries(type) }
            .toList()
    }

    /** 同一个 type 可能有多条（见 [BuiltInActionEntry.componentType]），所以 value 是列表。 */
    private val entriesByType: Map<GestureActionType, List<BuiltInActionEntry>> =
        entries.groupBy { it.type }

    /** 取该类型的默认条目（展开后的第一条，如「微件组件」= 热点资讯）。 */
    fun entryOf(type: GestureActionType): BuiltInActionEntry? = entriesByType[type]?.firstOrNull()

    /**
     * 按类型 + 组件取条目：详情页从导航参数恢复「微件组件 · 通知聚合」时用。
     *
     * [componentType] 为空（旧深链 / 只带 actionType）或未登记时退回该类型的默认条目。
     */
    fun entryOf(type: GestureActionType, componentType: String?): BuiltInActionEntry? {
        val candidates = entriesByType[type].orEmpty()
        if (componentType.isNullOrBlank()) return candidates.firstOrNull()
        return candidates.firstOrNull { it.componentType == componentType } ?: candidates.firstOrNull()
    }


    /** 只能在特定入口执行的动作（指针专属 6 + 角落内圈 2 + 晃动菜单 1），供选择器复用。 */
    private val entryOnlyTypes: Set<GestureActionType> = setOf(
        GestureActionType.SIMULATE_POINTER_SWIPE,
        GestureActionType.POINTER_GESTURE_RECORDER,
        GestureActionType.POINTER_REALTIME_GESTURE,
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU,
        GestureActionType.REALTIME_PINCH,
        GestureActionType.REALTIME_SCROLL,
        GestureActionType.CORNER_INNER_CANCEL,
        GestureActionType.CORNER_INNER_PIN_WHEEL,
        GestureActionType.SHAKE_MENU,
    )

    fun isEntryOnly(type: GestureActionType): Boolean = type in entryOnlyTypes

    /**
     * 动作类型最终落在哪个 tab。
     *
     * 库里没有收录、或该 tab 的分组表没有覆盖到的动作，统一归到「其他」tab，
     * 而不是在每个 tab 底下生成一个「其他」分组。
     */
    fun tabFor(type: GestureActionType): ActionCenterTab {
        val entry = entryOf(type) ?: return ActionCenterTab.OTHER
        val tab = ActionCenterTab.entries.firstOrNull { it.contains(entry) } ?: return ActionCenterTab.OTHER
        if (tab == ActionCenterTab.OTHER) return tab
        val covered = subGroups(tab, listOf(entry), includeFallback = false).isNotEmpty()
        return if (covered) tab else ActionCenterTab.OTHER
    }

    /** 动作类型 → 库的 tab（面板与启动 / 导航… / 仅特定入口）。 */
    fun tabOf(type: GestureActionType): ActionCenterTab? {
        val entry = entryOf(type) ?: return null
        return ActionCenterTab.entries.firstOrNull { it.contains(entry) }
    }

    /**
     * 把一批类型映射成库的 entry 列表（顺序沿用库的排序）。
     *
     * 每个类型只返回一条：调用方（动作选择器）自己会把「微件组件」按组件展开，
     * 若这里再把目录里的两条组件 entry 交出去，同一 type 的动作会被重复铺两遍。
     */
    fun entriesOfTypes(types: Collection<GestureActionType>): List<BuiltInActionEntry> {
        if (types.isEmpty()) return emptyList()
        val wanted = types.toSet()
        return entries.filter { it.type in wanted }.distinctBy { it.type }
    }


    /**
     * 某个 tab 内的分区：标题资源 + 条目。0 表示不加标题（单段）。
     * 面板 tab 分「启动与面板 / 其它面板」；命中不到分区的条目落到「其它」。
     */
    fun subGroups(
        tab: ActionCenterTab,
        entries: List<BuiltInActionEntry>,
        /** false = 不把未覆盖的动作塞进「其他」分组（选择器改用「其他」tab）。 */
        includeFallback: Boolean = true,
    ): List<Pair<Int, List<BuiltInActionEntry>>> {
        if (entries.isEmpty()) return emptyList()
        if (tab == ActionCenterTab.ENTRY_ONLY) return listOf(0 to entries)
        if (tab == ActionCenterTab.PANEL) {
            val components = entries.filter { it.type == GestureActionType.FLOAT_COMPONENT }
            val launch = entries.filter { it.type in LaunchPanelTypes }
            val rest = entries.filterNot {
                it.type == GestureActionType.FLOAT_COMPONENT || it.type in LaunchPanelTypes
            }
            return buildList {
                if (launch.isNotEmpty()) add(R.string.action_center_panel_launch to launch)
                if (components.isNotEmpty()) add(R.string.builtin_component_gallery_title to components)
                if (rest.isNotEmpty()) add(R.string.action_center_panel_other to rest)
            }
        }
        val groups = when (tab) {
            ActionCenterTab.NAVIGATION -> NavigationGroups
            ActionCenterTab.CONTROLS -> ControlsGroups
            ActionCenterTab.INTELLIGENCE -> CaptureGroups
            ActionCenterTab.ADVANCED -> AdvancedGroups
            else -> emptyList()
        }
        if (groups.isEmpty()) return listOf(0 to entries)
        // 同一 type 可能有多条（「微件组件」按组件展开），不能 associateBy 折叠成一条。
        val byType = entries.groupBy { it.type }
        val claimed = groups.flatMap { it.second }.toSet()
        return buildList {
            groups.forEach { (titleRes, types) ->
                // 顺序以分组里声明的为准，不受选择器全局排序影响。
                val items = types.flatMap { byType[it].orEmpty() }
                if (items.isNotEmpty()) add(titleRes to items)
            }
            val rest = entries.filterNot { it.type in claimed }
            if (includeFallback && rest.isNotEmpty()) add(R.string.action_group_other to rest)
        }
    }

    /**
     * 单个动作类型 → 一条或多条 entry。
     *
     * 只有「微件组件」会按 [BuiltinComponentCatalog.ALL] 展开：占位动作本身默认是热点资讯，
     * 不展开就选不到通知聚合。展开后每条都带自己的 [GestureAction.FloatComponent]，
     * 详情页 / 测试 / 标签因此都指向具体组件。
     */
    private fun buildEntries(type: GestureActionType): List<BuiltInActionEntry> =
        if (type == GestureActionType.FLOAT_COMPONENT) {
            BuiltinComponentCatalog.ALL.map { spec -> buildEntry(type, spec.type) }
        } else {
            listOf(buildEntry(type))
        }

    private fun buildEntry(
        type: GestureActionType,
        componentType: String? = null,
    ): BuiltInActionEntry {
        val sample = if (componentType != null) {
            GestureAction.FloatComponent(componentType)
        } else {
            GestureAction.from(type, "")
        }
        val special = specialMarks[type]
        val category = when {
            // 闹钟提醒按用户要求归到「开关与调节」，和音量 / 勿扰放在一起。
            type == GestureActionType.REMIND -> GestureActionCategory.Controls
            // 「无」与「点击穿透」放「导航与系统」，与选择器里一并可见。
            type == GestureActionType.NONE || type == GestureActionType.CLICK_PASSTHROUGH ->
                GestureActionCategory.Navigation
            // 指针家族统一归到“指针与高级”，避免实时缩放/滚动落到“其他”。
            special == ActionSpecialMark.POINTER -> GestureActionCategory.Pointer
            else -> GestureActionCatalog.categoryOf(sample)
        }
        val testKind = when (type) {
            GestureActionType.OPEN_LINK -> ActionTestKind.OPEN_LINK
            GestureActionType.EXECUTE_SHELL_COMMAND -> ActionTestKind.SHELL
            GestureActionType.SIMULATE_KEY_EVENT -> ActionTestKind.KEY
            GestureActionType.REMIND -> ActionTestKind.REMIND
            else -> ActionTestKind.DIRECT
        }
        val disabledReason = when {
            special == ActionSpecialMark.POINTER -> R.string.action_center_test_pointer_reason
            special == ActionSpecialMark.CORNER -> R.string.action_center_test_corner_reason
            special == ActionSpecialMark.SINGLE_TAP -> R.string.action_center_test_single_tap_reason
            special == ActionSpecialMark.SHAKE -> R.string.action_center_test_shake_reason
            type == GestureActionType.RUN_MACRO -> R.string.action_center_test_macro_reason
            type in contextOnlyTypes -> R.string.action_center_test_context_reason
            else -> null
        }
        return BuiltInActionEntry(
            type = type,
            sample = sample,
            category = category,
            special = special,
            // 内置动作页的蓝点 = 有配置项：选择时的二次配置、独立设置页、详情页内联设置卡，
            // 三种入口任一存在都算（与选择器格子的「选择时还有第二步」语义不同）。
            needsParams = type.needsConfigOnBind ||
                type.hasInlineDetailSettings ||
                actionDetailSettingsRoute(componentType, type) != null,
            testKind = if (disabledReason != null) ActionTestKind.DISABLED else testKind,
            testDisabledReasonRes = disabledReason,
            componentType = componentType,
        )
    }
}

/**
 * 动作详情页深链里的 payload。
 *
 * 可内联填参数的三类动作复制当前表单值；微件组件在目录里按组件展开成多条 entry，
 * 每条 sample 的 payload 就是 `componentType`，不带它时调度器会按空 payload 回退成
 * 「热点资讯」。其余动作没有单条 entry 自己的参数。
 */
fun actionDeeplinkPayload(entry: BuiltInActionEntry, builtAction: GestureAction?): String = when {
    entry.type == GestureActionType.FLOAT_COMPONENT -> entry.sample.payload
    entry.testKind == ActionTestKind.OPEN_LINK ||
        entry.testKind == ActionTestKind.SHELL ||
        entry.testKind == ActionTestKind.KEY -> builtAction?.payload.orEmpty()
    else -> ""
}
