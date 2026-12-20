package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.data.AppInfo
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.settings.AppSettings

/** 圆环手写检索的一条候选。应用、动作、组件、组合、宏与「我的直达」共用同一模型。 */
data class RingLauncherSearchCandidate(
    /** 稳定条目 key（`app:<target>` / `action:<TYPE>` / ... / `direct:<id>`）。 */
    val key: String,
    /** 原名；别名只参与匹配，不替换显示名。 */
    val title: String,
    /** 别名或分类说明，供副标题展示。 */
    val subtitle: String = "",
    /**
     * 点击/执行时交给圆环原启动链路的条目。
     * 应用与「我的直达」走 QuickLauncherItem；库条目编码成 ACTION。
     */
    val item: QuickLauncherItem,
    /** true = 命中后打开配置页而不是立即执行（由宿主按当场偏好判断）。 */
    val opensConfig: Boolean = false,
)

/** 一次检索请求。应用列表、我的直达列表与设置都由调用方取好快照后传入。 */
data class RingLauncherSearchRequest(
    /** 手写识别/输入框里的查询；只包含字母与数字。 */
    val query: String,
    val apps: List<AppInfo>,
    val activityShortcuts: List<ActivityShortcut>,
    val settings: AppSettings,
    /** 圆环中心 + 槽位所需的最多候选数（含中心那一项）。 */
    val maxResults: Int,
)

/**
 * 圆环手写检索的宿主能力。
 *
 * 动作目录、别名、隐藏、打开配置等都在 `:app`，`:feature:overlay-panels` 不反向依赖它；
 * 由圆环的各个入口构造实现后传入（见 `RingLauncherOverlayWindow.show(searchHost = ...)`）。
 */
interface RingLauncherSearchHost {
    /**
     * 在后台线程执行；返回已按搜索面板规则统一排序（应用、动作、组件同级混排）的候选。
     * 未接线或读取失败时应返回空列表，而不是抛异常。
     */
    fun search(request: RingLauncherSearchRequest): List<RingLauncherSearchCandidate>

    /** 打开该条目的配置页；返回 true 表示已接管，调用方不再执行。 */
    fun openConfig(key: String): Boolean
}
