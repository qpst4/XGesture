package com.slideindex.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeGeometry
import com.slideindex.app.ui.gestureActionImageVector

enum class GestureActionPlateShape(val cornerRadiusRatio: Float) {
    /** 经典圆角矩形（22% 圆角）。 */
    ROUNDED_RECT(0.22f),

    /** 圆形（底板直接画圆）。 */
    CIRCLE(0.50f),

    /** 平滑方圆（35% 圆角）。 */
    SQUIRCLE(0.35f),

    /** 微圆角方形（8% 圆角）。 */
    SQUARE(0.08f),
}

object GestureActionIconBitmap {
    /** 43：13 个系统开关在 ToggleMode.OFF 时切换为对应 off 图标，缓存整体失效。 */
    private const val CACHE_VERSION = 43

    /** 保持与 Filled 面板内边距一致的比例（无底板时） */
    private const val CONTENT_SCALE_BARE = 0.75f
    /** 置于自适应底板内的图标比例（留出舒适内边距，如同标准 App 图标） */
    private const val CONTENT_SCALE_PLATE = 0.54f
    /** 圆形满铺底板（边角轮盘等圆形槽位） */
    private const val CONTENT_SCALE_CIRCLE_PLATE = 0.66f

    private val cache = object : LruCache<String, Bitmap>(96) {}

    fun evictAll() {
        cache.evictAll()
    }

    fun preload(
        action: GestureAction,
        sizePx: Int,
        tintArgb: Int = android.graphics.Color.WHITE,
        outlined: Boolean = false,
        withPlate: Boolean = false,
        plateShape: GestureActionPlateShape = GestureActionPlateShape.ROUNDED_RECT,
        fvShape: FvIconShape? = null,
    ) {
        get(action, sizePx, tintArgb, outlined, withPlate, plateShape, fvShape)
    }

    fun get(
        action: GestureAction,
        sizePx: Int,
        tintArgb: Int = android.graphics.Color.WHITE,
        outlined: Boolean = false,
        withPlate: Boolean = false,
        plateShape: GestureActionPlateShape = GestureActionPlateShape.ROUNDED_RECT,
        /**
         * 面板的图标形状。非空时背板**用面板同一套几何**画（[IconShapeGeometry]），
         * 不再走 [plateShape] 的圆角矩形；这样面板那层掩膜裁的就是同一条轮廓，不会二次切边。
         * null = 保持历史行为（只按 [plateShape] 烤圆角矩形）。
         */
        fvShape: FvIconShape? = null,
    ): Bitmap {
        val safeSize = sizePx.coerceAtLeast(1)
        val cacheKey = cacheKey(action, safeSize, tintArgb, outlined, withPlate, plateShape, fvShape)
        cache.get(cacheKey)?.let { return it }
        val imageVector = gestureActionImageVector(action, outlined)
        val bitmap = render(imageVector, safeSize, tintArgb, withPlate, plateShape, action, fvShape)
        cache.put(cacheKey, bitmap)
        return bitmap
    }

    fun clear() {
        cache.evictAll()
    }

    private fun cacheKey(
        action: GestureAction,
        sizePx: Int,
        tintArgb: Int,
        outlined: Boolean,
        withPlate: Boolean,
        plateShape: GestureActionPlateShape,
        fvShape: FvIconShape?,
    ): String =
        "$CACHE_VERSION:${action.type.id}:${action.payload}:$sizePx:$tintArgb:$outlined:$withPlate:$plateShape:${fvShape?.name}:${com.slideindex.app.ui.IconPlateModeState.plateCacheStamp}"

    /**
     * 该动作类型的底板渐变色（start → end）。
     *
     * dark = false 时把同一套色相提亮成浅色版（同色系反转），供"浅色"底板使用。
     */
    fun plateGradient(action: GestureAction, dark: Boolean = true): Pair<Int, Int> {
        val base = plateColorsForAction(action)
        if (dark) return base
        return lighten(base.first) to lighten(base.second)
    }

    private fun lighten(argb: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, hsv)
        hsv[1] = (hsv[1] * 0.22f).coerceIn(0f, 1f)
        hsv[2] = 0.94f
        return android.graphics.Color.HSVToColor(android.graphics.Color.alpha(argb), hsv)
    }

    private fun plateColorsForAction(
        action: GestureAction,
        dark: Boolean = true,
    ): Pair<Int, Int> {
        val raw = when (action.type) {
            GestureActionType.BACK,
            GestureActionType.HOME,
            GestureActionType.RECENTS,
            GestureActionType.PREVIOUS_APP,
            GestureActionType.LOCK_SCREEN,
            GestureActionType.LOCK_SCREEN_AND_SILENCE_RING,
            GestureActionType.LOCK_SCREEN_AND_MUTE_ALL,
            GestureActionType.OPEN_NOTIFICATIONS,
            GestureActionType.READ_LATEST_MESSAGE,
            GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW,
            GestureActionType.CLEAR_NOTIFICATIONS,
            GestureActionType.OPEN_QUICK_SETTINGS,
            GestureActionType.POWER_MENU,
            GestureActionType.TASK_SWITCHER -> {
                // 深蓝钢灰质感
                0xFF2D3748.toInt() to 0xFF1A202C.toInt()
            }
            GestureActionType.SCREENSHOT,
            GestureActionType.LONG_SCREENSHOT,
            GestureActionType.REGIONAL_SCREENSHOT_PICK,
            GestureActionType.MOVE_SCREEN,
            GestureActionType.FULLSCREEN_SCREENSHOT_PICK,
            GestureActionType.SCREEN_RECORD,
            GestureActionType.FLASHLIGHT -> {
                // 蓝紫微光质感
                0xFF3B336A.toInt() to 0xFF231E44.toInt()
            }
            GestureActionType.EXECUTE_SHELL_COMMAND,
            GestureActionType.SHELL_COMMAND_PANEL -> {
                // 极客暗黑终端质感
                0xFF24292E.toInt() to 0xFF161A1D.toInt()
            }
            GestureActionType.OPEN_STASH_PANEL,
            GestureActionType.OPEN_CLIPBOARD_PANEL,
            GestureActionType.OPEN_CLIPBOARD_FLOAT,
            GestureActionType.CLIPBOARD_PICK,
            GestureActionType.CLIPBOARD_PASTE,
            GestureActionType.QUICK_LAUNCHER,
            GestureActionType.HONEYCOMB_LAUNCHER,
            GestureActionType.APP_RING_LAUNCHER,
            GestureActionType.HOLOGRAPHIC_LAUNCHER,
            GestureActionType.SEARCH_PANEL,
            GestureActionType.QUICK_TOOLS_OVERLAY -> {
                // 沉稳冷青灰
                0xFF23353A.toInt() to 0xFF142226.toInt()
            }
            GestureActionType.QUICK_MENU -> {
                // 暖琥珀：与「快速工具（悬浮窗）」的冷青灰刻意区分开
                0xFF4A3A1E.toInt() to 0xFF2E2413.toInt()
            }
            else -> {
                // 默认优雅深钛灰
                0xFF2F323A.toInt() to 0xFF1E2026.toInt()
            }
        }
        return if (dark) raw else lighten(raw.first) to lighten(raw.second)
    }

    private fun render(
        imageVector: ImageVector,
        sizePx: Int,
        tintArgb: Int,
        withPlate: Boolean,
        plateShape: GestureActionPlateShape,
        action: GestureAction,
        fvShape: FvIconShape? = null,
    ): Bitmap {
        val isDark = com.slideindex.app.ui.IconPlateModeState.currentDark()
        // 浅色底板必须配深色线条，否则白线画在浅底上会灰蒙蒙
        // 雾/霾面球是白的：线条改用主题强调色，白线会在球上直接消失
        val fog = com.slideindex.app.ui.IconPlateModeState.usesFogPlate()
        val effectiveTint = if (withPlate) {
            when {
                fog -> com.slideindex.app.ui.IconPlateModeState.fogGlyphArgb
                isDark -> android.graphics.Color.WHITE
                else -> android.graphics.Color.BLACK
            }
        } else {
            tintArgb
        }

        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        if (withPlate) drawPlate(canvas, sizePx, plateShape, action, isDark, fvShape)
        drawGlyph(canvas, imageVector, sizePx, effectiveTint, withPlate, plateShape)
        return bitmap
    }

    /**
     * 自适应底板：竖向渐变 + 按 [plateShape]（或面板的 [fvShape]）的轮廓。
     *
     * ⚠️ 这里**不画描边**。早先底板最外沿有一圈 20% 白（浅色 10% 黑）的内描边，
     * 但底板是铺满整张位图的，描边外沿就是位图外沿；面板拿到成品图后还会按
     * 自己的图标形状再裁一刀（圆 / 方圆 / 圆角矩形），这把刀会把描边切掉一部分——
     * 圆和圆角矩形只在四个边中点相切，于是深色模式下四条边各剩一小段白线，
     * 看起来像图标被裁坏了。描边要保留就得让烤图知道面板形状（两次形状一致），
     * 这里选择直接不画，边缘只留底板自身的抗锯齿。
     *
     * [fvShape] 非空时用 [IconShapeGeometry] 画**和面板掩膜同一条轮廓**：这是"两次形状一致"
     * 的正解——以前固定按 22% 圆角矩形烤，面板选方圆/超椭圆时就会切出新的直边和缺角。
     */
    private fun drawPlate(
        canvas: Canvas,
        sizePx: Int,
        plateShape: GestureActionPlateShape,
        action: GestureAction,
        isDark: Boolean,
        fvShape: FvIconShape? = null,
    ) {
        val plateRect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val cornerRadius = sizePx * plateShape.cornerRadiusRatio
        val center = sizePx / 2f
        val plateRadius = center

        // 「雾」/「霾」：不带阴影的雾面球，形状与面板掩膜共用同一条轮廓
        if (com.slideindex.app.ui.IconPlateModeState.usesFogPlate()) {
            IconPlatePainter.drawFog(
                canvas = canvas,
                sizePx = sizePx,
                fvShape = fvShape,
                plateShape = plateShape,
                backgroundDarken = com.slideindex.app.ui.IconPlateModeState.fogPlateBackgroundDarken,
            )
            return
        }

        val (topColor, bottomColor) = plateColorsForAction(
            action,
            dark = isDark,
        )
        val shader = LinearGradient(
            0f, 0f, 0f, sizePx.toFloat(),
            topColor, bottomColor,
            Shader.TileMode.CLAMP,
        )
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
        }
        when {
            fvShape != null -> {
                // 与面板掩膜共用 IconShapeGeometry：底板和掩膜是同一条路径，不会被二次切边。
                val path = android.graphics.Path()
                IconShapeGeometry.outlinePath(fvShape, plateRect, path)
                canvas.drawPath(path, bgPaint)
            }

            plateShape == GestureActionPlateShape.CIRCLE ->
                canvas.drawCircle(center, center, plateRadius, bgPaint)

            else -> canvas.drawRoundRect(plateRect, cornerRadius, cornerRadius, bgPaint)
        }
        // 仅底板，不画内描边：见上方说明（会被面板的二次形状裁剪切成四段浅线）。
    }

    /** 只画字形（不动底板），底板内边距按 0.54 / 0.66 / 0.75 三档。 */
    private fun drawGlyph(
        canvas: Canvas,
        imageVector: ImageVector,
        sizePx: Int,
        tintArgb: Int,
        withPlate: Boolean,
        plateShape: GestureActionPlateShape,
    ) {
        val contentScale = when {
            !withPlate -> CONTENT_SCALE_BARE
            plateShape == GestureActionPlateShape.CIRCLE -> CONTENT_SCALE_CIRCLE_PLATE
            else -> CONTENT_SCALE_PLATE
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
        }
        val scale = minOf(
            sizePx / imageVector.viewportWidth,
            sizePx / imageVector.viewportHeight,
        ) * contentScale
        val dx = (sizePx - imageVector.viewportWidth * scale) / 2f
        val dy = (sizePx - imageVector.viewportHeight * scale) / 2f
        canvas.withTranslation(dx, dy) {
            scale(scale, scale)
            drawGroup(this, paint, imageVector.root)
        }
    }

    private fun drawGroup(
        canvas: Canvas,
        paint: Paint,
        group: VectorGroup,
    ) {
        canvas.withTranslation(group.translationX, group.translationY) {
            if (group.pivotX != 0f || group.pivotY != 0f) {
                scale(group.scaleX, group.scaleY, group.pivotX, group.pivotY)
                rotate(group.rotation, group.pivotX, group.pivotY)
            } else {
                scale(group.scaleX, group.scaleY)
                rotate(group.rotation)
            }
            group.forEach { node -> drawNode(this, paint, node) }
        }
    }

    private fun drawNode(
        canvas: Canvas,
        paint: Paint,
        node: VectorNode,
    ) {
        when (node) {
            is VectorPath -> drawVectorPath(canvas, paint, node)
            is VectorGroup -> drawGroup(canvas, paint, node)
        }
    }

    private fun drawVectorPath(
        canvas: Canvas,
        paint: Paint,
        vectorPath: VectorPath,
    ) {
        val composePath = Path().apply {
            addPath(vectorPath.pathData.toPath())
            fillType = vectorPath.pathFillType
        }
        val androidPath = composePath.asAndroidPath()
        val baseAlpha = paint.alpha

        if (vectorPath.hasVisibleFill()) {
            val fillPaint = Paint(paint).apply {
                style = Paint.Style.FILL
                alpha = (vectorPath.fillAlpha * baseAlpha).toInt().coerceIn(0, 255)
            }
            canvas.drawPath(androidPath, fillPaint)
        }

        val strokeWidth = vectorPath.strokeLineWidth
        if (strokeWidth <= 0f || vectorPath.strokeAlpha <= 0f) return
        if (vectorPath.hasVisibleFill() && vectorPath.pathFillType == PathFillType.EvenOdd) return

        val strokePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            alpha = (vectorPath.strokeAlpha * baseAlpha).toInt().coerceIn(0, 255)
            strokeCap = vectorPath.strokeLineCap.toAndroidCap()
            strokeJoin = vectorPath.strokeLineJoin.toAndroidJoin()
            strokeMiter = vectorPath.strokeLineMiter
        }
        canvas.drawPath(androidPath, strokePaint)
    }

    private fun VectorPath.hasVisibleFill(): Boolean {
        if (fillAlpha <= 0f) return false
        return when (val brush = fill) {
            null -> false
            is SolidColor -> brush.value.alpha > 0.01f
            else -> true
        }
    }

    private fun StrokeCap.toAndroidCap(): Paint.Cap = when (this) {
        StrokeCap.Round -> Paint.Cap.ROUND
        StrokeCap.Square -> Paint.Cap.SQUARE
        else -> Paint.Cap.BUTT
    }

    private fun StrokeJoin.toAndroidJoin(): Paint.Join = when (this) {
        StrokeJoin.Round -> Paint.Join.ROUND
        StrokeJoin.Bevel -> Paint.Join.BEVEL
        else -> Paint.Join.MITER
    }
}
