package com.slideindex.app.display

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 侧滑调亮度跌破 0% 后无缝接力的光学/护眼目标。
 */
enum class BelowZeroScrubTarget(val id: String) {
    NONE("none"),
    EXTRA_DIM("extra_dim"),
    EYE_CARE("eye_care"),
    SMART_PIXELS("smart_pixels"),
    ;

    companion object {
        fun fromId(raw: String?): BelowZeroScrubTarget =
            entries.firstOrNull { it.id == raw } ?: NONE
    }
}

data class DisplayOpticsConfig(
    val autoResetEnabled: Boolean = false,
    val autoResetOnScreenOff: Boolean = true,
    val autoResetOnAppSwitch: Boolean = false,
    val autoResetOnRecentsClose: Boolean = false,
    val autoResetMediaPackages: Set<String> = emptySet(),
    val belowZeroTarget: BelowZeroScrubTarget = BelowZeroScrubTarget.NONE,
    val extraDimEnabled: Boolean = false,
    val extraDimLevel: Int = 40,
    val eyeCareEnabled: Boolean = false,
    val eyeCareKelvin: Int = DisplayEyeCareEngine.DEFAULT_KELVIN,
    val smartPixelsEnabled: Boolean = false,
    val smartPixelsPct: Int = 25,
    val smartPixelsBlockSize: Int = 1,
    val smartPixelsDisableOnCast: Boolean = true,
)

/**
 * 音视控制中心「显示与护眼」持久化偏好（Clean-Room 实现）。
 */
object DisplayOpticsStore {
    internal const val PREFS_NAME = "display_optics_prefs"

    private const val KEY_AUTO_RESET_ENABLED = "auto_reset_enabled"
    private const val KEY_AUTO_RESET_SCREEN_OFF = "auto_reset_screen_off"
    private const val KEY_AUTO_RESET_APP_SWITCH = "auto_reset_app_switch"
    private const val KEY_AUTO_RESET_RECENTS_CLOSE = "auto_reset_recents_close"
    private const val KEY_AUTO_RESET_MEDIA_PACKAGES = "auto_reset_media_packages"
    private const val KEY_BELOW_ZERO_TARGET = "below_zero_target"
    private const val KEY_EXTRA_DIM_ENABLED = "extra_dim_enabled"
    private const val KEY_EXTRA_DIM_LEVEL = "extra_dim_level"
    private const val KEY_EYE_CARE_ENABLED = "eye_care_enabled"
    private const val KEY_EYE_CARE_KELVIN = "eye_care_kelvin"
    private const val KEY_SMART_PIXELS_ENABLED = "smart_pixels_enabled"
    private const val KEY_SMART_PIXELS_PCT = "smart_pixels_pct"
    private const val KEY_SMART_PIXELS_BLOCK_SIZE = "smart_pixels_block_size"
    private const val KEY_SMART_PIXELS_DISABLE_ON_CAST = "smart_pixels_disable_on_cast"

    private val _state = MutableStateFlow(DisplayOpticsConfig())
    val state: StateFlow<DisplayOpticsConfig> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): DisplayOpticsConfig {
        if (!loaded) {
            reload(context)
        }
        return _state.value
    }

    fun reload(context: Context): DisplayOpticsConfig {
        val p = prefs(context)
        val config = DisplayOpticsConfig(
            autoResetEnabled = p.getBoolean(KEY_AUTO_RESET_ENABLED, false),
            autoResetOnScreenOff = p.getBoolean(KEY_AUTO_RESET_SCREEN_OFF, true),
            autoResetOnAppSwitch = p.getBoolean(KEY_AUTO_RESET_APP_SWITCH, false),
            autoResetOnRecentsClose = p.getBoolean(KEY_AUTO_RESET_RECENTS_CLOSE, false),
            autoResetMediaPackages = p.getStringSet(KEY_AUTO_RESET_MEDIA_PACKAGES, emptySet())
                ?.toSet().orEmpty(),
            belowZeroTarget = BelowZeroScrubTarget.fromId(
                p.getString(KEY_BELOW_ZERO_TARGET, BelowZeroScrubTarget.NONE.id),
            ),
            extraDimEnabled = p.getBoolean(KEY_EXTRA_DIM_ENABLED, false),
            extraDimLevel = p.getInt(KEY_EXTRA_DIM_LEVEL, 40).coerceIn(10, 90),
            eyeCareEnabled = p.getBoolean(KEY_EYE_CARE_ENABLED, false),
            eyeCareKelvin = p.getInt(KEY_EYE_CARE_KELVIN, DisplayEyeCareEngine.DEFAULT_KELVIN)
                .coerceIn(DisplayEyeCareEngine.MIN_KELVIN, DisplayEyeCareEngine.MAX_KELVIN),
            smartPixelsEnabled = p.getBoolean(KEY_SMART_PIXELS_ENABLED, false),
            smartPixelsPct = p.getInt(KEY_SMART_PIXELS_PCT, 25).coerceIn(5, 85),
            smartPixelsBlockSize = normalizeBlockSize(p.getInt(KEY_SMART_PIXELS_BLOCK_SIZE, 1)),
            smartPixelsDisableOnCast = p.getBoolean(KEY_SMART_PIXELS_DISABLE_ON_CAST, true),
        )
        loaded = true
        _state.value = config
        return config
    }

    fun update(context: Context, transform: (DisplayOpticsConfig) -> DisplayOpticsConfig): DisplayOpticsConfig {
        val next = transform(read(context)).let {
            it.copy(
                extraDimLevel = it.extraDimLevel.coerceIn(10, 90),
                eyeCareKelvin = it.eyeCareKelvin.coerceIn(
                    DisplayEyeCareEngine.MIN_KELVIN,
                    DisplayEyeCareEngine.MAX_KELVIN,
                ),
                smartPixelsPct = it.smartPixelsPct.coerceIn(5, 85),
                smartPixelsBlockSize = normalizeBlockSize(it.smartPixelsBlockSize),
            )
        }
        prefs(context).edit()
            .putBoolean(KEY_AUTO_RESET_ENABLED, next.autoResetEnabled)
            .putBoolean(KEY_AUTO_RESET_SCREEN_OFF, next.autoResetOnScreenOff)
            .putBoolean(KEY_AUTO_RESET_APP_SWITCH, next.autoResetOnAppSwitch)
            .putBoolean(KEY_AUTO_RESET_RECENTS_CLOSE, next.autoResetOnRecentsClose)
            .putStringSet(KEY_AUTO_RESET_MEDIA_PACKAGES, next.autoResetMediaPackages)
            .putString(KEY_BELOW_ZERO_TARGET, next.belowZeroTarget.id)
            .putBoolean(KEY_EXTRA_DIM_ENABLED, next.extraDimEnabled)
            .putInt(KEY_EXTRA_DIM_LEVEL, next.extraDimLevel)
            .putBoolean(KEY_EYE_CARE_ENABLED, next.eyeCareEnabled)
            .putInt(KEY_EYE_CARE_KELVIN, next.eyeCareKelvin)
            .putBoolean(KEY_SMART_PIXELS_ENABLED, next.smartPixelsEnabled)
            .putInt(KEY_SMART_PIXELS_PCT, next.smartPixelsPct)
            .putInt(KEY_SMART_PIXELS_BLOCK_SIZE, next.smartPixelsBlockSize)
            .putBoolean(KEY_SMART_PIXELS_DISABLE_ON_CAST, next.smartPixelsDisableOnCast)
            .apply()
        loaded = true
        _state.value = next
        return next
    }

    internal fun normalizeBlockSize(raw: Int): Int = when {
        raw >= 4 -> 4
        raw >= 2 -> 2
        else -> 1
    }
}
