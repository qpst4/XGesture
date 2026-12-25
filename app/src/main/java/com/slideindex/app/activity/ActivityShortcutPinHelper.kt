package com.slideindex.app.activity

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R

/** 「添加到桌面」的结果。REQUESTED 只代表系统已收到固定请求，不代表用户已确认。 */
enum class ActivityShortcutPinResult {
    REQUESTED,
    UPDATED,
    FAILED,
}

/**
 * 「应用内直达」的桌面入口。
 *
 * 固定快捷方式只保存直达项 id，点击后回到 app 内按当前配置执行。不能把目标 Intent
 * 直接塞进桌面快捷方式：那会绕过 Shizuku / 小窗 / Shell 等原有启动链路。
 */
object ActivityShortcutPinHelper {
    private const val TAG = "ActivityShortcutPin"
    private const val SHORTCUT_ID_PREFIX = "activity_shortcut:"
    private const val ICON_SIZE_PX = 192

    fun shortcutInfoId(shortcut: ActivityShortcut): String =
        "$SHORTCUT_ID_PREFIX${shortcut.id}"

    fun requestPinShortcut(context: Context, shortcut: ActivityShortcut): ActivityShortcutPinResult {
        val appContext = context.applicationContext
        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java)
            ?: return ActivityShortcutPinResult.FAILED
        if (!shortcutManager.isRequestPinShortcutSupported) {
            return ActivityShortcutPinResult.FAILED
        }
        return runCatching {
            val info = buildShortcutInfo(appContext, shortcut)
            val shortcutId = shortcutInfoId(shortcut)
            val alreadyPinned = shortcutManager.pinnedShortcuts.any { it.id == shortcutId }
            when {
                alreadyPinned -> {
                    if (shortcutManager.updateShortcuts(listOf(info))) {
                        ActivityShortcutPinResult.UPDATED
                    } else {
                        ActivityShortcutPinResult.FAILED
                    }
                }
                shortcutManager.requestPinShortcut(info, null) -> ActivityShortcutPinResult.REQUESTED
                else -> ActivityShortcutPinResult.FAILED
            }
        }.onFailure { error ->
            Log.w(TAG, "requestPinShortcut failed", error)
        }.getOrDefault(ActivityShortcutPinResult.FAILED)
    }

    /** 名称 / 图标 / 目标变了以后，同步已经固定在桌面的同 id 实例。 */
    fun syncPinnedShortcuts(context: Context, shortcuts: List<ActivityShortcut>) {
        val appContext = context.applicationContext
        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java) ?: return
        val pinned = runCatching { shortcutManager.pinnedShortcuts }.getOrNull().orEmpty()
        if (pinned.isEmpty()) return
        val byShortcutInfoId = shortcuts.associateBy(::shortcutInfoId)
        val updates = pinned.mapNotNull { pinnedShortcut ->
            byShortcutInfoId[pinnedShortcut.id]?.let { shortcut ->
                runCatching { buildShortcutInfo(appContext, shortcut) }.getOrNull()
            }
        }
        if (updates.isEmpty()) return
        runCatching {
            shortcutManager.updateShortcuts(updates)
        }.onFailure { error ->
            Log.w(TAG, "updateShortcuts failed", error)
        }
    }

    private fun buildShortcutInfo(context: Context, shortcut: ActivityShortcut): ShortcutInfo {
        val label = shortcut.label.trim().ifEmpty { context.getString(R.string.app_name) }
        return ShortcutInfo.Builder(context, shortcutInfoId(shortcut))
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(buildIcon(context, shortcut))
            .setIntent(ActivityShortcutPinTrampolineActivity.createIntent(context, shortcut.id))
            .build()
    }

    private fun buildIcon(context: Context, shortcut: ActivityShortcut): Icon {
        val bitmap = runCatching {
            ManagedShortcutIconResolver.drawableForManaged(context, shortcut)
                ?.toBitmap(ICON_SIZE_PX, ICON_SIZE_PX)
        }.getOrNull()
        return if (bitmap != null) {
            Icon.createWithBitmap(bitmap)
        } else {
            Icon.createWithResource(context, R.mipmap.ic_launcher)
        }
    }
}
