package com.slideindex.app.longshot.fv

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * The corner preview FV shows while a long capture is running: a 120dp thumbnail of what has
 * been joined so far (`MultiCapturePanel.Z0` creates the ImageView at 120dp with
 * `capture_thumbnail_bg`; `D1` keeps it updated with the accumulated bitmap), placed at the
 * top end of the screen and draggable (`g.onTouch` -> `F1`). Tapping it opens the result view
 * and the capture resumes when it is closed.
 */
internal object FvThumbnailOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var host: OverlayComposeDialogHost? = null
    private var image = mutableStateOf<Bitmap?>(null)

    fun show(context: Context, onClick: () -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, onClick) }
            return
        }
        dismiss()
        image = mutableStateOf(null)
        val thumbnailHost = OverlayComposeDialogHost(
            context = context,
            fullScreen = false,
            gravity = android.view.Gravity.TOP or android.view.Gravity.END,
        )
        host = thumbnailHost
        thumbnailHost.show(onBackPressed = null) {
            OverlayAwareModuleTheme {
                FvThumbnail(image.value, onClick)
            }
        }
    }

    /** Replaces the thumbnail; the bitmap is the accumulated image, not a copy. */
    fun update(bitmap: Bitmap) {
        image.value = bitmap
    }

    /** Hides the thumbnail without touching the window: it must not appear in a frame. */
    fun hideForCapture() {
        runCatching { host?.setContentAlpha(0f) }
    }

    fun showAfterCapture() {
        runCatching { host?.setContentAlpha(1f) }
    }

    fun dismiss() {
        runCatching { host?.dismiss() }
        host = null
        image = mutableStateOf(null)
    }

    @Composable
    private fun FvThumbnail(bitmap: Bitmap?, onClick: () -> Unit) {
        // A long capture is a vertical strip, so the frame is a vertical rectangle and the
        // whole image is fitted inside it instead of being cropped to a square.
        Box(
            modifier = Modifier
                .padding(top = 12.dp, end = 12.dp)
                .size(width = THUMBNAIL_WIDTH_DP.dp, height = THUMBNAIL_HEIGHT_DP.dp)
                .background(Color(0x66000000), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(10.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .padding(4.dp)
                        .fillMaxSize()
                        .background(Color.Black, RoundedCornerShape(7.dp)),
                )
            }
        }
    }

    private const val THUMBNAIL_WIDTH_DP = 84
    private const val THUMBNAIL_HEIGHT_DP = 140
}
