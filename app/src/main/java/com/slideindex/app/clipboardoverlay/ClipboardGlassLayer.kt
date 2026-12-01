package com.slideindex.app.clipboardoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.MessageGlassMaterial
import com.slideindex.app.overlay.OverlayMaterialSpec

/**
 * 「已复制」浮窗的玻璃层：按原浮窗形状分两块（预览块圆角、操作条胶囊）。
 *
 * 走 [LocalFrostedGlassDrawable] 而不是 `View.background = blurDrawable`：
 * 后者只有"模糊 + 底色"，画不出面板材质的内描边与左上高光，和其它悬浮面板放在一起不像一套。
 * 圆角 / 底色下限 / 文字色统一走 [MessageGlassMaterial]，与贴边卡、侧边气泡同一口径。
 *
 * 模糊不可用（全局关 / 系统不支持跨窗模糊 / 软件渲染）时退材质实色底，不会塌成透明。
 */
internal class ClipboardGlassLayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val frostedGlass = LocalFrostedGlassDrawable { this }
    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = RectF()

    private var spec: OverlayMaterialSpec = OverlayMaterialSpec.DEFAULT
    private var isDark = false
    private var blurAllowed = false

    /** true = 胶囊（圆角取半高），false = 圆角块（取材质圆角并夹半高）。 */
    var pill: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            postInvalidateOnAnimation()
        }

    fun bind(spec: OverlayMaterialSpec, isDark: Boolean, pill: Boolean, blurAllowed: Boolean) {
        this.spec = spec
        this.isDark = isDark
        this.pill = pill
        this.blurAllowed = blurAllowed
        invalidate()
        // 模糊区域要靠一次 surface 事务才被合成器采纳，静止卡片可能再没有下一帧。
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val widthPx = width.toFloat()
        val heightPx = height.toFloat()
        if (widthPx <= 0f || heightPx <= 0f) return
        bounds.set(0f, 0f, widthPx, heightPx)
        val density = resources.displayMetrics.density
        val radius = if (pill) {
            heightPx / 2f
        } else {
            MessageGlassMaterial.cornerRadiusPx(spec, height, density)
        }
        val drawn = frostedGlass.draw(
            canvas = canvas,
            bounds = bounds,
            spec = spec,
            density = density,
            isDark = isDark,
            cornerRadiusPx = radius,
            tintColor = MessageGlassMaterial.tintColor(spec, isDark),
            enabled = blurAllowed,
        )
        if (!drawn) {
            solidPaint.color = spec.solidFallbackColor(isDark)
            canvas.drawRoundRect(bounds, radius, radius, solidPaint)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // 尺寸变化后圆角与模糊区域都要重算，并保证新一帧能把模糊交给合成器。
        postInvalidateOnAnimation()
    }
}
