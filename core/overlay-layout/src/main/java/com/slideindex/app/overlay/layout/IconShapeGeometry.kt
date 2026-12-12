package com.slideindex.app.overlay.layout

import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * 「图标形状 → 轮廓路径」的**唯一**几何实现。
 *
 * 在此之前同一件事有两份实现，口径还不一致：
 * - [IconShapeNormalizer.createClipPath]：半径按 `min(width, height)` 算，ORIGINAL 返回 null（不裁）；
 * - `QuickLauncherIconMask.outlinePathFor`：半径按 `width` 算，ORIGINAL 用系统自适应掩膜。
 *
 * 同一个形状在两边会给出不同轮廓（bounds 非正方形时尤其明显，"圆" 会变成椭圆），
 * 而且各面板各挑一份用。现在两边都只转调这里：
 *
 * - 半径统一按**短边**算；
 * - "要不要裁"由 [createClipPath] 的 `null` 语义表达（[FvIconShape.ORIGINAL] = 不裁）；
 * - 需要"一定有一条路径"的场景（阴影 / 描边 / 背板）用 [outlinePath]，ORIGINAL 走系统自适应掩膜。
 *
 * [FvIconShape.SQUIRCLE] 用真超椭圆 `|x|^n + |y|^n = 1`（[SQUIRCLE_EXPONENT]），不再是圆角矩形：
 * 圆角矩形的"直线段 → 圆弧"在接缝处有曲率突变，视觉上就是"边是直的、角被切了一刀"。
 * 超椭圆处处连续，没有直线段，也没有接缝。指数越小越圆（2 = 正圆），越大越方。
 *
 * 改动这里要看的影响面：应用索引、任务切换器、快速启动器、圆环、蜂窝、全息、边角轮盘、3D 面板。
 */
object IconShapeGeometry {

    /**
     * [FvIconShape.SQUIRCLE] 的超椭圆指数。
     *
     * `|x|^n + |y|^n = 1`：n = 2 是正圆，n → ∞ 是正方形，iOS 那套在 5 附近。
     * 取 4 是"方圆"的常用值：顶部平缓、四角饱满，且没有直线段。
     * 设成 0 可退回历史的 35% 圆角矩形（只用于 A/B，不要长期留两个观感）。
     */
    const val SQUIRCLE_EXPONENT = 4f

    /** 超椭圆折线精度：128 段（约 2.8°）在 200px 图标上弦高误差 < 0.1px。 */
    private const val SUPER_ELLIPSE_SEGMENTS = 128

    private val UNIT_BOUNDS = RectF(0f, 0f, 1f, 1f)
    private val tmpMatrix = Matrix()

    private var cachedAdaptiveUnitPath: Path? = null

    /**
     * 圆角半径占**短边**的比例。
     *
     * [FvIconShape.CIRCLE] 的 0.5 等价于内切圆；[FvIconShape.ORIGINAL] 只是"取不到系统掩膜时"的
     * 兜底比例（正常路径不会用到）。
     */
    fun cornerRadiusRatio(shape: FvIconShape): Float = when (shape) {
        FvIconShape.SQUIRCLE -> 0.35f
        FvIconShape.CIRCLE -> 0.50f
        FvIconShape.ROUNDED_RECT -> 0.22f
        FvIconShape.SQUARE -> 0.08f
        FvIconShape.ORIGINAL -> 0.22f
    }

    /**
     * 裁切路径。返回 `null` 表示这个形状**不该裁**（[FvIconShape.ORIGINAL]：
     * 系统自适应图标自己已经带过掩膜，再裁一次只会多出一圈毛边）。
     */
    @JvmStatic
    fun createClipPath(
        shape: FvIconShape,
        bounds: RectF,
        out: Path = Path(),
    ): Path? {
        if (shape.isOriginal) return null
        out.reset()
        fillPath(shape, bounds, out)
        return out
    }

    /**
     * 一定返回一条路径的版本：阴影、描边、空槽位底色这类"必须画出来"的地方用。
     *
     * 与 [createClipPath] 的唯一区别是 [FvIconShape.ORIGINAL]：这里退回系统自适应掩膜（取不到时
     * 退回 22% 圆角），而不是"不画"。
     */
    @JvmStatic
    @Synchronized
    fun outlinePath(
        shape: FvIconShape,
        bounds: RectF,
        out: Path,
    ): Path {
        out.rewind()
        if (shape.isOriginal && fillAdaptiveMask(bounds, out)) return out
        fillPath(shape, bounds, out)
        return out
    }

    private fun fillPath(shape: FvIconShape, bounds: RectF, out: Path) {
        val minDim = minOf(bounds.width(), bounds.height())
        if (minDim <= 0f) return
        when {
            shape == FvIconShape.CIRCLE -> out.addCircle(
                bounds.centerX(),
                bounds.centerY(),
                minDim / 2f,
                Path.Direction.CW,
            )

            shape == FvIconShape.SQUIRCLE && SQUIRCLE_EXPONENT > 0f ->
                addSuperEllipse(bounds, SQUIRCLE_EXPONENT, out)

            else -> {
                val radius = minDim * cornerRadiusRatio(shape)
                out.addRoundRect(bounds, radius, radius, Path.Direction.CW)
            }
        }
    }

    private fun addSuperEllipse(bounds: RectF, exponent: Float, out: Path) {
        val buffer = FloatArray(SUPER_ELLIPSE_SEGMENTS * 2)
        val count = superEllipseBoundary(
            exponent = exponent,
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom,
            segments = SUPER_ELLIPSE_SEGMENTS,
            out = buffer,
        )
        out.moveTo(buffer[0], buffer[1])
        for (i in 1 until count) {
            out.lineTo(buffer[2 * i], buffer[2 * i + 1])
        }
        out.close()
    }

    /**
     * 超椭圆边界采样（纯数学，不碰 Android 图形对象，便于单测）。
     *
     * 参数方程：`x = a·sign(cos t)·|cos t|^(2/n)`、`y = b·sign(sin t)·|sin t|^(2/n)`。
     * 点按 x,y 交替写入 [out]，返回点数（写入 2×点数 个 float）。
     */
    fun superEllipseBoundary(
        exponent: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        segments: Int,
        out: FloatArray,
    ): Int {
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val a = (right - left) / 2f
        val b = (bottom - top) / 2f
        val n = exponent.coerceAtLeast(2f)
        val power = 2f / n
        val count = segments.coerceAtLeast(8)
        require(out.size >= count * 2) { "buffer too small: ${out.size} < ${count * 2}" }
        for (i in 0 until count) {
            val t = 2.0 * PI * i / count
            val c = cos(t).toFloat()
            val s = sin(t).toFloat()
            out[2 * i] = cx + a * sign(c) * abs(c).pow(power)
            out[2 * i + 1] = cy + b * sign(s) * abs(s).pow(power)
        }
        return count
    }

    /** 系统自适应图标掩膜（各 OEM 的方圆形状都在这里，比我们自己画的更"本机"）。 */
    @Synchronized
    private fun fillAdaptiveMask(bounds: RectF, out: Path): Boolean {
        val unit = adaptiveUnitPath() ?: return false
        out.set(unit)
        tmpMatrix.reset()
        tmpMatrix.setRectToRect(UNIT_BOUNDS, bounds, Matrix.ScaleToFit.FILL)
        out.transform(tmpMatrix)
        return true
    }

    private fun adaptiveUnitPath(): Path? {
        cachedAdaptiveUnitPath?.let { return it }
        return runCatching {
            val transparent = ColorDrawable(Color.TRANSPARENT)
            val drawable = AdaptiveIconDrawable(transparent, ColorDrawable(Color.TRANSPARENT))
            val viewport = 100
            drawable.setBounds(0, 0, viewport, viewport)
            val mask = Path(drawable.iconMask)
            val maskBounds = RectF()
            mask.computeBounds(maskBounds, true)
            if (maskBounds.isEmpty) return@runCatching null
            val matrix = Matrix()
            matrix.setRectToRect(maskBounds, UNIT_BOUNDS, Matrix.ScaleToFit.FILL)
            mask.transform(matrix)
            mask.also { cachedAdaptiveUnitPath = it }
        }.getOrNull()
    }
}
