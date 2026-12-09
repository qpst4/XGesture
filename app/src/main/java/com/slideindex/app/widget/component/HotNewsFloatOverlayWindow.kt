package com.slideindex.app.widget.component

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * 热点资讯的独立悬浮窗宿主。
 *
 * 窗口外壳（顶部拖动条 / 底部上滑关闭 / 右下角圆弧缩放 / 尺寸记忆）由
 * [ComponentFloatOverlayWindow] 统一提供，这里只负责热点卡片内容；
 * 对外 API（[show] / [dismiss] / [isShowing]）与改造前保持一致。
 */
object HotNewsFloatOverlayWindow {

    private const val COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_HOT_NEWS

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean = ComponentFloatOverlayWindow.show(
        context = context,
        componentType = COMPONENT_TYPE,
        content = {
            val hostContext = LocalContext.current
            HotNewsCard(
                componentType = COMPONENT_TYPE,
                topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                bottomExtraPadding = 6.dp,
                hasWindowBlur = LocalComponentFloatWindowBlur.current,
                onOpen = { url ->
                    runCatching {
                        hostContext.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        },
    )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
