package com.slideindex.app.touchtakeover.client

import android.content.Context
import android.graphics.Rect
import com.slideindex.app.gesture.CollapsedWindowBounds
import com.slideindex.app.gesture.KeyboardTriggerBoundsAdjuster
import com.slideindex.app.overlay.KeyboardTriggerImeState
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.dock.DockTakeoverHitBox
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.DockEdge
import com.slideindex.app.settings.KeyboardTriggerBehavior
import com.slideindex.app.settings.keyboardTriggerBehavior
import com.slideindex.app.settings.keyboardTriggerNarrowScale
import com.slideindex.app.touchtakeover.service.TouchTakeoverNative
import com.slideindex.app.util.OverlaySuppression
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import com.slideindex.app.xposed.bridge.ModuleHookConfigWriter
import com.slideindex.app.xposed.takeover.TakeoverGeometry
import com.slideindex.app.xposed.takeover.TakeoverRect
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 把 XGesture 四边触钮、悬浮球/悬浮线、边角轮盘与 Dock 的屏幕像素热区，
 * 换算为原生层所需的「旋转后面板坐标」6-int gate 数组。
 *
 * 优先级（排在前的先命中）：Dock → 悬浮球/悬浮线 & 边角轮盘 → 四边触钮。
 */
internal object TouchTakeoverRectBuilder {

    data class GatePayload(
        val gates: IntArray,
        val gateCount: Int,
        val panelMinX: Int,
        val panelMinY: Int,
        val panelRangeX: Int,
        val panelRangeY: Int,
        val screenW: Int,
        val screenH: Int,
        val rotation: Int,
        val edgeX: Int,
        val edgeY: Int,
    )

    fun buildTriggerHandleGates(
        context: Context,
        settings: AppSettings,
        panelMinX: Int,
        panelMaxX: Int,
        panelMinY: Int,
        panelMaxY: Int,
        screenW: Int,
        screenH: Int,
        rotation: Int,
        dockHitBox: DockTakeoverHitBox? = null,
    ): GatePayload? {
        val rangeX = (panelMaxX - panelMinX).coerceAtLeast(1)
        val rangeY = (panelMaxY - panelMinY).coerceAtLeast(1)
        if (screenW <= 0 || screenH <= 0) return null

        var groups = 0
        if (settings.nativeTouchTakeoverTop) groups = groups or ModuleHookBridgeContract.GROUP_TOP
        if (settings.nativeTouchTakeoverSides) groups = groups or ModuleHookBridgeContract.GROUP_SIDES
        if (settings.nativeTouchTakeoverBottom) groups = groups or ModuleHookBridgeContract.GROUP_BOTTOM

        val snapshot = ModuleHookConfigWriter.buildSnapshot(context, settings).copy(
            takeoverGroups = groups,
        )
        val dm = context.resources.displayMetrics
        val imeTop = KeyboardTriggerImeState.imeTopOrNull()
        val isLandscape = OverlaySuppression.isLandscape(context)
        val baseRects = if (groups == 0) {
            emptyList()
        } else {
            adjustTriggerRectsForIme(
                rects = TakeoverGeometry.rectsForGroups(snapshot, screenW, screenH),
                imeTop = imeTop,
                behavior = settings.keyboardTriggerBehavior(isLandscape),
                density = dm.density,
                narrowScale = settings.keyboardTriggerNarrowScale(isLandscape),
                screenH = screenH,
            )
        }
        val dockRect = if (settings.nativeTouchTakeoverDock) {
            resolveDockTakeoverRect(dockHitBox, groups, screenW, screenH)
        } else {
            null
        }
        val rects = if (dockRect != null) listOf(dockRect) + baseRects else baseRects

        val rotW = if ((rotation and 1) == 1) rangeY else rangeX
        val rotH = if ((rotation and 1) == 1) rangeX else rangeY
        val edgePxX = (5f / 25.4f * dm.xdpi.coerceAtLeast(160f)).coerceAtLeast(1f)
        val edgePxY = (5f / 25.4f * dm.ydpi.coerceAtLeast(160f)).coerceAtLeast(1f)
        val edgeX = ceil(edgePxX * rotW / screenW.toFloat()).toInt().coerceAtLeast(1)
        val edgeY = ceil(edgePxY * rotH / screenH.toFloat()).toInt().coerceAtLeast(1)

        val encoded = encodeRectsToGates(
            rects = rects,
            screenW = screenW,
            screenH = screenH,
            panelRangeX = rangeX,
            panelRangeY = rangeY,
            rotation = rotation,
        )

        return GatePayload(
            gates = encoded,
            gateCount = encoded.size / 6,
            panelMinX = panelMinX,
            panelMinY = panelMinY,
            panelRangeX = rangeX,
            panelRangeY = rangeY,
            screenW = screenW,
            screenH = screenH,
            rotation = rotation and 3,
            edgeX = edgeX,
            edgeY = edgeY,
        )
    }

    /**
     * 对四边触钮接管矩形叠加与浮窗侧一致的键盘避让（上移 / 收窄 / 禁用）。
     *
     * 悬浮球与双贴边线条由 [com.slideindex.app.overlay.TakeoverExtraRects] 提前按
     * `FloatBallLayout.keyboardAdjusted*` 算好，这里不再重复偏移。
     */
    internal fun adjustTriggerRectsForIme(
        rects: List<TakeoverRect>,
        imeTop: Int?,
        behavior: KeyboardTriggerBehavior,
        density: Float,
        narrowScale: Float,
        screenH: Int,
    ): List<TakeoverRect> {
        if (imeTop == null || behavior == KeyboardTriggerBehavior.OVERLAY || rects.isEmpty()) {
            return rects
        }
        val sideShiftUpPx = mutableMapOf<Int, Int>()
        if (behavior == KeyboardTriggerBehavior.MOVE_UP) {
            for (sideId in intArrayOf(ModuleHookBridgeContract.SIDE_LEFT, ModuleHookBridgeContract.SIDE_RIGHT)) {
                val sideBounds = rects
                    .filter { it.sideId == sideId && !it.isEmpty }
                    .map { rect ->
                        CollapsedWindowBounds(
                            widthPx = (rect.right - rect.left).roundToInt().coerceAtLeast(0),
                            heightPx = (rect.bottom - rect.top).roundToInt().coerceAtLeast(0),
                            yPx = rect.top.roundToInt(),
                            xPx = rect.left.roundToInt(),
                        )
                    }
                if (sideBounds.isNotEmpty()) {
                    sideShiftUpPx[sideId] = KeyboardTriggerBoundsAdjuster.uniformMoveUpPx(
                        bounds = sideBounds,
                        imeTop = imeTop,
                        density = density,
                    )
                }
            }
        }
        val maxH = screenH.toFloat()
        return buildList(rects.size) {
            for (rect in rects) {
                val side = when (rect.sideId) {
                    ModuleHookBridgeContract.SIDE_LEFT -> PanelSide.LEFT
                    ModuleHookBridgeContract.SIDE_RIGHT -> PanelSide.RIGHT
                    ModuleHookBridgeContract.SIDE_BOTTOM -> PanelSide.BOTTOM
                    ModuleHookBridgeContract.SIDE_TOP -> PanelSide.TOP
                    else -> null
                }
                if (side == null || side == PanelSide.TOP) {
                    add(rect)
                    continue
                }
                if (KeyboardTriggerBoundsAdjuster.isHiddenByKeyboard(side, behavior, imeTop)) {
                    continue
                }
                if (side.isVerticalEdge) {
                    add(rect)
                    continue
                }
                when (behavior) {
                    KeyboardTriggerBehavior.MOVE_UP -> {
                        val shift = sideShiftUpPx[rect.sideId] ?: 0
                        if (shift <= 0) {
                            add(rect)
                        } else {
                            val top = (rect.top - shift).coerceIn(0f, maxH)
                            val bottom = (rect.bottom - shift).coerceIn(0f, maxH)
                            if (bottom > top) {
                                add(rect.copy(top = top, bottom = bottom))
                            }
                        }
                    }
                    KeyboardTriggerBehavior.NARROW -> {
                        val adjusted = KeyboardTriggerBoundsAdjuster.adjustRect(
                            rect = Rect(
                                rect.left.roundToInt(),
                                rect.top.roundToInt(),
                                rect.right.roundToInt(),
                                rect.bottom.roundToInt(),
                            ),
                            behavior = behavior,
                            imeTop = imeTop,
                            density = density,
                            narrowScale = narrowScale,
                            narrowFromRightEdge = side == PanelSide.RIGHT,
                        )
                        if (adjusted.width() > 0 && adjusted.height() > 0) {
                            add(
                                rect.copy(
                                    left = adjusted.left.toFloat(),
                                    top = adjusted.top.toFloat(),
                                    right = adjusted.right.toFloat(),
                                    bottom = adjusted.bottom.toFloat(),
                                ),
                            )
                        }
                    }
                    KeyboardTriggerBehavior.DISABLE,
                    KeyboardTriggerBehavior.OVERLAY,
                    -> add(rect)
                }
            }
        }
    }

    internal fun resolveDockTakeoverRect(
        dockHitBox: DockTakeoverHitBox?,
        groups: Int,
        screenW: Int,
        screenH: Int,
    ): TakeoverRect? {
        val box = dockHitBox ?: return null
        val requiredGroup = when (box.edge) {
            DockEdge.LEFT, DockEdge.RIGHT -> ModuleHookBridgeContract.GROUP_SIDES
            DockEdge.BOTTOM -> ModuleHookBridgeContract.GROUP_BOTTOM
            DockEdge.TOP -> ModuleHookBridgeContract.GROUP_TOP
        }
        if ((groups and requiredGroup) == 0) return null
        val left = box.left.coerceIn(0, screenW).toFloat()
        val top = box.top.coerceIn(0, screenH).toFloat()
        val right = box.right.coerceIn(0, screenW).toFloat()
        val bottom = box.bottom.coerceIn(0, screenH).toFloat()
        if (right <= left || bottom <= top) return null
        return TakeoverRect(
            sideId = ModuleHookBridgeContract.TARGET_DOCK,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
        )
    }

    internal fun encodeRectsToGates(
        rects: List<TakeoverRect>,
        screenW: Int,
        screenH: Int,
        panelRangeX: Int,
        panelRangeY: Int,
        rotation: Int,
    ): IntArray {
        if (rects.isEmpty() || screenW <= 0 || screenH <= 0) return IntArray(0)
        val rotW = if ((rotation and 1) == 1) panelRangeY else panelRangeX
        val rotH = if ((rotation and 1) == 1) panelRangeX else panelRangeY
        val out = ArrayList<Int>(rects.size * 6)
        for (rect in rects) {
            if (rect.isEmpty) continue
            val left = floor(rect.left * rotW / screenW.toFloat()).toInt().coerceIn(0, rotW)
            val top = floor(rect.top * rotH / screenH.toFloat()).toInt().coerceIn(0, rotH)
            val right = ceil(rect.right * rotW / screenW.toFloat()).toInt().coerceIn(0, rotW)
            val bottom = ceil(rect.bottom * rotH / screenH.toFloat()).toInt().coerceIn(0, rotH)
            if (left >= right || top >= bottom) continue
            val flags = TouchTakeoverNative.GATE_FLAG_DIRECT_CAPTURE or
                ((rect.sideId and 0xFF) shl TouchTakeoverNative.GATE_TARGET_SHIFT)
            out.add(left)
            out.add(top)
            out.add(right)
            out.add(bottom)
            out.add(flags)
            out.add(1) // 首期四边触钮：单指直接接管
            if (out.size >= 512 * 6) break
        }
        return out.toIntArray()
    }
}
