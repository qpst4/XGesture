package com.slideindex.app.util

import android.content.Context

/**
 * 音量同步算法开关（条面板音量条与内置「滑动调节音量」共用）。
 *
 * 默认关闭，保留半屏滑动行程和异步写入队列。
 * 开启后按系统音量范围换算档位，直接写入并回读，最多再修正一步。
 */
object VolumeSyncAlgorithmStore {
    internal const val PREFS = "volume_sync_algorithm"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}
