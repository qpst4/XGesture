package com.slideindex.app.ui.icon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.slideindex.app.R

enum class AppIconTheme(
    val id: Int,
    val titleRes: Int,
    val descRes: Int,
    val iconRes: Int,
    val componentSimpleName: String,
    /** 关于页 hero 用的单色线稿；由页面 tint 成主题前景色，所以只画几何、不写颜色。 */
    val heroRes: Int,
) {
    // id 取 4 而不是 0：0 是老用户已经存进 SharedPreferences 的紫罗兰，换掉会让他们的图标被动变色。
    LIME(
        id = 4,
        titleRes = R.string.app_icon_lime,
        descRes = R.string.app_icon_lime_desc,
        iconRes = R.drawable.ic_launcher_preview_lime,
        componentSimpleName = "MainActivityLime",
        heroRes = R.drawable.ic_hero_lime,
    ),
    HOLE(
        id = 5,
        titleRes = R.string.app_icon_hole,
        descRes = R.string.app_icon_hole_desc,
        iconRes = R.drawable.ic_launcher_preview_hole,
        componentSimpleName = "MainActivityHole",
        heroRes = R.drawable.ic_hero_hole,
    ),
    // 默认主题（短臂）挂在本体 MainActivity 上（见 AndroidManifest 的 icon/theme）。
    ARM(
        id = 6,
        titleRes = R.string.app_icon_arm,
        descRes = R.string.app_icon_arm_desc,
        iconRes = R.drawable.ic_launcher_preview_arm,
        componentSimpleName = "MainActivity",
        heroRes = R.drawable.ic_hero_arm,
    ),
    VIOLET(
        id = 0,
        titleRes = R.string.app_icon_violet,
        descRes = R.string.app_icon_violet_desc,
        iconRes = R.drawable.ic_launcher_preview_violet,
        componentSimpleName = "MainActivityViolet",
        heroRes = R.drawable.ic_hero_phone,
    ),
    OCEAN_BLUE(
        id = 1,
        titleRes = R.string.app_icon_blue,
        descRes = R.string.app_icon_blue_desc,
        iconRes = R.drawable.ic_launcher_preview_blue,
        componentSimpleName = "MainActivityBlue",
        heroRes = R.drawable.ic_hero_phone,
    ),
    CYBER_GREEN(
        id = 2,
        titleRes = R.string.app_icon_green,
        descRes = R.string.app_icon_green_desc,
        iconRes = R.drawable.ic_launcher_preview_green,
        componentSimpleName = "MainActivityGreen",
        heroRes = R.drawable.ic_hero_phone,
    ),
    MATERIAL_YOU(
        id = 3,
        titleRes = R.string.app_icon_monet,
        descRes = R.string.app_icon_monet_desc,
        iconRes = R.drawable.ic_launcher_preview_monet,
        componentSimpleName = "MainActivityMonet",
        heroRes = R.drawable.ic_hero_phone,
    );

    companion object {
        internal const val PREFS_NAME = "app_icon_theme_prefs"
        private const val KEY_ICON_THEME_ID = "selected_icon_theme_id"

        /**
         * 旧版默认「短臂」入口。升级后短臂移到本体 MainActivity，但已选短臂的用户
         * PackageManager 里启用的仍是这个组件，所以保留它并在切主题时一并禁用。
         */
        private val LEGACY_COMPONENT_SIMPLE_NAMES = listOf("MainActivityArm")

        fun fromId(id: Int): AppIconTheme = entries.firstOrNull { it.id == id } ?: ARM

        fun getSelected(context: Context): AppIconTheme {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedId = prefs.getInt(KEY_ICON_THEME_ID, ARM.id)
            return fromId(savedId)
        }

        fun applyIconTheme(context: Context, targetTheme: AppIconTheme) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit { putInt(KEY_ICON_THEME_ID, targetTheme.id) }

            val pm = context.packageManager
            val pkg = context.packageName

            // 先启用目标组件，再禁用其他组件，防止所有入口同时被禁用
            val targetComponent = ComponentName(pkg, "$pkg.${targetTheme.componentSimpleName}")
            try {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            } catch (_: Throwable) {
            }

            (entries.map { it.componentSimpleName } + LEGACY_COMPONENT_SIMPLE_NAMES)
                .filter { it != targetTheme.componentSimpleName }
                .forEach { simpleName ->
                    val componentName = ComponentName(pkg, "$pkg.$simpleName")
                    try {
                        pm.setComponentEnabledSetting(
                            componentName,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    } catch (_: Throwable) {
                    }
                }
        }

        fun ensureSelectedThemeEnabled(context: Context) {
            val selected = getSelected(context)
            val pm = context.packageManager
            val pkg = context.packageName
            val targetComponent = ComponentName(pkg, "$pkg.${selected.componentSimpleName}")
            val currentState = runCatching {
                pm.getComponentEnabledSetting(targetComponent)
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

            // DEFAULT 不算已启用：manifest 关掉的组件或升级后新入口的显式状态都是 DEFAULT，
            // 只在 DISABLED 时重放会跳过，导致默认主题/切换后的主题没有真正生效。
            if (currentState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                applyIconTheme(context, selected)
            }
        }
    }
}
