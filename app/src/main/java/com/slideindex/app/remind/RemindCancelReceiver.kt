package com.slideindex.app.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 倒计时通知上的「取消」。
 *
 * 没有这个入口时，用户只能重新打开时长浮层、再点同一档才能取消；通知上的按钮更直接。
 */
class RemindCancelReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CANCEL) return
        val minutes = intent.getIntExtra(RemindAlarmReceiver.EXTRA_MINUTES, 0)
        if (minutes <= 0) return
        RemindAlarmScheduler.cancel(context, minutes)
    }

    companion object {
        const val ACTION_CANCEL = "com.slideindex.app.action.CANCEL_REMIND"
    }
}
