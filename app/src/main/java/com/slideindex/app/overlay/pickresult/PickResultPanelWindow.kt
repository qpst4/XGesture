package com.slideindex.app.overlay.pickresult

import android.view.View
import android.view.WindowManager
import com.slideindex.app.overlay.WindowAttachment

/**
 * 取词面板的窗口操作：挂载 / 拆卸 / 更新布局。
 *
 * 内部统一走 [WindowAttachment]：
 * - 重复挂载会被拒绝（不会叠出两个面板）；
 * - 拆卸幂等，失败会保留计数供诊断；
 * - 按窗口标题统计存活数。
 *
 * 下一步把 `updateViewLayout` 的十几个调用点也收进来（它们现在由面板自己拿
 * `session.windowManager` 调），面板就只剩状态与内容逻辑。
 */
class PickResultPanelWindow {

    private val attachment = WindowAttachment("pick-result-panel")

    /** 当前是否真的挂在 WindowManager 上。 */
    val isAttached: Boolean get() = attachment.isAttached

    /** 挂载；返回 false 表示已经在挂 / 系统拒绝，调用方应放弃本次 show。 */
    fun attach(manager: WindowManager, view: View, params: WindowManager.LayoutParams): Boolean =
        attachment.attach(WindowAttachment.fromWindowManager(manager), view, params)

    /** 拆卸；幂等。 */
    fun detach(immediate: Boolean = false): Boolean = attachment.detach(immediate)

    /** 更新布局参数；窗口未挂载或系统拒绝时返回 false。 */
    fun updateLayout(
        manager: WindowManager,
        view: View,
        params: WindowManager.LayoutParams,
    ): Boolean = runCatching { manager.updateViewLayout(view, params) }.isSuccess
}
