package com.slideindex.app.overlay.pickresult

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 生命周期状态机：三类临时状态的进入/退出条件与幂等性。
 *
 * 这些用例对应真机上踩过的坑：
 * - 截图时重复调用抑制 → 窗口被摘两次；
 * - 搜索面板关闭时没隐藏过 → 却把旧 flags 写回去；
 * - 拖拽恢复时面板已经被关掉 → 又把面板拉起来。
 */
class PickResultSessionTest {

    private fun session(pickVisible: Boolean = true, dismissing: Boolean = false): Pair<PickResultSession, PickResultPanelSession> {
        val state = PickResultPanelSession().apply {
            pickPanelVisible = pickVisible
            panelDismissing = dismissing
        }
        return PickResultSession(state) to state
    }

    // ---------------------------------------------------------------- 截图抑制

    @Test
    fun captureSuppressionIsIdempotent() {
        val (lifecycle, state) = session()
        assertTrue(lifecycle.beginCaptureSuppression())
        assertTrue(state.captureSuppressed)
        assertFalse("重复进入不应再次摘窗", lifecycle.beginCaptureSuppression())
    }

    @Test
    fun endCaptureWithoutBeginIsNoop() {
        val (lifecycle, _) = session()
        assertFalse(lifecycle.endCaptureSuppression())
    }

    @Test
    fun endCaptureReportsReattachWhenWindowWasDetached() {
        val (lifecycle, state) = session()
        lifecycle.beginCaptureSuppression()
        lifecycle.noteCaptureDetached()

        assertTrue(lifecycle.endCaptureSuppression())
        assertFalse(state.captureSuppressed)
        assertFalse("恢复后必须清掉 detached 标记", state.captureDetached)
    }

    @Test
    fun endCaptureWithoutDetachDoesNotAskForReattach() {
        val (lifecycle, _) = session()
        lifecycle.beginCaptureSuppression()
        assertFalse(lifecycle.endCaptureSuppression())
    }

    // ---------------------------------------------------------------- 搜索面板隐藏

    @Test
    fun searchHideRecordsFlagsAndRestoresThem() {
        val (lifecycle, state) = session()
        val flags = 0b1010

        assertEquals(flags, lifecycle.beginSearchHide(flags))
        assertTrue(state.hiddenBySearchPanel)
        assertEquals(flags, lifecycle.endSearchHide())
        assertFalse(state.hiddenBySearchPanel)
    }

    @Test
    fun searchHideRefusedWhenPanelNotVisible() {
        val (lifecycle, _) = session(pickVisible = false)
        assertNull("没显示的面板不该被“隐藏”", lifecycle.beginSearchHide(123))
    }

    @Test
    fun searchHideRefusedWhenAlreadyHidden() {
        val (lifecycle, _) = session()
        lifecycle.beginSearchHide(7)
        assertNull("已隐藏时不能再覆盖 flags", lifecycle.beginSearchHide(9))
    }

    @Test
    fun endSearchHideWithoutBeginIsNoop() {
        val (lifecycle, _) = session()
        assertNull(lifecycle.endSearchHide())
    }

    @Test
    fun endSearchHideIsIdempotent() {
        val (lifecycle, _) = session()
        lifecycle.beginSearchHide(5)
        assertEquals(5, lifecycle.endSearchHide())
        assertNull(lifecycle.endSearchHide())
    }

    // ---------------------------------------------------------------- 拖动挂起

    @Test
    fun dragSuspendRequiresVisiblePanel() {
        val (lifecycle, _) = session(pickVisible = false)
        assertFalse(lifecycle.beginDragSuspend())
    }

    @Test
    fun dragSuspendRefusedWhileDismissing() {
        val (lifecycle, _) = session(dismissing = true)
        assertFalse(lifecycle.beginDragSuspend())
    }

    @Test
    fun dragSuspendIsIdempotent() {
        val (lifecycle, state) = session()
        assertTrue(lifecycle.beginDragSuspend())
        assertFalse(lifecycle.beginDragSuspend())
        assertTrue(state.dragSuspended)
    }

    @Test
    fun endDragRestoresOnlyWhenPanelStillWanted() {
        val (lifecycle, state) = session()
        lifecycle.beginDragSuspend()
        assertEquals(true, lifecycle.endDragSuspend())
        assertFalse(state.dragSuspended)

        // 第二次：面板在拖拽期间被关掉 → 返回 false（调用方保持被动外壳）
        lifecycle.beginDragSuspend()
        state.pickPanelVisible = false
        assertEquals(false, lifecycle.endDragSuspend())
        assertFalse(state.dragSuspended)
    }

    @Test
    fun endDragWithoutBeginIsNoop() {
        val (lifecycle, _) = session()
        assertNull(lifecycle.endDragSuspend())
    }

    // ---------------------------------------------------------------- 组合场景

    @Test
    fun captureAndSearchHideAreIndependent() {
        val (lifecycle, state) = session()
        lifecycle.beginCaptureSuppression()
        lifecycle.beginSearchHide(0x11)

        assertTrue(state.captureSuppressed)
        assertTrue(state.hiddenBySearchPanel)

        // 截图先恢复：搜索隐藏还在，不能把 visible 抢回来
        lifecycle.endCaptureSuppression()
        assertTrue(state.hiddenBySearchPanel)
        assertEquals(0x11, lifecycle.endSearchHide())
    }

    // ---------------------------------------------------------------- 展示 / 关闭

    @Test
    fun beginShowBumpsTokenAndClearsTransientFlags() {
        val (lifecycle, state) = session(pickVisible = false)
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(3)
        state.captureSuppressed = true
        state.dragSuspended = true
        state.panelDismissing = true

        val token = lifecycle.beginShow()

        assertEquals(4, token)
        assertEquals(4, lifecycle.currentShowToken())
        assertTrue(state.pickPanelVisible)
        assertFalse(state.panelDismissing)
        assertFalse(state.captureSuppressed)
        assertFalse(state.dragSuspended)
    }

    @Test
    fun markVisibleDoesNotBumpToken() {
        val (lifecycle, state) = session(pickVisible = false)
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(7)

        lifecycle.markVisible()

        assertEquals(7, lifecycle.currentShowToken())
        assertTrue(state.pickPanelVisible)
        assertFalse(state.panelDismissing)
    }

    @Test
    fun currentShowTokenDefaultsToZeroWithoutState() {
        val (lifecycle, _) = session()
        assertEquals(0, lifecycle.currentShowToken())
    }

    @Test
    fun isCurrentShowTrueForCurrentTokenWhileVisible() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(1)
        state.pickPanelVisible = true

        assertTrue(lifecycle.isCurrentShow(1))
    }

    @Test
    fun isCurrentShowFalseAfterNextShow() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(1)
        state.pickPanelVisible = true
        val oldToken = lifecycle.currentShowToken()

        lifecycle.beginShow()

        assertFalse("旧异步结果必须失效", lifecycle.isCurrentShow(oldToken))
        assertTrue(lifecycle.isCurrentShow(lifecycle.currentShowToken()))
    }

    @Test
    fun isCurrentShowFalseWhenPanelHidden() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(2)
        state.pickPanelVisible = false

        assertFalse(lifecycle.isCurrentShow(2))
    }

    @Test
    fun beginDismissClearsVisibleAndIsIdempotent() {
        val (lifecycle, state) = session()

        assertTrue(lifecycle.beginDismiss())
        assertFalse(state.pickPanelVisible)
        assertTrue(state.panelDismissing)
        assertFalse("重复关闭不应再触发退场", lifecycle.beginDismiss())
    }

    @Test
    fun finishDismissClearsDismissingWhenStillHidden() {
        val (lifecycle, state) = session()
        lifecycle.beginDismiss()

        assertTrue(lifecycle.finishDismissIfStillHidden())
        assertFalse(state.panelDismissing)
    }

    @Test
    fun finishDismissAbortsWhenReopened() {
        val (lifecycle, state) = session()
        lifecycle.beginDismiss()
        lifecycle.markVisible() // 退场动画期间被重新打开

        assertFalse("重新打开后不能继续拆除", lifecycle.finishDismissIfStillHidden())
        assertFalse(state.panelDismissing)
        assertTrue(state.pickPanelVisible)
    }

    @Test
    fun reopenDuringDismissCancelsDismissing() {
        val (lifecycle, state) = session()
        lifecycle.beginDismiss()
        lifecycle.markVisible()

        assertFalse(state.panelDismissing)
        assertTrue(state.pickPanelVisible)
    }

    @Test
    fun showDismissShowKeepsTokenMonotonic() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(0)

        val first = lifecycle.beginShow()
        lifecycle.beginDismiss()
        val second = lifecycle.beginShow()

        assertEquals(1, first)
        assertEquals(2, second)
        assertTrue(second > first)
    }

    // ---------------------------------------------------------------- 边界与组合

    @Test
    fun beginShowWithoutTokenStateReturnsZero() {
        val (lifecycle, state) = session(pickVisible = false)
        assertEquals(0, lifecycle.beginShow())
        assertTrue(state.pickPanelVisible)
    }

    @Test
    fun markVisibleClearsCaptureAndDragFlags() {
        val (lifecycle, state) = session(pickVisible = false)
        state.captureSuppressed = true
        state.captureDetached = true
        state.dragSuspended = true

        lifecycle.markVisible()

        assertFalse(state.captureSuppressed)
        assertFalse(state.captureDetached)
        assertFalse(state.dragSuspended)
    }

    @Test
    fun dismissDoesNotResetShowToken() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(5)

        lifecycle.beginDismiss()

        assertEquals(5, lifecycle.currentShowToken())
    }

    @Test
    fun beginDismissWhileHiddenStillMarksDismissing() {
        // showLoading 之后面板可见、但内容还没出来；这里验证“隐藏但仍允许进入关闭”
        val (lifecycle, state) = session(pickVisible = false)

        assertTrue(lifecycle.beginDismiss())
        assertTrue(state.panelDismissing)
    }

    @Test
    fun finishDismissOnIdleStateIsHarmless() {
        val (lifecycle, state) = session(pickVisible = false)
        assertTrue(lifecycle.finishDismissIfStillHidden())
        assertFalse(state.panelDismissing)
    }

    @Test
    fun beginSearchHideAfterDismissIsRefused() {
        val (lifecycle, _) = session()
        lifecycle.beginDismiss()
        assertNull(lifecycle.beginSearchHide(3))
    }

    @Test
    fun endSearchHideKeepsCaptureSuppression() {
        val (lifecycle, state) = session()
        lifecycle.beginSearchHide(1)
        lifecycle.beginCaptureSuppression()

        lifecycle.endSearchHide()

        assertTrue("搜索面板恢复不应解除截图抑制", state.captureSuppressed)
        assertFalse(lifecycle.endCaptureSuppression())
    }

    @Test
    fun captureSuppressionWithoutDetachDoesNotAffectSearchHide() {
        val (lifecycle, state) = session()
        lifecycle.beginCaptureSuppression()
        lifecycle.beginSearchHide(2)

        assertTrue(state.hiddenBySearchPanel)
        lifecycle.endCaptureSuppression()
        assertTrue(state.hiddenBySearchPanel)
    }

    @Test
    fun dragSuspendAfterDismissIsRefused() {
        val (lifecycle, _) = session()
        lifecycle.beginDismiss()
        assertFalse(lifecycle.beginDragSuspend())
    }

    @Test
    fun repeatedShowKeepsSingleVisibleState() {
        val (lifecycle, state) = session()
        state.panelShowTokenState = androidx.compose.runtime.mutableIntStateOf(0)
        lifecycle.beginShow()
        lifecycle.beginShow()
        assertEquals(2, lifecycle.currentShowToken())
        assertTrue(state.pickPanelVisible)
        assertFalse(state.panelDismissing)
    }
}
