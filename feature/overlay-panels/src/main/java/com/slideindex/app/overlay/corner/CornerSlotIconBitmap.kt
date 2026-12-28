package com.slideindex.app.overlay.corner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.data.AppRepository
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.RingerLiveIcons
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandIconResolver

object CornerSlotIconBitmap {
    private val appIconCache = object : LruCache<String, Bitmap>(64) {}

    fun clear() {
        appIconCache.evictAll()
    }

    fun get(
        context: Context,
        action: GestureAction,
        sizePx: Int,
        tintArgb: Int,
        activityShortcuts: List<ActivityShortcut> = emptyList(),
        shellCommands: List<ShellCommand> = emptyList(),
        appRepository: AppRepository? = null,
        shape: FvIconShape = FvIconShape.CIRCLE,
        /** false = 普通动作不烘底板，只返回裸矢量图标（摇杆功能环等场景）。 */
        plateFallback: Boolean = true,
    ): Bitmap {
        // 「打开快速启动器」：**面板图标优先于动作类型图标**（面板更具体）。
        // 面板维度只有 `:app` 的 ActionIconKeyResolver 知道，这里借现成的 actionIconBitmapFull
        // 让它先判；key 带 revision，换图标立即失效（角落轮盘是每帧重绘，必须缓存）。
        if (action is GestureAction.QuickLauncher) {
            val panelKey = "ql-panel:${action.payload}:$sizePx:$tintArgb:$plateFallback:${shape.name}:" +
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconCacheRevision?.invoke().orEmpty()
            appIconCache.get(panelKey)?.let { return it }
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconBitmapFull
                ?.invoke(context, action, sizePx, tintArgb, true, plateFallback, shape.toPlateShapeOrdinal())
                ?.let { bitmap ->
                    appIconCache.put(panelKey, bitmap)
                    return bitmap
                }
        }
        // 全局图标覆盖优先（扩展 → 图标库），且必须排在下面四个「真实图标」分支之前：
        // 图标库里按**动作类型**设图标，「打开应用 / 快捷方式 / 运行宏 / 执行命令」也是动作类型，
        // 只在末尾兜底里查会让这四类继续画默认图标。
        // 面板模块看不到 `:app` 的 GlobalIconStore：key 走 globalIconKey，位图交回 `:app` 渲染
        // （字体表在 `:app`，面板解析不了）。
        // 位图必须缓存：轮盘是每帧重绘，字体图标每次都要重新排版。覆盖变更时
        // GlobalIconStore 会 clear() 本对象，底板模式变更同理，所以 key 不必再带修订号。
        val overrideKey = com.slideindex.app.overlay.panels.PanelRuntimeHooks.globalIconKey
            ?.invoke(action.type.name)
        if (!overrideKey.isNullOrBlank()) {
            val overrideCacheKey =
                "ovr:${action.type.name}:$overrideKey:$sizePx:$tintArgb:$plateFallback:${shape.name}"
            appIconCache.get(overrideCacheKey)?.let { return it }
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconBitmapFull
                ?.invoke(
                    context,
                    action,
                    sizePx,
                    tintArgb,
                    true,
                    plateFallback,
                    shape.toPlateShapeOrdinal(),
                )
                ?.let { bitmap ->
                    appIconCache.put(overrideCacheKey, bitmap)
                    return bitmap
                }
        }
        // 应用级覆盖（扩展 → 图标库 → 应用）：key 按**包名**存，上面只查了动作类型名，永远命中不了。
        // 必须排在下面前，否则 `peekLaunchIconBitmap` 会先命中改图标之前缓存的旧应用图标，
        // 轮盘就一直画原图标（提示气泡尺寸不同才碰巧绕过，见 2026-12 反馈）。
        // 渲染交给 `:app` 的 AppIconOverride（和快速启动器 / 圆环 / 蜂窝的应用图标同一套，
        // 不烘底板、文字图标跟随日夜反色），这里只判「有没有应用级覆盖」并缓存结果。
        if (action is GestureAction.LaunchApp && action.packageName.isNotBlank()) {
            val appOverrideKey = com.slideindex.app.overlay.panels.PanelRuntimeHooks.globalIconKey
                ?.invoke(action.packageName)
            if (!appOverrideKey.isNullOrBlank()) {
                val appOverrideCacheKey =
                    "appovr:${action.packageName}:${action.cloneUserId}:$sizePx:$appOverrideKey"
                appIconCache.get(appOverrideCacheKey)?.let { return it }
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconOverrideBitmap
                    ?.invoke(context, action.packageName, sizePx)
                    ?.let { bitmap ->
                        appIconCache.put(appOverrideCacheKey, bitmap)
                        return bitmap
                    }
            }
        }
        if (action is GestureAction.LaunchApp) {
            val cacheKey = "app:${action.packageName}:${action.cloneUserId}:$sizePx"
            appIconCache.get(cacheKey)?.let { return it }
            resolveAppIconBitmap(action.packageName, sizePx, appRepository, context)?.let { bitmap ->
                // 分身黄点不烘进位图：圆形槽位会把它裁掉，改由渲染器在裁剪外画
                appIconCache.put(cacheKey, bitmap)
                return bitmap
            }
        }
        // 「运行宏」：复用快速启动器的统一解析（宏目标 App 图标），否则只会落到通用播放键
        if (action is GestureAction.RunMacro) {
            val macroKey = "macro:${action.macroId}:$sizePx:${com.slideindex.app.macro.MacroStore.revision}"
            appIconCache.get(macroKey)?.let { return it }
            val item = com.slideindex.app.launcher.QuickLauncherItem.action(action)
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.quickLauncherIconDrawable
                ?.invoke(item, emptyMap(), context, activityShortcuts, shellCommands, shape)
                ?.let { drawable ->
                    val bitmap = drawableToBitmap(drawable, sizePx)
                    appIconCache.put(macroKey, bitmap)
                    return bitmap
                }
        }
        // 「上一个应用程序」：复用快速启动器统一解析，动态显示即将切回的目标 App 图标（不做长缓存）
        if (action is GestureAction.PreviousApp) {
            val item = com.slideindex.app.launcher.QuickLauncherItem.action(action)
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.quickLauncherIconBitmap
                ?.invoke(item, emptyMap(), sizePx, context, activityShortcuts, shellCommands, null)
                ?.let { return it }
        }
        if (action is GestureAction.LaunchShortcut) {
            val managedKey = "managed:${action.payloadKey}:$sizePx:${activityShortcuts.map { it.identityKey() to it.iconPath }.hashCode()}"
            appIconCache.get(managedKey)?.let { return it }
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutBitmap?.invoke(
                context,
                action,
                sizePx,
                activityShortcuts,
            )?.let { bitmap ->
                appIconCache.put(managedKey, bitmap)
                return bitmap
            }
            val hostPackage = com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutHostPackage?.invoke(action.payloadKey)
            if (!hostPackage.isNullOrBlank()) {
                val cacheKey = "host:$hostPackage:$sizePx"
                appIconCache.get(cacheKey)?.let { return it }
                resolveAppIconBitmap(hostPackage, sizePx, appRepository, context)?.let { bitmap ->
                    appIconCache.put(cacheKey, bitmap)
                    return bitmap
                }
            }
        }
        if (action is GestureAction.ExecuteShellCommand) {
            ShellCommandIconResolver.findForCommandLine(action.command, shellCommands)?.let { matched ->
                val cacheKey =
                    "shell:${matched.id}:${matched.iconType}:${matched.iconPath.orEmpty()}:${matched.textIcon.orEmpty()}:$sizePx"
                appIconCache.get(cacheKey)?.let { return it }
                ShellCommandIconResolver.resolveBitmap(context, matched, sizePx)?.let { bitmap ->
                    appIconCache.put(cacheKey, bitmap)
                    return bitmap
                }
            }
        }
        return com.slideindex.app.overlay.panels.PanelRuntimeHooks.actionIconBitmapFull?.invoke(
            context,
            // 「声音模式 · 切换」跟随系统当前铃声状态；显式档位原样。
            RingerLiveIcons.liveAction(context, action),
            sizePx,
            tintArgb,
            true,
            plateFallback,
            shape.toPlateShapeOrdinal(),
        ) ?: Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    /**
     * [GestureActionPlateShape] 在 `:app` 里的声明顺序：
     * ROUNDED_RECT / CIRCLE / SQUIRCLE / SQUARE。
     * 面板侧不能依赖 `:app`，所以只在这里维护这一份序号映射。
     */
    private fun FvIconShape.toPlateShapeOrdinal(): Int = when (this) {
        FvIconShape.ROUNDED_RECT -> 0
        FvIconShape.CIRCLE -> 1
        FvIconShape.SQUIRCLE -> 2
        FvIconShape.SQUARE -> 3
        FvIconShape.ORIGINAL -> 1
    }

    private fun resolveAppIconBitmap(
        packageName: String,
        sizePx: Int,
        appRepository: AppRepository?,
        context: Context,
    ): Bitmap? {
        if (packageName.isBlank()) return null
        appRepository?.peekLaunchIconBitmap(packageName, sizePx)?.let { return it }
        appRepository?.peekLaunchIconDrawable(packageName)?.let { return drawableToBitmap(it, sizePx) }
        val drawable = runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull() ?: return null
        return drawableToBitmap(drawable, sizePx)
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val icon = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
        icon.setBounds(0, 0, sizePx, sizePx)
        icon.draw(canvas)
        return bitmap
    }
}
