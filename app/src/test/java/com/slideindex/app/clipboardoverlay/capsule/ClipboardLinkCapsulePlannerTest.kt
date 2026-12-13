package com.slideindex.app.clipboardoverlay.capsule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胶囊阵列规划的纯逻辑单测：多链接时分到几条、什么时候出汇总胶囊、角标怎么算。
 *
 * 这些分支照抄 LinkGo-X `showMultiUrlCapsule` 的 `maxCount >= urls.size` 判定，
 * 一旦有人改动预算语义（例如把「预算」理解成「最多几条具体链接」），这里先红。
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
        targets = targets,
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
}
