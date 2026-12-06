package com.slideindex.app.link

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 桥接（RE_DISPATCH）链路回归。
 *
 * 背景：运行时 `route()` 与规则测试页曾经是两套实现，测试会继续匹配、真实入口只跑一跳，
 * 于是「139 分享页 → JSON → mcloud 深链」这种两段规则只在测试里成立。
 * 这里用真机上的那份规则当夹具，钉住链路、链尾兜底与回环保护。
 */
@RunWith(RobolectricTestRunner::class)
class LinkDispatcherChainTest {

    private val shareUrl = "https://yun.139.com/shareweb/#/w/i/2zwSeo0azpaw9"

    private val bridgeRule = LinkDispatchRule(
        name = "移动云盘params",
        pattern = "yun.139.com|caiyun.139.com",
        targetPackage = "com.chinamobile.mcloud",
        matchType = LinkMatchType.REGEX,
        template = """{"link":"{1}","category":"root","name":"","isPubilcLink":false,"pwd":""}""",
        extractPattern = "[wm]/i[/?]([A-Za-z0-9]+)",
        resolveShortLink = true,
        resolveStrategy = LinkResolveStrategy.REDISPATCH,
        component = "com.chinamobile.mcloud.client.ui.logo.SchemeTransferActivity",
    )

    private val finalRule = LinkDispatchRule(
        name = "中国移动云盘",
        pattern = """^\{"link":"([A-Za-z0-9]{10,})","category":"root","name":"","isPubilcLink":false,"pwd":""\}$""",
        targetPackage = "com.chinamobile.mcloud",
        matchType = LinkMatchType.REGEX,
        template = "mcloud://sharelink?params={url_b64_enc}",
        resolveShortLink = false,
        resolveStrategy = LinkResolveStrategy.NONE,
        component = "com.chinamobile.mcloud.client.ui.logo.SchemeTransferActivity",
    )

    private val expectedDeepLink = "mcloud://sharelink?params=" +
        "eyJsaW5rIjoiMnp3U2VvMGF6cGF3OSIsImNhdGVnb3J5Ijoicm9vdCIsIm5hbWUiOiIiLCJpc1B1YmlsY0xpbmsiOmZhbHNlLCJwd2QiOiIifQ=="

    private suspend fun route(rules: List<LinkDispatchRule>) = LinkDispatcher.routeRulesWithTrace(
        rawUrl = shareUrl,
        rules = rules,
        exempts = emptyList(),
        // 139 分享页返回 200 且无跳转，短链探测拿不到东西；链路只能靠模板改写推进。
        resolver = { null },
    )

    @Test
    fun bridgeChainReachesCloudDeepLink() = runBlocking {
        val trace = route(listOf(bridgeRule, finalRule))

        val routed = trace.finalResult as LinkDispatchResult.Routed
        assertEquals("中国移动云盘", routed.rule.name)
        assertEquals(expectedDeepLink, routed.url)
        assertEquals(2, trace.steps.size)
        assertEquals("移动云盘params", trace.steps.first().ruleName)
    }

    @Test
    fun chainEndWithoutConsumerFallsBackToRewrittenProduct() = runBlocking {
        val trace = route(listOf(bridgeRule))

        val result = trace.finalResult
        assertTrue("桥接产物没人接手时应落到系统默认，而不是停在第一跳", result is LinkDispatchResult.SystemDefault)
        assertEquals(
            bridgeRule.template!!.replace("{1}", "2zwSeo0azpaw9"),
            (result as LinkDispatchResult.SystemDefault).url,
        )
    }

    @Test
    fun rewriteWithoutChangeLaunchesCurrentRule() = runBlocking {
        val keep = bridgeRule.copy(name = "原样桥接", template = "{url}")
        val trace = LinkDispatcher.routeRulesWithTrace(
            rawUrl = shareUrl,
            rules = listOf(keep),
            exempts = emptyList(),
            resolver = { null },
        )

        val routed = trace.finalResult as LinkDispatchResult.Routed
        assertEquals("原样桥接", routed.rule.name)
        assertEquals(shareUrl, routed.url)
    }

    @Test
    fun mutualRewriteStopsInsteadOfLoopingForever() = runBlocking {
        val a = LinkDispatchRule(
            name = "A",
            pattern = "a.test",
            matchType = LinkMatchType.CONTAINS,
            template = "https://b.test/x",
            resolveStrategy = LinkResolveStrategy.REDISPATCH,
        )
        val b = LinkDispatchRule(
            name = "B",
            pattern = "b.test",
            matchType = LinkMatchType.CONTAINS,
            template = "https://a.test/x",
            resolveStrategy = LinkResolveStrategy.REDISPATCH,
        )

        val trace = LinkDispatcher.routeRulesWithTrace(
            rawUrl = "https://a.test/x",
            rules = listOf(a, b),
            exempts = emptyList(),
            resolver = { null },
        )

        assertEquals(LinkDispatchResult.Failed, trace.finalResult)
    }

    @Test
    fun singleHopRuleStillRoutesInOnePass() = runBlocking {
        val plain = LinkDispatchRule(
            name = "普通直达",
            pattern = "example.com",
            targetPackage = "com.example.app",
            matchType = LinkMatchType.CONTAINS,
        )

        val result = LinkDispatcher.routeWithRules(
            url = "https://example.com/a",
            rules = listOf(plain),
            resolver = { null },
        )

        val routed = result as LinkDispatchResult.Routed
        assertEquals("普通直达", routed.rule.name)
        assertEquals("https://example.com/a", routed.url)
    }
}
