package com.slideindex.app.overlay.animation

/*
 * Portions derived from SideGesture (https://github.com/aaronzzx/gulugulu)
 * Licensed under Apache-2.0. Modified for com.slideindex.app.
 */

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.activeAnimationStyle
import com.slideindex.app.settings.activeWaveStyle
import com.slideindex.app.settings.primaryTriggerHandle
import com.slideindex.app.settings.triggerHandle

/**
 * 触钮手势动画浮层控制器（原生 [GestureAnimationView] 宿主）。
 *
 * 相比旧版 `ComposeView + OverlayComposeOwner + OverlayAwareModuleTheme`：
 * - 不再有 `DisposeOnDetachedFromWindow` 造成的每次按下重建 Compose 组合与二次主题重组；
 * - [attach] 后 [animationState] 立即可用（无需跨帧 `post` 重试等组合就绪）；
 * - 拖动阶段同步更新原始浮点坐标并直接 `invalidate()`，跟手性零协程延迟。
 */
class GestureAnimationOverlayController(
    val side: PanelSide,
) {
    private var animationView: GestureAnimationView? = null
    private var parent: ViewGroup? = null
    private var pendingSettings: AppSettings? = null
    private var pendingHandleId: String? = null
    private var appContext: Context? = null
    var onSettled: (() -> Unit)? = null
        set(value) {
            field = value
            animationView?.animationState?.onSettled = value
        }

    val animationState: GestureAnimationState?
        get() = animationView?.animationState

    val isSettling: Boolean
        get() = animationView?.animationState?.isSettling == true

    val isAttached: Boolean
        get() = animationView?.parent != null

    fun applySettings(settings: AppSettings, handleId: String? = null) {
        pendingSettings = settings
        pendingHandleId = handleId
        animationView?.let { view ->
            view.updateStyle(
                enabled = settings.gestureHintEnabled,
                style = settings.activeAnimationStyle(),
            )
            applySettingsToState(view.animationState, settings, handleId)
        }
    }

    fun attach(parent: ViewGroup, context: Context) {
        appContext = context.applicationContext
        this.parent = parent

        val view = animationView ?: GestureAnimationView(context, side).also { created ->
            created.animationState.onSettled = onSettled
            animationView = created
        }

        if (view.parent !== parent) {
            (view.parent as? ViewGroup)?.removeView(view)
            parent.addView(
                view,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        // 只在"不是最后一个子 View"时才提层，避免 bringToFront() 无条件 remove+add+requestLayout。
        val host = view.parent as? ViewGroup
        if (host != null && (host.childCount == 0 || host.getChildAt(host.childCount - 1) !== view)) {
            view.bringToFront()
        }

        view.z = GESTURE_ANIMATION_Z_INDEX

        pendingSettings?.let { settings ->
            applySettings(settings, pendingHandleId)
        }
    }

    fun attach(context: Context) {
        val host = parent
        if (host != null) {
            attach(host, context)
            return
        }
        appContext = context.applicationContext
    }

    fun show() = Unit

    fun hide() {
        animationView?.animationState?.cancelSilently()
    }

    fun hideAfterGesture() = Unit

    fun detach() {
        hide()
        val view = animationView ?: return
        runCatching { (view.parent as? ViewGroup)?.removeView(view) }
        animationView = null
        parent = null
    }

    private fun applySettingsToState(
        state: GestureAnimationState,
        settings: AppSettings,
        handleId: String? = null,
    ) {
        val handle = if (handleId != null) {
            settings.triggerHandle(side, handleId) ?: settings.primaryTriggerHandle(side)
        } else {
            settings.primaryTriggerHandle(side)
        }
        val d = density()
        state.shortTriggerDistancePx = handle.shortSwipeDistanceDp * d
        state.longTriggerDistancePx = handle.longSwipeDistanceDp * d
        state.hintFingerOffsetPx = settings.gestureHintFingerOffsetDp * d
        state.applyWaveStyle(settings.activeWaveStyle())
    }

    private fun density(): Float =
        appContext?.resources?.displayMetrics?.density ?: 3f

    private companion object {
        private const val GESTURE_ANIMATION_Z_INDEX = 40f
    }
}

object GestureAnimationOverlayRegistry {
    private val controllers = mutableMapOf<PanelSide, GestureAnimationOverlayController>()

    fun controller(side: PanelSide): GestureAnimationOverlayController =
        controllers.getOrPut(side) { GestureAnimationOverlayController(side) }

    fun isAnySettling(): Boolean = controllers.values.any { it.isSettling }

    fun detachAll() {
        controllers.values.forEach { it.detach() }
        controllers.clear()
    }
}
