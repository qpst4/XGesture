package com.slideindex.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.PowerManager
import android.app.PendingIntent
import android.view.Choreographer
import com.slideindex.app.R
import com.slideindex.app.notification.CountdownNotification
import com.slideindex.app.overlay.EdgeOverlayHost
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.GlobalOverlayDismissHelper
import com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility
import com.slideindex.app.receiver.KeepScreenOnNotificationReceiver
import com.slideindex.app.util.LockScreenState
import com.slideindex.app.util.TriggerEnvironmentState
import java.util.concurrent.atomic.AtomicInteger

internal class SlideIndexAccessibilityWatchdog(
    private val service: SlideIndexAccessibilityService,
    private val overlayHost: () -> EdgeOverlayHost?
) {
    private var wakeLock: PowerManager.WakeLock? = null
    private var keepScreenOnDeadlineMs = 0L
    private var screenLockReceiverRegistered = false

    /** 截屏请求序号：每次 [takeScreenshotDelayed] 递增；旧请求的截图与恢复都会被丢弃。 */
    private val screenshotRequestSeq = AtomicInteger(0)

    private val screenLockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    TriggerEnvironmentState.lockScreenActive = true
                    com.slideindex.app.overlay.OverlayStatePort.publish(service, "screenOff")
                    com.slideindex.app.display.DisplayEyeCareEngine.onScreenOff(service)
                    GlobalOverlayDismissHelper.dismissAllPanels(lockScreenBoundary = true)
                    // 熄屏是硬边界：无条件收掉侧边会话/全屏直触，避免丢 UP 后整屏被浮层吃掉。
                    runCatching { overlayHost()?.forceRecoverInteractionState() }
                    // 触钮 + 悬浮球/边角轮盘一并按锁屏抑制策略刷新，避免解锁后只恢复触钮。
                    overlayHost()?.refreshOverlaySuppression()
                    // 全局长按强行拖拽走的是 Shizuku 常驻触摸流，不随无障碍会话启停，单独转达。
                    overlayHost()?.onScreenChanged()
                }
                Intent.ACTION_SCREEN_ON -> {
                    syncLockScreenState()
                    overlayHost()?.refreshOverlaySuppression()
                    overlayHost()?.onScreenChanged()
                }
                Intent.ACTION_USER_PRESENT -> {
                    TriggerEnvironmentState.lockScreenActive = false
                    com.slideindex.app.overlay.OverlayStatePort.publish(service, "userPresent")
                    // 开启「解锁后继续显示悬浮球提醒」时，补显锁屏期间保留下来的悬浮球提醒。
                    com.slideindex.app.overlay.FloatIconOverlayWindow.replayAfterUnlock()
                    // 贴边卡同理：锁屏时按设置挂起，解锁补显。
                    com.slideindex.app.overlay.EdgeCardOverlayWindow.replayAfterUnlock(service)
                    overlayHost()?.refreshOverlaySuppression()
                    // KeyguardManager 可能还滞后几百毫秒，源自己会补查两次。
                    overlayHost()?.onScreenChanged()
                }
            }
        }
    }

    fun syncLockScreenState() {
        val accessibilityWindows = service.windows
        val isLocked = LockScreenState.detectActive(service, accessibilityWindows)
        TriggerEnvironmentState.lockScreenActive = isLocked
        com.slideindex.app.overlay.OverlayStatePort.publish(service, "syncLockScreenState")
        if (isLocked) {
            GlobalOverlayDismissHelper.dismissAllPanels(lockScreenBoundary = true)
        }
    }

    fun registerScreenLockReceiver() {
        if (screenLockReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        service.registerReceiver(screenLockReceiver, filter)
        screenLockReceiverRegistered = true
    }

    fun unregisterScreenLockReceiver() {
        if (!screenLockReceiverRegistered) return
        runCatching { service.unregisterReceiver(screenLockReceiver) }
        screenLockReceiverRegistered = false
        TriggerEnvironmentState.lockScreenActive = false
        com.slideindex.app.overlay.OverlayStatePort.publish(service, "unregisterScreenLockReceiver")
    }

    fun toggleKeepScreenOn(): Boolean {
        // 判据必须是 isHeld：10 分钟超时后系统已经释放，但字段还指着旧锁。
        if (wakeLock?.isHeld == true) {
            disableKeepScreenOn()
            return true
        }
        wakeLock = null
        val powerManager = service.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        @Suppress("DEPRECATION")
        val lock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
            "SlideIndex:KeepScreenOn"
        ).apply {
            setReferenceCounted(false)
        }
        val acquired = runCatching {
            lock.acquire(KEEP_SCREEN_ON_TIMEOUT_MS)
            true
        }.getOrDefault(false)
        if (!acquired) return false
        wakeLock = lock
        keepScreenOnDeadlineMs = System.currentTimeMillis() + KEEP_SCREEN_ON_TIMEOUT_MS
        postKeepScreenOnNotification()
        return true
    }

    /** 释放常亮（含通知）。返回是否真的释放了一把还持有的锁。 */
    fun disableKeepScreenOn(): Boolean {
        val heldLock = wakeLock?.takeIf { it.isHeld }
        wakeLock = null
        // 未持有的锁 release 会抛 "WakeLock under-locked"（10 分钟超时后就是这种状态）。
        if (heldLock != null) runCatching { heldLock.release() }
        keepScreenOnDeadlineMs = 0L
        CountdownNotification.cancel(service, KEEP_SCREEN_ON_NOTIFICATION_ID)
        return heldLock != null
    }

    fun releaseWakeLock() {
        disableKeepScreenOn()
    }

    /**
     * 进程重启 / 服务重连后对账：锁没持有却还挂着「常亮中」通知时撤掉。
     * 普通通知不会随进程消失，不清理会留下假状态。
     */
    fun reconcileKeepScreenOnNotification() {
        if (wakeLock?.isHeld != true) {
            keepScreenOnDeadlineMs = 0L
            CountdownNotification.cancel(service, KEEP_SCREEN_ON_NOTIFICATION_ID)
        }
    }

    private fun postKeepScreenOnNotification() {
        val deadline = keepScreenOnDeadlineMs
        if (deadline <= 0L) return
        val cancelIntent = Intent(service, KeepScreenOnNotificationReceiver::class.java).apply {
            action = KeepScreenOnNotificationReceiver.ACTION_DISABLE
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(
            service,
            0,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        CountdownNotification.post(
            context = service,
            id = KEEP_SCREEN_ON_NOTIFICATION_ID,
            channelId = KEEP_SCREEN_ON_CHANNEL_ID,
            channelName = service.getString(R.string.countdown_keep_screen_on_channel),
            title = service.getString(R.string.countdown_keep_screen_on_title),
            text = service.getString(
                R.string.countdown_keep_screen_on_text,
                (KEEP_SCREEN_ON_TIMEOUT_MS / 60_000L).toInt(),
            ),
            deadlineMs = deadline,
            actions = listOf(
                CountdownNotification.Action(
                    iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                    title = service.getString(R.string.countdown_keep_screen_on_disable),
                    pendingIntent = cancelPendingIntent,
                ),
            ),
            timeoutAfterMs = KEEP_SCREEN_ON_TIMEOUT_MS,
        )
    }

    fun takeScreenshotDelayed(mainHandler: Handler) {
        // 连点 / 多入口并发时，只有最后一次请求有权恢复浮层：否则前一次的到点恢复会把浮层放出来，
        // 正好被后一次的系统截图拍到 —— 本函数修的就是"拍到自家浮层"，不能在这里再留一个口子。
        val requestId = screenshotRequestSeq.incrementAndGet()
        val hideOverlays = Runnable {
            FloatingPointerOverlayWindow.suppressForScreenshotCapture()
            FloatBallOverlay.suppressForScreenshotCapture()
            FloatBallPickResultPanel.suppressForScreenshotCapture()
            // 边缘触钮与贴边收纳把手是另外两个常驻窗：只藏球和指针不够，它们照样会被拍进去。
            SlideIndexAccessibilityService.suppressEdgeChromeForCapture()
            HistoryHandleCaptureVisibility.suppress()
        }
        val restoreOverlays = Runnable {
            FloatingPointerOverlayWindow.restoreAfterScreenshotCapture()
            FloatBallOverlay.restoreAfterScreenshotCapture()
            FloatBallPickResultPanel.restoreAfterScreenshotCapture()
            SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture()
            HistoryHandleCaptureVisibility.restore()
        }
        val scheduleCapture = Runnable {
            mainHandler.postDelayed({
                if (requestId != screenshotRequestSeq.get()) return@postDelayed
                service.performGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                )
                mainHandler.postDelayed({
                    if (requestId != screenshotRequestSeq.get()) return@postDelayed
                    restoreOverlays.run()
                }, SCREENSHOT_RESTORE_DELAY_MS)
            }, SCREENSHOT_DELAY_MS)
        }
        val hideThenCapture = Runnable {
            hideOverlays.run()
            // Wait one compositor frame so WM detach is visible before system capture.
            Choreographer.getInstance().postFrameCallback { scheduleCapture.run() }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            hideThenCapture.run()
        } else {
            mainHandler.post(hideThenCapture)
        }
    }

    companion object {
        private const val SCREENSHOT_DELAY_MS = 400L
        /**
         * 系统截图没有完成回调，只能按"最慢的取帧"兜底：800ms 在慢 ROM 上会早于真正拍摄，
         * 恢复出来的悬浮球会被拍进图里，因此放宽到 1.5s。
         * 隐藏总时长 = [SCREENSHOT_DELAY_MS] + 本值（约 1.9s）。
         */
        private const val SCREENSHOT_RESTORE_DELAY_MS = 1_500L

        /** 屏幕常亮上限：到点由 WakeLock 超时自动释放，通知也同时超时消失。 */
        const val KEEP_SCREEN_ON_TIMEOUT_MS = 10 * 60 * 1000L

        /** 屏幕常亮通知 id（1001 浮层服务 / 1002 无障碍掉线，避开）。 */
        const val KEEP_SCREEN_ON_NOTIFICATION_ID = 1003

        private const val KEEP_SCREEN_ON_CHANNEL_ID = "keep_screen_on"
    }
}
