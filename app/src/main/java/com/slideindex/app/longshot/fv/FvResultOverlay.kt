package com.slideindex.app.longshot.fv

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.longshot.port.storage.CaptureFiles
import com.slideindex.app.longshot.port.ui.EditActivity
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
        captureDir: String? = null,
        onClose: (() -> Unit)? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, bitmap, pages, captureDir, onClose) }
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
                FvResultPreview(
                    bitmap = bitmap,
                    pages = pages,
                    captureDir = captureDir,
                    onClose = { close() },
                )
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
    private fun FvResultPreview(
        bitmap: Bitmap,
        pages: Int,
        captureDir: String?,
        onClose: () -> Unit,
    ) {
        val context = LocalContext.current
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        var scale by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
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
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xB81E222B))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.fv_longshot_pages, pages) +
                        "  ·  ${bitmap.width}×${bitmap.height}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E78FF))
                            .clickable {
                                val uri = ScreenshotStorage.saveToGallery(context, bitmap)
                                Toast.makeText(
                                    context,
                                    if (uri != null) R.string.smart_screenshot_saved else R.string.fv_longshot_failed,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = stringResource(R.string.save),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable {
                                val uri = ScreenshotStorage.createShareUri(context, bitmap)
                                if (uri != null) ScreenshotStorage.share(context, uri)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.pick_result_share),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (captureDir != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    onClose()
                                    val files = CaptureFiles.open(captureDir)
                                    context.startActivity(
                                        EditActivity.intent(context, files)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = stringResource(R.string.fv_longshot_adjust_stitch),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(android.R.string.cancel),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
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
