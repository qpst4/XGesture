package com.slideindex.app.overlay

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow as composeShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 浮窗内的 Compose 投影入口，签名与 `androidx.compose.ui.draw.shadow` 一致。
 *
 * 与其它浮窗材质参数共用 `OverlayMaterialSpec.shadowEnabled`（由 `OverlayHostRuntime` 注入
 * 设置流），不再另建一套全局状态。关闭时只把 elevation 归零，仍调用 `composeShadow`
 * 以保留 `shape + clip` 的裁剪语义——直接返回 `this` 会把圆角裁剪一并弄丢。
 */
@Composable
fun Modifier.shadow(
    elevation: Dp,
    shape: Shape = RectangleShape,
    clip: Boolean = elevation > 0.dp,
    ambientColor: Color = Color.Black,
    spotColor: Color = Color.Black,
): Modifier = composeShadow(
    elevation = if (rememberOverlayShadowEnabled()) elevation else 0.dp,
    shape = shape,
    clip = clip,
    ambientColor = ambientColor,
    spotColor = spotColor,
)

/**
 * 原生 View 的 elevation 绑定到浮窗阴影开关。
 *
 * 数据源是同一个 `OverlayHostRuntime.overlayMaterialSpecFlow`。绑定随 View 的 attach/detach
 * 启停收集，不再持有全局的 View→elevation 表：关闭时置 0，重新打开时恢复原 elevation。
 */
fun bindOverlayShadowElevation(view: View, elevationPx: Float) {
    OverlayShadowElevationBinding(view, elevationPx)
}

private class OverlayShadowElevationBinding(
    private val view: View,
    private val elevationPx: Float,
) : View.OnAttachStateChangeListener {

    private var scope: CoroutineScope? = null

    init {
        apply(OverlayMaterialSpec.fromContext(view.context).shadowEnabled)
        view.addOnAttachStateChangeListener(this)
        if (view.isAttachedToWindow) onViewAttachedToWindow(view)
    }

    override fun onViewAttachedToWindow(v: View) {
        apply(OverlayMaterialSpec.fromContext(v.context).shadowEnabled)
        scope?.cancel()
        val flow = OverlayHostRuntime.overlayMaterialSpecFlow?.invoke(v.context) ?: return
        val bindingScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = bindingScope
        bindingScope.launch {
            runCatching {
                flow.map { it.shadowEnabled }.distinctUntilChanged().collect(::apply)
            }
        }
    }

    override fun onViewDetachedFromWindow(v: View) {
        scope?.cancel()
        scope = null
    }

    private fun apply(shadowEnabled: Boolean) {
        view.elevation = if (shadowEnabled) elevationPx else 0f
    }
}
