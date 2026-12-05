package com.slideindex.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无障碍条目改写的纯逻辑。
 *
 * 这些用例锁的是 2026-12 现场那条链：用户看到的是“开了又被关”，
 * 而真正需要区分的是三种情况——已连接、连接死了、条目已经被别人删了。
 * 最后一种如果被当成第二种去写回，就是在和系统守护/用户操作对打。
 */
class AccessibilityEntryListTest {

    private val full = "com.slideindex.app/com.slideindex.app.service.SlideIndexAccessibilityService"
    private val short = "com.slideindex.app/.service.SlideIndexAccessibilityService"
    private val talkback = "com.google.android.marvin.talkback/.TalkBackService"

    @Test
    fun entries_splitsOnColonAndDropsBlanks() {
        assertEquals(emptyList<String>(), AccessibilityEntryList.entries(null))
        assertEquals(emptyList<String>(), AccessibilityEntryList.entries(""))
        assertEquals(emptyList<String>(), AccessibilityEntryList.entries("::"))
        assertEquals(
            listOf(talkback, full),
            AccessibilityEntryList.entries(":$talkback::$full:"),
        )
    }

    @Test
    fun contains_isCaseInsensitiveAndAcceptsShortOrFullId() {
        val raw = "$talkback:$short"
        assertTrue(AccessibilityEntryList.contains(raw, listOf(full, short)))
        assertTrue(AccessibilityEntryList.contains(raw, listOf(short)))
        assertFalse(AccessibilityEntryList.contains(raw, listOf(full)))
        assertFalse(AccessibilityEntryList.contains(null, listOf(full, short)))
    }

    @Test
    fun without_removesOnlySelfAndKeepsOtherServices() {
        val raw = "$talkback:$full:com.other/.Svc"
        val others = AccessibilityEntryList.without(raw, listOf(full, short))
        assertEquals("$talkback:com.other/.Svc", others)
        assertFalse("绝不能顺手摘掉别人的无障碍服务", others.contains("slideindex"))
    }

    @Test
    fun withEntry_addsBackOnceAndKeepsOrder() {
        val raw = "$talkback:com.other/.Svc"
        val restored = AccessibilityEntryList.withEntry(raw, full)
        assertEquals("$talkback:com.other/.Svc:$full", restored)
        // 幂等：重复补不会产出两条。
        assertEquals(restored, AccessibilityEntryList.withEntry(restored, full))
    }

    @Test
    fun withEntry_onEmptyStringProducesSingleEntry() {
        assertEquals(full, AccessibilityEntryList.withEntry("", full))
        assertEquals(full, AccessibilityEntryList.withEntry(null, full))
    }

    @Test
    fun decide_presentAndConnectedIsNoop() {
        assertEquals(
            RebindAction.Noop,
            decideRebind("$talkback:$full", listOf(full, short), connected = true, hasPendingRestore = false),
        )
    }

    @Test
    fun decide_presentButDisconnectedNeedsNudge() {
        assertEquals(
            RebindAction.Nudge,
            decideRebind("$talkback:$full", listOf(full, short), connected = false, hasPendingRestore = false),
        )
    }

    @Test
    fun decide_missingWithInterruptedWriteRestoresEntry() {
        // 这条是本轮修复的核心：只有“我们自己删了没写回”才允许自动补。
        assertEquals(
            RebindAction.RestorePendingEntry,
            decideRebind("$talkback", listOf(full, short), connected = false, hasPendingRestore = true),
        )
    }

    @Test
    fun decide_missingWithoutMarkerIsExternalRemoval() {
        // 用户手动关掉、或系统/安全中心删掉条目：只记录，不写回。
        assertEquals(
            RebindAction.SkipExternalRemoval,
            decideRebind(null, listOf(full, short), connected = false, hasPendingRestore = false),
        )
        assertEquals(
            RebindAction.SkipExternalRemoval,
            decideRebind("$talkback", listOf(full, short), connected = false, hasPendingRestore = false),
        )
    }

    @Test
    fun decide_shortIdAloneStillCountsAsPresent() {
        // ROM 实测两种写法都会出现；只认全长 id 会把“还在”误判成“被删了”。
        assertEquals(
            RebindAction.Nudge,
            decideRebind(short, listOf(full, short), connected = false, hasPendingRestore = false),
        )
    }
}
