package com.slideindex.app.overlay.pickresult

/**
 * 取词面板的**会话级状态**：这次显示是"正在露出 / 已露出 / 正在关闭 / 被截图抑制 /
 * 被搜索面板顶掉 / 拖动挂起"中的哪一种。
 *
 * 为什么单独拿出来：这些字段原先散在 `FloatBallPickResultPanel` 的 52 个私有变量里，
 * 和窗口引用、Compose `MutableState`、图片缓存混在一起。结果是每条状态都只能靠
 * 读整个文件推断"现在到底处在哪个阶段"，也写不出断言。
 *
 * 本轮只做第一步：把这 10 个布尔/计数从面板里搬出来，行为完全不变。
 * 下一步才是把 `show/dismiss/suppress/restore` 的转移逻辑也收进来（届时这里会有
 * `markShown()` / `markDismissRequested()` 之类的方法，调用点随之改写）。
 */
class PickResultPanelSession {
    /** 面板当前是否处于"显示中"（含关闭动画期间）。 */
    var pickPanelVisible: Boolean = false

    /** 已经请求关闭，正在等退场动画/延迟拆卸。 */
    var panelDismissing: Boolean = false

    /** OCR 切换完成后自动收起键盘的标志。 */
    var ocrSwitchOnComplete: Boolean = false

    /** 截图前临时抑制（隐藏窗口但保留会话）。 */
    var captureSuppressed: Boolean = false

    /** 截图抑制期间窗口被真正摘掉了（恢复时要重新挂）。 */
    var captureDetached: Boolean = false

    /** 被搜索面板顶掉、暂时隐藏。 */
    var hiddenBySearchPanel: Boolean = false

    /** 被搜索面板隐藏前的窗口 flags，用于原样恢复。 */
    var flagsBeforeSearchHide: Int = 0

    /** 延迟露出的代次：过期的 Runnable 必须自行放弃。 */
    var panelRevealGeneration: Int = 0

    /** 已经排了延迟露出，等截图/加载完成后执行。 */
    var deferredRevealPending: Boolean = false

    /** 拖动进行中：面板挂起，避免和系统拖拽抢窗口。 */
    var dragSuspended: Boolean = false

    /** 清掉"关闭中/挂起"类状态；显示/抑制状态由各自流程维护。 */
    fun clearTransientState() {
        panelDismissing = false
        dragSuspended = false
    }
}
