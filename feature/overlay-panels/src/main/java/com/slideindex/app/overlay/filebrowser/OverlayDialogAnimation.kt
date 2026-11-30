package com.slideindex.app.overlay.filebrowser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

/**
 * Keeps an in-page overlay dialog composed while it fades out.
 *
 * These file-browser dialogs are page overlays rather than [androidx.compose.ui.window.Dialog]
 * windows, so they need their own exit animation. Callers must keep passing the last data while
 * [show] is false, then clear it in [onDismissFinished].
 */
@Composable
internal fun OverlayDialogAnimation(
    show: Boolean,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = show,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(160)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) { content() }
    }
    LaunchedEffect(show) {
        if (!show) {
            delay(180)
            onDismissFinished?.invoke()
        }
    }
}
