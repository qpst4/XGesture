package com.slideindex.app.overlay.dock

import com.slideindex.app.overlay.ToggleActionState
import com.slideindex.app.ui.gestureActionImageVector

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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.CloneBadgeOverlay
import com.slideindex.app.overlay.panels.R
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
    isClone: Boolean = false,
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
    Box(modifier = modifier.size(sizeDp), contentAlignment = Alignment.Center) {
        // 裁剪只作用在图标层；分身黄点必须在裁剪之外画，否则圆角会啃掉一角。
        Box(
            modifier = Modifier
                .fillMaxSize()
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
        if (isClone) {
            CloneBadgeOverlay(iconSize = sizeDp, circular = false)
        }
    }
}

/**
 * 最小化 Dock 图标，使用 Tabler 的 `layout-bottombar-collapse` /
 * `layout-sidebar-left-collapse` / `layout-sidebar-right-collapse`。
 */
@Composable
fun DockTogglePanelIcon(
    edge: DockEdge,
    tint: Color,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
) {
    val iconRes = when (edge) {
        DockEdge.BOTTOM, DockEdge.TOP -> R.drawable.ic_dock_minimize_bottom
        DockEdge.LEFT -> R.drawable.ic_dock_minimize_left
        DockEdge.RIGHT -> R.drawable.ic_dock_minimize_right
    }
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = tint,
        modifier = modifier
            .size(sizeDp)
            .then(
                if (edge == DockEdge.TOP) Modifier.graphicsLayer { rotationZ = 180f } else Modifier,
            ),
    )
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
internal fun DockShortcutIconImage(
    action: GestureAction.LaunchShortcut,
    sizeDp: Dp,
    cornerRadiusDp: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var bitmap by remember(action.payloadKey) { mutableStateOf<ImageBitmap?>(null) }
    var loaded by remember(action.payloadKey) { mutableStateOf(false) }
    LaunchedEffect(action.payloadKey) {
        val resolved = withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val catalog = com.slideindex.app.overlay.panels.PanelRuntimeHooks.activityShortcutsCatalog
                ?.invoke(appContext).orEmpty()
            runCatching {
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.managedShortcutBitmap
                    ?.invoke(appContext, action, 144, catalog)?.asImageBitmap()
            }.getOrNull()
        }
        bitmap = resolved
        loaded = true
    }
    Box(modifier = modifier.size(sizeDp), contentAlignment = Alignment.Center) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(cornerRadiusDp)),
            )
        } else if (loaded) {
            Icon(
                imageVector = gestureActionImageVector(action, outlined = true),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(sizeDp * 0.84f),
            )
        }
    }
}

@Composable
fun DockPinnedActionIcon(
    action: GestureAction,
    edge: DockEdge,
    iconSizeDp: Float,
    tint: Color,
    cornerRadiusDp: Float,
) {
    Box(contentAlignment = Alignment.Center) {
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
                    isClone = action.cloneUserId > 0,
                )
            }
            action is GestureAction.LaunchShortcut -> {
                DockShortcutIconImage(
                    action = action,
                    sizeDp = (iconSizeDp * 0.88f).dp,
                    cornerRadiusDp = (cornerRadiusDp * 0.88f).dp,
                    tint = tint,
                )
            }
            else -> {
                Icon(
                    imageVector = gestureActionImageVector(action, outlined = true),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size((iconSizeDp * 0.74f).dp),
                )
            }
        }
        com.slideindex.app.overlay.ToggleStateDotTopLeft(
            action = action,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}
