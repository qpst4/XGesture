package com.slideindex.app.remind

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.notification.CountdownNotification

object RemindAlarmScheduler {
    const val MIN_MINUTES = 1

    /** 上限 24 小时：与需求一致，也避免 PendingIntent 的分钟数身份溢出。 */
    const val MAX_MINUTES = 24 * 60

    val PRESET_MINUTES = com.slideindex.app.settings.RemindPresets.DEFAULT

    private const val REQUEST_CODE_BASE = 4000
    private const val CANCEL_REQUEST_CODE_BASE = 6000
    private const val COUNTDOWN_NOTIFY_ID_BASE = 5100
    private const val CHANNEL_ID = "gesture_remind_ring"

    fun clampMinutes(minutes: Int): Int = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)

    /** 倒计时通知 id：与响铃通知（5000+分钟）错开，避免到点时两条互相覆盖。 */
    fun countdownNotificationId(minutes: Int): Int =
        COUNTDOWN_NOTIFY_ID_BASE + clampMinutes(minutes)

    fun isPending(context: Context, minutes: Int): Boolean {
        val safeMinutes = clampMinutes(minutes)
        val deadline = RemindPendingStore(context).get(safeMinutes)
        return deadline > System.currentTimeMillis()
    }

    fun toggle(context: Context, minutes: Int): Boolean {
        val safeMinutes = clampMinutes(minutes)
        if (isPending(context, safeMinutes)) {
            cancel(context, safeMinutes)
            Toast.makeText(
                context,
                context.getString(R.string.gesture_remind_cancelled, safeMinutes),
                Toast.LENGTH_SHORT
            ).show()
            return true
        }
        val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L
        val scheduled = schedule(context, safeMinutes, triggerAt, repostCountdown = true)
        if (scheduled) {
            Toast.makeText(
                context,
                context.getString(R.string.gesture_remind_scheduled, safeMinutes),
                Toast.LENGTH_SHORT
            ).show()
        }
        return scheduled
    }

    /** 取消排程 + 清镜像 + 撤倒计时通知。用于选择器「取消」与通知上的「取消」。 */
    fun cancel(context: Context, minutes: Int): Boolean {
        val safeMinutes = clampMinutes(minutes)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = pendingIntent(
            context,
            safeMinutes,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            runCatching { alarmManager?.cancel(pendingIntent) }
            runCatching { pendingIntent.cancel() }
        }
        RemindPendingStore(context).remove(safeMinutes)
        CountdownNotification.cancel(context, countdownNotificationId(safeMinutes))
        return pendingIntent != null
    }

    /**
     * 到点后只清 PendingIntent 与镜像，不动通知（响铃通知由服务接管）。
     *
     * 以前到点后没有任何地方 cancel 这个 PendingIntent，`isPending` 会一直为 true，
     * 再次打开时长浮层仍显示「取消 N 分钟」。
     */
    fun clearFiredPending(context: Context, minutes: Int) {
        val safeMinutes = clampMinutes(minutes)
        RemindPendingStore(context).remove(safeMinutes)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = pendingIntent(
            context,
            safeMinutes,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager?.cancel(pendingIntent) }
        runCatching { pendingIntent.cancel() }
    }

    /** 开机 / 应用更新 / 改时间后按镜像补排。 */
    internal fun reschedule(context: Context, minutes: Int, triggerAt: Long): Boolean {
        val safeMinutes = clampMinutes(minutes)
        if (triggerAt <= System.currentTimeMillis()) {
            return schedule(context, safeMinutes, System.currentTimeMillis() + 1_000L, repostCountdown = false)
        }
        return schedule(context, safeMinutes, triggerAt, repostCountdown = true)
    }

    /** 错过了触发时间（关机期间到点）：尽快响一次，不再挂倒计时。 */
    internal fun fireNow(context: Context, minutes: Int): Boolean =
        schedule(
            context,
            clampMinutes(minutes),
            System.currentTimeMillis() + 1_000L,
            repostCountdown = false,
        )

    private fun schedule(
        context: Context,
        safeMinutes: Int,
        triggerAt: Long,
        repostCountdown: Boolean,
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val scheduleIntent = pendingIntent(
            context,
            safeMinutes,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return false
        if (!alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, scheduleIntent)
        } else {
            scheduleExactAlarm(alarmManager, triggerAt, scheduleIntent)
        }
        RemindPendingStore(context).put(safeMinutes, triggerAt)
        if (repostCountdown) {
            postCountdownNotification(context, safeMinutes, triggerAt)
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun scheduleExactAlarm(
        alarmManager: AlarmManager,
        triggerAt: Long,
        scheduleIntent: PendingIntent,
    ) {
        runCatching {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, scheduleIntent)
        }.onFailure {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, scheduleIntent)
        }
    }

    private fun postCountdownNotification(context: Context, minutes: Int, deadline: Long) {
        val cancelIntent = Intent(context, RemindCancelReceiver::class.java).apply {
            action = RemindCancelReceiver.ACTION_CANCEL
            putExtra(RemindAlarmReceiver.EXTRA_MINUTES, minutes)
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(
            context,
            CANCEL_REQUEST_CODE_BASE + minutes,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        CountdownNotification.post(
            context = context,
            id = countdownNotificationId(minutes),
            channelId = CHANNEL_ID,
            channelName = context.getString(R.string.gesture_remind_channel_name),
            title = context.getString(R.string.countdown_remind_title),
            text = context.getString(R.string.countdown_remind_text, minutes),
            deadlineMs = deadline,
            actions = listOf(
                CountdownNotification.Action(
                    iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                    title = context.getString(R.string.countdown_remind_cancel),
                    pendingIntent = cancelPendingIntent,
                ),
            ),
        )
    }

    private fun pendingIntent(context: Context, minutes: Int, flags: Int): PendingIntent? {
        val intent = Intent(context, RemindAlarmReceiver::class.java).apply {
            action = RemindAlarmReceiver.ACTION_REMIND
            putExtra(RemindAlarmReceiver.EXTRA_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BASE + minutes,
            intent,
            flags
        )
    }
}
