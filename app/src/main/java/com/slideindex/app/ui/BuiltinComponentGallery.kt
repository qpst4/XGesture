package com.slideindex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CustomWidgetConfig
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixGlassBackNavigationIcon
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.BuiltinComponentSpec
import com.slideindex.app.widget.component.ClipboardCard
import com.slideindex.app.widget.component.CustomWidgetComponentCard
import com.slideindex.app.widget.component.HotNewsCard
import com.slideindex.app.widget.component.openHotNewsItem
import com.slideindex.app.widget.component.NotificationCenterCard
import com.slideindex.app.widget.component.RunningStatusCard
import com.slideindex.app.widget.component.aitranslate.AiTranslationCard
import com.slideindex.app.widget.component.imagesearch.ImageSearchCard
import com.slideindex.app.widget.component.launcher.AppLauncherCard
import com.slideindex.app.widget.component.resolveCustomWidgetConfig
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 统一渲染内置自定义微件组件：
 * - [isPreview] = true 时用于列表/网格缩略预览（禁用内部交互，避免后台轮询或误触）；
 * - [isPreview] = false 时用于详情页真实可交互展示，功能与悬浮窗/小组件面板完全一致。
 */
@Composable
fun BuiltinComponentLiveContent(
    componentType: String,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    onPreviewClick: (() -> Unit)? = null,
    onDismissHost: () -> Unit = {},
    onOpenFloat: () -> Unit = {},
) {
    val context = LocalContext.current
    Box(modifier = modifier) {
        when (componentType) {
            BuiltinComponentCatalog.TYPE_APP_LAUNCHER -> AppLauncherCard(
                onDismissHost = onDismissHost,
                modifier = Modifier.fillMaxSize(),
            )
            BuiltinComponentCatalog.TYPE_NOTIFICATION_CENTER -> NotificationCenterCard(
                componentType = componentType,
                modifier = Modifier.fillMaxSize(),
                onOpenFloat = onOpenFloat,
            )
            BuiltinComponentCatalog.TYPE_CLIPBOARD -> ClipboardCard(
                modifier = Modifier.fillMaxSize(),
            )
            BuiltinComponentCatalog.TYPE_RUNNING_STATUS -> RunningStatusCard(
                onDismissHost = onDismissHost,
                isPreview = isPreview,
            )
            BuiltinComponentCatalog.TYPE_IMAGE_SEARCH -> ImageSearchCard(
                modifier = Modifier.fillMaxSize(),
            )
            BuiltinComponentCatalog.TYPE_AI_TRANSLATION -> AiTranslationCard(
                modifier = Modifier.fillMaxSize(),
                isEditMode = isPreview,
            )
            BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE ->
                com.slideindex.app.widget.component.collage.PhotoCollageCard(
                    modifier = Modifier.fillMaxSize(),
                    isPreview = isPreview,
                )
            BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME ->
                com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumeCard(
                    modifier = Modifier.fillMaxSize(),
                    isPreview = isPreview,
                )
            BuiltinComponentCatalog.TYPE_CARRIER_USAGE ->
                com.slideindex.app.widget.component.carrier.CarrierUsageCard(
                    modifier = Modifier.fillMaxSize(),
                    isPreview = isPreview,
                )
            else -> if (BuiltinComponentCatalog.isCustomComponentType(componentType)) {
                val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks
                    .settingsSnapshot?.invoke(context) ?: AppSettings()
                CustomWidgetComponentCard(
                    config = resolveCustomWidgetConfig(componentType, settings),
                    settings = settings,
                    modifier = Modifier.fillMaxSize(),
                    interactive = !isPreview,
                )
            } else {
                HotNewsCard(
                    componentType = componentType,
                    modifier = Modifier.fillMaxSize(),
                    onOpenItem = { item ->
                        if (!isPreview) openHotNewsItem(context, item)
                    },
                    onOpenFloat = onOpenFloat,
                )
            }
        }
        if (isPreview) {
            // 仅拦截点击给外层卡片，不消费滑动手势，确保列表上下/左右滚动畅通无阻。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onPreviewClick?.invoke() },
                    ),
            )
        }
    }
}

/**
 * 实时微件缩略预览：走 [BuiltinComponentDesignCanvas]（设计尺寸布局 + 等比缩放），
 * 与悬浮窗观感一致，不会因为容器比例不同把内容裁掉。
 */
@Composable
fun BuiltinComponentScaledPreview(
    componentType: String,
    modifier: Modifier = Modifier,
    onPreviewClick: (() -> Unit)? = null,
) {
    BuiltinComponentDesignCanvas(
        componentType = componentType,
        modifier = modifier,
        isPreview = true,
        onPreviewClick = onPreviewClick,
    )
}

/**
 * 横向预览小卡片（用于「小组件添加页」置顶的内置微件分组 `LazyRow`）。
 */
@Composable
fun BuiltinComponentPreviewTile(
    spec: BuiltinComponentSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(spec.titleRes)
    val (spanX, spanY) = BuiltinComponentCatalog.defaultSpan(spec.type)
    Surface(
        modifier = modifier
            .width(160.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // 预览卡与悬浮窗同比例（310×420），不再用固定高度把内容压扁。
                    .aspectRatio(BuiltinComponentCatalog.previewAspect(spec.type))
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                BuiltinComponentScaledPreview(
                    componentType = spec.type,
                    modifier = Modifier.fillMaxSize(),
                    onPreviewClick = onClick,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Text(
                text = stringResource(R.string.builtin_component_grid_size, spanX, spanY),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 两列网格卡片（用于「微件组件」画廊页与小组件添加页内置微件详情页）。
 */
@Composable
fun BuiltinComponentGridCard(
    spec: BuiltinComponentSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(spec.titleRes)
    val (spanX, spanY) = BuiltinComponentCatalog.defaultSpan(spec.type)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // 预览卡与悬浮窗同比例（310×420），不再用固定高度把内容压扁。
                    .aspectRatio(BuiltinComponentCatalog.previewAspect(spec.type))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BuiltinComponentScaledPreview(
                    componentType = spec.type,
                    modifier = Modifier.fillMaxSize(),
                    onPreviewClick = onClick,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.builtin_component_grid_size, spanX, spanY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 用户自建自定义微件的横向预览小卡片（用于「小组件添加页」）。
 */
@Composable
fun CustomWidgetPreviewTile(
    config: CustomWidgetConfig,
    settings: AppSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val componentType = remember(config.id) { BuiltinComponentCatalog.customComponentType(config.id) }
    Surface(
        modifier = modifier
            .width(160.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(BuiltinComponentCatalog.previewAspect(config.columns, config.rows))
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                CustomWidgetComponentCard(
                    config = config,
                    settings = settings,
                    modifier = Modifier.fillMaxSize(),
                    interactive = false,
                    scrollable = false,
                    onPreviewClick = onClick,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = config.name.ifBlank { stringResource(R.string.builtin_component_custom_widget_title) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Text(
                text = stringResource(R.string.builtin_component_grid_size, config.columns, config.rows),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 用户自建自定义微件的两列网格卡片。
 */
@Composable
fun CustomWidgetGridCard(
    config: CustomWidgetConfig,
    settings: AppSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(BuiltinComponentCatalog.previewAspect(config.columns, config.rows))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                CustomWidgetComponentCard(
                    config = config,
                    settings = settings,
                    modifier = Modifier.fillMaxSize(),
                    interactive = false,
                    scrollable = false,
                    onPreviewClick = onClick,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = config.name.ifBlank { stringResource(R.string.builtin_component_custom_widget_title) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.builtin_component_grid_size, config.columns, config.rows),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 可复用的两列微件组件网格。
 */
@Composable
fun BuiltinComponentGalleryGrid(
    onSelectComponent: (BuiltinComponentSpec) -> Unit,
    modifier: Modifier = Modifier,
    sectionHeader: String? = null,
    customWidgets: List<CustomWidgetConfig> = emptyList(),
    settings: AppSettings = AppSettings(),
    onSelectCustomWidget: ((CustomWidgetConfig) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (customWidgets.isNotEmpty() && onSelectCustomWidget != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "custom_section_header") {
                Text(
                    text = stringResource(R.string.custom_widget_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            items(
                items = customWidgets,
                key = { "custom_${it.id}" },
            ) { config ->
                CustomWidgetGridCard(
                    config = config,
                    settings = settings,
                    onClick = { onSelectCustomWidget(config) },
                )
            }
        }
        if (!sectionHeader.isNullOrBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "builtin_section_header") {
                Text(
                    text = sectionHeader,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        items(
            items = BuiltinComponentCatalog.ALL,
            key = { it.type },
        ) { spec ->
            BuiltinComponentGridCard(
                spec = spec,
                onClick = { onSelectComponent(spec) },
            )
        }
    }
}

/**
 * 库 →「微件组件」画廊页（库 hub 下的正常子页，顶栏带返回箭头，右下角 `+` 新建自定义组件）。
 */
@Composable
fun BuiltinComponentGalleryTabScreen(
    title: String,
    bottomContentPadding: Dp = 0.dp,
    customWidgets: List<CustomWidgetConfig> = emptyList(),
    settings: AppSettings = AppSettings(),
    onSelectComponent: (String) -> Unit,
    onSelectCustomWidget: ((CustomWidgetConfig) -> Unit)? = null,
    onCreateCustomWidget: ((name: String, columns: Int, rows: Int) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val headerText = stringResource(R.string.builtin_component_section_title)
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    val defaultColumns = (settings.widgetPanelPages.firstOrNull()?.columnCount
        ?: CustomWidgetConfig.DEFAULT_COLUMNS)
        .coerceIn(CustomWidgetConfig.MIN_COLUMNS, CustomWidgetConfig.MAX_COLUMNS)
    var draftColumns by remember(defaultColumns) { mutableIntStateOf(defaultColumns) }
    var draftRows by remember { mutableIntStateOf(CustomWidgetConfig.DEFAULT_ROWS) }
    val showFab = onCreateCustomWidget != null
    val defaultName = stringResource(R.string.custom_widget_default_name, customWidgets.size + 1)

    MiuixListScaffold(
        title = title,
        modifier = Modifier.fillMaxSize(),
        navigationIcon = onBack?.let { back -> { MiuixGlassBackNavigationIcon(back) } },
        floatingActionButton = {
            if (showFab) {
                GlassFloatingActionButton(
                    onClick = {
                        draftName = defaultName
                        draftColumns = defaultColumns
                        draftRows = CustomWidgetConfig.DEFAULT_ROWS
                        showCreateDialog = true
                    },
                    backdrop = LocalMiuixScreenBackdrop.current,
                    shape = remember { GlassShape(16.dp) },
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.custom_widget_create_title),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
        fabInset = if (showFab) MiuixSettingsFabInset else 0.dp,
    ) {
        LazySettingsItem(key = "builtin-gallery-grid", fillParentMaxSize = true) {
            BuiltinComponentGalleryGrid(
                sectionHeader = headerText,
                customWidgets = customWidgets,
                settings = settings,
                onSelectCustomWidget = onSelectCustomWidget,
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding + if (showFab) 88.dp else 24.dp,
                ),
                onSelectComponent = { spec -> onSelectComponent(spec.type) },
            )
        }
    }

    MiuixFormDialog(
        show = showCreateDialog && onCreateCustomWidget != null,
        onDismissRequest = { showCreateDialog = false },
        title = stringResource(R.string.custom_widget_create_title),
        confirmText = stringResource(R.string.custom_widget_create_confirm),
        confirmEnabled = draftName.trim().isNotEmpty(),
        onConfirm = {
            val cleanName = draftName.trim()
            if (cleanName.isNotEmpty()) {
                onCreateCustomWidget?.invoke(cleanName, draftColumns, draftRows)
                showCreateDialog = false
            }
        },
    ) {
        MiuixLabeledTextField(
            value = draftName,
            onValueChange = { draftName = it },
            label = stringResource(R.string.custom_widget_name_label),
        )
        MiuixSliderRow(
            title = stringResource(R.string.custom_widget_columns_label),
            value = draftColumns.toFloat(),
            valueRange = CustomWidgetConfig.MIN_COLUMNS.toFloat()..CustomWidgetConfig.MAX_COLUMNS.toFloat(),
            steps = CustomWidgetConfig.MAX_COLUMNS - CustomWidgetConfig.MIN_COLUMNS - 1,
            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
            formatLabel = { v -> v.roundToInt().toString() },
            onValueChange = { v ->
                draftColumns = v.roundToInt().coerceIn(
                    CustomWidgetConfig.MIN_COLUMNS,
                    CustomWidgetConfig.MAX_COLUMNS,
                )
            },
        )
        MiuixSliderRow(
            title = stringResource(R.string.custom_widget_rows_label),
            value = draftRows.toFloat(),
            valueRange = CustomWidgetConfig.MIN_ROWS.toFloat()..CustomWidgetConfig.MAX_ROWS.toFloat(),
            steps = CustomWidgetConfig.MAX_ROWS - CustomWidgetConfig.MIN_ROWS - 1,
            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
            formatLabel = { v -> v.roundToInt().toString() },
            onValueChange = { v ->
                draftRows = v.roundToInt().coerceIn(
                    CustomWidgetConfig.MIN_ROWS,
                    CustomWidgetConfig.MAX_ROWS,
                )
            },
        )
    }
}
