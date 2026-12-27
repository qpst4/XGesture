package com.slideindex.app.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.util.FreeWindowBootstrap
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 桌面固定快捷方式的透明入口：按 id 读取当前直达项，再走原有 [ActivityShortcutLauncher]。
 *
 * 不导出，避免任意应用借它执行目录里的 Shell 命令或需 Shizuku 的入口；
 * 系统桌面的固定快捷方式通过 LauncherApps.startShortcut 以本应用身份启动。
 */
@AndroidEntryPoint
class ActivityShortcutPinTrampolineActivity : ComponentActivity() {

    @Inject
    lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 等窗口真正可见后再发起目标 Activity，避开后台启动限制。
        window.decorView.post(::dispatchAndFinish)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        window.decorView.post(::dispatchAndFinish)
    }

    private fun dispatchAndFinish() {
        if (isFinishing || isDestroyed) return
        val shortcutId = intent.getStringExtra(EXTRA_SHORTCUT_ID)
        val settings = deps.settingsRepository.readSnapshot()
        val shortcut = shortcutId?.let { id ->
            settings.activityShortcuts.firstOrNull { it.id == id }
        }
        if (shortcut == null) {
            Toast.makeText(this, R.string.activity_shortcut_entry_missing, Toast.LENGTH_SHORT).show()
            finishTransparent()
            return
        }

        ActivityShortcutLauncher.launch(this, shortcut, settings)
        if (settings.freeWindowEnabled && !settings.shouldLaunchFullscreen(false)) {
            // 小窗启动会先预热宿主，再延迟发目标 Intent；期间入口 Activity 必须保持前台。
            window.decorView.postDelayed(
                ::finishTransparent,
                FreeWindowBootstrap.HOST_BOOTSTRAP_DELAY_MS + FREE_WINDOW_FINISH_GRACE_MS,
            )
        } else {
            finishTransparent()
        }
    }

    private fun finishTransparent() {
        if (!isFinishing && !isDestroyed) finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val ACTION_RUN_ACTIVITY_SHORTCUT =
            "com.slideindex.app.action.RUN_ACTIVITY_SHORTCUT"
        private const val EXTRA_SHORTCUT_ID = "activity_shortcut_id"
        private const val FREE_WINDOW_FINISH_GRACE_MS = 500L

        fun createIntent(context: Context, shortcutId: String): Intent =
            Intent(context, ActivityShortcutPinTrampolineActivity::class.java).apply {
                action = ACTION_RUN_ACTIVITY_SHORTCUT
                putExtra(EXTRA_SHORTCUT_ID, shortcutId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }
}
