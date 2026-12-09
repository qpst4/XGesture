package com.slideindex.app.widget.component

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.notification.NotificationHistoryIntentCapture
import com.slideindex.app.notification.NotificationHistoryItem
import com.slideindex.app.service.MediaNotificationListener
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.FreeWindowLauncher

/**
 * 通知聚合的「打开」路径（单击 / 长按菜单共用）。
 *
 * 单击按 [NotificationCenterPrefs.clickOpenMode] 选方式；长按菜单里的「打开」传相反值。
 * 窗口模式统一走仓库的自由窗口通道 [FreeWindowLauncher]（内含小米 / 华为 / 努比亚 / 魅族 / 米窗等
 * ROM 专项与边界补偿），并按下面的优先级逐级降级，每一步失败都继续尝试下一步：
 *
 * 1. **活跃通知**：拿通知栏里那条通知的 `contentIntent`，配
 *    [FreeWindowLauncher.launchOptionsBundle] 作为 `PendingIntent.send(...)` 的 options；
 * 2. **历史通知**：用落库的 `intentUri` / `intentParcelBase64` / `intentExtrasBase64` / `extrasBase64`
 *    还原 Intent，补 `FLAG_ACTIVITY_NEW_TASK` 后 `FreeWindowLauncher.launch(..., fullscreen = false)`；
 * 3. **应用级兜底**：`packageManager.getLaunchIntentForPackage(packageName)` 补 `NEW_TASK` 后同样走
 *    [FreeWindowLauncher.launch]，至少把目标应用开成小窗；
 * 4. **最后才全屏**：由调用方走历史仓库的 replay 普通启动，并用
 *    [NotificationCenterOpenResult.WINDOWED_FALLBACK] 提示「该通知已失效，已全屏打开」。
 *
 * 全屏模式不在这里另起链路：直接走 [fallback] 的普通启动。
 */
internal object NotificationCenterLauncher {

    private const val TAG = "NotifCenterLauncher"

    /**
     * 打开一条通知。
     *
     * @param windowed true 走系统自由窗口，false 走普通启动。
     * @param settings 当前全局设置；窗口模式会强制打开 `freeWindowEnabled`，不跟随全局开关
     *   —— 用户在这里显式选择了「窗口」，与 `ActionExecutorLaunch.freeWindowForegroundApp` 同口径。
     * @param fallback 普通启动（全屏）：返回是否打开成功。窗口模式失败时也回退到这里。
     */
    suspend fun open(
        context: Context,
        item: NotificationHistoryItem,
        windowed: Boolean,
        settings: AppSettings,
        fallback: suspend () -> Boolean,
    ): NotificationCenterOpenResult {
        if (!windowed) {
            return if (fallback()) NotificationCenterOpenResult.OPENED
            else NotificationCenterOpenResult.FAILED
        }
        if (launchWindowed(context, item, settings)) return NotificationCenterOpenResult.OPENED
        return if (fallback()) NotificationCenterOpenResult.WINDOWED_FALLBACK
        else NotificationCenterOpenResult.FAILED
    }

    /** 窗口模式：按「活跃通知 → 历史 Intent → 应用启动 Intent」逐级尝试；全部失败返回 false。 */
    private fun launchWindowed(
        context: Context,
        item: NotificationHistoryItem,
        settings: AppSettings,
    ): Boolean {
        val freeWindowSettings = settings.copy(
            freeWindow = settings.freeWindow.copy(freeWindowEnabled = true),
        )

        // 1. 活跃通知 / 落盘 PendingIntent：用自由窗口的 ActivityOptions 作为 send 的 options。
        val options = runCatching {
            FreeWindowLauncher.launchOptionsBundle(context, freeWindowSettings)
        }.onFailure { error ->
            Log.w(TAG, "launchOptionsBundle failed for ${item.packageName}", error)
        }.getOrNull()
        if (options != null) {
            listOfNotNull(activeContentIntent(item), storedPendingIntent(item)).forEach { pendingIntent ->
                if (sendWithOptions(context, pendingIntent, options)) return true
            }
        }

        // 2. 历史通知：用落库字段还原 Intent，走仓库的自由窗口启动通道。
        storedIntent(context, item)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // FreeWindowLauncher 内部会吞掉 startActivity 的异常，无法从返回值判断是否真的打开；
            // 这里先用 PackageManager 确认 Intent 能落到 Activity，不能就继续降级到应用级兜底。
            if (!canResolveActivity(context, intent)) {
                Log.w(TAG, "stored intent unresolvable for ${item.packageName}; trying app launch")
            } else if (runCatching {
                    FreeWindowLauncher.launch(context, intent, freeWindowSettings, fullscreen = false)
                }.onFailure { error ->
                    Log.w(TAG, "FreeWindowLauncher.launch(stored intent) failed for ${item.packageName}", error)
                }.isSuccess
            ) {
                return true
            }
        }

        // 3. 应用级兜底：通知内容已失效时，至少把目标应用开成小窗。
        val appIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(item.packageName)
        }.getOrNull()
        if (appIntent != null) {
            appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching {
                    FreeWindowLauncher.launch(context, appIntent, freeWindowSettings, fullscreen = false)
                }.onFailure { error ->
                    Log.w(TAG, "FreeWindowLauncher.launch(app) failed for ${item.packageName}", error)
                }.isSuccess
            ) {
                return true
            }
        }

        return false
    }

    /**
     * `PendingIntent.send(context, 0, intent, …, options)`：把 ActivityOptions 随 PendingIntent 一起送出去。
     * 这里 intent 传 null —— PendingIntent 自身已经带着目标 Intent，只借 options 指定窗口模式。
     */
    private fun sendWithOptions(
        context: Context,
        pendingIntent: PendingIntent,
        options: android.os.Bundle,
    ): Boolean = runCatching {
        pendingIntent.send(context, 0, null, null, null, null, options)
    }.onFailure { error ->
        Log.w(TAG, "PendingIntent.send with freeform options failed", error)
    }.isSuccess

    /** 通知栏里仍然活跃（或已稍后提醒）的那条通知的 contentIntent。 */
    private fun activeContentIntent(item: NotificationHistoryItem): PendingIntent? {
        val key = item.notificationKey?.takeIf { it.isNotBlank() } ?: return null
        val listener = MediaNotificationListener.instance ?: return null
        return runCatching {
            val active = listener.activeNotifications?.firstOrNull { it.key == key }
            val snoozed = if (active == null) {
                listener.snoozedNotifications?.firstOrNull { it.key == key }
            } else {
                null
            }
            (active ?: snoozed)?.notification?.contentIntent
        }.getOrNull()
    }

    /** 历史里落盘的 PendingIntent（`NotificationHistoryIntentCapture` 抓到的 contentIntent 之类）。 */
    private fun storedPendingIntent(item: NotificationHistoryItem): PendingIntent? = runCatching {
        NotificationHistoryIntentCapture.deserializePendingIntent(item.pendingIntentBase64)
    }.getOrNull()

    /**
     * 历史里落盘的 Intent：反序列化 + 补包名 / NEW_TASK + 合并通知 extras，
     * 与历史仓库的 replay 同一口径。拿不到跳转信息时返回 null，交给应用级兜底。
     */
    private fun storedIntent(context: Context, item: NotificationHistoryItem): Intent? = runCatching {
        NotificationHistoryIntentCapture.deserializeIntent(
            intentUri = item.intentUri,
            intentParcelBase64 = item.intentParcelBase64,
            intentExtrasBase64 = item.intentExtrasBase64,
        )?.let { intent ->
            NotificationHistoryIntentCapture.enrichIntentForReplay(
                intent = intent,
                extrasBase64 = item.extrasBase64,
                context = context,
                packageName = item.packageName,
            )
        }
    }.onFailure { error ->
        Log.w(TAG, "stored intent restore failed for ${item.packageName}", error)
    }.getOrNull()

    /** 这个 Intent 是否真的能落到某个 Activity（决定要不要继续降级到应用级兜底）。 */
    private fun canResolveActivity(context: Context, intent: Intent): Boolean = runCatching {
        context.packageManager.resolveActivity(intent, 0) != null
    }.getOrDefault(false)
}

/** 打开结果：卡片据此决定是否需要提示（窗口降级 / 完全失败）。 */
internal enum class NotificationCenterOpenResult {
    /** 按请求的方式打开成功（全屏或窗口）。 */
    OPENED,

    /** 窗口模式各级都失败，已回退全屏并打开成功。 */
    WINDOWED_FALLBACK,

    /** 窗口与全屏都没打开。 */
    FAILED,
}
