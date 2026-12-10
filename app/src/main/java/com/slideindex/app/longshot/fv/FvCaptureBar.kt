package com.slideindex.app.longshot.fv

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * The floating bar shown while pages are being captured.
 *
 * In FV this is two separate windows: a big "add page" button at the bottom and a
 * "done" button at the top left. Here they are merged into one compact bar so the state
 * is visible at a glance: page count, add page (manual/semi), finish, cancel.
 * In [FvLongShotMode.FULL_AUTO] the loop scrolls by itself, so the bar only offers stop
 * and finish.
 */
internal object FvCaptureBar {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var host: OverlayComposeDialogHost? = null
    private var pagesState = mutableIntStateOf(0)

    fun show(
        context: Context,
        mode: FvLongShotMode,
        onAddPage: () -> Unit,
        onFinish: () -> Unit,
        onCancel: () -> Unit,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, mode, onAddPage, onFinish, onCancel) }
            return
        }
        dismiss()
        pagesState = mutableIntStateOf(0)
        val barHost = OverlayComposeDialogHost(
            context = context,
            fullScreen = false,
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL,
        )
        host = barHost
        barHost.show(onBackPressed = {
            onCancel()
            true
        }) {
            OverlayAwareModuleTheme {
                FvCaptureBarContent(
                    mode = mode,
                    pages = pagesState.intValue,
                    onAddPage = onAddPage,
                    onFinish = onFinish,
                    onCancel = onCancel,
                )
            }
        }
    }

    fun updatePages(count: Int) {
        pagesState.intValue = count
    }

    /** Hides the bar so it does not end up inside the next frame. */
    fun suspendForCapture() {
        runCatching { host?.suspendFromWindow() }
    }

    fun restoreAfterCapture() {
        runCatching { host?.restoreToWindow() }
    }

    fun dismiss() {
        runCatching { host?.dismiss() }
        host = null
    }

    @Composable
    private fun FvCaptureBarContent(
        mode: FvLongShotMode,
        pages: Int,
        onAddPage: () -> Unit,
        onFinish: () -> Unit,
        onCancel: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 28.dp)
                .background(Color(0xB2000000), RoundedCornerShape(28.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.fv_longshot_pages, pages),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            if (mode == FvLongShotMode.MANUAL || mode == FvLongShotMode.SEMI_AUTO) {
                TextButton(onClick = onAddPage) {
                    Text(stringResource(R.string.fv_longshot_add_page), color = Color.White)
                }
            }
            TextButton(onClick = onFinish) {
                Text(stringResource(R.string.fv_longshot_finish), color = Color.White)
            }
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel), color = Color.White)
            }
        }
    }
}
