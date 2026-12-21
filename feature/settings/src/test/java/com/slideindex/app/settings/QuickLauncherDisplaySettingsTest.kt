package com.slideindex.app.settings

import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickLauncherDisplaySettingsTest {
    @Test
    fun legacyBackgroundOpacityPercent_matchesOldFormulaAtDefaultPanelOpacity() {
        assertEquals(84, QuickLauncherDisplaySettings.legacyBackgroundOpacityPercent(0.95f))
    }

    @Test
    fun backgroundAlphaArgb_mapsPercentToArgbChannel() {
        assertEquals(214, QuickLauncherDisplaySettings.backgroundAlphaArgb(84))
        assertEquals(255, QuickLauncherDisplaySettings.backgroundAlphaArgb(100))
        assertEquals(51, QuickLauncherDisplaySettings.backgroundAlphaArgb(20))
    }

    @Test
    fun coerceIconShape_mapsUnknownAndLegacyRoundedToDefault() {
        assertEquals(
            QuickLauncherDisplaySettings.ICON_SHAPE_DEFAULT,
            QuickLauncherDisplaySettings.coerceIconShape(-1),
        )
        assertEquals(
            QuickLauncherDisplaySettings.ICON_SHAPE_DEFAULT,
            QuickLauncherDisplaySettings.coerceIconShape(
                QuickLauncherDisplaySettings.ICON_SHAPE_ROUNDED_LEGACY,
            ),
        )
        assertEquals(
            QuickLauncherDisplaySettings.ICON_SHAPE_ADAPTIVE,
            QuickLauncherDisplaySettings.coerceIconShape(
                QuickLauncherDisplaySettings.ICON_SHAPE_ADAPTIVE,
            ),
        )
    }

    @Test
    fun defaults_useTunedAppearanceValues() {
        val defaults = QuickLauncherDisplaySettings()
        assertEquals(38, defaults.iconSizeDp)
        assertEquals(QuickLauncherDisplaySettings.ICON_SHAPE_DEFAULT, defaults.iconShape)
        assertEquals(63, defaults.backgroundOpacityPercent)
        assertEquals(16, defaults.blurRadiusDp)
        // 操作栏默认显示：关掉它是显式选择，不能让老用户升级后工具栏凭空消失。
        assertEquals(true, defaults.showToolbar)
        // 图标名称默认显示：保持升级前观感，隐藏名称是显式选择。
        assertEquals(true, defaults.showLabels)
        // 右侧镜像默认开启：维持历史设计，老用户升级后右侧面板不会突然反排。
        assertEquals(true, defaults.mirrorOnRightSide)
        // 循环翻页默认开启；关掉后回到首尾有边界的旧翻页。
        assertEquals(true, defaults.cyclicPaging)
    }

    @Test
    fun blurConstants_matchTunedDefaults() {
        assertEquals(0, QuickLauncherDisplaySettings.MIN_BLUR_RADIUS_DP)
        assertEquals(150, QuickLauncherDisplaySettings.MAX_BLUR_RADIUS_DP)
        assertEquals(
            QuickLauncherDisplaySettings.DEFAULT_BLUR_RADIUS_DP,
            QuickLauncherDisplaySettings().blurRadiusDp,
        )
    }

    @Test
    fun fromPreferences_showLabelsDefaultsTrueAndReadsStoredValue() {
        assertEquals(true, QuickLauncherDisplaySettings.fromPreferences(preferencesOf()).showLabels)
        assertEquals(
            false,
            QuickLauncherDisplaySettings.fromPreferences(
                preferencesOf(SettingsPreferenceKeys.QUICK_LAUNCHER_SHOW_LABELS to false),
            ).showLabels,
        )
    }

    @Test
    fun fromPreferences_cyclicPagingDefaultsTrueAndReadsStoredValue() {
        assertEquals(true, QuickLauncherDisplaySettings.fromPreferences(preferencesOf()).cyclicPaging)
        assertEquals(
            false,
            QuickLauncherDisplaySettings.fromPreferences(
                preferencesOf(SettingsPreferenceKeys.QUICK_LAUNCHER_CYCLIC_PAGING to false),
            ).cyclicPaging,
        )
    }
}
