package com.slideindex.app.widget.component

import android.content.Context
import android.content.SharedPreferences

/**
 * 通知聚合微件的本地配置。
 *
 * 存储：SharedPreferences `notification_center_prefs`，已登记在
 * `SettingsBackupExternalStore.NOTIFICATION_CENTER`，随设置备份一起导出/恢复
 * （`AGENTS` 第八条：新增持久化必须在备份表登记）。
 */
object NotificationCenterPrefs {

    const val PREFS_NAME = "notification_center_prefs"

    /** 排序方式 · 平铺事件（默认）：不显示底部来源条，全部通知按时间倒序排成一条时间线。 */
    const val LAYOUT_MODE_FLAT = 0

    /** 排序方式 · 按应用分类：显示底部来源条（全部 / 各应用 / 清除），列表按所选来源过滤。 */
    const val LAYOUT_MODE_BY_APP = 1

    /** 单击打开方式 · 全屏（默认）：普通启动目标页。 */
    const val CLICK_OPEN_FULLSCREEN = 0

    /** 单击打开方式 · 窗口：用系统自由窗口（freeform）打开；ROM 不支持时回退全屏。 */
    const val CLICK_OPEN_WINDOW = 1

    private const val KEY_ONLY_REMINDER_APPS = "only_reminder_apps"
    private const val KEY_LAYOUT_MODE = "layout_mode"
    private const val KEY_CLICK_OPEN_MODE = "click_open_mode"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 「仅显示允许提醒的应用」；默认开。 */
    fun onlyReminderApps(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONLY_REMINDER_APPS, true)

    fun setOnlyReminderApps(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONLY_REMINDER_APPS, value).apply()
    }

    /** 排序方式；默认 [LAYOUT_MODE_FLAT]，落盘值不认识时也按默认处理。 */
    fun layoutMode(context: Context): Int = when (
        prefs(context).getInt(KEY_LAYOUT_MODE, LAYOUT_MODE_FLAT)
    ) {
        LAYOUT_MODE_BY_APP -> LAYOUT_MODE_BY_APP
        else -> LAYOUT_MODE_FLAT
    }

    /** 写排序方式；只接受 [LAYOUT_MODE_FLAT] / [LAYOUT_MODE_BY_APP]，其它值按平铺落盘。 */
    fun setLayoutMode(context: Context, value: Int) {
        val normalized = if (value == LAYOUT_MODE_BY_APP) LAYOUT_MODE_BY_APP else LAYOUT_MODE_FLAT
        prefs(context).edit().putInt(KEY_LAYOUT_MODE, normalized).apply()
    }

    /** 单击打开方式；默认 [CLICK_OPEN_FULLSCREEN]，落盘值不认识时也按默认处理。 */
    fun clickOpenMode(context: Context): Int = when (
        prefs(context).getInt(KEY_CLICK_OPEN_MODE, CLICK_OPEN_FULLSCREEN)
    ) {
        CLICK_OPEN_WINDOW -> CLICK_OPEN_WINDOW
        else -> CLICK_OPEN_FULLSCREEN
    }

    /** 写单击打开方式；只接受 [CLICK_OPEN_FULLSCREEN] / [CLICK_OPEN_WINDOW]，其它值按全屏落盘。 */
    fun setClickOpenMode(context: Context, value: Int) {
        val normalized = if (value == CLICK_OPEN_WINDOW) CLICK_OPEN_WINDOW else CLICK_OPEN_FULLSCREEN
        prefs(context).edit().putInt(KEY_CLICK_OPEN_MODE, normalized).apply()
    }

    /**
     * 注册同一份 prefs 的变更监听（同进程内所有宿主都会收到）。
     *
     * 设置页与卡片 ⋮ 菜单改的是同一份配置，卡片靠它即时同步排序 / 提醒应用开关。
     */
    fun registerChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    /** 注销 [registerChangeListener] 注册的监听。 */
    fun unregisterChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }
}
