package com.slideindex.app.ui

import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.allTriggerHandles
import com.slideindex.app.settings.triggerCollectionEntries
import com.slideindex.app.settings.triggerHandle
import com.slideindex.app.settings.triggerHandleEdgeWidthDp

internal data class TriggerLayoutPreviewDraft(
    val side: PanelSide,
    val handleId: String,
    val widthDp: Float?,
    val span: ClosedFloatingPointRange<Float>?,
)

internal data class TriggerLayoutPreviewBand(
    val side: PanelSide,
    val handleId: String,
    val colorIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val configurationNumber: Int get() = colorIndex + 1
}

/**
 * 为全部触钮组分配全局唯一序号（侧边成对共用一个序号，其次底部、顶部），
 * 自动去重避免不同边撞色；真实悬浮预览、分布总览图、列表圆点共用这一份映射。
 */
internal fun triggerHandleColorIndices(settings: AppSettings): Map<String, Int> = buildMap {
    var next = 0
    settings.triggerCollectionEntries().forEach { entry ->
        put("SIDE:${entry.handleId}", next++)
    }
    settings.allTriggerHandles(PanelSide.BOTTOM).forEach { handle ->
        put("BOTTOM:${handle.id}", next++)
    }
    settings.allTriggerHandles(PanelSide.TOP).forEach { handle ->
        put("TOP:${handle.id}", next++)
    }
}

internal fun triggerColorIndexOf(
    colorIndices: Map<String, Int>,
    side: PanelSide,
    handleId: String,
    fallback: Int = 0,
): Int {
    val key = when (side) {
        PanelSide.LEFT, PanelSide.RIGHT -> "SIDE:$handleId"
        PanelSide.BOTTOM -> "BOTTOM:$handleId"
        PanelSide.TOP -> "TOP:$handleId"
    }
    return colorIndices[key] ?: fallback
}

internal fun triggerLayoutPreviewBands(
    settings: AppSettings,
    width: Int,
    height: Int,
    density: Float,
    draft: TriggerLayoutPreviewDraft? = null,
): List<TriggerLayoutPreviewBand> = buildList {
    if (width <= 0 || height <= 0) return@buildList
    val colorIndices = triggerHandleColorIndices(settings)
    val aligned = draft != null && settings.triggerHandle(draft.side, draft.handleId)?.alignOppositeSide == true
    for (side in PanelSide.entries) {
        val sideEnabled = when (side) {
            PanelSide.LEFT -> settings.leftEdgeEnabled
            PanelSide.RIGHT -> settings.rightEdgeEnabled
            else -> true
        }
        if (!sideEnabled) continue
        settings.allTriggerHandles(side).forEachIndexed { index, handle ->
            if (!handle.enabled) return@forEachIndexed
            val edit = draft?.takeIf {
                it.handleId == handle.id &&
                    (it.side == side || aligned && side.isHorizontalEdge && it.side.isHorizontalEdge)
            }
            val bounds = triggerPreviewBounds(
                side, width, height, density,
                edit?.widthDp ?: settings.triggerHandleEdgeWidthDp(side, handle.id),
                edit?.span?.start ?: handle.topFraction,
                edit?.span?.endInclusive ?: handle.bottomFraction,
            ) ?: return@forEachIndexed
            add(
                TriggerLayoutPreviewBand(
                    side = side,
                    handleId = handle.id,
                    colorIndex = triggerColorIndexOf(colorIndices, side, handle.id, index),
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom,
                ),
            )
        }
    }
}
