package com.slideindex.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.gesture.ActionInvocation
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.actionconfig.ActionConfigActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 搜索面板「库」里点「打开配置」的中转。
 *
 * 搜索面板是浮层窗口，直接从浮层 context 启动 Activity 会被后台启动限制拦掉
 * （真机表现：面板收起了，目标页没出来）。这里用透明 Activity 中转一次：
 * 等窗口真正可见后再启动目标页——`ActionLinkDispatchActivity` 也是这么做的，
 * 在 `onCreate` 里同步 `startActivity` 会因为窗口还没 resumed 而被拒。
 */
@AndroidEntryPoint
class SearchLibraryConfigTrampolineActivity : ComponentActivity() {

    @Inject
    lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        window.decorView.post(::dispatchAndFinish)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        window.decorView.post(::dispatchAndFinish)
    }

    private fun dispatchAndFinish() {
        if (isFinishing || isDestroyed) return
        runCatching { dispatch(intent) }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun dispatch(intent: Intent?) {
        // 用 Activity context 执行动作：浮层/服务 context 下部分组件（剪贴板）窗口拿不到焦点
        val runActionPayload = intent?.getStringExtra(EXTRA_RUN_ACTION)
        if (runActionPayload != null) {
            val action = actionFrom(intent)
            if (action != null) {
                val result = ActionInvocation.invoke(
                    context = this,
                    action = action,
                    settings = deps.settingsRepository.readSnapshot(),
                )
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                    {
                        android.widget.Toast.makeText(
                            this,
                            "800ms 后浮窗显示: " +
                                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isShowing,
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    800,
                )
                // 诊断用：搜索面板执行库条目时把结果显式告诉用户（debug 包）
                if (com.slideindex.app.BuildConfig.DEBUG) {
                    android.widget.Toast.makeText(
                        this,
                        "库执行: ${result.name} / 浮窗显示: ${com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isShowing}",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            return
        }
        val componentDetailType = intent?.getStringExtra(EXTRA_COMPONENT_DETAIL_TYPE)
        if (componentDetailType != null) {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent(this, com.slideindex.app.MainActivity::class.java)
            startActivity(
                launchIntent
                    .putExtra(
                        com.slideindex.app.MainActivity.EXTRA_NAV_ROUTE,
                        com.slideindex.app.MainActivity.NAV_ROUTE_COMPONENT_DETAIL_PREFIX +
                            componentDetailType,
                    )
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    ),
            )
            return
        }
        val forcePageType = intent?.getStringExtra(EXTRA_FORCE_PAGE_TYPE)
        if (forcePageType != null) {
            // 走已验证的动作链接分发器，只开详情页不执行
            startActivity(
                Intent(this, com.slideindex.app.external.ActionLinkDispatchActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .setData(
                        Uri.parse(com.slideindex.app.external.AppLinks.actionUriString(forcePageType, "")),
                    )
                    .putExtra(
                        com.slideindex.app.external.ActionLinkDispatchActivity.EXTRA_FORCE_PAGE,
                        true,
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        val navRoute = intent?.getStringExtra(EXTRA_NAV_ROUTE)
        if (navRoute != null) {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent(this, com.slideindex.app.MainActivity::class.java)
            startActivity(
                launchIntent
                    .putExtra(com.slideindex.app.MainActivity.EXTRA_NAV_ROUTE, navRoute)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    ),
            )
            return
        }
        val uri = intent?.getStringExtra(EXTRA_URI)
        if (uri != null) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val action = actionFrom(intent)
        if (action != null) {
            startActivity(ActionConfigActivity.createIntent(this, action))
        }
    }

    companion object {
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_NAV_ROUTE = "nav_route"
        private const val EXTRA_FORCE_PAGE_TYPE = "force_page_type"
        private const val EXTRA_COMPONENT_DETAIL_TYPE = "component_detail_type"
        private const val EXTRA_RUN_ACTION = "run_action"

        fun createIntent(context: Context, action: GestureAction): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_ACTION, QuickLauncherItemCodec.encodeActionPayload(action))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createRunIntent(context: Context, action: GestureAction): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_RUN_ACTION, QuickLauncherItemCodec.encodeActionPayload(action))
                .putExtra(EXTRA_ACTION, QuickLauncherItemCodec.encodeActionPayload(action))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createComponentDetailIntent(context: Context, componentType: String): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_COMPONENT_DETAIL_TYPE, componentType)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createForcePageIntent(context: Context, actionType: String): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_FORCE_PAGE_TYPE, actionType)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createNavRouteIntent(context: Context, route: String): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_NAV_ROUTE, route)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createUriIntent(context: Context, uri: String): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_URI, uri)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun actionFrom(intent: Intent?): GestureAction? =
            intent?.getStringExtra(EXTRA_ACTION)?.let(QuickLauncherItemCodec::parseActionPayload)
    }
}
