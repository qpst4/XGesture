/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.settings.CircleToSearchSettings
import com.slideindex.app.settings.CircleToSearchTriggerService
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import kotlin.math.roundToLong

/** 动作详情页 → 即圈即搜 → 应用设置（MiCTS 的 AppConfig 四项）。 */
@Composable
internal fun circleToSearchAppSettingsCardItems(
    settings: CircleToSearchSettings,
    onChange: ((CircleToSearchSettings) -> Unit)?,
): List<CardItem> {
    val resources = LocalResources.current
    return buildList {
        add(
            settingsCardScopeItem("circle-to-search-default-delay") {
                SettingsSliderRow(
                    title = stringResource(R.string.circle_to_search_default_delay_title),
                    summary = stringResource(R.string.circle_to_search_default_delay_summary),
                    value = settings.defaultTriggerDelayMs.toFloat(),
                    valueRange = CircleToSearchSettings.TRIGGER_DELAY_MIN_MS.toFloat()..
                        CircleToSearchSettings.TRIGGER_DELAY_MAX_MS.toFloat(),
                    steps = 39,
                    enabled = onChange != null,
                    label = resources.getString(
                        R.string.circle_to_search_delay_value,
                        settings.defaultTriggerDelayMs,
                    ),
                    formatLabel = { value ->
                        resources.getString(
                            R.string.circle_to_search_delay_value,
                            value.roundToLong(),
                        )
                    },
                    commitOnFinish = true,
                    onValueChange = { raw ->
                        val next = CircleToSearchSettings.normalizeDelay(raw.roundToLong())
                        if (next != settings.defaultTriggerDelayMs) {
                            onChange?.invoke(settings.copy(defaultTriggerDelayMs = next))
                        }
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("circle-to-search-tile-delay") {
                SettingsSliderRow(
                    title = stringResource(R.string.circle_to_search_tile_delay_title),
                    summary = stringResource(R.string.circle_to_search_tile_delay_summary),
                    value = settings.tileTriggerDelayMs.toFloat(),
                    valueRange = CircleToSearchSettings.TRIGGER_DELAY_MIN_MS.toFloat()..
                        CircleToSearchSettings.TRIGGER_DELAY_MAX_MS.toFloat(),
                    steps = 39,
                    enabled = onChange != null,
                    label = resources.getString(
                        R.string.circle_to_search_delay_value,
                        settings.tileTriggerDelayMs,
                    ),
                    formatLabel = { value ->
                        resources.getString(
                            R.string.circle_to_search_delay_value,
                            value.roundToLong(),
                        )
                    },
                    commitOnFinish = true,
                    onValueChange = { raw ->
                        val next = CircleToSearchSettings.normalizeDelay(raw.roundToLong())
                        if (next != settings.tileTriggerDelayMs) {
                            onChange?.invoke(settings.copy(tileTriggerDelayMs = next))
                        }
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("circle-to-search-vibrate") {
                SettingSwitchRow(
                    title = stringResource(R.string.circle_to_search_vibrate_title),
                    subtitle = stringResource(R.string.circle_to_search_vibrate_summary),
                    checked = settings.vibrate,
                    enabled = onChange != null,
                    onCheckedChange = { checked -> onChange?.invoke(settings.copy(vibrate = checked)) },
                )
            },
        )
        add(
            settingsCardScopeItem("circle-to-search-async-trigger") {
                SettingSwitchRow(
                    title = stringResource(R.string.circle_to_search_async_trigger_title),
                    subtitle = stringResource(R.string.circle_to_search_async_trigger_summary),
                    checked = settings.asyncTrigger,
                    enabled = onChange != null,
                    onCheckedChange = { checked ->
                        onChange?.invoke(settings.copy(asyncTrigger = checked))
                    },
                )
            },
        )
    }
}

/** 动作详情页 → 即圈即搜 → 模块设置（MiCTS 的 XposedConfig 全部平台项）。 */
@Composable
internal fun circleToSearchModuleSettingsCardItems(
    settings: CircleToSearchSettings,
    onChange: ((CircleToSearchSettings) -> Unit)?,
): List<CardItem> {
    val supported = remember { CircleToSearchTriggerService.supported() }
    val options = supported.ifEmpty { listOf(CircleToSearchTriggerService.VIS) }
    val selectedIndex = options.indexOf(settings.triggerService).coerceAtLeast(0)
    val isXiaomi = Build.MANUFACTURER == "Xiaomi"
    val supportsHomeTrigger = isXiaomi || Build.MANUFACTURER == "meizu"
    return buildList {
        add(
            settingsCardScopeItem("circle-to-search-trigger-service") {
                SettingDropdownRow(
                    title = stringResource(R.string.circle_to_search_trigger_service_title),
                    subtitle = stringResource(R.string.circle_to_search_trigger_service_summary),
                    items = options.map { it.displayName },
                    selectedIndex = selectedIndex,
                    enabled = onChange != null,
                    onSelectedIndexChange = { index ->
                        options.getOrNull(index)?.let { service ->
                            onChange?.invoke(settings.copy(triggerService = service))
                        }
                    },
                )
            },
        )
        if (isXiaomi) {
            add(
                settingsCardScopeItem("circle-to-search-gesture-trigger") {
                    SettingSwitchRow(
                        title = stringResource(R.string.circle_to_search_gesture_trigger_title),
                        subtitle = stringResource(R.string.circle_to_search_gesture_trigger_summary),
                        checked = settings.triggerByLongPressGesture,
                        enabled = onChange != null,
                        onCheckedChange = { checked ->
                            onChange?.invoke(settings.copy(triggerByLongPressGesture = checked))
                        },
                    )
                },
            )
        }
        if (supportsHomeTrigger) {
            add(
                settingsCardScopeItem("circle-to-search-home-trigger") {
                    SettingSwitchRow(
                        title = stringResource(R.string.circle_to_search_home_trigger_title),
                        subtitle = stringResource(R.string.circle_to_search_home_trigger_summary),
                        checked = settings.triggerByLongPressHome,
                        enabled = onChange != null,
                        onCheckedChange = { checked ->
                            onChange?.invoke(settings.copy(triggerByLongPressHome = checked))
                        },
                    )
                },
            )
        }
        add(
            settingsCardScopeItem("circle-to-search-device-spoof") {
                SettingSwitchRow(
                    title = stringResource(R.string.circle_to_search_device_spoof_title),
                    subtitle = stringResource(R.string.circle_to_search_device_spoof_summary),
                    checked = settings.deviceSpoof,
                    enabled = onChange != null,
                    onCheckedChange = { checked ->
                        onChange?.invoke(settings.copy(deviceSpoof = checked))
                    },
                )
            },
        )
        if (settings.deviceSpoof) {
            add(
                circleToSearchTextFieldItem(
                    key = "circle-to-search-spoof-manufacturer",
                    value = settings.spoofManufacturer,
                    label = stringResource(R.string.circle_to_search_spoof_manufacturer),
                    enabled = onChange != null,
                    onValueChange = { value ->
                        onChange?.invoke(settings.copy(spoofManufacturer = value))
                    },
                ),
            )
            add(
                circleToSearchTextFieldItem(
                    key = "circle-to-search-spoof-brand",
                    value = settings.spoofBrand,
                    label = stringResource(R.string.circle_to_search_spoof_brand),
                    enabled = onChange != null,
                    onValueChange = { value -> onChange?.invoke(settings.copy(spoofBrand = value)) },
                ),
            )
            add(
                circleToSearchTextFieldItem(
                    key = "circle-to-search-spoof-model",
                    value = settings.spoofModel,
                    label = stringResource(R.string.circle_to_search_spoof_model),
                    enabled = onChange != null,
                    onValueChange = { value -> onChange?.invoke(settings.copy(spoofModel = value)) },
                ),
            )
            add(
                circleToSearchTextFieldItem(
                    key = "circle-to-search-spoof-device",
                    value = settings.spoofDevice,
                    label = stringResource(R.string.circle_to_search_spoof_device),
                    enabled = onChange != null,
                    onValueChange = { value -> onChange?.invoke(settings.copy(spoofDevice = value)) },
                ),
            )
        }
    }
}

private fun circleToSearchTextFieldItem(
    key: String,
    value: String,
    label: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
): CardItem = settingsCardScopeItem(key) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        MiuixLabeledTextField(
            value = value,
            onValueChange = { if (enabled) onValueChange(it) },
            label = label,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
