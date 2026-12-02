package com.slideindex.app.ui.search

import com.slideindex.app.R
import com.slideindex.app.ui.navigation.AppNavKey

/**
 * 生成器抽不出来的行标题。
 *
 * 只有三类该进这里：
 * 1. 页面上的分组小标题（如 `settingsLazySmallTitle`），它本身就是用户会搜的词；
 * 2. 标题是动态值（`title = kind.displayName()`）但仍是固定文案的设置行；
 * 3. 改造前就在索引里的弹窗 / 抽屉行 —— 保留它们只是避免用户搜索回退，
 *    新代码不要把弹窗行加进来。
 *
 * 页面上的普通设置行一律由 `SettingsSearchRowsGenerated.kt` 自动接管，不要手写。
 * 这里是唯一还允许手写行的地方，改这里同样会被 CI 的生成校验比对。
 */
internal object SettingsSearchRowOverrides {
    val byPage: Map<AppNavKey, List<Int>> = mapOf(
        AppNavKey.ActivityShortcutPresets to listOf(
            R.string.activity_shortcut_entry_title,
        ),
        AppNavKey.ClipboardFloatSettings to listOf(
            R.string.stash_clipboard_entry_title,
        ),
        AppNavKey.ExtensionAbout to listOf(
            R.string.app_icon_theme_title,
        ),
        AppNavKey.ExtensionExternalInvocations to listOf(
            R.string.external_invocation_entry_title,
        ),
        AppNavKey.ExtensionHub to listOf(
            R.string.about_open_source_license_title,
            R.string.about_third_party_notices_title,
            R.string.extension_quick_wheel_entry_title,
            R.string.privacy_policy_entry_title,
        ),
        AppNavKey.ExtensionMissingPermissions to listOf(
            R.string.missing_permissions_entry_title,
        ),
        AppNavKey.ExtensionMultiTouchGesture to listOf(
            R.string.multitouch_device_title,
            R.string.multitouch_diagnostics_title,
            R.string.multitouch_finger_count_title,
        ),
        AppNavKey.FloatBall to listOf(
            R.string.float_ball_pick_settings_title,
        ),
        AppNavKey.FloatBallImageSearchEngine to listOf(
            R.string.search_group_pick_existing,
        ),
        AppNavKey.FloatBallPick to listOf(
            R.string.image_editor_delay_delete_title,
        ),
        AppNavKey.FloatBallPickPanelLayoutBehavior to listOf(
            R.string.float_ball_pick_copy_button_position,
            R.string.float_ball_pick_image_toolbar_position,
        ),
        AppNavKey.FloatBallSearchEngine to listOf(
            R.string.search_engine_settings_preset_catalog,
        ),
        AppNavKey.HomeExcludedApps to listOf(
            R.string.excluded_apps_entry_title,
        ),
        AppNavKey.HomeGestureAngle to listOf(
            R.string.gesture_angle_entry_title,
        ),
        AppNavKey.HomeInteractionAppearance to listOf(
            R.string.settings_section_interaction_feedback,
            R.string.settings_section_theme_appearance,
        ),
        AppNavKey.HomeLayout to listOf(
            R.string.fv_ring_launcher_entry_title,
            R.string.honeycomb_launcher_editor_title,
            R.string.layout_settings_entry_title,
            R.string.quick_launcher_editor_title,
            R.string.quick_launcher_grid_columns,
            R.string.quick_launcher_grid_rows,
        ),
        AppNavKey.HomeSystemBackGestureWidth to listOf(
            R.string.system_back_gesture_width_entry_title,
        ),
        AppNavKey.LinkRules to listOf(
            R.string.link_rules_section_redirect,
            R.string.link_rules_section_redispatch,
        ),
        AppNavKey.NotificationHistory to listOf(
            R.string.notification_history_entry_title,
        ),
        AppNavKey.OcrModels to listOf(
            R.string.ocr_global_system_prompt,
        ),
        AppNavKey.PhysicalKeySettings to listOf(
            R.string.physical_key_screen_on_action,
        ),
        AppNavKey.RingLauncherSettings to listOf(
            R.string.fv_ring_launcher_link_merge_title,
        ),
        AppNavKey.SearchPanel to listOf(
            R.string.search_panel_entry_title,
        ),
        AppNavKey.ShakeFaceDownSettings to listOf(
            R.string.face_down_gestures_action,
        ),
        AppNavKey.ShakeMenuSettings to listOf(
            R.string.shake_menu_name,
        ),
        AppNavKey.ShellCommandHistory to listOf(
            R.string.shell_panel_history_entry_title,
        ),
        AppNavKey.ShellCommands to listOf(
            R.string.shell_panel_entry_title,
        ),
        AppNavKey.TranslateModels to listOf(
            R.string.native_engine_pack_translate,
        ),
        AppNavKey.WidgetPanel to listOf(
            R.string.widget_panel_show_labels,
        ),
    )
}
