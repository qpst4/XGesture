package com.slideindex.app.overlay



import android.content.Context

import android.graphics.PixelFormat


import android.os.Handler

import android.os.Looper

import android.util.Log

import android.view.Gravity

import android.view.KeyEvent

import android.view.View

import android.view.WindowManager

import kotlin.math.roundToInt

import androidx.compose.runtime.Composable

import androidx.compose.ui.platform.ComposeView






class OverlayComposeDialogHost(

    context: Context,

    private val applyTheme: @Composable (@Composable () -> Unit) -> Unit = { content ->
        val wrapper = OverlayHostRuntime.themeWrapper
        if (wrapper != null) wrapper.wrap(content) else content()
    },

    private val fullScreen: Boolean = true,

    /** 非全屏时的窗口重力；长截图工具条用底部居中。 */
    private val gravity: Int = Gravity.CENTER,

    /** 非全屏时的纵向偏移（dp），便于紧贴胶囊挂系统模糊而不在 Compose 内留透明 padding。 */
    private val yOffsetDp: Int = 0,

    /** 窗口级跨窗模糊半径（dp，0 = 不糊）；运行中改走 [setWindowBlurRadiusDp]。 */
    windowBlurRadiusDp: Int = 0,

    /** 是否接收触摸与焦点；为 false 时透传所有点击/滑动给下层应用（用于只读参考框）。 */
    private val touchable: Boolean = true,

    /** false 时只收触摸、不抢焦点（长截图采集态的小把手窗）。 */
    private val focusable: Boolean = true,

    /** 非全屏小窗的初始屏幕坐标偏移（px）。 */
    initialXOffsetPx: Int = 0,
    initialYOffsetPx: Int = 0,

) {

    private var windowOffsetXPx: Int = initialXOffsetPx
    private var windowOffsetYPx: Int = initialYOffsetPx

    private val appContext: android.app.Application =
        context.applicationContext as android.app.Application

    /**
     * 当前窗口级模糊半径（dp）。
     *
     * 是可变的：宿主挂的多是**常驻窗**（记一条编辑窗、快捷启动器…），用户可能在窗开着时改
     * 「侧边面板模糊」/「全屏背景与遮罩」，[setWindowBlurRadiusDp] 要能原地更新。
     */
    private var blurRadiusDp: Int = windowBlurRadiusDp.coerceAtLeast(0)

    private fun themedContext(): Context = OverlayCompose.themedContext(appContext)

    private val mainHandler = Handler(Looper.getMainLooper())



    private var owner: OverlayComposeOwner? = null

    private var composeView: ComposeView? = null

    private var layoutParams: WindowManager.LayoutParams? = null

    private var detachedFromWindow = false

    private var backPressedHandler: (() -> Boolean)? = null

    private var onDismissCallback: (() -> Unit)? = null



    val isShowing: Boolean get() = composeView != null



    fun show(

        onBackPressed: (() -> Boolean)? = null,

        onDismiss: (() -> Unit)? = null,

        content: @Composable () -> Unit

    ) {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { show(onBackPressed, onDismiss, content) }

            return

        }

        val windowManager = windowManager() ?: return

        dismiss()

        backPressedHandler = onBackPressed

        onDismissCallback = onDismiss

        val dialogOwner = OverlayComposeOwner()

        owner = dialogOwner

        val view = OverlayCompose.createComposeView(themedContext(), dialogOwner).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            defaultFocusHighlightEnabled = false

            setOnKeyListener { _, keyCode, event ->

                if (keyCode != KeyEvent.KEYCODE_BACK || event.action != KeyEvent.ACTION_UP) {

                    return@setOnKeyListener false

                }

                if (backPressedHandler?.invoke() == true) {

                    true

                } else {

                    dismiss()

                    true

                }

            }

            setContent {

                applyTheme(content)

            }

        }

        val params = buildLayoutParams()

        val added = runCatching {

            OverlayWindowGuard.addView(windowManager, view, params, "compose-dialog")

            composeView = view

            layoutParams = params

            detachedFromWindow = false

        }.onFailure { error ->

            Log.e(TAG, "Failed to show overlay dialog", error)

            owner?.destroy()

            owner = null

            backPressedHandler = null

            onDismissCallback = null

        }.isSuccess

        if (!added) return

        if (focusable) view.requestFocus()
    }

    /** 移动非全屏小窗（不重建窗口，长截图把手跟随选区边界）。 */
    fun setWindowPosition(xOffsetPx: Int, yOffsetPx: Int) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setWindowPosition(xOffsetPx, yOffsetPx) }
            return
        }
        windowOffsetXPx = xOffsetPx
        windowOffsetYPx = yOffsetPx
        val params = layoutParams ?: return
        val view = composeView ?: return
        val wm = windowManager() ?: return
        params.x = xOffsetPx
        params.y = yOffsetPx + (yOffsetDp * appContext.resources.displayMetrics.density).toInt()
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 透出根 View，供需要发起系统拖拽的调用方（智能截图的「长按拖出」）使用。 */
    val rootView: View? get() = composeView

    /**
     * 拖拽期间让出触摸：隐藏整屏浮层并置 `FLAG_NOT_TOUCHABLE`。
     *
     * 整屏可触摸的浮层如果还在，系统拖拽的落点会被自己接住，手指下面的 App 永远收不到投放
     * （全局复制 `hideForDragFlow` 的注释记录过同一个坑）。
     *
     * 不能改用 [suspendFromWindow]：它会把 View 从 WindowManager 摘掉，可能直接终止拖拽会话。
     * 恢复时只还原可见性与触摸标志，Compose 组合保持不变。
     */
    fun setDragHidden(hidden: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setDragHidden(hidden) }
            return
        }
        val view = composeView ?: return
        val params = layoutParams ?: return
        val windowManager = windowManager() ?: return
        if (detachedFromWindow) return
        runCatching {
            if (hidden) {
                view.visibility = View.INVISIBLE
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                view.visibility = View.VISIBLE
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            windowManager.updateViewLayout(view, params)
            if (!hidden) view.requestFocus()
        }.onFailure { error -> Log.e(TAG, "setDragHidden($hidden) failed", error) }
    }

    /** Keep the dialog layout updated without destroying ComposeView hierarchy. */
    fun bringToFront() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { bringToFront() }
            return
        }
        val windowManager = windowManager() ?: return
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (detachedFromWindow) return
        runCatching {
            windowManager.updateViewLayout(view, params)
            // IME 弹出会触发 syncOverlayDialogZOrder → bringToFront；若子 View（如搜索框）
            // 已持有焦点，根 View 再 requestFocus 会抢走焦点并立刻收起输入法。
            val focused = view.findFocus()
            if (focused == null || focused === view) {
                view.requestFocus()
            }
        }.onFailure { error -> Log.e(TAG, "Failed to bring overlay dialog to front", error) }
    }



    fun requestFocus() {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { requestFocus() }

            return

        }

        composeView?.requestFocus()

    }

    /**
     * 原地改窗口级跨窗模糊（dp；0 = 关）。
     *
     * 走系统 `FLAG_BLUR_BEHIND`（见 [applyWindowBlur]），只影响**这一扇窗的背后**，
     * 窗内内容保持清晰 —— 所以它是"给居中浮窗补背景虚化"的正确工具，而不是在窗里再画一层糊图。
     *
     * 必须在窗已挂上时调用才有效果；窗没挂上时只记住值，等下一次 [show] 生效
     * （[buildLayoutParams] 会带上它）。
     */
    fun setWindowBlurRadiusDp(radiusDp: Int) {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { setWindowBlurRadiusDp(radiusDp) }

            return

        }

        blurRadiusDp = radiusDp.coerceAtLeast(0)

        val view = composeView ?: return

        val params = layoutParams ?: return

        val wm = windowManager() ?: return

        if (detachedFromWindow) return

        applyWindowBlur(params, blurRadiusDp)

        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { error -> Log.e(TAG, "Failed to update window blur", error) }

    }

    /**
     * 把"要不要糊、糊多强"落到窗口参数上。
     *
     * 与面板窗（`OverlayFullScreenPanelHost.updateBackgroundBlur`）同一套语义：
     * 半径 > 0 **且**系统允许跨窗模糊（[OverlayBlurGate]）才挂 flag；否则清掉并留 0，
     * 调用方自己退化成"只压暗"。
     */
    private fun applyWindowBlur(params: WindowManager.LayoutParams, radiusDp: Int) {

        val wantsBlur = radiusDp > 0 && OverlayBlurGate.isSystemBlurEnabled(windowManager())

        if (wantsBlur) {

            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND

            val density = appContext.resources.displayMetrics.density

            val rawBlurPx = (radiusDp * density).roundToInt()

            params.setBlurBehindRadius(rawBlurPx.coerceIn(1, MAX_BLUR_BEHIND_PX))

        } else {

            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()

            params.setBlurBehindRadius(0)

        }

    }



    fun dismiss() {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { dismiss() }

            return

        }

        val view = composeView ?: return

        windowManager()?.let { wm ->

            runCatching { wm.removeView(view) }

        }

        owner?.destroy()

        composeView = null

        layoutParams = null

        detachedFromWindow = false
        view.requestFocus()
        owner = null

        backPressedHandler = null

        val dismissCb = onDismissCallback

        onDismissCallback = null

        dismissCb?.invoke()

    }



    /** Detach overlay from [WindowManager] while keeping Compose state (visibility alone is unreliable). */

    fun suspendFromWindow() {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { suspendFromWindow() }

            return

        }

        val view = composeView ?: return

        if (detachedFromWindow) return

        windowManager()?.let { wm ->

            runCatching { wm.removeView(view) }

                .onFailure { error -> Log.e(TAG, "Failed to suspend overlay dialog", error) }

        }

        detachedFromWindow = true

    }



    fun restoreToWindow() {

        if (Looper.myLooper() != Looper.getMainLooper()) {

            mainHandler.post { restoreToWindow() }

            return

        }

        val windowManager = windowManager() ?: return

        val view = composeView ?: return

        val params = layoutParams ?: return

        if (!detachedFromWindow) return

        runCatching {

            OverlayWindowGuard.addView(windowManager, view, params, "compose-dialog-restore")

        }.onFailure { error -> Log.e(TAG, "Failed to restore overlay dialog", error) }

        detachedFromWindow = false

    }



    @Deprecated("Use suspendFromWindow / restoreToWindow", ReplaceWith("suspendFromWindow()"))

    fun setVisible(visible: Boolean) {

        if (visible) restoreToWindow() else suspendFromWindow()

    }

    /**
     * Hides the content without removing the window.
     *
     * Removing and re-adding a focusable window makes the app underneath lose focus,
     * which stops flicks and animations; a long-screenshot capture bar must disappear
     * from the frame without that side effect.
     */
    fun setContentAlpha(alpha: Float) {
        composeView?.alpha = alpha.coerceIn(0f, 1f)
    }



    private fun buildLayoutParams(): WindowManager.LayoutParams {

        val host = overlayHostContext() ?: appContext

        val hostGravity = gravity
        val baseFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        val flags = if (touchable) {
            if (focusable) baseFlags else baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        return WindowManager.LayoutParams(

            if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,

            if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,

            OverlayWindowTypes.overlayWindowType(host),

            flags,

            PixelFormat.TRANSLUCENT

        ).apply {

            gravity = if (fullScreen) Gravity.TOP or Gravity.START else hostGravity

            if (!fullScreen && yOffsetDp != 0) {
                y = (yOffsetDp * host.resources.displayMetrics.density).toInt()
            }
            if (!fullScreen) {
                x = windowOffsetXPx
                y = windowOffsetYPx + y
            }

            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES

        }.also { params ->

            // 窗口级模糊必须在 addView 之前写进参数：挂上之后再改要走 updateViewLayout。
            applyWindowBlur(params, blurRadiusDp)

        }

    }



    private fun overlayHostContext(): Context? = OverlayHostRuntime.accessibilityHostContext?.invoke()



    private fun windowManager(): WindowManager? {

        val host = overlayHostContext() ?: run {

            Log.e(TAG, "Cannot show overlay dialog: accessibility service not connected")

            return null

        }

        return host.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    }



    companion object {

        private const val TAG = "OverlayComposeDialogHost"

        /**
         * `setBlurBehindRadius` 的上限（px）：与面板窗同一条 clamp（面板也是 80），
         * 免得同一档设置在不同浮层上糊出两种浓度。
         */
        private const val MAX_BLUR_BEHIND_PX = 80

    }

}
