package com.slideindex.app.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 提醒的开机 / 更新 / 改时间补排入口。
 *
 * `AlarmManager` 里的闹钟在重启后会丢；镜像里还留着 deadline。未来的重新排上，
 * 已经错过的立刻补响一次（否则用户会以为提醒被吞了）。
 */
class RemindBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        val now = System.currentTimeMillis()
        RemindPendingStore(context).all().forEach { (minutes, deadline) ->
            if (deadline <= now) {
                RemindAlarmScheduler.fireNow(context, minutes)
            } else {
                RemindAlarmScheduler.reschedule(context, minutes, deadline)
            }
        }
    }
}
