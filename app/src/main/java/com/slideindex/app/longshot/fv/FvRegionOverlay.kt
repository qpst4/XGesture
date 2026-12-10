package com.slideindex.app.longshot.fv

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.abs

/**
 * What the user chose in the selection overlay before a capture starts.
 */
internal data class FvCaptureConfig(
    val region: FvRegion,
    val vertical: Boolean,
    val shape: FvShape,
    val mode: FvLongShotMode,
    val highRes: Boolean = true,
)

/**
 * FV's capture-region selector: a full-screen dimmed overlay with a draggable rectangle
 * (four corners, four edges and the body) and a toolbar holding direction, shape, mode,
 * start and cancel.
 *
 * This is the closest Compose equivalent of FV's `MultiCapturePanel` adjust state: the
 * rectangle is FV's `N`, the handles follow FV's 25dp minimum size and screen clamps, and
 * the toolbar carries the same choices. The dim and frame colours are FV's
 * (`#A5000000` outside, white frame).
 */
internal object FvRegionOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var host: OverlayComposeDialogHost? = null

    fun show(
        context: Context,
        initial: FvRegion,
        bounds: FvRegion,
        onResult: (FvCaptureConfig?) -> Unit,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, initial, bounds, onResult) }
            return
        }
        dismiss()
        val overlayHost = OverlayComposeDialogHost(context, fullScreen = true)
        host = overlayHost
        var finished = false
        fun finish(config: FvCaptureConfig?) {
            if (finished) return
            finished = true
            dismiss()
            onResult(config)
        }
        overlayHost.show(onBackPressed = {
            finish(null)
            true
        }) {
            OverlayAwareModuleTheme {
                FvRegionSelector(
                    initial = initial,
                    bounds = bounds,
                    onStart = { finish(it) },
                    onCancel = { finish(null) },
                )
            }
        }
    }

    fun dismiss() {
        runCatching { host?.dismiss() }
        host = null
    }

    private enum class DragEdge { NONE, MOVE, LEFT, RIGHT, TOP, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    @Composable
    private fun FvRegionSelector(
        initial: FvRegion,
        bounds: FvRegion,
        onStart: (FvCaptureConfig) -> Unit,
        onCancel: () -> Unit,
    ) {
        val density = LocalDensity.current
        val minSize = with(density) { FvRegion.MIN_SIZE_DP.dp.roundToPx() }
        val handleTouch = with(density) { 48.dp.toPx() }

        var region by remember { mutableStateOf(initial) }
        var vertical by remember { mutableStateOf(true) }
        var shape by remember { mutableStateOf(FvShape.RECT) }
        var mode by remember { mutableStateOf(FvLongShotMode.MANUAL) }
        var drag by remember { mutableStateOf(DragEdge.NONE) }

        fun hitTest(point: Offset, shapeMode: Boolean): DragEdge {
            val left = region.left.toFloat()
            val top = region.top.toFloat()
            val right = region.right.toFloat()
            val bottom = region.bottom.toFloat()
            val nearLeft = abs(point.x - left) <= handleTouch
            val nearRight = abs(point.x - right) <= handleTouch
            val nearTop = abs(point.y - top) <= handleTouch
            val nearBottom = abs(point.y - bottom) <= handleTouch
            val insideX = point.x >= left - handleTouch && point.x <= right + handleTouch
            val insideY = point.y >= top - handleTouch && point.y <= bottom + handleTouch
            if (!insideX || !insideY) return DragEdge.NONE
            if (shapeMode) {
                // FV hides the four corner handles for shapes and keeps the edge bars: an edge
                // stretches one axis (a circle becomes an ellipse), the body moves it.
                return when {
                    nearTop -> DragEdge.TOP
                    nearBottom -> DragEdge.BOTTOM
                    nearLeft -> DragEdge.LEFT
                    nearRight -> DragEdge.RIGHT
                    point.x in left..right && point.y in top..bottom -> DragEdge.MOVE
                    else -> DragEdge.NONE
                }
            }
            return when {
                nearTop && nearLeft -> DragEdge.TOP_LEFT
                nearTop && nearRight -> DragEdge.TOP_RIGHT
                nearBottom && nearLeft -> DragEdge.BOTTOM_LEFT
                nearBottom && nearRight -> DragEdge.BOTTOM_RIGHT
                nearTop -> DragEdge.TOP
                nearBottom -> DragEdge.BOTTOM
                nearLeft -> DragEdge.LEFT
                nearRight -> DragEdge.RIGHT
                point.x in left..right && point.y in top..bottom -> DragEdge.MOVE
                else -> DragEdge.NONE
            }
        }

        fun applyDrag(point: Offset, previous: Offset) {
            val x = point.x.toInt()
            val y = point.y.toInt()
            region = when (drag) {
                DragEdge.NONE -> region
                DragEdge.MOVE -> region.moveBy(
                    (point.x - previous.x).toInt(),
                    (point.y - previous.y).toInt(),
                    bounds,
                )
                DragEdge.LEFT -> region.dragLeft(x, minSize, bounds)
                DragEdge.RIGHT -> region.dragRight(x, minSize, bounds)
                DragEdge.TOP -> region.dragTop(y, minSize, bounds)
                DragEdge.BOTTOM -> region.dragBottom(y, minSize, bounds)
                DragEdge.TOP_LEFT -> region.dragLeft(x, minSize, bounds).dragTop(y, minSize, bounds)
                DragEdge.TOP_RIGHT -> region.dragRight(x, minSize, bounds).dragTop(y, minSize, bounds)
                DragEdge.BOTTOM_LEFT -> region.dragLeft(x, minSize, bounds).dragBottom(y, minSize, bounds)
                DragEdge.BOTTOM_RIGHT -> region.dragRight(x, minSize, bounds).dragBottom(y, minSize, bounds)
            }
        }

        var lastPoint by remember { mutableStateOf(Offset.Zero) }

        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bounds, minSize, shape) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                lastPoint = offset
                                // FV keeps the edge handles in shape mode (a shape can be
                                // stretched or moved); only the corner handles are hidden.
                                drag = hitTest(offset, shapeMode = shape != FvShape.RECT)
                            },
                            onDragEnd = { drag = DragEdge.NONE },
                            onDragCancel = { drag = DragEdge.NONE },
                        ) { change, _ ->
                            change.consume()
                            applyDrag(change.position, lastPoint)
                            lastPoint = change.position
                        }
                    },
            ) {
                val left = region.left.toFloat()
                val top = region.top.toFloat()
                val right = region.right.toFloat()
                val bottom = region.bottom.toFloat()
                val dim = Color(0xA5000000)
                if (shape != FvShape.RECT) {
                    // Show the shape itself, stretched to the current region: FV's selector
                    // draws the transformed clip path, not a box.
                    val shapePath = shape
                        .fittedPath(region, bounds.width, bounds.height)
                        ?.asComposePath()
                    if (shapePath != null) {
                        clipPath(shapePath, ClipOp.Difference) {
                            drawRect(dim, Offset.Zero, size)
                        }
                        drawPath(
                            path = shapePath,
                            color = Color.White,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                    // FV keeps the four edge bars in shape mode (only the corner handles are
                    // hidden); without them the shape could be dragged but not seen to be
                    // adjustable.
                    val barLong = 40.dp.toPx()
                    val barThick = 6.dp.toPx()
                    drawRect(Color.White, Offset((left + right) / 2f - barLong / 2f, top - barThick / 2f), Size(barLong, barThick))
                    drawRect(Color.White, Offset((left + right) / 2f - barLong / 2f, bottom - barThick / 2f), Size(barLong, barThick))
                    drawRect(Color.White, Offset(left - barThick / 2f, (top + bottom) / 2f - barLong / 2f), Size(barThick, barLong))
                    drawRect(Color.White, Offset(right - barThick / 2f, (top + bottom) / 2f - barLong / 2f), Size(barThick, barLong))
                } else {
                    // Outside dim, four rectangles as in FV's onDraw.
                    drawRect(dim, Offset(0f, 0f), Size(size.width, top))
                    drawRect(dim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                    drawRect(dim, Offset(0f, top), Size(left, bottom - top))
                    drawRect(dim, Offset(right, top), Size(size.width - right, bottom - top))
                    // Frame.
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(left, top),
                        size = Size(right - left, bottom - top),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    // Corner handles.
                    val corner = 18.dp.toPx()
                    val cornerColor = Color.White
                    listOf(
                        Offset(left, top), Offset(right, top),
                        Offset(left, bottom), Offset(right, bottom),
                    ).forEach { cornerPoint ->
                        drawRect(
                            color = cornerColor,
                            topLeft = Offset(cornerPoint.x - corner / 2f, cornerPoint.y - corner / 2f),
                            size = Size(corner, corner),
                        )
                    }
                    // Edge handles.
                    val barLong = 40.dp.toPx()
                    val barThick = 6.dp.toPx()
                    drawRect(cornerColor, Offset((left + right) / 2f - barLong / 2f, top - barThick / 2f), Size(barLong, barThick))
                    drawRect(cornerColor, Offset((left + right) / 2f - barLong / 2f, bottom - barThick / 2f), Size(barLong, barThick))
                    drawRect(cornerColor, Offset(left - barThick / 2f, (top + bottom) / 2f - barLong / 2f), Size(barThick, barLong))
                    drawRect(cornerColor, Offset(right - barThick / 2f, (top + bottom) / 2f - barLong / 2f), Size(barThick, barLong))
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 24.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(28.dp))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = { vertical = !vertical },
                ) {
                    Text(
                        text = stringResource(
                            if (vertical) R.string.fv_longshot_vertical else R.string.fv_longshot_horizontal,
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val next = shape.next()
                        shape = next
                        // FV makes the capture region the shape's bounding box, which is why
                        // its circles touch each other once the pages are stacked.
                        region = next.regionFor(bounds) ?: region
                    },
                ) {
                    Text(text = shape.label(), color = Color.White, textAlign = TextAlign.Center)
                }
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = { mode = mode.next() },
                ) {
                    Text(
                        text = stringResource(
                            when (mode) {
                                FvLongShotMode.MANUAL -> R.string.fv_longshot_mode_manual
                                FvLongShotMode.SEMI_AUTO -> R.string.fv_longshot_mode_semi
                                FvLongShotMode.FULL_AUTO -> R.string.fv_longshot_mode_full
                            },
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onStart(
                            FvCaptureConfig(
                                region = region,
                                vertical = vertical,
                                shape = shape,
                                mode = mode,
                            ),
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.fv_longshot_start),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = onCancel,
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    /** A short, language-neutral glyph for each shape. */
    private fun FvShape.label(): String = when (this) {
        FvShape.RECT -> "▭"
        FvShape.CIRCLE -> "○"
        FvShape.TRIANGLE -> "△"
        FvShape.HEART -> "♥"
        FvShape.STAR -> "★"
    }

    private fun FvLongShotMode.next(): FvLongShotMode = when (this) {
        FvLongShotMode.MANUAL -> FvLongShotMode.SEMI_AUTO
        FvLongShotMode.SEMI_AUTO -> FvLongShotMode.FULL_AUTO
        FvLongShotMode.FULL_AUTO -> FvLongShotMode.MANUAL
    }

    /**
     * The region this shape is captured with: the shape's bounding box inside the screen.
     * A rectangle keeps the usual full-width region.
     */
    private fun FvShape.regionFor(bounds: FvRegion): FvRegion? {
        if (this == FvShape.RECT) {
            return FvRegion(bounds.left, bounds.top, bounds.right, bounds.bottom)
        }
        val shapeBounds = screenBounds(bounds.width, bounds.height) ?: return null
        val region = FvRegion(
            left = bounds.left + shapeBounds.left,
            top = bounds.top + shapeBounds.top,
            right = bounds.left + shapeBounds.right,
            bottom = bounds.top + shapeBounds.bottom,
        )
        return region.clampedTo(bounds)
    }
}
