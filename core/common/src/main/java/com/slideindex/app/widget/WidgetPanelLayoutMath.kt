package com.slideindex.app.widget

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 调整布局态的手势模式（对齐一墨 `yf5` 12 状态）。
 */
enum class LayoutAdjustMode {
    NONE,
    MOVE,
    RESIZE_LEFT,
    RESIZE_RIGHT,
    RESIZE_TOP,
    RESIZE_BOTTOM,
    RESIZE_TOP_LEFT,
    RESIZE_TOP_RIGHT,
    RESIZE_BOTTOM_LEFT,
    RESIZE_BOTTOM_RIGHT,
    PINCH_CELL,
    SCRUB_ROWS,
}

/**
 * 调整布局态的内存草稿；拖动/缩放帧内只改草稿，点「完成」时才一次提交。
 */
data class WidgetPanelLayoutDraft(
    val columnCount: Int,
    val rowCount: Int,
    val displayRowCount: Int,
    val cellWidthPercent: Int,
    val marginLeftPercent: Int,
    val marginTopPercent: Int,
) {
    /**
     * 把草稿写回 [WidgetPanelPage]。
     * 竖屏写常规字段并同步 dp 兼容值；横屏只写横屏 4 项覆盖（列数与总行数不覆盖竖屏）。
     */
    fun applyTo(
        page: WidgetPanelPage,
        screenWidthDp: Float,
        screenHeightDp: Float,
        isPortrait: Boolean,
    ): WidgetPanelPage {
        val minDim = min(screenWidthDp, screenHeightDp).coerceAtLeast(1f)
        val cols = columnCount.coerceIn(WidgetPanelLayoutMath.MIN_COLUMNS, WidgetPanelLayoutMath.MAX_COLUMNS)
        val rows = rowCount.coerceIn(WidgetPanelLayoutMath.MIN_ROWS, WidgetPanelLayoutMath.MAX_ROWS)
        val visRows = displayRowCount.coerceIn(WidgetPanelLayoutMath.MIN_DISPLAY_ROWS, WidgetPanelLayoutMath.MAX_ROWS)
        val cellPct = cellWidthPercent.coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT, WidgetPanelLayoutMath.MAX_CELL_PERCENT)
        val leftPct = marginLeftPercent.coerceIn(0, 100)
        val topPct = marginTopPercent.coerceIn(0, 100)

        return if (isPortrait) {
            val cellDp = (cellPct / 100f * minDim)
                .coerceIn(WidgetPanelLayoutMath.MIN_CELL_DP, WidgetPanelLayoutMath.MAX_CELL_DP)
                .roundToInt()
            val leftDp = (leftPct / 100f * screenWidthDp).roundToInt().coerceIn(0, 500)
            val topDp = (topPct / 100f * screenHeightDp).roundToInt().coerceIn(0, 500)
            page.copy(
                columnCount = cols,
                rowCount = max(rows, visRows),
                visibleRowCount = visRows,
                cellWidthDp = cellDp,
                marginLeftDp = leftDp,
                marginTopDp = topDp,
                cellWidthPercent = cellPct,
                marginLeftPercent = leftPct,
                marginTopPercent = topPct,
            )
        } else {
            page.copy(
                landDisplayRowCount = visRows,
                landCellWidthPercent = cellPct,
                landMarginLeftPercent = leftPct,
                landMarginTopPercent = topPct,
            )
        }
    }

    companion object {
        fun fromPage(
            page: WidgetPanelPage,
            screenWidthDp: Float,
            screenHeightDp: Float,
            isPortrait: Boolean,
            panelExtraWidthDp: Float = WidgetPanelLayoutMath.DEFAULT_PANEL_EXTRA_DP,
        ): WidgetPanelLayoutDraft {
            val resolved = WidgetPanelLayoutMath.resolveMetrics(
                page = page,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp,
                isPortrait = isPortrait,
                panelExtraWidthDp = panelExtraWidthDp,
            )
            return WidgetPanelLayoutDraft(
                columnCount = page.columnCount.coerceIn(WidgetPanelLayoutMath.MIN_COLUMNS, WidgetPanelLayoutMath.MAX_COLUMNS),
                rowCount = max(page.rowCount, resolved.displayRowCount)
                    .coerceIn(WidgetPanelLayoutMath.MIN_ROWS, WidgetPanelLayoutMath.MAX_ROWS),
                displayRowCount = resolved.displayRowCount
                    .coerceIn(WidgetPanelLayoutMath.MIN_DISPLAY_ROWS, WidgetPanelLayoutMath.MAX_ROWS),
                cellWidthPercent = resolved.cellWidthPercent
                    .coerceIn(WidgetPanelLayoutMath.MIN_CELL_PERCENT, WidgetPanelLayoutMath.MAX_CELL_PERCENT),
                marginLeftPercent = resolved.marginLeftPercent.coerceIn(0, 100),
                marginTopPercent = resolved.marginTopPercent.coerceIn(0, 100),
            )
        }
    }
}

/** 解析到当前屏幕的面板几何（dp 与百分比）。 */
data class ResolvedPanelMetrics(
    val columnCount: Int,
    val rowCount: Int,
    val displayRowCount: Int,
    val cellWidthDp: Float,
    val marginLeftDp: Float,
    val marginTopDp: Float,
    val cellWidthPercent: Int,
    val marginLeftPercent: Int,
    val marginTopPercent: Int,
    val isCenteredLegacy: Boolean,
)

/** 拖动移位吸附结果（dp 坐标 + 屏幕比例吸附线，null 表示未命中吸附）。 */
data class SnapDpResult(
    val leftDp: Float,
    val topDp: Float,
    val snapLineXRatio: Float?,
    val snapLineYRatio: Float?,
)

/** 双指缩放连续预览结果（草稿用于提交百分比，dp 字段用于缩放过程无级渲染）。 */
data class PinchPreviewResult(
    val draft: WidgetPanelLayoutDraft,
    val cellWidthDp: Float,
    val leftDp: Float,
    val topDp: Float,
)

object WidgetPanelLayoutMath {
    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 10
    const val MIN_ROWS = 2
    const val MAX_ROWS = 60
    const val MIN_DISPLAY_ROWS = 1

    const val MIN_CELL_DP = 24f
    const val MAX_CELL_DP = 160f
    const val MIN_CELL_PERCENT = 8
    const val MAX_CELL_PERCENT = 40

    const val SNAP_THRESHOLD_DP = 8f
    const val EDGE_SNAP_INSET_DP = 8f
    const val HORIZONTAL_SLACK_GUARD_DP = 8f
    const val SCRUB_ROW_STEP_DP = 14f

    /** 本仓库卡片外边距（12dp*2）+ 画布内边距（4dp*2）= 32dp。 */
    const val DEFAULT_PANEL_EXTRA_DP = 32f

    /**
     * 把 [WidgetPanelPage] 解析为当前屏幕的 dp 与百分比几何。
     * - 若显式设置了百分比（竖屏或横屏覆盖），严格按百分比 × 屏幕尺寸换算；
     * - 若未设置百分比，保留旧 dp 语义（且 `marginLeftDp == 18 || 0` 保持居中，不跳到左侧）。
     */
    fun resolveMetrics(
        page: WidgetPanelPage,
        screenWidthDp: Float,
        screenHeightDp: Float,
        isPortrait: Boolean,
        panelExtraWidthDp: Float = DEFAULT_PANEL_EXTRA_DP,
    ): ResolvedPanelMetrics {
        val safeW = screenWidthDp.coerceAtLeast(1f)
        val safeH = screenHeightDp.coerceAtLeast(1f)
        val minDim = min(safeW, safeH)
        val cols = page.columnCount.coerceAtLeast(1)

        val displayRows = if (!isPortrait && page.landDisplayRowCount > 0) {
            page.landDisplayRowCount
        } else {
            page.visibleRowCount
        }.coerceIn(MIN_DISPLAY_ROWS, MAX_ROWS)

        val rawCellPct = if (!isPortrait && page.landCellWidthPercent >= 0) {
            page.landCellWidthPercent
        } else {
            page.cellWidthPercent
        }
        val cellWidthDp = if (rawCellPct >= 0) {
            (rawCellPct / 100f * minDim).coerceIn(MIN_CELL_DP, MAX_CELL_DP)
        } else {
            page.cellWidthDp.toFloat().coerceIn(MIN_CELL_DP, MAX_CELL_DP)
        }
        val effectiveCellPct = if (rawCellPct >= 0) {
            rawCellPct.coerceIn(MIN_CELL_PERCENT, MAX_CELL_PERCENT)
        } else {
            (cellWidthDp / minDim * 100f).roundToInt().coerceIn(MIN_CELL_PERCENT, MAX_CELL_PERCENT)
        }

        val panelWidthDp = cols * cellWidthDp + panelExtraWidthDp
        val horizontalSlack = max(0f, safeW - panelWidthDp)

        val rawLeftPct = if (!isPortrait && page.landMarginLeftPercent >= 0) {
            page.landMarginLeftPercent
        } else {
            page.marginLeftPercent
        }
        val isCenteredLegacy = rawLeftPct < 0 && page.resolvedMarginLeftDp == 0
        val marginLeftDp = when {
            rawLeftPct >= 0 -> (rawLeftPct / 100f * safeW).coerceIn(0f, horizontalSlack)
            isCenteredLegacy -> (horizontalSlack / 2f).coerceAtLeast(0f)
            else -> page.resolvedMarginLeftDp.toFloat().coerceIn(0f, horizontalSlack)
        }
        val effectiveLeftPct = if (rawLeftPct >= 0) {
            rawLeftPct.coerceIn(0, 100)
        } else {
            (marginLeftDp / safeW * 100f).roundToInt().coerceIn(0, 100)
        }

        val rawTopPct = if (!isPortrait && page.landMarginTopPercent >= 0) {
            page.landMarginTopPercent
        } else {
            page.marginTopPercent
        }
        val marginTopDp = if (rawTopPct >= 0) {
            (rawTopPct / 100f * safeH).coerceAtLeast(0f)
        } else {
            page.marginTopDp.toFloat().coerceAtLeast(0f)
        }
        val effectiveTopPct = if (rawTopPct >= 0) {
            rawTopPct.coerceIn(0, 100)
        } else {
            (marginTopDp / safeH * 100f).roundToInt().coerceIn(0, 100)
        }

        return ResolvedPanelMetrics(
            columnCount = cols,
            rowCount = max(page.rowCount, displayRows).coerceIn(MIN_ROWS, MAX_ROWS),
            displayRowCount = displayRows,
            cellWidthDp = cellWidthDp,
            marginLeftDp = marginLeftDp,
            marginTopDp = marginTopDp,
            cellWidthPercent = effectiveCellPct,
            marginLeftPercent = effectiveLeftPct,
            marginTopPercent = effectiveTopPct,
            isCenteredLegacy = isCenteredLegacy,
        )
    }

    /**
     * 命中判定：四角（左上 → 右上 → 左下 → 右下）→ 四边（两端外延 edgeHit/2）→ 面板内 MOVE → 外部 NONE。
     */
    fun hitTest(
        x: Float,
        y: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        density: Float,
    ): LayoutAdjustMode {
        val gridW = (right - left).coerceAtLeast(1f)
        val gridH = (bottom - top).coerceAtLeast(1f)
        val minSide = min(gridW, gridH)
        val cornerHit = max(12f * density, min(24f * density, 0.28f * minSide))
        val edgeHit = max(10f * density, min(20f * density, 0.25f * minSide))
        val edgeExtend = edgeHit * 0.5f

        fun nearCorner(cx: Float, cy: Float): Boolean =
            abs(x - cx) <= cornerHit && abs(y - cy) <= cornerHit

        if (nearCorner(left, top)) return LayoutAdjustMode.RESIZE_TOP_LEFT
        if (nearCorner(right, top)) return LayoutAdjustMode.RESIZE_TOP_RIGHT
        if (nearCorner(left, bottom)) return LayoutAdjustMode.RESIZE_BOTTOM_LEFT
        if (nearCorner(right, bottom)) return LayoutAdjustMode.RESIZE_BOTTOM_RIGHT

        val inVertSpan = y in (top - edgeExtend)..(bottom + edgeExtend)
        val inHorzSpan = x in (left - edgeExtend)..(right + edgeExtend)

        if (inVertSpan && abs(x - left) <= edgeHit) return LayoutAdjustMode.RESIZE_LEFT
        if (inVertSpan && abs(x - right) <= edgeHit) return LayoutAdjustMode.RESIZE_RIGHT
        if (inHorzSpan && abs(y - top) <= edgeHit) return LayoutAdjustMode.RESIZE_TOP
        if (inHorzSpan && abs(y - bottom) <= edgeHit) return LayoutAdjustMode.RESIZE_BOTTOM

        if (x in left..right && y in top..bottom) return LayoutAdjustMode.MOVE
        return LayoutAdjustMode.NONE
    }

    /**
     * 拖动移位吸附（±8dp 阈值）：
     * - 水平：屏幕中线、距左 8dp、距右 8dp；
     * - 垂直：可用高度中线。
     */
    fun snapPositionDp(
        rawLeftDp: Float,
        rawTopDp: Float,
        panelWidthDp: Float,
        panelHeightDp: Float,
        screenWidthDp: Float,
        screenHeightDp: Float,
        topInsetDp: Float = 0f,
        bottomInsetDp: Float = 0f,
    ): SnapDpResult {
        val safeW = screenWidthDp.coerceAtLeast(1f)
        val safeH = screenHeightDp.coerceAtLeast(1f)
        val maxLeft = max(0f, safeW - panelWidthDp)
        val maxTop = max(topInsetDp, safeH - bottomInsetDp - panelHeightDp)

        var leftDp = rawLeftDp.coerceIn(0f, maxLeft)
        var topDp = rawTopDp.coerceIn(topInsetDp, maxTop)
        var snapXRatio: Float? = null
        var snapYRatio: Float? = null

        val centerLeft = max(0f, (safeW - panelWidthDp) / 2f)
        val leftEdgeTarget = EDGE_SNAP_INSET_DP.coerceAtMost(maxLeft)
        val rightEdgeTarget = (safeW - EDGE_SNAP_INSET_DP - panelWidthDp).coerceIn(0f, maxLeft)

        val candidatesX = listOf(
            centerLeft to 0.5f,
            leftEdgeTarget to (EDGE_SNAP_INSET_DP / safeW),
            rightEdgeTarget to ((safeW - EDGE_SNAP_INSET_DP) / safeW),
        )
        val bestX = candidatesX.minByOrNull { abs(leftDp - it.first) }
        if (bestX != null && abs(leftDp - bestX.first) <= SNAP_THRESHOLD_DP) {
            leftDp = bestX.first
            snapXRatio = bestX.second
        }

        val usableH = (safeH - topInsetDp - bottomInsetDp).coerceAtLeast(1f)
        val centerTop = (topInsetDp + (usableH - panelHeightDp) / 2f).coerceIn(topInsetDp, maxTop)
        if (abs(topDp - centerTop) <= SNAP_THRESHOLD_DP) {
            topDp = centerTop
            snapYRatio = (topInsetDp + usableH / 2f) / safeH
        }

        return SnapDpResult(
            leftDp = leftDp,
            topDp = topDp,
            snapLineXRatio = snapXRatio,
            snapLineYRatio = snapYRatio,
        )
    }

    /**
     * 拉边/拉角改行列：对侧固定，自动补偿左/上边距；可见行数超过总行数时同步拉高总行数。
     */
    fun computeResizeDraft(
        mode: LayoutAdjustMode,
        startDraft: WidgetPanelLayoutDraft,
        startLeftDp: Float,
        startTopDp: Float,
        cellWidthDp: Float,
        pointerXDp: Float,
        pointerYDp: Float,
        screenWidthDp: Float,
        screenHeightDp: Float,
        panelExtraWidthDp: Float = DEFAULT_PANEL_EXTRA_DP,
        panelExtraHeightDp: Float = DEFAULT_PANEL_EXTRA_DP,
        topInsetDp: Float = 0f,
    ): WidgetPanelLayoutDraft {
        val safeCell = cellWidthDp.coerceAtLeast(MIN_CELL_DP)
        val safeW = screenWidthDp.coerceAtLeast(1f)
        val safeH = screenHeightDp.coerceAtLeast(1f)

        val startPanelW = startDraft.columnCount * safeCell + panelExtraWidthDp
        val startPanelH = startDraft.displayRowCount * safeCell + panelExtraHeightDp
        val startRight = startLeftDp + startPanelW
        val startBottom = startTopDp + startPanelH

        var newCols = startDraft.columnCount
        var newLeftDp = startLeftDp
        var newDisplayRows = startDraft.displayRowCount
        var newTopDp = startTopDp

        val maxColsByScreen = ((safeW - panelExtraWidthDp) / safeCell).toInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        val maxRowsByScreen = ((safeH - topInsetDp - panelExtraHeightDp) / safeCell).toInt().coerceIn(MIN_DISPLAY_ROWS, MAX_ROWS)

        when (mode) {
            LayoutAdjustMode.RESIZE_RIGHT,
            LayoutAdjustMode.RESIZE_TOP_RIGHT,
            LayoutAdjustMode.RESIZE_BOTTOM_RIGHT,
            -> {
                val desiredGridW = pointerXDp - startLeftDp - panelExtraWidthDp
                newCols = (desiredGridW / safeCell).roundToInt().coerceIn(MIN_COLUMNS, maxColsByScreen)
            }
            LayoutAdjustMode.RESIZE_LEFT,
            LayoutAdjustMode.RESIZE_TOP_LEFT,
            LayoutAdjustMode.RESIZE_BOTTOM_LEFT,
            -> {
                val desiredGridW = startRight - pointerXDp - panelExtraWidthDp
                newCols = (desiredGridW / safeCell).roundToInt().coerceIn(MIN_COLUMNS, maxColsByScreen)
                val newPanelW = newCols * safeCell + panelExtraWidthDp
                newLeftDp = max(0f, startRight - newPanelW)
            }
            else -> Unit
        }

        when (mode) {
            LayoutAdjustMode.RESIZE_BOTTOM,
            LayoutAdjustMode.RESIZE_BOTTOM_LEFT,
            LayoutAdjustMode.RESIZE_BOTTOM_RIGHT,
            -> {
                val desiredGridH = pointerYDp - startTopDp - panelExtraHeightDp
                newDisplayRows = (desiredGridH / safeCell).roundToInt().coerceIn(MIN_DISPLAY_ROWS, maxRowsByScreen)
            }
            LayoutAdjustMode.RESIZE_TOP,
            LayoutAdjustMode.RESIZE_TOP_LEFT,
            LayoutAdjustMode.RESIZE_TOP_RIGHT,
            -> {
                val desiredGridH = startBottom - pointerYDp - panelExtraHeightDp
                newDisplayRows = (desiredGridH / safeCell).roundToInt().coerceIn(MIN_DISPLAY_ROWS, maxRowsByScreen)
                val newPanelH = newDisplayRows * safeCell + panelExtraHeightDp
                newTopDp = max(topInsetDp, startBottom - newPanelH)
            }
            else -> Unit
        }

        val newRowCount = max(startDraft.rowCount, newDisplayRows).coerceIn(MIN_ROWS, MAX_ROWS)
        val newLeftPct = (newLeftDp / safeW * 100f).roundToInt().coerceIn(0, 100)
        val newTopPct = (newTopDp / safeH * 100f).roundToInt().coerceIn(0, 100)

        return startDraft.copy(
            columnCount = newCols,
            rowCount = newRowCount,
            displayRowCount = newDisplayRows,
            marginLeftPercent = newLeftPct,
            marginTopPercent = newTopPct,
        )
    }

    /**
     * 双指缩放（连续无级预览）：以原网格中心为锚点缩放单元宽度，夹在 8%..40% & 24..160dp & 当前行列屏幕上限内。
     */
    fun computePinchPreview(
        startDraft: WidgetPanelLayoutDraft,
        startLeftDp: Float,
        startTopDp: Float,
        startCellWidthDp: Float,
        scaleFactor: Float,
        screenWidthDp: Float,
        screenHeightDp: Float,
        panelExtraWidthDp: Float = DEFAULT_PANEL_EXTRA_DP,
        panelExtraHeightDp: Float = DEFAULT_PANEL_EXTRA_DP,
        topInsetDp: Float = 0f,
        bottomInsetDp: Float = 0f,
        anchorHorizontalCenter: Boolean = true,
    ): PinchPreviewResult {
        val safeW = screenWidthDp.coerceAtLeast(1f)
        val safeH = screenHeightDp.coerceAtLeast(1f)
        val minDim = min(safeW, safeH)

        val maxCellByWidth = (safeW - panelExtraWidthDp) / startDraft.columnCount.coerceAtLeast(1)
        val maxCellByHeight = (safeH - topInsetDp - bottomInsetDp - panelExtraHeightDp) /
            startDraft.displayRowCount.coerceAtLeast(1)
        val maxAllowedCellDp = min(MAX_CELL_DP, min(maxCellByWidth, maxCellByHeight)).coerceAtLeast(MIN_CELL_DP)

        val minPct = max(MIN_CELL_PERCENT, (MIN_CELL_DP / minDim * 100f).roundToInt())
        val maxPct = min(MAX_CELL_PERCENT, (maxAllowedCellDp / minDim * 100f).toInt()).coerceAtLeast(minPct)
        val minAllowedCellDp = max(MIN_CELL_DP, minPct / 100f * minDim).coerceAtMost(maxAllowedCellDp)
        val smoothCellDp = (startCellWidthDp * scaleFactor).coerceIn(minAllowedCellDp, maxAllowedCellDp)
        val newCellPct = (smoothCellDp / minDim * 100f).roundToInt().coerceIn(minPct, maxPct)

        val oldPanelW = startDraft.columnCount * startCellWidthDp + panelExtraWidthDp
        val oldPanelH = startDraft.displayRowCount * startCellWidthDp + panelExtraHeightDp
        val newPanelW = startDraft.columnCount * smoothCellDp + panelExtraWidthDp
        val newPanelH = startDraft.displayRowCount * smoothCellDp + panelExtraHeightDp

        val oldCenterX = startLeftDp + oldPanelW / 2f
        val oldCenterY = startTopDp + oldPanelH / 2f

        val maxLeft = max(0f, safeW - newPanelW)
        val maxTop = max(topInsetDp, safeH - bottomInsetDp - newPanelH)

        val newLeftDp = if (anchorHorizontalCenter) {
            (oldCenterX - newPanelW / 2f).coerceIn(0f, maxLeft)
        } else {
            startLeftDp.coerceIn(0f, maxLeft)
        }
        val newTopDp = (oldCenterY - newPanelH / 2f).coerceIn(topInsetDp, maxTop)

        val draft = startDraft.copy(
            cellWidthPercent = newCellPct,
            marginLeftPercent = (newLeftDp / safeW * 100f).roundToInt().coerceIn(0, 100),
            marginTopPercent = (newTopDp / safeH * 100f).roundToInt().coerceIn(0, 100),
        )
        return PinchPreviewResult(
            draft = draft,
            cellWidthDp = smoothCellDp,
            leftDp = newLeftDp,
            topDp = newTopDp,
        )
    }

    /**
     * 双指缩放：以原网格中心为锚点缩放单元宽度，夹在 8%..40% & 24..160dp & 当前行列屏幕上限内。
     */
    fun computePinchDraft(
        startDraft: WidgetPanelLayoutDraft,
        startLeftDp: Float,
        startTopDp: Float,
        startCellWidthDp: Float,
        scaleFactor: Float,
        screenWidthDp: Float,
        screenHeightDp: Float,
        panelExtraWidthDp: Float = DEFAULT_PANEL_EXTRA_DP,
        panelExtraHeightDp: Float = DEFAULT_PANEL_EXTRA_DP,
        topInsetDp: Float = 0f,
        bottomInsetDp: Float = 0f,
        anchorHorizontalCenter: Boolean = true,
    ): Pair<WidgetPanelLayoutDraft, Float> {
        val result = computePinchPreview(
            startDraft = startDraft,
            startLeftDp = startLeftDp,
            startTopDp = startTopDp,
            startCellWidthDp = startCellWidthDp,
            scaleFactor = scaleFactor,
            screenWidthDp = screenWidthDp,
            screenHeightDp = screenHeightDp,
            panelExtraWidthDp = panelExtraWidthDp,
            panelExtraHeightDp = panelExtraHeightDp,
            topInsetDp = topInsetDp,
            bottomInsetDp = bottomInsetDp,
            anchorHorizontalCenter = anchorHorizontalCenter,
        )
        return result.draft to result.cellWidthDp
    }

    /** 按住“共 x 行”上下拖的步进计算（每 14dp = 1 行）。 */
    fun computeScrubRowCount(startRowCount: Int, dyDp: Float): Int {
        val delta = (dyDp / SCRUB_ROW_STEP_DP).roundToInt()
        return (startRowCount + delta).coerceIn(MIN_ROWS, MAX_ROWS)
    }

    /** 渲染层判断条目是否在当前网格范围内；超出者暂隐而不删除。 */
    fun isItemVisibleInGrid(item: WidgetPanelItem, columnCount: Int, rowCount: Int): Boolean =
        item.x >= 0 &&
            item.y >= 0 &&
            item.x + item.spanX <= columnCount &&
            item.y + item.spanY <= rowCount

    /** 统计在给定列数/总行数下会被暂隐的组件数量。 */
    fun countHiddenItems(items: List<WidgetPanelItem>, columnCount: Int, rowCount: Int): Int =
        items.count { !isItemVisibleInGrid(it, columnCount, rowCount) }

    /**
     * 多面板同步（对齐报告 6.3）：
     * - `syncPositionAndSize`：复制 displayRowCount / cellWidthPercent / marginLeftPercent / marginTopPercent（横屏复制 `land*`）；
     * - `syncRowsAndColumns`：复制 columnCount / rowCount，未同时勾位置大小时目标可见行数夹到 `min(目标可见行数, 源总行数)`。
     */
    fun syncLayoutToTarget(
        source: WidgetPanelPage,
        target: WidgetPanelPage,
        syncPositionAndSize: Boolean,
        syncRowsAndColumns: Boolean,
        isPortrait: Boolean,
    ): WidgetPanelPage {
        if (!syncPositionAndSize && !syncRowsAndColumns) return target
        var result = target
        if (syncPositionAndSize) {
            result = if (isPortrait) {
                result.copy(
                    visibleRowCount = source.visibleRowCount,
                    cellWidthDp = source.cellWidthDp,
                    marginLeftDp = source.marginLeftDp,
                    marginTopDp = source.marginTopDp,
                    cellWidthPercent = source.cellWidthPercent,
                    marginLeftPercent = source.marginLeftPercent,
                    marginTopPercent = source.marginTopPercent,
                )
            } else {
                result.copy(
                    landDisplayRowCount = source.landDisplayRowCount,
                    landCellWidthPercent = source.landCellWidthPercent,
                    landMarginLeftPercent = source.landMarginLeftPercent,
                    landMarginTopPercent = source.landMarginTopPercent,
                )
            }
        }
        if (syncRowsAndColumns) {
            result = result.copy(
                columnCount = source.columnCount,
                rowCount = source.rowCount,
            )
            if (!syncPositionAndSize) {
                result = if (isPortrait) {
                    result.copy(visibleRowCount = min(result.visibleRowCount, source.rowCount).coerceAtLeast(MIN_DISPLAY_ROWS))
                } else if (result.landDisplayRowCount > 0) {
                    result.copy(landDisplayRowCount = min(result.landDisplayRowCount, source.rowCount).coerceAtLeast(MIN_DISPLAY_ROWS))
                } else {
                    result
                }
            }
        }
        return result
    }
}
