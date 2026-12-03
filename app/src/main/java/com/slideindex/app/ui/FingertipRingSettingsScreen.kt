package com.slideindex.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FingertipRingCodec
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Settings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FingertipRingSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSlotCountChange: (Int) -> Unit,
    onOrbitRadiusChange: (Float) -> Unit,
    onIconSizeChange: (Float) -> Unit,
    onOpenSlotActionPick: (Int) -> Unit,
    onOpenShellCommand: (Int, String) -> Unit,
    onOpenSwipeConfig: (Int) -> Unit
) {
    val slotCount = FingertipRingCodec.effectiveSlotCount(settings.fingertipRingSlotCount)
    val activeSlots = FingertipRingCodec.activeSlots(settings.fingertipRing)
    val orbitRadiusPx = FingertipRingCodec.effectiveOrbitRadiusPx(settings.fingertipRingOrbitRadiusPx)
    val iconSizePx = FingertipRingCodec.effectiveIconSizePx(settings.fingertipRingIconSizePx)
    val layoutSectionTitle = stringResource(R.string.fingertip_ring_layout_section)
    val slotsSectionTitle = stringResource(R.string.fingertip_ring_slots_section)
    val orbitRadiusTitle = stringResource(R.string.fingertip_ring_orbit_radius)
    val iconSizeTitle = stringResource(R.string.fingertip_ring_icon_size)
    val orbitRadiusLabel = stringResource(R.string.fingertip_ring_size_px_value, orbitRadiusPx.roundToInt())
    val iconSizeLabel = stringResource(R.string.fingertip_ring_size_px_value, iconSizePx.roundToInt())
    val slotCountTitle = stringResource(R.string.fingertip_ring_slot_count)
    val slotCountLabel = pluralStringResource(R.plurals.fingertip_ring_slot_count_value, slotCount, slotCount)

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.fingertip_ring_settings_title),
        pageHint = stringResource(R.string.fingertip_ring_config_desc),
        onBack = onBack
    ) {
        settingsLazySmallTitle(
            key = "fingertip_ring_layout_title",
            title = layoutSectionTitle
        )
        groupedCardItems(
            keyPrefix = "fingertip-ring-layout",
            items = listOf(
                settingsCardScopeItem("orbit-radius") {
                    SettingsSliderRow(
                        title = orbitRadiusTitle,
                        value = orbitRadiusPx,
                        valueRange = FingertipRingCodec.MIN_ORBIT_RADIUS_PX..FingertipRingCodec.MAX_ORBIT_RADIUS_PX,
                        steps = ((FingertipRingCodec.MAX_ORBIT_RADIUS_PX - FingertipRingCodec.MIN_ORBIT_RADIUS_PX) / 8f).roundToInt() - 1,
                        enabled = true,
                        label = orbitRadiusLabel,
                        onValueChange = onOrbitRadiusChange
                    )
                },
                settingsCardScopeItem("icon-size") {
                    SettingsSliderRow(
                        title = iconSizeTitle,
                        value = iconSizePx,
                        valueRange = FingertipRingCodec.MIN_ICON_SIZE_PX..FingertipRingCodec.MAX_ICON_SIZE_PX,
                        steps = ((FingertipRingCodec.MAX_ICON_SIZE_PX - FingertipRingCodec.MIN_ICON_SIZE_PX) / 4f).roundToInt() - 1,
                        enabled = true,
                        label = iconSizeLabel,
                        onValueChange = onIconSizeChange
                    )
                }
            )
        )

        settingsLazySmallTitle(
            key = "fingertip_ring_slots_title",
            title = slotsSectionTitle
        )
        groupedCardItems(
            keyPrefix = "fingertip-ring-slots",
            items = buildList {
                add(
                    settingsCardScopeItem("slot-count") {
                        SettingsSliderRow(
                            title = slotCountTitle,
                            value = slotCount.toFloat(),
                            valueRange = FingertipRingCodec.MIN_SLOT_COUNT.toFloat()..FingertipRingCodec.MAX_SLOT_COUNT.toFloat(),
                            steps = FingertipRingCodec.MAX_SLOT_COUNT - FingertipRingCodec.MIN_SLOT_COUNT - 1,
                            enabled = true,
                            label = slotCountLabel,
                            onValueChange = { onSlotCountChange(it.roundToInt()) }
                        )
                    }
                )
                repeat(slotCount) { index ->
                    val action = activeSlots.getOrElse(index) { GestureAction.None }
                    add(
                        settingsCardScopeItem("slot-$index") {
                            SettingNavigationRow(
                                icon = { label ->
                                    GestureSlotActionIcon(
                                        action = action,
                                        settings = settings,
                                        contentDescription = label,
                                    )
                                },
                                title = stringResource(R.string.fingertip_ring_slot_title, index + 1),
                                subtitle = gestureActionLabel(action),
                                onClick = { onOpenSlotActionPick(index) },
                                trailingContent = when (action) {
                                    is GestureAction.SimulatePointerSwipe,
                                    is GestureAction.ExecuteShellCommand,
                                    -> {
                                        {
                                            IconButton(
                                                onClick = {
                                                    when (val current = action) {
                                                        is GestureAction.SimulatePointerSwipe ->
                                                            onOpenSwipeConfig(index)
                                                        is GestureAction.ExecuteShellCommand ->
                                                            onOpenShellCommand(index, current.command)
                                                    }
                                                }
                                            ) {
                                                MiuixSymbolIcon(
                                                    MiuixIcons.Symbol.Settings.at(430f),
                                                    contentDescription = stringResource(R.string.cd_radial_menu_settings),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    else -> null
                                }
                            )
                        }
                    )
                }
            }
        )
    }
}
