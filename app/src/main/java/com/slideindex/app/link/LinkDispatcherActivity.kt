package com.slideindex.app.link

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.slideindex.app.R
import com.slideindex.app.overlay.pickresult.PickResultUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 链接分发跳板 Activity（透明主题，接收系统 VIEW 意图进行规则匹配、直达跳转与浏览器兜底）。
 */
class LinkDispatcherActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(incoming: Intent?) {
        if (incoming == null) {
            finish()
            return
        }

        val action = incoming.action
        val rawTarget = if (action == Intent.ACTION_VIEW) {
            incoming.dataString
        } else if (action == Intent.ACTION_SEND && incoming.type == "text/plain") {
            incoming.getStringExtra(Intent.EXTRA_TEXT) ?: incoming.dataString
        } else {
            incoming.dataString
        }

        if (rawTarget.isNullOrBlank()) {
            finish()
            return
        }

        lifecycleScope.launch {
            val url = PickResultUrl.normalizeOpenableUrl(rawTarget) ?: rawTarget.trim()
            val trace = LinkDispatcher.routeWithTrace(this@LinkDispatcherActivity, url)
            val result = trace.finalResult

            when (result) {
                is LinkDispatchResult.Routed -> {
                    LinkLauncher.openRouted(
                        context = this@LinkDispatcherActivity,
                        rawUrl = url,
                        result = result,
                        steps = trace.steps,
                    )
                    finish()
                }
                is LinkDispatchResult.Exempted -> {
                    handleFallbackOrSelector(
                        url,
                        getString(R.string.link_dispatcher_activity_exempt_domain, result.domain),
                    )
                }
                is LinkDispatchResult.SystemDefault -> {
                    handleFallbackOrSelector(
                        result.url,
                        getString(R.string.link_dispatcher_activity_redispatched_unmatched),
                    )
                }
                LinkDispatchResult.NoRule -> {
                    handleFallbackOrSelector(url, null)
                }
                LinkDispatchResult.Failed -> {
                    Toast.makeText(this@LinkDispatcherActivity, R.string.link_dispatch_no_app, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    private suspend fun handleFallbackOrSelector(url: String, reason: String?) {
        val fallbackPkg = LinkRuleRepository.getFallbackBrowser(this@LinkDispatcherActivity)
        if (!fallbackPkg.isNullOrBlank()) {
            LinkLauncher.launch(
                context = this@LinkDispatcherActivity,
                url = url,
                targetPackage = fallbackPkg,
                excludeFromRecents = false,
            )
            LinkDispatchHistoryRepository.record(
                context = this@LinkDispatcherActivity,
                rawUrl = url,
                finalUrl = url,
                matchedRuleName = reason ?: getString(R.string.link_dispatcher_activity_fallback_browser),
                targetPackage = fallbackPkg,
                isSuccess = true,
            )
            finish()
        } else {
            // 选择器首帧所需数据（应用列表 + 排序/隐藏/倒计时/小窗偏好）在跳板里一次查好带过去：
            // 弹层一出现就是最终内容与最终高度，不会在弹出动画中途被数据撑高。
            val bootstrap = withContext(Dispatchers.IO) { buildSelectorBootstrap(url) }
            val soleBrowser = bootstrap.apps.singleOrNull { it.isBrowser }
            if (soleBrowser != null) {
                LinkLauncher.launch(
                    context = this@LinkDispatcherActivity,
                    url = url,
                    targetPackage = soleBrowser.packageName,
                    excludeFromRecents = false,
                )
                LinkDispatchHistoryRepository.record(
                    context = this@LinkDispatcherActivity,
                    rawUrl = url,
                    finalUrl = url,
                    matchedRuleName = reason ?: getString(R.string.link_dispatcher_activity_sole_browser),
                    targetPackage = soleBrowser.packageName,
                    isSuccess = true,
                )
                finish()
            } else {
                val selectorIntent = Intent(this@LinkDispatcherActivity, BrowserSelectorActivity::class.java).apply {
                    putExtra(BrowserSelectorActivity.EXTRA_URL, url)
                    putExtra(BrowserSelectorActivity.EXTRA_BOOTSTRAP, BrowserSelectorActivity.encodeBootstrap(bootstrap))
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(selectorIntent)
                finish()
            }
        }
    }

    private suspend fun buildSelectorBootstrap(url: String): BrowserSelectorBootstrap {
        val browsers = BrowserSelectorActivity.queryBrowsers(this)
        // 能响应该链接的原生应用排在浏览器后面（对标 LinkGo 的推荐应用）。
        val schemeApps = BrowserSelectorActivity.querySchemeApps(this, url)
        val savedOrder = LinkRuleRepository.getBrowserOrderList(this)
        val savedHidden = LinkRuleRepository.getBrowserHiddenList(this)
        val timerEnabled = LinkRuleRepository.isSelectorTimerEnabled(this)
        val timerSeconds = LinkRuleRepository.getSelectorTimerSeconds(this)
        val smallWindow = LinkRuleRepository.isOpenInSmallWindowEnabled(this)
        val orderedBrowsers = browsers.sortedBy { app ->
            val idx = savedOrder.indexOf(app.packageName)
            if (idx != -1) idx else 1000
        }
        return BrowserSelectorBootstrap(
            apps = orderedBrowsers + schemeApps,
            hidden = savedHidden,
            timerEnabled = timerEnabled,
            timerSeconds = timerSeconds,
            smallWindow = smallWindow,
        )
    }
}
