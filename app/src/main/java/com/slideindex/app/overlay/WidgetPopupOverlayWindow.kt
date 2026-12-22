package com.slideindex.app.overlay

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import com.slideindex.app.di.OverlayDependencies
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.monitoring.OverlayPerformanceMonitorBinding
import com.slideindex.app.overlay.compositor.OverlaySceneController
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.service.WidgetBindTrampolineActivity
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.widget.WidgetPanelDefaults
import com.slideindex.app.widget.WidgetPanelGridLogic
import com.slideindex.app.widget.WidgetPanelLayoutMetrics
import com.slideindex.app.widget.WidgetPanelPage
import com.slideindex.app.widget.WidgetClickClosePolicy
import com.slideindex.app.widget.WidgetPopupCardLayout
import com.slideindex.app.widget.WidgetPopupHost
import com.slideindex.app.widget.WidgetPopupRootLayout
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Samsung OHO+ style full-screen transparent overlay window hosting pure native widget popup card.
 */
@SuppressLint("StaticFieldLeak") // Overlay singleton; views/handlers cleared in cleanup()
object WidgetPopupOverlayWindow {
  private val mainHandler = Handler(Looper.getMainLooper())
  private val overlayScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  /** 延后执行的销毁任务；单独持有引用，便于同一帧内再次 [show] 时撤销。 */
  private val cleanupRunnable = Runnable { cleanup() }

  private var windowManager: WindowManager? = null
  private val attachment = com.slideindex.app.overlay.WindowAttachment("widget-popup")
  private var rootLayout: WidgetPopupRootLayout? = null
  /** 面板原生视图树里 ComposeView（内置组件卡片）用的 ViewTree 生命周期宿主。 */
  private var rootComposeOwner: com.slideindex.app.overlay.OverlayComposeOwner? = null
  private var cardLayout: WidgetPopupCardLayout? = null
  private var layoutParams: WindowManager.LayoutParams? = null

  private var isVisible = false
  private var blockingTouches = true
  /**
   * [dismiss] 已经把「拆视图 / 销毁 Composition」挪到主线程下一拍。
   *
   * 防重入：同一帧里可能连续 dismiss()（卡片点击 + 外部返回 + 屏幕熄灭），
   * 只排一次销毁，避免对同一份 owner 重复 destroy。
   */
  @Volatile
  private var dismissScheduled = false
  private var currentSettings: AppSettings? = null
  private var currentSide: PanelSide? = null
  private var currentAnchorRawY: Float? = null
  private var isWidgetAddFlowActive = false

  @Volatile
  private var pendingPagesToSave: List<WidgetPanelPage>? = null
  private val screenOffDismissReceiver = ScreenOffDismissReceiver { dismiss() }
  private var chromeRaiseRunnable: Runnable? = null
  private var appContext: Context? = null
  private var overlayDeps: OverlayDependencies? = null
  private var settingsCollectJob: Job? = null
  private var suspendedForPicker = false
  private var savedFlagsBeforePickerSuspend: Int? = null
  private var backHandler: OverlayViewBackHandler? = null
  private var chromeRaiseToken = 0

  val isShowing: Boolean
    get() = rootLayout != null && isVisible && !suspendedForPicker

  val isAddFlowActive: Boolean
    get() = isWidgetAddFlowActive

  fun show(
    context: Context,
    settings: AppSettings,
    side: PanelSide? = null,
    anchorRawY: Float? = null,
    /**
     * 打开时停在哪一页（`WidgetPanelPage.id` 的十进制字符串；动作绑定里存的就是它）。
     * null / 空串 / 已删除的页 = 第一页，与旧版行为一致。
     */
    initialPageId: String? = null,
  ): Boolean {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      var result = false
      val latch = java.util.concurrent.CountDownLatch(1)
      mainHandler.post {
        result = show(context, settings, side, anchorRawY, initialPageId)
        latch.countDown()
      }
      runCatching { latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
      return result
    }
    if (isShowing) {
      if (isVisible) return true
      cleanup()
    }
    // 上一次 dismiss() 的销毁可能还排在消息队列里；先同步收掉旧窗口，
    // 否则新面板建好后会被那次延后的 cleanup 拆掉。
    flushScheduledCleanup()
    if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
      Log.w(TAG, "show: accessibility service not enabled")
      return false
    }

    // 每次打开面板都重建宿主视图：跨会话复用 AppWidgetHostView 会让集合型
    // 小组件的行级点击绑定失效（表现为“看得见、点不动 / 只开 app”）。
    WidgetPopupHost.clearCachedHostViews()
    WidgetClickClosePolicy.mode = WidgetClickClosePolicy.modeFromSetting(
      settings.widgetPanelCloseOnClickMode,
    )

    val hostContext = overlayHostContext()
      ?: run {
        Log.w(TAG, "show: accessibility service not connected")
        return false
      }
    val deps = OverlayDependencyAccess.overlayDependencies(hostContext)
      ?: run {
        Log.w(TAG, "show: accessibility service deps unavailable")
        return false
      }

    val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
      ?: return false
    val density = hostContext.resources.displayMetrics.density
    val screenWidthPx = hostContext.resources.displayMetrics.widthPixels
    val screenHeightPx = hostContext.resources.displayMetrics.heightPixels
    val isPortrait = hostContext.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    val effectivePages = WidgetPanelDefaults.effectivePages(settings.widgetPanelPages)
    // 动作可以指定「打开哪一页」；取不到（空串/页已删）就退回第一页。
    val initialPageIndex = effectivePages
      .indexOfFirst { it.id.toString() == initialPageId }
      .takeIf { it >= 0 } ?: 0
    val initialPage = effectivePages[initialPageIndex]
    val initialBox = WidgetPanelLayoutMetrics.computePanelBox(
      screenWidthPx = screenWidthPx,
      page = initialPage,
      density = density,
      pageCount = effectivePages.size,
      screenHeightPx = screenHeightPx,
      isPortrait = isPortrait,
    )

    val root = WidgetPopupRootLayout(hostContext, onDismissOutside = { dismiss() })
    // 内置组件卡片是 ComposeView，挂在原生视图树里；Compose 的 recomposer 会从窗口根视图
    // 向上找 ViewTreeLifecycleOwner，所以必须把它挂在 root 上，否则 attach 时直接崩。
    val composeOwner = com.slideindex.app.overlay.OverlayComposeOwner()
    root.setViewTreeLifecycleOwner(composeOwner)
    root.setViewTreeViewModelStoreOwner(composeOwner)
    root.setViewTreeSavedStateRegistryOwner(composeOwner)
    rootComposeOwner = composeOwner
    val card = WidgetPopupCardLayout(
      context = hostContext,
      hostContext = hostContext,
      deps = deps,
      settings = settings,
      initialPageIndex = initialPageIndex,
      onDismiss = { dismiss() },
      onSavePages = { pages -> savePages(pages) }
    )
    // 各页的列数/单元宽度/可见行数/上边距可以不同，切页或改设置时按当前页重算整卡尺寸。
    card.onPageMetricsChanged = { page -> applyCardBoxForPage(page) }
    card.onOpenPageSettings = { pageId -> openPageSettings(hostContext, pageId) }

    val cardLp = FrameLayout.LayoutParams(initialBox.widthPx, initialBox.heightPx).apply {
      gravity = if (initialBox.leftMarginPx > 0 || initialPage.hasLayoutPercentOverrides) {
        Gravity.TOP or Gravity.START
      } else {
        Gravity.TOP or Gravity.CENTER_HORIZONTAL
      }
      marginStart = initialBox.leftMarginPx
      topMargin = initialBox.topMarginPx
    }
    root.attachCard(card, cardLp)

    val params = buildLayoutParams(hostContext)
    val added = attachment.attach(
      com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
      root,
      params,
    )
    if (!added) {
      Log.e(TAG, "attach failed")
      return false
    }

    windowManager = wm
    rootLayout = root
    cardLayout = card
    layoutParams = params
    isVisible = true
    blockingTouches = true
    currentSettings = settings
    currentSide = side
    currentAnchorRawY = anchorRawY
    isWidgetAddFlowActive = false
    appContext = hostContext
    overlayDeps = deps

    OverlayPerformanceMonitorBinding.onOverlayShown(settings, hostContext)
    startSettingsSync(deps)
    screenOffDismissReceiver.register(hostContext)
    OverlayPanelSystemGestureExclusion.attach(root, excludeLeftBackEdge = false)
    if (FloatBallOverlay.isShowing) {
      FloatBallOverlay.notifyPanelAttachedAboveChrome()
    }
    OverlaySceneController.onContentPanelShown()

    WidgetPopupHost.startListening(hostContext)
    SlideIndexAccessibilityService.refreshTriggerVisuals()

    root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
      override fun onPreDraw(): Boolean {
        root.viewTreeObserver.removeOnPreDrawListener(this)
        card.ensureBackgroundBlurAttached()
        return true
      }
    })

    root.post {
      activateBackHandling()
      scheduleBringChromeAbovePanels()
    }
    return true
  }

  /** Hides the popup while the full-screen widget picker overlay is on top. */
  fun suspendForPickerOverlay() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { suspendForPickerOverlay() }
      return
    }
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    if (suspendedForPicker) return
    deactivateBackHandling()
    suspendedForPicker = true
    savedFlagsBeforePickerSuspend = params.flags
    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    root.visibility = View.GONE
    runCatching { wm.updateViewLayout(root, params) }
      .onFailure { Log.w(TAG, "suspendForPickerOverlay updateViewLayout failed", it) }
  }

  fun resumeAfterPickerOverlay() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { resumeAfterPickerOverlay() }
      return
    }
    if (!suspendedForPicker) return
    suspendedForPicker = false
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    savedFlagsBeforePickerSuspend?.let { params.flags = it }
    savedFlagsBeforePickerSuspend = null
    if (!isWidgetAddFlowActive) {
      params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
      blockingTouches = true
    }
    if (isVisible && !isWidgetAddFlowActive) {
      root.visibility = View.VISIBLE
    }
    runCatching { wm.updateViewLayout(root, params) }
      .onFailure { Log.w(TAG, "resumeAfterPickerOverlay updateViewLayout failed", it) }
    if (isVisible && !isWidgetAddFlowActive) {
      activateBackHandling()
      scheduleBringChromeAbovePanels()
    }
  }

  /** Re-bind back handling after predictive-back setting changes while the popup is visible. */
  fun refreshBackHandlingIfVisible() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { refreshBackHandlingIfVisible() }
      return
    }
    if (!isVisible || suspendedForPicker || isWidgetAddFlowActive) return
    activateBackHandling()
  }

  /**
   * §0.16.25：**外部"返回"请求**（手势里的"返回"动作）的入口 —— 与
   * `FloatBallStashPanel.requestBackIfShowing()` 同语义。
   *
   * 为什么必须有它：本窗过去**没有接进手势返回链路**，全靠"系统注入 `KEYCODE_BACK`"来关
   * （见 [activateBackHandling] 的注释）。而在应用级预测性返回（`enableOnBackInvokedCallback=true`）
   * 的机器上，那次注入不再可靠，于是面板再也没有返回路径 —— 真机现象："小组件面板手势返回没反应"。
   *
   * ⚠️ **必须走本窗自己的返回漏斗** `OverlayViewBackHandler.dispatchBack()`（键盘优先在内），
   * 不要在调用侧直接 `dismiss()` —— 那就把 §0.16.7 的"键盘弹着先收键盘、面板留着"抄漏了。
   * handler 还没建起来才退回 [dismiss]（宁可关掉，也不要返回没反应）。
   *
   * @return true = 这次返回由本窗消费，调用方不要再落 `GLOBAL_ACTION_BACK`
   */
  fun requestBackIfVisible(): Boolean {
    if (!isVisible || suspendedForPicker || isWidgetAddFlowActive) return false
    val handler = backHandler
    if (handler != null) {
      handler.dispatchBack("widgetPopup")
      return true
    }
    dismiss()
    return true
  }

  fun dismiss() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { dismiss() }
      return
    }
    if (isVisible) {
      // 立即生效的部分：可见性、焦点、触摸全部当场关掉，外部行为与同步销毁时一致。
      deactivateBackHandling()
      isVisible = false
      ++chromeRaiseToken
      // 空窗期（到下一拍 cleanup 之前）不能再让面板响应手势，否则会在已关闭的面板上
      // 再分发一次事件 —— 那正是要避免的销毁时机。
      updateOverlayTouchable(false)
    }
    scheduleCleanup()
  }

  /**
   * 把「拆视图 / 销毁 Composition」排到主线程下一拍。
   *
   * 卡片点击回调是在 pointer 事件分发栈里执行的：在这一层 `removeView` + `destroy()`
   * 会把正在分发手势的 Composition 拆掉，Compose 对已 resume 的手势协程再 resume 一次，
   * 直接抛 `IllegalStateException: Already resumed`。
   * 所以销毁必须跳出这层栈；[dismiss] 已经把可见性和触摸同步关掉了，这里只延后「拆」。
   */
  private fun scheduleCleanup() {
    if (dismissScheduled) return
    dismissScheduled = true
    mainHandler.post(cleanupRunnable)
  }

  /**
   * 同一帧里又 [show] 时，先把排队中的旧销毁同步执行掉。
   * 否则新面板刚建好就会被那次 cleanup 拆掉（`rootLayout` 已被换成新的，但 cleanup 不认人）。
   */
  private fun flushScheduledCleanup() {
    if (!dismissScheduled) return
    mainHandler.removeCallbacks(cleanupRunnable)
    dismissScheduled = false
    if (rootLayout != null) cleanup()
  }

  fun setWidgetAddFlowActive(active: Boolean) {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { setWidgetAddFlowActive(active) }
      return
    }
    isWidgetAddFlowActive = active
    if (active) {
      deactivateBackHandling()
      blockingTouches = false
      hideForWidgetAddFlow()
    } else {
      resumeAfterWidgetAddFlow()
    }
  }

  private fun hideForWidgetAddFlow() {
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    updateOverlayTouchable(false)
    root.visibility = View.GONE
    runCatching { wm.updateViewLayout(root, params) }
      .onFailure { Log.w(TAG, "hideForWidgetAddFlow updateViewLayout failed", it) }
  }

  /**
   * 截屏前立刻把面板从屏幕上隐掉（不拆 Composition，避免在手势分发栈里同步 removeView 崩溃）；
   * 随后可再配合 [dismiss] 延迟销毁窗口。
   */
  fun hideImmediatelyForCapture() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      mainHandler.post { hideImmediatelyForCapture() }
      return
    }
    deactivateBackHandling()
    hideForWidgetAddFlow()
  }

  private fun resumeAfterWidgetAddFlow() {
    if (rootLayout == null || !isVisible || suspendedForPicker) return
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    root.visibility = View.VISIBLE
    blockingTouches = true
    updateOverlayTouchable(true)
    runCatching { wm.updateViewLayout(root, params) }
      .onFailure { Log.w(TAG, "resumeAfterWidgetAddFlow updateViewLayout failed", it) }
    activateBackHandling()
    scheduleBringChromeAbovePanels()
  }

  private fun scheduleBringChromeAbovePanels() {
    if (!FloatBallOverlay.isShowing) return
    chromeRaiseRunnable?.let { mainHandler.removeCallbacks(it) }
    chromeRaiseRunnable = null
    var token = ++chromeRaiseToken
    fun attempt() {
      if (token != chromeRaiseToken) return
      FloatBallOverlay.scheduleChromeAbovePanels(delayMs = 0L)
    }
    attempt()
    rootLayout?.post {
      attempt()
      rootLayout?.postOnAnimation { attempt() }
    }
    mainHandler.postDelayed(Runnable { attempt() }.also { chromeRaiseRunnable = it }, CHROME_RAISE_RETRY_MS)
  }

  /** Clear NOT_FOCUSABLE + OverlayViewBackHandler so system back reaches us. */
  private fun activateBackHandling() {
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    if (suspendedForPicker || root.parent == null) return
    params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
    runCatching { wm.updateViewLayout(root, params) }
    root.isFocusable = true
    root.isFocusableInTouchMode = true
    root.requestFocus()
    backHandler?.detach()
    backHandler = OverlayViewBackHandler(root, ::handleBackPressed).also { it.attach() }
  }

  private fun handleBackPressed() {
    val card = cardLayout
    when {
      card?.isAdjustLayoutMode == true -> card.cancelAdjustLayoutMode(exitEdit = false)
      card?.isEditMode == true -> card.setEditMode(false)
      else -> dismiss()
    }
  }

  private fun openPageSettings(context: Context, pageId: Long) {
    val intent = Intent(context, com.slideindex.app.MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      putExtra(
        com.slideindex.app.MainActivity.EXTRA_NAV_ROUTE,
        "${com.slideindex.app.MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX}$pageId",
      )
    }
    runCatching { context.startActivity(intent) }
      .onFailure { Log.w(TAG, "openPageSettings failed", it) }
    dismiss()
  }

  private fun deactivateBackHandling() {
    backHandler?.detach()
    backHandler = null
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    if (root.parent == null) return
    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    runCatching { wm.updateViewLayout(root, params) }
    root.clearFocus()
  }

  /**
   * 卡片内有原生文本输入框（如 AI 翻译微件）获得/失去焦点时调用：
   * 原地调整软键盘模式并拉起/收起系统输入法，不重建窗口。
   */
  fun setInlineInputActive(active: Boolean) {
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = layoutParams ?: return
    if (suspendedForPicker || root.parent == null) return
    if (active) {
      params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
      params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
      runCatching { wm.updateViewLayout(root, params) }
      mainHandler.postDelayed(
        {
          if (isVisible && root.isAttachedToWindow) {
            val target = root.findFocus() ?: root
            target.requestFocus()
            runCatching {
              val imm = root.context.getSystemService(Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
              imm?.showSoftInput(target, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
          }
        },
        120L,
      )
    } else {
      params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
      runCatching { wm.updateViewLayout(root, params) }
      runCatching {
        val imm = root.context.getSystemService(Context.INPUT_METHOD_SERVICE)
          as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(root.windowToken, 0)
      }
    }
  }

  private fun updateOverlayTouchable(touchable: Boolean) {
    val root = rootLayout ?: return
    val wm = windowManager ?: return
    val params = root.layoutParams as? WindowManager.LayoutParams ?: return
    if (touchable) {
      params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
    } else {
      params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }
    runCatching { wm.updateViewLayout(root, params) }
      .onFailure { Log.w(TAG, "updateOverlayTouchable failed", it) }
  }

  /**
   * 卡片内部发起跨应用 Drag & Drop 时调用：保持窗口存活以便系统持续追踪拖拽手势，
   * 仅将窗口隐身并透传触摸；拖放结束后再真正 [dismiss]。
   */
  fun hideForExternalDrag() {
    val root = rootLayout ?: return
    if (!isVisible) return
    deactivateBackHandling()
    updateOverlayTouchable(false)
    // 不能用 root.alpha = 0f：SurfaceFlinger 合成的 BackgroundBlurDrawable 不认父 View.alpha，会留一层雾。
    root.visibility = View.INVISIBLE
    root.setOnDragListener { _, event ->
      if (event.action == android.view.DragEvent.ACTION_DRAG_ENDED) {
        root.setOnDragListener(null)
        mainHandler.post { dismiss() }
      }
      true
    }
    mainHandler.postDelayed({
      if (rootLayout === root && root.visibility == View.INVISIBLE && isVisible) {
        root.setOnDragListener(null)
        dismiss()
      }
    }, 20_000L)
  }

  private fun buildLayoutParams(context: Context): WindowManager.LayoutParams {
    var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
      WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
      WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    val spec = com.slideindex.app.overlay.OverlayMaterialSpec.fromContext(context)
    val backdropBlurActive = spec.isWidgetPanelBackdropBlurEnabled &&
      android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    if (backdropBlurActive) {
      flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
    }
    return WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT,
      WindowManager.LayoutParams.MATCH_PARENT,
      OverlayWindowTypes.contentPanelWindowType(context),
      flags,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.START
      windowAnimations = android.R.style.Animation_Dialog
      layoutInDisplayCutoutMode =
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      if (backdropBlurActive) {
        blurBehindRadius = spec.backdropBlurRadiusPx(context.resources.displayMetrics.density)
      }
      OverlayWindowTypes.ensureNoBrightnessOverride(this)
    }
  }

  private fun flushPendingPages() {
    val pending = pendingPagesToSave ?: return
    val deps = overlayDeps ?: return
    deps.widgetPanelPersistence.schedulePersist(pending)
    pendingPagesToSave = null
  }

  private fun savePages(pages: List<WidgetPanelPage>) {
    val deps = overlayDeps ?: return
    pendingPagesToSave = pages
    deps.widgetPanelPersistence.schedulePersist(pages)
  }

  /** 按 [page] 的几何重算卡片尺寸与上边距；数值没变则不动，避免多余布局。 */
  private fun applyCardBoxForPage(page: WidgetPanelPage) {
    val card = cardLayout ?: return
    val ctx = appContext ?: return
    val dm = ctx.resources.displayMetrics
    val density = dm.density
    val isPortrait = ctx.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    val pageCount = WidgetPanelDefaults
      .effectivePages(currentSettings?.widgetPanelPages ?: emptyList())
      .size
    val smoothCellDp = card.smoothPinchCellWidthDp
    val smoothLeftDp = card.smoothPinchLeftDp
    val smoothTopDp = card.smoothPinchTopDp
    val box = if (smoothCellDp != null && smoothLeftDp != null && smoothTopDp != null) {
      val cellPx = (smoothCellDp * density).roundToInt()
      val panelPadPx = (WidgetPanelLayoutMetrics.DEFAULT_PANEL_PADDING_DP * density).roundToInt()
      val gridPadPx = (WidgetPanelLayoutMetrics.DEFAULT_PANEL_INNER_PADDING_DP * density).roundToInt()
      val indicatorPx = if (pageCount > 1) (WidgetPanelLayoutMetrics.DEFAULT_INDICATOR_HEIGHT_DP * density).roundToInt() else 0
      val hintPx = if (page.items.isEmpty()) (WidgetPanelLayoutMetrics.DEFAULT_HINT_HEIGHT_DP * density).roundToInt() else 0
      WidgetPanelLayoutMetrics.PanelBox(
        widthPx = cellPx * page.columnCount.coerceAtLeast(1) + panelPadPx * 2 + gridPadPx * 2,
        heightPx = panelPadPx * 2 + page.visibleRowCount.coerceAtLeast(1) * cellPx + gridPadPx * 2 + indicatorPx + hintPx,
        topMarginPx = (smoothTopDp * density).roundToInt().coerceAtLeast(0),
        leftMarginPx = (smoothLeftDp * density).roundToInt().coerceAtLeast(0),
      )
    } else {
      WidgetPanelLayoutMetrics.computePanelBox(
        screenWidthPx = dm.widthPixels,
        page = page,
        density = density,
        pageCount = pageCount,
        screenHeightPx = dm.heightPixels,
        isPortrait = isPortrait,
      )
    }
    val boxHeightPx = box.heightPx + card.editHeaderExtraHeightPx()
    val lp = card.layoutParams as? FrameLayout.LayoutParams ?: return
    val targetGravity = if (box.leftMarginPx > 0 || page.hasLayoutPercentOverrides) {
      Gravity.TOP or Gravity.START
    } else {
      Gravity.TOP or Gravity.CENTER_HORIZONTAL
    }
    if (lp.width == box.widthPx &&
      lp.height == boxHeightPx &&
      lp.topMargin == box.topMarginPx &&
      lp.marginStart == box.leftMarginPx &&
      lp.gravity == targetGravity
    ) {
      return
    }
    lp.width = box.widthPx
    lp.height = boxHeightPx
    lp.topMargin = box.topMarginPx
    lp.marginStart = box.leftMarginPx
    lp.gravity = targetGravity
    card.layoutParams = lp
  }

  private fun cleanup() {
    dismissScheduled = false
    ++chromeRaiseToken
    chromeRaiseRunnable?.let { mainHandler.removeCallbacks(it) }
    chromeRaiseRunnable = null
    OverlayPerformanceMonitorBinding.onOverlayHidden(appContext)
    settingsCollectJob?.cancel()
    settingsCollectJob = null
    flushPendingPages()
    deactivateBackHandling()
    attachment.detach()
    appContext?.let { ctx ->
      if (!WidgetPickerOverlayWindow.isShowing &&
        !WidgetBindTrampolineActivity.isActive()
      ) {
        WidgetPopupHost.stopListening(ctx)
      }
    }
    // 会话结束：宿主视图一起丢掉，下次打开面板重建。
    WidgetPopupHost.clearCachedHostViews()
    screenOffDismissReceiver.unregister()
    rootComposeOwner?.destroy()
    rootComposeOwner = null
    rootLayout = null
    cardLayout = null
    layoutParams = null
    windowManager = null
    suspendedForPicker = false
    savedFlagsBeforePickerSuspend = null
    OverlaySceneController.onContentPanelHidden()
    SlideIndexAccessibilityService.refreshTriggerVisuals()
    isVisible = false
    blockingTouches = false
    currentSettings = null
    currentSide = null
    currentAnchorRawY = null
    isWidgetAddFlowActive = false
    pendingPagesToSave = null
    appContext = null
    overlayDeps = null
  }

  private fun startSettingsSync(deps: OverlayDependencies) {
    settingsCollectJob?.cancel()
    settingsCollectJob = overlayScope.launch {
      deps.settingsRepository.settings.collectLatest { latest ->
        currentSettings = latest
        WidgetClickClosePolicy.mode = WidgetClickClosePolicy.modeFromSetting(
          latest.widgetPanelCloseOnClickMode,
        )
        cardLayout?.let { card ->
          val pages = WidgetPanelDefaults.effectivePages(latest.widgetPanelPages)
          card.updatePages(pages)
          card.updateSettings(latest)
        }
        OverlayPerformanceMonitorBinding.syncUserPreference(latest, appContext)
      }
    }
  }

  private const val CHROME_RAISE_RETRY_MS = 200L
  private const val TAG = "WidgetPopupOverlay"
}
