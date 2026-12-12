package com.slideindex.app.overlay.layout

import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable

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
 * 改动这里要看的影响面：应用索引、任务切换器、快捷启动器、圆环、蜂窝、全息、边角轮盘、3D 面板。
 */
object IconShapeGeometry {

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
        if (shape == FvIconShape.CIRCLE) {
            out.addCircle(
                bounds.centerX(),
                bounds.centerY(),
                minDim / 2f,
                Path.Direction.CW,
            )
            return
        }
        val radius = minDim * cornerRadiusRatio(shape)
        out.addRoundRect(bounds, radius, radius, Path.Direction.CW)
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
