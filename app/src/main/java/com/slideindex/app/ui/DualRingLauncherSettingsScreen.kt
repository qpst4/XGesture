package com.slideindex.app.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.duallauncher.DualRingLauncherStore
import com.slideindex.app.duallauncher.DualRingOverlayWindow
import com.slideindex.app.duallauncher.DualRingRing
import com.slideindex.app.duallauncher.DualRingShape
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.service.DualRingSlotConfigActivity
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 双环齿轮启动器设置页。
 *
 * 页面区域 → 组件 → 理由：
 * - 外观与几何 → `groupedCardItems` + `SettingDropdownRow` / `SettingSwitchRow`
 * - 内外环槽位 → `groupedCardItems` + `SettingNavigationRow`
 * - 预览启动 → `groupedCardItems` + `SettingNavigationRow`
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DualRingLauncherSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onExecuteAction: (GestureAction) -> Unit,
) {
    val context = LocalContext.current
    val config by DualRingLauncherStore.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        DualRingLauncherStore.reload(context)
    }

    val appearanceTitle = stringResource(R.string.dual_ring_section_appearance)
    val outerSlotsTitle = stringResource(R.string.dual_ring_outer_slots)
    val innerSlotsTitle = stringResource(R.string.dual_ring_inner_slots)
    val previewTitle = stringResource(R.string.dual_ring_section_preview)
    val activeSet = config.activeSet()
    val outerSlots = DualRingLauncherStore.effectiveSlots(activeSet, DualRingRing.OUTER)
    val innerSlots = DualRingLauncherStore.effectiveSlots(activeSet, DualRingRing.INNER)
    val shapes = listOf(
        DualRingShape.GEAR to stringResource(R.string.dual_ring_shape_gear),
        DualRingShape.HEX to stringResource(R.string.dual_ring_shape_hex),
        DualRingShape.CIRCLE to stringResource(R.string.dual_ring_shape_circle),
        DualRingShape.DIAMOND to stringResource(R.string.dual_ring_shape_diamond),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.dual_ring_launcher_title),
        pageHint = stringResource(R.string.dual_ring_launcher_desc),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "dual-ring-appearance", title = appearanceTitle)
        groupedCardItems(
            keyPrefix = "dual_ring_appearance",
            items = listOf(
                settingsCardScopeItem("shape") {
                    SettingDropdownRow(
                        title = stringResource(R.string.dual_ring_shape_title),
                        items = shapes.map { it.second },
                        selectedIndex = shapes.indexOfFirst { it.first == config.shape }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx ->
                            val selected = shapes.getOrNull(idx)?.first ?: DualRingShape.GEAR
                            DualRingLauncherStore.update(context) { it.copy(shape = selected) }
                        },
                    )
                },
                settingsCardScopeItem("dpi-independent") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dual_ring_dpi_independent_title),
                        subtitle = stringResource(R.string.dual_ring_dpi_independent_desc),
                        checked = config.dpiIndependent,
                        enabled = true,
                        onCheckedChange = { enabled ->
                            DualRingLauncherStore.update(context) { it.copy(dpiIndependent = enabled) }
                        },
                    )
                },
            ),
        )

        settingsLazySmallTitle(key = "dual-ring-outer-slots", title = outerSlotsTitle)
        groupedCardItems(
            keyPrefix = "dual_ring_outer_slots",
            items = buildList {
                outerSlots.forEachIndexed { index, slot ->
                    add(
                        settingsCardScopeItem("outer-$index") {
                            SettingNavigationRow(
                                title = stringResource(R.string.corner_gesture_slot_title, index + 1),
                                subtitle = slot.label.ifBlank {
                                    stringResource(R.string.quick_launcher_item_action)
                                },
                                onClick = {
                                    context.startActivity(
                                        DualRingSlotConfigActivity.createIntent(
                                            context,
                                            DualRingRing.OUTER,
                                            index,
                                        ),
                                    )
                                },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("outer-add") {
                        SettingNavigationRow(
                            title = outerSlotsTitle + " · " + stringResource(R.string.ring_slot_add_title),
                            subtitle = stringResource(R.string.dual_ring_launcher_desc),
                            onClick = {
                                context.startActivity(
                                    DualRingSlotConfigActivity.createIntent(
                                        context,
                                        DualRingRing.OUTER,
                                        outerSlots.size,
                                    ),
                                )
                            },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "dual-ring-inner-slots", title = innerSlotsTitle)
        groupedCardItems(
            keyPrefix = "dual_ring_inner_slots",
            items = buildList {
                innerSlots.forEachIndexed { index, slot ->
                    add(
                        settingsCardScopeItem("inner-$index") {
                            SettingNavigationRow(
                                title = stringResource(R.string.corner_gesture_slot_title, index + 1),
                                subtitle = slot.label.ifBlank {
                                    stringResource(R.string.quick_launcher_item_action)
                                },
                                onClick = {
                                    context.startActivity(
                                        DualRingSlotConfigActivity.createIntent(
                                            context,
                                            DualRingRing.INNER,
                                            index,
                                        ),
                                    )
                                },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("inner-add") {
                        SettingNavigationRow(
                            title = innerSlotsTitle + " · " + stringResource(R.string.ring_slot_add_title),
                            subtitle = stringResource(R.string.dual_ring_launcher_desc),
                            onClick = {
                                context.startActivity(
                                    DualRingSlotConfigActivity.createIntent(
                                        context,
                                        DualRingRing.INNER,
                                        innerSlots.size,
                                    ),
                                )
                            },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "dual-ring-preview", title = previewTitle)
        groupedCardItems(
            keyPrefix = "dual_ring_preview",
            items = listOf(
                settingsCardScopeItem("preview-open") {
                    SettingNavigationRow(
                        icon = { label -> androidx.compose.material3.Icon(ThinActionIcons.RingLauncher, contentDescription = label) },
                        title = stringResource(R.string.dual_ring_preview_title),
                        subtitle = stringResource(R.string.dual_ring_preview_desc),
                        onClick = {
                            DualRingOverlayWindow.show(
                                context = context,
                                settings = settings,
                                executeAction = onExecuteAction,
                            )
                        },
                    )
                },
            ),
        )
    }
}
