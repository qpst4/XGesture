package com.slideindex.app.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import com.slideindex.app.overlay.layout.FvIconShape
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.min

/**
 * 按面板掩膜画图标：**先裁掉四周透明留白，再按可见内容等比缩放到遮罩、居中、最后裁切**。
 *
 * 缩放口径：
 * - 方形可见内容：边长 = 遮罩直径；
 * - 异形可见内容：长边 = 遮罩直径（短边方向留白，不裁内容）；
 * - 满铺图标没有透明留白，等同于直接按整张位图 contain。
 *
 * 为什么要先裁透明留白：系统自适应图标的位图常常是 108dp 画布、真正的内容只在中间
 * 约 72dp 的范围内。若把整张位图（含透明边）直接缩进遮罩，圆形 / 方圆掩膜只会裁到
 * 透明区域，用户看到的是图标自带的轮廓，「图标形状」设置等于没生效。去掉透明留白后，
 * 掩膜才会真正贴到可见图标上。
 *
 * [FvIconShape.ORIGINAL] 保持「不裁切」的语义：不裁透明留白、不按形状裁切，只做 contain
 * 缩放到目标框，避免大位图溢出目标格子。
 *
 * **外扩（[artScale]）**：只把可见内容缩到"正好等于遮罩"时，方形底图的四条直边会与圆形
 * 遮罩正切，屏幕上看起来就是"四条边被切平"。默认外扩 [DEFAULT_ART_SCALE]（10%），让直边
 * / 四角退到遮罩之外，只剩圆的轮廓；小于 1 则会缩小留白（内接观感）。
 */
object IconMaskDraw {

    /** 可见内容相对遮罩的默认比例：1.10 = 外扩 10%，避免方形底图的直边贴住圆。 */
    const val DEFAULT_ART_SCALE = 1.10f

    /** 外扩系数的可用范围（后续设置项也用它做约束）。 */
    const val MIN_ART_SCALE = 0.75f
    const val MAX_ART_SCALE = 1.25f

    private const val ALPHA_THRESHOLD = 8

    /** 超大位图放弃 alpha 扫描，按满铺处理，避免在绘制路径上分配过大的像素数组。 */
    private const val MAX_SCAN_PIXELS = 1_048_576L

    private data class ContentBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    private val clipPath = Path()
    private val dstRect = RectF()
    private val srcRect = Rect()
    private val defaultPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * 图标可见像素的最小外接矩形。用 WeakHashMap 按位图对象身份缓存，位图可被回收；
     * 只在第一次绘制某张位图时扫描一次。
     */
    private val boundsCache =
        Collections.synchronizedMap(WeakHashMap<Bitmap, ContentBounds>())

    fun draw(
        canvas: Canvas,
        bitmap: Bitmap,
        bounds: RectF,
        shape: FvIconShape,
        paint: Paint?,
        artScale: Float = IconFillScaleState.scale,
    ) {
        val bitmapWidth = bitmap.width
        val bitmapHeight = bitmap.height
        if (bitmapWidth <= 0 || bitmapHeight <= 0 ||
            bounds.width() <= 0f || bounds.height() <= 0f
        ) {
            return
        }

        val content = if (shape == FvIconShape.ORIGINAL) {
            ContentBounds(0, 0, bitmapWidth, bitmapHeight)
        } else {
            contentBounds(bitmap)
        }
        if (content.width <= 0 || content.height <= 0) return

        // 内容 contain 到遮罩，再乘以外扩系数（ORIGINAL 不参与，保持"原样 contain"）
        val overscan = if (shape == FvIconShape.ORIGINAL) {
            1f
        } else {
            artScale.coerceIn(MIN_ART_SCALE, MAX_ART_SCALE)
        }
        val scale = min(
            bounds.width() / content.width.toFloat(),
            bounds.height() / content.height.toFloat(),
        ) * overscan
        val drawWidth = content.width * scale
        val drawHeight = content.height * scale
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        dstRect.set(
            cx - drawWidth / 2f,
            cy - drawHeight / 2f,
            cx + drawWidth / 2f,
            cy + drawHeight / 2f,
        )
        srcRect.set(content.left, content.top, content.right, content.bottom)

        val drawPaint = if (paint != null) {
            // 图标会被缩放，关闭位图过滤会明显锯齿；直接打开调用方 paint 的过滤标记。
            if (!paint.isFilterBitmap) paint.isFilterBitmap = true
            paint
        } else {
            defaultPaint
        }

        if (shape == FvIconShape.ORIGINAL) {
            canvas.drawBitmap(bitmap, srcRect, dstRect, drawPaint)
            return
        }
        clipPath.reset()
        QuickLauncherIconMask.outlinePathFor(shape, bounds, clipPath)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bitmap, srcRect, dstRect, drawPaint)
        canvas.restoreToCount(save)
    }

    private fun contentBounds(bitmap: Bitmap): ContentBounds {
        boundsCache[bitmap]?.let { return it }
        val bounds = runCatching { computeContentBounds(bitmap) }
            .getOrNull()
            ?: ContentBounds(0, 0, bitmap.width, bitmap.height)
        boundsCache[bitmap] = bounds
        return bounds
    }

    private fun computeContentBounds(bitmap: Bitmap): ContentBounds? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0 || bitmap.isRecycled) return null
        if (!bitmap.hasAlpha()) return ContentBounds(0, 0, width, height)
        if (width.toLong() * height.toLong() > MAX_SCAN_PIXELS) return null

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if ((pixels[row + x] ushr 24) > ALPHA_THRESHOLD) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return null
        return ContentBounds(left, top, right + 1, bottom + 1)
    }
}

/**
 * 全局图标"放大量"的运行时状态。
 *
 * 设置层写入（`OverlayManager.applySettings` / 用户拖动滑条），所有面板绘制时默认读取。
 * 用单例而不是逐层传参：圆环、轮盘、索引、快捷启动器、任务切换器、边角轮盘共 6 个入口，
 * 逐个加参数只会像之前那样"修了一处漏三处"。
 */
object IconFillScaleState {

    @Volatile
    var scale: Float = IconMaskDraw.DEFAULT_ART_SCALE
        set(value) {
            field = value.coerceIn(IconMaskDraw.MIN_ART_SCALE, IconMaskDraw.MAX_ART_SCALE)
        }
}
