package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.overlay.ringlauncher.RingHandwritingRecognizer
import com.slideindex.app.overlay.ringlauncher.RingLauncherOverlayWindow
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FvRingLauncherAxis
import com.slideindex.app.settings.FvRingLauncherAxisMergeDirection
import com.slideindex.app.settings.FvRingLauncherSettings
import com.slideindex.app.settings.fvRingLauncherFor
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.groupedCardItems
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.util.PermissionHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class RingLauncherSyncDialogTarget {
    APPEARANCE,
    SLOTS,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RingLauncherSettingsScreen(
    appSettings: AppSettings,
    onBack: () -> Unit,
    onSettingsChange: (FvRingLauncherAxis, FvRingLauncherSettings) -> Unit,
    onLinkAppearanceAxesChange: (Boolean, FvRingLauncherAxis, FvRingLauncherAxisMergeDirection?) -> Unit,
    onLinkSlotAxesChange: (Boolean, FvRingLauncherAxis, FvRingLauncherAxisMergeDirection?) -> Unit,
    onOpenAutoFillBlacklist: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handwritingModelState by RingHandwritingRecognizer.modelState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        scope.launch { RingHandwritingRecognizer.refreshModelState() }
        onPauseOrDispose { }
    }
    var selectedAxis by remember { mutableStateOf(FvRingLauncherAxis.HORIZONTAL) }
    var pendingSyncTarget by remember { mutableStateOf<RingLauncherSyncDialogTarget?>(null) }

    val currentAxisSettings = appSettings.fvRingLauncherFor(selectedAxis)
    val linkAppearanceAxes = appSettings.fvRingLauncherLinkAppearanceAxes
    val linkSlotAxes = appSettings.fvRingLauncherLinkSlotAxes

    fun updateCurrentAxisSettings(transform: (FvRingLauncherSettings) -> FvRingLauncherSettings) {
        val next = transform(currentAxisSettings)
        onSettingsChange(selectedAxis, next)
    }

    val launchSectionTitle = stringResource(R.string.fv_ring_launcher_open_overlay)
    val syncSectionTitle = stringResource(R.string.fv_ring_launcher_link_merge_title)
    val appearanceSectionTitle = stringResource(R.string.fv_ring_launcher_appearance_title)
    val autoFillSectionTitle = stringResource(R.string.auto_fill_blacklist_entry_title)

    SettingsScreenScaffold(
        title = stringResource(R.string.fv_ring_launcher_entry_title),
        pageHint = stringResource(R.string.fv_ring_launcher_entry_desc),
        onBack = onBack,
    ) {
        // 顶部切轴 SegmentedButton
        item(key = "axis-selector") {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val axes = listOf(
                    FvRingLauncherAxis.HORIZONTAL to stringResource(R.string.fv_ring_launcher_axis_horizontal),
                    FvRingLauncherAxis.VERTICAL to stringResource(R.string.fv_ring_launcher_axis_vertical),
                )
                axes.forEachIndexed { index, (axis, label) ->
                    SegmentedButton(
                        selected = selectedAxis == axis,
                        onClick = { selectedAxis = axis },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = axes.size),
                    ) {
                        Text(label)
                    }
                }
            }
        }

        // 快捷交互卡片：调起悬浮窗
        settingsLazySmallTitle(
            key = "section-launch",
            title = launchSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "app-switcher-launch",
            items = buildList {
                add(
                    settingsCardScopeItem("open-overlay") {
                        SettingLinkRow(
                            title = stringResource(R.string.fv_ring_launcher_open_overlay),
                            subtitle = stringResource(R.string.fv_ring_launcher_open_overlay_desc),
                            onClick = {
                                if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
                                    Toast.makeText(
                                        context,
                                        R.string.fv_ring_launcher_accessibility_required,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    val displayMetrics = context.resources.displayMetrics
                                    val anchorX = if (selectedAxis == FvRingLauncherAxis.VERTICAL) {
                                        displayMetrics.widthPixels / 2f
                                    } else {
                                        0f
                                    }
                                    val anchorY = displayMetrics.heightPixels / 2f
                                    RingLauncherOverlayWindow.show(
                                        context = context,
                                        settings = appSettings,
                                        anchorRawX = anchorX,
                                        anchorRawY = anchorY,
                                        externalTracking = false,
                                        onLaunch = { _, _ -> },
                                    )
                                }
                            },
                        )
                    },
                )
            },
        )

        // 空槽自动填充：未配置的槽位会用最近应用补齐，这里排除不想看到的应用。
        settingsLazySmallTitle(
            key = "section-auto-fill",
            title = autoFillSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "app-switcher-auto-fill",
            items = buildList {
                add(
                    settingsCardScopeItem("auto-fill-blacklist") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Block", contentDescription = label) },
                            title = stringResource(R.string.auto_fill_blacklist_entry_title),
                            subtitle = stringResource(R.string.auto_fill_blacklist_entry_desc),
                            onClick = onOpenAutoFillBlacklist,
                        )
                    },
                )
            },
        )

        // 轴联动同步开关
        settingsLazySmallTitle(
            key = "section-sync",
            title = syncSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "app-switcher-sync",
            items = buildList {
                add(
                    settingsCardScopeItem("sync-appearance") {
                        SettingSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_link_appearance_axes_title),
                            subtitle = stringResource(R.string.fv_ring_launcher_link_appearance_axes_desc),
                            checked = linkAppearanceAxes,
                            enabled = true,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    pendingSyncTarget = RingLauncherSyncDialogTarget.APPEARANCE
                                } else {
                                    onLinkAppearanceAxesChange(false, selectedAxis, null)
                                }
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("sync-slots") {
                        SettingSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_link_slot_axes_title),
                            subtitle = stringResource(R.string.fv_ring_launcher_link_slot_axes_desc),
                            checked = linkSlotAxes,
                            enabled = true,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    pendingSyncTarget = RingLauncherSyncDialogTarget.SLOTS
                                } else {
                                    onLinkSlotAxesChange(false, selectedAxis, null)
                                }
                            },
                        )
                    },
                )
            },
        )

        // 外观与几何尺寸
        settingsLazySmallTitle(
            key = "section-appearance",
            title = appearanceSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "app-switcher-appearance",
            items = buildList {
                // 显示圈数
                add(
                    settingsCardScopeItem("circle-count") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.fv_ring_launcher_circle_count_title),
                                fontWeight = FontWeight.Medium,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val circleLabels = listOf(
                                    stringResource(R.string.fv_ring_launcher_circle_1),
                                    stringResource(R.string.fv_ring_launcher_circle_2),
                                    stringResource(R.string.fv_ring_launcher_circle_3),
                                    stringResource(R.string.fv_ring_launcher_circle_4),
                                )
                                circleLabels.forEachIndexed { index, label ->
                                    val count = index + 1
                                    val isSelected = currentAxisSettings.circleCount == count
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { updateCurrentAxisSettings { it.copy(circleCount = count) } },
                                        label = {
                                            Text(
                                                text = label,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    },
                )

                // 图标形状
                add(
                    settingsCardScopeItem("icon-shape") {
                        val shapes = listOf(
                            PanelIconShape.FOLLOW_GLOBAL to stringResource(R.string.icon_shape_follow_global),
                            PanelIconShape.SQUIRCLE to stringResource(R.string.fv_icon_shape_squircle),
                            PanelIconShape.CIRCLE to stringResource(R.string.fv_icon_shape_circle),
                            PanelIconShape.ROUNDED_RECT to stringResource(R.string.fv_icon_shape_rounded_rect),
                            PanelIconShape.ORIGINAL to stringResource(R.string.fv_icon_shape_original),
                        )
                        SettingDropdownRow(
                            title = stringResource(R.string.fv_ring_launcher_icon_shape_title),
                            items = shapes.map { it.second },
                            selectedIndex = shapes.indexOfFirst { it.first == currentAxisSettings.iconShape }.coerceAtLeast(0),
                            onSelectedIndexChange = { index: Int ->
                                val selected = shapes[index].first
                                updateCurrentAxisSettings { it.copy(iconShape = selected) }
                            },
                        )
                    },
                )

                // 图标大小
                add(
                    settingsCardScopeItem("icon-size") {
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_icon_size_title),
                            value = currentAxisSettings.iconSizeDp,
                            valueRange = FvRingLauncherSettings.MIN_ICON_SIZE_DP..FvRingLauncherSettings.MAX_ICON_SIZE_DP,
                            steps = ((FvRingLauncherSettings.MAX_ICON_SIZE_DP - FvRingLauncherSettings.MIN_ICON_SIZE_DP) / 2f).toInt() - 1,
                            enabled = true,
                            label = "${currentAxisSettings.iconSizeDp.toInt()} dp",
                            onValueChange = {
                                val stepped = (it / 2f).roundToInt() * 2f
                                updateCurrentAxisSettings { s -> s.copy(iconSizeDp = stepped) }
                            },
                        )
                    },
                )

                // 内圈起始半径
                add(
                    settingsCardScopeItem("base-radius") {
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_base_radius_title),
                            value = currentAxisSettings.baseRadiusDp,
                            valueRange = FvRingLauncherSettings.MIN_BASE_RADIUS_DP..FvRingLauncherSettings.MAX_BASE_RADIUS_DP,
                            steps = ((FvRingLauncherSettings.MAX_BASE_RADIUS_DP - FvRingLauncherSettings.MIN_BASE_RADIUS_DP) / 2f).toInt() - 1,
                            enabled = true,
                            label = "${currentAxisSettings.baseRadiusDp.toInt()} dp",
                            onValueChange = {
                                val stepped = (it / 2f).roundToInt() * 2f
                                updateCurrentAxisSettings { s -> s.copy(baseRadiusDp = stepped) }
                            },
                        )
                    },
                )

                // 同心圆环间距
                add(
                    settingsCardScopeItem("layer-gap") {
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_layer_gap_title),
                            value = currentAxisSettings.layerGapDp,
                            valueRange = FvRingLauncherSettings.MIN_LAYER_GAP_DP..FvRingLauncherSettings.MAX_LAYER_GAP_DP,
                            steps = ((FvRingLauncherSettings.MAX_LAYER_GAP_DP - FvRingLauncherSettings.MIN_LAYER_GAP_DP) / 2f).toInt() - 1,
                            enabled = true,
                            label = "${currentAxisSettings.layerGapDp.toInt()} dp",
                            onValueChange = {
                                val stepped = (it / 2f).roundToInt() * 2f
                                updateCurrentAxisSettings { s -> s.copy(layerGapDp = stepped) }
                            },
                        )
                    },
                )

                // 扇区边距
                add(
                    settingsCardScopeItem("end-margin") {
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_end_margin_title),
                            value = currentAxisSettings.endMarginDeg,
                            valueRange = FvRingLauncherSettings.MIN_END_MARGIN_DEG..FvRingLauncherSettings.MAX_END_MARGIN_DEG,
                            steps = ((FvRingLauncherSettings.MAX_END_MARGIN_DEG - FvRingLauncherSettings.MIN_END_MARGIN_DEG) / 2f).toInt() - 1,
                            enabled = true,
                            label = "${currentAxisSettings.endMarginDeg.toInt()}°",
                            onValueChange = {
                                val stepped = (it / 2f).roundToInt() * 2f
                                updateCurrentAxisSettings { s -> s.copy(endMarginDeg = stepped) }
                            },
                        )
                    },
                )

                // 显示操作工具栏
                add(
                    settingsCardScopeItem("show-toolbar") {
                        SettingSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_show_toolbar_title),
                            subtitle = stringResource(R.string.fv_ring_launcher_show_toolbar_desc),
                            checked = currentAxisSettings.showToolbar,
                            enabled = true,
                            onCheckedChange = { checked ->
                                updateCurrentAxisSettings { it.copy(showToolbar = checked) }
                            },
                        )
                    },
                )

                // 手写检索条：圆环弹出时底部多一条手写板 + 输入框 + 三颗编辑按钮
                add(
                    settingsCardScopeItem("search-enabled") {
                        SettingSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_search_enabled_title),
                            subtitle = stringResource(R.string.fv_ring_launcher_search_enabled_desc),
                            checked = currentAxisSettings.searchEnabled,
                            enabled = true,
                            onCheckedChange = { checked ->
                                updateCurrentAxisSettings { it.copy(searchEnabled = checked) }
                            },
                        )
                    },
                )

                // 手写检索模型：开关打开且模型未就绪时显示下载入口，下载完成后收起。
                // 与运行时引擎页共用 HandwritingModelRow 和同一份状态。
                if (currentAxisSettings.searchEnabled && handwritingModelState.downloaded == false) {
                    add(
                        settingsCardScopeItem("handwriting-model") {
                            HandwritingModelRow(
                                title = stringResource(R.string.native_engine_handwriting_model_title),
                                state = handwritingModelState,
                                onDownload = {
                                    scope.launch {
                                        RingHandwritingRecognizer.ensureReady(context, force = true)
                                    }
                                },
                            )
                        },
                    )
                }

                // 四个按钮作为一个整体，位置模型对齐悬浮球：贴左/贴右 + 距边缘 + 垂直位置。
                add(
                    settingsCardScopeItem("search-buttons-side") {
                        SettingDropdownRow(
                            title = stringResource(R.string.fv_ring_launcher_search_side_title),
                            items = listOf(
                                stringResource(R.string.float_ball_position_left),
                                stringResource(R.string.float_ball_position_right),
                            ),
                            selectedIndex = if (currentAxisSettings.searchButtonsSide ==
                                FvRingLauncherSettings.SEARCH_BUTTONS_SIDE_LEFT
                            ) {
                                0
                            } else {
                                1
                            },
                            onSelectedIndexChange = { index: Int ->
                                updateCurrentAxisSettings { s ->
                                    s.copy(
                                        searchButtonsSide = if (index == 0) {
                                            FvRingLauncherSettings.SEARCH_BUTTONS_SIDE_LEFT
                                        } else {
                                            FvRingLauncherSettings.SEARCH_BUTTONS_SIDE_RIGHT
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("search-offset-x") {
                        // 用「整数百分比」当滑条单位：区间跨度 85 > 10，组件走的是整数吸附，
                        // 不会再落进 0..1 小数区间的 0.1 量化分支。存回设置时再除以 100。
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_search_offset_x_title),
                            value = (currentAxisSettings.searchButtonsEdgeFraction * 100f)
                                .roundToInt().toFloat(),
                            valueRange = (FvRingLauncherSettings.MIN_SEARCH_BUTTONS_EDGE_FRACTION * 100f)
                                .roundToInt().toFloat()..
                                (FvRingLauncherSettings.MAX_SEARCH_BUTTONS_EDGE_FRACTION * 100f)
                                    .roundToInt().toFloat(),
                            steps = 84,
                            enabled = currentAxisSettings.searchEnabled,
                            label = "${(currentAxisSettings.searchButtonsEdgeFraction * 100f).roundToInt()}%",
                            onValueChange = { percent ->
                                updateCurrentAxisSettings { s ->
                                    s.copy(searchButtonsEdgeFraction = percent / 100f)
                                }
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("search-offset-y") {
                        // 同上：以整数百分比（5..95）为单位，换算回 0.05..0.95 的比例存储。
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_search_offset_y_title),
                            value = (currentAxisSettings.searchButtonsVerticalFraction * 100f)
                                .roundToInt().toFloat(),
                            valueRange = (FvRingLauncherSettings.MIN_SEARCH_BUTTONS_VERTICAL_FRACTION * 100f)
                                .roundToInt().toFloat()..
                                (FvRingLauncherSettings.MAX_SEARCH_BUTTONS_VERTICAL_FRACTION * 100f)
                                    .roundToInt().toFloat(),
                            steps = 89,
                            enabled = currentAxisSettings.searchEnabled,
                            label = "${(currentAxisSettings.searchButtonsVerticalFraction * 100f).roundToInt()}%",
                            onValueChange = { percent ->
                                updateCurrentAxisSettings { s ->
                                    s.copy(searchButtonsVerticalFraction = percent / 100f)
                                }
                            },
                        )
                    },
                )
                // 按钮大小
                add(
                    settingsCardScopeItem("search-button-size") {
                        SettingsSliderRow(
                            title = stringResource(R.string.fv_ring_launcher_search_size_title),
                            value = currentAxisSettings.searchButtonsSizeDp,
                            valueRange = FvRingLauncherSettings.MIN_SEARCH_BUTTONS_SIZE_DP..
                                FvRingLauncherSettings.MAX_SEARCH_BUTTONS_SIZE_DP,
                            steps = 0,
                            enabled = currentAxisSettings.searchEnabled,
                            label = "${currentAxisSettings.searchButtonsSizeDp.toInt()} dp",
                            onValueChange = { it2 ->
                                updateCurrentAxisSettings { s -> s.copy(searchButtonsSizeDp = it2) }
                            },
                        )
                    },
                )

                // 恢复默认外观
                add(
                    settingsCardScopeItem("reset-defaults") {
                        SettingLinkRow(
                            title = stringResource(R.string.fv_ring_launcher_reset_defaults),
                            onClick = {
                                updateCurrentAxisSettings { s ->
                                    FvRingLauncherSettings(
                                        circleCount = s.circleCount,
                                        slots = s.slots,
                                    )
                                }
                            },
                        )
                    },
                )
            },
        )
    }

    // 同步方式选择：说明交给对话框 summary，动作是**三颗整宽玻璃按钮**（竖排）。
    //
    // 不要用 Picker 行：Picker 是"从一列值里选一个"，这里的两个动作不是值；而且
    // Md3PickerListRow 是实心 surfaceContainer 卡片，塞进 GlassDialog 会出现"玻璃框里两张实心卡"。
    // 也不要一行并排：标签是"当前轴覆盖另一轴"（7 字），GlassDialogButton 内部 maxLines=1 会截断。
    // 取消必须是**显式第三颗**：只靠点外部/返回，用户看不出还能取消（曾经删过一次，属于修错对象）。
    // 边距由对话框内容区负责，这里不写 horizontal padding（AGENTS 5.7 / 5.8）。
    val syncTarget = pendingSyncTarget
    val mergeKindLabel = stringResource(
        when (syncTarget) {
            RingLauncherSyncDialogTarget.SLOTS -> R.string.fv_ring_launcher_link_merge_slot_kind
            else -> R.string.fv_ring_launcher_link_merge_appearance_kind
        },
    )
    val currentAxisLabel = stringResource(
        if (selectedAxis == FvRingLauncherAxis.VERTICAL) {
            R.string.fv_ring_launcher_axis_vertical
        } else {
            R.string.fv_ring_launcher_axis_horizontal
        },
    )
    val otherAxisLabel = stringResource(
        if (selectedAxis == FvRingLauncherAxis.VERTICAL) {
            R.string.fv_ring_launcher_axis_horizontal
        } else {
            R.string.fv_ring_launcher_axis_vertical
        },
    )
    val applySync: (FvRingLauncherAxisMergeDirection) -> Unit = { direction ->
        when (syncTarget) {
            RingLauncherSyncDialogTarget.APPEARANCE -> {
                onLinkAppearanceAxesChange(true, selectedAxis, direction)
            }
            RingLauncherSyncDialogTarget.SLOTS -> {
                onLinkSlotAxesChange(true, selectedAxis, direction)
            }
            null -> Unit
        }
        pendingSyncTarget = null
    }

    MiuixAdaptiveDialog(
        show = syncTarget != null,
        title = stringResource(R.string.fv_ring_launcher_link_merge_title),
        summary = stringResource(
            R.string.fv_ring_launcher_link_merge_message,
            mergeKindLabel,
            currentAxisLabel,
            otherAxisLabel,
        ),
        onDismissRequest = { pendingSyncTarget = null },
    ) {
        MiuixDialogActionsRow(
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.fv_ring_launcher_link_merge_use_current),
                    onClick = { applySync(FvRingLauncherAxisMergeDirection.USE_CURRENT_AXIS) },
                    primary = true,
                ),
            ),
        )
        Spacer(Modifier.height(12.dp))
        MiuixDialogActionsRow(
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.fv_ring_launcher_link_merge_use_other),
                    onClick = { applySync(FvRingLauncherAxisMergeDirection.USE_OTHER_AXIS) },
                ),
            ),
        )
        Spacer(Modifier.height(12.dp))
        MiuixDialogActionsRow(
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(android.R.string.cancel),
                    onClick = { pendingSyncTarget = null },
                ),
            ),
        )
    }
}
