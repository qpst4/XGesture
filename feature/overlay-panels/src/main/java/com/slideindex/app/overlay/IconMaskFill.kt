package com.slideindex.app.overlay

import android.graphics.Bitmap
import android.util.LruCache
import kotlin.math.max
import kotlin.math.min

/**
 * 图标按掩膜裁切前的**等比放大量**。
 *
 * 为什么需要它：系统应用图标（`AdaptiveIconDrawable`）把画面画在 108dp 位图正中约 72dp 里，
 * 四周是透明留白。圆环 / 轮盘这类"按掩膜裁切"的场景如果只裁不放大，掩膜边缘根本碰不到画面，
 * 真机表现就是：**设置了图标形状（圆形 / 方圆）却完全没有效果，看到的还是图标自带的轮廓**。
 *
 * 做法：用 alpha 包围盒估算画面占整张位图的比例 `r`，放大量取 `1/r`（封顶 [MAX_SCALE]）：
 * - 自适应图标（`r ≈ 0.66`）→ 约 1.3 倍，画面顶到掩膜边缘；
 * - 满铺图标（用户自定义图片、已烘焙好的动作背板，`r ≈ 1`）→ 1 倍，原样不放大。
 *
 * 采样 40×40 网格足够估比例（不需要精确边界）；结果按位图身份缓存，同一张图只扫一次。
 */
object IconMaskFill {

    /** 放大上限：再大就会把图标内容裁掉太多，宁可留一点边。 */
    private const val MAX_SCALE = 1.34f

    private const val SAMPLE_STEPS = 40
    private const val ALPHA_THRESHOLD = 8
    private const val SCALE_EPSILON = 0.01f

    private val cache = LruCache<Int, Float>(64)

    /** 1f = 不需要放大（画面本来就铺满，或探测失败）。 */
    fun scaleFor(bitmap: Bitmap): Float {
        val key = System.identityHashCode(bitmap)
        cache.get(key)?.let { return it }
        val scale = runCatching { computeScale(bitmap) }.getOrDefault(1f)
        cache.put(key, scale)
        return scale
    }

    private fun computeScale(bitmap: Bitmap): Float {
        val width = bitmap.width
        val height = bitmap.height
        if (width < 8 || height < 8 || bitmap.isRecycled) return 1f
        val stepX = max(1, width / SAMPLE_STEPS)
        val stepY = max(1, height / SAMPLE_STEPS)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                if ((bitmap.getPixel(x, y) ushr 24) > ALPHA_THRESHOLD) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
                x += stepX
            }
            y += stepY
        }
        if (right <= left || bottom <= top) return 1f
        val coveredX = (right - left + stepX).toFloat() / width
        val coveredY = (bottom - top + stepY).toFloat() / height
        val covered = min(coveredX, coveredY)
        if (covered <= 0.05f) return 1f
        val scale = (1f / covered).coerceAtMost(MAX_SCALE)
        return if (scale <= 1f + SCALE_EPSILON) 1f else scale
    }
}
