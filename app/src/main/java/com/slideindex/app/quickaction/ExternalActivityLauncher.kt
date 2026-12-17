package com.slideindex.app.quickaction

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

/**
 * 把 Intent 交给系统启动 Activity 的公共兜底。
 *
 * 与 [com.slideindex.app.payqr.PayQrActionLauncher] 同一策略：先直接 `startActivity`，
 * 被后台启动限制（BAL）拦下或抛异常时再退回 `PendingIntent.send()`；两者都失败才返回 false，
 * 由调用方给出用户可见的提示。
 */
internal object ExternalActivityLauncher {

    fun start(context: Context, intent: Intent, tag: String): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startDirectly(context, intent, tag) || startViaPendingIntent(context, intent, tag)
    }

    private fun startDirectly(context: Context, intent: Intent, tag: String): Boolean = try {
        context.startActivity(intent)
        true
    } catch (missing: ActivityNotFoundException) {
        Log.w(tag, "target activity not found", missing)
        false
    } catch (error: Exception) {
        Log.w(tag, "startActivity failed", error)
        false
    }

    private fun startViaPendingIntent(context: Context, intent: Intent, tag: String): Boolean {
        val pendingIntent = runCatching {
            PendingIntent.getActivity(
                context,
                tag.hashCode(),
                intent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
            )
        }.onFailure { Log.w(tag, "PendingIntent creation failed", it) }.getOrNull() ?: return false
        return runCatching {
            pendingIntent.send()
            true
        }.onFailure { Log.w(tag, "PendingIntent launch failed", it) }.getOrDefault(false)
    }

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
