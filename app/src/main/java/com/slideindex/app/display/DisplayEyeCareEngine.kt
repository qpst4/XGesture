package com.slideindex.app.display

import android.content.Context
import android.content.res.Resources
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.SecureSettingsHelper
import com.slideindex.app.util.TaskManagerUtil
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * 原生系统护眼（Eye Care）、更暗模式（Extra Dim）与自动恢复「自动亮度」引擎。
 *
 * - 护眼：优先读写 AOSP 原生 `night_display_activated` / `night_display_color_temperature`，
 *   三星机型自动适配 `blue_light_filter` / `blue_light_filter_opacity`，不叠加发黄软件滤镜；
 * - 更暗：优先读写 Android 12+ `reduce_bright_colors_activated` / `reduce_bright_colors_level`，
 *   并在开启时按需挂一层全屏穿透纯黑遮罩兜底（无特权或旧版系统也可见效）；
 * - 自动恢复自动亮度：支持息屏 / 切换 App / 从最近任务划掉指定媒体 App 时一键还原。
 */
object DisplayEyeCareEngine {
    private const val TAG = "DisplayEyeCareEngine"

    const val MIN_KELVIN = 2200
    const val MAX_KELVIN = 5000
    const val DEFAULT_KELVIN = 3400

    private const val KEY_NIGHT_DISPLAY_ACTIVATED = "night_display_activated"
    private const val KEY_NIGHT_DISPLAY_TEMP = "night_display_color_temperature"
    private const val KEY_SAMSUNG_BLF = "blue_light_filter"
    private const val KEY_SAMSUNG_BLF_OPACITY = "blue_light_filter_opacity"
    private const val KEY_SAMSUNG_BLF_ADAPTIVE = "blue_light_filter_adaptive_mode"
    private const val KEY_REDUCE_BRIGHT_ACTIVATED = "reduce_bright_colors_activated"
    private const val KEY_REDUCE_BRIGHT_LEVEL = "reduce_bright_colors_level"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DisplayEyeCare").apply { isDaemon = true }
    }

    private var extraDimOverlay: View? = null

    private fun isSamsung(): Boolean =
        Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    internal fun nativeTempFromKelvin(kelvin: Int, minNative: Int, maxNative: Int): Int {
        val clamped = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN)
        val warmth = ((MAX_KELVIN - clamped).toFloat() / (MAX_KELVIN - MIN_KELVIN).toFloat()).coerceIn(0f, 1f)
        return (maxNative - warmth * (maxNative - minNative)).roundToInt().coerceIn(minNative, maxNative)
    }

    internal fun kelvinFromNativeTemp(nativeTemp: Int, minNative: Int, maxNative: Int): Int {
        val span = (maxNative - minNative).coerceAtLeast(1)
        val warmth = ((maxNative - nativeTemp).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return (MAX_KELVIN - warmth * (MAX_KELVIN - MIN_KELVIN)).roundToInt().coerceIn(MIN_KELVIN, MAX_KELVIN)
    }

    internal fun extraDimOverlayAlpha(level: Int): Float =
        ((level.coerceIn(10, 90) / 100f) * 0.72f).coerceIn(0.05f, 0.72f)

    internal fun belowZeroExtraDimLevel(currentLevel: Int, wasEnabled: Boolean, downwardSteps: Int): Int =
        ((if (wasEnabled) currentLevel else 0) + downwardSteps.coerceAtLeast(0) * 10).coerceIn(10, 90)

    internal fun belowZeroEyeCareKelvin(currentKelvin: Int, downwardSteps: Int): Int =
        (currentKelvin - downwardSteps.coerceAtLeast(0) * 200).coerceIn(MIN_KELVIN, MAX_KELVIN)

    internal fun belowZeroSmartPixelsPct(currentPct: Int, downwardSteps: Int): Int =
        (currentPct + downwardSteps.coerceAtLeast(0) * 10).coerceIn(15, 80)

    internal fun reducedExtraDimLevel(currentLevel: Int, upwardSteps: Int): Int =
        (currentLevel - upwardSteps.coerceAtLeast(0) * 10).coerceIn(0, 90)

    private fun nightDisplayBounds(): Pair<Int, Int> {
        val res = Resources.getSystem()
        val minId = res.getIdentifier("config_nightDisplayColorTemperatureMin", "integer", "android")
        val maxId = res.getIdentifier("config_nightDisplayColorTemperatureMax", "integer", "android")
        val rawMin = if (minId != 0) runCatching { res.getInteger(minId) }.getOrDefault(2596) else 2596
        val rawMax = if (maxId != 0) runCatching { res.getInteger(maxId) }.getOrDefault(4082) else 4082
        val minVal = rawMin.coerceIn(1000, 5000)
        val maxVal = rawMax.coerceAtLeast(minVal + 200).coerceAtMost(6500)
        return minVal to maxVal
    }

    fun readSystemEyeCare(context: Context): Pair<Boolean, Int> {
        val cr = context.contentResolver
        return if (isSamsung()) {
            val enabled = runCatching { Settings.System.getInt(cr, KEY_SAMSUNG_BLF, 0) == 1 }.getOrDefault(false)
            val opacity = runCatching { Settings.System.getInt(cr, KEY_SAMSUNG_BLF_OPACITY, 5) }.getOrDefault(5)
                .coerceIn(0, 10)
            val kelvin = (MAX_KELVIN - (opacity / 10f) * (MAX_KELVIN - MIN_KELVIN)).roundToInt()
                .coerceIn(MIN_KELVIN, MAX_KELVIN)
            enabled to kelvin
        } else {
            val (minNative, maxNative) = nightDisplayBounds()
            val enabled = runCatching {
                Settings.Secure.getInt(cr, KEY_NIGHT_DISPLAY_ACTIVATED, 0) == 1
            }.getOrDefault(false)
            val nativeTemp = runCatching {
                Settings.Secure.getInt(cr, KEY_NIGHT_DISPLAY_TEMP, (minNative + maxNative) / 2)
            }.getOrDefault((minNative + maxNative) / 2)
            enabled to kelvinFromNativeTemp(nativeTemp, minNative, maxNative)
        }
    }

    fun applyEyeCare(
        context: Context,
        enabled: Boolean,
        kelvin: Int = DisplayOpticsStore.read(context).eyeCareKelvin,
        updateTemperature: Boolean = true,
    ) {
        val appCtx = context.applicationContext
        val clampedKelvin = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN)
        DisplayOpticsStore.update(appCtx) {
            it.copy(eyeCareEnabled = enabled, eyeCareKelvin = clampedKelvin)
        }
        ioExecutor.execute {
            if (isSamsung()) {
                val opacity = (((MAX_KELVIN - clampedKelvin).toFloat() / (MAX_KELVIN - MIN_KELVIN)) * 10f)
                    .roundToInt().coerceIn(0, 10)
                writeSystemSetting(appCtx, KEY_SAMSUNG_BLF, if (enabled) 1 else 0)
                if (updateTemperature && enabled) {
                    writeSystemSetting(appCtx, KEY_SAMSUNG_BLF_ADAPTIVE, 0)
                    writeSystemSetting(appCtx, KEY_SAMSUNG_BLF_OPACITY, opacity)
                }
            } else {
                val (minNative, maxNative) = nightDisplayBounds()
                writeSecureSetting(appCtx, KEY_NIGHT_DISPLAY_ACTIVATED, if (enabled) 1 else 0)
                if (updateTemperature && enabled) {
                    val nativeTemp = nativeTempFromKelvin(clampedKelvin, minNative, maxNative)
                    writeSecureSetting(appCtx, KEY_NIGHT_DISPLAY_TEMP, nativeTemp)
                }
            }
        }
    }

    fun applyExtraDim(
        context: Context,
        enabled: Boolean,
        level: Int = DisplayOpticsStore.read(context).extraDimLevel,
    ) {
        val appCtx = context.applicationContext
        val clampedLevel = level.coerceIn(10, 90)
        DisplayOpticsStore.update(appCtx) {
            it.copy(extraDimEnabled = enabled, extraDimLevel = clampedLevel)
        }
        ioExecutor.execute {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                writeSecureSetting(appCtx, KEY_REDUCE_BRIGHT_ACTIVATED, if (enabled) 1 else 0)
                if (enabled) {
                    writeSecureSetting(appCtx, KEY_REDUCE_BRIGHT_LEVEL, clampedLevel)
                }
            }
        }
        mainHandler.post { updateExtraDimOverlay(enabled, clampedLevel) }
    }

    fun disableExtraDimIfActive(context: Context) {
        if (DisplayOpticsStore.read(context).extraDimEnabled || extraDimOverlay != null) {
            applyExtraDim(context, false)
        }
    }

    /**
     * 亮度已到最低后继续下拖一档：按 Lightspeed `CruiseScrubEngine` 的步进语义
     * 连续加深选中的接力目标，而不是布尔式开关。
     */
    fun applyBelowZeroScrub(context: Context, target: BelowZeroScrubTarget, downwardSteps: Int) {
        if (downwardSteps <= 0) return
        val config = DisplayOpticsStore.read(context)
        when (target) {
            BelowZeroScrubTarget.NONE -> Unit
            BelowZeroScrubTarget.EXTRA_DIM -> {
                val next = belowZeroExtraDimLevel(config.extraDimLevel, config.extraDimEnabled, downwardSteps)
                if (!config.extraDimEnabled || next != config.extraDimLevel) {
                    applyExtraDim(context, true, next)
                }
            }
            BelowZeroScrubTarget.EYE_CARE -> {
                val next = belowZeroEyeCareKelvin(config.eyeCareKelvin, downwardSteps)
                if (!config.eyeCareEnabled || next != config.eyeCareKelvin) {
                    applyEyeCare(context, true, next)
                }
            }
            BelowZeroScrubTarget.SMART_PIXELS -> {
                val next = belowZeroSmartPixelsPct(config.smartPixelsPct, downwardSteps)
                if (!config.smartPixelsEnabled || next != config.smartPixelsPct) {
                    SmartPixelsOverlay.setEnabled(context, true, next)
                }
            }
        }
    }

    /** 更暗模式开启时，上拖一档先逐档回退更暗深度；回到 0 再关闭。 */
    fun reduceExtraDimByScrub(context: Context, upwardSteps: Int) {
        if (upwardSteps <= 0) return
        val config = DisplayOpticsStore.read(context)
        if (!config.extraDimEnabled) return
        val next = reducedExtraDimLevel(config.extraDimLevel, upwardSteps)
        if (next <= 0) {
            applyExtraDim(context, false, config.extraDimLevel)
        } else if (next != config.extraDimLevel) {
            applyExtraDim(context, true, next)
        }
    }

    fun onScreenOff(context: Context) {
        val config = DisplayOpticsStore.read(context)
        if (!config.autoResetEnabled || !config.autoResetOnScreenOff) return
        restoreAutoBrightness(context)
    }

    fun onAppSwitch(context: Context) {
        val config = DisplayOpticsStore.read(context)
        if (!config.autoResetEnabled || !config.autoResetOnAppSwitch) return
        restoreAutoBrightness(context)
    }

    fun onAppClosedFromRecents(context: Context, closedPackage: String?) {
        val config = DisplayOpticsStore.read(context)
        if (!config.autoResetEnabled || !config.autoResetOnRecentsClose) return
        val filter = config.autoResetMediaPackages
        if (filter.isEmpty() || (closedPackage != null && closedPackage in filter)) {
            restoreAutoBrightness(context)
        }
    }

    fun restoreAutoBrightness(context: Context) {
        val appCtx = context.applicationContext
        disableExtraDimIfActive(appCtx)
        ioExecutor.execute {
            runCatching {
                if (PermissionHelper.canWriteSettings(appCtx)) {
                    Settings.System.putInt(
                        appCtx.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                    )
                }
            }
            if (TaskManagerUtil.hasPermission()) {
                runCatching {
                    TaskManagerUtil.runShellCommandLine(
                        command = "cmd display reset-brightness-configuration 2>/dev/null; settings put system screen_brightness_mode 1",
                        useRoot = PrivilegeGateway.isRootMode(),
                    )
                }
            }
        }
    }

    fun registerSystemEyeCareObserver(
        context: Context,
        onChanged: (enabled: Boolean, kelvin: Int) -> Unit,
    ): ContentObserver {
        val appCtx = context.applicationContext
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                val (enabled, kelvin) = readSystemEyeCare(appCtx)
                DisplayOpticsStore.update(appCtx) {
                    it.copy(eyeCareEnabled = enabled, eyeCareKelvin = kelvin)
                }
                onChanged(enabled, kelvin)
            }
        }
        val uris = if (isSamsung()) {
            listOf(
                Settings.System.getUriFor(KEY_SAMSUNG_BLF),
                Settings.System.getUriFor(KEY_SAMSUNG_BLF_OPACITY),
            )
        } else {
            listOf(
                Settings.Secure.getUriFor(KEY_NIGHT_DISPLAY_ACTIVATED),
                Settings.Secure.getUriFor(KEY_NIGHT_DISPLAY_TEMP),
            )
        }
        uris.forEach { uri ->
            runCatching { appCtx.contentResolver.registerContentObserver(uri, false, observer) }
        }
        return observer
    }

    fun unregisterSystemEyeCareObserver(context: Context, observer: ContentObserver?) {
        observer ?: return
        runCatching { context.applicationContext.contentResolver.unregisterContentObserver(observer) }
    }

    private fun updateExtraDimOverlay(enabled: Boolean, level: Int) {
        val service = SlideIndexAccessibilityService.overlayHostContext()
        if (!enabled || service == null) {
            removeExtraDimOverlay()
            return
        }
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val alpha = extraDimOverlayAlpha(level)
        val color = Color.argb((alpha * 255).roundToInt().coerceIn(0, 200), 0, 0, 0)
        val existing = extraDimOverlay
        if (existing != null) {
            if (existing.context !== service) {
                removeExtraDimOverlay()
            } else {
                existing.setBackgroundColor(color)
                return
            }
        }
        val view = View(service).apply {
            setBackgroundColor(color)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "XGesture:ExtraDim"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            wm.addView(view, lp)
            extraDimOverlay = view
        }.onFailure {
            Log.w(TAG, "addView extra dim failed: ${it.message}")
        }
    }

    fun removeExtraDimOverlay() {
        val view = extraDimOverlay ?: return
        extraDimOverlay = null
        val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        runCatching { wm?.removeViewImmediate(view) }
    }

    private fun writeSecureSetting(context: Context, key: String, value: Int) {
        if (SecureSettingsHelper.hasWriteSecureSettings(context)) {
            runCatching { Settings.Secure.putInt(context.contentResolver, key, value) }
        } else if (TaskManagerUtil.hasPermission()) {
            runCatching {
                TaskManagerUtil.runShellCommandLine(
                    command = "settings put secure $key $value",
                    useRoot = PrivilegeGateway.isRootMode(),
                )
            }
        }
    }

    private fun writeSystemSetting(context: Context, key: String, value: Int) {
        if (PermissionHelper.canWriteSettings(context)) {
            runCatching { Settings.System.putInt(context.contentResolver, key, value) }
        } else if (TaskManagerUtil.hasPermission()) {
            runCatching {
                TaskManagerUtil.runShellCommandLine(
                    command = "settings put system $key $value",
                    useRoot = PrivilegeGateway.isRootMode(),
                )
            }
        }
    }
}
