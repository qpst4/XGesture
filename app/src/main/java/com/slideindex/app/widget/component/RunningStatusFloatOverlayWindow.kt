package com.slideindex.app.widget.component

import android.content.Context
import androidx.compose.ui.unit.dp

/**
 * 「运行情况」微件的独立悬浮窗宿主。
 *
 * 窗口外壳（顶部拖动条 / 底部上滑关闭 / 右下角圆弧缩放 / 尺寸记忆）由
 * [ComponentFloatOverlayWindow] 统一提供，这里只负责运行情况卡片内容。
 */
object RunningStatusFloatOverlayWindow {

    private const val COMPONENT_TYPE = RUNNING_STATUS_COMPONENT_TYPE

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean = ComponentFloatOverlayWindow.show(
        context = context,
        componentType = COMPONENT_TYPE,
        windowBlur = true,
        content = {
            RunningStatusCard(
                onDismissHost = { dismiss() },
                topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                bottomExtraPadding = 6.dp,
            )
        },
    )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
