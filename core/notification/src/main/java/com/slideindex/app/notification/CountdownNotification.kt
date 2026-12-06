package com.slideindex.app.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 「进行中状态」通知：带倒计时的常驻通知。
 *
 * 适用场景：有一个明确的截止时间、需要让用户随时看到剩余时间、并且能一键取消/关闭。
 * 目前用于「N 分钟后提醒」与「屏幕常亮」两处，避免各写一套 builder 与权限判断。
 *
 * 倒计时用系统 Chronometer（`setUsesChronometer + setChronometerCountDown`）：
 * SystemUI 每秒自绘，App 不需要定时唤醒，也不要用每秒 `notify()` 轮询。
 *
 * 约束：
 * - 只负责「发/撤/查」，不持有时长状态；deadline 由调用方持久化与对账。
 * - 通知权限被关时静默返回 false，调用方自行决定是否退化为 Toast。
 */
object CountdownNotification {

    /** 通知上的一个按钮。 */
    data class Action(
        val iconRes: Int,
        val title: CharSequence,
        val pendingIntent: PendingIntent,
    )

    /**
     * 发一条倒计时通知。
     *
     * @param deadlineMs 截止时间（墙钟毫秒），Chronometer 以它为 0 点倒计时。
     * @param timeoutAfterMs >0 时到点自动撤掉（用于「到期即失效」的状态通知）。
     */
    fun post(
        context: Context,
        id: Int,
        channelId: String,
        channelName: CharSequence,
        title: CharSequence,
        text: CharSequence,
        deadlineMs: Long,
        actions: List<Action> = emptyList(),
        timeoutAfterMs: Long = 0L,
        smallIcon: Int = android.R.drawable.ic_dialog_info,
    ): Boolean {
        if (!canPost(context)) return false
        val appContext = context.applicationContext
        ensureChannel(appContext, channelId, channelName)
        val builder = NotificationCompat.Builder(appContext, channelId)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(smallIcon)
            .setWhen(deadlineMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (timeoutAfterMs > 0L) builder.setTimeoutAfter(timeoutAfterMs)
        actions.forEach { builder.addAction(it.iconRes, it.title, it.pendingIntent) }
        return runCatching {
            NotificationManagerCompat.from(appContext).notify(id, builder.build())
            true
        }.getOrDefault(false)
    }

    fun cancel(context: Context, id: Int) {
        runCatching {
            NotificationManagerCompat.from(context.applicationContext).cancel(id)
        }
    }

    /** 该 id 的通知当前是否还在通知栏（用于进程重启后的状态对账）。 */
    fun isActive(context: Context, id: Int): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching {
            manager.activeNotifications.any {
                it.id == id && it.packageName == context.packageName
            }
        }.getOrDefault(false)
    }

    /** 剩余毫秒；已过期返回 0。 */
    fun remainingMs(deadlineMs: Long, nowMs: Long = System.currentTimeMillis()): Long =
        (deadlineMs - nowMs).coerceAtLeast(0L)

    /** 通知权限 + 通知总开关；任一不可用就不发，避免静默"发了但看不见"。 */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context.applicationContext).areNotificationsEnabled()
    }

    private fun ensureChannel(context: Context, id: String, name: CharSequence) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, name, NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        runCatching { manager.createNotificationChannel(channel) }
    }
}
