package com.slideindex.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.springAnimateToPage

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import com.slideindex.app.widget.WidgetPanelLayoutMath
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixTabRowWithContourInCard
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.slideindex.app.ui.miuix.groupedCardItems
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

  SettingsLazyScreenScaffold(
    title = stringResource(R.string.widget_panel_settings_title),
    onBack = onBack,
    modifier = Modifier.fillMaxSize(),
    userScrollEnabled = !uiState.isGridInteractionActive,
    bottomBar = {
      WidgetPanelGlassBottomBar(
        onPreview = onPreviewWidget,
        onDone = onBack,
      )
    },
  ) {
    settingsLazyTipCard(
      key = "widget-panel-desc",
      text = settingsDesc,
    )
    groupedCardItems(
      keyPrefix = "widget-panel-options",
      items = listOf(
        settingsCardScopeItem("widget-panel-show-labels") {
          SettingSwitchRow(
            title = showLabelsTitle,
            subtitle = showLabelsDesc.substringBefore('；').substringBefore(';'),
            checked = uiState.showLabels,
            enabled = true,
            onCheckedChange = onShowLabelsChange,
          )
        },
        settingsCardScopeItem("widget-panel-follow-global") {
          // 关掉「跟随全局」后才需要自定义项：三行跟着开关展开/收起。
          SettingExpandableSwitchRow(
            title = stringResource(R.string.widget_panel_follow_global_title),
            subtitle = stringResource(R.string.widget_panel_follow_global_desc)
              .substringBefore('；')
              .substringBefore(';'),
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
  val windowSize = LocalWindowInfo.current.containerSize
  val latestPages by rememberUpdatedState(allPages)
  var selectedOrientation by remember { mutableIntStateOf(0) } // 0 = 竖屏, 1 = 横屏
  val isPortraitTab = selectedOrientation == 0

  val rawScreenW = with(density) { windowSize.width.toDp().value }.coerceAtLeast(320f)
  val rawScreenH = with(density) { windowSize.height.toDp().value }.coerceAtLeast(640f)
  val portraitW = minOf(rawScreenW, rawScreenH)
  val portraitH = maxOf(rawScreenW, rawScreenH)
  val tabScreenW = if (isPortraitTab) portraitW else portraitH
  val tabScreenH = if (isPortraitTab) portraitH else portraitW
  val minDimDp = minOf(portraitW, portraitH).coerceAtLeast(1f)

  val resolvedMetrics = WidgetPanelLayoutMath.resolveMetrics(
    page = page,
    screenWidthDp = tabScreenW,
    screenHeightDp = tabScreenH,
    isPortrait = isPortraitTab,
  )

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

  val pageSettingsCard = settingsCardItems(page, selectedOrientation, tabScreenW, tabScreenH) {
    if (isPortraitTab) {
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_columns),
        value = page.columnCount.toFloat().coerceIn(2f, 10f),
        valueRange = 2f..10f,
        steps = 7,
        enabled = true,
        label = page.columnCount.toString(),
        onValueChange = { count ->
          updatePage(latestPages[pageIndex].copy(columnCount = count.toInt()))
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_total_rows),
        value = page.rowCount.toFloat().coerceIn(2f, 60f),
        valueRange = 2f..60f,
        steps = 57,
        enabled = true,
        label = page.rowCount.toString(),
        onValueChange = { count ->
          val nextRows = count.toInt().coerceIn(WidgetPanelLayoutMath.MIN_ROWS, WidgetPanelLayoutMath.MAX_ROWS)
          val cur = latestPages[pageIndex]
          updatePage(
            cur.copy(
              rowCount = nextRows,
              visibleRowCount = cur.visibleRowCount.coerceAtMost(nextRows).coerceAtLeast(1),
            ),
          )
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_visible_rows),
        value = resolvedMetrics.displayRowCount.toFloat().coerceIn(1f, 60f),
        valueRange = 1f..60f,
        steps = 58,
        enabled = true,
        label = resolvedMetrics.displayRowCount.toString(),
        onValueChange = { count ->
          val nextVisible = count.toInt()
          val cur = latestPages[pageIndex]
          updatePage(
            cur.copy(
              visibleRowCount = nextVisible,
              rowCount = maxOf(cur.rowCount, nextVisible),
            ),
          )
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_cell_width),
        value = resolvedMetrics.cellWidthPercent.toFloat()
          .coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT.toFloat(), WidgetPanelLayoutMath.MAX_CELL_PERCENT.toFloat()),
        valueRange = WidgetPanelLayoutMath.MIN_CELL_PERCENT.toFloat()..WidgetPanelLayoutMath.MAX_CELL_PERCENT.toFloat(),
        steps = WidgetPanelLayoutMath.MAX_CELL_PERCENT - WidgetPanelLayoutMath.MIN_CELL_PERCENT - 1,
        enabled = true,
        label = "${resolvedMetrics.cellWidthPercent}%",
        onValueChange = { pctFloat ->
          val pct = pctFloat.roundToInt()
            .coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT, WidgetPanelLayoutMath.MAX_CELL_PERCENT)
          val dp = (pct / 100f * minDimDp)
            .coerceIn(WidgetPanelLayoutMath.MIN_CELL_DP, WidgetPanelLayoutMath.MAX_CELL_DP)
            .roundToInt()
          updatePage(
            latestPages[pageIndex].copy(
              cellWidthPercent = pct,
              cellWidthDp = dp,
            ),
          )
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_margin_top),
        value = resolvedMetrics.marginTopPercent.toFloat().coerceIn(0f, 100f),
        valueRange = 0f..100f,
        steps = 99,
        enabled = true,
        label = "${resolvedMetrics.marginTopPercent}%",
        onValueChange = { pctFloat ->
          val pct = pctFloat.roundToInt().coerceIn(0, 100)
          val dp = (pct / 100f * tabScreenH).roundToInt().coerceIn(0, 500)
          updatePage(
            latestPages[pageIndex].copy(
              marginTopPercent = pct,
              marginTopDp = dp,
            ),
          )
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_margin_left),
        value = resolvedMetrics.marginLeftPercent.toFloat().coerceIn(0f, 100f),
        valueRange = 0f..100f,
        steps = 99,
        enabled = true,
        label = "${resolvedMetrics.marginLeftPercent}%",
        onValueChange = { pctFloat ->
          val pct = pctFloat.roundToInt().coerceIn(0, 100)
          val dp = (pct / 100f * tabScreenW).roundToInt().coerceIn(0, 500)
          updatePage(
            latestPages[pageIndex].copy(
              marginLeftPercent = pct,
              marginLeftDp = dp,
            ),
          )
        },
      )
    } else {
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_visible_rows),
        value = resolvedMetrics.displayRowCount.toFloat().coerceIn(1f, 60f),
        valueRange = 1f..60f,
        steps = 58,
        enabled = true,
        label = resolvedMetrics.displayRowCount.toString(),
        onValueChange = { count ->
          updatePage(latestPages[pageIndex].copy(landDisplayRowCount = count.toInt().coerceIn(1, 60)))
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_cell_width),
        value = resolvedMetrics.cellWidthPercent.toFloat()
          .coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT.toFloat(), WidgetPanelLayoutMath.MAX_CELL_PERCENT.toFloat()),
        valueRange = WidgetPanelLayoutMath.MIN_CELL_PERCENT.toFloat()..WidgetPanelLayoutMath.MAX_CELL_PERCENT.toFloat(),
        steps = WidgetPanelLayoutMath.MAX_CELL_PERCENT - WidgetPanelLayoutMath.MIN_CELL_PERCENT - 1,
        enabled = true,
        label = "${resolvedMetrics.cellWidthPercent}%",
        onValueChange = { pctFloat ->
          val pct = pctFloat.roundToInt()
            .coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT, WidgetPanelLayoutMath.MAX_CELL_PERCENT)
          updatePage(latestPages[pageIndex].copy(landCellWidthPercent = pct))
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_margin_top),
        value = resolvedMetrics.marginTopPercent.toFloat().coerceIn(0f, 100f),
        valueRange = 0f..100f,
        steps = 99,
        enabled = true,
        label = "${resolvedMetrics.marginTopPercent}%",
        onValueChange = { pctFloat ->
          updatePage(latestPages[pageIndex].copy(landMarginTopPercent = pctFloat.roundToInt().coerceIn(0, 100)))
        },
      )
      SettingsSliderRow(
        title = stringResource(R.string.widget_layout_margin_left),
        value = resolvedMetrics.marginLeftPercent.toFloat().coerceIn(0f, 100f),
        valueRange = 0f..100f,
        steps = 99,
        enabled = true,
        label = "${resolvedMetrics.marginLeftPercent}%",
        onValueChange = { pctFloat ->
          updatePage(latestPages[pageIndex].copy(landMarginLeftPercent = pctFloat.roundToInt().coerceIn(0, 100)))
        },
      )
    }
  }

  val previewSectionTitle = stringResource(R.string.floating_pointer_preview_section)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(0.dp),
  ) {
    SmallTitle(
      text = stringResource(R.string.widget_layout_grid_title),
      modifier = Modifier.fillMaxWidth(),
    )

    CardSegment(
      isFirst = true,
      isLast = true,
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        ) {
          MiuixTabRowWithContourInCard(
            tabs = listOf(
              stringResource(R.string.widget_layout_portrait),
              stringResource(R.string.widget_layout_landscape),
            ),
            selectedTabIndex = selectedOrientation,
            onTabSelected = { selectedOrientation = it },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        val orientationPagerState = rememberPagerState(
          initialPage = selectedOrientation,
          pageCount = { 2 },
        )
        LaunchedEffect(selectedOrientation) {
          if (orientationPagerState.currentPage != selectedOrientation) {
            orientationPagerState.springAnimateToPage(selectedOrientation)
          }
        }
        HorizontalPager(
          state = orientationPagerState,
          modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
          userScrollEnabled = false,
          verticalAlignment = Alignment.Top,
          key = { it },
        ) { orientation ->
          Column(modifier = Modifier.fillMaxWidth()) {
            if (orientation != 0) {
              Text(
                text = stringResource(R.string.widget_layout_landscape_note),
                style = MaterialTheme.typography.bodySmall,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
              )
            }
            SettingsCardSegmentContent {
              pageSettingsCard.RenderRows()
            }
          }
        }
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
      val screenHeightPx = LocalWindowInfo.current.containerSize.height
      val layoutMetrics = WidgetPanelLayoutMetrics.compute(
        screenWidthPx = screenWidthPx,
        page = page,
        density = density.density,
        panelPaddingDp = 12f,
        panelInnerPaddingDp = 4f,
        horizontalInsetDp = 16f,
        screenHeightPx = screenHeightPx,
        isPortrait = isPortraitTab,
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

/**
 * 底部常驻 miuix 原生玻璃双按钮栏（不套双层玻璃壳，直接浮于内容之上）：
 * - 左：「预览效果」（[GlassTopAppBarDefaults.buttonMaterial] 中性玻璃 + onSurface 文字）
 * - 右：「完成」（[GlassFloatingActionButtonDefaults.material] 主色蓝玻璃 + onPrimary 文字）
 */
@Composable
internal fun WidgetPanelGlassBottomBar(
  onPreview: () -> Unit,
  onDone: () -> Unit,
  leftText: String? = null,
  leftIcon: ImageVector = Icons.Outlined.Visibility,
  rightText: String? = null,
  rightIcon: ImageVector = Icons.Default.Check,
) {
  val backdrop = LocalMiuixScreenBackdrop.current
  val resolvedLeftText = leftText ?: stringResource(R.string.widget_layout_preview)
  val resolvedRightText = rightText ?: stringResource(R.string.widget_layout_done)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      WidgetPanelMiuixGlassButton(
        text = resolvedLeftText,
        icon = leftIcon,
        isPrimary = false,
        backdrop = backdrop,
        onClick = onPreview,
        modifier = Modifier.weight(1f),
      )
      WidgetPanelMiuixGlassButton(
        text = resolvedRightText,
        icon = rightIcon,
        isPrimary = true,
        backdrop = backdrop,
        onClick = onDone,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun WidgetPanelMiuixGlassButton(
  text: String,
  icon: ImageVector,
  isPrimary: Boolean,
  backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pillShape = remember { GlassShape(24.dp) }
  val material = if (isPrimary) {
    GlassFloatingActionButtonDefaults.material()
  } else {
    GlassTopAppBarDefaults.buttonMaterial()
  }
  val fillColor = if (isPrimary) {
    MiuixTheme.colorScheme.primary
  } else {
    MiuixTheme.colorScheme.surfaceContainerHigh
  }
  val contentColor = if (isPrimary) {
    MiuixTheme.colorScheme.onPrimary
  } else {
    MiuixTheme.colorScheme.onSurface
  }

  GlassFloatingActionButton(
    onClick = onClick,
    modifier = modifier.height(48.dp),
    backdrop = backdrop,
    material = material,
    shape = pillShape,
    fill = fillColor,
  ) {
    Row(
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 14.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = text,
        color = contentColor,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}
