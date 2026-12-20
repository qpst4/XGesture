package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.overlay.ToggleActionState
import com.slideindex.app.overlay.drawToggleStateDotTopLeft

import android.content.Context
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.AppRepository
import com.slideindex.app.overlay.HoneycombRuntimeTarget
import com.slideindex.app.overlay.IconMaskDraw
import com.slideindex.app.overlay.ShellCommandBadgeRenderer
import com.slideindex.app.overlay.HintRingRenderer
import com.slideindex.app.overlay.MacroBadgeRenderer
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.QuickLauncherIconMask
import com.slideindex.app.overlay.ShortcutBadgeRenderer
import com.slideindex.app.overlay.layout.FvRingLauncherSide
import com.slideindex.app.overlay.layout.FvCircleLayoutEngine
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.FvPanelLayout
import com.slideindex.app.overlay.layout.FvToolbarButton
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.FvRingLauncherSlotIconOverride
import com.slideindex.app.shell.ShellCommand
import kotlin.math.min

object RingLauncherRenderer {
    private const val ICON_PLATE = 0xFF303034.toInt()
    private const val ICON_SHADOW = 0x55000000
    private const val HIGHLIGHT_RING = 0xFFFFFFFF.toInt()
    private const val MATCH_RING = 0xFFFF3B5C.toInt()
    private const val EMPTY_FILL_DARK = 0x521E2328
    private const val EMPTY_FILL_DARK_HIGHLIGHT = 0x80323940.toInt()
    private const val EMPTY_STROKE_DARK = 0x73FFFFFF
    private const val EMPTY_STROKE_DARK_HIGHLIGHT = 0xE6FFFFFF.toInt()
    private const val PLUS_COLOR_DARK = 0xB8FFFFFF.toInt()
    private const val PLUS_COLOR_DARK_HIGHLIGHT = 0xFFFFFFFF.toInt()
    private const val EMPTY_FILL_LIGHT = 0x66FFFFFF
    private const val EMPTY_FILL_LIGHT_HIGHLIGHT = 0xB8FFFFFF.toInt()
    private const val EMPTY_STROKE_LIGHT = 0x661F2937
    private const val EMPTY_STROKE_LIGHT_HIGHLIGHT = 0xCC0F766E.toInt()
    private const val PLUS_COLOR_LIGHT = 0xB31F2937.toInt()
    private const val PLUS_COLOR_LIGHT_HIGHLIGHT = 0xFF0F766E.toInt()
    private const val TOOLBAR_ACCENT_LIGHT = 0xFF0F766E.toInt()
    private const val TOOLBAR_FILL = 0xF22B3137.toInt()
    private const val TOOLBAR_FILL_HIGHLIGHT = 0xFF3A4249.toInt()
    private const val TOOLBAR_GLYPH = 0xFFFFFFFF.toInt()
    private const val NAME_TEXT = 0xFFFFFFFF.toInt()
    private const val PREVIEW_BG = 0xF21E2328.toInt()
private const val SELECTION_SCALE = 1.18f
/** 手写检索命中的最佳应用在圆环中心的放大倍数（相对普通槽位半径，需求：再放大 1.5 倍）。 */
private const val CENTER_ICON_SCALE = 2.4f

    fun buildLayout(
        circleCount: Int,
        side: FvRingLauncherSide,
        anchorX: Float,
        anchorY: Float,
        screenWidth: Float,
        density: Float,
        iconSizeDp: Float = FvCircleLayoutEngine.ICON_SIZE_DP,
        iconShape: com.slideindex.app.overlay.layout.FvIconShape = com.slideindex.app.overlay.layout.FvIconShape.ROUNDED_RECT,
        baseRadiusDp: Float = FvCircleLayoutEngine.DEFAULT_BASE_RADIUS_DP,
        layerGapDp: Float = FvCircleLayoutEngine.DEFAULT_LAYER_GAP_DP,
        endMarginDeg: Float = FvCircleLayoutEngine.DEFAULT_END_MARGIN_DEG,
    ): FvPanelLayout = FvCircleLayoutEngine.layout(
        circleCount = circleCount,
        side = side,
        anchorX = anchorX,
        anchorY = anchorY,
        screenWidth = screenWidth,
        density = density,
        iconSizeDp = iconSizeDp,
        iconShape = iconShape,
        baseRadiusDp = baseRadiusDp,
        layerGapDp = layerGapDp,
        endMarginDeg = endMarginDeg,
    )

    fun draw(
        context: Context,
        canvas: Canvas,
        layout: FvPanelLayout,
        targets: List<HoneycombRuntimeTarget?>,
        editMode: Boolean,
        highlightedSlot: Int,
        highlightedToolbarButton: FvToolbarButton?,
        showToolbar: Boolean,
        density: Float,
        revealProgress: Float,
        appsByPackage: Map<String, AppInfo>,
        activityShortcuts: List<ActivityShortcut>,
        shellCommands: List<ShellCommand>,
        appRepository: AppRepository? = null,
        editDragFromSlot: Int = -1,
        editDragX: Float = 0f,
        editDragY: Float = 0f,
        slotIconOverrides: Map<Int, FvRingLauncherSlotIconOverride> = emptyMap(),
        /** 手写检索命中的槽位：画红色轮廓；自动填充和原配置不画。 */
        matchedSlots: Set<Int> = emptySet(),
        /**
         * 提示卡片里图标外圈的进度（长按倒计时）：0..1；**-1 = 不画**。
         */
        hintRingProgress: Float = -1f,
        /** 长按到时间后拼到名字后面的后缀（如 "-小窗" / "-全屏"）；空串表示不加。 */
        hintLabelSuffix: String = "",
        /** 长按到时间后是否在图标右下角画"小窗"（画中画）角标。 */
        hintPipArmed: Boolean = false,
        /**
         * 手写检索命中的**最匹配应用**：画在圆环正中心并放大。
         *
         * 放在槽位之外单独画，是因为它不属于任何一圈：中心点就是面板锚点，
         * 半径按 [CENTER_ICON_SCALE] 放大，点击它直接启动。
         */
        centerTarget: HoneycombRuntimeTarget? = null,
        centerHighlighted: Boolean = false,
        /** 中心按住时的长按进度（0..1）；-1 = 不画。 */
        centerHintProgress: Float = -1f,
        /** 长按到时间后拼在名字后面的后缀（与槽位同一套，如「-小窗」）。 */
        centerLabelSuffix: String = "",
        /** 长按到时间且目标是"小窗"时，在图标右下角画画中画角标。 */
        centerPipArmed: Boolean = false,
        /** 选中提示卡片距最近屏幕边的距离（px）；null 用默认 92dp。检索输入条显示时由调用方避让。 */
        selectionPreviewInsetPx: Float? = null,
    ) {
        val progress = revealProgress.coerceIn(0f, 1f)
        if (progress <= 0.01f) return
        val showShortcutBadge = OverlayMaterialSpec.fromContext(context).showShortcutBadge

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ICON_SHADOW }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val baseRadius = layout.itemSizePx * 0.5f

        for (pass in 0..1) {
            for (slot in layout.slots.indices) {
                val highlighted = slot == highlightedSlot
                if (pass == 0 && highlighted) continue
                if (pass == 1 && !highlighted) continue

                val target = targets.getOrNull(slot)
                val matched = slot in matchedSlots
                val isEmpty = target == null
                if (!editMode && isEmpty) continue
                if (editDragFromSlot >= 0 && slot == editDragFromSlot) continue

                val slotLayout = layout.slots[slot]
                val centerX = layout.anchorX + (slotLayout.centerX - layout.anchorX) * progress
                val centerY = layout.anchorY + (slotLayout.centerY - layout.anchorY) * progress
                val scale = if (highlighted) SELECTION_SCALE else 1f
                val radius = baseRadius * scale

                if (isEmpty && editMode) {
                    drawEmptySlot(
                        canvas = canvas,
                        centerX = centerX,
                        centerY = centerY,
                        radius = radius,
                        highlighted = highlighted,
                        density = density,
                        progress = progress,
                        cornerRadiusRatio = layout.cornerRadiusRatio,
                        shadowPaint = shadowPaint,
                        fillPaint = fillPaint,
                        strokePaint = strokePaint,
                        plusPaint = plusPaint,
                        iconShape = layout.iconShape,
                    )
                } else if (target != null) {
                    val iconSizePx = (radius * 2f).toInt().coerceAtLeast(12)
                    val bitmap = RingLauncherSlotIconBitmap.get(
                        context = context,
                        item = target.item,
                        sizePx = iconSizePx,
                        appsByPackage = appsByPackage,
                        activityShortcuts = activityShortcuts,
                        shellCommands = shellCommands,
                        resolvedIcon = target.icon,
                        appRepository = appRepository,
                        iconOverride = slotIconOverrides[slot],
                        iconShape = layout.iconShape,
                    )
                    drawAppIcon(
                        canvas = canvas,
                        centerX = centerX,
                        centerY = centerY,
                        radius = radius,
                        bitmap = bitmap,
                        highlighted = highlighted,
                        density = density,
                        progress = progress,
                        cornerRadiusRatio = layout.cornerRadiusRatio,
                        shadowPaint = shadowPaint,
                        strokePaint = strokePaint,
                        iconPaint = iconPaint,
                        isClone = target.isClone,
                        iconShape = layout.iconShape,
                        matched = matched,
                    )
                    val drawSize = min(bitmap.width.toFloat(), radius * 2f)
                    if (target.isShortcut && showShortcutBadge) {
                        ShortcutBadgeRenderer.draw(canvas, centerX, centerY, drawSize, progress, density)
                    }
                    if (target.isShellCommandBadge) {
                        ShellCommandBadgeRenderer.draw(canvas, centerX, centerY, drawSize, progress, density)
                    }
                    if (target.isMacroBadge) {
                        MacroBadgeRenderer.draw(canvas, centerX, centerY, drawSize, progress, density)
                    }
                    if (ToggleActionState.isDotEnabled(context)) {
                        val toggleAction = com.slideindex.app.launcher.QuickLauncherItemCodec
                            .parseActionPayload(target.item.payload)
                        if (toggleAction != null && ToggleActionState.isStateful(toggleAction)) {
                            ToggleActionState.read(context, toggleAction)?.let { on ->
                                drawToggleStateDotTopLeft(canvas, centerX, centerY, drawSize, on, density, progress)
                            }
                        }
                    }
                }
            }
        }

        // 手写检索的最佳匹配：压在圆环正中心、放大画（最后画，保证在最上层）。
        if (centerTarget != null) {
            val centerRadius = baseRadius * CENTER_ICON_SCALE *
                if (centerHighlighted) SELECTION_SCALE else 1f
            val iconSizePx = (centerRadius * 2f).toInt().coerceAtLeast(12)
            val bitmap = RingLauncherSlotIconBitmap.get(
                context = context,
                item = centerTarget.item,
                sizePx = iconSizePx,
                appsByPackage = appsByPackage,
                activityShortcuts = activityShortcuts,
                shellCommands = shellCommands,
                resolvedIcon = centerTarget.icon,
                appRepository = appRepository,
                iconOverride = null,
                iconShape = layout.iconShape,
            )
            drawAppIcon(
                canvas = canvas,
                centerX = layout.anchorX,
                centerY = layout.anchorY,
                radius = centerRadius,
                bitmap = bitmap,
                highlighted = centerHighlighted,
                density = density,
                progress = progress,
                cornerRadiusRatio = layout.cornerRadiusRatio,
                shadowPaint = shadowPaint,
                strokePaint = strokePaint,
                iconPaint = iconPaint,
                isClone = centerTarget.isClone,
                iconShape = layout.iconShape,
                matched = true,
            )
            // 按住中心时，复用槽位的"选中预览"：顶部大图标 + 名称（长按到时拼后缀）+ 进度环。
            if (centerHighlighted) {
                val previewSizePx = (52f * density).toInt().coerceAtLeast(24)
                val previewBitmap = RingLauncherSlotIconBitmap.get(
                    context = context,
                    item = centerTarget.item,
                    sizePx = previewSizePx,
                    appsByPackage = appsByPackage,
                    activityShortcuts = activityShortcuts,
                    shellCommands = shellCommands,
                    resolvedIcon = centerTarget.icon,
                    appRepository = appRepository,
                    iconOverride = null,
                    iconShape = layout.iconShape,
                )
                drawSelectionPreview(
                    canvas = canvas,
                    side = layout.side,
                    label = if (centerHintProgress >= 1f) {
                        centerTarget.label + centerLabelSuffix
                    } else {
                        centerTarget.label
                    },
                    bitmap = previewBitmap,
                    density = density,
                    progress = progress,
                    cornerRadiusRatio = layout.cornerRadiusRatio,
                    hintRingProgress = centerHintProgress,
                    hintPipArmed = centerPipArmed,
                    isClone = centerTarget.isClone,
                    iconShape = layout.iconShape,
                    previewInsetPx = selectionPreviewInsetPx,
                )
            }
        }

        if (showToolbar) {
            FvToolbarButton.entries.forEach { button ->
                val (cx, cy) = layout.toolbarButtonCenters.getOrNull(button.ordinal) ?: return@forEach
                drawToolbarButton(
                    context = context,
                    canvas = canvas,
                    centerX = cx,
                    centerY = cy,
                    radius = layout.toolbarButtonRadiusPx,
                    highlighted = button == highlightedToolbarButton,
                    active = button == FvToolbarButton.PIN && editMode,
                    editMode = editMode,
                    density = density,
                    fillPaint = fillPaint,
                    button = button,
                )
            }
        }

        if (editDragFromSlot >= 0) {
            val dragTarget = targets.getOrNull(editDragFromSlot)
            if (dragTarget != null) {
                val dragRadius = baseRadius * 1.12f
                val iconSizePx = (dragRadius * 2f).toInt().coerceAtLeast(12)
                val bitmap = RingLauncherSlotIconBitmap.get(
                    context = context,
                    item = dragTarget.item,
                    sizePx = iconSizePx,
                    appsByPackage = appsByPackage,
                    activityShortcuts = activityShortcuts,
                    shellCommands = shellCommands,
                    resolvedIcon = dragTarget.icon,
                    appRepository = appRepository,
                    iconOverride = slotIconOverrides[editDragFromSlot],
                    iconShape = layout.iconShape,
                )
                drawAppIcon(
                    canvas = canvas,
                    centerX = editDragX,
                    centerY = editDragY,
                    radius = dragRadius,
                    bitmap = bitmap,
                    isClone = dragTarget.isClone,
                    highlighted = true,
                    density = density,
                    progress = progress,
                    cornerRadiusRatio = layout.cornerRadiusRatio,
                    shadowPaint = shadowPaint,
                    strokePaint = strokePaint,
                    iconPaint = iconPaint,
                    iconShape = layout.iconShape,
                )
            }
        }

        if (highlightedSlot >= 0 && editDragFromSlot < 0) {
            val target = targets.getOrNull(highlightedSlot)
            if (target != null) {
                val bigIconSizePx = (52f * density).toInt().coerceAtLeast(24)
                val bigBitmap = RingLauncherSlotIconBitmap.get(
                    context = context,
                    item = target.item,
                    sizePx = bigIconSizePx,
                    appsByPackage = appsByPackage,
                    activityShortcuts = activityShortcuts,
                    shellCommands = shellCommands,
                    resolvedIcon = target.icon,
                    appRepository = appRepository,
                    iconOverride = slotIconOverrides[highlightedSlot],
                    iconShape = layout.iconShape,
                )
                val previewBadgeInfo = drawSelectionPreview(
                    canvas = canvas,
                    side = layout.side,
                    // 长按到时间 → 名字后面拼上目标形态（-小窗 / -全屏）
                    label = if (hintRingProgress >= 1f) target.label + hintLabelSuffix else target.label,
                    bitmap = bigBitmap,
                    density = density,
                    progress = progress,
                    cornerRadiusRatio = layout.cornerRadiusRatio,
                    hintRingProgress = hintRingProgress,
                    hintPipArmed = hintPipArmed,
                    isClone = target.isClone,
                    iconShape = layout.iconShape,
                    previewInsetPx = selectionPreviewInsetPx,
                )
                if (previewBadgeInfo != null) {
                    val (badgeCx, badgeCy, badgeSize) = previewBadgeInfo
                    if (target.isShortcut && showShortcutBadge) {
                        ShortcutBadgeRenderer.draw(canvas, badgeCx, badgeCy, badgeSize, progress, density)
                    }
                    if (target.isShellCommandBadge) {
                        ShellCommandBadgeRenderer.draw(canvas, badgeCx, badgeCy, badgeSize, progress, density)
                    }
                    if (target.isMacroBadge) {
                        MacroBadgeRenderer.draw(canvas, badgeCx, badgeCy, badgeSize, progress, density)
                    }
                    if (ToggleActionState.isDotEnabled(context)) {
                        val toggleAction = com.slideindex.app.launcher.QuickLauncherItemCodec
                            .parseActionPayload(target.item.payload)
                        if (toggleAction != null && ToggleActionState.isStateful(toggleAction)) {
                            ToggleActionState.read(context, toggleAction)?.let { on ->
                                drawToggleStateDotTopLeft(canvas, badgeCx, badgeCy, badgeSize, on, density, progress)
                            }
                        }
                    }
                }
            }
        }
    }

    private val iconDstRect = RectF()
    private val iconHighlightRect = RectF()
    private val iconShadowRect = RectF()
    /** 提示卡片里图标外圈的进度用矩形（复用，避免每帧分配）。 */
    private val hintRingRect = RectF()
    private val iconPlatePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconClipPath = Path()
    private val emptyPlusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val toolbarShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E000000 }
    private val toolbarBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val toolbarIconCache = mutableMapOf<Int, Drawable?>()
    private var cachedDashDensity = -1f
    private var cachedEmptyDashEffect: DashPathEffect? = null

    private fun emptyDashEffect(density: Float): DashPathEffect {
        val current = cachedEmptyDashEffect
        if (current != null && cachedDashDensity == density) return current
        return DashPathEffect(floatArrayOf(3.5f * density, 2.5f * density), 0f).also {
            cachedDashDensity = density
            cachedEmptyDashEffect = it
        }
    }

    private fun toolbarIconDrawable(context: Context, resId: Int): Drawable? =
        toolbarIconCache.getOrPut(resId) {
            ContextCompat.getDrawable(context.applicationContext, resId)?.mutate()
        }

    private fun drawAppIcon(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        radius: Float,
        bitmap: android.graphics.Bitmap,
        highlighted: Boolean,
        density: Float,
        progress: Float,
        cornerRadiusRatio: Float,
        shadowPaint: Paint,
        strokePaint: Paint,
        iconPaint: Paint,
        isClone: Boolean,
        iconShape: FvIconShape = FvIconShape.ROUNDED_RECT,
        matched: Boolean = false,
    ) {
        val diameter = radius * 2f
        val left = centerX - radius
        val top = centerY - radius
        val right = left + diameter
        val bottom = top + diameter
        iconDstRect.set(left, top, right, bottom)

        iconPaint.isFilterBitmap = true
        iconPaint.alpha = 255
        IconMaskDraw.draw(canvas, bitmap, iconDstRect, iconShape, iconPaint)

        // 分身黄点：裁剪之外画，圆形图标用 45° 圆内安全位
        if (isClone) {
            com.slideindex.app.util.CloneBadge.draw(
                canvas,
                centerX,
                centerY,
                diameter,
                progress,
                circular = iconShape == FvIconShape.CIRCLE,
            )
        }

        if (matched) {
            strokePaint.style = Paint.Style.STROKE
            strokePaint.pathEffect = null
            strokePaint.color = MATCH_RING
            strokePaint.strokeWidth = 2.5f * density
            val strokeOffset = 1.5f * density
            iconHighlightRect.set(
                left - strokeOffset,
                top - strokeOffset,
                right + strokeOffset,
                bottom + strokeOffset,
            )
            iconClipPath.reset()
            QuickLauncherIconMask.outlinePathFor(iconShape, iconHighlightRect, iconClipPath)
            canvas.drawPath(iconClipPath, strokePaint)
        }

        // 选中/悬停的白圈后画，盖过命中红框，明确当前焦点。
        if (highlighted) {
            strokePaint.style = Paint.Style.STROKE
            strokePaint.pathEffect = null
            strokePaint.color = HIGHLIGHT_RING
            strokePaint.strokeWidth = 2.5f * density
            val strokeOffset = 1.5f * density
            iconHighlightRect.set(
                left - strokeOffset,
                top - strokeOffset,
                right + strokeOffset,
                bottom + strokeOffset,
            )
            iconClipPath.reset()
            QuickLauncherIconMask.outlinePathFor(iconShape, iconHighlightRect, iconClipPath)
            canvas.drawPath(iconClipPath, strokePaint)
        }
    }

    private fun drawEmptySlot(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        radius: Float,
        highlighted: Boolean,
        density: Float,
        progress: Float,
        cornerRadiusRatio: Float,
        shadowPaint: Paint,
        fillPaint: Paint,
        strokePaint: Paint,
        plusPaint: Paint,
        iconShape: FvIconShape = FvIconShape.ROUNDED_RECT,
    ) {
        val isDark = com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconPlateCurrentDark?.invoke() == true
        val diameter = radius * 2f
        val inset = 0.75f * density
        val left = centerX - radius + inset
        val top = centerY - radius + inset
        val right = left + diameter - inset * 2f
        val bottom = top + diameter - inset * 2f
        val alphaScale = progress.coerceIn(0f, 1f)

        fillPaint.color = when {
            highlighted -> if (isDark) EMPTY_FILL_DARK_HIGHLIGHT else EMPTY_FILL_LIGHT_HIGHLIGHT
            else -> if (isDark) EMPTY_FILL_DARK else EMPTY_FILL_LIGHT
        }
        fillPaint.alpha = (Color.alpha(fillPaint.color) * alphaScale).toInt().coerceIn(0, 255)

        strokePaint.style = Paint.Style.STROKE
        strokePaint.pathEffect = if (highlighted) null else emptyDashEffect(density)
        strokePaint.color = when {
            highlighted -> if (isDark) EMPTY_STROKE_DARK_HIGHLIGHT else EMPTY_STROKE_LIGHT_HIGHLIGHT
            else -> if (isDark) EMPTY_STROKE_DARK else EMPTY_STROKE_LIGHT
        }
        strokePaint.alpha = (Color.alpha(strokePaint.color) * alphaScale).toInt().coerceIn(0, 255)
        strokePaint.strokeWidth = (if (highlighted) 1.6f else 1.25f) * density

        iconDstRect.set(left, top, right, bottom)
        iconClipPath.reset()
        QuickLauncherIconMask.outlinePathFor(iconShape, iconDstRect, iconClipPath)
        canvas.drawPath(iconClipPath, fillPaint)
        canvas.drawPath(iconClipPath, strokePaint)
        strokePaint.pathEffect = null

        val plusArm = radius * 0.34f
        emptyPlusPaint.color = when {
            highlighted -> if (isDark) PLUS_COLOR_DARK_HIGHLIGHT else PLUS_COLOR_LIGHT_HIGHLIGHT
            else -> if (isDark) PLUS_COLOR_DARK else PLUS_COLOR_LIGHT
        }
        emptyPlusPaint.alpha = (Color.alpha(emptyPlusPaint.color) * alphaScale).toInt().coerceIn(0, 255)
        emptyPlusPaint.strokeWidth = (if (highlighted) 2.1f else 1.8f) * density
        canvas.drawLine(centerX - plusArm, centerY, centerX + plusArm, centerY, emptyPlusPaint)
        canvas.drawLine(centerX, centerY - plusArm, centerX, centerY + plusArm, emptyPlusPaint)
    }

    private fun drawToolbarButton(
        context: Context,
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        radius: Float,
        highlighted: Boolean,
        active: Boolean,
        editMode: Boolean,
        density: Float,
        fillPaint: Paint,
        button: FvToolbarButton,
    ) {
        val isDark = com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconPlateCurrentDark?.invoke() == true
        val drawRadius = if (highlighted) radius * 1.12f else radius
        val emphasized = highlighted || active

        // 柔和微阴影
        canvas.drawCircle(centerX, centerY + 1.5f * density, drawRadius * 1.02f, toolbarShadowPaint)

        // 现代微透半透明毛玻璃胶囊底板
        fillPaint.color = when {
            highlighted -> if (isDark) 0xA6424242.toInt() else 0xF0FFFFFF.toInt()
            active -> if (isDark) 0x8C3A4249.toInt() else 0xE6F0FDFA.toInt()
            else -> if (isDark) 0x59212121.toInt() else 0x99FFFFFF.toInt()
        }
        canvas.drawCircle(centerX, centerY, drawRadius, fillPaint)

        // 边缘细微轮廓线（毛玻璃边缘高光）
        toolbarBorderPaint.color = when {
            highlighted -> if (isDark) HIGHLIGHT_RING else TOOLBAR_ACCENT_LIGHT
            active -> if (isDark) 0xB3FFFFFF.toInt() else 0x990F766E.toInt()
            else -> if (isDark) 0x33FFFFFF else 0x26000000
        }
        toolbarBorderPaint.strokeWidth = (if (emphasized) 1.6f else 0.8f) * density
        canvas.drawCircle(centerX, centerY, drawRadius, toolbarBorderPaint)

        val iconTint = if (emphasized) {
            if (isDark) Color.WHITE else TOOLBAR_ACCENT_LIGHT
        } else {
            if (isDark) 0xEEFFFFFF.toInt() else 0xFF374151.toInt()
        }
        val iconRes = when (button) {
            FvToolbarButton.MOVE -> R.drawable.ic_ring_toolbar_move
            FvToolbarButton.PIN -> if (editMode) R.drawable.ic_ring_toolbar_done else R.drawable.ic_ring_toolbar_edit
            FvToolbarButton.SETTINGS -> R.drawable.ic_ring_toolbar_settings
            FvToolbarButton.KEYBOARD -> R.drawable.ic_ring_toolbar_keyboard
        }
        val drawable = toolbarIconDrawable(context, iconRes) ?: return
        val halfIcon = (drawRadius * 0.54f).toInt().coerceAtLeast(1)
        val cx = centerX.toInt()
        val cy = centerY.toInt()
        drawable.setTint(iconTint)
        drawable.setBounds(cx - halfIcon, cy - halfIcon, cx + halfIcon, cy + halfIcon)
        drawable.draw(canvas)
    }

    private fun drawSelectionPreview(
        canvas: Canvas,
        side: FvRingLauncherSide,
        label: String,
        bitmap: android.graphics.Bitmap,
        density: Float,
        progress: Float,
        cornerRadiusRatio: Float,
        /** 提示卡片里图标外圈的进度：0..1；-1 = 不画。 */
        hintRingProgress: Float = -1f,
        /** 长按到时间且目标是"小窗"时，在图标右下角画画中画角标。 */
        hintPipArmed: Boolean = false,
        /** 分身条目：图标右上角补黄点（画在形状裁剪之外）。 */
        isClone: Boolean = false,
        iconShape: FvIconShape = FvIconShape.ROUNDED_RECT,
        /** 覆盖默认 92dp 的预览位置，用于避开检索输入条。 */
        previewInsetPx: Float? = null,
    ): Triple<Float, Float, Float>? {
        val centerX = canvas.width * 0.5f
        val iconSizePx = 54f * density
        val iconRadius = iconSizePx * 0.5f
        val resolvedPreviewInsetPx = previewInsetPx ?: (92f * density)
        val iconCenterY = when (side) {
            FvRingLauncherSide.TOP -> canvas.height - resolvedPreviewInsetPx
            FvRingLauncherSide.BOTTOM,
            FvRingLauncherSide.LEFT,
            FvRingLauncherSide.RIGHT,
            -> resolvedPreviewInsetPx
        }
        val alpha = (255f * progress).toInt().coerceIn(0, 255)

        val iconRect = RectF(
            centerX - iconRadius,
            iconCenterY - iconRadius,
            centerX + iconRadius,
            iconCenterY + iconRadius,
        )

        val previewIconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }
        IconMaskDraw.draw(canvas, bitmap, iconRect, iconShape, previewIconPaint)

        if (isClone) {
            com.slideindex.app.util.CloneBadge.draw(
                canvas,
                centerX,
                iconCenterY,
                iconSizePx,
                alpha / 255f,
                circular = iconShape == FvIconShape.CIRCLE,
            )
        }

        // 图标外圈的进度线（长按倒计时）：外扩 = 半边笔宽 + 1dp 间隙，贴在图标外侧。
        if (hintRingProgress >= 0f) {
            val inflate = HintRingRenderer.STROKE_DP * density * 0.5f + 1f * density
            hintRingRect.set(
                iconRect.left - inflate,
                iconRect.top - inflate,
                iconRect.right + inflate,
                iconRect.bottom + inflate,
            )
            HintRingRenderer.draw(
                canvas = canvas,
                icon = bitmap,
                bounds = hintRingRect,
                progress = hintRingProgress,
                density = density,
                shape = iconShape,
            )
        }
        // 长按到时间且目标是"小窗" → 图标右下角一个画中画角标
        if (hintPipArmed && hintRingProgress >= 1f) {
            HintRingRenderer.drawPipBadge(canvas = canvas, iconBounds = iconRect, density = density)
        }

        if (label.isNotBlank()) {
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 15f * density
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                this.alpha = alpha
                setShadowLayer(3.5f * density, 0f, 1.5f * density, Color.BLACK)
            }
            val maxWidth = canvas.width * 0.7f
            val fitted = TextUtils.ellipsize(label, textPaint, maxWidth, TextUtils.TruncateAt.END)
            val textY = when (side) {
                FvRingLauncherSide.TOP ->
                    iconCenterY - iconRadius - 16f * density - textPaint.descent() * 0.4f
                FvRingLauncherSide.BOTTOM,
                FvRingLauncherSide.LEFT,
                FvRingLauncherSide.RIGHT,
                ->
                    iconCenterY + iconRadius + 16f * density - textPaint.ascent() * 0.4f
            }
            canvas.drawText(fitted, 0, fitted.length, centerX, textY, textPaint)
        }

        return Triple(centerX, iconCenterY, iconSizePx)
    }
}
