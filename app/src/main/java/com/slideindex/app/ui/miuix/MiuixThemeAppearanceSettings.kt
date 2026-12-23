package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.design.AppThemeSpec
import com.slideindex.app.settings.AppColorSpec
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.BottomNavBlurDefaults
import com.slideindex.app.settings.BottomNavMode
import com.slideindex.app.settings.BottomNavStyle
import com.slideindex.app.settings.DarkBackgroundStyle
import com.slideindex.app.settings.ThemePaletteStyle
import com.slideindex.app.settings.ThemeSeedColors
import com.slideindex.app.settings.TopAppBarBlurStyle
import com.slideindex.app.settings.UiDensityScaleLimits
import com.slideindex.app.ui.miuix.theme.MiuixSeedResolver
import com.slideindex.app.ui.miuix.theme.effectiveForPaletteStyle
import com.slideindex.app.ui.miuix.theme.supportedColorSpecs
import com.slideindex.app.ui.miuix.theme.supportsMiuixSpec2025
import com.slideindex.app.ui.miuix.MiuixGlassDropdownPreference
import com.slideindex.app.ui.settings.components.settingsCardItem
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun themeAppearanceSettingsCardItems(
    darkTheme: Boolean,
    customColorEnabled: Boolean,
    darkBackgroundStyleId: Int,
    dynamicColorEnabled: Boolean,
    themeColorArgb: Int,
    cmfSeedArgb: Int,
    paletteStyleId: Int,
    themeColorSpecId: Int,
    bottomNavStyleId: Int,
    bottomNavModeId: Int,
    bottomNavGlassEnabled: Boolean,
    bottomNavBlurRadiusDp: Float,
    topAppBarBlurStyleId: Int,
    uiDensityScale: Float,
    onCustomColorChange: (Boolean) -> Unit,
    onDarkBackgroundStyleChange: (DarkBackgroundStyle) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onThemeColorChange: (Int) -> Unit,
    onCmfSeedColorChange: (Int) -> Unit,
    onPaletteStyleChange: (ThemePaletteStyle) -> Unit,
    onThemeColorSpecChange: (AppColorSpec) -> Unit,
    onBottomNavStyleChange: (BottomNavStyle) -> Unit,
    onBottomNavModeChange: (BottomNavMode) -> Unit,
    onBottomNavGlassEnabledChange: (Boolean) -> Unit,
    onBottomNavBlurRadiusChange: (Float) -> Unit,
    onTopAppBarBlurStyleChange: (TopAppBarBlurStyle) -> Unit,
    onUiDensityScaleChange: (Float) -> Unit,
    onBottomNavBlurPreviewChange: (Float) -> Unit = {},
    onBottomNavBlurPreviewStop: () -> Unit = {},
): ThemeAppearanceCards {
    val darkBackgroundStyle = DarkBackgroundStyle.fromId(darkBackgroundStyleId)
    val paletteStyle = ThemePaletteStyle.fromId(paletteStyleId)
    val colorSpec = AppColorSpec.fromId(themeColorSpecId)
    val bottomNavStyle = BottomNavStyle.fromId(bottomNavStyleId)
    val bottomNavMode = BottomNavMode.fromId(bottomNavModeId)
    val topAppBarBlurStyle = TopAppBarBlurStyle.fromId(topAppBarBlurStyleId)
    val spec2025Supported = paletteStyle.supportsMiuixSpec2025()
    val specEntries = paletteStyle.supportedColorSpecs()
    val effectiveColorSpec = colorSpec.effectiveForPaletteStyle(paletteStyle)
    val context = LocalContext.current
    val themeSpec = AppThemeSpec(
        customColorEnabled = customColorEnabled,
        themeColorArgb = themeColorArgb,
        cmfSeedArgb = cmfSeedArgb,
        dynamicColorEnabled = dynamicColorEnabled,
        paletteStyleId = paletteStyleId,
        colorSpecId = themeColorSpecId,
        darkBackgroundStyleId = darkBackgroundStyleId,
        dark = darkTheme,
    )
    val wallpaperSeedArgb = remember(darkTheme, context) {
        MiuixSeedResolver.customSeed(context, themeSpec.copy(dynamicColorEnabled = true))
    }
    val currentSeedArgb = if (dynamicColorEnabled) wallpaperSeedArgb else themeColorArgb
    val stylePreviewColors = LinkedHashMap<ThemePaletteStyle, List<Color>>()
    for (style in ThemePaletteStyle.entries) {
        stylePreviewColors[style] =
            rememberThemePreviewColors(
                seedArgb = currentSeedArgb,
                darkTheme = darkTheme,
                style = style,
                colorSpec = colorSpec,
                cmfSeedArgb = cmfSeedArgb,
            )
    }
    val hasLegacyAccent = !dynamicColorEnabled && themeColorArgb !in ThemeSeedColors.presets
    val accentPreviewColors = mutableListOf<List<Color>>()
    accentPreviewColors += rememberThemePreviewColors(
        wallpaperSeedArgb, darkTheme, paletteStyle, effectiveColorSpec, cmfSeedArgb,
    )
    for (argb in ThemeSeedColors.presets) {
        accentPreviewColors += rememberThemePreviewColors(
            argb, darkTheme, paletteStyle, effectiveColorSpec, cmfSeedArgb,
        )
    }
    if (hasLegacyAccent) {
        accentPreviewColors += rememberThemePreviewColors(
            themeColorArgb, darkTheme, paletteStyle, effectiveColorSpec, cmfSeedArgb,
        )
    }
    val accentLabels = buildList {
        add(stringResource(R.string.theme_accent_default))
        ThemeSeedColors.presets.forEach { argb ->
            add(stringResource(themeSeedLabelRes(argb)))
        }
        if (hasLegacyAccent) add(stringResource(R.string.theme_accent_legacy))
    }
    val accentOptions = accentLabels.mapIndexed { index, label ->
        ThemePreviewOption(label = label, colors = accentPreviewColors[index])
    }
    val accentSelectedIndex = when {
        dynamicColorEnabled -> 0
        hasLegacyAccent -> accentOptions.lastIndex
        else -> 1 + ThemeSeedColors.presets.indexOf(themeColorArgb).coerceAtLeast(0)
    }
    val cmfSeedValues = remember { listOf(AppSettings.DEFAULT_CMF_SEED_COLOR) + ThemeSeedColors.presets }
    val cmfSeedPreviewColors = mutableListOf<List<Color>>()
    if (paletteStyle == ThemePaletteStyle.CMF) {
        for (value in cmfSeedValues) {
            cmfSeedPreviewColors += rememberThemePreviewColors(
                seedArgb = currentSeedArgb,
                darkTheme = darkTheme,
                style = ThemePaletteStyle.CMF,
                colorSpec = AppColorSpec.SPEC_2026,
                cmfSeedArgb = value,
            )
        }
    }

    val themeItems = buildList {
        add(
            settingsCardItem("theme-custom-color") {
                MiuixExpandableSwitchRow(
                    title = stringResource(R.string.theme_custom_color),
                    checked = customColorEnabled,
                    onCheckedChange = onCustomColorChange,
                ) {
                    MiuixThemePreviewDropdownPreference(
                        title = stringResource(R.string.theme_accent_title),
                        summary = null,
                        options = accentOptions,
                        selectedIndex = accentSelectedIndex,
                        onSelected = { index ->
                            when {
                                index == 0 -> onDynamicColorChange(true)
                                index <= ThemeSeedColors.presets.size -> {
                                    onThemeColorChange(ThemeSeedColors.presets[index - 1])
                                    if (dynamicColorEnabled) onDynamicColorChange(false)
                                }
                                else -> Unit // 旧版遗留的当前颜色，不改变任何值
                            }
                        },
                    )
                    val paletteEntries = ThemePaletteStyle.entries
                    val paletteOptions = paletteEntries.map { style ->
                        ThemePreviewOption(
                            label = stringResource(style.labelRes()),
                            colors = stylePreviewColors.getValue(style),
                        )
                    }
                    MiuixThemePreviewDropdownPreference(
                        title = stringResource(R.string.theme_palette_style),
                        summary = null,
                        options = paletteOptions,
                        selectedIndex = paletteEntries.indexOf(paletteStyle).coerceAtLeast(0),
                        onSelected = { index ->
                            onPaletteStyleChange(paletteEntries[index])
                        },
                    )
                    if (paletteStyle == ThemePaletteStyle.CMF) {
                        val cmfSeedOptions = cmfSeedValues.mapIndexed { index, value ->
                            ThemePreviewOption(
                                label = if (index == 0) {
                                    stringResource(R.string.theme_cmf_seed_default)
                                } else {
                                    stringResource(themeSeedLabelRes(value))
                                },
                                colors = cmfSeedPreviewColors[index],
                            )
                        }
                        MiuixThemePreviewDropdownPreference(
                            title = stringResource(R.string.theme_cmf_seed_title),
                            summary = stringResource(R.string.theme_cmf_seed_desc),
                            options = cmfSeedOptions,
                            selectedIndex = cmfSeedValues.indexOf(cmfSeedArgb).coerceAtLeast(0),
                            onSelected = { index -> onCmfSeedColorChange(cmfSeedValues[index]) },
                        )
                    }
                    val colorSpecLockedTo2026 = paletteStyle == ThemePaletteStyle.CMF
                    MiuixGlassDropdownPreference(
                        title = stringResource(R.string.theme_color_spec),
                        summary = if (!spec2025Supported && !colorSpecLockedTo2026) {
                            stringResource(R.string.theme_color_spec_2025_unsupported)
                        } else {
                            null
                        },
                        items = specEntries.map { stringResource(it.labelRes()) },
                        selectedIndex = specEntries.indexOf(effectiveColorSpec).coerceAtLeast(0),
                        enabled = !colorSpecLockedTo2026 && specEntries.size > 1,
                        onSelectedIndexChange = { index -> onThemeColorSpecChange(specEntries[index]) },
                    )
                }
            },
        )
        val darkBackgroundEntries = DarkBackgroundStyle.entries
        add(
            settingsCardItem("theme-dark-background") {
                MiuixGlassDropdownPreference(
                    title = stringResource(R.string.theme_dark_background),
                    items = darkBackgroundEntries.map { stringResource(it.labelRes()) },
                    selectedIndex = darkBackgroundEntries.indexOf(darkBackgroundStyle).coerceAtLeast(0),
                    enabled = !customColorEnabled,
                    onSelectedIndexChange = { index ->
                        onDarkBackgroundStyleChange(darkBackgroundEntries[index])
                    },
                )
            },
        )
    }

    val navigationItems = buildList {
        if (isRuntimeShaderSupported()) {
            val topAppBarBlurStyleEntries = TopAppBarBlurStyle.entries
            add(
                settingsCardItem("top-app-bar-blur-style") {
                    MiuixGlassDropdownPreference(
                        title = stringResource(R.string.top_app_bar_blur_style),
                        items = topAppBarBlurStyleEntries.map { stringResource(it.labelRes()) },
                        selectedIndex = topAppBarBlurStyleEntries.indexOf(topAppBarBlurStyle).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            onTopAppBarBlurStyleChange(topAppBarBlurStyleEntries[index])
                        },
                    )
                },
            )
        }
        add(
            settingsCardItem("bottom-nav-style") {
                BottomNavStyleModeDropdownPreference(
                    title = stringResource(R.string.bottom_nav_style),
                    bottomNavStyle = bottomNavStyle,
                    bottomNavMode = bottomNavMode,
                    onBottomNavStyleChange = onBottomNavStyleChange,
                    onBottomNavModeChange = onBottomNavModeChange,
                )
            },
        )
        add(
            settingsCardItem("bottom-nav-glass") {
                MiuixExpandableSwitchRow(
                    title = stringResource(R.string.bottom_nav_glass_enabled),
                    checked = bottomNavGlassEnabled,
                    onCheckedChange = onBottomNavGlassEnabledChange,
                ) {
                    MiuixSliderRow(
                        title = stringResource(R.string.bottom_nav_blur_radius),
                        value = bottomNavBlurRadiusDp,
                        valueRange = BottomNavBlurDefaults.MIN_RADIUS_DP..BottomNavBlurDefaults.MAX_RADIUS_DP,
                        steps = (BottomNavBlurDefaults.MAX_RADIUS_DP - BottomNavBlurDefaults.MIN_RADIUS_DP).roundToInt(),
                        enabled = bottomNavGlassEnabled,
                        formatLabel = { "${it.roundToInt()} dp" },
                        commitOnFinish = true,
                        triggersLayoutPreview = true,
                        onLayoutPreviewValueChange = onBottomNavBlurPreviewChange,
                        onLayoutPreviewStop = onBottomNavBlurPreviewStop,
                        onValueChange = onBottomNavBlurRadiusChange,
                    )
                }
            },
        )
    }
    val densityScaleItems = listOf(
        settingsCardItem("theme-ui-density-scale") {
            MiuixDensityScalePreference(
                densityScale = uiDensityScale,
                onDensityScaleChange = onUiDensityScaleChange,
            )
        },
    )
    return ThemeAppearanceCards(
        theme = themeItems,
        navigation = navigationItems,
        densityScale = densityScaleItems,
    )
}

/** 主题与外观页的卡片分组：主题/配色、导航栏样式、界面缩放。 */
data class ThemeAppearanceCards(
    val theme: List<CardItem>,
    val navigation: List<CardItem>,
    val densityScale: List<CardItem>,
)

/**
 * 底栏样式与底栏内容的共用下拉：行外观保持「标题 + 当前样式 + 箭头」，
 * 弹出层内用分割线分成两组（样式 / 内容）；选择后菜单保持展开，可连续改完两项。
 */
@Composable
private fun BottomNavStyleModeDropdownPreference(
    title: String,
    bottomNavStyle: BottomNavStyle,
    bottomNavMode: BottomNavMode,
    onBottomNavStyleChange: (BottomNavStyle) -> Unit,
    onBottomNavModeChange: (BottomNavMode) -> Unit,
) {
    val backdrop = LocalMiuixPageBackdrop.current ?: LocalMiuixScreenBackdrop.current
    val sizing = rememberAutoGlassPopupSizing(
        BottomNavStyle.entries.size + BottomNavMode.entries.size + 1,
    )
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }

    BasicComponent(
        modifier = Modifier.onGloballyPositioned { anchorBounds = it.boundsInWindow() },
        title = title,
        onClick = { expanded = true },
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(bottomNavStyle.labelRes()),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .weight(1f, fill = false),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    textAlign = TextAlign.End,
                )
                DropdownArrowEndAction(
                    actionColor = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    )
    TopLayer {
        GlassDropdownPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
            anchorBounds = anchorBounds,
            backdrop = backdrop,
            sizing = sizing,
        ) {
            BottomNavStyle.entries.forEach { style ->
                GlassPopupItem(
                    text = stringResource(style.labelRes()),
                    selected = style == bottomNavStyle,
                    onClick = { onBottomNavStyleChange(style) },
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MiuixTheme.colorScheme.dividerLine,
            )
            BottomNavMode.entries.forEach { mode ->
                GlassPopupItem(
                    text = stringResource(mode.labelRes()),
                    selected = mode == bottomNavMode,
                    onClick = { onBottomNavModeChange(mode) },
                )
            }
        }
    }
}

/**
 * 界面缩放：照 miuix 示例 ThemeSettingsPage 的 Global Scale 做。
 * ArrowPreference 行 + 常驻 Slider；点行弹玻璃百分比输入框，可直接输入精确值。
 */
@Composable
private fun MiuixDensityScalePreference(
    densityScale: Float,
    onDensityScaleChange: (Float) -> Unit,
) {
    var densityScaleDraft by remember {
        mutableFloatStateOf(UiDensityScaleLimits.scaleToPercent(densityScale).roundToInt().toFloat())
    }
    var showDensityScaleDialog by remember { mutableStateOf(false) }
    val densityScaleTextState = rememberTextFieldState()

    LaunchedEffect(densityScale) {
        densityScaleDraft = UiDensityScaleLimits.scaleToPercent(densityScale).roundToInt().toFloat()
    }

    fun updateDensityScale(percent: Float) {
        val nextPercent = percent.roundToInt().coerceIn(
            UiDensityScaleLimits.MIN_PERCENT,
            UiDensityScaleLimits.MAX_PERCENT,
        )
        val nextScale = UiDensityScaleLimits.percentToScale(nextPercent.toFloat())
        densityScaleDraft = nextScale * 100f
        onDensityScaleChange(nextScale)
    }

    ArrowPreference(
        title = stringResource(R.string.theme_ui_density_scale),
        endActions = {
            Text(
                text = stringResource(
                    R.string.theme_ui_density_scale_value,
                    densityScaleDraft.roundToInt(),
                ),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
        bottomAction = {
            Slider(
                value = densityScaleDraft.coerceIn(
                    UiDensityScaleLimits.MIN_PERCENT.toFloat(),
                    UiDensityScaleLimits.MAX_PERCENT.toFloat(),
                ),
                onValueChange = { value -> densityScaleDraft = value },
                modifier = Modifier.fillMaxWidth(),
                valueRange = UiDensityScaleLimits.MIN_PERCENT.toFloat()..UiDensityScaleLimits.MAX_PERCENT.toFloat(),
                onValueChangeFinished = { updateDensityScale(densityScaleDraft) },
                showKeyPoints = true,
                keyPoints = UiDensityScaleLimits.KEY_POINT_PERCENTS,
                magnetThreshold = 0.01f,
                hapticEffect = SliderDefaults.SliderHapticEffect.Step,
            )
        },
        onClick = {
            densityScaleTextState.setTextAndPlaceCursorAtEnd(densityScaleDraft.roundToInt().toString())
            showDensityScaleDialog = true
        },
        holdDownState = showDensityScaleDialog,
    )

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(showDensityScaleDialog) {
        if (showDensityScaleDialog) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    MiuixAdaptiveDialog(
        show = showDensityScaleDialog,
        title = stringResource(R.string.theme_ui_density_scale),
        summary = stringResource(R.string.theme_ui_density_scale_desc),
        onDismissRequest = { showDensityScaleDialog = false },
        actions = listOf(
            MiuixDialogAction(
                text = stringResource(R.string.cancel),
                onClick = { showDensityScaleDialog = false },
            ),
            MiuixDialogAction(
                text = stringResource(R.string.confirm),
                onClick = {
                    val percent = densityScaleTextState.text.toString().toIntOrNull()?.toFloat()
                        ?: densityScaleDraft
                    updateDensityScale(percent)
                    showDensityScaleDialog = false
                },
                primary = true,
            ),
        ),
    ) {
        GlassTextField(
            state = densityScaleTextState,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            inputTransformation = DigitsOnlyTransformation.maxLengthReject(3),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            trailingIcon = {
                Text(
                    text = "%",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            },
        )
    }
}

private val DigitsOnlyTransformation = InputTransformation {
    if (!asCharSequence().all { it.isDigit() }) revertAllChanges()
}

/**
 * 用真正生成主题的同一套输入，算出某个 (种子, 风格, 规格, 明暗) 下的预览三点。
 * 与 ModuleTheme 的 Miuix 分支保持同源：同一个 MiuixSeedResolver.miuixColors。
 */
@Composable
private fun rememberThemePreviewColors(
    seedArgb: Int,
    darkTheme: Boolean,
    style: ThemePaletteStyle,
    colorSpec: AppColorSpec,
    cmfSeedArgb: Int,
): List<Color> {
    val colors = remember(seedArgb, darkTheme, style, colorSpec, cmfSeedArgb) {
        MiuixSeedResolver.miuixColors(
            seedArgb = seedArgb,
            dark = darkTheme,
            style = style,
            colorSpec = colorSpec,
            cmfSeedArgb = cmfSeedArgb,
        )
    }
    return listOf(colors.primary, colors.secondary, colors.tertiaryContainer)
}

/** [ThemeSeedColors.presets] 的显示名；新增/打乱预设时这里也要跟着改。 */
private fun themeSeedLabelRes(argb: Int): Int = when (argb) {
    0xFFF44336.toInt() -> R.string.theme_seed_color_red
    0xFFE91E63.toInt() -> R.string.theme_seed_color_pink
    0xFF9C27B0.toInt() -> R.string.theme_seed_color_purple
    0xFF673AB7.toInt() -> R.string.theme_seed_color_deep_purple
    0xFF3F51B5.toInt() -> R.string.theme_seed_color_indigo
    0xFF2196F3.toInt() -> R.string.theme_seed_color_blue
    0xFF03A9F4.toInt() -> R.string.theme_seed_color_light_blue
    0xFF00BCD4.toInt() -> R.string.theme_seed_color_cyan
    0xFF009688.toInt() -> R.string.theme_seed_color_teal
    0xFF4CAF50.toInt() -> R.string.theme_seed_color_green
    0xFF8BC34A.toInt() -> R.string.theme_seed_color_light_green
    0xFFCDDC39.toInt() -> R.string.theme_seed_color_lime
    0xFFFFEB3B.toInt() -> R.string.theme_seed_color_yellow
    0xFFFFC107.toInt() -> R.string.theme_seed_color_amber
    0xFFFF9800.toInt() -> R.string.theme_seed_color_orange
    0xFFFF5722.toInt() -> R.string.theme_seed_color_deep_orange
    0xFF795548.toInt() -> R.string.theme_seed_color_brown
    0xFF9E9E9E.toInt() -> R.string.theme_seed_color_grey
    0xFF607D8B.toInt() -> R.string.theme_seed_color_blue_grey
    0xFFFF9CA8.toInt() -> R.string.theme_seed_color_rose
    else -> R.string.theme_seed_color
}
