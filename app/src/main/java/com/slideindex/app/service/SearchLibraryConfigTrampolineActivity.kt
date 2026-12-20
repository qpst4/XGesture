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
 * 搜索面板「库」里点「打开配置 / 执行组件」的中转。
 *
 * 搜索面板是浮层窗口，直接从浮层 context 启动 Activity 会被后台启动限制拦掉。
 * 这里用透明 Activity 中转，等窗口可见后再启动目标页（与 ActionLinkDispatchActivity 一致）。
 *
 * 执行浮层组件时还要多等一会儿：面板收起会连带收 IME，而 IME 收起钩子会关闭刚弹出的
 * 组件浮窗（真机表现：剪贴板窗口闪一下就没了）。所以延后执行，并保持 App 前台到浮窗稳定。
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
        val deferFinish = runCatching { dispatch(intent) }.getOrDefault(false)
        if (deferFinish) return
        finishWithTransition()
    }

    private fun finishWithTransition() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    /** @return true 表示自己负责收尾（异步路径）。 */
    private fun dispatch(intent: Intent?): Boolean {
        val directShortcutId = intent?.getStringExtra(EXTRA_RUN_DIRECT_SHORTCUT_ID)
        if (!directShortcutId.isNullOrBlank()) {
            window.decorView.postDelayed(
                {
                    runCatching {
                        val settings = deps.settingsRepository.readSnapshot()
                        val shortcut = settings.activityShortcuts.firstOrNull {
                            it.id == directShortcutId
                        }
                        if (shortcut != null) {
                            com.slideindex.app.activity.ActivityShortcutLauncher.launch(
                                context = this,
                                shortcut = shortcut,
                                settings = settings,
                            )
                        }
                    }
                    window.decorView.postDelayed({ finishWithTransition() }, 2500)
                },
                900,
            )
            return true
        }
        if (intent?.getStringExtra(EXTRA_RUN_ACTION) != null) {
            val action = actionFrom(intent) ?: return false
            window.decorView.postDelayed(
                {
                    runCatching {
                        ActionInvocation.invoke(
                            context = this,
                            action = action,
                            settings = deps.settingsRepository.readSnapshot(),
                        )
                    }
                    window.decorView.postDelayed({ finishWithTransition() }, 2500)
                },
                900,
            )
            return true
        }
        val componentDetailType = intent?.getStringExtra(EXTRA_COMPONENT_DETAIL_TYPE)
        if (componentDetailType != null) {
            startLaunchIntent(
                com.slideindex.app.MainActivity.NAV_ROUTE_COMPONENT_DETAIL_PREFIX + componentDetailType,
            )
            return false
        }
        val forcePageType = intent?.getStringExtra(EXTRA_FORCE_PAGE_TYPE)
        if (forcePageType != null) {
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
            return false
        }
        val navRoute = intent?.getStringExtra(EXTRA_NAV_ROUTE)
        if (navRoute != null) {
            startLaunchIntent(navRoute)
            return false
        }
        val uri = intent?.getStringExtra(EXTRA_URI)
        if (uri != null) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val action = actionFrom(intent)
        if (action != null) {
            startActivity(ActionConfigActivity.createIntent(this, action))
        }
        return false
    }

    private fun startLaunchIntent(navRoute: String) {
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
    }

    companion object {
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_NAV_ROUTE = "nav_route"
        private const val EXTRA_FORCE_PAGE_TYPE = "force_page_type"
        private const val EXTRA_COMPONENT_DETAIL_TYPE = "component_detail_type"
        private const val EXTRA_RUN_ACTION = "run_action"
        private const val EXTRA_RUN_DIRECT_SHORTCUT_ID = "run_direct_shortcut_id"

        fun createIntent(context: Context, action: GestureAction): Intent {
            val encoded = QuickLauncherItemCodec.encodeActionPayload(action)
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_ACTION, encoded)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun createRunIntent(context: Context, action: GestureAction): Intent {
            val encoded = QuickLauncherItemCodec.encodeActionPayload(action)
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_RUN_ACTION, encoded)
                .putExtra(EXTRA_ACTION, encoded)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        /** 执行「应用内直达 → 我的直达」；由中转 Activity 保证浮层退出后目标页能正常拉起。 */
        fun createRunDirectShortcutIntent(context: Context, shortcutId: String): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_RUN_DIRECT_SHORTCUT_ID, shortcutId)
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

        /** 打开设置搜索索引里的任意设置页（动作的独立配置页走这里）。 */
        fun createAppNavKeyIntent(
            context: Context,
            key: com.slideindex.app.ui.navigation.AppNavKey,
        ): Intent = createNavRouteIntent(
            context,
            com.slideindex.app.MainActivity.NAV_ROUTE_APP_NAV_KEY_PREFIX +
                com.slideindex.app.ui.navigation.AppNavRouteCodec.encode(key),
        )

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
