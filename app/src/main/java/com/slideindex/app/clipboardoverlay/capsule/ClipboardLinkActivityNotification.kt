package com.slideindex.app.clipboardoverlay.capsule

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.slideindex.app.R
import com.slideindex.app.receiver.ClipboardLinkCapsuleReceiver
import com.slideindex.app.util.ForegroundNotificationChannels
import com.slideindex.app.util.PermissionHelper

/**
 * 剪贴板链接的「实时活动」通知：移植自 LinkGo-X `NotificationHelper.LiveActivityData` 链路。
 *
 * 与胶囊成对出现（可以在设置里单独关掉）：
 * - 单链接：标题「在 X 中打开」、正文 URL、按钮「直接跳转」，点通知本身也是直接跳转；
 * - 多链接：标题「检测到 N 条链接」、点开进链接选择面板；
 * - 另有「复制链接 / 复制全部」按钮（走 [ClipboardLinkCapsuleReceiver]，写剪贴板前先登记
 *   outgoing write，避免把自己复制的 URL 又收进历史）。
 *
 * 与 LinkGo-X 的差异：不移植小米「超级岛」那套厂商私有样式与 `superIsland*` 设置；
 * Android 16+ 的实时活动晋升仍按原实现用反射打开（`setRequestPromotedOngoing`）。
 */
internal object ClipboardLinkActivityNotification {

    private const val TAG = "ClipboardLinkNotify"
    private const val CHANNEL_ID = "clipboard_link_activity"
    private const val NOTIFICATION_ID = 4103
    private const val REQUEST_SINGLE = 7001
    private const val REQUEST_MULTI = 7002
    private const val REQUEST_COPY = 7003

    private val mainHandler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null

    fun showSingle(
        context: Context,
        label: String?,
        url: String,
        iconBitmap: Bitmap?,
        autoDismissMs: Long,
    ) {
        val appContext = context.applicationContext
        if (!canPost(appContext)) return
        val title = label?.takeIf(String::isNotBlank)?.let {
            appContext.getString(R.string.clipboard_link_capsule_notify_single_title, it)
        } ?: appContext.getString(R.string.clipboard_link_capsule_notify_title_fallback)
        val builder = baseBuilder(appContext, autoDismissMs)
            .setContentTitle(title)
            .setContentText(url)
            .setStyle(Notification.BigTextStyle().bigText(url))
            .setContentIntent(openLinkIntent(appContext, url))
            .addAction(
                action(
                    appContext,
                    R.drawable.ic_clipboard_overlay_open,
                    appContext.getString(R.string.clipboard_link_capsule_action_jump),
                    openLinkIntent(appContext, url),
                ),
            )
            .addAction(
                action(
                    appContext,
                    android.R.drawable.ic_menu_save,
                    appContext.getString(R.string.clipboard_link_capsule_action_copy),
                    copyIntent(appContext, url),
                ),
            )
        iconBitmap?.let { builder.setLargeIcon(it) }
        post(appContext, builder.build(), autoDismissMs)
    }

    fun showMulti(
        context: Context,
        urls: List<String>,
        iconBitmap: Bitmap?,
        autoDismissMs: Long,
    ) {
        val appContext = context.applicationContext
        if (!canPost(appContext)) return
        val distinct = urls.map(String::trim).filter(String::isNotEmpty).distinct()
        if (distinct.isEmpty()) return
        val title = appContext.getString(R.string.clipboard_link_capsule_notify_multi_title, distinct.size)
        val preview = distinct.take(3).joinToString("\n")
        val pickerIntent = pickerIntent(appContext, distinct)
        val builder = baseBuilder(appContext, autoDismissMs)
            .setContentTitle(title)
            .setContentText(appContext.getString(R.string.clipboard_link_capsule_notify_multi_text))
            .setStyle(Notification.BigTextStyle().bigText(preview))
            .setContentIntent(pickerIntent)
            .addAction(
                action(
                    appContext,
                    R.drawable.ic_clipboard_overlay_open,
                    appContext.getString(R.string.clipboard_link_capsule_action_choose),
                    pickerIntent,
                ),
            )
            .addAction(
                action(
                    appContext,
                    android.R.drawable.ic_menu_save,
                    appContext.getString(R.string.clipboard_link_capsule_action_copy_all),
                    copyIntent(appContext, distinct.joinToString("\n")),
                ),
            )
        iconBitmap?.let { builder.setLargeIcon(it) }
        post(appContext, builder.build(), autoDismissMs)
    }

    /**
     * 纯文本规则命中的通知：没有链接可点，通知只展示命中的规则名与文本预览。
     *
     * 与链接通知共用同一渠道与通知 id，重复触发会原位覆盖。
     */
    fun showTextRules(
        context: Context,
        labels: List<String>,
        preview: String,
        autoDismissMs: Long,
    ) {
        val appContext = context.applicationContext
        if (!canPost(appContext)) return
        val title = labels.map(String::trim).filter(String::isNotEmpty).distinct()
            .joinToString(" · ")
            .ifBlank { return }
            .take(80)
        val body = preview.trim().ifBlank { title }.take(400)
        val builder = baseBuilder(appContext, autoDismissMs)
            .setContentTitle(title)
            .setContentText(body.take(160))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
        post(appContext, builder.build(), autoDismissMs)
    }

    fun dismiss(context: Context) {
        val appContext = context.applicationContext
        mainHandler.removeCallbacksAndMessages(null)
        dismissRunnable = null
        runCatching {
            appContext.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }.onFailure { Log.w(TAG, "cancel notification failed", it) }
    }

    private fun canPost(context: Context): Boolean {
        if (!PermissionHelper.hasNotificationPermission(context)) {
            Log.d(TAG, "skip: notification permission missing")
            return false
        }
        return true
    }

    private fun baseBuilder(context: Context, autoDismissMs: Long): Notification.Builder {
        ensureChannel(context)
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setAutoCancel(true)
            // Android 16+ 实时活动：请求晋升为常驻胶囊（最终是否晋升由系统决定）。
            .setOngoing(autoDismissMs > 0)
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                Notification.Builder::class.java
                    .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                    .invoke(builder, true)
            }.onFailure { Log.d(TAG, "setRequestPromotedOngoing unavailable: ${it.message}") }
        }
        return builder
    }

    private fun post(context: Context, notification: Notification, autoDismissMs: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
            .onFailure { Log.w(TAG, "notify failed", it) }
        mainHandler.removeCallbacksAndMessages(null)
        if (autoDismissMs <= 0L) return
        val runnable = Runnable {
            runCatching { manager.cancel(NOTIFICATION_ID) }
            dismissRunnable = null
        }
        dismissRunnable = runnable
        mainHandler.postDelayed(runnable, autoDismissMs)
    }

    private fun ensureChannel(context: Context) {
        // 渠道重要性 HIGH：与 LinkGo-X 的「链接跳转」渠道一致，能弹 heads-up；
        // 但静音 + 关震动，避免每次复制都响一声。
        ForegroundNotificationChannels.create(
            context = context,
            id = CHANNEL_ID,
            name = context.getString(R.string.clipboard_link_capsule_notify_channel_name),
            importance = NotificationManager.IMPORTANCE_HIGH,
            description = context.getString(R.string.clipboard_link_capsule_notify_channel_desc),
            configure = {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
    }

    private fun action(
        context: Context,
        iconRes: Int,
        title: String,
        intent: PendingIntent,
    ): Notification.Action = Notification.Action.Builder(
        Icon.createWithResource(context, iconRes),
        title,
        intent,
    ).build()

    private fun openLinkIntent(context: Context, url: String): PendingIntent {
        val intent = ClipboardLinkCapsuleTargets.openIntent(context, url)
        return PendingIntent.getActivity(
            context,
            REQUEST_SINGLE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun pickerIntent(context: Context, urls: List<String>): PendingIntent {
        val intent = ClipboardLinkCapsuleReceiver.showPickerIntent(context, urls)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_MULTI,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun copyIntent(context: Context, text: String): PendingIntent {
        val intent = ClipboardLinkCapsuleReceiver.copyIntent(context, text)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_COPY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
