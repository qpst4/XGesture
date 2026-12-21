package com.slideindex.app.overlay

import android.bluetooth.BluetoothManager
import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.location.LocationManager
import android.app.NotificationManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color as ComposeColor
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.util.FlashlightHelper
import kotlin.math.max

/**
 * 供 Canvas 启动器与 Dock 读取的开关状态。
 *
 * 读不到就返回 null（不画点），不根据 mode 猜状态。这里用公开 Android API 读取系统开关；
 * App 自己的设置开关直接从已绑定的全量设置快照读。
 */
object ToggleActionState {
    fun read(context: Context, action: GestureAction): Boolean? {
        val appContext = context.applicationContext
        val settings = PanelRuntimeHooks.settingsSnapshot?.invoke(appContext)
        return runCatching {
            when (action) {
                is GestureAction.Flashlight -> FlashlightHelper.isOn()
                is GestureAction.ToggleWifi ->
                    Settings.Global.getInt(appContext.contentResolver, "wifi_on", -1)
                        .takeIf { it == 0 || it == 1 }?.let { it == 1 }
                        ?: appContext.getSystemService(Context.WIFI_SERVICE)
                            ?.let { it as? WifiManager }
                            ?.isWifiEnabled
                is GestureAction.ToggleMobileData ->
                    Settings.Global.getInt(appContext.contentResolver, "mobile_data", -1)
                        .takeIf { it == 0 || it == 1 }?.let { it == 1 }
                is GestureAction.ToggleBluetooth ->
                    appContext.getSystemService(Context.BLUETOOTH_SERVICE)
                        ?.let { it as? BluetoothManager }
                        ?.adapter
                        ?.isEnabled
                is GestureAction.ToggleAutoRotate ->
                    Settings.System.getInt(appContext.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                is GestureAction.ToggleAirplane ->
                    Settings.Global.getInt(appContext.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
                is GestureAction.ToggleAutoBrightness ->
                    Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                is GestureAction.ToggleLocation -> {
                    val location = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) location?.isLocationEnabled else null
                }
                is GestureAction.ToggleDarkMode ->
                    (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                is GestureAction.ToggleSync ->
                    ContentResolver.getMasterSyncAutomatically()
                is GestureAction.ToggleDnd -> {
                    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    val filter = nm?.currentInterruptionFilter ?: return@runCatching null
                    filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                        filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                }
                is GestureAction.ToggleNfc -> NfcAdapter.getDefaultAdapter(appContext)?.isEnabled
                is GestureAction.ToggleShakeGesture -> settings?.shakeGestureSettings?.enabled
                is GestureAction.ToggleFloatBall -> settings?.floatBallEnabled
                // 全局触控设置有自己的 DataStore 外 SharedPreferences（:app store 不在本模块依赖里）。
                // 只读展示状态，不写；读不到时返回 false 会误报，所以先判 contains。
                is GestureAction.ToggleMultiTouch -> appContext
                    .getSharedPreferences("multitouch_gesture_settings", Context.MODE_PRIVATE)
                    .takeIf { it.contains("enabled") }
                    ?.getBoolean("enabled", false)
                is GestureAction.ToggleDockEnabled -> com.slideindex.app.settings.DockSettingsStore.read(appContext).enabled
                is GestureAction.ToggleDock -> null
                else -> null
            }
        }.getOrNull()
    }

    fun isStateful(action: GestureAction): Boolean = action.type in STATEFUL_TYPES

    private val STATEFUL_TYPES = setOf(
        GestureActionType.FLASHLIGHT,
        GestureActionType.TOGGLE_WIFI,
        GestureActionType.TOGGLE_MOBILE_DATA,
        GestureActionType.TOGGLE_NFC,
        GestureActionType.TOGGLE_BLUETOOTH,
        GestureActionType.TOGGLE_SYNC,
        GestureActionType.TOGGLE_DARK_MODE,
        GestureActionType.TOGGLE_AIRPLANE,
        GestureActionType.TOGGLE_LOCATION,
        GestureActionType.TOGGLE_HOTSPOT,
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS,
        GestureActionType.TOGGLE_AUTO_ROTATE,
        GestureActionType.TOGGLE_DND,
        GestureActionType.TOGGLE_DOCK_ENABLED,
        GestureActionType.TOGGLE_SHAKE_GESTURE,
        GestureActionType.TOGGLE_FLOAT_BALL,
    )
}

private val dotFill = Paint(Paint.ANTI_ALIAS_FLAG)
private val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
}

/** 在图标右上角画状态点：实心绿=开，空心灰=关（带白描边，不依赖颜色单独传达）。 */
fun drawToggleStateDot(
    canvas: Canvas,
    centerX: Float,
    centerY: Float,
    iconSize: Float,
    on: Boolean,
    density: Float,
    alpha: Float = 1f,
) {
    val radius = max(2.6f * density, iconSize * 0.075f)
    val cx = centerX + iconSize * 0.31f
    val cy = centerY - iconSize * 0.31f
    val a = alpha.coerceIn(0f, 1f)
    dotStroke.strokeWidth = max(1.4f * density, radius * 0.28f)
    dotStroke.color = Color.argb((255 * a).toInt(), 255, 255, 255)
    canvas.drawCircle(cx, cy, radius + dotStroke.strokeWidth * 0.5f, dotStroke)
    if (on) {
        dotFill.style = Paint.Style.FILL
        dotFill.color = Color.argb((255 * a).toInt(), 52, 168, 83)
        canvas.drawCircle(cx, cy, radius, dotFill)
    } else {
        dotFill.style = Paint.Style.STROKE
        dotFill.strokeWidth = dotStroke.strokeWidth
        dotFill.color = Color.argb((255 * a).toInt(), 150, 156, 166)
        canvas.drawCircle(cx, cy, radius, dotFill)
    }
}

/** Compose 场景（Dock 图标）的状态点；读不到时不画。 */
@Composable
internal fun ToggleStateDotOverlay(
    action: GestureAction,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by produceState<Boolean?>(initialValue = null, action) {
        value = ToggleActionState.read(context, action)
    }
    val on = state ?: return
    ComposeCanvas(modifier = modifier.size(12.dp)) {
        val radius = size.minDimension * 0.34f
        val center = this.center
        drawCircle(color = ComposeColor.White, radius = radius + 1.5f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        if (on) {
            drawCircle(color = ComposeColor(0xFF34A853), radius = radius, center = center)
        } else {
            drawCircle(
                color = ComposeColor(0xFF969CA6),
                radius = radius,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f),
            )
        }
    }
}
