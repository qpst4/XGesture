package com.slideindex.app.translate.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.View
import com.slideindex.app.ocr.OcrRecognizedLine
import com.slideindex.app.overlay.FloatBallTextPick
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class ScreenTranslateBlock(
    val bounds: Rect,
    val sourceText: String,
    val translatedText: String,
    val bgColor: Int,
    val textColor: Int,
    val singleLine: Boolean,
)

internal data class AggregatedOcrParagraph(
    val bounds: Rect,
    val text: String,
    val isMergedMultiLine: Boolean,
)

/**
 * 屏幕翻译的版面聚合、背景中位数取色、自适应字号排版与整图合成工具。
 */
internal object ScreenTranslateLayoutProcessor {

    private const val MAX_BLOCKS = 256

    fun aggregateLines(
        lines: List<OcrRecognizedLine>,
        density: Float,
        screenshot: Bitmap? = null,
    ): List<AggregatedOcrParagraph> {
        val valid = lines
            .asSequence()
            .filter { !it.bounds.isEmpty && it.text.isNotBlank() }
            .filter { !isPureNoise(it.text) }
            .sortedWith(compareBy<OcrRecognizedLine> { it.bounds.centerY() }.thenBy { it.bounds.left })
            .toList()
        if (valid.isEmpty()) return emptyList()

        // 第一步：同一视觉行内，按水平间距阈值合并（间距过大如桌面图标之间不合并）
        val rowMerged = mutableListOf<OcrRecognizedLine>()
        val used = BooleanArray(valid.size)
        for (i in valid.indices) {
            if (used[i]) continue
            used[i] = true
            val rowItems = mutableListOf(valid[i])
            val refCenterY = valid[i].bounds.centerY()
            val refHeight = valid[i].bounds.height().coerceAtLeast(1)

            for (j in i + 1 until valid.size) {
                if (used[j]) continue
                val cand = valid[j]
                val candHeight = cand.bounds.height().coerceAtLeast(1)
                val heightRatio = refHeight.toFloat() / candHeight.toFloat()
                if (heightRatio in 0.6f..1.65f && abs(cand.bounds.centerY() - refCenterY) <= refHeight * 0.5f) {
                    rowItems += cand
                    used[j] = true
                }
            }
            rowItems.sortBy { it.bounds.left }

            var current = rowItems[0]
            for (k in 1 until rowItems.size) {
                val next = rowItems[k]
                val avgH = ((current.bounds.height() + next.bounds.height()) / 2f).coerceAtLeast(8f)
                val gapX = next.bounds.left - current.bounds.right
                // 水平间距不超过 1.25 倍字高才视为同一短语/句子
                if (gapX <= avgH * 1.25f) {
                    val union = Rect(current.bounds).apply { union(next.bounds) }
                    val joiner = if (needsSpaceBetween(current.text, next.text)) " " else ""
                    current = OcrRecognizedLine(union, current.text + joiner + next.text)
                } else {
                    rowMerged += current
                    current = next
                }
            }
            rowMerged += current
        }

        // 第二步：纵向段落合并（字号高度一致 + 前景文字亮度一致 + 左/居中对齐 + 行距紧凑）
        val sortedRows = rowMerged.sortedWith(compareBy<OcrRecognizedLine> { it.bounds.top }.thenBy { it.bounds.left })
        val fgLuminances = sortedRows.map { row ->
            screenshot?.let { estimateForegroundLuminance(it, row.bounds, density) }
        }
        val paragraphs = mutableListOf<AggregatedOcrParagraph>()
        val paraUsed = BooleanArray(sortedRows.size)

        for (i in sortedRows.indices) {
            if (paraUsed[i]) continue
            paraUsed[i] = true
            var accBounds = Rect(sortedRows[i].bounds)
            val accText = StringBuilder(sortedRows[i].text)
            var lastBounds = sortedRows[i].bounds
            val baseLineHeight = lastBounds.height().coerceAtLeast((10 * density).toInt())
            val baseFgLum = fgLuminances[i]
            var mergedCount = 1

            for (j in i + 1 until sortedRows.size) {
                if (paraUsed[j]) continue
                val next = sortedRows[j]
                val nextH = next.bounds.height().coerceAtLeast(1)
                val ratio = baseLineHeight.toFloat() / nextH.toFloat()
                val gapY = next.bounds.top - lastBounds.bottom
                val leftAligned = abs(next.bounds.left - accBounds.left) <= baseLineHeight * 1.5f
                val centerAligned = abs(next.bounds.centerX() - accBounds.centerX()) <= baseLineHeight * 1.5f
                val widthOverlap = min(accBounds.right, next.bounds.right) > max(accBounds.left, next.bounds.left)
                val nextFgLum = fgLuminances[j]
                val fgConsistent = baseFgLum == null || nextFgLum == null || abs(baseFgLum - nextFgLum) <= 0.18

                if (ratio in 0.85f..1.18f &&
                    fgConsistent &&
                    gapY in (-baseLineHeight * 0.25f).toInt()..(baseLineHeight * 0.75f).toInt() &&
                    (leftAligned || centerAligned) &&
                    widthOverlap &&
                    accText.length + next.text.length < 600
                ) {
                    accBounds = Rect(accBounds).apply { union(next.bounds) }
                    val joiner = if (needsSpaceBetween(accText.toString(), next.text)) " " else ""
                    accText.append(joiner).append(next.text)
                    lastBounds = next.bounds
                    mergedCount++
                    paraUsed[j] = true
                }
            }
            paragraphs += AggregatedOcrParagraph(
                bounds = accBounds,
                text = accText.toString(),
                isMergedMultiLine = mergedCount > 1,
            )
            if (paragraphs.size >= MAX_BLOCKS) break
        }

        return paragraphs
    }

    /**
     * 估算行框内部前景文字的亮度（取与边框中位底色差异最大的前 20% 像素的平均亮度），
     * 用于区分评论区灰小字元信息行与高对比度正文。
     */
    private fun estimateForegroundLuminance(bitmap: Bitmap, bounds: Rect, density: Float): Double? {
        if (bounds.width() < 4 || bounds.height() < 4) return null
        val (bgColor, _) = sampleColors(bitmap, bounds, density)
        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        val l = bounds.left.coerceIn(0, bitmap.width - 1)
        val t = bounds.top.coerceIn(0, bitmap.height - 1)
        val r = bounds.right.coerceIn(l, bitmap.width - 1)
        val b = bounds.bottom.coerceIn(t, bitmap.height - 1)
        val stepX = max(1, (r - l) / 14)
        val stepY = max(1, (b - t) / 6)

        val candidates = mutableListOf<Pair<Int, Double>>()
        var y = t
        while (y <= b) {
            var x = l
            while (x <= r) {
                val px = bitmap.getPixel(x, y)
                val pr = Color.red(px)
                val pg = Color.green(px)
                val pb = Color.blue(px)
                val dist = abs(pr - bgR) + abs(pg - bgG) + abs(pb - bgB)
                val lum = (0.299 * pr + 0.587 * pg + 0.114 * pb) / 255.0
                candidates += dist to lum
                x += stepX
            }
            y += stepY
        }
        if (candidates.isEmpty()) return null
        candidates.sortByDescending { it.first }
        val topCount = max(1, candidates.size / 5)
        var sum = 0.0
        for (k in 0 until topCount) {
            sum += candidates[k].second
        }
        return sum / topCount
    }

    private fun needsSpaceBetween(left: String, right: String): Boolean {
        val last = left.lastOrNull() ?: return false
        val first = right.firstOrNull() ?: return false
        return last.isLetterOrDigit() && first.isLetterOrDigit() &&
            last.code < 128 && first.code < 128
    }

    private fun isPureNoise(text: String): Boolean {
        val t = text.trim()
        if (t.length < 2 && t.none { it.code >= 0x4E00 }) return true
        if (t.none { it.isLetterOrDigit() }) return true
        if (t.all { it.isDigit() || it.isWhitespace() || it in ":./-|" }) return true
        return false
    }

    /**
     * 采样块四边像素的中位数色值（比平均色更抗边缘噪点），并根据亮度阈值 0.55 选黑/白字。
     */
    fun sampleColors(bitmap: Bitmap, bounds: Rect, density: Float): Pair<Int, Int> {
        val pad = (2 * density).toInt().coerceAtLeast(1)
        val left = (bounds.left - pad).coerceIn(0, bitmap.width - 1)
        val top = (bounds.top - pad).coerceIn(0, bitmap.height - 1)
        val right = (bounds.right + pad).coerceIn(left, bitmap.width - 1)
        val bottom = (bounds.bottom + pad).coerceIn(top, bitmap.height - 1)

        val stepX = max(1, (right - left) / 10)
        val stepY = max(1, (bottom - top) / 10)

        val reds = mutableListOf<Int>()
        val greens = mutableListOf<Int>()
        val blues = mutableListOf<Int>()

        fun collect(x: Int, y: Int) {
            val px = bitmap.getPixel(x, y)
            reds += Color.red(px)
            greens += Color.green(px)
            blues += Color.blue(px)
        }

        var x = left
        while (x <= right) {
            collect(x, top)
            collect(x, bottom)
            x += stepX
        }
        var y = top
        while (y <= bottom) {
            collect(left, y)
            collect(right, y)
            y += stepY
        }

        if (reds.isEmpty()) return Color.WHITE to Color.BLACK
        reds.sort()
        greens.sort()
        blues.sort()
        val mid = reds.size / 2
        val bg = Color.rgb(reds[mid], greens[mid], blues[mid])
        val luminance = (0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)) / 255.0
        val fg = if (luminance > 0.55) Color.BLACK else Color.WHITE
        return bg to fg
    }

    /**
     * 计算能完整放进 [maxWidth]×[maxHeight] 的最大字号 StaticLayout（避免英文单词被硬截断）。
     */
    fun buildFittedLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Int,
        maxHeight: Int,
        density: Float,
        singleLineHint: Boolean,
        rtl: Boolean,
    ): StaticLayout {
        val safeW = maxWidth.coerceAtLeast(1)
        val safeH = maxHeight.coerceAtLeast(1)
        val maxPx = min(safeH * 0.85f, 18f * density).coerceAtLeast(9f * density)
        val minPx = 8.5f * density
        val align = if (singleLineHint) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        val dir = if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR

        var size = maxPx
        var bestLayout: StaticLayout? = null
        while (size >= minPx) {
            paint.textSize = size
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
                .setAlignment(align)
                .setTextDirection(dir)
                .setIncludePad(false)
                .setLineSpacing(2f * density, 1f)
                .build()
            bestLayout = layout
            if (layout.height <= safeH) {
                return layout
            }
            size *= 0.9f
        }
        return bestLayout ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(align)
            .setTextDirection(dir)
            .setIncludePad(false)
            .build()
    }

    /**
     * 交互模式下长按空白处：把原截图与所有译文补丁合成一张图片并生成 FileProvider Uri。
     */
    fun renderCombinedShareUri(
        context: Context,
        screenshot: Bitmap,
        blocks: List<ScreenTranslateBlock>,
        density: Float,
        rtl: Boolean,
    ): Uri? {
        val composed = screenshot.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        val canvas = Canvas(composed)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val pad = 3f * density
        val radius = 6f * density

        for (block in blocks) {
            val rectF = RectF(
                block.bounds.left - pad,
                block.bounds.top - pad,
                block.bounds.right + pad,
                block.bounds.bottom + pad,
            )
            bgPaint.color = block.bgColor
            canvas.drawRoundRect(rectF, radius, radius, bgPaint)

            textPaint.color = block.textColor
            val layout = buildFittedLayout(
                text = block.translatedText,
                paint = textPaint,
                maxWidth = block.bounds.width(),
                maxHeight = block.bounds.height(),
                density = density,
                singleLineHint = block.singleLine,
                rtl = rtl,
            )
            canvas.save()
            val dy = block.bounds.top + ((block.bounds.height() - layout.height) / 2f).coerceAtLeast(0f)
            canvas.translate(block.bounds.left.toFloat(), dy)
            layout.draw(canvas)
            canvas.restore()
        }

        val uri = FloatBallTextPick.createShareImageUri(context, composed)
        composed.recycle()
        return uri
    }
}

/**
 * 拖出单段译文时的小巧文字气泡拖影（强制使用物理密度并按文本宽度紧凑自适应）。
 */
internal class TranslateTextDragShadowBuilder(
    view: View,
    private val text: String,
    @Suppress("UNUSED_PARAMETER") unusedDensity: Float,
    accentColor: Int,
) : View.DragShadowBuilder(view) {
    private val realDensity = view.resources.displayMetrics.density
    private val shadowPad = (realDensity * 8).toInt()
    private val cornerPx = realDensity * 12f
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xDE1F2024.toInt()
        textSize = realDensity * 14.5f
        typeface = Typeface.DEFAULT_BOLD
    }
    private val previewText: String = run {
        val clean = text.replace('\n', ' ').trim()
        if (clean.length > 14) clean.take(14) + "…" else clean
    }
    private val cardWidth = (textPaint.measureText(previewText) + realDensity * 28f)
        .toInt()
        .coerceIn((realDensity * 72).toInt(), (realDensity * 180).toInt())
    private val cardHeight = (realDensity * 44).toInt()

    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(realDensity * 5f, 0f, realDensity * 2f, 0x33000000)
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = realDensity * 1.4f
        color = (accentColor and 0x00FFFFFF) or 0xCC000000.toInt()
    }

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        val w = cardWidth + shadowPad * 2
        val h = cardHeight + shadowPad * 2
        outShadowSize.set(w, h)
        outShadowTouchPoint.set(w / 2, h / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val rect = RectF(
            shadowPad.toFloat(),
            shadowPad.toFloat(),
            (shadowPad + cardWidth).toFloat(),
            (shadowPad + cardHeight).toFloat(),
        )
        canvas.drawRoundRect(rect, cornerPx, cornerPx, cardPaint)
        canvas.drawRoundRect(rect, cornerPx, cornerPx, borderPaint)

        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(previewText, rect.left + realDensity * 14f, baseline, textPaint)
    }
}
