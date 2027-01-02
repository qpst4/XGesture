package com.slideindex.app.inject

import kotlin.math.roundToInt
import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Point
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.accessibility.AccessibilityNodeInfo
import com.slideindex.app.link.readAccessibilityCharacterLocations
import com.slideindex.app.R
import com.slideindex.app.clipboardfloat.ClipboardPasteHelper
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment
import androidx.compose.material3.darkColorScheme

/**
 * 「快速输入悬浮窗」：无障碍监听到任意应用输入框内容命中某条目的触发词（正则）时，
 * 在输入框上方弹出一个列出全部匹配条目的悬浮窗。
 *
 * - 条目第一行 = 条目名称，第二行 = 注入内容（字号稍小，可在设置里调）；
 * - 长按窗体拖动，松手后记录与输入框的相对位置，下次沿用；
 * - 右下角手柄长按拖动缩放尺寸（缩放倍数持久化）；
 * - 点击条目走注入文本原有的注入链路；输入内容不再命中 / 切换应用时自动收起。
 */
private const val QUICK_WINDOW_SHADOW_INSET_DP = 6f

object InjectTextQuickInputWindow {
    private const val TAG = "InjectQuickInput"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val attachment = WindowAttachment("inject-quick-input")
    private var composeView: androidx.compose.ui.platform.ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var appContext: Context? = null
    /** 等手指抬起后执行的条目动作；不能在 Compose 手势回调里直接销毁窗口。 */
    private var pendingItemAction: (() -> Unit)? = null
    private var touchActive = false

    private val itemsState = androidx.compose.runtime.mutableStateOf<List<InjectTextEntry>>(emptyList())
    /** 每个匹配条目本次命中的触发词原文，用于列表里展开 ${match}。 */
    private val matchTextsState = androidx.compose.runtime.mutableStateOf<Map<String, String>>(emptyMap())
    private val panelState = androidx.compose.runtime.mutableStateOf(InjectTextPanelSettings())
    private val backdropState = androidx.compose.runtime.mutableStateOf<ImageBitmap?>(null)
    private var backdropBitmap: Bitmap? = null
    private var showGeneration = 0
    private val windowXState = androidx.compose.runtime.mutableStateOf(0)
    private val windowYState = androidx.compose.runtime.mutableStateOf(0)
    private val heightReserveState = androidx.compose.runtime.mutableStateOf(false)
    private var heightReserveGeneration = 0L
    private var dragHiddenView: View? = null
    private var dragSavedVisibility = View.VISIBLE
    private var dragSavedFlags = 0
    private var resizeActive = false
    /** 手动缩放开始时固定的窗口顶边，用于 BOTTOM gravity 下保持顶边不动。 */
    private var resizeFixedTop: Int? = null
    private var moveActive = false
    private var xAnimator: ValueAnimator? = null
    private var anchorCursorX: Int? = null
    private var anchorCursorY: Int? = null
    private var anchorAbove = true
    private var lastWindowBottom: Int? = null
    /** 高度过渡期间冻结的“靠近光标侧边缘”绝对 y，整个过渡不再重算它。 */
    private var pinnedBottom: Int? = null
    private var sizeOriginUpdateGeneration = 0L
    private var heightTransitionGeneration = 0L
    private var pendingAnchorFrame = false
    private var heightSettleGeneration = 0L
    private var anchorRect: Rect? = null
    private var anchorPackage: String? = null
    private var pendingCheck: Runnable? = null
    /** 排队中的文本变化来自哪个应用：窗口还没弹出时靠它判断切应用要不要取消。 */
    private var pendingPackage: String? = null
    /** 文本变化的代次：新的一次变化或切应用后，旧的匹配结果不能再弹窗。 */
    @Volatile
    private var checkGeneration = 0L
    private var watchdog: Runnable? = null
    private var watchdogMisses = 0
    private var restoreGeneration = 0
    /** 单线程跑触发词匹配：用户配置的正则若发生回溯，不能卡住无障碍主线程。 */
    private val matchExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "inject-text-trigger-match").apply { isDaemon = true }
    }

    val isShowing: Boolean get() = composeView != null

    /** 统一加载条目/分组/标签后匹配触发词（分组/标签触发会展开其下全部条目）。 */
    private fun findTriggerMatches(
        app: Context,
        text: String,
        cursor: Int,
    ): List<InjectTextEntry> = InjectTextTrigger.matchingEntriesAtCursor(
        InjectTextStore.loadEntries(app),
        InjectTextStore.loadGroups(app),
        InjectTextStore.loadTags(app),
        text,
        cursor,
    )

    /** 无障碍服务收到输入框文本变化时调用。 */
    fun onTextChanged(
        context: Context,
        packageName: String?,
        text: String,
        fieldRect: Rect?,
        cursorOverride: Int? = null,
        cursorScreenX: Int? = null,
        cursorScreenY: Int? = null,
    ) {
        if (packageName == null) return
        if (packageName == context.packageName) return
        val app = context.applicationContext
        // 首次弹窗之前 appContext 还是 null；提前记下来，切应用/IME 的窗口事件才判断得了包名。
        appContext = app
        val cursor = cursorOverride?.coerceIn(0, text.length)
            ?: (context as? AccessibilityService)?.let { svc ->
                runCatching { ClipboardPasteHelper.focusedEditableSnapshot(svc)?.selectionStart }.getOrNull()
            }?.coerceIn(0, text.length)
            ?: text.length
        pendingCheck?.let { mainHandler.removeCallbacks(it) }
        pendingPackage = packageName
        val generation = ++checkGeneration
        val runnable = Runnable {
            // 关闭快速输入时先返回，不再跑任何正则匹配/读取（省电，也避免无谓的触发词处理）。
            val settings = InjectTextStore.loadPanelSettings(app)
            if (!settings.quickInputEnabled) {
                dismiss()
                return@Runnable
            }
            if (generation != checkGeneration) return@Runnable
            matchExecutor.execute {
                val matches = findTriggerMatches(app, text, cursor)
                mainHandler.post {
                    if (generation != checkGeneration) return@post
                    pendingPackage = null
                    if (matches.isEmpty()) {
                        dismiss()
                        return@post
                    }
                    panelState.value = settings
                    val groups = InjectTextStore.loadGroups(app)
                    val tags = InjectTextStore.loadTags(app)
                    val newMatchTexts = matches.associate { entry ->
                        val match = InjectTextTrigger.findNearestTriggerForEntry(
                            entry, groups, tags, text, cursor,
                        ) ?: InjectTextTrigger.findFirstTriggerForEntry(
                            entry, groups, tags, text,
                        )
                        entry.id to match?.text.orEmpty()
                    }
                    val contentChanged = matches != itemsState.value ||
                        newMatchTexts != matchTextsState.value
                    if (contentChanged && composeView != null && !resizeActive) {
                        // 内容变化前一次性切到底边锚定；之后高度动画由系统固定底边，
                        // 不再在 onSizeChanged 里逐帧计算和更新 y。
                        pinBottomGravityIfAbove()
                    }
                    itemsState.value = matches
                    matchTextsState.value = newMatchTexts
                    if (fieldRect != null) {
                        anchorRect = Rect(fieldRect)
                        // 始终用同一套可复现的估算锚点：输入框左缘 + 光标前文本宽度，
                        // 纵向取输入框中心。不要在保存/恢复之间混用无障碍字符矩形，
                        // 不同应用/不同时机可能返回空矩形，导致同一光标得到不同锚点。
                        anchorCursorX = estimateCursorX(app, fieldRect, text, cursor)
                        anchorCursorY = fieldRect.top + fieldRect.height() / 2
                        anchorPackage = packageName
                    }
                    if (composeView == null) {
                        if (fieldRect != null) {
                            show(app, fieldRect, packageName)
                        }
                    } else {
                        // 恢复高度动画路径；横向位置单独平滑过渡。
                        composeView?.post { animateWindowXToSavedAnchor() }
                    }
                }
            }
        }
        pendingCheck = runnable
        // 每次按键都会触发文本变化事件：去抖后再匹配 + 显示。
        mainHandler.postDelayed(runnable, 70L)
    }

    /** 窗口变化（切换应用等）时：不是当前输入框所在应用就收起。 */
    fun onWindowStateChanged(packageName: String?) {
        val pkg = packageName ?: return
        val app = appContext
        // 候选窗自己（以及本应用其他浮层）的窗口变化不是"切换应用"。
        if (app != null && pkg == app.packageName) return
        // 输入法窗口出现/收起也不算切换应用。
        val imePkg = runCatching {
            android.provider.Settings.Secure.getString(
                app?.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
            )?.substringBefore('/')
        }.getOrNull()
        if (pkg == imePkg) return
        val anchor = anchorPackage
        if (anchor == null) {
            // 窗口还没显示：切到别的应用时取消排队中的匹配，防止旧应用文本延迟到新应用弹出。
            if (pendingPackage != null && pkg != pendingPackage) {
                pendingCheck?.let { mainHandler.removeCallbacks(it) }
                pendingCheck = null
                pendingPackage = null
                checkGeneration++
            }
            return
        }
        if (pkg != anchor) dismiss()
    }

    /**
     * 输入框失焦（焦点移到别的控件/点到屏幕其他地方）时收起快速输入悬浮窗。
     */
    fun onViewFocused(packageName: String?, fieldRect: Rect?, isEditable: Boolean) {
        if (composeView == null) return
        val pkg = packageName ?: return
        val app = appContext
        if (app != null && pkg == app.packageName) return
        val imePkg = runCatching {
            android.provider.Settings.Secure.getString(
                app?.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
            )?.substringBefore('/')
        }.getOrNull()
        if (pkg == imePkg) return
        val anchorPkg = anchorPackage ?: return
        if (pkg != anchorPkg) {
            dismiss()
            return
        }
        val anchor = anchorRect ?: return
        if (fieldRect == null) {
            if (!isEditable) dismiss()
            return
        }
        if (!Rect.intersects(fieldRect, anchor)) {
            dismiss()
            return
        }
        if (!isEditable && fieldRect != anchor) dismiss()
    }

    /** 应用切回前台时尝试恢复快速输入窗：输入框光标仍停在触发词末尾时重新弹出。 */
    fun onForegroundChanged(service: AccessibilityService, packageName: String?) {
        val pkg = packageName ?: return
        if (composeView != null) return
        val app = service.applicationContext
        if (pkg == app.packageName || pkg == service.packageName) return
        val imePkg = runCatching {
            android.provider.Settings.Secure.getString(
                app.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
            )?.substringBefore('/')
        }.getOrNull()
        if (pkg == imePkg) return
        scheduleRestoreCheck(service, pkg, attempt = 0)
    }

    /** 焦点落回可编辑输入框时，若光标前恰好是触发词，则恢复悬浮窗。 */
    fun onFocusedEditable(
        service: AccessibilityService,
        packageName: String?,
        text: String,
        cursor: Int,
        fieldRect: Rect?,
    ) {
        val pkg = packageName ?: return
        if (composeView != null) return
        val app = service.applicationContext
        if (pkg == app.packageName || pkg == service.packageName) return
        val imePkg = runCatching {
            android.provider.Settings.Secure.getString(
                app.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
            )?.substringBefore('/')
        }.getOrNull()
        if (pkg == imePkg) return
        val settings = InjectTextStore.loadPanelSettings(app)
        if (!settings.quickInputEnabled) return
        if (findTriggerMatches(app, text, cursor).isEmpty()) return
        if (fieldRect == null) return
        onTextChanged(service, pkg, text, fieldRect, cursorOverride = cursor)
    }

    private fun scheduleRestoreCheck(
        service: AccessibilityService,
        packageName: String,
        attempt: Int,
    ) {
        restoreGeneration++
        val generation = restoreGeneration
        mainHandler.postDelayed({
            if (generation != restoreGeneration || composeView != null) return@postDelayed
            if (!tryRestoreFocusedTrigger(service, packageName) && attempt < 2) {
                scheduleRestoreCheck(service, packageName, attempt + 1)
            }
        }, if (attempt == 0) 160L else 250L)
    }

    /**
     * 延迟到窗口/focus 稳定后再查当前焦点输入框：
     * 返回 true 表示已处理（无触发词/不可编辑/已请求显示/已切换到别的应用），false 才重试。
     */
    private fun tryRestoreFocusedTrigger(
        service: AccessibilityService,
        expectedPackage: String,
    ): Boolean {
        val app = service.applicationContext
        val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }
            .getOrNull()
        if (activePkg != null && activePkg != expectedPackage) return true
        val root = runCatching { service.rootInActiveWindow }.getOrNull()
        val focus = runCatching {
            root?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull() ?: return false
        return try {
            val cls = focus.className?.toString().orEmpty()
            val editable = focus.isEditable ||
                cls.contains("EditText", ignoreCase = true) ||
                cls.contains("TextInputEditText", ignoreCase = true) ||
                cls.contains("AutoCompleteTextView", ignoreCase = true) ||
                cls.contains("SearchAutoComplete", ignoreCase = true)
            if (!editable || focus.isPassword) return true
            val rect = Rect()
            focus.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) return false
            val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service) ?: return false
            val settings = InjectTextStore.loadPanelSettings(app)
            if (!settings.quickInputEnabled) return true
            if (findTriggerMatches(app, snapshot.text, snapshot.selectionStart).isEmpty()) {
                return true
            }
            onTextChanged(
                service,
                expectedPackage,
                snapshot.text,
                rect,
                cursorOverride = snapshot.selectionStart,
            )
            true
        } finally {
            focus.recycle()
        }
    }

    /** 定时校验：窗口切走、输入框失焦、输入内容不再命中触发词时自动收起（兜底事件丢失）。 */
    private fun startWatchdog() {
        watchdog?.let { mainHandler.removeCallbacks(it) }
        watchdogMisses = 0
        val runnable = object : Runnable {
            override fun run() {
                if (composeView == null) return
                val service = SlideIndexAccessibilityService.accessibilityInstance()
                val app = appContext
                if (service == null || app == null) {
                    dismiss()
                    return
                }
                val anchor = anchorPackage
                val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }
                    .getOrNull()
                if (activePkg != null && activePkg != app.packageName &&
                    anchor != null && activePkg != anchor
                ) {
                    dismiss()
                    return
                }
                val root = runCatching { service.rootInActiveWindow }.getOrNull()
                val focus = runCatching {
                    root?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
                }.getOrNull()
                val cls = focus?.className?.toString().orEmpty()
                val focusEditable = focus != null && (
                    focus.isEditable ||
                        cls.contains("EditText", ignoreCase = true) ||
                        cls.contains("TextInputEditText", ignoreCase = true) ||
                        cls.contains("AutoCompleteTextView", ignoreCase = true) ||
                        cls.contains("SearchAutoComplete", ignoreCase = true)
                    )
                if (!focusEditable) {
                    focus?.recycle()
                    watchdogMisses++
                    if (watchdogMisses >= 2) {
                        dismiss()
                        return
                    }
                    scheduleWatchdog(this)
                    return
                }
                focus?.recycle()
                watchdogMisses = 0
                val snapshot = runCatching {
                    ClipboardPasteHelper.focusedEditableSnapshot(service)
                }.getOrNull()
                if (snapshot == null) {
                    watchdogMisses++
                    if (watchdogMisses >= 2) {
                        dismiss()
                        return
                    }
                } else {
                    val matches = findTriggerMatches(
                        app,
                        snapshot.text,
                        snapshot.selectionStart,
                    )
                    if (matches.isEmpty()) {
                        dismiss()
                        return
                    }
                }
                scheduleWatchdog(this)
            }
        }
        watchdog = runnable
        mainHandler.postDelayed(runnable, 350L)
    }

    private fun scheduleWatchdog(runnable: Runnable) {
        if (composeView != null) {
            watchdog = runnable
            mainHandler.postDelayed(runnable, 350L)
        }
    }

    /** TYPE_WINDOWS_CHANGED 时立即检查当前前台窗口是否还是锚定应用。 */
    fun onWindowsChanged(service: AccessibilityService) {
        if (composeView == null) return
        val anchor = anchorPackage ?: return
        val app = appContext
        val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }
            .getOrNull() ?: return
        if (activePkg != anchor && (app == null || activePkg != app.packageName)) dismiss()
    }

    fun onServiceDestroyed() {
        dismiss()
    }

    private fun show(app: Context, fieldRect: Rect, packageName: String) {
        if (composeView != null) return
        val initialSettings = InjectTextStore.loadPanelSettings(app)
        if (initialSettings.blurRadiusDp <= 0f) {
            // 用户关闭毛玻璃时不要为了截图等待一帧，也不要强制磨砂背景。
            setBackdrop(null)
            showNow(app, fieldRect, packageName)
            return
        }
        val generation = ++showGeneration
        val started = runCatching {
            SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                mainHandler.post {
                    val bitmap = (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap
                    if (generation != showGeneration) {
                        runCatching { bitmap?.recycle() }
                        return@post
                    }
                    setBackdrop(bitmap)
                    showNow(app, fieldRect, packageName)
                }
            }
        }.getOrDefault(false)
        if (!started) {
            setBackdrop(null)
            showNow(app, fieldRect, packageName)
        }
    }

    private fun setBackdrop(bitmap: Bitmap?) {
        // 不在这里回收旧 bitmap：Compose 可能还在一帧中引用旧 ImageBitmap。
        backdropBitmap = bitmap
        backdropState.value = bitmap?.asImageBitmap()
    }

    private fun showNow(app: Context, fieldRect: Rect, packageName: String) {
        val host = MessageOverlayHost.resolveHostContext(app) ?: return
        val wm = host.getSystemService(WindowManager::class.java) ?: return
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner).apply {
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> touchActive = true
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        touchActive = false
                        if (pendingItemAction != null) schedulePendingItemAction(48L)
                    }
                }
                false
            }
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    QuickInputContent(
                        items = itemsState.value,
                        matchTexts = matchTextsState.value,
                        settings = panelState.value,
                        backdrop = backdropState.value,
                        windowOffsetX = windowXState.value,
                        windowOffsetY = windowYState.value,
                        heightReserve = heightReserveState.value,
                        onClick = { entry ->
                            pendingItemAction = {
                                appContext?.let { ctx ->
                                    if (entry.type.isAttachment) {
                                        if (InjectTextAttachments.share(ctx, entry)) {
                                            dismiss()
                                        } else {
                                            android.widget.Toast.makeText(
                                                ctx,
                                                R.string.inject_text_attachment_share_failed,
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    } else {
                                        dismiss()
                                        clearTriggerThenRun(ctx, entry)
                                    }
                                }
                            }
                            schedulePendingItemAction(48L)
                        },
                        onLongClick = { entry ->
                            pendingItemAction = {
                                appContext?.let { ctx ->
                                    dismiss()
                                    runWithCurrentMatch(ctx, entry)
                                }
                            }
                            schedulePendingItemAction(48L)
                        },
                        onSwipeRight = { entry, centerScreenY ->
                            showAttachmentPicker(entry, centerScreenY)
                        },
                        onSwipeLeft = { entry ->
                            pendingItemAction = {
                                appContext?.let { ctx ->
                                    dismiss()
                                    InjectTextOverlayWindow.editEntry(ctx, entry.id)
                                }
                            }
                            schedulePendingItemAction(48L)
                        },
                        onMove = { dx, dy -> moveBy(dx, dy) },
                        onMoveEnd = { endManualMove() },
                        onResize = { dx, dy -> resizeBy(dx, dy) },
                        onResizeEnd = { endManualResize() },
                        onHeightDrag = { dy -> resizeHeightBy(dy) },
                        onHeightDragEnd = { endManualResize() },
                        onSizeChanged = { onQuickWindowSizeChanged() },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            OverlayWindowTypes.contentPanelWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
            x = fieldRect.left
            y = fieldRect.top
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        if (!attachment.attach(WindowAttachment.fromWindowManager(wm), view, params)) {
            OverlayCompose.disposeComposeView(view)
            owner.destroy()
            return
        }
        appContext = app
        anchorRect = Rect(fieldRect)
        if (anchorCursorX == null) anchorCursorX = fieldRect.left
        if (anchorCursorY == null) anchorCursorY = fieldRect.top + fieldRect.height() / 2
        pendingAnchorFrame = false
        heightSettleGeneration++
        lastWindowBottom = null
        anchorPackage = packageName
        windowManager = wm
        composeView = view
        composeOwner = owner
        layoutParams = params
        windowXState.value = params.x
        windowYState.value = params.y
        // 首次布局后按「输入框相对位置」重新摆正（含记住的偏移与屏幕边界收拢）。
        view.post { applyAnchorPosition() }
        startWatchdog()
    }

    /** 从事件源节点读取真实光标坐标（优先于重新查找焦点节点）。 */
    fun readCaretPoint(
        node: AccessibilityNodeInfo,
        text: String,
        cursorIndex: Int,
    ): Point? = try {
        if (text.isEmpty()) return null
        val cursor = cursorIndex.coerceIn(0, text.length)
        val bounds = readAccessibilityCharacterLocations(node, text).bounds ?: return null
        val charIndex = (if (cursor < text.length) cursor else text.length - 1)
            .coerceIn(0, bounds.lastIndex)
        val rect = bounds.getOrNull(charIndex) ?: return null
        // 无障碍字符矩形在不可见/滚动区域可能是 0 尺寸，不能拿来当光标锚点。
        if (rect.width() <= 0f || rect.height() <= 0f) return null
        val x = if (cursor < text.length) rect.left else rect.right
        if (!x.isFinite() || !rect.centerY().isFinite()) return null
        Point(x.roundToInt(), rect.centerY().roundToInt())
    } catch (_: Throwable) {
        null
    }

    /** 读取输入框里真实光标所在字符的屏幕坐标；应用不支持时返回 null，走估算兜底。 */
    private fun resolveCaretPoint(service: AccessibilityService?): Point? {
        if (service == null) return null
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return null
        val focus = runCatching {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull() ?: return null
        return try {
            if (!focus.isEditable) return null
            val text = focus.text?.toString() ?: return null
            val cursor = focus.textSelectionStart
            if (cursor !in 0..text.length) return null
            readCaretPoint(focus, text, cursor)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { focus.recycle() }
            runCatching { root.recycle() }
        }
    }

    /** 拖动结束前重新读取当前真实光标，避免键盘/布局变化后仍用触发瞬间的旧锚点。 */
    private fun refreshAnchorFromCurrentCaret() {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return
        val caret = resolveCaretPoint(service) ?: return
        anchorCursorX = caret.x
        anchorCursorY = caret.y
    }

    /**
     * 估算光标在输入框中的横坐标。
     *
     * Android 无障碍节点只提供输入框整体 bounds，不能直接拿光标矩形；这里按光标前的
     * 文本前缀实际测量宽度（多行只看当前行），再限制在输入框内。
     * 不能用 cursor/text.length 的比例：输入框宽度固定时，文本末尾的光标在内容增减前后
     * 比例都接近 1，窗口就会停在同一个位置。
     */
    private fun estimateCursorX(
        context: Context,
        fieldRect: Rect,
        text: String,
        cursor: Int,
    ): Int {
        if (text.isEmpty()) return fieldRect.left
        val safeCursor = cursor.coerceIn(0, text.length)
        val currentLinePrefix = text.substring(0, safeCursor).substringAfterLast('\n')
        if (currentLinePrefix.isEmpty()) return fieldRect.left
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                16f,
                context.resources.displayMetrics,
            )
        }
        val measuredWidth = paint.measureText(currentLinePrefix)
            .coerceIn(0f, fieldRect.width().toFloat())
        return fieldRect.left + measuredWidth.toInt()
    }

    /**
     * 高度变化现在通过窗口 gravity 自动固定靠近光标的一侧边缘，不再需要在动画每帧
     * 调用 updateViewLayout；这里只在动画结束后补一次对齐（主要更新磨砂背景偏移）。
     */

    private fun pinBottomGravityIfAbove() {
        if (!anchorAbove) return
        val view = composeView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val (_, screenH) = OverlayScreenMetrics.sizePx(view.context)
        if (pinnedBottom == null) {
            pinnedBottom = if (isBottomGravity(params.gravity)) {
                screenH - params.y
            } else {
                params.y + view.height.coerceAtLeast(1)
            }
        }
        if (!isBottomGravity(params.gravity)) {
            params.gravity = Gravity.BOTTOM or Gravity.START
            params.y = (screenH - pinnedBottom!!).coerceIn(
                0, (screenH - view.height.coerceAtLeast(1)).coerceAtLeast(0),
            )
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    private fun onQuickWindowSizeChanged() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val newHeight = view.height.coerceAtLeast(1)
        val fixedTop = resizeFixedTop
        if (resizeActive && fixedTop != null && isBottomGravity(params.gravity)) {
            // 缩放过程中 BOTTOM gravity 会让底边不动，这里反向补偿 y 保持顶边不动。
            val (_, screenH) = OverlayScreenMetrics.sizePx(view.context)
            val newY = (screenH - fixedTop - newHeight)
                .coerceIn(0, (screenH - newHeight).coerceAtLeast(0))
            if (params.y != newY) {
                params.y = newY
                runCatching { wm.updateViewLayout(view, params) }
            }
            lastWindowBottom = fixedTop + newHeight
        } else if (!resizeActive && anchorAbove && isBottomGravity(params.gravity) &&
            pinnedBottom != null
        ) {
            // 系统 BOTTOM gravity 已固定底边，不在这里逐帧 updateViewLayout。
            lastWindowBottom = pinnedBottom
        } else {
            lastWindowBottom = params.y + newHeight
        }
        // 高度动画期间每帧写 Compose state 会触发整棵列表重组，造成卡顿。
        // 位置状态等尺寸稳定后再更新；绘制层仍能及时跟上窗口位置。
        sizeOriginUpdateGeneration++
        mainHandler.postDelayed({
            updateWindowOriginState()
        }, 180L)
    }

    private fun updateWindowOriginState() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val (_, screenH) = OverlayScreenMetrics.sizePx(view.context)
        val windowTop = if (isBottomGravity(params.gravity)) {
            screenH - params.y - view.height
        } else {
            params.y
        }
        windowXState.value = params.x
        windowYState.value = windowTop
    }

    private fun showAttachmentPicker(entry: InjectTextEntry, centerScreenY: Float? = null) {
        val app = appContext ?: return
        val view = composeView ?: return
        val params = layoutParams ?: return
        val density = view.resources.displayMetrics.density
        val wm = windowManager ?: return
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        val desiredWidth = minOf((230f * density).toInt(), view.width)
        var quickRight = params.x + view.width
        val availableBefore = screenW - quickRight
        if (availableBefore < desiredWidth) {
            // 右侧空间不足时，先把快速输入窗向左让出位置，再在它右侧打开多选窗。
            val shift = (desiredWidth - availableBefore).coerceAtMost(params.x.coerceAtLeast(0))
            if (shift > 0) {
                params.x -= shift
                windowXState.value = params.x
                runCatching { wm.updateViewLayout(view, params) }
                quickRight = params.x + view.width
            }
        }
        val availableWidth = (screenW - quickRight).coerceAtLeast(1)
        val popupWidthPx = minOf(desiredWidth, availableWidth)
        if (entry.type.isAttachment) {
            InjectTextQuickAttachmentPickerWindow.show(
                context = app,
                entry = entry,
                anchorX = quickRight,
                anchorY = windowYState.value.coerceAtLeast(0),
                anchorCenterY = centerScreenY,
                maxWidthPx = popupWidthPx,
                // 高度按附件条目数自适应，只受屏幕可用高度限制，不再受快速输入窗自身高度限制。
                maxHeightPx = screenH.coerceAtLeast(1),
                settings = panelState.value,
                onHideQuickWindow = { hideForExternalDrag() },
                onRestoreQuickWindow = { restoreAfterExternalDrag() },
            )
        } else if (entry.subItems.isNotEmpty()) {
            InjectTextQuickSubItemPickerWindow.show(
                context = app,
                entry = entry,
                anchorX = quickRight,
                anchorY = windowYState.value.coerceAtLeast(0),
                anchorCenterY = centerScreenY,
                maxWidthPx = popupWidthPx,
                maxHeightPx = screenH.coerceAtLeast(1),
                settings = panelState.value,
                onPick = { subItem ->
                    appContext?.let { ctx ->
                        clearTriggerThenRun(
                            ctx,
                            entry,
                            contentOverride = subItem.content,
                            nameOverride = subItem.name,
                        )
                    }
                },
                onLongPick = { subItem ->
                    appContext?.let { ctx ->
                        dismiss()
                        runWithCurrentMatchContent(
                            ctx,
                            entry,
                            subItem.content,
                            subItem.name,
                        )
                    }
                },
            )
        }
    }

    fun hideForExternalDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideForExternalDrag() }
            return
        }
        if (dragHiddenView != null) return
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        dragHiddenView = view
        dragSavedVisibility = view.visibility
        dragSavedFlags = params.flags
        view.visibility = View.INVISIBLE
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(view, params) }
    }

    fun restoreAfterExternalDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterExternalDrag() }
            return
        }
        val view = dragHiddenView ?: return
        dragHiddenView = null
        if (composeView !== view) return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        view.visibility = dragSavedVisibility
        params.flags = dragSavedFlags
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun scheduleHeightAnchorUpdate() {
        if (resizeActive) return
        val view = composeView ?: return
        val generation = ++heightSettleGeneration
        mainHandler.postDelayed({
            if (generation == heightSettleGeneration && composeView === view) {
                applyAnchorPosition(updateBackdropState = true)
            }
        }, 220L)
    }


    /** Gravity 的 TOP/BOTTOM 是互斥常量，不能用 `and Gravity.BOTTOM != 0` 判断（TOP 也会命中）。 */
    private fun isBottomGravity(gravity: Int): Boolean =
        (gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM

    private fun applyAnchorPosition(updateBackdropState: Boolean = true) {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val app = appContext ?: return
        val anchor = anchorRect ?: return
        val (savedFx, savedFy) = InjectTextStore.quickWindowOffsetFraction(app)
        val density = view.resources.displayMetrics.density
        val margin = (8 * density).toInt()
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        if (InjectTextStore.quickWindowOffsetIsLegacy(app) && savedFx.isFinite() &&
            savedFy.isFinite()
        ) {
            // 旧版保存的是顶边偏移；恢复一次原位，用户下次拖动后写入新格式。
            params.gravity = Gravity.TOP or Gravity.START
            params.x = (anchor.left + savedFx * screenW).toInt()
                .coerceIn(0, (screenW - w).coerceAtLeast(0))
            params.y = (anchor.top + savedFy * screenH).toInt()
                .coerceIn(0, (screenH - h).coerceAtLeast(0))
            if (updateBackdropState) {
                windowXState.value = params.x
                windowYState.value = params.y
            }
            runCatching { wm.updateViewLayout(view, params) }
            return
        }
        val baseX = anchorCursorX ?: anchor.left
        val x = if (savedFx.isFinite()) baseX + (savedFx * screenW).toInt()
        else baseX
        params.x = x.coerceIn(0, (screenW - w).coerceAtLeast(0))

        // savedFy 保存靠近光标一侧边缘的偏移：
        // 负值 = 在光标上方，固定底边（使用 BOTTOM gravity）；正值 = 在下方，固定顶边。
        val savedAbove = InjectTextStore.quickWindowPlacementAbove(app)
        val above = if (savedFy.isFinite()) {
            savedAbove ?: (savedFy < 0f)
        } else {
            true
        }
        val anchorY = anchorCursorY ?: anchor.top
        val savedTopOffsetPx = if (savedFy.isFinite()) {
            val saved = (savedFy * screenH).toInt()
            if (InjectTextStore.quickWindowTopOffsetV3(app)) {
                saved
            } else if (InjectTextStore.quickWindowTopOffsetV2(app)) {
                saved + anchor.top - anchorY
            } else if (above) {
                saved - h + anchor.top - anchorY
            } else {
                saved + anchor.top - anchorY
            }
        } else {
            anchor.top - anchorY - h - margin
        }
        val absoluteTop = InjectTextStore.quickWindowAbsoluteTopFraction(app)
        val savedAnchorTop = InjectTextStore.quickWindowAnchorTopFraction(app)
        val topY = if (absoluteTop.isFinite() && absoluteTop >= 0f) {
            val absolutePx = (absoluteTop * screenH).toInt()
            val anchorDelta = if (savedAnchorTop.isFinite()) {
                anchor.top - (savedAnchorTop * screenH).toInt()
            } else {
                0
            }
            if (InjectTextStore.quickWindowAbsoluteEdgeIsBottom(app)) {
                absolutePx + anchorDelta - h
            } else {
                absolutePx + anchorDelta
            }
        } else {
            anchorY + savedTopOffsetPx
        }
        // 始终用 TOP gravity 定位和恢复；需要固定底边时在高度变化回调里调整 y，
        // 不在恢复瞬间切换 BOTTOM gravity（部分 ROM 上 updateViewLayout 不会按新 gravity 重新布局）。
        anchorAbove = above
        pinnedBottom = null
        heightTransitionGeneration++
        if (above) {
            val bottomY = (topY + h).coerceIn(0, screenH)
            params.gravity = Gravity.BOTTOM or Gravity.START
            params.y = (screenH - bottomY).coerceIn(0, (screenH - h).coerceAtLeast(0))
            pinnedBottom = bottomY
        } else {
            params.gravity = Gravity.TOP or Gravity.START
            params.y = topY.coerceIn(0, (screenH - h).coerceAtLeast(0))
        }
        lastWindowBottom = if (above) pinnedBottom else params.y + h
        if (updateBackdropState) {
            windowXState.value = params.x
            windowYState.value = params.y
        }
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 手动拖动/缩放统一用 TOP gravity，避免 BOTTOM gravity 的 y 语义导致方向反转。 */
    private fun switchToTopGravityAtCurrentPosition() {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        if (!isBottomGravity(params.gravity)) return
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        params.gravity = Gravity.TOP or Gravity.START
        params.x = location[0].coerceIn(0, (screenW - w).coerceAtLeast(0))
        params.y = location[1].coerceIn(0, (screenH - h).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
        lastWindowBottom = params.y + h
        updateWindowOriginState()
    }

    private object XAnimatorTag

    /** 触发词变化导致光标横向位置变化时，平滑移动窗口，不重置高度锚定。 */
    private fun animateWindowXToSavedAnchor() {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val app = appContext ?: return
        val anchor = anchorRect ?: return
        val (savedFx, _) = InjectTextStore.quickWindowOffsetFraction(app)
        val baseX = anchorCursorX ?: anchor.left
        val target = (if (savedFx.isFinite()) baseX + (savedFx * screenWOf(view)).toInt()
        else baseX).coerceIn(0, (screenWOf(view) - view.width.coerceAtLeast(1)).coerceAtLeast(0))
        if (params.x == target) return
        xAnimator?.cancel()
        xAnimator = ValueAnimator.ofInt(params.x, target).apply {
            duration = 180L
            addUpdateListener { animation ->
                if (composeView !== view) return@addUpdateListener
                params.x = animation.animatedValue as Int
                windowXState.value = params.x
                runCatching { wm.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun screenWOf(view: View): Int = OverlayScreenMetrics.sizePx(view.context).first

    private fun moveBy(dx: Float, dy: Float) {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        if (!moveActive) {
            moveActive = true
            pinnedBottom = null
            heightTransitionGeneration++
        }
        val screen = OverlayScreenMetrics.sizePx(view.context)
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        params.x = (params.x + dx.toInt()).coerceIn(0, (screen.first - w).coerceAtLeast(0))
        if (isBottomGravity(params.gravity)) {
            // BOTTOM gravity 下 y 是从屏幕底部到窗口底边的距离：向下拖动应减小 y。
            params.y = (params.y - dy.toInt())
                .coerceIn(0, (screen.second - h).coerceAtLeast(0))
        } else {
            params.y = (params.y + dy.toInt())
                .coerceIn(0, (screen.second - h).coerceAtLeast(0))
        }
        val windowTop = if (isBottomGravity(params.gravity)) {
            screen.second - params.y - h
        } else {
            params.y
        }
        windowXState.value = params.x
        windowYState.value = windowTop
        lastWindowBottom = windowTop + h
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun endManualMove() {
        if (!moveActive) return
        moveActive = false
        persistOffset()
        // 拖到光标下方后改为 TOP gravity，后续高度变化固定顶边。
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!anchorAbove && isBottomGravity(params.gravity)) {
            val (_, screenH) = OverlayScreenMetrics.sizePx(view.context)
            val top = screenH - params.y - view.height.coerceAtLeast(1)
            params.gravity = Gravity.TOP or Gravity.START
            params.y = top.coerceIn(0, (screenH - view.height.coerceAtLeast(1)).coerceAtLeast(0))
            windowManager?.let { wm -> runCatching { wm.updateViewLayout(view, params) } }
            updateWindowOriginState()
        }
    }

    /** 记录悬浮窗相对输入框的位置；纵向保存靠近光标一侧边缘的偏移。 */
    private fun persistOffset() {
        val app = appContext ?: return
        val anchor = anchorRect ?: return
        val params = layoutParams ?: return
        val view = composeView ?: return
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        if (screenW <= 0 || screenH <= 0) return
        val baseX = anchorCursorX ?: anchor.left
        val anchorY = anchorCursorY ?: anchor.top
        val bottomGravity = isBottomGravity(params.gravity)
        val windowTop = if (bottomGravity) screenH - params.y - view.height else params.y
        val windowBottom = windowTop + view.height
        val above = windowBottom <= anchorY
        // 位置统一存相对真实光标的顶边偏移；above 只决定自动高度固定哪条边。
        val topOffsetY = windowTop - anchorY
        anchorAbove = above
        val anchoredY = if (above) windowTop + view.height else windowTop
        InjectTextStore.setQuickWindowAbsoluteTopFraction(
            app,
            anchoredY.coerceIn(0, screenH).toFloat() / screenH,
        )
        InjectTextStore.setQuickWindowAbsoluteEdgeIsBottom(app, above)
        InjectTextStore.setQuickWindowAnchorTopFraction(
            app,
            anchor.top.coerceIn(0, screenH).toFloat() / screenH,
        )
        InjectTextStore.setQuickWindowOffsetFraction(
            app,
            (params.x - baseX).toFloat() / screenW,
            topOffsetY.toFloat() / screenH,
        )
        InjectTextStore.setQuickWindowPlacementAbove(app, above)
        InjectTextStore.setQuickWindowTopOffsetV2(app)
        InjectTextStore.setQuickWindowTopOffsetV3(app)
    }

    /** 手动缩放时固定顶边、向右下扩展；不切换 gravity，避免部分 ROM 上切换时瞬移。 */
    private fun beginManualResize() {
        if (resizeActive) return
        resizeActive = true
        pinnedBottom = null
        heightTransitionGeneration++
        val view = composeView ?: return
        val params = layoutParams ?: return
        val (_, screenH) = OverlayScreenMetrics.sizePx(view.context)
        resizeFixedTop = if (isBottomGravity(params.gravity)) {
            (screenH - params.y - view.height.coerceAtLeast(1)).coerceAtLeast(0)
        } else {
            params.y
        }
    }

    private fun endManualResize() {
        if (!resizeActive) return
        resizeActive = false
        resizeFixedTop = null
        persistSize()
        persistOffset()
        composeView?.post { applyAnchorPosition() }
    }

    /** 右下角自由拖拽：宽度、高度分别按拖动量改变（无上限，仅保证为正数）。 */
    private fun resizeBy(dx: Float, dy: Float) {
        beginManualResize()
        val view = composeView ?: return
        val density = view.resources.displayMetrics.density.coerceAtLeast(0.1f)
        val current = panelState.value
        val startWidthDp = if (current.quickWidthDp > 0f) {
            current.quickWidthDp
        } else {
            view.width / density
        }
        val startHeightDp = if (current.quickWindowHeightDp > 0f) {
            current.quickWindowHeightDp
        } else {
            view.height / density
        }
        val nextWidth = (startWidthDp + dx / density).coerceAtLeast(1f)
        val nextHeight = (startHeightDp + dy / density).coerceAtLeast(1f)
        if (nextWidth == current.quickWidthDp && nextHeight == current.quickWindowHeightDp) return
        panelState.value = current.copy(
            quickWidthDp = nextWidth,
            quickWindowHeightDp = nextHeight,
        )
    }

    /** 底边拖拽：只改高度（无上限）。 */
    private fun resizeHeightBy(dy: Float) {
        beginManualResize()
        val view = composeView ?: return
        val density = view.resources.displayMetrics.density.coerceAtLeast(0.1f)
        val current = panelState.value
        val startHeightDp = if (current.quickWindowHeightDp > 0f) {
            current.quickWindowHeightDp
        } else {
            view.height / density
        }
        val next = (startHeightDp + dy / density).coerceAtLeast(1f)
        if (next == current.quickWindowHeightDp) return
        panelState.value = current.copy(quickWindowHeightDp = next)
    }

    private fun persistSize() {
        val app = appContext ?: return
        val settings = InjectTextStore.loadPanelSettings(app)
        InjectTextStore.savePanelSettings(
            app,
            settings.copy(
                quickWidthDp = panelState.value.quickWidthDp,
                quickWindowHeightDp = panelState.value.quickWindowHeightDp,
            ),
        )
    }

    /**
     * 单击：只删光标左侧最近的一次触发词，把命中原文作为 `${match}` 传给注入内容；
     * 不清理输入框里其它位置/同名的触发词。
     */
    private fun clearTriggerThenRun(
        app: Context,
        entry: InjectTextEntry,
        contentOverride: String? = null,
        nameOverride: String? = null,
    ) {
        // 纯文本条目：把“删触发词 + 写入注入内容”合并成一次 ACTION_SET_TEXT，
        // 避免先改一次输入框、再异步注入一次造成的闪动和卡顿。
        if (entry.type == InjectTextEntryType.TEXT) {
            val replaced = runCatching {
                val service = SlideIndexAccessibilityService.accessibilityInstance()
                    ?: return@runCatching false
                val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service)
                    ?: return@runCatching false
                val match = InjectTextTrigger.findNearestTriggerForEntry(
                    entry = entry,
                    groups = InjectTextStore.loadGroups(app),
                    tags = InjectTextStore.loadTags(app),
                    input = snapshot.text,
                    cursor = snapshot.selectionStart,
                ) ?: return@runCatching false
                val expanded = InjectTextPlaceholders.expand(
                    app,
                    contentOverride ?: entry.content,
                    match = match.text,
                    regexText = entry.regexText,
                    regexPattern = entry.regexPattern,
                )
                val markerIndex = expanded.indexOf(InjectTextPlaceholders.CURSOR_MARKER)
                val cleanExpanded = expanded.replace(InjectTextPlaceholders.CURSOR_MARKER, "")
                val expandedCursor = markerIndex
                    .takeIf { it >= 0 }
                    ?.coerceIn(0, cleanExpanded.length)
                    ?: cleanExpanded.length
                val remaining = snapshot.text.removeRange(match.start, match.end)
                val combined = remaining.substring(0, match.start) +
                    cleanExpanded + remaining.substring(match.start)
                ClipboardPasteHelper.replaceFocusedEditableText(
                    service = service,
                    text = combined,
                    cursorPosition = match.start + expandedCursor,
                )
            }.getOrDefault(false)
            if (replaced) {
                val settings = InjectTextStore.loadPanelSettings(app)
                if (!settings.keepOpenAfterInject) dismiss()
                return
            }
        }

        var matchText = ""
        runCatching {
            val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return@runCatching
            val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service) ?: return@runCatching
            val match = InjectTextTrigger.findNearestTriggerForEntry(
                entry = entry,
                groups = InjectTextStore.loadGroups(app),
                tags = InjectTextStore.loadTags(app),
                input = snapshot.text,
                cursor = snapshot.selectionStart,
            ) ?: return@runCatching
            matchText = match.text
            val remaining = snapshot.text.removeRange(match.start, match.end)
            ClipboardPasteHelper.replaceFocusedEditableText(
                service = service,
                text = remaining,
                cursorPosition = match.start,
            )
        }
        if (contentOverride != null) {
            InjectTextOverlayWindow.runEntryWithContent(
                app,
                entry.id,
                contentOverride,
                matchText.takeIf { it.isNotEmpty() },
                nameOverride,
            )
        } else {
            InjectTextOverlayWindow.runEntryById(
                app,
                entry.id,
                matchText.takeIf { it.isNotEmpty() },
            )
        }
    }

    /** 当前输入框里该条目命中的触发词原文：优先光标左侧最近，其次任意位置第一个。 */
    private fun currentMatchText(app: Context, entry: InjectTextEntry): String = runCatching {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return@runCatching ""
        val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service) ?: return@runCatching ""
        val groups = InjectTextStore.loadGroups(app)
        val tags = InjectTextStore.loadTags(app)
        val match = InjectTextTrigger.findNearestTriggerForEntry(
            entry = entry,
            groups = groups,
            tags = tags,
            input = snapshot.text,
            cursor = snapshot.selectionStart,
        ) ?: InjectTextTrigger.findFirstTriggerForEntry(
            entry = entry,
            groups = groups,
            tags = tags,
            input = snapshot.text,
        )
        match?.text.orEmpty()
    }.getOrDefault("")

    /** 长按子项：不删触发词，直接用子项内容注入（`${match}` 取当前命中的触发词原文）。 */
    private fun runWithCurrentMatchContent(
        app: Context,
        entry: InjectTextEntry,
        content: String,
        name: String,
    ) {
        val matchText = currentMatchText(app, entry)
        InjectTextOverlayWindow.runEntryWithContent(
            app,
            entry.id,
            content,
            matchText.takeIf { it.isNotEmpty() },
            name,
        )
    }

    /** 长按：不改输入框内容，直接把条目内容注入（`${match}` 取当前命中的触发词原文）。 */
    private fun runWithCurrentMatch(app: Context, entry: InjectTextEntry) {
        val matchText = currentMatchText(app, entry)
        InjectTextOverlayWindow.runEntryById(
            app,
            entry.id,
            matchText.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * 等手指抬起、本次触摸事件分发完全结束后再执行条目动作。
     * Compose 手势协程还在处理 up 时销毁 ComposeView，会读已卸载节点的
     * CompositionLocal 并抛 IllegalStateException，长按路径尤其容易触发。
     */
    private fun schedulePendingItemAction(delayMs: Long = 48L) {
        mainHandler.postDelayed({
            val action = pendingItemAction ?: return@postDelayed
            if (touchActive) {
                schedulePendingItemAction(48L)
                return@postDelayed
            }
            pendingItemAction = null
            runCatching { action() }
        }, delayMs)
    }

    fun dismiss() {
        showGeneration++
        resizeActive = false
        moveActive = false
        xAnimator?.cancel()
        xAnimator = null
        InjectTextQuickAttachmentPickerWindow.dismiss()
        InjectTextQuickSubItemPickerWindow.dismiss()
        dragHiddenView = null
        checkGeneration++
        restoreGeneration++
        watchdog?.let { mainHandler.removeCallbacks(it) }
        watchdog = null
        watchdogMisses = 0
        pendingItemAction = null
        touchActive = false
        pendingPackage = null
        matchTextsState.value = emptyMap()
        pendingCheck?.let { mainHandler.removeCallbacks(it) }
        pendingCheck = null
        val view = composeView ?: return
        setBackdrop(null)
        val owner = composeOwner
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        anchorRect = null
        anchorCursorX = null
        anchorCursorY = null
        anchorAbove = true
        lastWindowBottom = null
        pinnedBottom = null
        heightTransitionGeneration++
        pendingAnchorFrame = false
        heightSettleGeneration++
        heightReserveGeneration++
        heightReserveState.value = false
        anchorPackage = null
        runCatching { attachment.detach() }
        runCatching { OverlayCompose.disposeComposeView(view) }
        runCatching { owner?.destroy() }
    }
}

@Composable
private fun QuickInputContent(
    items: List<InjectTextEntry>,
    matchTexts: Map<String, String>,
    settings: InjectTextPanelSettings,
    backdrop: ImageBitmap?,
    windowOffsetX: Int,
    windowOffsetY: Int,
    heightReserve: Boolean,
    onClick: (InjectTextEntry) -> Unit,
    onLongClick: (InjectTextEntry) -> Unit,
    onSwipeRight: (InjectTextEntry, Float?) -> Unit,
    onSwipeLeft: (InjectTextEntry) -> Unit,
    onMove: (Float, Float) -> Unit,
    onMoveEnd: () -> Unit,
    onResize: (Float, Float) -> Unit,
    onResizeEnd: () -> Unit,
    onHeightDrag: (Float) -> Unit,
    onHeightDragEnd: () -> Unit,
    onSizeChanged: () -> Unit,
) {
    val context = LocalContext.current
    val attachmentDragView = LocalView.current
    val haptic = LocalHapticFeedback.current
    val tint = Color(settings.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    // 有截图模糊底图时给透光留余量；否则 100% 不透明底色会把模糊完全遮住。
    val effectiveBackgroundAlpha = if (backdrop != null && settings.blurRadiusDp > 0f) {
        settings.opacity.coerceAtMost(0.58f)
    } else {
        settings.opacity
    }
    val contentColor = if (tint.luminance() > 0.55f) Color(0xFF141414) else Color.White
    val mutedColor = contentColor.copy(alpha = 0.78f)
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        )
    }
    val slidePx = with(LocalDensity.current) { 8.dp.toPx() }
    val heightLimit = if (settings.quickWindowHeightDp > 0f) {
        settings.quickWindowHeightDp.coerceAtLeast(1f).dp
    } else {
        LocalConfiguration.current.screenHeightDp.dp * 0.62f
    }
    val insetDp = QUICK_WINDOW_SHADOW_INSET_DP.dp
    val reserveWindowHeight = heightLimit + insetDp * 2
    val backdropBottomState = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    // 外层 Box 在高度变化期间保持到高度上限，内层内容高度动画只做裁剪，
    // 不再每一帧重新分配更大的窗口 surface；窗口底部由 gravity 固定。
    Box(
        modifier = Modifier
            .graphicsLayer {
                val progress = appear.value
                alpha = progress
                scaleX = 0.92f + 0.08f * progress
                scaleY = scaleX
                translationY = (1f - progress) * slidePx
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .onSizeChanged { onSizeChanged() }
            .then(if (heightReserve) Modifier.height(reserveWindowHeight) else Modifier)
            .width(settings.quickWidthDp.coerceAtLeast(1f).dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawQuickWindowShadow(
                    insetPx = insetDp.toPx(),
                    cornerRadiusPx = 16.dp.toPx(),
                )
            }
            .padding(insetDp),
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // 匹配项数量变化时直接出最终列表，不做条目/高度过渡动画。
            .clip(RoundedCornerShape(16.dp))
            .onGloballyPositioned { coordinates ->
                val pos = coordinates.positionInWindow()
                val next = Offset(
                    x = windowOffsetX + pos.x,
                    y = windowOffsetY + pos.y + coordinates.size.height,
                )
                if (backdropBottomState.value != next) backdropBottomState.value = next
            },
    ) {
        // 背景固定按高度上限裁剪，并贴住面板底部：高度动画时只有父布局裁剪高度变化，
        // 模糊图层本身不改变尺寸，避免增长过程反复创建 RenderEffect 大图层。
        if (backdrop != null && settings.blurRadiusDp > 0f) {
            val density = LocalDensity.current
            val reserveContentHeightPx = with(density) { heightLimit.toPx() }
            val (screenW, screenH) = OverlayScreenMetrics.sizePx(context)
            // 外层 matchParentSize 不参与高度测量；否则固定高度的背景会把自适应条目
            // 面板强行撑到高度上限，导致窗口无法随条目数量缩小。
            Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(heightLimit)
                    .blur(settings.blurRadiusDp.dp),
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (screenW <= 0 || screenH <= 0) return@Canvas
                    val anchor = backdropBottomState.value
                    if (anchor == Offset.Zero) return@Canvas
                    val scaleX = backdrop.width.toFloat() / screenW.toFloat()
                    val scaleY = backdrop.height.toFloat() / screenH.toFloat()
                    val rawLeft = anchor.x * scaleX
                    val rawTop = (anchor.y - reserveContentHeightPx) * scaleY
                    val rawRight = rawLeft + size.width * scaleX
                    val rawBottom = rawTop + size.height * scaleY
                    val srcLeft = rawLeft.toInt().coerceIn(0, (backdrop.width - 1).coerceAtLeast(0))
                    val srcTop = rawTop.toInt().coerceIn(0, (backdrop.height - 1).coerceAtLeast(0))
                    val srcRight = rawRight.toInt().coerceIn(srcLeft + 1, backdrop.width.coerceAtLeast(1))
                    val srcBottom = rawBottom.toInt().coerceIn(srcTop + 1, backdrop.height.coerceAtLeast(1))
                    drawImage(
                        image = backdrop,
                        srcOffset = androidx.compose.ui.unit.IntOffset(srcLeft, srcTop),
                        srcSize = androidx.compose.ui.unit.IntSize(
                            srcRight - srcLeft,
                            srcBottom - srcTop,
                        ),
                        dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                        dstSize = androidx.compose.ui.unit.IntSize(
                            size.width.toInt().coerceAtLeast(1),
                            size.height.toInt().coerceAtLeast(1),
                        ),
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    )
                }
            }
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(tint.copy(alpha = effectiveBackgroundAlpha)),
        ) {}
        // 内容区：条目高度/字号不变，宽度跟随窗体；列表超高时可滑动。
        // 内边距固定 8dp：条目外缘到窗体边缘的距离不随缩放变化。
        // 设置值作为高度上限：匹配项少时窗口自动缩到内容高度，超出上限时滚动。
        val listModifier = Modifier
            .fillMaxWidth()
            .heightIn(max = heightLimit)
        val itemContent: @Composable (InjectTextEntry) -> Unit = { entry ->
            QuickInputEntryRow(
                entry = entry,
                matchText = matchTexts[entry.id].orEmpty(),
                settings = settings,
                contentColor = contentColor,
                mutedColor = mutedColor,
                onClick = onClick,
                onLongClick = onLongClick,
                onSwipeRight = { entry, centerInWindow ->
                    onSwipeRight(
                        entry,
                        centerInWindow?.let { windowOffsetY + it },
                    )
                },
                onSwipeLeft = onSwipeLeft,
            )
        }
        // 条目较少时用普通 Column：一次性完成所有条目的组合与测量，避免高度增长动画
        // 期间 LazyColumn 随视口扩大逐步组合新条目而产生掉帧（收缩时条目已组合所以不卡）。
        if (items.size <= 24) {
            Column(
                modifier = listModifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEach { entry -> itemContent(entry) }
            }
        } else {
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items, key = { it.id }) { entry ->
                    itemContent(entry)
                }
            }
        }
        // 顶部中央的提示线：按住即可拖动平移整个悬浮窗。
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .width(40.dp)
                .height(14.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onMove(dragAmount.x, dragAmount.y)
                        },
                        onDragEnd = { onMoveEnd() },
                        onDragCancel = { onMoveEnd() },
                    )
                },
        ) {
            val unit = 1.dp.toPx()
            val barWidth = 32.dp.toPx()
            val barHeight = 4.dp.toPx()
            drawRoundRect(
                color = contentColor.copy(alpha = 0.42f),
                topLeft = Offset((size.width - barWidth) / 2f, (size.height - barHeight) / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f),
            )
        }
        // 右下边缘：一小段高亮白弧线作为缩放柄（长按后拖动调窗口尺寸），不占布局高度。
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(44.dp)
                .pointerInput(Unit) {
                    // 白弧线直接拖动：宽度、高度各自跟随拖动量自由改变。
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onResize(dragAmount.x, dragAmount.y)
                        },
                        onDragEnd = { onResizeEnd() },
                        onDragCancel = { onResizeEnd() },
                    )
                },
        ) {
            // 圆角半径 16dp（与窗体 clip 一致）：圆心在右下角内侧 (W-16, H-16)，
            // 弧半径 14dp 完全落在圆角裁剪区域里，不会被裁掉导致难点中。
            val unit = 1.dp.toPx()
            val centerX = size.width - 16f * unit
            val centerY = size.height - 16f * unit
            val r = 14f * unit
            drawArc(
                // 细白弧：1dp 描边，浅一些，只是一条提示线。
                color = Color.White.copy(alpha = 0.6f),
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(centerX - r, centerY - r),
                size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
    }
    }
}


/** 标签设置覆盖分组设置，二者都没有时沿用全局设置（由调用方再与面板总开关合并）。 */
private fun entryShowsContent(context: android.content.Context, entry: InjectTextEntry): Boolean {
    val tags = InjectTextStore.loadTags(context)
    val group = InjectTextStore.loadGroups(context).firstOrNull { it.id == entry.groupId }
    val tag = entry.tagId?.let { id -> tags.firstOrNull { it.id == id } }
    return tag?.showEntryContent ?: group?.showEntryContent ?: true
}

@Composable
private fun QuickInputEntryRow(
    entry: InjectTextEntry,
    matchText: String,
    settings: InjectTextPanelSettings,
    contentColor: Color,
    mutedColor: Color,
    onClick: (InjectTextEntry) -> Unit,
    onLongClick: (InjectTextEntry) -> Unit,
    onSwipeRight: (InjectTextEntry, Float?) -> Unit,
    onSwipeLeft: (InjectTextEntry) -> Unit,
) {
    val context = LocalContext.current
    val attachmentDragView = LocalView.current
    val haptic = LocalHapticFeedback.current
    val rowCenterInWindow = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    // 占位符可能查询剪贴板历史或跑用户正则，放到后台计算，避免每次重组都卡触发窗。
    val expandedNameState = androidx.compose.runtime.produceState(
        initialValue = entry.name,
        entry.name,
        matchText,
        entry.regexText,
        entry.regexPattern,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            InjectTextPlaceholders.expand(
                context.applicationContext,
                entry.name,
                match = matchText,
                regexText = entry.regexText,
                regexPattern = entry.regexPattern,
            ).replace(InjectTextPlaceholders.CURSOR_MARKER, "")
        }
    }
    val expandedContentState = androidx.compose.runtime.produceState(
        initialValue = entry.content,
        entry.content,
        matchText,
        entry.regexText,
        entry.regexPattern,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            InjectTextPlaceholders.expand(
                context.applicationContext,
                entry.content,
                match = matchText,
                regexText = entry.regexText,
                regexPattern = entry.regexPattern,
            ).replace(InjectTextPlaceholders.CURSOR_MARKER, "")
        }
    }
    val expandedName = expandedNameState.value
    val expandedContent = expandedContentState.value
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = settings.quickEntryHeightDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(contentColor.copy(alpha = 0.08f))
            .onGloballyPositioned { coordinates ->
                rowCenterInWindow.value = coordinates.positionInWindow().y +
                    coordinates.size.height / 2f
            }
            .pointerInput(entry.id, entry.content, entry.subItems) {
                var dragged = 0f
                var firedRight = false
                var firedLeft = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragged = 0f
                        firedRight = false
                        firedLeft = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        dragged += dragAmount
                        val threshold = 48.dp.toPx()
                        if (!firedRight && (entry.type.isAttachment || entry.subItems.isNotEmpty()) && dragged > threshold) {
                            change.consume()
                            firedRight = true
                            onSwipeRight(entry, rowCenterInWindow.value)
                        } else if (!firedLeft && dragged < -threshold) {
                            change.consume()
                            firedLeft = true
                            onSwipeLeft(entry)
                        }
                    },
                )
            }
            .combinedClickable(
                onClick = { onClick(entry) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (entry.type.isAttachment) {
                        val started = InjectTextAttachments.startDrag(
                            attachmentDragView,
                            entry,
                        )
                        if (!started && !InjectTextAttachments.share(context, entry)) {
                            android.widget.Toast.makeText(
                                context,
                                R.string.inject_text_attachment_drag_failed,
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    } else {
                        onLongClick(entry)
                    }
                },
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (entry.type.isAttachment) {
            if (settings.quickShowPreviewThumbnail) {
                InjectTextAttachmentEntryContent(
                    entry = entry,
                    displayName = InjectTextAttachments.displayName(entry, expandedName),
                    nameSizeSp = settings.quickNameSizeSp,
                    previewSizeDp = settings.quickPreviewSizeDp,
                    contentColor = contentColor,
                )
            } else {
                Text(
                    text = InjectTextAttachments.displayName(entry, expandedName),
                    color = contentColor,
                    fontSize = settings.quickNameSizeSp.sp,
                    lineHeight = (settings.quickNameSizeSp * 1.2f).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = InjectTextAttachments.displayName(
                    entry,
                    expandedName,
                ).ifBlank { entry.content.take(24) },
                color = contentColor,
                fontSize = settings.quickNameSizeSp.sp,
                lineHeight = (settings.quickNameSizeSp * 1.2f).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (settings.quickShowEntryContent && entryShowsContent(context, entry)) {
                Text(
                    text = expandedContent,
                    color = mutedColor,
                    fontSize = settings.quickContentSizeSp.sp,
                    lineHeight = (settings.quickContentSizeSp * 1.2f).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 均匀向外渐隐的柔和阴影：独立绘制多层圆角矩形，避免系统阴影只在圆角处露出。 */
private fun DrawScope.drawQuickWindowShadow(insetPx: Float, cornerRadiusPx: Float) {
    if (insetPx <= 0f) return
    val layers = 10
    for (layer in layers downTo 1) {
        val spread = insetPx * (layer / layers.toFloat())
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.026f),
            topLeft = Offset(insetPx - spread, insetPx - spread),
            size = androidx.compose.ui.geometry.Size(
                width = size.width - insetPx * 2f + spread * 2f,
                height = size.height - insetPx * 2f + spread * 2f,
            ),
            cornerRadius = CornerRadius(cornerRadiusPx + spread),
        )
    }
}
