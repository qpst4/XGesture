package com.slideindex.app.widget.component

import android.content.Context
import androidx.compose.ui.unit.dp

/**
 * 通知聚合的独立悬浮窗宿主。
 *
 * 窗口外壳（顶部拖动条 / 底部上滑关闭 / 右下角圆弧缩放 / 尺寸记忆）由
 * [ComponentFloatOverlayWindow] 统一提供，这里只负责通知聚合卡片内容；
 * 对外 API（[show] / [dismiss] / [isShowing]）与热点资讯独立浮窗保持一致。
 *
 * 这里是**分体式**：窗口不铺系统模糊（[ComponentFloatOverlayWindow.show] 的
 * `windowBlur = false`），整扇窗保持全透明，两张卡各自挂区域模糊
 * （[NotificationCenterCard] 的 `splitCards = true` → [RegionBlurBackdrop]），
 * 卡与卡之间的缝隙因而不铺任何模糊 / 底色，透出后面的内容。
 */
object NotificationCenterFloatOverlayWindow {

    private const val COMPONENT_TYPE = NOTIFICATION_CENTER_COMPONENT_TYPE

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean = ComponentFloatOverlayWindow.show(
        context = context,
        componentType = COMPONENT_TYPE,
        // 整窗模糊关闭：两张卡各自区域模糊，缝隙保持清晰（见 RegionBlurBackdrop）。
        windowBlur = true,
        content = {
            NotificationCenterCard(
                componentType = COMPONENT_TYPE,
                topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                bottomExtraPadding = 6.dp,
                // 模糊开关要真正传下去：不然卡片永远走 0xB8 实色档，开着模糊也看不到玻璃。
                hasWindowBlur = LocalComponentFloatWindowBlur.current,
                splitCards = false,
            )
        },
    )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
