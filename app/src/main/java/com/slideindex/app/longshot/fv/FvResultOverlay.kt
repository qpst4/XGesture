package com.slideindex.app.longshot.fv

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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.screenshot.ScreenshotStorage
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * The preview shown when a long capture finishes: the joined bitmap, pinch-zoomable and
 * pannable, with save, share and close.
 *
 * FV's result screen additionally splits the image back into pages (its `L`/`M` arrays)
 * for per-page cropping; this preview keeps the joined result and the page count, which is
 * what the capture loop hands over.
 */
internal object FvResultOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var host: OverlayComposeDialogHost? = null

    /** The preview currently on screen, so a debug action can save it without a tap. */
    private var previewContext: Context? = null
    private var previewBitmap: Bitmap? = null

    fun show(
        context: Context,
        bitmap: Bitmap,
        pages: Int,
        onClose: (() -> Unit)? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, bitmap, pages, onClose) }
            return
        }
        dismiss()
        previewContext = context
        previewBitmap = bitmap
        var closed = false
        fun close() {
            if (closed) return
            closed = true
            dismiss()
            onClose?.invoke()
        }
        val previewHost = OverlayComposeDialogHost(context, fullScreen = true)
        host = previewHost
        previewHost.show(onBackPressed = {
            close()
            true
        }) {
            OverlayAwareModuleTheme {
                FvResultPreview(bitmap = bitmap, pages = pages, onClose = { close() })
            }
        }
    }

    /**
     * Saves the preview on screen and closes it (debug hook: the save button cannot be tapped
     * reliably through adb). Returns false when there is nothing to save.
     */
    fun saveCurrent(): Boolean {
        val context = previewContext ?: return false
        val bitmap = previewBitmap ?: return false
        val uri = runCatching { ScreenshotStorage.saveToGallery(context, bitmap) }.getOrNull()
        if (uri != null) dismiss()
        return uri != null
    }

    fun dismiss() {
        runCatching { host?.dismiss() }
        host = null
        previewContext = null
        previewBitmap = null
    }

    @Composable
    private fun FvResultPreview(bitmap: Bitmap, pages: Int, onClose: () -> Unit) {
        val context = LocalContext.current
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        var scale by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = pan.x,
                        translationY = pan.y,
                    )
                    .pointerInput(Unit) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            scale = (scale * zoomChange).coerceIn(1f, 8f)
                            pan = if (scale <= 1f) Offset.Zero else pan + panChange
                        }
                    },
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 24.dp)
                    .background(Color(0xB2000000), RoundedCornerShape(28.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.fv_longshot_pages, pages) +
                        "  ${bitmap.width}×${bitmap.height}",
                    color = Color.White,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val uri = ScreenshotStorage.saveToGallery(context, bitmap)
                            Toast.makeText(
                                context,
                                if (uri != null) R.string.smart_screenshot_saved else R.string.fv_longshot_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    ) {
                        Text(stringResource(R.string.save), color = Color.White)
                    }
                    TextButton(
                        onClick = {
                            val uri = ScreenshotStorage.createShareUri(context, bitmap)
                            if (uri != null) ScreenshotStorage.share(context, uri)
                        },
                    ) {
                        Text(stringResource(R.string.pick_result_share), color = Color.White)
                    }
                    TextButton(onClick = onClose) {
                        Text(stringResource(android.R.string.cancel), color = Color.White)
                    }
                }
            }
            Text(
                text = "${(scale * 100).toInt()}%",
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            )
        }
    }
}
