package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.slideindex.app.R
import com.slideindex.app.external.AppLinks
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.service.WidgetConfigureTrampolineActivity
import com.slideindex.app.service.WidgetPickerTrampoline
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CustomWidgetCodec
import com.slideindex.app.settings.CustomWidgetConfig
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.widget.WidgetCanvasLayout
import com.slideindex.app.widget.CustomWidgetReferenceGraph
import com.slideindex.app.widget.WidgetPanelMutator
import com.slideindex.app.widget.WidgetPopupHost
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.CustomWidgetComponentFloatOverlayWindow
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private data class PendingResize(
    val columns: Int,
    val rows: Int,
    val droppedCount: Int,
)

/**
 * 自定义微件组件编辑器（对齐一墨点阵画布 + 底部抽屉交互）：
 * - 上半区：真实 [WidgetCanvasLayout]（`editMode = true` 展示点阵网格，支持拖放/调大小/删改）+ 右下角 `+`；
 * - 底部抽屉：折叠态展示深度链接，展开态可改名、调列数/行数；
 * - 底部操作栏：「预览效果」+「保存并退出」。
 */
@Composable
fun CustomWidgetEditorScreen(
    config: CustomWidgetConfig?,
    settings: AppSettings,
    onUpdateConfig: ((CustomWidgetConfig) -> CustomWidgetConfig) -> Unit,
    onDeleteComponent: () -> Unit,
    onPickAction: () -> Unit,
    onEditItem: (com.slideindex.app.widget.WidgetPanelItem) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboardManager.current
    val latestConfig by rememberUpdatedState(config)
    val latestUpdateConfig by rememberUpdatedState(onUpdateConfig)

    var settingsExpanded by remember(config?.id) { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(config?.name) { mutableStateOf(config?.name.orEmpty()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingResize by remember { mutableStateOf<PendingResize?>(null) }
    var gridScrollEnabled by remember { mutableStateOf(true) }

    val deeplink = remember(config?.id) {
        val id = config?.id.orEmpty()
        AppLinks.actionUriString(
            GestureActionType.FLOAT_COMPONENT.name,
            BuiltinComponentCatalog.customComponentType(id),
        )
    }

    fun copyDeeplink() {
        clipboard.setText(AnnotatedString(deeplink))
        Toast.makeText(
            context,
            resources.getString(R.string.action_center_deeplink_copied),
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun launchWidgetPicker() {
        val current = latestConfig ?: return
        val currentPage = current.toWidgetPanelPage()
        // 允许按需扩展到最大行数，避免高小组件因当前格子数不够被静默丢弃。
        fun expandablePages(): List<com.slideindex.app.widget.WidgetPanelPage> {
            val base = latestConfig?.toWidgetPanelPage() ?: currentPage
            return listOf(base.copy(rowCount = CustomWidgetConfig.MAX_ROWS))
        }
        WidgetPickerTrampoline.launch(
            context = context,
            pageIndex = 0,
            pagesProvider = ::expandablePages,
            persistToWidgetPanel = false,
            onAdded = { appWidgetId ->
                val updated = WidgetPanelMutator.addWidgetToPage(
                    context = context,
                    pages = expandablePages(),
                    pageIndex = 0,
                    appWidgetId = appWidgetId,
                )?.firstOrNull()
                if (updated != null) {
                    latestUpdateConfig { it.withWidgetPanelPage(updated) }
                }
            },
            onAppAdded = { packageName, className, label, cloneUserId ->
                val updated = WidgetPanelMutator.addAppToPage(
                    context = context,
                    pages = expandablePages(),
                    pageIndex = 0,
                    packageName = packageName,
                    className = className,
                    label = label,
                    cloneUserId = cloneUserId,
                )?.firstOrNull()
                if (updated != null) {
                    latestUpdateConfig { it.withWidgetPanelPage(updated) }
                }
            },
            onShortcutAdded = { packageName, shortcutId, label, intentUri ->
                val updated = WidgetPanelMutator.addShortcutToPage(
                    context = context,
                    pages = expandablePages(),
                    pageIndex = 0,
                    packageName = packageName,
                    shortcutId = shortcutId,
                    label = label,
                    intentUri = intentUri,
                )?.firstOrNull()
                if (updated != null) {
                    latestUpdateConfig { it.withWidgetPanelPage(updated) }
                }
            },
            onActionAdded = { actionPayload, label ->
                val updated = WidgetPanelMutator.addActionToPage(
                    context = context,
                    pages = expandablePages(),
                    pageIndex = 0,
                    actionPayload = actionPayload,
                    label = label,
                )?.firstOrNull()
                if (updated != null) {
                    latestUpdateConfig { it.withWidgetPanelPage(updated) }
                }
            },
            onPagesChanged = { updatedPages ->
                val updated = updatedPages.firstOrNull() ?: return@launch
                val source = latestConfig ?: return@launch
                val candidate = source.withWidgetPanelPage(updated)
                // 添加的组件可能指向当前微件自己，或沿其他自定义微件绕回自己。
                // 这类数据一旦保存，下次渲染会无限嵌套 ComposeView（ANR）。
                val stored = CustomWidgetCodec.decode(settings.customWidgetsJson).toMutableList()
                val currentIndex = stored.indexOfFirst { it.id == candidate.id }
                if (currentIndex >= 0) {
                    stored[currentIndex] = candidate
                } else {
                    stored.add(candidate)
                }
                if (CustomWidgetReferenceGraph.hasCycleFrom(stored, candidate.id)) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.custom_widget_cycle_detected),
                        Toast.LENGTH_LONG,
                    ).show()
                    return@launch
                }
                latestUpdateConfig { it.withWidgetPanelPage(updated) }
            },
        )
    }

    val applyResize: (Int, Int) -> Unit = { newCols, newRows ->
        val current = config
        if (current != null) {
            val dropped = CustomWidgetCodec.outOfBoundsCount(current, newCols, newRows)
            if (dropped > 0) {
                pendingResize = PendingResize(newCols, newRows, dropped)
            } else {
                onUpdateConfig { CustomWidgetCodec.resize(it, newCols, newRows) }
            }
        }
    }

    SettingsScreenScaffold(
        title = config?.name?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.builtin_component_custom_widget_title),
        onBack = onBack,
        actions = {
            if (config != null) {
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.custom_widget_delete),
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }
        },
        scrollContent = false,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazySettingsItem(key = "custom-widget-editor-root", fillParentMaxSize = true) {
            if (config == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CardSegment(isFirst = true, isLast = true) {
                        BasicComponent(
                            title = stringResource(R.string.custom_widget_not_found),
                            summary = stringResource(R.string.custom_widget_component_empty),
                        )
                    }
                }
                return@LazySettingsItem
            }

            val page = remember(config) { config.toWidgetPanelPage() }
            val gridScrollState = rememberScrollState()

            Column(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val totalHeight = maxHeight
                    val collapsedDrawerHeight = 128.dp
                    val expandedDrawerHeight = (totalHeight - 8.dp).coerceAtLeast(collapsedDrawerHeight)
                    val drawerHeight by animateDpAsState(
                        targetValue = if (settingsExpanded) expandedDrawerHeight else collapsedDrawerHeight,
                        animationSpec = spring(stiffness = 420f, dampingRatio = 0.86f),
                        label = "customWidgetDrawerHeight",
                    )
                    val previewAreaHeight = (totalHeight - collapsedDrawerHeight).coerceAtLeast(0.dp)

                    // 上半区：真实点阵小组件画布 + 右下角 `+` 按钮
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewAreaHeight)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val isDarkCanvas = isSystemInDarkTheme()
                        val canvasBgColor = if (isDarkCanvas) {
                            Color(0xFF2C2C2E)
                        } else {
                            Color(0xFFC9C9C9)
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(gridScrollState, enabled = gridScrollEnabled),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .wrapContentWidth()
                                        .wrapContentHeight()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(canvasBgColor),
                                ) {
                                    AndroidView(
                                        modifier = Modifier
                                            .wrapContentWidth()
                                            .wrapContentHeight()
                                            .nestedScroll(rememberNestedScrollInteropConnection()),
                                    factory = { ctx ->
                                        WidgetPopupHost.startListening(ctx)
                                        WidgetCanvasLayout(ctx).apply {
                                            val pad = (6f * ctx.resources.displayMetrics.density).roundToInt()
                                            setPadding(pad, pad, pad, pad)
                                            isolateHostViews = true
                                            onPageCommitted = { committedPage ->
                                                latestUpdateConfig { it.withWidgetPanelPage(committedPage) }
                                            }
                                            onItemRemoved = { widgetId ->
                                                val current = latestConfig?.toWidgetPanelPage() ?: page
                                                val updated = WidgetPanelMutator.removeWidgetFromPage(
                                                    ctx,
                                                    listOf(current),
                                                    0,
                                                    widgetId,
                                                )?.firstOrNull()
                                                if (updated != null) {
                                                    latestUpdateConfig { it.withWidgetPanelPage(updated) }
                                                }
                                            }
                                            onConfigureWidget = { widgetId ->
                                                val intent = WidgetConfigureTrampolineActivity.createIntent(ctx, widgetId)
                                                runCatching { ctx.startActivity(intent) }
                                            }
                                            onItemEditRequested = { editedItem ->
                                                onEditItem(editedItem)
                                            }
                                            onAddWidgetRequested = { showAddMenu = true }
                                            onInteractionActiveChange = { active -> gridScrollEnabled = !active }
                                            appLabelsVisible = config.showAppLabels
                                            bindIfNeeded(page, ctx)
                                            editMode = true
                                        }
                                    },
                                    update = { view ->
                                        view.isolateHostViews = true
                                        view.onPageCommitted = { committedPage ->
                                            latestUpdateConfig { it.withWidgetPanelPage(committedPage) }
                                        }
                                        view.onItemRemoved = { widgetId ->
                                            val current = latestConfig?.toWidgetPanelPage() ?: page
                                            val updated = WidgetPanelMutator.removeWidgetFromPage(
                                                view.context,
                                                listOf(current),
                                                0,
                                                widgetId,
                                            )?.firstOrNull()
                                            if (updated != null) {
                                                latestUpdateConfig { it.withWidgetPanelPage(updated) }
                                            }
                                        }
                                        view.onConfigureWidget = { widgetId ->
                                            val intent = WidgetConfigureTrampolineActivity.createIntent(
                                                view.context,
                                                widgetId,
                                            )
                                            runCatching { view.context.startActivity(intent) }
                                        }
                                        view.onItemEditRequested = { editedItem ->
                                            onEditItem(editedItem)
                                        }
                                        view.onAddWidgetRequested = { showAddMenu = true }
                                        view.onInteractionActiveChange = { active -> gridScrollEnabled = !active }
                                        view.appLabelsVisible = config.showAppLabels
                                        view.bindIfNeeded(page, view.context)
                                        view.editMode = true
                                    },
                                    )
                                }
                            }

                            androidx.compose.material3.FloatingActionButton(
                                onClick = { showAddMenu = true },
                                containerColor = MiuixTheme.colorScheme.primary,
                                contentColor = MiuixTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = stringResource(R.string.custom_widget_add_item),
                                    tint = MiuixTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }

                    // 底部可上拉设置抽屉
                    var dragDelta by remember { mutableFloatStateOf(0f) }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(drawerHeight),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        shadowElevation = 10.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(settingsExpanded) {
                                        detectVerticalDragGestures(
                                            onDragStart = { dragDelta = 0f },
                                            onVerticalDrag = { _, dy -> dragDelta += dy },
                                            onDragEnd = {
                                                if (!settingsExpanded && dragDelta < -48f) {
                                                    settingsExpanded = true
                                                } else if (settingsExpanded && dragDelta > 48f) {
                                                    settingsExpanded = false
                                                }
                                                dragDelta = 0f
                                            },
                                        )
                                    }
                                    .clickable { settingsExpanded = !settingsExpanded }
                                    .padding(top = 10.dp, bottom = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                                        ),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(
                                        if (settingsExpanded) {
                                            R.string.builtin_component_collapse_settings
                                        } else {
                                            R.string.builtin_component_expand_settings
                                        },
                                    ),
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }

                            CustomWidgetDeeplinkRow(
                                deeplink = deeplink,
                                onCopy = ::copyDeeplink,
                            )

                            if (settingsExpanded) {
                                Spacer(modifier = Modifier.height(4.dp))
                                androidx.compose.foundation.lazy.LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                ) {
                                    groupedCardItems(
                                        keyPrefix = "custom-widget-drawer",
                                        items = listOf(
                                            settingsCardScopeItem("show_app_labels") {
                                                SettingSwitchRow(
                                                    title = stringResource(R.string.custom_widget_show_app_labels_title),
                                                    subtitle = stringResource(R.string.custom_widget_show_app_labels_desc),
                                                    checked = config.showAppLabels,
                                                    enabled = true,
                                                    onCheckedChange = { checked: Boolean ->
                                                        onUpdateConfig { it.copy(showAppLabels = checked) }
                                                    },
                                                )
                                            },
                                            settingsCardScopeItem("card_background") {
                                                SettingSwitchRow(
                                                    title = stringResource(R.string.custom_widget_card_background_title),
                                                    subtitle = stringResource(R.string.custom_widget_card_background_desc),
                                                    checked = config.showCardBackground,
                                                    enabled = true,
                                                    onCheckedChange = { checked: Boolean ->
                                                        onUpdateConfig { it.copy(showCardBackground = checked) }
                                                    },
                                                )
                                            },
                                            settingsCardScopeItem("name") {
                                                SettingNavigationRow(
                                                    icon = { label ->
                                                        Icon(Icons.Outlined.Edit, contentDescription = label)
                                                    },
                                                    title = stringResource(R.string.custom_widget_name_label),
                                                    subtitle = config.name,
                                                    onClick = {
                                                        renameDraft = config.name
                                                        showRenameDialog = true
                                                    },
                                                )
                                            },
                                            settingsCardScopeItem("columns") {
                                                MiuixSliderRow(
                                                    title = stringResource(R.string.custom_widget_columns_label),
                                                    value = config.columns.toFloat(),
                                                    valueRange = CustomWidgetConfig.MIN_COLUMNS.toFloat()..CustomWidgetConfig.MAX_COLUMNS.toFloat(),
                                                    steps = CustomWidgetConfig.MAX_COLUMNS - CustomWidgetConfig.MIN_COLUMNS - 1,
                                                    formatLabel = { v -> v.roundToInt().toString() },
                                                    onValueChange = { v ->
                                                        val next = v.roundToInt().coerceIn(
                                                            CustomWidgetConfig.MIN_COLUMNS,
                                                            CustomWidgetConfig.MAX_COLUMNS,
                                                        )
                                                        if (next != config.columns) applyResize(next, config.rows)
                                                    },
                                                )
                                            },
                                            settingsCardScopeItem("rows") {
                                                MiuixSliderRow(
                                                    title = stringResource(R.string.custom_widget_rows_label),
                                                    value = config.rows.toFloat(),
                                                    valueRange = CustomWidgetConfig.MIN_ROWS.toFloat()..CustomWidgetConfig.MAX_ROWS.toFloat(),
                                                    steps = CustomWidgetConfig.MAX_ROWS - CustomWidgetConfig.MIN_ROWS - 1,
                                                    formatLabel = { v -> v.roundToInt().toString() },
                                                    onValueChange = { v ->
                                                        val next = v.roundToInt().coerceIn(
                                                            CustomWidgetConfig.MIN_ROWS,
                                                            CustomWidgetConfig.MAX_ROWS,
                                                        )
                                                        if (next != config.rows) applyResize(config.columns, next)
                                                    },
                                                )
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // 底部固定操作栏：预览效果 + 保存并退出
                Surface(
                    color = MiuixTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            text = stringResource(R.string.builtin_component_preview_effect),
                            onClick = {
                                CustomWidgetComponentFloatOverlayWindow.show(
                                    context = context,
                                    componentType = BuiltinComponentCatalog.customComponentType(config.id),
                                    settings = settings,
                                )
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColors(),
                        )
                        TextButton(
                            text = stringResource(R.string.builtin_component_done),
                            onClick = onBack,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
    }

    // 「+」添加菜单：添加动作（内含应用/快捷方式/动作） / 添加小组件（系统小组件/内置组件）
    MiuixAdaptiveDialog(
        show = showAddMenu,
        onDismissRequest = { showAddMenu = false },
        title = stringResource(R.string.custom_widget_add_item),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiuixDialogActionsRow(
                actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(R.string.custom_widget_add_action),
                        primary = true,
                        onClick = {
                            showAddMenu = false
                            onPickAction()
                        },
                    ),
                ),
            )
            MiuixDialogActionsRow(
                actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(R.string.custom_widget_add_widget),
                        onClick = {
                            showAddMenu = false
                            launchWidgetPicker()
                        },
                    ),
                ),
            )
            MiuixDialogActionsRow(
                actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(android.R.string.cancel),
                        onClick = { showAddMenu = false },
                    ),
                ),
            )
        }
    }

    MiuixFormDialog(
        show = showRenameDialog,
        onDismissRequest = { showRenameDialog = false },
        title = stringResource(R.string.custom_widget_name_label),
        confirmText = stringResource(R.string.shell_panel_save),
        confirmEnabled = renameDraft.trim().isNotEmpty(),
        onConfirm = {
            val clean = renameDraft.trim()
            if (clean.isNotEmpty()) {
                onUpdateConfig { it.copy(name = clean) }
                showRenameDialog = false
            }
        },
    ) {
        MiuixLabeledTextField(
            value = renameDraft,
            onValueChange = { renameDraft = it },
            label = stringResource(R.string.custom_widget_name_label),
        )
    }

    MiuixConfirmDialog(
        show = pendingResize != null,
        onDismissRequest = { pendingResize = null },
        title = stringResource(R.string.custom_widget_resize_warn_title),
        message = pendingResize?.let {
            stringResource(R.string.custom_widget_resize_warn_message, it.droppedCount)
        }.orEmpty(),
        confirmText = stringResource(R.string.custom_widget_resize_confirm),
        onConfirm = {
            val resize = pendingResize ?: return@MiuixConfirmDialog
            onUpdateConfig { current ->
                CustomWidgetCodec.resize(current, resize.columns, resize.rows)
            }
            pendingResize = null
        },
    )

    MiuixAdaptiveDialog(
        show = showDeleteConfirm,
        onDismissRequest = { showDeleteConfirm = false },
        title = stringResource(R.string.custom_widget_delete),
        summary = stringResource(R.string.custom_widget_delete_confirm, config?.name.orEmpty()),
        actions = listOf(
            MiuixDialogAction(
                text = stringResource(android.R.string.cancel),
                onClick = { showDeleteConfirm = false },
            ),
            MiuixDialogAction(
                text = stringResource(R.string.shell_panel_delete),
                destructive = true,
                onClick = {
                    showDeleteConfirm = false
                    onDeleteComponent()
                },
            ),
        ),
    ) {}
}

@Composable
private fun CustomWidgetDeeplinkRow(
    deeplink: String,
    onCopy: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        outerHorizontalPadding = 12.dp,
        outerBottomPadding = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_center_deeplink),
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = deeplink,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.action_center_deeplink),
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}
