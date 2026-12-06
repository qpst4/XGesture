package com.slideindex.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.slideindex.app.notification.CountdownNotification
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.service.SlideIndexAccessibilityWatchdog

/**
 * 「屏幕常亮中」通知上的「解除」按钮。
 *
 * 服务还活着就交给它释放 WakeLock（同时会撤掉通知）；服务已经不在时锁也随实例消失，
 * 这里只清理可能残留的通知，避免通知栏留下一个永远撤不掉的假状态。
 */
class KeepScreenOnNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISABLE) return
        val released = SlideIndexAccessibilityService.disableKeepScreenOnFromNotification()
        if (!released) {
            CountdownNotification.cancel(
                context,
                SlideIndexAccessibilityWatchdog.KEEP_SCREEN_ON_NOTIFICATION_ID,
            )
        }
    }

    companion object {
        const val ACTION_DISABLE = "com.slideindex.app.action.DISABLE_KEEP_SCREEN_ON"
    }
}
