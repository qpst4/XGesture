package com.slideindex.app.util

import android.content.Context
import androidx.core.graphics.drawable.toDrawable
import android.graphics.drawable.Drawable
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.activity.ManagedShortcutIconResolver
import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureShortcutPayload
import com.slideindex.app.gesture.RingerMode
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.overlay.layout.IconShapeGeometry
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandIconResolver

object QuickLauncherIconResolver {

    /**
     * 进程内图标缓存。
     *
     * 必须缓存的原因：魅族/小米等 OEM 的 [PackageManager.getApplicationIcon] 会做主题图标重建
     * （Flyme: `FlymeThemeHelper.cropTransparentSpace` 逐像素 `Bitmap.getPixel`），单个图标可达秒级
     * —— 编辑器一次要画几十个图标，不缓存就是"等一分钟"（真机实测）。
     */
    private const val MAX_CACHE_BYTES = 8 * 1024 * 1024

    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun clear() {
        bitmapCache.evictAll()
    }

    /**
     * 在「上一个应用程序」动态图标右下角叠画迷你回切角标，与固定应用入口明确区分（#177）。
     */
    private fun applyPreviousAppBadge(base: Bitmap): Bitmap {
        val w = base.width.coerceAtLeast(1)
        val h = base.height.coerceAtLeast(1)
        val out = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(base, 0f, 0f, null)

        val minDim = minOf(w, h).toFloat()
        val radius = (minDim * 0.18f).coerceAtLeast(7f)
        val margin = minDim * 0.04f
        val cx = w - radius - margin
        val cy = h - radius - margin

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xE61F2937.toInt()
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.025f).coerceAtLeast(1.5f)
            color = 0xE6FFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)
        canvas.drawCircle(cx, cy, radius - ringPaint.strokeWidth * 0.5f, ringPaint)

        // 迷你逆时针回切箭头（圆弧 + 箭头尖）
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.22f).coerceAtLeast(1.6f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        val arcR = radius * 0.46f
        val arcRect = RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
        canvas.drawArc(arcRect, -135f, 265f, false, arrowPaint)
        val tipX = cx - arcR * 0.78f
        val tipY = cy - arcR * 0.62f
        val wing = radius * 0.26f
        val arrowHead = Path().apply {
            moveTo(tipX - wing * 0.25f, tipY - wing * 0.75f)
            lineTo(tipX, tipY)
            lineTo(tipX + wing * 0.85f, tipY - wing * 0.1f)
        }
        canvas.drawPath(arrowHead, arrowPaint)
        return out
    }

    fun iconBitmap(
        item: QuickLauncherItem,
        appsByPackage: Map<String, AppInfo>,
        size: Int = 128,
        context: Context? = null,
        actionIconTintArgb: Int = Color.WHITE,
        activityShortcuts: List<ActivityShortcut> = emptyList(),
        shellCommands: List<ShellCommand> = emptyList(),
        /**
         * 面板的图标形状；非空时动作图标的**背板**按它烤（与面板掩膜同一条轮廓）。
         * null = 保持历史行为（22% 圆角矩形）。
         */
        fvShape: com.slideindex.app.overlay.layout.FvIconShape? = null,
    ): Bitmap? {
        val cacheKey = buildString {
            append(item.type.id).append('\u0000').append(item.payload).append('\u0000').append(item.label)
            append('\u0000').append(size).append('\u0000').append(actionIconTintArgb)
            append('\u0000').append(activityShortcuts.size).append(':').append(activityShortcuts.hashCode())
            append('\u0000').append(shellCommands.size).append(':').append(shellCommands.hashCode())
            // 背板形状变了必须换 key：位图里已经按形状画死了
            append('\u0000').append(fvShape?.name)
            // 图标覆盖变更后必须换 key，否则会一直命中改图标前的旧缓存
            append('\u0000').append(com.slideindex.app.ui.IconThemeRevision.value)
            append('\u0000').append(com.slideindex.app.ui.GlobalIconStore.revision)
            // 「创建快捷方式」的图标覆盖存在独立表里：换了图标必须换缓存 key
            if (context != null) {
                append('\u0000').append(
                    com.slideindex.app.activity.ShortcutIconOverrideStore.iconPath(
                        context,
                        QuickLauncherItemCodec.shortcutItemKey(item),
                    ),
                )
            }
            append('\u0000').append(com.slideindex.app.ui.IconPlateModeState.plateCacheStamp)
            // 「运行宏」的图标按宏目标 App 解析：宏改了目标 App / 改名都要重取
            append('\u0000').append(com.slideindex.app.macro.MacroStore.revision)
            // 「声音模式 · 切换」的图标跟系统铃声状态走：key 必须带状态，否则会一直命中旧图
            append('\u0000').append(liveRingerKeyPart(item, context))
            // 「上一个应用程序」动态图标：key 必须带上当前即将切回的目标包名
            if (item.type == QuickLauncherItemType.ACTION &&
                QuickLauncherItemCodec.parseActionPayload(item.payload) is GestureAction.PreviousApp
            ) {
                append('\u0000').append(
                    com.slideindex.app.service.SlideIndexAccessibilityService
                        .peekPreviousAppPackage().orEmpty(),
                )
            }
        }
        bitmapCache.get(cacheKey)?.let { return it }
        val bitmap = resolveIconBitmap(
            item = item,
            appsByPackage = appsByPackage,
            size = size,
            context = context,
            activityShortcuts = activityShortcuts,
            shellCommands = shellCommands,
            fvShape = fvShape,
        )
        if (bitmap != null) {
            bitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    private fun resolveIconBitmap(
        item: QuickLauncherItem,
        appsByPackage: Map<String, AppInfo>,
        size: Int,
        context: Context?,
        activityShortcuts: List<ActivityShortcut>,
        shellCommands: List<ShellCommand>,
        fvShape: com.slideindex.app.overlay.layout.FvIconShape? = null,
    ): Bitmap? {
        // 全局图标覆盖优先（扩展 → 图标库）：面板格子是 Canvas 绘制，这里先转 Bitmap
        if (item.type == QuickLauncherItemType.ACTION && context != null) {
            QuickLauncherItemCodec.parseActionPayload(item.payload)?.let { action ->
                com.slideindex.app.ui.ActionIconBitmap.load(
                    context = context,
                    action = action,
                    sizePx = size,
                    tintArgb = android.graphics.Color.WHITE,
                    withPlate = true,
                    fvShape = fvShape,
                )?.let { return it }
            }
        }

        // 「运行宏」也属于"有应用身份"的动作：它只存宏 id，需要按宏表反查目标 App。
        // 放在通用矢量图标之前，否则永远只会画到「运行宏」的播放键。
        if (item.type == QuickLauncherItemType.ACTION && context != null) {
            val action = QuickLauncherItemCodec.parseActionPayload(item.payload)
            if (action is GestureAction.RunMacro) {
                com.slideindex.app.macro.MacroTargetIconResolver
                    .drawable(context, action.macroId, size)
                    ?.let { return iconBitmapFromDrawable(it, size) }
            }
            if (action is GestureAction.PreviousApp) {
                val prevPkg = com.slideindex.app.service.SlideIndexAccessibilityService
                    .peekPreviousAppPackage()
                if (!prevPkg.isNullOrBlank()) {
                    val drawable = runCatching {
                        context.packageManager.getApplicationIcon(prevPkg)
                    }.getOrNull()
                    if (drawable != null) {
                        return applyPreviousAppBadge(iconBitmapFromDrawable(drawable, size))
                    }
                }
            }
        }

        if (item.type == QuickLauncherItemType.FOLDER) {
            return renderFolderBitmap(
                item = item,
                appsByPackage = appsByPackage,
                size = size.coerceAtLeast(1),
                context = context,
                activityShortcuts = activityShortcuts,
                shellCommands = shellCommands,
                fvShape = fvShape,
            )
        }
        if (item.type == QuickLauncherItemType.ACTION &&
            shouldUseGestureVectorIcon(item, shellCommands)
        ) {
            val action = QuickLauncherItemCodec.parseActionPayload(item.payload) ?: return null
            return GestureActionIconBitmap.get(
                action = liveRingerIconAction(action, context),
                sizePx = size.coerceAtLeast(1),
                tintArgb = Color.WHITE,
                outlined = true,
                withPlate = true,
                fvShape = fvShape,
            )
        }
        val drawable = iconDrawable(
            item = item,
            appsByPackage = appsByPackage,
            context = context,
            activityShortcuts = activityShortcuts,
            shellCommands = shellCommands,
            fvShape = fvShape,
        ) ?: return null
        return iconBitmapFromDrawable(drawable, size)
    }

    fun iconDrawable(
        item: QuickLauncherItem,
        appsByPackage: Map<String, AppInfo>,
        context: Context? = null,
        activityShortcuts: List<ActivityShortcut> = emptyList(),
        shellCommands: List<ShellCommand> = emptyList(),
        /**
         * 面板的图标形状。蜂窝启动器拿这个位图后还会按自己的 iconShape 再裁一刀，
         * 底板必须提前按同一形状烤，否则「雾」的亮边会被裁碎（圆环/快速启动器同理）。
         * null = 不裁形状的面板，保持历史圆角矩形。
         */
        fvShape: com.slideindex.app.overlay.layout.FvIconShape? = null,
    ): Drawable? {
        // 全局图标覆盖优先（蜂窝启动器等走 Drawable 路径）
        if (item.type == QuickLauncherItemType.ACTION && context != null) {
            QuickLauncherItemCodec.parseActionPayload(item.payload)?.let { action ->
                com.slideindex.app.ui.ActionIconBitmap.load(
                    context = context,
                    action = action,
                    sizePx = 96,
                    tintArgb = android.graphics.Color.WHITE,
                    withPlate = true,
                    fvShape = fvShape,
                )?.let { bmp ->
                    return android.graphics.drawable.BitmapDrawable(context.resources, bmp)
                }
                if (action is GestureAction.PreviousApp) {
                    val prevPkg = com.slideindex.app.service.SlideIndexAccessibilityService
                        .peekPreviousAppPackage()
                    if (!prevPkg.isNullOrBlank()) {
                        runCatching { context.packageManager.getApplicationIcon(prevPkg) }
                            .getOrNull()
                            ?.let { drawable ->
                                val badged = applyPreviousAppBadge(iconBitmapFromDrawable(drawable, 128))
                                return android.graphics.drawable.BitmapDrawable(context.resources, badged)
                            }
                    }
                }
            }
        }
        return when (item.type) {
            QuickLauncherItemType.FOLDER -> {
                val bmp = renderFolderBitmap(
                    item = item,
                    appsByPackage = appsByPackage,
                    size = 128,
                    context = context,
                    activityShortcuts = activityShortcuts,
                    shellCommands = shellCommands,
                    fvShape = fvShape,
                )
                bmp.toDrawable(context?.resources ?: android.content.res.Resources.getSystem())
            }
            QuickLauncherItemType.APP -> {
                val packageName = item.appTarget?.packageName ?: item.payload
                // 全局图标覆盖优先（扩展 → 图标库 → 应用图标）
                if (context != null) {
                    com.slideindex.app.ui.AppIconOverride
                        .drawable(context, packageName, 128)
                        ?.let { return it }
                }
                getIconSafe(appsByPackage[packageName], context)
                    ?: getIconSafe(packageName, context)
            }
            QuickLauncherItemType.SHORTCUT -> {
                context?.let { ctx ->
                    ManagedShortcutIconResolver.drawableForQuickItem(ctx, item, activityShortcuts, "quickLauncher")
                        ?.let { return it }
                    // 导入时抓的图标快照优先于"宿主 App 图标"兜底（反馈 #6）。
                    QuickLauncherItemCodec.shortcutItemKey(item)?.let { key ->
                        com.slideindex.app.activity.ShortcutIconSnapshotStore
                            .drawable(ctx, key, 128)?.let { return it }
                    }
                }
                shortcutDrawable(item.payload, context)
            }
            QuickLauncherItemType.ACTION -> {
                val action = QuickLauncherItemCodec.parseActionPayload(item.payload) ?: return null
                when (action) {
                    is GestureAction.LaunchApp -> getIconSafe(appsByPackage[action.packageName], context)
                    is GestureAction.LaunchShortcut -> {
                        context?.let { ctx ->
                            ManagedShortcutIconResolver.drawableForLaunchShortcut(
                                ctx,
                                action,
                                activityShortcuts,
                            )?.let { return it }
                        }
                        gestureShortcutDrawable(action.payloadKey, context)
                    }
                    is GestureAction.RunMacro -> {
                        context?.let { ctx ->
                            com.slideindex.app.macro.MacroTargetIconResolver
                                .drawable(ctx, action.macroId, 128)
                                ?.let { return it }
                        }
                        gestureActionDrawable(action, context, fvShape)
                    }
                    is GestureAction.ExecuteShellCommand -> {
                        val matched = ShellCommandIconResolver.findForCommandLine(action.command, shellCommands)
                        if (matched != null && context != null) {
                            ShellCommandIconResolver.resolveBitmap(context, matched, 128)?.let { bitmap ->
                                return bitmap.toDrawable(context.resources)
                            }
                        }
                        gestureActionDrawable(action, context, fvShape)
                    }
                    else -> gestureActionDrawable(liveRingerIconAction(action, context), context, fvShape)
                }
            }
            QuickLauncherItemType.WIDGET -> null
        }
    }

    private fun getIconSafe(packageName: String, context: Context?): Drawable? {
        if (context == null) return null
        return runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    private fun getIconSafe(appInfo: AppInfo?, context: Context?): Drawable? {
        if (appInfo == null || context == null) return null
        return runCatching { context.packageManager.getApplicationIcon(appInfo.packageName) }.getOrNull()
    }

    /**
     * 宿主应用图标：**先查全局图标覆盖**（扩展 → 图标库 → 应用图标），再退回系统图标。
     *
     * 快捷方式自己的专属图标由 [ManagedShortcutIconResolver] 负责；这里只处理「只能按包名
     * 取图」的兜底路径。它必须和 APP 条目一样跟随图标库，否则快捷方式图标永远停在原图。
     */
    private fun hostAppDrawable(packageName: String, context: Context?): Drawable? {
        if (packageName.isBlank()) return null
        val ctx = context ?: return null
        com.slideindex.app.ui.AppIconOverride.drawable(ctx, packageName, 128)?.let { return it }
        return runCatching { ctx.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    /** 「声音模式 · 切换」按系统当前铃声状态合成动作；其它动作原样返回。 */
    private fun liveRingerIconAction(action: GestureAction, context: Context?): GestureAction {
        if (action !is GestureAction.ToggleMute || action.ringerMode != RingerMode.TOGGLE) return action
        val raw = ringerRaw(context) ?: return action
        return GestureAction.ToggleMute(
            when (raw) {
                AudioManager.RINGER_MODE_VIBRATE -> RingerMode.VIBRATE
                AudioManager.RINGER_MODE_SILENT -> RingerMode.SILENT
                else -> RingerMode.RING
            },
        )
    }

    /** 位图缓存 key 的状态维度；非「声音模式 · 切换」返回 "-"。 */
    private fun liveRingerKeyPart(item: QuickLauncherItem, context: Context?): String {
        if (item.type != QuickLauncherItemType.ACTION) return "-"
        val action = QuickLauncherItemCodec.parseActionPayload(item.payload) ?: return "-"
        if (action !is GestureAction.ToggleMute || action.ringerMode != RingerMode.TOGGLE) return "-"
        return ringerRaw(context)?.toString() ?: "-"
    }

    private fun ringerRaw(context: Context?): Int? =
        (context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.ringerMode

    fun shouldUseGestureVectorIcon(
        item: QuickLauncherItem,
        shellCommands: List<ShellCommand> = emptyList(),
    ): Boolean {
        if (item.type != QuickLauncherItemType.ACTION) return false
        val action = QuickLauncherItemCodec.parseActionPayload(item.payload) ?: return false
        if (action is GestureAction.ExecuteShellCommand &&
            ShellCommandIconResolver.findForCommandLine(action.command, shellCommands) != null
        ) {
            return false
        }
        return action !is GestureAction.LaunchApp && action !is GestureAction.LaunchShortcut
    }

    private fun gestureActionDrawable(
        action: GestureAction,
        context: Context?,
        fvShape: com.slideindex.app.overlay.layout.FvIconShape? = null,
    ): Drawable? {
        val ctx = context ?: return null
        val bitmap = GestureActionIconBitmap.get(
            action = action,
            sizePx = 128,
            tintArgb = Color.WHITE,
            outlined = true,
            withPlate = true,
            fvShape = fvShape,
        )
        return bitmap.toDrawable(ctx.resources)
    }

    private fun shortcutDrawable(
        payload: String,
        context: Context?,
    ): Drawable? {
        // 快照优先：按 payload 能还原出的身份键查（intent / 组件）。
        context?.let { ctx ->
            val store = com.slideindex.app.activity.ShortcutIconSnapshotStore
            QuickLauncherItemCodec.parseIntentPayload(payload)?.let { uri ->
                store.drawable(ctx, "intent:$uri", 128)?.let { return it }
            }
            QuickLauncherItemCodec.parseIntentListPayload(payload)?.let { uris ->
                val key = if (uris.size == 1) {
                    "intent:${uris[0]}"
                } else {
                    "intents:${uris.joinToString(QuickLauncherItemCodec.INTENT_LIST_SEP)}"
                }
                store.drawable(ctx, key, 128)?.let { return it }
            }
            if (payload.startsWith("c:")) {
                val flat = payload.removePrefix("c:").substringBefore('\u001D')
                store.drawable(ctx, flat, 128)?.let { return it }
            }
        }
        QuickLauncherItemCodec.resolveHostPackageName(payload) { uri ->
            KnownAppShortcuts.packageForIntentUri(uri)
        }?.let { packageName ->
            hostAppDrawable(packageName, context)?.let { return it }
        }
        if (payload.startsWith("c:")) {
            val componentFlat = payload.removePrefix("c:").substringBefore('\u001D')
            packageFromComponentFlat(componentFlat)?.let { hostAppDrawable(it, context) }?.let { return it }
        }
        context?.let { ctx ->
            resolvePackageFromIntentPayload(ctx, payload)?.let { packageName ->
                hostAppDrawable(packageName, context)?.let { return it }
            }
        }
        return null
    }

    private fun gestureShortcutDrawable(
        payloadKey: String,
        context: Context?,
    ): Drawable? = when (val decoded = GestureShortcutPayload.decode(payloadKey)) {
        is GestureShortcutPayload.Decoded.Dynamic ->
            hostAppDrawable(decoded.packageName, context)
        is GestureShortcutPayload.Decoded.Component ->
            context?.let { ctx ->
                com.slideindex.app.activity.ShortcutIconSnapshotStore
                    .drawable(ctx, decoded.componentFlat, 128)
            } ?: packageFromComponentFlat(decoded.componentFlat)?.let { hostAppDrawable(it, context) }
        is GestureShortcutPayload.Decoded.IntentShortcut ->
            resolveIntentShortcutDrawable(decoded.intentUri, context)
        is GestureShortcutPayload.Decoded.IntentsShortcut ->
            decoded.intentUris.firstNotNullOfOrNull { uri ->
                resolveIntentShortcutDrawable(uri, context)
            }
        null -> null
    }

    private fun resolveIntentShortcutDrawable(
        intentUri: String,
        context: Context?,
    ): Drawable? {
        // 快照优先：这是"创建快捷方式"回传的真实自定义图标。
        context?.let { ctx ->
            com.slideindex.app.activity.ShortcutIconSnapshotStore
                .drawable(ctx, "intent:$intentUri", 128)?.let { return it }
        }
        QuickLauncherItemCodec.resolveHostPackageName(
            "${QuickLauncherItemCodec.INTENT_PAYLOAD_PREFIX}$intentUri",
        ) { uri -> KnownAppShortcuts.packageForIntentUri(uri) }?.let { hostAppDrawable(it, context) }?.let { return it }
        context?.let { ctx ->
            packageFromIntentUri(ctx, intentUri)?.let { hostAppDrawable(it, context) }?.let { return it }
        }
        return null
    }

    private fun resolvePackageFromIntentPayload(context: Context, payload: String): String? {
        QuickLauncherItemCodec.parseIntentPayload(payload)?.let { uri ->
            packageFromIntentUri(context, uri)?.let { return it }
        }
        QuickLauncherItemCodec.parseIntentListPayload(payload)?.firstOrNull()?.let { uri ->
            packageFromIntentUri(context, uri)?.let { return it }
        }
        return null
    }

    private fun packageFromIntentUri(context: Context, intentUri: String): String? {
        val intent = runCatching {
            Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME)
        }.getOrNull() ?: return null
        return context.packageManager.resolveActivity(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName?.takeIf { it.isNotBlank() }
    }

    private fun packageFromComponentFlat(componentFlat: String): String? =
        componentFlat.substringBefore('/').trim().takeIf { it.isNotBlank() }

    private fun iconBitmapFromDrawable(drawable: Drawable, size: Int): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val mutate = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
        mutate.setBounds(0, 0, size, size)
        mutate.draw(canvas)
        return bitmap
    }

    private fun renderFolderBitmap(
        item: QuickLauncherItem,
        appsByPackage: Map<String, AppInfo>,
        size: Int,
        context: Context?,
        activityShortcuts: List<ActivityShortcut>,
        shellCommands: List<ShellCommand>,
        fvShape: com.slideindex.app.overlay.layout.FvIconShape? = null,
    ): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val children = item.folderItems()
        val corner = size * 0.22f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 48, 48, 54)
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(50, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.02f).coerceAtLeast(1f)
        }
        val plateRect = RectF(
            strokePaint.strokeWidth / 2f,
            strokePaint.strokeWidth / 2f,
            size - strokePaint.strokeWidth / 2f,
            size - strokePaint.strokeWidth / 2f,
        )
        if (fvShape != null) {
            // 与面板掩膜同一条轮廓：铺满整张位图，描边再内缩，避免面板二次裁剪切出碎边
            val fullRect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val bgPath = Path()
            IconShapeGeometry.outlinePath(fvShape, fullRect, bgPath)
            canvas.drawPath(bgPath, bgPaint)
            val strokePath = Path()
            IconShapeGeometry.outlinePath(fvShape, plateRect, strokePath)
            canvas.drawPath(strokePath, strokePaint)
        } else {
            canvas.drawRoundRect(plateRect, corner, corner, bgPaint)
            canvas.drawRoundRect(plateRect, corner, corner, strokePaint)
        }

        if (children.isEmpty()) {
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(180, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = (size * 0.05f).coerceAtLeast(2f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val w = size * 0.44f
            val h = size * 0.34f
            val cx = size / 2f
            val cy = size / 2f
            val l = cx - w / 2f
            val t = cy - h / 2f
            val r = cx + w / 2f
            val b = cy + h / 2f
            val tabW = w * 0.38f
            val tabH = h * 0.25f
            val folderPath = Path().apply {
                moveTo(l, t + tabH)
                lineTo(l + tabW * 0.8f, t + tabH)
                lineTo(l + tabW, t)
                lineTo(r - corner * 0.5f, t)
                quadTo(r, t, r, t + corner * 0.5f)
                lineTo(r, b - corner * 0.5f)
                quadTo(r, b, r - corner * 0.5f, b)
                lineTo(l + corner * 0.5f, b)
                quadTo(l, b, l, b - corner * 0.5f)
                close()
            }
            canvas.drawPath(folderPath, iconPaint)
            return bitmap
        }

        val miniItems = children.take(4)
        val miniSize = size * 0.36f
        val gap = (size - miniSize * 2f) / 3f
        val miniClipPath = Path()
        val miniRect = RectF()
        val miniCorner = miniSize * 0.22f
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (i in miniItems.indices) {
            val child = miniItems[i]
            val col = i % 2
            val row = i / 2
            val left = gap + col * (miniSize + gap)
            val top = gap + row * (miniSize + gap)
            miniRect.set(left, top, left + miniSize, top + miniSize)

            val childBmp = iconBitmap(
                item = child,
                appsByPackage = appsByPackage,
                size = miniSize.toInt().coerceAtLeast(16),
                context = context,
                activityShortcuts = activityShortcuts,
                shellCommands = shellCommands,
            )

            miniClipPath.reset()
            miniClipPath.addRoundRect(miniRect, miniCorner, miniCorner, Path.Direction.CW)
            if (childBmp != null) {
                canvas.withClip(miniClipPath) {
                    drawBitmap(childBmp, null, miniRect, bmpPaint)
                }
            } else {
                val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 100, 100, 110)
                }
                canvas.drawRoundRect(miniRect, miniCorner, miniCorner, placeholderPaint)
            }
        }
        return bitmap
    }
}
