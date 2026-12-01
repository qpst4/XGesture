package com.slideindex.app.clipboardoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.slideindex.app.R
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.MessageGlassMaterial
import com.slideindex.app.overlay.OverlayBlurGate
import com.slideindex.app.overlay.OverlayMaterialSpec

/**
 * 操作条那块胶囊板的"材质绘制层"。
 *
 * **结构一格都不动**：它替换的就是原来的 `actions_container_background`（同样的约束、负边距、
 * elevation、z 序），形状照抄原 drawable——左右各内缩 `overlay_action_container_minimum_edge_spacing`、
 * 圆角取半高（胶囊）。玻璃关掉时它什么都不画，背景仍由 XML 的
 * `shelf_action_chip_container_background` 负责，和改动前逐像素一致。
 *
 * 玻璃打开时只换"表面材质"：模糊 + 材质底色 + 0.75dp 内描边 + 左上高光/顶部微光
 * （[LocalFrostedGlassDrawable.draw]，与贴边卡 `EdgeCardGlassLayer` 同一套）；
 * 模糊不可用时退材质实色底。
 */
internal class ClipboardGlassPlate @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val frostedGlass = LocalFrostedGlassDrawable { this }
    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = RectF()

    private var spec: OverlayMaterialSpec = OverlayMaterialSpec.DEFAULT
    private var isDark = false
    private var glassEnabled = false
    private var blurAllowed = false

    fun bind(enabled: Boolean, spec: OverlayMaterialSpec, isDark: Boolean) {
        this.spec = spec
        this.isDark = isDark
        this.glassEnabled = enabled
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
        // 总开关 × 系统跨窗模糊能力；硬件加速这条由 drawable 自己兜（失败返回 false）。
        blurAllowed = OverlayBlurGate.canBlur(windowManager, spec.blurEnabled)
        invalidate()
        // 模糊区域要靠一次 surface 事务才被合成器采纳，静止卡片可能再没有下一帧。
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        if (!glassEnabled) return
        val insetPx = resources.getDimensionPixelSize(R.dimen.overlay_action_container_minimum_edge_spacing)
            .toFloat()
        val left = insetPx
        val right = width - insetPx
        val heightPx = height.toFloat()
        if (right <= left || heightPx <= 0f) return
        bounds.set(left, 0f, right, heightPx)
        val radius = heightPx / 2f
        val drawn = frostedGlass.draw(
            canvas = canvas,
            bounds = bounds,
            spec = spec,
            density = resources.displayMetrics.density,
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
        postInvalidateOnAnimation()
    }
}
