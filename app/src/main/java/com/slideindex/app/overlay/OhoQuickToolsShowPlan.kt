package com.slideindex.app.overlay

/**
 * 快速工具面板 `show()` 的三种进入方式。
 *
 * 从真实 bug 里抽出来的判定（2026-12）：`dismiss()` 先置 `visible = false`，再延时
 * `OverlayPanelEnterAnimation.DURATION_MS` 才真正拆窗。在这段"收起动画期"里再唤起一次，
 * 旧代码看到 `isShowing == false` 就直接往下走 `attach`，而窗口其实还挂载着 →
 * `WindowAttachment.attach` 按"重复挂载"拒绝 → `show()` 返回 false → 动作被当成失败
 * （用户侧表现是"点了没反应"）。
 *
 * 判定写成一个纯函数，是因为它只取决于两个布尔状态，却直接决定"复用 / 回收 / 新建"，
 * 一旦回退成"只看 isShowing"就又变回那个 bug，值得钉一条单测。
 */
enum class OhoShowAction {
    /** 面板正开着：只刷新数据，不重建窗口。 */
    REUSE,

    /** 窗口还挂着但已不可见（收起动画期 / 异常残留）：拆掉再新建。 */
    RECLAIM,

    /** 没有窗口：正常新建。 */
    CREATE,
}

fun ohoShowAction(isShowing: Boolean, hasAttachedView: Boolean): OhoShowAction = when {
    isShowing -> OhoShowAction.REUSE
    hasAttachedView -> OhoShowAction.RECLAIM
    else -> OhoShowAction.CREATE
}
