package com.slideindex.app.widget.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.ActionInvocation
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.launcher.QuickLauncherPanel
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.ActionIconView
import com.slideindex.app.ui.link.LinkAppIcon

/**
 * 「自定义组件」内容：直接使用某个快捷启动器面板里排好的应用/动作网格。
 *
 * 网格编辑和排序全部复用现有快捷启动器编辑器；这里只负责只读展示和点击派发。
 */
@Composable
fun CustomWidgetComponentCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    val panel = remember(settings.customWidgetPanelId, settings.quickLauncherPanels) {
        settings.quickLauncherPanels.firstOrNull { it.id == settings.customWidgetPanelId }
            ?: settings.quickLauncherPanels.firstOrNull()
    }
    val items = remember(panel) {
        panel?.items?.filter {
            it.type == QuickLauncherItemType.APP || it.type == QuickLauncherItemType.ACTION
        }.orEmpty()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = topExtraPadding + 8.dp,
                bottom = bottomExtraPadding + 12.dp,
            ),
    ) {
        Text(
            text = panel?.name?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.builtin_component_custom_widget_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        if (panel == null) {
            Text(
                text = stringResource(R.string.custom_widget_component_empty),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp),
            )
            return@Column
        }
        if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.custom_widget_component_no_items),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp),
            )
            return@Column
        }
        val columns = panel.columnsPerPage.coerceIn(2, 5)
        items.chunked(columns).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { item ->
                    CustomWidgetTile(
                        item = item,
                        settings = settings,
                        interactive = interactive,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CustomWidgetTile(
    item: QuickLauncherItem,
    settings: AppSettings,
    interactive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val action = remember(item) {
        if (item.type == QuickLauncherItemType.ACTION) {
            QuickLauncherItemCodec.parseActionPayload(item.payload)
        } else {
            null
        }
    }
    val label = item.label.ifBlank {
        when (item.type) {
            QuickLauncherItemType.APP -> item.appTarget?.packageName.orEmpty()
            QuickLauncherItemType.ACTION -> action?.type?.name.orEmpty()
            else -> ""
        }
    }
    val tileModifier = if (interactive) {
        modifier.clickable { ActionInvocation.invokeQuickItem(context, item, settings) }
    } else {
        modifier
    }
    Column(
        modifier = tileModifier
            .clip(RoundedCornerShape(16.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            when (item.type) {
                QuickLauncherItemType.APP -> {
                    val target = item.appTarget
                    if (target != null && target.packageName.isNotBlank()) {
                        LinkAppIcon(packageName = target.packageName, size = 44.dp)
                    } else {
                        Text("•")
                    }
                }
                QuickLauncherItemType.ACTION -> {
                    if (action != null) {
                        ActionIconView(action = action, iconKey = null, sizeDp = 44)
                    } else {
                        Text("•")
                    }
                }
                else -> Text("•")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** 「自定义组件」的独立悬浮窗入口，外壳复用通用组件宿主。 */
object CustomWidgetComponentFloatOverlayWindow {
    private const val COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_CUSTOM_WIDGET

    val isShowing: Boolean get() = ComponentFloatOverlayWindow.isComponentShowing(COMPONENT_TYPE)

    fun show(context: android.content.Context, settings: AppSettings): Boolean =
        ComponentFloatOverlayWindow.show(
            context = context,
            componentType = COMPONENT_TYPE,
            windowBlur = true,
            content = {
                CustomWidgetComponentCard(
                    settings = settings,
                    topExtraPadding = ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                    bottomExtraPadding = 6.dp,
                )
            },
        )

    fun dismiss() {
        ComponentFloatOverlayWindow.dismiss()
    }
}
