package com.slideindex.app.remind

import android.content.Context

/**
 * 提醒排程的运行态镜像：分钟数 → 触发时间（墙钟毫秒）。
 *
 * 为什么需要它：
 * - 倒计时通知要按 deadline 显示剩余时间，而 `PendingIntent` 只能判断"存在"、读不回触发时间；
 * - 开机 / 应用更新后 `AlarmManager` 里的闹钟会丢，靠它补排；
 * - 到点后要能清掉记录，避免 `isPending` 一直为 true（选择器会一直显示"取消"）。
 *
 * 不是用户设置：不参与备份，理由登记在 `SettingsStorageAudit`。
 */
internal class RemindPendingStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun put(minutes: Int, deadlineMs: Long) {
        prefs.edit().putLong(key(minutes), deadlineMs).commit()
    }

    fun remove(minutes: Int) {
        prefs.edit().remove(key(minutes)).commit()
    }

    fun get(minutes: Int): Long = prefs.getLong(key(minutes), 0L)

    /** 所有未过期的排程；已过期的直接忽略（由到点路径/补排自行清理）。 */
    fun all(): Map<Int, Long> = prefs.all.mapNotNull { (rawKey, value) ->
        val minutes = rawKey.removePrefix(KEY_PREFIX).toIntOrNull() ?: return@mapNotNull null
        val deadline = (value as? Long) ?: return@mapNotNull null
        if (deadline <= 0L) null else minutes to deadline
    }.toMap()

    companion object {
        const val PREFS_NAME = "remind_pending"

        private const val KEY_PREFIX = "m"

        private fun key(minutes: Int): String = "$KEY_PREFIX$minutes"
    }
}
