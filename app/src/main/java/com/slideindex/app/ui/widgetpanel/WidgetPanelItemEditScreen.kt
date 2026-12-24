package com.slideindex.app.ui.widgetpanel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.content.res.Resources
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.SegmentedControl
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.WidgetPanelGlassBottomBar
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.viewmodel.WidgetPanelEditorViewModel
import com.slideindex.app.util.CloneBadge
import com.slideindex.app.util.GestureActionIconBitmap
import com.slideindex.app.util.GestureActionPlateShape
import com.slideindex.app.widget.ITEM_TYPE_ACTION
import com.slideindex.app.widget.ITEM_TYPE_APP
import com.slideindex.app.widget.WidgetPanelItem
import com.slideindex.app.widget.WidgetPanelMutator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val WINDOW_MODE_VALUES = listOf(
    WidgetPanelItem.LAUNCH_MODE_FULLSCREEN,
    WidgetPanelItem.LAUNCH_MODE_FREEFORM,
    WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL,
)

private val WINDOW_MODE_LABEL_RES = listOf(
    R.string.widget_item_window_fullscreen,
    R.string.widget_item_window_freeform,
    R.string.widget_item_window_follow,
)

private data class ResolvedSlotDisplay(
    val title: String,
    val typeLabel: String,
    val appPackage: String?,
    val action: GestureAction?,
    val showCloneBadge: Boolean,
    val symbolName: String,
    val isEmpty: Boolean,
)

/**
 * 格子双槽配置页：
 * - 单击/长按独立卡片（真实应用/分身角标/内置动作图标 + 名称与类型 + 底部空态说明 + 自定义 SegmentedControl 窗口模式）；
 * - 中间三颗独立同步按钮（向下同步 / 交换 / 向上同步），使用真实有效目标；
 * - 底部复用小组件面板同款常驻玻璃双按钮栏（取消 / 保存）；
 * - 点击槽位直接跳转现有「选择操作类型」页面。
 */
@Composable
fun WidgetPanelItemEditScreen(
    viewModel: WidgetPanelEditorViewModel,
    pageId: Long,
    appWidgetId: Int,
    onPickAction: (isLongPress: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pageIndex = uiState.pages.indexOfFirst { it.id == pageId }
    val page = uiState.pages.getOrNull(pageIndex)
    val initialItem = page?.items?.firstOrNull { it.appWidgetId == appWidgetId }
    WidgetPanelItemEditScreen(
        initialItem = initialItem,
        editKey = pageId to appWidgetId,
        onSaveItem = { updatedItem ->
            val currentPages = uiState.pages
            val idx = currentPages.indexOfFirst { it.id == pageId }
            val targetPage = currentPages.getOrNull(idx) ?: return@WidgetPanelItemEditScreen
            val updatedPage = targetPage.copy(
                items = targetPage.items.map { if (it.appWidgetId == appWidgetId) updatedItem else it },
            )
            viewModel.setPages(WidgetPanelMutator.replacePage(currentPages, idx, updatedPage))
        },
        onPickAction = onPickAction,
        onBack = onBack,
    )
}

@Composable
fun WidgetPanelItemEditScreen(
    initialItem: WidgetPanelItem?,
    editKey: Any,
    onSaveItem: (WidgetPanelItem) -> Unit,
    onPickAction: (isLongPress: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val pageId = editKey
    val appWidgetId = initialItem?.appWidgetId ?: -1

    var loaded by remember(pageId, appWidgetId) { mutableStateOf(false) }
    var clickPayload by remember(pageId, appWidgetId) { mutableStateOf("") }
    var longPressPayload by remember(pageId, appWidgetId) { mutableStateOf("") }
    var clickMode by remember(pageId, appWidgetId) { mutableIntStateOf(WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL) }
    var longPressMode by remember(pageId, appWidgetId) { mutableIntStateOf(WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL) }

    var savedClickPayload by remember(pageId, appWidgetId) { mutableStateOf("") }
    var savedLongPressPayload by remember(pageId, appWidgetId) { mutableStateOf("") }
    var savedClickMode by remember(pageId, appWidgetId) { mutableIntStateOf(WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL) }
    var savedLongPressMode by remember(pageId, appWidgetId) { mutableIntStateOf(WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL) }

    var showExitDialog by remember { mutableStateOf(false) }

    LaunchedEffect(
        initialItem?.appWidgetId,
        initialItem?.clickActionPayload,
        initialItem?.longPressActionPayload,
        initialItem?.clickLaunchMode,
        initialItem?.longPressLaunchMode,
    ) {
        if (initialItem != null) {
            if (!loaded) {
                clickPayload = initialItem.clickActionPayload
                longPressPayload = initialItem.longPressActionPayload
                clickMode = initialItem.clickLaunchMode
                longPressMode = initialItem.longPressLaunchMode
                savedClickPayload = clickPayload
                savedLongPressPayload = longPressPayload
                savedClickMode = clickMode
                savedLongPressMode = longPressMode
                loaded = true
            } else {
                // 从「选择操作类型」页面返回后同步新选中的动作与已保存基准。
                if (initialItem.clickActionPayload != savedClickPayload) {
                    clickPayload = initialItem.clickActionPayload
                    savedClickPayload = initialItem.clickActionPayload
                }
                if (initialItem.longPressActionPayload != savedLongPressPayload) {
                    longPressPayload = initialItem.longPressActionPayload
                    savedLongPressPayload = initialItem.longPressActionPayload
                }
            }
        }
    }

    val isDirty = loaded && (
        clickPayload != savedClickPayload ||
            longPressPayload != savedLongPressPayload ||
            clickMode != savedClickMode ||
            longPressMode != savedLongPressMode
        )

    fun saveAndExit() {
        val targetItem = initialItem ?: return onBack()
        val updatedItem = targetItem.copy(
            clickActionPayload = clickPayload,
            longPressActionPayload = longPressPayload,
            clickLaunchMode = clickMode,
            longPressLaunchMode = longPressMode,
        )
        onSaveItem(updatedItem)
        Toast.makeText(context, resources.getString(R.string.widget_item_saved_toast), Toast.LENGTH_SHORT).show()
        onBack()
    }

    fun requestExit() {
        if (isDirty) showExitDialog = true else onBack()
    }

    BackHandler { requestExit() }

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.widget_item_title),
        onBack = ::requestExit,
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            WidgetPanelGlassBottomBar(
                leftText = stringResource(R.string.cancel),
                leftIcon = Icons.Default.Close,
                rightText = stringResource(R.string.save),
                onPreview = onBack,
                onDone = ::saveAndExit,
            )
        },
    ) {
        if (initialItem == null) {
            item(key = "missing-item") {
                CardSegment(isFirst = true, isLast = true) {
                    Text(
                        text = stringResource(R.string.widget_item_not_found),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            return@SettingsLazyScreenScaffold
        }

        val clickDisplay = resolveSlotDisplay(context, resources, initialItem, clickPayload, isClickSlot = true)
        val longPressDisplay = resolveSlotDisplay(context, resources, initialItem, longPressPayload, isClickSlot = false)
        val effectiveClickPayload = effectiveSlotPayload(initialItem, clickPayload, isClickSlot = true)

        item(key = "click-slot-card") {
            ActionSlotCard(
                sectionTitle = stringResource(R.string.widget_item_click_action),
                display = clickDisplay,
                emptyHint = stringResource(R.string.widget_item_click_empty_hint),
                windowMode = clickMode,
                onPickAction = { onPickAction(false) },
                onWindowModeChange = { clickMode = it },
            )
        }

        item(key = "sync-bar-spacer") { Spacer(modifier = Modifier.height(12.dp)) }
        item(key = "sync-bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SyncActionTile(
                    icon = Icons.Rounded.ArrowDownward,
                    label = stringResource(R.string.widget_item_sync_down),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        longPressPayload = effectiveClickPayload
                        longPressMode = clickMode
                        Toast.makeText(context, resources.getString(R.string.widget_item_synced_long), Toast.LENGTH_SHORT).show()
                    },
                )
                SyncActionTile(
                    icon = Icons.Rounded.SwapVert,
                    label = stringResource(R.string.widget_item_swap),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val nextClickPayload = longPressPayload
                        val nextLongPayload = effectiveClickPayload
                        val nextClickMode = longPressMode
                        val nextLongMode = clickMode
                        clickPayload = nextClickPayload
                        longPressPayload = nextLongPayload
                        clickMode = nextClickMode
                        longPressMode = nextLongMode
                        Toast.makeText(context, resources.getString(R.string.widget_item_swapped), Toast.LENGTH_SHORT).show()
                    },
                )
                SyncActionTile(
                    icon = Icons.Rounded.ArrowUpward,
                    label = stringResource(R.string.widget_item_sync_up),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        clickPayload = longPressPayload
                        clickMode = longPressMode
                        Toast.makeText(context, resources.getString(R.string.widget_item_synced_click), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
        item(key = "sync-hint") {
            Text(
                text = stringResource(R.string.widget_item_sync_hint),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        item(key = "long-slot-card") {
            ActionSlotCard(
                sectionTitle = stringResource(R.string.widget_item_long_action),
                display = longPressDisplay,
                emptyHint = stringResource(R.string.widget_item_long_empty_hint),
                windowMode = longPressMode,
                onPickAction = { onPickAction(true) },
                onWindowModeChange = { longPressMode = it },
            )
        }
        item(key = "bottom-safe-spacer") { Spacer(modifier = Modifier.height(84.dp)) }
    }

    MiuixAdaptiveDialog(
        show = showExitDialog,
        title = stringResource(R.string.widget_item_exit_title),
        summary = stringResource(R.string.widget_item_exit_message),
        onDismissRequest = { showExitDialog = false },
    ) {
        MiuixDialogActionsRow(
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.widget_item_exit_discard),
                    destructive = true,
                    onClick = {
                        showExitDialog = false
                        onBack()
                    },
                ),
                MiuixDialogAction(
                    text = stringResource(R.string.widget_item_exit_save),
                    primary = true,
                    onClick = {
                        showExitDialog = false
                        saveAndExit()
                    },
                ),
            ),
        )
    }
}

private fun parseActionPayloadCompat(raw: String): GestureAction? {
    if (raw.isBlank()) return null
    QuickLauncherItemCodec.parseActionPayload(raw)?.let { return it }
    return raw.toIntOrNull()?.let { id ->
        runCatching { GestureAction.from(GestureActionType.fromId(id), "") }.getOrNull()
    }
}

private fun effectiveSlotPayload(
    item: WidgetPanelItem,
    rawPayload: String,
    isClickSlot: Boolean,
): String {
    if (rawPayload.isNotBlank()) return rawPayload
    if (isClickSlot && item.itemType == ITEM_TYPE_APP && item.packageName.isNotBlank()) {
        return QuickLauncherItemCodec.encodeActionPayload(
            GestureAction.LaunchApp(
                packageName = item.packageName,
                cloneUserId = item.cloneUserId,
            ),
        )
    }
    if (isClickSlot && item.itemType == ITEM_TYPE_ACTION && item.intentUri.isNotBlank()) {
        parseActionPayloadCompat(item.intentUri)?.let {
            return QuickLauncherItemCodec.encodeActionPayload(it)
        }
        return item.intentUri
    }
    return ""
}

private fun resolveSlotDisplay(
    context: android.content.Context,
    resources: Resources,
    item: WidgetPanelItem,
    rawPayload: String,
    isClickSlot: Boolean,
): ResolvedSlotDisplay {
    if (rawPayload.isNotBlank()) {
        val action = parseActionPayloadCompat(rawPayload)
        if (action is GestureAction.LaunchApp) {
            val label = runCatching {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(action.packageName, 0)
                pm.getApplicationLabel(appInfo).toString()
            }.getOrDefault(action.packageName)
            val isSameDefaultClone = action.cloneUserId > 0 ||
                (isClickSlot && item.cloneUserId > 0 && item.packageName == action.packageName)
            return ResolvedSlotDisplay(
                title = label,
                typeLabel = resources.getString(R.string.widget_item_type_app),
                appPackage = action.packageName,
                action = action,
                showCloneBadge = isSameDefaultClone,
                symbolName = "Apps",
                isEmpty = false,
            )
        }
        if (action != null) {
            val title = if (isClickSlot && item.itemType == ITEM_TYPE_ACTION && item.label.isNotBlank() &&
                parseActionPayloadCompat(item.intentUri)?.type == action.type
            ) {
                item.label
            } else {
                action.type.name
            }
            return ResolvedSlotDisplay(
                title = title,
                typeLabel = resources.getString(R.string.widget_item_type_builtin),
                appPackage = null,
                action = action,
                showCloneBadge = false,
                symbolName = "Bolt",
                isEmpty = false,
            )
        }
    }
    if (isClickSlot && item.itemType == ITEM_TYPE_APP && item.packageName.isNotBlank()) {
        return ResolvedSlotDisplay(
            title = item.label.ifBlank { item.packageName },
            typeLabel = resources.getString(R.string.widget_item_type_app),
            appPackage = item.packageName,
            action = null,
            showCloneBadge = item.cloneUserId > 0,
            symbolName = "Apps",
            isEmpty = false,
        )
    }
    if (isClickSlot && item.itemType == ITEM_TYPE_ACTION) {
        val defaultAction = parseActionPayloadCompat(item.intentUri)
        if (defaultAction != null) {
            return ResolvedSlotDisplay(
                title = item.label.ifBlank { defaultAction.type.name },
                typeLabel = resources.getString(R.string.widget_item_type_builtin),
                appPackage = null,
                action = defaultAction,
                showCloneBadge = false,
                symbolName = "Bolt",
                isEmpty = false,
            )
        }
    }
    if (isClickSlot && item.label.isNotBlank()) {
        return ResolvedSlotDisplay(
            title = item.label,
            typeLabel = resources.getString(R.string.widget_item_type_default),
            appPackage = item.packageName.ifBlank { null },
            action = null,
            showCloneBadge = item.cloneUserId > 0,
            symbolName = "Apps",
            isEmpty = false,
        )
    }
    return ResolvedSlotDisplay(
        title = resources.getString(R.string.widget_item_type_none),
        typeLabel = resources.getString(R.string.widget_item_type_unset),
        appPackage = null,
        action = null,
        showCloneBadge = false,
        symbolName = "Block",
        isEmpty = true,
    )
}

@Composable
private fun ActionSlotCard(
    sectionTitle: String,
    display: ResolvedSlotDisplay,
    emptyHint: String,
    windowMode: Int,
    onPickAction: () -> Unit,
    onWindowModeChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    val slotIconBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = display.appPackage,
        key2 = display.action,
        key3 = display.showCloneBadge,
    ) {
        value = withContext(Dispatchers.IO) {
            val pkg = display.appPackage
            if (!pkg.isNullOrBlank()) {
                runCatching {
                    val raw = context.packageManager.getApplicationIcon(pkg)
                        .toBitmap(128, 128, Bitmap.Config.ARGB_8888)
                    val target = if (display.showCloneBadge) {
                        val copy = raw.copy(Bitmap.Config.ARGB_8888, true)
                        val canvas = Canvas(copy)
                        CloneBadge.draw(
                            canvas = canvas,
                            centerX = copy.width / 2f,
                            centerY = copy.height / 2f,
                            iconSize = minOf(copy.width, copy.height).toFloat(),
                            circular = false,
                        )
                        copy
                    } else {
                        raw
                    }
                    target.asImageBitmap()
                }.getOrNull()
            } else if (display.action != null) {
                runCatching {
                    GestureActionIconBitmap.get(
                        action = display.action,
                        sizePx = 128,
                        tintArgb = AndroidColor.WHITE,
                        outlined = true,
                        withPlate = true,
                        plateShape = GestureActionPlateShape.ROUNDED_RECT,
                    ).asImageBitmap()
                }.getOrNull()
            } else {
                null
            }
        }
    }

    CardSegment(isFirst = true, isLast = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = sectionTitle,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickAction),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.size(52.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bitmap = slotIconBitmap
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = display.title,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            SymbolsIcon(display.symbolName, contentDescription = display.title)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.widget_item_change_action),
                            tint = Color.White,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = display.title,
                        color = if (display.isEmpty) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = display.typeLabel,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.widget_item_window_mode),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                )
                SegmentedControl(
                    items = WINDOW_MODE_VALUES,
                    selected = windowMode,
                    labels = WINDOW_MODE_LABEL_RES.map { stringResource(it) },
                    onSelect = onWindowModeChange,
                )
            }
            Text(
                text = emptyHint,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun SyncActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MiuixTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
