package com.slideindex.app.message

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.slideindex.app.MainActivity
import com.slideindex.app.R
import com.slideindex.app.widget.component.NotificationCenterFloatOverlayWindow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 消息提醒手势动作「打开通知聚合」的落地点。
 *
 * 浮窗宿主（[NotificationCenterFloatOverlayWindow]）只接受主线程调用、且没有悬浮窗权限时返回 false，
 * 这里统一负责线程切换与兜底：浮窗打不开就打开 App 内通知历史页（扩展 tab → 消息中心 → 通知历史），
 * 连页面都起不来才弹提示，和「点开就一定有反馈」的其它动作保持一致。
 */
@Singleton
class AppMessageNotificationCenterPort @Inject constructor() : MessageNotificationCenterPort {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun openNotificationCenter(context: Context): Boolean {
        val appContext = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showOrFallback(appContext)
        } else {
            mainHandler.post { showOrFallback(appContext) }
        }
        return true
    }

    private fun showOrFallback(context: Context) {
        if (NotificationCenterFloatOverlayWindow.show(context)) return
        Log.w(TAG, "Notification center overlay unavailable, falling back to history page")
        if (openNotificationHistoryPage(context)) return
        runCatching {
            Toast.makeText(
                context,
                R.string.message_action_open_notification_center_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun openNotificationHistoryPage(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_NOTIFICATION_HISTORY
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
        )
        true
    }.getOrElse { error ->
        Log.w(TAG, "Failed to open notification history page", error)
        false
    }

    private companion object {
        const val TAG = "MsgNotificationCenter"
    }
}
