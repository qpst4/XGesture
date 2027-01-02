package com.slideindex.app.ui.search

import androidx.annotation.StringRes
import com.slideindex.app.R
import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.widget.component.BuiltinComponentCatalog

/**
 * 设置搜索索引里的一条「页面」。
 *
 * @param title 页面标题的字符串资源：用页面顶栏那份文案，不另造一份。
 * @param tab 该路由注册在哪个底部 tab 的返回栈里。搜索结果必须先切 tab 再入栈，
 *   否则 `NavDisplay` 会抛 `No entry … registered for`（见 `RegisteredNavEntries`）。
 * @param key 目标路由。原则上只收无参的 `data object`：带参路由基本都是 picker / 详情页，
 *   脱离上下文单独打开没有意义。例外：参数可静态确定的组件详情页
 *   （如 T9 → `BuiltinComponentDetail("app_launcher")`），它本身就是完整的落地页。
 * @param parent 上一级页面。搜索结果的副标题用"tab › 父页面 › 当前页面"的完整路径，靠它串起来。
 * @param rows 该页里的设置行标题；命中行时同样跳到 [key] 所在页（本轮不做行内定位）。
 */
internal class SettingsSearchPage(
    @StringRes val title: Int,
    val tab: MainBottomNavDestination,
    val key: AppNavKey,
    val parent: AppNavKey? = null,
    val rows: List<SettingsSearchRow> = emptyList(),
)

/** 设置行的可搜索标题。 */
internal class SettingsSearchRow(@StringRes val title: Int)

/**
 * 全 App 设置页索引。
 *
 * 维护规则（2026-12 起，行改由生成器接管）：
 * 1. 新增 / 删除设置页 → 在下面这张表里增删一行（页级仍手写：它同时决定 tab 与路径）；
 * 2. 页面里的**设置行**不用再手写：`SettingsSearchRowsGenerated.kt` 由
 *    `python scripts/gen-settings-search-index.py` 从 Compose 源码抽取，CI 与 pre-commit
 *    会校验生成文件是否落后；
 * 3. 抽不出来的行（分组小标题、数据驱动列表里的行）写在
 *    `SettingsSearchRowOverrides.kt`，那是唯一还允许手写行的地方；
 * 4. 跑 `python scripts/check-settings-search-index.py`，它查缺页 / 死链 / 陈旧路由，
 *    并顺带跑生成校验。
 */
internal object SettingsSearchIndex {
    val pages: List<SettingsSearchPage> = buildPages()

    /** 供副标题计算路径：key → 页面。 */
    val byKey: Map<AppNavKey, SettingsSearchPage> by lazy { pages.associateBy { it.key } }

    private fun buildPages(): List<SettingsSearchPage> = buildList {
        page(R.string.cloud_translate_settings_title, MainBottomNavDestination.Home, AppNavKey.CloudTranslateSettings, parent = AppNavKey.FloatBallTranslation)
        // 8 个内置微件组件统一：搜索落「库」的组件详情页（实时组件 + 设置抽屉）；
        // 有独立设置页的组件用 rowsKey 把设置行挂过来。热榜页（HotNews）另由扩展 hub 入口进入。
        page(
            R.string.hot_news_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_HOT_NEWS),
            rowsKey = AppNavKey.HotNewsSettings,
        )
        page(R.string.hot_news_settings_title, MainBottomNavDestination.Library, AppNavKey.HotNewsSettings, parent = AppNavKey.LibraryHub)
        page(
            R.string.notification_center_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_NOTIFICATION_CENTER),
            rowsKey = AppNavKey.NotificationCenterSettings,
        )
        // T9 搜索结果落「库」的组件详情页（实时组件 + 设置抽屉），与库里点 T9 同一落地页；
        // 设置行仍按 AppLauncherSettingsScreen 的生成结果挂在这一页（rowsKey）。
        page(
            R.string.app_launcher_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_APP_LAUNCHER),
            rowsKey = AppNavKey.AppLauncherSettings,
        )
        page(
            R.string.app_launcher_favorite_apps_title,
            MainBottomNavDestination.Extension,
            AppNavKey.AppLauncherFavoriteApps,
            parent = AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_APP_LAUNCHER),
        )
        page(
            R.string.running_status_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_RUNNING_STATUS),
            rowsKey = AppNavKey.RunningStatusSettings,
        )
        // 无设置行的四个组件：搜索落组件详情页（抽屉显示「无设置」），零行登记在 settings-search-row-less.txt。
        page(
            R.string.clipboard_card_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_CLIPBOARD),
        )
        page(
            R.string.image_search_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_IMAGE_SEARCH),
        )
        page(
            R.string.ai_translation_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_AI_TRANSLATION),
        )
        page(
            R.string.builtin_component_photo_collage_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE),
        )
        page(
            R.string.brightness_volume_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME),
        )
        page(
            R.string.carrier_usage_title,
            MainBottomNavDestination.Library,
            AppNavKey.BuiltinComponentDetail(BuiltinComponentCatalog.TYPE_CARRIER_USAGE),
        )
        page(R.string.multitouch_title, MainBottomNavDestination.Home, AppNavKey.ExtensionMultiTouchGesture)
        page(R.string.float_ball_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBall)
        page(R.string.float_ball_appearance_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallAppearance, parent = AppNavKey.FloatBall)
        page(R.string.float_ball_gesture_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallGesture, parent = AppNavKey.FloatBall)
        page(R.string.float_ball_gesture_apps_title, MainBottomNavDestination.Home, AppNavKey.FloatBallGestureApps, parent = AppNavKey.FloatBallGesture)
        page(R.string.float_ball_gesture_tuning_title, MainBottomNavDestination.Home, AppNavKey.FloatBallGestureTuning, parent = AppNavKey.FloatBallGesture)
        page(R.string.image_search_engine_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallImageSearchEngine, parent = AppNavKey.FloatBallPick)
        page(R.string.float_ball_pick_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallPick)
        page(R.string.pick_handfeel_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallPickHandfeel, parent = AppNavKey.FloatBall)
        page(R.string.pick_settings_panel_layout_behavior_title, MainBottomNavDestination.Home, AppNavKey.FloatBallPickPanelLayoutBehavior, parent = AppNavKey.FloatBallPick)
        page(R.string.floating_pointer_hint_style_title, MainBottomNavDestination.Home, AppNavKey.FloatBallPickHintStyle, parent = AppNavKey.FloatBallPick)
        page(R.string.search_engine_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallSearchEngine, parent = AppNavKey.FloatBallPick)
        page(R.string.search_engine_preview_sort_title, MainBottomNavDestination.Home, AppNavKey.FloatBallSearchEnginePreviewSort, parent = AppNavKey.FloatBallSearchEngine)
        page(R.string.float_ball_style_picker_title, MainBottomNavDestination.Home, AppNavKey.FloatBallStyle, parent = AppNavKey.FloatBallAppearance)
        page(R.string.float_ball_translation_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatBallTranslation, parent = AppNavKey.FloatBallPick)
        page(R.string.floating_pointer_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatingPointer)
        page(R.string.floating_pointer_edge_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatingPointerEdgeActions, parent = AppNavKey.FloatingPointer)
        page(R.string.floating_pointer_joystick_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatingPointerJoystick, parent = AppNavKey.FloatingPointer)
        page(R.string.floating_pointer_pointer_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatingPointerPointer, parent = AppNavKey.FloatingPointer)
        page(R.string.floating_pointer_radial_settings_title, MainBottomNavDestination.Home, AppNavKey.FloatingPointerRadialMenu, parent = AppNavKey.FloatingPointer)
        page(R.string.fv_custom_gesture_title, MainBottomNavDestination.Home, AppNavKey.FvCustomGesture, parent = AppNavKey.FloatBallGesture)
        page(R.string.gesture_hint_style_android, MainBottomNavDestination.Home, AppNavKey.HomeAndroidAnimationStyle)
        page(R.string.gesture_animation_title, MainBottomNavDestination.Home, AppNavKey.HomeAnimationStyleSelect)
        page(R.string.background_permissions_title, MainBottomNavDestination.Home, AppNavKey.HomeBackgroundPermissions)
        page(R.string.gesture_hint_style_bubble, MainBottomNavDestination.Home, AppNavKey.HomeBubbleAnimationStyle)
        page(R.string.gesture_hint_style_capsule, MainBottomNavDestination.Home, AppNavKey.HomeCapsuleAnimationStyle)
        page(R.string.corner_gesture_settings_title, MainBottomNavDestination.Home, AppNavKey.HomeCornerGesture)
        page(R.string.corner_gesture_interaction_appearance_title, MainBottomNavDestination.Home, AppNavKey.HomeCornerGestureInteraction, parent = AppNavKey.HomeCornerGesture)
        page(R.string.corner_gesture_slots_section, MainBottomNavDestination.Home, AppNavKey.HomeCornerGestureSlots, parent = AppNavKey.HomeCornerGesture)
        page(R.string.excluded_apps_title, MainBottomNavDestination.Home, AppNavKey.HomeExcludedApps)
        page(R.string.free_window_entry_title, MainBottomNavDestination.Home, AppNavKey.HomeFreeWindow)
        page(R.string.free_window_mode_dialog_title, MainBottomNavDestination.Home, AppNavKey.HomeFreeWindowMode, parent = AppNavKey.HomeFreeWindow)
        page(R.string.gesture_angle_title, MainBottomNavDestination.Home, AppNavKey.HomeGestureAngle)
        page(R.string.gesture_app_profiles_title, MainBottomNavDestination.Home, AppNavKey.HomeGestureAppProfiles)
        page(R.string.haptic_settings_title, MainBottomNavDestination.Home, AppNavKey.HomeHapticSettings, parent = AppNavKey.HomeInteractionAppearance)
        page(R.string.interaction_appearance_settings_title, MainBottomNavDestination.Home, AppNavKey.HomeInteractionAppearance)
        page(R.string.interface_theme_title, MainBottomNavDestination.Home, AppNavKey.HomeInterfaceTheme, parent = AppNavKey.HomeInteractionAppearance)
        page(R.string.app_name, MainBottomNavDestination.Home, AppNavKey.HomeMain)
        page(R.string.overlay_advanced_shimmer_title, MainBottomNavDestination.Home, AppNavKey.HomeOverlayAdvancedShimmer, parent = AppNavKey.HomeOverlayMaterial)
        page(R.string.overlay_material_settings_title, MainBottomNavDestination.Home, AppNavKey.HomeOverlayMaterial, parent = AppNavKey.HomeInteractionAppearance)
        page(R.string.previous_app_blacklist_title, MainBottomNavDestination.Home, AppNavKey.HomePreviousAppBlacklist)
        page(R.string.auto_fill_blacklist_title, MainBottomNavDestination.Home, AppNavKey.LauncherAutoFillBlacklist)
        page(R.string.system_back_gesture_width_title, MainBottomNavDestination.Home, AppNavKey.HomeSystemBackGestureWidth)
        page(R.string.trigger_collection_title, MainBottomNavDestination.Home, AppNavKey.HomeTriggerCollection)
        page(R.string.trigger_collection_title, MainBottomNavDestination.Home, AppNavKey.HomeTriggerCollectionLandscape)
        page(R.string.gesture_hint_style_wave, MainBottomNavDestination.Home, AppNavKey.HomeWaveAnimationStyle)
        page(R.string.native_engine_packs_title, MainBottomNavDestination.Home, AppNavKey.NativeEnginePacks, parent = AppNavKey.TranslateModels)
        page(R.string.ocr_models_title, MainBottomNavDestination.Home, AppNavKey.OcrModels, parent = AppNavKey.FloatBallPick)
        page(R.string.ai_service_section_title, MainBottomNavDestination.Home, AppNavKey.AiServiceHub)
        page(
            R.string.ai_service_models_title,
            MainBottomNavDestination.Home,
            AppNavKey.AiServiceModels,
            parent = AppNavKey.AiServiceHub,
        )
        page(
            R.string.catalog_i18n_title,
            MainBottomNavDestination.Home,
            AppNavKey.AiCommunityCatalog,
            parent = AppNavKey.AiServiceModels,
        )
        page(
            R.string.magpie_title,
            MainBottomNavDestination.Home,
            AppNavKey.AiMagpieGateway,
            parent = AppNavKey.AiServiceModels,
        )
        page(
            R.string.ai_service_recognition_title,
            MainBottomNavDestination.Extension,
            AppNavKey.AiServiceRecognition,
            parent = AppNavKey.TodoRecognitionSettings,
        )
        page(
            R.string.ai_scenes_title,
            MainBottomNavDestination.Extension,
            AppNavKey.AiServiceScenes,
            parent = AppNavKey.AiServiceRecognition,
        )
        page(
            R.string.ai_service_ocr_rules_title,
            MainBottomNavDestination.Extension,
            AppNavKey.AiServiceOcrRules,
            parent = AppNavKey.TodoRecognitionSettings,
        )
        page(R.string.physical_key_title, MainBottomNavDestination.Home, AppNavKey.PhysicalKeySettings)
        page(R.string.search_panel_settings_title, MainBottomNavDestination.Home, AppNavKey.SearchPanel)
        page(R.string.search_panel_section_apps, MainBottomNavDestination.Home, AppNavKey.SearchPanelAppSearch, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_section_clipboard, MainBottomNavDestination.Home, AppNavKey.SearchPanelClipboardSearch, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_section_contacts, MainBottomNavDestination.Home, AppNavKey.SearchPanelContactSearch, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_section_files, MainBottomNavDestination.Home, AppNavKey.SearchPanelFileSearch, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_settings_section_layout, MainBottomNavDestination.Home, AppNavKey.SearchPanelPresentationLayout, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_pinned_apps_pick_title, MainBottomNavDestination.Home, AppNavKey.SearchPanelPinnedApps, parent = AppNavKey.SearchPanelPresentationLayout)
        page(R.string.search_panel_section_shortcuts, MainBottomNavDestination.Home, AppNavKey.SearchPanelShortcutSearch, parent = AppNavKey.SearchPanel)
        page(R.string.search_panel_library_search_title, MainBottomNavDestination.Home, AppNavKey.SearchPanelLibrarySettings, parent = AppNavKey.SearchPanel)

        page(R.string.search_panel_settings_search_title, MainBottomNavDestination.Home, AppNavKey.SearchPanelSystemSettingsSearch, parent = AppNavKey.SearchPanel)
        page(R.string.share_image_ocr_history_title, MainBottomNavDestination.Home, AppNavKey.ShareImageOcrHistory, parent = AppNavKey.FloatBallPick)
        page(R.string.float_ball_translate_mlkit_models, MainBottomNavDestination.Home, AppNavKey.TranslateModels, parent = AppNavKey.FloatBallTranslation)
        page(R.string.extension_back_tap_title, MainBottomNavDestination.Shake, AppNavKey.ExtensionBackTap)
        page(R.string.face_down_gestures_title, MainBottomNavDestination.Shake, AppNavKey.ShakeFaceDownSettings)
        page(R.string.shake_gestures_app_blacklist, MainBottomNavDestination.Shake, AppNavKey.ShakeGestureBlacklist)
        page(R.string.shake_gestures_title, MainBottomNavDestination.Shake, AppNavKey.ShakeGestures)
        page(R.string.shake_gestures_independent_app, MainBottomNavDestination.Shake, AppNavKey.ShakeIndependentAppSettings)
        page(R.string.shake_gestures_independent_sensitivity, MainBottomNavDestination.Shake, AppNavKey.ShakeIndependentSensitivity)
        page(R.string.shake_gestures_lock_screen, MainBottomNavDestination.Shake, AppNavKey.ShakeLockScreenSettings)
        page(R.string.shake_menu_title, MainBottomNavDestination.Shake, AppNavKey.ShakeMenuSettings)
        page(R.string.message_reminder_title, MainBottomNavDestination.Extension, AppNavKey.MessageReminder)
        page(R.string.message_reminder_allowed_apps_title, MainBottomNavDestination.Extension, AppNavKey.MessageReminderAllowedApps, parent = AppNavKey.MessageReminder)
        page(R.string.message_reminder_dnd_apps_title, MainBottomNavDestination.Extension, AppNavKey.MessageReminderDndApps, parent = AppNavKey.MessageReminder)
        page(R.string.message_reminder_open_last_on_unlock, MainBottomNavDestination.Extension, AppNavKey.MessageReminderUnlockRules, parent = AppNavKey.MessageReminder)
        page(R.string.message_style_side_count, MainBottomNavDestination.Extension, AppNavKey.MessageStyleSideBubbleCount)
        page(R.string.notification_filter_tab_rules, MainBottomNavDestination.Extension, AppNavKey.NotificationFilterRules, parent = AppNavKey.NotificationHistory)
        page(R.string.notification_filter_settings_title, MainBottomNavDestination.Extension, AppNavKey.NotificationFilterSettings, parent = AppNavKey.NotificationHistory)
        page(R.string.notification_history_title, MainBottomNavDestination.Extension, AppNavKey.NotificationHistory)
        page(R.string.main_nav_notification, MainBottomNavDestination.Extension, AppNavKey.NotificationHub)
        page(R.string.otp_auto_input_entry_title, MainBottomNavDestination.Extension, AppNavKey.OtpAutoFill, parent = AppNavKey.OtpHub)
        page(R.string.otp_blocked_apps_title, MainBottomNavDestination.Extension, AppNavKey.OtpBlockedApps, parent = AppNavKey.OtpExtraction)
        page(R.string.otp_extraction_entry_title, MainBottomNavDestination.Extension, AppNavKey.OtpExtraction, parent = AppNavKey.OtpHub)
        page(R.string.otp_hub_entry_title, MainBottomNavDestination.Extension, AppNavKey.OtpHub)
        page(R.string.otp_records_title, MainBottomNavDestination.Extension, AppNavKey.OtpRecords, parent = AppNavKey.OtpHub)
        page(R.string.otp_match_rules_entry_title, MainBottomNavDestination.Extension, AppNavKey.OtpRules, parent = AppNavKey.OtpHub)
        page(R.string.otp_sms_blacklist_section, MainBottomNavDestination.Extension, AppNavKey.OtpSmsBlacklist, parent = AppNavKey.OtpExtraction)
        // 库 tab：根是四个入口的 hub，四个栏目各自成页（2026-12-13 从分段改为正常页面）。
        page(R.string.main_nav_library, MainBottomNavDestination.Library, AppNavKey.LibraryHub)
        page(R.string.extension_action_center_title, MainBottomNavDestination.Library, AppNavKey.ActionCenter, parent = AppNavKey.LibraryHub)
        page(R.string.builtin_component_gallery_title, MainBottomNavDestination.Library, AppNavKey.LibraryBuiltinComponents, parent = AppNavKey.LibraryHub)
        page(R.string.library_tab_shortcuts, MainBottomNavDestination.Library, AppNavKey.LibraryShortcuts, parent = AppNavKey.LibraryHub)
        page(R.string.activity_shortcut_title, MainBottomNavDestination.Library, AppNavKey.LibraryDirectLinks, parent = AppNavKey.LibraryHub)
        page(R.string.activity_shortcut_presets_title, MainBottomNavDestination.Library, AppNavKey.ActivityShortcutPresets, parent = AppNavKey.LibraryDirectLinks)
        page(R.string.app_carousel_settings_title, MainBottomNavDestination.Extension, AppNavKey.AppCarouselSwitcherSettings)
        page(R.string.clipboard_float_app_blacklist, MainBottomNavDestination.Extension, AppNavKey.ClipboardFloatBlacklist, parent = AppNavKey.ClipboardFloatSettings)
        page(R.string.clipboard_float_section, MainBottomNavDestination.Extension, AppNavKey.ClipboardFloatSettings, parent = AppNavKey.StashClipboard)
        page(R.string.clipboard_lsposed_whitelist, MainBottomNavDestination.Extension, AppNavKey.ClipboardLsposedWhitelist, parent = AppNavKey.ClipboardMonitoringSettings)
        page(R.string.clipboard_monitoring_page_title, MainBottomNavDestination.Extension, AppNavKey.ClipboardMonitoringSettings, parent = AppNavKey.StashClipboard)
        page(R.string.drag_drop_flow_title, MainBottomNavDestination.Extension, AppNavKey.DragDropFlowSettings)
page(
R.string.drag_drop_flow_section_layout,
MainBottomNavDestination.Extension,
AppNavKey.DragDropFlowAppearanceSettings,
parent = AppNavKey.DragDropFlowSettings,
)
page(
R.string.drag_drop_flow_global_press_advanced_title,
MainBottomNavDestination.Extension,
AppNavKey.DragDropFlowGlobalPressAdvancedSettings,
parent = AppNavKey.DragDropFlowSettings,
)
page(R.string.drag_drop_flow_file_engines_title, MainBottomNavDestination.Extension, AppNavKey.FileShareEngineSettings, parent = AppNavKey.DragDropFlowSettings)
        page(R.string.about_section_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionAbout)
        page(R.string.settings_backup_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionBackup)
        page(R.string.cloud_backup_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionCloudBackup, parent = AppNavKey.ExtensionBackup)
        page(R.string.cloud_storage_settings_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionCloudStorageSettings, parent = AppNavKey.ExtensionCloudBackup)
        // 2026-12-13：组合动作搬进库（属“动作与组件”组）。
        page(R.string.composite_library_title, MainBottomNavDestination.Library, AppNavKey.ExtensionCompositePresets, parent = AppNavKey.LibraryHub)
        page(
            R.string.gesture_action_inject_text,
            MainBottomNavDestination.Extension,
            AppNavKey.InjectTextSettings,
        )
        page(R.string.todo_title, MainBottomNavDestination.Extension, AppNavKey.TodoReminders)
        page(R.string.todo_preferences_title, MainBottomNavDestination.Extension, AppNavKey.TodoPreferences)
        page(R.string.todo_notification_settings_title, MainBottomNavDestination.Extension, AppNavKey.TodoNotificationSettings)
        page(
            R.string.todo_recognition_title,
            MainBottomNavDestination.Extension,
            AppNavKey.TodoRecognitionSettings,
            parent = AppNavKey.TodoReminders,
        )
        page(R.string.todo_sidebar_settings_title, MainBottomNavDestination.Extension, AppNavKey.TodoSidebarSettings)

        page(R.string.diagnostic_log_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionDiagnosticLogs)
        page(R.string.external_invocation_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionExternalInvocations)
        page(R.string.extension_freezer_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionFreezer)
        page(R.string.freezer_manage_apps, MainBottomNavDestination.Extension, AppNavKey.ExtensionFreezerApps, parent = AppNavKey.ExtensionFreezer)
        page(R.string.freezer_settings_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionFreezerSettings, parent = AppNavKey.ExtensionFreezerApps)
        page(R.string.main_nav_extension, MainBottomNavDestination.Extension, AppNavKey.ExtensionHub)
        page(R.string.launcher_shortcut_menu_entry_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionLauncherShortcutMenu, parent = AppNavKey.ExtensionExternalInvocations)
        page(R.string.missing_permissions_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionMissingPermissions, parent = AppNavKey.ExtensionBackup)
        page(R.string.privacy_policy_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionPrivacy, parent = AppNavKey.ExtensionAbout)
        page(R.string.about_third_party_notices_title, MainBottomNavDestination.Extension, AppNavKey.ExtensionThirdPartyNotices, parent = AppNavKey.ExtensionAbout)
        page(R.string.action_icon_library_title, MainBottomNavDestination.Extension, AppNavKey.GlobalIconLibrary)
        page(R.string.holographic_apps_entry_title, MainBottomNavDestination.Library, AppNavKey.HolographicLauncherApps, parent = AppNavKey.HolographicLauncherSettings)
        page(R.string.holographic_launcher_entry_title, MainBottomNavDestination.Library, AppNavKey.HolographicLauncherSettings, parent = AppNavKey.LibraryHub)
        page(R.string.dual_ring_launcher_title, MainBottomNavDestination.Library, AppNavKey.DualRingLauncherSettings, parent = AppNavKey.LibraryHub)
        page(R.string.master_cloak_title, MainBottomNavDestination.Extension, AppNavKey.MasterCloakSettings)
        page(R.string.hidden_apps_title, MainBottomNavDestination.Library, AppNavKey.HomeHiddenApps, parent = AppNavKey.HomeLayout)
        page(R.string.layout_settings_title, MainBottomNavDestination.Library, AppNavKey.HomeLayout, parent = AppNavKey.LibraryHub)
        page(R.string.honeycomb_display_settings_entry, MainBottomNavDestination.Library, AppNavKey.HoneycombDisplaySettings, parent = AppNavKey.HoneycombLauncher)
        page(R.string.honeycomb_launcher_editor_title, MainBottomNavDestination.Library, AppNavKey.HoneycombLauncher, parent = AppNavKey.LibraryHub)
        page(R.string.icon_theme_title, MainBottomNavDestination.Extension, AppNavKey.IconThemeSettings)
        page(R.string.link_dispatch_history_title, MainBottomNavDestination.Extension, AppNavKey.LinkDispatchHistory, parent = AppNavKey.LinkDispatchSettings)
        page(R.string.link_dispatch_title, MainBottomNavDestination.Extension, AppNavKey.LinkDispatchSettings)
        page(R.string.link_extraction_rules_title, MainBottomNavDestination.Extension, AppNavKey.LinkExtractionRules, parent = AppNavKey.LinkRules)
        page(R.string.link_rules_title, MainBottomNavDestination.Extension, AppNavKey.LinkRules, parent = AppNavKey.LinkDispatchSettings)
        page(R.string.macro_list_title, MainBottomNavDestination.Library, AppNavKey.MacroList, parent = AppNavKey.LibraryHub)
        page(R.string.page_scroll_prefs_title, MainBottomNavDestination.Extension, AppNavKey.PageScrollSettings)
        // 2026-12-13：启动器/面板的设置入口搬进库（属“面板与启动”组）。
        // 2026-12-15：Dock 栏入口改到首页「特色功能」。
        page(R.string.quick_launcher_editor_title, MainBottomNavDestination.Library, AppNavKey.QuickLauncher, parent = AppNavKey.LibraryHub)
        page(R.string.quick_wheel_title, MainBottomNavDestination.Library, AppNavKey.QuickWheelList, parent = AppNavKey.LibraryHub)
        page(R.string.dock_title, MainBottomNavDestination.Home, AppNavKey.DockSettings, parent = AppNavKey.HomeMain)
        page(R.string.dock_pinned_actions_title, MainBottomNavDestination.Home, AppNavKey.DockPinnedActions, parent = AppNavKey.DockSettings)
        page(R.string.fv_ring_launcher_entry_title, MainBottomNavDestination.Library, AppNavKey.RingLauncherSettings, parent = AppNavKey.LibraryHub)
        page(R.string.share_sheet_settings_title, MainBottomNavDestination.Extension, AppNavKey.ShareSheetSettings)
        page(R.string.shell_panel_history_title, MainBottomNavDestination.Library, AppNavKey.ShellCommandHistory, parent = AppNavKey.ShellCommands)
        page(R.string.shell_panel_title, MainBottomNavDestination.Library, AppNavKey.ShellCommands, parent = AppNavKey.LibraryHub)
        page(R.string.stash_clipboard_settings_title, MainBottomNavDestination.Extension, AppNavKey.StashClipboard)
        page(R.string.floating_panel_title, MainBottomNavDestination.Extension, AppNavKey.StashPanelSettings, parent = AppNavKey.StashClipboard)
        page(R.string.toast_history_title, MainBottomNavDestination.Extension, AppNavKey.ToastHistory, parent = AppNavKey.NotificationHistory)
        page(R.string.widget_panel_settings_title, MainBottomNavDestination.Library, AppNavKey.WidgetPanel, parent = AppNavKey.LibraryHub)
    }

    /**
     * 一页 = 手写的页面元数据 + 自动生成的行 + 手工补充的行。
     *
     * 行去重放在这里：同一行既可能被生成器抽到，又可能因为文案特殊被手工补一份。
     */
    private fun MutableList<SettingsSearchPage>.page(
        @StringRes title: Int,
        tab: MainBottomNavDestination,
        key: AppNavKey,
        parent: AppNavKey? = null,
        /** 设置行按哪个路由的生成结果挂载（落地页与设置页分离时用，如 T9 组件详情）。 */
        rowsKey: AppNavKey? = null,
    ) {
        val sourceKey = rowsKey ?: key
        val rows = (
            SettingsSearchRowsFromSource[sourceKey].orEmpty() +
                SettingsSearchRowOverrides.byPage[sourceKey].orEmpty()
            )
            .distinct()
            .map { SettingsSearchRow(it) }
        add(SettingsSearchPage(title = title, tab = tab, key = key, parent = parent, rows = rows))
    }
}
