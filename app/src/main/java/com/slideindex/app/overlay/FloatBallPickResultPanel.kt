package com.slideindex.app.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoRecognitionMode
import com.slideindex.app.overlay.pickresult.PickResultTodoSource
import com.slideindex.app.overlay.pickresult.PickResultTodoAction
import com.slideindex.app.overlay.pickresult.LocalPickResultTodoAction
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.slideindex.app.R
import com.slideindex.app.barcode.BarcodeScanResult
import com.slideindex.app.barcode.joinDisplayText
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.compositor.OverlayCompositor
import com.slideindex.app.overlay.compositor.OverlaySceneController
import com.slideindex.app.imageeditor.ImageEditorPickReturnContext
import com.slideindex.app.imageeditor.ImageEditorSavedImageDeleteScheduler
import com.slideindex.app.overlay.pickresult.CopyTrigger
import com.slideindex.app.overlay.pickresult.FloatBallPickResultContent
import com.slideindex.app.overlay.pickresult.PickResultDrag
import com.slideindex.app.overlay.pickresult.PickResultPanelNotification
import com.slideindex.app.overlay.pickresult.PickResultQrOverlayWindow
import com.slideindex.app.overlay.pickresult.PickResultSourceLockPrefs
import com.slideindex.app.overlay.pickresult.PickResultTextMode
import com.slideindex.app.overlay.pickresult.PickResultTextModeStore
import com.slideindex.app.overlay.pickresult.PickResultTextSourcePolicy
import com.slideindex.app.overlay.pickresult.areAllPickResultSearchEngineIconsCached
import com.slideindex.app.overlay.pickresult.pickResultPanelInputFlags
import com.slideindex.app.overlay.pickresult.preloadPickResultSearchEngineIcons
import com.slideindex.app.overlay.pickresult.resolvePickResultEnterTextMode
import com.slideindex.app.overlay.pickresult.translateErrorMessage
import com.slideindex.app.overlay.searchpanel.SearchPanelOverlayWindow
import com.slideindex.app.overlay.searchpanel.SearchPanelQueryBridge
import com.slideindex.app.overlay.searchpanel.SearchPanelSessionState
import com.slideindex.app.perf.PickPerf
import com.slideindex.app.search.SearchEngineLauncher
import com.slideindex.app.service.RegionalScreenshotOcr
import com.slideindex.app.service.ShareImageOcrCoordinator
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.AppThemeMode
import com.slideindex.app.settings.PickPanelSlideAnimationDefaults
import com.slideindex.app.settings.PickResultPanelPlacement
import com.slideindex.app.settings.PickResultTextModeDefault
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.stash.StashCoordinator
import com.slideindex.app.stash.StashMetaRepository
import com.slideindex.app.util.HapticHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object FloatBallPickResultPanel {
    private const val TAG = "FloatBallPickPanel"

    /**
     * 日志包（真机排查"取词面板手势返回失效"）：**沿用返回链统一的 `OverlayBack`**，不新建 tag ——
     * `adb logcat -s OverlayBack` 能把"装配 → 事件到达 → 决策分支"一次捞全，
     * 分支名见 [handlePanelBack] 里的 `pick:*`。
     */
    private const val BACK_TAG = "OverlayBack"

    /**
     * 「延后截图」等图的兜底上限：超过这个时间还没等到图（也没等到失败回调），
     * 就当它不会回来了，把面板放上来（宁可没图，也不能让面板停在屏幕外）。
     */
    private const val DEFERRED_REVEAL_TIMEOUT_MS = 550L

    /** 面板关闭后保留被动复用壳的空闲时长，超时再彻底销毁释放内存。 */
    private const val IDLE_DESTROY_DELAY_MS = 45_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var idleDestroyRunnable: Runnable? = null

    /** 会话级状态（显示/关闭/抑制/拖动）；字段含义见 [PickResultPanelSession]。 */
    private val session = com.slideindex.app.overlay.pickresult.PickResultPanelSession()

    /** 窗口挂载/拆卸统一走它（见 PickResultPanelWindow）。 */
    private val window = com.slideindex.app.overlay.pickresult.PickResultPanelWindow()

    /** 临时状态转移（截图抑制 / 搜索面板隐藏 / 拖动挂起）走状态机。 */
    private val lifecycle = com.slideindex.app.overlay.pickresult.PickResultSession(session)
    private val historyOcrScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 「记住上次」写回用；独立于面板生命周期，避免 dismiss 后协程被取消。 */
    private val textModePersistScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 本进程内最近一次「点词」状态：DataStore 回流有延迟，重开面板时以它为准。 */

    /** 已交给 DataStore 的值，避免同一状态重复写盘。 */

    private var composeViewRef = java.lang.ref.WeakReference<ComposeView>(null)
    private var composeView: ComposeView?
        get() = composeViewRef.get()
        set(value) {
            composeViewRef = java.lang.ref.WeakReference(value)
        }
    /**
     * 返回处理器必须由这里强引用。
     *
     * 只放 WeakReference 时，一旦 GC 回收，`requestBackIfShowing()` 就拿不到 handler，
     * 连 App 自己的返回动作也只能走 `dismiss()` 兜底（OnePlus / Android 16 日志已复现）。
     * 生命周期由 [activatePanelBackHandling] / [deactivatePanelBackHandling] 与 [destroy] 管理。
     */
    private var backHandler: OverlayViewBackHandler? = null
    private var appContext: android.app.Application? = null

    /** 因「搜图」把面板临时藏起来（搜索面板窗口层级比取词面板低，见 hideForSearchPanel 注释）。 */
    /** hide 之前的窗口 flags，恢复时按原样还原（含浏览态的可获焦 + ALT_FOCUSABLE_IM）。 */
    /** 图片全屏查看器是否展开：返回键要先关它，再关面板。 */

    /**
     * 面板已经 `showResult`、但「延后截图」还没落地的这段：**先不 reveal**。
     *
     * 快门是在 `showResult` 之后才按的（`InspireCoordinator.scheduleDeferredPreviewScreenshot`），
     * 此刻把面板滑上来，那张静帧里就会多出一块面板自己 —— 用户看到的就是
     * 「取词面板里截到了取词面板」。图落地（[updatePickScreenshot]）或明确失败
     * （[finishDeferredScreenshot]）时再 reveal；两头都没等到就由 [DEFERRED_REVEAL_TIMEOUT_MS] 兜底。
     */

    /**
     * 长按分享键起拖期间，面板会藏起来但**不销毁**。
     * 拖拽结束后由流转栏（恢复 / 取消）或兜底逻辑把它放回来。
     */

    /**
     * 图片拖拽用的 PNG 缓存：同一张位图只压一次，重复长按不再卡主线程；换图后重建。
     * 面板被关掉时只清引用，文件交给 `PickResultDrag` 的过期清理 / 系统缓存回收。
     */

    val isShowing: Boolean get() = session.pickPanelVisible

    /**
     * 当前展示会话的令牌：每次 [showResult] 自增。
     * 后台识码等异步任务用 [isStillShowing] 判断结果是否还属于发起它的那次展示，
     * 避免"上一次的结果落到下一次面板上"。
     */
    val showToken: Int get() = lifecycle.currentShowToken()

    /** 面板还开着，且仍是发起异步任务的那一次展示。 */
    fun isStillShowing(showToken: Int): Boolean = lifecycle.isCurrentShow(showToken)

    private fun readPanelSettings(context: Context): AppSettings =
        OverlayDependencyAccess.overlayDependencies(context)
            ?.settingsRepository
            ?.readSnapshot()
            ?: AppSettings()

    private fun cancelIdleDestroy() {
        idleDestroyRunnable?.let { mainHandler.removeCallbacks(it) }
        idleDestroyRunnable = null
    }

    private fun scheduleIdleDestroy() {
        cancelIdleDestroy()
        val runnable = Runnable {
            idleDestroyRunnable = null
            if (!session.pickPanelVisible && !session.panelDismissing) {
                destroy()
            }
        }
        idleDestroyRunnable = runnable
        mainHandler.postDelayed(runnable, IDLE_DESTROY_DELAY_MS)
    }

    private fun preparePanelReveal(context: Context, onReady: () -> Unit) {
        val settings = readPanelSettings(context)
        session.settingsState?.value = settings
        val engines = SearchEngineStore.textPickPanelEngines(settings.searchEngines)
        if (engines.isEmpty() || areAllPickResultSearchEngineIconsCached(engines)) {
            onReady()
            return
        }
        val hostContext = appContext ?: context.applicationContext
        Thread {
            preloadPickResultSearchEngineIcons(hostContext, engines)
            mainHandler.post(onReady)
        }.start()
    }

    private fun preparePanelWhileLoading(context: Context) {
        session.panelVisibilityState?.targetState = false
        session.panelRevealedState?.value = false
        preparePanelReveal(context) { }
    }

    private fun revealPanelAnimated(context: Context) {
        session.panelRevealGeneration++
        val generation = session.panelRevealGeneration
        // ⚠️ 这里**不要**把 `targetState = true` 挪进 `view.post`（试过，真机反而闪更多次）。
        // 原因：`session.panelVisibilityState` 是 `MutableTransitionState`，它带着启动退场动画；把它推到 post
        // 里延后一帧，会让"数据已到"和"内容开始组合"这一帧里 `currentState/targetState` 组合出中间态，
        // 于是同一轮取词里出现多次可见变化。保持原来的同步赋值。
        session.panelVisibilityState?.targetState = true
        session.panelRevealedState?.value = false
        val view = composeView ?: return
        view.post {
            if (generation != session.panelRevealGeneration) return@post
            preparePanelReveal(context) {
                if (generation != session.panelRevealGeneration) return@preparePanelReveal
                session.panelRevealedState?.value = true
            }
        }
    }

    private fun canRevealImmediatelyWithoutScreenshotOverlap(
        context: Context,
        screenRect: Rect?,
        resultText: String?,
    ): Boolean {
        if (screenRect == null) return false
        val settings = session.settingsState?.value ?: readPanelSettings(context)
        val placement = settings.floatBallPickPanelPlacement
        if (placement == PickResultPanelPlacement.CENTER) {
            return false
        }
        val metrics = context.resources.displayMetrics
        val screenHeight = metrics.heightPixels
        val density = metrics.density.coerceAtLeast(1f)
        if (screenHeight <= 0) return false

        // 按无图态面板内容估算安全上界高度（延后截图未落地前面板不含图片区）：
        // 顶部/底部边距 + 工具栏 + 动作栏 ≈ 148dp；正文按行数粗估 3..7 行；搜索网格按配置行数算上界。
        val textLines = if (resultText.isNullOrBlank()) {
            0
        } else {
            val rawLines = resultText.lines().sumOf { line ->
                ((line.trim().length + 17) / 18).coerceAtLeast(1)
            }
            rawLines.coerceIn(3, 7)
        }
        val lineHeightDp = settings.floatBallPickTextSizeSp * 1.35f + 12f
        val textSectionDp = if (textLines > 0) 148f + textLines * lineHeightDp else 0f
        val hasSearchGrid = SearchEngineStore.textPickPanelEngines(settings.searchEngines).isNotEmpty()
        val searchGridDp = if (hasSearchGrid) {
            val rows = settings.searchEngineGridRows.coerceIn(1, 4)
            val rowHeightDp = if (settings.searchEngineShowLabels) 66f else 48f
            rows * rowHeightDp + 28f
        } else {
            0f
        }
        val customBottomDp = if (placement == PickResultPanelPlacement.CUSTOM) {
            settings.floatBallPickPanelCustomBottomInsetDp
        } else {
            0f
        }
        val safetyMarginDp = 40f
        val estimatedTotalDp = textSectionDp + searchGridDp + customBottomDp + safetyMarginDp
        val estimatedPanelTopPx = (screenHeight - estimatedTotalDp * density).toInt()
        return screenRect.bottom <= estimatedPanelTopPx
    }

    /**
     * 延后截图期间不提前组合面板树（避免首帧 Compose 阻塞主线程，拖慢截前 `awaitCaptureFrame`）。
     * 等图落地（[updatePickScreenshot]）或明确失败（[finishDeferredScreenshot]）后再触发揭示。
     */
    private fun armDeferredReveal(context: Context) {
        cancelDeferredReveal()
        session.deferredRevealPending = true
        session.panelVisibilityState?.targetState = false
        session.panelRevealedState?.value = false
        val hostContext = appContext ?: context.applicationContext
        val fallback = Runnable {
            session.deferredRevealFallback = null
            if (!session.deferredRevealPending || !session.pickPanelVisible) return@Runnable
            session.deferredRevealPending = false
            PickPerf.mark("panel_deferred_reveal_timeout")
            revealPanelAnimated(hostContext)
        }
        session.deferredRevealFallback = fallback
        mainHandler.postDelayed(fallback, DEFERRED_REVEAL_TIMEOUT_MS)
    }

    private fun cancelDeferredReveal() {
        session.deferredRevealPending = false
        session.awaitingDeferredImage = false
        session.deferredRevealFallback?.let { mainHandler.removeCallbacks(it) }
        session.deferredRevealFallback = null
    }

    private fun revealDeferredNow() {
        if (!session.deferredRevealPending) return
        session.deferredRevealPending = false
        session.deferredRevealFallback?.let { mainHandler.removeCallbacks(it) }
        session.deferredRevealFallback = null
        val hostContext = appContext
        if (hostContext != null) {
            revealPanelAnimated(hostContext)
        } else {
            session.panelVisibilityState?.targetState = true
            session.panelRevealedState?.value = true
        }
    }

    /**
     * 延后截图没回来（截图失败 / 被系统限流 / 会话已过期）：立刻把面板放上来。
     * 与 [updatePickScreenshot] 二选一，谁先到谁负责 reveal。
     */
    fun finishDeferredScreenshot() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { finishDeferredScreenshot() }
            return
        }
        revealDeferredNow()
    }

    fun warmUp(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { warmUp(context) }
            return
        }
        cancelIdleDestroy()
        val hostContext = overlayHostContext() ?: context.applicationContext
        ensureWindow(hostContext)
        if (!session.pickPanelVisible) {
            applyPanelShellPassive()
        }
        preparePanelReveal(hostContext) { }
    }

    /** Tear down invisible warm-up shell so it cannot block touches after drag cancel. */
    fun releaseWarmUpShell() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { releaseWarmUpShell() }
            return
        }
        if (session.pickPanelVisible || session.panelDismissing) return
        applyPanelShellPassive()
    }

    /** 应用内语言切换后销毁预热壳，下次取词时用新 Locale 重建（与 [SearchPanelOverlayWindow.releaseWarmUp] 对齐）。 */
    fun releaseWarmUpForLocale() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { releaseWarmUpForLocale() }
            return
        }
        destroy()
    }

    fun suppressForScreenshotCapture() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { suppressForScreenshotCapture() }
            return
        }
        if (composeView == null) return
        if (!lifecycle.beginCaptureSuppression()) return
        composeView?.let { view ->
            if (view.isAttachedToWindow) {
                window.detach(immediate = true)
                lifecycle.noteCaptureDetached()
            }
        }
    }

    fun restoreAfterScreenshotCapture() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterScreenshotCapture() }
            return
        }
        if (!session.captureSuppressed) return
        if (lifecycle.endCaptureSuppression()) {
            val wm = session.windowManager
            val view = composeView
            val params = session.layoutParams
            if (wm != null && view != null && params != null && !view.isAttachedToWindow && session.pickPanelVisible) {
                window.attach(wm, view, params)
            }
        } else if (session.pickPanelVisible) {
            composeView?.visibility = View.VISIBLE
        }
    }

    /**
     * 搜图期间把取词面板藏起来。
     *
     * 取词面板挂在无障碍服务的 2032 WindowToken 上，搜索面板挂在 2038 window context token 上，
     * 两者 mBaseLayer 相同，系统把取词面板排在搜索面板之上（真机 dumpsys 已确认），
     * 所以搜索面板会被压住、怎么也提不上来。直接 INVISIBLE 而不是销毁：回来时状态、位图都还在。
     */
    fun hideForSearchPanel() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideForSearchPanel() }
            return
        }
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        if (!session.pickPanelVisible || view.visibility != View.VISIBLE) return
        val restoreFlags = lifecycle.beginSearchHide(params.flags) ?: return
        params.flags = restoreFlags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        view.clearFocus()
        view.visibility = View.INVISIBLE
        window.updateLayout(wm, view, params)
        // 搜索面板的 dismiss / 系统返回 / Home / 熄屏都会走 destroyWindow()，恢复收敛到那一处。
        com.slideindex.app.overlay.searchpanel.SearchPanelSessionState.onPanelClosed = {
            restoreAfterSearchPanel()
        }
    }

    private fun restoreAfterSearchPanel() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterSearchPanel() }
            return
        }
        com.slideindex.app.overlay.searchpanel.SearchPanelSessionState.onPanelClosed = null
        val restoreFlags = lifecycle.endSearchHide() ?: return
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        // 按 hide 之前的 flags 还原：浏览态现在也是可获焦的，恢复后要重新申请视图焦点。
        params.flags = restoreFlags
        view.visibility = View.VISIBLE
        window.updateLayout(wm, view, params)
        if ((params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
            view.requestFocus()
        }
        // 搜索面板关闭时 scene 已回 Idle：把内容面板状态与 chrome 层级补回来。
        OverlaySceneController.onContentPanelShown()
        if (FloatBallOverlay.isShowing) {
            FloatBallOverlay.scheduleChromeAbovePanels(delayMs = 0L)
        }
    }

    private fun updateWindowFocusableForMode(mode: PickResultTextMode) {
        // 非编辑态也必须让窗口可获焦：FLAG_NOT_FOCUSABLE 的浮窗收不到系统返回，
        // 点词/选择时从屏幕边缘返回会把下层 App 退掉、面板还在（Android 16 真机实测）。
        // 用「可获焦 + FLAG_ALT_FOCUSABLE_IM」：收得到系统返回，但不与输入法交互，
        // 避免先开键盘再取词时把目标 App 的焦点/键盘抢走（同 OverlaySidePanelHost.ensurePanelBrowsingInput）。
        // 只有「编辑文字」模式需要本窗拉起输入法，才清掉 ALT_FOCUSABLE_IM。
        // 键盘高度仍由 rememberOverlayImeBottomHeight() 真实读到，面板据此上浮；键盘收起时它回 0。
        updateWindowFocusable(editMode = mode == PickResultTextMode.EDIT)
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        @Suppress("DEPRECATION")
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        window.updateLayout(wm, view, params)
    }

    private fun isPanelImeVisible(): Boolean {
        val view = composeView ?: return false
        val insets = ViewCompat.getRootWindowInsets(view) ?: return false
        return insets.isVisible(WindowInsetsCompat.Type.ime())
    }

    private fun hidePanelKeyboard() {
        val view = composeView ?: return
        val imm = appContext?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
        view.clearFocus()
        view.post { view.requestFocus() }
    }

    private fun exitEditModeFromBack() {
        hidePanelKeyboard()
        session.textModeState?.value = PickResultTextMode.WORD_TAP
        rememberTextModeForNextOpen(PickResultTextMode.WORD_TAP)
    }

    private fun handlePanelBack() {
        val mode = session.textModeState?.value
        val imeVisible = isPanelImeVisible()
        // 日志包：一次返回只会命中下面一档，先打"进入时的现场"，再打命中的 branch。
        backLog(
            "pick panel back: mode=$mode ime=$imeVisible viewer=${session.imageViewerVisibleState?.value}" +
                " imageSearch=${FloatBallImageSearchPanel.isShowing} translate=${FloatBallTranslatePanel.isShowing}",
        )
        // 全屏查看器在最上层：返回键先关它，不能直接把整个取词面板关掉。
        if (session.imageViewerVisibleState?.value == true) {
            session.imageViewerVisibleState?.value = false
            backLog("back decision consumed=true branch=pick:viewer")
            return
        }
        if (mode == PickResultTextMode.EDIT) {
            if (imeVisible) {
                hidePanelKeyboard()
                backLog("back decision consumed=true branch=pick:editIme")
                return
            }
            exitEditModeFromBack()
            backLog("back decision consumed=true branch=pick:editExit")
            return
        }
        when {
            FloatBallImageSearchPanel.isShowing -> {
                FloatBallImageSearchPanel.dismiss()
                backLog("back decision consumed=true branch=pick:imageSearch")
            }
            FloatBallTranslatePanel.isShowing -> {
                FloatBallTranslatePanel.dismiss()
                backLog("back decision consumed=true branch=pick:translate")
            }
            else -> {
                backLog("back decision consumed=true branch=pick:dismiss")
                dismiss()
            }
        }
    }

    /** Sidebar / accessibility Back while the pick panel is visible. */
    internal fun handleSidebarBack() {
        if (!isShowing) return
        handlePanelBack()
    }

    /**
     * 外部"返回"请求（手势里的"返回"动作）的入口 —— 与 `FloatBallStashPanel.requestBackIfShowing()` 同语义。
     *
     * 为什么必须有它：本面板是独立 overlay 窗，**系统返回在部分 ROM 上到不了它**
     * （真机 OPPO PKB110 / Android 16：窗口 `hasWindowFocus=false`，整场 0 条 `dispatchBack`，
     * 系统返回 / 注入 `GLOBAL_ACTION_BACK` 都关不掉面板）。而手势"返回"动作（触钮 / 悬浮球）
     * 一定汇到 `SlideIndexAccessibilityGestureInjector`，所以在那里给面板一条明确入口 ——
     * 与收纳面板、小组件面板一致。
     *
     * ⚠️ **只调入口、不判定**：这里把这次返回交给面板自己的返回链
     * （`OverlayViewBackHandler.dispatchBack` 的键盘优先在内），
     * 调用侧不要再判 IME、也不要直接 `dismiss()`（真机回归：面板里弹着键盘时手势返回把面板直接关了）。
     *
     * @return true = 这次返回由面板消费（调用方不要再落 `GLOBAL_ACTION_BACK`）；
     *   面板没显示 → false（不吞别人的返回）。极端情况下 handler 还没建起来 → 同样 false
     *   （宁可交回系统返回，也**不绕过**键盘优先规则去直接 `handlePanelBack()`）。
     */
    internal fun requestBackIfShowing(): Boolean {
        if (!isShowing) return false
        val handler = backHandler
        val consumed = handler?.dispatchBack("injector") ?: false
        if (consumed) return true

        // 走到这里有两种可能：
        //   ① handler 缺失（还没建好 / 被动外壳已 deactivate / 已 destroy）；
        //   ② handler 在但自己的返回链没认领（例如子层判定异常）。
        // 两种情况原来都直接 `return false` → 调用方落到 `GLOBAL_ACTION_BACK`，
        // 而这个面板在部分 ROM 上**收不到系统返回**（见方法 KDoc），于是"手势返回点了没反应、
        // 面板关不掉"。这里补一条兜底：键盘优先仍然保留（键盘弹着只收键盘、面板不动），
        // 否则直接把面板收起来，保证一次返回至少前进一层。
        if (isPanelImeVisible()) {
            backLog("pick panel requestBack: chain declined, ime visible → keep panel")
            // 键盘优先：本次返回归键盘消费（调用方不要再落 GLOBAL_ACTION_BACK）。
            return true
        }
        backLog("pick panel requestBack: chain declined (handler=${handler != null}) → dismiss")
        dismiss()
        return true
    }

    /** Re-bind back handling after predictive-back setting changes while the panel is visible. */
    internal fun refreshBackHandlingIfShowing() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshBackHandlingIfShowing() }
            return
        }
        if (!session.pickPanelVisible || composeView?.visibility != View.VISIBLE) return
        activatePanelBackHandling()
    }

    internal fun requestPanelFocus() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { requestPanelFocus() }
            return
        }
        composeView?.requestFocus()
    }

    /**
     * 长按分享键起拖：把面板藏起来但**不销毁**，文字、图片、滚动位置都留着。
     *
     * 用 `INVISIBLE` 而不是 `GONE`：系统拖拽的 `ACTION_DRAG_ENDED` 还要派回这个
     * 发起拖拽的窗口（与搜索面板 / 收纳面板同一条约束）。`FLAG_NOT_FOCUSABLE`
     * 顺带收起输入法，否则拖拽期间键盘还会压在落点上。
     */
    internal fun suspendForDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { suspendForDrag() }
            return
        }
        if (session.dragSuspended || !session.pickPanelVisible || session.panelDismissing) return
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        if (!lifecycle.beginDragSuspend()) return
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        view.clearFocus()
        view.visibility = View.INVISIBLE
        window.updateLayout(wm, view, params)
    }

    /**
     * 拖拽落回【恢复】：面板原样回来（焦点 / 输入法交给窗口焦点逻辑）。
     *
     * 拖拽期间面板已经被别处关掉（返回键 / 熄屏 / 流转栏「取消」）时不再把它拉起来，
     * 否则会出现「明明关掉了又被拖拽拉回」。
     */
    internal fun resumeFromDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { resumeFromDrag() }
            return
        }
        val shouldRestore = lifecycle.endDragSuspend() ?: return
        val view = composeView ?: return
        if (!shouldRestore) {
            applyPanelShellPassive()
            return
        }
        view.visibility = View.VISIBLE
        updateWindowFocusableForMode(session.textModeState?.value ?: PickResultTextMode.WORD_TAP)
        requestPanelFocus()
    }

    /**
     * 当前这张图的拖拽 URI。同一张位图复用上一次压好的文件；
     * PNG 压缩在这条路径上是同步的（系统拖拽只能「手指按着」时起），所以只压一次。
     */
    private fun dragImageUriFor(context: Context, bitmap: Bitmap): Uri? {
        val cached = session.dragImageUri
        if (cached != null && session.dragImageSource === bitmap) return cached
        val uri = PickResultDrag.writeImageUri(context, bitmap) ?: return null
        session.dragImageUri = uri
        session.dragImageSource = bitmap
        return uri
    }

    private fun clearDragImageCache() {
        session.dragImageUri = null
        session.dragImageSource = null
    }

    /**
     * 当前是否深色：拖影要跟面板正文一套底色（深色面板配深色卡，浅色面板配浅色卡）。
     * 用设置里的主题模式 + 系统夜间位算，和 `SlideIndexTheme` 同一套规则。
     */
    private fun isDarkTheme(): Boolean {
        val settings = session.settingsState?.value ?: return false
        val context = appContext ?: return false
        val systemDark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return AppThemeMode.fromId(settings.themeModeId).resolveIsDark(systemDark)
    }

    fun showResult(
        context: Context,
        anchorX: Float = 0f,
        anchorY: Float = 0f,
        result: FloatBallPickResult,
        initialTextMode: PickResultTextMode? = null,
        ocrTextsByImageIndex: Map<Int, String>? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                showResult(context, anchorX, anchorY, result, initialTextMode, ocrTextsByImageIndex)
            }
            return
        }
        // 外部观察者（新手引导等）靠这里判断"用户自己成功取到词了"。统一在结果面板入口广播一次，
        // 避免在每条取词链路上各改一处；空结果同样经过，订阅方按 result.text 过滤即可。
        FloatBallPickEvents.publish(result)
        cancelIdleDestroy()
        val hostContext = overlayHostContext() ?: context.applicationContext
        ensureWindow(hostContext)
        lifecycle.beginShow()
        session.imageViewerVisibleState?.value = false
        clearDragImageCache()
        composeView?.visibility = View.VISIBLE
        val resolvedImages = result.resolvedImages()
        // ⚠️ 不要用"没有图"来推断延后截图：截图彻底失败时同样没有图，而那时候没有人在等，
        // 面板必须立刻显示（否则每次取词都要白等 [DEFERRED_REVEAL_TIMEOUT_MS]）。
        val awaitingDeferredScreenshot = result.awaitingDeferredScreenshot
        if (awaitingDeferredScreenshot) {
            FloatBallOverlay.scheduleChromeAbovePanelsAfterDeferredPickScreenshot()
        } else {
            FloatBallOverlay.cancelPickPanelChromeRaiseDeferred()
            FloatBallOverlay.scheduleChromeAbovePanels()
        }
        OverlaySceneController.onContentPanelShown()
        OverlayCompositor.bringAboveContentPanels()
        composeView?.requestFocus()
        // 来源锁跨面板持久化：保留上一步的锁定状态（未锁时照旧自动选择）。
        val lockPrefs = PickResultSourceLockPrefs.read(context)
        val lockedSource = lockPrefs.second.takeIf { lockPrefs.first }
        session.textSourceLockedState?.value = lockedSource != null
        session.ocrAutoSwitchPending = false
        // 「文本区优先扫码」：结果里已经带扫码文本时，直接以扫码来源打开文本区。
        val barcodeText = result.textFor(PickResultTextSource.BARCODE)
        val barcodeFirstEnabled = session.settingsState?.value?.floatBallPickBarcodeFirst == true
        val preferBarcode = PickResultTextSourcePolicy.preferBarcode(barcodeFirstEnabled, barcodeText)
        val initialSource = lockedSource ?: PickResultTextSourcePolicy.initialSource(
            settingEnabled = barcodeFirstEnabled,
            barcodeText = barcodeText,
            fallback = result.activeSource,
        )
        val initialText = when {
            lockedSource != null -> result.textFor(lockedSource)
            preferBarcode -> barcodeText
            else -> result.text
        }
        session.textSourceChosenByUser = false
        session.a11yTextState?.value = result.a11yText
        session.ocrTextState?.value = result.ocrText
        session.textSourceState?.value = initialSource
        session.ocrAvailableState?.value = result.ocrAvailable
        session.ocrLoadingState?.value = result.ocrPending
        session.a11ySourceEnabledState?.value = result.a11ySourceEnabled
        session.isShareImageOcrState?.value = result.isShareImageOcr
        session.ocrSwitchOnComplete = !preferBarcode && result.ocrPreferSwitchOnComplete
        val safeImageIndex = result.initialImageIndex.coerceIn(0, (resolvedImages.size - 1).coerceAtLeast(0))
        session.panelImagesState?.value = resolvedImages
        session.currentImageIndexState?.value = safeImageIndex
        session.contentOriginState?.value = result.contentOrigin
        session.ownsPanelImagesState?.value = result.ownsImages
        session.ocrTextsByImageIndexState?.value = ocrTextsByImageIndex
            ?: result.ocrText
                ?.takeIf { it.isNotBlank() }
                ?.let { mapOf(safeImageIndex to it) }
            ?: emptyMap()
        session.textState?.value = initialText
        session.activeTextState?.value = initialText.orEmpty()
        session.screenshotState?.value?.takeIf { it !in resolvedImages }?.recycle()
        session.screenshotState?.value = resolvedImages.getOrNull(safeImageIndex) ?: result.screenshot
        session.screenRectState?.value = result.screenRect?.let { Rect(it) }
        session.layoutMetaState?.value = result.layoutMeta
        session.barcodeResultsState?.value = result.barcodeResults
        clearTranslateState()
        val enterTextMode = initialTextMode ?: defaultTextModeFor(initialText)
        session.textModeState?.value = enterTextMode
        updateWindowFocusableForMode(enterTextMode)
        when {
            // 「先开面板、延后截图」这一支：若选区与底部面板不重叠，直接滑出面板，缩略图随后补上；
            // 若可能重叠，则在屏幕外等待图落地（updatePickScreenshot）再 reveal，避免把自己截进去。
            awaitingDeferredScreenshot -> {
                if (canRevealImmediatelyWithoutScreenshotOverlap(hostContext, result.screenRect, result.text)) {
                    cancelDeferredReveal()
                    session.awaitingDeferredImage = true
                    revealPanelAnimated(hostContext)
                } else {
                    armDeferredReveal(hostContext)
                    session.awaitingDeferredImage = true
                }
            }
            session.panelRevealedState?.value == true -> {
                cancelDeferredReveal()
                session.panelVisibilityState?.targetState = true
            }
            else -> {
                cancelDeferredReveal()
                revealPanelAnimated(hostContext)
            }
        }
        if (initialText.isNullOrBlank() && resolvedImages.isEmpty()) {
            Toast.makeText(hostContext, R.string.float_ball_text_not_found, Toast.LENGTH_SHORT).show()
            dismiss()
        }
        PickPerf.mark("panel_showResult_done", "source=$initialSource")
    }

    fun capturePickReturnContextForEditor(): ImageEditorPickReturnContext? {
        if (!session.pickPanelVisible) return null
        val images = session.panelImagesState?.value.orEmpty().ifEmpty { listOfNotNull(session.screenshotState?.value) }
        if (images.isEmpty()) return null
        val index = (session.currentImageIndexState?.value ?: 0).coerceIn(0, images.lastIndex)
        val copies = images.mapNotNull { bitmap ->
            if (bitmap.isRecycled) null else bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (copies.isEmpty()) return null
        val safeIndex = index.coerceIn(0, copies.lastIndex)
        return ImageEditorPickReturnContext(
            a11yText = session.a11yTextState?.value,
            ocrText = session.ocrTextState?.value,
            activeSource = session.textSourceState?.value ?: PickResultTextSource.A11Y,
            ocrAvailable = session.ocrAvailableState?.value == true,
            ocrPending = session.ocrLoadingState?.value == true,
            ocrPreferSwitchOnComplete = session.ocrSwitchOnComplete,
            a11ySourceEnabled = session.a11ySourceEnabledState?.value != false,
            isShareImageOcr = session.isShareImageOcrState?.value == true,
            barcodeResults = session.barcodeResultsState?.value.orEmpty(),
            contentOrigin = session.contentOriginState?.value ?: PickResultContentOrigin.SCREEN_PICK,
            contentKind = null,
            imageCopies = copies,
            editedImageIndex = safeIndex,
            ocrTextsByImageIndex = session.ocrTextsByImageIndexState?.value.orEmpty(),
            textMode = session.textModeState?.value,
        )
    }

    fun updatePickScreenshot(
        bitmap: Bitmap,
        screenRect: Rect?,
        layoutMeta: ScreenshotLayoutMeta? = null
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updatePickScreenshot(bitmap, screenRect, layoutMeta) }
            return
        }
        if (!isShowing) {
            bitmap.recycle()
            return
        }
        // 只有「正等着这张延后截图」的面板收图：
        // - 兜底已经把面板放上来了（图迟到了）：丢掉，否则它盖上去又是一张带面板的图；
        // - 已经换了新一轮取词：上一轮的图绝不能落到这一轮面板上。
        if (!session.awaitingDeferredImage && !session.deferredRevealPending) {
            PickPerf.mark("panel_screenshot_dropped", "reason=no_deferred_pick_pending")
            bitmap.recycle()
            return
        }
        session.awaitingDeferredImage = false
        session.screenshotState?.value?.let { current ->
            val owned = session.panelImagesState?.value.orEmpty()
            if (current !in owned) {
                current.recycle()
            }
        }
        recycleOwnedPanelImages()
        session.ownsPanelImagesState?.value = true
        session.panelImagesState?.value = listOf(bitmap)
        session.currentImageIndexState?.value = 0
        session.screenshotState?.value = bitmap
        clearDragImageCache()
        session.screenRectState?.value = screenRect?.let { Rect(it) }
        session.layoutMetaState?.value = layoutMeta
        PickPerf.mark("panel_screenshot_updated")
        // 图已就位：现在才把面板滑上来（此前一直留在屏幕外，避开自己的快门）。
        revealDeferredNow()
        FloatBallOverlay.onPickPanelScreenshotApplied()
    }

    fun showLoading(
        context: Context,
        anchorX: Float = 0f,
        anchorY: Float = 0f,
        loadingSource: PickResultTextSource = PickResultTextSource.OCR
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showLoading(context, anchorX, anchorY, loadingSource) }
            return
        }
        cancelIdleDestroy()
        val hostContext = overlayHostContext() ?: context.applicationContext
        ensureWindow(hostContext)
        lifecycle.markVisible()
        // 新一轮的加载态：上一轮没等到的延后截图作废（showResult 会按需重新挂起）。
        cancelDeferredReveal()
        composeView?.visibility = View.GONE
        // 来源锁跨面板持久化：加载态也保留锁定状态与锁定来源。
        val loadLockPrefs = PickResultSourceLockPrefs.read(context)
        val lockedLoadingSource = loadLockPrefs.second
        session.textSourceLockedState?.value = loadLockPrefs.first
        session.ocrAutoSwitchPending = false
        session.a11yTextState?.value = null
        session.ocrTextState?.value = null
        session.textSourceState?.value =
            if (loadLockPrefs.first && lockedLoadingSource != null) {
                lockedLoadingSource
            } else {
                loadingSource
            }
        session.textSourceChosenByUser = false
        session.isShareImageOcrState?.value = false
        session.textState?.value = null
        session.activeTextState?.value = ""
        session.screenshotState?.value?.let { current ->
            val owned = session.panelImagesState?.value.orEmpty()
            if (current !in owned) {
                current.recycle()
            }
        }
        session.screenshotState?.value = null
        recycleOwnedPanelImages()
        session.historyOcrJob?.cancel()
        session.historyOcrRequestId++
        session.ocrTextsByImageIndexState?.value = emptyMap()
        session.contentOriginState?.value = PickResultContentOrigin.SCREEN_PICK
        session.currentImageIndexState?.value = 0
        session.screenRectState?.value = null
        session.layoutMetaState?.value = null
        session.barcodeResultsState?.value = emptyList()
        clearTranslateState()
        // 加载态先按设置的默认模式占位：OCR 完成时若未显式指定模式（updateOcrText 的 initialTextMode
        // 为 null），这里就是用户实际看到/使用的模式。
        session.textModeState?.value = defaultTextModeFor(null)
        when (loadingSource) {
            PickResultTextSource.A11Y -> {
                session.a11ySourceEnabledState?.value = true
                session.ocrAvailableState?.value = false
                session.ocrLoadingState?.value = false
                session.ocrSwitchOnComplete = false
            }
            PickResultTextSource.OCR -> {
                session.a11ySourceEnabledState?.value = false
                session.ocrAvailableState?.value = false
                session.ocrLoadingState?.value = true
                session.ocrSwitchOnComplete = true
            }
            PickResultTextSource.BARCODE -> {
                session.a11ySourceEnabledState?.value = false
                session.ocrAvailableState?.value = false
                session.ocrLoadingState?.value = false
                session.ocrSwitchOnComplete = false
            }
        }
        applyPanelShellPassive()
        preparePanelWhileLoading(hostContext)
        PickPerf.mark("panel_showLoading", "source=$loadingSource")
    }

    val ocrSwitchOnComplete: Boolean
        get() = session.ocrSwitchOnComplete

    fun updateOcrText(
        ocrText: String,
        switchToOcr: Boolean = session.ocrSwitchOnComplete,
        initialTextMode: PickResultTextMode? = null
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updateOcrText(ocrText, switchToOcr, initialTextMode) }
            return
        }
        session.ocrLoadingState?.value = false
        session.ocrTextState?.value = ocrText
        session.ocrAvailableState?.value = true
        val sourceLocked = session.textSourceLockedState?.value == true
        val settings = session.settingsState?.value
        val barcodeFirstEnabled = settings?.floatBallPickBarcodeFirst == true
        val barcodeText = session.barcodeResultsState?.value.orEmpty().joinDisplayText()
        val adoptOcr = PickResultTextSourcePolicy.shouldAdoptOcrResult(
            ocrText = ocrText,
            currentSource = session.textSourceState?.value ?: PickResultTextSource.A11Y,
            sourceChosenByUser = session.textSourceChosenByUser || sourceLocked,
            barcodeFirstEnabled = barcodeFirstEnabled,
            barcodeText = barcodeText,
            switchToOcrOnComplete = switchToOcr,
        )
        if (adoptOcr) {
            clearTranslateState()
            session.textSourceState?.value = PickResultTextSource.OCR
            session.textState?.value = ocrText
            session.activeTextState?.value = ocrText
        } else if (sourceLocked && switchToOcr) {
            // 锁定了来源：先记下这次自动切换请求，解锁后补上。
            session.ocrAutoSwitchPending = true
        }
        // 只有真正采用 OCR 结果且不处于扫码优先时，才应用 OCR 附带的模式。
        val barcodeFirst = PickResultTextSourcePolicy.preferBarcode(barcodeFirstEnabled, barcodeText)
        if (adoptOcr && !barcodeFirst && initialTextMode != null) {
            session.textModeState?.value = initialTextMode
            updateWindowFocusableForMode(initialTextMode)
        }
        PickPerf.mark("panel_ocr_updated", "len=${ocrText.length}")
    }

    fun updateBarcodeResults(
        barcodeResults: List<BarcodeScanResult>,
        panelShowToken: Int? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updateBarcodeResults(barcodeResults, panelShowToken) }
            return
        }
        if (!isShowing || barcodeResults.isEmpty()) return
        // 扫描是异步的：结果回来时面板可能已经被关掉、或换成了下一次取词，直接丢弃。
        if (panelShowToken != null && !isStillShowing(panelShowToken)) return
        session.barcodeResultsState?.value = barcodeResults
        PickPerf.mark("panel_barcode_updated", "count=${barcodeResults.size}")
        val barcodeFirstEnabled =
            session.settingsState?.value?.floatBallPickBarcodeFirst == true
        val barcodeText = barcodeResults.joinDisplayText()
        val barcodeFirst = PickResultTextSourcePolicy.preferBarcode(barcodeFirstEnabled, barcodeText)
        // 「文本区优先扫码」：只拦截自动选择；用户手动切到其它来源后不能再抢回来。
        if (barcodeFirst && session.textSourceLockedState?.value != true) {
            session.ocrSwitchOnComplete = false
            val adoptBarcode = PickResultTextSourcePolicy.shouldAdoptBarcodeResult(
                prefersBarcode = barcodeFirst,
                currentSource = session.textSourceState?.value ?: PickResultTextSource.A11Y,
                sourceChosenByUser = session.textSourceChosenByUser,
            )
            if (adoptBarcode) {
                clearTranslateState()
                session.textSourceState?.value = PickResultTextSource.BARCODE
            }
        }
        if (session.textSourceState?.value == PickResultTextSource.BARCODE) {
            applyTextForCurrentSource()
        }
    }

    fun isShowingTranslation(): Boolean = session.showingTranslationState?.value == true

    fun showTranslateLoading() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showTranslateLoading() }
            return
        }
        if (!isShowing) return
        session.showingTranslationState?.value = false
        session.translateLoadingState?.value = true
    }

    fun showTranslateResult(translatedText: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showTranslateResult(translatedText) }
            return
        }
        if (!isShowing) return
        session.translateLoadingState?.value = false
        session.showingTranslationState?.value = true
        session.textState?.value = translatedText
        session.activeTextState?.value = translatedText
        updateWindowFocusableForMode(session.textModeState?.value ?: PickResultTextMode.WORD_TAP)
    }

    fun showTranslateError(context: Context, message: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showTranslateError(context, message) }
            return
        }
        if (!isShowing) return
        session.translateLoadingState?.value = false
        session.showingTranslationState?.value = false
        val hostContext = appContext ?: context.applicationContext
        Toast.makeText(
            hostContext,
            translateErrorMessage(hostContext, message),
            Toast.LENGTH_SHORT
        ).show()
        updateWindowFocusableForMode(session.textModeState?.value ?: PickResultTextMode.WORD_TAP)
    }

    fun restoreFromTranslation() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreFromTranslation() }
            return
        }
        if (!isShowing) return
        session.showingTranslationState?.value = false
        session.translateLoadingState?.value = false
        applyTextForCurrentSource()
        updateWindowFocusableForMode(session.textModeState?.value ?: PickResultTextMode.WORD_TAP)
    }

    private fun applyTextForCurrentSource() {
        val source = session.textSourceState?.value ?: PickResultTextSource.A11Y
        val text = textForSource(
            source = source,
            a11yText = session.a11yTextState?.value,
            ocrText = session.ocrTextState?.value,
            barcodeResults = session.barcodeResultsState?.value.orEmpty()
        )
        session.textState?.value = text
        session.activeTextState?.value = text
    }

    private fun textForSource(
        source: PickResultTextSource,
        a11yText: String?,
        ocrText: String?,
        barcodeResults: List<BarcodeScanResult>
    ): String = when (source) {
        PickResultTextSource.A11Y -> a11yText.orEmpty()
        PickResultTextSource.OCR -> ocrText.orEmpty()
        PickResultTextSource.BARCODE -> barcodeResults.joinDisplayText()
    }

    private fun clearTranslateState() {
        session.showingTranslationState?.value = false
        session.translateLoadingState?.value = false
    }

    fun finishOcrPending() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { finishOcrPending() }
            return
        }
        session.ocrLoadingState?.value = false
        PickPerf.mark("panel_ocr_pending_done", "empty=true")
    }

    fun showOcrError(context: Context, message: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showOcrError(context, message) }
            return
        }
        session.ocrLoadingState?.value = false
        val hostContext = appContext ?: context.applicationContext
        Toast.makeText(hostContext, message, Toast.LENGTH_SHORT).show()
    }

    fun requestHistoryImageOcr(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { requestHistoryImageOcr(context) }
            return
        }
        requestOcrForImageIndex(context, session.currentImageIndexState?.value ?: 0)
    }

    internal fun setCurrentImageIndex(context: Context, index: Int) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setCurrentImageIndex(context, index) }
            return
        }
        val images = session.panelImagesState?.value.orEmpty()
        if (images.isEmpty()) return
        val safeIndex = index.coerceIn(0, images.lastIndex)
        if (session.currentImageIndexState?.value == safeIndex && session.screenshotState?.value === images[safeIndex]) {
            return
        }
        session.currentImageIndexState?.value = safeIndex
        session.screenshotState?.value = images[safeIndex]
        clearDragImageCache()
        if (session.contentOriginState?.value == PickResultContentOrigin.STASH_CLIPBOARD &&
            session.textSourceState?.value == PickResultTextSource.OCR
        ) {
            applyHistoryOcrForIndex(context, safeIndex)
        }
    }

    private fun requestOcrForImageIndex(context: Context, index: Int) {
        if (session.contentOriginState?.value != PickResultContentOrigin.STASH_CLIPBOARD) return
        applyHistoryOcrForIndex(context, index)
    }

    private fun applyHistoryOcrForIndex(context: Context, index: Int) {
        val images = session.panelImagesState?.value.orEmpty()
        val bitmap = images.getOrNull(index) ?: return
        session.ocrTextsByImageIndexState?.value?.get(index)?.let { cached ->
            session.ocrLoadingState?.value = false
            session.ocrAvailableState?.value = true
            session.ocrTextState?.value = cached
            if (session.textSourceState?.value == PickResultTextSource.OCR) {
                clearTranslateState()
                session.textState?.value = cached
                session.activeTextState?.value = cached
            }
            return
        }
        val appContext = appContext ?: context.applicationContext
        val settings = OverlayDependencyAccess.overlayDependencies(appContext)
            ?.settingsRepository
            ?.readSnapshot()
            ?: return
        val modelId = settings.floatBallOcrModelId
        if (modelId.isBlank() || !settings.floatBallOcrFallbackEnabled) return
        if (OcrDependencyAccess.modelRepository(appContext)?.isInstalled(modelId) != true) return

        val requestId = ++session.historyOcrRequestId
        session.historyOcrJob?.cancel()
        session.ocrLoadingState?.value = true
        session.historyOcrJob = historyOcrScope.launch(Dispatchers.IO) {
            val result = runCatching {
                RegionalScreenshotOcr.recognizeBitmapPublic(appContext, modelId, bitmap)
            }.getOrElse {
                com.slideindex.app.ocr.OcrRecognizeResult.Failure(
                    appContext.getString(
                        R.string.ocr_error_recognition_failed,
                        it.localizedMessage ?: it.message ?: appContext.getString(R.string.ocr_error_unknown)
                    )
                )
            }
            withContext(Dispatchers.Main.immediate) {
                if (requestId != session.historyOcrRequestId) return@withContext
                when (result) {
                    is com.slideindex.app.ocr.OcrRecognizeResult.Success -> {
                        val recognized = result.text.trim()
                        session.ocrLoadingState?.value = false
                        session.ocrTextsByImageIndexState?.value =
                            (session.ocrTextsByImageIndexState?.value ?: emptyMap()) + (index to recognized)
                        session.ocrAvailableState?.value = true
                        session.ocrTextState?.value = recognized
                        if (session.textSourceState?.value == PickResultTextSource.OCR) {
                            clearTranslateState()
                            session.textState?.value = recognized
                            session.activeTextState?.value = recognized
                        }
                    }
                    is com.slideindex.app.ocr.OcrRecognizeResult.Failure -> {
                        session.ocrLoadingState?.value = false
                        showOcrError(context, result.reason)
                    }
                }
            }
        }
    }

    private fun recycleOwnedPanelImages() {
        if (session.ownsPanelImagesState?.value != true) return
        val images = session.panelImagesState?.value.orEmpty()
        images.forEach { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        session.panelImagesState?.value = emptyList()
        session.ownsPanelImagesState?.value = false
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        // 日志包：dismiss 有两个静默出口（"正在关闭中" / "本来就没显示"），现场"返回关不掉"
        // 要能分辨是"没人调 dismiss"，还是"调了却被这两个出口挡掉"。
        Log.i(
            TAG,
            "dismiss: visible=${session.pickPanelVisible} dismissing=${session.panelDismissing}" +
                " owner=${session.owner != null} view=${composeView != null}",
        )
        if (session.panelDismissing) return
        if (!session.pickPanelVisible) {
            releaseWarmUpShell()
            return
        }
        lifecycle.beginDismiss()
        // 正在等延后截图的面板被关掉：兜底定时器和 pending 标记一起清，图回来会被丢弃。
        cancelDeferredReveal()
        // 关面板时把图片查看器一起收掉，下次打开不残留全屏层。
        session.imageViewerVisibleState?.value = false
        session.dragSuspended = false
        clearDragImageCache()
        // 「记住上次」：面板隐藏时记录当前模式，下次进入按它还原。
        session.textModeState?.value?.let { rememberTextModeForNextOpen(it) }
        FloatBallOverlay.cancelPickPanelChromeRaiseDeferred()
        OverlaySceneController.onContentPanelHidden()
        session.panelRevealGeneration++
        session.panelRevealedState?.value = false

        val currentOwner = session.owner
        val view = composeView
        val wm = session.windowManager
        if (currentOwner != null && view != null && wm != null) {
            val exitAnimationMs = session.settingsState?.value?.floatBallPickPanelExitAnimationMs
                ?: PickPanelSlideAnimationDefaults.DEFAULT_MS
            currentOwner.lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                kotlinx.coroutines.delay(exitAnimationMs.toLong())
                if (!lifecycle.finishDismissIfStillHidden()) {
                    return@launch // Abort if re-shown
                }

                session.panelVisibilityState?.targetState = false
                if (!lifecycle.finishDismissIfStillHidden()) {
                    return@launch // Abort if re-shown
                }

                session.screenshotState?.value?.let { current ->
                    val owned = session.panelImagesState?.value.orEmpty()
                    if (current !in owned) {
                        current.recycle()
                    }
                }
                session.screenshotState?.value = null
                recycleOwnedPanelImages()
                session.historyOcrJob?.cancel()
                session.historyOcrRequestId++
                session.ocrTextsByImageIndexState?.value = emptyMap()
                session.contentOriginState?.value = PickResultContentOrigin.SCREEN_PICK
                view.visibility = View.GONE
                if (FloatBallImageSearchPanel.isShowing) {
                    FloatBallImageSearchPanel.dismiss()
                }
                clearTranslateState()
                applyPanelShellPassive()
                session.pickPanelVisible = false
                session.panelDismissing = false
                scheduleIdleDestroy()
                com.slideindex.app.service.SlideIndexAccessibilityService.recoverTriggerInteraction(forceReAddChrome = true)
                com.slideindex.app.service.SlideIndexAccessibilityService.refreshOverlaySuppression()
            }
        } else {
            session.panelDismissing = false
        }
    }

    fun destroy() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { destroy() }
            return
        }
        cancelIdleDestroy()
        Log.i(TAG, "destroy invoked pickPanelVisible=$session.pickPanelVisible")
        // 窗口都要摘了：等的图不再有意义，兜底定时器必须一起清（Runnable 里还握着 Context）。
        cancelDeferredReveal()
        session.hiddenBySearchPanel = false
        com.slideindex.app.overlay.searchpanel.SearchPanelSessionState.onPanelClosed = null
        val currentOwner = session.owner
        val view = composeView
        val wm = session.windowManager
        if (currentOwner != null && view != null && wm != null) {
            window.detach()
            session.screenOffReceiver?.let { receiver ->
                appContext?.let { ctx -> runCatching { ctx.unregisterReceiver(receiver) } }
            }
            runCatching { currentOwner.destroy() }

            backHandler?.detach()
            backHandler = null
            session.owner = null
            composeView = null
            session.layoutParams = null
            session.windowManager = null
            session.textState = null
            recycleOwnedPanelImages()
            session.screenshotState = null
            session.panelImagesState = null
            session.currentImageIndexState = null
            session.contentOriginState = null
            session.ownsPanelImagesState = null
            session.ocrTextsByImageIndexState = null
            session.historyOcrJob?.cancel()
            session.historyOcrRequestId = 0
            session.activeTextState = null
            session.textModeState = null
            session.a11yTextState = null
            session.ocrTextState = null
            session.textSourceState = null
            session.textSourceLockedState = null
            session.ocrAutoSwitchPending = false
            session.ocrAvailableState = null
            session.ocrLoadingState = null
            session.a11ySourceEnabledState = null
            session.isShareImageOcrState = null
            session.screenRectState = null
            session.layoutMetaState = null
            session.barcodeResultsState = null
            session.showingTranslationState = null
            session.translateLoadingState = null
            session.panelVisibilityState = null
            session.panelShowTokenState = null
            session.settingsState = null
            session.panelRevealedState = null
            session.dragSuspended = false
            clearDragImageCache()
            session.ocrSwitchOnComplete = false
            session.screenOffReceiver = null
            appContext = null
            session.pickPanelVisible = false
            session.panelDismissing = false
            session.captureSuppressed = false
            session.captureDetached = false
        }
    }

    private fun updateWindowFocusable(editMode: Boolean) {
        // 注意：不可获焦 ≠ 不可见。编辑态要"看得见、点得到、能与输入法交互"；非编辑态也要
        // 可获焦才能收系统返回，但用 ALT_FOCUSABLE_IM 保持不与输入法交互。
        // 走 applyPanelShellPassive() 是"隐藏壳"（NOT_TOUCHABLE + GONE），会把面板直接藏掉。
        applyPanelShellActive(editMode = editMode)
    }

    /** Invisible prefetch shell: must not intercept touches beneath float-ball chrome. */
    private fun applyPanelShellPassive() {
        deactivatePanelBackHandling()
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        view.clearFocus()
        view.visibility = View.GONE
        window.updateLayout(wm, view, params)
    }

    private fun applyPanelShellActive(editMode: Boolean) {
        val wm = session.windowManager ?: return
        val view = composeView ?: return
        val params = session.layoutParams ?: return
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        params.flags = pickResultPanelInputFlags(params.flags, editMode)
        window.updateLayout(wm, view, params)
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        if (editMode) {
            view.requestFocus()
        } else {
            // 浏览态的窗口可获焦以接收系统返回，但不把视图焦点抢给输入法。
            view.clearFocus()
        }
        // 返回处理两种情况都要装：系统返回经 OnBackInvoked 进 dispatchBack，
        // 手势返回由 injector 路由到 requestBackIfShowing()；拆掉它就会"返回关不掉面板"。
        activatePanelBackHandling()
    }

    private fun activatePanelBackHandling() {
        val view = composeView ?: return
        backHandler?.detach()
        backHandler = OverlayViewBackHandler(view, ::handlePanelBack).also { it.attach() }
        // 日志包：这行是"面板到底有没有装返回路"的唯一证据 —— 面板没绑定时，
        // 系统返回只会落到下面那个 App（表现为"手势返回把底下界面退了，面板还在"）。
        backLog(
            "pick panel back binding: activate flags=${flagsLabel(session.layoutParams?.flags ?: 0)}" +
                " focusable=${view.isFocusable} hasWindowFocus=${view.hasWindowFocus()}",
        )
    }

    private fun deactivatePanelBackHandling() {
        if (backHandler != null) {
            backLog("pick panel back binding: deactivate（面板转被动外壳，返回不再归它）") // i18n-ignore
        }
        backHandler?.detach()
        backHandler = null
    }

    /**
     * 日志包：把与"系统返回能不能落到本窗、会不会和输入法交互"直接相关的 flag 翻成人话。
     * `NOT_FOCUSABLE` 在就是**收不到系统返回**（见 `OverlaySidePanelHost.ensurePanelBrowsingInput` 的注释）。
     */
    private fun flagsLabel(flags: Int): String = buildString {
        append(if (flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0) "NOT_FOCUSABLE" else "focusable")
        append(if (flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0) "+ALT_FOCUSABLE_IM" else "")
        append(if (flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0) "+NOT_TOUCHABLE" else "+touchable")
        append("(0x").append(flags.toString(16)).append(")")
    }

    /**
     * 日志包：同一条消息既进 logcat（`adb logcat -s OverlayBack`），
     * 也进 [OverlayBackTrace] 的内存记录（随「分享诊断报告」一键带走，用户不必接 adb）。
     */
    private fun backLog(message: String) {
        Log.i(BACK_TAG, message)
        OverlayBackTrace.record(message)
    }

    private fun ensureWindow(context: Context) {
        if (composeView != null) return

        val textHolder = mutableStateOf<String?>(null)
        val screenshotHolder = mutableStateOf<Bitmap?>(null)
        val panelImagesHolder = mutableStateOf<List<Bitmap>>(emptyList())
        val currentImageIndexHolder = mutableIntStateOf(0)
        val contentOriginHolder = mutableStateOf(PickResultContentOrigin.SCREEN_PICK)
        val ownsPanelImagesHolder = mutableStateOf(false)
        val ocrTextsByImageIndexHolder = mutableStateOf<Map<Int, String>>(emptyMap())
        val activeTextHolder = mutableStateOf("")
        val textModeHolder = mutableStateOf(PickResultTextMode.WORD_TAP)
        val a11yTextHolder = mutableStateOf<String?>(null)
        val ocrTextHolder = mutableStateOf<String?>(null)
        val textSourceHolder = mutableStateOf(PickResultTextSource.A11Y)
        // 来源锁跨面板持久化：关闭后重新取词仍保持锁定状态。
        val textSourceLockedHolder = mutableStateOf(
            PickResultSourceLockPrefs.read(context).first,
        )
        val ocrAvailableHolder = mutableStateOf(false)
        val ocrLoadingHolder = mutableStateOf(false)
        val a11ySourceEnabledHolder = mutableStateOf(true)
        val isShareImageOcrHolder = mutableStateOf(false)
        val screenRectHolder = mutableStateOf<Rect?>(null)
        val layoutMetaHolder = mutableStateOf<ScreenshotLayoutMeta?>(null)
        val barcodeResultsHolder = mutableStateOf<List<BarcodeScanResult>>(emptyList())
        val showingTranslationHolder = mutableStateOf(false)
        val translateLoadingHolder = mutableStateOf(false)
        session.textState = textHolder
        session.screenshotState = screenshotHolder
        session.panelImagesState = panelImagesHolder
        session.currentImageIndexState = currentImageIndexHolder
        session.contentOriginState = contentOriginHolder
        session.ownsPanelImagesState = ownsPanelImagesHolder
        session.ocrTextsByImageIndexState = ocrTextsByImageIndexHolder
        session.activeTextState = activeTextHolder
        session.textModeState = textModeHolder
        session.a11yTextState = a11yTextHolder
        session.ocrTextState = ocrTextHolder
        session.textSourceState = textSourceHolder
        session.textSourceLockedState = textSourceLockedHolder
        session.ocrAvailableState = ocrAvailableHolder
        session.ocrLoadingState = ocrLoadingHolder
        session.a11ySourceEnabledState = a11ySourceEnabledHolder
        session.isShareImageOcrState = isShareImageOcrHolder
        session.screenRectState = screenRectHolder
        session.layoutMetaState = layoutMetaHolder
        session.barcodeResultsState = barcodeResultsHolder
        session.showingTranslationState = showingTranslationHolder
        session.translateLoadingState = translateLoadingHolder
        val initialSettings = readPanelSettings(context)
        val settingsHolder = mutableStateOf(initialSettings)
        session.settingsState = settingsHolder
        val panelRevealedHolder = mutableStateOf(false)
        session.panelRevealedState = panelRevealedHolder
        val imageViewerVisibleHolder = mutableStateOf(false)
        session.imageViewerVisibleState = imageViewerVisibleHolder

        session.panelVisibilityState = androidx.compose.animation.core.MutableTransitionState(false)
        val panelShowTokenHolder = mutableIntStateOf(0)
        session.panelShowTokenState = panelShowTokenHolder
        
        val dialogOwner = OverlayComposeOwner()
        val overlayContext = OverlayCompose.themedContext(context)
        val compose = OverlayCompose.createComposeView(overlayContext, dialogOwner).apply {
            setContent {
                val visibleState = session.panelVisibilityState ?: return@setContent
                if (!visibleState.currentState && !visibleState.targetState) return@setContent
                OverlayTextToolbarProvider {
                val localView = LocalView.current
                val panelShowToken = panelShowTokenHolder.intValue
                val panelRevealed by panelRevealedHolder
                val panelNotificationHolder = remember { mutableStateOf<PickResultPanelNotification?>(null) }
                val showInPanelMessage: (String?, Boolean) -> Unit = { msg, success ->
                    panelNotificationHolder.value = msg?.let { PickResultPanelNotification(it, success) }
                }
                val text by textHolder
                val screenshot by screenshotHolder
                val panelImages by panelImagesHolder
                val currentImageIndex by currentImageIndexHolder
                val contentOrigin by contentOriginHolder
                val activeText by activeTextHolder
                val textMode by textModeHolder
                val ocrText by ocrTextHolder
                val textSource by textSourceHolder
                val textSourceLocked by textSourceLockedHolder
                val ocrAvailable by ocrAvailableHolder
                val ocrLoading by ocrLoadingHolder
                val a11ySourceEnabled by a11ySourceEnabledHolder
                val isShareImageOcr by isShareImageOcrHolder
                val screenRect by screenRectHolder
                val layoutMeta by layoutMetaHolder
                val barcodeResults by barcodeResultsHolder
                val showingTranslation by showingTranslationHolder
                val translateLoading by translateLoadingHolder
                val settings by settingsHolder
                val imageViewerVisible by imageViewerVisibleHolder
                LaunchedEffect(overlayContext) {
                    val flow = OverlayDependencyAccess.overlayDependencies(overlayContext)
                        ?.settingsRepository
                        ?.settings
                        ?: return@LaunchedEffect
                    flow.collect { settingsHolder.value = it }
                }
                LaunchedEffect(text) {
                    if (text != null) {
                        activeTextHolder.value = text.orEmpty()
                    }
                }
                // 「复制后清选择」请求：sink 判定"复制且保留"且开关打开时自增，Content 透传到选区状态所有者。
                var clearSelectionRequest by remember { mutableIntStateOf(0) }
                val todoScope = rememberCoroutineScope()
                val todoActionHandler: (PickResultTodoSource, PickResultTodoAction) -> Unit = { source, action ->
                    val image = panelImages.getOrNull(currentImageIndex) ?: screenshot
                    val baseText = text?.takeIf { it.isNotBlank() } ?: activeText.takeIf { it.isNotBlank() }.orEmpty()
                    val imagePath = if (source == PickResultTodoSource.IMAGE && image != null) {
                        TodoStore.importBitmap(overlayContext, image)
                    } else {
                        null
                    }
                    when (action) {
                        PickResultTodoAction.ADD, PickResultTodoAction.PIN -> {
                            val input = baseText.ifBlank {
                                if (imagePath != null) {
                                    overlayContext.getString(R.string.pick_result_todo_image_title)
                                } else {
                                    ""
                                }
                            }
                            val added = TodoRecognitionRunner.addDirectTodo(
                                context = overlayContext,
                                text = input,
                                pinned = action == PickResultTodoAction.PIN,
                                imagePath = imagePath,
                            )
                            showInPanelMessage(
                                overlayContext.getString(
                                    if (added) R.string.pick_result_todo_added
                                    else R.string.float_ball_action_failed
                                ),
                                added,
                            )
                        }

                        PickResultTodoAction.AI -> {
                            if (baseText.isBlank()) {
                                showInPanelMessage(
                                    overlayContext.getString(
                                        R.string.todo_recognition_failed,
                                        "未获取到文字", // i18n-ignore
                                    ),
                                    false,
                                )
                            } else {
                                todoScope.launch {
                                    val result = TodoRecognitionRunner.runWithInput(
                                        overlayContext,
                                        baseText,
                                        TodoRecognitionMode.AI,
                                        imagePath = imagePath,
                                    )
                                    result.fold(
                                        onSuccess = { count ->
                                            showInPanelMessage(
                                                if (count > 0) {
                                                    overlayContext.getString(
                                                        R.string.todo_recognition_success,
                                                        count,
                                                    )
                                                } else {
                                                    overlayContext.getString(R.string.todo_recognition_none)
                                                },
                                                count > 0,
                                            )
                                        },
                                        onFailure = { error ->
                                            showInPanelMessage(
                                                overlayContext.getString(
                                                    R.string.todo_recognition_failed,
                                                    error.message.orEmpty(),
                                                ),
                                                false,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                CompositionLocalProvider(LocalPickResultTodoAction provides todoActionHandler) {
                FloatBallPickResultContent(
                    panelShowToken = panelShowToken,
                    clearSelectionRequest = clearSelectionRequest,
                    panelRevealed = panelRevealed,
                    panelNotification = panelNotificationHolder.value,
                    // 提示条 2 秒后自己清空（Content 侧回调）。写入统一走 showInPanelMessage(msg, success)。
                    onShowInPanelMessage = { panelNotificationHolder.value = it },
                    text = text,
                    screenshot = screenshot,
                    panelImages = panelImages,
                    currentImageIndex = currentImageIndex,
                    contentOrigin = contentOrigin,
                    activeText = activeText,
                    textMode = textMode,
                    textSource = textSource,
                    sourceLocked = textSourceLocked,
                    onSourceLockToggle = {
                        val locked = !textSourceLockedHolder.value && textSourceHolder.value != PickResultTextSource.BARCODE
                        textSourceLockedHolder.value = locked
                        PickResultSourceLockPrefs.write(
                            overlayContext,
                            locked,
                            if (locked) textSourceHolder.value.takeIf { source ->
                                source == PickResultTextSource.A11Y || source == PickResultTextSource.OCR
                            } else null,
                        )
                        if (!locked) {
                            // 解锁：恢复自动选择；若锁定期间 OCR 完成自动切换被拦下，现在补切到 OCR。
                            val pending = session.ocrAutoSwitchPending
                            session.ocrAutoSwitchPending = false
                            val barcodeText = barcodeResultsHolder.value.joinDisplayText()
                            val preferBarcode = PickResultTextSourcePolicy.preferBarcode(
                                settings.floatBallPickBarcodeFirst,
                                barcodeText,
                            )
                            if (preferBarcode) {
                                clearTranslateState()
                                textSourceHolder.value = PickResultTextSource.BARCODE
                                textHolder.value = barcodeText
                                activeTextHolder.value = barcodeText
                            } else if (pending &&
                                ocrAvailableHolder.value &&
                                textSourceHolder.value != PickResultTextSource.OCR
                            ) {
                                clearTranslateState()
                                textSourceHolder.value = PickResultTextSource.OCR
                                val switched = textForSource(
                                    source = PickResultTextSource.OCR,
                                    a11yText = a11yTextHolder.value,
                                    ocrText = ocrTextHolder.value,
                                    barcodeResults = barcodeResultsHolder.value,
                                )
                                textHolder.value = switched
                                activeTextHolder.value = switched
                            }
                        }
                    },
                    ocrAvailable = ocrAvailable,
                    a11yAvailable = a11ySourceEnabled,
                    ocrLoading = ocrLoading,
                    isShareImageOcr = isShareImageOcr,
                    barcodeResults = barcodeResults,
                    showingTranslation = showingTranslation,
                    translateLoading = translateLoading,
                    onBackgroundOcr = {
                        ShareImageOcrCoordinator.moveToBackground(overlayContext)
                    },
                    imageSearchPickPanelTransparency = settings.floatBallImageSearchPickPanelTransparency,
                    textSizeSp = settings.floatBallPickTextSizeSp,
                    searchEngines = settings.searchEngines,
                    searchEngineGridColumns = settings.searchEngineGridColumns,
                    searchEngineGridRows = settings.searchEngineGridRows,
                    searchEngineShowLabels = settings.searchEngineShowLabels,
                    appSettings = settings,
                    onImageClick = {
                        // 这个回调不能把异常抛回主线程：浮层与无障碍服务同在 :overlay 进程，
                        // 一个未捕获异常就会连无障碍一起带走（真机踩过：弹窗布局解析失败 → 无障碍掉线）。
                        runCatching {
                            screenshot?.let { bmp ->
                                val ctx = appContext ?: overlayContext
                                val meta = layoutMeta ?: buildScreenshotLayoutMeta(
                                    bitmap = bmp,
                                    screenWidthPx = overlayContext.resources.displayMetrics.widthPixels,
                                    screenHeightPx = overlayContext.resources.displayMetrics.heightPixels,
                                )
                                val pickReturnContext = capturePickReturnContextForEditor()
                                val opened = FloatBallTextPick.viewScreenshot(
                                    ctx,
                                    bmp,
                                    settings.defaultImageViewerPackage,
                                    screenRect,
                                    meta,
                                    pickReturnContext,
                                )
                                if (opened) {
                                    dismiss()
                                }
                            }
                        }.onFailure {
                            android.util.Log.w(TAG, "onImageClick failed", it)
                        }
                    },
                    onImageIndexChange = { index ->
                        setCurrentImageIndex(overlayContext, index)
                    },
                    imageViewerVisible = imageViewerVisible,
                    onImageViewerVisibleChange = { imageViewerVisibleHolder.value = it },
                    onEditImage = {
                        val bmp = screenshot
                        if (bmp != null && !bmp.isRecycled) {
                            val ctx = appContext ?: overlayContext
                            val meta = layoutMeta ?: buildScreenshotLayoutMeta(
                                bitmap = bmp,
                                screenWidthPx = overlayContext.resources.displayMetrics.widthPixels,
                                screenHeightPx = overlayContext.resources.displayMetrics.heightPixels,
                            )
                            val opened = FloatBallTextPick.openBuiltinImageEditor(
                                context = ctx,
                                bitmap = bmp,
                                screenRect = screenRect,
                                layoutMeta = meta,
                                pickReturnContext = capturePickReturnContextForEditor(),
                            )
                            // 编辑器和取词面板都是系统浮层：进入编辑器前收起面板；
                            // 从编辑器返回后保持关闭，不重新 showResult。
                            if (opened) {
                                dismiss()
                            }
                        }
                    },
                    onTextSourceChange = { source ->
                        if (source == PickResultTextSource.A11Y && !a11ySourceEnabledHolder.value) {
                            return@FloatBallPickResultContent
                        }
                        if (source == PickResultTextSource.OCR && !ocrAvailable) {
                            return@FloatBallPickResultContent
                        }
                        if (source == PickResultTextSource.BARCODE && barcodeResultsHolder.value.isEmpty()) {
                            return@FloatBallPickResultContent
                        }
                        session.textSourceChosenByUser = true
                        clearTranslateState()
                        session.ocrAutoSwitchPending = false
                        textSourceHolder.value = source
                        if (textSourceLockedHolder.value &&
                            (source == PickResultTextSource.A11Y || source == PickResultTextSource.OCR)
                        ) {
                            // 锁定状态下手动切换来源：锁定继续生效，并记住新的来源。
                            PickResultSourceLockPrefs.write(overlayContext, true, source)
                        }
                        val switched = textForSource(
                            source = source,
                            a11yText = a11yTextHolder.value,
                            ocrText = ocrTextHolder.value,
                            barcodeResults = barcodeResultsHolder.value
                        )
                        textHolder.value = switched
                        activeTextHolder.value = switched
                        if (source == PickResultTextSource.OCR &&
                            contentOriginHolder.value == PickResultContentOrigin.STASH_CLIPBOARD
                        ) {
                            requestOcrForImageIndex(overlayContext, currentImageIndexHolder.intValue)
                        }
                    },
                    onActiveTextChange = { activeTextHolder.value = it },
                    onTextModeChange = { mode ->
                        val previousMode = textModeHolder.value
                        textModeHolder.value = mode
                        updateWindowFocusableForMode(mode)
                        rememberTextModeForNextOpen(mode)
                        if (previousMode == PickResultTextMode.EDIT && mode != PickResultTextMode.EDIT) {
                            requestPanelFocus()
                        }
                    },
                    onDismiss = {
                        when {
                            FloatBallImageSearchPanel.isShowing -> FloatBallImageSearchPanel.dismiss()
                            else -> dismiss()
                        }
                    },
                    onTextChange = { textHolder.value = it },
                    onCopy = { value, trigger ->
                        FloatBallTextPick.copyText(context, value)
                        // 复制后必须有可见反馈：非分词模式下长按选中文本、点自绘工具条的复制按钮时
                        // 面板**保持打开**，此前只有一次震动（触觉反馈关掉或设备无马达就等于零反馈），
                        // 用户报「复制了没有任何提示」。这里用挂在无障碍层的 OverlayToastWindow ——
                        // 它稳定压在面板之上，且在"复制后关闭面板"那一支也能活下来。
                        // 刻意不用面板内提示条 showInPanelMessage：那个已有 12 处调用点承载
                        // 保存/收纳等操作的反馈，和复制提示叠在一起会出现两条提示。
                        OverlayToastWindow.show(context, context.getString(R.string.float_ball_text_copied))
                        if (settingsHolder.value.floatBallPickHapticEnabled) {
                            val vibrator = context.getSystemService(android.os.Vibrator::class.java)
                                ?: (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                            var vibrated = false
                            if (vibrator?.hasVibrator() == true) {
                                try {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        vibrator.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK))
                                        vibrated = true
                                    }
                                } catch (_: Throwable) {}
                                if (!vibrated) {
                                    try {
                                        vibrator.vibrate(android.os.VibrationEffect.createOneShot(20L, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                                        vibrated = true
                                    } catch (_: Throwable) {}
                                }
                            }
                            if (!vibrated) {
                                composeView?.performHapticFeedback(
                                    android.view.HapticFeedbackConstants.CONTEXT_CLICK,
                                    android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                )
                            }
                        }
                        // 收起判定集中在这一处：点击随「复制后自动收起面板」开关、长按镜像、
                        // 选中文本工具条复制恒保留（不随开关翻转）。
                        val autoDismiss = settingsHolder.value.floatBallPickCopyDismissPanel
                        val dismissAfterCopy = when (trigger) {
                            CopyTrigger.Click -> autoDismiss
                            CopyTrigger.LongPress -> !autoDismiss
                            CopyTrigger.SelectionCopy -> false
                        }
                        if (dismissAfterCopy) {
                            dismiss()
                        } else if (settingsHolder.value.floatBallPickClearSelectionOnCopy) {
                            // 保留面板时清掉当前选区，方便直接选下一段（独立开关，与收起开关正交）。
                            clearSelectionRequest++
                        }
                    },
                    onShareText = {
                        // 分享面板点中目标前会调这个 lambda 收起本面板，避免目标 App 被它盖住。
                        FloatBallTextPick.shareText(context, it) { dismiss() }
                    },
                    onShareTextToDefault = { value ->
                        // 设了默认目标：点一下直接发；没发出去（没设/已卸载）回退到弹面板。
                        FloatBallTextPick.shareTextToDefault(context, value) { dismiss() }
                    },
                    onStartTextDrag = { value ->
                        // 长按分享键：起系统拖拽，面板自己会藏起来（见 suspendForDrag），
                        // 「恢复 / 取消」交给流转栏，和其它拖拽源一致。
                        // 只有条码没有正文时分享键仍可点，但没什么可拖的：静默忽略，别弹失败。
                        val view = composeView
                        if (value.isNotBlank() && (view == null || !PickResultDrag.text(view, value, isDarkTheme()))) {
                            showInPanelMessage(overlayContext.getString(R.string.float_ball_action_failed), false)
                        }
                    },
                    onStartImageDrag = {
                        val view = composeView
                        val bitmap = screenshotHolder.value
                        val dragContext = appContext ?: overlayContext.applicationContext
                        if (view == null || bitmap == null || bitmap.isRecycled ||
                            !PickResultDrag.image(view, dragContext, bitmap, dragImageUriFor(dragContext, bitmap))
                        ) {
                            // 起拖失败必须可见：这个提示以前只在面板里，面板一藏用户就以为"什么都没发生"。
                            Toast.makeText(
                                dragContext,
                                R.string.float_ball_action_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                            showInPanelMessage(overlayContext.getString(R.string.float_ball_action_failed), false)
                        }
                    },
                    onProcessText = { value, target ->
                        // 同分享：切出去之前先收面板，目标 App 才不会被浮窗盖住。
                        FloatBallTextPick.processText(
                            context = context,
                            text = value,
                            targetPackage = target.packageName,
                            targetActivity = target.activityName,
                        ) { dismiss() }
                    },
                    onTranslate = { FloatBallTranslateCoordinator.translate(context, it) },
                    onTranslateTargetSelect = { code ->
                        // 长按翻译键弹出的目标语言菜单里选一项：写设置 + Toast 确认。
                        android.util.Log.i(
                            "PickTranslate",
                            "panel onTranslateTargetSelect code=$code",
                        )
                        val repository = OverlayDependencyAccess.overlayDependencies(overlayContext)
                            ?.settingsRepository
                        if (repository != null) {
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                repository.setFloatBallTranslateTargetLang(code)
                            }
                            val languageName = com.slideindex.app.translate.TranslateLanguageCatalog
                                .find(code)?.displayName ?: code
                            Toast.makeText(
                                overlayContext.applicationContext,
                                overlayContext.getString(
                                    R.string.pick_result_translate_target_switched,
                                    languageName,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onRemoveSpaces = { value, removeAll ->
                        textHolder.value = if (removeAll) {
                            value.replace(Regex("\\s+"), "")
                        } else {
                            value.trim()
                        }
                    },
                    onSaveScreenshot = {
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        val delayDelete = settingsHolder.value.imageEditorDelayDeleteEnabled
                        if (delayDelete) {
                            val uri = FloatBallTextPick.saveScreenshotReturningUri(
                                overlayContext,
                                bitmap,
                                ingestToHistory = false,
                            )
                            if (uri != null) {
                                ImageEditorSavedImageDeleteScheduler.scheduleDeleteAfterMinutes(
                                    overlayContext,
                                    uri,
                                    5L,
                                )
                                val msg = overlayContext.getString(R.string.inspire_image_edit_save_auto_delete)
                                Toast.makeText(overlayContext.applicationContext, msg, Toast.LENGTH_SHORT).show()
                                showInPanelMessage(msg, true)
                            } else {
                                showInPanelMessage(overlayContext.getString(R.string.float_ball_action_failed), false)
                            }
                        } else {
                            val saved = FloatBallTextPick.saveScreenshot(context, bitmap)
                            showInPanelMessage(
                                context.getString(
                                    if (saved) R.string.float_ball_screenshot_saved else R.string.float_ball_action_failed
                                ),
                                saved,
                            )
                        }
                    },
                    onSaveScreenshotLongClick = {
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        val delayDelete = settingsHolder.value.imageEditorDelayDeleteEnabled
                        if (!delayDelete) {
                            val uri = FloatBallTextPick.saveScreenshotReturningUri(
                                overlayContext,
                                bitmap,
                                ingestToHistory = false,
                            )
                            if (uri != null) {
                                ImageEditorSavedImageDeleteScheduler.scheduleDeleteAfterMinutes(
                                    overlayContext,
                                    uri,
                                    5L,
                                )
                                val msg = overlayContext.getString(R.string.inspire_image_edit_save_auto_delete)
                                Toast.makeText(overlayContext.applicationContext, msg, Toast.LENGTH_SHORT).show()
                                showInPanelMessage(msg, true)
                            } else {
                                showInPanelMessage(overlayContext.getString(R.string.float_ball_action_failed), false)
                            }
                        } else {
                            val saved = FloatBallTextPick.saveScreenshot(context, bitmap)
                            val msg = context.getString(
                                if (saved) R.string.float_ball_screenshot_saved else R.string.float_ball_action_failed
                            )
                            Toast.makeText(overlayContext.applicationContext, msg, Toast.LENGTH_SHORT).show()
                            showInPanelMessage(msg, saved)
                        }
                    },
                    onShareScreenshot = {
                        // 同文字分享：弹出面板时先留着本面板，点中目标（或退回系统面板）时才收 ——
                        // 否则取消分享会把 OCR 结果和这张图一起丢掉。
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        FloatBallTextPick.shareScreenshot(context, bitmap) { dismiss() }
                    },
                    onShareScreenshotToDefault = {
                        // 设了默认目标：点一下直接发；没发出去（没设/已卸载）回退到弹面板。
                        val bitmap = screenshotHolder.value
                        if (bitmap == null || bitmap.isRecycled) {
                            false
                        } else {
                            FloatBallTextPick.shareScreenshotToDefault(context, bitmap) { dismiss() }
                        }
                    },
                    onImageShareEngineClick = { engine, smallWindow ->
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        // 之前这里没传 settings/fullscreen，所以分页图片区与长按弹出的一行永远全屏。
                        val launched = SearchEngineLauncher.launchImageShare(
                            context,
                            engine,
                            bitmap,
                            settings.searchEngines,
                            settings = settings,
                            fullscreen = settings.shouldLaunchFullscreen(smallWindow),
                        )
                        if (launched) {
                            dismiss()
                        }
                    },
                    onImageSearch = {
                        val bitmap = screenshotHolder.value
                            ?.takeIf { !it.isRecycled }
                            ?: return@FloatBallPickResultContent
                        // 图片走搜索面板的「搜图」模式（与系统分享 / 拖拽进来的图片同一条路）。
                        // 取词面板这里**不收起**：搜索面板盖在上面，返回后自然回到取词面板。
                        //
                        // 交给搜索面板的是**副本**：取词面板 dismiss 时会 recycle 自己那张图，
                        // 搜索面板还活着的话共享引用会直接踩到 recycled bitmap。
                        val shareCopy = runCatching {
                            bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
                        }.getOrNull()
                        if (shareCopy == null) {
                            FloatBallImageSearchPanel.show(context, bitmap)
                        } else {
                            SearchPanelSessionState.pushImage(shareCopy)
                            // 预热壳会先于取词面板挂窗，直接 show 会被取词面板盖住；先释放预热壳，
                            // 让 show 重新建窗（新窗口最后 add，天然在最上层）。
                            // 不能用 remove+add 抢层：会销毁 Compose 组合并触发 ViewTreeLifecycleOwner 崩溃。
                            SearchPanelOverlayWindow.releaseWarmShellForPickPanel()
                            if (!SearchPanelOverlayWindow.show(context)) {
                                // 面板没起来（无障碍/宿主未就绪）时保留旧行为，别让搜图变成无响应。
                                SearchPanelSessionState.pushImage(null)
                                shareCopy.recycle()
                                FloatBallImageSearchPanel.show(context, bitmap)
                            } else {
                                // 搜索面板挂在更低的 WindowToken 上，会被取词面板压住；
                                // 搜索面板显示成功后把取词面板藏起来，返回时由 onPanelClosed 恢复。
                                hideForSearchPanel()
                            }
                        }
                    },
                    onCopyImage = {
                        // 长按图片 = 复制当前页（翻页时 screenshotHolder 已同步成当前这张）。
                        val bitmap = screenshotHolder.value
                        if (bitmap == null || bitmap.isRecycled) {
                            showInPanelMessage(overlayContext.getString(R.string.float_ball_action_failed), false)
                        } else {
                            // 与面板内其它动作一致：受「取词面板触觉反馈」开关控制，长按受理时震一次。
                            if (settingsHolder.value.floatBallPickHapticEnabled) {
                                composeView?.performHapticFeedback(
                                    android.view.HapticFeedbackConstants.CONTEXT_CLICK,
                                    android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
                                )
                            }
                            // 不关面板：长按是顺手动作，dismiss 还会回收面板持有的位图，与后台压缩抢时序。
                            FloatBallTextPick.copyImageAsync(overlayContext, bitmap) { copied ->
                                showInPanelMessage(
                                    overlayContext.getString(
                                        if (copied) {
                                            R.string.float_ball_image_copied
                                        } else {
                                            R.string.float_ball_action_failed
                                        }
                                    ),
                                    copied,
                                )
                            }
                        }
                    },
                    onSearchEngineClick = { engine, longPressTriggered ->
                        val query = activeTextHolder.value
                        val launched = SearchEngineLauncher.launchText(
                            context,
                            engine,
                            query,
                            settings,
                            longPressTriggered
                        )
                        if (launched) {
                            SearchPanelQueryBridge.rememberQuery(context, query)
                            dismiss()
                        }
                    },
                    onSearchQuickLaunch = { fullscreen ->
                        val engine = SearchEngineStore.findTextEngineById(
                            settings.searchEngines,
                            settings.floatBallPickDefaultSearchEngineId
                        )
                        if (engine != null) {
                            val query = activeTextHolder.value
                            val launched = SearchEngineLauncher.launchTextWithWindowMode(
                                context,
                                engine,
                                query,
                                settings,
                                fullscreen
                            )
                            if (launched) {
                                SearchPanelQueryBridge.rememberQuery(context, query)
                                dismiss()
                            }
                        }
                    },
                    onPinTextToScreen = { value ->
                        StashCoordinator.pinTextToScreen(overlayContext, value)
                        dismiss()
                    },
                    onStashText = { value ->
                        StashCoordinator.addText(
                            value,
                            source = StashMetaRepository.SOURCE_PICK,
                        ) { success ->
                            showInPanelMessage(
                                overlayContext.getString(
                                    if (success) R.string.stash_saved else R.string.stash_save_failed
                                ),
                                success,
                            )
                        }
                    },
                    onGenerateQr = { value ->
                        PickResultQrOverlayWindow.show(
                            context = overlayContext,
                            settings = settingsHolder.value,
                            text = value,
                        )
                    },
                    onPinImageToScreen = {
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        val meta = layoutMeta ?: buildScreenshotLayoutMeta(
                            bitmap = bitmap,
                            screenWidthPx = overlayContext.resources.displayMetrics.widthPixels,
                            screenHeightPx = overlayContext.resources.displayMetrics.heightPixels
                        )
                        StashCoordinator.pinImageToScreen(
                            overlayContext,
                            bitmap,
                            screenRect,
                            meta
                        )
                        dismiss()
                    },
                    onStashImage = {
                        val bitmap = screenshotHolder.value ?: return@FloatBallPickResultContent
                        val metrics = overlayContext.resources.displayMetrics
                        val (displayW, displayH) = resolvePinImageDisplaySizePx(
                            bitmap = bitmap,
                            screenRect = screenRect,
                            layoutMeta = layoutMeta ?: buildScreenshotLayoutMeta(
                                bitmap = bitmap,
                                screenWidthPx = metrics.widthPixels,
                                screenHeightPx = metrics.heightPixels
                            ),
                            screenWidthPx = metrics.widthPixels,
                            screenHeightPx = metrics.heightPixels
                        )
                        StashCoordinator.addImage(
                            bitmap = bitmap,
                            pinDisplayWidthPx = displayW,
                            pinDisplayHeightPx = displayH,
                            source = StashMetaRepository.SOURCE_PICK,
                        ) { success ->
                            showInPanelMessage(
                                overlayContext.getString(
                                    if (success) R.string.stash_saved else R.string.stash_save_failed
                                ),
                                success,
                            )
                        }
                    },
                    screenRect = screenRect,
                    layoutMeta = layoutMeta,
                    resolveLinkAppPreview = { url ->
                        val preview = com.slideindex.app.link.previewLinkTarget(
                            context = overlayContext.applicationContext,
                            url = url,
                            sourceText = textHolder.value
                        )
                        preview?.icon to preview?.label
                    }
                )
                }
                }
            }
        }

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: run {
                dialogOwner.destroy()
                return
            }
        val params = buildLayoutParams(context)
        val added = window.attach(wm, compose, params)
        if (!added) {
            dialogOwner.destroy()
            Log.e(TAG, "failed to add pick result panel")
            return
        }
        if (FloatBallOverlay.isShowing) {
            FloatBallOverlay.scheduleChromeAbovePanels(delayMs = 0L)
        }
        OverlayPanelSystemGestureExclusion.attach(compose)
        OverlaySceneController.onContentPanelShown()

        session.windowManager = wm
        composeView = compose
        session.owner = dialogOwner
        session.layoutParams = params
        appContext = context.applicationContext as android.app.Application
        registerScreenOffReceiver(context)
        applyPanelShellPassive()
    }

    private fun buildLayoutParams(context: Context): WindowManager.LayoutParams {
        val params = OverlayPanelLayoutParams.pickResultPanel(context)
        val spec = OverlayMaterialSpec.fromContext(context)
        if (spec.isPickResultBackdropBlurEnabled) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                params.setBlurBehindRadius(spec.backdropBlurRadiusPx(context.resources.displayMetrics.density))
            }
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
            params.dimAmount = (spec.backdropDimPercent.coerceIn(0, 100) / 100f).coerceIn(0f, 1f)
        }
        return params
    }

    private fun registerScreenOffReceiver(context: Context) {
        if (session.screenOffReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) dismiss()
            }
        }
        session.screenOffReceiver = receiver
        runCatching { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF)) }
    }

    /**
     * 没有显式 `initialTextMode` 时的进入模式：按「点词默认状态」设置计算
     * （记住上次 / 始终开启 / 始终关闭），显式入口不受影响。
     */
    private fun defaultTextModeFor(@Suppress("UNUSED_PARAMETER") text: String?): PickResultTextMode {
        val settings = session.settingsState?.value
        return resolvePickResultEnterTextMode(
            explicit = null,
            defaultState = settings?.floatBallPickTextModeDefault ?: PickResultTextModeDefault.ALWAYS_ON,
            lastStoredMode = session.rememberedTextMode?.let(PickResultTextModeStore::toStorageKey)
                ?: settings?.floatBallPickTextModeLastMode,
        )
    }

    /**
     * 记录「上次退出面板时的点词状态」。
     *
     * 同步更新内存值（DataStore 回流有延迟，短时间重开面板要立刻生效），
     * 同时异步写盘（跨进程/重启后仍能读到）。
     */
    private fun rememberTextModeForNextOpen(mode: PickResultTextMode) {
        session.rememberedTextMode = mode
        if (session.persistedTextMode == mode) return
        val context = appContext ?: return
        val repository = OverlayDependencyAccess.overlayDependencies(context)?.settingsRepository ?: return
        session.persistedTextMode = mode
        val storageKey = PickResultTextModeStore.toStorageKey(mode)
        textModePersistScope.launch {
            runCatching { repository.setFloatBallPickTextModeLastMode(storageKey) }
                .onFailure { Log.w(TAG, "persist pick text mode failed", it) }
        }
    }
}

/** 长按翻译键时的目标语言轮换：中文 ⇄ 英文（其它/跟随应用都先落到中文）。 */
private fun nextTranslateTargetLanguage(current: String): String {
    val normalized = current.lowercase().substringBefore('-')
    return if (normalized == "zh") "en" else "zh"
}
