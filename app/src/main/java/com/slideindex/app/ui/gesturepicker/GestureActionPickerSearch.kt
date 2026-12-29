package com.slideindex.app.ui.gesturepicker

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.GestureShortcutPayload
import com.slideindex.app.gesture.RingerCapable
import com.slideindex.app.gesture.RingerMode
import com.slideindex.app.gesture.ToggleCapable
import com.slideindex.app.gesture.ToggleMode
import com.slideindex.app.ui.gestureExecuteShellCommandPreview
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.quickLauncherPanelLabel
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.privilege.PrivilegeUiStrings
import com.slideindex.app.util.MediaSessionHelper
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.PinyinHelper
import com.slideindex.app.util.TaskManagerUtil

private fun resolveAppDisplayName(context: Context, packageName: String): String {
    if (packageName.isBlank()) return packageName
    return try {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(packageName, 0)
        pm.getApplicationLabel(info).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}

private fun launchAppActionLabel(context: Context, packageName: String, cloneUserId: Int): String =
    if (packageName.isBlank()) {
        context.getString(R.string.gesture_action_launch_app)
    } else {
        val base = resolveAppDisplayName(context, packageName)
        val labeled = if (cloneUserId > 0) {
            com.slideindex.app.overlay.CloneAppsIndex.labelForUser(context, cloneUserId, base)
        } else {
            base
        }
        context.getString(
            R.string.gesture_action_launch_app_named,
            labeled,
        )
    }

/**
 * 单条动作是否命中搜索词：只认「显示名称（含拼音）」和 [gestureActionSearchAliases]
 * 里人工维护的同义词。
 *
 * **简介不参与匹配**：简介写的是动作的形态/载体（例如「冰箱」的简介里有「悬浮窗」），
 * 搜「悬浮」会把名称里根本没有该词的动作带出来；而结果格只显示名称，命中理由对用户
 * 不可见，看起来就像搜索坏了。想让某个词能搜到动作，请把它补进别名表（可控、可测）。
 */
fun gestureActionMatchesSearchQuery(
    context: Context,
    action: GestureAction,
    query: String,
): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    val label = gestureActionLabelText(context, action)
    val aliases = gestureActionSearchAliases(context, action)
    return label.lowercase().contains(q) ||
        PinyinHelper.sortKey(label).contains(q) ||
        aliases.any { it.contains(q) || PinyinHelper.sortKey(it).contains(q) }
}

fun filterGestureActions(
    context: Context,
    actions: List<GestureAction>,
    query: String,
): List<GestureAction> {
    val q = query.trim()
    if (q.isEmpty()) return actions
    return actions.filter { gestureActionMatchesSearchQuery(context, it, q) }
}

fun gestureActionSearchAliases(context: Context, action: GestureAction): List<String> = when (action.type) {
    GestureActionType.QUICK_MENU -> listOf(
        context.getString(R.string.gesture_search_quick_menu_1),
        "quick menu",
        "toolbox",
        "utilities",
        context.getString(R.string.gesture_search_quick_menu_2),
        "calculator",
        "converter",
        "qr code",
        "password",
        "stopwatch",
    )
    GestureActionType.SCREEN_COLOR_PICKER -> listOf(
        context.getString(R.string.quick_menu_color_title),
        "color picker",
        "colour picker",
        "eyedropper",
        "colorize",
    )
    GestureActionType.INJECT_TEXT -> listOf(
        context.getString(R.string.gesture_action_inject_text),
        "inject",
        "inject text",
        "paste text",
        "text snippet",
        "shell output",
        "hex",
        context.getString(R.string.quick_menu_color_desc),
        context.getString(R.string.quick_menu_color_start),
    )
    GestureActionType.SHAKE_MENU -> listOf(
        context.getString(R.string.shake_menu_title),
        context.getString(R.string.shake_menu_action_subtitle),
        "shake menu",
        "menu",
        "layer",
    )
    GestureActionType.APP_CAROUSEL_SWITCHER -> listOf(
        context.getString(R.string.gesture_search_carousel_1),
        "app switcher",
        context.getString(R.string.gesture_search_carousel_2),
        context.getString(R.string.gesture_search_carousel_3),
        context.getString(R.string.gesture_search_carousel_4),
        context.getString(R.string.gesture_search_carousel_5),
        "carousel",
    )
    GestureActionType.FINGERTIP_RING -> listOf(
        context.getString(R.string.gesture_search_fingertip_1),
        "fingertip ring",
        "fingertip dial",
        "dial",
        context.getString(R.string.gesture_search_fingertip_2),
        context.getString(R.string.gesture_search_fingertip_3),
        "radial",
        "ring menu",
    )
    GestureActionType.FLOAT_NAV -> listOf(
        context.getString(R.string.gesture_search_float_nav_1),
        context.getString(R.string.gesture_search_float_nav_2),
        context.getString(R.string.gesture_search_float_nav_3),
        "floating nav",
        "floating navigation",
        "navigation bar",
        "virtual navigation",
    )
    GestureActionType.SCREEN_OFF_KEEP_AWAKE -> listOf(
        context.getString(R.string.gesture_search_screen_off_1),
        context.getString(R.string.gesture_search_screen_off_2),
        context.getString(R.string.gesture_search_screen_off_3),
        context.getString(R.string.gesture_search_screen_off_4),
        context.getString(R.string.gesture_search_screen_off_5),
        "screen off",
    )
    GestureActionType.TOUCH_BLOCK -> listOf(
        context.getString(R.string.gesture_search_touch_block_1),
        context.getString(R.string.gesture_search_touch_block_2),
        "touch block",
        "block touch",
        "lock touch",
        "circle",
    )
    GestureActionType.SCREEN_CONTROL -> listOf(
        context.getString(R.string.gesture_action_screen_control),
        "screen control",
        "touchpad",
        "trackpad",
        "pointer",
        "remote control",
    )
    GestureActionType.SCREEN_DRAW -> listOf(
        context.getString(R.string.gesture_action_screen_draw),
        "screen draw",
        "draw",
        "annotate",
        "annotation",
        "doodle",
    )
    // 两种叫法都吃下（「相册图片编辑」是正式名，老直觉是「图片编辑」/「编辑图片」）。
    GestureActionType.GALLERY_IMAGE_EDIT -> listOf(
        context.getString(R.string.gesture_action_gallery_image_edit),
        "gallery",
        "photo editor",
        "image editor",
        "edit photo",
        "图片编辑", // i18n-ignore
        "编辑图片", // i18n-ignore
    )
    GestureActionType.WECHAT_SCAN -> listOf(
        context.getString(R.string.gesture_action_wechat_scan),
        "wechat",
        "wechat scan",
        "weixin",
    )
    GestureActionType.WECHAT_PAY_CODE -> listOf(
        context.getString(R.string.gesture_action_wechat_pay_code),
        "wechat",
        "wechat pay",
        "pay code",
        "收款码", // i18n-ignore
    )
    GestureActionType.ALIPAY_PAY_CODE -> listOf(
        context.getString(R.string.gesture_action_alipay_pay_code),
        "alipay",
        "alipay pay",
        "pay code",
    )
    GestureActionType.ALIPAY_SCAN -> listOf(
        context.getString(R.string.gesture_action_alipay_scan),
        "alipay",
        "alipay scan",
        "scan",
    )
    GestureActionType.QR_SCAN -> listOf(
        context.getString(R.string.gesture_action_qr_scan),
        "qr",
        "qr code",
        "scan",
        "scanner",
        "扫一扫", // i18n-ignore
        "扫码", // i18n-ignore
        "二维码", // i18n-ignore
    )
    GestureActionType.QUICK_SHARE -> listOf(
        context.getString(R.string.gesture_action_quick_share),
        "share",
        "quick share",
        "nearby",
        "nearby share",
        "快速分享", // i18n-ignore
        "附近分享", // i18n-ignore
    )
    GestureActionType.SELECT_TO_SPEAK -> listOf(
        context.getString(R.string.gesture_action_select_to_speak),
        "select to speak",
        "selecttospeak",
        "随选朗读", // i18n-ignore
        "朗读", // i18n-ignore
        "read aloud",
    )
    // 刻意不收「悬浮便签」(gesture_search_pin_4)：名称是「钉到屏幕」，收进来会让搜「悬浮」
    // 出现一个名称里没有该词、结果格又解释不了命中的条目；「屏幕便签 / 置顶」已覆盖同义需求。
    GestureActionType.PIN_TO_SCREEN -> listOf(
        context.getString(R.string.gesture_search_pin_1),
        context.getString(R.string.gesture_search_pin_2),
        context.getString(R.string.gesture_search_pin_3),
        "pin",
        context.getString(R.string.gesture_search_pin_5),
    )
    GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> listOf(
        context.getString(R.string.gesture_search_fg_activity_1),
        context.getString(R.string.gesture_search_fg_activity_2),
        context.getString(R.string.gesture_search_fg_activity_3),
        "activity",
        context.getString(R.string.gesture_search_fg_activity_4),
        "activity inspector",
        "top activity",
        "foreground",
    )
    GestureActionType.CURRENT_APP_INFO -> listOf(
        context.getString(R.string.gesture_search_app_info_1),
        context.getString(R.string.gesture_search_app_info_2),
        "app info",
        context.getString(R.string.gesture_search_app_info_3),
    )
    GestureActionType.OPEN_INTERNET_PANEL -> listOf(
        context.getString(R.string.gesture_search_internet_1),
        context.getString(R.string.gesture_search_internet_2),
        "wifi",
        context.getString(R.string.gesture_search_internet_3),
        "internet panel",
    )
    GestureActionType.OPEN_VOLUME_PANEL -> listOf(
        context.getString(R.string.gesture_search_volume_1),
        context.getString(R.string.gesture_search_volume_2),
        context.getString(R.string.gesture_search_volume_3),
        "volume panel",
    )
    GestureActionType.OPEN_VOLUME_SLIDER -> listOf(
        context.getString(R.string.gesture_search_volume_1),
        context.getString(R.string.gesture_search_volume_2),
        context.getString(R.string.gesture_search_volume_3),
        "volume slider",
        "volume hud",
    )
    GestureActionType.VOLUME_UP -> listOf(
        context.getString(R.string.gesture_search_volume_1),
        context.getString(R.string.gesture_search_volume_2),
        context.getString(R.string.gesture_search_volume_3),
        "volume up",
    )
    GestureActionType.VOLUME_DOWN -> listOf(
        context.getString(R.string.gesture_search_volume_1),
        context.getString(R.string.gesture_search_volume_2),
        context.getString(R.string.gesture_search_volume_3),
        "volume down",
    )
    GestureActionType.FORCE_STOP_CURRENT_APP -> listOf(
        context.getString(R.string.gesture_search_force_stop_1),
        context.getString(R.string.gesture_search_force_stop_2),
        context.getString(R.string.gesture_search_force_stop_3),
        "force stop",
        "kill app",
        "kill",
    )
    GestureActionType.SIMULATE_KEY_EVENT -> listOf(
        context.getString(R.string.gesture_search_keyevent_1),
        context.getString(R.string.gesture_search_keyevent_2),
        "keyevent",
        "input keyevent",
    )
    GestureActionType.TOGGLE_FLOAT_BALL -> listOf(
        context.getString(R.string.gesture_search_float_ball_hide),
        context.getString(R.string.gesture_search_float_ball_show),
        "float ball",
        "悬浮球", // i18n-ignore
        "开关", // i18n-ignore
        "toggle",
    )
    GestureActionType.TOGGLE_DOCK -> listOf(
        "dock",
        "Dock 栏", // i18n-ignore
        "最小化", // i18n-ignore
        "胶囊", // i18n-ignore
        "minimize",
    )
    GestureActionType.TOGGLE_DOCK_ENABLED -> listOf(
        "dock",
        "Dock 栏", // i18n-ignore
        "启用", // i18n-ignore
        "开关", // i18n-ignore
        "enable",
        "disable",
        "toggle",
    )
    GestureActionType.DOCK_APP_DRAWER -> listOf(
        "drawer",
        "应用抽屉", // i18n-ignore
        "全部应用", // i18n-ignore
        "app drawer",
    )
    GestureActionType.MOVE_FLOAT_BALL -> listOf(
        "移动悬浮球", // i18n-ignore
        "移动位置", // i18n-ignore
        "move float ball",
        "拖动", // i18n-ignore
        "挪球", // i18n-ignore
        "位置", // i18n-ignore
    )
    // 标签去掉了「开关」两个字，这里补回来：搜「开关」「toggle」「switch」仍能命中这些动作。
    GestureActionType.TOGGLE_WIFI -> listOf("wifi", "wlan", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_MOBILE_DATA -> listOf("mobile data", "data", "移动网络", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_AIRPLANE -> listOf("airplane", "flight", "飞行", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_LOCATION -> listOf("location", "gps", "定位", "位置", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_HOTSPOT -> listOf("hotspot", "tether", "热点", "共享", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_SYNC -> listOf("sync", "同步", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_DARK_MODE -> listOf("dark mode", "night", "夜间", "深色", "开关", "toggle") // i18n-ignore
    GestureActionType.TOGGLE_NFC -> listOf("near field", "nfc toggle", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_BLUETOOTH -> listOf("bluetooth", "bt", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_DND -> listOf("dnd", "do not disturb", "开关", "toggle", "switch") // i18n-ignore
    GestureActionType.TOGGLE_MUTE -> listOf(
        "silent", "ring", "vibrate", "静音", "响铃", "振动", "开关", "toggle", "switch", // i18n-ignore
    )
    GestureActionType.TOGGLE_AUTO_ROTATE -> listOf("auto rotate", "rotation", "开关", "toggle") // i18n-ignore
    GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> listOf("auto brightness", "开关", "toggle") // i18n-ignore
    GestureActionType.FLASHLIGHT -> listOf("flashlight", "torch", "手电", "开关", "toggle") // i18n-ignore
    GestureActionType.TOGGLE_SHAKE_GESTURE -> listOf("shake", "晃动", "开关", "toggle") // i18n-ignore
    GestureActionType.TOGGLE_MULTI_TOUCH -> listOf(
        "multitouch", "multi touch", "global touch", "多指", "多指手势", "全局触控", "开关", "toggle", // i18n-ignore
    )
    GestureActionType.CYCLE_INPUT_METHOD -> listOf("输入法", "循环切换输入法", "切换输入法", "键盘", "切换键盘", "cycle input method", "cycle keyboard", "ime", "switch ime") // i18n-ignore
    GestureActionType.MICROPHONE_MENU -> listOf("麦克风", "话筒", "静音麦克风", "开麦", "闭麦", "mic", "microphone", "mute mic") // i18n-ignore
    GestureActionType.MOVE_SCREEN -> listOf(
        "移动屏幕", // i18n-ignore
        "移屏", // i18n-ignore
        "精准点击", // i18n-ignore
        "准星", // i18n-ignore
        "截图", // i18n-ignore
        "move screen",
        "crosshair",
        "precision tap",
    )
    GestureActionType.MOVE_CURSOR -> listOf("光标", "段首", "段尾", "全文", "移动", "cursor", "paragraph", "word") // i18n-ignore
    GestureActionType.CIRCLE_TO_SEARCH -> listOf(
        "circle to search",
        "google",
        "micts",
        "即圈即搜", // i18n-ignore
        "圈定即搜", // i18n-ignore
        "圈选搜索", // i18n-ignore
        "谷歌搜索", // i18n-ignore
    )
    GestureActionType.TEXT_CLEAR_ALL -> listOf("清空", "清空内容", "清空全部", "clear all", "clear text", "erase all") // i18n-ignore
    GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> listOf("清空光标前", "清空前方", "clear before cursor", "delete prefix", "clear prefix") // i18n-ignore
    GestureActionType.SELECT_BEFORE_CURSOR -> listOf("选中光标前", "选中前方", "select before cursor", "select prefix") // i18n-ignore
    GestureActionType.SELECT_AFTER_CURSOR -> listOf("选中光标后", "选中后方", "select after cursor", "select suffix") // i18n-ignore
    else -> emptyList()
}

fun gestureActionDescriptionText(context: Context, action: GestureAction): String? =
    when (action.type) {
        GestureActionType.TEXT_UNDO, GestureActionType.TEXT_REDO -> context.getString(R.string.text_editing_no_history)
        GestureActionType.TEXT_DELETE -> context.getString(R.string.text_editing_delete_summary)
        GestureActionType.TEXT_CLEAR_ALL -> context.getString(R.string.text_editing_clear_all_summary)
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> context.getString(R.string.text_editing_clear_before_cursor_summary)
        GestureActionType.SELECT_BEFORE_CURSOR -> context.getString(R.string.text_editing_select_before_summary)
        GestureActionType.SELECT_AFTER_CURSOR -> context.getString(R.string.text_editing_select_after_summary)
        GestureActionType.MOVE_CURSOR -> context.getString(R.string.text_editing_move_summary)
        GestureActionType.APP_CAROUSEL_SWITCHER -> context.getString(R.string.gesture_action_app_carousel_switcher_desc)
    GestureActionType.QUICK_MENU -> context.getString(R.string.gesture_action_quick_menu_desc)
    GestureActionType.SCREEN_COLOR_PICKER -> context.getString(R.string.quick_menu_color_desc)
        GestureActionType.INJECT_TEXT -> context.getString(R.string.gesture_action_inject_text_desc)
        GestureActionType.FINGERTIP_RING -> context.getString(R.string.gesture_action_fingertip_ring_desc)
        GestureActionType.SCREEN_OFF_KEEP_AWAKE -> context.getString(R.string.gesture_action_screen_off_keep_awake_desc)
        GestureActionType.TOUCH_BLOCK -> context.getString(R.string.gesture_action_touch_block_desc)
        GestureActionType.SCREEN_CONTROL -> context.getString(R.string.gesture_action_screen_control_desc)
        GestureActionType.SCREEN_DRAW -> context.getString(R.string.gesture_action_screen_draw_desc)
        GestureActionType.GALLERY_IMAGE_EDIT -> context.getString(R.string.gesture_action_gallery_image_edit_desc)
        GestureActionType.WECHAT_SCAN -> context.getString(R.string.gesture_action_wechat_scan_desc)
        GestureActionType.WECHAT_PAY_CODE -> context.getString(R.string.gesture_action_wechat_pay_code_desc)
        GestureActionType.ALIPAY_PAY_CODE -> context.getString(R.string.gesture_action_alipay_pay_code_desc)
        GestureActionType.ALIPAY_SCAN -> context.getString(R.string.gesture_action_alipay_scan_desc)
        GestureActionType.QR_SCAN -> context.getString(R.string.gesture_action_qr_scan_desc)
        GestureActionType.QUICK_SHARE -> context.getString(R.string.gesture_action_quick_share_desc)
        GestureActionType.PIN_TO_SCREEN -> context.getString(R.string.gesture_action_pin_to_screen_desc)
        GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> context.getString(R.string.gesture_action_foreground_activity_inspector_desc)
        GestureActionType.ADJUST_VOLUME -> context.getString(R.string.gesture_action_adjust_volume_desc)
        GestureActionType.ADJUST_BRIGHTNESS -> context.getString(R.string.gesture_action_adjust_brightness_desc)
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> context.getString(R.string.gesture_action_toggle_auto_brightness_desc)
        GestureActionType.TOGGLE_AUTO_ROTATE -> context.getString(R.string.gesture_action_toggle_auto_rotate_desc)
        GestureActionType.TOGGLE_AIRPLANE -> context.getString(R.string.gesture_action_toggle_airplane_desc)
        GestureActionType.TOGGLE_LOCATION -> context.getString(R.string.gesture_action_toggle_location_desc)
        GestureActionType.TOGGLE_HOTSPOT -> context.getString(R.string.gesture_action_toggle_hotspot_desc)
        GestureActionType.TOGGLE_SYNC -> context.getString(R.string.gesture_action_toggle_sync_desc)
        GestureActionType.TOGGLE_DARK_MODE -> context.getString(R.string.gesture_action_toggle_dark_mode_desc)
        GestureActionType.FORCE_PORTRAIT -> context.getString(R.string.gesture_action_force_portrait_desc)
        GestureActionType.FORCE_LANDSCAPE -> context.getString(R.string.gesture_action_force_landscape_desc)
        GestureActionType.VOICE_SEARCH -> context.getString(R.string.gesture_action_voice_search_desc)
        GestureActionType.VOICE_ASSISTANT -> context.getString(R.string.gesture_action_voice_assistant_desc)
        GestureActionType.CIRCLE_TO_SEARCH -> context.getString(R.string.gesture_action_circle_to_search_desc)
        GestureActionType.VOICE_TODO -> context.getString(R.string.gesture_action_voice_todo_desc)
        GestureActionType.TODO_SIDEBAR -> context.getString(R.string.gesture_action_todo_sidebar_desc)
        GestureActionType.SCROLL_TO_TOP -> context.getString(R.string.gesture_action_scroll_to_top_desc)
        GestureActionType.SCROLL_TO_BOTTOM -> context.getString(R.string.gesture_action_scroll_to_bottom_desc)
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> context.getString(R.string.gesture_action_fullscreen_screenshot_pick_desc)
        GestureActionType.REGIONAL_SCREENSHOT_PICK -> context.getString(R.string.gesture_action_regional_screenshot_pick_desc)
        GestureActionType.SEARCH_PANEL -> context.getString(R.string.gesture_action_search_panel_desc)
        GestureActionType.FILE_BROWSER -> context.getString(R.string.file_browser_entry_desc)
        GestureActionType.OPEN_LINK -> context.getString(R.string.gesture_action_open_link_desc)
        GestureActionType.VOLUME_PANEL -> context.getString(R.string.gesture_action_volume_panel_desc)
        GestureActionType.SCREEN_TRANSLATE -> context.getString(R.string.gesture_action_screen_translate_desc)
        GestureActionType.REMIND -> context.getString(R.string.gesture_action_remind_desc)
        GestureActionType.TIMED_DND -> context.getString(R.string.gesture_action_timed_dnd_desc)
        GestureActionType.UNIVERSAL_COPY -> context.getString(R.string.gesture_action_universal_copy_desc)
        GestureActionType.SCREEN_SEARCH -> context.getString(R.string.gesture_action_screen_search_desc)
        GestureActionType.SMART_SCREENSHOT -> context.getString(R.string.gesture_action_smart_screenshot_desc)
        GestureActionType.FREEZER_PANEL -> context.getString(R.string.gesture_action_freezer_panel_desc)
        GestureActionType.REFREEZE -> context.getString(R.string.gesture_action_refreeze_desc)
        GestureActionType.CLIPBOARD_PICK -> context.getString(R.string.gesture_action_clipboard_pick_desc)
        GestureActionType.CLIPBOARD_PASTE -> context.getString(R.string.gesture_action_clipboard_paste_desc)
        GestureActionType.POINTER_REALTIME_GESTURE -> context.getString(R.string.gesture_action_pointer_realtime_gesture_desc)
        GestureActionType.REALTIME_PINCH -> context.getString(R.string.gesture_action_pointer_pinch_desc)
        GestureActionType.REALTIME_SCROLL -> context.getString(R.string.gesture_action_pointer_scroll_desc)
        GestureActionType.MAGNIFIER -> context.getString(R.string.gesture_action_magnifier_desc)
        GestureActionType.SELECT_TO_SPEAK -> context.getString(R.string.gesture_action_select_to_speak_desc)
        GestureActionType.MOVE_SCREEN -> context.getString(R.string.gesture_action_move_screen_desc)
        GestureActionType.TOGGLE_MUTE -> context.getString(R.string.gesture_action_sound_mode_desc)
        GestureActionType.TOGGLE_SHAKE_GESTURE -> context.getString(R.string.gesture_action_toggle_shake_desc)
        GestureActionType.TOGGLE_FLOAT_BALL -> context.getString(R.string.gesture_action_toggle_float_ball_desc)
        GestureActionType.TOGGLE_DOCK -> context.getString(R.string.gesture_action_toggle_dock_desc)
        GestureActionType.TOGGLE_DOCK_ENABLED -> context.getString(R.string.gesture_action_toggle_dock_enabled_desc)
        GestureActionType.DOCK_APP_DRAWER -> context.getString(R.string.gesture_action_dock_app_drawer_desc)
        GestureActionType.TOGGLE_MULTI_TOUCH -> context.getString(R.string.gesture_action_toggle_multi_touch_desc)
        GestureActionType.MOVE_FLOAT_BALL -> context.getString(R.string.gesture_action_move_float_ball_desc)
        GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> context.getString(R.string.gesture_action_lock_screen_and_silence_ring_desc)
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> context.getString(R.string.gesture_action_lock_screen_and_mute_all_desc)
        GestureActionType.SNOOZE_OVERLAYS -> context.getString(R.string.gesture_action_snooze_overlays_desc)
        GestureActionType.OPEN_INTERNET_PANEL -> context.getString(R.string.gesture_action_open_internet_panel_desc)
        GestureActionType.OPEN_VOLUME_PANEL -> context.getString(R.string.gesture_action_open_volume_panel_desc)
        GestureActionType.OPEN_VOLUME_SLIDER -> context.getString(R.string.gesture_action_open_volume_slider_desc)
        GestureActionType.VOLUME_UP -> context.getString(R.string.gesture_action_volume_up_desc)
        GestureActionType.VOLUME_DOWN -> context.getString(R.string.gesture_action_volume_down_desc)
        GestureActionType.FORCE_STOP_CURRENT_APP -> context.getString(R.string.gesture_action_force_stop_current_app_desc)
        GestureActionType.CURRENT_APP_INFO -> context.getString(R.string.gesture_action_current_app_info_desc)
        GestureActionType.SIMULATE_KEY_EVENT -> context.getString(R.string.gesture_action_simulate_key_event_desc)
        GestureActionType.CYCLE_INPUT_METHOD -> context.getString(R.string.gesture_action_cycle_input_method_desc)
        GestureActionType.MICROPHONE_MENU -> context.getString(R.string.gesture_action_microphone_menu_desc)
        else -> null
    }

fun launchShortcutDisplayLabel(action: GestureAction.LaunchShortcut): String =
    action.label.ifBlank {
        GestureShortcutPayload.decode(action.payloadKey)?.label.orEmpty()
    }

/**
 * 组合动作条目的显示名：**直接用组合自己的名字**，不拼「组合动作：」前缀。
 *
 * 图标已经把动作类型说清楚了，前缀只会把有限的行宽吃掉（与启动应用 / 快捷方式的口径一致）。
 * 动作里只存 `presetId`（[GestureAction.CompositeRef]），名字必须现查组合库；
 * 库里没有这条（组合被删）时给明确的失效文案，否则用户看不出这是哪个组合。
 */
private fun compositeRefLabelText(context: Context, action: GestureAction): String {
    val presetId = (action as? GestureAction.CompositeRef)?.presetId.orEmpty()
    val preset = com.slideindex.app.ui.composite.CompositeActionPresetStore.byId(context, presetId)
        ?: return context.getString(R.string.gesture_action_composite_missing)
    return preset.name.ifBlank { context.getString(R.string.composite_library_untitled) }
}

/** [compositeRefLabelText] 的可组合版：设置页的行文案走这里（读不到库时给失效文案）。 */
@Composable
private fun compositeRefLabel(action: GestureAction): String {
    val context = LocalContext.current
    val presetId = (action as? GestureAction.CompositeRef)?.presetId.orEmpty()
    val preset = com.slideindex.app.ui.composite.CompositeActionPresetStore.byId(context, presetId)
        ?: return stringResource(R.string.gesture_action_composite_missing)
    return preset.name.ifBlank { stringResource(R.string.composite_library_untitled) }
}

private fun gestureActionBaseLabelText(context: Context, action: GestureAction): String = when (action) {
    is GestureAction.MoveCursor -> context.getString(R.string.toggle_mode_label, context.getString(R.string.action_move_cursor), context.getString(com.slideindex.app.textediting.cursorMovementLabelRes(action.movement)))
    is GestureAction.LaunchApp -> {
        // 反馈 #385 ④ / #10：不再拼「启动应用：」前缀（图标已说明类型）。
        if (action.packageName.isBlank()) {
            context.getString(R.string.gesture_action_launch_app)
        } else {
            val base = resolveAppDisplayName(context, action.packageName)
            if (action.cloneUserId > 0) {
                com.slideindex.app.overlay.CloneAppsIndex.labelForUser(
                    context,
                    action.cloneUserId,
                    base,
                )
            } else {
                base
            }
        }
    }
    is GestureAction.LaunchShortcut -> {
        // 反馈 #385：命中名称只显示快捷方式自己的名字，不再拼「启动快捷方式：」前缀
        //（前缀在小尺寸文字里占位太多，图标已经把类型说清楚了）。
        launchShortcutDisplayLabel(action).ifBlank {
            context.getString(R.string.gesture_action_launch_shortcut)
        }
    }
    is GestureAction.FloatComponent -> {
        val spec = com.slideindex.app.widget.component.BuiltinComponentCatalog.find(action.componentType)
        if (spec != null) {
            context.getString(spec.titleRes)
        } else {
            resolveCustomWidgetLabel(context, action.componentType)
                ?: context.getString(R.string.gesture_action_float_component)
        }
    }
    is GestureAction.ExecuteShellCommand -> {
        if (action.command.isBlank()) {
            context.getString(R.string.gesture_action_execute_shell_command)
        } else {
            gestureExecuteShellCommandPreview(action.command)
        }
    }
    is GestureAction.OpenLink -> {
        val display = action.label.ifBlank { action.url }
        if (display.isBlank()) {
            context.getString(R.string.gesture_action_open_link)
        } else {
            display
        }
    }
    is GestureAction.SimulateKeyEvent -> {
        // 同上：不再拼「模拟按键：」前缀。
        if (action.keyName.isNotBlank()) {
            action.keyName
        } else {
            com.slideindex.app.gesture.KeyEventPresets.getDisplayName(context, action.keyCode)
        }
    }
    else -> when (action.type) {
        GestureActionType.FLOAT_COMPONENT -> {
            val compType = (action as? GestureAction.FloatComponent)?.componentType.orEmpty()
            val spec = com.slideindex.app.widget.component.BuiltinComponentCatalog.find(compType)
            val subLabel = spec?.let { context.getString(it.titleRes) }
                ?: resolveCustomWidgetLabel(context, compType)
            if (subLabel != null) {
                "${context.getString(R.string.gesture_action_float_component)} · $subLabel"
            } else {
                context.getString(R.string.gesture_action_float_component)
            }
        }
        // 内联组合（旧版自由组合）没有名字，只能显示类型名；带 id 的引用走组合库现查。
        GestureActionType.COMPOSITE -> context.getString(R.string.gesture_action_composite)
        GestureActionType.COMPOSITE_REF -> compositeRefLabelText(context, action)
        GestureActionType.RUN_MACRO -> {
            // 显示"运行宏：<宏名>"；宏被删掉时给一个明确的失效文案，而不是空字符串。
            val macroId = (action as? GestureAction.RunMacro)?.macroId.orEmpty()
            val macroName = com.slideindex.app.macro.MacroStore.byId(context, macroId)?.name
            if (macroName.isNullOrBlank()) {
                context.getString(R.string.macro_action_run_macro_missing)
            } else {
                context.getString(R.string.macro_action_run_macro_named, macroName)
            }
        }
        GestureActionType.PAGE_SCROLL -> context.getString(R.string.page_scroll_action_name)
        GestureActionType.NONE -> context.getString(R.string.gesture_action_none)
        GestureActionType.OPEN_INDEX -> context.getString(R.string.gesture_action_open_index)
        GestureActionType.QUICK_LAUNCHER -> context.getString(R.string.gesture_action_quick_launcher)
        GestureActionType.HONEYCOMB_LAUNCHER -> context.getString(R.string.gesture_action_honeycomb_launcher)
        GestureActionType.APP_RING_LAUNCHER -> context.getString(R.string.gesture_action_ring_launcher)
        GestureActionType.APP_CAROUSEL_SWITCHER -> context.getString(R.string.gesture_action_app_carousel_switcher)
        GestureActionType.FINGERTIP_RING -> context.getString(R.string.gesture_action_fingertip_ring)
        GestureActionType.HOLOGRAPHIC_LAUNCHER -> context.getString(R.string.gesture_action_holographic_launcher)
        GestureActionType.TASK_SWITCHER -> context.getString(R.string.gesture_action_task_switcher)
        GestureActionType.BACK -> context.getString(R.string.gesture_action_back)
        GestureActionType.HOME -> context.getString(R.string.gesture_action_home)
        GestureActionType.RECENTS -> context.getString(R.string.gesture_action_recents)
        GestureActionType.FLOAT_NAV -> context.getString(R.string.gesture_action_float_nav)
        GestureActionType.CLOSE_CURRENT_APP -> context.getString(R.string.gesture_action_close_current_app)
        GestureActionType.FORCE_STOP_CURRENT_APP -> context.getString(R.string.gesture_action_force_stop_current_app)
        GestureActionType.FREE_WINDOW_CURRENT_APP -> context.getString(R.string.gesture_action_free_window_current_app)
        GestureActionType.XIAOMI_MINI_WINDOW -> context.getString(R.string.gesture_action_xiaomi_mini_window)
        GestureActionType.LONG_SCREENSHOT -> context.getString(R.string.gesture_action_long_screenshot)
        GestureActionType.DELAY -> context.getString(R.string.gesture_action_delay)
        GestureActionType.CLICK_PASSTHROUGH -> context.getString(R.string.gesture_action_click_passthrough)
        GestureActionType.FLASHLIGHT -> context.getString(R.string.gesture_action_flashlight)
        GestureActionType.ADJUST_VOLUME -> context.getString(R.string.gesture_action_adjust_volume)
        GestureActionType.ADJUST_BRIGHTNESS -> context.getString(R.string.gesture_action_adjust_brightness)
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> context.getString(R.string.gesture_action_toggle_auto_brightness)
        GestureActionType.LAUNCH_ASSISTANT -> context.getString(R.string.gesture_action_launch_assistant)
        GestureActionType.CIRCLE_TO_SEARCH -> context.getString(R.string.gesture_action_circle_to_search)
        GestureActionType.VOICE_SEARCH -> context.getString(R.string.gesture_action_voice_search)
        GestureActionType.VOICE_ASSISTANT -> context.getString(R.string.gesture_action_voice_assistant)
        GestureActionType.TOGGLE_AUTO_ROTATE -> context.getString(R.string.gesture_action_toggle_auto_rotate)
        GestureActionType.FORCE_PORTRAIT -> context.getString(R.string.gesture_action_force_portrait)
        GestureActionType.FORCE_LANDSCAPE -> context.getString(R.string.gesture_action_force_landscape)
        GestureActionType.TOGGLE_MUTE -> context.getString(R.string.gesture_action_sound_mode)
        GestureActionType.RINGER_RING -> context.getString(R.string.ringer_mode_ring)
        GestureActionType.RINGER_VIBRATE -> context.getString(R.string.ringer_mode_vibrate)
        GestureActionType.RINGER_SILENT -> context.getString(R.string.ringer_mode_silent)
        GestureActionType.MEDIA_PLAY_PAUSE -> context.getString(R.string.gesture_action_media_play_pause)
        GestureActionType.MEDIA_PREVIOUS -> context.getString(R.string.gesture_action_media_previous)
        GestureActionType.MEDIA_NEXT -> context.getString(R.string.gesture_action_media_next)
        GestureActionType.MEDIA_MUTE -> context.getString(R.string.gesture_action_media_mute)
        GestureActionType.MUSIC_RECOGNITION -> context.getString(R.string.gesture_action_music_recognition)
        GestureActionType.AV_CONTROL_CENTER -> context.getString(R.string.gesture_action_av_control_center)
        GestureActionType.DUAL_RING_LAUNCHER -> context.getString(R.string.gesture_action_dual_ring_launcher)
        GestureActionType.MASTER_CLOAK -> context.getString(R.string.gesture_action_master_cloak)
        GestureActionType.PREVIOUS_APP -> context.getString(R.string.gesture_action_previous_app)
        GestureActionType.OPEN_NOTIFICATIONS -> context.getString(R.string.gesture_action_open_notifications)
        GestureActionType.READ_LATEST_MESSAGE -> context.getString(R.string.gesture_action_read_message)
        GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW ->
            context.getString(R.string.gesture_action_read_message_small_window)
        GestureActionType.CLEAR_NOTIFICATIONS -> context.getString(R.string.gesture_action_clear_notifications)
        GestureActionType.OPEN_QUICK_SETTINGS -> context.getString(R.string.gesture_action_open_quick_settings)
        GestureActionType.LOCK_SCREEN -> context.getString(R.string.gesture_action_lock_screen)
        GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> context.getString(R.string.gesture_action_lock_screen_and_silence_ring)
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> context.getString(R.string.gesture_action_lock_screen_and_mute_all)
        GestureActionType.SCREENSHOT -> context.getString(R.string.gesture_action_screenshot)
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> context.getString(R.string.gesture_action_fullscreen_screenshot_pick)
        GestureActionType.REGIONAL_SCREENSHOT_PICK -> context.getString(R.string.gesture_action_regional_screenshot_pick)
        GestureActionType.SEARCH_PANEL -> context.getString(R.string.gesture_action_search_panel)
        GestureActionType.FILE_BROWSER -> context.getString(R.string.file_browser_title)
        GestureActionType.OPEN_LINK -> context.getString(R.string.gesture_action_open_link)
        GestureActionType.VOLUME_PANEL -> context.getString(R.string.gesture_action_volume_panel)
        GestureActionType.VOLUME_UP -> context.getString(R.string.gesture_action_volume_up)
        GestureActionType.VOLUME_DOWN -> context.getString(R.string.gesture_action_volume_down)
        GestureActionType.SCREEN_TRANSLATE -> context.getString(R.string.gesture_action_screen_translate)
        GestureActionType.REMIND,
        GestureActionType.REMIND_1M,
        GestureActionType.REMIND_3M,
        GestureActionType.REMIND_5M,
        GestureActionType.REMIND_10M,
        GestureActionType.REMIND_15M,
        -> context.getString(R.string.gesture_action_remind)
        GestureActionType.UNIVERSAL_COPY -> context.getString(R.string.gesture_action_universal_copy)
        GestureActionType.SCREEN_SEARCH -> context.getString(R.string.gesture_action_screen_search)
        GestureActionType.SMART_SCREENSHOT -> context.getString(R.string.gesture_action_smart_screenshot)
        GestureActionType.FREEZER_PANEL -> context.getString(R.string.gesture_action_freezer_panel)
        GestureActionType.REFREEZE -> context.getString(R.string.gesture_action_refreeze)
        GestureActionType.POWER_MENU -> context.getString(R.string.gesture_action_power_menu)
        GestureActionType.KEEP_SCREEN_ON -> context.getString(R.string.gesture_action_keep_screen_on)
        GestureActionType.SNOOZE_OVERLAYS -> context.getString(R.string.gesture_action_snooze_overlays)
        GestureActionType.SCROLL_TO_TOP -> context.getString(R.string.gesture_action_scroll_to_top)
        GestureActionType.SCROLL_TO_BOTTOM -> context.getString(R.string.gesture_action_scroll_to_bottom)
        GestureActionType.SHELL_COMMAND_PANEL -> context.getString(R.string.gesture_action_shell_command_panel)
        GestureActionType.EXECUTE_SHELL_COMMAND -> context.getString(R.string.gesture_action_execute_shell_command)
        GestureActionType.QUICK_TOOLS_OVERLAY -> context.getString(R.string.gesture_action_quick_tools_overlay)
    GestureActionType.QUICK_MENU -> context.getString(R.string.gesture_action_quick_menu)
    GestureActionType.SCREEN_COLOR_PICKER -> context.getString(R.string.quick_menu_color_title)
        GestureActionType.TEXT_UNDO -> context.getString(R.string.action_text_undo)
        GestureActionType.TEXT_REDO -> context.getString(R.string.action_text_redo)
        GestureActionType.TEXT_COPY -> context.getString(R.string.action_text_copy)
        GestureActionType.TEXT_CUT -> context.getString(R.string.action_text_cut)
        GestureActionType.TEXT_SELECT_ALL -> context.getString(R.string.action_text_select_all)
        GestureActionType.TEXT_DELETE -> context.getString(R.string.action_text_delete)
        GestureActionType.TEXT_CLEAR_ALL -> context.getString(R.string.action_text_clear_all)
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> context.getString(R.string.action_text_clear_before_cursor)
        GestureActionType.SELECT_BEFORE_CURSOR -> context.getString(R.string.action_select_before_cursor)
        GestureActionType.SELECT_AFTER_CURSOR -> context.getString(R.string.action_select_after_cursor)
        GestureActionType.SELECT_WORD_AT_CURSOR -> context.getString(R.string.action_select_word_at_cursor)
        GestureActionType.EDIT_TOOLBAR -> context.getString(R.string.action_edit_toolbar)
        GestureActionType.MOVE_CURSOR -> context.getString(R.string.action_move_cursor)
        GestureActionType.INJECT_TEXT -> context.getString(R.string.gesture_action_inject_text)
        GestureActionType.WIDGET_POPUP_OVERLAY -> context.getString(R.string.gesture_action_widget_popup_overlay)
        GestureActionType.OPEN_STASH_PANEL -> context.getString(R.string.gesture_action_stash_panel)
        GestureActionType.PIN_COLLAGE -> context.getString(R.string.gesture_action_pin_collage)
        GestureActionType.QUICK_TODO -> context.getString(R.string.gesture_action_quick_todo)
        GestureActionType.TODO_SIDEBAR -> context.getString(R.string.gesture_action_todo_sidebar)
        GestureActionType.TODO_RECOGNIZE -> context.getString(R.string.gesture_action_todo_recognize)
        GestureActionType.VOICE_TODO -> context.getString(R.string.gesture_action_voice_todo)
        GestureActionType.OPEN_CLIPBOARD_PANEL -> context.getString(R.string.gesture_action_clipboard_panel)
        GestureActionType.OPEN_CLIPBOARD_FLOAT -> context.getString(R.string.gesture_action_clipboard_float)
        GestureActionType.CLIPBOARD_PICK -> context.getString(R.string.gesture_action_clipboard_pick)
        GestureActionType.CLIPBOARD_PASTE -> context.getString(R.string.gesture_action_clipboard_paste)
        GestureActionType.FLOATING_POINTER -> context.getString(R.string.gesture_action_floating_pointer)
        GestureActionType.SIMULATE_POINTER_SWIPE -> context.getString(R.string.gesture_action_pointer_swipe)
        GestureActionType.POINTER_GESTURE_RECORDER -> context.getString(R.string.gesture_action_pointer_gesture_recorder)
        GestureActionType.POINTER_REALTIME_GESTURE -> context.getString(R.string.gesture_action_pointer_realtime_gesture)
        GestureActionType.REALTIME_PINCH -> context.getString(R.string.gesture_action_pointer_pinch)
        GestureActionType.REALTIME_SCROLL -> context.getString(R.string.gesture_action_pointer_scroll)
        GestureActionType.MAGNIFIER -> context.getString(R.string.gesture_action_magnifier)
        GestureActionType.MOVE_SCREEN -> context.getString(R.string.gesture_action_move_screen)
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> context.getString(R.string.gesture_action_open_floating_pointer_radial_menu)
        GestureActionType.TOGGLE_DND -> context.getString(R.string.gesture_action_toggle_dnd)
        GestureActionType.TIMED_DND -> context.getString(R.string.gesture_action_timed_dnd)
        GestureActionType.SCREEN_RECORD -> context.getString(R.string.gesture_action_screen_record)
        GestureActionType.TOGGLE_WIFI -> context.getString(R.string.gesture_action_toggle_wifi)
        GestureActionType.TOGGLE_SHAKE_GESTURE -> context.getString(R.string.gesture_action_toggle_shake)
        GestureActionType.TOGGLE_FLOAT_BALL -> context.getString(R.string.gesture_action_toggle_float_ball)
        GestureActionType.TOGGLE_DOCK -> context.getString(R.string.gesture_action_toggle_dock)
        GestureActionType.TOGGLE_DOCK_ENABLED -> context.getString(R.string.gesture_action_toggle_dock_enabled)
        GestureActionType.DOCK_APP_DRAWER -> context.getString(R.string.gesture_action_dock_app_drawer)
        GestureActionType.TOGGLE_MULTI_TOUCH -> context.getString(R.string.gesture_action_toggle_multi_touch)
        GestureActionType.MOVE_FLOAT_BALL -> context.getString(R.string.gesture_action_move_float_ball)
        GestureActionType.TOGGLE_MOBILE_DATA -> context.getString(R.string.gesture_action_toggle_mobile_data)
        GestureActionType.TOGGLE_AIRPLANE -> context.getString(R.string.gesture_action_toggle_airplane)
        GestureActionType.TOGGLE_LOCATION -> context.getString(R.string.gesture_action_toggle_location)
        GestureActionType.TOGGLE_HOTSPOT -> context.getString(R.string.gesture_action_toggle_hotspot)
        GestureActionType.TOGGLE_SYNC -> context.getString(R.string.gesture_action_toggle_sync)
        GestureActionType.TOGGLE_DARK_MODE -> context.getString(R.string.gesture_action_toggle_dark_mode)
        GestureActionType.TOGGLE_NFC -> context.getString(R.string.gesture_action_toggle_nfc)
        GestureActionType.TOGGLE_BLUETOOTH -> context.getString(R.string.gesture_action_toggle_bluetooth)
        GestureActionType.SWITCH_INPUT_METHOD -> context.getString(R.string.gesture_action_switch_input_method)
        GestureActionType.CYCLE_INPUT_METHOD -> context.getString(R.string.gesture_action_cycle_input_method)
        GestureActionType.MICROPHONE_MENU -> context.getString(R.string.gesture_action_microphone_menu)
        GestureActionType.OPEN_INTERNET_PANEL -> context.getString(R.string.gesture_action_open_internet_panel)
        GestureActionType.OPEN_VOLUME_PANEL -> context.getString(R.string.gesture_action_open_volume_panel)
        GestureActionType.OPEN_VOLUME_SLIDER -> context.getString(R.string.gesture_action_open_volume_slider)
        GestureActionType.CURRENT_APP_INFO -> context.getString(R.string.gesture_action_current_app_info)
        GestureActionType.SCREEN_OFF_KEEP_AWAKE -> context.getString(R.string.gesture_action_screen_off_keep_awake)
        GestureActionType.TOUCH_BLOCK -> context.getString(R.string.gesture_action_touch_block)
        GestureActionType.SCREEN_CONTROL -> context.getString(R.string.gesture_action_screen_control)
        GestureActionType.SCREEN_DRAW -> context.getString(R.string.gesture_action_screen_draw)
        GestureActionType.GALLERY_IMAGE_EDIT -> context.getString(R.string.gesture_action_gallery_image_edit)
        GestureActionType.WECHAT_SCAN -> context.getString(R.string.gesture_action_wechat_scan)
        GestureActionType.WECHAT_PAY_CODE -> context.getString(R.string.gesture_action_wechat_pay_code)
        GestureActionType.ALIPAY_PAY_CODE -> context.getString(R.string.gesture_action_alipay_pay_code)
        GestureActionType.ALIPAY_SCAN -> context.getString(R.string.gesture_action_alipay_scan)
        GestureActionType.QR_SCAN -> context.getString(R.string.gesture_action_qr_scan)
        GestureActionType.QUICK_SHARE -> context.getString(R.string.gesture_action_quick_share)
        GestureActionType.SELECT_TO_SPEAK -> context.getString(R.string.gesture_action_select_to_speak)
        GestureActionType.PIN_TO_SCREEN -> context.getString(R.string.gesture_action_pin_to_screen)
        GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> context.getString(R.string.gesture_action_foreground_activity_inspector)
        GestureActionType.SIMULATE_KEY_EVENT -> context.getString(R.string.gesture_action_simulate_key_event)
        GestureActionType.CORNER_INNER_CANCEL -> context.getString(R.string.gesture_action_corner_inner_cancel)
        GestureActionType.CORNER_INNER_PIN_WHEEL -> context.getString(R.string.gesture_action_corner_inner_pin_wheel)
        GestureActionType.LAUNCH_APP -> context.getString(R.string.gesture_action_launch_app)
        GestureActionType.LAUNCH_SHORTCUT -> context.getString(R.string.gesture_action_launch_shortcut)
        GestureActionType.QUICK_WHEEL -> context.getString(R.string.gesture_action_quick_wheel)
        GestureActionType.SHAKE_MENU -> context.getString(R.string.shake_menu_title)
    }
}

/**
 * 动作显示名：带「操作方式」的动作在非「切换」时补一个模式后缀
 * （切换 = 历史行为，不加后缀，避免所有开关在其它界面都变成"Wi-Fi · 切换"）。
 */
fun gestureActionLabelText(context: Context, action: GestureAction): String {
    val base = gestureActionBaseLabelText(context, action)
    val suffix = gestureActionModeLabelText(context, action) ?: return base
    return context.getString(R.string.toggle_mode_label, base, suffix)
}

/** 模式后缀文案；「切换」与不支持模式的动作为 null（显示本名）。 */
fun gestureActionModeLabelText(context: Context, action: GestureAction): String? = when (action) {
    is ToggleCapable -> action.mode
        .takeIf { it != ToggleMode.TOGGLE }
        ?.let { toggleModeLabel(context, it) }
    is RingerCapable -> action.ringerMode
        .takeIf { it != RingerMode.TOGGLE }
        ?.let { ringerModeLabel(context, it) }
    else -> null
}

/** 三态开关的模式文案。 */
fun toggleModeLabel(context: Context, mode: ToggleMode): String = when (mode) {
    ToggleMode.TOGGLE -> context.getString(R.string.toggle_mode_toggle)
    ToggleMode.ON -> context.getString(R.string.toggle_mode_on)
    ToggleMode.OFF -> context.getString(R.string.toggle_mode_off)
}

/** 声音模式的四档文案。 */
fun ringerModeLabel(context: Context, mode: RingerMode): String = when (mode) {
    RingerMode.TOGGLE -> context.getString(R.string.ringer_mode_toggle)
    RingerMode.RING -> context.getString(R.string.ringer_mode_ring)
    RingerMode.VIBRATE -> context.getString(R.string.ringer_mode_vibrate)
    RingerMode.SILENT -> context.getString(R.string.ringer_mode_silent)
}

fun gestureActionSortKey(context: Context, action: GestureAction): String =
    PinyinHelper.sortKey(gestureActionLabelText(context, action))

@Composable
private fun gestureActionBaseLabel(action: GestureAction, settings: AppSettings? = null): String {
    val context = LocalContext.current
    val appRepository = rememberAppRepository()
    return when (action) {
    is GestureAction.MoveCursor -> stringResource(R.string.toggle_mode_label, stringResource(R.string.action_move_cursor), stringResource(com.slideindex.app.textediting.cursorMovementLabelRes(action.movement)))
    is GestureAction.LaunchApp -> {
        if (action.packageName.isBlank()) {
            stringResource(R.string.gesture_action_launch_app)
        } else {
            val appLabel = appRepository.ensureAppInfo(action.packageName)?.label
                ?: resolveAppDisplayName(LocalContext.current, action.packageName)
            stringResource(R.string.gesture_action_launch_app_named, appLabel)
        }
    }
    is GestureAction.LaunchShortcut -> {
        val label = launchShortcutDisplayLabel(action)
        if (label.isBlank()) {
            stringResource(R.string.gesture_action_launch_shortcut)
        } else {
            label
        }
    }
    is GestureAction.QuickLauncher -> {
        if (action.panelId.isBlank() || settings == null) {
            stringResource(R.string.gesture_action_quick_launcher)
        } else {
            stringResource(
                R.string.gesture_action_quick_launcher_named,
                quickLauncherPanelLabel(settings, action.panelId),
            )
        }
    }
    is GestureAction.WidgetPopupOverlay -> {
        if (action.panelId.isBlank() || settings == null) {
            stringResource(R.string.gesture_action_widget_popup_overlay)
        } else {
            stringResource(
                R.string.gesture_action_widget_popup_overlay_named,
                com.slideindex.app.ui.widgetPanelPageLabel(settings, action.panelId),
            )
        }
    }
    is GestureAction.FloatComponent -> {
        val spec = com.slideindex.app.widget.component.BuiltinComponentCatalog.find(action.componentType)
        if (spec != null) {
            stringResource(spec.titleRes)
        } else {
            val context = LocalContext.current
            resolveCustomWidgetLabel(context, action.componentType)
                ?: stringResource(R.string.gesture_action_float_component)
        }
    }
    is GestureAction.ExecuteShellCommand -> {
        if (action.command.isBlank()) {
            stringResource(R.string.gesture_action_execute_shell_command)
        } else {
            stringResource(
                R.string.gesture_action_execute_shell_command_named,
                gestureExecuteShellCommandPreview(action.command),
            )
        }
    }
    is GestureAction.SimulateKeyEvent -> {
        if (action.keyName.isBlank() || (action.keyCode == 82 && action.keyName == "KEYCODE_MENU")) {
            stringResource(R.string.gesture_action_simulate_key_event)
        } else {
            val name = if (action.keyName.isNotBlank()) action.keyName else com.slideindex.app.gesture.KeyEventPresets.getDisplayName(context, action.keyCode)
            stringResource(R.string.gesture_action_simulate_key_event_named, name)
        }
    }
    else -> when (action.type) {
        GestureActionType.FLOAT_COMPONENT -> stringResource(R.string.gesture_action_float_component)
        GestureActionType.COMPOSITE -> stringResource(R.string.gesture_action_composite)
        GestureActionType.COMPOSITE_REF -> compositeRefLabel(action)
        GestureActionType.RUN_MACRO -> stringResource(R.string.macro_action_run_macro)
        GestureActionType.PAGE_SCROLL -> stringResource(R.string.page_scroll_action_name)
        GestureActionType.NONE -> stringResource(R.string.gesture_action_none)
        GestureActionType.OPEN_INDEX -> stringResource(R.string.gesture_action_open_index)
        GestureActionType.QUICK_LAUNCHER -> stringResource(R.string.gesture_action_quick_launcher)
        GestureActionType.HONEYCOMB_LAUNCHER -> stringResource(R.string.gesture_action_honeycomb_launcher)
        GestureActionType.APP_RING_LAUNCHER -> stringResource(R.string.gesture_action_ring_launcher)
        GestureActionType.APP_CAROUSEL_SWITCHER -> stringResource(R.string.gesture_action_app_carousel_switcher)
        GestureActionType.FINGERTIP_RING -> stringResource(R.string.gesture_action_fingertip_ring)
        GestureActionType.HOLOGRAPHIC_LAUNCHER -> stringResource(R.string.gesture_action_holographic_launcher)
        GestureActionType.TASK_SWITCHER -> stringResource(R.string.gesture_action_task_switcher)
        GestureActionType.BACK -> stringResource(R.string.gesture_action_back)
        GestureActionType.HOME -> stringResource(R.string.gesture_action_home)
        GestureActionType.RECENTS -> stringResource(R.string.gesture_action_recents)
        GestureActionType.FLOAT_NAV -> stringResource(R.string.gesture_action_float_nav)
        GestureActionType.CLOSE_CURRENT_APP -> stringResource(R.string.gesture_action_close_current_app)
        GestureActionType.FORCE_STOP_CURRENT_APP -> stringResource(R.string.gesture_action_force_stop_current_app)
        GestureActionType.FREE_WINDOW_CURRENT_APP -> stringResource(R.string.gesture_action_free_window_current_app)
        GestureActionType.XIAOMI_MINI_WINDOW -> stringResource(R.string.gesture_action_xiaomi_mini_window)
        GestureActionType.LONG_SCREENSHOT -> stringResource(R.string.gesture_action_long_screenshot)
        GestureActionType.DELAY -> stringResource(R.string.gesture_action_delay)
        GestureActionType.CLICK_PASSTHROUGH -> stringResource(R.string.gesture_action_click_passthrough)
        GestureActionType.FLASHLIGHT -> stringResource(R.string.gesture_action_flashlight)
        GestureActionType.ADJUST_VOLUME -> stringResource(R.string.gesture_action_adjust_volume)
        GestureActionType.ADJUST_BRIGHTNESS -> stringResource(R.string.gesture_action_adjust_brightness)
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> stringResource(R.string.gesture_action_toggle_auto_brightness)
        GestureActionType.LAUNCH_ASSISTANT -> stringResource(R.string.gesture_action_launch_assistant)
        GestureActionType.CIRCLE_TO_SEARCH -> stringResource(R.string.gesture_action_circle_to_search)
        GestureActionType.VOICE_SEARCH -> stringResource(R.string.gesture_action_voice_search)
        GestureActionType.VOICE_ASSISTANT -> stringResource(R.string.gesture_action_voice_assistant)
        GestureActionType.TOGGLE_AUTO_ROTATE -> stringResource(R.string.gesture_action_toggle_auto_rotate)
        GestureActionType.FORCE_PORTRAIT -> stringResource(R.string.gesture_action_force_portrait)
        GestureActionType.FORCE_LANDSCAPE -> stringResource(R.string.gesture_action_force_landscape)
        GestureActionType.TOGGLE_MUTE -> stringResource(R.string.gesture_action_sound_mode)
        GestureActionType.RINGER_RING -> stringResource(R.string.ringer_mode_ring)
        GestureActionType.RINGER_VIBRATE -> stringResource(R.string.ringer_mode_vibrate)
        GestureActionType.RINGER_SILENT -> stringResource(R.string.ringer_mode_silent)
        GestureActionType.MEDIA_PLAY_PAUSE -> stringResource(R.string.gesture_action_media_play_pause)
        GestureActionType.MEDIA_PREVIOUS -> stringResource(R.string.gesture_action_media_previous)
        GestureActionType.MEDIA_NEXT -> stringResource(R.string.gesture_action_media_next)
        GestureActionType.MEDIA_MUTE -> stringResource(R.string.gesture_action_media_mute)
        GestureActionType.MUSIC_RECOGNITION -> stringResource(R.string.gesture_action_music_recognition)
        GestureActionType.AV_CONTROL_CENTER -> stringResource(R.string.gesture_action_av_control_center)
        GestureActionType.DUAL_RING_LAUNCHER -> stringResource(R.string.gesture_action_dual_ring_launcher)
        GestureActionType.MASTER_CLOAK -> stringResource(R.string.gesture_action_master_cloak)
        GestureActionType.PREVIOUS_APP -> stringResource(R.string.gesture_action_previous_app)
        GestureActionType.OPEN_NOTIFICATIONS -> stringResource(R.string.gesture_action_open_notifications)
        GestureActionType.READ_LATEST_MESSAGE -> stringResource(R.string.gesture_action_read_message)
        GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW ->
            stringResource(R.string.gesture_action_read_message_small_window)
        GestureActionType.CLEAR_NOTIFICATIONS -> stringResource(R.string.gesture_action_clear_notifications)
        GestureActionType.OPEN_QUICK_SETTINGS -> stringResource(R.string.gesture_action_open_quick_settings)
        GestureActionType.LOCK_SCREEN -> stringResource(R.string.gesture_action_lock_screen)
        GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> stringResource(R.string.gesture_action_lock_screen_and_silence_ring)
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> stringResource(R.string.gesture_action_lock_screen_and_mute_all)
        GestureActionType.SCREENSHOT -> stringResource(R.string.gesture_action_screenshot)
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> stringResource(R.string.gesture_action_fullscreen_screenshot_pick)
        GestureActionType.REGIONAL_SCREENSHOT_PICK -> stringResource(R.string.gesture_action_regional_screenshot_pick)
        GestureActionType.SEARCH_PANEL -> stringResource(R.string.gesture_action_search_panel)
        GestureActionType.FILE_BROWSER -> stringResource(R.string.file_browser_title)
        GestureActionType.OPEN_LINK -> stringResource(R.string.gesture_action_open_link)
        GestureActionType.VOLUME_PANEL -> stringResource(R.string.gesture_action_volume_panel)
        GestureActionType.VOLUME_UP -> stringResource(R.string.gesture_action_volume_up)
        GestureActionType.VOLUME_DOWN -> stringResource(R.string.gesture_action_volume_down)
        GestureActionType.SCREEN_TRANSLATE -> stringResource(R.string.gesture_action_screen_translate)
        GestureActionType.REMIND,
        GestureActionType.REMIND_1M,
        GestureActionType.REMIND_3M,
        GestureActionType.REMIND_5M,
        GestureActionType.REMIND_10M,
        GestureActionType.REMIND_15M,
        -> stringResource(R.string.gesture_action_remind)
        GestureActionType.UNIVERSAL_COPY -> stringResource(R.string.gesture_action_universal_copy)
        GestureActionType.SCREEN_SEARCH -> stringResource(R.string.gesture_action_screen_search)
        GestureActionType.SMART_SCREENSHOT -> stringResource(R.string.gesture_action_smart_screenshot)
        GestureActionType.FREEZER_PANEL -> stringResource(R.string.gesture_action_freezer_panel)
        GestureActionType.REFREEZE -> stringResource(R.string.gesture_action_refreeze)
        GestureActionType.POWER_MENU -> stringResource(R.string.gesture_action_power_menu)
        GestureActionType.KEEP_SCREEN_ON -> stringResource(R.string.gesture_action_keep_screen_on)
        GestureActionType.SNOOZE_OVERLAYS -> stringResource(R.string.gesture_action_snooze_overlays)
        GestureActionType.SCROLL_TO_TOP -> stringResource(R.string.gesture_action_scroll_to_top)
        GestureActionType.SCROLL_TO_BOTTOM -> stringResource(R.string.gesture_action_scroll_to_bottom)
        GestureActionType.SHELL_COMMAND_PANEL -> stringResource(R.string.gesture_action_shell_command_panel)
        GestureActionType.EXECUTE_SHELL_COMMAND -> stringResource(R.string.gesture_action_execute_shell_command)
        GestureActionType.QUICK_TOOLS_OVERLAY -> stringResource(R.string.gesture_action_quick_tools_overlay)
    GestureActionType.QUICK_MENU -> stringResource(R.string.gesture_action_quick_menu)
    GestureActionType.SCREEN_COLOR_PICKER -> stringResource(R.string.quick_menu_color_title)
        GestureActionType.TEXT_UNDO -> stringResource(R.string.action_text_undo)
        GestureActionType.TEXT_REDO -> stringResource(R.string.action_text_redo)
        GestureActionType.TEXT_COPY -> stringResource(R.string.action_text_copy)
        GestureActionType.TEXT_CUT -> stringResource(R.string.action_text_cut)
        GestureActionType.TEXT_SELECT_ALL -> stringResource(R.string.action_text_select_all)
        GestureActionType.TEXT_DELETE -> stringResource(R.string.action_text_delete)
        GestureActionType.TEXT_CLEAR_ALL -> stringResource(R.string.action_text_clear_all)
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> stringResource(R.string.action_text_clear_before_cursor)
        GestureActionType.SELECT_BEFORE_CURSOR -> stringResource(R.string.action_select_before_cursor)
        GestureActionType.SELECT_AFTER_CURSOR -> stringResource(R.string.action_select_after_cursor)
        GestureActionType.SELECT_WORD_AT_CURSOR -> stringResource(R.string.action_select_word_at_cursor)
        GestureActionType.EDIT_TOOLBAR -> stringResource(R.string.action_edit_toolbar)
        GestureActionType.MOVE_CURSOR -> stringResource(R.string.action_move_cursor)
        GestureActionType.INJECT_TEXT -> stringResource(R.string.gesture_action_inject_text)
        GestureActionType.WIDGET_POPUP_OVERLAY -> stringResource(R.string.gesture_action_widget_popup_overlay)
        GestureActionType.OPEN_STASH_PANEL -> stringResource(R.string.gesture_action_stash_panel)
        GestureActionType.PIN_COLLAGE -> stringResource(R.string.gesture_action_pin_collage)
        GestureActionType.QUICK_TODO -> stringResource(R.string.gesture_action_quick_todo)
        GestureActionType.TODO_SIDEBAR -> stringResource(R.string.gesture_action_todo_sidebar)
        GestureActionType.TODO_RECOGNIZE -> stringResource(R.string.gesture_action_todo_recognize)
    GestureActionType.VOICE_TODO -> stringResource(R.string.gesture_action_voice_todo)
        GestureActionType.OPEN_CLIPBOARD_PANEL -> stringResource(R.string.gesture_action_clipboard_panel)
        GestureActionType.OPEN_CLIPBOARD_FLOAT -> stringResource(R.string.gesture_action_clipboard_float)
        GestureActionType.CLIPBOARD_PICK -> stringResource(R.string.gesture_action_clipboard_pick)
        GestureActionType.CLIPBOARD_PASTE -> stringResource(R.string.gesture_action_clipboard_paste)
        GestureActionType.FLOATING_POINTER -> stringResource(R.string.gesture_action_floating_pointer)
        GestureActionType.SIMULATE_POINTER_SWIPE -> stringResource(R.string.gesture_action_pointer_swipe)
        GestureActionType.POINTER_GESTURE_RECORDER -> stringResource(R.string.gesture_action_pointer_gesture_recorder)
        GestureActionType.POINTER_REALTIME_GESTURE -> stringResource(R.string.gesture_action_pointer_realtime_gesture)
    GestureActionType.REALTIME_PINCH -> stringResource(R.string.gesture_action_pointer_pinch)
    GestureActionType.REALTIME_SCROLL -> stringResource(R.string.gesture_action_pointer_scroll)
    GestureActionType.MAGNIFIER -> stringResource(R.string.gesture_action_magnifier)
    GestureActionType.MOVE_SCREEN -> stringResource(R.string.gesture_action_move_screen)
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> stringResource(R.string.gesture_action_open_floating_pointer_radial_menu)
        GestureActionType.TOGGLE_DND -> stringResource(R.string.gesture_action_toggle_dnd)
        GestureActionType.TIMED_DND -> stringResource(R.string.gesture_action_timed_dnd)
        GestureActionType.SCREEN_RECORD -> stringResource(R.string.gesture_action_screen_record)
        GestureActionType.TOGGLE_WIFI -> stringResource(R.string.gesture_action_toggle_wifi)
        GestureActionType.TOGGLE_SHAKE_GESTURE -> stringResource(R.string.gesture_action_toggle_shake)
        GestureActionType.TOGGLE_FLOAT_BALL -> stringResource(R.string.gesture_action_toggle_float_ball)
        GestureActionType.TOGGLE_DOCK -> stringResource(R.string.gesture_action_toggle_dock)
        GestureActionType.TOGGLE_DOCK_ENABLED -> stringResource(R.string.gesture_action_toggle_dock_enabled)
        GestureActionType.DOCK_APP_DRAWER -> stringResource(R.string.gesture_action_dock_app_drawer)
        GestureActionType.TOGGLE_MULTI_TOUCH -> stringResource(R.string.gesture_action_toggle_multi_touch)
        GestureActionType.MOVE_FLOAT_BALL -> stringResource(R.string.gesture_action_move_float_ball)
        GestureActionType.TOGGLE_MOBILE_DATA -> stringResource(R.string.gesture_action_toggle_mobile_data)
        GestureActionType.TOGGLE_AIRPLANE -> stringResource(R.string.gesture_action_toggle_airplane)
        GestureActionType.TOGGLE_LOCATION -> stringResource(R.string.gesture_action_toggle_location)
        GestureActionType.TOGGLE_HOTSPOT -> stringResource(R.string.gesture_action_toggle_hotspot)
        GestureActionType.TOGGLE_SYNC -> stringResource(R.string.gesture_action_toggle_sync)
        GestureActionType.TOGGLE_DARK_MODE -> stringResource(R.string.gesture_action_toggle_dark_mode)
        GestureActionType.TOGGLE_NFC -> stringResource(R.string.gesture_action_toggle_nfc)
        GestureActionType.TOGGLE_BLUETOOTH -> stringResource(R.string.gesture_action_toggle_bluetooth)
        GestureActionType.SWITCH_INPUT_METHOD -> stringResource(R.string.gesture_action_switch_input_method)
        GestureActionType.CYCLE_INPUT_METHOD -> stringResource(R.string.gesture_action_cycle_input_method)
        GestureActionType.MICROPHONE_MENU -> stringResource(R.string.gesture_action_microphone_menu)
        GestureActionType.OPEN_INTERNET_PANEL -> stringResource(R.string.gesture_action_open_internet_panel)
        GestureActionType.OPEN_VOLUME_PANEL -> stringResource(R.string.gesture_action_open_volume_panel)
        GestureActionType.OPEN_VOLUME_SLIDER -> stringResource(R.string.gesture_action_open_volume_slider)
        GestureActionType.CURRENT_APP_INFO -> stringResource(R.string.gesture_action_current_app_info)
        GestureActionType.SCREEN_OFF_KEEP_AWAKE -> stringResource(R.string.gesture_action_screen_off_keep_awake)
        GestureActionType.TOUCH_BLOCK -> stringResource(R.string.gesture_action_touch_block)
        GestureActionType.SCREEN_CONTROL -> stringResource(R.string.gesture_action_screen_control)
        GestureActionType.SCREEN_DRAW -> stringResource(R.string.gesture_action_screen_draw)
        GestureActionType.GALLERY_IMAGE_EDIT -> stringResource(R.string.gesture_action_gallery_image_edit)
        GestureActionType.WECHAT_SCAN -> stringResource(R.string.gesture_action_wechat_scan)
        GestureActionType.WECHAT_PAY_CODE -> stringResource(R.string.gesture_action_wechat_pay_code)
        GestureActionType.ALIPAY_PAY_CODE -> stringResource(R.string.gesture_action_alipay_pay_code)
        GestureActionType.ALIPAY_SCAN -> stringResource(R.string.gesture_action_alipay_scan)
        GestureActionType.QR_SCAN -> stringResource(R.string.gesture_action_qr_scan)
        GestureActionType.QUICK_SHARE -> stringResource(R.string.gesture_action_quick_share)
        GestureActionType.SELECT_TO_SPEAK -> stringResource(R.string.gesture_action_select_to_speak)
        GestureActionType.PIN_TO_SCREEN -> stringResource(R.string.gesture_action_pin_to_screen)
        GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> stringResource(R.string.gesture_action_foreground_activity_inspector)
        GestureActionType.SIMULATE_KEY_EVENT -> stringResource(R.string.gesture_action_simulate_key_event)
        GestureActionType.CORNER_INNER_CANCEL -> stringResource(R.string.gesture_action_corner_inner_cancel)
        GestureActionType.CORNER_INNER_PIN_WHEEL -> stringResource(R.string.gesture_action_corner_inner_pin_wheel)
        GestureActionType.LAUNCH_APP -> stringResource(R.string.gesture_action_launch_app)
        GestureActionType.LAUNCH_SHORTCUT -> stringResource(R.string.gesture_action_launch_shortcut)
        GestureActionType.QUICK_WHEEL -> stringResource(R.string.gesture_action_quick_wheel)
        GestureActionType.SHAKE_MENU -> stringResource(R.string.shake_menu_title)
    }
    }
}

@Composable
fun gestureActionLabel(action: GestureAction, settings: AppSettings? = null): String {
    if (action is GestureAction.Delay) {
        return stringResource(R.string.composite_library_delay_value, action.durationMs)
    }
    val base = gestureActionBaseLabel(action, settings)
    val context = LocalContext.current
    val suffix = gestureActionModeLabelText(context, action) ?: return base
    return stringResource(R.string.toggle_mode_label, base, suffix)
}

@Composable
fun gestureActionSettingSubtitle(
    action: GestureAction,
    settings: AppSettings? = null,
): String {
    val context = LocalContext.current
    return when (action) {
        is GestureAction.FloatComponent -> {
        val spec = com.slideindex.app.widget.component.BuiltinComponentCatalog.find(action.componentType)
        if (spec != null) {
            stringResource(spec.titleRes)
        } else {
            resolveCustomWidgetLabel(context, action.componentType)
                ?: stringResource(R.string.gesture_action_float_component)
        }
    }
    is GestureAction.ExecuteShellCommand -> {
            if (action.command.isBlank()) {
                stringResource(R.string.gesture_action_execute_shell_command)
            } else {
                stringResource(
                    R.string.gesture_action_execute_shell_command_named,
                    gestureExecuteShellCommandPreview(action.command, maxLength = 28),
                )
            }
        }
        is GestureAction.SimulateKeyEvent -> {
            val name = if (action.keyName.isNotBlank()) action.keyName else com.slideindex.app.gesture.KeyEventPresets.getDisplayName(context, action.keyCode)
            stringResource(R.string.gesture_action_simulate_key_event_named, name)
        }
        // 快捷轮盘不再暴露"哪个轮盘 / 形态方案"：摘要里只要知道"这个动作是调用轮盘"。
        // 快速启动器要把**面板自定义名**带出来：动作里只存 panelId，名字只能靠 settings 现查，
        // 所以必须把 settings 透给 gestureActionLabel。钉住只是"额外标一句"，不能像以前那样
        // 把整句动作名顶掉——否则用户既看不出这是快速启动器，也看不出打开的是哪个面板。
        is GestureAction.QuickLauncher -> {
            val base = gestureActionLabel(action, settings)
            val pinLabel = when {
                !action.pinned -> null
                action.pinCurrentApp -> stringResource(R.string.quick_launcher_action_pin_subtitle_current_app)
                else -> stringResource(R.string.quick_launcher_action_pin_subtitle)
            }
            if (pinLabel == null) base else stringResource(R.string.toggle_mode_label, base, pinLabel)
        }
        else -> gestureActionLabel(action)
    }
}

@Composable
fun gestureActionDescription(action: GestureAction): String? = when (action.type) {
    GestureActionType.ADJUST_VOLUME -> stringResource(R.string.gesture_action_adjust_volume_desc)
    GestureActionType.ADJUST_BRIGHTNESS -> stringResource(R.string.gesture_action_adjust_brightness_desc)
    GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> stringResource(R.string.gesture_action_toggle_auto_brightness_desc)
    GestureActionType.SCROLL_TO_TOP -> stringResource(R.string.gesture_action_scroll_to_top_desc)
    GestureActionType.SCROLL_TO_BOTTOM -> stringResource(R.string.gesture_action_scroll_to_bottom_desc)
    GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> stringResource(R.string.gesture_action_fullscreen_screenshot_pick_desc)
    GestureActionType.REGIONAL_SCREENSHOT_PICK -> stringResource(R.string.gesture_action_regional_screenshot_pick_desc)
    GestureActionType.SEARCH_PANEL -> stringResource(R.string.gesture_action_search_panel_desc)
    GestureActionType.FILE_BROWSER -> stringResource(R.string.file_browser_entry_desc)
    GestureActionType.OPEN_LINK -> stringResource(R.string.gesture_action_open_link_desc)
    GestureActionType.VOLUME_PANEL -> stringResource(R.string.gesture_action_volume_panel_desc)
    GestureActionType.VOLUME_UP -> stringResource(R.string.gesture_action_volume_up_desc)
    GestureActionType.VOLUME_DOWN -> stringResource(R.string.gesture_action_volume_down_desc)
    GestureActionType.FORCE_STOP_CURRENT_APP -> stringResource(R.string.gesture_action_force_stop_current_app_desc)
    GestureActionType.SCREEN_TRANSLATE -> stringResource(R.string.gesture_action_screen_translate_desc)
    GestureActionType.UNIVERSAL_COPY -> stringResource(R.string.gesture_action_universal_copy_desc)
    GestureActionType.SCREEN_SEARCH -> stringResource(R.string.gesture_action_screen_search_desc)
    GestureActionType.SMART_SCREENSHOT -> stringResource(R.string.gesture_action_smart_screenshot_desc)
    GestureActionType.FREEZER_PANEL -> stringResource(R.string.gesture_action_freezer_panel_desc)
    GestureActionType.REFREEZE -> stringResource(R.string.gesture_action_refreeze_desc)
    GestureActionType.CLIPBOARD_PICK -> stringResource(R.string.gesture_action_clipboard_pick_desc)
    GestureActionType.CLIPBOARD_PASTE -> stringResource(R.string.gesture_action_clipboard_paste_desc)
    GestureActionType.SIMULATE_POINTER_SWIPE -> stringResource(R.string.gesture_action_pointer_swipe_desc)
    GestureActionType.POINTER_GESTURE_RECORDER -> stringResource(R.string.gesture_action_pointer_gesture_recorder_desc)
    GestureActionType.POINTER_REALTIME_GESTURE -> stringResource(R.string.gesture_action_pointer_realtime_gesture_desc)
    GestureActionType.REALTIME_PINCH -> stringResource(R.string.gesture_action_pointer_pinch_desc)
    GestureActionType.REALTIME_SCROLL -> stringResource(R.string.gesture_action_pointer_scroll_desc)
    GestureActionType.MAGNIFIER -> stringResource(R.string.gesture_action_magnifier_desc)
    GestureActionType.SELECT_TO_SPEAK -> stringResource(R.string.gesture_action_select_to_speak_desc)
    GestureActionType.MOVE_SCREEN -> stringResource(R.string.gesture_action_move_screen_desc)
    GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> stringResource(R.string.gesture_action_open_floating_pointer_radial_menu_desc)
    GestureActionType.TOGGLE_MUTE -> stringResource(R.string.gesture_action_sound_mode_desc)
    GestureActionType.TOGGLE_AIRPLANE -> stringResource(R.string.gesture_action_toggle_airplane_desc)
    GestureActionType.TOGGLE_LOCATION -> stringResource(R.string.gesture_action_toggle_location_desc)
    GestureActionType.TOGGLE_HOTSPOT -> stringResource(R.string.gesture_action_toggle_hotspot_desc)
    GestureActionType.TOGGLE_SYNC -> stringResource(R.string.gesture_action_toggle_sync_desc)
    GestureActionType.TOGGLE_DARK_MODE -> stringResource(R.string.gesture_action_toggle_dark_mode_desc)
    GestureActionType.TOGGLE_SHAKE_GESTURE -> stringResource(R.string.gesture_action_toggle_shake_desc)
    GestureActionType.TOGGLE_FLOAT_BALL -> stringResource(R.string.gesture_action_toggle_float_ball_desc)
    GestureActionType.TOGGLE_DOCK -> stringResource(R.string.gesture_action_toggle_dock_desc)
    GestureActionType.TOGGLE_DOCK_ENABLED -> stringResource(R.string.gesture_action_toggle_dock_enabled_desc)
    GestureActionType.DOCK_APP_DRAWER -> stringResource(R.string.gesture_action_dock_app_drawer_desc)
    GestureActionType.MOVE_FLOAT_BALL -> stringResource(R.string.gesture_action_move_float_ball_desc)
    GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> stringResource(R.string.gesture_action_lock_screen_and_silence_ring_desc)
    GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> stringResource(R.string.gesture_action_lock_screen_and_mute_all_desc)
    GestureActionType.OPEN_INTERNET_PANEL -> stringResource(R.string.gesture_action_open_internet_panel_desc)
    GestureActionType.OPEN_VOLUME_PANEL -> stringResource(R.string.gesture_action_open_volume_panel_desc)
    GestureActionType.OPEN_VOLUME_SLIDER -> stringResource(R.string.gesture_action_open_volume_slider_desc)
    GestureActionType.CURRENT_APP_INFO -> stringResource(R.string.gesture_action_current_app_info_desc)
    GestureActionType.SCREEN_OFF_KEEP_AWAKE -> stringResource(R.string.gesture_action_screen_off_keep_awake_desc)
    GestureActionType.TOUCH_BLOCK -> stringResource(R.string.gesture_action_touch_block_desc)
    GestureActionType.SCREEN_CONTROL -> stringResource(R.string.gesture_action_screen_control_desc)
    GestureActionType.SCREEN_DRAW -> stringResource(R.string.gesture_action_screen_draw_desc)
    GestureActionType.GALLERY_IMAGE_EDIT -> stringResource(R.string.gesture_action_gallery_image_edit_desc)
    GestureActionType.WECHAT_SCAN -> stringResource(R.string.gesture_action_wechat_scan_desc)
    GestureActionType.WECHAT_PAY_CODE -> stringResource(R.string.gesture_action_wechat_pay_code_desc)
    GestureActionType.ALIPAY_PAY_CODE -> stringResource(R.string.gesture_action_alipay_pay_code_desc)
    GestureActionType.ALIPAY_SCAN -> stringResource(R.string.gesture_action_alipay_scan_desc)
    GestureActionType.QR_SCAN -> stringResource(R.string.gesture_action_qr_scan_desc)
    GestureActionType.QUICK_SHARE -> stringResource(R.string.gesture_action_quick_share_desc)
    GestureActionType.PIN_TO_SCREEN -> stringResource(R.string.gesture_action_pin_to_screen_desc)
    GestureActionType.APP_CAROUSEL_SWITCHER -> stringResource(R.string.gesture_action_app_carousel_switcher_desc)
    GestureActionType.FINGERTIP_RING -> stringResource(R.string.gesture_action_fingertip_ring_desc)
    GestureActionType.SIMULATE_KEY_EVENT -> stringResource(R.string.gesture_action_simulate_key_event_desc)
    GestureActionType.CORNER_INNER_CANCEL -> stringResource(R.string.gesture_action_corner_inner_cancel_desc)
    GestureActionType.CORNER_INNER_PIN_WHEEL -> stringResource(R.string.gesture_action_corner_inner_pin_wheel_desc)
    GestureActionType.SNOOZE_OVERLAYS -> stringResource(R.string.gesture_action_snooze_overlays_desc)
    GestureActionType.TIMED_DND -> stringResource(R.string.gesture_action_timed_dnd_desc)
    GestureActionType.READ_LATEST_MESSAGE -> stringResource(R.string.gesture_action_read_message_desc)
    GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW ->
        stringResource(R.string.gesture_action_read_message_small_window_desc)
    GestureActionType.CLEAR_NOTIFICATIONS -> stringResource(R.string.gesture_action_clear_notifications_desc)
    GestureActionType.OPEN_INDEX -> stringResource(R.string.gesture_action_open_index_desc)
    GestureActionType.QUICK_LAUNCHER -> stringResource(R.string.gesture_action_quick_launcher_desc)
    GestureActionType.TASK_SWITCHER -> stringResource(R.string.gesture_action_task_switcher_desc)
    GestureActionType.BACK -> stringResource(R.string.gesture_action_back_desc)
    GestureActionType.HOME -> stringResource(R.string.gesture_action_home_desc)
    GestureActionType.RECENTS -> stringResource(R.string.gesture_action_recents_desc)
    GestureActionType.CLOSE_CURRENT_APP -> stringResource(R.string.gesture_action_close_current_app_desc)
    GestureActionType.FREE_WINDOW_CURRENT_APP ->
        stringResource(R.string.gesture_action_free_window_current_app_desc)
    GestureActionType.XIAOMI_MINI_WINDOW ->
        stringResource(R.string.gesture_action_xiaomi_mini_window_desc)
    GestureActionType.LONG_SCREENSHOT ->
        stringResource(R.string.gesture_action_long_screenshot_desc)
    GestureActionType.DELAY -> stringResource(R.string.gesture_action_delay_desc)
    GestureActionType.CLICK_PASSTHROUGH -> stringResource(R.string.gesture_action_click_passthrough_desc)
    GestureActionType.FLASHLIGHT -> stringResource(R.string.gesture_action_flashlight_desc)
    GestureActionType.LAUNCH_ASSISTANT -> stringResource(R.string.gesture_action_launch_assistant_desc)
    GestureActionType.CIRCLE_TO_SEARCH -> stringResource(R.string.gesture_action_circle_to_search_desc)
    GestureActionType.MEDIA_PLAY_PAUSE -> stringResource(R.string.gesture_action_media_play_pause_desc)
    GestureActionType.MEDIA_PREVIOUS -> stringResource(R.string.gesture_action_media_previous_desc)
    GestureActionType.MEDIA_NEXT -> stringResource(R.string.gesture_action_media_next_desc)
    GestureActionType.MEDIA_MUTE -> stringResource(R.string.gesture_action_media_mute_desc)
    GestureActionType.MUSIC_RECOGNITION -> stringResource(R.string.gesture_action_music_recognition_desc)
    GestureActionType.AV_CONTROL_CENTER -> stringResource(R.string.gesture_action_av_control_center_desc)
    GestureActionType.DUAL_RING_LAUNCHER -> stringResource(R.string.gesture_action_dual_ring_launcher_desc)
    GestureActionType.MASTER_CLOAK -> stringResource(R.string.gesture_action_master_cloak_desc)
    GestureActionType.PREVIOUS_APP -> stringResource(R.string.gesture_action_previous_app_desc)
    GestureActionType.OPEN_NOTIFICATIONS -> stringResource(R.string.gesture_action_open_notifications_desc)
    GestureActionType.OPEN_QUICK_SETTINGS -> stringResource(R.string.gesture_action_open_quick_settings_desc)
    GestureActionType.LOCK_SCREEN -> stringResource(R.string.gesture_action_lock_screen_desc)
    GestureActionType.SCREENSHOT -> stringResource(R.string.gesture_action_screenshot_desc)
    GestureActionType.POWER_MENU -> stringResource(R.string.gesture_action_power_menu_desc)
    GestureActionType.KEEP_SCREEN_ON -> stringResource(R.string.gesture_action_keep_screen_on_desc)
    GestureActionType.SHELL_COMMAND_PANEL -> stringResource(R.string.gesture_action_shell_command_panel_desc)
    GestureActionType.QUICK_TOOLS_OVERLAY -> stringResource(R.string.gesture_action_quick_tools_overlay_desc)
    GestureActionType.TOGGLE_DND -> stringResource(R.string.gesture_action_toggle_dnd_desc)
    GestureActionType.SCREEN_RECORD -> stringResource(R.string.gesture_action_screen_record_desc)
    GestureActionType.TOGGLE_WIFI -> stringResource(R.string.gesture_action_toggle_wifi_desc)
    GestureActionType.TOGGLE_MOBILE_DATA -> stringResource(R.string.gesture_action_toggle_mobile_data_desc)
    GestureActionType.SWITCH_INPUT_METHOD -> stringResource(R.string.gesture_action_switch_input_method_desc)
    GestureActionType.CYCLE_INPUT_METHOD -> stringResource(R.string.gesture_action_cycle_input_method_desc)
    GestureActionType.MICROPHONE_MENU -> stringResource(R.string.gesture_action_microphone_menu_desc)
    GestureActionType.WIDGET_POPUP_OVERLAY -> stringResource(R.string.gesture_action_widget_popup_overlay_desc)
    GestureActionType.FLOAT_COMPONENT -> stringResource(R.string.gesture_action_float_component_desc)
    GestureActionType.FLOATING_POINTER -> stringResource(R.string.gesture_action_floating_pointer_desc)
    GestureActionType.FLOAT_NAV -> stringResource(R.string.gesture_action_float_nav_desc)
    GestureActionType.OPEN_STASH_PANEL -> stringResource(R.string.gesture_action_open_stash_panel_desc)
    GestureActionType.PIN_COLLAGE -> stringResource(R.string.gesture_action_pin_collage_desc)
    GestureActionType.QUICK_TODO -> stringResource(R.string.gesture_action_quick_todo_desc)
    GestureActionType.TODO_SIDEBAR -> stringResource(R.string.gesture_action_todo_sidebar_desc)
    GestureActionType.TODO_RECOGNIZE -> stringResource(R.string.gesture_action_todo_recognize_desc)
    GestureActionType.VOICE_TODO -> stringResource(R.string.gesture_action_voice_todo_desc)
    GestureActionType.EXECUTE_SHELL_COMMAND -> stringResource(R.string.gesture_action_execute_shell_command_desc)
    GestureActionType.OPEN_CLIPBOARD_PANEL -> stringResource(R.string.gesture_action_open_clipboard_panel_desc)
    GestureActionType.HONEYCOMB_LAUNCHER -> stringResource(R.string.gesture_action_honeycomb_launcher_desc)
    GestureActionType.APP_RING_LAUNCHER -> stringResource(R.string.gesture_action_app_ring_launcher_desc)
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> stringResource(R.string.gesture_action_open_clipboard_float_desc)
    GestureActionType.HOLOGRAPHIC_LAUNCHER ->
        stringResource(R.string.gesture_action_holographic_launcher_desc)
    GestureActionType.REMIND -> stringResource(R.string.gesture_action_remind_desc)
    GestureActionType.VOICE_SEARCH -> stringResource(R.string.gesture_action_voice_search_desc)
    GestureActionType.VOICE_ASSISTANT -> stringResource(R.string.gesture_action_voice_assistant_desc)
    GestureActionType.TOGGLE_AUTO_ROTATE -> stringResource(R.string.gesture_action_toggle_auto_rotate_desc)
    GestureActionType.FORCE_PORTRAIT -> stringResource(R.string.gesture_action_force_portrait_desc)
    GestureActionType.FORCE_LANDSCAPE -> stringResource(R.string.gesture_action_force_landscape_desc)
    GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR ->
        stringResource(R.string.gesture_action_foreground_activity_inspector_desc)
    GestureActionType.QUICK_WHEEL -> stringResource(R.string.gesture_action_quick_wheel_desc)
    GestureActionType.QUICK_MENU -> stringResource(R.string.gesture_action_quick_menu_desc)
    GestureActionType.SCREEN_COLOR_PICKER -> stringResource(R.string.quick_menu_color_desc)
    GestureActionType.RUN_MACRO -> stringResource(R.string.gesture_action_run_macro_desc)
    GestureActionType.PAGE_SCROLL -> stringResource(R.string.gesture_action_page_scroll_desc)
    GestureActionType.SHAKE_MENU -> stringResource(R.string.gesture_action_shake_menu_desc)
    GestureActionType.TOGGLE_NFC -> stringResource(R.string.gesture_action_toggle_nfc_desc)
    GestureActionType.TOGGLE_BLUETOOTH -> stringResource(R.string.gesture_action_toggle_bluetooth_desc)
    GestureActionType.TOGGLE_MULTI_TOUCH -> stringResource(R.string.gesture_action_toggle_multi_touch_desc)
    else -> null
}

fun gestureActionMinSdk(action: GestureAction): Int? = when (action.type) {
    GestureActionType.POINTER_REALTIME_GESTURE -> 36
    GestureActionType.REALTIME_PINCH -> 36
    GestureActionType.REALTIME_SCROLL -> 36
    GestureActionType.MAGNIFIER -> 33
    else -> null
}

fun isGestureActionEnabledOnDevice(action: GestureAction): Boolean {
    val minSdk = gestureActionMinSdk(action) ?: return true
    return Build.VERSION.SDK_INT >= minSdk
}

@Composable
fun gestureActionRequirementHint(action: GestureAction): String? = when (action.type) {
    GestureActionType.POINTER_REALTIME_GESTURE -> stringResource(R.string.gesture_action_require_min_sdk_36)
    GestureActionType.REALTIME_PINCH -> stringResource(R.string.gesture_action_require_min_sdk_36)
    GestureActionType.REALTIME_SCROLL -> stringResource(R.string.gesture_action_require_min_sdk_36)
    GestureActionType.MAGNIFIER -> stringResource(R.string.gesture_action_require_min_sdk_33)
    GestureActionType.CIRCLE_TO_SEARCH -> stringResource(R.string.gesture_action_require_circle_to_search)
    else -> null
}

@Composable
fun gestureActionPermissionHint(
    action: GestureAction,
    context: Context,
    appCarouselListSource: com.slideindex.app.settings.AppCarouselListSource? = null,
): String? = gestureActionPermissionHintText(context, action, appCarouselListSource)

fun gestureActionPermissionHintText(
    context: Context,
    action: GestureAction,
    appCarouselListSource: com.slideindex.app.settings.AppCarouselListSource? = null,
): String? =
    when (action.type) {
        GestureActionType.APP_CAROUSEL_SWITCHER -> {
            if (appCarouselListSource == com.slideindex.app.settings.AppCarouselListSource.BACKGROUND_TASKS) {
                // 后台任务模式不读 UsageStats，要的是特权权限（Shizuku / root）。
                if (TaskManagerUtil.peekPrivilegedAccess()) return null
                context.getString(R.string.task_switcher_no_privileged_access)
            } else {
                if (PermissionHelper.hasUsageAccess(context)) return null
                context.getString(R.string.gesture_action_app_carousel_switcher_permission)
            }
        }
        GestureActionType.ADJUST_VOLUME -> {
            if (PermissionHelper.hasNotificationPolicyAccess(context)) return null
            context.getString(R.string.gesture_action_adjust_volume_permission)
        }
        GestureActionType.ADJUST_BRIGHTNESS,
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS,
        GestureActionType.TOGGLE_AUTO_ROTATE,
        GestureActionType.FORCE_PORTRAIT,
        GestureActionType.FORCE_LANDSCAPE,
        -> {
            if (PermissionHelper.canWriteSettings(context) || TaskManagerUtil.hasPermission()) return null
            context.getString(R.string.gesture_action_adjust_brightness_permission)
        }
        GestureActionType.TOGGLE_MUTE,
        GestureActionType.RINGER_RING,
        GestureActionType.RINGER_VIBRATE,
        GestureActionType.RINGER_SILENT,
        -> {
            if (PermissionHelper.hasNotificationPolicyAccess(context)) return null
            context.getString(R.string.gesture_action_toggle_mute_permission)
        }
        GestureActionType.LOCK_SCREEN_AND_SILENCE_RING,
        GestureActionType.LOCK_SCREEN_AND_MUTE_ALL,
        -> {
            if (PermissionHelper.hasNotificationPolicyAccess(context)) return null
            context.getString(R.string.gesture_action_toggle_mute_permission)
        }
        GestureActionType.TOGGLE_DND -> {
            if (PermissionHelper.hasNotificationPolicyAccess(context)) return null
            context.getString(R.string.gesture_action_toggle_mute_permission)
        }
        GestureActionType.TIMED_DND -> {
            when {
                !PermissionHelper.canDrawOverlays(context) ->
                    context.getString(R.string.gesture_action_remind_permission)
                !PermissionHelper.hasNotificationPolicyAccess(context) ->
                    context.getString(R.string.gesture_action_toggle_mute_permission)
                else -> null
            }
        }
        GestureActionType.TOGGLE_WIFI, GestureActionType.TOGGLE_MOBILE_DATA,
        GestureActionType.TOGGLE_AIRPLANE,
        GestureActionType.TOGGLE_LOCATION,
        GestureActionType.TOGGLE_HOTSPOT,
        GestureActionType.TOGGLE_NFC, GestureActionType.TOGGLE_BLUETOOTH,
        GestureActionType.TOGGLE_MULTI_TOUCH,
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.FORCE_STOP_CURRENT_APP,
        -> {
            if (TaskManagerUtil.hasPermission()) return null
            context.getString(PrivilegeUiStrings.shellActionPermissionRes())
        }
        GestureActionType.TOGGLE_DARK_MODE -> {
            if (com.slideindex.app.util.BrightnessControlHelper.hasDarkModeAccess(context)) return null
            context.getString(PrivilegeUiStrings.shellActionPermissionRes())
        }
        GestureActionType.FLASHLIGHT -> {
            if (PermissionHelper.hasCameraPermission(context)) {
                return null
            }
            context.getString(R.string.gesture_action_flashlight_permission)
        }
        GestureActionType.SCREEN_RECORD -> {
            if (PermissionHelper.canDrawOverlays(context)) return null
            context.getString(R.string.gesture_action_screen_record_permission)
        }
        GestureActionType.LOCK_SCREEN, GestureActionType.SCREENSHOT -> null
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_fullscreen_screenshot_pick_permission)
        }
        GestureActionType.REGIONAL_SCREENSHOT_PICK -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_regional_screenshot_pick_permission)
        }
        GestureActionType.SCROLL_TO_TOP, GestureActionType.SCROLL_TO_BOTTOM -> null
        GestureActionType.QUICK_TOOLS_OVERLAY -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_quick_tools_overlay_permission)
        }
        GestureActionType.QUICK_MENU -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_quick_menu_permission)
        }
        GestureActionType.SCREEN_COLOR_PICKER -> {
            // 取色 = 无障碍截图（冻结帧）+ 无障碍浮层宿主（面板），两者都挂在无障碍服务上。
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_quick_menu_permission)
        }
        GestureActionType.TEXT_UNDO,
        GestureActionType.TEXT_REDO,
        GestureActionType.TEXT_COPY,
        GestureActionType.TEXT_CUT,
        GestureActionType.TEXT_SELECT_ALL,
        GestureActionType.TEXT_DELETE,
        GestureActionType.TEXT_CLEAR_ALL,
        GestureActionType.TEXT_CLEAR_BEFORE_CURSOR,
        GestureActionType.SELECT_BEFORE_CURSOR,
        GestureActionType.SELECT_AFTER_CURSOR,
        GestureActionType.SELECT_WORD_AT_CURSOR,
        GestureActionType.EDIT_TOOLBAR,
        GestureActionType.MOVE_CURSOR,
        GestureActionType.INJECT_TEXT -> {
            // 注入 = 无障碍找聚焦输入框（粘贴）+ 无障碍浮层宿主（面板）。
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_quick_menu_permission)
        }
        GestureActionType.HOLOGRAPHIC_LAUNCHER -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_quick_tools_overlay_permission)
        }
        GestureActionType.WIDGET_POPUP_OVERLAY -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_widget_popup_overlay_permission)
        }
        GestureActionType.OPEN_STASH_PANEL -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_stash_panel_permission)
        }
        GestureActionType.PIN_COLLAGE -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context) &&
                PermissionHelper.canDrawOverlays(context)
            ) return null
            context.getString(R.string.gesture_action_quick_tools_overlay_permission)
        }
        GestureActionType.OPEN_CLIPBOARD_PANEL -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_clipboard_panel_permission)
        }
        GestureActionType.OPEN_CLIPBOARD_FLOAT -> {
            if (PermissionHelper.canDrawOverlays(context) &&
                PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)
            ) return null
            context.getString(R.string.gesture_action_clipboard_float_permission)
        }
        GestureActionType.CLIPBOARD_PICK -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_clipboard_pick_permission)
        }
        GestureActionType.CLIPBOARD_PASTE -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_clipboard_paste_permission)
        }
        GestureActionType.FLOATING_POINTER -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_floating_pointer_permission)
        }
        GestureActionType.FLOAT_NAV -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_float_nav_permission)
        }
        GestureActionType.SIMULATE_POINTER_SWIPE -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_pointer_swipe_permission)
        }
        GestureActionType.POINTER_GESTURE_RECORDER,
        GestureActionType.POINTER_REALTIME_GESTURE,
        GestureActionType.REALTIME_PINCH,
        GestureActionType.REALTIME_SCROLL,
        GestureActionType.MAGNIFIER,
        -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_pointer_gesture_record_permission)
        }
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_open_floating_pointer_radial_menu_permission)
        }
        GestureActionType.REMIND,
        GestureActionType.REMIND_1M,
        GestureActionType.REMIND_3M,
        GestureActionType.REMIND_5M,
        GestureActionType.REMIND_10M,
        GestureActionType.REMIND_15M,
        -> {
            if (PermissionHelper.canDrawOverlays(context)) return null
            context.getString(R.string.gesture_action_remind_permission)
        }
        GestureActionType.SCREEN_CONTROL -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_screen_control_permission)
        }
        GestureActionType.SCREEN_DRAW -> {
            if (PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) return null
            context.getString(R.string.gesture_action_screen_draw_permission)
        }
        // 通知三件套都依赖「通知使用权」：没开时列表里直接说明，点提示可跳到授权页。
        GestureActionType.READ_LATEST_MESSAGE,
        GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW,
        GestureActionType.CLEAR_NOTIFICATIONS,
        -> {
            if (PermissionHelper.hasNotificationAccess(context)) return null
            context.getString(R.string.gesture_action_notification_access_permission)
        }
        else -> null
    }

fun requestPermissionForAdjustAction(context: Context, action: GestureAction) {
    when (action) {
        GestureAction.TextUndo, GestureAction.TextRedo, GestureAction.TextCopy, GestureAction.TextCut,
        GestureAction.TextSelectAll, GestureAction.TextDelete,
        GestureAction.TextClearAll, GestureAction.TextClearBeforeCursor,
        GestureAction.SelectBeforeCursor, GestureAction.SelectAfterCursor,
        GestureAction.SelectWordAtCursor, GestureAction.EditToolbar, is GestureAction.MoveCursor -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.AppCarouselSwitcher ->
            PermissionHelper.requestUsageAccess(context)
        GestureAction.AdjustVolume, is GestureAction.ToggleMute, is GestureAction.ToggleDnd,
        GestureAction.TimedDnd,
        GestureAction.LockScreenAndSilenceRing, GestureAction.LockScreenAndMuteAll,
        ->
            PermissionHelper.requestNotificationPolicyAccess(context)
        GestureAction.AdjustBrightness(),
        is GestureAction.ToggleAutoBrightness,
        is GestureAction.ToggleAutoRotate,
        is GestureAction.ToggleDarkMode,
        GestureAction.ForcePortrait,
        GestureAction.ForceLandscape,
        ->
            PermissionHelper.requestWriteSettingsAccess(context)
        is GestureAction.Flashlight -> {
            // 已授权（含「仅在使用时允许」）时绝不跳转；仅缺失时请求，而不是把用户丢到应用信息页。
            com.slideindex.app.overlay.searchpanel.CameraPermissionTrampolineActivity.ensureGranted(context)
        }
        GestureAction.QuickToolsOverlay -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.QuickMenu -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ScreenControl, GestureAction.ScreenDraw -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.HolographicLauncher -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        is GestureAction.WidgetPopupOverlay -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        is GestureAction.FloatComponent -> {
            if (!PermissionHelper.canDrawOverlays(context)) {
                context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            }
        }
        GestureAction.StashPanel -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ClipboardPanel -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ClipboardFloat -> {
            if (!PermissionHelper.canDrawOverlays(context)) {
                context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            } else if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ClipboardPick -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ClipboardPaste -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.FloatingPointer -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        is GestureAction.SimulatePointerSwipe -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.PointerGestureRecorder,
        GestureAction.PointerRealtimeGesture,
        -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.OpenFloatingPointerRadialMenu -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.ScreenRecord -> {
            if (!PermissionHelper.canDrawOverlays(context)) {
                context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            }
        }
        GestureAction.FullscreenScreenshotPick -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.RegionalScreenshotPick -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.SearchPanel -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.FileBrowser -> {
            if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                context.startActivity(PermissionHelper.accessibilitySettingsIntent())
            }
        }
        GestureAction.Remind -> {
            if (!PermissionHelper.canDrawOverlays(context)) {
                context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            }
        }
        GestureAction.TimedDnd -> {
            when {
                !PermissionHelper.canDrawOverlays(context) ->
                    context.startActivity(PermissionHelper.overlaySettingsIntent(context))
                !PermissionHelper.hasNotificationPolicyAccess(context) ->
                    PermissionHelper.requestNotificationPolicyAccess(context)
            }
        }
        GestureAction.ReadLatestMessage,
        GestureAction.ReadLatestMessageInSmallWindow,
        GestureAction.ClearNotifications,
        -> {
            if (!PermissionHelper.hasNotificationAccess(context)) {
                MediaSessionHelper.openNotificationListenerSettings(context)
            }
        }
        else -> Unit
    }
}

private fun resolveCustomWidgetLabel(
    context: Context,
    componentType: String,
): String? {
    val id = com.slideindex.app.widget.component.BuiltinComponentCatalog
        .extractCustomWidgetId(componentType) ?: return null
    val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks
        .settingsSnapshot?.invoke(context) ?: return null
    return com.slideindex.app.settings.CustomWidgetCodec
        .findById(settings.customWidgetsJson, id)
        ?.name
        ?.takeIf { it.isNotBlank() }
}
