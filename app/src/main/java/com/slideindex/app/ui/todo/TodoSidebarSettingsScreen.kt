package com.slideindex.app.ui.todo

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.todo.TodoPreferences
import com.slideindex.app.todo.TodoSidebarBlurScope
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.animationstyle.AnimationStyleColorPickerDialog
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingRadioRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.roundToInt

/** 待办侧边栏的独立设置页；只影响侧边栏窗口，不影响待办主页面。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TodoSidebarSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(TodoStore.loadPreferences(context)) }
    var showColorPicker by remember { mutableStateOf(false) }
    val update: (TodoPreferences) -> Unit = { value ->
        prefs = value
        TodoStore.savePreferences(context, value)
    }
    val layoutSectionTitle = stringResource(R.string.todo_sidebar_settings_layout_section)
    val appearanceSectionTitle = stringResource(R.string.todo_sidebar_settings_appearance_section)
    SettingsScreenScaffold(
        title = stringResource(R.string.todo_sidebar_settings_title),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "todo-sidebar-layout-title",
            title = layoutSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "todo-sidebar-layout",
            items = buildList {
                add(
                    settingsCardScopeItem("width") {
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_width_title),
                            summary = stringResource(R.string.todo_sidebar_width_summary),
                            value = prefs.sidebarWidthPercent,
                            valueRange = 40f..96f,
                            steps = 0,
                            enabled = true,
                            label = "${prefs.sidebarWidthPercent.roundToInt()}%",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                update(
                                    prefs.copy(
                                        sidebarWidthPercent = value.coerceIn(40f, 96f),
                                    ),
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("top-distance") {
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_top_distance_title),
                            summary = stringResource(R.string.todo_sidebar_distance_summary),
                            value = prefs.sidebarTopInsetDp.toFloat(),
                            valueRange = 0f..160f,
                            steps = 0,
                            enabled = true,
                            label = "${prefs.sidebarTopInsetDp} dp",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                update(
                                    prefs.copy(
                                        sidebarTopInsetDp = value.roundToInt().coerceIn(0, 160),
                                    ),
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("bottom-distance") {
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_bottom_distance_title),
                            summary = stringResource(R.string.todo_sidebar_distance_summary),
                            value = prefs.sidebarBottomInsetDp.toFloat(),
                            valueRange = 0f..160f,
                            steps = 0,
                            enabled = true,
                            label = "${prefs.sidebarBottomInsetDp} dp",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                update(
                                    prefs.copy(
                                        sidebarBottomInsetDp = value.roundToInt().coerceIn(0, 160),
                                    ),
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("position") {
                        SettingSwitchRow(
                            title = stringResource(R.string.todo_sidebar_position_title),
                            subtitle = stringResource(R.string.todo_sidebar_position_summary),
                            checked = prefs.sidebarTagsSearchAtBottom,
                            enabled = true,
                            onCheckedChange = { value ->
                                update(prefs.copy(sidebarTagsSearchAtBottom = value))
                            },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(
            key = "todo-sidebar-appearance-title",
            title = appearanceSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "todo-sidebar-appearance",
            items = buildList {
                add(
                    settingsCardScopeItem("bottom-bg-alpha") {
                        val alphaPercent = prefs.sidebarBottomBackgroundAlpha * 100f
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_bottom_bg_alpha_title),
                            summary = stringResource(R.string.todo_sidebar_bottom_bg_alpha_summary),
                            value = alphaPercent,
                            valueRange = 0f..100f,
                            steps = 0,
                            enabled = true,
                            label = "${alphaPercent.roundToInt()}%",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                update(
                                    prefs.copy(
                                        sidebarBottomBackgroundAlpha = value.coerceIn(0f, 100f) / 100f,
                                    ),
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("bottom-blur") {
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_bottom_blur_title),
                            summary = stringResource(R.string.todo_sidebar_bottom_blur_summary),
                            value = prefs.sidebarBottomBlurRadiusDp,
                            valueRange = 0f..64f,
                            steps = 0,
                            enabled = true,
                            label = "${prefs.sidebarBottomBlurRadiusDp.roundToInt()} dp",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                update(
                                    prefs.copy(
                                        sidebarBottomBlurRadiusDp = value.coerceIn(0f, 64f),
                                    ),
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("background-follow-system") {
                        SettingSwitchRow(
                            title = stringResource(R.string.todo_sidebar_background_follow_system_title),
                            subtitle = stringResource(R.string.todo_sidebar_background_follow_system_summary),
                            checked = prefs.sidebarBackgroundFollowSystem,
                            enabled = true,
                            onCheckedChange = { value ->
                                update(prefs.copy(sidebarBackgroundFollowSystem = value))
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("background") {
                        SettingLinkRow(
                            title = stringResource(R.string.todo_sidebar_background_title),
                            subtitle = if (prefs.sidebarBackgroundFollowSystem) {
                                stringResource(R.string.todo_sidebar_background_follow_system_active)
                            } else {
                                String.format(
                                    java.util.Locale.US,
                                    "#%08X",
                                    prefs.sidebarBackgroundArgb,
                                )
                            },
                            enabled = !prefs.sidebarBackgroundFollowSystem,
                            onClick = { showColorPicker = true },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("transparency") {
                        val alphaPercent = android.graphics.Color.alpha(
                            prefs.sidebarBackgroundArgb,
                        ) / 255f * 100f
                        SettingsSliderRow(
                            title = stringResource(R.string.todo_sidebar_transparency_title),
                            summary = stringResource(R.string.todo_sidebar_transparency_summary),
                            value = alphaPercent,
                            valueRange = 0f..100f,
                            steps = 0,
                            enabled = true,
                            label = "${alphaPercent.roundToInt()}%",
                            commitOnFinish = true,
                            onValueChange = { value ->
                                val alpha = (value.coerceIn(0f, 100f) / 100f * 255f)
                                    .roundToInt().coerceIn(0, 255)
                                val argb = (prefs.sidebarBackgroundArgb and 0x00FFFFFF) or
                                    (alpha shl 24)
                                update(prefs.copy(sidebarBackgroundArgb = argb))
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("blur") {
                        SettingSwitchRow(
                            title = stringResource(R.string.todo_sidebar_blur_title),
                            subtitle = stringResource(R.string.todo_sidebar_blur_summary),
                            checked = prefs.sidebarBlurEnabled,
                            enabled = true,
                            onCheckedChange = { value ->
                                update(prefs.copy(sidebarBlurEnabled = value))
                            },
                        )
                    },
                )
                if (prefs.sidebarBlurEnabled) {
                    add(
                        settingsCardScopeItem("blur-radius") {
                            SettingsSliderRow(
                                title = stringResource(R.string.todo_sidebar_blur_radius_title),
                                summary = stringResource(R.string.todo_sidebar_blur_radius_summary),
                                value = prefs.sidebarBlurRadiusDp,
                                valueRange = 1f..64f,
                                steps = 0,
                                enabled = true,
                                label = "${prefs.sidebarBlurRadiusDp.roundToInt()} dp",
                                commitOnFinish = true,
                                onValueChange = { value ->
                                    update(
                                        prefs.copy(
                                            sidebarBlurRadiusDp = value.coerceIn(1f, 64f),
                                        ),
                                    )
                                },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("blur-scope-screen") {
                            SettingRadioRow(
                                title = stringResource(R.string.todo_sidebar_blur_scope_screen),
                                subtitle = stringResource(R.string.todo_sidebar_blur_scope_screen_summary),
                                selected = prefs.sidebarBlurScope == TodoSidebarBlurScope.SCREEN,
                                enabled = true,
                                segmentKey = "blur-scope-screen",
                                onClick = {
                                    update(prefs.copy(sidebarBlurScope = TodoSidebarBlurScope.SCREEN))
                                },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("blur-scope-sidebar") {
                            SettingRadioRow(
                                title = stringResource(R.string.todo_sidebar_blur_scope_sidebar),
                                subtitle = stringResource(R.string.todo_sidebar_blur_scope_sidebar_summary),
                                selected = prefs.sidebarBlurScope == TodoSidebarBlurScope.SIDEBAR,
                                enabled = true,
                                segmentKey = "blur-scope-sidebar",
                                onClick = {
                                    update(prefs.copy(sidebarBlurScope = TodoSidebarBlurScope.SIDEBAR))
                                },
                            )
                        },
                    )
                }
            },
        )
    }

    if (showColorPicker) {
        AnimationStyleColorPickerDialog(
            show = true,
            initialColor = prefs.sidebarBackgroundArgb,
            onDismissRequest = { showColorPicker = false },
            onColorPicked = { argb ->
                update(prefs.copy(sidebarBackgroundArgb = argb))
            },
        )
    }
}
