package com.slideindex.app.ui.miuix.theme

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.dynamiccolor.ColorSpec
import com.slideindex.app.design.AppThemeSpec
import com.slideindex.app.settings.AppColorSpec
import com.slideindex.app.settings.ThemePaletteStyle
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle as MiuixPaletteStyle

object MiuixSeedResolver {
    @SuppressLint("NewApi")
    private fun wallpaperAccent(context: Context, dark: Boolean): Int? {
        val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        return scheme.primary.toArgb()
    }

    fun customSeed(context: Context, spec: AppThemeSpec): Int =
        if (spec.dynamicColorEnabled) {
            wallpaperAccent(context, spec.dark) ?: spec.themeColorArgb
        } else {
            spec.themeColorArgb
        }

    fun materialScheme(seed: Int, spec: AppThemeSpec): ColorScheme =
        colorSchemeFromSeed(
            seedArgb = seed,
            dark = spec.dark,
            paletteStyle = spec.paletteStyle(),
            colorSpec = spec.effectiveColorSpec(),
            cmfSeedArgb = spec.cmfSeedArgb,
        )

    /**
     * 用我们自己的 DynamicScheme 生成 Miuix Colors，支持 SPEC_2026 与 CMF。
     * 映射与 miuix 的 `monetColors` 一致（见 [toMiuixColors]）。
     */
    fun miuixColors(
        seedArgb: Int,
        dark: Boolean,
        style: ThemePaletteStyle,
        colorSpec: AppColorSpec,
        cmfSeedArgb: Int,
    ): Colors =
        dynamicSchemeFromSeed(
            seedArgb = seedArgb,
            dark = dark,
            paletteStyle = style,
            colorSpec = colorSpec.effectiveForPaletteStyle(style),
            cmfSeedArgb = cmfSeedArgb,
        ).toMiuixColors(dark)

    fun miuixColors(seedArgb: Int, spec: AppThemeSpec): Colors =
        miuixColors(
            seedArgb = seedArgb,
            dark = spec.dark,
            style = spec.paletteStyle(),
            colorSpec = AppColorSpec.fromId(spec.colorSpecId),
            cmfSeedArgb = spec.cmfSeedArgb,
        )
}

private fun AppThemeSpec.paletteStyle(): ThemePaletteStyle =
    ThemePaletteStyle.fromId(paletteStyleId)

private fun AppThemeSpec.effectiveColorSpec(): AppColorSpec {
    return AppColorSpec.fromId(colorSpecId).effectiveForPaletteStyle(paletteStyle())
}

fun ThemePaletteStyle.toMiuix(): MiuixPaletteStyle = when (this) {
    ThemePaletteStyle.TONAL_SPOT -> MiuixPaletteStyle.TonalSpot
    ThemePaletteStyle.VIBRANT -> MiuixPaletteStyle.Vibrant
    ThemePaletteStyle.EXPRESSIVE -> MiuixPaletteStyle.Expressive
    ThemePaletteStyle.MONOCHROME -> MiuixPaletteStyle.Monochrome
    ThemePaletteStyle.NEUTRAL -> MiuixPaletteStyle.Neutral
    ThemePaletteStyle.FIDELITY -> MiuixPaletteStyle.Fidelity
    ThemePaletteStyle.CONTENT -> MiuixPaletteStyle.Content
    ThemePaletteStyle.RAINBOW -> MiuixPaletteStyle.Rainbow
    ThemePaletteStyle.FRUIT_SALAD -> MiuixPaletteStyle.FruitSalad
    ThemePaletteStyle.CMF -> MiuixPaletteStyle.Cmf
}

fun AppColorSpec.toMaterialKolor(): ColorSpec.SpecVersion = when (this) {
    AppColorSpec.SPEC_2021 -> ColorSpec.SpecVersion.SPEC_2021
    AppColorSpec.SPEC_2025 -> ColorSpec.SpecVersion.SPEC_2025
    AppColorSpec.SPEC_2026 -> ColorSpec.SpecVersion.SPEC_2026
}

/** CMF 固定 SPEC_2026；2025/2026 仅在支持它们的风格上生效（其余回退 2021）。 */
fun AppColorSpec.effectiveForPaletteStyle(style: ThemePaletteStyle): AppColorSpec = when {
    style == ThemePaletteStyle.CMF -> AppColorSpec.SPEC_2026
    this != AppColorSpec.SPEC_2021 && !style.supportsMiuixSpec2025() -> AppColorSpec.SPEC_2021
    else -> this
}

fun ThemePaletteStyle.supportedColorSpecs(): List<AppColorSpec> = when {
    this == ThemePaletteStyle.CMF -> listOf(AppColorSpec.SPEC_2026)
    supportsMiuixSpec2025() -> AppColorSpec.entries
    else -> listOf(AppColorSpec.SPEC_2021)
}

fun ThemePaletteStyle.supportsMiuixSpec2025(): Boolean =
    when (this) {
        ThemePaletteStyle.TONAL_SPOT,
        ThemePaletteStyle.NEUTRAL,
        ThemePaletteStyle.VIBRANT,
        ThemePaletteStyle.EXPRESSIVE,
        ThemePaletteStyle.MONOCHROME,
        ThemePaletteStyle.FIDELITY,
        ThemePaletteStyle.CONTENT,
        ThemePaletteStyle.RAINBOW,
        -> true
        ThemePaletteStyle.FRUIT_SALAD,
        ThemePaletteStyle.CMF,
        -> false
    }
