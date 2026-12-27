package com.slideindex.app.widget.component

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CustomWidgetCodec
import com.slideindex.app.settings.CustomWidgetConfig
import com.slideindex.app.widget.CustomWidgetReferenceGraph
import com.slideindex.app.widget.WidgetCanvasLayout
import kotlin.math.roundToInt

/**
 * 解析自定义组件配置：支持 `custom_widget:<id>` 与旧版 `custom_widget_component` 兜底。
 */
fun resolveCustomWidgetConfig(
    componentType: String,
    settings: AppSettings,
): CustomWidgetConfig? {
    val list = CustomWidgetCodec.decode(settings.customWidgetsJson)
    val id = BuiltinComponentCatalog.extractCustomWidgetId(componentType)
    if (id != null) {
        return list.firstOrNull { it.id == id }
    }
    return if (componentType == BuiltinComponentCatalog.TYPE_CUSTOM_WIDGET) {
        list.firstOrNull()
    } else {
        null
    }
}

/**
 * 用户自建的自定义微件组件卡片：底层直接复用 [WidgetCanvasLayout] 渲染，
 * 完整支持系统小组件（AppWidget）、内置组件、应用、快捷方式与动作的跨格布局。
 *
 * - [showCardBackground] = false：背景完全透明（小组件面板一律强制 false，直接融入面板本身）；
 * - [showCardBackground] = true：半透明玻璃 tint，配合宿主窗口模糊材质显示（不再铺不透明 `surface` 底色）。
 */
@Composable
fun CustomWidgetComponentCard(
    config: CustomWidgetConfig?,
    settings: AppSettings,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    scrollable: Boolean = true,
    showCardBackground: Boolean = false,
    embeddedInPanel: Boolean = false,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    onPreviewClick: (() -> Unit)? = null,
) {
    val page = remember(config) { config?.toWidgetPanelPage() }
    val showLabels = config?.showAppLabels ?: true
    val innerCanvasRef = remember { mutableStateOf<WidgetCanvasLayout?>(null) }

    // 必须向外层 WidgetCardContainer 注册 probe：未注册时兜底规则会对整个 ComposeView 返回 true，
    // 导致外层小组件面板永远无法在自定义组件上上下滚动列表或左右滑动翻页。
    RegisterWidgetScrollProbe(embeddedInPanel, scrollable) {
        object : WidgetScrollProbe {
            override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                val canvas = innerCanvasRef.value ?: return false
                val localX = x - canvas.left
                val localY = y - canvas.top
                val target = canvas.findTouchTarget(localX, localY) ?: return false
                val cardX = localX - target.left - target.translationX
                val cardY = localY - target.top - target.translationY
                return target.canContentScrollAtPoint(cardX, cardY, axis, delta)
            }
        }
    }
    val isDark = isSystemInDarkTheme()
    val backgroundColor = if (showCardBackground) {
        if (isDark) {
            Color(0xFF1C1C1E).copy(alpha = 0.25f)
        } else {
            Color.White.copy(alpha = 0.22f)
        }
    } else {
        Color.Transparent
    }
    val cardShape = componentFloatCardShape(22.dp)

    Column(
        modifier = modifier
            .then(if (scrollable) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .then(if (embeddedInPanel) Modifier else Modifier.clip(cardShape))
            .background(backgroundColor)
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            // 面板内嵌入时外层卡片已按「列数×行数」占满格子，内部必须零边距，
            // 画布步长才与面板格宽一致，子项才会对齐到面板的点阵格子。
            .then(
                if (embeddedInPanel) {
                    Modifier
                } else {
                    Modifier.padding(
                        start = 8.dp,
                        end = 8.dp,
                        top = topExtraPadding + 6.dp,
                        bottom = bottomExtraPadding + 8.dp,
                    )
                },
            ),
    ) {
        if (config == null || page == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.custom_widget_component_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }
        if (page.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.custom_widget_component_no_items),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }
        // 自定义微件可以内嵌其他自定义微件，但绝不能沿组件引用绕回自己：
        // 否则每层都会新建 AndroidView / ComposeView，主线程在初次组合里无限递归（ANR）。
        // 已保存的坏数据也要在这里变成静态错误，不能再继续创建下一层。
        val hasReferenceCycle = remember(config, settings.customWidgetsJson) {
            val stored = CustomWidgetCodec.decode(settings.customWidgetsJson).toMutableList()
            if (stored.none { it.id == config.id }) stored.add(config)
            CustomWidgetReferenceGraph.hasCycleFrom(stored, config.id)
        }
        if (hasReferenceCycle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.custom_widget_cycle_detected),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            factory = { ctx ->
                WidgetCanvasLayout(ctx).apply {
                    val pad = if (embeddedInPanel) 0 else (4f * ctx.resources.displayMetrics.density).roundToInt()
                    setPadding(pad, pad, pad, pad)
                    isolateHostViews = true
                    previewNoTouch = !interactive
                    embeddedInteractive = embeddedInPanel && interactive
                    appLabelsVisible = showLabels
                    editMode = false
                    isEnabled = interactive
                    bindIfNeeded(page, ctx)
                    innerCanvasRef.value = this
                }
            },
            update = { view ->
                innerCanvasRef.value = view
                view.isolateHostViews = true
                view.previewNoTouch = !interactive
                view.embeddedInteractive = embeddedInPanel && interactive
                view.appLabelsVisible = showLabels
                view.editMode = false
                view.isEnabled = interactive
                view.bindIfNeeded(page, view.context)
            },
        )
    }
}

/** 「自定义组件」的独立悬浮窗入口，外壳复用通用组件宿主。 */
object CustomWidgetComponentFloatOverlayWindow {
    fun isShowing(widgetId: String): Boolean =
        ComponentFloatOverlayWindow.isComponentShowing(
            BuiltinComponentCatalog.customComponentType(widgetId),
        )

    fun show(
        context: android.content.Context,
        componentType: String,
        settings: AppSettings,
    ): Boolean {
        val config = resolveCustomWidgetConfig(componentType, settings)
        val showBg = config?.showCardBackground == true
        return ComponentFloatOverlayWindow.show(
            context = context,
            componentType = componentType,
            windowBlur = showBg,
            content = {
                CustomWidgetComponentCard(
                    config = config,
                    settings = settings,
                    showCardBackground = showBg,
                    topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                    bottomExtraPadding = 6.dp,
                )
            },
        )
    }

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
