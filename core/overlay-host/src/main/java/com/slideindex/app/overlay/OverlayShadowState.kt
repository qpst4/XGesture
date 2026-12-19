package com.slideindex.app.overlay

import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow as composeShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.WeakHashMap

/**
 * 「浮窗阴影」总开关的运行时状态。
 *
 * 持久化值在 OverlayBlurSettings.overlayShadowEnabled；主进程启动时由
 * SlideIndexApp 订阅设置并同步到这里。开关只影响浮窗里的投影，普通设置页 /
 * 桌面小组件不使用这个入口。
 *
 * Compose 端通过本文件末尾的 Modifier.shadow 包装读取 [enabled]，
 * 状态变化会自动触发重组；Android View 的 elevation 通过 [bindElevation]
 * 绑定，关闭时同步置零，重新打开时恢复原 elevation。
 */
object OverlayShadowState {

    var enabled by mutableStateOf(true)
        private set

    private val elevationBindings = WeakHashMap<View, Float>()

    fun updateEnabled(value: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { updateEnabled(value) }
            return
        }
        if (enabled == value) return
        enabled = value
        applyBoundElevations()
    }

    /** 记录元素原本的 elevation（像素），安装时和开关切换时都走这里。 */
    fun bindElevation(view: View, elevationPx: Float) {
        elevationBindings[view] = elevationPx
        view.elevation = if (enabled) elevationPx else 0f
    }

    private fun applyBoundElevations() {
        elevationBindings.entries.removeAll { it.key == null }
        for ((view, elevationPx) in elevationBindings) {
            view.elevation = if (enabled) elevationPx else 0f
        }
    }
}

/**
 * 浮窗内的 Compose 投影入口，签名与 `androidx.compose.ui.draw.shadow` 一致。
 *
 * 浮窗相关文件把原来的 `import androidx.compose.ui.draw.shadow` 换成这里的
 * `com.slideindex.app.overlay.shadow`，关闭总开关后等同没有调用 shadow。
 */
fun Modifier.shadow(
    elevation: Dp,
    shape: Shape = RectangleShape,
    clip: Boolean = elevation > 0.dp,
    ambientColor: Color = Color.Black,
    spotColor: Color = Color.Black,
): Modifier {
    if (!OverlayShadowState.enabled) return this
    return composeShadow(elevation, shape, clip, ambientColor, spotColor)
}
