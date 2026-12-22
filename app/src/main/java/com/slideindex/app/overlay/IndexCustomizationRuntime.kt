package com.slideindex.app.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.AppRepository
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.corner.CornerSlotIconBitmap
import com.slideindex.app.settings.CustomIndexItem
import com.slideindex.app.settings.IndexAppOverride
import com.slideindex.app.settings.IndexCustomization
import com.slideindex.app.settings.IndexCustomizationCodec
import com.slideindex.app.ui.ActionIconBitmap
import com.slideindex.app.util.PinyinHelper

/**
 * 应用索引的自定义项目/应用改名改图标。
 *
 * 不另建索引数据源：在 SideOverlayController 每次把应用列表交给索引面板前，套上这里的
 * 显示覆盖并追加虚拟项目（包名带 [PACKAGE_PREFIX]）。点击由 GestureSession 识别前缀后执行动作。
 */
object IndexCustomizationRuntime {
    private const val PACKAGE_PREFIX = "xgesture-index:"

    fun decode(settings: com.slideindex.app.settings.AppSettings): IndexCustomization =
        IndexCustomizationCodec.decode(settings.customIndexJson)

    fun applyToApps(apps: List<AppInfo>, rawJson: String): List<AppInfo> {
        val customization = IndexCustomizationCodec.decode(rawJson)
        val overrides = customization.appOverrides
        val customized = apps.map { app ->
            val override = overrides[app.packageName] ?: return@map app
            val label = override.label?.takeIf { it.isNotBlank() } ?: return@map app
            app.copy(
                label = label,
                letter = PinyinHelper.firstLetter(label),
                pinyinKey = PinyinHelper.sortKey(label),
            )
        }
        val customApps = customization.items.map { item ->
            AppInfo(
                packageName = PACKAGE_PREFIX + item.id,
                label = item.label.ifBlank { item.actionType },
                letter = PinyinHelper.firstLetter(item.label.ifBlank { item.actionType }),
                pinyinKey = PinyinHelper.sortKey(item.label.ifBlank { item.actionType }),
            )
        }
        return (customized + customApps).sortedBy { it.pinyinKey }
    }

    fun appendCustom(apps: List<AppInfo>, customization: IndexCustomization): List<AppInfo> =
        applyToApps(apps, IndexCustomizationCodec.encode(customization))

    fun isCustom(app: AppInfo): Boolean = app.packageName.startsWith(PACKAGE_PREFIX)

    fun itemFor(app: AppInfo, customization: IndexCustomization): CustomIndexItem? =
        if (!isCustom(app)) null
        else customization.items.firstOrNull { it.id == app.packageName.removePrefix(PACKAGE_PREFIX) }

    fun actionFor(item: CustomIndexItem): GestureAction? {
        val type = GestureActionType.entries.firstOrNull { it.name == item.actionType } ?: return null
        return runCatching { GestureAction.from(type, item.payload) }.getOrNull()
    }

    fun actionForPackage(packageName: String, customization: IndexCustomization): GestureAction? =
        customization.items
            .firstOrNull { PACKAGE_PREFIX + it.id == packageName }
            ?.let(::actionFor)

    /**
     * 索引面板画图前调用：自定义项目的自定义图标，或普通应用在索引里的图标覆盖。
     * 返回 null 时继续走原来的 AppIconOverride / appRepository 缓存逻辑。
     */
    fun overrideIcon(
        context: Context,
        app: AppInfo,
        customization: IndexCustomization,
        sizePx: Int,
        appRepository: AppRepository?,
        shape: com.slideindex.app.overlay.layout.FvIconShape = com.slideindex.app.overlay.layout.FvIconShape.SQUIRCLE,
    ): Bitmap? {
        if (isCustom(app)) {
            val item = itemFor(app, customization) ?: return null
            val action = actionFor(item) ?: return null
            val iconKey = item.iconKey?.takeIf { it.isNotBlank() }
            if (iconKey != null) {
                ActionIconBitmap.loadByKey(
                    context = context,
                    key = iconKey,
                    sizePx = sizePx,
                    tintArgb = Color.WHITE,
                    withPlate = true,
                    action = action,
                    fvShape = shape,
                )?.let { return it }
            }
            return runCatching {
                CornerSlotIconBitmap.get(
                    context = context,
                    action = action,
                    sizePx = sizePx,
                    tintArgb = Color.WHITE,
                    appRepository = appRepository,
                    shape = shape,
                    plateFallback = true,
                )
            }.getOrNull()
        }
        val override: IndexAppOverride = customization.appOverrides[app.packageName] ?: return null
        val key = override.iconKey?.takeIf { it.isNotBlank() } ?: return null
        return ActionIconBitmap.loadByKey(
            context = context,
            key = key,
            sizePx = sizePx,
            tintArgb = Color.WHITE,
            withPlate = true,
            action = GestureAction.LaunchApp(app.packageName, cloneUserId = app.cloneUserId),
            fvShape = shape,
        )
    }
}
