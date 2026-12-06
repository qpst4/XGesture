package com.slideindex.app.link

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 重构模板回归测试。
 *
 * 背景：0a6609b31 把后缀改成「按 _ split」，导致 _url_enc 被拆成 url + enc，
 * 所有编码/解码后缀都变成空操作。这里把每种后缀和链式顺序钉死。
 */
@RunWith(RobolectricTestRunner::class)
class LinkDispatcherTemplateTest {

    private val url = "https://example.com/a?x=1"

    private fun expanded(template: String, pattern: String = "example.com"): String =
        LinkDispatcher.applyTemplate(
            url = url,
            rule = LinkDispatchRule(
                pattern = pattern,
                matchType = LinkMatchType.CONTAINS,
                template = template,
            ),
        )

    @Test
    fun urlEncodeSuffixIsApplied() {
        assertEquals(
            "https%3A%2F%2Fexample.com%2Fa%3Fx%3D1",
            expanded("{url_url_enc}"),
        )
        // 旧规则里也有 {url_encode} 写法。
        assertEquals(
            "https%3A%2F%2Fexample.com%2Fa%3Fx%3D1",
            expanded("{url_encode}"),
        )
    }

    @Test
    fun base64SuffixIsApplied() {
        assertEquals("aHR0cHM6Ly9leGFtcGxlLmNvbS9hP3g9MQ==", expanded("{url_b64_enc}"))
    }

    @Test
    fun chainIsAppliedInOrder() {
        // 先 URL 编码再解码，应回到原值；如果按单个 _ split，这两个分支都不会执行。
        assertEquals(url, expanded("{url_url_enc_url_dec}"))
    }

    @Test
    fun decodedChainWorks() {
        val rule = LinkDispatchRule(
            pattern = "https://(.*)",
            matchType = LinkMatchType.REGEX,
            template = "{1_b64_enc}",
        )
        assertEquals(
            "ZXhhbXBsZS5jb20vYT94PTE=",
            LinkDispatcher.applyTemplate(url, rule),
        )
    }

    @Test
    fun linkGoUriComponentsAreAvailable() {
        assertEquals("https", expanded("{scheme}"))
        assertEquals("example.com", expanded("{host}"))
        assertEquals("/a", expanded("{path}"))
        assertEquals("x=1", expanded("{query}"))
    }

    @Test
    fun unknownSuffixLeavesValueUntouched() {
        assertEquals(url, expanded("{url_not_a_transform}"))
    }

    @Test
    fun shellTemplateAndUrlShareTheSameTemplateEngine() {
        val rule = LinkDispatchRule(
            pattern = "example.com",
            matchType = LinkMatchType.CONTAINS,
            template = "echo {url} {host} {package}",
            action = LinkRuleAction.RUN_SHELL,
        )
        assertEquals(
            "echo https://example.com/a?x=1 example.com {package}",
            LinkDispatcher.applyTemplate(url, rule),
        )
    }

    @Test
    fun shellOnlyRuleRoutesWithoutTargetPackage() = runBlocking {
        val rule = LinkDispatchRule(
            pattern = "example.com",
            matchType = LinkMatchType.CONTAINS,
            targetPackage = "",
            template = "echo {url}",
            action = LinkRuleAction.RUN_SHELL,
        )
        val result = LinkDispatcher.routeWithRules(
            url = url,
            rules = listOf(rule),
            resolver = { null },
        )
        assertTrue(result is LinkDispatchResult.Routed)
        val routed = result as LinkDispatchResult.Routed
        assertEquals(LinkRuleAction.RUN_SHELL, routed.rule.action)
        assertEquals("echo https://example.com/a?x=1", routed.url)
    }

    @Test
    fun yimoImportKeepsExtractPatternAndExpandsFullPath() {
        val backup = YimoLinkConfigAdapter.parse(
            """
            {
              "rules": [
                {
                  "action": "SHELL",
                  "extract_pattern": "[^/]*(/(data|sdcard|storage|system)/.*)",
                  "match_type": "REGEX",
                  "pattern": "[^/]*/(data|sdcard|storage|system)/.*",
                  "preheat_delay_millis": 190,
                  "is_preheat_enabled": true,
                  "template": "am start -n \"bin.mt.plus/.MainLightIcon\" -d \"file://{1}\""
                }
              ]
            }
            """.trimIndent(),
        )
        val rule = backup!!.rules.single()
        assertEquals("[^/]*(/(data|sdcard|storage|system)/.*)", rule.extractPattern)
        assertTrue(rule.isPreheatEnabled)
        assertEquals(190L, rule.preheatDelayMillis)
        assertEquals(
            "am start -n \"bin.mt.plus/.MainLightIcon\" -d \"file:///storage/emulated/0/Download\"",
            LinkDispatcher.applyTemplate("/storage/emulated/0/Download", rule),
        )
    }

    @Test
    fun legacyShellCommandMigratesIntoTemplate() {
        val migrated = LinkDispatchRule(
            pattern = "example.com",
            targetPackage = "",
            action = LinkRuleAction.RUN_SHELL,
            shellCommand = "echo {url}",
        ).migrateLegacyShell()

        assertEquals("echo {url}", migrated.template)
        assertNull(migrated.shellCommand)
    }
}
