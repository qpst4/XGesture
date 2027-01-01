package com.slideindex.app.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

internal object SettingsPreferenceKeys {

    /** 设置 schema 版本（见 SettingsSchemaMigrations）。 */
    val SETTINGS_SCHEMA_VERSION = intPreferencesKey("settings_schema_version")
    val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
    val LEFT_EDGE_ENABLED = booleanPreferencesKey("left_edge_enabled")
    val RIGHT_EDGE_ENABLED = booleanPreferencesKey("right_edge_enabled")
    val LEFT_EDGE_TRIGGER_WIDTH = floatPreferencesKey("left_edge_trigger_width_dp")
    val RIGHT_EDGE_TRIGGER_WIDTH = floatPreferencesKey("right_edge_trigger_width_dp")
    val BOTTOM_EDGE_TRIGGER_WIDTH = floatPreferencesKey("bottom_edge_trigger_width_dp")
    val TOP_EDGE_TRIGGER_WIDTH = floatPreferencesKey("top_edge_trigger_width_dp")
    val LEFT_TRIGGER_TOP = floatPreferencesKey("left_trigger_top_fraction")
    val RIGHT_TRIGGER_TOP = floatPreferencesKey("right_trigger_top_fraction")
    val LEFT_TRIGGER_HEIGHT = floatPreferencesKey("left_trigger_height_fraction")
    val RIGHT_TRIGGER_HEIGHT = floatPreferencesKey("right_trigger_height_fraction")
    val TRIGGER_EDGE_WIDTH_NULLABLE_MIGRATED = booleanPreferencesKey("trigger_edge_width_nullable_migrated")
    val LEFT_TRIGGER_HANDLES = stringSetPreferencesKey("left_trigger_handles")
    val RIGHT_TRIGGER_HANDLES = stringSetPreferencesKey("right_trigger_handles")
    val BOTTOM_TRIGGER_HANDLES = stringSetPreferencesKey("bottom_trigger_handles")
    val TOP_TRIGGER_HANDLES = stringSetPreferencesKey("top_trigger_handles")
    val LEFT_TRIGGER_HANDLES_LANDSCAPE = stringSetPreferencesKey("left_trigger_handles_landscape")
    val RIGHT_TRIGGER_HANDLES_LANDSCAPE = stringSetPreferencesKey("right_trigger_handles_landscape")
    val BOTTOM_TRIGGER_HANDLES_LANDSCAPE = stringSetPreferencesKey("bottom_trigger_handles_landscape")
    val TOP_TRIGGER_HANDLES_LANDSCAPE = stringSetPreferencesKey("top_trigger_handles_landscape")
    val LANDSCAPE_TRIGGERS_INITIALIZED = booleanPreferencesKey("landscape_triggers_initialized")
    val GESTURE_RULES_LANDSCAPE = stringSetPreferencesKey("gesture_rules_landscape")
    val LEFT_DEFAULT_TRIGGER_MODE_LANDSCAPE = intPreferencesKey("left_default_trigger_mode_landscape")
    val RIGHT_DEFAULT_TRIGGER_MODE_LANDSCAPE = intPreferencesKey("right_default_trigger_mode_landscape")
    val BOTTOM_DEFAULT_TRIGGER_MODE_LANDSCAPE = intPreferencesKey("bottom_default_trigger_mode_landscape")
    val TOP_DEFAULT_TRIGGER_MODE_LANDSCAPE = intPreferencesKey("top_default_trigger_mode_landscape")
    val INTERCEPT_SYSTEM_BACK = booleanPreferencesKey("intercept_system_back_gesture")
    val TRIGGER_LAYOUT_PREVIEW = booleanPreferencesKey("trigger_layout_preview_enabled")
    val SYSTEM_GESTURE_TAKEOVER_TOP = booleanPreferencesKey("system_gesture_takeover_top")
    val SYSTEM_GESTURE_TAKEOVER_SIDES = booleanPreferencesKey("system_gesture_takeover_sides")
    val SYSTEM_GESTURE_TAKEOVER_BOTTOM = booleanPreferencesKey("system_gesture_takeover_bottom")
    val NATIVE_TOUCH_TAKEOVER_ENABLED = booleanPreferencesKey("native_touch_takeover_enabled")
    val NATIVE_TOUCH_TAKEOVER_TOP = booleanPreferencesKey("native_touch_takeover_top")
    val NATIVE_TOUCH_TAKEOVER_SIDES = booleanPreferencesKey("native_touch_takeover_sides")
    val NATIVE_TOUCH_TAKEOVER_BOTTOM = booleanPreferencesKey("native_touch_takeover_bottom")
    val NATIVE_TOUCH_TAKEOVER_DOCK = booleanPreferencesKey("native_touch_takeover_dock")
    val LIMIT_MAX_INTERCEPT_LENGTH = booleanPreferencesKey("limit_max_intercept_length")
    val LEFT_DEFAULT_TRIGGER_MODE = intPreferencesKey("left_default_trigger_mode")
    val RIGHT_DEFAULT_TRIGGER_MODE = intPreferencesKey("right_default_trigger_mode")
    val BOTTOM_DEFAULT_TRIGGER_MODE = intPreferencesKey("bottom_default_trigger_mode")
    val TOP_DEFAULT_TRIGGER_MODE = intPreferencesKey("top_default_trigger_mode")
    val SHORT_SWIPE_DISTANCE_DP = floatPreferencesKey("short_swipe_distance_dp")
    val LONG_SWIPE_DISTANCE_DP = floatPreferencesKey("long_swipe_distance_dp")
    val EDGE_LONG_PRESS_MS = intPreferencesKey("edge_long_press_ms")
    val GESTURE_HINT_ENABLED = booleanPreferencesKey("gesture_hint_enabled")
    val GESTURE_HINT_STYLE = intPreferencesKey("gesture_hint_style")
    val GESTURE_HINT_FINGER_OFFSET_DP = floatPreferencesKey("gesture_hint_finger_offset_dp")
    val ANDROID_BACK_COLOR_SOURCE = intPreferencesKey("android_back_color_source")
    val SWIPE_HOVER_DURATION_MS = intPreferencesKey("swipe_hover_duration_ms")
    val TRIGGER_DOUBLE_TAP_INTERVAL_MS = intPreferencesKey("trigger_double_tap_interval_ms")
    val ANIMATION_STYLES = stringPreferencesKey("animation_styles")
    val GESTURE_ANGLE_UP = floatPreferencesKey("gesture_angle_up")
    val GESTURE_ANGLE_UP_RIGHT = floatPreferencesKey("gesture_angle_up_right")
    val GESTURE_ANGLE_IN = floatPreferencesKey("gesture_angle_in")
    val GESTURE_ANGLE_DOWN_RIGHT = floatPreferencesKey("gesture_angle_down_right")
    val GESTURE_ANGLE_DOWN = floatPreferencesKey("gesture_angle_down")
    val GESTURE_ANGLE_LEFT_P1 = floatPreferencesKey("gesture_angle_left_p1")
    val GESTURE_ANGLE_LEFT_P2 = floatPreferencesKey("gesture_angle_left_p2")
    val GESTURE_ANGLE_LEFT_P3 = floatPreferencesKey("gesture_angle_left_p3")
    val GESTURE_ANGLE_LEFT_P4 = floatPreferencesKey("gesture_angle_left_p4")
    val GESTURE_ANGLE_RIGHT_P1 = floatPreferencesKey("gesture_angle_right_p1")
    val GESTURE_ANGLE_RIGHT_P2 = floatPreferencesKey("gesture_angle_right_p2")
    val GESTURE_ANGLE_RIGHT_P3 = floatPreferencesKey("gesture_angle_right_p3")
    val GESTURE_ANGLE_RIGHT_P4 = floatPreferencesKey("gesture_angle_right_p4")
    val GESTURE_ANGLE_BOTTOM_P1 = floatPreferencesKey("gesture_angle_bottom_p1")
    val GESTURE_ANGLE_BOTTOM_P2 = floatPreferencesKey("gesture_angle_bottom_p2")
    val GESTURE_ANGLE_BOTTOM_P3 = floatPreferencesKey("gesture_angle_bottom_p3")
    val GESTURE_ANGLE_BOTTOM_P4 = floatPreferencesKey("gesture_angle_bottom_p4")
    val GESTURE_ANGLE_TOP_P1 = floatPreferencesKey("gesture_angle_top_p1")
    val GESTURE_ANGLE_TOP_P2 = floatPreferencesKey("gesture_angle_top_p2")
    val GESTURE_ANGLE_TOP_P3 = floatPreferencesKey("gesture_angle_top_p3")
    val GESTURE_ANGLE_TOP_P4 = floatPreferencesKey("gesture_angle_top_p4")
    val EDGE_TRIGGER_WIDTH = floatPreferencesKey("edge_trigger_width_dp")
    val TRIGGER_TOP = floatPreferencesKey("trigger_top_fraction")
    val TRIGGER_HEIGHT = floatPreferencesKey("trigger_height_fraction")
    val INDEX_HEIGHT = floatPreferencesKey("index_height_fraction")
    /** 字母索引条顶边在可用高度里的位置比例（0 = 最上，1 = 最下，0.5 = 居中）。 */
    val INDEX_VERTICAL_POSITION = floatPreferencesKey("index_vertical_position_fraction")
    val HIDE_EMPTY_INDEX_LETTERS = booleanPreferencesKey("hide_empty_index_letters")
    val APPS_PER_ROW = intPreferencesKey("apps_per_row")
    val QUICK_LAUNCHER_COLUMNS_PER_PAGE = intPreferencesKey("quick_launcher_columns_per_page")
    val QUICK_LAUNCHER_ROWS_PER_PAGE = intPreferencesKey("quick_launcher_rows_per_page")
    val PANEL_OPACITY = floatPreferencesKey("panel_opacity")
    val TASK_SWITCHER_PANEL_WIDTH_DP = intPreferencesKey("task_switcher_panel_width_dp")
    val TASK_SWITCHER_CLOSE_MODE = intPreferencesKey("task_switcher_close_mode")
    /** 任务切换器面板相对默认位置的固定水平 / 垂直偏移（dp，-100..100）。 */
    val TASK_SWITCHER_OFFSET_X_DP = intPreferencesKey("task_switcher_offset_x_dp")
    val TASK_SWITCHER_OFFSET_Y_DP = intPreferencesKey("task_switcher_offset_y_dp")
    /** 任务切换器触控光标：是否显示虚拟光标 + 光标放大比例（1.0–5.0）。 */
    val TASK_SWITCHER_CURSOR_ENABLED = booleanPreferencesKey("task_switcher_cursor_enabled")
    val TASK_SWITCHER_CURSOR_SCALE = floatPreferencesKey("task_switcher_cursor_scale")
    /** 光标持续处在收起侧（面板左/右边缘外）多久后收起面板（秒，0–1.5）。 */
    val TASK_SWITCHER_CURSOR_DISMISS_SEC = floatPreferencesKey("task_switcher_cursor_dismiss_sec")
    /** 光标持续处在其余面板外侧多久后隐藏光标（秒，0–1.5）。 */
    val TASK_SWITCHER_CURSOR_CANCEL_SEC = floatPreferencesKey("task_switcher_cursor_cancel_sec")
    /** 「上一个应用程序」动作的切换方式，见 [PreviousAppMode]。 */
    val PREVIOUS_APP_MODE = intPreferencesKey("previous_app_mode")
    /** 「上一个应用程序」动作是否以小窗模式打开目标应用。 */
    val PREVIOUS_APP_SMALL_WINDOW = booleanPreferencesKey("previous_app_small_window")
    /** 「音乐识别」动作的识别方式，见 [MusicRecognitionEngine]。 */
    val MUSIC_RECOGNITION_ENGINE = intPreferencesKey("music_recognition_engine")

    /** 「截屏」动作：自取帧保存时是否裁掉状态栏。 */
    val SCREENSHOT_TRIM_STATUS_BAR = booleanPreferencesKey("screenshot_trim_status_bar")

    // —— 即圈即搜（MiCTS）设置 ——
    val CIRCLE_TO_SEARCH_DEFAULT_TRIGGER_DELAY_MS = longPreferencesKey("circle_to_search_default_trigger_delay_ms")
    val CIRCLE_TO_SEARCH_TILE_TRIGGER_DELAY_MS = longPreferencesKey("circle_to_search_tile_trigger_delay_ms")
    val CIRCLE_TO_SEARCH_VIBRATE = booleanPreferencesKey("circle_to_search_vibrate")
    val CIRCLE_TO_SEARCH_ASYNC_TRIGGER = booleanPreferencesKey("circle_to_search_async_trigger")
    val CIRCLE_TO_SEARCH_TRIGGER_SERVICE = intPreferencesKey("circle_to_search_trigger_service")
    val CIRCLE_TO_SEARCH_GESTURE_TRIGGER = booleanPreferencesKey("circle_to_search_gesture_trigger")
    val CIRCLE_TO_SEARCH_HOME_TRIGGER = booleanPreferencesKey("circle_to_search_home_trigger")
    val CIRCLE_TO_SEARCH_DEVICE_SPOOF = booleanPreferencesKey("circle_to_search_device_spoof")
    val CIRCLE_TO_SEARCH_SPOOF_MANUFACTURER = stringPreferencesKey("circle_to_search_spoof_manufacturer")
    val CIRCLE_TO_SEARCH_SPOOF_BRAND = stringPreferencesKey("circle_to_search_spoof_brand")
    val CIRCLE_TO_SEARCH_SPOOF_MODEL = stringPreferencesKey("circle_to_search_spoof_model")
    val CIRCLE_TO_SEARCH_SPOOF_DEVICE = stringPreferencesKey("circle_to_search_spoof_device")

    /** 「锁屏」动作：锁屏前是否先播 3 秒收暗过渡动画。 */
    val SCREEN_OFF_ANIMATION_ENABLED = booleanPreferencesKey("screen_off_animation_enabled")

    /** 锁屏过渡动画的样式（0 四周收暗 / 1 自上而下 / 2 上下合拢 / 3 百叶窗 / 4 圆窗收缩）。 */
    val SCREEN_OFF_ANIMATION_STYLE = intPreferencesKey("screen_off_animation_style")

    /** 锁屏过渡动画时长（毫秒，1–3 秒）。 */
    val SCREEN_OFF_ANIMATION_DURATION_MS = intPreferencesKey("screen_off_animation_duration_ms")

    /** 「N 分钟后闹钟提醒」的自定义预设（分钟，逗号分隔）。 */
    val REMIND_PRESET_MINUTES = stringPreferencesKey("remind_preset_minutes")

    /** 「N 分钟后闹钟提醒」：是否改为拉起系统自带的倒计时。 */
    val REMIND_USE_SYSTEM_TIMER = booleanPreferencesKey("remind_use_system_timer")
    val FLOAT_BALL_EDGE_INSET_DP = intPreferencesKey("float_ball_edge_inset_dp")
    val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
    val HAPTIC_STRENGTH = intPreferencesKey("haptic_strength_level")
    val HAPTIC_GESTURE_TRIGGER_ENABLED = booleanPreferencesKey("haptic_gesture_trigger_enabled")
    val HAPTIC_LONG_THRESHOLD_ENABLED = booleanPreferencesKey("haptic_long_threshold_enabled")
    val HAPTIC_SHORT_THRESHOLD_ENABLED = booleanPreferencesKey("haptic_short_threshold_enabled")
    val HAPTIC_COMPOUND_TURN_ENABLED = booleanPreferencesKey("haptic_compound_turn_enabled")
    val HAPTIC_RETURN_SWIPE_ENABLED = booleanPreferencesKey("haptic_return_swipe_enabled")
    val HAPTIC_HOVER_ENABLED = booleanPreferencesKey("haptic_hover_enabled")
    val HAPTIC_LONG_PRESS_ENABLED = booleanPreferencesKey("haptic_long_press_enabled")
    val HAPTIC_SLOT_LETTER_ENABLED = booleanPreferencesKey("haptic_slot_letter_enabled")
    val HAPTIC_SLOT_APP_ENABLED = booleanPreferencesKey("haptic_slot_app_enabled")
    val HAPTIC_ACTION_CONFIRM_ENABLED = booleanPreferencesKey("haptic_action_confirm_enabled")
    val HAPTIC_SLOT_SELECTION_ENABLED = booleanPreferencesKey("haptic_slot_selection_enabled")
    val HAPTIC_CONFIRM_LAUNCH_ENABLED = booleanPreferencesKey("haptic_confirm_launch_enabled")
    val SELECTED_HINT_ICON_SIZE_DP = intPreferencesKey("selected_hint_icon_size_dp")
    val HIDE_FROM_RECENTS = booleanPreferencesKey("hide_from_recents")
    val PRIVILEGE_MODE = stringPreferencesKey("privilege_mode")
    val PREDICTIVE_BACK_ENABLED = booleanPreferencesKey("predictive_back_enabled")
    val APP_UI_LANGUAGE_TAG = stringPreferencesKey("app_ui_language_tag")
    val SWIPE_DISMISS_ENABLED = booleanPreferencesKey("swipe_dismiss_enabled")
    /** 应用内页面转场样式，值见 [PageTransitionStyle.id]。 */
    val PAGE_TRANSITION_STYLE = intPreferencesKey("page_transition_style")
    val SETTING_ICON_PLATE_ENABLED = booleanPreferencesKey("setting_icon_plate_enabled")
    val ACCESSIBILITY_KEEP_ALIVE = booleanPreferencesKey("accessibility_keep_alive")
    val FREE_WINDOW_ENABLED = booleanPreferencesKey("free_window_enabled")
    val FREE_WINDOW_MODE = intPreferencesKey("free_window_mode_id")
    val FREE_WINDOW_WIDTH = floatPreferencesKey("free_window_width_fraction")
    val FREE_WINDOW_HEIGHT = floatPreferencesKey("free_window_height_fraction")
    val FREE_WINDOW_LEFT = floatPreferencesKey("free_window_left_fraction")
    val FREE_WINDOW_TOP = floatPreferencesKey("free_window_top_fraction")
    /** 「跟随触发位置」：小窗按手势触发侧贴边、按触发高度居中。 */
    val FREE_WINDOW_FOLLOW_TRIGGER = booleanPreferencesKey("free_window_follow_trigger")
    /** 「小窗化当前应用」遇到已有小窗时：先恢复全屏，再转当前前台。 */
    val FREE_WINDOW_SWAP_EXISTING = booleanPreferencesKey("free_window_swap_existing")
    val FREE_WINDOW_LAND_WIDTH = floatPreferencesKey("free_window_land_width_fraction")
    val FREE_WINDOW_LAND_HEIGHT = floatPreferencesKey("free_window_land_height_fraction")
    val FREE_WINDOW_LAND_LEFT = floatPreferencesKey("free_window_land_left_fraction")
    val FREE_WINDOW_LAND_TOP = floatPreferencesKey("free_window_land_top_fraction")
    // 小窗 dp 物理尺寸存储（对齐 GestureEVO）
    val FREE_WINDOW_WIDTH_DP = intPreferencesKey("free_window_width_dp_v2")
    val FREE_WINDOW_HEIGHT_DP = intPreferencesKey("free_window_height_dp_v2")
    val FREE_WINDOW_LEFT_DP = intPreferencesKey("free_window_left_dp_v2")
    val FREE_WINDOW_TOP_DP = intPreferencesKey("free_window_top_dp_v2")
    val FREE_WINDOW_EDGE_MARGIN_DP = intPreferencesKey("free_window_edge_margin_dp_v2")
    val FREE_WINDOW_LAND_WIDTH_DP = intPreferencesKey("free_window_land_width_dp_v2")
    val FREE_WINDOW_LAND_HEIGHT_DP = intPreferencesKey("free_window_land_height_dp_v2")
    val FREE_WINDOW_LAND_LEFT_DP = intPreferencesKey("free_window_land_left_dp_v2")
    val FREE_WINDOW_LAND_TOP_DP = intPreferencesKey("free_window_land_top_dp_v2")
    val FREE_WINDOW_LAND_EDGE_MARGIN_DP = intPreferencesKey("free_window_land_edge_margin_dp_v2")
    val APP_LAUNCH_POLICY = intPreferencesKey("app_launch_policy_id")
    val LONG_PRESS_LAUNCH_DURATION = intPreferencesKey("long_press_launch_duration_ms")
    val HIDDEN_APP_PACKAGES = stringSetPreferencesKey("hidden_app_packages")
    val EXCLUDED_TRIGGER_APP_PACKAGES = stringSetPreferencesKey("excluded_trigger_app_packages")
    val EXCLUDED_APP_SCOPES = stringSetPreferencesKey("excluded_app_scopes")
    val EXCLUDED_APP_DEFAULT_SCOPES = stringPreferencesKey("excluded_app_default_scopes")
    /** “切换上一应用”动作需要忽略的包名（输入法之外的用户自定义黑名单）。 */
    val PREVIOUS_APP_EXCLUDED_PACKAGES = stringSetPreferencesKey("previous_app_excluded_packages")
    /** 启动器空槽自动填充的排除名单（角轮/圆环共用）。 */
    val AUTO_FILL_EXCLUDED_PACKAGES = stringSetPreferencesKey("auto_fill_excluded_packages")
    val GESTURE_RULES = stringSetPreferencesKey("gesture_rules")
    val QUICK_LAUNCHER = stringSetPreferencesKey("quick_launcher")
    val QUICK_LAUNCHER_PANELS = stringSetPreferencesKey("quick_launcher_panels")
    val QUICK_LAUNCHER_BACKGROUND_OPACITY_PERCENT = intPreferencesKey("quick_launcher_background_opacity_percent")
    val QUICK_LAUNCHER_ICON_SIZE_DP = intPreferencesKey("quick_launcher_icon_size_dp")
    val QUICK_LAUNCHER_ICON_SPACING_DP = intPreferencesKey("quick_launcher_icon_spacing_dp")
    val QUICK_LAUNCHER_ROW_SPACING_DP = intPreferencesKey("quick_launcher_row_spacing_dp")
    val QUICK_LAUNCHER_ICON_SHAPE = intPreferencesKey("quick_launcher_icon_shape")
    val QUICK_LAUNCHER_BLUR_RADIUS_DP = intPreferencesKey("quick_launcher_blur_radius_dp")
    /** 快速启动器面板是否在图标下方显示名称（见 [QuickLauncherDisplaySettings.showLabels]）。 */
    val QUICK_LAUNCHER_SHOW_LABELS = booleanPreferencesKey("quick_launcher_show_labels")
    /** 快速启动器面板底部操作栏显隐（编辑态强制显示，见 [QuickLauncherDisplaySettings.showToolbar]）。 */
    val QUICK_LAUNCHER_SHOW_TOOLBAR = booleanPreferencesKey("quick_launcher_show_toolbar")

    /**
     * 右侧面板是否左右镜像（见 [QuickLauncherDisplaySettings.mirrorOnRightSide]）。
     * 缺省 true：老用户升级后右侧面板维持原来的镜像排版。
     */
    val QUICK_LAUNCHER_MIRROR_ON_RIGHT_SIDE = booleanPreferencesKey("quick_launcher_mirror_on_right_side")
    /** 快速启动器多页时是否首尾循环翻页（见 [QuickLauncherDisplaySettings.cyclicPaging]）。 */
    val QUICK_LAUNCHER_CYCLIC_PAGING = booleanPreferencesKey("quick_launcher_cyclic_paging")
    val QUICK_LAUNCHER_LEFT = stringSetPreferencesKey("quick_launcher_left")
    val QUICK_LAUNCHER_RIGHT = stringSetPreferencesKey("quick_launcher_right")
    val HONEYCOMB_LAUNCHER = stringSetPreferencesKey("honeycomb_launcher")
    /** 快速启动轮盘：轮盘元数据（id / 形态 / 外观 / 名称）。 */
    val QUICK_WHEEL_ENTRIES = stringSetPreferencesKey("quick_wheel_entries")
    /** 快速启动轮盘：各容器（槽位）配置与单击 / 长按动作。 */
    val QUICK_WHEEL_SLOTS = stringSetPreferencesKey("quick_wheel_slots")
    val HONEYCOMB_ICON_SIZE_DP = intPreferencesKey("honeycomb_icon_size_dp")
    val HONEYCOMB_SPACING_DP = intPreferencesKey("honeycomb_spacing_dp")
    val HONEYCOMB_ANIMATION_SPEED = intPreferencesKey("honeycomb_animation_speed")
    val HONEYCOMB_INERTIA = intPreferencesKey("honeycomb_inertia")
    val HONEYCOMB_CENTER_SCALE = intPreferencesKey("honeycomb_center_scale")
    val HONEYCOMB_EDGE_SCALE = intPreferencesKey("honeycomb_edge_scale")
    val HONEYCOMB_SELECTION_SCALE = intPreferencesKey("honeycomb_selection_scale")
    val HONEYCOMB_EMPTY_TAP_CLOSE = booleanPreferencesKey("honeycomb_empty_tap_close")
    val HONEYCOMB_SHOW_SELECTED_NAME = booleanPreferencesKey("honeycomb_show_selected_name")
    val HONEYCOMB_SELECTED_HINT_ICON_SIZE_DP = intPreferencesKey("honeycomb_selected_hint_icon_size_dp")
    val HONEYCOMB_FOLLOW_FINGER = booleanPreferencesKey("honeycomb_follow_finger")
    val HONEYCOMB_FIXED_X_PERCENT = intPreferencesKey("honeycomb_fixed_x_percent")
    val HONEYCOMB_FIXED_Y_PERCENT = intPreferencesKey("honeycomb_fixed_y_percent")
    val HONEYCOMB_BACKGROUND_STYLE = intPreferencesKey("honeycomb_background_style")
    val HONEYCOMB_BLUR_DP = intPreferencesKey("honeycomb_blur_dp")
    val HONEYCOMB_DIM_PERCENT = intPreferencesKey("honeycomb_dim_percent")
    val HONEYCOMB_DISC_SIZE_PERCENT = intPreferencesKey("honeycomb_disc_size_percent")
    val APP_CAROUSEL_CANCEL_DISTANCE_DP = intPreferencesKey("app_carousel_cancel_distance_dp")
    val APP_CAROUSEL_SEPARATE_CANCEL_DISTANCES = booleanPreferencesKey("app_carousel_separate_cancel_distances")
    val APP_CAROUSEL_CANCEL_DISTANCE_UP_DP = intPreferencesKey("app_carousel_cancel_distance_up_dp")
    val APP_CAROUSEL_CANCEL_DISTANCE_DOWN_DP = intPreferencesKey("app_carousel_cancel_distance_down_dp")
    val APP_CAROUSEL_CANCEL_BOTH_DIRECTIONS = booleanPreferencesKey("app_carousel_cancel_both_directions")
    val APP_CAROUSEL_SLIDE_REVERSED = booleanPreferencesKey("app_carousel_slide_reversed")
    val APP_CAROUSEL_VERTICAL_STYLE = booleanPreferencesKey("app_carousel_vertical_style")
    val CUSTOM_INDEX_JSON = stringPreferencesKey("custom_index_json")
    val CUSTOM_WIDGETS_JSON = stringPreferencesKey("custom_widgets_json")
    val APP_CAROUSEL_SLIDE_SENSITIVITY = intPreferencesKey("app_carousel_slide_sensitivity")
    val APP_CAROUSEL_LIST_SOURCE = intPreferencesKey("app_carousel_list_source")
    val APP_CAROUSEL_CLOSE_MODE = intPreferencesKey("app_carousel_close_mode")
    val FV_RING_LAUNCHER_CIRCLE_COUNT = intPreferencesKey("fv_ring_launcher_circle_count")
    val FV_RING_LAUNCHER_ICON_SIZE_DP = floatPreferencesKey("fv_ring_launcher_icon_size_dp")
    val FV_RING_LAUNCHER_ICON_SHAPE = stringPreferencesKey("fv_ring_launcher_icon_shape")
    val FV_RING_LAUNCHER_BASE_RADIUS_DP = floatPreferencesKey("fv_ring_launcher_base_radius_dp")
    val FV_RING_LAUNCHER_LAYER_GAP_DP = floatPreferencesKey("fv_ring_launcher_layer_gap_dp")
    val FV_RING_LAUNCHER_END_MARGIN_DEG = floatPreferencesKey("fv_ring_launcher_end_margin_deg")
    val FV_RING_LAUNCHER_SLOTS = stringSetPreferencesKey("fv_ring_launcher_slots")
    val FV_RING_LAUNCHER_SLOT_ICON_OVERRIDES = stringSetPreferencesKey("fv_ring_launcher_slot_icon_overrides")
    /** 圆环槽位「快速启动器未指定面板」历史数据的一次性归一化标记。 */
    val FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED =
        booleanPreferencesKey("fv_ring_launcher_panel_reference_migrated")
    val FV_RING_LAUNCHER_LINK_AXES = booleanPreferencesKey("fv_ring_launcher_link_axes")
    val FV_RING_LAUNCHER_LINK_APPEARANCE_AXES = booleanPreferencesKey("fv_ring_launcher_link_appearance_axes")
    val FV_RING_LAUNCHER_LINK_SLOT_AXES = booleanPreferencesKey("fv_ring_launcher_link_slot_axes")
    val FV_RING_LAUNCHER_HORIZONTAL_CIRCLE_COUNT = intPreferencesKey("fv_ring_launcher_horizontal_circle_count")
    val FV_RING_LAUNCHER_HORIZONTAL_ICON_SIZE_DP = floatPreferencesKey("fv_ring_launcher_horizontal_icon_size_dp")
    val FV_RING_LAUNCHER_HORIZONTAL_ICON_SHAPE = stringPreferencesKey("fv_ring_launcher_horizontal_icon_shape")
    val FV_RING_LAUNCHER_HORIZONTAL_BASE_RADIUS_DP = floatPreferencesKey("fv_ring_launcher_horizontal_base_radius_dp")
    val FV_RING_LAUNCHER_HORIZONTAL_LAYER_GAP_DP = floatPreferencesKey("fv_ring_launcher_horizontal_layer_gap_dp")
    val FV_RING_LAUNCHER_HORIZONTAL_END_MARGIN_DEG = floatPreferencesKey("fv_ring_launcher_horizontal_end_margin_deg")
    val FV_RING_LAUNCHER_HORIZONTAL_SLOTS = stringSetPreferencesKey("fv_ring_launcher_horizontal_slots")
    val FV_RING_LAUNCHER_HORIZONTAL_SLOT_ICON_OVERRIDES =
        stringSetPreferencesKey("fv_ring_launcher_horizontal_slot_icon_overrides")
    val FV_RING_LAUNCHER_SHOW_TOOLBAR = booleanPreferencesKey("fv_ring_launcher_show_toolbar")
    val FV_RING_LAUNCHER_HORIZONTAL_SHOW_TOOLBAR =
        booleanPreferencesKey("fv_ring_launcher_horizontal_show_toolbar")
    /** 圆环底部「手写检索条」总开关。 */
    val FV_RING_LAUNCHER_SEARCH_ENABLED =
        booleanPreferencesKey("fv_ring_launcher_search_enabled")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_ENABLED =
        booleanPreferencesKey("fv_ring_launcher_horizontal_search_enabled")
    /**
     * 旧版检索条四按钮位置：贴左/贴右 + 离该边的距离（按宽/高比例，垂直从顶部算）。
     * 只为读取历史配置并换算成新坐标，新代码写入下面 POSITION_X / POSITION_Y。
     */
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_SIDE =
        intPreferencesKey("fv_ring_launcher_search_buttons_side")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_SIDE =
        intPreferencesKey("fv_ring_launcher_horizontal_search_buttons_side")
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_X =
        floatPreferencesKey("fv_ring_launcher_search_buttons_offset_x")
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_OFFSET_Y =
        floatPreferencesKey("fv_ring_launcher_search_buttons_offset_y")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_OFFSET_X =
        floatPreferencesKey("fv_ring_launcher_horizontal_search_buttons_offset_x")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_OFFSET_Y =
        floatPreferencesKey("fv_ring_launcher_horizontal_search_buttons_offset_y")
    /** 检索条四按钮组的位置：水平以左手为基准 0 = 贴左、1 = 贴右（右手镜像）；垂直 0 = 贴下、1 = 贴上。 */
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_POSITION_X =
        floatPreferencesKey("fv_ring_launcher_search_buttons_position_x")
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_POSITION_Y =
        floatPreferencesKey("fv_ring_launcher_search_buttons_position_y")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_POSITION_X =
        floatPreferencesKey("fv_ring_launcher_horizontal_search_buttons_position_x")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_POSITION_Y =
        floatPreferencesKey("fv_ring_launcher_horizontal_search_buttons_position_y")
    /** 手写检索条三按钮的直径（dp）。 */
    val FV_RING_LAUNCHER_SEARCH_BUTTONS_SIZE =
        floatPreferencesKey("fv_ring_launcher_search_buttons_size")
    val FV_RING_LAUNCHER_HORIZONTAL_SEARCH_BUTTONS_SIZE =
        floatPreferencesKey("fv_ring_launcher_horizontal_search_buttons_size")

    /**
     * 圆环启动器偏好键由 `fv_app_switcher_*` 改名为 `fv_ring_launcher_*` 后，
     * 存量用户数据仍写在旧键名下。这些字符串是**已经落盘的历史字面值，不可再改**，
     * 只由 [OverlaySettingsMutator.migrateFvRingLauncherPreferenceKeysOnce] 一次性搬到新键。
     *
     * 注意：这里的字面值必须保持 `fv_app_switcher_` 前缀。曾经因为一次全局改名脚本
     * 把这一段的字面值也一起改成了 `fv_ring_launcher_`，导致搬运清单变成「旧键 == 新键」，
     * 迁移于是「读了新键、又删掉新键」，直接清空了用户的圆环槽位（真机已复现）。
     * [RingLauncherSlotPayloadSurvivalTest] 专门守着这个不变量。
     */
    private val LEGACY_FV_RING_LAUNCHER_CIRCLE_COUNT = intPreferencesKey("fv_app_switcher_circle_count")
    private val LEGACY_FV_RING_LAUNCHER_ICON_SIZE_DP = floatPreferencesKey("fv_app_switcher_icon_size_dp")
    private val LEGACY_FV_RING_LAUNCHER_ICON_SHAPE = stringPreferencesKey("fv_app_switcher_icon_shape")
    private val LEGACY_FV_RING_LAUNCHER_BASE_RADIUS_DP = floatPreferencesKey("fv_app_switcher_base_radius_dp")
    private val LEGACY_FV_RING_LAUNCHER_LAYER_GAP_DP = floatPreferencesKey("fv_app_switcher_layer_gap_dp")
    private val LEGACY_FV_RING_LAUNCHER_END_MARGIN_DEG = floatPreferencesKey("fv_app_switcher_end_margin_deg")
    private val LEGACY_FV_RING_LAUNCHER_SLOTS = stringSetPreferencesKey("fv_app_switcher_slots")
    private val LEGACY_FV_RING_LAUNCHER_SLOT_ICON_OVERRIDES =
        stringSetPreferencesKey("fv_app_switcher_slot_icon_overrides")
    private val LEGACY_FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED =
        booleanPreferencesKey("fv_app_switcher_panel_reference_migrated")
    private val LEGACY_FV_RING_LAUNCHER_LINK_AXES = booleanPreferencesKey("fv_app_switcher_link_axes")
    private val LEGACY_FV_RING_LAUNCHER_LINK_APPEARANCE_AXES =
        booleanPreferencesKey("fv_app_switcher_link_appearance_axes")
    private val LEGACY_FV_RING_LAUNCHER_LINK_SLOT_AXES = booleanPreferencesKey("fv_app_switcher_link_slot_axes")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_CIRCLE_COUNT =
        intPreferencesKey("fv_app_switcher_horizontal_circle_count")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_ICON_SIZE_DP =
        floatPreferencesKey("fv_app_switcher_horizontal_icon_size_dp")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_ICON_SHAPE =
        stringPreferencesKey("fv_app_switcher_horizontal_icon_shape")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_BASE_RADIUS_DP =
        floatPreferencesKey("fv_app_switcher_horizontal_base_radius_dp")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_LAYER_GAP_DP =
        floatPreferencesKey("fv_app_switcher_horizontal_layer_gap_dp")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_END_MARGIN_DEG =
        floatPreferencesKey("fv_app_switcher_horizontal_end_margin_deg")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SLOTS =
        stringSetPreferencesKey("fv_app_switcher_horizontal_slots")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SLOT_ICON_OVERRIDES =
        stringSetPreferencesKey("fv_app_switcher_horizontal_slot_icon_overrides")
    private val LEGACY_FV_RING_LAUNCHER_SHOW_TOOLBAR = booleanPreferencesKey("fv_app_switcher_show_toolbar")
    private val LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SHOW_TOOLBAR =
        booleanPreferencesKey("fv_app_switcher_horizontal_show_toolbar")

    /**
     * 偏好键改名的搬运标记，仅用于记录「跑过搬运」。刻意不作为搬运的前置条件：
     * 导入旧设置备份会把 `fv_ring_launcher_*` 写回来，靠标记早退会让旧值永久搁浅。
     */
    val FV_RING_LAUNCHER_KEYS_RENAMED =
        booleanPreferencesKey("fv_ring_launcher_keys_renamed")

    /**
     * 旧 `fv_ring_launcher_*` → 新 `fv_ring_launcher_*` 的搬运清单（顺序无关）。
     * 只在 [OverlaySettingsMutator.migrateFvRingLauncherPreferenceKeysOnce] 里使用。
     */
    internal fun legacyFvRingLauncherRenamePairs():
        List<Pair<Preferences.Key<*>, Preferences.Key<*>>> = listOf(
        LEGACY_FV_RING_LAUNCHER_CIRCLE_COUNT to FV_RING_LAUNCHER_CIRCLE_COUNT,
        LEGACY_FV_RING_LAUNCHER_ICON_SIZE_DP to FV_RING_LAUNCHER_ICON_SIZE_DP,
        LEGACY_FV_RING_LAUNCHER_ICON_SHAPE to FV_RING_LAUNCHER_ICON_SHAPE,
        LEGACY_FV_RING_LAUNCHER_BASE_RADIUS_DP to FV_RING_LAUNCHER_BASE_RADIUS_DP,
        LEGACY_FV_RING_LAUNCHER_LAYER_GAP_DP to FV_RING_LAUNCHER_LAYER_GAP_DP,
        LEGACY_FV_RING_LAUNCHER_END_MARGIN_DEG to FV_RING_LAUNCHER_END_MARGIN_DEG,
        LEGACY_FV_RING_LAUNCHER_SLOTS to FV_RING_LAUNCHER_SLOTS,
        LEGACY_FV_RING_LAUNCHER_SLOT_ICON_OVERRIDES to FV_RING_LAUNCHER_SLOT_ICON_OVERRIDES,
        LEGACY_FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED to FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED,
        LEGACY_FV_RING_LAUNCHER_LINK_AXES to FV_RING_LAUNCHER_LINK_AXES,
        LEGACY_FV_RING_LAUNCHER_LINK_APPEARANCE_AXES to FV_RING_LAUNCHER_LINK_APPEARANCE_AXES,
        LEGACY_FV_RING_LAUNCHER_LINK_SLOT_AXES to FV_RING_LAUNCHER_LINK_SLOT_AXES,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_CIRCLE_COUNT to FV_RING_LAUNCHER_HORIZONTAL_CIRCLE_COUNT,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_ICON_SIZE_DP to FV_RING_LAUNCHER_HORIZONTAL_ICON_SIZE_DP,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_ICON_SHAPE to FV_RING_LAUNCHER_HORIZONTAL_ICON_SHAPE,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_BASE_RADIUS_DP to FV_RING_LAUNCHER_HORIZONTAL_BASE_RADIUS_DP,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_LAYER_GAP_DP to FV_RING_LAUNCHER_HORIZONTAL_LAYER_GAP_DP,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_END_MARGIN_DEG to FV_RING_LAUNCHER_HORIZONTAL_END_MARGIN_DEG,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SLOTS to FV_RING_LAUNCHER_HORIZONTAL_SLOTS,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SLOT_ICON_OVERRIDES to
            FV_RING_LAUNCHER_HORIZONTAL_SLOT_ICON_OVERRIDES,
        LEGACY_FV_RING_LAUNCHER_SHOW_TOOLBAR to FV_RING_LAUNCHER_SHOW_TOOLBAR,
        LEGACY_FV_RING_LAUNCHER_HORIZONTAL_SHOW_TOOLBAR to FV_RING_LAUNCHER_HORIZONTAL_SHOW_TOOLBAR,
    )

    val HOLOGRAPHIC_TIMEOUT_SECONDS = intPreferencesKey("holographic_timeout_seconds")
    val HOLOGRAPHIC_ROTATION_SENSITIVITY = floatPreferencesKey("holographic_rotation_sensitivity")
    val HOLOGRAPHIC_HAPTIC_LEVEL = intPreferencesKey("holographic_haptic_level")
    val HOLOGRAPHIC_HIDDEN_APP_PACKAGES = stringSetPreferencesKey("holographic_hidden_app_packages")
    /** 全息启动器「自添加应用」列表（有序，编码成单元素 Set，见 `HolographicLauncherAppPackagesCodec`）。 */
    val HOLOGRAPHIC_LAUNCHER_APP_PACKAGES = stringSetPreferencesKey("holographic_launcher_app_packages")
    /** 全息启动器的应用来源模式（全部 / 仅选中 / 排除选中，见 `HolographicAppMode`）。 */
    val HOLOGRAPHIC_APP_MODE = intPreferencesKey("holographic_app_mode")
    val HOLOGRAPHIC_BACKGROUND_STYLE = intPreferencesKey("holographic_background_style")
    val HOLOGRAPHIC_BLUR_DP = intPreferencesKey("holographic_blur_dp")
    val HOLOGRAPHIC_DIM_PERCENT = intPreferencesKey("holographic_dim_percent")
    val SHELL_COMMANDS = stringSetPreferencesKey("shell_commands")
    val ACTIVITY_SHORTCUTS = stringSetPreferencesKey("activity_shortcuts")
    /** 桌面图标长按菜单的展示顺序（shortcutId，以 [LauncherShortcutMenuCodec] 分隔符拼接）。 */
    val LAUNCHER_SHORTCUT_MENU_ORDER = stringPreferencesKey("launcher_shortcut_menu_order")
    /** 桌面图标长按菜单里被用户关闭的条目（shortcutId）。 */
    val LAUNCHER_SHORTCUT_MENU_DISABLED = stringSetPreferencesKey("launcher_shortcut_menu_disabled")
    val KEYBOARD_TRIGGER_BEHAVIOR_PORTRAIT = stringPreferencesKey("keyboard_trigger_behavior_portrait")
    val KEYBOARD_TRIGGER_BEHAVIOR_LANDSCAPE = stringPreferencesKey("keyboard_trigger_behavior_landscape")
    val KEYBOARD_TRIGGER_NARROW_PERCENT_PORTRAIT = intPreferencesKey("keyboard_trigger_narrow_percent_portrait")
    val KEYBOARD_TRIGGER_NARROW_PERCENT_LANDSCAPE = intPreferencesKey("keyboard_trigger_narrow_percent_landscape")
    val HIDE_TRIGGER_LANDSCAPE = booleanPreferencesKey("hide_trigger_landscape")
    val HIDE_TRIGGER_LOCK_SCREEN = booleanPreferencesKey("hide_trigger_lock_screen")
    val HIDE_TRIGGER_LAUNCHER = booleanPreferencesKey("hide_trigger_launcher")
    val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
    val THEME_COLOR = intPreferencesKey("theme_color_argb")
    val THEME_CMF_SEED = intPreferencesKey("theme_cmf_seed_argb")
    val THEME_PALETTE_STYLE = intPreferencesKey("theme_palette_style_id")
    val THEME_MODE = intPreferencesKey("theme_mode_id")
    val CUSTOM_COLOR_ENABLED = booleanPreferencesKey("custom_color_enabled")
    val DARK_BACKGROUND_STYLE = intPreferencesKey("dark_background_style_id")
    val THEME_COLOR_SPEC = intPreferencesKey("theme_color_spec_id")
    val ICON_PLATE_MODE = intPreferencesKey("icon_plate_mode_id")
    val UI_DENSITY_SCALE = floatPreferencesKey("ui_density_scale")
    val BOTTOM_NAV_STYLE = intPreferencesKey("bottom_nav_style_id")

    /** 宽屏玻璃侧栏是否展开（记住上次状态，跨进程生效）。 */
    val BOTTOM_NAV_RAIL_EXPANDED = booleanPreferencesKey("bottom_nav_rail_expanded")
    val BOTTOM_NAV_MODE = intPreferencesKey("bottom_nav_mode_id")
    val BOTTOM_NAV_CLASSIC_BLUR_RADIUS_DP = floatPreferencesKey("bottom_nav_classic_blur_radius_dp")
    val BOTTOM_NAV_LIQUID_GLASS_BLUR_RADIUS_DP = floatPreferencesKey("bottom_nav_liquid_glass_blur_radius_dp")
    val BOTTOM_NAV_FLOATING_NAV_BLUR_RADIUS_DP = floatPreferencesKey("bottom_nav_floating_nav_blur_radius_dp")
    val WIDGET_PANEL_PAGES = stringSetPreferencesKey("widget_panel_pages")
    val WIDGET_PANEL_WIDTH = floatPreferencesKey("widget_panel_width_fraction")
    val WIDGET_PANEL_HEIGHT = floatPreferencesKey("widget_panel_height_fraction")
    val WIDGET_PANEL_TOP = floatPreferencesKey("widget_panel_top_fraction")
    val WIDGET_PANEL_BLUR = booleanPreferencesKey("widget_panel_blur_enabled")
    val WIDGET_PANEL_BLUR_RADIUS_DP = intPreferencesKey("widget_panel_blur_radius_dp")

    /** 面板自己的暗色遮罩浓度（0–60，仅在关掉「跟随全局材质」后生效）。 */
    val WIDGET_PANEL_DIM_PERCENT = intPreferencesKey("widget_panel_dim_percent")

    /** 小组件面板是否跟随「悬浮窗材质」；false = 只用面板自己的模糊/透明度。 */
    val WIDGET_PANEL_FOLLOW_GLOBAL_MATERIAL = booleanPreferencesKey("widget_panel_follow_global_material")
    val WIDGET_PANEL_CLOSE_ON_CLICK = intPreferencesKey("widget_panel_close_on_click_mode")
    val WIDGET_PANEL_SHOW_LABELS = booleanPreferencesKey("widget_panel_show_labels")
    val FLOATING_POINTER_SENSITIVITY = floatPreferencesKey("floating_pointer_sensitivity_fraction")
    val FLOATING_POINTER_JOYSTICK_AREA_WIDTH = floatPreferencesKey("floating_pointer_joystick_area_width")
    val FLOATING_POINTER_JOYSTICK_AREA_HEIGHT = floatPreferencesKey("floating_pointer_joystick_area_height")
    val FLOATING_POINTER_JOYSTICK_AREA_ZOOM = floatPreferencesKey("floating_pointer_joystick_area_zoom")
    val FLOATING_POINTER_JOYSTICK_MATCH_ASPECT = booleanPreferencesKey("floating_pointer_joystick_match_aspect")
    val FLOATING_POINTER_JOYSTICK_SIZE = floatPreferencesKey("floating_pointer_joystick_size_px")
    val FLOATING_POINTER_POINTER_SIZE = floatPreferencesKey("floating_pointer_pointer_size_px")
    val FLOATING_POINTER_DESIGN_ID = stringPreferencesKey("floating_pointer_design_id")
    val FLOATING_POINTER_RING_THICKNESS = floatPreferencesKey("floating_pointer_ring_thickness_px")
    val FLOATING_POINTER_DOT_DIAMETER = floatPreferencesKey("floating_pointer_dot_diameter_px")
    val FLOATING_POINTER_RING_COLOR = intPreferencesKey("floating_pointer_ring_color")
    val FLOATING_POINTER_FILL_COLOR = intPreferencesKey("floating_pointer_fill_color")
    val FLOATING_POINTER_DOT_COLOR = intPreferencesKey("floating_pointer_dot_color")
    val FLOATING_POINTER_CLICK_VISUAL_FEEDBACK =
            booleanPreferencesKey("floating_pointer_click_visual_feedback")
    val FLOATING_POINTER_CLICK_HAPTIC = booleanPreferencesKey("floating_pointer_click_haptic")
    /** 取词红框停留后才显示。 */
    val FLOATING_POINTER_RIPPLE_COLOR = intPreferencesKey("floating_pointer_ripple_color")

    // 「文本识别态」三色：指针 / 文本标识图标 / 控件边框（默认沿用原来的黄）。
    val FLOATING_POINTER_TEXT_POINTER_COLOR =
        intPreferencesKey("floating_pointer_text_pointer_color")
    val FLOATING_POINTER_TEXT_ICON_COLOR =
        intPreferencesKey("floating_pointer_text_icon_color")
    val FLOATING_POINTER_TEXT_ICON_BG_COLOR =
        intPreferencesKey("floating_pointer_text_icon_bg_color")
    val FLOATING_POINTER_TEXT_BORDER_COLOR =
        intPreferencesKey("floating_pointer_text_border_color")
    val FLOATING_POINTER_TEXT_FILL_COLOR =
        intPreferencesKey("floating_pointer_text_fill_color")
    val FLOATING_POINTER_TEXT_BORDER_STYLE =
        intPreferencesKey("floating_pointer_text_border_style")
    val FLOATING_POINTER_TEXT_ICON_TEXT =
        stringPreferencesKey("floating_pointer_text_icon_text")
    val FLOATING_POINTER_TEXT_ICON_BG_ENABLED =
        booleanPreferencesKey("floating_pointer_text_icon_bg_enabled")
    /** 自定义取词提示样式（关闭时三处消费方走旧版默认）。 */
    val FLOATING_POINTER_HINT_STYLE_CUSTOM =
        booleanPreferencesKey("floating_pointer_hint_style_custom")

    // 普通控件高亮（指针滑过任意控件时的框选）：颜色 / 风格 / 填充。
    val FLOATING_POINTER_HOVER_BORDER_COLOR =
        intPreferencesKey("floating_pointer_hover_border_color")
    val FLOATING_POINTER_HOVER_BORDER_STYLE =
        intPreferencesKey("floating_pointer_hover_border_style")
    val FLOATING_POINTER_HOVER_FILL_COLOR =
        intPreferencesKey("floating_pointer_hover_fill_color")

    // 截图态（文本态里拖拽出来的框选）：边框色 / 风格 / 填充色。
    val FLOATING_POINTER_CAPTURE_BORDER_COLOR =
        intPreferencesKey("floating_pointer_capture_border_color")
    val FLOATING_POINTER_CAPTURE_BORDER_STYLE =
        intPreferencesKey("floating_pointer_capture_border_style")
    val FLOATING_POINTER_CAPTURE_FILL_COLOR =
        intPreferencesKey("floating_pointer_capture_fill_color")

    // 虚线边框"流动"（蚂蚁线）开关：三套框选各一份。
    val FLOATING_POINTER_TEXT_BORDER_FLOW =
        booleanPreferencesKey("floating_pointer_text_border_flow")
    val FLOATING_POINTER_HOVER_BORDER_FLOW =
        booleanPreferencesKey("floating_pointer_hover_border_flow")
    val FLOATING_POINTER_CAPTURE_BORDER_FLOW =
        booleanPreferencesKey("floating_pointer_capture_border_flow")

    // 虚线流动速度（1–10，越大越快）。
    val FLOATING_POINTER_TEXT_BORDER_FLOW_SPEED =
        intPreferencesKey("floating_pointer_text_border_flow_speed")
    val FLOATING_POINTER_HOVER_BORDER_FLOW_SPEED =
        intPreferencesKey("floating_pointer_hover_border_flow_speed")
    val FLOATING_POINTER_CAPTURE_BORDER_FLOW_SPEED =
        intPreferencesKey("floating_pointer_capture_border_flow_speed")

    // 框选圆角（dp，0 = 直角）。
    val FLOATING_POINTER_TEXT_BORDER_CORNER =
        intPreferencesKey("floating_pointer_text_border_corner")
    val FLOATING_POINTER_HOVER_BORDER_CORNER =
        intPreferencesKey("floating_pointer_hover_border_corner")
    val FLOATING_POINTER_CAPTURE_BORDER_CORNER =
        intPreferencesKey("floating_pointer_capture_border_corner")
    val FLOATING_POINTER_RIPPLE_SIZE_DP = floatPreferencesKey("floating_pointer_ripple_size_dp")
    val FLOATING_POINTER_RIPPLE_DURATION_MS = intPreferencesKey("floating_pointer_ripple_duration_ms")
    val FLOATING_POINTER_TRAIL_TYPE = intPreferencesKey("floating_pointer_trail_type")
    val FLOATING_POINTER_TRAIL_DURATION = intPreferencesKey("floating_pointer_trail_duration_ms")
    val FLOATING_POINTER_TRAIL_COLOR = intPreferencesKey("floating_pointer_trail_color")
    val FLOATING_POINTER_HIDE_ON_RELEASE = booleanPreferencesKey("floating_pointer_hide_on_release")
    val FLOATING_POINTER_CLICK_DISTANCE_THRESHOLD_DP =
        floatPreferencesKey("floating_pointer_click_distance_threshold_dp")
    val FLOATING_POINTER_JOYSTICK_INNER_COLOR = intPreferencesKey("floating_pointer_joystick_inner_color")
    val FLOATING_POINTER_JOYSTICK_OUTER_COLOR = intPreferencesKey("floating_pointer_joystick_outer_color")
    val FLOATING_POINTER_JOYSTICK_GRADIENT = floatPreferencesKey("floating_pointer_joystick_gradient")
    val FLOATING_POINTER_HIDE_OUTSIDE_CLICK = booleanPreferencesKey("floating_pointer_hide_outside_click")
    val FLOATING_POINTER_HIDE_QUICK_SWIPE = booleanPreferencesKey("floating_pointer_hide_quick_swipe")
    val FLOATING_POINTER_HIDE_IDLE = booleanPreferencesKey("floating_pointer_hide_idle")
    val FLOATING_POINTER_IDLE_DELAY = intPreferencesKey("floating_pointer_idle_delay_ms")
    val FLOATING_POINTER_RELEASE_CLICK_AND_DISMISS =
        booleanPreferencesKey("floating_pointer_release_click_and_dismiss")
    val FLOATING_POINTER_RELEASE_CLICK_KEEP_JOYSTICK =
        booleanPreferencesKey("floating_pointer_release_click_keep_joystick")
    val FLOATING_POINTER_RELEASE_CLICK_MODE =
        stringPreferencesKey("floating_pointer_release_click_mode")
    val FLOATING_POINTER_HOVER_ENTER_SELECT =
        booleanPreferencesKey("floating_pointer_hover_enter_select")
    val FLOATING_POINTER_JOYSTICK_LONG_PRESS_ACTION = stringPreferencesKey("floating_pointer_joystick_long_press_action")
    val FLOATING_POINTER_RADIAL_ALWAYS_VISIBLE =
            booleanPreferencesKey("floating_pointer_radial_always_visible")
    val FLOATING_POINTER_RADIAL_LONG_PRESS_MS = intPreferencesKey("floating_pointer_radial_long_press_ms")
    val FLOATING_POINTER_RADIAL_OUTER_SIZE = floatPreferencesKey("floating_pointer_radial_outer_size_px")
    val FLOATING_POINTER_RADIAL_INNER_SIZE = floatPreferencesKey("floating_pointer_radial_inner_size_px")
    val FLOATING_POINTER_RADIAL_OUTER_COLOR = intPreferencesKey("floating_pointer_radial_outer_color")
    val FLOATING_POINTER_RADIAL_INNER_COLOR = intPreferencesKey("floating_pointer_radial_inner_color")
    val FLOATING_POINTER_RADIAL_DIVIDER_SIZE = floatPreferencesKey("floating_pointer_radial_divider_size_px")
    val FLOATING_POINTER_RADIAL_DIVIDER_COLOR = intPreferencesKey("floating_pointer_radial_divider_color")
    val FLOATING_POINTER_RADIAL_ICON_SIZE = floatPreferencesKey("floating_pointer_radial_icon_size_fraction")
    val FLOATING_POINTER_RADIAL_ICON_COLOR = intPreferencesKey("floating_pointer_radial_icon_color")
    val FLOATING_POINTER_RADIAL_SLOTS = stringSetPreferencesKey("floating_pointer_radial_slots")
    val FLOATING_POINTER_EDGE_THRESHOLD_DP = floatPreferencesKey("floating_pointer_edge_threshold_dp")
    val FLOATING_POINTER_EDGE_PREVIEW_SENSITIVITY =
        intPreferencesKey("floating_pointer_edge_preview_sensitivity")
    val FLOATING_POINTER_EDGE_PREVIEW_GLOW_SIZE =
        intPreferencesKey("floating_pointer_edge_preview_glow_size")
    val FLOATING_POINTER_EDGE_PREVIEW_SHOW_ICON =
        booleanPreferencesKey("floating_pointer_edge_preview_show_icon")
    val FLOATING_POINTER_EDGE_VISUAL_SIZE_DP = floatPreferencesKey("floating_pointer_edge_visual_size_dp")
    val FLOATING_POINTER_EDGE_VISUAL_OPACITY = intPreferencesKey("floating_pointer_edge_visual_opacity")
    val FLOATING_POINTER_EDGE_VISUAL_COLOR = intPreferencesKey("floating_pointer_edge_visual_color")
    val FLOATING_POINTER_EDGE_ACTIONS = stringSetPreferencesKey("floating_pointer_edge_actions")
    val FINGERTIP_RING_SLOT_COUNT = intPreferencesKey("fingertip_ring_slot_count")
    val FINGERTIP_RING_ORBIT_RADIUS_PX = floatPreferencesKey("fingertip_ring_orbit_radius_px")
    val FINGERTIP_RING_ICON_SIZE_PX = floatPreferencesKey("fingertip_ring_icon_size_px")
    val FINGERTIP_RING_VISUAL_STYLE = intPreferencesKey("fingertip_ring_visual_style")
    val FINGERTIP_RING_OUTER_SIZE = floatPreferencesKey("fingertip_ring_outer_size_px")
    val FINGERTIP_RING_INNER_SIZE = floatPreferencesKey("fingertip_ring_inner_size_px")
    val FINGERTIP_RING_OUTER_COLOR = intPreferencesKey("fingertip_ring_outer_color")
    val FINGERTIP_RING_INNER_COLOR = intPreferencesKey("fingertip_ring_inner_color")
    val FINGERTIP_RING_DIVIDER_SIZE = floatPreferencesKey("fingertip_ring_divider_size_px")
    val FINGERTIP_RING_DIVIDER_COLOR = intPreferencesKey("fingertip_ring_divider_color")
    val FINGERTIP_RING_ICON_SIZE = floatPreferencesKey("fingertip_ring_icon_size_fraction")
    val FINGERTIP_RING_ICON_COLOR = intPreferencesKey("fingertip_ring_icon_color")
    val FINGERTIP_RING_SLOTS = stringSetPreferencesKey("fingertip_ring_slots")
    val OTP_COPY_TO_CLIPBOARD = booleanPreferencesKey("otp_copy_to_clipboard")
    val OTP_KEYWORDS_REGEX = stringPreferencesKey("otp_keywords_regex")
    val OTP_USER_MATCH_RULES = stringSetPreferencesKey("otp_user_match_rules")
    val OTP_DISABLED_OFFICIAL_RULE_IDS = stringSetPreferencesKey("otp_disabled_official_rule_ids")
    val OTP_AUTO_INPUT_ENABLED = booleanPreferencesKey("otp_auto_input_enabled")
    val OTP_AUTO_CONFIRM_ENABLED = booleanPreferencesKey("otp_auto_confirm_enabled")
    val OTP_AUTO_INPUT_DELAY_MS = intPreferencesKey("otp_auto_input_delay_ms")
    val OTP_AUTO_INPUT_INTERVAL_MS = intPreferencesKey("otp_auto_input_interval_ms")
    val OTP_LSPOSED_SMS_CAPTURE_ENABLED = booleanPreferencesKey("otp_lsposed_sms_capture_enabled")
    val OTP_LSPOSED_SYSTEM_INJECT_ENABLED = booleanPreferencesKey("otp_lsposed_system_inject_enabled")
    val OTP_CODE_NOTIFICATION_ENABLED = booleanPreferencesKey("otp_code_notification_enabled")
    val OTP_CODE_NOTIFICATION_RETENTION_SECONDS = intPreferencesKey("otp_code_notification_retention_seconds")
    val OTP_SHOW_CODE_TOAST = booleanPreferencesKey("otp_show_code_toast")
    val OTP_SMS_BLACKLIST = stringPreferencesKey("otp_sms_blacklist")
    val OTP_BLOCK_CODE_SMS_ENABLED = booleanPreferencesKey("otp_block_code_sms_enabled")
    val OTP_MARK_SMS_READ_ENABLED = booleanPreferencesKey("otp_mark_sms_read_enabled")
    val OTP_DELETE_SMS_AFTER_EXTRACT_ENABLED = booleanPreferencesKey("otp_delete_sms_after_extract_enabled")
    val OTP_RECORD_CODE_ENABLED = booleanPreferencesKey("otp_record_code_enabled")
    val OTP_RECORD_PLAIN_SMS_ENABLED = booleanPreferencesKey("otp_record_plain_sms_enabled")
    val OTP_RECORD_APP_NOTIFY_ENABLED = booleanPreferencesKey("otp_record_app_notify_enabled")
    val OTP_RECORD_CODE_LIMIT = intPreferencesKey("otp_record_code_limit")
    val OTP_RECORD_PLAIN_SMS_LIMIT = intPreferencesKey("otp_record_plain_sms_limit")
    val OTP_RECORD_APP_NOTIFY_LIMIT = intPreferencesKey("otp_record_app_notify_limit")
    val OTP_BLOCKED_PACKAGES = stringSetPreferencesKey("otp_blocked_packages")
    /**
     * 侧滑手势「按应用分档」：总开关 + 各档（每档一整片触钮集合快照）。
     *
     * 键名以 `gesture_` 开头：`SettingsBackupPreview.mapPreferenceKeyToDomain` 按前缀归档，
     * 因此这两个键会自动落进 `EDGE_GESTURES` 域，不需要改映射表。
     */
    val GESTURE_PROFILES = stringSetPreferencesKey("gesture_profiles")
    val INDEPENDENT_APP_GESTURE_ENABLED = booleanPreferencesKey("gesture_independent_app_enabled")
    val SHAKE_GESTURES_ENABLED = booleanPreferencesKey("shake_gestures_enabled")

    /** 旧版单选工作模式（int id），仅用于迁移到 [SHAKE_WORK_MODES]。 */
    val SHAKE_WORK_MODE = intPreferencesKey("shake_work_mode")

    /** 多选工作模式，按 [com.slideindex.app.shake.ShakeWorkMode] 的 bit 位存掩码。 */
    val SHAKE_WORK_MODES = intPreferencesKey("shake_work_modes")
    val SHAKE_GESTURE_ACTIONS = stringSetPreferencesKey("shake_gesture_actions")

    /** 用户自建的「晃动菜单」列表，JSON 数组字符串（见 `ShakeMenuCodec`）。 */
    val SHAKE_MENUS = stringPreferencesKey("shake_menus_json")

    /** 菜单激活后的入场冷却（毫秒）；0/缺失按默认 300ms。 */
    val SHAKE_MENU_GUARD_MS = longPreferencesKey("shake_menu_guard_ms")

    /** 菜单浮层延迟显示（毫秒）；缺失按 0（立即）。 */
    val SHAKE_MENU_DISPLAY_DELAY_MS = longPreferencesKey("shake_menu_display_delay_ms")
    val SHAKE_HOLD_SCREEN_ACTIONS = stringSetPreferencesKey("shake_hold_screen_actions")
    val SHAKE_HOLD_GESTURE_BAR_ACTIONS = stringSetPreferencesKey("shake_hold_gesture_bar_actions")
    val SHAKE_LOCK_SCREEN_ACTIONS = stringSetPreferencesKey("shake_lock_screen_actions")
    val SHAKE_PER_APP_ACTIONS = stringSetPreferencesKey("shake_per_app_actions")
    val SHAKE_PER_DIRECTION_SENSITIVITY = stringSetPreferencesKey("shake_per_direction_sensitivity")

    /** 「显示菜单状态」：是否绘制晃动菜单浮层；关闭后菜单仍然生效（盲操作）。 */
    val SHAKE_MENU_ENABLED = booleanPreferencesKey("shake_menu_enabled")
    val HOLD_SHAKE_ENABLED = booleanPreferencesKey("hold_shake_enabled")

    /** 旧版“锁屏晃动”总开关，仅用于迁移到 [SHAKE_WORK_MODE] + 锁屏动作“无=关闭”的新模型。 */
    val LOCK_SCREEN_SHAKE_ENABLED = booleanPreferencesKey("lock_screen_shake_enabled")
    val INDEPENDENT_APP_SHAKE_ENABLED = booleanPreferencesKey("independent_app_shake_enabled")
    val SHAKE_GLOBAL_SENSITIVITY = floatPreferencesKey("shake_global_sensitivity")
    val SHAKE_SENSITIVITY_V2_MIGRATED = booleanPreferencesKey("shake_sensitivity_v2_migrated")
    val SHAKE_SENSITIVITY_V3_MIGRATED = booleanPreferencesKey("shake_sensitivity_v3_migrated")
    val SHAKE_INDEPENDENT_SENSITIVITY_ENABLED =
            booleanPreferencesKey("shake_independent_sensitivity_enabled")
    val SHAKE_VIBRATION_FEEDBACK_ENABLED = booleanPreferencesKey("shake_vibration_feedback_enabled")
    val SHAKE_VIBRATION_TYPE = intPreferencesKey("shake_vibration_type")
    val SHAKE_VIBRATION_INTENSITY = intPreferencesKey("shake_vibration_intensity")
    val SHAKE_ANIMATION_FEEDBACK_ENABLED = booleanPreferencesKey("shake_animation_feedback_enabled")
    val SHAKE_ANIMATION_COLOR = intPreferencesKey("shake_animation_color")
    val SHAKE_DISABLE_IN_LANDSCAPE = booleanPreferencesKey("shake_disable_in_landscape")
    val SHAKE_BLACKLIST_PACKAGES = stringSetPreferencesKey("shake_blacklist_packages")
    val FREEZER_APP_PACKAGES = stringSetPreferencesKey("freezer_app_packages")
    val FREEZER_BOOTSTRAP_EXCLUDED_PACKAGES = stringSetPreferencesKey("freezer_bootstrap_excluded_packages")
    val FREEZER_SHOW_IN_LAUNCHER = booleanPreferencesKey("freezer_show_in_launcher")
    val FREEZER_WORK_MODE = intPreferencesKey("freezer_work_mode")

    /** 「管理应用」页是否把系统应用也列进「全部」；从页内状态提升为设置，见 `FreezerSettingsScreen`。 */
    val FREEZER_SHOW_SYSTEM_APPS = booleanPreferencesKey("freezer_show_system_apps")

    /** 每个冰箱成员「上次被设成哪种目标态」，见 [FreezerAppIntent] / [FreezerAppIntentCodec]。 */
    val FREEZER_APP_INTENTS = stringPreferencesKey("freezer_app_intents")
    val EXPAND_PANEL_SHORTCUTS = stringPreferencesKey("expand_panel_shortcuts")
    val BACK_TAP_ENABLED = booleanPreferencesKey("back_tap_enabled")
    val BACK_TAP_SENSITIVITY = intPreferencesKey("back_tap_sensitivity")
    val BACK_TAP_RANGE = intPreferencesKey("back_tap_range")
    val BACK_TAP_MODE = intPreferencesKey("back_tap_mode")
    val BACK_TAP_PAUSE_CHARGING = booleanPreferencesKey("back_tap_pause_charging")
    val BACK_TAP_VIBRATION_FEEDBACK_ENABLED = booleanPreferencesKey("back_tap_vibration_feedback_enabled")
    val BACK_TAP_ACTION_TYPE = intPreferencesKey("back_tap_action_type")
    val BACK_TAP_ACTION_PAYLOAD = stringPreferencesKey("back_tap_action_payload")
    val FACE_DOWN_GESTURE_ENABLED = booleanPreferencesKey("face_down_gesture_enabled")
    val FACE_DOWN_GESTURE_ACTION = stringPreferencesKey("face_down_gesture_action")
    val FACE_DOWN_HOLD_DURATION_MS = longPreferencesKey("face_down_hold_duration_ms")
    val FACE_DOWN_REQUIRE_PROXIMITY = booleanPreferencesKey("face_down_require_proximity")
    val FACE_DOWN_COOLDOWN_MS = longPreferencesKey("face_down_cooldown_ms")
    val FACE_DOWN_DISABLE_IN_LANDSCAPE = booleanPreferencesKey("face_down_disable_in_landscape")
    val FACE_DOWN_VIBRATION_FEEDBACK_ENABLED = booleanPreferencesKey("face_down_vibration_feedback_enabled")
    val FACE_DOWN_AUDIO_FEEDBACK_ENABLED = booleanPreferencesKey("face_down_audio_feedback_enabled")
    val FACE_DOWN_AUDIO_FEEDBACK_VOLUME = intPreferencesKey("face_down_audio_feedback_volume")
    val MESSAGE_REMINDER_ENABLED = booleanPreferencesKey("message_reminder_enabled")
    val MESSAGE_INTERCEPT_NOTIFICATIONS = booleanPreferencesKey("message_intercept_notifications")
    val MESSAGE_STYLE_ID = stringPreferencesKey("message_style_id")
    val MESSAGE_PRIMARY_STYLE_ENABLED = booleanPreferencesKey("message_primary_style_enabled")
    val MESSAGE_FLOAT_ICON_ENABLED = booleanPreferencesKey("message_float_icon_enabled")
    val MESSAGE_CARD_ENABLED = booleanPreferencesKey("message_card_enabled")
    val MESSAGE_SIDE_BUBBLE_ENABLED = booleanPreferencesKey("message_side_bubble_enabled")
    val MESSAGE_DANMAKU_ENABLED = booleanPreferencesKey("message_danmaku_enabled")
    val MESSAGE_C_NOTICE_ENABLED = booleanPreferencesKey("message_c_notice_enabled")
    val MESSAGE_THEME_ID = stringPreferencesKey("message_theme_id")
    val MESSAGE_CARD_THEME_ID = stringPreferencesKey("message_card_theme_id")
    val MESSAGE_SIDE_THEME_ID = stringPreferencesKey("message_side_theme_id")
    val MESSAGE_DANMAKU_THEME_ID = stringPreferencesKey("message_danmaku_theme_id")
    val MESSAGE_OPACITY = floatPreferencesKey("message_opacity")
    val MESSAGE_FLOAT_ICON_OPACITY = floatPreferencesKey("message_float_icon_opacity")
    val MESSAGE_CARD_OPACITY = floatPreferencesKey("message_card_opacity")
    val MESSAGE_SIDE_BUBBLE_OPACITY = floatPreferencesKey("message_side_bubble_opacity")
    val MESSAGE_DANMAKU_OPACITY = floatPreferencesKey("message_danmaku_opacity")
    val MESSAGE_C_NOTICE_OPACITY = floatPreferencesKey("message_c_notice_opacity")
    val MESSAGE_C_NOTICE_DIMMED_OPACITY = floatPreferencesKey("message_c_notice_dimmed_opacity")
    val MESSAGE_C_NOTICE_GHOST_OPACITY = floatPreferencesKey("message_c_notice_ghost_opacity")
    val MESSAGE_CARD_MAX_LINES = intPreferencesKey("message_card_max_lines")
    val MESSAGE_DANMAKU_MAX_LINES = intPreferencesKey("message_danmaku_max_lines")
    val MESSAGE_SIDE_MAX_COUNT = intPreferencesKey("message_side_max_count")
    val MESSAGE_SIDE_MAX_WIDTH_DP = floatPreferencesKey("message_side_max_width_dp")
    val MESSAGE_SIDE_MAX_LINES = intPreferencesKey("message_side_max_lines")
    val MESSAGE_SIDE_TAP_TO_EXPAND = booleanPreferencesKey("message_side_tap_to_expand")
    val MESSAGE_SIDE_MARQUEE = booleanPreferencesKey("message_side_marquee")
    val MESSAGE_SIDE_BUBBLE_GLASS = booleanPreferencesKey("message_side_bubble_glass")
    val MESSAGE_SMALL_WINDOW_ANCHOR_FROM_SOURCE =
        booleanPreferencesKey("message_small_window_anchor_from_source")
    val MESSAGE_FLOAT_ICON_SIZE_DP = floatPreferencesKey("message_float_icon_size_dp")
    val MESSAGE_C_NOTICE_ICON_SIZE_DP = floatPreferencesKey("message_c_notice_icon_size_dp")
    val MESSAGE_C_NOTICE_MAX_COUNT = intPreferencesKey("message_c_notice_max_count")
    @Deprecated("Migrated to per-style keys")
    val MESSAGE_AUTO_DISMISS_SECONDS = intPreferencesKey("message_auto_dismiss_seconds")
    val MESSAGE_FLOAT_ICON_AUTO_DISMISS_SECONDS =
        intPreferencesKey("message_float_icon_auto_dismiss_seconds")
    val MESSAGE_SIDE_BUBBLE_AUTO_DISMISS_SECONDS =
        intPreferencesKey("message_side_bubble_auto_dismiss_seconds")
    val MESSAGE_C_NOTICE_AUTO_DISMISS_SECONDS =
        intPreferencesKey("message_c_notice_auto_dismiss_seconds")
    val MESSAGE_SIDE_BUBBLE_LOCK_SCREEN = booleanPreferencesKey("message_side_bubble_lock_screen")
    val MESSAGE_RETURN_CHIP_ENABLED = booleanPreferencesKey("message_return_chip_enabled")
    val MESSAGE_RETURN_CHIP_ON_RIGHT_EDGE =
        booleanPreferencesKey("message_return_chip_on_right_edge")
    val MESSAGE_RETURN_CHIP_Y_FRACTION = floatPreferencesKey("message_return_chip_y_fraction")
    val MESSAGE_RETURN_CHIP_AUTO_DISMISS_SECONDS =
        intPreferencesKey("message_return_chip_auto_dismiss_seconds")
    val MESSAGE_C_NOTICE_HORIZONTAL_EDGE = stringPreferencesKey("message_c_notice_horizontal_edge")
    val MESSAGE_C_NOTICE_Y_FRACTION = floatPreferencesKey("message_c_notice_y_fraction")
    val MESSAGE_C_NOTICE_EDGE_MARGIN_DP = floatPreferencesKey("message_c_notice_edge_margin_dp")
    val MESSAGE_C_NOTICE_DIM_DELAY_MS = intPreferencesKey("message_c_notice_dim_delay_ms")
    val MESSAGE_C_NOTICE_GHOST_DELAY_MS = intPreferencesKey("message_c_notice_ghost_delay_ms")
    val MESSAGE_C_NOTICE_DEFAULT_COLLAPSED = booleanPreferencesKey("message_c_notice_default_collapsed")
    val MESSAGE_C_NOTICE_PEEK_BANNER_ENABLED = booleanPreferencesKey("message_c_notice_peek_banner_enabled")
    val MESSAGE_C_NOTICE_LANDSCAPE_ENABLED = booleanPreferencesKey("message_c_notice_landscape_enabled")
    val MESSAGE_EDGE_CARD_ENABLED = booleanPreferencesKey("message_edge_card_enabled")
    val MESSAGE_EDGE_CARD_OPACITY = floatPreferencesKey("message_edge_card_opacity")
    val MESSAGE_EDGE_CARD_AUTO_COLLAPSE_MS = intPreferencesKey("message_edge_card_auto_collapse_ms")
    val MESSAGE_EDGE_CARD_HORIZONTAL_EDGE = stringPreferencesKey("message_edge_card_horizontal_edge")
    val MESSAGE_EDGE_CARD_Y_FRACTION = floatPreferencesKey("message_edge_card_y_fraction")
    val MESSAGE_EDGE_CARD_MAX_COUNT = intPreferencesKey("message_edge_card_max_count")
    val MESSAGE_EDGE_CARD_MAX_LINES = intPreferencesKey("message_edge_card_max_lines")
    val MESSAGE_EDGE_CARD_KEEP_ACROSS_LOCK =
        booleanPreferencesKey("message_edge_card_keep_across_lock")
    val MESSAGE_EDGE_CARD_COLLAPSE_WHEN_SCROLL_DONE =
        booleanPreferencesKey("message_edge_card_collapse_when_scroll_done")
    val MESSAGE_EDGE_CARD_GLASS = booleanPreferencesKey("message_edge_card_glass")
    val MESSAGE_HIDE_IN_LANDSCAPE = booleanPreferencesKey("message_hide_in_landscape")
    val MESSAGE_PORTRAIT_DANMAKU = booleanPreferencesKey("message_portrait_danmaku")
    val MESSAGE_LANDSCAPE_DANMAKU = booleanPreferencesKey("message_landscape_danmaku")
    val MESSAGE_SIDE_HORIZONTAL_EDGE = stringPreferencesKey("message_side_horizontal_edge")
    val MESSAGE_SIDE_VERTICAL_ANCHOR = stringPreferencesKey("message_side_vertical_anchor")
    val MESSAGE_SIDE_Y_FRACTION = floatPreferencesKey("message_side_y_fraction")
    val MESSAGE_FLOAT_ICON_CORNER = stringPreferencesKey("message_float_icon_corner")
    val MESSAGE_FLOAT_ICON_Y_FRACTION = floatPreferencesKey("message_float_icon_y_fraction")
    val MESSAGE_SIDE_FONT_SIZE_LEVEL = intPreferencesKey("message_side_font_size_level")
    val MESSAGE_DANMAKU_SPEED_LEVEL = intPreferencesKey("message_danmaku_speed_level")
    val MESSAGE_GESTURE_ACTIONS = stringSetPreferencesKey("message_gesture_actions")
    val MESSAGE_ENABLED_PACKAGES = stringSetPreferencesKey("message_enabled_packages")
    val MESSAGE_DISABLED_PACKAGES = stringSetPreferencesKey("message_disabled_packages")
    val MESSAGE_DND_PACKAGES = stringSetPreferencesKey("message_dnd_packages")
    val MESSAGE_SUPPRESS_WHEN_SYSTEM_DND =
            booleanPreferencesKey("message_suppress_when_system_dnd")
    val MESSAGE_APP_FILTER_RULES = stringSetPreferencesKey("message_app_filter_rules")
    /** 解锁屏幕后自动打开锁屏期间到达的最后一条消息。 */
    val MESSAGE_OPEN_LAST_ON_UNLOCK = booleanPreferencesKey("message_open_last_on_unlock")
    val MESSAGE_OPEN_LAST_ALWAYS_PACKAGES =
        stringSetPreferencesKey("message_open_last_always_packages")
    /** 解锁后等待多久再打开最后一条消息（毫秒）。 */
    val MESSAGE_UNLOCK_OPEN_DELAY_MS = intPreferencesKey("message_unlock_open_delay_ms")
    val MESSAGE_UNLOCK_CONFIRMATION_AUTO_DISMISS_SECONDS =
        intPreferencesKey("message_unlock_confirmation_auto_dismiss_seconds")
    /** 锁屏期间到达的消息，其悬浮球提醒保留到解锁后再显示。 */
    val MESSAGE_KEEP_FLOAT_ICON_AFTER_UNLOCK =
        booleanPreferencesKey("message_keep_float_icon_after_unlock")
    val DEBUG_PERFORMANCE_MONITOR = booleanPreferencesKey("debug_performance_monitor")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val FLOAT_BALL_ENABLED = booleanPreferencesKey("float_ball_enabled")
    val FLOAT_BALL_SIZE_DP = floatPreferencesKey("float_ball_size_dp")
    val FLOAT_BALL_PICK_CROSS_ARM_DP = floatPreferencesKey("float_ball_pick_cross_arm_dp")
    val FLOAT_BALL_OPACITY = floatPreferencesKey("float_ball_opacity")
    /** 闲置隐身：超过闲置判定时间后球按 idle opacity 绘制。 */
    val FLOAT_BALL_HIDE_WHEN_IDLE = booleanPreferencesKey("float_ball_hide_when_idle")
    val FLOAT_BALL_IDLE_OPACITY = floatPreferencesKey("float_ball_idle_opacity")
    /** 闲置时停止 GIF 出帧（定格当前帧，触摸恢复）。 */
    val FLOAT_BALL_IDLE_FREEZE_GIF = booleanPreferencesKey("float_ball_idle_freeze_gif")
    val FLOAT_BALL_IDLE_DELAY_MS = intPreferencesKey("float_ball_idle_delay_ms")
    val FLOAT_BALL_VISIBLE_FRACTION = floatPreferencesKey("float_ball_visible_fraction")
    val FLOAT_BALL_POSITION_X_FRACTION = floatPreferencesKey("float_ball_position_x_fraction")
    val FLOAT_BALL_POSITION_Y_FRACTION = floatPreferencesKey("float_ball_position_y_fraction")
    val FLOAT_BALL_OCR_FALLBACK_ENABLED = booleanPreferencesKey("float_ball_ocr_fallback_enabled")
    val FLOAT_BALL_OCR_MODEL_ID = stringPreferencesKey("float_ball_ocr_model_id")
    val FLOAT_BALL_OCR_LOCAL_MODEL_ID = stringPreferencesKey("float_ball_ocr_local_model_id")
    val OCR_DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("ocr_download_wifi_only")
    val STT_MODEL_PACK_ID = stringPreferencesKey("stt_model_pack_id")
    val FLOAT_BALL_POINTER_SPEED_FRACTION = floatPreferencesKey("float_ball_pointer_speed_fraction")
    val FLOAT_BALL_POINTER_SPEED_VERTICAL_FRACTION =
        floatPreferencesKey("float_ball_pointer_speed_vertical_fraction")
    val FLOAT_BALL_PICK_ACCEL_ZONE_FRACTION =
        floatPreferencesKey("float_ball_pick_accel_zone_fraction")
    val FLOAT_BALL_POSITION_MODE = stringPreferencesKey("float_ball_position_mode")
    val FLOAT_BALL_ACTIVE_SIDE = stringPreferencesKey("float_ball_active_side")
    val FLOAT_BALL_LINE_HEIGHT_FRACTION = floatPreferencesKey("float_ball_line_height_fraction")
    /** 触发带宽度（dp）。旧键 [FLOAT_BALL_LINE_WIDTH_FRACTION] 只用于一次性迁移。 */
    val FLOAT_BALL_LINE_WIDTH_DP = floatPreferencesKey("float_ball_line_width_dp")
    val FLOAT_BALL_LINE_WIDTH_FRACTION = floatPreferencesKey("float_ball_line_width_fraction")
    val FLOAT_BALL_LINE_OPACITY = floatPreferencesKey("float_ball_line_opacity")
    val FLOAT_BALL_GESTURE_ACTIONS = stringSetPreferencesKey("float_ball_gesture_actions")
    /** 按 App 独立的悬浮球手势：包名 + 动作（见 `FloatBallAppGestureOverridesCodec`）。 */
    val FLOAT_BALL_APP_GESTURE_ACTIONS = stringSetPreferencesKey("float_ball_app_gesture_actions")
    val FLOAT_BALL_GESTURE_TRIGGER_MODES = stringSetPreferencesKey("float_ball_gesture_trigger_modes")
    val FLOAT_BALL_STYLE_TYPE = stringPreferencesKey("float_ball_style_type")
    val FLOAT_BALL_CUSTOM_IMAGE_URI = stringPreferencesKey("float_ball_custom_image_uri")
    /** 自定义图片「不处理」：按原图宽高比显示，不裁剪、不套圆。 */
    val FLOAT_BALL_CUSTOM_IMAGE_NO_CROP = booleanPreferencesKey("float_ball_custom_image_no_crop")
    /** 自定义图片原图宽高比（width / height），导入时写入；0 表示未知。 */
    val FLOAT_BALL_CUSTOM_IMAGE_ASPECT = floatPreferencesKey("float_ball_custom_image_aspect")
    val FLOAT_BALL_SLIDESHOW_URIS = stringSetPreferencesKey("float_ball_slideshow_uris")
    /** 幻灯片切换间隔（秒）。 */
    val FLOAT_BALL_SLIDESHOW_INTERVAL_SECONDS =
        intPreferencesKey("float_ball_slideshow_interval_seconds")
    val FLOAT_BALL_GIF_URI = stringPreferencesKey("float_ball_gif_uri")
    val FLOAT_BALL_PICK_OFFSET_DP = floatPreferencesKey("float_ball_pick_offset_dp")
    val FLOAT_BALL_PICK_TEXT_SIZE_SP = floatPreferencesKey("float_ball_pick_text_size_sp")
    val FLOAT_BALL_PICK_BOTTOM_TRANSITION_FRACTION =
        floatPreferencesKey("float_ball_pick_bottom_transition_fraction")
    /**
     * v2：语义从「十字翻折位置」改成「红十字允许低于手指的放开区」，0 = 关闭。
     * 换新 key 等于让所有老值自动失效、回到默认 0，不需要额外迁移代码。
     */
    val FLOAT_BALL_PICK_BOTTOM_TRANSITION_FRACTION_V2 =
        floatPreferencesKey("float_ball_pick_bottom_transition_fraction_v2")
    val FLOAT_BALL_PICK_TEXT_FIRST_PANEL = booleanPreferencesKey("float_ball_pick_text_first_panel")
    val FLOAT_BALL_PICK_PANEL_STYLE = stringPreferencesKey("float_ball_pick_panel_style")
    /** 取词文本工具条来源芯片外观：pill（默认）/ plain。 */
    val FLOAT_BALL_PICK_SOURCE_CHIP_STYLE =
        stringPreferencesKey("float_ball_pick_source_chip_style")
    val FLOAT_BALL_PICK_TAB_HEADER_PLAIN = booleanPreferencesKey("float_ball_pick_tab_header_plain")
    val FLOAT_BALL_PICK_TEXT_SOURCE_PREFERENCE =
        stringPreferencesKey("float_ball_pick_text_source_preference")
    /** 取词面板落位方式：贴底 / 屏幕中间 / 自定义。 */
    val FLOAT_BALL_PICK_PANEL_PLACEMENT = stringPreferencesKey("float_ball_pick_panel_placement")
    /** 自定义落位时，面板底边距屏幕底部的间距（dp）。 */
    val FLOAT_BALL_PICK_PANEL_CUSTOM_BOTTOM_INSET_DP =
        floatPreferencesKey("float_ball_pick_panel_custom_bottom_inset_dp")
    val FLOAT_BALL_PICK_SEARCH_GRID_DEFAULT_STATE = stringPreferencesKey("float_ball_pick_search_grid_default_state")
    val FLOAT_BALL_PICK_SEARCH_GRID_LAST_EXPANDED = booleanPreferencesKey("float_ball_pick_search_grid_last_expanded")
    val FLOAT_BALL_PICK_TEXT_MODE_DEFAULT = stringPreferencesKey("float_ball_pick_text_mode_default")
    val FLOAT_BALL_PICK_TEXT_MODE_LAST_MODE = stringPreferencesKey("float_ball_pick_text_mode_last_mode")
    /** 点词粒度：word / character（character = 不分词，按字符选且不画 chip）。 */
    val FLOAT_BALL_PICK_WORD_TAP_GRANULARITY =
        stringPreferencesKey("float_ball_pick_word_tap_granularity")
    /** 分词时把网址/链接收成一个词块（关 = 按 : / . 等标点拆开；按字模式不生效）。 */
    val FLOAT_BALL_PICK_MERGE_LINKS = booleanPreferencesKey("float_ball_pick_merge_links")
    val FLOAT_BALL_PICK_DEFAULT_SEARCH_ENGINE_ID = stringPreferencesKey("float_ball_pick_default_search_engine_id")
    val FLOAT_BALL_PICK_AUTO_SELECT_ALL = booleanPreferencesKey("float_ball_pick_auto_select_all")
    val FLOAT_BALL_PICK_COPY_DISMISS_PANEL = booleanPreferencesKey("float_ball_pick_copy_dismiss_panel")
    val FLOAT_BALL_PICK_CLEAR_SELECTION_ON_COPY = booleanPreferencesKey("float_ball_pick_clear_selection_on_copy")
    /** 取词面板有扫码结果时，文本区优先显示扫码结果（默认关）。 */
    val FLOAT_BALL_PICK_BARCODE_FIRST = booleanPreferencesKey("float_ball_pick_barcode_first")
    val FLOAT_BALL_PICK_COPY_BUTTON_POSITION = stringPreferencesKey("float_ball_pick_copy_button_position")
    val FLOAT_BALL_PICK_IMAGE_TOOLBAR_POSITION = stringPreferencesKey("float_ball_pick_image_toolbar_position")
    /** 底栏纯图标模式：文本区与图片区一起切换，开启后两项「位置」设置不再生效。 */
    val FLOAT_BALL_PICK_ICON_BAR_ENABLED = booleanPreferencesKey("float_ball_pick_icon_bar_enabled")
    /** 文本区底栏按钮顺序（id 以 U+001F 拼接，见 PickResultBarButtons）。 */
    val FLOAT_BALL_PICK_TEXT_BAR_ORDER = stringPreferencesKey("float_ball_pick_text_bar_order")
    /** 文本区底栏被隐藏的按钮 id。 */
    val FLOAT_BALL_PICK_TEXT_BAR_HIDDEN = stringSetPreferencesKey("float_ball_pick_text_bar_hidden")
    /** 图片区底栏按钮顺序。 */
    val FLOAT_BALL_PICK_IMAGE_BAR_ORDER = stringPreferencesKey("float_ball_pick_image_bar_order")
    /** 图片区底栏被隐藏的按钮 id。 */
    val FLOAT_BALL_PICK_IMAGE_BAR_HIDDEN = stringSetPreferencesKey("float_ball_pick_image_bar_hidden")
    val FLOAT_BALL_PICK_HAPTIC_ENABLED = booleanPreferencesKey("float_ball_pick_haptic_enabled")
    /** 拖动悬浮球是否取词（关 = 拖动只跟手，不弹取词光标/选区）。 */
    val FLOAT_BALL_DRAG_PICK_ENABLED = booleanPreferencesKey("float_ball_drag_pick_enabled")
    val FLOAT_BALL_DRAG_PASTE_ENABLED = booleanPreferencesKey("float_ball_drag_paste_enabled")
    val FLOAT_BALL_PICK_PANEL_ENTER_ANIMATION_MS =
        intPreferencesKey("float_ball_pick_panel_enter_animation_ms")
    val FLOAT_BALL_PICK_PANEL_EXIT_ANIMATION_MS =
        intPreferencesKey("float_ball_pick_panel_exit_animation_ms")
    val FLOAT_BALL_POINTER_SLOP_DP = floatPreferencesKey("float_ball_pointer_slop_dp")
    val FLOAT_BALL_HOVER_PAUSE_DELAY_MS = intPreferencesKey("float_ball_hover_pause_delay_ms")
    val FLOAT_BALL_LONG_PRESS_MS = intPreferencesKey("float_ball_long_press_ms")
    val FLOAT_BALL_REGIONAL_CANCEL_SLOP_DP = floatPreferencesKey("float_ball_regional_cancel_slop_dp")
    val FLOAT_BALL_DOWN_SWIPE_SHORT_PERCENT = floatPreferencesKey("float_ball_down_swipe_short_percent")
    val FLOAT_BALL_SIDE_SWIPE_SHORT_PERCENT = floatPreferencesKey("float_ball_side_swipe_short_percent")
    val FLOAT_BALL_UP_SWIPE_SHORT_PERCENT = floatPreferencesKey("float_ball_up_swipe_short_percent")
    /** 悬浮球手势打开的浮层（快速启动器 / 圆环启动器）是否对齐手指按下位置。 */
    val FLOAT_BALL_OVERLAY_ANCHOR_AT_TOUCH_DOWN =
        booleanPreferencesKey("float_ball_overlay_anchor_at_touch_down")
    /** 悬浮球专属手势振动（判定成立 + 松手执行）。 */
    val FLOAT_BALL_GESTURE_HAPTIC_ENABLED =
        booleanPreferencesKey("float_ball_gesture_haptic_enabled")
    /** 悬浮球手势绑定「返回」时是否额外震动（默认开；系统自带返回震动的机型可关掉避免双震）。 */
    val FLOAT_BALL_BACK_GESTURE_HAPTIC_ENABLED =
        booleanPreferencesKey("float_ball_back_gesture_haptic_enabled")
    /** 长按悬浮球呼出圆环时自动选中球下方第一个槽位，松手即启动。 */
    val FLOAT_BALL_LONG_PRESS_AUTO_SELECT_RING_SLOT =
        booleanPreferencesKey("float_ball_long_press_auto_select_ring_slot")
    val FLOAT_BALL_INSTANT_TRANSLATE = booleanPreferencesKey("float_ball_instant_translate")
    /** [FLOAT_BALL_INSTANT_TRANSLATE] 改为默认开启时的一次性迁移标记。 */
    val FLOAT_BALL_INSTANT_TRANSLATE_DEFAULT_ON_MIGRATED =
        booleanPreferencesKey("float_ball_instant_translate_default_on_migrated")
    val FLOAT_BALL_TRANSLATE_ENGINE = stringPreferencesKey("float_ball_translate_engine")
    val FLOAT_BALL_TRANSLATE_TARGET_LANG = stringPreferencesKey("float_ball_translate_target_lang")
    /** 引擎选 [FloatBallTranslateEngine.LOCAL_APP] 时，用户指定的翻译 App 包名。 */
    val FLOAT_BALL_TRANSLATE_APP_PACKAGE = stringPreferencesKey("float_ball_translate_app_package")
    val FLOAT_BALL_IMAGE_SEARCH_PICK_PANEL_TRANSPARENCY =
        floatPreferencesKey("float_ball_image_search_pick_panel_transparency")
    val FLOAT_BALL_TRANSLATE_PICK_PANEL_TRANSPARENCY =
        floatPreferencesKey("float_ball_translate_pick_panel_transparency")
    val FLOAT_BALL_TRANSLATE_PICK_PANEL_ALPHA =
        floatPreferencesKey("float_ball_translate_pick_panel_alpha")
    val SHARE_IMAGE_OCR_HISTORY_ENABLED = booleanPreferencesKey("share_image_ocr_history_enabled")
    /** 浮窗分享改用内置分享面板（网格 + 长按钉住 + 直发目标）。默认关 = 老行为（系统分享面板）。 */
    val SHARE_SHEET_ENABLED = booleanPreferencesKey("share_sheet_enabled")
    val CLIPBOARD_BACKGROUND_MONITORING = booleanPreferencesKey("clipboard_background_monitoring")
    val CLIPBOARD_BACKGROUND_MONITORING_PATH = stringPreferencesKey("clipboard_background_monitoring_path")
    val CLIPBOARD_OVERLAY_ENABLED = booleanPreferencesKey("clipboard_overlay_enabled")
    val CLIPBOARD_OVERLAY_SCALE_PERCENT = intPreferencesKey("clipboard_overlay_scale_percent")
    /**
     * 「已复制」浮窗的位置锚点：x ∈ [-1,1]（负数 = 右边缘锚定）、y ∈ [0,1]（顶边占屏高比例），
     * 未拖动时是 [CLIPBOARD_OVERLAY_POS_UNSET]。横竖屏各存一套，避免转屏后落在屏幕外。
     */
    val CLIPBOARD_OVERLAY_POS_X_FRAC = floatPreferencesKey("clipboard_overlay_pos_x_frac")
    val CLIPBOARD_OVERLAY_POS_Y_FRAC = floatPreferencesKey("clipboard_overlay_pos_y_frac")
    val CLIPBOARD_OVERLAY_LANDSCAPE_POS_X_FRAC =
        floatPreferencesKey("clipboard_overlay_landscape_pos_x_frac")
    val CLIPBOARD_OVERLAY_LANDSCAPE_POS_Y_FRAC =
        floatPreferencesKey("clipboard_overlay_landscape_pos_y_frac")
    /** 「已复制」浮窗接入悬浮窗面板毛玻璃材质（仍受「面板毛玻璃」总开关约束）。 */
    val CLIPBOARD_OVERLAY_GLASS_ENABLED = booleanPreferencesKey("clipboard_overlay_glass_enabled")

    /**
     * 剪贴板链接悬浮胶囊（从 LinkGo-X 移植）：后台监听到链接时在屏幕边缘弹出的可直达胶囊。
     *
     * 与「已复制」预览浮窗是两条独立的反馈，互不取代：预览浮窗默认关，胶囊默认开。
     */
    val CLIPBOARD_LINK_CAPSULE_ENABLED = booleanPreferencesKey("clipboard_link_capsule_enabled")
    val CLIPBOARD_LINK_CAPSULE_AUTO_DISMISS_SECONDS =
        intPreferencesKey("clipboard_link_capsule_auto_dismiss_seconds")
    /** 多链接时纵向阵列最多展示几条具体链接（1–10，见 [ClipboardLinkCapsuleLimits]）。 */
    val CLIPBOARD_LINK_CAPSULE_MAX_ITEMS = intPreferencesKey("clipboard_link_capsule_max_items")
    val CLIPBOARD_LINK_CAPSULE_DISMISS_ON_TOUCH_OUTSIDE =
        booleanPreferencesKey("clipboard_link_capsule_dismiss_on_touch_outside")
    val CLIPBOARD_LINK_CAPSULE_EDGE = stringPreferencesKey("clipboard_link_capsule_edge")
    val CLIPBOARD_LINK_CAPSULE_Y_RATIO = floatPreferencesKey("clipboard_link_capsule_y_ratio")
    /** 弹胶囊时是否同时发一条状态栏「实时活动」通知（可直达/复制链接）。 */
    val CLIPBOARD_LINK_CAPSULE_NOTIFY_ENABLED =
        booleanPreferencesKey("clipboard_link_capsule_notify_enabled")

    /** 胶囊高度（dp，32–56），图标/字号/内边距按它等比缩放。 */
    val CLIPBOARD_LINK_CAPSULE_SIZE_DP = floatPreferencesKey("clipboard_link_capsule_size_dp")

    /** 多链接阵列纵向间距（dp，0–24）。 */
    val CLIPBOARD_LINK_CAPSULE_SPACING_DP = floatPreferencesKey("clipboard_link_capsule_spacing_dp")

    /** 胶囊显示样式：sentence / icon_and_name / name / icon。 */
    val CLIPBOARD_LINK_CAPSULE_DISPLAY_STYLE =
        stringPreferencesKey("clipboard_link_capsule_display_style")

    /** 未命中任何分发规则时是否直接收起胶囊。 */
    val CLIPBOARD_LINK_CAPSULE_HIDE_WHEN_UNMATCHED =
        booleanPreferencesKey("clipboard_link_capsule_hide_when_unmatched")
    val CLIPBOARD_SCREENSHOT_MONITORING = booleanPreferencesKey("clipboard_screenshot_monitoring")
    val CLIPBOARD_LSPOSED_EXTRA_WHITELIST = stringSetPreferencesKey("clipboard_lsposed_extra_whitelist")
    val CLIPBOARD_MONITORING_CHANNEL = stringPreferencesKey("clipboard_monitoring_channel")
    val CLIPBOARD_MONITORING_CAPTURE = stringPreferencesKey("clipboard_monitoring_capture")
    /** 旧版剪贴板白名单遗留键的一次性清理标记。 */
    val LEGACY_CLIPBOARD_KEYS_CLEANED = booleanPreferencesKey("legacy_clipboard_keys_cleaned")
    val CLIPBOARD_HISTORY_MAX_ENTRIES = intPreferencesKey("clipboard_history_max_entries")
    val CLIPBOARD_HISTORY_FLOAT_ENABLED = booleanPreferencesKey("clipboard_history_float_enabled")
    val CLIPBOARD_HISTORY_FLOAT_ENABLED_LANDSCAPE =
        booleanPreferencesKey("clipboard_history_float_enabled_landscape")
    val CLIPBOARD_HISTORY_FLOAT_LOCK_POSITION = booleanPreferencesKey("clipboard_history_float_lock_position")
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_SIDE = stringPreferencesKey("clipboard_history_float_handle_side")
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_Y_PORTRAIT =
        intPreferencesKey("clipboard_history_float_handle_y_portrait")
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_Y_LANDSCAPE =
        intPreferencesKey("clipboard_history_float_handle_y_landscape")
    // ⚠️ 这三个 key 的**名字**必须带 `_v2`：历史上同名 key 是 int 类型
    // （`clipboard_history_float_handle_width_dp`，见 e473d6b1 / ee017975），
    // 而 DataStore 的 `Preferences.Key` 只按名字判等、值保留旧类型 ——
    // 沿用旧名会在老数据上抛 `ClassCastException: Integer cannot be cast to Float`，
    // 位置是 SettingsSnapshotReader 读设置那一行，表现是**一启动就崩、无障碍服务被记成 crashed**。
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_WIDTH_DP =
        floatPreferencesKey("clipboard_history_float_handle_width_dp_v2")
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_HEIGHT_DP =
        floatPreferencesKey("clipboard_history_float_handle_height_dp_v2")
    val CLIPBOARD_HISTORY_FLOAT_HANDLE_ALPHA =
        floatPreferencesKey("clipboard_history_float_handle_alpha_v2")

    /**
     * @deprecated 旧「剪贴历史贴边手柄宽度」，int 类型（v1.10.x 起就存在）。
     *
     * 只由 [SettingsSchemaMigrations] 读一次并删除，**任何读设置的地方都不许再碰它**：
     * 按 float 读同名键会抛 `ClassCastException`（真机：升级后一启动就崩）。
     */
    val LEGACY_CLIPBOARD_HISTORY_FLOAT_HANDLE_WIDTH_DP =
        intPreferencesKey("clipboard_history_float_handle_width_dp")

    /**
     * @deprecated 旧「启用浮动剪贴板」总开关。
     *
     * 只由 [SettingsSchemaMigrations] 读一次并删除，备份导入也只在旧备份里兼容它：
     * 关闭总开关的旧用户迁移为关闭「键盘弹出时显示小窗」，避免升级后输入法自动弹窗。
     */
    val LEGACY_CLIPBOARD_FLOAT_ENABLED = booleanPreferencesKey("clipboard_float_enabled")
    val CLIPBOARD_FLOAT_SHOW_CHIP = booleanPreferencesKey("clipboard_float_show_chip")

    /**
     * 键盘弹出时是否自动显示内置剪贴板组件浮窗（旧剪贴板浮窗已下线）。
     * 默认 false：升级后不允许任何剪贴板浮窗自己冒出来。
     */
    val CLIPBOARD_IME_AUTO_SHOW = booleanPreferencesKey("clipboard_ime_auto_show")
    val CLIPBOARD_FLOAT_LIST_STYLE = intPreferencesKey("clipboard_float_list_style")
    /**
     * 「最新记录放在底部」：true = 列表倒序渲染（index 0 = 最新一条，落在视觉底部）。
     * 默认 true，与旧剪贴板浮窗的同名开关一致。
     */
    val CLIPBOARD_FLOAT_NEWEST_AT_BOTTOM = booleanPreferencesKey("clipboard_float_newest_at_bottom")
    /**
     * 「类型栏放在底部」：true = 分类 tab 行从卡头下方移到卡片最底部。
     * 默认 false（保持上游位置）。
     */
    val CLIPBOARD_FLOAT_TABS_AT_BOTTOM = booleanPreferencesKey("clipboard_float_tabs_at_bottom")
    /** 单击条目动作（`menu` / `paste` / `copy_and_paste`），见 [ClipboardFloatEntryClickAction]。 */
    val CLIPBOARD_FLOAT_ENTRY_CLICK_ACTION = stringPreferencesKey("clipboard_float_entry_click_action")
    /** @deprecated Legacy shared geometry; migrated to panel keys on read. */
    val CLIPBOARD_FLOAT_WIDTH_DP = intPreferencesKey("clipboard_float_width_dp")
    /** @deprecated Legacy shared geometry; migrated to panel keys on read. */
    val CLIPBOARD_FLOAT_HEIGHT_DP = intPreferencesKey("clipboard_float_height_dp")
    /** @deprecated Legacy shared geometry; migrated to panel keys on read. */
    val CLIPBOARD_FLOAT_X = intPreferencesKey("clipboard_float_x")
    /** @deprecated Legacy shared geometry; migrated to panel keys on read. */
    val CLIPBOARD_FLOAT_Y = intPreferencesKey("clipboard_float_y")
    val CLIPBOARD_FLOAT_CHIP_FOLLOW_IME = booleanPreferencesKey("clipboard_float_chip_follow_ime")
    val CLIPBOARD_FLOAT_CHIP_X = intPreferencesKey("clipboard_float_chip_x")
    val CLIPBOARD_FLOAT_CHIP_Y = intPreferencesKey("clipboard_float_chip_y")
    val CLIPBOARD_FLOAT_PANEL_WIDTH_DP = intPreferencesKey("clipboard_float_panel_width_dp")
    val CLIPBOARD_FLOAT_PANEL_HEIGHT_DP = intPreferencesKey("clipboard_float_panel_height_dp")
    val CLIPBOARD_FLOAT_PANEL_X = intPreferencesKey("clipboard_float_panel_x")
    val CLIPBOARD_FLOAT_PANEL_Y = intPreferencesKey("clipboard_float_panel_y")
    val CLIPBOARD_FLOAT_PANEL_X_PORTRAIT = intPreferencesKey("clipboard_float_panel_x_portrait")
    val CLIPBOARD_FLOAT_PANEL_Y_PORTRAIT = intPreferencesKey("clipboard_float_panel_y_portrait")
    val CLIPBOARD_FLOAT_PANEL_WIDTH_DP_PORTRAIT = intPreferencesKey("clipboard_float_panel_width_dp_portrait")
    val CLIPBOARD_FLOAT_PANEL_HEIGHT_DP_PORTRAIT = intPreferencesKey("clipboard_float_panel_height_dp_portrait")
    val CLIPBOARD_FLOAT_CHIP_X_PORTRAIT = intPreferencesKey("clipboard_float_chip_x_portrait")
    val CLIPBOARD_FLOAT_CHIP_Y_PORTRAIT = intPreferencesKey("clipboard_float_chip_y_portrait")
    val CLIPBOARD_FLOAT_PANEL_X_LANDSCAPE = intPreferencesKey("clipboard_float_panel_x_landscape")
    val CLIPBOARD_FLOAT_PANEL_Y_LANDSCAPE = intPreferencesKey("clipboard_float_panel_y_landscape")
    val CLIPBOARD_FLOAT_PANEL_WIDTH_DP_LANDSCAPE = intPreferencesKey("clipboard_float_panel_width_dp_landscape")
    val CLIPBOARD_FLOAT_PANEL_HEIGHT_DP_LANDSCAPE = intPreferencesKey("clipboard_float_panel_height_dp_landscape")
    val CLIPBOARD_FLOAT_CHIP_X_LANDSCAPE = intPreferencesKey("clipboard_float_chip_x_landscape")
    val CLIPBOARD_FLOAT_CHIP_Y_LANDSCAPE = intPreferencesKey("clipboard_float_chip_y_landscape")
    val CLIPBOARD_FLOAT_BLOCKED_PACKAGES = stringSetPreferencesKey("clipboard_float_blocked_packages")
    val CLIPBOARD_LSPOSED_WHITELIST = stringSetPreferencesKey("clipboard_lsposed_whitelist")
    /** FV-style multi-target paste (red frames / rect tap); off = focused field only. */
    val CLIPBOARD_PASTE_FV_STYLE_ENABLED = booleanPreferencesKey("clipboard_paste_fv_style_enabled")
    val CLIPBOARD_FLOAT_PASTE_SUCCESS_COUNT = intPreferencesKey("clipboard_float_paste_success_count")
    val CLIPBOARD_FLOAT_PASTE_FAIL_COUNT = intPreferencesKey("clipboard_float_paste_fail_count")
    val CLIPBOARD_FLOAT_AUTO_DIM_UNFOCUSED = booleanPreferencesKey("clipboard_float_auto_dim_unfocused")
    val CLIPBOARD_FLOAT_AUTO_CLOSE_SECONDS = intPreferencesKey("clipboard_float_auto_close_seconds")

    /** 侧边面板（暂存/剪贴板）模糊模式（[OverlayBlurMode] 的 id）。默认仅面板。 */
    val STASH_PANEL_BLUR_MODE_ID = intPreferencesKey("stash_panel_blur_mode_id")

    /** 从贴边指示条打开收纳面板时先显示哪个页签（[StashPanelHandleOpenTab] 的 name）。 */
    val STASH_PANEL_HANDLE_OPEN_TAB = stringPreferencesKey("stash_panel_handle_open_tab")

    /** 侧拉面板宽度档位（[StashPanelWidthMode] 的 name）。 */
    val STASH_PANEL_WIDTH_MODE = stringPreferencesKey("stash_panel_width_mode")
    /** 收纳面板高度档位（FULL / COMPACT）。 */
    val STASH_PANEL_HEIGHT_MODE = stringPreferencesKey("stash_panel_height_mode")
    /** 收纳面板自定义高度比例（0.4..1.0），存在时优先于档位。 */
    val STASH_PANEL_CUSTOM_HEIGHT_FRACTION =
        floatPreferencesKey("stash_panel_custom_height_fraction")

    /** 侧拉面板用户直接拖拽的自定义宽度比例（0.40f ~ 0.85f），存在时优先于 [STASH_PANEL_WIDTH_MODE]。 */
    val STASH_PANEL_CUSTOM_WIDTH_FRACTION = floatPreferencesKey("stash_panel_custom_width_fraction")
    val OVERLAY_BLUR_ENABLED = booleanPreferencesKey("overlay_blur_enabled")
    val OVERLAY_SHADOW_ENABLED = booleanPreferencesKey("overlay_shadow_enabled")
    val OVERLAY_BLUR_RADIUS_DP = intPreferencesKey("overlay_blur_radius_dp")
    val OVERLAY_OPACITY_PERCENT = intPreferencesKey("overlay_opacity_percent")
    val OVERLAY_CORNER_RADIUS_DP = intPreferencesKey("overlay_corner_radius_dp")
    val OVERLAY_BORDER_SHIMMER_PERCENT = intPreferencesKey("overlay_border_shimmer_percent")
    val OVERLAY_ADVANCED_SHIMMER_ENABLED = booleanPreferencesKey("overlay_advanced_shimmer_enabled")
    val OVERLAY_BORDER_HIGHLIGHT_PERCENT = intPreferencesKey("overlay_border_highlight_percent")
    val OVERLAY_RADIAL_GLOSS_PERCENT = intPreferencesKey("overlay_radial_gloss_percent")
    val OVERLAY_VERTICAL_GLOSS_PERCENT = intPreferencesKey("overlay_vertical_gloss_percent")
    val BACKDROP_BLUR_ENABLED = booleanPreferencesKey("backdrop_blur_enabled")
    val BACKDROP_BLUR_RADIUS_DP = intPreferencesKey("backdrop_blur_radius_dp")
    val BACKDROP_DIM_PERCENT = intPreferencesKey("backdrop_dim_percent")
    val SEARCH_PANEL_BLUR_MODE_ID = intPreferencesKey("search_panel_blur_mode_id")
    val EXPAND_PANEL_BLUR_MODE_ID = intPreferencesKey("expand_panel_blur_mode_id")
    val EXPAND_PANEL_CENTERED = booleanPreferencesKey("expand_panel_centered")
    val EXPAND_PANEL_BOTTOM_MARGIN_DP = intPreferencesKey("expand_panel_bottom_margin_dp")
    val SHOW_TOGGLE_STATE_DOTS = booleanPreferencesKey("show_toggle_state_dots")
    val SHOW_TOGGLE_STATE_TOAST = booleanPreferencesKey("show_toggle_state_toast")
    val PICK_RESULT_BLUR_MODE_ID = intPreferencesKey("pick_result_blur_mode_id")
    val WIDGET_PANEL_BLUR_MODE_ID = intPreferencesKey("widget_panel_blur_mode_id")
    val DEFAULT_IMAGE_VIEWER_PACKAGE = stringPreferencesKey("default_image_viewer_package")
    val PICK_IMAGE_TAP_ACTION = stringPreferencesKey("pick_image_tap_action")
    val IMAGE_EDITOR_DELAY_DELETE_ENABLED = booleanPreferencesKey("image_editor_delay_delete_enabled")
    val IMAGE_EDITOR_GRADIENT_BACKGROUND_ENABLED =
        booleanPreferencesKey("image_editor_gradient_background_enabled")
    val OCR_ENGINE_ID = stringPreferencesKey("ocr_engine_id")
    val SEARCH_ENGINES_JSON = stringPreferencesKey("search_engines_json")
    val DRAG_FLOW_TEXT_ENGINES_JSON = stringPreferencesKey("drag_flow_text_engines_json")
    val SEARCH_ENGINES_INITIALIZED = booleanPreferencesKey("search_engines_initialized")

    /** 一次性迁移标记：给旧引擎补「图标跟随的应用包名」，见 [SearchEngineIconSourceMigration]。 */
    val SEARCH_ENGINE_ICON_SOURCE_MIGRATED =
        booleanPreferencesKey("search_engine_icon_source_migrated")
    val SEARCH_ENGINE_GRID_COLUMNS = intPreferencesKey("search_engine_grid_columns")
    val SEARCH_ENGINE_GRID_ROWS = intPreferencesKey("search_engine_grid_rows")
    val SEARCH_ENGINE_SHOW_LABELS = booleanPreferencesKey("search_engine_show_labels")
    val SEARCH_ENGINE_ICON_SHAPE = stringPreferencesKey("search_engine_icon_shape")
    val SEARCH_PANEL_DEFAULT_ENGINE_ID = stringPreferencesKey("search_panel_default_engine_id")
    val SEARCH_PANEL_INPUT_BEHAVIOR = stringPreferencesKey("search_panel_input_behavior")
    val SEARCH_PANEL_ENTER_ACTION = stringPreferencesKey("search_panel_enter_action")

    /** 全选输入框文本时是否弹出编辑胶囊。 */
    val SEARCH_PANEL_SELECT_ALL_TOOLBAR = booleanPreferencesKey("search_panel_select_all_toolbar")

    /** 搜索面板是否显示底部搜索引擎区。 */
    val SEARCH_PANEL_SHOW_ENGINES = booleanPreferencesKey("search_panel_show_engines")
    val SEARCH_PANEL_CONTACT_SEARCH_ENABLED = booleanPreferencesKey("search_panel_contact_search_enabled")
    val SEARCH_PANEL_FILE_SEARCH_ENABLED = booleanPreferencesKey("search_panel_file_search_enabled")
    val SEARCH_PANEL_APP_SEARCH_ENABLED = booleanPreferencesKey("search_panel_app_search_enabled")
    val SEARCH_PANEL_SETTINGS_SEARCH_ENABLED = booleanPreferencesKey("search_panel_settings_search_enabled")
    val SEARCH_PANEL_SHORTCUT_SEARCH_ENABLED = booleanPreferencesKey("search_panel_shortcut_search_enabled")
    /** 搜索面板「库（动作与组件）」是否参与搜索。 */
    val SEARCH_PANEL_LIBRARY_SEARCH_ENABLED = booleanPreferencesKey("search_panel_library_search_enabled")
    /** 搜索面板「库（动作与组件）」展示样式。 */
    val SEARCH_PANEL_LIBRARY_DISPLAY_STYLE = stringPreferencesKey("search_panel_library_display_style")
    val SEARCH_PANEL_CLIPBOARD_SEARCH_ENABLED = booleanPreferencesKey("search_panel_clipboard_search_enabled")
    val SEARCH_PANEL_FILE_TYPES_ENABLED = stringSetPreferencesKey("search_panel_file_types_enabled")
    val SEARCH_PANEL_FILE_SHOW_FOLDERS = booleanPreferencesKey("search_panel_file_show_folders")
    val SEARCH_PANEL_FILE_SHOW_SYSTEM = booleanPreferencesKey("search_panel_file_show_system")
    val SEARCH_PANEL_FILE_PREVIEWS_ENABLED = booleanPreferencesKey("search_panel_file_previews_enabled")
    val SEARCH_PANEL_FILE_FOLDER_WHITELIST = stringSetPreferencesKey("search_panel_file_folder_whitelist")
    val SEARCH_PANEL_FILE_FOLDER_BLACKLIST = stringSetPreferencesKey("search_panel_file_folder_blacklist")
    val SEARCH_PANEL_BAR_POSITION = stringPreferencesKey("search_panel_bar_position")
    /** 搜索面板横向跟随触发侧。 */
    val SEARCH_PANEL_FOLLOW_TRIGGER_SIDE =
        booleanPreferencesKey("search_panel_follow_trigger_side")
    val SEARCH_PANEL_ONE_HANDED_MODE = booleanPreferencesKey("search_panel_one_handed_mode")
    val SEARCH_PANEL_LIST_ORDER = stringPreferencesKey("search_panel_list_order")
    val SEARCH_PANEL_APP_DISPLAY_STYLE = stringPreferencesKey("search_panel_app_display_style")
    val SEARCH_PANEL_CALCULATOR_ENABLED = booleanPreferencesKey("search_panel_calculator_enabled")
    /** Legacy boolean; migrated into [SEARCH_PANEL_BACKGROUND_STYLE]. */
    val SEARCH_PANEL_WALLPAPER_BLUR_ENABLED = booleanPreferencesKey("search_panel_wallpaper_blur_enabled")
    val SEARCH_PANEL_BACKGROUND_STYLE = intPreferencesKey("search_panel_background_style")
    val SEARCH_PANEL_BLUR_RADIUS_DP = intPreferencesKey("search_panel_blur_radius_dp")
    val SEARCH_PANEL_DIM_PERCENT = intPreferencesKey("search_panel_dim_percent")
    val SEARCH_PANEL_WEB_SUGGESTIONS_ENABLED = booleanPreferencesKey("search_panel_web_suggestions_enabled")
    val SEARCH_PANEL_WEB_SUGGESTIONS_COUNT = intPreferencesKey("search_panel_web_suggestions_count")
    val SEARCH_PANEL_HISTORY_MAX_ENTRIES = intPreferencesKey("search_panel_history_max_entries")
    /** 搜索面板与圆环启动器手写共用的名称匹配特性。 */
    val SEARCH_MATCH_FEATURE = stringPreferencesKey("search_match_feature")
    val SEARCH_PANEL_SECTION_ALIASES_JSON = stringPreferencesKey("search_panel_section_aliases_json")
    val SEARCH_PANEL_SHOW_AGGREGATED_IMAGE_ENTRY =
        booleanPreferencesKey("search_panel_show_aggregated_image_entry")

    /** 搜索框为空时，在引擎区显示「固定应用」。 */
    val SEARCH_PANEL_PINNED_APPS_ENABLED = booleanPreferencesKey("search_panel_pinned_apps_enabled")

    /** 固定应用目标键，有序编码串，见 [SearchPanelPinnedAppsCodec]。 */
    val SEARCH_PANEL_PINNED_APPS = stringSetPreferencesKey("search_panel_pinned_apps")
    val AGGREGATED_IMAGE_SEARCH_ENGINES_JSON = stringPreferencesKey("aggregated_image_search_engines_json")
    val AGGREGATED_IMAGE_SEARCH_ENGINES_INITIALIZED =
        booleanPreferencesKey("aggregated_image_search_engines_initialized")
    val BOTTOM_NAV_GLASS_ENABLED = booleanPreferencesKey("bottom_nav_glass_enabled")
    val TOP_APP_BAR_BLUR_STYLE = intPreferencesKey("top_app_bar_blur_style_id")
    val BOTTOM_NAV_BLUR_RADIUS_DP = floatPreferencesKey("bottom_nav_blur_radius_dp")

    val CORNER_GESTURE_ENABLED = booleanPreferencesKey("corner_gesture_enabled")
    val CORNER_GESTURE_LEFT_ENABLED = booleanPreferencesKey("corner_gesture_left_enabled")
    val CORNER_GESTURE_RIGHT_ENABLED = booleanPreferencesKey("corner_gesture_right_enabled")
    val CORNER_GESTURE_ZONE_WIDTH_DP = floatPreferencesKey("corner_gesture_zone_width_dp")
    val CORNER_GESTURE_ZONE_HEIGHT_DP = floatPreferencesKey("corner_gesture_zone_height_dp")
    val CORNER_GESTURE_VERTICAL_EDGE_WIDTH_DP = floatPreferencesKey("corner_gesture_vertical_edge_width_dp")
    val CORNER_GESTURE_VERTICAL_EDGE_HEIGHT_DP = floatPreferencesKey("corner_gesture_vertical_edge_height_dp")
    val CORNER_GESTURE_HORIZONTAL_EDGE_WIDTH_DP = floatPreferencesKey("corner_gesture_horizontal_edge_width_dp")
    val CORNER_GESTURE_HORIZONTAL_EDGE_HEIGHT_DP = floatPreferencesKey("corner_gesture_horizontal_edge_height_dp")
    val CORNER_GESTURE_TRIGGER_SLOP_DP = floatPreferencesKey("corner_gesture_trigger_slop_dp")
    val CORNER_GESTURE_HIDE_LANDSCAPE = booleanPreferencesKey("corner_gesture_hide_landscape")
    val CORNER_GESTURE_LANDSCAPE_PREVENT_FALSE_TOUCH =
        booleanPreferencesKey("corner_gesture_landscape_prevent_false_touch")
    val CORNER_GESTURE_OVERRIDE_SYSTEM_NAV = booleanPreferencesKey("corner_gesture_override_system_nav")
    val CORNER_GESTURE_INNER_DIAMETER_DP = floatPreferencesKey("corner_gesture_inner_diameter_dp")
    /** 层与层之间的环间距（dp）。取代未发布的 corner_gesture_outer_diameter_dp。 */
    val CORNER_GESTURE_RING_SPACING_DP = floatPreferencesKey("corner_gesture_ring_spacing_dp")
    val CORNER_GESTURE_BUBBLE_SIZE_DP = floatPreferencesKey("corner_gesture_bubble_size_dp")

    /** 每圈槽位数量：逗号分隔的 5 个数（总和恒为 35）。 */
    val CORNER_GESTURE_LAYER_SLOT_COUNTS =
        stringPreferencesKey("corner_gesture_layer_slot_counts")
    /** 槽位气泡/图标形状（FvIconShape.name）；缺省按圆形处理，保持历史观感。 */
    val CORNER_GESTURE_SLOT_ICON_SHAPE = stringPreferencesKey("corner_gesture_slot_icon_shape")
    /** 边角轮盘圆心横向/纵向偏移（dp）。 */
    val CORNER_GESTURE_OFFSET_X_DP = floatPreferencesKey("corner_gesture_offset_x_dp")
    val CORNER_GESTURE_OFFSET_Y_DP = floatPreferencesKey("corner_gesture_offset_y_dp")
    /** 轮盘层数（3/4/5）。取代未发布的 corner_gesture_layer4_enabled / layer5_enabled 两个布尔键。 */
    val CORNER_GESTURE_WHEEL_LAYER_COUNT = intPreferencesKey("corner_gesture_wheel_layer_count")
    val CORNER_GESTURE_LEFT_SLOTS = stringSetPreferencesKey("corner_gesture_left_slots")
    val CORNER_GESTURE_RIGHT_SLOTS = stringSetPreferencesKey("corner_gesture_right_slots")
    val CORNER_GESTURE_LEFT_SLOT_SUB_MENUS = stringSetPreferencesKey("corner_gesture_left_slot_sub_menus")
    val CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS = stringSetPreferencesKey("corner_gesture_right_slot_sub_menus")
    val CORNER_GESTURE_CANCEL_OUTSIDE_WHEEL = booleanPreferencesKey("corner_gesture_cancel_outside_wheel")
    val CORNER_GESTURE_PROGRESSIVE_LAYERS = booleanPreferencesKey("corner_gesture_progressive_layers")
    val CORNER_GESTURE_SLOT_HAPTIC = booleanPreferencesKey("corner_gesture_slot_haptic")
    val CORNER_GESTURE_SHOW_SELECTED_NAME = booleanPreferencesKey("corner_gesture_show_selected_name")
    val CORNER_GESTURE_SHOW_EDIT_BUTTON = booleanPreferencesKey("corner_gesture_show_edit_button")
    val CORNER_GESTURE_SELECTED_HINT_ICON_SIZE_DP = intPreferencesKey("corner_gesture_selected_hint_icon_size_dp")
    val CORNER_GESTURE_WALLPAPER_BLUR_ENABLED =
        booleanPreferencesKey("corner_gesture_wallpaper_blur_enabled")
    val CORNER_GESTURE_BACKGROUND_STYLE = intPreferencesKey("corner_gesture_background_style")

    /** 轮盘背景模糊是否只覆盖轮盘区域（false = 整屏）。 */
    val CORNER_GESTURE_BLUR_WHEEL_ONLY = booleanPreferencesKey("corner_gesture_blur_wheel_only")

    /** 角轮盘背景是否跟随全局「全屏背景虚化」；false = 只用角落自己的背景设置。 */
    val CORNER_GESTURE_FOLLOW_GLOBAL_MATERIAL = booleanPreferencesKey("corner_gesture_follow_global_material")
    val CORNER_GESTURE_BLUR_DP = intPreferencesKey("corner_gesture_blur_dp")
    val CORNER_GESTURE_DIM_PERCENT = intPreferencesKey("corner_gesture_dim_percent")
    val CORNER_GESTURE_UNIFIED_SLOTS = booleanPreferencesKey("corner_gesture_unified_slots")
    val CORNER_GESTURE_EMPTY_SLOT_BEHAVIOR =
        stringPreferencesKey("corner_gesture_empty_slot_behavior")
    val CORNER_GESTURE_INNER_ZONE_ACTION_ID = intPreferencesKey("corner_gesture_inner_zone_action_id")
    val CORNER_GESTURE_INNER_ZONE_ACTION_PAYLOAD = stringPreferencesKey("corner_gesture_inner_zone_action_payload")

    /**
     * 云端备份（WebDAV / S3 兼容对象存储）的全部配置：后端列表、当前选中项、远端保留份数。
     *
     * 刻意存成一个 JSON 字符串偏好项而不是独立存储：这样它会自动进 `settings.json`
     * 随本地备份一起导出，也能被恢复回来（换机后不必重新填网盘口令）。
     */
    val CLOUD_STORAGE_SETTINGS_JSON = stringPreferencesKey("cloud_storage_settings_json")

    val DRAG_DROP_FLOW_ENABLED = booleanPreferencesKey("drag_drop_flow_enabled")
    val DRAG_DROP_FLOW_POSITION = intPreferencesKey("drag_drop_flow_position")
    /** 环形罗盘底板：separate / unified_disc。 */
    val DRAG_DROP_FLOW_RING_PLATE_STYLE =
        stringPreferencesKey("drag_drop_flow_ring_plate_style")
    /** 环形罗盘圈数（1..3）。 */
    val DRAG_DROP_FLOW_RING_COUNT = intPreferencesKey("drag_drop_flow_ring_count")
    /** 每一圈最多放几个流转引擎（第一圈=最里圈）。 */
    val DRAG_DROP_FLOW_RING1_CAPACITY = intPreferencesKey("drag_drop_flow_ring1_capacity")
    val DRAG_DROP_FLOW_RING2_CAPACITY = intPreferencesKey("drag_drop_flow_ring2_capacity")
    val DRAG_DROP_FLOW_RING3_CAPACITY = intPreferencesKey("drag_drop_flow_ring3_capacity")
    /** 内置操作图标配色（ARGB，0 = 跟随主题）。 */
    val DRAG_DROP_FLOW_ACTION_TINT = longPreferencesKey("drag_drop_flow_action_tint")
    /** 底栏拉杆：轴向尺寸（长度，dp）与轴向偏移（dp，正数向右）。 */
    val DRAG_DROP_FLOW_HANDLE_LENGTH_DP =
        floatPreferencesKey("drag_drop_flow_handle_length_dp")
    val DRAG_DROP_FLOW_HANDLE_OFFSET_DP =
        floatPreferencesKey("drag_drop_flow_handle_offset_dp")
    /** 底栏抬升后网格每行的个数（2–15）。 */
    val DRAG_DROP_FLOW_GRID_COLUMNS = intPreferencesKey("drag_drop_flow_grid_columns")
    /** 侧栏展开时的**列数上限**（2–8）：实际列数少于它时不保留空列。 */
    val DRAG_DROP_FLOW_MAX_COLUMNS = intPreferencesKey("drag_drop_flow_max_columns")
    /** 自适应位置：拖动过程中是否持续跟踪最近的一条边。 */
    val DRAG_DROP_FLOW_AUTO_TRACK =
        booleanPreferencesKey("drag_drop_flow_auto_track")
    /** 面板内引擎格子的入场动画开关（false = 关闭动画，直接显示）。 */
    val DRAG_DROP_FLOW_ITEM_ANIMATION =
        booleanPreferencesKey("drag_drop_flow_item_animation")
    /** 自适应：是否启用"过渡区"（区内不显示任何流转栏）。 */
    val DRAG_DROP_FLOW_TRANSITION_ZONE =
        booleanPreferencesKey("drag_drop_flow_transition_zone")
    /** 自适应：切换边的过渡时长（ms）：A 隐藏 → 等待 → B 出现。 */
    val DRAG_DROP_FLOW_TRANSITION_MS =
        intPreferencesKey("drag_drop_flow_transition_ms")
    /** 底栏是否默认展开成网格。 */
    val DRAG_DROP_FLOW_EXPAND_BY_DEFAULT =
        booleanPreferencesKey("drag_drop_flow_expand_by_default")
    val DRAG_DROP_FLOW_SHOW_LABELS = booleanPreferencesKey("drag_drop_flow_show_labels")
    /** 环形罗盘圆心：center / follow_touch。 */
    val DRAG_DROP_FLOW_RING_ANCHOR_MODE =
        stringPreferencesKey("drag_drop_flow_ring_anchor_mode")
    /** 环形罗盘圆心竖直偏移（dp）。 */
    val DRAG_DROP_FLOW_RING_OFFSET_Y_DP =
        floatPreferencesKey("drag_drop_flow_ring_offset_y_dp")
    /**
     * 环形罗盘半径（dp）。
     *
     * 不复用旧版 `drag_drop_flow_ring_spacing_dp`：旧键数值是「圈距」，和半径不是同一种量，
     * 直接读会让老用户保存的圈距被当成半径；把旧键当废数据留着即可。
     */
    val DRAG_DROP_FLOW_RING_RADIUS_DP =
        floatPreferencesKey("drag_drop_flow_ring_radius_dp")
    /** 环形罗盘的图标大小（dp，指图标方块边长）。 */
    val DRAG_DROP_FLOW_RING_ICON_SIZE_DP =
        floatPreferencesKey("drag_drop_flow_ring_icon_size_dp")
    val DRAG_DROP_FLOW_HAPTIC = booleanPreferencesKey("drag_drop_flow_haptic")

    /** 流转栏内置动作的展示顺序（逗号分隔的 action id，如 `segment_text,copy_text`）。 */
    val DRAG_DROP_FLOW_ACTION_ORDER = stringPreferencesKey("drag_drop_flow_action_order")

    /** 内置动作是否直接平铺在流转栏上（关掉则收进「操作」枢纽）。 */
    val DRAG_DROP_FLOW_ACTIONS_INLINE = booleanPreferencesKey("drag_drop_flow_actions_inline")

    val DRAG_DROP_FLOW_GLOBAL_PRESS_ENABLED = booleanPreferencesKey("drag_drop_flow_global_press_enabled")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_TIMEOUT = intPreferencesKey("drag_drop_flow_global_press_timeout")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_VIBRATE = booleanPreferencesKey("drag_drop_flow_global_press_vibrate")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_IMMEDIATE = booleanPreferencesKey("drag_drop_flow_global_press_immediate")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_RELEASE_PICK = booleanPreferencesKey("drag_drop_flow_global_press_release_pick")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_EARLY_TEXT = booleanPreferencesKey("drag_drop_flow_global_press_early_text")
    val DRAG_DROP_FLOW_GLOBAL_PRESS_WHITELIST = stringPreferencesKey("drag_drop_flow_global_press_whitelist")

    /** 全局图标形状（FvIconShape.name），默认 SQUIRCLE。 */
    val GLOBAL_ICON_SHAPE = stringPreferencesKey("global_icon_shape")
    /** 全局图标放大量（可见内容相对遮罩的比例），默认 1.10。 */
    val GLOBAL_ICON_FILL_SCALE = floatPreferencesKey("global_icon_fill_scale")
    /** 全局显示快捷方式闪电角标（不影响 Shell/宏角标）；旧 `hide_shortcut_badge` 在 schema v5 反转迁移。 */
    val SHOW_SHORTCUT_BADGE = booleanPreferencesKey("show_shortcut_badge")
    val SEARCH_PANEL_ICON_SHAPE = stringPreferencesKey("search_panel_icon_shape")
    val QUICK_LAUNCHER_ICON_SHAPE_NAME = stringPreferencesKey("quick_launcher_icon_shape_name")
    val WIDGET_PANEL_ICON_SHAPE = stringPreferencesKey("widget_panel_icon_shape")
    val HONEYCOMB_ICON_SHAPE = stringPreferencesKey("honeycomb_icon_shape")
    val HOLOGRAPHIC_ICON_SHAPE = stringPreferencesKey("holographic_icon_shape")
}
