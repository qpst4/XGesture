package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.LayerBackdrop

/**
 * Page-level backdrop host for standalone Activities.
 *
 * The page scaffold already records its content for the top bar. This host lets the
 * scaffold publish that same layer as [LocalMiuixPageBackdrop], so dialogs composed
 * **outside** the scaffold (a sibling `Box`, the common page structure) can use
 * `GlassDialog` without their own recording layer.
 *
 * The host also wraps the page in an outermost [Scaffold]: its popup host is what
 * `GlassDialog` renders into. Page dialogs may live outside the page scaffold (the
 * usual `Box { scaffold; dialogs }` structure); they still find the root popup host
 * here, while the recorded layer stays on the page content and never includes them.
 *
 * Pages already inside a root backdrop (MainNavHost) pass through unchanged.
 */
@Composable
fun MiuixPageBackdropHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalMiuixPageBackdrop.current != null) {
        Box(modifier = modifier.fillMaxSize()) { content() }
        return
    }
    val sink = remember { mutableStateOf<LayerBackdrop?>(null) }
    CompositionLocalProvider(
        LocalMiuixPageBackdropSink provides sink,
        LocalMiuixPageBackdrop provides sink.value,
    ) {
        // Outermost Scaffold only for the popup host (dialogs); the page keeps its own
        // Scaffold and insets, so this one draws nothing and takes no window insets.
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            Box(modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}

/** The page scaffold publishes the layer it already records for its top bar. */
internal val LocalMiuixPageBackdropSink = staticCompositionLocalOf<MutableState<LayerBackdrop?>?> { null }

/**
 * Publishes [backdrop] to the enclosing [MiuixPageBackdropHost], if any.
 *
 * Call this from every page scaffold that owns a content layer; without a host it is a
 * no-op, so pages inside MainNavHost keep using the root page backdrop.
 */
@Composable
internal fun PublishPageBackdrop(backdrop: LayerBackdrop?) {
    val sink = LocalMiuixPageBackdropSink.current ?: return
    SideEffect { sink.value = backdrop }
}
