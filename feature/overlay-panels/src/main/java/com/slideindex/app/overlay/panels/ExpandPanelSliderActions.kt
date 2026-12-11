package com.slideindex.app.overlay.panels

/**
 * 扩展面板滑条的点按交互（宿主 `:app` 实现并显式 attach）。
 *
 * 不可变接口 + 显式 attach/detach（AGENTS 4.4）：不往 [PanelVolumeHooks] 追加 @Volatile 槽。
 */
interface ExpandPanelSliderActions {
    /** 唤起系统音量条（不改音量）。 */
    fun showSystemVolumeUi(stream: PanelAudioStream)

    /** 切换自动亮度；返回切换后的状态，null = 无权限 / 写入未生效。 */
    fun toggleAutoBrightness(): Boolean?

    /** 当前是否自动亮度（亮度图标 A 态）。 */
    fun isAutoBrightnessEnabled(): Boolean
}

object ExpandPanelSliderActionsHolder {
    @Volatile
    private var actions: ExpandPanelSliderActions? = null

    fun attach(actions: ExpandPanelSliderActions?) {
        this.actions = actions
    }

    fun get(): ExpandPanelSliderActions? = actions
}