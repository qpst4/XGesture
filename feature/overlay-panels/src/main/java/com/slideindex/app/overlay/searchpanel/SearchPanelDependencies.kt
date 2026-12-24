package com.slideindex.app.overlay.searchpanel

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.data.AppInfo
import com.slideindex.app.freezer.FreezerAppState
import com.slideindex.app.search.files.DeviceFileEntry
import com.slideindex.app.search.settings.SystemSettingsSearchEntry
import com.slideindex.app.search.shortcuts.ShortcutSearchEntry
import com.slideindex.app.settings.AppSettings
import kotlinx.coroutines.flow.Flow

/** 搜索历史在 UI 侧的投影：查询词 + 当时实际使用的引擎 id（旧记录为 null）。 */
data class SearchHistoryItem(
    val query: String,
    val engineId: String?,
)

/**
 * 搜索面板这一个子系统需要的宿主能力。
 *
 * 之前这 20 个能力是 20 个散在 `PanelRuntimeHooks` 里的 `@Volatile var`，`:app` 在
 * `onCreate` 里逐个赋值。问题不是"静态"，而是**它们没有归属**：
 * - 忘了接一个，编译不报、运行不崩，功能静默降级（剪贴板面板就是这么丢的）；
 * - 想知道"搜索面板到底依赖什么"，得把整个模块 grep 一遍；
 * - 写测试时要一个个伪造静态槽位。
 *
 * 现在收敛成一个对象：`:app` 构造一次、整体注入；面板侧只认这个类型。
 * 下一步（等面板窗口从 object 变成实例）再把它改成构造参数，彻底去掉静态入口。
 */
class SearchPanelDependencies {

    // ---------------------------------------------------------------- 搜索历史

    var recordSearchHistory: ((Context, String, String?) -> Unit)? = null
    var searchHistoryQueries: (() -> Flow<List<SearchHistoryItem>>?)? = null
    /** 删除一条搜索历史；未接线时仍显示旧历史但不能单条删。 */
    var deleteSearchHistory: ((Context, String) -> Unit)? = null

    // ---------------------------------------------------------------- 搜索数据源

    var searchClipboardHistory: (suspend (String, Int) -> List<ClipboardEntry>)? = null
    var searchSystemSettings:
        (suspend (Context, String, Int) -> List<SystemSettingsSearchEntry>)? = null
    var searchShortcuts:
        (suspend (Context, List<AppInfo>, String, Int) -> List<ShortcutSearchEntry>)? = null
    var webSuggestions: (suspend (String) -> List<Any>)? = null
    var ensureSystemSettingsIndex: (suspend (Context) -> Unit)? = null
    var ensureShortcutIndex: (suspend (Context, List<AppInfo>) -> Unit)? = null

    // ---------------------------------------------------------------- 应用与冻结

    var freezerStateOfApp: ((Context, AppInfo) -> FreezerAppState)? = null
    var isAppFrozen: ((Context, AppInfo) -> Boolean)? = null
    var setAppFrozen: (suspend (Context, AppInfo, Boolean) -> Boolean)? = null
    var isAppPaused: ((Context, AppInfo) -> Boolean)? = null
    var setAppPaused: (suspend (Context, AppInfo, Boolean) -> Boolean)? = null
    var launchAppFromSearch: (suspend (Context, AppInfo, Boolean) -> Boolean)? = null
    var launchTaskShortcut: ((Context, String, Any, Boolean) -> Unit)? = null
    var launchSystemSetting:
        ((Context, SystemSettingsSearchEntry, AppSettings, Boolean) -> Boolean)? = null

    // ---------------------------------------------------------------- 图标与文件

    var pickerIconBitmap: (suspend (Context, String) -> ImageBitmap?)? = null
    var peekPickerIconBitmap: ((String) -> ImageBitmap?)? = null
    var openFileEntry: ((Context, DeviceFileEntry) -> Boolean)? = null
    var shareFileEntry: ((Context, DeviceFileEntry, () -> Unit) -> Boolean)? = null

    // ---------------------------------------------------------------- 搜索「库（动作与组件）」

    /** 按查询返回可搜索的动作/组合/宏/组件候选；null = 未接线（面板不显示该分区）。 */
    var searchLibraryEntries: ((Context, String) -> List<SearchPanelLibraryEntry>)? = null

    /** 立即执行一条库条目（长按松手 / 未勾选「打开配置」的单击）。 */
    var searchLibraryRun: ((Context, String) -> Unit)? = null

    /** 打开该条目的配置页（勾选「打开配置」后单击）。 */
    var searchLibraryOpenConfig: ((Context, String) -> Boolean)? = null

    /** 切换面板底部搜索引擎区显隐。 */
    var setSearchPanelShowEngines: (suspend (Context, Boolean) -> Unit)? = null

    // ---------------------------------------------------------------- 固定项（动作与快捷方式）

    /** 返回固定项动作 / 快捷方式的显示名称；null = 未接线（退回枚举名）。 */
    var pinnedActionLabel: ((Context, com.slideindex.app.gesture.GestureAction) -> String)? = null

    /** 执行固定项动作 / 快捷方式；`longPressArmed = true` 用于快捷方式长按按启动策略小窗/全屏打开。 */
    var runPinnedAction: ((Context, com.slideindex.app.gesture.GestureAction, Boolean) -> Unit)? = null
}

/**
 * 搜索面板依赖的注入点。
 *
 * 只保留这一个静态入口：`SearchPanelOverlayWindow.show()` 之前由 `:app` 注入一次。
 * 相比原来的 20 个槽位，注入缺失时**整块能力一起缺失**，且在诊断里只需检查这一个。
 * 生命周期与面板窗口一致：面板从 object 改成实例后，这个 provider 会随之删除。
 */
object SearchPanelDependencyProvider {
    @Volatile
    var current: SearchPanelDependencies? = null
}

/** 面板侧统一从这里取；未注入时退化成空实现（所有能力 no-op，而不是崩溃）。 */
internal val searchPanelDeps: SearchPanelDependencies
    get() = SearchPanelDependencyProvider.current ?: EMPTY_SEARCH_PANEL_DEPENDENCIES

private val EMPTY_SEARCH_PANEL_DEPENDENCIES = SearchPanelDependencies()
