package com.slideindex.app.inject

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.clipboardfloat.ClipboardPasteHelper
import com.slideindex.app.overlay.MessageOverlayHost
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

    /** 无障碍服务收到输入框文本变化时调用。 */
    fun onTextChanged(context: Context, packageName: String?, text: String, fieldRect: Rect?) {
        if (packageName == null) return
        if (packageName == context.packageName) return
        val app = context.applicationContext
        // 首次弹窗之前 appContext 还是 null；提前记下来，切应用/IME 的窗口事件才判断得了包名。
        appContext = app
        val cursor = (context as? AccessibilityService)?.let { svc ->
            runCatching { ClipboardPasteHelper.focusedEditableSnapshot(svc)?.selectionStart }.getOrNull()
        } ?: text.length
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
                val entries = InjectTextStore.loadEntries(app)
                val matches = InjectTextTrigger.matchingEntriesAtCursor(entries, text, cursor)
                mainHandler.post {
                    if (generation != checkGeneration) return@post
                    pendingPackage = null
                    if (matches.isEmpty()) {
                        dismiss()
                        return@post
                    }
                    panelState.value = settings
                    itemsState.value = matches
                    matchTextsState.value = matches.associate { entry ->
                        val match = InjectTextTrigger.findNearestTriggerBeforeCursor(entry, text, cursor)
                            ?: InjectTextTrigger.findFirstTriggerMatch(entry, text)
                        entry.id to match?.text.orEmpty()
                    }
                    if (composeView == null) {
                        if (fieldRect != null) show(app, fieldRect, packageName)
                    } else {
                        if (fieldRect != null) {
                            anchorRect = Rect(fieldRect)
                            anchorPackage = packageName
                        }
                        applyAnchorPosition()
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
        val entries = InjectTextStore.loadEntries(app)
        if (InjectTextTrigger.matchingEntriesAtCursor(entries, text, cursor).isEmpty()) return
        if (fieldRect == null) return
        onTextChanged(service, pkg, text, fieldRect)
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
            val entries = InjectTextStore.loadEntries(app)
            if (InjectTextTrigger.matchingEntriesAtCursor(
                    entries,
                    snapshot.text,
                    snapshot.selectionStart,
                ).isEmpty()
            ) return true
            onTextChanged(service, expectedPackage, snapshot.text, rect)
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
                    val matches = InjectTextTrigger.matchingEntriesAtCursor(
                        InjectTextStore.loadEntries(app),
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
                        onClick = { entry ->
                            pendingItemAction = {
                                appContext?.let { ctx ->
                                    dismiss()
                                    clearTriggerThenRun(ctx, entry)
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
                        onMove = { dx, dy -> moveBy(dx, dy) },
                        onMoveEnd = { persistOffset() },
                        onResize = { dx, dy -> resizeBy(dx, dy) },
                        onResizeEnd = { persistSize() },
                        onHeightDrag = { dy -> resizeHeightBy(dy) },
                        onHeightDragEnd = { persistSize() },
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
        anchorPackage = packageName
        windowManager = wm
        composeView = view
        composeOwner = owner
        layoutParams = params
        // 首次布局后按「输入框相对位置」重新摆正（含记住的偏移与屏幕边界收拢）。
        view.post { applyAnchorPosition() }
        startWatchdog()
    }

    private fun applyAnchorPosition() {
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
        val x = if (savedFx.isFinite()) anchor.left + (savedFx * screenW).toInt()
        else anchor.left
        val y = if (savedFy.isFinite()) anchor.top + (savedFy * screenH).toInt()
        else anchor.top - h - margin
        params.x = x.coerceIn(0, (screenW - w).coerceAtLeast(0))
        params.y = y.coerceIn(0, (screenH - h).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun moveBy(dx: Float, dy: Float) {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val screen = OverlayScreenMetrics.sizePx(view.context)
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        params.x = (params.x + dx.toInt()).coerceIn(0, (screen.first - w).coerceAtLeast(0))
        params.y = (params.y + dy.toInt()).coerceIn(0, (screen.second - h).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 记录悬浮窗相对输入框的位置（dx = 窗左边 - 输入框左边），下次弹出一致。 */
    private fun persistOffset() {
        val app = appContext ?: return
        val anchor = anchorRect ?: return
        val params = layoutParams ?: return
        val view = composeView ?: return
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        if (screenW <= 0 || screenH <= 0) return
        InjectTextStore.setQuickWindowOffsetFraction(
            app,
            (params.x - anchor.left).toFloat() / screenW,
            (params.y - anchor.top).toFloat() / screenH,
        )
    }

    /** 右下角自由拖拽：宽度、高度分别按拖动量改变（无上限，仅保证为正数）。 */
    private fun resizeBy(dx: Float, dy: Float) {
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
        mainHandler.post { composeView?.post { applyAnchorPosition() } }
    }

    /** 底边拖拽：只改高度（无上限）。 */
    private fun resizeHeightBy(dy: Float) {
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
    private fun clearTriggerThenRun(app: Context, entry: InjectTextEntry) {
        // 纯文本条目：把“删触发词 + 写入注入内容”合并成一次 ACTION_SET_TEXT，
        // 避免先改一次输入框、再异步注入一次造成的闪动和卡顿。
        if (entry.type == InjectTextEntryType.TEXT) {
            val replaced = runCatching {
                val service = SlideIndexAccessibilityService.accessibilityInstance()
                    ?: return@runCatching false
                val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service)
                    ?: return@runCatching false
                val match = InjectTextTrigger.findNearestTriggerBeforeCursor(
                    entry = entry,
                    input = snapshot.text,
                    cursor = snapshot.selectionStart,
                ) ?: return@runCatching false
                val expanded = InjectTextPlaceholders.expand(
                    app,
                    entry.content,
                    match = match.text,
                )
                val remaining = snapshot.text.removeRange(match.start, match.end)
                val combined = remaining.substring(0, match.start) +
                    expanded + remaining.substring(match.start)
                ClipboardPasteHelper.replaceFocusedEditableText(
                    service = service,
                    text = combined,
                    cursorPosition = match.start + expanded.length,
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
            val match = InjectTextTrigger.findNearestTriggerBeforeCursor(
                entry = entry,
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
        InjectTextOverlayWindow.runEntryById(
            app,
            entry.id,
            matchText.takeIf { it.isNotEmpty() },
        )
    }

    /** 当前输入框里该条目命中的触发词原文：优先光标左侧最近，其次任意位置第一个。 */
    private fun currentMatchText(entry: InjectTextEntry): String = runCatching {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return@runCatching ""
        val snapshot = ClipboardPasteHelper.focusedEditableSnapshot(service) ?: return@runCatching ""
        val match = InjectTextTrigger.findNearestTriggerBeforeCursor(
            entry = entry,
            input = snapshot.text,
            cursor = snapshot.selectionStart,
        ) ?: InjectTextTrigger.findFirstTriggerMatch(entry, snapshot.text)
        match?.text.orEmpty()
    }.getOrDefault("")

    /** 长按：不改输入框内容，直接把条目内容注入（`${match}` 取当前命中的触发词原文）。 */
    private fun runWithCurrentMatch(app: Context, entry: InjectTextEntry) {
        val matchText = currentMatchText(entry)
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
        val owner = composeOwner
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        anchorRect = null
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
    onClick: (InjectTextEntry) -> Unit,
    onLongClick: (InjectTextEntry) -> Unit,
    onMove: (Float, Float) -> Unit,
    onMoveEnd: () -> Unit,
    onResize: (Float, Float) -> Unit,
    onResizeEnd: () -> Unit,
    onHeightDrag: (Float) -> Unit,
    onHeightDragEnd: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tint = Color(settings.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    val contentColor = if (tint.luminance() > 0.55f) Color(0xFF141414) else Color.White
    val mutedColor = contentColor.copy(alpha = 0.78f)
    // 外层 Box 只负责窗体背景/拖动；缩放柄绝对叠在右下角（不在 Column 里占行高）。
    Box(
        modifier = Modifier
            .width(settings.quickWidthDp.coerceAtLeast(1f).dp)
            .clip(RoundedCornerShape(16.dp))
            .background(tint.copy(alpha = settings.opacity)),
    ) {
        // 内容区：条目高度/字号不变，宽度跟随窗体；列表超高时可滑动。
        // 内边距固定 8dp：条目外缘到窗体边缘的距离不随缩放变化。
        val listModifier = if (settings.quickWindowHeightDp > 0f) {
            Modifier
                .fillMaxWidth()
                .height(settings.quickWindowHeightDp.coerceAtLeast(1f).dp)
        } else {
            // 未手动调过高度：自适应内容，但不超过屏幕可用高度的 62%，超出可滑动；
            // 手动拖过之后（>0）按用户设定高度显示，不受屏幕高度限制。
            Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.62f)
        }
        LazyColumn(
            modifier = listModifier,
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items, key = { it.id }) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(settings.quickEntryHeightDp.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(contentColor.copy(alpha = 0.08f))
                        .combinedClickable(
                            onClick = { onClick(entry) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongClick(entry)
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val matchText = matchTexts[entry.id].orEmpty()
                    Text(
                        text = InjectTextPlaceholders.expand(
                            context,
                            entry.name,
                            match = matchText,
                        ).ifBlank { entry.content.take(24) },
                        color = contentColor,
                        // 缩放只改窗体/条目宽度，文字字号保持设置值不变。
                        fontSize = settings.quickNameSizeSp.sp,
                        lineHeight = (settings.quickNameSizeSp * 1.2f).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = InjectTextPlaceholders.expand(
                            context,
                            entry.content,
                            match = matchText,
                        ),
                        color = mutedColor,
                        fontSize = settings.quickContentSizeSp.sp,
                        lineHeight = (settings.quickContentSizeSp * 1.2f).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // 顶部中央横条：只在这里长按拖动，避免抢占条目长按和列表点击。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(20.dp)
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onMove(dragAmount.x, dragAmount.y)
                        },
                        onDragEnd = { onMoveEnd() },
                        onDragCancel = { onMoveEnd() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.45f)),
            )
        }
        // 底边：向下拖拉增加窗体高度（避开右下角弧线区域）。
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(end = 44.dp)
                .height(14.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onHeightDrag(dragAmount.y)
                        },
                        onDragEnd = { onHeightDragEnd() },
                        onDragCancel = { onHeightDragEnd() },
                    )
                },
        )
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
