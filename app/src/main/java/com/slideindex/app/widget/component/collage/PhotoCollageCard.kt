package com.slideindex.app.widget.component.collage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.media.ExifInterface
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.WidgetScrollProbe
import com.slideindex.app.widget.component.componentFloatCardShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** 已选的一张图（path 稳定，作为拖拽排序/删除的 key；orig 尺寸用于"原始"缩放比例）。 */
private data class CollageImage(
    val path: String,
    val bitmap: Bitmap,
    val origWidth: Int,
    val origHeight: Int,
) {
    val aspect: Float
        get() = if (origWidth > 0 && origHeight > 0) origWidth.toFloat() / origHeight else 1f
}

/** 预览内存图上限：足够覆盖 1080px 级预览，又不会为每张图常驻解码后的整张原图。 */
private const val COLLAGE_PREVIEW_DECODE_MAX_SIDE = 0

/** 最终导出时重新从文件解码的源图上限；与导出成品单边上限保持一致。 */
private const val COLLAGE_EXPORT_DECODE_MAX_SIDE = 0

/** 拼图工具的两种模式：布局（固定画布 + 排版结构）/ 拼接（原比例顺次拼接）。 */
private enum class CollageMode { LAYOUT, STITCH }

/** 预览内容空间里的一个格子（单位：dp，内容宽 = 视口宽）。 */
private data class PreviewCell(
    val index: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/** 预览内容（宽高与格子，均已按视口宽换算）。 */
private data class PreviewContent(
    val width: Float,
    val height: Float,
    val cells: List<PreviewCell>,
)

/**
 * 预览视口状态：缩放 / 平移 + 命中测试（供拖动排序与手势共用）。
 * 内容宽固定 = 视口宽，缩放围绕捏合中心进行。
 */
private class PreviewViewport {
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)

    /** 当前视图按钮高亮：1 = 全宽，2 = 全高，null = 手动缩放/平移后不高亮。 */
    var fitHighlight by mutableStateOf<Int?>(null)

    /** 视口尺寸（px）。不参与渲染，用普通变量避免组合期写状态。 */
    var viewportPx: IntOffset = IntOffset.Zero

    /** 内容尺寸（dp）。 */
    var contentDp: Offset = Offset.Zero

    var cells: List<PreviewCell> = emptyList()

    fun basePx(density: Float): Offset {
        val cw = contentDp.x * density * zoom
        val ch = contentDp.y * density * zoom
        return Offset(
            (viewportPx.x - cw) / 2f + pan.x,
            (viewportPx.y - ch) / 2f + pan.y,
        )
    }

    /** 视口本地 px → 内容 dp 坐标。 */
    fun contentPoint(viewportPoint: Offset, density: Float): Offset {
        val base = basePx(density)
        return Offset(
            (viewportPoint.x - base.x) / (zoom * density),
            (viewportPoint.y - base.y) / (zoom * density),
        )
    }

    /** 视口本地 px → 命中的图片下标（不在格子内返回 null）。 */
    fun hitTest(viewportPoint: Offset, density: Float): Int? {
        val p = contentPoint(viewportPoint, density)
        val cell = cells.firstOrNull {
            p.x >= it.left && p.x <= it.left + it.width && p.y >= it.top && p.y <= it.top + it.height
        }
        return cell?.index
    }

    /** 捏合缩放 + 平移：保持捏合中心下的内容点不动。 */
    fun applyTransform(centroid: Offset, panDelta: Offset, zoomFactor: Float, density: Float) {
        val contentWidthPx = contentDp.x * density
        val contentHeightPx = contentDp.y * density
        val base = basePx(density)
        val contentX = (centroid.x - base.x) / (zoom * density)
        val contentY = (centroid.y - base.y) / (zoom * density)
        fitHighlight = null
        val newZoom = (zoom * zoomFactor).coerceIn(0.2f, 8f)
        val newBaseX = centroid.x - contentX * newZoom * density + panDelta.x
        val newBaseY = centroid.y - contentY * newZoom * density + panDelta.y
        zoom = newZoom
        pan = Offset(
            newBaseX - (viewportPx.x - contentWidthPx * newZoom) / 2f,
            newBaseY - (viewportPx.y - contentHeightPx * newZoom) / 2f,
        )
    }

    fun panBy(delta: Offset) {
        fitHighlight = null
        pan += delta
    }

    /** 全宽：内容宽铺满视口；长图从顶部开始显示。 */
    fun fitWidth(density: Float) {
        zoom = 1f
        val contentHeightPx = contentDp.y * density
        val overflow = contentHeightPx - viewportPx.y
        pan = Offset(0f, if (overflow > 0f) overflow / 2f else 0f)
        fitHighlight = 1
    }

    /** 全高：内容高铺满视口（长图整体缩到视口高度内）。 */
    fun fitHeight(density: Float) {
        val vpHeightDp = if (viewportPx.y > 0 && density > 0f) viewportPx.y / density else 0f
        zoom = if (contentDp.y > 0f && vpHeightDp > 0f) {
            (vpHeightDp / contentDp.y).coerceIn(0.05f, 8f)
        } else {
            1f
        }
        pan = Offset.Zero
        fitHighlight = 2
    }

    fun resetFit(viewportHeightDp: Float) {
        zoom = if (contentDp.y > viewportHeightDp && contentDp.y > 0f) {
            (viewportHeightDp / contentDp.y).coerceIn(0.05f, 1f)
        } else {
            1f
        }
        pan = Offset.Zero
        fitHighlight = null
    }
}

/**
 * 「拼图工具」微件组件：
 *
 * - **拼接**（默认）：图片按原始比例顺次拼接（横排 / 竖排 / 两列 / 三列 / 自动），不裁剪；
 *   支持「原始 / 统一高度（横排）或统一宽度（竖排）」缩放，以及对齐（横排靠上/中/下，竖排靠左/中/右）；
 * - **布局**：画布比例 + 排版结构（等分网格 / 左大右小 / 上大下小 / 纵向等分 / 横向等分），图片居中裁切填满格子；
 * - 两种模式预览都可**长按图片拖动换位**、每张图右上角 × 单独删除；
 * - 预览支持双指缩放、空白处单指平移，顶部下方有「全高 / 全宽」视图按钮；
 * - 选图时先隐藏宿主浮窗（否则浮窗会盖在系统相册选择器上面），结果回来立刻恢复。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoCollageCard(
    modifier: Modifier = Modifier,
    /** 预置图片（例如「钉图拼图」动作从屏幕钉图带进来的图）；只在首次组合时生效。 */
    initialImages: List<Bitmap> = emptyList(),
    isPreview: Boolean = false,
    onHideHostForPicker: () -> Unit = {},
    onShowHostAfterPicker: () -> Unit = {},
) {
    val context = LocalContext.current
    val pinnedMessage = stringResource(R.string.photo_collage_pinned)
    val pinFailedMessage = stringResource(R.string.photo_collage_pin_failed)
    val editFailedMessage = stringResource(R.string.photo_collage_edit_failed)
    val savedMessage = stringResource(R.string.photo_collage_saved)
    val saveFailedMessage = stringResource(R.string.photo_collage_save_failed)
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()

    val images = remember {
        initialImages.mapIndexedNotNull { index, bitmap ->
            if (bitmap.isRecycled) {
                null
            } else {
                CollageImage("pinned_${System.nanoTime()}_$index", bitmap, bitmap.width, bitmap.height)
            }
        }.take(CollageComposer.MAX_CELLS).toMutableStateList()
    }
    var mode by remember { mutableStateOf(CollageMode.STITCH) }
    var layout by remember { mutableStateOf(CollageLayout.GRID_2) }
    var align by remember { mutableStateOf(StitchAlign.CENTER) }
    // 默认「统一宽度/统一高度」：混合分辨率照片在「原始」下会按各自像素尺寸差很多，
    // 竖排长图默认应每张铺满宽度（仍可在「缩放」里切回原始）。
    var scaleMode by remember { mutableStateOf(StitchScale.UNIFORM) }
    var ratio by remember { mutableStateOf(CanvasRatio.SQUARE) }
    var template by remember { mutableStateOf(CollageTemplate.GRID) }
    var gapDp by remember { mutableStateOf(4f) }
    var cornerDp by remember { mutableStateOf(8f) }
    var background by remember { mutableStateOf(AndroidColor.WHITE) }

    val surface = if (isDark) Color(0xFF1C1D22) else Color(0xFFF6F7FB)
    val border = if (isDark) Color(0x22FFFFFF) else Color(0x14000000)
    val primaryText = if (isDark) Color(0xFFF2F3F7) else Color(0xFF16171B)
    val secondaryText = if (isDark) Color(0xFFA8ABB6) else Color(0xFF6B6F7A)
    val cardShape = componentFloatCardShape(18.dp)

    fun addImages() {
        if (isPreview) return
        // 先隐藏宿主浮窗：覆盖层窗口不隐藏会盖在系统相册选择器上面，用户点不到相册里的图。
        onHideHostForPicker()
        com.slideindex.app.service.StashComposerImageTrampolineActivity.launch(context) { picked ->
            // 回调里第一件事：恢复宿主浮窗（用户取消也会回调空列表，同样要恢复）。
            onShowHostAfterPicker()
            if (picked.isEmpty()) return@launch
            val existing = images.map { it.path }.toSet()
            val fresh = picked.filter { it !in existing }
            if (fresh.isEmpty()) return@launch
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    fresh.mapNotNull { path -> decodeForCollage(path, COLLAGE_PREVIEW_DECODE_MAX_SIDE) }
                }
                val room = (CollageComposer.MAX_CELLS - images.size).coerceAtLeast(0)
                images.addAll(decoded.take(room))
            }
        }
    }

    val availableTemplates = CollageComposer.templatesFor(images.size.coerceAtLeast(1))
    if (mode == CollageMode.LAYOUT && template !in availableTemplates) {
        template = availableTemplates.first()
    }

    val ratioScrollState = rememberScrollState()
    val templateScrollState = rememberScrollState()
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var viewportBounds by remember { mutableStateOf<Rect?>(null) }
    var ratioRowBounds by remember { mutableStateOf<Rect?>(null) }
    var templateRowBounds by remember { mutableStateOf<Rect?>(null) }
    var gapSliderBounds by remember { mutableStateOf<Rect?>(null) }
    var cornerSliderBounds by remember { mutableStateOf<Rect?>(null) }

    if (!isPreview) {
        RegisterWidgetScrollProbe(mode) {
            object : WidgetScrollProbe {
                override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                    if (delta == 0f) return false
                    val pt = Offset(x, y)
                    // 仅在有图且命中预览视口时接管拖动/捏合；空预览区与空白背景交还面板滚动/翻页。
                    if (images.isNotEmpty() && viewportBounds?.contains(pt) == true) {
                        return true
                    }
                    if (axis != 0) {
                        if (gapSliderBounds?.contains(pt) == true ||
                            cornerSliderBounds?.contains(pt) == true
                        ) {
                            return true
                        }
                        if (mode == CollageMode.LAYOUT) {
                            if (ratioRowBounds?.contains(pt) == true) {
                                return if (delta < 0f) {
                                    ratioScrollState.canScrollForward
                                } else {
                                    ratioScrollState.canScrollBackward
                                }
                            }
                            if (templateRowBounds?.contains(pt) == true) {
                                return if (delta < 0f) {
                                    templateScrollState.canScrollForward
                                } else {
                                    templateScrollState.canScrollBackward
                                }
                            }
                        }
                    }
                    return false
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { cardCoords = it }
            .clip(cardShape)
            .background(surface)
            .border(1.dp, border, cardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.builtin_component_photo_collage_title),
                color = primaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.photo_collage_count, images.size),
                color = secondaryText,
                fontSize = 11.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            CardIconButton(
                onClick = { addImages() },
                tint = primaryText,
                enabled = !isPreview && images.size < CollageComposer.MAX_CELLS,
            ) { Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp)) }
            if (images.isNotEmpty()) {
                CardIconButton(
                    onClick = { images.clear() },
                    tint = primaryText,
                    enabled = !isPreview,
                ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp)) }
            }
        }

        // 预览区 +（贴着下边缘上方的）布局 | 拼接 切换
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    viewportBounds = cardCoords?.let { localRectInCard(it, coords) }
                }
                .clip(RoundedCornerShape(12.dp))
                .background(Color(background))
                .then(
                    // 透明底：预览区用棋盘格表示透明区域（导出 PNG 保留透明通道）。
                    if ((background ushr 24) == 0) {
                        Modifier.drawBehind {
                            val cell = 14.dp.toPx()
                            val cols = (size.width / cell).toInt() + 1
                            val rows = (size.height / cell).toInt() + 1
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    val light = (r + c) % 2 == 0
                                    drawRect(
                                        color = if (light) Color(0xFFE6E6E6) else Color(0xFFFFFFFF),
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell),
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (images.isEmpty() && !isPreview) Modifier.clickable { addImages() } else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (images.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = secondaryText,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.photo_collage_empty),
                        color = secondaryText,
                        fontSize = 11.sp,
                    )
                }
            } else {
                CollageViewport(
                    images = images,
                    mode = mode,
                    layout = layout,
                    align = align,
                    scaleMode = scaleMode,
                    ratio = ratio,
                    template = template,
                    gapDp = gapDp,
                    cornerDp = cornerDp,
                    background = Color(background),
                    isPreview = isPreview,
                    onMove = { from, to ->
                        if (from !in images.indices || to !in images.indices || from == to) return@CollageViewport
                        val moved = images.removeAt(from)
                        images.add(to, moved)
                    },
                    onRemove = { index -> if (!isPreview && index in images.indices) images.removeAt(index) },
                    onPinClick = {
                        if (!isPreview && images.isNotEmpty()) {
                            val snapshot = images.toList()
                            val density = context.resources.displayMetrics.density
                            val params = CollageExportParams(
                                mode = mode,
                                layout = layout,
                                align = align,
                                scale = scaleMode,
                                ratio = ratio,
                                template = template,
                                gapDp = gapDp,
                                cornerDp = cornerDp,
                                background = background,
                                density = density,
                            )
                            scope.launch {
                                val composed = withContext(Dispatchers.IO) {
                                    buildCollageBitmap(snapshot, params)
                                }
                                // 钉图：只把成品钉到屏幕上，拼图工具窗口保留不动。
                                val pinned = withContext(Dispatchers.Main) {
                                    runCatching {
                                        com.slideindex.app.stash.StashCoordinator
                                            .pinImageToScreen(context, composed)
                                    }.isSuccess
                                }
                                Toast.makeText(
                                    context,
                                    if (pinned) pinnedMessage else pinFailedMessage,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                )
            }

            // 模式切换：悬浮在预览区下边缘上方，手动点击切换。
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xB3000000))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ModeChip(
                    label = stringResource(R.string.photo_collage_mode_layout),
                    selected = mode == CollageMode.LAYOUT,
                ) { mode = CollageMode.LAYOUT }
                ModeChip(
                    label = stringResource(R.string.photo_collage_mode_stitch),
                    selected = mode == CollageMode.STITCH,
                ) { mode = CollageMode.STITCH }
            }
        }

        if (mode == CollageMode.STITCH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    CollageLayout.HORIZONTAL to R.string.photo_collage_layout_horizontal,
                    CollageLayout.VERTICAL to R.string.photo_collage_layout_vertical,
                    CollageLayout.GRID_2 to R.string.photo_collage_layout_grid2,
                    CollageLayout.GRID_3 to R.string.photo_collage_layout_grid3,
                    CollageLayout.AUTO to R.string.photo_collage_layout_auto,
                ).forEach { (modeLayout, labelRes) ->
                    Chip(
                        label = stringResource(labelRes),
                        selected = layout == modeLayout,
                        textColor = if (layout == modeLayout) Color.White else primaryText,
                        background = if (layout == modeLayout) Color(0xFF3F6DF6) else Color.Transparent,
                        borderColor = border,
                        modifier = Modifier.weight(1f),
                    ) { layout = modeLayout }
                }
            }
            if (layout == CollageLayout.HORIZONTAL || layout == CollageLayout.VERTICAL) {
                val horizontal = layout == CollageLayout.HORIZONTAL
                // 缩放：原始 / 统一高度（横排）或统一宽度（竖排）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.photo_collage_scale),
                        color = secondaryText,
                        fontSize = 11.sp,
                    )
                    listOf(
                        StitchScale.ORIGINAL to R.string.photo_collage_scale_original,
                        StitchScale.UNIFORM to if (horizontal) {
                            R.string.photo_collage_scale_uniform_height
                        } else {
                            R.string.photo_collage_scale_uniform_width
                        },
                    ).forEach { (s, labelRes) ->
                        Chip(
                            label = stringResource(labelRes),
                            selected = scaleMode == s,
                            textColor = if (scaleMode == s) Color.White else primaryText,
                            background = if (scaleMode == s) Color(0xFF3F6DF6) else Color.Transparent,
                            borderColor = border,
                            modifier = Modifier.weight(1f),
                        ) { scaleMode = s }
                    }
                }
                // 对齐：仅「原始」缩放模式有意义（统一高度/统一宽度时各图尺寸一致，不存在对齐余量）。
                if (scaleMode == StitchScale.ORIGINAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.photo_collage_align),
                        color = secondaryText,
                        fontSize = 11.sp,
                    )
                    listOf(
                        StitchAlign.START to if (horizontal) {
                            R.string.photo_collage_align_top
                        } else {
                            R.string.photo_collage_align_left
                        },
                        StitchAlign.CENTER to R.string.photo_collage_align_center,
                        StitchAlign.END to if (horizontal) {
                            R.string.photo_collage_align_bottom
                        } else {
                            R.string.photo_collage_align_right
                        },
                    ).forEach { (a, labelRes) ->
                        Chip(
                            label = stringResource(labelRes),
                            selected = align == a,
                            textColor = if (align == a) Color.White else primaryText,
                            background = if (align == a) Color(0xFF3F6DF6) else Color.Transparent,
                            borderColor = border,
                            modifier = Modifier.weight(1f),
                        ) { align = a }
                    }
                }
                }
            }
        } else {
            // 布局：画布比例
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        ratioRowBounds = cardCoords?.let { localRectInCard(it, coords) }
                    }
                    .horizontalScroll(ratioScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.photo_collage_canvas_ratio),
                    color = secondaryText,
                    fontSize = 11.sp,
                )
                CanvasRatio.entries.forEach { r ->
                    Chip(
                        label = r.label,
                        selected = ratio == r,
                        textColor = if (ratio == r) Color.White else primaryText,
                        background = if (ratio == r) Color(0xFF3F6DF6) else Color.Transparent,
                        borderColor = border,
                    ) { ratio = r }
                }
            }
            // 布局：排版结构（缩略示意图）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        templateRowBounds = cardCoords?.let { localRectInCard(it, coords) }
                    }
                    .horizontalScroll(templateScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.photo_collage_template),
                    color = secondaryText,
                    fontSize = 11.sp,
                )
                availableTemplates.forEach { t ->
                    TemplateThumb(
                        template = t,
                        count = images.size.coerceAtLeast(1),
                        selected = template == t,
                        tint = primaryText,
                        selectedTint = Color.White,
                        borderColor = border,
                    ) { template = t }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    gapSliderBounds = cardCoords?.let { localRectInCard(it, coords) }
                },
        ) {
            CompactSliderRow(
                label = stringResource(R.string.photo_collage_gap),
                value = gapDp,
                valueText = gapDp.toInt().toString(),
                range = 0f..24f,
                textColor = primaryText,
                secondaryText = secondaryText,
            ) { gapDp = it }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    cornerSliderBounds = cardCoords?.let { localRectInCard(it, coords) }
                },
        ) {
            CompactSliderRow(
                label = stringResource(R.string.photo_collage_corner),
                value = cornerDp,
                valueText = cornerDp.toInt().toString(),
                range = 0f..48f,
                textColor = primaryText,
                secondaryText = secondaryText,
            ) { cornerDp = it }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
            Text(
                text = stringResource(R.string.photo_collage_background),
                color = secondaryText,
                fontSize = 11.sp,
                modifier = Modifier.padding(end = 2.dp),
            )
            listOf(
                AndroidColor.WHITE,
                0xFFF2F2F2.toInt(),
                0xFF9E9E9E.toInt(),
                AndroidColor.BLACK,
                AndroidColor.TRANSPARENT,
            ).forEach { color ->
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(color))
                        .then(
                            // 透明项：棋盘格圆点，明确表示"透明底"（不是空白/无色）。
                            if (color == AndroidColor.TRANSPARENT) {
                                Modifier.drawBehind {
                                    val cell = size.width / 4f
                                    for (r in 0..3) {
                                        for (c in 0..3) {
                                            drawRect(
                                                color = if ((r + c) % 2 == 0) Color(0xFFBDBDBD) else Color.White,
                                                topLeft = Offset(c * cell, r * cell),
                                                size = Size(cell, cell),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .border(
                            width = if (background == color) 2.dp else 1.dp,
                            color = if (background == color) Color(0xFF3F6DF6) else border,
                            shape = RoundedCornerShape(50),
                        )
                        .clickable { background = color },
                )
            }
            }
            // 背景色/操作按钮分两行，色块保持 18dp 不被 Row 剩余宽度挤压；
            // 组件窗最小可缩到 220dp，不能把 5 个色块和两个按钮塞在同一行。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            // 编辑：把拼好的成品直接送进内置图片编辑器（保存按钮左侧）。
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, border, RoundedCornerShape(50))
                    .clickable(enabled = !isPreview && images.isNotEmpty()) {
                        val snapshot = images.toList()
                        val density = context.resources.displayMetrics.density
                        val params = CollageExportParams(
                            mode = mode,
                            layout = layout,
                            align = align,
                            scale = scaleMode,
                            ratio = ratio,
                            template = template,
                            gapDp = gapDp,
                            cornerDp = cornerDp,
                            background = background,
                            density = density,
                        )
                        scope.launch {
                            val composed = withContext(Dispatchers.IO) {
                                buildCollageBitmap(snapshot, params)
                            }
                            // 编辑器是 Activity；先隐藏宿主浮窗（与选图同一条路），
                            // 编辑器销毁（保存/返回）后再恢复。
                            onHideHostForPicker()
                            val path = withContext(Dispatchers.IO) {
                                com.slideindex.app.imageeditor.ImageEditorLaunchCache
                                    .put(context, composed)
                            }
                            if (path.isNullOrBlank()) {
                                onShowHostAfterPicker()
                                Toast.makeText(
                                    context,
                                    editFailedMessage,
                                    Toast.LENGTH_SHORT,
                                ).show()
                                return@launch
                            }
                            restoreHostWhenEditorCloses(context, onShowHostAfterPicker)
                            runCatching {
                                com.slideindex.app.imageeditor.SlideIndexImageEditorActivity
                                    .launch(context, path)
                            }.onFailure {
                                android.util.Log.w("PhotoCollage", "launch image editor failed", it)
                                onShowHostAfterPicker()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = primaryText,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.photo_collage_edit),
                    color = primaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF3F6DF6))
                    .clickable(enabled = !isPreview && images.isNotEmpty()) {
                        val snapshot = images.toList()
                        val density = context.resources.displayMetrics.density
                        val params = CollageExportParams(
                            mode = mode,
                            layout = layout,
                            align = align,
                            scale = scaleMode,
                            ratio = ratio,
                            template = template,
                            gapDp = gapDp,
                            cornerDp = cornerDp,
                            background = background,
                            density = density,
                        )
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val composed = buildCollageBitmap(snapshot, params)
                                com.slideindex.app.overlay.screenshot.DragFlowImageSaver
                                    .savePermanently(context, composed)
                            }
                            Toast.makeText(
                                context,
                                if (ok) savedMessage else saveFailedMessage,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Save,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.photo_collage_save),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            }
        }
    }
}

/**
 * 统一预览视口（布局 / 拼接共用）：
 *
 * - 内容按「视口宽 = 内容宽（dp）」建立坐标，导出算法与预览一致（布局：模板格子；拼接：等高位对齐/缩放方案）；
 * - 每格图片：长按拖动换位、右上角 × 单删；
 * - 双指捏合缩放（任意位置，Initial 阶段拦截）、空白处单指拖动平移；
 * - 顶部下方两个按钮：全高 / 全宽。
 */
@Composable
private fun CollageViewport(
    images: List<CollageImage>,
    mode: CollageMode,
    layout: CollageLayout,
    align: StitchAlign,
    scaleMode: StitchScale,
    ratio: CanvasRatio,
    template: CollageTemplate,
    gapDp: Float,
    cornerDp: Float,
    background: Color,
    isPreview: Boolean,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onPinClick: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val viewport = remember { PreviewViewport() }
    var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    val updatedImages by rememberUpdatedState(images)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            // 双指捏合缩放挂在视口根节点（祖先）：Initial 阶段拦截 2 指事件，
            // 单指事件不消费，图片长按拖动 / 点删除 / 空白平移都不受影响。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoomFactor = event.calculateZoom()
                            val panDelta = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoomFactor != 1f || panDelta != Offset.Zero) {
                                viewport.applyTransform(
                                    centroid = centroid,
                                    panDelta = panDelta,
                                    zoomFactor = zoomFactor,
                                    density = density.density,
                                )
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    }
                }
            }
            // 单指拖动平移（全宽显示长图时，图片铺满宽度，没有空白处可按，必须整块区域都能滑）。
            // 子节点长按拖动换位会消费事件，这里在未消费时滚动，二者不冲突。
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    viewport.panBy(dragAmount)
                }
            },
    ) {
        val vpW = maxWidth
        val vpH = maxHeight
        val vpWidthDp = vpW.value
        val vpHeightDp = vpH.value

        // 拼接预览直接使用与导出同一套合成算法渲染成一张预览位图，
        // 保证"预览看到什么，保存/编辑/钉图就是什么"（避免逐格 Image 的缩放/裁剪与导出不一致）。
        // 预览也按原始像素宽合成，不再限制为屏幕宽度或 1080px。
        val stitchSizes = images.map { it.origWidth.toFloat() to it.origHeight.toFloat() }
        val stitchGapPx = (gapDp * density.density).roundToInt()
        val stitchPreviewWidth = CollageComposer.originalContentWidth(
            sizes = stitchSizes,
            layout = layout,
            gapPx = stitchGapPx.toFloat(),
        )
        val stitchOrderKey = images.map { it.path }
        val content: PreviewContent = remember(
            stitchOrderKey, mode, layout, align, scaleMode, ratio, template, gapDp, cornerDp, vpWidthDp,
            stitchPreviewWidth,
        ) {
            if (mode == CollageMode.LAYOUT) {
                val contentH = vpWidthDp / ratio.ratio
                val halfGap = gapDp / 2f
                val rects = CollageComposer.rectsFor(template, images.size.coerceAtLeast(1))
                val cells = rects.mapIndexed { i, r ->
                    val l = r.left * vpWidthDp + halfGap
                    val t = r.top * contentH + halfGap
                    val right = r.right * vpWidthDp - halfGap
                    val bottom = r.bottom * contentH - halfGap
                    PreviewCell(i, l, t, (right - l).coerceAtLeast(1f), (bottom - t).coerceAtLeast(1f))
                }.filter { it.index < images.size }
                PreviewContent(vpWidthDp, contentH, cells)
            } else {
                val exportDensity = density.density
                val spec = CollageSpec(
                    layout = layout,
                    align = align,
                    scale = scaleMode,
                    gapPx = (gapDp * exportDensity).roundToInt().coerceAtLeast(0),
                    cornerPx = cornerDp * exportDensity,
                    backgroundArgb = background.value.toInt(),
                )
                val plan = CollageComposer.plan(
                    stitchSizes,
                    spec,
                    contentWidthPx = stitchPreviewWidth,
                )
                val s = vpWidthDp / plan.width
                val cells = plan.placements.map {
                    PreviewCell(it.index, it.left * s, it.top * s, it.width * s, it.height * s)
                }
                PreviewContent(vpWidthDp, plan.height * s, cells)
            }
        }

        // 拼接模式的预览位图：与导出同一入口，只把内容宽降到 540px 提速；参数变化防抖后重算。
        // 保存"位图 + 生成时的内容宽高比"，切换模式/参数的瞬间旧位图比例不符时不显示，避免被拉变形。
        var stitchPreview by remember { mutableStateOf<Pair<Bitmap, Float>?>(null) }
        val stitchPreviewKey = listOf(
            stitchOrderKey, mode, layout, align, scaleMode, gapDp, cornerDp, background, vpWidthDp,
            stitchPreviewWidth,
        )
        LaunchedEffect(stitchPreviewKey) {
            if (mode != CollageMode.STITCH || images.isEmpty()) {
                stitchPreview = null
                return@LaunchedEffect
            }
            delay(40L)
            val snapshot = images.map { it.bitmap }
            val sizes = stitchSizes
            val exportDensity = density.density
            val spec = CollageSpec(
                layout = layout,
                align = align,
                scale = scaleMode,
                gapPx = (gapDp * exportDensity).roundToInt().coerceAtLeast(0),
                cornerPx = cornerDp * exportDensity,
                backgroundArgb = background.value.toInt(),
            )
            val composed = withContext(Dispatchers.Default) {
                runCatching {
                    CollageComposer.compose(
                        bitmaps = snapshot,
                        spec = spec,
                        sizes = sizes,
                        contentWidthPx = stitchPreviewWidth,
                    )
                }.getOrNull()
            }
            if (composed != null) {
                stitchPreview = composed to (composed.width.toFloat() / composed.height.coerceAtLeast(1))
            }
        }

        // 视口状态同步给手势 / 命中测试
        viewport.contentDp = Offset(content.width, content.height)
        viewport.cells = content.cells
        viewport.viewportPx = IntOffset(
            (with(density) { vpW.toPx() }).roundToInt(),
            (with(density) { vpH.toPx() }).roundToInt(),
        )

        // 内容变化时重置视图（长图默认自适应高度显示全图）。
        // 只在切换模式/排版结构时重置默认视图；改间距、圆角、增删图时保留用户当前的「全高/全宽」选择。
        val structureKey = listOf(mode, layout, align, scaleMode, ratio, template)
        val contentKey = listOf(structureKey, images.size, gapDp)
        LaunchedEffect(structureKey) {
            if (mode == CollageMode.STITCH) {
                when (layout) {
                    // 竖排是长图：默认「全高」，整条拼图缩到视口内看全貌。
                    CollageLayout.VERTICAL -> viewport.fitHeight(density.density)
                    // 横排是宽图：默认「全宽」，左右铺满视口。
                    CollageLayout.HORIZONTAL -> viewport.fitWidth(density.density)
                    // 两列/三列/自动：保持「全宽」默认。
                    else -> viewport.fitWidth(density.density)
                }
            } else {
                // 布局是固定画布，整页缩到视口内更直观。
                viewport.resetFit(vpH.value)
            }
        }
        LaunchedEffect(contentKey) {
            // 内容尺寸变化（如间距、增删图）后按当前高亮视图重新适配，而不是强制回全宽。
            when (viewport.fitHighlight) {
                1 -> viewport.fitWidth(density.density)
                2 -> viewport.fitHeight(density.density)
            }
        }

        // 视口坐标记录
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { viewportCoords = it },
        ) {
            // 背景层
            Box(modifier = Modifier.fillMaxSize())

            // 拼接模式把成品位图直接按当前缩放矩阵画到视口画布上。
            // 不能和交互格子一起走 graphicsLayer：layer 会先按未缩放尺寸光栅化，放大后就是糊的。
            if (mode == CollageMode.STITCH) {
                val holder = stitchPreview
                if (holder != null && !holder.first.isRecycled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val base = viewport.basePx(density.density)
                        val dstW = (content.width * density.density).roundToInt().coerceAtLeast(1)
                        val dstH = (content.height * density.density).roundToInt().coerceAtLeast(1)
                        withTransform({
                            translate(base.x, base.y)
                            scale(viewport.zoom, viewport.zoom, pivot = Offset.Zero)
                        }) {
                            drawImage(
                                image = holder.first.asImageBitmap(),
                                dstSize = IntSize(dstW, dstH),
                            )
                        }
                    }
                }
            }

            // 内容层：offset（平移）→ graphicsLayer 缩放（左上角为原点）→ 格子
            Box(
                modifier = Modifier
                    .offset {
                        val base = viewport.basePx(density.density)
                        IntOffset(base.x.roundToInt(), base.y.roundToInt())
                    }
                    // 关键：内容层比视口高时必须用 wrapContentSize(unbounded) 解除父级最大高度约束。
                    // 直接 .size(宽, 高) 会被父 Box 的 maxHeight=视口高 截断：内容层只有视口那么高，
                    // 预览位图被 FillBounds 垂直压扁，而格子仍按原坐标摆放，导致关闭按钮与图片错位。
                    // 展开后内容层才是真实尺寸，配合外层 clipToBounds 滚动/裁切。
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .graphicsLayer {
                        scaleX = viewport.zoom
                        scaleY = viewport.zoom
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .size(content.width.dp, content.height.dp),
            ) {
                // 拼接位图已在视口画布层按原始分辨率绘制；这里只保留交互格子。
                content.cells.forEach { cell ->
                    val image = images.getOrNull(cell.index) ?: return@forEach
                    // key = 图片 path：拖动换位后同一个 Compose 节点（含进行中的手势协程）跟着图片走，
                    // 不会因为槽位换了别的图而重启手势 / 中断拖动。
                    androidx.compose.runtime.key(image.path) {
                        TileBox(
                            image = image,
                            cell = cell,
                            mode = mode,
                            drawImage = mode != CollageMode.STITCH,
                            cornerDp = cornerDp,
                            background = background,
                            viewport = viewport,
                            viewportCoords = { viewportCoords },
                            density = density.density,
                            haptic = haptic,
                            isPreview = isPreview,
                            currentIndex = { idx ->
                                updatedImages.indexOfFirst { it.path == images.getOrNull(idx)?.path }
                            },
                            onStartDrag = { draggingIndex = it },
                            onStopDrag = { draggingIndex = null },
                            onMove = onMove,
                            onRemove = { onRemove(cell.index) },
                        )
                    }
                }
            }

            // 顶部下方：全高 / 全宽 视图按钮
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ViewButton(
                    label = stringResource(R.string.photo_collage_fit_height),
                    selected = viewport.fitHighlight == 2,
                ) {
                    viewport.fitHeight(density.density)
                }
                ViewButton(
                    label = stringResource(R.string.photo_collage_fit_width),
                    selected = viewport.fitHighlight == 1,
                ) {
                    viewport.fitWidth(density.density)
                }
            }

            // 预览区内部右上角：钉图（把当前拼图结果钉到屏幕上，拼图窗口保留）
            if (!isPreview) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp, top = 6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable(onClick = onPinClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.PushPin,
                        contentDescription = stringResource(R.string.photo_collage_pin),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/**
 * 预览里的一个图片格子：
 * - Image 上挂长按拖动手势（手指数 1 时才触发；双指会被视口捏合消费掉）；
 * - 拖动过程中按指针位置命中另一格 → 立即交换顺序（并对调后的格子继续拖动）。
 */
@Composable
private fun TileBox(
    image: CollageImage,
    cell: PreviewCell,
    mode: CollageMode,
    drawImage: Boolean,
    cornerDp: Float,
    background: Color,
    viewport: PreviewViewport,
    viewportCoords: () -> LayoutCoordinates?,
    density: Float,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    isPreview: Boolean,
    currentIndex: (Int) -> Int,
    onStartDrag: (Int) -> Unit,
    onStopDrag: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: () -> Unit,
) {
    var tileCoords by remember(image.path) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentCell by rememberUpdatedState(cell)
    var dragging by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .offset(x = cell.left.dp, y = cell.top.dp)
            .size(width = cell.width.dp, height = cell.height.dp)
            .onGloballyPositioned { tileCoords = it }
            .pointerInput(image.path) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            if (isPreview) return@detectDragGesturesAfterLongPress
                            val vp = viewportCoords() ?: return@detectDragGesturesAfterLongPress
                            val tc = tileCoords ?: return@detectDragGesturesAfterLongPress
                            val vpPos = vp.localPositionOf(tc, offset)
                            viewport.hitTest(vpPos, density)?.let { hit ->
                                dragging = true
                                onStartDrag(hit)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, _ ->
                            if (!dragging) return@detectDragGesturesAfterLongPress
                            change.consume()
                            val vp = viewportCoords() ?: return@detectDragGesturesAfterLongPress
                            val tc = tileCoords ?: return@detectDragGesturesAfterLongPress
                            val vpPos = vp.localPositionOf(tc, change.position)
                            val target = viewport.hitTest(vpPos, density) ?: return@detectDragGesturesAfterLongPress
                            if (target != currentCell.index) {
                                val from = currentCell.index
                                onMove(from, target)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            dragging = false
                            onStopDrag()
                        },
                        onDragCancel = {
                            dragging = false
                            onStopDrag()
                        },
                    )
                },
    ) {
        if (drawImage) {
            // 圆角裁剪只作用于图片本体，不能裁到右上角删除按钮（删除按钮在圆角外仍要完整可点）。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(cornerDp.dp))
                    .background(background),
            ) {
                Image(
                    bitmap = image.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = if (mode == CollageMode.STITCH) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (!isPreview) {
            DeleteBadge(
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                onClick = onRemove,
            )
        }
    }
}

@Composable
private fun DeleteBadge(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color(0xCC000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF16171B) else Color(0xFFE6E8EE),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ViewButton(label: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFF3F6DF6) else Color(0x99000000))
            .border(
                1.dp,
                if (selected) Color(0xFF9FB9FF) else Color.Transparent,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun TemplateThumb(
    template: CollageTemplate,
    count: Int,
    selected: Boolean,
    tint: Color,
    selectedTint: Color,
    borderColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF3F6DF6) else Color.Transparent)
            .border(1.dp, if (selected) Color(0xFF3F6DF6) else borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rects = CollageComposer.rectsFor(template, count)
            val gap = 1.5.dp.toPx()
            val color = if (selected) selectedTint else tint
            rects.forEach { r ->
                drawRoundRect(
                    color = color,
                    topLeft = Offset(size.width * r.left, size.height * r.top),
                    size = Size(
                        (size.width * (r.right - r.left)).coerceAtLeast(1f),
                        (size.height * (r.bottom - r.top)).coerceAtLeast(1f),
                    ),
                    cornerRadius = CornerRadius(gap),
                )
            }
        }
    }
}

@Composable
private fun CardIconButton(
    onClick: () -> Unit,
    tint: Color,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides tint,
        ) { content() }
    }
}

@Composable
private fun Chip(
    label: String,
    selected: Boolean,
    textColor: Color,
    background: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, if (selected) background else borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    textColor: Color,
    secondaryText: Color,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = secondaryText,
            fontSize = 11.sp,
            modifier = Modifier.size(width = 34.dp, height = 16.dp),
        )
        androidx.compose.material3.Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .height(20.dp),
        )
        Text(
            text = valueText,
            color = textColor,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** 导出拼图成品所需的全部参数（点击瞬间的快照，避免协程里读到后续改动）。 */
private data class CollageExportParams(
    val mode: CollageMode,
    val layout: CollageLayout,
    val align: StitchAlign,
    val scale: StitchScale,
    val ratio: CanvasRatio,
    val template: CollageTemplate,
    val gapDp: Float,
    val cornerDp: Float,
    val background: Int,
    val density: Float,
)

/** 按当前参数把已选图片拼成成品位图（保存与"编辑"共用）。需在 IO 线程调用。 */
private fun buildCollageBitmap(images: List<CollageImage>, params: CollageExportParams): Bitmap {
    // 预览和导出都从源文件按原始分辨率解码，不再采样到 2048px / 6000px。
    val bitmaps = images.map { image ->
        if (image.path.startsWith("pinned_")) {
            image.bitmap
        } else {
            decodeForCollage(image.path, COLLAGE_EXPORT_DECODE_MAX_SIDE)?.bitmap ?: image.bitmap
        }
    }
    try {
        if (params.mode == CollageMode.LAYOUT) {
            val canvasSide = bitmaps.maxOfOrNull { maxOf(it.width, it.height) }
                ?.coerceAtLeast(1) ?: 1080
            val canvasWidth = if (params.ratio.ratio >= 1f) {
                canvasSide
            } else {
                (canvasSide * params.ratio.ratio).toInt().coerceAtLeast(1)
            }
            return CollageComposer.composeLayout(
                bitmaps = bitmaps,
                ratio = params.ratio,
                template = params.template,
                gapPx = (params.gapDp * params.density).toInt(),
                cornerPx = params.cornerDp * params.density,
                backgroundArgb = params.background,
                canvasWidthPx = canvasWidth,
            )
        }
        val sizes = bitmaps.map { it.width.toFloat() to it.height.toFloat() }
        val gapPx = (params.gapDp * params.density).toInt()
        return CollageComposer.compose(
            bitmaps = bitmaps,
            spec = CollageSpec(
                layout = params.layout,
                align = params.align,
                scale = params.scale,
                gapPx = gapPx,
                cornerPx = params.cornerDp * params.density,
                backgroundArgb = params.background,
            ),
            sizes = sizes,
            contentWidthPx = CollageComposer.originalContentWidth(
                sizes = sizes,
                layout = params.layout,
                gapPx = gapPx.toFloat(),
            ),
        )
    } finally {
        bitmaps.forEachIndexed { index, bitmap ->
            if (bitmap !== images[index].bitmap) runCatching { bitmap.recycle() }
        }
    }
}

/**
 * 编辑器销毁（保存/取消返回/系统回收）后恢复宿主浮窗。
 * 用 Application 级 activity 生命周期回调，而不是在 overlay 里等 ActivityResult
 * （浮窗 Compose 树里没有 ActivityResultRegistryOwner）。
 */
private fun restoreHostWhenEditorCloses(context: android.content.Context, onRestore: () -> Unit) {
    val app = context.applicationContext as? android.app.Application
    if (app == null) {
        onRestore()
        return
    }
    val callback = object : android.app.Application.ActivityLifecycleCallbacks {
        override fun onActivityDestroyed(activity: android.app.Activity) {
            if (activity is com.slideindex.app.imageeditor.SlideIndexImageEditorActivity) {
                app.unregisterActivityLifecycleCallbacks(this)
                onRestore()
            }
        }

        override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = Unit
        override fun onActivityStarted(activity: android.app.Activity) = Unit
        override fun onActivityResumed(activity: android.app.Activity) = Unit
        override fun onActivityPaused(activity: android.app.Activity) = Unit
        override fun onActivityStopped(activity: android.app.Activity) = Unit
        override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
    }
    app.registerActivityLifecycleCallbacks(callback)
}

private fun readExifOrientation(path: String): Int = runCatching {
    ExifInterface(path).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
    )
}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

/** 把 EXIF 方向真正转进像素里（拼图导出时同样要正着画，不能只在预览里转）。 */
private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { rotated ->
            if (rotated !== bitmap) bitmap.recycle()
        }
    }.getOrDefault(bitmap)
}

/** 把图片选择器返回的文件解码成拼图预览所需位图；供「钉图拼图」无钉图直接选图的路径复用。 */
internal fun decodeCollageBitmaps(paths: List<String>): List<Bitmap> =
    paths.mapNotNull { decodeForCollage(it, 0)?.bitmap }

/** 解码并记录**原始**尺寸：压缩后的位图只用于显示，拼版比例用原图尺寸。 */
private fun decodeForCollage(path: String, maxSide: Int): CollageImage? {
    return runCatching {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val orientation = readExifOrientation(path)
        var sample = 1
        if (maxSide > 0) {
            val side = maxOf(bounds.outWidth, bounds.outHeight)
            while (side / sample > maxSide * 2) sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, options) ?: return null
        val bitmap = applyExifOrientation(decoded, orientation)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270
        CollageImage(
            path = path,
            bitmap = bitmap,
            origWidth = if (swapped) bounds.outHeight else bounds.outWidth,
            origHeight = if (swapped) bounds.outWidth else bounds.outHeight,
        )
    }.getOrNull()
}

private fun localRectInCard(parent: LayoutCoordinates, child: LayoutCoordinates): Rect? {
    if (!parent.isAttached || !child.isAttached) return null
    val topLeft = parent.localPositionOf(child, Offset.Zero)
    return Rect(
        left = topLeft.x,
        top = topLeft.y,
        right = topLeft.x + child.size.width,
        bottom = topLeft.y + child.size.height,
    )
}
