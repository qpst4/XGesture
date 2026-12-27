package com.slideindex.app.util

import android.content.Context

/**
 * 音量同步算法开关（条面板音量条与内置「滑动调节音量」共用）。
 *
 * 开（默认）：音量按系统 150 级线性换算，一次绝对写入 + 回读 + 至多一次单步修正，
 * 显示即系统真实档位，无退避、无网格吸附、无动画；
 * 关：完整还原作者原版（半屏固定行程 + 原异步队列步进 + 原显示方式）。
 *
 * 备份由 `SettingsBackupExternalStore.VOLUME_SYNC_ALGORITHM`（`volume_sync_algorithm`）负责。
 */
object VolumeSyncAlgorithmStore {
    internal const val PREFS = "volume_sync_algorithm"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}
