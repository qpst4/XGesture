package com.slideindex.app.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.PanelSide
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Cut
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Redo
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.icon.symbol.Widget
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

/** 粘贴动作：miuix 变量符号 Paste（wght=300 档），与其它 1.5 线宽动作图标统一。 */
private val MiuixPasteIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Paste.toImageVector(
        weight = SymbolWeights.Normal,
        defaultSize = 24.dp,
    )
}

private val MiuixCopyIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Copy.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
}

private val MiuixCutIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Cut.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
}

private val MiuixUndoIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Undo.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
}

private val MiuixRedoIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Redo.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
}

/** 小组件面板：Miuix Widget 符号（Normal 字重，与其它 Miuix 动作图标一致）。 */
val MiuixWidgetIcon: ImageVector by lazy {
    MiuixIcons.Symbol.Widget.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
}

fun panelSideSwipeOutlinedIcon(side: PanelSide): ImageVector = when (side) {
    PanelSide.LEFT -> ThinActionIcons.Back
    PanelSide.RIGHT -> ThinActionIcons.ArrowRight
    PanelSide.TOP -> ThinActionIcons.ArrowUp
    PanelSide.BOTTOM -> ThinActionIcons.ArrowDown
}

fun pointerSwipeDirectionOutlinedIcon(
    direction: com.slideindex.app.gesture.PointerSwipeDirection
): ImageVector = when (direction) {
    com.slideindex.app.gesture.PointerSwipeDirection.LEFT -> ThinActionIcons.Back
    com.slideindex.app.gesture.PointerSwipeDirection.RIGHT -> ThinActionIcons.ArrowRight
    com.slideindex.app.gesture.PointerSwipeDirection.UP -> ThinActionIcons.ArrowUp
    com.slideindex.app.gesture.PointerSwipeDirection.DOWN -> ThinActionIcons.ArrowDown
}

/** 动作图标（outlined / 浮窗 raster）统一走自绘 [ThinActionIcons]。 */
@Suppress("DEPRECATION")
fun gestureActionTypeOutlinedIcon(type: GestureActionType): ImageVector = when (type) {
    GestureActionType.TEXT_UNDO -> MiuixUndoIcon
    GestureActionType.TEXT_REDO -> MiuixRedoIcon
    GestureActionType.TEXT_COPY -> MiuixCopyIcon
    GestureActionType.TEXT_CUT -> MiuixCutIcon
    GestureActionType.TEXT_SELECT_ALL -> TextEditingIcons.SelectAll
    GestureActionType.SELECT_BEFORE_CURSOR -> TextEditingIcons.SelectBefore
    GestureActionType.SELECT_AFTER_CURSOR -> TextEditingIcons.SelectAfter
    GestureActionType.TEXT_DELETE -> TextEditingIcons.Delete
    GestureActionType.TEXT_CLEAR_ALL -> TextEditingIcons.ClearAll
    GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> TextEditingIcons.ClearBeforeCursor
    GestureActionType.SELECT_WORD_AT_CURSOR -> TextEditingIcons.Word
    GestureActionType.EDIT_TOOLBAR -> TextEditingIcons.Toolbar
    GestureActionType.MOVE_CURSOR -> TextEditingIcons.Cursor

    GestureActionType.NONE -> ThinActionIcons.Block
    GestureActionType.OPEN_INDEX -> ThinActionIcons.SortByAlpha
    GestureActionType.QUICK_LAUNCHER -> ThinActionIcons.QuickLauncher
    GestureActionType.HONEYCOMB_LAUNCHER -> ThinActionIcons.Hive
    GestureActionType.APP_RING_LAUNCHER -> ThinActionIcons.RingLauncher
    GestureActionType.FINGERTIP_RING -> ThinActionIcons.MenuOpen
    GestureActionType.APP_CAROUSEL_SWITCHER -> ThinActionIcons.AppCarouselSwitcher
    GestureActionType.HOLOGRAPHIC_LAUNCHER -> ThinActionIcons.Globe
    GestureActionType.TASK_SWITCHER -> ThinActionIcons.ViewCarousel
    GestureActionType.SHELL_COMMAND_PANEL -> ThinActionIcons.Code
    GestureActionType.EXECUTE_SHELL_COMMAND -> ThinActionIcons.PlayCircle
    GestureActionType.RUN_MACRO -> ThinActionIcons.PlayCircle
    GestureActionType.QUICK_TOOLS_OVERLAY -> MaterialSymbolThinIcons.Handyman
    GestureActionType.QUICK_MENU -> ThinActionIcons.QuickMenu
    GestureActionType.SHAKE_MENU -> ThinActionIcons.MenuOpen
    GestureActionType.WIDGET_POPUP_OVERLAY -> MiuixWidgetIcon
    GestureActionType.OPEN_STASH_PANEL -> ThinActionIcons.Inventory
    GestureActionType.OPEN_CLIPBOARD_PANEL -> TextEditingIcons.Clipboard
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> TextEditingIcons.Clipboard
    GestureActionType.CLIPBOARD_PICK -> TextEditingIcons.ClipboardType
    GestureActionType.CLIPBOARD_PASTE -> MiuixPasteIcon
    GestureActionType.QUICK_TODO -> ThinActionIcons.Inventory
    GestureActionType.TODO_SIDEBAR -> ThinActionIcons.Inventory
    GestureActionType.TODO_RECOGNIZE -> ThinActionIcons.Inventory
    GestureActionType.VOICE_TODO -> ThinActionIcons.VoiceAssistant
    GestureActionType.OPEN_CLIPBOARD_PANEL -> ThinActionIcons.ContentPaste
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> ThinActionIcons.ContentPaste
    GestureActionType.CLIPBOARD_PICK -> ThinActionIcons.TextFields
    GestureActionType.CLIPBOARD_PASTE -> ThinActionIcons.ContentPaste
    GestureActionType.FLOATING_POINTER -> ThinActionIcons.MyLocation
    GestureActionType.SIMULATE_POINTER_SWIPE -> ThinActionIcons.TouchApp
    GestureActionType.BACK -> ThinActionIcons.Back
    GestureActionType.HOME -> ThinActionIcons.Home
    GestureActionType.RECENTS -> ThinActionIcons.Recents
    GestureActionType.FLOAT_NAV -> ThinActionIcons.FloatNav
    GestureActionType.CLOSE_CURRENT_APP -> ThinActionIcons.Close
    GestureActionType.FORCE_STOP_CURRENT_APP -> ThinActionIcons.ForceStopApp
    GestureActionType.FREE_WINDOW_CURRENT_APP -> ThinActionIcons.FreeWindow
    GestureActionType.XIAOMI_MINI_WINDOW -> ThinActionIcons.FreeWindow
    GestureActionType.DELAY -> ThinActionIcons.PlayCircle
    GestureActionType.LONG_SCREENSHOT -> ThinActionIcons.LongScreenshot
    GestureActionType.CLICK_PASSTHROUGH -> MaterialSymbolThinIcons.TouchApp
    GestureActionType.FLASHLIGHT -> ThinActionIcons.Flashlight
    GestureActionType.ADJUST_VOLUME -> ThinActionIcons.VolumeUp
    GestureActionType.VOLUME_UP -> ThinActionIcons.VolumeIncrease
    GestureActionType.VOLUME_DOWN -> ThinActionIcons.VolumeDecrease
    GestureActionType.ADJUST_BRIGHTNESS -> ThinActionIcons.Brightness
    GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> MaterialSymbolThinIcons.BrightnessAuto
    GestureActionType.LAUNCH_ASSISTANT -> ThinActionIcons.Assistant
    GestureActionType.CIRCLE_TO_SEARCH -> CircleToSearchActionIcon.Glyph
    GestureActionType.VOICE_SEARCH -> ThinActionIcons.VoiceSearch
    GestureActionType.VOICE_ASSISTANT -> ThinActionIcons.VoiceAssistant
    GestureActionType.TOGGLE_AUTO_ROTATE -> MaterialSymbolThinIcons.MobileRotate
    GestureActionType.FORCE_PORTRAIT -> ThinActionIcons.ForcePortrait
    GestureActionType.FORCE_LANDSCAPE -> ThinActionIcons.ForceLandscape
    GestureActionType.TOGGLE_MUTE -> MaterialSymbolThinIcons.Notifications
    GestureActionType.RINGER_RING -> MaterialSymbolThinIcons.Notifications
    GestureActionType.RINGER_VIBRATE -> MaterialSymbolThinIcons.RingerVibrate
    GestureActionType.RINGER_SILENT -> MaterialSymbolThinIcons.NotificationsOff
    GestureActionType.MEDIA_PLAY_PAUSE -> ThinActionIcons.PlayPause
    GestureActionType.MEDIA_PREVIOUS -> ThinActionIcons.SkipPrevious
    GestureActionType.MEDIA_NEXT -> ThinActionIcons.SkipNext
    GestureActionType.MEDIA_MUTE -> ThinActionIcons.VolumeOff
    GestureActionType.MUSIC_RECOGNITION -> ThinActionIcons.MusicSearch
    GestureActionType.AV_CONTROL_CENTER -> MaterialSymbolThinIcons.Tune
    GestureActionType.DUAL_RING_LAUNCHER -> ThinActionIcons.RingLauncher
    GestureActionType.MASTER_CLOAK -> ThinActionIcons.VisibilityOff
    GestureActionType.PREVIOUS_APP -> ThinActionIcons.Restore
    GestureActionType.OPEN_NOTIFICATIONS -> ThinActionIcons.Notifications
    GestureActionType.READ_LATEST_MESSAGE -> ThinActionIcons.ChatBubble
    GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW -> ThinActionIcons.FreeWindow
    GestureActionType.CLEAR_NOTIFICATIONS -> ThinActionIcons.ClearNotifications
    GestureActionType.OPEN_QUICK_SETTINGS -> ThinActionIcons.QuickSettings
    GestureActionType.LOCK_SCREEN -> ThinActionIcons.Lock
    GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> ThinActionIcons.LockSilenceRing
    GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> ThinActionIcons.LockMuteAll
    GestureActionType.SCREENSHOT -> ActionGlyphIcons.Screenshot
    GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> ActionGlyphIcons.ScanType
    GestureActionType.REGIONAL_SCREENSHOT_PICK -> ThinActionIcons.ScreenshotRegion
    GestureActionType.SEARCH_PANEL -> ThinActionIcons.Search
    GestureActionType.FILE_BROWSER -> MaterialSymbolThinIcons.Folder
    GestureActionType.VOLUME_PANEL -> MaterialSymbolThinIcons.Tune
    GestureActionType.SCREEN_TRANSLATE -> ThinActionIcons.ScreenTranslate
    GestureActionType.SCREEN_SEARCH -> ActionGlyphIcons.SquareDashedSearch
    GestureActionType.REMIND,
    GestureActionType.REMIND_1M, GestureActionType.REMIND_3M, GestureActionType.REMIND_5M,
    GestureActionType.REMIND_10M, GestureActionType.REMIND_15M -> ThinActionIcons.Alarm
    GestureActionType.UNIVERSAL_COPY -> TextEditingIcons.ScanText
    GestureActionType.FREEZER_PANEL -> ThinActionIcons.Fridge
    GestureActionType.REFREEZE -> MaterialSymbolThinIcons.AcUnit
    GestureActionType.POWER_MENU -> ThinActionIcons.Power
    GestureActionType.KEEP_SCREEN_ON -> ThinActionIcons.KeepScreenOn
    GestureActionType.SCROLL_TO_TOP -> ThinActionIcons.ScrollToTop
    GestureActionType.SCROLL_TO_BOTTOM -> ThinActionIcons.ScrollToBottom
    GestureActionType.PAGE_SCROLL -> MaterialSymbolThinIcons.SwapVert
            GestureActionType.MAGNIFIER -> ActionFilledIcons.ZoomIn
            GestureActionType.MOVE_SCREEN -> ThinActionIcons.MyLocation
            GestureActionType.REALTIME_PINCH -> ActionFilledIcons.ZoomPinch
            GestureActionType.REALTIME_SCROLL -> ActionFilledIcons.ScrollAnyDirection
    GestureActionType.TOGGLE_DND -> ThinActionIcons.DoNotDisturb
    GestureActionType.TIMED_DND -> ThinActionIcons.DoNotDisturb
    GestureActionType.SCREEN_RECORD -> ThinActionIcons.ScreenRecord
    GestureActionType.TOGGLE_WIFI -> FilledActionIcons.Wifi
    GestureActionType.TOGGLE_SHAKE_GESTURE -> ThinActionIcons.Gesture
    GestureActionType.TOGGLE_FLOAT_BALL -> ThinActionIcons.FloatBall
    GestureActionType.TOGGLE_DOCK -> ThinActionIcons.ViewCarousel
    GestureActionType.TOGGLE_DOCK_ENABLED -> ThinActionIcons.ViewCarousel
    GestureActionType.DOCK_APP_DRAWER -> ThinActionIcons.AppsNineDots
    GestureActionType.TOGGLE_MULTI_TOUCH -> ThinActionIcons.Gesture
    GestureActionType.TOGGLE_MOBILE_DATA -> FilledActionIcons.MobileData
    GestureActionType.TOGGLE_AIRPLANE -> MaterialSymbolThinIcons.Flight
    GestureActionType.TOGGLE_LOCATION -> MaterialSymbolThinIcons.LocationOn
    GestureActionType.TOGGLE_HOTSPOT -> FilledActionIcons.WifiTethering
    GestureActionType.TOGGLE_SYNC -> MaterialSymbolThinIcons.Sync
    GestureActionType.TOGGLE_DARK_MODE -> MaterialSymbolThinIcons.DarkMode
    GestureActionType.TOGGLE_NFC -> MaterialSymbolThinIcons.Nfc
    GestureActionType.TOGGLE_BLUETOOTH -> MaterialSymbolThinIcons.Bluetooth
    GestureActionType.SWITCH_INPUT_METHOD -> ThinActionIcons.Keyboard
    GestureActionType.CYCLE_INPUT_METHOD -> ThinActionIcons.CycleKeyboard
    GestureActionType.MICROPHONE_MENU -> ThinActionIcons.Mic
    GestureActionType.OPEN_INTERNET_PANEL -> FilledActionIcons.InternetPanel
    GestureActionType.OPEN_VOLUME_PANEL -> ActionGlyphIcons.VolumeBars
    GestureActionType.OPEN_VOLUME_SLIDER -> ActionGlyphIcons.Volume
    GestureActionType.OPEN_LINK -> MaterialSymbolThinIcons.Link
    GestureActionType.CURRENT_APP_INFO -> ActionGlyphIcons.Info
    GestureActionType.SCREEN_OFF_KEEP_AWAKE -> ThinActionIcons.ScreenOffKeepAwake
    GestureActionType.TOUCH_BLOCK -> ThinActionIcons.TouchBlockOff
    GestureActionType.PIN_TO_SCREEN -> ThinActionIcons.Pin
    GestureActionType.PIN_COLLAGE -> ThinActionIcons.PinCollage
    GestureActionType.MOVE_FLOAT_BALL -> ThinActionIcons.Drag
    GestureActionType.SIMULATE_KEY_EVENT -> ThinActionIcons.Keyboard
    GestureActionType.POINTER_GESTURE_RECORDER -> ThinActionIcons.Gesture
    GestureActionType.POINTER_REALTIME_GESTURE -> ThinActionIcons.Gesture
            GestureActionType.REALTIME_PINCH -> ActionFilledIcons.ZoomPinch
            GestureActionType.REALTIME_SCROLL -> ActionFilledIcons.ScrollAnyDirection
            GestureActionType.MAGNIFIER -> ActionFilledIcons.ZoomIn
    GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> ThinActionIcons.MenuOpen
    GestureActionType.LAUNCH_APP -> ThinActionIcons.Apps
    GestureActionType.LAUNCH_SHORTCUT -> ThinActionIcons.Shortcut
    GestureActionType.CORNER_INNER_CANCEL -> ThinActionIcons.Close
    GestureActionType.CORNER_INNER_PIN_WHEEL -> ThinActionIcons.Block
    GestureActionType.SNOOZE_OVERLAYS -> ThinActionIcons.VisibilityOff
    GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> ActionGlyphIcons.SearchInfo
    GestureActionType.SMART_SCREENSHOT -> ActionGlyphIcons.SmartScreenshot
    GestureActionType.SCREEN_DRAW -> ThinActionIcons.PenTablet
    GestureActionType.GALLERY_IMAGE_EDIT -> MaterialSymbolThinIcons.PhotoLibrary
    GestureActionType.SCREEN_CONTROL -> ThinActionIcons.Touchpad
    GestureActionType.WECHAT_SCAN -> PayQrActionIcons.WechatScan
    GestureActionType.WECHAT_PAY_CODE -> PayQrActionIcons.WechatPayCode
    GestureActionType.ALIPAY_PAY_CODE -> PayQrActionIcons.AlipayPayCode
    GestureActionType.ALIPAY_SCAN -> PayQrActionIcons.AlipayScan
    GestureActionType.QR_SCAN -> MaterialSymbolThinIcons.QrCodeScanner
    GestureActionType.QUICK_SHARE -> QuickShareActionIcon.Glyph
    GestureActionType.SELECT_TO_SPEAK -> ThinActionIcons.SelectToSpeak
    GestureActionType.QUICK_WHEEL -> ThinActionIcons.QuickWheel
    GestureActionType.FLOAT_COMPONENT -> ThinActionIcons.Inventory
    GestureActionType.SCREEN_COLOR_PICKER -> MaterialSymbolThinIcons.Colorize
    GestureActionType.INJECT_TEXT -> ActionGlyphIcons.TextPlus
    GestureActionType.COMPOSITE, GestureActionType.COMPOSITE_REF -> ThinActionIcons.Composite
}

@Suppress("DEPRECATION")
fun gestureActionTypeThinIcon(type: GestureActionType): ImageVector = when (type) {
    GestureActionType.TEXT_UNDO -> MiuixUndoIcon
    GestureActionType.TEXT_REDO -> MiuixRedoIcon
    GestureActionType.TEXT_COPY -> MiuixCopyIcon
    GestureActionType.TEXT_CUT -> MiuixCutIcon
    GestureActionType.TEXT_SELECT_ALL -> TextEditingIcons.SelectAll
    GestureActionType.SELECT_BEFORE_CURSOR -> TextEditingIcons.SelectBefore
    GestureActionType.SELECT_AFTER_CURSOR -> TextEditingIcons.SelectAfter
    GestureActionType.TEXT_DELETE -> TextEditingIcons.Delete
    GestureActionType.TEXT_CLEAR_ALL -> TextEditingIcons.ClearAll
    GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> TextEditingIcons.ClearBeforeCursor
    GestureActionType.SELECT_WORD_AT_CURSOR -> TextEditingIcons.Word
    GestureActionType.EDIT_TOOLBAR -> TextEditingIcons.Toolbar
    GestureActionType.MOVE_CURSOR -> TextEditingIcons.Cursor

    GestureActionType.NONE -> ThinActionIcons.Block
    GestureActionType.OPEN_INDEX -> ThinActionIcons.SortByAlpha
    GestureActionType.QUICK_LAUNCHER -> ThinActionIcons.QuickLauncher
    GestureActionType.HONEYCOMB_LAUNCHER -> ThinActionIcons.Hive
    GestureActionType.APP_RING_LAUNCHER -> ThinActionIcons.RingLauncher
    GestureActionType.FINGERTIP_RING -> ThinActionIcons.MenuOpen
    GestureActionType.APP_CAROUSEL_SWITCHER -> ThinActionIcons.AppCarouselSwitcher
    GestureActionType.HOLOGRAPHIC_LAUNCHER -> ThinActionIcons.Globe
    GestureActionType.TASK_SWITCHER -> ThinActionIcons.ViewCarousel
    GestureActionType.SHELL_COMMAND_PANEL -> ThinActionIcons.Code
    GestureActionType.EXECUTE_SHELL_COMMAND -> ThinActionIcons.Code
    GestureActionType.RUN_MACRO -> ThinActionIcons.PlayCircle
    GestureActionType.QUICK_TOOLS_OVERLAY -> MaterialSymbolThinIcons.Handyman
    GestureActionType.QUICK_MENU -> ThinActionIcons.QuickMenu
    GestureActionType.SHAKE_MENU -> ThinActionIcons.MenuOpen
    GestureActionType.WIDGET_POPUP_OVERLAY -> MiuixWidgetIcon
    GestureActionType.OPEN_STASH_PANEL -> ThinActionIcons.Inventory
    GestureActionType.OPEN_CLIPBOARD_PANEL -> TextEditingIcons.Clipboard
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> TextEditingIcons.Clipboard
    GestureActionType.CLIPBOARD_PICK -> TextEditingIcons.ClipboardType
    GestureActionType.CLIPBOARD_PASTE -> MiuixPasteIcon
    GestureActionType.QUICK_TODO -> ThinActionIcons.Inventory
    GestureActionType.TODO_SIDEBAR -> ThinActionIcons.Inventory
    GestureActionType.TODO_RECOGNIZE -> ThinActionIcons.Inventory
    GestureActionType.VOICE_TODO -> ThinActionIcons.VoiceAssistant
    GestureActionType.OPEN_CLIPBOARD_PANEL -> ThinActionIcons.ContentPaste
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> ThinActionIcons.ContentPaste
    GestureActionType.CLIPBOARD_PICK -> ThinActionIcons.TextFields
    GestureActionType.CLIPBOARD_PASTE -> ThinActionIcons.ContentPaste
    GestureActionType.FLOATING_POINTER -> ThinActionIcons.MyLocation
    GestureActionType.SIMULATE_POINTER_SWIPE -> ThinActionIcons.TouchApp
    GestureActionType.BACK -> ThinActionIcons.Back
    GestureActionType.HOME -> ThinActionIcons.Home
    GestureActionType.RECENTS -> ThinActionIcons.Recents
    GestureActionType.FLOAT_NAV -> ThinActionIcons.FloatNav
    GestureActionType.CLOSE_CURRENT_APP -> ThinActionIcons.Close
    GestureActionType.FORCE_STOP_CURRENT_APP -> ThinActionIcons.ForceStopApp
    GestureActionType.FREE_WINDOW_CURRENT_APP -> ThinActionIcons.FreeWindow
    GestureActionType.XIAOMI_MINI_WINDOW -> ThinActionIcons.FreeWindow
    GestureActionType.DELAY -> ThinActionIcons.PlayCircle
    GestureActionType.LONG_SCREENSHOT -> ThinActionIcons.LongScreenshot
    GestureActionType.CLICK_PASSTHROUGH -> MaterialSymbolThinIcons.TouchApp
    GestureActionType.FLASHLIGHT -> ThinActionIcons.Flashlight
    GestureActionType.ADJUST_VOLUME -> ThinActionIcons.VolumeUp
    GestureActionType.VOLUME_UP -> ThinActionIcons.VolumeIncrease
    GestureActionType.VOLUME_DOWN -> ThinActionIcons.VolumeDecrease
    GestureActionType.ADJUST_BRIGHTNESS -> ThinActionIcons.Brightness
    GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> MaterialSymbolThinIcons.BrightnessAuto
    GestureActionType.LAUNCH_ASSISTANT -> ThinActionIcons.Assistant
    GestureActionType.CIRCLE_TO_SEARCH -> CircleToSearchActionIcon.Glyph
    GestureActionType.VOICE_SEARCH -> ThinActionIcons.VoiceSearch
    GestureActionType.VOICE_ASSISTANT -> ThinActionIcons.VoiceAssistant
    GestureActionType.TOGGLE_AUTO_ROTATE -> MaterialSymbolThinIcons.MobileRotate
    GestureActionType.FORCE_PORTRAIT -> ThinActionIcons.ForcePortrait
    GestureActionType.FORCE_LANDSCAPE -> ThinActionIcons.ForceLandscape
    GestureActionType.TOGGLE_MUTE -> MaterialSymbolThinIcons.Notifications
    GestureActionType.RINGER_RING -> MaterialSymbolThinIcons.Notifications
    GestureActionType.RINGER_VIBRATE -> MaterialSymbolThinIcons.RingerVibrate
    GestureActionType.RINGER_SILENT -> MaterialSymbolThinIcons.NotificationsOff
    GestureActionType.MEDIA_PLAY_PAUSE -> ThinActionIcons.PlayPause
    GestureActionType.MEDIA_PREVIOUS -> ThinActionIcons.SkipPrevious
    GestureActionType.MEDIA_NEXT -> ThinActionIcons.SkipNext
    GestureActionType.MEDIA_MUTE -> ThinActionIcons.VolumeOff
    GestureActionType.MUSIC_RECOGNITION -> ThinActionIcons.MusicSearch
    GestureActionType.AV_CONTROL_CENTER -> MaterialSymbolThinIcons.Tune
    GestureActionType.DUAL_RING_LAUNCHER -> ThinActionIcons.RingLauncher
    GestureActionType.MASTER_CLOAK -> ThinActionIcons.VisibilityOff
    GestureActionType.PREVIOUS_APP -> ThinActionIcons.Restore
    GestureActionType.OPEN_NOTIFICATIONS -> ThinActionIcons.Notifications
    GestureActionType.READ_LATEST_MESSAGE -> ThinActionIcons.ChatBubble
    GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW -> ThinActionIcons.FreeWindow
    GestureActionType.CLEAR_NOTIFICATIONS -> ThinActionIcons.ClearNotifications
    GestureActionType.OPEN_QUICK_SETTINGS -> ThinActionIcons.QuickSettings
    GestureActionType.LOCK_SCREEN -> ThinActionIcons.Lock
    GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> ThinActionIcons.LockSilenceRing
    GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> ThinActionIcons.LockMuteAll
    GestureActionType.SCREENSHOT -> ActionGlyphIcons.Screenshot
    GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> ActionGlyphIcons.ScanType
    GestureActionType.REGIONAL_SCREENSHOT_PICK -> ThinActionIcons.ScreenshotRegion
    GestureActionType.SEARCH_PANEL -> ThinActionIcons.Search
    GestureActionType.FILE_BROWSER -> MaterialSymbolThinIcons.Folder
    GestureActionType.VOLUME_PANEL -> MaterialSymbolThinIcons.Tune
    GestureActionType.SCREEN_TRANSLATE -> ThinActionIcons.ScreenTranslate
    GestureActionType.SCREEN_SEARCH -> ActionGlyphIcons.SquareDashedSearch
    GestureActionType.REMIND,
    GestureActionType.REMIND_1M, GestureActionType.REMIND_3M, GestureActionType.REMIND_5M,
    GestureActionType.REMIND_10M, GestureActionType.REMIND_15M -> ThinActionIcons.Alarm
    GestureActionType.UNIVERSAL_COPY -> TextEditingIcons.ScanText
    GestureActionType.FREEZER_PANEL -> ThinActionIcons.Fridge
    GestureActionType.REFREEZE -> MaterialSymbolThinIcons.AcUnit
    GestureActionType.POWER_MENU -> ThinActionIcons.Power
    GestureActionType.KEEP_SCREEN_ON -> ThinActionIcons.KeepScreenOn
    GestureActionType.SCROLL_TO_TOP -> ThinActionIcons.ScrollToTop
    GestureActionType.SCROLL_TO_BOTTOM -> ThinActionIcons.ScrollToBottom
    GestureActionType.PAGE_SCROLL -> MaterialSymbolThinIcons.SwapVert
            GestureActionType.MAGNIFIER -> ActionFilledIcons.ZoomIn
            GestureActionType.MOVE_SCREEN -> ThinActionIcons.MyLocation
            GestureActionType.REALTIME_PINCH -> ActionFilledIcons.ZoomPinch
            GestureActionType.REALTIME_SCROLL -> ActionFilledIcons.ScrollAnyDirection
    GestureActionType.TOGGLE_DND -> ThinActionIcons.DoNotDisturb
    GestureActionType.TIMED_DND -> ThinActionIcons.DoNotDisturb
    GestureActionType.SCREEN_RECORD -> ThinActionIcons.ScreenRecord
    GestureActionType.TOGGLE_WIFI -> FilledActionIcons.Wifi
    GestureActionType.TOGGLE_SHAKE_GESTURE -> ThinActionIcons.Gesture
    GestureActionType.TOGGLE_FLOAT_BALL -> ThinActionIcons.FloatBall
    GestureActionType.TOGGLE_DOCK -> ThinActionIcons.ViewCarousel
    GestureActionType.TOGGLE_DOCK_ENABLED -> ThinActionIcons.ViewCarousel
    GestureActionType.DOCK_APP_DRAWER -> ThinActionIcons.AppsNineDots
    GestureActionType.TOGGLE_MULTI_TOUCH -> ThinActionIcons.Gesture
    GestureActionType.TOGGLE_MOBILE_DATA -> FilledActionIcons.MobileData
    GestureActionType.TOGGLE_AIRPLANE -> MaterialSymbolThinIcons.Flight
    GestureActionType.TOGGLE_LOCATION -> MaterialSymbolThinIcons.LocationOn
    GestureActionType.TOGGLE_HOTSPOT -> FilledActionIcons.WifiTethering
    GestureActionType.TOGGLE_SYNC -> MaterialSymbolThinIcons.Sync
    GestureActionType.TOGGLE_DARK_MODE -> MaterialSymbolThinIcons.DarkMode
    GestureActionType.TOGGLE_NFC -> MaterialSymbolThinIcons.Nfc
    GestureActionType.TOGGLE_BLUETOOTH -> MaterialSymbolThinIcons.Bluetooth
    GestureActionType.SWITCH_INPUT_METHOD -> ThinActionIcons.Keyboard
    GestureActionType.CYCLE_INPUT_METHOD -> ThinActionIcons.CycleKeyboard
    GestureActionType.MICROPHONE_MENU -> ThinActionIcons.Mic
    GestureActionType.OPEN_INTERNET_PANEL -> FilledActionIcons.InternetPanel
    GestureActionType.OPEN_VOLUME_PANEL -> ActionGlyphIcons.VolumeBars
    GestureActionType.OPEN_VOLUME_SLIDER -> ActionGlyphIcons.Volume
    GestureActionType.OPEN_LINK -> MaterialSymbolThinIcons.Link
    GestureActionType.CURRENT_APP_INFO -> ActionGlyphIcons.Info
    GestureActionType.SCREEN_OFF_KEEP_AWAKE -> ThinActionIcons.ScreenOffKeepAwake
    GestureActionType.TOUCH_BLOCK -> ThinActionIcons.TouchBlockOff
    GestureActionType.PIN_TO_SCREEN -> ThinActionIcons.Pin
    GestureActionType.PIN_COLLAGE -> ThinActionIcons.PinCollage
    GestureActionType.MOVE_FLOAT_BALL -> ThinActionIcons.Drag
    GestureActionType.SIMULATE_KEY_EVENT -> ThinActionIcons.Keyboard
    GestureActionType.POINTER_GESTURE_RECORDER -> ThinActionIcons.Gesture
    GestureActionType.POINTER_REALTIME_GESTURE -> ThinActionIcons.Gesture
            GestureActionType.REALTIME_PINCH -> ActionFilledIcons.ZoomPinch
            GestureActionType.REALTIME_SCROLL -> ActionFilledIcons.ScrollAnyDirection
            GestureActionType.MAGNIFIER -> ActionFilledIcons.ZoomIn
    GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> ThinActionIcons.MenuOpen
    GestureActionType.LAUNCH_APP -> ThinActionIcons.Apps
    GestureActionType.LAUNCH_SHORTCUT -> ThinActionIcons.Shortcut
    GestureActionType.CORNER_INNER_CANCEL -> ThinActionIcons.Close
    GestureActionType.CORNER_INNER_PIN_WHEEL -> ThinActionIcons.Block
    GestureActionType.SNOOZE_OVERLAYS -> ThinActionIcons.VisibilityOff
    GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> ActionGlyphIcons.SearchInfo
    GestureActionType.SMART_SCREENSHOT -> ActionGlyphIcons.SmartScreenshot
    GestureActionType.SCREEN_DRAW -> ThinActionIcons.PenTablet
    GestureActionType.GALLERY_IMAGE_EDIT -> MaterialSymbolThinIcons.PhotoLibrary
    GestureActionType.SCREEN_CONTROL -> ThinActionIcons.Touchpad
    GestureActionType.WECHAT_SCAN -> PayQrActionIcons.WechatScan
    GestureActionType.WECHAT_PAY_CODE -> PayQrActionIcons.WechatPayCode
    GestureActionType.ALIPAY_PAY_CODE -> PayQrActionIcons.AlipayPayCode
    GestureActionType.ALIPAY_SCAN -> PayQrActionIcons.AlipayScan
    GestureActionType.QR_SCAN -> MaterialSymbolThinIcons.QrCodeScanner
    GestureActionType.QUICK_SHARE -> QuickShareActionIcon.Glyph
    GestureActionType.SELECT_TO_SPEAK -> ThinActionIcons.SelectToSpeak
    GestureActionType.QUICK_WHEEL -> ThinActionIcons.QuickWheel
    GestureActionType.FLOAT_COMPONENT -> ThinActionIcons.Inventory
    GestureActionType.SCREEN_COLOR_PICKER -> MaterialSymbolThinIcons.Colorize
    GestureActionType.INJECT_TEXT -> ActionGlyphIcons.TextPlus
    GestureActionType.COMPOSITE, GestureActionType.COMPOSITE_REF -> ThinActionIcons.Composite
}
