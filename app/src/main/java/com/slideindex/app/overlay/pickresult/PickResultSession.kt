package com.slideindex.app.overlay.pickresult

/**
 * 取词面板的**生命周期状态机**：截图抑制、搜索面板顶掉、拖动挂起这三类"临时状态"的
 * 进入/退出都从这里走。
 *
 * 为什么单独抽：这三类状态此前是散在面板函数里的 `if (flag) return; flag = true`，
 * 每个入口各自判断，退出路径又各不相同（有的在 destroy、有的在 onPanelClosed）。
 * 抽成纯函数后，"什么条件下该抑制、什么时候该恢复、恢复时要不要重新挂窗"第一次
 * 可以写成断言，而不是靠通读 1900 行。
 *
 * 注意：本类**只做状态转移**，不碰 WindowManager / View。真正摘窗、改 flags、
 * 设 visibility 仍由面板做——它拿到转移结果再执行。
 */
class PickResultSession(private val state: PickResultPanelSession) {

    // ---------------------------------------------------------------- 截图抑制

    /**
     * 进入截图抑制。
     *
     * @return true = 本次真的进入抑制（调用方应把窗口摘掉）；false = 已经抑制过。
     */
    fun beginCaptureSuppression(): Boolean {
        if (state.captureSuppressed) return false
        state.captureSuppressed = true
        return true
    }

    /**
     * 退出截图抑制。
     *
     * @return true = 抑制期间窗口被摘掉了，调用方需要重新挂载；false = 窗口一直都在。
     */
    fun endCaptureSuppression(): Boolean {
        if (!state.captureSuppressed) return false
        state.captureSuppressed = false
        val needsReattach = state.captureDetached
        state.captureDetached = false
        return needsReattach
    }

    /** 摘窗成功后由面板回报，供 [endCaptureSuppression] 判断是否需要重挂。 */
    fun noteCaptureDetached() {
        state.captureDetached = true
    }

    // ---------------------------------------------------------------- 搜索面板隐藏

    /**
     * 搜索面板要盖上来：记录当前 flags 并进入隐藏态。
     *
     * @return 被记录的 flags；null = 当前不该隐藏（没显示/已经隐藏）。
     */
    fun beginSearchHide(currentFlags: Int): Int? {
        if (!state.pickPanelVisible || state.hiddenBySearchPanel) return null
        state.hiddenBySearchPanel = true
        state.flagsBeforeSearchHide = currentFlags
        return state.flagsBeforeSearchHide
    }

    /**
     * 搜索面板关闭：退出隐藏态。
     *
     * @return 需要还原的 flags；null = 本来就没隐藏。
     */
    fun endSearchHide(): Int? {
        if (!state.hiddenBySearchPanel) return null
        state.hiddenBySearchPanel = false
        return state.flagsBeforeSearchHide
    }

    // ---------------------------------------------------------------- 拖动挂起

    /** @return true = 本次需要把窗口设为不可见；false = 已挂起/面板没显示/正在关闭。 */
    fun beginDragSuspend(): Boolean {
        if (state.dragSuspended) return false
        if (!state.pickPanelVisible || state.panelDismissing) return false
        state.dragSuspended = true
        return true
    }

    /**
     * 退出拖动挂起。
     *
     * @return null = 本来就没挂起；true = 面板仍然该显示（恢复可见与焦点）；
     *         false = 挂起期间面板已被关掉（调用方应保持被动外壳，不要把它拉起来）
     */
    fun endDragSuspend(): Boolean? {
        if (!state.dragSuspended) return null
        state.dragSuspended = false
        return state.pickPanelVisible && !state.panelDismissing
    }

    // ---------------------------------------------------------------- 只读查询

    val isCaptureSuppressed: Boolean get() = state.captureSuppressed
    val isHiddenBySearchPanel: Boolean get() = state.hiddenBySearchPanel
    val isDragSuspended: Boolean get() = state.dragSuspended
}
