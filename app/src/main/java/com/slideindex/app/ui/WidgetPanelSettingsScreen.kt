package com.slideindex.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import com.slideindex.app.widget.WidgetPanelLayoutMetrics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.service.WidgetPickerTrampoline
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ExtensionHubSettings
import com.slideindex.app.widget.WidgetPanelDefaults
import com.slideindex.app.widget.WidgetPanelUi
import com.slideindex.app.widget.WidgetPanelGridLogic
import com.slideindex.app.widget.WidgetPanelMutator
import com.slideindex.app.widget.WidgetPanelPage
import com.slideindex.app.ui.miuix.CardSegment
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingsCardSegmentContent
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingExpandableSwitchRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.slideindex.app.ui.widgetpanel.WidgetPanelPageManagementSection
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.SETTINGS_SLIDER_PERCENT_KEY_POINTS_01
import com.slideindex.app.ui.settings.components.settingsCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.ui.viewmodel.WidgetPanelEditorViewModel
import com.slideindex.app.ui.viewmodel.WidgetPanelUiState

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
fun WidgetPanelSettingsScreen(
  viewModel: WidgetPanelEditorViewModel,
  onBack: () -> Unit,
  onWidthFractionChange: (Float) -> Unit = {},
  onPreviewWidget: () -> Unit = {},
  /** 从列表页点进来的面板 id：0 = 沿用上次选中（直接走页签入口的旧路径）。 */
  initialPageId: Long = 0L,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  androidx.compose.runtime.LaunchedEffect(initialPageId, uiState.pages) {
    if (initialPageId == 0L) return@LaunchedEffect
    val index = uiState.pages.indexOfFirst { it.id == initialPageId }
    if (index >= 0 && index != uiState.selectedPageIndex) {
      viewModel.selectPage(index)
    }
  }
  WidgetPanelSettingsContent(
    uiState = uiState,
    onBack = onBack,
    onSavePages = viewModel::setPages,
    onSelectPage = viewModel::selectPage,
    onBlurEnabledChange = viewModel::setBlurEnabled,
    onFollowGlobalMaterialChange = viewModel::setFollowGlobalMaterial,
    onDimPercentChange = viewModel::setDimPercent,
    onBlurRadiusChange = viewModel::setBlurRadius,
    onCloseOnClickModeChange = viewModel::setCloseOnClickMode,
    onShowLabelsChange = viewModel::setShowLabels,
    onGridInteractionActiveChange = viewModel::setGridInteractionActive,
    onPreviewWidget = onPreviewWidget,
    showPageManagement = initialPageId == 0L,
  )
}

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
fun WidgetPanelSettingsScreen(
  settings: AppSettings,
  onBack: () -> Unit,
  onSavePages: (List<WidgetPanelPage>) -> Unit,
  onBlurEnabledChange: (Boolean) -> Unit = {},
  onBlurRadiusChange: (Int) -> Unit = {},
  onFollowGlobalMaterialChange: (Boolean) -> Unit = {},
  onDimPercentChange: (Int) -> Unit = {},
  onCloseOnClickModeChange: (Int) -> Unit = {},
  onShowLabelsChange: (Boolean) -> Unit = {},
  onWidthFractionChange: (Float) -> Unit,
) {
  val pages = WidgetPanelDefaults.effectivePages(settings.widgetPanelPages)
    .map { WidgetPanelGridLogic.fitPageToGrid(it) }
  var selectedPageIndex by remember { mutableIntStateOf(0) }
  val safeIndex = selectedPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
  val uiState = WidgetPanelUiState(
    pages = pages,
    selectedPageIndex = safeIndex,
    blurEnabled = settings.widgetPanelBlurEnabled,
    blurRadiusDp = settings.widgetPanelBlurRadiusDp,
    dimPercent = settings.widgetPanelDimPercent,
    closeOnClickMode = settings.widgetPanelCloseOnClickMode,
  )
  WidgetPanelSettingsContent(
    uiState = uiState,
    onBack = onBack,
    onSavePages = onSavePages,
    onSelectPage = { selectedPageIndex = it },
    onBlurEnabledChange = onBlurEnabledChange,
    onBlurRadiusChange = onBlurRadiusChange,
    onCloseOnClickModeChange = onCloseOnClickModeChange,
    onShowLabelsChange = onShowLabelsChange,
    onGridInteractionActiveChange = {},
  )
}

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
fun WidgetPanelSettingsContent(
  uiState: WidgetPanelUiState,
  onBack: () -> Unit,
  onSavePages: (List<WidgetPanelPage>) -> Unit,
  onSelectPage: (Int) -> Unit,
  onBlurEnabledChange: (Boolean) -> Unit,
  onPreviewWidget: () -> Unit = {},
  onBlurRadiusChange: (Int) -> Unit = {},
  onFollowGlobalMaterialChange: (Boolean) -> Unit = {},
  onDimPercentChange: (Int) -> Unit = {},
  onCloseOnClickModeChange: (Int) -> Unit = {},
  onShowLabelsChange: (Boolean) -> Unit = {},
  onGridInteractionActiveChange: (Boolean) -> Unit = {},
  /** 从列表页进来时隐藏页签/新建/删除：那些已经在列表页做完。 */
  showPageManagement: Boolean = true,
) {
  val settingsDesc = stringResource(R.string.widget_panel_settings_desc)
  val showLabelsTitle = stringResource(R.string.widget_panel_show_labels)
  val showLabelsDesc = stringResource(R.string.widget_panel_show_labels_desc)
  val previewTitle = stringResource(R.string.widget_panel_preview_title)
  val previewDesc = stringResource(R.string.widget_panel_preview_desc)

  SettingsLazyScreenScaffold(
    title = stringResource(R.string.widget_panel_settings_title),
    onBack = onBack,
    modifier = Modifier.fillMaxSize(),
    userScrollEnabled = !uiState.isGridInteractionActive,
  ) {
    settingsLazyTipCard(
      key = "widget-panel-desc",
      text = settingsDesc,
    )
    // 编辑器进程渲染不了真身（AppWidgetHostView 只在 :overlay），所以预览做成一个显式入口：
    // 点它让 :overlay 把小组件面板浮出来。卡片本身不再挂任何预览按钮，避免抢拖拽/缩放手势。
    groupedCardItems(
      keyPrefix = "widget-panel-preview",
      items = listOf(
        settingsCardScopeItem("widget-panel-preview") {
          // 无前导图标：这枚图标与上一页入口行是同一个 Widgets 字形，放在页内不再承担区分作用。
          MiuixNavigationRow(
            title = previewTitle,
            summary = previewDesc,
            onClick = onPreviewWidget,
          )
        },
      ),
    )
    groupedCardItems(
      keyPrefix = "widget-panel-labels",
      items = listOf(
        settingsCardScopeItem("widget-panel-show-labels") {
          SettingSwitchRow(
            title = showLabelsTitle,
            subtitle = showLabelsDesc,
            checked = uiState.showLabels,
            enabled = true,
            onCheckedChange = onShowLabelsChange,
          )
        },
      ),
    )
    groupedCardItems(
      keyPrefix = "widget-panel-material",
      items = listOf(
        settingsCardScopeItem("widget-panel-follow-global") {
          // 关掉「跟随全局」后才需要自定义项：四行跟着开关展开/收起。
          SettingExpandableSwitchRow(
            title = stringResource(R.string.widget_panel_follow_global_title),
            subtitle = stringResource(R.string.widget_panel_follow_global_desc),
            checked = uiState.followGlobalMaterial,
            enabled = true,
            onCheckedChange = onFollowGlobalMaterialChange,
            expandWhenChecked = false,
            expandedContent = {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                SwitchPreference(
                  title = stringResource(R.string.widget_panel_blur_title),
                  summary = stringResource(R.string.widget_panel_blur_follow_desc),
                  checked = uiState.blurEnabled,
                  enabled = true,
                  onCheckedChange = onBlurEnabledChange,
                )
                SettingsSliderRow(
                  title = stringResource(R.string.widget_panel_blur_strength_title),
                  value = uiState.blurRadiusDp.toFloat(),
                  valueRange = AppSettings.WIDGET_PANEL_BLUR_RADIUS_MIN_DP.toFloat()..
                    AppSettings.WIDGET_PANEL_BLUR_RADIUS_MAX_DP.toFloat(),
                  steps = AppSettings.WIDGET_PANEL_BLUR_RADIUS_MAX_DP -
                    AppSettings.WIDGET_PANEL_BLUR_RADIUS_MIN_DP - 1,
                  enabled = uiState.blurEnabled,
                  label = stringResource(
                    R.string.widget_panel_blur_strength_value,
                    uiState.blurRadiusDp,
                  ),
                  onValueChange = { onBlurRadiusChange(it.roundToInt()) },
                )
                SettingsSliderRow(
                  title = stringResource(R.string.widget_panel_dim_title),
                  value = uiState.dimPercent.toFloat(),
                  valueRange = AppSettings.WIDGET_PANEL_DIM_MIN_PERCENT.toFloat()..
                    AppSettings.WIDGET_PANEL_DIM_MAX_PERCENT.toFloat(),
                  steps = AppSettings.WIDGET_PANEL_DIM_MAX_PERCENT -
                    AppSettings.WIDGET_PANEL_DIM_MIN_PERCENT - 1,
                  enabled = true,
                  label = stringResource(R.string.widget_panel_dim_value, uiState.dimPercent),
                  onValueChange = { onDimPercentChange(it.roundToInt()) },
                )
              }
            },
          )
        },
      ),
    )
    item(key = "widget-panel-pages") {
      Column(modifier = Modifier.fillMaxWidth()) {
        if (showPageManagement) {
          // 从列表页进来（initialPageId != 0）时不再显示页签/新建/删除：
          // 新建、排序、选择已经在列表页做完了，这里只编辑当前面板。
          WidgetPanelPageManagementSection(
            pages = uiState.pages,
            selectedIndex = uiState.selectedPageIndex,
            onPagesChange = onSavePages,
            onSelectedIndexChange = onSelectPage,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 520.dp),
          ) {
            key(uiState.currentPage.id) {
              WidgetPanelGridEditor(
                page = uiState.currentPage,
                pageIndex = uiState.selectedPageIndex,
                allPages = uiState.pages,
                widgetPanelBlurEnabled = uiState.blurEnabled,
                showLabels = uiState.showLabels,
                gridScrollEnabled = !uiState.isGridInteractionActive,
                onPagesChange = onSavePages,
                onGridInteractionActiveChange = onGridInteractionActiveChange,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WidgetPanelGridEditor(
  page: WidgetPanelPage,
  pageIndex: Int,
  allPages: List<WidgetPanelPage>,
  widgetPanelBlurEnabled: Boolean,
  showLabels: Boolean,
  gridScrollEnabled: Boolean,
  onPagesChange: (List<WidgetPanelPage>) -> Unit,
  onGridInteractionActiveChange: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val latestPages by rememberUpdatedState(allPages)

  fun updatePage(newPage: WidgetPanelPage) {
    onPagesChange(
      latestPages.toMutableList().also { it[pageIndex] = newPage },
    )
  }

  fun launchWidgetPicker() {
    WidgetPickerTrampoline.launch(
      context = context,
      pageIndex = pageIndex,
      pagesProvider = { latestPages },
      onAdded = { appWidgetId ->
        val updated = WidgetPanelMutator.addWidgetToPage(
          context,
          latestPages,
          pageIndex,
          appWidgetId,
        )
        if (updated != null) {
          onPagesChange(updated)
        }
      },
      onAppAdded = { packageName, className, label, cloneUserId ->
        val updated = WidgetPanelMutator.addAppToPage(
          context,
          latestPages,
          pageIndex,
          packageName,
          className,
          label,
          cloneUserId,
        )
        if (updated != null) {
          onPagesChange(updated)
        }
      },
      onShortcutAdded = { packageName, shortcutId, label, intentUri ->
        val updated = WidgetPanelMutator.addShortcutToPage(
          context,
          latestPages,
          pageIndex,
          packageName,
          shortcutId,
          label,
          intentUri,
        )
        if (updated != null) {
          onPagesChange(updated)
        }
      },
      onActionAdded = { actionPayload, label ->
        val updated = WidgetPanelMutator.addActionToPage(
          context,
          latestPages,
          pageIndex,
          actionPayload,
          label,
        )
        if (updated != null) {
          onPagesChange(updated)
        }
      },
    )
  }

  val pageSettingsCard = settingsCardItems(page) {
    SettingsSliderRow(
      title = stringResource(R.string.widget_panel_columns_title, page.columnCount),
      value = page.columnCount.toFloat(),
      valueRange = 2f..20f,
      steps = 17,
      enabled = true,
      label = page.columnCount.toString(),
      onValueChange = { count ->
        updatePage(
          WidgetPanelGridLogic.fitPageToGrid(
            latestPages[pageIndex].copy(columnCount = count.toInt()),
          ),
        )
      },
    )
    SettingsSliderRow(
      title = stringResource(R.string.widget_panel_visible_rows_title, page.visibleRowCount),
      value = page.visibleRowCount.toFloat(),
      valueRange = 1f..40f,
      steps = 38,
      enabled = true,
      label = page.visibleRowCount.toString(),
      onValueChange = { count ->
        updatePage(latestPages[pageIndex].copy(visibleRowCount = count.toInt()))
      },
    )
    SettingsSliderRow(
      title = stringResource(R.string.widget_panel_cell_width_title, page.cellWidthDp),
      value = page.cellWidthDp.toFloat(),
      valueRange = 30f..120f,
      steps = 90,
      enabled = true,
      label = "${page.cellWidthDp}dp",
      onValueChange = { width ->
        updatePage(latestPages[pageIndex].copy(cellWidthDp = width.toInt()))
      },
    )
    SettingsSliderRow(
      title = stringResource(R.string.widget_panel_margin_top_title, page.marginTopDp),
      value = page.marginTopDp.toFloat(),
      valueRange = 0f..500f,
      steps = 99,
      enabled = true,
      label = "${page.marginTopDp}dp",
      onValueChange = { margin ->
        updatePage(latestPages[pageIndex].copy(marginTopDp = margin.toInt()))
      },
    )
    SettingsSliderRow(
      title = stringResource(R.string.widget_panel_margin_left_title, page.resolvedMarginLeftDp),
      value = page.resolvedMarginLeftDp.toFloat(),
      valueRange = 0f..500f,
      steps = 99,
      enabled = true,
      label = if (page.resolvedMarginLeftDp == 0) {
        stringResource(R.string.widget_panel_margin_left_centered)
      } else {
        "${page.resolvedMarginLeftDp}dp"
      },
      onValueChange = { margin ->
        updatePage(latestPages[pageIndex].copy(marginLeftDp = margin.toInt()))
      },
    )
  }

  val previewSectionTitle = stringResource(R.string.floating_pointer_preview_section)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(0.dp),
  ) {
    CardSegment(
      isFirst = true,
      isLast = true,
    ) {
      SettingsCardSegmentContent {
        pageSettingsCard.RenderRows()
      }
    }

    SmallTitle(
      text = previewSectionTitle,
      modifier = Modifier
        .fillMaxWidth()
        ,
    )

    CardSegment(
      isFirst = true,
      isLast = true,
      outerBottomPadding = 12.dp,
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
      val screenWidthPx = LocalWindowInfo.current.containerSize.width
      val layoutMetrics = WidgetPanelLayoutMetrics.compute(
        screenWidthPx = screenWidthPx,
        page = page,
        density = density.density,
        panelPaddingDp = 12f,
        panelInnerPaddingDp = 4f,
        horizontalInsetDp = 16f,
      )
      val panelWidthDp = with(density) { layoutMetrics.panelWidthPx.toDp() }
      val viewportHeight = with(density) {
        layoutMetrics.viewportHeightPx.toDp().coerceAtLeast(200.dp)
      }
      val gridScrollState = rememberScrollState()

      Box(
        modifier = Modifier
          .width(panelWidthDp)
          .height(viewportHeight)
          .clip(RoundedCornerShape(20.dp))
          .background(
            WidgetPanelUi.panelSurfaceColor(
              overlayAlpha = page.overlayAlpha,
              editMode = true,
              blurEnabled = widgetPanelBlurEnabled,
            ),
          ),
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(gridScrollState, enabled = gridScrollEnabled),
        ) {
          androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier
              .fillMaxWidth()
              .wrapContentHeight()
              .nestedScroll(rememberNestedScrollInteropConnection()),
            factory = { ctx ->
              com.slideindex.app.widget.WidgetCanvasLayout(ctx).apply {
                val dm = ctx.resources.displayMetrics
                val pad = (4f * dm.density).roundToInt()
                setPadding(pad, pad, pad, pad)
                onPageCommitted = { committedPage ->
                  onPagesChange(WidgetPanelMutator.replacePage(latestPages, pageIndex, committedPage))
                }
                onItemRemoved = { widgetId ->
                  onPagesChange(
                    WidgetPanelMutator.removeWidgetFromPage(ctx, latestPages, pageIndex, widgetId),
                  )
                }
                onConfigureWidget = { widgetId ->
                  val intent = com.slideindex.app.service.WidgetConfigureTrampolineActivity.createIntent(ctx, widgetId)
                  runCatching { ctx.startActivity(intent) }
                }
                onAddWidgetRequested = { launchWidgetPicker() }
                onInteractionActiveChange = onGridInteractionActiveChange
                appLabelsVisible = showLabels
                bindIfNeeded(page, ctx)
                editMode = true
              }
            },
            update = { view ->
              view.onPageCommitted = { committedPage ->
                onPagesChange(WidgetPanelMutator.replacePage(latestPages, pageIndex, committedPage))
              }
              view.onItemRemoved = { widgetId ->
                onPagesChange(
                  WidgetPanelMutator.removeWidgetFromPage(view.context, latestPages, pageIndex, widgetId),
                )
              }
              view.onConfigureWidget = { widgetId ->
                val intent = com.slideindex.app.service.WidgetConfigureTrampolineActivity.createIntent(view.context, widgetId)
                runCatching { view.context.startActivity(intent) }
              }
              view.onAddWidgetRequested = { launchWidgetPicker() }
              view.onInteractionActiveChange = onGridInteractionActiveChange
              view.appLabelsVisible = showLabels
              view.bindIfNeeded(page, view.context)
              view.editMode = true
            },
          )
        }

        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(16.dp)
            .size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable { launchWidgetPicker() },
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Default.Add, contentDescription = stringResource(R.string.widget_panel_add_widget))
        }
      }
      }
    }
  }
}

@Composable
fun SettingsCardScope.WidgetPanelEntryCard(
  settings: ExtensionHubSettings,
  enabled: Boolean,
  outlinedLeadingIcons: Boolean = false,
  onClick: () -> Unit,
) {
  val pages = WidgetPanelDefaults.effectivePages(settings.widgetPanelPages)
  val widgetCount = pages.sumOf { it.items.size }
  val subtitle = if (enabled) {
    stringResource(R.string.widget_panel_entry_summary, widgetCount, pages.size)
  } else {
    stringResource(R.string.widget_panel_entry_desc)
  }
  SettingNavigationRow(
    icon = { label ->
      Icon(HubLeadingIcons.widgetPanel(outlinedLeadingIcons), contentDescription = label)
    },
    title = stringResource(R.string.widget_panel_settings_title),
    subtitle = subtitle,
    enabled = enabled,
    onClick = onClick,
  )
}
