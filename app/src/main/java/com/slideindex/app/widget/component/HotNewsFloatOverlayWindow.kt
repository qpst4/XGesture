package com.slideindex.app.widget.component

import android.content.Context
import android.os.Handler
import android.os.Looper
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
    private val mainHandler = Handler(Looper.getMainLooper())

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
                onOpenItem = { item ->
                    if (openHotNewsItem(hostContext, item)) {
                        // 点击回调仍在 Compose 手势分发栈内；关闭会拆掉当前 ComposeView，
                        // 延后一拍再 dismiss，避免手势协程被重入（Already resumed）。
                        mainHandler.post {
                            if (isShowing) dismiss()
                        }
                    }
                },
            )
        },
    )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
