package com.slideindex.app.settings

/**
 * 主 DataStore 之外的独立存储（其他 DataStore / SharedPreferences / 单文件 / SQLite）。
 *
 * 这些数据以前不在备份清单里，只能靠人记；现在统一登记到这里：
 * - [id] 写进备份文件，**改动等于改格式**，只能新增不能重命名；
 * - [storageName] 是源码里真实使用的物理名（prefs 文件名 / DataStore 名 / SQLite 文件名），
 *   供 `scripts/check-backup-coverage.py` 和源码扫描结果对账；
 * - [module] 决定“按模块导出/恢复”时它跟谁走；
 * - [sensitive] 为 true 时只在“包含敏感数据”的备份里导出。
 *
 * 文件目录（`fooView/`、`action_icons/` 等）不走这里，仍由
 * [SettingsBackupPaths.ALWAYS_BACKUP_DIRS] + [SettingsModuleRegistry.DIRECTORY_MODULES] 管理；
 * 明确**不备份**的运行态/缓存/镜像存储登记在 [SettingsStorageAudit]，那份名单同样是强制的：
 * 源码里出现一个没登记的存储，`scripts/check-backup-coverage.py` 会直接失败。
 */
enum class SettingsBackupExternalStore(
    val id: String,
    val module: SettingsModule,
    /** 源码里的真实存储名；同一个 DataStore 可以被多个 id 覆盖（见 `SHARE_SHEET`）。 */
    val storageName: String,
    val sensitive: Boolean = false,
) {
    /** 手势宏；`xgesture_macros`。 */
    MACRO("macro", SettingsModule.EDGE_GESTURE, "xgesture_macros"),

    /** 「注入文本」库（分组 + 条目）；`inject_text_library`。 */
    INJECT_TEXT("inject_text", SettingsModule.EDGE_GESTURE, "inject_text_library"),

    /** 剪贴板文字历史；SQLite `clipboard_history.db`，不能直接拷文件。 */
    CLIPBOARD_HISTORY("clipboard_history", SettingsModule.CLIPBOARD, "clipboard_history.db", sensitive = true),

    /** 收纳箱标签/完成态/追加/提醒；`files/stash_meta.json`。 */
    STASH_META("stash_meta", SettingsModule.STASH, "stash_meta.json"),

    /** 动作自定义显示名；`action_display_names`。 */
    ACTION_DISPLAY_NAMES("action_display_names", SettingsModule.THEME_UI, "action_display_names"),

    /** 动作/应用全局图标覆盖；`global_icon_overrides`。 */
    GLOBAL_ICON_OVERRIDES("global_icon_overrides", SettingsModule.THEME_UI, "global_icon_overrides"),

    /** 页面滚动速度/控制条位置；`page_scroll`。 */
    PAGE_SCROLL("page_scroll", SettingsModule.EDGE_GESTURE, "page_scroll"),

    /** 「钉图拼图」动作参数：执行后是否关闭所有钉图；`pin_collage_prefs`。 */
    PIN_COLLAGE("pin_collage", SettingsModule.EDGE_GESTURE, "pin_collage_prefs"),

    /** 屏幕控制面板尺寸/位置；`screen_control`。 */
    SCREEN_CONTROL("screen_control", SettingsModule.GENERAL, "screen_control"),

    /** 热点资讯微件配置与收藏；`hot_news_prefs`。 */
    HOT_NEWS("hot_news", SettingsModule.GENERAL, "hot_news_prefs"),

    /** 通知聚合微件配置（是否仅显示允许提醒的应用）；`notification_center_prefs`。 */
    NOTIFICATION_CENTER("notification_center", SettingsModule.GENERAL, "notification_center_prefs"),

    /** 应用启动器微件配置与常用应用；`app_launcher_prefs`。 */
    APP_LAUNCHER("app_launcher", SettingsModule.GENERAL, "app_launcher_prefs"),

    /** 文件浏览器钉住/标签页/排序；DataStore `slide_index_file_browser_prefs`。 */
    FILE_BROWSER("file_browser", SettingsModule.GENERAL, "slide_index_file_browser_prefs"),

    /** 分享面板钉住的目标；DataStore `slide_index_share_sheet`。 */
    SHARE_SHEET("share_sheet", SettingsModule.GENERAL, "slide_index_share_sheet"),

    /** 分享面板的默认目标（文字 / 图片各一个）；同一个 `slide_index_share_sheet`。 */
    SHARE_DEFAULTS("share_defaults", SettingsModule.GENERAL, "slide_index_share_sheet"),

    /** 快捷菜单默认值/模块顺序；DataStore `slide_index_quick_menu_prefs`。 */
    QUICK_MENU("quick_menu", SettingsModule.GENERAL, "slide_index_quick_menu_prefs"),

    /** 取词面板上次使用的图片引擎/全屏状态；`pick_result_prefs`。 */
    PICK_RESULT("pick_result", SettingsModule.SEARCH, "pick_result_prefs"),

    /** 自定义手势录入弹窗的“同时添加对称手势”记忆位；`fv_gesture`。 */
    FV_GESTURE("fv_gesture", SettingsModule.FLOAT_BALL, "fv_gesture"),

    /** 链接分发全量配置；DataStore `slide_index_link_dispatch`。 */
    LINK_DISPATCH("link_dispatch", SettingsModule.LINK_DISPATCH, "slide_index_link_dispatch"),

    /** 链接分发历史流水；SQLite `link_dispatch_history.db`。 */
    LINK_DISPATCH_HISTORY(
        "link_dispatch_history",
        SettingsModule.LINK_DISPATCH,
        "link_dispatch_history.db",
        sensitive = true,
    ),

    /** 命名保存的组合动作库；`composite_action_presets`。 */
    COMPOSITE_PRESETS("composite_presets", SettingsModule.EDGE_GESTURE, "composite_action_presets"),

    /** 全局图标包选择；`icon_theme`。 */
    ICON_THEME("icon_theme", SettingsModule.THEME_UI, "icon_theme"),

    /** 启动图标主题；`app_icon_theme_prefs`（恢复后需重放组件启用状态）。 */
    APP_ICON_THEME("app_icon_theme", SettingsModule.THEME_UI, "app_icon_theme_prefs"),

    /** 图标来源标签（来自哪个图标包）；`icon_pack_provenance`。 */
    ICON_PACK_PROVENANCE("icon_pack_provenance", SettingsModule.THEME_UI, "icon_pack_provenance"),

    /** 快捷方式自定义图标映射；`shortcut_icon_overrides`。 */
    SHORTCUT_ICON_OVERRIDES(
        "shortcut_icon_overrides",
        SettingsModule.ACTIVITY_SHORTCUTS,
        "shortcut_icon_overrides",
    ),

    /** 快捷方式图标快照映射；`shortcut_icon_snapshot`。 */
    SHORTCUT_ICON_SNAPSHOT(
        "shortcut_icon_snapshot",
        SettingsModule.ACTIVITY_SHORTCUTS,
        "shortcut_icon_snapshot",
    ),

    /** 快捷方式数据源模式；`slide_index_shortcut_source_prefs` 的 mode 子集，不含固化记录。 */
    SHORTCUT_SOURCE("shortcut_source", SettingsModule.ACTIVITY_SHORTCUTS, "slide_index_shortcut_source_prefs"),

    /** 物理按键映射与超时；`physical_key_gesture_settings`。 */
    PHYSICAL_KEY("physical_key", SettingsModule.EDGE_GESTURE, "physical_key_gesture_settings"),

    /** 搜索面板应用别名 / 隐藏；`search_app_prefs`。 */
    SEARCH_APP_PREFS("search_app_prefs", SettingsModule.SEARCH, "search_app_prefs"),

    /** 搜索面板「动作与组件」的别名 / 隐藏 / 打开配置；`search_library_prefs`。 */
    SEARCH_LIBRARY_PREFS("search_library_prefs", SettingsModule.SEARCH, "search_library_prefs"),

    /** 放大镜倍率；`magnifier`。 */
    MAGNIFIER("magnifier", SettingsModule.GENERAL, "magnifier"),

    /** 亮度滑杆响应曲线；`brightness_curve`。 */
    BRIGHTNESS_CURVE("brightness_curve", SettingsModule.GENERAL, "brightness_curve"),

    /** 浮动导航条默认形态；`float_nav`。 */
    FLOAT_NAV("float_nav", SettingsModule.GENERAL, "float_nav"),

    /** 屏幕绘制默认工具 / 方向；`screen_draw`。 */
    SCREEN_DRAW("screen_draw", SettingsModule.GENERAL, "screen_draw"),

    /** 输入法切换 / 循环动作的目标输入法；`input_method_actions`。 */
    INPUT_METHOD_ACTIONS("input_method_actions", SettingsModule.GENERAL, "input_method_actions"),

    /** 取词面板“平铺”开关；`pick_result_flat`。 */
    PICK_RESULT_FLAT("pick_result_flat", SettingsModule.SEARCH, "pick_result_flat"),

    /** 自动检查更新 / 版本状态；DataStore `slide_index_update`。 */
    UPDATE_PREFS("update_prefs", SettingsModule.GENERAL, "slide_index_update"),

    /** 快捷菜单取色历史与取色倍率；DataStore `slide_index_quick_menu_color_picker`。 */
    QUICK_MENU_COLOR("quick_menu_color", SettingsModule.GENERAL, "slide_index_quick_menu_color_picker"),

    /** 快捷菜单计时历史；DataStore `slide_index_quick_menu_history`。 */
    QUICK_MENU_HISTORY("quick_menu_history", SettingsModule.GENERAL, "slide_index_quick_menu_history"),

    /** 快捷菜单最近使用；DataStore `slide_index_quick_menu`。 */
    QUICK_MENU_RECENTS("quick_menu_recents", SettingsModule.GENERAL, "slide_index_quick_menu"),

    /** 「移动屏幕」动作的弹窗开关 / 速率 / 悬停延迟；`move_screen`。 */
    MOVE_SCREEN("move_screen", SettingsModule.EDGE_GESTURE, "move_screen"),

    /** 「滑动调节亮度」是否显示调节面板；`brightness_adjust_panel`。 */
    BRIGHTNESS_ADJUST_PANEL("brightness_adjust_panel", SettingsModule.GENERAL, "brightness_adjust_panel"),

    /** 「滑动调节音量」是否显示调节面板；`volume_adjust_panel`。 */
    VOLUME_ADJUST_PANEL("volume_adjust_panel", SettingsModule.GENERAL, "volume_adjust_panel"),

    /** 「音量直连系统档位」开关；`volume_sync_algorithm`。 */
    VOLUME_SYNC_ALGORITHM("volume_sync_algorithm", SettingsModule.GENERAL, "volume_sync_algorithm"),

    /** 快捷轮盘「显示上方提示」开关；`quick_wheel_hint`。 */
    QUICK_WHEEL_HINT("quick_wheel_hint", SettingsModule.QUICK_WHEEL, "quick_wheel_hint"),

    /** 剪贴板微件的收藏与上次分类 tab；`clipboard_widget`。 */
    CLIPBOARD_WIDGET("clipboard_widget", SettingsModule.GENERAL, "clipboard_widget"),

    /** 运行情况微件配置（默认动作/系统进程/排序方式）；`running_status_prefs`。 */
    RUNNING_STATUS("running_status", SettingsModule.GENERAL, "running_status_prefs"),

    /** 亮度音量微件配置（横竖排布）；`brightness_volume_prefs`。 */
    BRIGHTNESS_VOLUME("brightness_volume", SettingsModule.GENERAL, "brightness_volume_prefs"),

    /** 话费流量微件非敏感配置（隐藏手机号）；`carrier_usage_prefs`。 */
    CARRIER_USAGE("carrier_usage", SettingsModule.GENERAL, "carrier_usage_prefs"),

    /** AI 翻译微件与屏幕翻译共用的语言对、偏好及悬浮球坐标；`ai_translate_prefs`。 */
    AI_TRANSLATE("ai_translate", SettingsModule.GENERAL, "ai_translate_prefs"),

    /** Dock 栏全部外观、布局、贴靠与固定功能配置；`dock_settings`。 */
    DOCK_SETTINGS("dock_settings", SettingsModule.GENERAL, "dock_settings"),

    /** AI 服务：模型接入（含 API Key）、识别场景与 OCR 规则；按敏感数据保存。 */
    AI_SERVICE("ai_service", SettingsModule.GENERAL, "ai_service_prefs", sensitive = true),
    /** Eta 模型提供商子系统的选中项与目录版本；DataStore `eta_provider_settings`。 */
    AI_PROVIDER_SETTINGS("ai_provider_settings", SettingsModule.GENERAL, "eta_provider_settings"),
    /** 模型提供商、模型与 API Key；Room 数据库 `eta_provider.db`。 */
    AI_PROVIDERS("ai_providers", SettingsModule.GENERAL, "eta_provider.db", sensitive = true),

    /** 待办提醒：待办、标签、图片路径与提醒配置；`todo_prefs`。 */
    TODO("todo", SettingsModule.GENERAL, "todo_prefs"),

    /** 宿主微件（AppWidget）provider 清单，用于换机/重装后静默或一键重绑；`hosted_widget_manifest.json`。 */
    HOSTED_WIDGET_MANIFEST(
        "hosted_widget_manifest",
        SettingsModule.GENERAL,
        "hosted_widget_manifest.json",
    ),

    /** 音视控制中心「显示与护眼」偏好（自动恢复自动亮度、更暗、护眼、Smart Pixels、跌破 0% 目标）；`display_optics_prefs`。 */
    DISPLAY_OPTICS(
        "display_optics",
        SettingsModule.GENERAL,
        "display_optics_prefs",
    ),

    /** 分应用音量（0%–200%）偏好；`per_app_volume_prefs`。 */
    PER_APP_VOLUME(
        "per_app_volume",
        SettingsModule.GENERAL,
        "per_app_volume_prefs",
    ),

    /** 一键隐身（Master Cloak）配置与服务快照；`master_cloak_prefs`。 */
    MASTER_CLOAK(
        "master_cloak",
        SettingsModule.GENERAL,
        "master_cloak_prefs",
    ),

    /** 双环齿轮启动器配置与多组槽位；`dual_ring_launcher_prefs`。 */
    DUAL_RING_LAUNCHER(
        "dual_ring_launcher",
        SettingsModule.GENERAL,
        "dual_ring_launcher_prefs",
    ),
    ;

    companion object {
        private val BY_ID = entries.associateBy { it.id }

        fun fromId(id: String): SettingsBackupExternalStore? = BY_ID[id]
    }
}

/** 只保留选中模块的外部存储；`modules == null` 时原样返回。 */
internal fun Map<String, String>.forModules(
    modules: Set<SettingsModule>?,
): Map<String, String> {
    if (modules == null) return this
    return filterKeys { id -> SettingsBackupExternalStore.fromId(id)?.module in modules }
}
