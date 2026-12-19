package com.slideindex.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeGeometry
import com.slideindex.app.util.ImageDecodeGuard

/**
 * 把「动作图标」渲染成 Bitmap，供 **Canvas 绘制** 的场景使用（面板格子 / 圆环 / 蜂窝 / 轮盘）。
 *
 * 为什么需要它：那些地方是 `canvas.drawBitmap(...)`，画不了 Compose 的字体字符，
 * 只能先把字符用 Typeface 画进 Bitmap，再交给 Canvas。
 *
 * 返回 null 表示"没有全局覆盖"，调用方继续走原来的默认图标逻辑。
 */
object ActionIconBitmap {

    fun load(
        context: Context,
        action: GestureAction,
        sizePx: Int,
        tintArgb: Int = Color.WHITE,
        withPlate: Boolean = false,
        fvShape: FvIconShape? = null,
    ): Bitmap? {
        val darkPlate = IconPlateModeState.isDark(context)
        // 面板图标 → 动作类型图标 → 应用图标，统一在 ActionIconKeyResolver 里判。
        val key = ActionIconKeyResolver.resolve(context, action) ?: return null
        return loadByKey(context, key, sizePx, tintArgb, withPlate, action, darkPlate, fvShape)
    }

    fun loadByKey(
        context: Context,
        key: String,
        sizePx: Int,
        tintArgb: Int = Color.WHITE,
        withPlate: Boolean = false,
        action: GestureAction? = null,
        darkPlate: Boolean = true,
        /** 面板的图标形状；非空时背板与面板掩膜共用 [IconShapeGeometry]。 */
        fvShape: FvIconShape? = null,
    ): Bitmap? {
        if (sizePx <= 0) return null
        // 1) 图片文件
        if (key.startsWith("file:")) {
            val path = key.removePrefix("file:")
            val raw = ImageDecodeGuard.decodeFile(path, sizePx) ?: return null
            return Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
        }
        // 2) 文字图标
        if (key.startsWith("t:")) {
            return renderText(key.removePrefix("t:"), sizePx, null, tintArgb, withPlate, action, darkPlate, fvShape)
        }
        // 3) 字体图标
        val library = IconFontLibrary.fromKey(key) ?: return null
        val name = key.removePrefix(library.keyPrefix)
        val item = IconFontCatalog.entries(context, library).firstOrNull { it.name == name }
            ?: return null
        val typeface = runCatching { ResourcesCompat.getFont(context, library.fontRes) }.getOrNull()
            ?: return null
        return renderText(
            String(Character.toChars(item.codePoint)),
            sizePx,
            typeface,
            tintArgb,
            withPlate,
            action,
            darkPlate,
            fvShape,
        )
    }

    private fun renderText(
        text: String,
        sizePx: Int,
        typeface: Typeface?,
        tintArgb: Int,
        withPlate: Boolean,
        action: GestureAction?,
        darkPlate: Boolean = true,
        fvShape: FvIconShape? = null,
    ): Bitmap? {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // 与内置动作图标一致的"黑底方块"，否则自定义图标没有底板、线条也不变白
        val fog = com.slideindex.app.ui.IconPlateModeState.usesFogPlate()
        if (withPlate) {
            if (fog) {
                // 「雾」/「霾」底板：雾面球、不画阴影；霾只是在背景上多压 60% 黑
                com.slideindex.app.util.IconPlatePainter.drawFog(
                    canvas,
                    sizePx,
                    fvShape,
                    null,
                    com.slideindex.app.ui.IconPlateModeState.fogPlateBackgroundDarken,
                )
            } else {
                val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    // 用该动作类型的内置底板渐变，而不是死黑，否则和旁边默认图标不协调
                    if (action != null) {
                        val (start, end) = com.slideindex.app.util.GestureActionIconBitmap
                            .plateGradient(action, darkPlate)
                        shader = android.graphics.LinearGradient(
                            0f, 0f, 0f, sizePx.toFloat(),
                            start, end,
                            android.graphics.Shader.TileMode.CLAMP,
                        )
                    } else {
                        color = Color.argb(0xE6, 0x1C, 0x1C, 0x1E)
                    }
                }
                if (fvShape != null) {
                    // 与面板掩膜同一条轮廓，避免面板再裁一刀切出直边/缺角
                    val rect = android.graphics.RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
                    val path = android.graphics.Path()
                    IconShapeGeometry.outlinePath(fvShape, rect, path)
                    canvas.drawPath(path, platePaint)
                } else {
                    val corner = sizePx * 0.22f
                    canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), corner, corner, platePaint)
                }
            }
        }
        // 全 App 统一的文字图标规范：最多 4 字，1 字最大 / 2 字次之 / 3–4 字两行。
        val spec = TextIconLayout.spec(text)
        if (spec != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    withPlate && fog -> com.slideindex.app.ui.IconPlateModeState.fogGlyphArgb
                    darkPlate -> tintArgb
                    else -> Color.BLACK
                }
                textSize = sizePx * spec.fontSizeFraction
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
            }
            val lineHeight = paint.textSize * TextIconLayout.LINE_HEIGHT_FRACTION
            val top = (sizePx - lineHeight * spec.lines.size) / 2f
            spec.lines.forEachIndexed { index, line ->
                val centerY = top + lineHeight * (index + 0.5f)
                val baseline = centerY - (paint.descent() + paint.ascent()) / 2f
                    canvas.drawText(line, sizePx / 2f, baseline, paint)
                }
        }
        return bitmap
    }
}
