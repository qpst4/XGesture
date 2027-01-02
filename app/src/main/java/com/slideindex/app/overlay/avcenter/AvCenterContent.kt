package com.slideindex.app.overlay.avcenter

import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.audio.PerAppVolumeEngine
import com.slideindex.app.display.BelowZeroScrubTarget
import com.slideindex.app.display.DisplayEyeCareEngine
import com.slideindex.app.display.DisplayOpticsStore
import com.slideindex.app.display.SmartPixelsOverlay
import com.slideindex.app.gesture.ToggleMode
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.SystemMagnifierController
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.timeddnd.TimedDndDurationPickerOverlay
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import com.slideindex.app.util.BrightnessControlHelper
import com.slideindex.app.util.MicrophoneControlHelper
import com.slideindex.app.util.QuickToolsHelper
import com.slideindex.app.util.VolumeControlHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val AvPanelCornerRadius = 22.dp
private const val BRIGHTNESS_REFRESH_INTERVAL_MS = 400L
private const val BRIGHTNESS_REFRESH_SETTLE_MS = 350L

@Composable
internal fun AvCenterContent(
    activeTab: AvCenterTab,
    onSelectTab: (AvCenterTab) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { AvPanelCornerRadius.toPx() }
    val shape = RoundedCornerShape(AvPanelCornerRadius)
    val spec = rememberOverlayMaterialSpec()
    val isDark = LocalAppDarkTheme.current
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val solidBg = MiuixTheme.colorScheme.surfaceContainer.copy(
        alpha = if (spec.isExpandPanelCardBlurEnabled) (if (isDark) 0.72f else 0.78f) else 0.96f,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .clip(shape)
            .background(solidBg)
            .border(1.dp, borderColor, shape),
    ) {
        if (spec.isExpandPanelCardBlurEnabled) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = cornerPx,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            AvCenterHeader(
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    AvCenterTab.AUDIO -> AvAudioTabContent(onDismiss = onDismiss)
                    AvCenterTab.DISPLAY -> AvDisplayTabContent(onDismiss = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun AvCenterHeader(
    activeTab: AvCenterTab,
    onSelectTab: (AvCenterTab) -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AvTabChip(
                label = stringResource(R.string.av_center_tab_audio),
                selected = activeTab == AvCenterTab.AUDIO,
                onClick = { onSelectTab(AvCenterTab.AUDIO) },
                modifier = Modifier.weight(1f),
            )
            AvTabChip(
                label = stringResource(R.string.av_center_tab_display),
                selected = activeTab == AvCenterTab.DISPLAY,
                onClick = { onSelectTab(AvCenterTab.DISPLAY) },
                modifier = Modifier.weight(1f),
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.av_center_close),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun AvTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AvAudioTabContent(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var ringerMode by remember { mutableIntStateOf(VolumeControlHelper.readRingerMode(context)) }
    var dndOn by remember { mutableStateOf(VolumeControlHelper.isDndEnabled(context)) }
    var micMuted by remember { mutableStateOf(MicrophoneControlHelper.isMuted(context)) }

    var mediaVol by remember { mutableFloatStateOf(VolumeControlHelper.readFraction(context, VolumeControlHelper.Stream.MEDIA)) }
    var ringVol by remember { mutableFloatStateOf(VolumeControlHelper.readFraction(context, VolumeControlHelper.Stream.RING)) }
    var notifyVol by remember { mutableFloatStateOf(VolumeControlHelper.readFraction(context, VolumeControlHelper.Stream.NOTIFICATION)) }
    var alarmVol by remember { mutableFloatStateOf(VolumeControlHelper.readFraction(context, VolumeControlHelper.Stream.ALARM)) }
    var activeApps by remember { mutableStateOf<List<PerAppVolumeEngine.ActiveAudioApp>>(emptyList()) }
    var privilegeAvailable by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val snapshot: Pair<Boolean, List<PerAppVolumeEngine.ActiveAudioApp>> =
                withContext(Dispatchers.IO) {
                    if (PerAppVolumeEngine.isPrivilegeAvailable(context)) {
                        true to PerAppVolumeEngine.listActiveApps(context)
                    } else {
                        false to emptyList()
                    }
                }
            privilegeAvailable = snapshot.first
            activeApps = snapshot.second
            delay(1_000L)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AvQuickPill(
            icon = if (ringerMode == AudioManager.RINGER_MODE_SILENT) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            label = when (ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> stringResource(R.string.av_center_ringer_silent)
                AudioManager.RINGER_MODE_VIBRATE -> stringResource(R.string.av_center_ringer_vibrate)
                else -> stringResource(R.string.av_center_ringer_normal)
            },
            active = ringerMode != AudioManager.RINGER_MODE_SILENT,
            onClick = {
                VolumeControlHelper.cycleRingerMode(context)?.let { ringerMode = it }
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.DoNotDisturbOn,
            label = stringResource(R.string.av_center_dnd),
            active = dndOn,
            onClick = {
                VolumeControlHelper.toggleDnd(context)
                dndOn = VolumeControlHelper.isDndEnabled(context)
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.Timer,
            label = stringResource(R.string.av_center_timed_dnd),
            active = false,
            onClick = {
                onDismiss()
                TimedDndDurationPickerOverlay.show(context)
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = if (micMuted) Icons.Default.MicOff else Icons.Default.Mic,
            label = stringResource(R.string.av_center_mic),
            active = !micMuted,
            onClick = {
                MicrophoneControlHelper.toggle(context, showToast = false)
                micMuted = MicrophoneControlHelper.isMuted(context)
            },
            modifier = Modifier.weight(1f),
        )
    }

    AvSectionBox(title = stringResource(R.string.av_center_section_per_app)) {
        if (privilegeAvailable == false) {
            Text(
                text = stringResource(R.string.av_center_per_app_requires_privilege),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else if (activeApps.isEmpty()) {
            Text(
                text = stringResource(R.string.av_center_per_app_empty),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else {
            activeApps.forEach { app ->
                var vol by remember(app.packageName, app.volume) { mutableFloatStateOf(app.volume) }
                AvSliderItem(
                    label = app.label,
                    valueText = "${(vol * 100).roundToInt()}%",
                    value = vol,
                    valueRange = 0f..2f,
                    onValueChange = { next ->
                        vol = next
                        PerAppVolumeEngine.setAppVolume(context, app.packageName, next)
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(R.string.av_center_reset_all),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            PerAppVolumeEngine.resetAll(context)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }

    AvSectionBox(title = stringResource(R.string.av_center_section_streams)) {
        AvSliderItem(
            label = stringResource(R.string.av_center_stream_media),
            valueText = "${(mediaVol * 100).roundToInt()}%",
            value = mediaVol,
            onValueChange = {
                mediaVol = it
                VolumeControlHelper.setFraction(context, VolumeControlHelper.Stream.MEDIA, it)
            },
        )
        AvSliderItem(
            label = stringResource(R.string.av_center_stream_ring),
            valueText = "${(ringVol * 100).roundToInt()}%",
            value = ringVol,
            onValueChange = {
                ringVol = it
                VolumeControlHelper.setFraction(context, VolumeControlHelper.Stream.RING, it)
            },
        )
        AvSliderItem(
            label = stringResource(R.string.av_center_stream_notification),
            valueText = "${(notifyVol * 100).roundToInt()}%",
            value = notifyVol,
            onValueChange = {
                notifyVol = it
                VolumeControlHelper.setFraction(context, VolumeControlHelper.Stream.NOTIFICATION, it)
            },
        )
        AvSliderItem(
            label = stringResource(R.string.av_center_stream_alarm),
            valueText = "${(alarmVol * 100).roundToInt()}%",
            value = alarmVol,
            onValueChange = {
                alarmVol = it
                VolumeControlHelper.setFraction(context, VolumeControlHelper.Stream.ALARM, it)
            },
        )
    }
}

@Composable
private fun AvDisplayTabContent(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val optics by DisplayOpticsStore.state.collectAsStateWithLifecycle()
    var brightness by remember { mutableFloatStateOf(BrightnessControlHelper.readBrightnessFraction(context)) }
    var brightnessDragging by remember { mutableStateOf(false) }
    var lastBrightnessAdjustAtMs by remember { mutableLongStateOf(0L) }
    var autoBrightness by remember { mutableStateOf(BrightnessControlHelper.readAutoBrightnessEnabled(context)) }
    var darkMode by remember { mutableStateOf(BrightnessControlHelper.readDarkModeEnabled(context)) }
    var autoRotate by remember { mutableStateOf(QuickToolsHelper.readAutoRotateEnabled(context) == true) }

    LaunchedEffect(Unit) {
        DisplayOpticsStore.reload(context)
        val (eyeOn, eyeK) = DisplayEyeCareEngine.readSystemEyeCare(context)
        DisplayOpticsStore.update(context) { it.copy(eyeCareEnabled = eyeOn, eyeCareKelvin = eyeK) }
    }

    fun syncBrightnessFromSystem() {
        autoBrightness = BrightnessControlHelper.readAutoBrightnessEnabled(context)
        val now = SystemClock.elapsedRealtime()
        if (!brightnessDragging &&
            now - lastBrightnessAdjustAtMs >= BRIGHTNESS_REFRESH_SETTLE_MS
        ) {
            brightness = BrightnessControlHelper.readBrightnessFraction(context)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            syncBrightnessFromSystem()
            delay(BRIGHTNESS_REFRESH_INTERVAL_MS)
        }
    }

    DisposableEffect(context) {
        val resolver = context.applicationContext.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                syncBrightnessFromSystem()
            }
        }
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
        runCatching {
            resolver.registerContentObserver(
                Settings.System.getUriFor("screen_brightness_float"),
                false,
                observer,
            )
        }
        runCatching {
            resolver.registerContentObserver(
                Settings.System.getUriFor("screen_auto_brightness_adj"),
                false,
                observer,
            )
        }
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }

    DisposableEffect(context) {
        val observer = DisplayEyeCareEngine.registerSystemEyeCareObserver(context) { _, _ -> }
        onDispose { DisplayEyeCareEngine.unregisterSystemEyeCareObserver(context, observer) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AvQuickPill(
            icon = Icons.Default.BrightnessAuto,
            label = stringResource(R.string.av_center_auto_brightness),
            active = autoBrightness,
            onClick = {
                BrightnessControlHelper.applyAutoBrightness(context, ToggleMode.TOGGLE)?.let {
                    autoBrightness = it
                }
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.DarkMode,
            label = stringResource(R.string.av_center_dark_mode),
            active = darkMode,
            onClick = {
                BrightnessControlHelper.applyDarkMode(context, ToggleMode.TOGGLE)?.let {
                    darkMode = it
                }
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.BrightnessLow,
            label = stringResource(R.string.av_center_extra_dim),
            active = optics.extraDimEnabled,
            onClick = {
                DisplayEyeCareEngine.applyExtraDim(context, !optics.extraDimEnabled, optics.extraDimLevel)
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.NightlightRound,
            label = stringResource(R.string.av_center_eye_care),
            active = optics.eyeCareEnabled,
            onClick = {
                DisplayEyeCareEngine.applyEyeCare(context, !optics.eyeCareEnabled, optics.eyeCareKelvin)
            },
            modifier = Modifier.weight(1f),
        )
    }

    AvSectionBox(title = stringResource(R.string.av_center_section_brightness)) {
        AvSliderItem(
            label = stringResource(R.string.av_center_brightness),
            valueText = "${(brightness * 100).roundToInt()}%",
            value = brightness,
            onValueChange = { next ->
                brightnessDragging = true
                brightness = next
                BrightnessControlHelper.writeBrightnessFraction(
                    context = context,
                    fraction = next,
                    duringGesture = false,
                    commitAutoAdj = true,
                    includeShell = false,
                )
            },
            onValueChangeFinished = {
                brightnessDragging = false
                lastBrightnessAdjustAtMs = SystemClock.elapsedRealtime()
            },
        )
        AvSwitchLine(
            title = stringResource(R.string.av_center_auto_reset_title),
            checked = optics.autoResetEnabled,
            onCheckedChange = { enabled ->
                DisplayOpticsStore.update(context) { it.copy(autoResetEnabled = enabled) }
            },
        )
        if (optics.autoResetEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AvSelectableChip(
                    label = stringResource(R.string.av_center_reset_screen_off),
                    selected = optics.autoResetOnScreenOff,
                    onClick = {
                        DisplayOpticsStore.update(context) { it.copy(autoResetOnScreenOff = !it.autoResetOnScreenOff) }
                    },
                    modifier = Modifier.weight(1f),
                )
                AvSelectableChip(
                    label = stringResource(R.string.av_center_reset_app_switch),
                    selected = optics.autoResetOnAppSwitch,
                    onClick = {
                        DisplayOpticsStore.update(context) { it.copy(autoResetOnAppSwitch = !it.autoResetOnAppSwitch) }
                    },
                    modifier = Modifier.weight(1f),
                )
                AvSelectableChip(
                    label = stringResource(R.string.av_center_reset_recents),
                    selected = optics.autoResetOnRecentsClose,
                    onClick = {
                        DisplayOpticsStore.update(context) { it.copy(autoResetOnRecentsClose = !it.autoResetOnRecentsClose) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    AvSectionBox(title = stringResource(R.string.av_center_section_optics)) {
        Text(
            text = stringResource(R.string.av_center_below_zero_label),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val targets = listOf(
                BelowZeroScrubTarget.NONE to R.string.av_center_target_none,
                BelowZeroScrubTarget.EXTRA_DIM to R.string.av_center_extra_dim,
                BelowZeroScrubTarget.EYE_CARE to R.string.av_center_eye_care,
                BelowZeroScrubTarget.SMART_PIXELS to R.string.av_center_smart_pixels,
            )
            targets.forEach { (target, labelRes) ->
                AvSelectableChip(
                    label = stringResource(labelRes),
                    selected = optics.belowZeroTarget == target,
                    onClick = {
                        DisplayOpticsStore.update(context) { it.copy(belowZeroTarget = target) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (optics.extraDimEnabled) {
            AvSliderItem(
                label = stringResource(R.string.av_center_extra_dim),
                valueText = "${optics.extraDimLevel}%",
                value = optics.extraDimLevel.toFloat(),
                valueRange = 10f..90f,
                onValueChange = { level ->
                    DisplayEyeCareEngine.applyExtraDim(context, true, level.roundToInt())
                },
            )
        }

        if (optics.eyeCareEnabled) {
            val minK = DisplayEyeCareEngine.MIN_KELVIN.toFloat()
            val maxK = DisplayEyeCareEngine.MAX_KELVIN.toFloat()
            val warmth = ((maxK - optics.eyeCareKelvin) / (maxK - minK)).coerceIn(0f, 1f)
            AvSliderItem(
                label = stringResource(R.string.av_center_eye_care_temp),
                valueText = "${optics.eyeCareKelvin}K",
                value = warmth,
                valueRange = 0f..1f,
                onValueChange = { frac ->
                    val nextK = (maxK - frac * (maxK - minK)).roundToInt()
                    DisplayEyeCareEngine.applyEyeCare(context, true, nextK)
                },
            )
        }

        AvSwitchLine(
            title = stringResource(R.string.av_center_smart_pixels),
            checked = optics.smartPixelsEnabled,
            onCheckedChange = { enabled ->
                SmartPixelsOverlay.setEnabled(context, enabled, optics.smartPixelsPct)
            },
        )
        if (optics.smartPixelsEnabled) {
            AvSliderItem(
                label = stringResource(R.string.av_center_smart_pixels_density),
                valueText = "${optics.smartPixelsPct}%",
                value = optics.smartPixelsPct.toFloat(),
                valueRange = 5f..85f,
                onValueChange = { pct ->
                    SmartPixelsOverlay.setEnabled(context, true, pct.roundToInt())
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(1, 2, 4).forEach { block ->
                    AvSelectableChip(
                        label = "${block}×${block}",
                        selected = optics.smartPixelsBlockSize == block,
                        onClick = { SmartPixelsOverlay.setBlockSize(context, block) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AvQuickPill(
            icon = Icons.Default.ScreenRotation,
            label = stringResource(R.string.av_center_auto_rotate),
            active = autoRotate,
            onClick = {
                QuickToolsHelper.applyAutoRotate(context, ToggleMode.TOGGLE)?.let {
                    autoRotate = it
                }
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.ZoomIn,
            label = stringResource(R.string.av_center_magnifier),
            active = false,
            onClick = {
                onDismiss()
                val dm = context.resources.displayMetrics
                SystemMagnifierController.toggle(dm.widthPixels / 2f, dm.heightPixels / 2f)
            },
            modifier = Modifier.weight(1f),
        )
        AvQuickPill(
            icon = Icons.Default.Refresh,
            label = stringResource(R.string.av_center_reset_auto_brightness),
            active = false,
            onClick = {
                DisplayEyeCareEngine.restoreAutoBrightness(context)
                autoBrightness = true
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AvSectionBox(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        content()
    }
}

@Composable
private fun AvQuickPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val fg = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AvSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        MiuixTheme.colorScheme.surface.copy(alpha = 0.5f)
    }
    val fg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AvSwitchLine(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AvSliderItem(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
