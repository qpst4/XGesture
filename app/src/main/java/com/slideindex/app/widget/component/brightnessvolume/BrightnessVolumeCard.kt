package com.slideindex.app.widget.component.brightnessvolume

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ui.RingerPanelIcons
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.util.BrightnessControlHelper
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.VolumeControlHelper
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.WidgetScrollProbe
import kotlin.math.roundToInt

const val BRIGHTNESS_VOLUME_COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME

private val ICON_SIZE = 22.dp
private val ICON_TOUCH_SIZE = 36.dp
private val SLIDER_CORNER = 20.dp
private val SLIDER_GAP = 8.dp
private const val WRITE_THROTTLE_MS = 40L
private const val ACTION_INTERNAL_RINGER_MODE_CHANGED = "android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION"
private const val SETTING_VOLUME_MUSIC = "volume_music"

/**
 * 「亮度音量」内置微件卡片：
 * - 两条玻璃感胶囊滑条，支持横向叠放 / 竖向并排（由 [BrightnessVolumePrefs] 决定）。
 * - 亮度：复用 [BrightnessControlHelper]（含 gamma 与 shell 兜底），点击太阳切换自动亮度；
 *   无 `WRITE_SETTINGS` 权限时显示「授权」角标，不禁用整条。
 * - 音量：复用 [VolumeControlHelper]（`STREAM_MUSIC`，含回读与步进逼近），点击图标循环铃声模式
 *   （静音 → 振动 → 响铃 → 静音），并处理勿扰访问权限与回读校验。
 */
@Composable
fun BrightnessVolumeCard(
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    topExtraPadding: androidx.compose.ui.unit.Dp = 0.dp,
    bottomExtraPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefVertical by BrightnessVolumePrefs.verticalFlow.collectAsState()
    val vertical = prefVertical ?: remember(context) { BrightnessVolumePrefs.isVertical(context) }

    var brightnessFraction by remember { mutableFloatStateOf(readSafeBrightness(context)) }
    var autoBrightness by remember { mutableStateOf(readSafeAutoBrightness(context)) }
    var hasBrightnessAccess by remember { mutableStateOf(BrightnessControlHelper.hasAccess(context)) }
    var volumeFraction by remember { mutableFloatStateOf(readSafeVolume(context)) }
    var ringerMode by remember { mutableIntStateOf(readEffectiveRingerMode(context)) }

    var draggingBrightness by remember { mutableStateOf(false) }
    var draggingVolume by remember { mutableStateOf(false) }
    var lastBrightnessWriteMs by remember { mutableLongStateOf(0L) }
    var lastVolumeWriteMs by remember { mutableLongStateOf(0L) }

    val refreshAll = {
        hasBrightnessAccess = BrightnessControlHelper.hasAccess(context)
        if (!draggingBrightness) {
            brightnessFraction = readSafeBrightness(context)
        }
        autoBrightness = readSafeAutoBrightness(context)
        if (!draggingVolume) {
            volumeFraction = readSafeVolume(context)
        }
        ringerMode = readEffectiveRingerMode(context)
    }

    if (!isPreview) {
        LifecycleResumeEffect(Unit) {
            refreshAll()
            onPauseOrDispose { }
        }

        DisposableEffect(context) {
            val appContext = context.applicationContext
            val handler = Handler(Looper.getMainLooper())
            val observer = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    if (!draggingBrightness) {
                        brightnessFraction = readSafeBrightness(appContext)
                    }
                    autoBrightness = readSafeAutoBrightness(appContext)
                    hasBrightnessAccess = BrightnessControlHelper.hasAccess(appContext)
                    if (!draggingVolume) {
                        volumeFraction = readSafeVolume(appContext)
                    }
                }
            }
            val resolver = appContext.contentResolver
            runCatching {
                resolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                    false,
                    observer,
                )
                resolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                    false,
                    observer,
                )
                resolver.registerContentObserver(
                    Settings.System.getUriFor(SETTING_VOLUME_MUSIC),
                    false,
                    observer,
                )
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    ringerMode = readEffectiveRingerMode(appContext)
                }
            }
            val filter = IntentFilter().apply {
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(ACTION_INTERNAL_RINGER_MODE_CHANGED)
            }
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )

            onDispose {
                runCatching { resolver.unregisterContentObserver(observer) }
                runCatching { appContext.unregisterReceiver(receiver) }
            }
        }
    }

    val isDark = isSystemInDarkTheme()
    val palette = remember(isDark, MaterialTheme.colorScheme) {
        if (isDark) {
            BrightnessVolumePalette(
                container = Color(0xFF1F2229).copy(alpha = 0.72f),
                border = Color.White.copy(alpha = 0.14f),
                highlightTop = Color.White.copy(alpha = 0.12f),
                brightnessFill = Color(0xFFFFC145).copy(alpha = 0.88f),
                brightnessFillEnd = Color(0xFFFFA524).copy(alpha = 0.72f),
                volumeFill = Color(0xFF5C9DFF).copy(alpha = 0.88f),
                volumeFillEnd = Color(0xFF3E7DF0).copy(alpha = 0.72f),
                contentOnTrack = Color.White.copy(alpha = 0.92f),
                contentOnFill = Color(0xFF121418),
                badgeBackground = Color.White.copy(alpha = 0.22f),
            )
        } else {
            BrightnessVolumePalette(
                container = Color(0xFFEAECEF).copy(alpha = 0.88f),
                border = Color.Black.copy(alpha = 0.08f),
                highlightTop = Color.White.copy(alpha = 0.55f),
                brightnessFill = Color(0xFFFFBE3B).copy(alpha = 0.94f),
                brightnessFillEnd = Color(0xFFFFA01A).copy(alpha = 0.82f),
                volumeFill = Color(0xFF3B82F6).copy(alpha = 0.92f),
                volumeFillEnd = Color(0xFF2563EB).copy(alpha = 0.80f),
                contentOnTrack = Color(0xFF1E222A).copy(alpha = 0.88f),
                contentOnFill = Color.White,
                badgeBackground = Color.Black.copy(alpha = 0.12f),
            )
        }
    }

    val autoOnToast = stringResource(R.string.brightness_volume_auto_on)
    val autoOffToast = stringResource(R.string.brightness_volume_auto_off)
    val dndPermToast = stringResource(R.string.brightness_volume_need_dnd_permission)
    val ringerSilentLabel = stringResource(R.string.brightness_volume_ringer_silent)
    val ringerVibrateLabel = stringResource(R.string.brightness_volume_ringer_vibrate)
    val ringerNormalLabel = stringResource(R.string.brightness_volume_ringer_normal)
    val ringerRestrictedFmt = stringResource(R.string.brightness_volume_ringer_restricted)
    val authorizeLabel = stringResource(R.string.brightness_volume_authorize)

    val onBrightnessDrag: (Float, Boolean) -> Unit = { fraction, isFinal ->
        if (!isPreview) {
            view.parent?.requestDisallowInterceptTouchEvent(!isFinal)
            val prevPct = (brightnessFraction * 100f).toInt()
            val nextPct = (fraction * 100f).toInt()
            draggingBrightness = !isFinal
            brightnessFraction = fraction
            if (nextPct != prevPct) {
                performTickHaptic(view)
            }
            val now = SystemClock.uptimeMillis()
            if (isFinal || now - lastBrightnessWriteMs >= WRITE_THROTTLE_MS) {
                lastBrightnessWriteMs = now
                val ok = BrightnessControlHelper.writeBrightnessFraction(
                    context = context,
                    fraction = fraction,
                    duringGesture = !isFinal,
                    commitAutoAdj = isFinal,
                    includeShell = isFinal,
                )
                hasBrightnessAccess = BrightnessControlHelper.hasAccess(context)
                if (!ok && isFinal && !hasBrightnessAccess) {
                    openWriteSettingsPage(context)
                }
            }
        }
    }

    val onBrightnessIconClick: () -> Unit = {
        if (!isPreview) {
            if (!BrightnessControlHelper.hasAccess(context)) {
                openWriteSettingsPage(context)
            } else {
                val result = BrightnessControlHelper.toggleAutoBrightness(context)
                if (result != null) {
                    autoBrightness = result
                    performClickHaptic(view)
                    Toast.makeText(
                        context,
                        if (result) autoOnToast else autoOffToast,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    hasBrightnessAccess = BrightnessControlHelper.hasAccess(context)
                    if (!hasBrightnessAccess) {
                        openWriteSettingsPage(context)
                    }
                }
            }
        }
    }

    val onVolumeDrag: (Float, Boolean) -> Unit = { fraction, isFinal ->
        if (!isPreview) {
            view.parent?.requestDisallowInterceptTouchEvent(!isFinal)
            val prevPct = (volumeFraction * 100f).toInt()
            val nextPct = (fraction * 100f).toInt()
            draggingVolume = !isFinal
            volumeFraction = fraction
            if (nextPct != prevPct) {
                performTickHaptic(view)
            }
            val now = SystemClock.uptimeMillis()
            if (isFinal || now - lastVolumeWriteMs >= WRITE_THROTTLE_MS) {
                lastVolumeWriteMs = now
                VolumeControlHelper.setFraction(context, VolumeControlHelper.Stream.MEDIA, fraction)
            }
        }
    }

    val onVolumeIconClick: () -> Unit = {
        if (!isPreview) {
            if (!PermissionHelper.hasNotificationPolicyAccess(context)) {
                Toast.makeText(context, dndPermToast, Toast.LENGTH_SHORT).show()
                openNotificationPolicyPage(context)
            } else {
                val current = readEffectiveRingerMode(context)
                val target = when (current) {
                    AudioManager.RINGER_MODE_SILENT -> AudioManager.RINGER_MODE_VIBRATE
                    AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_NORMAL
                    else -> AudioManager.RINGER_MODE_SILENT
                }
                val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
                if (target != AudioManager.RINGER_MODE_SILENT && VolumeControlHelper.isDndEnabled(context)) {
                    VolumeControlHelper.setInterruptionFilter(
                        context,
                        NotificationManager.INTERRUPTION_FILTER_ALL,
                    )
                }
                runCatching {
                    audioManager?.ringerMode = target
                }
                val actual = readEffectiveRingerMode(context)
                ringerMode = actual
                performClickHaptic(view)
                if (actual != target) {
                    val labelFor = { m: Int ->
                        when (m) {
                            AudioManager.RINGER_MODE_SILENT -> ringerSilentLabel
                            AudioManager.RINGER_MODE_VIBRATE -> ringerVibrateLabel
                            else -> ringerNormalLabel
                        }
                    }
                    Toast.makeText(
                        context,
                        ringerRestrictedFmt.format(labelFor(target), labelFor(actual)),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val volumeIcon = when (ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> RingerPanelIcons.Silent
        AudioManager.RINGER_MODE_VIBRATE -> RingerPanelIcons.Vibrate
        else -> RingerPanelIcons.Ringer
    }
    val brightnessIcon = if (autoBrightness) {
        Icons.Rounded.BrightnessAuto
    } else {
        Icons.Rounded.WbSunny
    }

    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var brightnessBounds by remember { mutableStateOf<Rect?>(null) }
    var volumeBounds by remember { mutableStateOf<Rect?>(null) }
    var brightnessIconBounds by remember { mutableStateOf<Rect?>(null) }
    var volumeIconBounds by remember { mutableStateOf<Rect?>(null) }
    var brightnessAuthBounds by remember { mutableStateOf<Rect?>(null) }

    if (!isPreview) {
        RegisterWidgetScrollProbe(vertical) {
            object : WidgetScrollProbe {
                override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                    val isHorizontal = axis != 0
                    // 仅在滑条主轴方向且命中胶囊滑动区时接管；按钮热区与垂直方向交还给面板/堆叠切换。
                    if (isHorizontal == vertical) return false
                    val pt = Offset(x, y)
                    if (brightnessIconBounds?.contains(pt) == true ||
                        volumeIconBounds?.contains(pt) == true ||
                        brightnessAuthBounds?.contains(pt) == true
                    ) {
                        return false
                    }
                    return (brightnessBounds?.contains(pt) == true) ||
                        (volumeBounds?.contains(pt) == true)
                }
            }
        }
    }

    val containerModifier = modifier
        .fillMaxSize()
        .onGloballyPositioned { rootCoords = it }
        .padding(
            start = 10.dp,
            end = 10.dp,
            top = 10.dp + topExtraPadding,
            bottom = 10.dp + bottomExtraPadding,
        )

    if (vertical) {
        Row(
            modifier = containerModifier,
            horizontalArrangement = Arrangement.spacedBy(SLIDER_GAP),
        ) {
            CapsuleControl(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        brightnessBounds = rootCoords?.let { localRectIn(it, coords) }
                    },
                fraction = brightnessFraction,
                vertical = true,
                enabled = !isPreview,
                icon = brightnessIcon,
                iconRotation = if (autoBrightness) 0f else brightnessFraction * 180f,
                iconScale = if (autoBrightness) 1.05f else 1f + brightnessFraction * 0.15f,
                needsAuthBadge = !hasBrightnessAccess,
                authorizeLabel = authorizeLabel,
                autoActive = autoBrightness,
                fillStart = palette.brightnessFill,
                fillEnd = palette.brightnessFillEnd,
                palette = palette,
                onIconClick = onBrightnessIconClick,
                onAuthClick = { if (!isPreview) openWriteSettingsPage(context) },
                onDrag = onBrightnessDrag,
                onIconCoords = { coords ->
                    brightnessIconBounds = rootCoords?.let { localRectIn(it, coords) }
                },
                onAuthCoords = { coords ->
                    brightnessAuthBounds = rootCoords?.let { localRectIn(it, coords) }
                },
            )
            CapsuleControl(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        volumeBounds = rootCoords?.let { localRectIn(it, coords) }
                    },
                fraction = volumeFraction,
                vertical = true,
                enabled = !isPreview,
                icon = volumeIcon,
                iconRotation = 0f,
                iconScale = if (ringerMode == AudioManager.RINGER_MODE_NORMAL) 1.05f else 1f,
                needsAuthBadge = false,
                authorizeLabel = authorizeLabel,
                autoActive = false,
                fillStart = palette.volumeFill,
                fillEnd = palette.volumeFillEnd,
                palette = palette,
                onIconClick = onVolumeIconClick,
                onAuthClick = {},
                onDrag = onVolumeDrag,
                onIconCoords = { coords ->
                    volumeIconBounds = rootCoords?.let { localRectIn(it, coords) }
                },
            )
        }
    } else {
        Column(
            modifier = containerModifier,
            verticalArrangement = Arrangement.spacedBy(SLIDER_GAP),
        ) {
            CapsuleControl(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        brightnessBounds = rootCoords?.let { localRectIn(it, coords) }
                    },
                fraction = brightnessFraction,
                vertical = false,
                enabled = !isPreview,
                icon = brightnessIcon,
                iconRotation = if (autoBrightness) 0f else brightnessFraction * 180f,
                iconScale = if (autoBrightness) 1.05f else 1f + brightnessFraction * 0.15f,
                needsAuthBadge = !hasBrightnessAccess,
                authorizeLabel = authorizeLabel,
                autoActive = autoBrightness,
                fillStart = palette.brightnessFill,
                fillEnd = palette.brightnessFillEnd,
                palette = palette,
                onIconClick = onBrightnessIconClick,
                onAuthClick = { if (!isPreview) openWriteSettingsPage(context) },
                onDrag = onBrightnessDrag,
                onIconCoords = { coords ->
                    brightnessIconBounds = rootCoords?.let { localRectIn(it, coords) }
                },
                onAuthCoords = { coords ->
                    brightnessAuthBounds = rootCoords?.let { localRectIn(it, coords) }
                },
            )
            CapsuleControl(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        volumeBounds = rootCoords?.let { localRectIn(it, coords) }
                    },
                fraction = volumeFraction,
                vertical = false,
                enabled = !isPreview,
                icon = volumeIcon,
                iconRotation = 0f,
                iconScale = if (ringerMode == AudioManager.RINGER_MODE_NORMAL) 1.05f else 1f,
                needsAuthBadge = false,
                authorizeLabel = authorizeLabel,
                autoActive = false,
                fillStart = palette.volumeFill,
                fillEnd = palette.volumeFillEnd,
                palette = palette,
                onIconClick = onVolumeIconClick,
                onAuthClick = {},
                onDrag = onVolumeDrag,
                onIconCoords = { coords ->
                    volumeIconBounds = rootCoords?.let { localRectIn(it, coords) }
                },
            )
        }
    }
}

@Composable
private fun CapsuleControl(
    modifier: Modifier,
    fraction: Float,
    vertical: Boolean,
    enabled: Boolean,
    icon: ImageVector,
    iconRotation: Float,
    iconScale: Float,
    needsAuthBadge: Boolean,
    authorizeLabel: String,
    autoActive: Boolean,
    fillStart: Color,
    fillEnd: Color,
    palette: BrightnessVolumePalette,
    onIconClick: () -> Unit,
    onAuthClick: () -> Unit,
    onDrag: (Float, Boolean) -> Unit,
    onIconCoords: ((LayoutCoordinates) -> Unit)? = null,
    onAuthCoords: ((LayoutCoordinates) -> Unit)? = null,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val latestClamped by androidx.compose.runtime.rememberUpdatedState(clamped)
    val animatedScale by animateFloatAsState(
        targetValue = iconScale,
        animationSpec = tween(durationMillis = 160),
        label = "bv_icon_scale",
    )
    var size by remember { mutableStateOf(IntSize.Zero) }
    var capsuleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var iconBounds by remember { mutableStateOf<Rect?>(null) }
    var authBounds by remember { mutableStateOf<Rect?>(null) }
    val shape = RoundedCornerShape(SLIDER_CORNER)

    val gestureModifier = if (enabled) {
        Modifier.pointerInput(vertical, size) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // 点击落在图标或「授权」角标热区内时直接放行，避免误把亮度/音量跳到图标位置。
                if (iconBounds?.contains(down.position) == true ||
                    authBounds?.contains(down.position) == true
                ) {
                    return@awaitEachGesture
                }
                val startFraction = latestClamped
                val startPos = down.position
                var latest = startFraction
                var dragged = false
                val touchSlop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (dragged) {
                            onDrag(latest, true)
                        }
                        break
                    }
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    if (!dragged) {
                        val moved = if (vertical) kotlin.math.abs(dy) else kotlin.math.abs(dx)
                        if (moved < touchSlop) continue
                        dragged = true
                    }
                    latest = if (vertical) {
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        (startFraction - dy / h).coerceIn(0f, 1f)
                    } else {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        (startFraction + dx / w).coerceIn(0f, 1f)
                    }
                    change.consume()
                    onDrag(latest, false)
                }
            }
        }
    } else {
        Modifier
    }

    val percentText = "${(clamped * 100f).roundToInt()}%"
    val onIconColor = if (
        (vertical && clamped > 0.16f) || (!vertical && clamped > 0.12f)
    ) {
        palette.contentOnFill
    } else {
        palette.contentOnTrack
    }
    val onPercentColor = if (
        (vertical && clamped > 0.85f) || (!vertical && clamped > 0.82f)
    ) {
        palette.contentOnFill
    } else {
        palette.contentOnTrack
    }

    Box(
        modifier = modifier
            .onSizeChanged { size = it }
            .onGloballyPositioned { capsuleCoords = it }
            .clip(shape)
            .background(palette.container)
            .border(width = 1.dp, color = palette.border, shape = shape)
            .then(gestureModifier),
    ) {
        // 填充层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.highlightTop, Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = if (vertical) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(clamped)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(fillStart, fillEnd),
                        ),
                    )
            } else {
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(fillEnd, fillStart),
                        ),
                    )
            },
        )

        if (vertical) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = percentText,
                        color = onPercentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (needsAuthBadge) {
                        Spacer(modifier = Modifier.height(2.dp))
                        AuthBadge(
                            text = authorizeLabel,
                            background = palette.badgeBackground,
                            contentColor = onPercentColor,
                            onClick = onAuthClick,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                authBounds = capsuleCoords?.let { localRectIn(it, coords) }
                                onAuthCoords?.invoke(coords)
                            },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(ICON_TOUCH_SIZE)
                        .onGloballyPositioned { coords ->
                            iconBounds = capsuleCoords?.let { localRectIn(it, coords) }
                            onIconCoords?.invoke(coords)
                        }
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onIconClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (autoActive) onIconColor else onIconColor.copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(ICON_SIZE)
                            .graphicsLayer {
                                rotationZ = iconRotation
                                scaleX = animatedScale
                                scaleY = animatedScale
                            },
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(ICON_TOUCH_SIZE)
                        .onGloballyPositioned { coords ->
                            iconBounds = capsuleCoords?.let { localRectIn(it, coords) }
                            onIconCoords?.invoke(coords)
                        }
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onIconClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (autoActive) onIconColor else onIconColor.copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(ICON_SIZE)
                            .graphicsLayer {
                                rotationZ = iconRotation
                                scaleX = animatedScale
                                scaleY = animatedScale
                            },
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (needsAuthBadge) {
                        AuthBadge(
                            text = authorizeLabel,
                            background = palette.badgeBackground,
                            contentColor = onPercentColor,
                            onClick = onAuthClick,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                authBounds = capsuleCoords?.let { localRectIn(it, coords) }
                                onAuthCoords?.invoke(coords)
                            },
                        )
                    }
                    Text(
                        text = percentText,
                        color = onPercentColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthBadge(
    text: String,
    background: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun localRectIn(parent: LayoutCoordinates, child: LayoutCoordinates): Rect? {
    if (!parent.isAttached || !child.isAttached) return null
    val topLeft = parent.localPositionOf(child, Offset.Zero)
    return Rect(
        left = topLeft.x,
        top = topLeft.y,
        right = topLeft.x + child.size.width,
        bottom = topLeft.y + child.size.height,
    )
}

private data class BrightnessVolumePalette(
    val container: Color,
    val border: Color,
    val highlightTop: Color,
    val brightnessFill: Color,
    val brightnessFillEnd: Color,
    val volumeFill: Color,
    val volumeFillEnd: Color,
    val contentOnTrack: Color,
    val contentOnFill: Color,
    val badgeBackground: Color,
)

/**
 * 「亮度音量」微件设置区（嵌入 `BuiltinComponentDetailScreen`）。
 *
 * 页面区域 → 组件映射（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 排布方向 | `groupedCardItems` + `SettingSegmentedRow` | 横向 / 竖向二选一 |
 */
@Composable
fun BrightnessVolumeSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 4.dp, bottom = 20.dp),
    listState: LazyListState = rememberLazyListState(),
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    var vertical by remember { mutableStateOf(BrightnessVolumePrefs.isVertical(context)) }

    LifecycleResumeEffect(Unit) {
        vertical = BrightnessVolumePrefs.isVertical(context)
        onPauseOrDispose { }
    }

    val sectionTitle = stringResource(R.string.brightness_volume_settings_section)
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        settingsLazySmallTitle(
            key = "brightness-volume-settings-section",
            title = sectionTitle,
        )
        groupedCardItems(
            keyPrefix = "brightness-volume-settings",
            items = listOf(
                settingsCardScopeItem("orientation") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.brightness_volume_orientation_title),
                        subtitle = stringResource(R.string.brightness_volume_orientation_subtitle),
                        items = listOf(false, true),
                        selected = vertical,
                        labels = listOf(
                            stringResource(R.string.brightness_volume_orientation_horizontal),
                            stringResource(R.string.brightness_volume_orientation_vertical),
                        ),
                        onSelect = { isVertical ->
                            vertical = isVertical
                            BrightnessVolumePrefs.setVertical(context, isVertical)
                            onSettingChanged()
                        },
                    )
                },
            ),
        )
    }
}

private fun readSafeBrightness(context: Context): Float =
    runCatching { BrightnessControlHelper.readBrightnessFraction(context) }.getOrDefault(0.5f)

private fun readSafeAutoBrightness(context: Context): Boolean =
    runCatching { BrightnessControlHelper.readAutoBrightnessEnabled(context) }.getOrDefault(false)

private fun readSafeVolume(context: Context): Float =
    runCatching { VolumeControlHelper.readFraction(context, VolumeControlHelper.Stream.MEDIA) }.getOrDefault(0.5f)

private fun readEffectiveRingerMode(context: Context): Int {
    val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    val base = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    val nm = context.applicationContext.getSystemService(NotificationManager::class.java)
    val filter = runCatching { nm?.currentInterruptionFilter }.getOrNull()
    return if (
        filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
        filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
    ) {
        AudioManager.RINGER_MODE_SILENT
    } else {
        base
    }
}

private fun openWriteSettingsPage(context: Context) {
    val ok = runCatching {
        PermissionHelper.requestWriteSettingsAccess(context)
    }.isSuccess
    if (!ok) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

private fun openNotificationPolicyPage(context: Context) {
    val ok = runCatching {
        PermissionHelper.requestNotificationPolicyAccess(context)
    }.isSuccess
    if (!ok) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

private fun performTickHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CLOCK_TICK
    } else {
        HapticFeedbackConstants.KEYBOARD_TAP
    }
    runCatching { view.performHapticFeedback(constant) }
}

private fun performClickHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }
    runCatching { view.performHapticFeedback(constant) }
}
