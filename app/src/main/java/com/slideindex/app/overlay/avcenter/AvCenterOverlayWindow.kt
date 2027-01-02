package com.slideindex.app.overlay.avcenter

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayViewBackHandler
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.overlay.overlayHostContext
import com.slideindex.app.overlay.panels.PanelFloatBallHooks
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.util.PermissionHelper

enum class AvCenterTab(val index: Int) {
    AUDIO(0),
    DISPLAY(1),
    ;

    companion object {
        fun fromIndex(raw: Int): AvCenterTab =
            entries.firstOrNull { it.index == raw } ?: AUDIO
    }
}

private const val SCRIM_ANIM_MS = 180

/**
 * 音视控制中心（双 Tab：声音 / 显示）悬浮大面板。
 *
 * 严格遵守悬浮窗层级红线（AGENTS.md §九）：
 * 常规显隐只切换 `View.VISIBLE` / `View.GONE` 复用同一窗口，避免高频 `removeView + addView`
 * 破坏同 `windowType` 的 Z-order；仅在宿主销毁/彻底释放时执行 `destroy()`。
 */
object AvCenterOverlayWindow {
    private const val TAG = "AvCenterOverlay"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val attachment = WindowAttachment(TAG)

    private var windowManager: WindowManager? = null
    private var composeViewRef = java.lang.ref.WeakReference<ComposeView>(null)
    private var composeView: ComposeView?
        get() = composeViewRef.get()
        set(value) {
            composeViewRef = java.lang.ref.WeakReference(value)
        }
    private var owner: OverlayComposeOwner? = null
    private var backHandler: OverlayViewBackHandler? = null
    private var screenOffUnregister: (() -> Unit)? = null
    private val visibilityState = MutableTransitionState(false)
    private val activeTabState = mutableStateOf(AvCenterTab.AUDIO)

    val isShowing: Boolean
        get() = composeView?.visibility == View.VISIBLE && visibilityState.targetState

    fun show(context: Context, initialTab: AvCenterTab = AvCenterTab.AUDIO): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            var ok = false
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                ok = show(context, initialTab)
                latch.countDown()
            }
            runCatching { latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
            return ok
        }
        if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
            Log.w(TAG, "show: accessibility service not enabled")
            return false
        }
        val host = overlayHostContext() ?: run {
            Log.w(TAG, "show: accessibility host not connected")
            return false
        }
        val existing = composeView
        if (existing != null) {
            val hostChanged = existing.context !== host &&
                existing.context.applicationContext !== host.applicationContext
            val windowStale = !attachment.isAttached ||
                attachment.attachedView !== existing ||
                !existing.isAttachedToWindow
            if (hostChanged || windowStale) {
                if (windowStale) {
                    Log.w(TAG, "show: stale overlay view, recreating")
                }
                destroy()
            }
        }
        if (!ensureWindow(host)) return false

        activeTabState.value = initialTab
        visibilityState.targetState = true
        composeView?.visibility = View.VISIBLE
        screenOffUnregister?.invoke()
        screenOffUnregister = PanelRuntimeHooks.registerScreenOffDismiss?.invoke(host) { dismiss() }
        PanelRuntimeHooks.onContentPanelShown?.invoke()
        PanelFloatBallHooks.scheduleChromeAbovePanels?.invoke(220L)
        composeView?.requestFocus()
        return true
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        val view = composeView ?: return
        if (view.visibility != View.VISIBLE && !visibilityState.targetState) return
        visibilityState.targetState = false
        screenOffUnregister?.invoke()
        screenOffUnregister = null
        PanelRuntimeHooks.onContentPanelHidden?.invoke()
    }

    fun destroy() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { destroy() }
            return
        }
        visibilityState.targetState = false
        screenOffUnregister?.invoke()
        screenOffUnregister = null
        backHandler?.detach()
        backHandler = null
        val view = composeView
        val dialogOwner = owner
        composeView = null
        owner = null
        windowManager = null
        attachment.detach(immediate = true)
        OverlayCompose.teardownOverlayCompose(view, dialogOwner)
    }

    fun handleBack(): Boolean {
        if (!isShowing) return false
        dismiss()
        return true
    }

    private fun ensureWindow(host: Context): Boolean {
        if (composeView != null) return true
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        windowManager = wm
        val themedContext = OverlayCompose.themedContext(host)
        val composeOwner = OverlayComposeOwner()
        owner = composeOwner

        val view = OverlayCompose.createComposeView(themedContext, composeOwner).apply {
            visibility = View.GONE
            val hostView = this
            setContent {
                val rootContent: @Composable () -> Unit = {
                    OverlayAwareModuleTheme {
                        AvCenterOverlayRoot(
                            visibilityState = visibilityState,
                            activeTab = activeTabState.value,
                            onSelectTab = { activeTabState.value = it },
                            onDismiss = { dismiss() },
                            onExitFinished = {
                                if (!visibilityState.targetState) hostView.visibility = View.GONE
                            },
                        )
                    }
                }
                PanelRuntimeHooks.appDependenciesWrapper?.content(rootContent) ?: rootContent()
            }
        }
        composeView = view
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) {
                if (composeView !== v) return
                Log.w(TAG, "overlay window detached; resetting so it can be reopened")
                mainHandler.post {
                    if (composeView === v) destroy()
                }
            }
        })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.contentPanelWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = TAG
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        backHandler = OverlayViewBackHandler(view) { handleBack() }.also { it.attach() }
        if (!attachment.attach(WindowAttachment.fromWindowManager(wm), view, params)) {
            backHandler?.detach()
            backHandler = null
            composeView = null
            owner = null
            windowManager = null
            OverlayCompose.teardownOverlayCompose(view, composeOwner)
            return false
        }
        return true
    }
}

@Composable
private fun AvCenterOverlayRoot(
    visibilityState: MutableTransitionState<Boolean>,
    activeTab: AvCenterTab,
    onSelectTab: (AvCenterTab) -> Unit,
    onDismiss: () -> Unit,
    onExitFinished: () -> Unit,
) {
    val dismissInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val transition = updateTransition(visibilityState, label = "AvCenterVisibility")
    val scrimAlpha = transition.animateFloat(
        transitionSpec = { tween(SCRIM_ANIM_MS) },
        label = "avCenterScrimAlpha",
    ) { visible -> if (visible) 1f else 0f }
    val cardAlpha = transition.animateFloat(
        transitionSpec = { tween(SCRIM_ANIM_MS) },
        label = "avCenterCardAlpha",
    ) { visible -> if (visible) 1f else 0f }
    val cardScale = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.85f, stiffness = 480f)
            } else {
                tween(140)
            }
        },
        label = "avCenterCardScale",
    ) { visible -> if (visible) 1f else 0.94f }
    val isVisible = transition.currentState || transition.targetState

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimAlpha.value }
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = dismissInteraction,
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .clickable(
                            interactionSource = cardInteraction,
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AvCenterContent(
                        activeTab = activeTab,
                        onSelectTab = onSelectTab,
                        onDismiss = onDismiss,
                        cardAlpha = { cardAlpha.value },
                    )
                }
            }
        } else {
            LaunchedEffect(Unit) {
                onExitFinished()
            }
        }
    }
}
