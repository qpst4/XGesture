package com.slideindex.app.util

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 音乐识别启动器（#178）：
 * 1. 若设备已安装 Shazam 且具备 Shizuku/Root 权限，优先通过 AOSP `cmd statusbar click-tile`
 *    触发 Shazam 后台静默识曲磁贴（未固定时临时 add-tile → 300ms → click-tile → remove-tile）；
 * 2. 否则回落到 Google Sound Search Intent（优先尝试小窗启动，失败再普通启动）。
 */
object MusicRecognitionLauncher {
    private const val TAG = "MusicRecognitionLauncher"
    private const val SHAZAM_PKG = "com.shazam.android"
    private const val SHAZAM_TILE_COMPONENT =
        "com.shazam.android/com.shazam.popup.android.service.FloatingShazamTileService"
    private const val SHAZAM_AUTO_TILE_COMPONENT =
        "com.shazam.android/.service.tagging.AutoTaggingTileService"
    private const val GOOGLE_APP_PKG = "com.google.android.googlequicksearchbox"
    private const val GOOGLE_MUSIC_SEARCH_ACTION =
        "com.google.android.googlequicksearchbox.MUSIC_SEARCH"
    private const val GENERIC_MUSIC_SEARCH_ACTION = "android.intent.action.MUSIC_SEARCH"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun launch(context: Context, settings: AppSettings): Boolean {
        val appContext = context.applicationContext
        return when (settings.musicRecognitionEngine) {
            com.slideindex.app.settings.MusicRecognitionEngine.AUTO -> {
                if (isPackageInstalled(appContext, SHAZAM_PKG) && TaskManagerUtil.hasPermission()) {
                    launchShazamTile(appContext, SHAZAM_TILE_COMPONENT, fallbackToGoogle = true, settings = settings)
                } else {
                    launchGoogleOrFallback(appContext, settings)
                }
            }
            com.slideindex.app.settings.MusicRecognitionEngine.SHAZAM_SINGLE ->
                launchShazamTile(appContext, SHAZAM_TILE_COMPONENT, fallbackToGoogle = false, settings = settings)
            com.slideindex.app.settings.MusicRecognitionEngine.SHAZAM_AUTO ->
                launchShazamTile(appContext, SHAZAM_AUTO_TILE_COMPONENT, fallbackToGoogle = false, settings = settings)
            com.slideindex.app.settings.MusicRecognitionEngine.GOOGLE_SOUND_SEARCH ->
                launchGoogleOrFallback(appContext, settings)
        }
    }

    private fun launchShazamTile(
        appContext: Context,
        componentName: String,
        fallbackToGoogle: Boolean,
        settings: AppSettings,
    ): Boolean {
        if (!isPackageInstalled(appContext, SHAZAM_PKG) || !TaskManagerUtil.hasPermission()) {
            if (fallbackToGoogle) return launchGoogleOrFallback(appContext, settings)
            mainHandler.post {
                Toast.makeText(
                    appContext,
                    R.string.music_recognition_shazam_requires_privilege,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return false
        }
        scope.launch {
            val ok = triggerQsTile(componentName)
            if (!ok && fallbackToGoogle) {
                mainHandler.post { launchGoogleOrFallback(appContext, settings) }
            }
        }
        return true
    }

    /**
     * 通用「触发快捷设置磁贴」能力（需 Shizuku/Root）。
     * 若磁贴尚未固定在控制中心，自动临时添加 → 等待 300ms → 点击 → 立即移除，避免污染控制中心。
     */
    suspend fun triggerQsTile(componentName: String): Boolean {
        if (!TaskManagerUtil.hasPermission()) return false
        val useRoot = PrivilegeGateway.isRootMode()
        val pinnedOutput = TaskManagerUtil.runShellCommandOutput(
            "settings",
            "get",
            "secure",
            "sysui_qs_tiles",
        )
        val alreadyPinned = pinnedOutput.success && pinnedOutput.output.contains(componentName)
        if (!alreadyPinned) {
            TaskManagerUtil.runShellCommandLine(
                command = "cmd statusbar add-tile $componentName",
                useRoot = useRoot,
            )
            delay(300L)
        }
        val clicked = TaskManagerUtil.runShellCommandLine(
            command = "cmd statusbar click-tile $componentName",
            useRoot = useRoot,
        ).success
        if (!alreadyPinned) {
            delay(150L)
            TaskManagerUtil.runShellCommandLine(
                command = "cmd statusbar remove-tile $componentName",
                useRoot = useRoot,
            )
        }
        Log.d(TAG, "triggerQsTile($componentName) pinned=$alreadyPinned clicked=$clicked")
        return clicked
    }

    private fun launchGoogleOrFallback(context: Context, settings: AppSettings): Boolean {
        val candidates = listOf(
            Intent(GOOGLE_MUSIC_SEARCH_ACTION).apply {
                setPackage(GOOGLE_APP_PKG)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(GENERIC_MUSIC_SEARCH_ACTION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        for (intent in candidates) {
            if (intent.resolveActivity(context.packageManager) == null) continue
            val launchedFreeform = runCatching {
                FreeWindowLauncher.launch(context, intent, settings, fullscreen = false)
                true
            }.getOrDefault(false)
            if (launchedFreeform) return true
            val launchedNormal = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launchedNormal) return true
        }
        mainHandler.post {
            Toast.makeText(
                context,
                R.string.gesture_action_music_recognition_unavailable,
                Toast.LENGTH_SHORT,
            ).show()
        }
        return false
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
}
