package com.slideindex.app.quickaction

import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.R

/**
 * 「快速分享」动作的 Launcher。
 *
 * 首选 Google Play 服务的 Quick Share / 附近分享独立入口（未公开 action，限定 GMS 包名），
 * 打开的是「准备接收文件」窗口、**不附带任何内容**；不可用时退回三星 ShareLive / 小米互传的
 * 应用启动入口。三者都是外部 App 的入口约定，系统升级后可能失效；都不可用时 Toast 提示。
 */
object QuickShareActionLauncher {
    private const val TAG = "QuickShareActionLauncher"

    internal sealed interface Candidate {
        val packageName: String

        data class ActivityAction(
            val action: String,
            override val packageName: String,
        ) : Candidate

        data class LauncherPackage(
            override val packageName: String,
        ) : Candidate
    }

    internal val candidates: List<Candidate> = listOf(
        Candidate.ActivityAction(
            action = "com.google.android.gms.nearby.sharing.UNIFIED",
            packageName = "com.google.android.gms",
        ),
        Candidate.LauncherPackage("com.samsung.android.app.sharelive"),
        Candidate.LauncherPackage("com.miui.mishare.connectivity"),
    )

    private fun Candidate.buildIntent(context: Context): Intent? {
        val pm = context.packageManager
        return when (this) {
            is Candidate.ActivityAction -> Intent(action).setPackage(packageName).let { intent ->
                runCatching { pm.resolveActivity(intent, 0) }.getOrNull()?.let { intent }
            }
            is Candidate.LauncherPackage -> pm.getLaunchIntentForPackage(packageName)
        }
    }

    fun open(context: Context): Boolean {
        val appContext = context.applicationContext
        for (candidate in candidates) {
            val intent = runCatching { candidate.buildIntent(appContext) }.getOrNull() ?: continue
            if (ExternalActivityLauncher.start(appContext, intent, TAG)) {
                Log.i(TAG, "opened ${candidate.packageName}")
                return true
            }
        }
        Log.w(TAG, "no Quick Share or nearby sharing app available")
        ExternalActivityLauncher.toast(
            appContext,
            appContext.getString(R.string.gesture_action_quick_share_unavailable),
        )
        return false
    }
}
