package com.slideindex.app.touchtakeover.client

import android.content.Context
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.touchtakeover.service.TouchTakeoverNative
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import com.slideindex.app.xposed.bridge.ModuleHookConfigWriter
import com.slideindex.app.xposed.takeover.TakeoverGeometry
import com.slideindex.app.xposed.takeover.TakeoverRect
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 把 XGesture 四边触钮（首期只覆盖左/右/上/下触钮）的屏幕像素热区，
 * 换算为原生层所需的「旋转后面板坐标」6-int gate 数组。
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
            // 首期只覆盖四边触钮，不包含边角轮盘与悬浮球扩展矩形
            extraRects = emptyList(),
        )
        val rects = if (groups == 0) {
            emptyList()
        } else {
            TakeoverGeometry.rectsForGroups(snapshot, screenW, screenH).filter { rect ->
                rect.sideId == ModuleHookBridgeContract.SIDE_LEFT ||
                    rect.sideId == ModuleHookBridgeContract.SIDE_RIGHT ||
                    rect.sideId == ModuleHookBridgeContract.SIDE_TOP ||
                    rect.sideId == ModuleHookBridgeContract.SIDE_BOTTOM
            }
        }

        val dm = context.resources.displayMetrics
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
