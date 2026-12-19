package com.slideindex.app.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeGeometry

/**
 * 「雾」底板：一颗**不带阴影**的白色雾面球。
 *
 * 视觉来自悬浮触控板收缩成的那颗球（白球 + 一圈柔白亮边），但把投影去掉了：
 * 投影在悬浮窗里会跟着壁纸走、还会和小格子的其它元素打架，用户明确要求不要。
 *
 * 分四层（都由 `Canvas` 画，不依赖 Compose，供位图烘焙用）：
 * 1. 球体：径向白，中心 55% → 边缘 34%，到轮廓处被形状裁掉；
 * 2. 体积：竖向灰调，底部一点点灰，避免看起来像一张白贴纸；
 * 3. 亮边：0.965 半径 5.5% 宽的白线（235）+ 0.905 半径 10% 宽的柔和内光（90）；
 * 4. 底弧：仅圆形底板，底部一道更亮的高光弧，对应参考图下沿的反光。
 *
 * 「霾」复用同一套绘制，只是在整块底板（含亮边和底弧）上再叠一层 60% 黑；形状与
 * 随后绘制的图标线条颜色不变，这就是「雾」与「霾」唯一的区别。
 *
 * 颜色、透明度都是烘焙进位图的值，改这里只影响新画的图；缓存 key 里带了
 * `IconPlateModeState.plateCacheStamp`，模式 / 线条颜色变了会自动重画。
 */
object IconPlatePainter {

    /** 雾球中心白（0x8C = 55%）。 */
    private const val BODY_CENTER_ALPHA = 0x8C
    private const val BODY_MID_ALPHA = 0x70
    private const val BODY_EDGE_ALPHA = 0x40
    private const val BODY_FADE_ALPHA = 0x00

    /** 底部灰调（越靠近底边越灰）。 */
    private const val SHADE_MAX_ALPHA = 0x2E
    private const val SHADE_TINT = 0x78848A

    private const val RIM_ALPHA = 0xEB
    private const val INNER_GLOW_ALPHA = 0x5A
    private const val BOTTOM_ARC_ALPHA = 0xBE

    /**
     * 在 [sizePx] 见方的画布上画一颗雾面球。
     *
     * @param fvShape 面板的图标形状；非空时用 `IconShapeGeometry` 的同一条轮廓，
     *   保证面板那层掩膜不会二次切边。为 null 时退回 [plateShape] 的几何。
     * @param backgroundDarken 底板背景黑色叠层比例（0 = 雾，0.6 = 霾）；只压暗底板，
     *   不动随后绘制的图标线条。
     */
    fun drawFog(
        canvas: Canvas,
        sizePx: Int,
        fvShape: FvIconShape? = null,
        plateShape: GestureActionPlateShape? = null,
        backgroundDarken: Float = 0f,
    ) {
        if (sizePx <= 0) return
        val s = sizePx.toFloat()
        val rect = RectF(0f, 0f, s, s)
        val path = outlinePath(fvShape, plateShape, rect)
        val center = s / 2f

        val layer = canvas.save()
        canvas.clipPath(path)

        // 1) 球体：径向白。半径比轮廓大，让轮廓处的白更实，边缘交给亮边收口。
        canvas.drawRect(
            rect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    center, center, s * 0.72f,
                    intArrayOf(
                        Color.argb(BODY_CENTER_ALPHA, 255, 255, 255),
                        Color.argb(BODY_MID_ALPHA, 255, 255, 255),
                        Color.argb(BODY_EDGE_ALPHA, 255, 255, 255),
                        Color.argb(BODY_FADE_ALPHA, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.55f, 0.86f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        // 2) 体积：底部一抹灰，球才不会像平涂的白圆。
        canvas.drawRect(
            rect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, s * 0.35f, 0f, s,
                    Color.argb(0x00, (SHADE_TINT shr 16) and 0xFF, (SHADE_TINT shr 8) and 0xFF, SHADE_TINT and 0xFF),
                    Color.argb(SHADE_MAX_ALPHA, (SHADE_TINT shr 16) and 0xFF, (SHADE_TINT shr 8) and 0xFF, SHADE_TINT and 0xFF),
                    Shader.TileMode.CLAMP,
                )
            },
        )

        // 3) 亮边：沿轮廓内缩画两圈（外圈实、内圈软），收住雾面球的边界。
        drawInsetStroke(canvas, path, center, inset = 0.965f, widthRatio = 0.055f, alpha = RIM_ALPHA)
        drawInsetStroke(canvas, path, center, inset = 0.9f, widthRatio = 0.1f, alpha = INNER_GLOW_ALPHA)

        // 4) 底弧：参考图里球的下沿有一道更亮的高光，只对圆形底板生效。
        //    半径是 center 的 98.5%，不是画布边长 s 的 98.5%（后者整条弧会落到画布外）。
        //    此刻还带着 path 的裁剪，描边不会越出雾球轮廓。
        if (isCircle(fvShape, plateShape)) {
            val arcRadius = center * 0.985f
            canvas.drawArc(
                RectF(
                    center - arcRadius,
                    center - arcRadius,
                    center + arcRadius,
                    center + arcRadius,
                ),
                25f, 130f, false,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.05f
                    color = Color.argb(BOTTOM_ARC_ALPHA, 255, 255, 255)
                },
            )
        }

        canvas.restoreToCount(layer)

        // 「霾」：与雾完全相同的底板，最后在背景上压一层 60% 黑（图标线条在 drawFog 之外画，不受影响）
        if (backgroundDarken > 0f) {
            val darken = backgroundDarken.coerceIn(0f, 1f)
            val layer = canvas.save()
            canvas.clipPath(path)
            canvas.drawRect(
                rect,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((darken * 255f + 0.5f).toInt(), 0, 0, 0)
                },
            )
            canvas.restoreToCount(layer)
        }
    }

    /** 沿轮廓内缩一圈描边（不越出形状边界）。 */
    private fun drawInsetStroke(
        canvas: Canvas,
        path: Path,
        center: Float,
        inset: Float,
        widthRatio: Float,
        alpha: Int,
    ) {
        val layer = canvas.save()
        canvas.scale(inset, inset, center, center)
        canvas.drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                // 缩放过之后描边视觉宽度是 widthRatio*inset，这里补回来
                strokeWidth = center * 2f * widthRatio / inset
                color = Color.argb(alpha, 255, 255, 255)
            },
        )
        canvas.restoreToCount(layer)
    }

    private fun outlinePath(
        fvShape: FvIconShape?,
        plateShape: GestureActionPlateShape?,
        rect: RectF,
    ): Path {
        val path = Path()
        if (fvShape != null) {
            // 与面板掩膜共用同一条轮廓，面板二次裁剪不会再切出直边 / 缺角
            IconShapeGeometry.outlinePath(fvShape, rect, path)
            return path
        }
        if (isCircle(null, plateShape)) {
            path.addOval(rect, Path.Direction.CW)
            return path
        }
        val corner = rect.width() * (plateShape?.cornerRadiusRatio ?: GestureActionPlateShape.ROUNDED_RECT.cornerRadiusRatio)
        path.addRoundRect(rect, corner, corner, Path.Direction.CW)
        return path
    }

    private fun isCircle(fvShape: FvIconShape?, plateShape: GestureActionPlateShape?): Boolean {
        if (fvShape != null) return fvShape == FvIconShape.CIRCLE
        return plateShape == GestureActionPlateShape.CIRCLE
    }
}
