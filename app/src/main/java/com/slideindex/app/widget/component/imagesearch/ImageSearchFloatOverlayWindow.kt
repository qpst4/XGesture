package com.slideindex.app.widget.component.imagesearch

import android.content.Context
import androidx.compose.ui.unit.dp
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow

/**
 * 「以图搜图」微件的独立悬浮窗宿主。
 */
object ImageSearchFloatOverlayWindow {

    private const val COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_IMAGE_SEARCH

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean {
        val appContext = context.applicationContext
        return ComponentFloatOverlayWindow.show(
            context = appContext,
            componentType = COMPONENT_TYPE,
            windowBlur = true,
            content = {
                ImageSearchCard(
                    topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                    bottomExtraPadding = 6.dp,
                    onHideHostForCapture = { dismiss() },
                    onRestoreHostAfterCapture = { show(appContext) },
                )
            },
        )
    }

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
