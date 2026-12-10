package com.slideindex.app.widget.component

import android.content.Context

/**
 * 「运行情况」微件的本地配置与跨实例排序记忆。
 *
 * 存储：SharedPreferences `running_status_prefs`，已登记在 `SettingsBackupExternalStore.RUNNING_STATUS`，
 * 随设置备份一起导出/恢复（`AGENTS` 第八条：新增持久化必须在备份表登记）。
 */
object RunningStatusPrefs {

    const val PREFS_NAME = "running_status_prefs"

    const val CLICK_FULLSCREEN = 0
    const val CLICK_FREE_WINDOW = 1
    const val CLICK_APP_DETAILS = 2
    const val CLICK_FORCE_STOP = 3

    const val SORT_COLUMN_MEMORY = -1
    const val SORT_COLUMN_NAME = 0
    const val SORT_COLUMN_CPU = 1
    const val SORT_COLUMN_RAM = 2

    private const val KEY_DEFAULT_CLICK = "default_click"
    private const val KEY_SHOW_SYSTEM = "show_system"
    private const val KEY_SORT_COLUMN = "sort_column"
    private const val KEY_SORT_ASCENDING = "sort_ascending"

    /** 跨实例排序记忆（仅运行期生效，不落盘，与原版 `z06.e`/`z06.f` 一致）。 */
    @Volatile
    var rememberedSortColumn: Int = SORT_COLUMN_MEMORY

    @Volatile
    var rememberedSortAscending: Boolean = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun defaultClick(context: Context): Int =
        prefs(context).getInt(KEY_DEFAULT_CLICK, CLICK_FULLSCREEN)
            .coerceIn(CLICK_FULLSCREEN, CLICK_FORCE_STOP)

    fun setDefaultClick(context: Context, action: Int) {
        prefs(context).edit()
            .putInt(KEY_DEFAULT_CLICK, action.coerceIn(CLICK_FULLSCREEN, CLICK_FORCE_STOP))
            .apply()
    }

    fun showSystem(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_SYSTEM, false)

    fun setShowSystem(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_SYSTEM, show).apply()
    }

    fun sortColumn(context: Context): Int =
        prefs(context).getInt(KEY_SORT_COLUMN, SORT_COLUMN_MEMORY)
            .coerceIn(SORT_COLUMN_MEMORY, SORT_COLUMN_RAM)

    fun setSortColumn(context: Context, column: Int) {
        prefs(context).edit()
            .putInt(KEY_SORT_COLUMN, column.coerceIn(SORT_COLUMN_MEMORY, SORT_COLUMN_RAM))
            .apply()
    }

    fun sortAscending(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SORT_ASCENDING, false)

    fun setSortAscending(context: Context, ascending: Boolean) {
        prefs(context).edit().putBoolean(KEY_SORT_ASCENDING, ascending).apply()
    }
}
