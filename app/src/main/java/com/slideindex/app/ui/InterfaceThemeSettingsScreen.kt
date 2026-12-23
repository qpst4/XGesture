package com.slideindex.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.design.AppThemeSpec
import com.slideindex.app.settings.AppColorSpec
import com.slideindex.app.settings.AppThemeMode
import com.slideindex.app.settings.BottomNavMode
import com.slideindex.app.settings.BottomNavStyle
import com.slideindex.app.settings.DarkBackgroundStyle
import com.slideindex.app.settings.HomeMainSettings
import com.slideindex.app.settings.ThemePaletteStyle
import com.slideindex.app.settings.TopAppBarBlurStyle
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixGlassBackNavigationIcon
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.themeAppearanceSettingsCardItems
import com.slideindex.app.ui.miuix.theme.MiuixSeedResolver
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun InterfaceThemeSettingsScreen(
    settings: HomeMainSettings,
    onBack: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onCustomColorChange: (Boolean) -> Unit,
    onDarkBackgroundStyleChange: (DarkBackgroundStyle) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onThemeColorChange: (Int) -> Unit,
    onCmfSeedColorChange: (Int) -> Unit,
    onThemePaletteStyleChange: (ThemePaletteStyle) -> Unit,
    onThemeColorSpecChange: (AppColorSpec) -> Unit,
    onBottomNavStyleChange: (BottomNavStyle) -> Unit,
    onBottomNavModeChange: (BottomNavMode) -> Unit,
    onBottomNavGlassEnabledChange: (Boolean) -> Unit,
    onBottomNavBlurRadiusChange: (Float) -> Unit,
    onTopAppBarBlurStyleChange: (TopAppBarBlurStyle) -> Unit,
    onUiDensityScaleChange: (Float) -> Unit,
    onSettingIconPlateEnabledChange: (Boolean) -> Unit,
    onBottomNavBlurPreviewChange: (Float) -> Unit = {},
    onBottomNavBlurPreviewStop: () -> Unit = {},
) {
    val themeMode = AppThemeMode.fromId(settings.themeModeId)
    val darkTheme = themeMode.resolveIsDark(isSystemInDarkTheme())
    val themeSections = themeAppearanceSettingsCardItems(
        darkTheme = darkTheme,
        customColorEnabled = settings.customColorEnabled,
        darkBackgroundStyleId = settings.darkBackgroundStyleId,
        dynamicColorEnabled = settings.dynamicColorEnabled,
        themeColorArgb = settings.themeColorArgb,
        cmfSeedArgb = settings.cmfSeedArgb,
        paletteStyleId = settings.themePaletteStyleId,
        themeColorSpecId = settings.themeColorSpecId,
        bottomNavStyleId = settings.bottomNavStyleId,
        bottomNavModeId = settings.bottomNavModeId,
        bottomNavGlassEnabled = settings.bottomNavGlassEnabled,
        bottomNavBlurRadiusDp = settings.bottomNavBlurRadiusDp,
        topAppBarBlurStyleId = settings.topAppBarBlurStyleId,
        uiDensityScale = settings.uiDensityScale,
        onCustomColorChange = onCustomColorChange,
        onDarkBackgroundStyleChange = onDarkBackgroundStyleChange,
        onDynamicColorChange = onDynamicColorChange,
        onThemeColorChange = onThemeColorChange,
        onCmfSeedColorChange = onCmfSeedColorChange,
        onPaletteStyleChange = onThemePaletteStyleChange,
        onThemeColorSpecChange = onThemeColorSpecChange,
        onBottomNavStyleChange = onBottomNavStyleChange,
        onBottomNavModeChange = onBottomNavModeChange,
        onBottomNavGlassEnabledChange = onBottomNavGlassEnabledChange,
        onBottomNavBlurRadiusChange = onBottomNavBlurRadiusChange,
        onTopAppBarBlurStyleChange = onTopAppBarBlurStyleChange,
        onUiDensityScaleChange = onUiDensityScaleChange,
        onBottomNavBlurPreviewChange = onBottomNavBlurPreviewChange,
        onBottomNavBlurPreviewStop = onBottomNavBlurPreviewStop,
    )
    val themeAppearanceItems = listOf(
        settingsCardScopeItem("theme-mode-system") {
            SettingSwitchRow(
                title = stringResource(R.string.theme_mode_system),
                checked = themeMode == AppThemeMode.SYSTEM,
                enabled = true,
                onCheckedChange = { followSystem ->
                    when {
                        followSystem -> onThemeModeChange(AppThemeMode.SYSTEM)
                        darkTheme -> onThemeModeChange(AppThemeMode.DARK)
                        else -> onThemeModeChange(AppThemeMode.LIGHT)
                    }
                },
            )
        },
    ) + themeSections.theme
    val iconPlateItems = listOf(
        settingsCardScopeItem("page-leading-icon-plate") {
            SettingSwitchRow(
                title = stringResource(R.string.setting_icon_plate_enabled),
                checked = settings.settingIconPlateEnabled,
                enabled = true,
                onCheckedChange = onSettingIconPlateEnabledChange,
            )
        },
    )

    MiuixListScaffold(
        title = stringResource(R.string.interface_theme_title),
        navigationIcon = { MiuixGlassBackNavigationIcon(onBack) },
    ) {
        item(key = "theme_mode_previews") {
            ThemeModePreviews(
                settings = settings,
                selectedDark = darkTheme,
                onThemeModeChange = onThemeModeChange,
            )
        }
        groupedCardItems(
            keyPrefix = "interface_theme_theme",
            items = themeAppearanceItems,
        )
        groupedCardItems(
            keyPrefix = "interface_theme_navigation",
            items = themeSections.navigation,
        )
        groupedCardItems(
            keyPrefix = "interface_theme_density_scale",
            items = themeSections.densityScale,
        )
        groupedCardItems(
            keyPrefix = "interface_theme_icon_plate",
            items = iconPlateItems,
        )
    }
}

@Composable
private fun ThemeModePreviews(
    settings: HomeMainSettings,
    selectedDark: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
) {
    val lightColors = rememberThemePreviewColors(settings, dark = false)
    val darkColors = rememberThemePreviewColors(settings, dark = true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeModePreviewCard(
            title = stringResource(R.string.theme_mode_light),
            dark = false,
            colors = lightColors,
            selected = !selectedDark,
            onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
            modifier = Modifier.weight(1f),
        )
        ThemeModePreviewCard(
            title = stringResource(R.string.theme_mode_dark),
            dark = true,
            colors = darkColors,
            selected = selectedDark,
            onClick = { onThemeModeChange(AppThemeMode.DARK) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun rememberThemePreviewColors(
    settings: HomeMainSettings,
    dark: Boolean,
): Colors? {
    if (!settings.customColorEnabled) {
        return null
    }
    val context = LocalContext.current
    val spec = AppThemeSpec(
        customColorEnabled = true,
        themeColorArgb = settings.themeColorArgb,
        cmfSeedArgb = settings.cmfSeedArgb,
        dynamicColorEnabled = settings.dynamicColorEnabled,
        paletteStyleId = settings.themePaletteStyleId,
        colorSpecId = settings.themeColorSpecId,
        darkBackgroundStyleId = settings.darkBackgroundStyleId,
        dark = dark,
    )
    val seedArgb = remember(context, spec) { MiuixSeedResolver.customSeed(context, spec) }
    return remember(seedArgb, spec) { MiuixSeedResolver.miuixColors(seedArgb, spec) }
}

@Composable
private fun ThemeModePreviewCard(
    title: String,
    dark: Boolean,
    colors: Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MiuixTheme.colorScheme.primary
    CardSegment(
        isFirst = true,
        isLast = true,
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        color = Color.Transparent,
        outerHorizontalPadding = 0.dp,
        insidePadding = PaddingValues(vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(
                    width = 3.dp,
                    color = if (selected) accent else Color.Transparent,
                    cornerRadius = 26.dp,
                )
                .padding(6.dp),
        ) {
            ThemeModeIllustration(
                dark = dark,
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            text = title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            color = if (selected) accent else MiuixTheme.colorScheme.onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(
    dark: Boolean,
    colors: Colors?,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .squircleClip(20.dp)
            .drawWithCache {
                val bgBrush = if (colors == null) {
                    Brush.verticalGradient(ThemeIllustrationGradientColors)
                } else {
                    null
                }
                val bgColor = colors?.background ?: Color.Unspecified
                val defaultPanelColor = if (dark) {
                    ThemeIllustrationDarkPanelColor
                } else {
                    ThemeIllustrationLightPanelColor
                }
                val defaultLineColor = if (dark) {
                    ThemeIllustrationDarkLineColor
                } else {
                    ThemeIllustrationLightLineColor
                }
                val accentPanelColor = colors?.secondaryContainerVariant ?: defaultPanelColor
                val accentLineColor = colors?.onSecondaryContainerVariant ?: defaultLineColor
                val panelColor = colors?.surfaceContainer ?: defaultPanelColor
                val lineColor = colors?.onSurfaceContainer ?: defaultLineColor
                onDrawBehind {
                    if (bgBrush != null) {
                        drawRect(brush = bgBrush)
                    } else {
                        drawRect(color = bgColor)
                    }
                    val illustrationWidth = size.width
                    val start = (size.width - illustrationWidth) / 2f
                    val unitX = illustrationWidth / 680f
                    val unitY = size.height / 680f
                    val cornerUnit = minOf(unitX, unitY)
                    val panelSize = Size(584f * unitX, 176f * unitY)
                    val panelCorner = CornerRadius(44f * cornerUnit)
                    val lineCorner = CornerRadius(12f * cornerUnit)
                    val lineX = start + 112f * unitX
                    val lineH = 24f * unitY
                    for (i in ThemeIllustrationRowTops.indices) {
                        val top = ThemeIllustrationRowTops[i]
                        val rowLineColor = if (i == 0) accentLineColor else lineColor
                        drawRoundRect(
                            color = if (i == 0) accentPanelColor else panelColor,
                            topLeft = Offset(start + 48f * unitX, top * unitY),
                            size = panelSize,
                            cornerRadius = panelCorner,
                        )
                        for (j in ThemeIllustrationLineOffsets.indices) {
                            drawRoundRect(
                                color = rowLineColor,
                                topLeft = Offset(
                                    lineX,
                                    (top + ThemeIllustrationLineOffsets[j]) * unitY,
                                ),
                                size = Size(ThemeIllustrationLineWidths[j] * unitX, lineH),
                                cornerRadius = lineCorner,
                            )
                        }
                    }
                }
            },
    )
}

private val ThemeIllustrationGradientColors = listOf(Color(0xFF406EFF), Color(0xFF55B9FA))
private val ThemeIllustrationLightPanelColor = Color.White.copy(alpha = 0.2f)
private val ThemeIllustrationDarkPanelColor = Color.Black.copy(alpha = 0.2f)
private val ThemeIllustrationLightLineColor = Color(0xFF285ABC).copy(alpha = 0.6f)
private val ThemeIllustrationDarkLineColor = Color.White.copy(alpha = 0.35f)
private val ThemeIllustrationRowTops = floatArrayOf(148f, 356f)
private val ThemeIllustrationLineOffsets = floatArrayOf(52f, 100f)
private val ThemeIllustrationLineWidths = floatArrayOf(460f, 312f)
