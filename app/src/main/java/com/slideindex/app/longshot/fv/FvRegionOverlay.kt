package com.slideindex.app.longshot.fv

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.setupBackgroundBlur
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.abs
import kotlin.math.roundToInt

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
    private var barHost: OverlayComposeDialogHost? = null
    private var guideHost: OverlayComposeDialogHost? = null
    private var guideRegionState: androidx.compose.runtime.MutableState<FvRegion>? = null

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
        val toolbarHost = OverlayComposeDialogHost(
            context = context,
            fullScreen = false,
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL,
            yOffsetDp = 24,
        )
        host = overlayHost
        barHost = toolbarHost

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val useBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (wm?.isCrossWindowBlurEnabled == true)
        val density = context.resources.displayMetrics.density

        val regionState = mutableStateOf(initial)
        val verticalState = mutableStateOf(true)
        val shapeState = mutableStateOf(FvShape.RECT)
        val modeState = mutableStateOf(FvLongShotMode.MANUAL)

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
                    region = regionState.value,
                    shape = shapeState.value,
                    bounds = bounds,
                    onRegionChange = { regionState.value = it },
                )
            }
        }
        toolbarHost.show(onBackPressed = {
            finish(null)
            true
        }) {
            OverlayAwareModuleTheme {
                FvRegionToolbar(
                    vertical = verticalState.value,
                    shape = shapeState.value,
                    mode = modeState.value,
                    hasBlurBackdrop = useBlur,
                    onToggleVertical = { verticalState.value = !verticalState.value },
                    onCycleShape = {
                        val next = shapeState.value.next()
                        shapeState.value = next
                        regionState.value = next.regionFor(bounds) ?: regionState.value
                    },
                    onCycleMode = { modeState.value = modeState.value.next() },
                    onStart = {
                        finish(
                            FvCaptureConfig(
                                region = regionState.value,
                                vertical = verticalState.value,
                                shape = shapeState.value,
                                mode = modeState.value,
                            ),
                        )
                    },
                    onCancel = { finish(null) },
                )
            }
        }
        if (useBlur) {
            toolbarHost.rootView?.let { root ->
                setupBackgroundBlur(
                    view = root,
                    cornerRadiusPx = 28f * density,
                    blurRadiusPx = (22f * density).roundToInt(),
                    tintColor = 0x881C2029.toInt(),
                )
            }
        }
    }

    fun dismiss() {
        runCatching { barHost?.dismiss() }
        barHost = null
        runCatching { host?.dismiss() }
        host = null
    }

    /**
     * 采集期间显示只读、触摸穿透的选区/形状轮廓参考框，便于手动与半自动模式下对齐下一屏内容。
     */
    fun showGuide(
        context: Context,
        region: FvRegion,
        shape: FvShape,
        bounds: FvRegion,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showGuide(context, region, shape, bounds) }
            return
        }
        dismissGuide()
        val overlayHost = OverlayComposeDialogHost(context, fullScreen = true, touchable = false)
        guideHost = overlayHost
        val state = mutableStateOf(region)
        guideRegionState = state
        overlayHost.show(onBackPressed = null) {
            OverlayAwareModuleTheme {
                FvRegionGuide(region = state.value, shape = shape, bounds = bounds)
            }
        }
    }

    /** 采集态拖动小把手后更新只读轮廓（主窗口仍保持触摸穿透）。 */
    fun updateGuideRegion(region: FvRegion) {
        guideRegionState?.value = region
    }

    fun hideGuideForCapture() {
        runCatching { guideHost?.setContentAlpha(0f) }
        FvCaptureHandlesOverlay.setContentAlpha(0f)
    }

    fun showGuideAfterCapture() {
        runCatching { guideHost?.setContentAlpha(1f) }
        FvCaptureHandlesOverlay.setContentAlpha(1f)
    }

    fun dismissGuide() {
        runCatching { guideHost?.dismiss() }
        guideHost = null
        guideRegionState = null
        FvCaptureHandlesOverlay.dismiss()
    }

    @Composable
    private fun FvRegionGuide(
        region: FvRegion,
        shape: FvShape,
        bounds: FvRegion,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val left = region.left.toFloat()
            val top = region.top.toFloat()
            val right = region.right.toFloat()
            val bottom = region.bottom.toFloat()
            val outerStroke = Stroke(width = 3.dp.toPx())
            val innerStroke = Stroke(
                width = 1.8.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(12.dp.toPx(), 6.dp.toPx()),
                    0f,
                ),
            )
            if (shape != FvShape.RECT) {
                val shapePath = shape.fittedPath(region, bounds.width, bounds.height)?.asComposePath()
                if (shapePath != null) {
                    drawPath(path = shapePath, color = Color(0x88000000), style = outerStroke)
                    drawPath(path = shapePath, color = Color(0xE6FFFFFF), style = innerStroke)
                }
            } else {
                val rectSize = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f))
                val topLeft = Offset(left, top)
                drawRect(color = Color(0x88000000), topLeft = topLeft, size = rectSize, style = outerStroke)
                drawRect(color = Color(0xE6FFFFFF), topLeft = topLeft, size = rectSize, style = innerStroke)
            }
        }
    }

    private enum class DragEdge { NONE, MOVE, LEFT, RIGHT, TOP, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    @Composable
    private fun FvRegionSelector(
        region: FvRegion,
        shape: FvShape,
        bounds: FvRegion,
        onRegionChange: (FvRegion) -> Unit,
    ) {
        val density = LocalDensity.current
        val minSize = with(density) { FvRegion.MIN_SIZE_DP.dp.roundToPx() }
        val handleTouch = with(density) { 48.dp.toPx() }
        val latestRegion by rememberUpdatedState(region)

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
            val cur = latestRegion
            val updated = when (drag) {
                DragEdge.NONE -> cur
                DragEdge.MOVE -> cur.moveBy(
                    (point.x - previous.x).toInt(),
                    (point.y - previous.y).toInt(),
                    bounds,
                )
                DragEdge.LEFT -> cur.dragLeft(x, minSize, bounds)
                DragEdge.RIGHT -> cur.dragRight(x, minSize, bounds)
                DragEdge.TOP -> cur.dragTop(y, minSize, bounds)
                DragEdge.BOTTOM -> cur.dragBottom(y, minSize, bounds)
                DragEdge.TOP_LEFT -> cur.dragLeft(x, minSize, bounds).dragTop(y, minSize, bounds)
                DragEdge.TOP_RIGHT -> cur.dragRight(x, minSize, bounds).dragTop(y, minSize, bounds)
                DragEdge.BOTTOM_LEFT -> cur.dragLeft(x, minSize, bounds).dragBottom(y, minSize, bounds)
                DragEdge.BOTTOM_RIGHT -> cur.dragRight(x, minSize, bounds).dragBottom(y, minSize, bounds)
            }
            onRegionChange(updated)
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
        }
    }

    @Composable
    private fun FvRegionToolbar(
        vertical: Boolean,
        shape: FvShape,
        mode: FvLongShotMode,
        hasBlurBackdrop: Boolean,
        onToggleVertical: () -> Unit,
        onCycleShape: () -> Unit,
        onCycleMode: () -> Unit,
        onStart: () -> Unit,
        onCancel: () -> Unit,
    ) {
        val pillShape = RoundedCornerShape(28.dp)
        Row(
            modifier = Modifier
                .clip(pillShape)
                .background(if (hasBlurBackdrop) Color.Transparent else Color(0xB81E222B))
                .border(1.dp, Color.White.copy(alpha = 0.24f), pillShape)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionBarIconOption(
                icon = if (vertical) Icons.Filled.SwapVert else Icons.Filled.SwapHoriz,
                label = stringResource(
                    if (vertical) R.string.fv_longshot_vertical else R.string.fv_longshot_horizontal,
                ),
                onClick = onToggleVertical,
            )
            RegionBarIconOption(
                icon = when (shape) {
                    FvShape.RECT -> Icons.Filled.CropSquare
                    FvShape.CIRCLE -> Icons.Filled.RadioButtonUnchecked
                    FvShape.TRIANGLE -> Icons.Filled.ChangeHistory
                    FvShape.HEART -> Icons.Filled.FavoriteBorder
                    FvShape.STAR -> Icons.Filled.StarBorder
                },
                label = stringResource(shape.shortNameRes()),
                onClick = onCycleShape,
            )
            RegionBarIconOption(
                icon = when (mode) {
                    FvLongShotMode.MANUAL -> Icons.Filled.TouchApp
                    FvLongShotMode.SEMI_AUTO -> Icons.Filled.Tune
                    FvLongShotMode.FULL_AUTO -> Icons.Filled.Autorenew
                },
                label = stringResource(
                    when (mode) {
                        FvLongShotMode.MANUAL -> R.string.fv_longshot_mode_manual
                        FvLongShotMode.SEMI_AUTO -> R.string.fv_longshot_mode_semi
                        FvLongShotMode.FULL_AUTO -> R.string.fv_longshot_mode_full
                    },
                ),
                onClick = onCycleMode,
            )
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E78FF))
                    .clickable(onClick = onStart),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.fv_longshot_start),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cancel),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    @Composable
    private fun RegionBarIconOption(
        icon: ImageVector,
        label: String,
        onClick: () -> Unit,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
    }

    @androidx.annotation.StringRes
    private fun FvShape.shortNameRes(): Int = when (this) {
        FvShape.RECT -> R.string.fv_shape_rect
        FvShape.CIRCLE -> R.string.fv_shape_circle
        FvShape.TRIANGLE -> R.string.fv_shape_triangle
        FvShape.HEART -> R.string.fv_shape_heart
        FvShape.STAR -> R.string.fv_shape_star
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
