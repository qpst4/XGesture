package com.slideindex.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.actionconfig.ActionConfigActivity

/**
 * 搜索面板「库」里点「打开配置」的中转。
 *
 * 搜索面板是浮层窗口，直接从浮层 context `startActivity` 打开配置页会被后台启动限制拦掉
 * （真机表现：面板收起了，配置页没出来）。这里用透明 Activity 中转一次：
 * 它在**前台应用身份**下启动 [ActionConfigActivity]，随后立刻 finish。
 */
class SearchLibraryConfigTrampolineActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        val navRoute = intent.getStringExtra(EXTRA_NAV_ROUTE)
        val uri = intent.getStringExtra(EXTRA_URI)
        if (navRoute != null) {
            // 动作详情页只能走主界面内部路由：EXTRA_NAV_ROUTE = "action_detail:<TYPE>"
            runCatching {
                startActivity(
                    Intent(this, com.slideindex.app.MainActivity::class.java)
                        .putExtra(com.slideindex.app.MainActivity.EXTRA_NAV_ROUTE, navRoute)
                        // 与 ActionLinkDispatchActivity.openActionPage 同一组 flag：
                        // 已有主界面实例时必须走 CLEAR_TOP 才会回调 onNewIntent，否则路由被忽略
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION,
                        ),
                )
            }
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            return
        }
        if (uri != null) {
            // 微件组件等没有独立配置 Activity 的条目：交给 deep link 处理（与动作详情页同一入口）
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        } else {
            val action = actionFrom(intent)
            if (action != null) {
                runCatching { startActivity(ActionConfigActivity.createIntent(this, action)) }
            }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_NAV_ROUTE = "nav_route"

        fun createIntent(context: Context, action: GestureAction): Intent {
            val intent = Intent(context, SearchLibraryConfigTrampolineActivity::class.java)
                .putExtra(EXTRA_ACTION, QuickLauncherItemCodec.encodeActionPayload(action))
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
