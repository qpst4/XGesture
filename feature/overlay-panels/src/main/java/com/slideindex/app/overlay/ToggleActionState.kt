package com.slideindex.app.overlay

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.location.LocationManager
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
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.ToggleCapable
import com.slideindex.app.gesture.ToggleMode
import com.slideindex.app.util.FlashlightHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 13 个系统开关动作的状态读取与左上角状态小圆点绘制。
 *
 * - 图标本体：纯动作触发器仅在 [isExplicitOff] 为 true 时静态使用 `off` 图标；
 *   Dock 快捷开关行等状态栏另行按实时状态切图。
 * - 状态小圆点：受全局开关 [OverlayMaterialSpec.showToggleStateDots] 控制（默认关）；
 *   开启后在图标左上角外沿绘制实心小点（绿 = 开，橙 = 关，未知不画）。
 */
object ToggleActionState {
    fun isExplicitOff(action: GestureAction): Boolean =
        action is ToggleCapable && action.mode == ToggleMode.OFF

    fun isDotEnabled(context: Context): Boolean =
        OverlayHostRuntime.currentOverlayMaterialSpec?.invoke(context.applicationContext)
            ?.showToggleStateDots == true

    fun read(context: Context, action: GestureAction): Boolean? {
        val appContext = context.applicationContext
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
                is GestureAction.ToggleHotspot -> readHotspotEnabled(appContext)
                else -> null
            }
        }.getOrNull()
    }

    private fun readHotspotEnabled(context: Context): Boolean? {
        // 优先走 :app 侧通过 attachPrivilegedHotspotReader 注入的特权服务（root / Shizuku）。
        HotspotStatePort.read()?.let { return it }
        return runCatching {
            val wm = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return@runCatching null
            val state = wm.javaClass.getMethod("getWifiApState").invoke(wm) as? Int ?: return@runCatching null
            when (state) {
                13 -> true // WIFI_AP_STATE_ENABLED
                11 -> false // WIFI_AP_STATE_DISABLED
                else -> null
            }
        }.getOrNull()
    }

    fun isStateful(action: GestureAction): Boolean = action.type in STATEFUL_TYPES

    private val STATEFUL_TYPES = setOf(
        GestureActionType.FLASHLIGHT,
        GestureActionType.TOGGLE_WIFI,
        GestureActionType.TOGGLE_MOBILE_DATA,
        GestureActionType.TOGGLE_BLUETOOTH,
        GestureActionType.TOGGLE_AIRPLANE,
        GestureActionType.TOGGLE_LOCATION,
        GestureActionType.TOGGLE_AUTO_ROTATE,
        GestureActionType.TOGGLE_AUTO_BRIGHTNESS,
        GestureActionType.TOGGLE_DARK_MODE,
        GestureActionType.TOGGLE_SYNC,
        GestureActionType.TOGGLE_DND,
        GestureActionType.TOGGLE_NFC,
        GestureActionType.TOGGLE_HOTSPOT,
    )
}

/** 跨模块只读热点状态端口：由 :app 启动时显式 attach，退出时 detach。 */
object HotspotStatePort {
    fun interface Provider {
        fun readEnabled(): Boolean?
    }

    private var provider: Provider? = null

    fun attach(provider: Provider) {
        this.provider = provider
    }

    fun detach() {
        this.provider = null
    }

    fun read(): Boolean? = runCatching { provider?.readEnabled() }.getOrNull()
}

private const val DOT_ON_ARGB = 0xFF34A853.toInt()
private const val DOT_OFF_ARGB = 0xFFFB8C00.toInt()
private val topLeftDotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
private val topLeftDotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

/** 在图标左上角外沿绘制实心状态点：绿 = 开，橙 = 关。 */
fun drawToggleStateDotTopLeft(
    canvas: Canvas,
    centerX: Float,
    centerY: Float,
    iconSize: Float,
    on: Boolean,
    density: Float,
    alpha: Float = 1f,
) {
    val radius = max(2.6f * density, iconSize * 0.085f)
    val cx = centerX - iconSize * 0.34f
    val cy = centerY - iconSize * 0.34f
    val a = alpha.coerceIn(0f, 1f)
    val strokeW = max(1.1f * density, radius * 0.32f)
    topLeftDotStroke.strokeWidth = strokeW
    topLeftDotStroke.color = Color.argb((230 * a).toInt(), 255, 255, 255)
    canvas.drawCircle(cx, cy, radius + strokeW * 0.5f, topLeftDotStroke)
    val base = if (on) DOT_ON_ARGB else DOT_OFF_ARGB
    topLeftDotFill.color = Color.argb(
        (255 * a).toInt(),
        Color.red(base),
        Color.green(base),
        Color.blue(base),
    )
    canvas.drawCircle(cx, cy, radius, topLeftDotFill)
}

/** Compose 场景的左上角状态小圆点；受全局开关控制，默认关。 */
@Composable
fun ToggleStateDotTopLeft(
    action: GestureAction,
    modifier: Modifier = Modifier,
) {
    if (!ToggleActionState.isStateful(action)) return
    val enabled = rememberOverlayMaterialSpec().showToggleStateDots
    if (!enabled) return
    val context = LocalContext.current
    val state by produceState<Boolean?>(initialValue = null, action) {
        value = withContext(Dispatchers.Default) {
            ToggleActionState.read(context, action)
        }
    }
    val on = state ?: return
    ComposeCanvas(modifier = modifier.size(8.dp)) {
        val stroke = 1.dp.toPx()
        val radius = (size.minDimension - stroke) / 2f
        drawCircle(
            color = ComposeColor.White.copy(alpha = 0.9f),
            radius = radius + stroke * 0.5f,
            center = center,
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = if (on) ComposeColor(0xFF34A853) else ComposeColor(0xFFFB8C00),
            radius = radius,
            center = center,
        )
    }
}
