package com.slideindex.app.longshot.fv

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.setupBackgroundBlur
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.roundToInt

/**
 * The floating bar shown while pages are being captured.
 */
internal object FvCaptureBar {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var host: OverlayComposeDialogHost? = null
    private var pagesState = mutableIntStateOf(0)
    private var blurEnabled = false
    private var barDensity = 1f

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
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val useBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (wm?.isCrossWindowBlurEnabled == true)
        val density = context.resources.displayMetrics.density
        blurEnabled = useBlur
        barDensity = density

        val barHost = OverlayComposeDialogHost(
            context = context,
            fullScreen = false,
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL,
            yOffsetDp = 24,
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
                    hasBlurBackdrop = useBlur,
                    onAddPage = onAddPage,
                    onFinish = onFinish,
                    onCancel = onCancel,
                )
            }
        }
        if (useBlur) {
            barHost.rootView?.let { root ->
                setupBackgroundBlur(
                    view = root,
                    cornerRadiusPx = 28f * density,
                    blurRadiusPx = (22f * density).roundToInt(),
                    tintColor = 0x881C2029.toInt(),
                )
            }
        }
    }

    fun updatePages(count: Int) {
        pagesState.intValue = count
    }

    /** Hides the bar without touching the window: removing it would change focus. */
    fun hideForCapture() {
        runCatching {
            host?.rootView?.let { root ->
                root.background = null
                root.visibility = View.INVISIBLE
            }
            host?.setContentAlpha(0f)
        }
    }

    fun showAfterCapture() {
        runCatching {
            host?.rootView?.let { root ->
                root.visibility = View.VISIBLE
                if (blurEnabled) {
                    setupBackgroundBlur(
                        view = root,
                        cornerRadiusPx = 28f * barDensity,
                        blurRadiusPx = (22f * barDensity).roundToInt(),
                        tintColor = 0x881C2029.toInt(),
                    )
                }
            }
            host?.setContentAlpha(1f)
        }
    }

    fun dismiss() {
        runCatching { host?.dismiss() }
        host = null
    }

    @Composable
    private fun FvCaptureBarContent(
        mode: FvLongShotMode,
        pages: Int,
        hasBlurBackdrop: Boolean,
        onAddPage: () -> Unit,
        onFinish: () -> Unit,
        onCancel: () -> Unit,
    ) {
        val shape = RoundedCornerShape(28.dp)
        Row(
            modifier = Modifier
                .clip(shape)
                .background(if (hasBlurBackdrop) Color.Transparent else Color(0xB81E222B))
                .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.fv_longshot_pages, pages),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 4.dp),
                maxLines = 1,
            )
            if (mode == FvLongShotMode.MANUAL || mode == FvLongShotMode.SEMI_AUTO) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(onClick = onAddPage),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.fv_longshot_add_page),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E78FF))
                    .clickable(onClick = onFinish),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(R.string.fv_longshot_finish),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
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
}
