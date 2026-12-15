package com.slideindex.app.overlay.dock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.settings.DockEdge
import com.slideindex.app.ui.gestureActionTypeOutlinedIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object DockAppIconCache {
    private val cache = LruCache<String, ImageBitmap>(320)

    fun getCached(packageName: String): ImageBitmap? = cache.get(packageName)

    fun load(context: Context, packageName: String, sizePx: Int = 144): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        val drawable: Drawable = runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull() ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        val img = bmp.asImageBitmap()
        cache.put(packageName, img)
        return img
    }
}

@Composable
internal fun DockAppIconImage(
    packageName: String,
    sizeDp: Dp,
    cornerRadiusDp: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf(DockAppIconCache.getCached(packageName)) }
    LaunchedEffect(packageName) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) {
                DockAppIconCache.load(context.applicationContext, packageName)
            }
        }
    }
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(cornerRadiusDp)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let { img ->
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 按贴靠边绘制 Lucide 风格的 `panel-bottom-close` / `panel-left-close` / `panel-right-close` 线框图标。
 */
@Composable
fun DockTogglePanelIcon(
    edge: DockEdge,
    tint: Color,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val strokePx = (w * 0.0625f).coerceAtLeast(1.5f)
        val pad = w * 0.125f
        val rectW = w - pad * 2f
        val rectH = h - pad * 2f
        val r = w * 0.10f
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(r, r),
            style = stroke,
        )

        when (edge) {
            DockEdge.BOTTOM -> {
                val barY = pad + rectH * 0.67f
                drawLine(tint, Offset(pad, barY), Offset(pad + rectW, barY), strokeWidth = strokePx, cap = StrokeCap.Round)
                val cx = w * 0.5f
                val topY = pad + rectH * 0.25f
                val tipY = pad + rectH * 0.45f
                val half = rectW * 0.16f
                val p = Path().apply {
                    moveTo(cx - half, topY)
                    lineTo(cx, tipY)
                    lineTo(cx + half, topY)
                }
                drawPath(p, tint, style = stroke)
            }
            DockEdge.LEFT -> {
                val barX = pad + rectW * 0.33f
                drawLine(tint, Offset(barX, pad), Offset(barX, pad + rectH), strokeWidth = strokePx, cap = StrokeCap.Round)
                val cy = h * 0.5f
                val tipX = pad + rectW * 0.54f
                val rightX = pad + rectW * 0.72f
                val half = rectH * 0.16f
                val p = Path().apply {
                    moveTo(rightX, cy - half)
                    lineTo(tipX, cy)
                    lineTo(rightX, cy + half)
                }
                drawPath(p, tint, style = stroke)
            }
            DockEdge.RIGHT -> {
                val barX = pad + rectW * 0.67f
                drawLine(tint, Offset(barX, pad), Offset(barX, pad + rectH), strokeWidth = strokePx, cap = StrokeCap.Round)
                val cy = h * 0.5f
                val leftX = pad + rectW * 0.28f
                val tipX = pad + rectW * 0.46f
                val half = rectH * 0.16f
                val p = Path().apply {
                    moveTo(leftX, cy - half)
                    lineTo(tipX, cy)
                    lineTo(leftX, cy + half)
                }
                drawPath(p, tint, style = stroke)
            }
        }
    }
}

/** 空 Dock 兜底 `dock` 线框图标（0.56×iconSize）。 */
@Composable
internal fun DockFallbackIcon(
    tint: Color,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val strokePx = (w * 0.0625f).coerceAtLeast(1.5f)
        val pad = w * 0.125f
        val rectW = w - pad * 2f
        val rectH = h - pad * 2f
        val r = w * 0.10f
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(r, r),
            style = stroke,
        )
        val lineY = pad + rectH * 0.72f
        drawLine(
            color = tint,
            start = Offset(pad + rectW * 0.2f, lineY),
            end = Offset(pad + rectW * 0.8f, lineY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun DockPinnedActionIcon(
    action: GestureAction,
    edge: DockEdge,
    iconSizeDp: Float,
    tint: Color,
    cornerRadiusDp: Float,
) {
    when {
        action.type == GestureActionType.TOGGLE_DOCK -> {
            DockTogglePanelIcon(
                edge = edge,
                tint = tint,
                sizeDp = (iconSizeDp * 0.74f).dp,
            )
        }
        action is GestureAction.LaunchApp && action.packageName.isNotBlank() -> {
            DockAppIconImage(
                packageName = action.packageName,
                sizeDp = (iconSizeDp * 0.88f).dp,
                cornerRadiusDp = (cornerRadiusDp * 0.88f).dp,
            )
        }
        else -> {
            Icon(
                imageVector = gestureActionTypeOutlinedIcon(action.type),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size((iconSizeDp * 0.74f).dp),
            )
        }
    }
}
