package com.slideindex.app.link

import android.content.Context
import android.content.Intent

/**
 * 选择器「规则」模式 → 主界面规则编辑页的跳板。
 *
 * 选择器是独立 task 里的透明 Activity，规则编辑页在主界面的 Miuix NavHost 里，
 * 所以这里只负责把「链接 + 目标应用」作为启动参数交给主界面，
 * 由它转成 `AppNavKey.EditLinkRule` 的预填参数（对标 LinkGo 的 ACTION_CREATE_RULE）。
 *
 * **不能写死 `Intent(context, MainActivity::class.java)`**：图标主题会把桌面入口切到
 * `MainActivityArm` / `MainActivityHole` / … 这些子类上，基础 `MainActivity` 在
 * PackageManager 里是 disabled 的。写死它会得到 `am start` 的
 * "Activity class does not exist"，应用内 `startActivity` 则静默返回 -92（界面毫无反应）。
 * 真机（Meizu 21 / Android 16）实测：`cmd package resolve-activity` 解析到的是 `.MainActivityArm`。
 */
object LinkRuleEditLauncher {

    const val EXTRA_PREFILL_URL = "extra_link_rule_prefill_url"
    const val EXTRA_PREFILL_PACKAGE = "extra_link_rule_prefill_package"
    const val EXTRA_PREFILL_LABEL = "extra_link_rule_prefill_label"

    fun open(context: Context, url: String, targetPackage: String, label: String?) {
        // 取「当前启用的桌面入口」：它一定是 MainActivity 的子类，启动后同样会走
        // applyLaunchIntent → MainNavHost 的预填分支。
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN)
                .setPackage(context.packageName)
                .addCategory(Intent.CATEGORY_LAUNCHER)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.putExtra(EXTRA_PREFILL_URL, url)
        intent.putExtra(EXTRA_PREFILL_PACKAGE, targetPackage)
        intent.putExtra(EXTRA_PREFILL_LABEL, label)
        runCatching { context.startActivity(intent) }
    }

    fun readPrefill(intent: Intent?): LinkRulePrefill? {
        if (intent == null) return null
        val url = intent.getStringExtra(EXTRA_PREFILL_URL)?.takeIf { it.isNotBlank() } ?: return null
        val targetPackage = intent.getStringExtra(EXTRA_PREFILL_PACKAGE)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return LinkRulePrefill(
            url = url,
            targetPackage = targetPackage,
            label = intent.getStringExtra(EXTRA_PREFILL_LABEL),
        )
    }
}

/** 从选择器带过来的规则预填数据。 */
data class LinkRulePrefill(
    val url: String,
    val targetPackage: String,
    val label: String? = null,
)
