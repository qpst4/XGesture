package com.slideindex.app.service

import android.content.Context
import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 中断标记的 TTL 与写入轨迹的保留条数。
 *
 * TTL 是这条修复的安全阀：过期标记只清账、不写回系统设置，
 * 否则“补回”会变成把用户后来手动关掉的无障碍服务又打开。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class AccessibilityRebindLedgerTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val prefs
        get() = context.getSharedPreferences("accessibility_rebind_state", Context.MODE_PRIVATE)

    @Before
    fun reset() {
        prefs.edit().clear().commit()
    }

    @Test
    fun pending_isAliveInsideTtl() {
        val now = SystemClock.elapsedRealtime()
        AccessibilityRebindLedger.markPending(context, now)

        assertTrue(AccessibilityRebindLedger.isPending(context, now))
        assertTrue(
            AccessibilityRebindLedger.isPending(
                context,
                now + AccessibilityRebindLedger.PENDING_TTL_MS - 1,
            ),
        )
    }

    @Test
    fun pending_expiresAfterTtl() {
        val now = SystemClock.elapsedRealtime()
        AccessibilityRebindLedger.markPending(context, now)

        assertFalse(
            "超时后不能再补回：那可能已经是用户自己关掉的",
            AccessibilityRebindLedger.isPending(
                context,
                now + AccessibilityRebindLedger.PENDING_TTL_MS + 1,
            ),
        )
    }

    @Test
    fun clear_dropsMarkerButKeepsTrace() {
        AccessibilityRebindLedger.markPending(context)
        AccessibilityRebindLedger.record(context, "nudge 写回自己")

        AccessibilityRebindLedger.clear(context)

        assertFalse(AccessibilityRebindLedger.isPending(context))
        assertTrue("清标记不能把历史轨迹一起清掉", AccessibilityRebindLedger.trace(context).isNotEmpty())
    }

    @Test
    fun trace_keepsOnlyMostRecentEntries() {
        repeat(20) { index -> AccessibilityRebindLedger.record(context, "动作$index") }

        val trace = AccessibilityRebindLedger.trace(context)
        assertEquals(12, trace.size)
        assertTrue(trace.last().contains("动作19"))
        assertFalse(trace.joinToString("\n").contains("动作0"))
    }

    @Test
    fun trace_doesNotLeakPackageNamesOfOtherServices() {
        AccessibilityRebindLedger.record(
            context,
            "nudge 摘除自己",
            before = "com.other/.Svc:com.slideindex.app/.service.SlideIndexAccessibilityService",
            after = "com.other/.Svc",
        )

        val trace = AccessibilityRebindLedger.trace(context).single()
        // 只记条数，不记具体服务名：诊断报告是要用户贴出去的。
        assertTrue(trace.contains("2 -> 1 entries"))
        assertFalse(trace.contains("com.other"))
    }
}
