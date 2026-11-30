package com.slideindex.app.longshot

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.screenshot.ScreenshotStorage
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * 长截图的专用工具条和预览。
 *
 * 工具条是独立小窗；取帧前 suspend，取完 restore，避免被截进长图。
 * 预览是可拖动/缩放的整张长图，不再复用“智能截图”的选区编辑器。
 */
object LongScreenshotOverlay {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var toolbarHost: OverlayComposeDialogHost? = null
    private var previewHost: OverlayComposeDialogHost? = null

    private var pausedState = mutableStateOf(false)
    private var finishState = mutableStateOf(false)
    private var cancelState = mutableStateOf(false)
    private var frameCountState = mutableIntStateOf(0)
    private var manualScrollState = mutableIntStateOf(0)
    private var startedState = mutableIntStateOf(0)

    val isStarted: Boolean get() = startedState.intValue != 0

    var onManualScroll: ((Int) -> Unit)? = null

    val isPaused: Boolean get() = pausedState.value
    val isFinishRequested: Boolean get() = finishState.value
    val isCancelRequested: Boolean get() = cancelState.value

    fun showToolbar(
        context: Context,
        onCancel: () -> Unit,
        onStart: (() -> Unit)? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showToolbar(context, onCancel, onStart) }
            return
        }
        pausedState.value = false
        finishState.value = false
        cancelState.value = false
        startedState.intValue = 0
        frameCountState.intValue = 0
        manualScrollState.intValue = 0
        onManualScroll = null
        dismissToolbar()
        val host = OverlayComposeDialogHost(context, fullScreen = false)
        toolbarHost = host
        host.show(
            onBackPressed = {
                cancelState.value = true
                onCancel()
                dismissToolbar()
                true
            },
        ) {
            OverlayAwareModuleTheme {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (onStart != null && !isStarted) {
                        TextButton(
                            onClick = {
                                startedState.intValue = 1
                                onStart()
                            },
                        ) { Text(stringResource(R.string.long_screenshot_start)) }
                        TextButton(
                            onClick = {
                                cancelState.value = true
                                onCancel()
                                dismissToolbar()
                            },
                        ) { Text(stringResource(android.R.string.cancel)) }
                    } else {
                    TextButton(onClick = { pausedState.value = !pausedState.value }) {
                        Text(
                            text = if (pausedState.value) {
                                stringResource(R.string.long_screenshot_resume)
                            } else {
                                stringResource(R.string.long_screenshot_pause)
                            },
                        )
                    }
                    TextButton(
                        onClick = {
                            manualScrollState.intValue = -1
                            onManualScroll?.invoke(-1)
                        },
                    ) { Text(stringResource(R.string.long_screenshot_scroll_up)) }
                    TextButton(
                        onClick = {
                            manualScrollState.intValue = 1
                            onManualScroll?.invoke(1)
                        },
                    ) { Text(stringResource(R.string.long_screenshot_scroll_down)) }
                    Text(
                        text = stringResource(
                            R.string.long_screenshot_frame_count,
                            frameCountState.intValue,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(
                        onClick = {
                            finishState.value = true
                            onManualScroll?.invoke(0)
                        },
                    ) { Text(stringResource(R.string.long_screenshot_finish)) }
                    TextButton(
                        onClick = {
                            cancelState.value = true
                            onCancel()
                            dismissToolbar()
                        },
                    ) { Text(stringResource(android.R.string.cancel)) }
                    }
                }
            }
        }
    }

    fun updateFrameCount(count: Int) {
        frameCountState.intValue = count
    }

    fun suspendForCapture() {
        toolbarHost?.suspendFromWindow()
    }

    fun restoreAfterCapture() {
        if (!isFinishRequested && !isCancelRequested) toolbarHost?.restoreToWindow()
    }

    fun consumeManualScroll(): Int {
        val value = manualScrollState.intValue
        manualScrollState.intValue = 0
        return value
    }

    fun dismissToolbar() {
        runCatching { toolbarHost?.dismiss() }
        toolbarHost = null
    }

    fun showPreview(context: Context, bitmap: Bitmap) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showPreview(context, bitmap) }
            return
        }
        dismissPreview()
        val host = OverlayComposeDialogHost(context, fullScreen = true)
        previewHost = host
        host.show(
            onBackPressed = { dismissPreview(); true },
        ) {
            OverlayAwareModuleTheme {
                LongScreenshotPreview(bitmap = bitmap, onClose = { dismissPreview() })
            }
        }
    }

    fun dismissPreview() {
        runCatching { previewHost?.dismiss() }
        previewHost = null
    }
}

@Composable
private fun LongScreenshotPreview(bitmap: Bitmap, onClose: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(bitmap) {
                detectTransformGestures { _, offset, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    val scaledWidth = containerSize.width * nextScale
                    val scaledHeight =
                        containerSize.width.toFloat() * bitmap.height / bitmap.width * nextScale
                    val minX = (containerSize.width - scaledWidth).coerceAtMost(0f)
                    val minY = (containerSize.height - scaledHeight).coerceAtMost(0f)
                    scale = nextScale
                    pan = Offset(
                        x = (pan.x + offset.x).coerceIn(minX, 0f),
                        y = (pan.y + offset.y).coerceIn(minY, 0f),
                    )
                }
            }
            .clip(RoundedCornerShape(0.dp)),
    ) {
        val imageWidth = with(density) { constraints.maxWidth.toDp() }
        val imageHeight = with(density) {
            (constraints.maxWidth.toFloat() * bitmap.height / bitmap.width).toDp()
        }
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.long_screenshot_preview),
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .requiredWidth(imageWidth)
                .requiredHeight(imageHeight)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                },
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    ScreenshotStorage.saveToGallery(context, bitmap)?.let {
                        Toast.makeText(context, R.string.smart_screenshot_saved, Toast.LENGTH_SHORT).show()
                    }
                    onClose()
                }) { Text(stringResource(R.string.composite_library_save)) }
                TextButton(onClick = {
                    val uri = ScreenshotStorage.createShareUri(context, bitmap)
                    if (uri != null) ScreenshotStorage.share(context, uri)
                    onClose()
                }) { Text(stringResource(R.string.pick_result_share)) }
                TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.long_screenshot_preview_hint),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Text(
            text = "${(scale * 100).toInt()}%",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        )
    }
}
