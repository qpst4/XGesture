package com.slideindex.app.ui

import androidx.annotation.StringRes
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.picker.GestureActionCatalog
import com.slideindex.app.ui.picker.GestureActionCategory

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
) {
    /** 只能在某个入口里执行的动作：指针专属、角落内圈、晃动菜单。 */
    val isEntryOnly: Boolean
        get() = special == ActionSpecialMark.POINTER ||
            special == ActionSpecialMark.CORNER ||
            special == ActionSpecialMark.SHAKE
}

object ActionCenterCatalog {

    /** 明确不进动作中心的类型：无操作、需要目标选择器的启动动作、提醒的旧变体。 */
    private val excludedTypes: Set<GestureActionType> = buildSet {
        add(GestureActionType.NONE)
        add(GestureActionType.LAUNCH_APP)
        add(GestureActionType.LAUNCH_SHORTCUT)
        // 与「无」同类：只在单击触发时出现的“不消费点击”选项，不属于可绑定的动作。
        add(GestureActionType.CLICK_PASSTHROUGH)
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

    /** 详情页需要先填参数、且能填参数的动作。 */
    private val paramTypes: Set<GestureActionType> = setOf(
        GestureActionType.OPEN_LINK,
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.RUN_MACRO,
        GestureActionType.QUICK_LAUNCHER,
        GestureActionType.QUICK_WHEEL,
        GestureActionType.WIDGET_POPUP_OVERLAY,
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
     */
    val entries: List<BuiltInActionEntry> = run {
        val orderIndex = GestureActionCatalog.actionDisplayOrder()
            .withIndex()
            .associate { (index, type) -> type to index }
        GestureActionType.entries
            .asSequence()
            .filterNot { it in excludedTypes }
            .sortedBy { orderIndex[it] ?: Int.MAX_VALUE }
            .map(::buildEntry)
            .toList()
    }

    private val byType: Map<GestureActionType, BuiltInActionEntry> =
        entries.associateBy { it.type }

    fun entryOf(type: GestureActionType): BuiltInActionEntry? = byType[type]

    private fun buildEntry(type: GestureActionType): BuiltInActionEntry {
        val sample = GestureAction.from(type, "")
        val special = specialMarks[type]
        val category = when {
            // 提醒在选择器里被归到“指针与高级”，动作中心放“其他”更直观。
            type == GestureActionType.REMIND -> GestureActionCategory.Other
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
            needsParams = type in paramTypes,
            testKind = if (disabledReason != null) ActionTestKind.DISABLED else testKind,
            testDisabledReasonRes = disabledReason,
        )
    }
}
