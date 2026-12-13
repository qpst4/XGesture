package com.slideindex.app.overlay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 贴边卡自动收起的代次闸门。
 *
 * 回归目标（2026-12）：定时器在「按住卡片」时自我重排，旧实现重排前把
 * `entry.autoCollapse` 置 null，句柄丢失后 `removeCallbacks` 再也取消不掉它；
 * 卡片被移除时 interacting 停在 true，于是每 1.5s 空转一次并强引用 entry。
 * 现在取消依据是代次，迟到的回调必须自己退出。
 */
class AutoCollapseGateTest {

    @Test
    fun freshArm_isCurrent() {
        val gate = AutoCollapseGate()
        val token = gate.arm()

        assertTrue(gate.isCurrent(token))
    }

    @Test
    fun reArm_invalidatesThePreviousRound() {
        val gate = AutoCollapseGate()
        val first = gate.arm()
        val second = gate.arm()

        assertFalse("重排后上一轮必须失效", gate.isCurrent(first))
        assertTrue(gate.isCurrent(second))
        assertNotEquals(first, second)
    }

    @Test
    fun invalidate_stopsThePendingRound() {
        val gate = AutoCollapseGate()
        val token = gate.arm()

        gate.invalidate()

        assertFalse("取消后迟到的回调必须自己退出", gate.isCurrent(token))
    }

    @Test
    fun invalidateWithoutArm_neverMatchesAnyToken() {
        val gate = AutoCollapseGate()
        gate.invalidate()

        assertFalse(gate.isCurrent(0L))
        assertFalse(gate.isCurrent(1L))
    }

    @Test
    fun armAfterInvalidate_worksAgain() {
        val gate = AutoCollapseGate()
        gate.invalidate()
        val token = gate.arm()

        assertTrue("取消之后重新计时必须能生效", gate.isCurrent(token))
    }
}
