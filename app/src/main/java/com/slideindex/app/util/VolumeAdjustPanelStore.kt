package com.slideindex.app.util

import android.content.Context

/**
 * 「滑动调节音量」是否在屏幕上显示调节面板。
 *
 * 与 [BrightnessAdjustPanelStore] 同层：都是滑杆的全局偏好，用轻量 SharedPreferences，
 * 避免为了一个布尔拉整份设置快照。关闭后只是不画面板，音量写入链路照旧。
 *
 * 备份由 `SettingsBackupExternalStore.VOLUME_ADJUST_PANEL`（`volume_adjust_panel`）负责。
 */
object VolumeAdjustPanelStore {
    internal const val PREFS = "volume_adjust_panel"
    private const val KEY_VISIBLE = "visible"

    fun isPanelVisible(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_VISIBLE, true)

    fun setPanelVisible(context: Context, visible: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VISIBLE, visible)
            .apply()
    }
}
