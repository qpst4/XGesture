package com.slideindex.app.overlay

import android.os.Looper

/**
 * 悬浮球的生命周期/布局触发（从 `FloatBallOverlay` 拆出的第 4 类）。
 *
 * 覆盖：语言切换重建、布局重算、输入法高度变化。
 */
internal object FloatBallLifecycle {

    private const val CONFIG_CHANGE_RELAYOUT_DELAY_MS = 120L

    private val pendingConfigRelayout = Runnable {
        if (!FloatBallOverlay.isShowing || FloatBallOverlay.captureSuppressed) return@Runnable
        if (FloatBallOverlay.settingsState?.value == null) return@Runnable
        FloatBallOverlay.relayoutNow()
    }

    fun recreateForLocaleChange() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            FloatBallOverlay.mainHandler.post { recreateForLocaleChange() }
            return
        }
        if (!FloatBallOverlay.isShowing) return
        val hostContext = overlayHostContext() ?: return
        val settings = FloatBallOverlay.settingsState?.value ?: return
        val persistPosition = FloatBallOverlay.onPositionPersisted ?: return
        val persistSide = FloatBallOverlay.onActiveSidePersisted ?: {}
        FloatBallOverlay.dismiss()
        FloatBallOverlay.showOrUpdate(hostContext, settings, persistPosition, persistSide)
    }

    /**
     * 折叠屏展开/旋屏等配置变更时的重排入口（#151）：
     * Pixel OS 折叠屏在切内屏当帧同步改浮窗 LayoutParams / visibility 会触发 WindowManager 2-3 秒黑屏挂起，
     * 这里防抖并延后一拍再重排，避开折叠切换当帧。
     */
    fun relayoutForConfigurationChange() {
        FloatBallOverlay.mainHandler.removeCallbacks(pendingConfigRelayout)
        FloatBallOverlay.mainHandler.postDelayed(pendingConfigRelayout, CONFIG_CHANGE_RELAYOUT_DELAY_MS)
    }

    fun relayout() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            FloatBallOverlay.mainHandler.post { relayout() }
            return
        }
        if (FloatBallOverlay.captureSuppressed) return
        FloatBallOverlay.settingsState?.value ?: return
        val view = FloatBallOverlay.displayView
        if (view != null && view.isAttachedToWindow) {
            view.post { FloatBallOverlay.relayoutNow() }
        } else {
            FloatBallOverlay.relayoutNow()
        }
    }

    fun onKeyboardImeChanged() {
        if (!FloatBallOverlay.isShowing || FloatBallOverlay.isDraggingNow()) return
        relayout()
    }
}
