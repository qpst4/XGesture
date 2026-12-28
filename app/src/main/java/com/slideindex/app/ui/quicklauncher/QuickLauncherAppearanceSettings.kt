package com.slideindex.app.ui.quicklauncher

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.settings.QuickLauncherDisplaySettings
import com.slideindex.app.ui.SettingDropdownRow
import com.slideindex.app.ui.SettingsSliderRow
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixSwitchRow
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import kotlin.math.roundToInt

@Composable
fun quickLauncherAppearanceCardItems(
    display: QuickLauncherDisplaySettings,
    enabled: Boolean,
    onDisplayChange: (QuickLauncherDisplaySettings) -> Unit,
): List<CardItem> {
    return buildList {
        add(
            settingsCardScopeItem("show-toolbar") {
                MiuixSwitchRow(
                    title = stringResource(R.string.quick_launcher_show_toolbar),
                    summary = stringResource(R.string.quick_launcher_show_toolbar_desc),
                    checked = display.showToolbar,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onDisplayChange(display.copy(showToolbar = checked))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("mirror-right-side") {
                MiuixSwitchRow(
                    title = stringResource(R.string.quick_launcher_mirror_on_right_side),
                    summary = stringResource(R.string.quick_launcher_mirror_on_right_side_desc),
                    checked = display.mirrorOnRightSide,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onDisplayChange(display.copy(mirrorOnRightSide = checked))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("cyclic-paging") {
                MiuixSwitchRow(
                    title = stringResource(R.string.quick_launcher_cyclic_paging),
                    summary = stringResource(R.string.quick_launcher_cyclic_paging_desc),
                    checked = display.cyclicPaging,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onDisplayChange(display.copy(cyclicPaging = checked))
                    },
                )
            },
        )
        val panelShapes = listOf(
            PanelIconShape.FOLLOW_GLOBAL,
            PanelIconShape.SQUIRCLE,
            PanelIconShape.CIRCLE,
            PanelIconShape.ROUNDED_RECT,
            PanelIconShape.ORIGINAL,
        )
        add(
            settingsCardScopeItem("icon-shape") {
                SettingDropdownRow(
                    title = stringResource(R.string.quick_launcher_icon_shape_section),
                    items = listOf(
                        stringResource(R.string.icon_shape_follow_global),
                        stringResource(R.string.fv_icon_shape_squircle),
                        stringResource(R.string.fv_icon_shape_circle),
                        stringResource(R.string.fv_icon_shape_rounded_rect),
                        stringResource(R.string.fv_icon_shape_original),
                    ),
                    selectedIndex = panelShapes.indexOf(display.panelIconShape).coerceAtLeast(0),
                    enabled = enabled,
                    onSelectedIndexChange = { index ->
                        val selected = panelShapes[index]
                        onDisplayChange(display.copy(panelIconShape = selected))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("icon-size") {
                SettingsSliderRow(
                    title = stringResource(R.string.quick_launcher_icon_size),
                    value = display.iconSizeDp.toFloat(),
                    valueRange = QuickLauncherDisplaySettings.MIN_ICON_SIZE_DP.toFloat()..
                        QuickLauncherDisplaySettings.MAX_ICON_SIZE_DP.toFloat(),
                    steps = QuickLauncherDisplaySettings.MAX_ICON_SIZE_DP -
                        QuickLauncherDisplaySettings.MIN_ICON_SIZE_DP - 1,
                    enabled = enabled,
                    label = stringResource(
                        R.string.quick_launcher_icon_size_value,
                        display.iconSizeDp,
                    ),
                    formatLabel = { "${it.roundToInt()} dp" },
                    onValueChange = { value ->
                        onDisplayChange(display.copy(iconSizeDp = value.roundToInt()))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("icon-spacing") {
                SettingsSliderRow(
                    title = stringResource(R.string.quick_launcher_icon_spacing),
                    value = display.iconSpacingDp.toFloat(),
                    valueRange = QuickLauncherDisplaySettings.MIN_SPACING_DP.toFloat()..
                        QuickLauncherDisplaySettings.MAX_SPACING_DP.toFloat(),
                    steps = QuickLauncherDisplaySettings.MAX_SPACING_DP -
                        QuickLauncherDisplaySettings.MIN_SPACING_DP - 1,
                    enabled = enabled,
                    label = stringResource(
                        R.string.quick_launcher_icon_size_value,
                        display.iconSpacingDp,
                    ),
                    formatLabel = { "${it.roundToInt()} dp" },
                    onValueChange = { value ->
                        onDisplayChange(display.copy(iconSpacingDp = value.roundToInt()))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("row-spacing") {
                SettingsSliderRow(
                    title = stringResource(R.string.quick_launcher_row_spacing),
                    value = display.rowSpacingDp.toFloat(),
                    valueRange = QuickLauncherDisplaySettings.MIN_SPACING_DP.toFloat()..
                        QuickLauncherDisplaySettings.MAX_SPACING_DP.toFloat(),
                    steps = QuickLauncherDisplaySettings.MAX_SPACING_DP -
                        QuickLauncherDisplaySettings.MIN_SPACING_DP - 1,
                    enabled = enabled,
                    label = stringResource(
                        R.string.quick_launcher_icon_size_value,
                        display.rowSpacingDp,
                    ),
                    formatLabel = { "${it.roundToInt()} dp" },
                    onValueChange = { value ->
                        onDisplayChange(display.copy(rowSpacingDp = value.roundToInt()))
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("show-icon-labels") {
                MiuixSwitchRow(
                    title = stringResource(R.string.quick_launcher_show_labels),
                    summary = stringResource(R.string.quick_launcher_show_labels_desc),
                    checked = display.showLabels,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onDisplayChange(display.copy(showLabels = checked))
                    },
                )
            },
        )
    }
}

fun androidx.compose.foundation.lazy.LazyListScope.quickLauncherAppearanceSettingsSection(
    appearanceItems: List<CardItem>,
) {
    groupedCardItems("quick-launcher-appearance", appearanceItems)
}
