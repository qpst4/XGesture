package com.slideindex.app.longshot.fv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.OverlayComposeDialogHost
import kotlin.math.roundToInt

/**
 * FV 采集态的两条「只调整与滚动方向垂直的边界」小把手。
 *
 * 采集时主轮廓窗口必须触摸穿透，不能把整张 guide 改成可触摸；因此每个把手是独立的
 * 44dp 小窗，只接收自己这一小块内的触摸（不抢焦点）。窗口从边界往选区内部摆：
 * 上/下把手横向条形，左/右把手纵向条形；位置变化只更新 WindowManager layout params，
 * 不重建窗口。竖向模式只保留 TOP/BOTTOM，横向只保留 LEFT/RIGHT。
 */
internal object FvCaptureHandlesOverlay {

    private enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

    private data class HandleWindow(
        val edge: Edge,
        val host: OverlayComposeDialogHost,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windows: List<HandleWindow> = emptyList()
    private var currentRegion: FvRegion? = null
    private var currentBounds: FvRegion? = null
    private var density: Float = 1f
    private var onRegionChange: ((FvRegion) -> Unit)? = null

    fun show(
        context: Context,
        region: FvRegion,
        vertical: Boolean,
        bounds: FvRegion,
        onRegionChange: (FvRegion) -> Unit,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, region, vertical, bounds, onRegionChange) }
            return
        }
        dismiss()
        currentRegion = region
        currentBounds = bounds
        density = context.resources.displayMetrics.density
        this.onRegionChange = onRegionChange
        val sizePx = handleSizePx()
        val edges = if (vertical) listOf(Edge.TOP, Edge.BOTTOM) else listOf(Edge.LEFT, Edge.RIGHT)
        windows = edges.map { edge ->
            val (x, y) = positionFor(edge, region, sizePx)
            val host = OverlayComposeDialogHost(
                context = context,
                fullScreen = false,
                gravity = Gravity.TOP or Gravity.START,
                touchable = true,
                focusable = false,
                initialXOffsetPx = x,
                initialYOffsetPx = y,
            )
            host.show { CaptureHandle(edge, sizePx) { dx, dy -> dragBy(edge, dx, dy) } }
            HandleWindow(edge, host)
        }
    }

    fun setContentAlpha(alpha: Float) {
        windows.forEach { runCatching { it.host.setContentAlpha(alpha) } }
    }

    fun dismiss() {
        windows.forEach { runCatching { it.host.dismiss() } }
        windows = emptyList()
        currentRegion = null
        currentBounds = null
        onRegionChange = null
    }

    private fun handleSizePx(): Int = (44f * density).roundToInt()

    private fun positionFor(edge: Edge, region: FvRegion, sizePx: Int): Pair<Int, Int> =
        when (edge) {
            Edge.TOP -> (region.left + region.right) / 2 - sizePx / 2 to region.top
            Edge.BOTTOM -> (region.left + region.right) / 2 - sizePx / 2 to
                (region.bottom - sizePx).coerceAtLeast(0)
            Edge.LEFT -> region.left to (region.top + region.bottom) / 2 - sizePx / 2
            Edge.RIGHT -> (region.right - sizePx).coerceAtLeast(0) to
                (region.top + region.bottom) / 2 - sizePx / 2
        }

    private fun dragBy(edge: Edge, dx: Float, dy: Float) {
        val region = currentRegion ?: return
        val bounds = currentBounds ?: return
        val minSize = (FvRegion.MIN_SIZE_DP * density).roundToInt().coerceAtLeast(1)
        val next = when (edge) {
            Edge.TOP -> region.dragTop(region.top + dy.roundToInt(), minSize, bounds)
            Edge.BOTTOM -> region.dragBottom(region.bottom + dy.roundToInt(), minSize, bounds)
            Edge.LEFT -> region.dragLeft(region.left + dx.roundToInt(), minSize, bounds)
            Edge.RIGHT -> region.dragRight(region.right + dx.roundToInt(), minSize, bounds)
        }
        if (next == region) return
        currentRegion = next
        val sizePx = handleSizePx()
        windows.forEach { window ->
            val (x, y) = positionFor(window.edge, next, sizePx)
            window.host.setWindowPosition(x, y)
        }
        onRegionChange?.invoke(next)
    }

    @Composable
    private fun CaptureHandle(
        edge: Edge,
        sizePx: Int,
        onDrag: (Float, Float) -> Unit,
    ) {
        val sizeDp = with(LocalDensity.current) { sizePx.toDp() }
        Box(
            modifier = Modifier
                .size(sizeDp)
                .pointerInput(edge) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val thick = 6.dp.toPx()
                val long = 28.dp.toPx()
                val inset = 5.dp.toPx()
                val color = Color(0xE6FFFFFF)
                val (x, y, w, h) = when (edge) {
                    Edge.TOP -> listOf(
                        (this.size.width - long) / 2f, inset, long, thick,
                    )
                    Edge.BOTTOM -> listOf(
                        (this.size.width - long) / 2f, this.size.height - inset - thick, long, thick,
                    )
                    Edge.LEFT -> listOf(
                        inset, (this.size.height - long) / 2f, thick, long,
                    )
                    Edge.RIGHT -> listOf(
                        this.size.width - inset - thick, (this.size.height - long) / 2f, thick, long,
                    )
                }
                drawRoundRect(
                    color = Color(0x80000000),
                    topLeft = Offset(x + 1f, y + 1f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(thick / 2f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(thick / 2f),
                )
            }
        }
    }
}
