package com.slideindex.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeRight
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.RingerMode
import com.slideindex.app.gesture.ToggleCapable
import com.slideindex.app.gesture.ToggleMode
import com.slideindex.app.overlay.PanelSide

fun panelSideSwipeIcon(side: PanelSide, outlined: Boolean = false): ImageVector =
    if (outlined) panelSideSwipeOutlinedIcon(side) else when (side) {
        PanelSide.LEFT -> Icons.Default.SwipeLeft
        PanelSide.RIGHT -> Icons.Default.SwipeRight
        PanelSide.TOP -> Icons.Default.SwipeUp
        PanelSide.BOTTOM -> Icons.Default.SwipeDown
    }

fun gestureActionImageVector(action: GestureAction, outlined: Boolean = false): ImageVector {
    // 13 个系统开关动作在配置为「关闭」(ToggleMode.OFF) 时，统一在单源入口切到对应的 off 图标，
    // Compose 与全部 Canvas 启动器（快速启动器、边角轮盘、圆环、指尖环、悬浮指针轮盘等）一次生效。
    if (action is ToggleCapable && action.mode == ToggleMode.OFF) {
        ToggleSymbolIcons.vectorFor(action.type, isOn = false)?.let { return it }
    }
    return when (action) {
        is GestureAction.LaunchApp -> ThinActionIcons.Apps
        is GestureAction.LaunchShortcut -> ThinActionIcons.Shortcut
        is GestureAction.SimulatePointerSwipe ->
            if (outlined) {
                pointerSwipeDirectionOutlinedIcon(action.config.direction)
            } else {
                pointerSwipeDirectionThinIcon(action.config.direction)
            }
        is GestureAction.ExecuteShellCommand -> ThinActionIcons.Code
        is GestureAction.SimulateKeyEvent -> ThinActionIcons.Keyboard
        // 声音模式按配置的目标档位换图标：响铃=铃铛、振动=铃铛+波、静音=铃铛+斜杠。
        is GestureAction.ToggleMute -> when (action.ringerMode) {
            RingerMode.RING -> MaterialSymbolThinIcons.Notifications
            RingerMode.VIBRATE -> MaterialSymbolThinIcons.RingerVibrate
            RingerMode.SILENT -> MaterialSymbolThinIcons.NotificationsOff
            RingerMode.TOGGLE -> MaterialSymbolThinIcons.Notifications
        }
        is GestureAction.FloatComponent -> when (action.componentType) {
            "app_launcher" -> ThinActionIcons.Dialpad
            "hot_news" -> ThinActionIcons.HotNews
            "notification_center" -> MaterialSymbolThinIcons.Notifications
            "clipboard" -> TextEditingIcons.Clipboard
            "running_status" -> ThinActionIcons.RunningStatus
            "image_search" -> ThinActionIcons.ImageSearch
            "ai_translation" -> ThinActionIcons.Translate
            "photo_collage" -> ThinActionIcons.Collage
            "brightness_volume" -> BuiltinComponentActionIcons.BrightnessVolume
            "carrier_usage" -> BuiltinComponentActionIcons.CarrierUsage
            else -> if (outlined) {
                gestureActionTypeOutlinedIcon(action.type)
            } else {
                gestureActionTypeIcon(action.type)
            }
        }
        else ->
            if (outlined) {
                gestureActionTypeOutlinedIcon(action.type)
            } else {
                gestureActionTypeIcon(action.type)
            }
    }
}

fun pointerSwipeDirectionThinIcon(
    direction: com.slideindex.app.gesture.PointerSwipeDirection
): ImageVector = pointerSwipeDirectionOutlinedIcon(direction)

@Composable
fun gestureActionIcon(action: GestureAction, outlined: Boolean = false): ImageVector =
    gestureActionImageVector(action, outlined)

@Suppress("DEPRECATION")
fun gestureActionTypeIcon(type: GestureActionType): ImageVector = gestureActionTypeThinIcon(type)
