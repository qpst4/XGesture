package com.slideindex.app.overlay.pickresult

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取词面板会话状态的初值语义与独立性。
 *
 * 这些字段是从 `FloatBallPickResultPanel` 的 52 个私有变量里搬出来的第一批：
 * 搬迁本身不改行为，所以测试只钉两件事——
 * 1. 默认值必须等于搬迁前那些 `= false` / `= 0` 的初值；
 * 2. 两个会话之间不共享状态（防止以后有人把它写成 `object` 单例）。
 */
class PickResultPanelSessionTest {

    @Test
    fun defaultsMatchPreviousFieldInitializers() {
        val session = PickResultPanelSession()
        assertFalse(session.pickPanelVisible)
        assertFalse(session.panelDismissing)
        assertFalse(session.ocrSwitchOnComplete)
        assertFalse(session.textSourceChosenByUser)
        assertFalse(session.captureSuppressed)
        assertFalse(session.captureDetached)
        assertFalse(session.hiddenBySearchPanel)
        assertEquals(0, session.flagsBeforeSearchHide)
        assertEquals(0, session.panelRevealGeneration)
        assertFalse(session.deferredRevealPending)
        assertFalse(session.dragSuspended)
    }

    @Test
    fun clearTransientStateOnlyResetsDismissAndDrag() {
        val session = PickResultPanelSession().apply {
            pickPanelVisible = true
            panelDismissing = true
            dragSuspended = true
            captureSuppressed = true
        }

        session.clearTransientState()

        assertFalse(session.panelDismissing)
        assertFalse(session.dragSuspended)
        // 显示中 / 截图抑制不属于“临时状态”，不能被顺手清掉。
        assertTrue(session.pickPanelVisible)
        assertTrue(session.captureSuppressed)
    }

    @Test
    fun sessionsAreIndependent() {
        val a = PickResultPanelSession()
        val b = PickResultPanelSession()
        a.pickPanelVisible = true
        a.panelRevealGeneration = 7
        assertFalse("会话状态不能是进程级共享的", b.pickPanelVisible)
        assertEquals(0, b.panelRevealGeneration)
    }

    @Test
    fun revealGenerationIsMonotonicByCallerContract() {
        // 调用方约定：每次排新的延迟露出就 ++，过期的 Runnable 自行放弃。
        val session = PickResultPanelSession()
        val first = ++session.panelRevealGeneration
        val second = ++session.panelRevealGeneration
        assertEquals(1, first)
        assertEquals(2, second)
    }
}
