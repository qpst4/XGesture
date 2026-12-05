package com.slideindex.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserHandle
import android.util.Log
import android.view.WindowManager

/**
 * 无特权时启动应用的前台跳板：跨 user（分身 / 工作资料）和主实例（user 0）共用。
 *
 * 直接从浮层（后台）调 `startActivity` / `LauncherApps.startMainActivity` 会被系统的
 * `AppSwitchWarningActivity` 拦截，用户确认后仍可能返回 `START_CANCELED`（Flyme 实测 -93）。
 * 先把本 Activity 拉到前台，再由它发起启动：调用方从“后台窗口”变成“前台 Activity”，
 * 既不触发后台启动限制，也不会再被那条确认链路取消。
 *
 * 自身必须保持透明、无动画、不进最近任务，启动后立刻 finish()。
 */
class CloneLaunchTrampolineActivity : Activity() {
    private var launched = false
    private var pausedSinceLaunch = false
    private var packageName: String = ""
    private var userId: Int = 0

    private val finishRunnable = Runnable { finish() }

    /** 发起后 3s 内没有任何界面盖上来，说明系统根本没弹选择器：直接收掉，别挡屏幕。 */
    private val noCoverFinishRunnable = Runnable {
        if (!pausedSinceLaunch) finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        // 透明 + 不接收触摸：即使因为等用户确认而短暂停留，也绝不能挡住下面浮层的点击。
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        )
        readTarget(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 上一次的跳板还没收掉时，新的点击会复用这个实例：必须重新读目标再发一次。
        launched = false
        pausedSinceLaunch = false
        window.decorView.removeCallbacks(finishRunnable)
        window.decorView.removeCallbacks(noCoverFinishRunnable)
        readTarget(intent)
        maybeLaunch()
    }

    private fun readTarget(intent: Intent?) {
        packageName = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
        userId = intent?.getIntExtra(EXTRA_USER_ID, 0) ?: 0
        if (packageName.isBlank() || userId < 0) finish()
    }

    override fun onResume() {
        super.onResume()
        // 已经发起过启动、又被选择器/确认框盖住后回到自己：说明用户取消了。
        // 这时必须立刻退出，否则这层透明 Activity 会一直挡着下面的界面。
        if (launched && pausedSinceLaunch) {
            finish()
            return
        }
        maybeLaunch()
    }

    override fun onPause() {
        super.onPause()
        if (launched) {
            pausedSinceLaunch = true
            // 已经有界面盖上来（选择器/确认框），撤掉“无界面就自尽”的兜底。
            window.decorView.removeCallbacks(noCoverFinishRunnable)
        }
    }

    private fun maybeLaunch() {
        if (launched || packageName.isBlank() || userId < 0) return
        launched = true
        // 必须等 Activity 真正回到前台再发起启动：
        // 这样系统判定调用方是前台 Activity，而不是后台浮层。
        val ok = runCatching { launchInUser(packageName, userId) }.getOrDefault(false)
        Log.i(TAG, "trampoline launch $packageName@$userId -> $ok")
        if (userId == 0) {
            // 主实例没有跨 user 选择器要等：启动后立刻收掉，别在后台挂 60s。
            window.decorView.postDelayed(finishRunnable, MAIN_FINISH_DELAY_MS)
            return
        }
        // 不能立刻 finish：系统的「正在尝试打开」确认框/多开选择器会把结果回给发起 Activity，
        // 发起者提前销毁会让用户确认之后只拿到 START_CANCELED（Flyme 实测 -93）。
        // 窗口不可触摸，所以即使保活也不会挡住后续操作。
        window.decorView.postDelayed(finishRunnable, FINISH_TIMEOUT_MS)
        window.decorView.postDelayed(noCoverFinishRunnable, NO_COVER_FINISH_MS)
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(finishRunnable)
        window.decorView.removeCallbacks(noCoverFinishRunnable)
        super.onDestroy()
    }

    private fun launchInUser(packageName: String, userId: Int): Boolean {
        if (userId == 0) {
            // 主实例：用原来的 launch intent，只是把发起方从浮层换成这个前台 Activity。
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
            return true
        }
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return false
        val user = UserHandle.getUserHandleForUid(userId * PER_USER_RANGE)
        val activity = launcherApps.getActivityList(packageName, user).firstOrNull() ?: return false
        launcherApps.startMainActivity(activity.componentName, user, null, null)
        return true
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val TAG = "CloneLaunchTrampoline"
        private const val PER_USER_RANGE = 100_000
        private const val FINISH_TIMEOUT_MS = 60_000L
        private const val NO_COVER_FINISH_MS = 3_000L
        private const val MAIN_FINISH_DELAY_MS = 300L
        private const val EXTRA_PACKAGE = "clone_package"
        private const val EXTRA_USER_ID = "clone_user_id"

        fun intent(context: Context, packageName: String, userId: Int): Intent =
            Intent(context, CloneLaunchTrampolineActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_USER_ID, userId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
}
