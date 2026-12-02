package com.slideindex.app.overlay.movescreen

import android.content.Context

/**
 * 「移动屏幕」设置。沿用仓库里 Magnifier / PageScroll 这类动作的 SharedPreferences 方案，
 * 不塞进 AppSettings（避免为一个标量改动跨进程设置快照）。
 *
 * 备份由 `SettingsBackupExternalStore.MOVE_SCREEN`（`move_screen`）负责；
 * “哪些存储不备份”统一登记在 `SettingsStorageAudit`，不要在注释里另写一套结论。
 */
object MoveScreenPrefs {

    const val PREFS_NAME = "move_screen"
    private const val KEY_RATE = "rate"
    private const val KEY_HOVER_DELAY_MS = "hover_delay_ms"
    private const val KEY_POPUP_ENABLED = "popup_enabled"

    const val DEFAULT_RATE = 3f
    const val MIN_RATE = 1f
    const val MAX_RATE = 6f

    const val DEFAULT_HOVER_DELAY_MS = 600L
    const val MIN_HOVER_DELAY_MS = 300L
    const val MAX_HOVER_DELAY_MS = 1000L

    /** 旧版固定的悬停判定半径；不暴露给用户。 */
    const val HOVER_RADIUS_DP = 12f

    fun read(context: Context): MoveScreenSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return MoveScreenSettings(
            rate = prefs.getFloat(KEY_RATE, DEFAULT_RATE).coerceIn(MIN_RATE, MAX_RATE),
            hoverDelayMs = prefs.getLong(KEY_HOVER_DELAY_MS, DEFAULT_HOVER_DELAY_MS)
                .coerceIn(MIN_HOVER_DELAY_MS, MAX_HOVER_DELAY_MS),
            popupEnabled = prefs.getBoolean(KEY_POPUP_ENABLED, true),
        )
    }

    fun save(context: Context, settings: MoveScreenSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_RATE, settings.rate.coerceIn(MIN_RATE, MAX_RATE))
            .putLong(
                KEY_HOVER_DELAY_MS,
                settings.hoverDelayMs.coerceIn(MIN_HOVER_DELAY_MS, MAX_HOVER_DELAY_MS),
            )
            .putBoolean(KEY_POPUP_ENABLED, settings.popupEnabled)
            .apply()
    }
}
