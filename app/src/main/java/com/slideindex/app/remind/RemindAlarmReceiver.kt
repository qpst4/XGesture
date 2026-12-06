package com.slideindex.app.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.slideindex.app.notification.CountdownNotification

class RemindAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 1)
        // 到点：先撤倒计时、清掉排程镜像与 PendingIntent，再拉起响铃服务。
        // 不 cancel 的话 `isPending` 会一直为 true，选择器会一直显示「取消」。
        CountdownNotification.cancel(
            context,
            RemindAlarmScheduler.countdownNotificationId(minutes),
        )
        RemindAlarmScheduler.clearFiredPending(context, minutes)
        val serviceIntent = Intent(context, RemindAlarmService::class.java).apply {
            putExtra(EXTRA_MINUTES, minutes)
        }
        context.startForegroundService(serviceIntent)
    }

    companion object {
        const val ACTION_REMIND = "com.slideindex.app.action.REMIND"
        const val EXTRA_MINUTES = "extra_minutes"
    }
}
