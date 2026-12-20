package com.slideindex.app.overlay.searchpanel

/**
 * 搜索面板「库（动作与组件）」的一条候选。
 *
 * 由 app 侧算好再注入面板：动作的中文名与执行入口都在 `:app`（`gestureActionLabelText` /
 * `ActionInvocation` / `ActionConfigActivity`），`:feature:overlay-panels` 不能反向依赖它。
 */
data class SearchPanelLibraryEntry(
    /** `action:<TYPE>` / `composite:<id>` / `macro:<id>` / `component:<type>` / `direct:<id>`。 */
    val key: String,
    /** 结果显示原名（不是别名）。 */
    val title: String,
    /** 副标题：别名，或条目的种类说明。 */
    val subtitle: String = "",
    /** 点击时打开配置页（否则立即执行）。 */
    val opensConfig: Boolean = false,
)
