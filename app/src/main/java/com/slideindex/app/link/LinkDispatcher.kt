package com.slideindex.app.link

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.slideindex.app.overlay.pickresult.PickResultUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** 链接分发计算结果。 */
sealed class LinkDispatchResult {
    data class Routed(val rule: LinkDispatchRule, val url: String, val inputUrl: String = url) : LinkDispatchResult()
    data class Exempted(val domain: String, val url: String) : LinkDispatchResult()
    data class SystemDefault(val url: String, val inputUrl: String = url) : LinkDispatchResult()
    data object NoRule : LinkDispatchResult()
    data object Failed : LinkDispatchResult()
}

/** 单步短链解析与重分发追踪记录（用于沙盒测试展示完整链路）。 */
@Serializable
data class LinkRouteStep(
    val ruleName: String,
    val fromUrl: String,
    val resolvedUrl: String?,
)

/** 携带完整短链解析过程的路由结果。 */
data class LinkRouteTrace(
    val inputUrl: String,
    val steps: List<LinkRouteStep>,
    val finalResult: LinkDispatchResult,
)

/** 非链接文本中的一次正则命中（[start]/[end] 为原文下标，end 不含）。 */
data class LinkTextRuleMatch(
    val text: String,
    val start: Int,
    val end: Int,
)

/**
 * 链接匹配、重写与短链追踪分发核心引擎。
 */
object LinkDispatcher {
    private const val TAG = "LinkDispatcher"

    private val cachedPatterns = ConcurrentHashMap<String, Regex>()
    private val resolvedShortLinks = ConcurrentHashMap<String, String>()
    private const val SHORT_LINK_CACHE_LIMIT = 64

    fun matchRule(url: String, rule: LinkDispatchRule): Boolean {
        if (rule.pattern.isBlank()) return false
        return when (rule.matchType) {
            LinkMatchType.REGEX -> compile(rule.pattern)?.containsMatchIn(url) ?: false
            LinkMatchType.EXACT -> url.equals(rule.pattern, ignoreCase = true)
            LinkMatchType.CONTAINS -> matchesContains(url, rule.pattern)
        }
    }

    private fun matchesContains(url: String, pattern: String): Boolean {
        val trimmed = pattern.trim()
        if (looksLikeDomain(trimmed)) {
            val host = runCatching { URL(url).host }.getOrNull() ?: return false
            return host.equals(trimmed, ignoreCase = true) ||
                    host.endsWith(".$trimmed", ignoreCase = true)
        }
        return url.contains(trimmed, ignoreCase = true)
    }

    private fun looksLikeDomain(value: String): Boolean =
        DOMAIN_SHAPE.containsMatchIn(value) && !value.contains('/') && !value.contains(' ')

    fun applyTemplate(
        url: String,
        rule: LinkDispatchRule,
        extractGroups: List<String> = emptyList(),
        extraVariables: Map<String, String> = emptyMap(),
        keepUnresolvedPlaceholders: Boolean = false,
    ): String {
        val template = rule.template?.takeIf { it.isNotBlank() } ?: return url

        // 1. 若匹配类型是正则，预先解析主 pattern 捕获组（供 $1..$9 消费，并在 extractGroups 为空时回退给 {1}..{9}）
        val rulePatternMatch = if (rule.matchType == LinkMatchType.REGEX) {
            val regex = compile(rule.pattern)
            regex?.find(url)
        } else null

        // 2. 确定有效捕获组：优先调用方传入的提取组；其次规则自带的 extractPattern；
        // 最后才回退主正则捕获组（完全对齐 LinkGo 规范）。
        val fallbackGroups = rulePatternMatch?.groupValues?.drop(1).orEmpty()
        val ruleExtractGroups = if (extractGroups.isEmpty()) {
            rule.extractPattern?.let { pattern ->
                compile(pattern)?.find(url)?.groupValues?.drop(1)
            }.orEmpty()
        } else {
            extractGroups
        }
        val effectiveGroups = ruleExtractGroups.ifEmpty { fallbackGroups }
        val variables = buildLinkVariables(url, effectiveGroups) + extraVariables

        return TEMPLATE_PLACEHOLDER.replace(template) { match ->
            val backReference = match.groupValues[1]
            if (backReference.isNotEmpty()) {
                val index = backReference.toIntOrNull() ?: return@replace match.value
                return@replace rulePatternMatch?.groupValues?.getOrNull(index) ?: match.value
            }
            val key = match.groupValues[2]
            val raw = variables[key] ?: run {
                if (keepUnresolvedPlaceholders || key in EXTRA_TEMPLATE_KEYS) {
                    // 动作模板里的扩展变量只有调用方显式提供时才展开；
                    // 规则名展示则保留缺失的占位符，避免把名称吞成空串。
                    return@replace match.value
                }
                return@replace ""
            }
            applyTransform(raw, match.groupValues[3].ifEmpty { null })
        }
    }

    /**
     * 规则名按当前命中候选展开；变量与动作模板完全同源。
     *
     * 缺失的占位符保持原文；整个结果为空时退回原名，绝不把胶囊标签变成空串。
     */
    fun ruleDisplayName(
        rule: LinkDispatchRule,
        matchedText: String,
        extractGroups: List<String> = emptyList(),
    ): String {
        val rawName = rule.name
        if (rawName.isBlank()) return ""
        val expanded = applyTemplate(
            url = matchedText,
            rule = rule.copy(template = rawName),
            extractGroups = extractGroups,
            keepUnresolvedPlaceholders = true,
        )
        return expanded.takeIf { it.isNotBlank() } ?: rawName
    }

    /**
     * 文本多匹配规则在 [text] 里的全部非空命中。
     *
     * 只有显式开启 [LinkDispatchRule.textMultiMatch] 的正则规则才产生多个候选；
     * 返回的原文下标用于和已提取 URL 的区间做重叠剔除。
     */
    fun findTextRuleMatches(text: String, rule: LinkDispatchRule): List<LinkTextRuleMatch> {
        if (!rule.textMultiMatch || rule.matchType != LinkMatchType.REGEX || rule.pattern.isBlank()) {
            return emptyList()
        }
        val regex = compile(rule.pattern) ?: return emptyList()
        return regex.findAll(text).mapNotNull { match ->
            val value = match.value
            if (value.isBlank()) return@mapNotNull null
            LinkTextRuleMatch(
                text = value,
                start = match.range.first,
                end = match.range.last + 1,
            )
        }.toList()
    }

    private fun buildLinkVariables(
        url: String,
        effectiveGroups: List<String>,
    ): Map<String, String> {
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        return buildMap {
            put("url", url)
            put("0", url)
            put("scheme", uri?.scheme.orEmpty())
            put("host", uri?.host ?: uri?.authority.orEmpty())
            put("path", uri?.path.orEmpty())
            put("query", uri?.query.orEmpty())
            effectiveGroups.forEachIndexed { index, value ->
                put((index + 1).toString(), value)
            }
        }
    }

    private fun applyTransform(value: String, transformSuffix: String?): String {
        val suffix = transformSuffix ?: return value
        if (suffix.isBlank()) return value
        var current = value
        var rest = suffix
        // 按完整 token 顺序消费，不能按单个 '_' split：
        // "_url_enc" 必须是一个 token，而不是 "url" + "enc"。
        while (rest.isNotEmpty()) {
            val token = TRANSFORM_TOKENS.firstOrNull { rest.startsWith("_$it") } ?: break
            current = when (token) {
                "url_enc", "encode" -> runCatching {
                    URLEncoder.encode(current, "UTF-8")
                }.getOrDefault(current)
                "url_dec", "decode" -> runCatching {
                    URLDecoder.decode(current, "UTF-8")
                }.getOrDefault(current)
                "b64_enc" -> Base64.encodeToString(current.toByteArray(), Base64.NO_WRAP)
                "b64_dec" -> runCatching {
                    String(Base64.decode(current, Base64.DEFAULT))
                }.getOrDefault(current)
                else -> current
            }
            rest = rest.removePrefix("_$token")
        }
        return current
    }

    fun isExempt(url: String, sourcePackage: String, exempts: List<LinkExemptDomain>): String? {
        val host = runCatching { URL(url).host?.lowercase() }.getOrNull() ?: return null
        return exempts.firstOrNull { exempt ->
            if (!exempt.isEnabled || exempt.domain.isBlank()) return@firstOrNull false
            if (exempt.sourcePackage.isNotEmpty() &&
                !exempt.sourcePackage.equals(sourcePackage, ignoreCase = true)
            ) {
                return@firstOrNull false
            }
            val domain = exempt.domain.lowercase()
            host == domain || host.endsWith(".$domain")
        }?.domain
    }

    fun findRule(
        url: String,
        rules: List<LinkDispatchRule>,
    ): LinkDispatchRule? {
        val enabled = rules.filter { rule ->
            if (!rule.isEnabled) return@filter false
            if (rule.targetPackage.isBlank() &&
                rule.action == LinkRuleAction.OPEN_URL &&
                !(rule.resolveStrategy == LinkResolveStrategy.REDISPATCH &&
                    (rule.resolveShortLink ||
                        !rule.template.isNullOrBlank() ||
                        !rule.extractPattern.isNullOrBlank()))
            ) {
                return@filter false
            }
            true
        }
        // 对齐 LinkGo：先找命中的重分发规则，找不到再找普通跳转规则。
        return enabled.firstOrNull {
            it.resolveStrategy == LinkResolveStrategy.REDISPATCH && matchRule(url, it)
        } ?: enabled.firstOrNull { matchRule(url, it) }
    }

    /**
     * 检查给定的 URL 是否会命中一条尚未缓存的短链解析规则（即需要发起网络探测）。
     * 若命中且未缓存，返回该短链规则名称；否则返回 null。
     */
    suspend fun pendingShortLinkRuleName(context: Context, rawUrl: String): String? = withContext(Dispatchers.IO) {
        val normalized = PickResultUrl.normalizeOpenableUrl(rawUrl) ?: rawUrl
        val rules = LinkRuleRepository.loadRules(context)
        val exempts = LinkRuleRepository.loadExemptDomains(context)
        if (isExempt(normalized, "", exempts) != null) return@withContext null
        val rule = findRule(normalized, rules) ?: return@withContext null
        if (rule.resolveShortLink && rule.resolveStrategy != LinkResolveStrategy.NONE && !resolvedShortLinks.containsKey(normalized)) {
            ruleDisplayName(rule, normalized).ifBlank { rule.pattern }
        } else {
            null
        }
    }

    suspend fun routeWithTrace(
        context: Context,
        rawUrl: String,
        sourcePackage: String = "",
        sourceText: String? = null,
    ): LinkRouteTrace = routeRulesWithTrace(
        rawUrl = rawUrl,
        rules = LinkRuleRepository.loadRules(context),
        exempts = LinkRuleRepository.loadExemptDomains(context),
        sourcePackage = sourcePackage,
        sourceText = sourceText,
    )

    suspend fun routeCandidateWithTrace(
        context: Context,
        rawUrl: String,
        candidateRule: LinkDispatchRule,
        sourcePackage: String = "",
        sourceText: String? = null,
    ): LinkRouteTrace = routeRulesWithTrace(
        rawUrl = rawUrl,
        rules = LinkRuleRepository.loadRules(context),
        exempts = LinkRuleRepository.loadExemptDomains(context),
        sourcePackage = sourcePackage,
        sourceText = sourceText,
        preferredRule = candidateRule,
        strictPreferred = true,
    )

    internal suspend fun routeRulesWithTrace(
        rawUrl: String,
        rules: List<LinkDispatchRule>,
        exempts: List<LinkExemptDomain>,
        sourcePackage: String = "",
        sourceText: String? = null,
        preferredRule: LinkDispatchRule? = null,
        strictPreferred: Boolean = false,
        resolver: suspend (String) -> String? = defaultResolver,
    ): LinkRouteTrace = withContext(Dispatchers.IO) {
        var preferred = preferredRule
        val normalized = PickResultUrl.normalizeOpenableUrl(rawUrl) ?: rawUrl
        val steps = mutableListOf<LinkRouteStep>()

        var target = normalized
        val visited = mutableSetOf<String>()
        var finalResult: LinkDispatchResult = LinkDispatchResult.Failed
        var finished = false

        repeat(MAX_REDIRECTS + 1) {
            if (finished) return@repeat
            if (!visited.add(target)) {
                finalResult = LinkDispatchResult.Failed
                finished = true
                return@repeat
            }
            coroutineContext.ensureActive()
            val exemptDomain = isExempt(target, sourcePackage, exempts)
            if (exemptDomain != null) {
                finalResult = LinkDispatchResult.Exempted(exemptDomain, target)
                finished = true
                return@repeat
            }
            val rule = if (preferred != null) {
                val fixed = preferred
                preferred = null
                if (matchRule(target, fixed)) {
                    fixed
                } else if (strictPreferred) {
                    finalResult = LinkDispatchResult.NoRule
                    finished = true
                    return@repeat
                } else {
                    findRule(target, rules)
                }
            } else {
                findRule(target, rules)
            }
            if (rule == null) {
                finalResult = if (target == normalized) LinkDispatchResult.NoRule else LinkDispatchResult.SystemDefault(target)
                finished = true
                return@repeat
            }
            val resolved = if (rule.resolveShortLink && rule.resolveStrategy != LinkResolveStrategy.NONE) {
                resolver(target)
            } else {
                null
            }
            val effective = resolved ?: target
            val groups = rule.extractPattern?.let { pattern ->
                val regex = compile(pattern)
                val match = regex?.find(effective) ?: sourceText?.let { regex?.find(it) }
                match?.groupValues?.drop(1)
            }.orEmpty()
            steps.add(
                LinkRouteStep(
                    ruleName = ruleDisplayName(rule, effective, groups).ifBlank { rule.pattern },
                    fromUrl = target,
                    resolvedUrl = resolved,
                )
            )
            val rewritten = applyTemplate(effective, rule, groups)

            // RE_DISPATCH：解析出短链或模板改写出新链接时，拿新链接继续匹配全库规则；
            // 两者都没变化时按当前规则启动（对齐 LinkGo：空转的重分发不当普通直达，也不无限循环）。
            if (rule.resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                val next = rewritten.ifBlank { effective }
                if (next != effective || effective != target) {
                    target = next
                    return@repeat
                }
                finalResult = if (rule.targetPackage.isBlank()) {
                    LinkDispatchResult.SystemDefault(effective, inputUrl = target)
                } else {
                    LinkDispatchResult.Routed(rule, effective, inputUrl = target)
                }
                finished = true
                return@repeat
            }

            // 模板展开成空：OPEN_URL 视为失败；RUN_SHELL 保留空命令，交给执行端提示。
            if (rewritten.isBlank() && rule.action == LinkRuleAction.OPEN_URL) {
                finalResult = LinkDispatchResult.Failed
                finished = true
                return@repeat
            }
            val finalUrl = if (rule.action == LinkRuleAction.RUN_SHELL) rewritten else rewritten.ifBlank { effective }

            // Shell 动作可能没有目标应用：命中后由 LinkLauncher 执行命令。
            if (rule.targetPackage.isBlank() && rule.action == LinkRuleAction.OPEN_URL) {
                finalResult = LinkDispatchResult.SystemDefault(finalUrl, inputUrl = target)
                finished = true
                return@repeat
            }
            finalResult = LinkDispatchResult.Routed(rule, finalUrl, inputUrl = target)
            finished = true
        }

        LinkRouteTrace(
            inputUrl = normalized,
            steps = steps,
            finalResult = finalResult,
        )
    }

    suspend fun route(
        context: Context,
        rawUrl: String,
        sourcePackage: String = "",
        sourceText: String? = null,
        resolveShortLinks: Boolean = true,
    ): LinkDispatchResult = routeRulesWithTrace(
        rawUrl = rawUrl,
        rules = LinkRuleRepository.loadRules(context),
        exempts = LinkRuleRepository.loadExemptDomains(context),
        sourcePackage = sourcePackage,
        sourceText = sourceText,
        resolver = if (resolveShortLinks) defaultResolver else noopResolver,
    ).finalResult

    /**
     * 供单元测试注入规则库的轻量入口。
     *
     * 运行时一律走 [routeRulesWithTrace]，这里只是同一内核的结果视图，
     * 避免再出现「测试能跑通、真实入口只跑一跳」的双实现。
     */
    internal suspend fun routeWithRules(
        url: String,
        rules: List<LinkDispatchRule>,
        exempts: List<LinkExemptDomain> = emptyList(),
        sourcePackage: String = "",
        sourceText: String? = null,
        resolver: suspend (String) -> String? = defaultResolver,
    ): LinkDispatchResult = routeRulesWithTrace(
        rawUrl = url,
        rules = rules,
        exempts = exempts,
        sourcePackage = sourcePackage,
        sourceText = sourceText,
        resolver = resolver,
    ).finalResult

    private val defaultResolver: suspend (String) -> String? = { resolveShortLink(it) }
    private val noopResolver: suspend (String) -> String? = { null }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    suspend fun resolveShortLink(url: String): String? = withContext(Dispatchers.IO) {
        resolvedShortLinks[url]?.let { return@withContext it }
        val resolved = resolveUrlInternal(url)
        val result = if (!resolved.isNullOrBlank() && resolved != url) resolved else null
        if (result != null) {
            if (resolvedShortLinks.size >= SHORT_LINK_CACHE_LIMIT) resolvedShortLinks.clear()
            resolvedShortLinks[url] = result
        }
        result
    }

    /**
     * 深度追踪短链重定向（对标 LinkGo 完整算法）：
     * 1. 现代完整 Chrome 120 UA + 中文语言头；
     * 2. 跨跳自动维持并透传 Set-Cookie，防止知乎/微博等平台风控；
     * 3. 兼容 HTTP 3xx Location 相对/绝对路径解析；
     * 4. 兼容 HTTP 200 下 HTML Meta Refresh 刷新标签嗅探；
     * 5. 兼容 HTTP 200 下 JavaScript window.location 重定向嗅探与字面量还原。
     */
    private suspend fun resolveUrlInternal(originalUrl: String): String = withContext(Dispatchers.IO) {
        var currentUrl = originalUrl
        var cookie: String? = null
        val maxRedirects = 10

        try {
            repeat(maxRedirects) {
                coroutineContext.ensureActive()
                val requestBuilder = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")

                if (cookie != null) {
                    requestBuilder.header("Cookie", cookie)
                }

                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    response.header("Set-Cookie")?.let { setCookie ->
                        cookie = setCookie.split(";").getOrNull(0)
                    }

                    val code = response.code
                    val location = response.header("Location")

                    // 模式一：标准的 3xx 重定向
                    if (code in 300..399 && !location.isNullOrBlank()) {
                        currentUrl = resolveRelativeUrl(currentUrl, location)
                        return@repeat
                    }

                    // 模式二与三：200 OK，但内容里藏了跳转
                    if (code == 200) {
                        val body = response.body.string()

                        // A. 匹配 HTML Meta 刷新标签
                        val metaUrl = extractMetaRefreshUrl(body)
                        if (!metaUrl.isNullOrBlank()) {
                            currentUrl = resolveRelativeUrl(currentUrl, metaUrl)
                            return@repeat
                        }

                        // B. 匹配 JavaScript 常见跳转
                        val jsUrl = extractJavaScriptUrl(body)
                        if (!jsUrl.isNullOrBlank()) {
                            currentUrl = resolveRelativeUrl(currentUrl, jsUrl)
                            return@repeat
                        }

                        // C. 兜底奇葩情况：部分平台 200 + Location 模式
                        if (!location.isNullOrBlank()) {
                            currentUrl = resolveRelativeUrl(currentUrl, location)
                            return@repeat
                        }
                    }

                    return@withContext currentUrl
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "解析重定向异常: ${e.message}")
            return@withContext currentUrl
        }
        currentUrl
    }

    private fun resolveRelativeUrl(baseUrl: String, location: String): String {
        return try {
            val base = URL(baseUrl)
            val resolved = URL(base, location)
            resolved.toString()
        } catch (e: Exception) {
            location
        }
    }

    private fun extractMetaRefreshUrl(html: String): String? {
        try {
            val pattern = java.util.regex.Pattern.compile(
                "<meta[^>]*http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]*url\\s*=\\s*[\"']?([^\"'>\\s]+)[\"']?",
                java.util.regex.Pattern.CASE_INSENSITIVE
            )
            val matcher = pattern.matcher(html)
            if (matcher.find()) {
                val url = matcher.group(1)
                return url?.replace("&amp;", "&")?.let { decodeLiteral(it) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "extractMetaRefreshUrl 异常", e)
        }
        return null
    }

    private fun extractJavaScriptUrl(html: String): String? {
        try {
            val scriptPattern = java.util.regex.Pattern.compile(
                "<script[^>]*>(.*?)</script>",
                java.util.regex.Pattern.CASE_INSENSITIVE or java.util.regex.Pattern.DOTALL
            )
            val scriptMatcher = scriptPattern.matcher(html)

            while (scriptMatcher.find()) {
                val scriptContent = scriptMatcher.group(1)?.trim() ?: continue
                val locPattern = java.util.regex.Pattern.compile(
                    "window\\.location(?:\\.href)?\\s*=\\s*(?:decodeURIComponent\\()?([a-zA-Z0-9_\"'/.:?=~%-]+)\\)?\\s*;?",
                    java.util.regex.Pattern.CASE_INSENSITIVE
                )
                val locMatcher = locPattern.matcher(scriptContent)

                if (locMatcher.find()) {
                    val rightHandSide = locMatcher.group(1)?.trim() ?: continue

                    if ((rightHandSide.startsWith("\"") && rightHandSide.endsWith("\"")) ||
                        (rightHandSide.startsWith("'") && rightHandSide.endsWith("'"))) {
                        return rightHandSide.substring(1, rightHandSide.length - 1)
                    }

                    val varName = rightHandSide
                    val varPattern = java.util.regex.Pattern.compile(
                        "(?:var|let|const)?\\s*" + java.util.regex.Pattern.quote(varName) + "\\s*=\\s*[\"']([^\"']+)[\"']",
                        java.util.regex.Pattern.CASE_INSENSITIVE
                    )
                    val varMatcher = varPattern.matcher(scriptContent)
                    if (varMatcher.find()) {
                        return varMatcher.group(1)?.let { decodeLiteral(it, percentDecode = true) }
                    }

                    if (rightHandSide.startsWith("http://") || rightHandSide.startsWith("https://")) {
                        return rightHandSide
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "extractJavaScriptUrl 异常", e)
        }
        return null
    }

    private fun decodeLiteral(raw: String, percentDecode: Boolean = false): String {
        val needPercent = percentDecode && raw.contains('%')
        if (!raw.contains('\\') && !needPercent) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c != '\\' || i + 1 >= raw.length) {
                sb.append(c); i++; continue
            }
            when (val e = raw[i + 1]) {
                'u', 'x' -> {
                    val n = if (e == 'u') 4 else 2
                    val hex = raw.substring(i + 2, minOf(i + 2 + n, raw.length))
                    val code = if (hex.length == n) hex.toIntOrNull(16) else null
                    if (code != null) { sb.append(code.toChar()); i += 2 + n } else { sb.append(e); i += 2 }
                }
                'n' -> { sb.append('\n'); i += 2 }
                'r' -> { sb.append('\r'); i += 2 }
                't' -> { sb.append('\t'); i += 2 }
                else -> { sb.append(e); i += 2 }
            }
        }
        val unescaped = sb.toString()
        if (!needPercent) return unescaped
        return if (unescaped.contains('%') && !unescaped.contains("://")) {
            try {
                URLDecoder.decode(unescaped.replace("+", "%2B"), "UTF-8")
            } catch (e: Exception) {
                unescaped
            }
        } else unescaped
    }

    private fun compile(pattern: String): Regex? =
        cachedPatterns.getOrPut(pattern) {
            runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }
                .getOrDefault(INVALID_PATTERN)
        }.takeIf { it !== INVALID_PATTERN }

    private const val MAX_REDIRECTS = 5
    private const val NETWORK_TIMEOUT_MS = 5_000
    private val DOMAIN_SHAPE = Regex("^[A-Za-z0-9][A-Za-z0-9.-]*\\.[A-Za-z]{2,}$")
    private val INVALID_PATTERN = Regex("(?!)")
    private val TEMPLATE_PLACEHOLDER =
        Regex("""\$(\d+)|\{(url|scheme|host|path|query|text|date|time|datetime|\d+)((?:_[a-zA-Z0-9]+)*)\}""")
    private val EXTRA_TEMPLATE_KEYS = setOf("text", "date", "time", "datetime")
    private val TRANSFORM_TOKENS = listOf(
        "url_enc",
        "url_dec",
        "b64_enc",
        "b64_dec",
        "encode",
        "decode",
    )
}
