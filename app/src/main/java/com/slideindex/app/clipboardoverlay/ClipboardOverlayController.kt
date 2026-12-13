package com.slideindex.app.clipboardoverlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.WindowInsets
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardPayload
import com.slideindex.app.overlay.PickResultFromHistoryCoordinator
import com.slideindex.app.overlay.share.ShareSheetLauncher
import java.util.concurrent.Executors

/**
 * Port of AOSP `ClipboardOverlayController`, rewritten onto public WindowManager APIs.
 */
internal class ClipboardOverlayController(
    private val context: Context,
    private val view: ClipboardOverlayView,
    private val onRemoved: () -> Unit,
    private val onWindowDragStart: () -> Unit = {},
    private val onWindowDrag: (Float, Float) -> Unit = { _, _ -> },
    private val onWindowDragEnd: () -> Unit = {},
    /** 入场动画结束：卡片已经真的可见，可以放开触摸了。 */
    private val onEntered: () -> Unit = {},
    /** 开始退场（淡出 / 左滑关闭）：立刻停止吃触摸，并挂强制摘窗兜底。 */
    private val onExitStarted: () -> Unit = {},
) : ClipboardOverlayView.ClipboardOverlayCallbacks {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var bgExecutor = Executors.newSingleThreadExecutor()
    private val timeoutRunnable = Runnable { animateOut() }

    private var clipboardModel: ClipboardModel? = null
    private var clipboardPayload: ClipboardPayload? = null
    private var enterAnimator: Animator? = null
    private var exitAnimator: Animator? = null
    private var isMinimized = false
    private var showingUi = false
    private var onShareTapped: (() -> Unit)? = null
    private var onRemoteCopyTapped: (() -> Unit)? = null
    private var onPreviewTapped: (() -> Unit)? = null
    private var closeDialogsReceiver: BroadcastReceiver? = null
    private var removed = false
    private var renderedModel: ClipboardModel? = null
    private var renderToken = 0

    init {
        view.setCallbacks(this)
        view.setInsets(currentInsets(), context.resources.configuration.orientation)
        closeDialogsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS == intent.action) {
                    animateOut()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            closeDialogsReceiver,
            IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun setClipData(payload: ClipboardPayload) {
        // 已经 hide 过的 controller 不能再干活：窗口的 doOnLayout 会晚于 hideImmediate 到达，
        // 那时 bgExecutor 已 shutdown，execute 会直接 RejectedExecutionException 崩主线程。
        if (removed) return
        val model = ClipboardModel.fromPayload(context, payload)
        clipboardPayload = payload
        val wasExiting = exitAnimator?.isRunning == true
        if (wasExiting) exitAnimator?.cancel()
        val matches = model.dataMatches(clipboardModel)
        val shouldAnimate = !matches || wasExiting
        clipboardModel = model
        // 内容没变（且不在退场动画中）时不重绘：只续命。
        // 重绘会再跑一次 classify 并往 action 行追加一颗 chip，重复上报时就会叠出两个按钮。
        if (shouldAnimate) {
            reset()
            if (shouldShowMinimized(currentInsets())) {
                isMinimized = true
                view.setMinimized(true)
                animateIn()
            } else {
                setExpandedView { animateIn() }
            }
            view.announceForAccessibility(getAccessibilityAnnouncement(model.type))
        }
        resetTimeout()
    }

    fun onWindowInsetsChanged(insets: WindowInsets) {
        view.setInsets(insets, context.resources.configuration.orientation)
        if (shouldShowMinimized(insets) && !isMinimized) {
            isMinimized = true
            view.setMinimized(true)
        } else if (!shouldShowMinimized(insets) && isMinimized && showingUi) {
            animateFromMinimized()
        }
    }

    private fun setExpandedView(onViewReady: () -> Unit) {
        val model = clipboardModel ?: return
        renderedModel = model
        val token = ++renderToken
        view.setMinimized(false)
        when (model.type) {
            ClipboardModel.Type.TEXT -> {
                classifyText(model, token)
                if (model.isSensitive) {
                    view.showTextPreview(context.getString(R.string.clipboard_overlay_asterisks), hidden = true)
                } else {
                    view.showTextPreview(model.text?.toString().orEmpty(), hidden = false)
                }
                view.setEditAccessibilityAction(true)
                onPreviewTapped = { openPickPanel() }
                onViewReady()
            }
            ClipboardModel.Type.IMAGE -> {
                view.setEditAccessibilityAction(true)
                onPreviewTapped = { openPickPanel() }
                if (model.isSensitive) {
                    view.showImagePreview(null)
                    onViewReady()
                } else {
                    submitBackground {
                        val bitmap = model.loadThumbnail(context, view.previewSizePx)
                        view.post {
                            if (bitmap == null) {
                                view.showDefaultTextPreview()
                            } else {
                                view.showImagePreview(bitmap)
                            }
                            onViewReady()
                        }
                    }
                }
            }
            ClipboardModel.Type.URI, ClipboardModel.Type.OTHER -> {
                view.showDefaultTextPreview()
                view.setEditAccessibilityAction(true)
                onPreviewTapped = { openPickPanel() }
                onViewReady()
            }
        }
        maybeShowRemoteCopy(model.clipData)
        if (model.type != ClipboardModel.Type.OTHER) {
            onShareTapped = { shareContent(model.clipData) }
            view.showShareChip()
        }
    }

    private fun shouldShowMinimized(insets: WindowInsets): Boolean =
        insets.getInsets(WindowInsets.Type.ime()).bottom > 0

    private fun animateFromMinimized() {
        if (enterAnimator?.isRunning == true) enterAnimator?.cancel()
        enterAnimator = view.getMinimizedFadeoutAnimation()
        enterAnimator?.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (isMinimized) isMinimized = false
                // 内容没变且已经渲染过：复用现有预览与 chip，不要再 classify 一次（会多出一颗按钮）。
                if (renderedModel?.dataMatches(clipboardModel) == true) {
                    view.setMinimized(false)
                    animateIn()
                } else {
                    setExpandedView { animateIn() }
                }
            }
        })
        enterAnimator?.start()
    }

    private fun getAccessibilityAnnouncement(type: ClipboardModel.Type): String = when (type) {
        ClipboardModel.Type.TEXT -> context.getString(R.string.clipboard_overlay_text_copied)
        ClipboardModel.Type.IMAGE -> context.getString(R.string.clipboard_overlay_image_copied)
        else -> context.getString(R.string.clipboard_overlay_content_copied)
    }

    private fun classifyText(model: ClipboardModel, token: Int) {
        if (model.isSensitive) return
        val text = model.text?.toString().orEmpty()
        if (text.isBlank()) return
        submitBackground {
            val spec = runCatching { ClipboardOverlaySmartActions.resolve(context, text) }.getOrNull()
                ?: return@submitBackground
            if (model.dataMatches(clipboardModel)) {
                view.post {
                    // post 出去之后内容/渲染代次可能已经变了，必须再校验，避免旧 chip 落到新内容上。
                    if (token == renderToken && model.dataMatches(clipboardModel)) {
                        bindSmartAction(spec)
                    }
                }
            }
        }
    }

    /**
     * 后台任务统一入口。controller 被 hide 后 executor 已 shutdown，窗口的 doOnLayout 仍可能
     * 迟到触发 `setClipData`；直接把任务吞掉、必要时重建 executor，绝不能在主线程抛
     * RejectedExecutionException。
     */
    private fun submitBackground(task: () -> Unit) {
        if (removed) return
        val accepted = runCatching { bgExecutor.execute(task) }.isSuccess
        if (!accepted) {
            bgExecutor = Executors.newSingleThreadExecutor()
            runCatching { bgExecutor.execute(task) }
        }
    }

    private fun bindSmartAction(spec: OverlaySmartActionSpec) {
        val icon = ContextCompat.getDrawable(context, spec.iconRes)
        view.setActionChip(icon, spec.label, spec.label) {
            when (val launch = spec.launch) {
                is OverlaySmartLaunch.Activity -> {
                    runCatching { context.startActivity(launch.intent) }
                        .onSuccess { animateOut() }
                        .onFailure {
                            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
                        }
                }
                is OverlaySmartLaunch.Translate -> {
                    PickResultFromHistoryCoordinator.openFromClipboardPayload(
                        context,
                        clipboardPayload,
                        autoTranslate = true,
                    )
                    animateOut()
                }
                is OverlaySmartLaunch.PickUrls -> {
                    val urls = launch.urls
                    hideImmediate()
                    ClipboardLinkPickerOverlay.show(context, urls)
                }
            }
        }
    }

    private fun maybeShowRemoteCopy(clipData: ClipData) {
        val nearbyShareIntent = ClipboardOverlayIntents.resolveNearbyShareIntent(context, clipData)
        if (nearbyShareIntent != null) {
            view.setRemoteCopyVisibility(true)
            onRemoteCopyTapped = { launchNearbyShare(clipData) }
        } else {
            view.setRemoteCopyVisibility(false)
        }
    }

    /**
     * 点击「发送到附近设备」：点击时再解析一次（显示时的解析结果可能已过期），
     * 启动失败时回落到应用内分享面板（附近分享在里面），不再静默失败。
     */
    private fun launchNearbyShare(clipData: ClipData) {
        val intent = ClipboardOverlayIntents.resolveNearbyShareIntent(context, clipData)
        val launched = intent != null && runCatching { context.startActivity(intent) }.isSuccess
        if (launched) {
            animateOut()
            return
        }
        val payload = ClipboardOverlayIntents.sharePayload(context, clipData)
        if (payload != null) {
            ShareSheetLauncher.share(context, payload, dismissSource = { animateOut() })
        } else {
            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
            animateOut()
        }
    }

    private fun openPickPanel() {
        val model = clipboardModel
        if (model == null || model.isSensitive) {
            animateOut()
            return
        }
        PickResultFromHistoryCoordinator.openFromClipboardPayload(context, clipboardPayload)
        animateOut()
    }

    private fun shareContent(clip: ClipData) {
        val payload = ClipboardOverlayIntents.sharePayload(context, clip)
        if (payload == null) {
            animateOut()
            return
        }
        // 内置面板点中目标 / 退回系统面板前会调 animateOut，先把这块浮窗收起来。
        ShareSheetLauncher.share(context, payload, dismissSource = { animateOut() })
    }

    private fun animateIn() {
        if (enterAnimator?.isRunning == true) return
        enterAnimator = view.getEnterAnimation()
        enterAnimator?.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationStart(animation: Animator) {
                showingUi = true
            }
            override fun onAnimationEnd(animation: Animator) {
                if (isMinimized && !shouldShowMinimized(currentInsets())) {
                    animateFromMinimized()
                }
                resetTimeout()
                // 卡片现在是可见态，放开触摸（挂窗时默认带 NOT_TOUCHABLE，见 ClipboardOverlayWindow）。
                onEntered()
            }
        })
        enterAnimator?.start()
    }

    fun animateOut() {
        if (exitAnimator?.isRunning == true) return
        // 退场一开始就不再吃触摸：动画最长约 400ms，期间那块区域不该继续拦点击。
        onExitStarted()
        exitAnimator = view.getExitAnimation()
        exitAnimator?.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }
            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled) hideImmediate()
            }
        })
        exitAnimator?.start()
    }

    fun hideImmediate() {
        if (removed) return
        removed = true
        mainHandler.removeCallbacks(timeoutRunnable)
        closeDialogsReceiver?.let { receiver ->
            runCatching { context.unregisterReceiver(receiver) }
            closeDialogsReceiver = null
        }
        bgExecutor.shutdownNow()
        onRemoved()
    }

    private fun reset() {
        renderedModel = null
        renderToken++
        onRemoteCopyTapped = null
        onShareTapped = null
        onPreviewTapped = null
        showingUi = false
        view.reset()
        mainHandler.removeCallbacks(timeoutRunnable)
    }

    private fun resetTimeout() {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, CLIPBOARD_DEFAULT_TIMEOUT_MILLIS)
    }

    private fun currentInsets(): WindowInsets =
        context.getSystemService(android.view.WindowManager::class.java)
            .currentWindowMetrics.windowInsets

    override fun onDismissButtonTapped() = animateOut()

    override fun onRemoteCopyButtonTapped() {
        onRemoteCopyTapped?.invoke()
    }

    override fun onShareButtonTapped() {
        onShareTapped?.invoke()
    }

    override fun onPreviewTapped() {
        onPreviewTapped?.invoke()
    }

    override fun onMinimizedViewTapped() {
        animateFromMinimized()
    }

    override fun onTapOutside() {
        animateOut()
    }

    override fun onWindowDragStart() {
        onWindowDragStart.invoke()
    }

    override fun onWindowDrag(dx: Float, dy: Float) {
        onWindowDrag.invoke(dx, dy)
    }

    override fun onWindowDragEnd() {
        onWindowDragEnd.invoke()
    }

    override fun onInteraction() {
        resetTimeout()
    }

    override fun onSwipeDismissInitiated(animator: Animator) {
        if (exitAnimator?.isRunning == true) exitAnimator?.cancel()
        exitAnimator = animator
        mainHandler.removeCallbacks(timeoutRunnable)
        // 左滑关闭不再走 animateOut()，触摸禁用与摘窗兜底要在这里补上：
        // 超时已被摘掉，动画若没走到 onDismissComplete，窗口就再没人收。
        onExitStarted()
    }

    override fun onDismissComplete() {
        hideImmediate()
    }

    companion object {
        private const val CLIPBOARD_DEFAULT_TIMEOUT_MILLIS = 6000L
    }
}
