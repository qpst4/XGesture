package com.slideindex.app.clipboardoverlay.capsule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胶囊阵列规划的纯逻辑单测：多链接时分到几条、什么时候出汇总胶囊、角标怎么算。
 *
 * 「最多同时显示」按全部候选胶囊总数截断（链接、每链接多条规则、纯文本规则都各占一个名额），
 * 一旦有人把它改回只按 URL 数计算预算，或者「更多」只保存链接、丢弃文本候选，这里先红。
 */
class ClipboardLinkCapsulePlannerTest {

    private fun target(label: String) = CapsuleTarget(label = label, kind = CapsuleChipKind.APP)

    private fun plan(
        urls: List<String>,
        maxItems: Int,
        targets: List<CapsuleTarget> = urls.map { target("App") },
    ) = ClipboardLinkCapsulePlanner.plan(
        urls = urls,
        maxItems = maxItems,
        targets = urls.indices.map { index -> listOfNotNull(targets.getOrNull(index)) },
        manualLabel = "Manually",
        summaryLabel = "Choose",
    )

    @Test
    fun emptyUrls_producesEmptyPlan() {
        val result = plan(emptyList(), maxItems = 3)
        assertTrue(result.isEmpty)
        assertTrue(result.urls.isEmpty())
    }

    @Test
    fun singleUrl_noSummaryChip() {
        val result = plan(listOf("https://a.example/1"), maxItems = 3)
        assertEquals(1, result.chips.size)
        assertEquals(CapsuleChipKind.APP, result.chips[0].kind)
        assertEquals("https://a.example/1", result.chips[0].url)
        assertEquals(null, result.chips[0].badge)
    }

    @Test
    fun budgetCoversAllUrls_showsEveryLink() {
        val urls = listOf("https://a/1", "https://a/2", "https://a/3")
        val result = plan(urls, maxItems = 3)
        assertEquals(3, result.chips.size)
        assertTrue(result.chips.none { it.kind == CapsuleChipKind.SUMMARY })
        assertEquals(urls, result.chips.map { it.url })
    }

    @Test
    fun budgetTooSmall_keepsSummaryWithTotalBadge() {
        val urls = listOf("https://a/1", "https://a/2", "https://a/3", "https://a/4", "https://a/5")
        val result = plan(urls, maxItems = 3)
        assertEquals(3, result.chips.size)
        assertEquals(listOf("https://a/1", "https://a/2", null), result.chips.map { it.url })
        val summary = result.chips.last()
        assertEquals(CapsuleChipKind.SUMMARY, summary.kind)
        // 角标是「链接总数」，不是「被收起来的条数」。
        assertEquals("5", summary.badge)
        assertEquals(urls, result.urls)
    }

    @Test
    fun budgetOne_onlySummaryChip() {
        val urls = listOf("https://a/1", "https://a/2")
        val result = plan(urls, maxItems = 1)
        assertEquals(1, result.chips.size)
        assertEquals(CapsuleChipKind.SUMMARY, result.chips[0].kind)
        assertEquals("2", result.chips[0].badge)
    }

    @Test
    fun blankAndDuplicateUrls_areDropped() {
        val urls = listOf(" https://a/1 ", "", "https://a/1", "https://a/2")
        val result = plan(urls, maxItems = 5)
        assertEquals(listOf("https://a/1", "https://a/2"), result.urls)
        assertEquals(2, result.chips.size)
    }

    @Test
    fun missingTarget_fallsBackToManualLabel() {
        val result = plan(
            urls = listOf("https://a/1"),
            maxItems = 3,
            targets = emptyList(),
        )
        assertEquals(CapsuleChipKind.MANUAL, result.chips[0].kind)
        assertEquals("Manually", result.chips[0].label)
    }

    @Test
    fun badgeCapsAtNinePlus() {
        assertEquals("9", ClipboardLinkCapsulePlanner.badgeFor(9))
        assertEquals("9+", ClipboardLinkCapsulePlanner.badgeFor(10))
        assertEquals("9+", ClipboardLinkCapsulePlanner.badgeFor(42))
    }

    /**
     * 一条链接命中多条规则：预算足够时每条规则一个胶囊；预算不够时同样按候选总数截断。
     */
    @Test
    fun oneUrlMultipleRules_withinBudget_showsAllChips() {
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = listOf("https://a/1"),
            maxItems = 3,
            targets = listOf(
                listOf(
                    CapsuleTarget(label = "规则A", kind = CapsuleChipKind.APP, ruleId = "r1"),
                    CapsuleTarget(label = "规则B", kind = CapsuleChipKind.RULE, ruleId = "r2"),
                ),
            ),
            manualLabel = "Manually",
            summaryLabel = "Choose",
        )
        assertEquals(2, result.chips.size)
        assertEquals(listOf("r1", "r2"), result.chips.map { it.ruleId })
        assertTrue(result.chips.none { it.kind == CapsuleChipKind.SUMMARY })
        assertEquals(listOf("https://a/1", "https://a/1"), result.chips.map { it.url })
    }

    @Test
    fun oneUrlMultipleRules_overBudget_collapsesToSummary() {
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = listOf("https://a/1"),
            maxItems = 1,
            targets = listOf(
                listOf(
                    CapsuleTarget(label = "规则A", kind = CapsuleChipKind.APP, ruleId = "r1"),
                    CapsuleTarget(label = "规则B", kind = CapsuleChipKind.RULE, ruleId = "r2"),
                ),
            ),
            manualLabel = "Manually",
            summaryLabel = "Choose",
        )
        assertEquals(1, result.chips.size)
        assertEquals(CapsuleChipKind.SUMMARY, result.chips.single().kind)
        assertEquals("Choose", result.chips.single().label)
        // 角标是全部候选数（一条链接命中两条规则 = 2 个候选），不是去重后的链接数。
        assertEquals("2", result.chips.single().badge)
        assertEquals(listOf("https://a/1"), result.urls)
        assertEquals(listOf("r1", "r2"), result.candidates.map { it.ruleId })
    }

    @Test
    fun textOnlyRule_matchShowsRuleChipWithoutLinkSummary() {
        val target = CapsuleTarget(
            label = "取件码规则",
            kind = CapsuleChipKind.RULE,
            ruleId = "r-text",
            dispatchUrl = "取件码 1234",
        )
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = emptyList(),
            maxItems = 4,
            targets = emptyList(),
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = listOf(target),
            sourceText = "取件码 1234",
        )
        assertEquals(emptyList<String>(), result.urls)
        assertEquals(1, result.chips.size)
        val chip = result.chips.single()
        assertEquals(CapsuleChipKind.RULE, chip.kind)
        assertEquals("取件码规则", chip.label)
        assertEquals("r-text", chip.ruleId)
        assertEquals("取件码 1234", chip.url)
    }

    @Test
    fun textOnlyRules_overBudget_keepSummaryAndAllCandidates() {
        val targets = (1..4).map { index ->
            CapsuleTarget(
                label = "规则$index",
                kind = CapsuleChipKind.RULE,
                ruleId = "r$index",
                dispatchUrl = "abc",
            )
        }
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = emptyList(),
            maxItems = 2,
            targets = emptyList(),
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = targets,
            sourceText = "abc",
        )
        assertEquals(2, result.chips.size)
        assertEquals(listOf("r1", null), result.chips.map { it.ruleId })
        assertEquals(CapsuleChipKind.SUMMARY, result.chips.last().kind)
        assertEquals("4", result.chips.last().badge)
        // 「更多」必须能取回被折叠的全部候选，不能只看 result.urls（纯文本时为空）。
        assertEquals(listOf("r1", "r2", "r3", "r4"), result.candidates.map { it.ruleId })
    }

    @Test
    fun singleUrlWithTextRule_appendsRuleChipAlongsideLinkChip() {
        val textTarget = CapsuleTarget(
            label = "纯文本规则",
            kind = CapsuleChipKind.RULE,
            ruleId = "r-text",
            dispatchUrl = "看这个 https://a/1 里的取件码",
        )
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = listOf("https://a/1"),
            maxItems = 3,
            targets = listOf(listOf(target("App"))),
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = listOf(textTarget),
            sourceText = "看这个 https://a/1 里的取件码",
        )
        assertEquals(2, result.chips.size)
        assertEquals(listOf("App", "纯文本规则"), result.chips.map { it.label })
        assertEquals(listOf("https://a/1", "看这个 https://a/1 里的取件码"), result.chips.map { it.url })
        assertTrue(result.chips.none { it.kind == CapsuleChipKind.SUMMARY })
    }

    @Test
    fun totalCandidatesOverBudget_truncatesInUnifiedOrder() {
        val urls = listOf("https://a/1", "https://a/2", "https://a/3", "https://a/4")
        val result = ClipboardLinkCapsulePlanner.plan(
            urls = urls,
            maxItems = 4,
            targets = urls.map { listOf(target("App")) },
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = listOf(
                CapsuleTarget(
                    label = "取件码规则",
                    kind = CapsuleChipKind.RULE,
                    ruleId = "r-text",
                    dispatchUrl = "取件码 1234",
                ),
            ),
            sourceText = "取件码 1234",
        )
        assertEquals(
            listOf("App", "App", "App", "Choose"),
            result.chips.map { it.label },
        )
        assertEquals(CapsuleChipKind.SUMMARY, result.chips.last().kind)
        assertTrue(result.chips.none { it.ruleId == "r-text" })
        assertEquals("5", result.chips.last().badge)
        assertEquals(5, result.candidates.size)
        assertEquals("r-text", result.candidates.last().ruleId)
    }

    @Test
    fun textRuleCandidateCountsTowardBudget() {
        val urls = listOf("https://a/1", "https://a/2")
        val textTarget = CapsuleTarget(
            label = "取件码规则",
            kind = CapsuleChipKind.RULE,
            ruleId = "r-text",
            dispatchUrl = "取件码 1234",
        )
        val all = ClipboardLinkCapsulePlanner.plan(
            urls = urls,
            maxItems = 3,
            targets = urls.map { listOf(target("App")) },
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = listOf(textTarget),
            sourceText = "取件码 1234",
        )
        assertEquals(listOf("App", "App", "取件码规则"), all.chips.map { it.label })

        val capped = ClipboardLinkCapsulePlanner.plan(
            urls = urls,
            maxItems = 2,
            targets = urls.map { listOf(target("App")) },
            manualLabel = "Manually",
            summaryLabel = "Choose",
            textRuleTargets = listOf(textTarget),
            sourceText = "取件码 1234",
        )
        assertEquals(listOf("App", "Choose"), capped.chips.map { it.label })
        assertEquals(CapsuleChipKind.SUMMARY, capped.chips.last().kind)
    }
}
