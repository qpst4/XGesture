package com.slideindex.app.ui.picker

import com.slideindex.app.gesture.GestureActionType

/**
 * 「这个动作选中后还要再配一步」的唯一真相源。
 *
 * 动作选择器的蓝点（`actionHasDetailParams`）和动作详情页的 `needsParams`
 * （「该动作在绑定时配置」提示）都读这里，避免两份手写清单继续漂移。
 *
 * 带 `modeOptions` 的开关动作（切换 / 打开 / 关闭菜单）由选择器自身单独判真；
 * 这里只收会再弹二级选择器或配置页的动作。
 */
val GestureActionType.needsConfigOnBind: Boolean
    get() = when (this) {
        GestureActionType.QUICK_LAUNCHER,
        GestureActionType.QUICK_WHEEL,
        GestureActionType.WIDGET_POPUP_OVERLAY,
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.OPEN_LINK,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.RUN_MACRO,
        GestureActionType.COMPOSITE,
        GestureActionType.INJECT_TEXT,
        GestureActionType.MOVE_CURSOR,
        GestureActionType.XIAOMI_MINI_WINDOW,
        GestureActionType.SHAKE_MENU,
        -> true
        else -> false
    }

/**
 * 动作详情页里直接展开设置卡（没有独立设置页导航行）的动作。
 *
 * 与 `ActionDetailScreen` 的 `when (entry.type)` 分支保持一致；有这些分支的动作即使没有
 * 「打开设置」行，也属于「有配置项」。
 */
val GestureActionType.hasInlineDetailSettings: Boolean
    get() = when (this) {
        GestureActionType.FREE_WINDOW_CURRENT_APP,
        GestureActionType.ADJUST_VOLUME,
        GestureActionType.ADJUST_BRIGHTNESS,
        GestureActionType.SCREENSHOT,
        GestureActionType.REMIND,
        GestureActionType.LOCK_SCREEN,
        GestureActionType.PREVIOUS_APP,
        GestureActionType.TASK_SWITCHER,
        GestureActionType.PAGE_SCROLL,
        GestureActionType.MAGNIFIER,
        GestureActionType.MOVE_SCREEN,
        GestureActionType.APP_CAROUSEL_SWITCHER,
        GestureActionType.FLOAT_NAV,
        GestureActionType.SCREEN_DRAW,
        GestureActionType.CYCLE_INPUT_METHOD,
        GestureActionType.SWITCH_INPUT_METHOD,
        GestureActionType.CIRCLE_TO_SEARCH,
        GestureActionType.MUSIC_RECOGNITION,
        -> true
        else -> false
    }
