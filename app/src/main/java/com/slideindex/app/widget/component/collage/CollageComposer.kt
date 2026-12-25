package com.slideindex.app.widget.component.collage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 「拼图工具」微件组件的核心算法（对照 github.com/lyle617/combine-images）：
 *
 * - **拼接**（[CollageLayout]）：按图片原始比例把它们顺次排在一起（横排 / 竖排长图 / 两列 / 三列 / 自动），
 *   支持对齐（横排靠上/中/下，竖排靠左/中/右），不裁剪、不变形；
 * - **布局**（[CanvasRatio] + [CollageTemplate]）：固定画布比例，图片按模板裁切填满格子
 *   （相当于做封面 / 朋友圈九宫格那种"排版"）。
 */
enum class CollageLayout(val id: String) {
    HORIZONTAL("horizontal"),
    VERTICAL("vertical"),
    GRID_2("grid_2"),
    GRID_3("grid_3"),
    AUTO("auto"),
    ;

    companion object {
        fun fromId(id: String?): CollageLayout =
            entries.firstOrNull { it.id == id } ?: GRID_2
    }
}

/** 拼接时的对齐：横向排列指纵向对齐（上/中/下），纵向排列指横向对齐（左/中/右）。 */
enum class StitchAlign(val id: String) {
    START("start"),
    CENTER("center"),
    END("end"),
    ;

    companion object {
        fun fromId(id: String?): StitchAlign =
            entries.firstOrNull { it.id == id } ?: CENTER
    }
}

/**
 * 拼接时的尺寸缩放方式：
 * - [ORIGINAL]：保留图片之间的原始比例关系（按原图像素尺寸等比缩放）；
 * - [UNIFORM]：统一高度 / 统一宽度（单张图宽高比不变）。
 */
enum class StitchScale(val id: String) {
    ORIGINAL("original"),
    UNIFORM("uniform"),
    ;

    companion object {
        fun fromId(id: String?): StitchScale =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

/** 布局模式的画布比例。 */
enum class CanvasRatio(val id: String, val widthUnit: Int, val heightUnit: Int) {
    SQUARE("1_1", 1, 1),
    RATIO_4_3("4_3", 4, 3),
    RATIO_3_4("3_4", 3, 4),
    RATIO_16_9("16_9", 16, 9),
    RATIO_9_16("9_16", 9, 16),
    RATIO_3_2("3_2", 3, 2),
    RATIO_2_3("2_3", 2, 3),
    ;

    /** 宽 / 高。 */
    val ratio: Float get() = widthUnit.toFloat() / heightUnit

    val label: String get() = "$widthUnit:$heightUnit"

    companion object {
        fun fromId(id: String?): CanvasRatio =
            entries.firstOrNull { it.id == id } ?: SQUARE
    }
}

/** 布局模式的排版结构（每个比例下都可用）。 */
enum class CollageTemplate(val id: String) {
    /** 等分网格；最后一行不满时把剩余宽度均分。 */
    GRID("grid"),

    /** 左大右小：首图占左半边，其余在右半边排网格。 */
    BIG_LEFT("big_left"),

    /** 上大下小：首图占上半边，其余在下半边排网格。 */
    BIG_TOP("big_top"),

    /** 纵向等分（每一行一张）。 */
    ROWS("rows"),

    /** 横向等分（每一列一张）。 */
    COLS("cols"),
    ;

    companion object {
        fun fromId(id: String?): CollageTemplate =
            entries.firstOrNull { it.id == id } ?: GRID
    }
}

/** 归一化矩形（0..1，相对画布）。 */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** 一次拼版的参数（像素单位在合成时换算）。 */
data class CollageSpec(
    val layout: CollageLayout = CollageLayout.GRID_2,
    val align: StitchAlign = StitchAlign.CENTER,
    /** 横排：统一高度；竖排：统一宽度。仅对横排/竖排生效。 */
    val scale: StitchScale = StitchScale.ORIGINAL,
    /** 图片之间的间距（px）。 */
    val gapPx: Int = 8,
    /** 每张图四角的圆角（px）。 */
    val cornerPx: Float = 12f,
    /** 底板颜色（含 alpha；0 = 透明，导出 PNG 仍是透明底）。 */
    val backgroundArgb: Int = Color.WHITE,
)

object CollageComposer {

    /** 成品的内容宽度（px，不含底板留白）。 */
    private const val OUTPUT_WIDTH_PX = 1080

    /** 单次最多拼多少张。 */
    const val MAX_CELLS = 9

    /** 拼接时的网格（列 × 行）。 */
    fun gridFor(layout: CollageLayout, count: Int): Pair<Int, Int> {
        val n = count.coerceAtLeast(1)
        return when (layout) {
            CollageLayout.HORIZONTAL -> n to 1
            CollageLayout.VERTICAL -> 1 to n
            CollageLayout.GRID_2 -> 2 to ceil(n / 2.0).toInt()
            CollageLayout.GRID_3 -> 3 to ceil(n / 3.0).toInt()
            CollageLayout.AUTO -> {
                val cols = ceil(sqrt(n.toDouble())).toInt().coerceAtLeast(1)
                cols to ceil(n / cols.toDouble()).toInt()
            }
        }
    }

    /** 布局模式下某种结构可用的模板（按张数裁剪）。 */
    fun templatesFor(count: Int): List<CollageTemplate> {
        return when (count.coerceAtLeast(1)) {
            1 -> listOf(CollageTemplate.GRID)
            2 -> listOf(
                CollageTemplate.COLS,
                CollageTemplate.ROWS,
                CollageTemplate.BIG_LEFT,
                CollageTemplate.BIG_TOP,
            )
            3 -> listOf(
                CollageTemplate.GRID,
                CollageTemplate.COLS,
                CollageTemplate.ROWS,
                CollageTemplate.BIG_LEFT,
                CollageTemplate.BIG_TOP,
            )
            else -> listOf(
                CollageTemplate.GRID,
                CollageTemplate.BIG_LEFT,
                CollageTemplate.BIG_TOP,
                CollageTemplate.ROWS,
                CollageTemplate.COLS,
            )
        }
    }

    /** 某种结构在 [count] 张图下的格子（归一化 0..1，按图片顺序）。 */
    fun rectsFor(template: CollageTemplate, count: Int): List<NormRect> {
        val n = count.coerceAtLeast(1)
        return when (template) {
            CollageTemplate.ROWS -> (0 until n).map { i ->
                NormRect(0f, i / n.toFloat(), 1f, (i + 1) / n.toFloat())
            }
            CollageTemplate.COLS -> (0 until n).map { i ->
                NormRect(i / n.toFloat(), 0f, (i + 1) / n.toFloat(), 1f)
            }
            CollageTemplate.GRID -> gridRects(0f, 0f, 1f, 1f, n)
            CollageTemplate.BIG_LEFT -> {
                if (n == 1) return listOf(NormRect(0f, 0f, 1f, 1f))
                val split = if (n == 2) 0.62f else 0.5f
                listOf(NormRect(0f, 0f, split, 1f)) +
                    gridRects(split, 0f, 1f, 1f, n - 1)
            }
            CollageTemplate.BIG_TOP -> {
                if (n == 1) return listOf(NormRect(0f, 0f, 1f, 1f))
                val split = if (n == 2) 0.62f else 0.5f
                listOf(NormRect(0f, 0f, 1f, split)) +
                    gridRects(0f, split, 1f, 1f, n - 1)
            }
        }
    }

    /** 把区域 (l,t,r,b) 里铺 [count] 个等分格子，最后一行不满时均分剩余宽度。 */
    private fun gridRects(l: Float, t: Float, r: Float, b: Float, count: Int): List<NormRect> {
        if (count <= 0) return emptyList()
        val cols = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
        val rows = ceil(count / cols.toDouble()).toInt()
        val w = r - l
        val h = b - t
        val out = ArrayList<NormRect>(count)
        var index = 0
        for (row in 0 until rows) {
            val remaining = count - row * cols
            val inRow = min(cols, remaining)
            for (c in 0 until inRow) {
                val left = l + w * c / inRow
                val right = l + w * (c + 1) / inRow
                val top = t + h * row / rows
                val bottom = t + h * (row + 1) / rows
                out.add(NormRect(left, top, right, bottom))
                index++
            }
        }
        return out
    }

    /** 排版结果：每张图的矩形（画布坐标）+ 总尺寸。 */
    data class Placement(
        val index: Int,
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
    )

    data class LayoutPlan(
        val width: Int,
        val height: Int,
        val placements: List<Placement>,
    )

    /** 每行放几张图（拼接）。 */
    private fun rowsFor(spec: CollageSpec, count: Int): List<List<Int>> {
        val perRow = when (spec.layout) {
            CollageLayout.HORIZONTAL -> count.coerceAtLeast(1)
            CollageLayout.VERTICAL -> 1
            CollageLayout.GRID_2 -> 2
            CollageLayout.GRID_3 -> 3
            CollageLayout.AUTO -> gridFor(CollageLayout.AUTO, count).first
        }
        return (0 until count).chunked(perRow.coerceAtLeast(1))
    }

    /**
     * 拼接的排版计算：保留原始比例，**不裁剪**。
     *
     * - 横排：所有图按同一比例缩放到总宽 = 内容宽（各图高矮不同），按 [CollageSpec.align] 上/中/下对齐；
     * - 竖排：等比缩放到最宽一张 = 内容宽（各图宽窄不同），按 [CollageSpec.align] 左/中/右对齐；
     * - 网格：每行「等高位对齐」，行内铺满宽度。
     *
     * @param sizes 每张图的（宽, 高）像素；非法值按 1×1 处理。
     */
    /**
     * 按原始图片尺寸计算拼接内容宽度，避免导出时统一压到 1080px。
     *
     * - 横排：各图原始宽度相加；
     * - 竖排：最宽一张的原始宽度；
     * - 网格：最宽一行的原始宽度之和；
     * - 自动：最宽一张的原始宽度。
     */
    fun originalContentWidth(
        sizes: List<Pair<Float, Float>>,
        layout: CollageLayout,
        gapPx: Float,
    ): Float {
        if (sizes.isEmpty()) return OUTPUT_WIDTH_PX.toFloat()
        val gap = gapPx.coerceAtLeast(0f)
        return when (layout) {
            CollageLayout.HORIZONTAL ->
                sizes.sumOf { it.first.toDouble() }.toFloat() + gap * (sizes.size - 1)
            CollageLayout.VERTICAL -> sizes.maxOf { it.first }
            CollageLayout.GRID_2 -> sizes.chunked(2).maxOf { row ->
                row.sumOf { it.first.toDouble() }.toFloat() + gap * (row.size - 1)
            }
            CollageLayout.GRID_3 -> sizes.chunked(3).maxOf { row ->
                row.sumOf { it.first.toDouble() }.toFloat() + gap * (row.size - 1)
            }
            CollageLayout.AUTO -> sizes.maxOf { it.first }
        }.coerceAtLeast(1f)
    }

    fun plan(
        sizes: List<Pair<Float, Float>>,
        spec: CollageSpec,
        contentWidthPx: Float = OUTPUT_WIDTH_PX.toFloat(),
    ): LayoutPlan {
        val n = sizes.size
        if (n == 0) return LayoutPlan(1, 1, emptyList())
        val safeSizes = sizes.map { (w, h) ->
            val sw = w.takeIf { it.isFinite() && it > 0f } ?: 1f
            val sh = h.takeIf { it.isFinite() && it > 0f } ?: 1f
            sw to sh
        }
        val gap = spec.gapPx.coerceAtLeast(0).toFloat()
        val pad = gap
        val contentWidth = contentWidthPx.coerceAtLeast(1f)

        var placements: MutableList<Placement> = mutableListOf()
        var rawWidth = contentWidth + pad * 2f
        var rawHeight = 1f

        when (spec.layout) {
            CollageLayout.HORIZONTAL -> {
                if (spec.scale == StitchScale.UNIFORM) {
                    // 统一高度：所有图高度相同，宽 = 高 × 自身宽高比。
                    val sumAspect = safeSizes.sumOf { (it.first / it.second).toDouble() }.toFloat()
                        .coerceAtLeast(0.0001f)
                    val rowHeight = (contentWidth - gap * (n - 1)).coerceAtLeast(1f) / sumAspect
                    var x = pad
                    safeSizes.forEachIndexed { i, (w, h) ->
                        val pw = rowHeight * (w / h)
                        placements.add(
                            Placement(i, x, pad, pw, rowHeight),
                        )
                        x += pw + gap
                    }
                    rawHeight = rowHeight + pad * 2f
                } else {
                    // 原始：保留图片间的原始比例关系，高度随各图比例自然不同，再按对齐摆放。
                    val sumW = safeSizes.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(0.0001f)
                    val scale = (contentWidth - gap * (n - 1)).coerceAtLeast(1f) / sumW
                    val heights = safeSizes.map { it.second * scale }
                    val rowHeight = heights.maxOrNull() ?: 1f
                    var x = pad
                    safeSizes.forEachIndexed { i, (w, _) ->
                        val pw = w * scale
                        val ph = heights[i]
                        placements.add(
                            Placement(
                                index = i,
                                left = x,
                                top = pad + alignOffset(spec.align, rowHeight - ph),
                                width = pw,
                                height = ph,
                            ),
                        )
                        x += pw + gap
                    }
                    rawHeight = rowHeight + pad * 2f
                }
            }
            CollageLayout.VERTICAL -> {
                if (spec.scale == StitchScale.UNIFORM) {
                    // 统一宽度：所有图宽度相同，高 = 宽 / 自身宽高比。
                    val rowWidth = contentWidth
                    var y = pad
                    safeSizes.forEachIndexed { i, (w, h) ->
                        val ph = rowWidth / (w / h)
                        placements.add(Placement(i, pad, y, rowWidth, ph))
                        y += ph + gap
                    }
                    rawHeight = y - gap + pad
                } else {
                    val maxW = safeSizes.maxOfOrNull { it.first } ?: 1f
                    val scale = contentWidth.coerceAtLeast(1f) / maxW.coerceAtLeast(0.0001f)
                    var y = pad
                    safeSizes.forEachIndexed { i, (w, h) ->
                        val pw = w * scale
                        val ph = h * scale
                        placements.add(
                            Placement(
                                index = i,
                                left = pad + alignOffset(spec.align, contentWidth - pw),
                                top = y,
                                width = pw,
                                height = ph,
                            ),
                        )
                        y += ph + gap
                    }
                    rawHeight = y - gap + pad
                }
            }
            else -> {
                var y = pad
                rowsFor(spec, n).forEach { row ->
                    if (row.isEmpty()) return@forEach
                    val aspects = row.map { idx ->
                        safeSizes[idx].first / safeSizes[idx].second
                    }
                    val sumAspect = aspects.sum().coerceAtLeast(0.0001f)
                    val rowGap = gap * (row.size - 1)
                    val rowHeight = (contentWidth - rowGap) / sumAspect
                    var x = pad
                    row.forEachIndexed { i, index ->
                        val w = rowHeight * aspects[i].takeIf { it.isFinite() && it > 0f }!!
                        placements.add(Placement(index, x, y, w, rowHeight))
                        x += w + gap
                    }
                    y += rowHeight + gap
                }
                rawHeight = y - gap + pad
            }
        }

        return LayoutPlan(
            width = max(1, rawWidth.toInt()),
            height = max(1, rawHeight.toInt()),
            placements = placements,
        )
    }

    /**
     * 拼接：把 [bitmaps] 按 [spec] 拼成一张图（保留原始比例、不裁切）。
     *
     * @param sizes 各图的**原始**（宽, 高）："原始"缩放模式按它保留图片间的比例关系；
     *              不传时退回解码后位图的尺寸。
     */
    fun compose(
        bitmaps: List<Bitmap>,
        spec: CollageSpec,
        sizes: List<Pair<Float, Float>>? = null,
        contentWidthPx: Float = OUTPUT_WIDTH_PX.toFloat(),
    ): Bitmap {
        val images = bitmaps.filter { !it.isRecycled }.take(MAX_CELLS)
        if (images.isEmpty()) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val plan = plan(
            sizes = sizes ?: images.map { it.width.toFloat() to it.height.toFloat() },
            spec = spec,
            contentWidthPx = contentWidthPx,
        )
        return renderPlan(images, plan, spec)
    }

    /** 把一份 [plan] 渲染成位图（[compose] 与预览共用）。 */
    fun renderPlan(images: List<Bitmap>, plan: LayoutPlan, spec: CollageSpec): Bitmap {
        val output = Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(spec.backgroundArgb)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        val clipPath = Path()
        val dst = RectF()
        val radius = spec.cornerPx.coerceAtLeast(0f)

        plan.placements.forEach { p ->
            val bitmap = images.getOrNull(p.index) ?: return@forEach
            dst.set(p.left, p.top, p.left + p.width, p.top + p.height)
            val r = min(radius, min(p.width, p.height) / 2f)
            val saveCount = canvas.save()
            if (r > 0f) {
                clipPath.reset()
                clipPath.addRoundRect(dst, r, r, Path.Direction.CW)
                canvas.clipPath(clipPath)
            }
            canvas.drawBitmap(bitmap, null, dst, paint)
            canvas.restoreToCount(saveCount)
        }
        return output
    }

    /**
     * 布局模式导出：固定画布比例 + 排版模板，格子内**居中裁切填满**（与拼接的"不裁切"区分）。
     */
    fun composeLayout(
        bitmaps: List<Bitmap>,
        ratio: CanvasRatio,
        template: CollageTemplate,
        gapPx: Int,
        cornerPx: Float,
        backgroundArgb: Int,
        canvasWidthPx: Int = OUTPUT_WIDTH_PX,
    ): Bitmap {
        val images = bitmaps.filter { !it.isRecycled }.take(MAX_CELLS)
        if (images.isEmpty()) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

        val canvasW = canvasWidthPx.coerceAtLeast(1)
        val canvasH = (canvasW / ratio.ratio).toInt().coerceAtLeast(1)
        val output = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(backgroundArgb)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        val clipPath = Path()
        val dst = RectF()
        val gap = gapPx.coerceAtLeast(0)
        val halfGap = gap / 2f
        val rects = rectsFor(template, images.size)

        images.forEachIndexed { index, bitmap ->
            val norm = rects.getOrNull(index) ?: return@forEachIndexed
            dst.set(
                norm.left * canvasW + halfGap,
                norm.top * canvasH + halfGap,
                norm.right * canvasW - halfGap,
                norm.bottom * canvasH - halfGap,
            )
            if (dst.width() <= 0f || dst.height() <= 0f) return@forEachIndexed
            val r = min(cornerPx.coerceAtLeast(0f), min(dst.width(), dst.height()) / 2f)
            val saveCount = canvas.save()
            if (r > 0f) {
                clipPath.reset()
                clipPath.addRoundRect(dst, r, r, Path.Direction.CW)
                canvas.clipPath(clipPath)
            }
            // 居中裁切填满格子
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val cellAspect = dst.width() / dst.height()
            val srcW: Float
            val srcH: Float
            if (bw / bh > cellAspect) {
                srcH = bh
                srcW = bh * cellAspect
            } else {
                srcW = bw
                srcH = bw / cellAspect
            }
            val srcLeft = (bw - srcW) / 2f
            val srcTop = (bh - srcH) / 2f
            canvas.drawBitmap(
                bitmap,
                android.graphics.Rect(
                    srcLeft.toInt(),
                    srcTop.toInt(),
                    (srcLeft + srcW).toInt().coerceAtLeast(srcLeft.toInt() + 1),
                    (srcTop + srcH).toInt().coerceAtLeast(srcTop.toInt() + 1),
                ),
                dst,
                paint,
            )
            canvas.restoreToCount(saveCount)
        }
        return output
    }

    /** 对齐偏移：START=0，CENTER=余量一半，END=全余量。 */
    private fun alignOffset(align: StitchAlign, slack: Float): Float {
        if (slack <= 0f) return 0f
        return when (align) {
            StitchAlign.START -> 0f
            StitchAlign.CENTER -> slack / 2f
            StitchAlign.END -> slack
        }
    }
}
