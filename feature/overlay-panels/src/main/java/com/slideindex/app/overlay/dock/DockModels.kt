package com.slideindex.app.overlay.dock

import android.content.Context
import android.graphics.Rect
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.settings.DockBarAlignment
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge
import com.slideindex.app.settings.DockPinnedItem
import com.slideindex.app.settings.DockRecentAppsStore
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class DockFolderGroup {
    PINNED,
    RECENT,
}

internal sealed interface DockEntry {
    val id: String
    val label: String
    val isActiveApp: Boolean

    data class PinnedAction(
        override val id: String,
        val item: DockPinnedItem,
        val action: GestureAction,
        override val label: String,
        val resolvedPackageName: String?,
        override val isActiveApp: Boolean,
    ) : DockEntry

    data class RecentApp(
        override val id: String,
        val packageName: String,
        val cloneUserId: Int = 0,
        override val label: String,
        override val isActiveApp: Boolean,
    ) : DockEntry

    data class Folder(
        override val id: String,
        val group: DockFolderGroup,
        val children: List<DockEntry>,
        override val label: String,
    ) : DockEntry {
        override val isActiveApp: Boolean
            get() = children.any { it.isActiveApp }
    }

    data class FallbackSettings(
        override val id: String = "dock_fallback_settings",
        override val label: String,
    ) : DockEntry {
        override val isActiveApp: Boolean = false
    }
}

internal data class DockDisplayModel(
    val entries: List<DockEntry>,
    val pinnedCount: Int,
    val recentCount: Int,
) {
    val hasBothSections: Boolean
        get() = pinnedCount > 0 && recentCount > 0
}

/** Dock 栏静态基准几何。 */
internal data class DockBarGeometry(
    val edge: DockEdge,
    val barAlignment: DockBarAlignment = DockBarAlignment.CENTER,
    val screenW: Int,
    val screenH: Int,
    val density: Float,
    val stageRect: Rect,
    val fitIconDp: Float,
    val fitIconPx: Float,
    val gapPx: Float,
    val barThicknessDp: Float,
    val barThicknessPx: Float,
    val statusStripHeightDp: Float = 0f,
    val longAvailPx: Float,
    val baseContentLenPx: Float,
    val barContentLenPx: Float,
    val overflowPx: Float,
    val capsuleCenterAlongPx: Float,
    val pinnedCount: Int,
    val recentCount: Int,
    val hasBothSections: Boolean,
) {
    val alongOriginPx: Float
        get() = if (edge.isVertical) stageRect.top.toFloat() else stageRect.left.toFloat()

    val stageAlongLenPx: Float
        get() = if (edge.isVertical) stageRect.height().toFloat() else stageRect.width().toFloat()

    val foldDragDenomPx: Float
        get() = max(0.95f * barThicknessPx, 54f * density)
}

/** 放大重排后的单帧布局结果。 */
internal data class DockLayoutFrame(
    val barContentLenPx: Float,
    val barStartAlongStagePx: Float,
    val contentCenterAlongStagePx: Float,
    val fitScale: Float,
    val itemLeftStagePx: FloatArray,
    val itemWidthPx: FloatArray,
    val itemCenterStagePx: FloatArray,
    val dividerCenterStagePx: Float?,
    val overflowPx: Float,
)

/** 文件夹弹层宫格几何（屏幕绝对坐标 px）。 */
internal data class DockFolderGeometry(
    val panelRectScreenPx: Rect,
    val columns: Int,
    val rows: Int,
    val childIconDp: Float,
    val childIconPx: Float,
    val childGapPx: Float,
    val panelPaddingPx: Float,
    val cornerRadiusDp: Float,
    val cellCenterScreenX: FloatArray,
    val cellCenterScreenY: FloatArray,
) {
    fun contains(rawX: Float, rawY: Float, marginPx: Float): Boolean {
        return rawX >= panelRectScreenPx.left - marginPx &&
            rawX <= panelRectScreenPx.right + marginPx &&
            rawY >= panelRectScreenPx.top - marginPx &&
            rawY <= panelRectScreenPx.bottom + marginPx
    }
}

/** 气泡标签尺寸基数。 */
internal data class DockBubbleMetrics(
    val scaleFactor: Float,
    val textSizeSp: Float,
    val horizontalPaddingDp: Float,
    val verticalPaddingDp: Float,
    val tipHeightDp: Float,
    val tipHalfWidthDp: Float,
    val minWidthDp: Float,
    val maxWidthDp: Float,
    val strokeWidthDp: Float,
    val barGapDp: Float,
    val edgeSafeHalfWidthDp: Float,
)

internal object DockGeometry {
    const val SIDE_PADDING_DP = 8.5f
    const val SCREEN_LONG_MARGIN_DP = 14f
    const val BAR_EDGE_MARGIN_DP = 5f
    const val MAX_FOLDER_CHILDREN = 16

    fun gapFactor(iconSizeDp: Float): Float =
        0.17f + ((44f - iconSizeDp) / 20f).coerceIn(0f, 1f) * 0.07f

    fun computeStageRect(
        edge: DockEdge,
        screenW: Int,
        screenH: Int,
        density: Float,
        topSafeInsetPx: Int = 0,
    ): Rect {
        val m = (8f * density).roundToInt()
        return when (edge) {
            DockEdge.LEFT -> Rect(0, m, (460f * density).roundToInt().coerceIn(80, screenW), screenH)
            DockEdge.RIGHT -> {
                val w = (460f * density).roundToInt().coerceIn(80, screenW)
                Rect(screenW - w, m, screenW, screenH)
            }
            DockEdge.BOTTOM -> {
                val h = (520f * density).roundToInt().coerceIn(80, max(80, screenH - m))
                Rect(0, screenH - h, screenW, screenH)
            }
            DockEdge.TOP -> {
                // 顶部 Dock 与底边对称贴边（已接入 GROUP_TOP 原生触控接管，#196）。
                val h = (520f * density).roundToInt().coerceIn(80, max(80, screenH - m))
                Rect(0, 0, screenW, h)
            }
        }
    }

    fun computeBubbleMetrics(iconSizeDp: Float): DockBubbleMetrics {
        val g = ((iconSizeDp / 44f) * 0.66f + 0.34f).coerceIn(0.86f, 1.24f)
        return DockBubbleMetrics(
            scaleFactor = g,
            textSizeSp = (14.5f * g).coerceIn(12.5f, 18.0f),
            horizontalPaddingDp = 17.5f * g,
            verticalPaddingDp = 7.2f * g,
            tipHeightDp = 6.2f * g,
            tipHalfWidthDp = 5.8f * g,
            minWidthDp = 62f * g,
            maxWidthDp = (204f * g).coerceIn(168f, 236f),
            strokeWidthDp = (0.9f * g).coerceIn(0.75f, 1.12f),
            barGapDp = 7.5f * g,
            edgeSafeHalfWidthDp = 48f * g,
        )
    }

    fun computeDisplayModel(
        context: Context,
        config: DockConfig,
        recentTargets: List<AppTarget>,
        foregroundTarget: AppTarget?,
        excludedRecentPackages: Set<String> = emptySet(),
        screenW: Int,
        screenH: Int,
        density: Float,
        actionLabelResolver: (GestureAction, String) -> String,
        fallbackLabel: String,
    ): DockDisplayModel {
        val pm = context.packageManager

        val pinnedAll = if (config.showPinnedActions) {
            config.pinnedItems.mapNotNull { item ->
                if (!item.enabled) return@mapNotNull null
                val action = item.toGestureAction()
                if (action.type == GestureActionType.NONE) return@mapNotNull null
                val launchApp = action as? GestureAction.LaunchApp
                val resolvedPkg = launchApp?.packageName?.takeIf { it.isNotBlank() }
                val label = actionLabelResolver(action, item.label)
                DockEntry.PinnedAction(
                    id = "pinned:${item.id}",
                    item = item,
                    action = action,
                    label = label,
                    resolvedPackageName = resolvedPkg,
                    // 主实例与分身同包名：必须连 cloneUserId 一起比，否则两个固定项都会亮活动点。
                    isActiveApp = launchApp != null && resolvedPkg != null &&
                        AppTarget(resolvedPkg, launchApp.cloneUserId) == foregroundTarget,
                )
            }
        } else {
            emptyList()
        }

        // 主实例与分身同包名、不同目标：最近列表按 (包名, userId) 与固定项去重。
        val pinnedTargets = pinnedAll.mapNotNull { entry ->
            (entry.action as? GestureAction.LaunchApp)
                ?.takeIf { it.packageName.isNotBlank() }
                ?.let { AppTarget.encode(it.packageName, it.cloneUserId) }
        }.toSet()

        val recentAll = if (config.showRecentApps) {
            val imePackages = DockRecentAppsStore.getImePackages(context)
            val maxConsidered = min(15, config.maxRecentApps - 1 + MAX_FOLDER_CHILDREN)
            recentTargets.asSequence()
                .filter {
                    it.packageName.isNotBlank() &&
                        AppTarget.encode(it.packageName, it.cloneUserId) !in pinnedTargets &&
                        it.packageName !in excludedRecentPackages &&
                        it.packageName !in imePackages
                }
                .mapNotNull { target ->
                    val pkg = target.packageName
                    if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
                    val baseLabel = runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(info).toString()
                    }.getOrDefault(pkg)
                    val label = if (target.cloneUserId > 0) {
                        PanelRuntimeHooks.cloneAppLabel?.invoke(context, target.cloneUserId, baseLabel)
                            ?: baseLabel
                    } else {
                        baseLabel
                    }
                    DockEntry.RecentApp(
                        id = "recent:${AppTarget.encode(pkg, target.cloneUserId)}",
                        packageName = pkg,
                        cloneUserId = target.cloneUserId,
                        label = label,
                        isActiveApp = AppTarget(pkg, target.cloneUserId) == foregroundTarget,
                    )
                }
                .take(maxConsidered)
                .toList()
        } else {
            emptyList()
        }

        if (pinnedAll.isEmpty() && recentAll.isEmpty()) {
            return DockDisplayModel(
                entries = listOf(DockEntry.FallbackSettings(label = fallbackLabel)),
                pinnedCount = 1,
                recentCount = 0,
            )
        }

        // 容量上限与分区槽位分配
        val usableLongDp = (if (config.edge.isVertical) screenH else screenW) / density
        val f = max(24f, usableLongDp - 28f - 17f)
        val g = config.iconSizeDp.coerceIn(24f, 56f)
        val m = min(g, max(20.5f, 0.76f * g))
        val o = gapFactor(m)
        val both = pinnedAll.isNotEmpty() && recentAll.isNotEmpty()
        var slots = floor((f - (if (both) 1f else 0f) + (if (both) 0f else m * o)) / ((o + 1f) * m)).toInt()
        slots = max(slots, if (both) 2 else 1)

        val wantPinned = min(config.maxPinnedItems, pinnedAll.size)
        val wantRecent = min(config.maxRecentApps, recentAll.size)
        var effectiveMaxPinned = config.maxPinnedItems
        var effectiveMaxRecent = config.maxRecentApps
        if (wantPinned + wantRecent > slots) {
            if (both) {
                var pSlots = ceil(slots / 2.0).toInt()
                var rSlots = floor(slots / 2.0).toInt()
                if (pinnedAll.size < pSlots) {
                    rSlots += (pSlots - pinnedAll.size)
                    pSlots = pinnedAll.size
                } else if (recentAll.size < rSlots) {
                    pSlots += (rSlots - recentAll.size)
                    rSlots = recentAll.size
                }
                effectiveMaxPinned = max(1, min(config.maxPinnedItems, pSlots))
                effectiveMaxRecent = max(1, min(config.maxRecentApps, rSlots))
            } else {
                if (pinnedAll.isNotEmpty()) effectiveMaxPinned = max(1, min(config.maxPinnedItems, slots))
                if (recentAll.isNotEmpty()) effectiveMaxRecent = max(1, min(config.maxRecentApps, slots))
            }
        }

        val pinnedShown = foldSection(pinnedAll, effectiveMaxPinned, DockFolderGroup.PINNED)
        val recentShown = foldSection(recentAll, effectiveMaxRecent, DockFolderGroup.RECENT)

        return DockDisplayModel(
            entries = pinnedShown + recentShown,
            pinnedCount = pinnedShown.size,
            recentCount = recentShown.size,
        )
    }

    private fun foldSection(
        items: List<DockEntry>,
        maxCount: Int,
        group: DockFolderGroup,
    ): List<DockEntry> {
        if (items.size <= maxCount) return items
        val directCount = max(0, maxCount - 1)
        val direct = items.take(directCount)
        val children = items.drop(directCount).take(MAX_FOLDER_CHILDREN)
        val folder = DockEntry.Folder(
            id = "folder:${group.name.lowercase()}",
            group = group,
            children = children,
            label = children.firstOrNull()?.label.orEmpty(),
        )
        return direct + folder
    }

    fun idleSlotLengthPx(screenLengthPx: Float, density: Float): Float {
        val gapPx = 8f * density
        val usablePx = screenLengthPx - 2f * (SCREEN_LONG_MARGIN_DP * density + gapPx)
        return max(90f * density, usablePx) / 3f
    }

    fun alignedStartPx(
        alignment: DockBarAlignment,
        screenLengthPx: Float,
        lengthPx: Float,
        density: Float,
    ): Float {
        val spacePx = screenLengthPx - lengthPx
        val marginPx = min(SCREEN_LONG_MARGIN_DP * density, max(0f, spacePx * 0.5f))
        return when (alignment) {
            DockBarAlignment.START -> marginPx
            DockBarAlignment.CENTER -> spacePx * 0.5f
            DockBarAlignment.END -> spacePx - marginPx
        }
    }

    fun computeBarGeometry(
        config: DockConfig,
        displayModel: DockDisplayModel,
        screenW: Int,
        screenH: Int,
        density: Float,
        topSafeInsetPx: Int = 0,
    ): DockBarGeometry {
        val edge = config.edge
        val stageRect = computeStageRect(edge, screenW, screenH, density, topSafeInsetPx)
        val screenLongPx = (if (edge.isVertical) screenH else screenW).toFloat()
        val longAvailPx = max(48f * density, screenLongPx - 2f * SCREEN_LONG_MARGIN_DP * density)

        val n = max(1, displayModel.entries.size)
        val both = displayModel.hasBothSections
        val iconSizePx = config.iconSizeDp * density
        val minIconPx = min(iconSizePx, 10f * density)
        val extraGroupGapPx = if (both) 1f * density else 0f
        val sidePadTotalPx = 2f * SIDE_PADDING_DP * density

        var fitIconPx = iconSizePx
        repeat(6) {
            val gf = gapFactor(fitIconPx / density)
            val denom = (n - 1 + if (both) 1 else 0) * gf + n.toFloat()
            fitIconPx = ((longAvailPx - sidePadTotalPx - extraGroupGapPx) / denom)
                .coerceIn(minIconPx, iconSizePx)
        }
        val fitIconDp = fitIconPx / density
        val gapPx = gapFactor(fitIconDp) * fitIconPx
        val contentWidthPx = n * fitIconPx + (n - 1) * gapPx + if (both) (1f * density + gapPx) else 0f
        val barContentLenPx = min(contentWidthPx + sidePadTotalPx, longAvailPx)
        val overflowPx = max(0f, contentWidthPx + sidePadTotalPx - longAvailPx)
        val statusStripHeightDp = if (config.showStatusBar) 18f else 0f
        val barThicknessDp = fitIconDp + 17f + statusStripHeightDp
        val barThicknessPx = barThicknessDp * density

        val alongOrigin = if (edge.isVertical) stageRect.top.toFloat() else stageRect.left.toFloat()
        val slotLengthPx = idleSlotLengthPx(screenLongPx, density)
        val slotStartPx = alignedStartPx(config.barAlignment, screenLongPx, slotLengthPx, density)
        val halfCapsulePx = min(config.capsuleLengthDp * density * 0.5f, screenLongPx * 0.5f)
        val capsuleCenterPx = (slotStartPx + slotLengthPx * 0.5f)
            .coerceIn(halfCapsulePx, screenLongPx - halfCapsulePx)
        val capsuleCenterAlongStagePx = capsuleCenterPx - alongOrigin

        return DockBarGeometry(
            edge = edge,
            barAlignment = config.barAlignment,
            screenW = screenW,
            screenH = screenH,
            density = density,
            stageRect = stageRect,
            fitIconDp = fitIconDp,
            fitIconPx = fitIconPx,
            gapPx = gapPx,
            barThicknessDp = barThicknessDp,
            barThicknessPx = barThicknessPx,
            statusStripHeightDp = statusStripHeightDp,
            longAvailPx = longAvailPx,
            baseContentLenPx = contentWidthPx,
            barContentLenPx = barContentLenPx,
            overflowPx = overflowPx,
            capsuleCenterAlongPx = capsuleCenterAlongStagePx,
            pinnedCount = displayModel.pinnedCount,
            recentCount = displayModel.recentCount,
            hasBothSections = both,
        )
    }

    /** 按每项缩放权重实时重排位置与中心。 */
    fun computeLayoutFrame(
        geom: DockBarGeometry,
        scales: FloatArray,
        panPx: Float,
    ): DockLayoutFrame {
        val n = scales.size
        val sidePadPx = SIDE_PADDING_DP * geom.density
        val dividerExtraPx = 1f * geom.density
        val both = geom.hasBothSections

        val rawWidths = FloatArray(n) { i -> geom.fitIconPx * scales[i].coerceAtLeast(0.5f) }
        val rawSum = rawWidths.sum() +
            max(0, n - 1) * geom.gapPx +
            if (both) (dividerExtraPx + geom.gapPx) else 0f

        val maxInner = max(1f, geom.longAvailPx - 2f * sidePadPx)
        val fitScale = if (rawSum > maxInner && geom.overflowPx <= 0.5f) {
            (maxInner / rawSum).coerceIn(0.45f, 1f)
        } else {
            1f
        }

        val scaledGap = geom.gapPx * fitScale
        val scaledDividerExtra = dividerExtraPx * fitScale
        val itemWidths = FloatArray(n) { i -> rawWidths[i] * fitScale }
        val contentSum = itemWidths.sum() +
            max(0, n - 1) * scaledGap +
            if (both) (scaledDividerExtra + scaledGap) else 0f

        val barContentLen = min(contentSum + 2f * sidePadPx, geom.longAvailPx)
        val overflow = max(0f, contentSum + 2f * sidePadPx - geom.longAvailPx)
        val clampedPan = panPx.coerceIn(0f, overflow)
        val screenLongPx = (if (geom.edge.isVertical) geom.screenH else geom.screenW).toFloat()
        val barStart = alignedStartPx(geom.barAlignment, screenLongPx, barContentLen, geom.density) -
            geom.alongOriginPx

        val itemLeft = FloatArray(n)
        val itemCenter = FloatArray(n)
        var dividerCenter: Float? = null

        var cursor = barStart + sidePadPx - clampedPan
        for (i in 0 until n) {
            if (both && i == geom.pinnedCount) {
                dividerCenter = cursor + scaledDividerExtra * 0.5f
                cursor += scaledDividerExtra + scaledGap
            }
            itemLeft[i] = cursor
            itemCenter[i] = cursor + itemWidths[i] * 0.5f
            cursor += itemWidths[i] + scaledGap
        }

        return DockLayoutFrame(
            barContentLenPx = barContentLen,
            barStartAlongStagePx = barStart,
            contentCenterAlongStagePx = barStart + barContentLen * 0.5f,
            fitScale = fitScale,
            itemLeftStagePx = itemLeft,
            itemWidthPx = itemWidths,
            itemCenterStagePx = itemCenter,
            dividerCenterStagePx = dividerCenter,
            overflowPx = overflow,
        )
    }

    /** 计算文件夹弹出宫格的行列与坐标。 */
    fun computeFolderGeometry(
        geom: DockBarGeometry,
        anchorAlongStagePx: Float,
        childCount: Int,
    ): DockFolderGeometry {
        val count = childCount.coerceIn(1, MAX_FOLDER_CHILDREN)
        val columns = when {
            count <= 2 -> count
            count == 3 -> 3
            count == 4 -> 2
            count <= 9 -> 3
            else -> if (geom.edge.isVertical) 3 else 4
        }
        val rows = ceil(count / columns.toDouble()).toInt()

        val density = geom.density
        val padPx = SIDE_PADDING_DP * density
        val maxPanelWidthPx = max(80f * density, geom.screenW - 20f * density)

        var childIconDp = geom.fitIconDp
        if (geom.edge.isVertical) {
            repeat(6) {
                val g = gapFactor(childIconDp)
                val wPx = (columns * childIconDp + (columns - 1) * g * childIconDp) * density + 2f * padPx
                if (wPx > maxPanelWidthPx) {
                    val avail = max(24f * density, maxPanelWidthPx - 2f * padPx)
                    childIconDp = (avail / ((columns + (columns - 1) * g) * density)).coerceIn(16f, geom.fitIconDp)
                }
            }
        }

        val childIconPx = childIconDp * density
        val childGapPx = gapFactor(childIconDp) * childIconPx
        val panelW = (columns * childIconPx + (columns - 1) * childGapPx + 2f * padPx).roundToInt()
        val panelH = (rows * childIconPx + (rows - 1) * childGapPx + 2f * padPx).roundToInt()

        val insetPx = 8f * density +
            max(geom.barThicknessPx, density * (geom.fitIconDp * 1.72f + 8.5f)) +
            5f * density
        val margin10 = (10f * density).roundToInt()
        val topSafe64 = (64f * density).roundToInt()
        val anchorScreenAlong = anchorAlongStagePx + geom.alongOriginPx

        val left: Int
        val top: Int
        when (geom.edge) {
            DockEdge.LEFT -> {
                left = insetPx.roundToInt().coerceIn(margin10, max(margin10, geom.screenW - margin10 - panelW))
                top = (anchorScreenAlong - panelH * 0.5f).roundToInt()
                    .coerceIn(topSafe64, max(topSafe64, geom.screenH - margin10 - panelH))
            }
            DockEdge.RIGHT -> {
                left = (geom.screenW - insetPx - panelW).roundToInt()
                    .coerceIn(margin10, max(margin10, geom.screenW - margin10 - panelW))
                top = (anchorScreenAlong - panelH * 0.5f).roundToInt()
                    .coerceIn(topSafe64, max(topSafe64, geom.screenH - margin10 - panelH))
            }
            DockEdge.BOTTOM -> {
                left = (anchorScreenAlong - panelW * 0.5f).roundToInt()
                    .coerceIn(margin10, max(margin10, geom.screenW - margin10 - panelW))
                val bottomSafe = (geom.screenH - insetPx).roundToInt()
                top = max(topSafe64, bottomSafe - panelH)
            }
            DockEdge.TOP -> {
                left = (anchorScreenAlong - panelW * 0.5f).roundToInt()
                    .coerceIn(margin10, max(margin10, geom.screenW - margin10 - panelW))
                top = (geom.stageRect.top + insetPx).roundToInt()
                    .coerceIn(geom.stageRect.top + margin10, max(geom.stageRect.top + margin10, geom.screenH - margin10 - panelH))
            }
        }

        val cellX = FloatArray(count)
        val cellY = FloatArray(count)
        for (i in 0 until count) {
            val col = i % columns
            val row = i / columns
            cellX[i] = left + padPx + col * (childIconPx + childGapPx) + childIconPx * 0.5f
            cellY[i] = top + padPx + row * (childIconPx + childGapPx) + childIconPx * 0.5f
        }

        return DockFolderGeometry(
            panelRectScreenPx = Rect(left, top, left + panelW, top + panelH),
            columns = columns,
            rows = rows,
            childIconDp = childIconDp,
            childIconPx = childIconPx,
            childGapPx = childGapPx,
            panelPaddingPx = padPx,
            cornerRadiusDp = 0.225f * childIconDp + 8.5f,
            cellCenterScreenX = cellX,
            cellCenterScreenY = cellY,
        )
    }

    /** 栏内项命中检测（带 3.5dp 滞后防抖）。 */
    fun hitTestBarIndex(
        rawX: Float,
        rawY: Float,
        geom: DockBarGeometry,
        frame: DockLayoutFrame,
        previousIndex: Int = -1,
    ): Int {
        val normalDist = normalDistanceFromEdge(rawX, rawY, geom)
        if (normalDist < -4f * geom.density || normalDist > geom.barThicknessPx + 14f * geom.density) {
            return -1
        }
        val alongStage = alongStageCoord(rawX, rawY, geom)
        val halfAllowed = frame.barContentLenPx * 0.5f + 8f * geom.density
        if (abs(alongStage - frame.contentCenterAlongStagePx) > halfAllowed) {
            return -1
        }
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (i in frame.itemCenterStagePx.indices) {
            val d = abs(alongStage - frame.itemCenterStagePx[i])
            val tol = geom.fitIconPx * 0.55f + frame.itemWidthPx[i] * 0.65f
            if (d <= tol && d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        // 3.5dp 滞后防抖
        if (previousIndex in frame.itemCenterStagePx.indices && bestIdx != previousIndex && bestIdx >= 0) {
            val prevDist = abs(alongStage - frame.itemCenterStagePx[previousIndex])
            if (prevDist - bestDist < 3.5f * geom.density) {
                return previousIndex
            }
        }
        return bestIdx
    }

    fun hitTestFolderChildIndex(rawX: Float, rawY: Float, folderGeom: DockFolderGeometry, marginPx: Float): Int {
        if (!folderGeom.contains(rawX, rawY, marginPx)) return -1
        var bestIdx = -1
        var bestDistSq = Float.MAX_VALUE
        val maxRadius = folderGeom.childIconPx * 0.72f
        val maxRadiusSq = maxRadius * maxRadius
        for (i in folderGeom.cellCenterScreenX.indices) {
            val dx = rawX - folderGeom.cellCenterScreenX[i]
            val dy = rawY - folderGeom.cellCenterScreenY[i]
            val dSq = dx * dx + dy * dy
            if (dSq <= maxRadiusSq && dSq < bestDistSq) {
                bestDistSq = dSq
                bestIdx = i
            }
        }
        return bestIdx
    }

    /**
     * 菜单从子项向屏幕内侧弹出，法向距离更大的子项位于原图标与菜单之间。
     * 手指滑向菜单时会先经过它，不能把这次经过误判成“滑切到另一个图标”。
     */
    fun isFolderChildTowardMenu(
        folderGeom: DockFolderGeometry,
        originIndex: Int,
        targetIndex: Int,
        geom: DockBarGeometry,
    ): Boolean {
        if (originIndex !in folderGeom.cellCenterScreenX.indices ||
            targetIndex !in folderGeom.cellCenterScreenX.indices
        ) {
            return false
        }
        val originNormalPx = normalDistanceFromEdge(
            folderGeom.cellCenterScreenX[originIndex],
            folderGeom.cellCenterScreenY[originIndex],
            geom,
        )
        val targetNormalPx = normalDistanceFromEdge(
            folderGeom.cellCenterScreenX[targetIndex],
            folderGeom.cellCenterScreenY[targetIndex],
            geom,
        )
        // 同排/同列中心的法向距离应完全相等；半像素容差只吸收浮点误差。
        return targetNormalPx > originNormalPx + 0.5f
    }

    fun normalDistanceFromEdge(rawX: Float, rawY: Float, geom: DockBarGeometry): Float = when (geom.edge) {
        DockEdge.LEFT -> rawX
        DockEdge.RIGHT -> geom.screenW - rawX
        DockEdge.BOTTOM -> geom.screenH - rawY
        DockEdge.TOP -> rawY - geom.stageRect.top
    }

    fun alongStageCoord(rawX: Float, rawY: Float, geom: DockBarGeometry): Float = when (geom.edge) {
        DockEdge.LEFT, DockEdge.RIGHT -> rawY - geom.stageRect.top
        DockEdge.BOTTOM, DockEdge.TOP -> rawX - geom.stageRect.left
    }

    /** 法向朝屏幕内的位移分量（Left=+dx, Right=-dx, Bottom=-dy, Top=+dy）。 */
    fun inwardNormalDelta(dx: Float, dy: Float, edge: DockEdge): Float = when (edge) {
        DockEdge.LEFT -> dx
        DockEdge.RIGHT -> -dx
        DockEdge.BOTTOM -> -dy
        DockEdge.TOP -> dy
    }

    fun parallelDelta(dx: Float, dy: Float, edge: DockEdge): Float = when (edge) {
        DockEdge.LEFT, DockEdge.RIGHT -> dy
        DockEdge.BOTTOM, DockEdge.TOP -> dx
    }
}
