package com.slideindex.app.external

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.slideindex.app.MainActivity
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.gesture.ActionInvocation
import com.slideindex.app.gesture.ActionInvokeResult
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionCenterCatalog
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 动作链接的唯一入口：`xgesture://open/action?type=<GestureActionType>[&payload=...]`。
 *
 * 一条链接只有两种结果（见 [ActionLinkRoute]）：
 * - 能执行 → 直接执行，不建任何界面；
 * - 不能执行（手势专属 / 缺 payload / shell 与组合）→ 打开动作详情页。
 *
 * 为什么必须是独立 Activity：`MainActivity` 一 `onCreate` 就 `setContent` 建整棵 UI，
 * 让它接 `/action` 就做不到“执行完不拉起界面”，还会顺带切 tab。
 *
 * 组件声明见 `AndroidManifest.xml`；外部调用页的文案见 [ExternalInvocationCatalog]。
 */
@AndroidEntryPoint
class ActionLinkDispatchActivity : ComponentActivity() {

    @Inject
    lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 不能在 onCreate 里同步执行：Activity 还没进入 resumed（没有可见窗口）时启动别的
        // Activity 会被后台启动限制拒绝，OPEN_LINK 这类动作会误判成失败并回落到动作页。
        // 等一帧、窗口真正可见后再派发。
        window.decorView.post(::dispatchAndFinish)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        window.decorView.post(::dispatchAndFinish)
    }

    private fun dispatchAndFinish() {
        if (isFinishing || isDestroyed) return
        dispatch(intent)
        finishTransparent()
    }

    private fun dispatch(intent: Intent?) {
        val type = resolveType(intent)
        val payload = intent?.getStringExtra(EXTRA_PAYLOAD)
            ?: intent?.data?.getQueryParameter(AppLinks.PAYLOAD_PARAM)
            ?: ""
        val entry = type?.let(ActionCenterCatalog::entryOf)

        // 应用内「打开配置」用：跳过执行判断，直接落动作详情页
        if (intent?.getBooleanExtra(EXTRA_FORCE_PAGE, false) == true) {
            openActionPage(type, payload)
            return
        }

        when (ActionLinkRoute.decide(type, payload, entry?.testKind)) {
            ActionLinkTarget.IGNORE -> toast(R.string.action_link_unknown)
            ActionLinkTarget.OPEN_PAGE -> openActionPage(type, payload)
            ActionLinkTarget.EXECUTE -> {
                val actionType = type ?: return
                // payload 是用户/自动化拼的，解析失败按“执行失败”处理，落回动作页让用户重填。
                val action = runCatching { GestureAction.from(actionType, payload) }.getOrNull()
                if (action == null) {
                    toast(R.string.action_center_test_failed)
                    openActionPage(actionType, payload)
                    return
                }
                val result = ActionInvocation.invoke(
                    context = this,
                    action = action,
                    settings = deps.settingsRepository.readSnapshot(),
                )
                if (result != ActionInvokeResult.EXECUTED) {
                    toast(result.messageRes())
                    openActionPage(actionType, payload)
                }
            }
        }
    }

    private fun resolveType(intent: Intent?): GestureActionType? =
        (intent?.getStringExtra(EXTRA_TYPE) ?: intent?.data?.getQueryParameter(AppLinks.TYPE_PARAM))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { GestureActionType.valueOf(it) }.getOrNull() }

    /**
     * 转发给主界面：仍然走 `EXTRA_NAV_ROUTE`，所以落栈与原来的深链完全一致
     * （库 tab → `[ActionCenter, ActionDetail]`）。
     */
    private fun openActionPage(type: GestureActionType?, payload: String = "") {
        type ?: return
        // 微件组件靠 payload 区分具体组件；执行失败回落详情页时也要把它带过去，
        // 否则会落到该 type 的默认组件，而不是链接指定的组件。
        val route = buildString {
            append(MainActivity.NAV_ROUTE_ACTION_DETAIL_PREFIX)
            append(type.name)
            if (type == GestureActionType.FLOAT_COMPONENT && payload.isNotBlank()) {
                append('|')
                append(Uri.encode(payload))
            }
        }
        // 主题会切换启用哪个 MainActivity*（基础 MainActivity 可能被禁用），
        // 硬编码类名会抛 ActivityNotFoundException；优先用系统解析到的启动 Intent。
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        startActivity(
            launchIntent
                .putExtra(
                    MainActivity.EXTRA_NAV_ROUTE,
                    route,
                )
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                ),
        )
    }

    private fun toast(messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }

    private fun finishTransparent() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun ActionInvokeResult.messageRes(): Int = when (this) {
        ActionInvokeResult.EXECUTED -> R.string.action_center_test_success
        ActionInvokeResult.FAILED -> R.string.action_center_test_failed
        ActionInvokeResult.UNAVAILABLE -> R.string.action_center_test_unavailable
    }

    companion object {
        /** 免 URL 编码的调用方式：`am start -a ...RUN_ACTION --es type BACK`。 */
        const val ACTION_RUN_ACTION = "com.slideindex.app.action.RUN_ACTION"

        const val EXTRA_TYPE = AppLinks.TYPE_PARAM
        const val EXTRA_PAYLOAD = AppLinks.PAYLOAD_PARAM

        /** 只开动作详情页、不执行（搜索面板「打开配置」用）。 */
        const val EXTRA_FORCE_PAGE = "force_page"
    }
}
