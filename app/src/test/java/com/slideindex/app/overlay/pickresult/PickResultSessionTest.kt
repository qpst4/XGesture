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
}
