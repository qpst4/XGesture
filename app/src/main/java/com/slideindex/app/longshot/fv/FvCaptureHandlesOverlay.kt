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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.OverlayComposeDialogHost
import kotlin.math.roundToInt

/**
 * FV 采集态的两条「只调整与滚动方向垂直的边界」内伸圆形箭头把手。
 *
 * 采集时主轮廓窗口必须触摸穿透，不能把整张 guide 改成可触摸；因此每个把手是独立的
 * 48dp 小窗，整体向选区内部缩进（避免贴在物理屏幕边缘误触系统手势），可视化主体为
 * 明确的圆形方向箭头按钮。位置变化只更新 WindowManager layout params，不重建窗口。
 * 竖向模式只保留 TOP/BOTTOM，横向只保留 LEFT/RIGHT。
 */
internal object FvCaptureHandlesOverlay {

    private enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

    private data class HandleWindow(
        val edge: Edge,
        val host: OverlayComposeDialogHost,
    )

    private const val HANDLE_SIZE_DP = 48f
    private const val INWARD_OFFSET_DP = 18f
    private const val DEFAULT_BOTTOM_TOOLBAR_CLEARANCE_DP = 96f

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windows: List<HandleWindow> = emptyList()
    private var currentRegion: FvRegion? = null
    private var currentBounds: FvRegion? = null
    private var bottomToolbarClearancePx: Int = 0
    private var density: Float = 1f
    private var onRegionChange: ((FvRegion) -> Unit)? = null

    fun show(
        context: Context,
        region: FvRegion,
        vertical: Boolean,
        bounds: FvRegion,
        bottomToolbarClearancePx: Int = 0,
        onRegionChange: (FvRegion) -> Unit,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                show(context, region, vertical, bounds, bottomToolbarClearancePx, onRegionChange)
            }
            return
        }
        dismiss()
        currentRegion = region
        currentBounds = bounds
        density = context.resources.displayMetrics.density
        this.bottomToolbarClearancePx = bottomToolbarClearancePx.takeIf { it > 0 }
            ?: (DEFAULT_BOTTOM_TOOLBAR_CLEARANCE_DP * density).roundToInt()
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

    private fun handleSizePx(): Int = (HANDLE_SIZE_DP * density).roundToInt()

    private fun positionFor(edge: Edge, region: FvRegion, sizePx: Int): Pair<Int, Int> {
        val desiredInset = (INWARD_OFFSET_DP * density).roundToInt()
        val maxVerticalInset = ((region.bottom - region.top - sizePx * 2) / 2).coerceAtLeast(0)
        val maxHorizontalInset = ((region.right - region.left - sizePx * 2) / 2).coerceAtLeast(0)
        val vInset = desiredInset.coerceAtMost(maxVerticalInset)
        val hInset = desiredInset.coerceAtMost(maxHorizontalInset)
        val maxBottomY = currentBounds?.let { b ->
            (b.bottom - bottomToolbarClearancePx - sizePx).coerceAtLeast(region.top)
        }
        return when (edge) {
            Edge.TOP -> (region.left + region.right) / 2 - sizePx / 2 to region.top + vInset
            Edge.BOTTOM -> {
                val rawY = (region.bottom - sizePx - vInset).coerceAtLeast(region.top)
                val safeY = maxBottomY?.let { rawY.coerceAtMost(it) } ?: rawY
                (region.left + region.right) / 2 - sizePx / 2 to safeY
            }
            Edge.LEFT -> region.left + hInset to (region.top + region.bottom) / 2 - sizePx / 2
            Edge.RIGHT -> (region.right - sizePx - hInset).coerceAtLeast(region.left) to
                (region.top + region.bottom) / 2 - sizePx / 2
        }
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
                val radius = 17.dp.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val center = Offset(cx, cy)

                // 外圈暗阴影保证在浅色/白色内容上清晰可见
                drawCircle(color = Color(0x40000000), radius = radius + 2.dp.toPx(), center = center)
                // 主圆形按钮底色（高亮白）与细描边
                drawCircle(color = Color(0xF5FFFFFF), radius = radius, center = center)
                drawCircle(
                    color = Color(0xFF1A73E8),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )

                // 双向箭头指示当前把手的可拖动轴
                val arrowLen = 6.dp.toPx()
                val wing = 4.dp.toPx()
                val arrowStroke = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                val arrowColor = Color(0xFF1A73E8)
                val path = Path().apply {
                    when (edge) {
                        Edge.TOP, Edge.BOTTOM -> {
                            moveTo(cx - wing, cy - arrowLen + wing)
                            lineTo(cx, cy - arrowLen)
                            lineTo(cx + wing, cy - arrowLen + wing)
                            moveTo(cx, cy - arrowLen)
                            lineTo(cx, cy + arrowLen)
                            moveTo(cx - wing, cy + arrowLen - wing)
                            lineTo(cx, cy + arrowLen)
                            lineTo(cx + wing, cy + arrowLen - wing)
                        }
                        Edge.LEFT, Edge.RIGHT -> {
                            moveTo(cx - arrowLen + wing, cy - wing)
                            lineTo(cx - arrowLen, cy)
                            lineTo(cx - arrowLen + wing, cy + wing)
                            moveTo(cx - arrowLen, cy)
                            lineTo(cx + arrowLen, cy)
                            moveTo(cx + arrowLen - wing, cy - wing)
                            lineTo(cx + arrowLen, cy)
                            lineTo(cx + arrowLen - wing, cy + wing)
                        }
                    }
                }
                drawPath(path = path, color = arrowColor, style = arrowStroke)
            }
        }
    }
}
