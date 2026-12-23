package com.slideindex.app.clipboardoverlay.capsule

import android.content.Context
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkMatchType
import com.slideindex.app.link.LinkRuleAction
import com.slideindex.app.link.LinkRuleRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * 文本多匹配的目标枚举：两条规则 × 两个命中 = 4 个候选，按规则优先级分组。
 *
 * 组内必须绑定各自的命中片段与展开后的规则名；点击时才能拿到正确的那一段。
 */
@RunWith(RobolectricTestRunner::class)
class ClipboardLinkCapsuleTargetsTest {

    private lateinit var context: Context

    @Before
    fun clearRulesBefore() = runBlocking {
        context = RuntimeEnvironment.getApplication()
        LinkRuleRepository.updateRules(context) { emptyList() }
    }

    @After
    fun clearRulesAfter() = runBlocking {
        LinkRuleRepository.updateRules(context) { emptyList() }
    }

    @Test
    fun textMultiMatchExpandsEveryRuleByHitInPriorityOrder() = runBlocking {
        val base = LinkDispatchRule(
            pattern = """[^\/]*/(data|sdcard|storage|system)/.*""",
            matchType = LinkMatchType.REGEX,
            extractPattern = """(/(data|sdcard|storage|system)/.*/([^/]+)/?$)""",
            action = LinkRuleAction.RUN_SHELL,
            template = "echo {3}",
            textMultiMatch = true,
        )
        val rules = listOf(
            base.copy(id = "r-mt", name = "MT打开：{3}", priority = 0),
            base.copy(id = "r-mix", name = "MiX打开：{3}", priority = 1),
        )
        LinkRuleRepository.updateRules(context) { rules }

        val text = "/storage/emulated/0/CSZ_File\n/storage/emulated/0/CSZ_File/工作相关/"
        val targets = ClipboardLinkCapsuleTargets.predictTextRules(context, text, emptyList())

        assertEquals(
            listOf(
                "MT打开：CSZ_File",
                "MT打开：工作相关",
                "MiX打开：CSZ_File",
                "MiX打开：工作相关",
            ),
            targets.map { it.label },
        )
        assertEquals(
            listOf("r-mt", "r-mt", "r-mix", "r-mix"),
            targets.map { it.ruleId },
        )
        assertEquals(
            listOf(
                "/storage/emulated/0/CSZ_File",
                "/storage/emulated/0/CSZ_File/工作相关/",
                "/storage/emulated/0/CSZ_File",
                "/storage/emulated/0/CSZ_File/工作相关/",
            ),
            targets.map { it.dispatchUrl?.trim() },
        )
        assertTrue(targets.all { it.kind == CapsuleChipKind.RULE })
    }
}
