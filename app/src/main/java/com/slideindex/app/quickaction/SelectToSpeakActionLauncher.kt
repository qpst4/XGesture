package com.slideindex.app.quickaction

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.R

/**
 * 「随选朗读」动作的启动器。
 *
 * 拉起 Android Accessibility Suite（`com.google.android.marvin.talkback`）导出的
 * `ShowOverlayActivity`。该 Activity 仅在 Select to Speak 服务已连接时切换控制面板，
 * 否则由目标 App 转到欢迎页；本应用不读取或修改无障碍服务开关。
 * 设备不一定安装该套件，升级后入口也可能变化，所以先确认组件可用再启动。
 */
object SelectToSpeakActionLauncher {
    private const val TAG = "SelectToSpeakActionLauncher"

    internal const val PACKAGE_NAME = "com.google.android.marvin.talkback"
    internal const val SHOW_OVERLAY_ACTIVITY =
        "com.google.android.accessibility.selecttospeak.activities.ShowOverlayActivity"

    fun open(context: Context): Boolean {
        val appContext = context.applicationContext
        val component = ComponentName(PACKAGE_NAME, SHOW_OVERLAY_ACTIVITY)
        val available = runCatching {
            val info = appContext.packageManager.getActivityInfo(component, 0)
            info.enabled && info.exported
        }.getOrDefault(false)
        if (!available) {
            Log.w(TAG, "Select to Speak entry is unavailable")
            toastUnavailable(appContext)
            return false
        }
        val started = ExternalActivityLauncher.start(
            appContext,
            Intent().setComponent(component),
            TAG,
        )
        if (!started) {
            toastUnavailable(appContext)
            return false
        }
        Log.i(TAG, "opened Select to Speak overlay entry")
        return true
    }

    private fun toastUnavailable(context: Context) {
        ExternalActivityLauncher.toast(
            context,
            context.getString(R.string.gesture_action_select_to_speak_unavailable),
        )
    }
}
