package com.slideindex.app.overlay.searchpanel

import com.slideindex.app.gesture.GestureActionType

/**
 * 搜索面板「库（动作与组件）」的一条候选。
 *
 * 由 app 侧算好再注入面板：动作的中文名与执行入口都在 `:app`（`gestureActionLabelText` /
 * `ActionInvocation` / `ActionConfigActivity`），`:feature:overlay-panels` 不能反向依赖它。
 */
data class SearchPanelLibraryEntry(
    val type: GestureActionType,
    /** 结果显示原名（不是别名）。 */
    val title: String,
    /** 设过别名时显示在副标题；同时也用于匹配。 */
    val alias: String,
    /** 点击时打开配置页（否则立即执行）。 */
    val opensConfig: Boolean,
)
