package com.slideindex.app.widget.component.launcher

import android.content.Context
import androidx.compose.ui.unit.dp
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow
import com.slideindex.app.widget.component.LocalComponentFloatWindowBlur

/**
 * 应用启动器的独立悬浮窗宿主。
 *
 * 窗口外壳（拖动条 / 底部上滑关闭 / 右下角缩放 / 尺寸记忆）由 [ComponentFloatOverlayWindow] 提供。
 */
object AppLauncherFloatOverlayWindow {

    private const val COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_APP_LAUNCHER

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean = ComponentFloatOverlayWindow.show(
        context = context,
        componentType = COMPONENT_TYPE,
        content = {
            AppLauncherCard(
                topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                bottomExtraPadding = 6.dp,
                hasWindowBlur = LocalComponentFloatWindowBlur.current,
                onDismissHost = { dismiss() },
            )
        },
    )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
