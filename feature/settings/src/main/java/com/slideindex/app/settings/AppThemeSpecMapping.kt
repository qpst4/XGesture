package com.slideindex.app.settings

import com.slideindex.app.design.AppThemeSpec

/**
 * `AppSettings` → 设计层的 [AppThemeSpec]。
 *
 * 放在 `:feature:settings` 而不是 `:app`：面板模块（`:feature:overlay-panels`）要算主题色，
 * 但不可能依赖 `:app`。`:app` 里的同名扩展只是转发，行为不变。
 */
fun AppSettings.toThemeSpec(systemDark: Boolean): AppThemeSpec = AppThemeSpec(
    customColorEnabled = customColorEnabled,
    themeColorArgb = themeColorArgb,
    cmfSeedArgb = cmfSeedArgb,
    dynamicColorEnabled = dynamicColorEnabled,
    paletteStyleId = themePaletteStyleId,
    colorSpecId = themeColorSpecId,
    darkBackgroundStyleId = darkBackgroundStyleId,
    dark = AppThemeMode.fromId(themeModeId).resolveIsDark(systemDark),
)

/**
 * 与 [AppSettings.toThemeSpec] 同口径，供只订阅了 `overlaySettings` 切片的调用方算强调色。
 *
 * 注意两边字段要一起改，否则同一套主题设置会因入口不同得到不同色。
 */
fun OverlaySettings.toThemeSpec(systemDark: Boolean): AppThemeSpec = AppThemeSpec(
    customColorEnabled = customColorEnabled,
    themeColorArgb = themeColorArgb,
    cmfSeedArgb = cmfSeedArgb,
    dynamicColorEnabled = dynamicColorEnabled,
    paletteStyleId = themePaletteStyleId,
    colorSpecId = themeColorSpecId,
    darkBackgroundStyleId = darkBackgroundStyleId,
    dark = AppThemeMode.fromId(themeModeId).resolveIsDark(systemDark),
)
