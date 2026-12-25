package com.slideindex.app.clipboardoverlay.capsule

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.asImageBitmap
import com.slideindex.app.R
import com.slideindex.app.link.LinkDispatchResult
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkDispatcher
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.link.LinkMatchType
import com.slideindex.app.link.LinkRuleAction
import com.slideindex.app.link.LinkRuleIconStorage
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.link.LinkResolveStrategy
import com.slideindex.app.overlay.pickresult.PickResultUrl
import com.slideindex.app.util.toSafeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 胶囊的目标应用预测：**本地快预测 + 后台深度解析**两段式，与 LinkGo-X
 * `WindowRouter.predictTargetFastLocal` / `predictTargetDeepResolve` 同构。
 *
 * - 快预测：[LinkDispatcher.route] 走 `resolveShortLinks = false`，不发任何网络请求，
 *   只用本地规则 + 包管理器；胶囊首帧靠它。
 * - 深度预测：允许短链 302/HTML 跳转解析，命中目标变了再原地刷新胶囊与通知。
 *
 * 这里刻意不复用 `previewLinkTarget()`：那个函数只回 label/icon，丢掉了「命中 Shell 规则」
 * 这类需要换文案的分支，而胶囊要按 [CapsuleChipKind] 渲染不同前缀。
 */
internal object ClipboardLinkCapsuleTargets {

    /**
     * 一条链接可能出现**多个**胶囊：命中几条规则就几条（每条锁定一个规则 id）。
     *
     * 只有 0 / 1 条规则时保持原来的单胶囊行为（走 [predict]，包含「定位不到应用」的处理）；
     * 多条规则时每条规则单独一个胶囊，点击只按该规则分发。
     */
    suspend fun predictAll(
        context: Context,
        url: String,
        sourceText: String?,
        sourcePackage: String = "",
    ): List<CapsuleTarget> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val rules = runCatching { LinkRuleRepository.loadRules(appContext) }
            .getOrDefault(emptyList())
            .filter { it.isEnabled }
            .filter { rule -> runCatching { LinkDispatcher.matchRule(url, rule) }.getOrDefault(false) }
        if (rules.size <= 1) {
            return@withContext listOf(
                predict(appContext, url, sourceText, deep = false, sourcePackage = sourcePackage),
            )
        }
        rules.map { rule -> targetForRule(appContext, url, rule) }
    }

    /**
     * 纯文本 / 混合文本的规则匹配。
     *
     * - 普通规则维持整段文本匹配，每条规则一个候选；
     * - 开启 [LinkDispatchRule.textMultiMatch] 的正则规则按每个命中片段分别生成候选；
     * - 已从文本提取出的 URL 仍优先，多匹配命中只剔除与 URL 区间重叠的那些。
     *
     * 输出按规则优先级分组，组内按原文出现顺序排列。
     */
    suspend fun predictTextRules(
        context: Context,
        text: String,
        urls: List<String>,
    ): List<CapsuleTarget> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val enabled = runCatching { LinkRuleRepository.loadRules(appContext) }
            .getOrDefault(emptyList())
            .filter { it.isEnabled }
        val normalizedUrls = urls.map { PickResultUrl.normalizeOpenableUrl(it) ?: it }
        val matchedOnUrls = enabled.filter { rule ->
            normalizedUrls.any { url ->
                runCatching { LinkDispatcher.matchRule(url, rule) }.getOrDefault(false)
            }
        }.map { it.id }.toSet()
        val urlRanges = runCatching { PickResultUrl.findOpenableUrlRanges(text) }
            .getOrDefault(emptyList())
        buildList {
            for (rule in enabled) {
                val multi = rule.textMultiMatch && rule.matchType == LinkMatchType.REGEX
                if (multi) {
                    val seen = HashSet<String>()
                    for (hit in LinkDispatcher.findTextRuleMatches(text, rule)) {
                        val overlapsUrl = urlRanges.any { range ->
                            hit.start < range.last + 1 && hit.end > range.first
                        }
                        if (overlapsUrl) continue
                        if (!seen.add(hit.text.trim())) continue
                        add(textRuleTarget(appContext, hit.text, rule))
                    }
                } else {
                    if (rule.id in matchedOnUrls) continue
                    if (runCatching { LinkDispatcher.matchRule(text, rule) }.getOrDefault(false)) {
                        add(textRuleTarget(appContext, text, rule))
                    }
                }
            }
        }
    }

    private fun textRuleTarget(
        appContext: Context,
        matchedText: String,
        rule: LinkDispatchRule,
    ): CapsuleTarget {
        val target = targetForRule(appContext, matchedText, rule)
        return target.copy(
            label = target.label?.takeIf(String::isNotBlank)
                ?: rule.name.takeIf(String::isNotBlank)
                ?: rule.pattern,
            // 纯文本规则没有可承载的 App 目标时也必须是规则胶囊：点击要按 ruleId 执行。
            kind = if (target.kind == CapsuleChipKind.MANUAL) CapsuleChipKind.RULE else target.kind,
            ruleId = rule.id,
            dispatchUrl = matchedText,
        )
    }

    /**
     * 首帧之后的后台补算：先解析短链，再用**真实地址**枚举全部命中规则。
     *
     * 返回 null 表示「不需要补算」：命中原始地址的规则里没人要求解析、解析失败、
     * 地址没变、或解析后一条规则都不命中。这样不会给每条复制都发网络请求，
     * 也不会拖慢首帧（首帧仍然只用原始地址匹配）。
     */
    suspend fun predictResolvedAll(
        context: Context,
        url: String,
    ): List<CapsuleTarget>? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val enabled = runCatching { LinkRuleRepository.loadRules(appContext) }
            .getOrDefault(emptyList())
            .filter { it.isEnabled }
        val normalized = PickResultUrl.normalizeOpenableUrl(url) ?: url
        val rawMatches = enabled.filter { rule -> matches(normalized, rule) }
        // 与分发层一致：命中原始地址的规则里有人要求解析才发网络请求。
        if (rawMatches.none { it.resolveShortLink && it.resolveStrategy != LinkResolveStrategy.NONE }) {
            return@withContext null
        }
        val resolved = runCatching { LinkDispatcher.resolveShortLink(normalized) }.getOrNull()
            ?: return@withContext null
        if (resolved == normalized) return@withContext null
        val matched = enabled.filter { rule -> matches(resolved, rule) }
        if (matched.isEmpty()) return@withContext null
        matched.map { rule -> targetForRule(appContext, resolved, rule) }
    }

    private fun matches(url: String, rule: LinkDispatchRule): Boolean =
        runCatching { LinkDispatcher.matchRule(url, rule) }.getOrDefault(false)

    /** 把一条命中的规则翻译成一个胶囊目标：Shell/分发型用规则名，其余用目标应用。 */
    private fun targetForRule(
        appContext: Context,
        url: String,
        rule: LinkDispatchRule,
    ): CapsuleTarget {
        val ruleLabel = LinkDispatcher.ruleDisplayName(rule, url).takeIf(String::isNotBlank)
        if (rule.action == LinkRuleAction.RUN_SHELL && rule.targetPackage.isBlank()) {
            return CapsuleTarget(
                label = ruleLabel,
                kind = CapsuleChipKind.RULE,
                icon = ruleIcon(appContext, rule) ?: manualIcon(appContext),
                ruleId = rule.id,
                dispatchUrl = url,
            )
        }
        val appTarget = resolveApp(
            context = appContext,
            url = url,
            targetPackage = rule.targetPackage.takeIf(String::isNotBlank),
            component = rule.component,
        ) ?: manualTarget(appContext)
        return appTarget.copy(
            // 规则名优先：两条规则打同一个应用时，光看应用名分不出来。
            label = ruleLabel ?: appTarget.label,
            icon = ruleIcon(appContext, rule) ?: appTarget.icon,
            ruleId = rule.id,
            dispatchUrl = url,
        )
    }

    suspend fun predict(
        context: Context,
        url: String,
        sourceText: String?,
        deep: Boolean,
        sourcePackage: String = "",
    ): CapsuleTarget = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val result = runCatching {
            LinkDispatcher.route(
                context = appContext,
                rawUrl = url,
                sourcePackage = sourcePackage,
                sourceText = sourceText,
                resolveShortLinks = deep,
            )
        }.getOrNull()

        // 这次是否**真的发生了短链解析**：直接从路由结果判断，**不额外发网络请求**。
        // `routeRulesWithTrace` 里只有「命中了带 resolveShortLink 的规则」才会调解析器；
        // 解析后继续匹配、若最终没命中任何规则，会返回 `SystemDefault(新URL)` 而不是 `NoRule`；
        // 命中豁免域名则返回 `Exempted(新URL)`。普通未命中的链接只会是 `NoRule`，不会误判。
        val normalized = PickResultUrl.normalizeOpenableUrl(url) ?: url
        val resolvedShortLink = when (result) {
            is LinkDispatchResult.SystemDefault -> result.url != normalized
            is LinkDispatchResult.Exempted -> result.url != normalized
            else -> false
        }

        val target = when (result) {
            is LinkDispatchResult.Routed -> {
                val rule = result.rule
                // Shell / 分发型规则没有目标应用可展示：文案退回「由 <规则名> 分发」。
                if (rule.action == LinkRuleAction.RUN_SHELL && rule.targetPackage.isBlank()) {
                    CapsuleTarget(
                        label = LinkDispatcher.ruleDisplayName(rule, result.inputUrl)
                            .takeIf(String::isNotBlank),
                        kind = CapsuleChipKind.RULE,
                        icon = ruleIcon(appContext, rule) ?: manualIcon(appContext),
                    )
                } else {
                    resolveApp(
                        context = appContext,
                        url = result.url,
                        targetPackage = rule.targetPackage.takeIf(String::isNotBlank),
                        component = rule.component,
                    ) ?: manualTarget(appContext)
                }
            }
            is LinkDispatchResult.Exempted -> resolveApp(appContext, result.url, null, null)
                ?: manualTarget(appContext)
            // 没命中任何规则（含短链解析后仍未命中）：不替用户选浏览器，文案就是「选择应用」，
            // 点击时现路由一次、由选择器决定用哪个 App。
            is LinkDispatchResult.SystemDefault -> manualTarget(appContext)
            LinkDispatchResult.NoRule -> manualTarget(appContext)
            LinkDispatchResult.Failed -> manualTarget(appContext)
            null -> manualTarget(appContext)
        }
        // 把这次预测用的分发结果一并带上，点击时直接执行（所见即所得）。
        // 「选择应用」不钉 route：否则点了会直接按 NoRule 开默认浏览器，和文案对不上。
        val routedRule = (result as? LinkDispatchResult.Routed)?.rule
        target.copy(
            icon = routedRule?.let { ruleIcon(appContext, it) } ?: target.icon,
            route = result.takeIf { target.kind != CapsuleChipKind.MANUAL },
            resolvedShortLink = resolvedShortLink,
        )
    }

    /** 编辑规则时选的自定义图标 / 指定应用图标。 */
    private fun ruleIcon(context: Context, rule: LinkDispatchRule) =
        when (rule.iconType) {
            LinkDispatchRule.ICON_TYPE_CUSTOM -> runCatching {
                LinkRuleIconStorage.loadBitmap(
                    context,
                    rule.iconValue.ifBlank { rule.iconPath },
                    ICON_PX,
                )?.asImageBitmap()
            }.getOrNull()
            LinkDispatchRule.ICON_TYPE_APP -> if (rule.iconValue.isNotBlank()) {
                runCatching {
                    context.packageManager
                        .getApplicationIcon(rule.iconValue)
                        .toSafeImageBitmap(ICON_PX)
                }.getOrNull()
            } else {
                null
            }
            else -> null
        }

    private fun manualTarget(context: Context): CapsuleTarget =
        CapsuleTarget(label = null, kind = CapsuleChipKind.MANUAL, icon = manualIcon(context))

    private fun manualIcon(context: Context) = runCatching {
        val drawable = androidx.core.content.ContextCompat.getDrawable(
            context,
            R.drawable.ic_clipboard_overlay_open,
        )
        // 通用链接占位图用统一的蓝色，亮/暗胶囊背景下都可见；
        // 规则自己选择的应用图标保持原色，不能被染成单色。
        drawable?.let { androidx.core.graphics.drawable.DrawableCompat.setTint(it, 0xFF8AB4F8.toInt()) }
        drawable?.toSafeImageBitmap(ICON_PX)
    }.getOrNull()

    /**
     * 按「显式包名 / 组件 → 默认处理应用」的顺序定位目标应用；定位不到返回 null
     * （调用方按 [CapsuleChipKind.MANUAL] 处理，点击时交给系统选择器）。
     */
    private fun resolveApp(
        context: Context,
        url: String,
        targetPackage: String?,
        component: String?,
    ): CapsuleTarget? {
        val intent = LinkLauncher.buildLaunchIntent(
            url = url,
            targetPackage = targetPackage.orEmpty(),
            excludeFromRecents = false,
            component = component,
        ) ?: return null
        val manager = context.packageManager
        val resolvedPackage = intent.component?.packageName
            ?: intent.`package`
            ?: manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo
                ?.packageName
                ?.takeUnless { it == "android" || it.contains("ResolverActivity") || it.contains("ChooserActivity") }
            ?: return null
        val info = runCatching { manager.getApplicationInfo(resolvedPackage, 0) }.getOrNull() ?: return null
        val label = runCatching { manager.getApplicationLabel(info).toString() }
            .getOrNull()
            ?.takeIf(String::isNotBlank)
            ?: return null
        val icon = runCatching { manager.getApplicationIcon(info).toSafeImageBitmap(ICON_PX) }.getOrNull()
        return CapsuleTarget(label = label, kind = CapsuleChipKind.APP, icon = icon)
    }

    private const val ICON_PX = 96

    /** 供通知内容点击时复用同一套路由（`LinkDispatcherActivity` 已经是完整分发入口）。 */
    fun openIntent(context: Context, url: String): Intent =
        Intent(context, com.slideindex.app.link.LinkDispatcherActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = android.net.Uri.parse(url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
}
