package com.slideindex.app.screencontrol

import android.content.Context
import android.widget.FrameLayout

/**
 * 屏幕控制面板的投影宿主。
 *
 * 悬浮窗根视图不能直接用 `View.elevation`：AOSP 上画不出窗口阴影，部分 ROM 还会把
 * 根视图海拔当成整个窗口的高度，给悬浮窗套一层巨大的系统阴影（用户反馈过
 * “面板下方阴影很大”）。这里改成窗口四周留 [shadowPadPx] 的 padding，
 * 由宿主自己用多层扩散圆角矩形画投影，子视图（真正的面板）放在 padding 内。
 *
 * 视觉参数与任务切换器的 `drawElevationShadow` 对齐：多层扩散、8dp 模糊、深色半透明。
 */
internal class ScreenControlShadowHost(
    context: Context,
    private val shadowPadPx: Int,
) : FrameLayout(context) {

    /** 挂起成球时保留属性供外层调度；实际阴影改由子视图原生 elevation 承担。 */
    var minimized: Boolean = false

    init {
        setPadding(shadowPadPx, shadowPadPx, shadowPadPx, shadowPadPx)
        setWillNotDraw(true)
        clipChildren = false
        clipToPadding = false
    }
}
