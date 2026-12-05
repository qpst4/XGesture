package com.slideindex.app.overlay.screenshot

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log

/**
 * 流转栏图片「保存」动作的两档落点。
 *
 * - 短按 = 临时保存：进相册，[TEMP_MINUTES] 分钟后自动删除；
 * - 长按（同一坐标停住）= 长久保存：只进相册，不排删除。
 *
 * 为什么用 AlarmManager 而不是 WorkManager：`:feature:overlay-panels` 没有 work-runtime
 * 依赖，而本模块的 `QuickMenuReminder` 已经有"AlarmManager + 广播接收器"这套现成做法。
 * 删除本身不要求精确，用 `set()`（不需要精确闹钟权限）即可。
 */
object DragFlowImageSaver {

    const val TEMP_MINUTES = 5L

    private const val TAG = "DragFlowImageSaver"

    fun savePermanently(context: Context, bitmap: Bitmap): Boolean =
        ScreenshotStorage.saveToGallery(context, bitmap) != null

    fun saveTemporarily(context: Context, bitmap: Bitmap, minutes: Long = TEMP_MINUTES): Boolean {
        val uri = ScreenshotStorage.saveToGallery(context, bitmap) ?: return false
        scheduleDelete(context, uri, minutes)
        return true
    }

    private fun scheduleDelete(context: Context, uri: Uri, minutes: Long) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appContext, SavedImageAutoDeleteReceiver::class.java).apply {
            action = SavedImageAutoDeleteReceiver.ACTION_DELETE_SAVED_IMAGE
            data = uri
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            uri.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        runCatching { manager.set(AlarmManager.RTC, triggerAt, pending) }
            .onFailure { Log.w(TAG, "schedule delete failed uri=$uri", it) }
    }
}

/** 临时保存到点的清理：只删我们自己插进相册的那一条。 */
class SavedImageAutoDeleteReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DELETE_SAVED_IMAGE) return
        val uri = intent.data ?: return
        runCatching { context.contentResolver.delete(uri, null, null) }
            .onFailure { Log.w("SavedImageAutoDelete", "delete failed uri=$uri", it) }
    }

    companion object {
        const val ACTION_DELETE_SAVED_IMAGE = "com.slideindex.app.action.DELETE_SAVED_IMAGE"
    }
}
