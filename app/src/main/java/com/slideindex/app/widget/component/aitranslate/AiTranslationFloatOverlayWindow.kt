package com.slideindex.app.widget.component.aitranslate

import android.content.Context
import androidx.compose.ui.unit.dp
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow

/**
 * 「AI 翻译」微件的独立悬浮窗宿主。
 */
object AiTranslationFloatOverlayWindow {

    private const val COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_AI_TRANSLATION

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: Context): Boolean {
        val appContext = context.applicationContext
        return ComponentFloatOverlayWindow.show(
            context = appContext,
            componentType = COMPONENT_TYPE,
            windowBlur = true,
            content = {
                AiTranslationCard(
                    topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                    bottomExtraPadding = 6.dp,
                    onInputFocusChanged = { active ->
                        ComponentFloatOverlayWindow.setSearchFocus(active)
                    },
                    onDismissHostForScreenTranslate = { dismiss() },
                )
            },
        )
    }

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
