package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 快速工具面板 `show()` 的进入判定。
 *
 * 回归目标（2026-12）：`isShowing` 的定义是"窗口存在 **且** visible 为 true"，
 * 而 `dismiss()` 会先置 visible=false、延时一帧动画才拆窗。于是"收起动画期内再唤起"
 * 这个高频操作落在 `isShowing == false` 分支，旧代码直接去 attach 一个还挂着的窗口 →
 * `WindowAttachment` 按重复挂载拒绝 → `show()` 返回 false → 动作失败（点了没反应）。
 */
class OhoQuickToolsShowPlanTest {

    @Test
    fun visiblePanel_isReused() {
        assertEquals(
            OhoShowAction.REUSE,
            ohoShowAction(isShowing = true, hasAttachedView = true),
        )
    }

    @Test
    fun attachedButInvisibleWindow_isReclaimedInsteadOfAttachedAgain() {
        // 收起动画期：窗口还挂着（hasAttachedView），但 visible 已经 false。
        assertEquals(
            OhoShowAction.RECLAIM,
            ohoShowAction(isShowing = false, hasAttachedView = true),
        )
    }

    @Test
    fun noWindow_createsFreshPanel() {
        assertEquals(
            OhoShowAction.CREATE,
            ohoShowAction(isShowing = false, hasAttachedView = false),
        )
    }
}
