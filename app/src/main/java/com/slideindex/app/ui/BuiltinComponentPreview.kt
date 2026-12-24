package com.slideindex.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import kotlin.math.min

/**
 * 组件预览的「设计画布」：先按组件的真实设计尺寸布局，再整体等比缩放。
 *
 * 悬浮窗（`ScalableFrameLayout`）就是这么渲染的——内容永远按 `spanX*90` × `spanY*90` 布局，
 * 窗口更小只是缩小。预览如果直接把小盒子交给内容，固定 dp 的表头/行高/底栏不会跟着缩，
 * 就会被裁成「扁扁的」半行（2026-12 详情页/画廊的 bug）。
 *
 * 参数：
 * - [isPreview] = true 时禁用内部交互（列表/网格缩略用），false 用于详情页真实可交互展示；
 * - [onPreviewClick] 透传给缩略预览的点击；
 * - [onDismissHost] / [onOpenFloat] 与 `BuiltinComponentLiveContent` 一致。
 */
@Composable
fun BuiltinComponentDesignCanvas(
    componentType: String,
    modifier: Modifier = Modifier,
    isPreview: Boolean = true,
    onPreviewClick: (() -> Unit)? = null,
    onDismissHost: () -> Unit = {},
    onOpenFloat: () -> Unit = {},
) {
    val context = LocalContext.current
    val (designWidth, designHeight) = remember(componentType) {
        val customId = BuiltinComponentCatalog.extractCustomWidgetId(componentType)
        if (customId != null) {
            val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks
                .settingsSnapshot?.invoke(context)
            val config = settings?.let {
                com.slideindex.app.settings.CustomWidgetCodec.findById(it.customWidgetsJson, customId)
            }
            if (config != null) {
                BuiltinComponentCatalog.previewContentSizeDp(config.columns, config.rows)
            } else {
                BuiltinComponentCatalog.previewContentSizeDp(componentType)
            }
        } else {
            BuiltinComponentCatalog.previewContentSizeDp(componentType)
        }
    }
    BoxWithConstraints(
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        // 只缩小不放大：放大只会糊，且预览不需要比设计尺寸更大。
        val scale = min(
            maxWidth.value / designWidth.coerceAtLeast(1),
            maxHeight.value / designHeight.coerceAtLeast(1),
        ).coerceIn(0.02f, 1f)
        Box(
            modifier = Modifier
                .requiredSize(designWidth.dp, designHeight.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            BuiltinComponentLiveContent(
                componentType = componentType,
                modifier = Modifier.fillMaxSize(),
                isPreview = isPreview,
                onPreviewClick = onPreviewClick,
                onDismissHost = onDismissHost,
                onOpenFloat = onOpenFloat,
            )
        }
    }
}
