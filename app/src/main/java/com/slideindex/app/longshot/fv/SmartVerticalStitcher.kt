package com.slideindex.app.longshot.fv

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 三层协同竖向长截图智能拼接器：
 * 1. 第一层（无障碍结构先验）：探测可滚动容器边界 [scrollTop, scrollBottom]，直接隔离固定顶/底栏；
 * 2. 第二层（图像静态像素掩码）：对比相邻帧 24 段二维条带特征，精准锁定半透明/动态角标顶底栏；
 * 3. 第三层（二维加权条带匹配）：抑制纯白/纯色分割线假匹配，精确到像素级裁剪拼接（无比例累计误差）。
 */
internal class SmartVerticalStitcher {

    data class RowFeatures(
        val width: Int,
        val height: Int,
        val strips: ByteArray, // height * STRIPS_PER_ROW
        val edgeEnergy: FloatArray, // height
    ) {
        fun bandAt(row: Int, band: Int): Int =
            strips[row * STRIPS_PER_ROW + band].toInt() and 0xFF
    }

    data class StitchPlan(
        val isDuplicate: Boolean,
        val headerRows: Int,
        val tailRows: Int,
        val overlapRows: Int,
        val accTrimTail: Int,
        val pageCutTop: Int,
    )

    data class StitchResult(
        val isDuplicate: Boolean,
        val merged: Bitmap?,
        val headerRows: Int,
        val tailRows: Int,
        val overlapRows: Int,
    )

    private var prevFeatures: RowFeatures? = null
    private var minStaticHeaderRows: Int = Int.MAX_VALUE
    private var minStaticTailRows: Int = Int.MAX_VALUE
    private var currentAccumulatedTailRows: Int = 0
    private var accumulatedHasTail: Boolean = false

    fun reset() {
        prevFeatures = null
        minStaticHeaderRows = Int.MAX_VALUE
        minStaticTailRows = Int.MAX_VALUE
        currentAccumulatedTailRows = 0
        accumulatedHasTail = false
    }

    internal fun planStitch(
        curr: RowFeatures,
        a11yHeaderRows: Int,
        a11yTailRows: Int,
        insetHeaderRows: Int = 0,
        insetTailRows: Int = 0,
        scrollHintRows: Int = 0,
    ): StitchPlan? {
        val prev = prevFeatures
        if (prev == null || prev.width != curr.width) {
            prevFeatures = curr
            currentAccumulatedTailRows = 0
            accumulatedHasTail = true
            return null
        }

        // 确定固定顶栏与底栏：全序列静态交集 + 无障碍容器先验 + 系统栏 Insets 保底
        val maxHeader = (min(prev.height, curr.height) * 0.36f).toInt()
        val maxTail = (min(prev.height, curr.height) * 0.32f).toInt()
        val (imgHeader, imgTail) = detectStaticHeaderAndTail(prev, curr, maxHeader, maxTail)

        minStaticHeaderRows = if (minStaticHeaderRows == Int.MAX_VALUE) imgHeader else min(minStaticHeaderRows, imgHeader)
        minStaticTailRows = if (minStaticTailRows == Int.MAX_VALUE) imgTail else min(minStaticTailRows, imgTail)

        val header = maxOf(minStaticHeaderRows, a11yHeaderRows, insetHeaderRows).coerceIn(0, maxHeader)
        val tail = maxOf(minStaticTailRows, a11yTailRows, insetTailRows).coerceIn(0, maxTail)
        val prevBodyEnd = (prev.height - tail).coerceAtLeast(header + 1)
        val currBodyEnd = (curr.height - tail).coerceAtLeast(header + 1)
        val prevBodyH = prevBodyEnd - header
        val currBodyH = currBodyEnd - header

        // 1. 整页未滚动判定
        if (prevBodyH == currBodyH && isBodyIdentical(prev, curr, header, prevBodyEnd)) {
            return StitchPlan(
                isDuplicate = true,
                headerRows = header,
                tailRows = tail,
                overlapRows = prevBodyH,
                accTrimTail = 0,
                pageCutTop = 0,
            )
        }

        // 2. 在动态内容区寻找最佳重叠行数（抑制空白行 + 位移先验）
        val overlapRows = findBestOverlap(
            prev = prev,
            curr = curr,
            prevBodyStart = header,
            prevBodyEnd = prevBodyEnd,
            currBodyStart = header,
            currBodyEnd = currBodyEnd,
            scrollHintRows = scrollHintRows,
        )

        val accTrimTail = when {
            currentAccumulatedTailRows > 0 -> currentAccumulatedTailRows
            accumulatedHasTail -> tail
            else -> 0
        }
        val pageCutTop = (header + overlapRows).coerceIn(0, curr.height - 1)

        prevFeatures = curr
        currentAccumulatedTailRows = tail
        accumulatedHasTail = true

        return StitchPlan(
            isDuplicate = false,
            headerRows = header,
            tailRows = tail,
            overlapRows = overlapRows,
            accTrimTail = accTrimTail,
            pageCutTop = pageCutTop,
        )
    }

    fun stitch(
        accumulated: Bitmap?,
        newPage: Bitmap,
        a11yHeaderRows: Int,
        a11yTailRows: Int,
        insetHeaderRows: Int = 0,
        insetTailRows: Int = 0,
        scrollHintRows: Int,
        config: Bitmap.Config,
    ): StitchResult {
        val curr = extractFeatures(newPage)
        val prev = prevFeatures
        if (accumulated == null || prev == null || prev.width != curr.width) {
            prevFeatures = curr
            currentAccumulatedTailRows = 0
            accumulatedHasTail = true
            return StitchResult(
                isDuplicate = false,
                merged = newPage,
                headerRows = 0,
                tailRows = 0,
                overlapRows = 0,
            )
        }

        val plan = planStitch(
            curr = curr,
            a11yHeaderRows = a11yHeaderRows,
            a11yTailRows = a11yTailRows,
            insetHeaderRows = insetHeaderRows,
            insetTailRows = insetTailRows,
            scrollHintRows = scrollHintRows,
        ) ?: return StitchResult(
            isDuplicate = false,
            merged = newPage,
            headerRows = 0,
            tailRows = 0,
            overlapRows = 0,
        )

        if (plan.isDuplicate) {
            return StitchResult(
                isDuplicate = true,
                merged = null,
                headerRows = plan.headerRows,
                tailRows = plan.tailRows,
                overlapRows = plan.overlapRows,
            )
        }

        // 3. 精确像素级裁剪并拼接：
        //    - accumulated 去掉上一帧留下的固定底栏（第 2 帧时需补裁第 1 帧末尾的 tail）
        //    - newPage 去掉顶栏 (header) 与重叠区 (overlapRows)，保留底栏 (tail) 作为临时结尾
        val accKeepH = (accumulated.height - plan.accTrimTail).coerceAtLeast(1)
        val trimmedAcc = if (accKeepH == accumulated.height) {
            accumulated
        } else {
            FvFrame.cropTop(accumulated, accKeepH)
        }
        val trimmedPage = FvFrame.cropFromTop(newPage, plan.pageCutTop)
        val joined = FvFrame.join(trimmedAcc, trimmedPage, vertical = true, config = config)

        if (trimmedAcc !== accumulated && trimmedAcc !== joined) trimmedAcc.recycle()
        if (trimmedPage !== newPage && trimmedPage !== joined) trimmedPage.recycle()

        return StitchResult(
            isDuplicate = false,
            merged = joined,
            headerRows = plan.headerRows,
            tailRows = plan.tailRows,
            overlapRows = plan.overlapRows,
        )
    }

    private fun extractFeatures(bitmap: Bitmap): RowFeatures {
        val w = bitmap.width
        val h = bitmap.height
        val strips = ByteArray(h * STRIPS_PER_ROW)
        val edgeEnergy = FloatArray(h)
        val rowPixels = IntArray(w)

        val segWidth = max(1f, w / STRIPS_PER_ROW.toFloat())
        for (y in 0 until h) {
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)
            val baseIdx = y * STRIPS_PER_ROW
            var prevLum = 0
            var energy = 0f
            for (b in 0 until STRIPS_PER_ROW) {
                val startX = (b * segWidth).toInt().coerceIn(0, w - 1)
                val endX = ((b + 1) * segWidth).toInt().coerceIn(startX + 1, w)
                val step = max(1, (endX - startX) / 4)
                var sum = 0
                var count = 0
                var x = startX
                while (x < endX) {
                    val px = rowPixels[x]
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val bl = Color.blue(px)
                    sum += (r * 77 + g * 150 + bl * 29) shr 8
                    count++
                    x += step
                }
                val lum = if (count > 0) sum / count else 0
                strips[baseIdx + b] = lum.toByte()
                if (b > 0) {
                    energy += abs(lum - prevLum)
                }
                prevLum = lum
            }
            edgeEnergy[y] = energy / (STRIPS_PER_ROW - 1)
        }
        return RowFeatures(w, h, strips, edgeEnergy)
    }

    private fun detectStaticHeaderAndTail(
        prev: RowFeatures,
        curr: RowFeatures,
        maxHeader: Int,
        maxTail: Int,
    ): Pair<Int, Int> {
        var header = 0
        while (header < maxHeader && isRowStatic(prev, header, curr, header)) {
            header++
        }
        var tail = 0
        while (tail < maxTail &&
            prev.height - 1 - tail > header &&
            curr.height - 1 - tail > header &&
            isRowStatic(prev, prev.height - 1 - tail, curr, curr.height - 1 - tail)
        ) {
            tail++
        }
        // 忽略不足 12px 的微小边缘噪声
        if (header < 12) header = 0
        if (tail < 12) tail = 0
        return header to tail
    }

    /**
     * 判断两帧同位置行是否静态相同：允许少量分段存在微弱动态角标或半透明透底变化，其余分段高度一致。
     */
    private fun isRowStatic(a: RowFeatures, rowA: Int, b: RowFeatures, rowB: Int): Boolean {
        var diffBands = 0
        var totalDiff = 0
        for (k in 0 until STRIPS_PER_ROW) {
            val d = abs(a.bandAt(rowA, k) - b.bandAt(rowB, k))
            totalDiff += d
            if (d > 8) diffBands++
        }
        return diffBands <= 3 && totalDiff <= STRIPS_PER_ROW * 6
    }

    private fun isBodyIdentical(
        prev: RowFeatures,
        curr: RowFeatures,
        start: Int,
        end: Int,
    ): Boolean {
        if (end <= start) return true
        val step = max(1, (end - start) / 40)
        var sumDiff = 0f
        var count = 0
        var y = start
        while (y < end) {
            sumDiff += rowDiff(prev, y, curr, y)
            count++
            y += step
        }
        return count > 0 && (sumDiff / count) < 2.2f
    }

    private fun findBestOverlap(
        prev: RowFeatures,
        curr: RowFeatures,
        prevBodyStart: Int,
        prevBodyEnd: Int,
        currBodyStart: Int,
        currBodyEnd: Int,
        scrollHintRows: Int,
    ): Int {
        val prevBodyH = prevBodyEnd - prevBodyStart
        val currBodyH = currBodyEnd - currBodyStart
        val maxPossibleOverlap = min(prevBodyH, currBodyH) - 12
        if (maxPossibleOverlap <= 24) return 0

        // 选取前一页底部富含文字/边缘的模板窗口（避免底部纯白区域）
        val templateH = min(160, maxPossibleOverlap / 2).coerceAtLeast(24)
        var templateEnd = prevBodyEnd
        // 若前一页底部是纯白留白，适当上移模板窗口寻找有文字的区域
        var shift = 0
        val maxShift = (prevBodyH / 4).coerceAtMost(240)
        while (shift < maxShift && prev.edgeEnergy[templateEnd - 1 - shift] < 2.5f) {
            shift++
        }
        if (shift < maxShift && templateEnd - shift - templateH >= prevBodyStart) {
            templateEnd -= shift
        }
        val templateStart = (templateEnd - templateH).coerceAtLeast(prevBodyStart)
        val actualTemplateH = templateEnd - templateStart
        val bottomDropFromPrevEnd = prevBodyEnd - templateEnd

        var bestOverlap = 0
        var bestScore = Float.MAX_VALUE
        var localBestOverlap = 0
        var localBestScore = Float.MAX_VALUE

        // 搜索 curr 中与 template 匹配的起点 currMatchStart
        val maxCurrStart = currBodyEnd - actualTemplateH - bottomDropFromPrevEnd
        val expectedCurrOverlap = if (scrollHintRows in 40 until prevBodyH) {
            (prevBodyH - scrollHintRows).coerceIn(24, maxPossibleOverlap)
        } else {
            -1
        }

        for (currMatchStart in currBodyStart..maxCurrStart) {
            val overlap = (currMatchStart - currBodyStart) + actualTemplateH + bottomDropFromPrevEnd
            if (overlap < 20 || overlap > maxPossibleOverlap) continue

            var weightedDiffSum = 0f
            var weightSum = 0f
            val step = if (actualTemplateH > 48) 2 else 1
            var k = 0
            while (k < actualTemplateH) {
                val pRow = templateStart + k
                val cRow = currMatchStart + k
                val energy = max(prev.edgeEnergy[pRow], curr.edgeEnergy[cRow])
                // 核心：纯白/纯色行极低权重，有文字边缘的行主导匹配
                val w = 0.05f + min(energy / 100f, 1.0f)
                weightedDiffSum += rowDiff(prev, pRow, curr, cRow) * w
                weightSum += w
                k += step
            }
            val mae = if (weightSum > 0f) weightedDiffSum / weightSum else Float.MAX_VALUE
            // 若接近无障碍实测滚动位移，给极轻微先验偏好以打破完全重复列表的平局
            val priorPenalty = if (expectedCurrOverlap > 0) {
                abs(overlap - expectedCurrOverlap).toFloat() / prevBodyH * 0.6f
            } else {
                0f
            }
            val score = mae + priorPenalty
            if (score < bestScore) {
                bestScore = score
                bestOverlap = overlap
            }
            if (expectedCurrOverlap > 0 && abs(overlap - expectedCurrOverlap) <= 120 && score < localBestScore) {
                localBestScore = score
                localBestOverlap = overlap
            }
        }

        // 只有匹配可信才裁剪重叠；若全局略超阈值但无障碍位移邻域内可信，采用局部最优，避免直接 overlap=0 硬拼
        return when {
            bestScore <= 11.5f -> bestOverlap
            expectedCurrOverlap > 0 && localBestScore <= 22.0f -> localBestOverlap
            else -> 0
        }
    }

    private fun rowDiff(a: RowFeatures, rowA: Int, b: RowFeatures, rowB: Int): Float {
        var sum = 0
        for (k in 0 until STRIPS_PER_ROW) {
            sum += abs(a.bandAt(rowA, k) - b.bandAt(rowB, k))
        }
        return sum.toFloat() / STRIPS_PER_ROW
    }

    companion object {
        private const val STRIPS_PER_ROW = 24

        /**
         * 第一层先验：探测当前屏幕下与框选区域重合的主可滚动容器边界，
         * 返回相对于 [region] 顶/底部的固定栏像素高度 (headerPx, tailPx)。
         */
        fun detectA11yFixedBars(
            service: AccessibilityService?,
            region: FvRegion,
            bitmapWidth: Int,
            bitmapHeight: Int,
        ): Pair<Int, Int> {
            val root = service?.rootInActiveWindow ?: return 0 to 0
            val candidates = mutableListOf<Rect>()
            collectScrollableBounds(root, candidates)
            if (candidates.isEmpty() || region.width <= 0 || region.height <= 0) return 0 to 0

            val regionRect = Rect(region.left, region.top, region.right, region.bottom)
            val best = candidates
                .mapNotNull { r ->
                    val inter = Rect(r)
                    if (inter.intersect(regionRect) && inter.height() >= region.height / 3) {
                        r to (inter.width().toLong() * inter.height().toLong())
                    } else {
                        null
                    }
                }
                .maxByOrNull { it.second }
                ?.first ?: return 0 to 0

            val scaleY = bitmapHeight.toFloat() / region.height.toFloat()
            val headerScreenPx = (best.top - region.top).coerceAtLeast(0)
            val tailScreenPx = (region.bottom - best.bottom).coerceAtLeast(0)
            val headerRows = (headerScreenPx * scaleY).toInt()
            val tailRows = (tailScreenPx * scaleY).toInt()
            return headerRows to tailRows
        }

        private fun collectScrollableBounds(node: AccessibilityNodeInfo, out: MutableList<Rect>) {
            if (!node.isVisibleToUser) return
            if (node.isScrollable) {
                val r = Rect()
                node.getBoundsInScreen(r)
                if (!r.isEmpty) out += r
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                collectScrollableBounds(child, out)
            }
        }
    }
}
