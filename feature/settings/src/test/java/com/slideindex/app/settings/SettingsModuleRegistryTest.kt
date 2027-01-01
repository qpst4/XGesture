package com.slideindex.app.settings

import androidx.datastore.preferences.core.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块划分的回归网。
 *
 * 这里用「总键数 + 每模块键数快照」而不是逐个键写死：
 * - 新增键 → 总数变化 → 测试红，作者必须回来确认它落在哪个模块（前缀规则改对了就直接改这里）；
 * - 改前缀规则 → 每模块计数变化 → 同样是显式动作。
 *
 * 目的不是证明划分「正确」（那是产品判断），而是保证它**不会静默漂移**——
 * 一旦某个键悄悄从「边角轮盘」漂到「通用」，选择性恢复就会在用户不知情时少恢复/多清一块。
 */
class SettingsModuleRegistryTest {

    @Test
    fun everyDeclaredKeyBelongsToTheExpectedModule() {
        val keys = declaredKeys()
        assertEquals("偏好键总数变了：请确认新键的模块归属并更新快照", EXPECTED_TOTAL_KEYS, keys.size)

        val counts = keys.groupingBy { SettingsModuleRegistry.moduleOf(it) }.eachCount()
        assertEquals(EXPECTED_COUNTS, counts)
    }

    @Test
    fun representativeKeysKeepTheirModule() {
        assertEquals(SettingsModule.CORNER_WHEEL, SettingsModuleRegistry.moduleOf("corner_gesture_enabled"))
        assertEquals(SettingsModule.CORNER_WHEEL, SettingsModuleRegistry.moduleOf("corner_gesture_left_slots"))
        assertEquals(SettingsModule.QUICK_WHEEL, SettingsModuleRegistry.moduleOf("quick_wheel_entries"))
        assertEquals(SettingsModule.SHELL, SettingsModuleRegistry.moduleOf("shell_commands"))
        assertEquals(SettingsModule.ACTIVITY_SHORTCUTS, SettingsModuleRegistry.moduleOf("activity_shortcuts"))
        assertEquals(SettingsModule.ACTIVITY_SHORTCUTS, SettingsModuleRegistry.moduleOf("launcher_shortcut_menu_order"))
        // 这几条专门锁「宽前缀不能抢走特例」：bottom_nav_ 不能落进触钮的 bottom_，quick_launcher 也不能落进通用。
        assertEquals(SettingsModule.THEME_UI, SettingsModuleRegistry.moduleOf("bottom_nav_style_id"))
        assertEquals(SettingsModule.EDGE_GESTURE, SettingsModuleRegistry.moduleOf("bottom_default_trigger_mode"))
        assertEquals(SettingsModule.EDGE_GESTURE, SettingsModuleRegistry.moduleOf(SettingsPreferenceKeys.TRIGGER_LAYOUT_PREVIEW.name))
        assertEquals(SettingsModule.THEME_UI, SettingsModuleRegistry.moduleOf("top_app_bar_blur_style_id"))
        assertEquals(SettingsModule.QUICK_LAUNCHER, SettingsModuleRegistry.moduleOf("quick_launcher"))
        assertEquals(SettingsModule.FREE_WINDOW, SettingsModuleRegistry.moduleOf("app_launch_policy_id"))
        assertEquals(SettingsModule.QUICK_LAUNCHER, SettingsModuleRegistry.moduleOf("app_carousel_cancel_distance_dp"))
        // 应用切换器的列表来源 / 关闭行为：同样落 QUICK_LAUNCHER（`app_carousel_` 前缀）。
        assertEquals(SettingsModule.QUICK_LAUNCHER, SettingsModuleRegistry.moduleOf("app_carousel_list_source"))
        assertEquals(SettingsModule.QUICK_LAUNCHER, SettingsModuleRegistry.moduleOf("app_carousel_close_mode"))
        assertEquals(SettingsModule.SEARCH, SettingsModuleRegistry.moduleOf("ocr_engine_id"))
        assertEquals(SettingsModule.SHAKE, SettingsModuleRegistry.moduleOf("back_tap_enabled"))
        assertEquals(SettingsModule.GENERAL, SettingsModuleRegistry.moduleOf("service_enabled"))
    }

    @Test
    fun backupDirectoriesMapToOwningModules() {
        assertEquals(SettingsModule.SEARCH, SettingsModuleRegistry.moduleOfDirectory("search_icons"))
        assertEquals(SettingsModule.SHELL, SettingsModuleRegistry.moduleOfDirectory("shell_icons"))
        assertEquals(SettingsModule.ACTIVITY_SHORTCUTS, SettingsModuleRegistry.moduleOfDirectory("shortcut_icons"))
        assertEquals(SettingsModule.ACTIVITY_SHORTCUTS, SettingsModuleRegistry.moduleOfDirectory("shortcut_images"))
        assertEquals(SettingsModule.FLOAT_BALL, SettingsModuleRegistry.moduleOfDirectory("float_ball_assets"))
        assertEquals(SettingsModule.FLOAT_BALL, SettingsModuleRegistry.moduleOfDirectory("fooView"))
        assertEquals(SettingsModule.THEME_UI, SettingsModuleRegistry.moduleOfDirectory("action_icons"))
        assertEquals(SettingsModule.QUICK_WHEEL, SettingsModuleRegistry.moduleOfDirectory("quick_wheel_icons"))
        assertEquals(SettingsModule.QUICK_LAUNCHER, SettingsModuleRegistry.moduleOfDirectory("fv_slot_icons"))
        assertEquals(SettingsModule.STASH, SettingsModuleRegistry.moduleOfDirectory("stash"))
        assertEquals(SettingsModule.CLIPBOARD, SettingsModuleRegistry.moduleOfDirectory("clipboard"))
        assertEquals(SettingsModule.SEARCH, SettingsModuleRegistry.moduleOfDirectory("share_image_ocr_history"))
        assertEquals(SettingsModule.LINK_DISPATCH, SettingsModuleRegistry.moduleOfDirectory("link_rule_icons"))
        assertEquals(null, SettingsModuleRegistry.moduleOfDirectory("not_a_backup_dir"))
    }

    @Test
    fun everyBackupDirectoryHasAnOwnerModule() {
        val paths = (SettingsBackupPaths.ALWAYS_BACKUP_DIRS + SettingsBackupPaths.SENSITIVE_BACKUP_DIRS).toSet()
        assertEquals(
            "目录清单与模块映射必须一一对应，否则会出现“导出了但按模块恢复时被跳过”",
            paths,
            SettingsModuleRegistry.mappedDirectories,
        )
        paths.forEach { dir ->
            assertNotNull("备份目录 `$dir` 没有归属模块", SettingsModuleRegistry.moduleOfDirectory(dir))
        }
    }

    @Test
    fun externalStoreIdsAreUnique() {
        val ids = SettingsBackupExternalStore.entries.map { it.id }
        assertEquals("external store id 会写进备份文件，不能重复", ids.size, ids.toSet().size)
    }

    @Test
    fun externalStoresMapToOwningModulesAndFilterByModule() {
        assertEquals(SettingsModule.EDGE_GESTURE, SettingsBackupExternalStore.MACRO.module)
        assertEquals(SettingsModule.CLIPBOARD, SettingsBackupExternalStore.CLIPBOARD_HISTORY.module)
        assertTrue(SettingsBackupExternalStore.CLIPBOARD_HISTORY.sensitive)
        assertEquals(SettingsModule.STASH, SettingsBackupExternalStore.STASH_META.module)
        assertEquals(SettingsModule.FLOAT_BALL, SettingsBackupExternalStore.FV_GESTURE.module)

        val all = mapOf(
            SettingsBackupExternalStore.MACRO.id to "{}",
            SettingsBackupExternalStore.CLIPBOARD_HISTORY.id to "[]",
        )
        assertEquals(
            mapOf(SettingsBackupExternalStore.CLIPBOARD_HISTORY.id to "[]"),
            all.forModules(setOf(SettingsModule.CLIPBOARD)),
        )
    }

    @Test
    fun backupSectionsMapToOwningModules() {
        assertEquals(SettingsModule.OTP, SettingsBackupSection.OTP_RECORDS.module)
        assertEquals(SettingsModule.OTP, SettingsBackupSection.OTP_AUTO_FILL_STATS.module)
        assertEquals(SettingsModule.MESSAGE, SettingsBackupSection.NOTIFICATION_HISTORY.module)
        assertEquals(SettingsModule.MESSAGE, SettingsBackupSection.NOTIFICATION_FILTER_RULES.module)
        assertEquals(SettingsModule.MESSAGE, SettingsBackupSection.NOTIFICATION_FILTER_PREFERENCES.module)
        assertEquals(SettingsModule.SHELL, SettingsBackupSection.SHELL_OUTPUT_HISTORY.module)
        assertEquals(SettingsModule.SEARCH, SettingsBackupSection.SEARCH_PANEL_HISTORY.module)
        // 全局触控（多指手势）是 EDGE_GESTURE 的设置分区，不是历史。
        assertEquals(SettingsModule.EDGE_GESTURE, SettingsBackupSection.MULTI_TOUCH.module)
    }

    @Test
    fun shareableModulesAreTheOnesSafeToExport() {
        assertTrue(SettingsModule.SHELL.shareable)
        assertTrue(SettingsModule.ACTIVITY_SHORTCUTS.shareable)
        // 隐私/设备相关模块不允许单独分享。
        assertTrue(!SettingsModule.OTP.shareable)
        assertTrue(!SettingsModule.CLIPBOARD.shareable)
        assertTrue(!SettingsModule.MESSAGE.shareable)
        assertTrue(!SettingsModule.GENERAL.shareable)
    }

    private fun declaredKeys(): Set<String> =
        SettingsPreferenceKeys::class.java.declaredFields
            .filter { Preferences.Key::class.java.isAssignableFrom(it.type) }
            .map { field ->
                field.isAccessible = true
                (field.get(null) as Preferences.Key<*>).name
            }
            .toSet()

    private companion object {
        // 679 = 678 + 1（幻灯片间隔）。
        // 683 = 679 + 4：剪贴历史贴边把手外观的三个新键（宽/高/透明度，均带 `_v2`）
        //            + 1 个 int→float 迁移用的 legacy 键（只被 SettingsSchemaMigrations 读一次）。
        // 四个都落 CLIPBOARD（前缀 `clipboard_`）。
        // 684 = 683 + 1：小组件面板「显示图标名称」（`widget_panel_show_labels`，落 WIDGET_PANEL）。
        // 697 = 696 + 1：取词「分词时合并链接」（`float_ball_pick_merge_links`，落 FLOAT_BALL）。
        // 701 = 697 + 4：反馈整改新增 4 个键 —— `edge_long_press_ms`（EDGE_GESTURE）、
        //            `float_ball_edge_inset_dp`（FLOAT_BALL）、`message_side_bubble_lock_screen`（MESSAGE）、
        //            `task_switcher_panel_width_dp`（无匹配前缀，落 GENERAL）。
        // 704 = 701 + 3：悬浮指针「松手点击」模式 / 保持摇杆两个键（FLOATING_POINTER）
        //            + 取图点击动作 `pick_image_tap_action`（无匹配前缀，落 GENERAL）。
        // 705 = 704 + 1：任务切换器“X”按钮关闭模式 `task_switcher_close_mode`（无匹配前缀，落 GENERAL）。
        // 707 = 706 + 1：宽屏玻璃侧栏展开态 `bottom_nav_rail_expanded`（THEME_UI）。
        // 709 = 707 + 2：应用切换器新增「列表来源」`app_carousel_list_source` 与
        //            「关闭行为」`app_carousel_close_mode`（均落 QUICK_LAUNCHER）。
        // 725 = 709 + 16：全局长按强行拖放 6 个键（`drag_drop_flow_global_press_*`，落 DRAG_DROP）
        //            + 物理 dp 小窗 10 个 `free_window_*_v2` 键（落 FREE_WINDOW）。
        // 747 = 746 + 1：边角轮盘「每圈数量」`corner_gesture_layer_slot_counts`（CORNER_WHEEL）。
        // 766 = 749 + 17（本轮之前已存在的键漂移，按实际模块归属补快照）：
        //        角轮盘 +3、拖放 +5、悬浮球 +1、小窗 +1、通用 +1、消息 +3、搜索 +1、收纳 +2。
        // 774 = 766 + 9 - 1：搜索面板「固定应用」2 个键（SEARCH）、剪贴板浮窗毛玻璃与位置 5 个键
        //        （CLIPBOARD）、消息气泡毛玻璃 2 个键（MESSAGE）；同时删除 `honeycomb_mode`（QUICK_LAUNCHER）。
        // 775 = 774 + 1：交互与外观新增「页面转场」`page_transition_style`（THEME_UI，精确规则）。
        // 776 = 775 + 1：「上一个应用程序」切换方式 `previous_app_mode`（无匹配前缀，落 GENERAL）。
        // 782 = 776 + 6：截屏「去除状态栏」+ 锁屏过渡动画 + 提醒预设/系统倒计时 4 个键（落 GENERAL）、
        //        角轮盘「仅轮盘区域模糊」`corner_gesture_blur_wheel_only`（CORNER_WHEEL）、
        //        流转栏内置动作顺序 `drag_drop_flow_action_order`（DRAG_DROP）。
        // 786 = 782 + 4：锁屏动画样式/时长 2 个键（GENERAL）、角轮盘「跟随全局材质」1 个（CORNER_WHEEL）、
        //        小组件面板「跟随全局材质」1 个（WIDGET_PANEL）。
        // 787 = 786 + 1：小组件面板「暗色遮罩」`widget_panel_dim_percent`（WIDGET_PANEL）。
        // 788 = 787 + 1：自动填充黑名单 `auto_fill_excluded_packages`（无匹配前缀，落 GENERAL，
        //        角轮与圆环共用，暂不并入 QUICK_LAUNCHER）。
        // 779 = 788 + 1 + 1 - 11：悬浮球新增 `float_ball_app_gesture_actions`（FLOAT_BALL +1）、
        //        剪贴板新增 `clipboard_ime_auto_show`（CLIPBOARD +1），并删除 11 个旧
        //        `clipboard_float_*` 键（CLIPBOARD -11）。
        // 780 = 779 + 1：取词面板「复制后清选择」`float_ball_pick_clear_selection_on_copy`（FLOAT_BALL）。
        // 792 = 780 + 11 - 1 + 2：
        //   +11 剪贴板链接胶囊的 `clipboard_link_capsule_*` 键（全部落 CLIPBOARD）；
        //   -1  收纳面板模糊：2 个 `stash_panel_background_blur_*` 换成 1 个 `stash_panel_blur_mode_id`；
        //   +2  环形罗盘「圈距 / 图标大小」（`drag_drop_flow_ring_spacing_dp` / `_ring_icon_size_dp`，DRAG_DROP）。
        //       这三处都是功能改动带来的真实增删，不是前缀规则漂移。
        // 826 = 792 + 24 + 10：
        //   +24 悬浮指针外观键补入快照（23 个 text/hover/capture 样式键 +
        //        `floating_pointer_hint_style_custom`，全部落 FLOATING_POINTER）；
        //   +10 圆环手写检索 `fv_ring_launcher_search_*`（QUICK_LAUNCHER）。
        // 829 = 826 + 3：剪贴板浮窗「最新记录置底 / 类型栏置底 / 单击动作」3 个键（CLIPBOARD）。
        // 830 = 829 + 1：全局图标「放大量」`global_icon_fill_scale`（无匹配前缀，落 GENERAL）。
        // 832 = 830 + 2：搜索面板「动作与组件」开关与展示样式（`search_panel_library_*`，SEARCH）。
        // 833 = 832 + 1：搜索面板「全选文本弹出编辑胶囊」开关（`search_panel_select_all_toolbar`，SEARCH）。
        // 834 = 833 + 1：搜索面板底部「搜索引擎」区显隐开关（`search_panel_show_engines`，SEARCH）。
        // 838 = 834 + 4：圆环启动器手写检索按钮的新水平/垂直位置键（各轴一对，QUICK_LAUNCHER）。
        // 851 = 838 + 13：流转栏新增 13 个 DataStore 键（各圈容量 3、动作配色、拉杆长度/偏移、
        //        网格列数/列上限、自动追踪、入场动画、过渡区/时长、默认展开），全部落 DRAG_DROP。
        // 852 = 851 + 1：悬浮窗材质「阴影显示开关」`overlay_shadow_enabled`（无匹配前缀，落 GENERAL）。
        // 864 = 852 + 12：「即圈即搜」动作的 MiCTS 设置项（全部无专用前缀，落 GENERAL）。
        // 875 = 864 + 11：`quick_launcher_cyclic_paging`（#166，QUICK_LAUNCHER），加上后续合并新增的
        //        2 个 QUICK_LAUNCHER、2 个 FLOAT_BALL 与 7 个 GENERAL 键
        //        （app_carousel_vertical_style、float_ball_pick_tab_header_plain、
        //        float_ball_pick_text_source_preference、custom_index_json、custom_widget_panel_id、
        //        expand_panel_bottom_margin_dp、expand_panel_centered、show_shortcut_badge、
        //        show_toggle_state_dots、show_toggle_state_toast）。
        // 876 = 875 + 1：补记已落库的既有 THEME_UI 键（此前快照漏计）。
        // 880 = 876 + 4：任务切换器位置与触控光标 4 个键
        //        （`task_switcher_offset_x_dp` / `_offset_y_dp` / `_cursor_enabled` / `_cursor_scale`，
        //        无匹配前缀，落 GENERAL）。
        // 882 = 880 + 2：触控光标超时 2 个键
        //        （`task_switcher_cursor_dismiss_sec` / `_cursor_cancel_sec`，同样落 GENERAL）。
        // 883 = 882 + 1：取词面板「文本区优先扫码」`float_ball_pick_barcode_first`（FLOAT_BALL +1）。
        // 884 = 883 + 1：离线语音模型档位 `stt_model_pack_id`（GENERAL +1）。
        // 885 = 884 + 1：搜索匹配特性 `search_match_feature`（`search_` 前缀，落 SEARCH）。
        // 889 = 885 + 4：上一个应用小窗、音乐识别方式（GENERAL），快捷启动器图标和行间距（QUICK_LAUNCHER）。
        // 894 = 889 + 5：Shizuku/Root 原生触摸接管 5 个键（`native_touch_takeover_*`，落 EDGE_GESTURE）。
        // 895 = 894 + 1：全局长按「长按松手取词」`drag_drop_flow_global_press_release_pick`（DRAG_DROP +1）。
        // 896 = 895 + 1：本地 OCR 模型 `float_ball_ocr_local_model_id`（FLOAT_BALL +1，上游 main 新增）。
        const val EXPECTED_TOTAL_KEYS = 896

        val EXPECTED_COUNTS: Map<SettingsModule, Int> = mapOf(
            SettingsModule.EDGE_GESTURE to 91,
            SettingsModule.CORNER_WHEEL to 41,
            SettingsModule.QUICK_WHEEL to 2,
            SettingsModule.FLOAT_BALL to 87,
            SettingsModule.FLOATING_POINTER to 78,
            SettingsModule.FINGERTIP_RING to 13,
            SettingsModule.QUICK_LAUNCHER to 115,
            SettingsModule.WIDGET_PANEL to 12,
            SettingsModule.MESSAGE to 81,
            SettingsModule.OTP to 24,
            SettingsModule.SHAKE to 44,
            SettingsModule.CLIPBOARD to 72,
            SettingsModule.DRAG_DROP to 33,
            SettingsModule.STASH to 6,
            SettingsModule.SEARCH to 51,
            SettingsModule.FREE_WINDOW to 24,
            SettingsModule.FREEZER to 6,
            SettingsModule.SHELL to 1,
            SettingsModule.ACTIVITY_SHORTCUTS to 3,
            SettingsModule.THEME_UI to 23,
            SettingsModule.GENERAL to 89,
        )
    }
}
