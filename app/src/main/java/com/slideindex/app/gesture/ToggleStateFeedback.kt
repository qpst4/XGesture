package com.slideindex.app.gesture

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayToastWindow
import com.slideindex.app.ui.ToggleSymbolIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 开关动作执行后在底部轻提示“当前实际状态”。
 *
 * 统一在 [ActionExecutor.execute] 返回后触发，避免每个分支各写一遍。只列出有可靠读取器的
 * 动作；读不到就什么都不弹，绝不凭 mode 猜结果。对异步（root）动作延迟后再读一次实际值。
 */
internal object ToggleStateFeedback {
    private val handler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class Feedback(
        val labelRes: Int,
        val reader: (Context) -> Boolean?,
    )

    fun afterExecute(context: Context, action: GestureAction) {
        val feedback = feedbackFor(action) ?: return
        val appContext = context.applicationContext
        val enabled = runCatching {
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(appContext)
                ?.settingsRepository?.readSnapshot()?.showToggleStateToast
        }.getOrNull() ?: true
        if (!enabled) return
        // Root 通道是异步的；等它落盘/广播后再读实际值。普通通道稍晚读也无害。
        handler.postDelayed({
            // 状态读取（含特权 binder / 网卡探测）必须离开主线程，否则特权读取在主线程上会直接返回未知。
            ioScope.launch {
                val state = runCatching { feedback.reader(appContext) }.getOrNull() ?: return@launch
                val icon = ToggleSymbolIcons.vectorFor(action.type, state)
                val tint = if (state) Color(0xFF34A853) else Color(0xFFFB8C00)
                OverlayToastWindow.show(
                    context = appContext,
                    message = appContext.getString(
                        if (state) R.string.toggle_state_feedback_on else R.string.toggle_state_feedback_off,
                        appContext.getString(feedback.labelRes),
                    ),
                    icon = icon,
                    iconTint = tint,
                )
            }
        }, 250L)
    }

    /** 供动作图标状态点读取；只返回能可靠读到的真实状态。 */
    fun readState(context: Context, action: GestureAction): Boolean? =
        runCatching { feedbackFor(action)?.reader?.invoke(context.applicationContext) }.getOrNull()

    private fun feedbackFor(action: GestureAction): Feedback? = when (action) {
            is GestureAction.Flashlight -> Feedback(R.string.gesture_action_flashlight) {
                com.slideindex.app.util.FlashlightHelper.isOn()
            }
            is GestureAction.ToggleWifi -> Feedback(R.string.gesture_action_toggle_wifi) {
                com.slideindex.app.util.QuickToolsHelper.readWifiEnabled(it)
            }
            is GestureAction.ToggleMobileData -> Feedback(R.string.gesture_action_toggle_mobile_data) {
                com.slideindex.app.util.QuickToolsHelper.readMobileDataEnabled(it)
            }
            is GestureAction.ToggleNfc -> Feedback(R.string.gesture_action_toggle_nfc) {
                com.slideindex.app.util.NfcToggleHelper.isEnabled(it)
            }
            is GestureAction.ToggleBluetooth -> Feedback(R.string.gesture_action_toggle_bluetooth) {
                com.slideindex.app.util.QuickToolsHelper.readBluetoothEnabled(it)
            }
            is GestureAction.ToggleSync -> Feedback(R.string.gesture_action_toggle_sync) {
                com.slideindex.app.util.QuickToolsHelper.readAutoSyncEnabled(it)
            }
            is GestureAction.ToggleDarkMode -> Feedback(R.string.gesture_action_toggle_dark_mode) {
                com.slideindex.app.util.BrightnessControlHelper.readDarkModeEnabled(it)
            }
            is GestureAction.ToggleAirplane -> Feedback(R.string.gesture_action_toggle_airplane) {
                com.slideindex.app.util.QuickToolsHelper.readAirplaneModeEnabled(it)
            }
            is GestureAction.ToggleLocation -> Feedback(R.string.gesture_action_toggle_location) {
                com.slideindex.app.util.QuickToolsHelper.readLocationEnabled(it)
            }
            is GestureAction.ToggleHotspot -> Feedback(R.string.gesture_action_toggle_hotspot) {
                com.slideindex.app.util.QuickToolsHelper.readHotspotEnabled()
            }
            is GestureAction.ToggleAutoBrightness -> Feedback(R.string.gesture_action_toggle_auto_brightness) {
                com.slideindex.app.util.BrightnessControlHelper.readAutoBrightnessEnabled(it)
            }
            is GestureAction.ToggleAutoRotate -> Feedback(R.string.gesture_action_toggle_auto_rotate) {
                com.slideindex.app.util.QuickToolsHelper.readAutoRotateEnabled(it)
            }
            is GestureAction.ToggleDnd -> Feedback(R.string.gesture_action_toggle_dnd) {
                com.slideindex.app.util.VolumeControlHelper.isDndEnabled(it)
            }
            is GestureAction.MediaMute -> Feedback(R.string.gesture_action_media_mute) {
                com.slideindex.app.util.SystemGestureActions.isMediaMuted(it)
            }
            is GestureAction.ToggleDockEnabled -> Feedback(R.string.gesture_action_toggle_dock_enabled) {
                com.slideindex.app.settings.DockSettingsStore.read(it).enabled
            }
            is GestureAction.ToggleShakeGesture -> Feedback(R.string.gesture_action_toggle_shake) {
                com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(it)
                    ?.settingsRepository?.readSnapshot()?.shakeGestureSettings?.enabled
            }
            is GestureAction.ToggleFloatBall -> Feedback(R.string.gesture_action_toggle_float_ball) {
                com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(it)
                    ?.settingsRepository?.readSnapshot()?.floatBallEnabled
            }
            is GestureAction.ToggleMultiTouch -> Feedback(R.string.gesture_action_toggle_multi_touch) {
                com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(it)
                    ?.multiTouchGestureSettingsStore?.state?.value?.enabled
            }
            else -> null
        }
}
