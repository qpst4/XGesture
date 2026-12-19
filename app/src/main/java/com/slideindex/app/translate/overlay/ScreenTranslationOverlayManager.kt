package com.slideindex.app.translate.overlay

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.R
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.ocr.MlKitTextRecognizer
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.ocr.OcrEngines
import com.slideindex.app.ocr.OcrRecognizedLine
import com.slideindex.app.overlay.FloatBallOcrRegions
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayViewBackHandler
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.overlay.compositor.OverlaySceneController
import com.slideindex.app.overlay.dragdrop.DragFlowSession
import com.slideindex.app.overlay.dragdrop.DragFlowSource
import com.slideindex.app.overlay.isBackgroundBlurDrawable
import com.slideindex.app.overlay.setupBackgroundBlur
import com.slideindex.app.translate.AiTranslatePrompts
import com.slideindex.app.translate.AiTranslationLanguage
import com.slideindex.app.translate.TranslateDependencyAccess
import com.slideindex.app.widget.component.aitranslate.AiTranslatePrefs
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * 屏幕翻译会话管理器（对齐一墨控制条 + 交互模式，结合 cebian 端侧 OCR 与空间段落聚合）。
 */
class ScreenTranslationOverlayManager {

    private val service: AccessibilityService
        get() = OverlayDependencyAccess.overlayHostContext() as? AccessibilityService
            ?: error("accessibility service not connected")

    private val windowManager: WindowManager
        get() = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val resultAttachment = WindowAttachment("screen-translation-result")
    private val barAttachment = WindowAttachment("screen-translation-bar")
    private val pickerAttachment = WindowAttachment("screen-translation-lang-picker")

    private var resultContainer: FrameLayout? = null
    private var resultCanvasView: ScreenTranslateCanvasView? = null
    private var resultBannerComposeOwner: OverlayComposeOwner? = null
    private var resultLayoutParams: WindowManager.LayoutParams? = null

    private var controlBarView: ComposeView? = null
    private var controlBarOwner: OverlayComposeOwner? = null
    private var controlBarParams: WindowManager.LayoutParams? = null

    private var languagePickerView: ComposeView? = null
    private var languagePickerOwner: OverlayComposeOwner? = null

    private var backHandler: OverlayViewBackHandler? = null
    private var translateJob: Job? = null
    private var currentDragSource: DragFlowSource? = null

    private var screenshotBitmap: Bitmap? = null
    private var currentBlocks: List<ScreenTranslateBlock> = emptyList()
    private var currentRtl: Boolean = false

    @Volatile
    private var active = false
    private var sessionToken = 0L

    private var sourceLanguage by mutableStateOf(AiTranslationLanguage.AUTO)
    private var targetLanguage by mutableStateOf(AiTranslationLanguage.AUTO)
    private var isTranslating by mutableStateOf(false)
    private var isResultVisible by mutableStateOf(true)
    private var isInteractionMode by mutableStateOf(false)
    private var showLanguagePicker by mutableStateOf(false)

    private val idleDismissRunnable = Runnable {
        if (active) dismiss(showToast = true)
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && active) {
                dismiss(showToast = false)
            }
        }
    }
    private var receiverRegistered = false

    val isActive: Boolean get() = active

    fun toggle() {
        if (active) {
            dismiss(showToast = true)
            return
        }
        start()
    }

    private fun start() {
        val prefs = AiTranslatePrefs.ensureLoaded(service)
        sourceLanguage = prefs.sourceLanguage
        targetLanguage = prefs.targetLanguage
        active = true
        sessionToken++
        isResultVisible = true
        isInteractionMode = false
        showLanguagePicker = false

        registerScreenOff()
        resetIdleTimer()

        mainHandler.post {
            if (!active) return@post
            val created = attachResultWindow() && attachControlBarWindow(prefs.ballXRatio, prefs.ballYRatio)
            if (!created) {
                Toast.makeText(service, service.getString(R.string.screen_translate_cannot_show), Toast.LENGTH_SHORT).show()
                dismiss(showToast = false)
                return@post
            }
            FloatBallOverlay.suppressForScreenshotCapture()
            // 仅挂载控制条（0 闪烁），等用户点击控制条翻译按钮后再截屏翻译
        }
    }

    fun dismiss(showToast: Boolean = false) {
        if (!active && resultContainer == null && controlBarView == null) return
        active = false
        sessionToken++
        translateJob?.cancel()
        translateJob = null
        currentDragSource?.let(DragFlowSession::end)
        currentDragSource = null
        mainHandler.removeCallbacks(idleDismissRunnable)
        unregisterScreenOff()

        val dismissAction = {
            backHandler?.detach()
            backHandler = null
            detachLanguagePicker()
            detachControlBar()
            detachResultWindow()
            screenshotBitmap?.recycle()
            screenshotBitmap = null
            currentBlocks = emptyList()
            FloatBallOverlay.restoreAfterScreenshotCapture()
            OverlaySceneController.onContentPanelHidden()
            ScreenTranslationController.onManagerDismissed(this)
            if (showToast) {
                Toast.makeText(service, service.getString(R.string.screen_translate_closed), Toast.LENGTH_SHORT).show()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissAction()
        } else {
            mainHandler.post(dismissAction)
        }
    }

    private fun resetIdleTimer() {
        mainHandler.removeCallbacks(idleDismissRunnable)
        mainHandler.postDelayed(idleDismissRunnable, IDLE_TIMEOUT_MS)
    }

    private fun registerScreenOff() {
        if (receiverRegistered) return
        runCatching {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                service.registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                service.registerReceiver(screenOffReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun unregisterScreenOff() {
        if (!receiverRegistered) return
        runCatching { service.unregisterReceiver(screenOffReceiver) }
        receiverRegistered = false
    }

    private fun attachResultWindow(): Boolean {
        val density = service.resources.displayMetrics.density
        val container = FrameLayout(service)

        val canvasView = ScreenTranslateCanvasView(
            context = service,
            density = density,
            onLongPressAt = { x, y -> handleInteractionLongPress(x, y) },
        )
        container.addView(
            canvasView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )

        val bannerOwner = OverlayComposeOwner()
        container.setViewTreeLifecycleOwner(bannerOwner)
        container.setViewTreeViewModelStoreOwner(bannerOwner)
        container.setViewTreeSavedStateRegistryOwner(bannerOwner)

        val bannerCompose = ComposeView(service).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                var showHint by remember { mutableStateOf(false) }
                LaunchedEffect(isInteractionMode) {
                    if (isInteractionMode) {
                        showHint = true
                        delay(3000L)
                        showHint = false
                    } else {
                        showHint = false
                    }
                }
                val dark = isSystemInDarkTheme()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 42.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedVisibility(
                        visible = showHint,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Box(
                            modifier = Modifier
                                .shadow(6.dp, RoundedCornerShape(20.dp))
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (dark) androidx.compose.ui.graphics.Color(0xD920242E)
                                    else androidx.compose.ui.graphics.Color(0xE8EEF2FA),
                                )
                                .border(
                                    1.dp,
                                    if (dark) androidx.compose.ui.graphics.Color(0x33FFFFFF)
                                    else androidx.compose.ui.graphics.Color(0x99FFFFFF),
                                    RoundedCornerShape(20.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.screen_translate_interaction_hint),
                                color = if (dark) androidx.compose.ui.graphics.Color(0xFFF2F4F8)
                                else androidx.compose.ui.graphics.Color(0xFF1C1E23),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
        container.addView(
            bannerCompose,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(service),
            BASE_RESULT_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }

        return runCatching {
            resultAttachment.attach(WindowAttachment.fromWindowManager(windowManager), container, params)
            resultContainer = container
            resultCanvasView = canvasView
            resultBannerComposeOwner = bannerOwner
            resultLayoutParams = params
            backHandler = OverlayViewBackHandler(container) {
                when {
                    showLanguagePicker -> closeLanguagePicker()
                    isInteractionMode -> applyInteractionMode(false)
                    else -> dismiss(showToast = true)
                }
            }.also { it.attach() }
            true
        }.getOrElse {
            bannerOwner.destroy()
            false
        }
    }

    private fun detachResultWindow() {
        resultBannerComposeOwner?.destroy()
        resultBannerComposeOwner = null
        runCatching { resultAttachment.detach() }
        resultContainer = null
        resultCanvasView = null
        resultLayoutParams = null
    }

    private fun attachControlBarWindow(savedXRatio: Float, savedYRatio: Float): Boolean {
        val density = service.resources.displayMetrics.density
        val (screenW, screenH) = FloatBallOcrRegions.accessibilityScreenSizePx(service)
        val barW = (52 * density).roundToInt()
        val barH = (190 * density).roundToInt()
        val margin = (10 * density).roundToInt()

        val initialX = if (savedXRatio in 0f..1f) {
            val rawX = ((screenW - barW) * savedXRatio).roundToInt()
            if (rawX + barW / 2 < screenW / 2) margin else (screenW - barW - margin).coerceAtLeast(margin)
        } else {
            (screenW - barW - margin).coerceAtLeast(margin)
        }
        val initialY = ((screenH - barH) * savedYRatio.coerceIn(0f, 1f)).roundToInt()
            .coerceIn(margin, (screenH - barH - margin).coerceAtLeast(margin))

        val useBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled
        val isDark = (service.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val blurTint = if (isDark) 0x881E222B.toInt() else 0x88EEF2FA.toInt()

        val owner = OverlayComposeOwner()
        lateinit var params: WindowManager.LayoutParams
        val composeView = ComposeView(service).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                ScreenTranslateControlBarContent(
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    isTranslating = isTranslating,
                    isResultVisible = isResultVisible,
                    isInteractionMode = isInteractionMode,
                    hasBlurBackdrop = useBlur,
                    onLanguageChipClick = {
                        resetIdleTimer()
                        openLanguagePicker()
                    },
                    onToggleVisibility = {
                        resetIdleTimer()
                        isResultVisible = !isResultVisible
                        resultContainer?.visibility = if (isResultVisible) View.VISIBLE else View.INVISIBLE
                    },
                    onRetranslate = {
                        resetIdleTimer()
                        if (!isTranslating) triggerTranslate()
                    },
                    onToggleInteractionMode = {
                        resetIdleTimer()
                        applyInteractionMode(!isInteractionMode)
                    },
                    onClose = { dismiss(showToast = true) },
                    onDragDelta = { dx, dy ->
                        params.x = (params.x + dx.roundToInt()).coerceIn(0, (screenW - barW).coerceAtLeast(0))
                        params.y = (params.y + dy.roundToInt()).coerceIn(0, (screenH - barH).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(this, params) }
                    },
                    onDragEnd = {
                        resetIdleTimer()
                        snapControlBarToEdge(
                            windowManager = windowManager,
                            view = this,
                            params = params,
                            screenWidth = screenW,
                            screenHeight = screenH,
                            barWidthPx = barW,
                            barHeightPx = barH,
                            marginPx = margin,
                        ) { rx, ry ->
                            AiTranslatePrefs.setBallPosition(service, rx, ry)
                        }
                    },
                )
            }
        }

        params = WindowManager.LayoutParams(
            barW,
            barH,
            OverlayWindowTypes.overlayWindowType(service),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }

        return runCatching {
            barAttachment.attach(WindowAttachment.fromWindowManager(windowManager), composeView, params)
            if (useBlur) {
                setupBackgroundBlur(
                    view = composeView,
                    cornerRadiusPx = 26f * density,
                    blurRadiusPx = (22f * density).roundToInt(),
                    tintColor = blurTint,
                )
            }
            controlBarView = composeView
            controlBarOwner = owner
            controlBarParams = params
            true
        }.getOrElse {
            owner.destroy()
            false
        }
    }

    private fun detachControlBar() {
        // 关闭前先摘掉模糊背景，再用 removeViewImmediate：普通 removeView 会先销毁
        // 硬件渲染器、窗口稍后才真正摘除，中间同帧的软件重绘会把 BackgroundBlurDrawable
        // 画到软件 Canvas 上直接崩溃。
        val view = controlBarView
        if (isBackgroundBlurDrawable(view?.background)) {
            view?.background = null
        }
        controlBarOwner?.destroy()
        controlBarOwner = null
        runCatching { barAttachment.detach(immediate = true) }
        controlBarView = null
        controlBarParams = null
    }

    private fun openLanguagePicker() {
        if (showLanguagePicker) return
        showLanguagePicker = true
        val owner = OverlayComposeOwner()
        val composeView = ComposeView(service).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                ScreenTranslateLanguagePickerPanel(
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    onSelectSource = { lang ->
                        sourceLanguage = lang
                        AiTranslatePrefs.setSourceLanguage(service, lang)
                        closeLanguagePicker()
                        triggerTranslate()
                    },
                    onSelectTarget = { lang ->
                        targetLanguage = lang
                        AiTranslatePrefs.setTargetLanguage(service, lang)
                        closeLanguagePicker()
                        triggerTranslate()
                    },
                    onDismiss = { closeLanguagePicker() },
                )
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(service),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        runCatching {
            pickerAttachment.attach(WindowAttachment.fromWindowManager(windowManager), composeView, params)
            languagePickerView = composeView
            languagePickerOwner = owner
        }.onFailure {
            owner.destroy()
            showLanguagePicker = false
        }
    }

    private fun closeLanguagePicker() {
        showLanguagePicker = false
        detachLanguagePicker()
    }

    private fun detachLanguagePicker() {
        languagePickerOwner?.destroy()
        languagePickerOwner = null
        runCatching { pickerAttachment.detach() }
        languagePickerView = null
    }

    private fun applyInteractionMode(enabled: Boolean) {
        if (enabled && currentBlocks.isEmpty() && screenshotBitmap == null) {
            Toast.makeText(service, service.getString(R.string.screen_translate_nothing_to_drag), Toast.LENGTH_SHORT).show()
            return
        }
        isInteractionMode = enabled
        if (enabled && !isResultVisible) {
            isResultVisible = true
            resultContainer?.visibility = View.VISIBLE
        }
        val container = resultContainer ?: return
        val params = resultLayoutParams ?: return
        params.flags = if (enabled) {
            BASE_RESULT_FLAGS
        } else {
            BASE_RESULT_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        resultCanvasView?.interactionEnabled = enabled
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun handleInteractionLongPress(x: Float, y: Float) {
        if (!isInteractionMode) return
        resetIdleTimer()
        val canvasView = resultCanvasView ?: return
        val density = service.resources.displayMetrics.density
        val hit = currentBlocks.lastOrNull { block ->
            val pad = (8 * density).roundToInt()
            x >= block.bounds.left - pad && x <= block.bounds.right + pad &&
                y >= block.bounds.top - pad && y <= block.bounds.bottom + pad
        }
        if (hit != null) {
            runCatching { canvasView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
            val clip = ClipData.newPlainText("screen_translate", hit.translatedText)
            val shadow = TranslateTextDragShadowBuilder(canvasView, hit.translatedText, density, 0xFF1E78FF.toInt())
            startDragWithFlowHub(canvasView, clip, shadow)
            return
        }
        val bmp = screenshotBitmap
        if (bmp == null || currentBlocks.isEmpty()) {
            Toast.makeText(service, service.getString(R.string.screen_translate_nothing_to_drag), Toast.LENGTH_SHORT).show()
            return
        }
        val uri = ScreenTranslateLayoutProcessor.renderCombinedShareUri(
            context = service,
            screenshot = bmp,
            blocks = currentBlocks,
            density = density,
            rtl = currentRtl,
        )
        if (uri == null) {
            Toast.makeText(service, service.getString(R.string.screen_translate_nothing_to_drag), Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { canvasView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
        val clip = ClipData.newUri(service.contentResolver, "screen_translate_image", uri)
        val imageShadow = ImagePreviewDragShadowBuilder(bmp, density)
        startDragWithFlowHub(
            canvasView,
            clip,
            imageShadow,
            View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
        )
    }

    private fun startDragWithFlowHub(
        canvasView: View,
        clip: ClipData,
        shadow: View.DragShadowBuilder,
        flags: Int = View.DRAG_FLAG_GLOBAL,
    ) {
        val source = DragFlowSource(
            onRestore = { restoreFromDragFlow() },
            onDiscard = { restoreFromDragFlow() },
        )
        currentDragSource = source
        DragFlowSession.begin(source, clip)
        val started = runCatching {
            canvasView.startDragAndDrop(clip, shadow, clip, flags)
        }.getOrDefault(false)
        if (started) {
            canvasView.post {
                if (currentDragSource === source) {
                    hideForDragFlow()
                }
            }
        } else {
            currentDragSource = null
            DragFlowSession.end(source)
        }
    }

    private fun hideForDragFlow() {
        resultContainer?.visibility = View.INVISIBLE
        controlBarView?.visibility = View.INVISIBLE
        val container = resultContainer ?: return
        val params = resultLayoutParams ?: return
        params.flags = BASE_RESULT_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun restoreFromDragFlow() {
        currentDragSource = null
        if (!active) return
        controlBarView?.visibility = View.VISIBLE
        if (isResultVisible) {
            resultContainer?.visibility = View.VISIBLE
        }
        applyInteractionMode(isInteractionMode)
    }

    private fun triggerTranslate() {
        val token = sessionToken
        translateJob?.cancel()
        isTranslating = true
        applyInteractionMode(false)

        translateJob = scope.launch {
            try {
                // 截图前隐掉自身译文层与控制条，确保画面干净
                withContext(Dispatchers.Main) {
                    resultContainer?.visibility = View.INVISIBLE
                    controlBarView?.visibility = View.INVISIBLE
                }
                delay(280L)
                val captured = takeScreenshotBitmap()
                withContext(Dispatchers.Main) {
                    controlBarView?.visibility = View.VISIBLE
                    if (isResultVisible) {
                        resultContainer?.visibility = View.VISIBLE
                    }
                }
                if (!active || token != sessionToken) {
                    captured?.recycle()
                    return@launch
                }
                if (captured == null) {
                    withContext(Dispatchers.Main) {
                        isTranslating = false
                        Toast.makeText(service, service.getString(R.string.screen_translate_capture_failed), Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val density = service.resources.displayMetrics.density
                val (screenW, _) = FloatBallOcrRegions.accessibilityScreenSizePx(service)
                val rawLines = recognizeScreenLines(captured)
                val aggregated = ScreenTranslateLayoutProcessor.aggregateLines(rawLines, density, captured)
                if (aggregated.isEmpty()) {
                    captured.recycle()
                    withContext(Dispatchers.Main) {
                        isTranslating = false
                        Toast.makeText(service, service.getString(R.string.screen_translate_no_text), Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val engine = TranslateDependencyAccess.aiTranslatorEngine(service)
                if (engine == null) {
                    captured.recycle()
                    withContext(Dispatchers.Main) {
                        isTranslating = false
                        Toast.makeText(service, service.getString(R.string.screen_translate_service_not_ready), Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val prefs = AiTranslatePrefs.ensureLoaded(service)
                val translatedList = engine.translateBatch(
                    lines = aggregated.map { it.text },
                    source = sourceLanguage,
                    target = targetLanguage,
                    preference = prefs.preference,
                ).getOrElse { err ->
                    captured.recycle()
                    withContext(Dispatchers.Main) {
                        isTranslating = false
                        Toast.makeText(service, err.message ?: service.getString(R.string.screen_translate_failed), Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                if (!active || token != sessionToken) {
                    captured.recycle()
                    return@launch
                }

                val blocks = mutableListOf<ScreenTranslateBlock>()
                for (i in aggregated.indices) {
                    val src = aggregated[i].text
                    val dst = translatedList.getOrNull(i)?.trim().orEmpty()
                    if (dst.isEmpty() || dst == src) continue
                    val bounds = Rect(aggregated[i].bounds)
                    val (bg, fg) = ScreenTranslateLayoutProcessor.sampleColors(captured, bounds, density)
                    val isNarrowIsolated = !aggregated[i].isMergedMultiLine &&
                        bounds.width() < (screenW * 0.42f) &&
                        bounds.height() <= (36 * density)
                    blocks += ScreenTranslateBlock(
                        bounds = bounds,
                        sourceText = src,
                        translatedText = dst,
                        bgColor = bg,
                        textColor = fg,
                        singleLine = isNarrowIsolated,
                    )
                }

                val effectiveTarget = AiTranslatePrompts.resolveEffectiveTarget(
                    text = aggregated.first().text,
                    source = sourceLanguage,
                    target = targetLanguage,
                )
                val rtl = android.text.TextUtils.getLayoutDirectionFromLocale(
                    Locale.forLanguageTag(effectiveTarget.bcp47),
                ) == View.LAYOUT_DIRECTION_RTL

                withContext(Dispatchers.Main) {
                    if (!active || token != sessionToken) {
                        captured.recycle()
                        return@withContext
                    }
                    screenshotBitmap?.recycle()
                    screenshotBitmap = captured
                    currentBlocks = blocks
                    currentRtl = rtl
                    isTranslating = false
                    isResultVisible = true
                    resultContainer?.visibility = View.VISIBLE
                    resultCanvasView?.updateBlocks(blocks, rtl)
                    if (blocks.isEmpty()) {
                        Toast.makeText(service, service.getString(R.string.screen_translate_no_change), Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    isTranslating = false
                    Toast.makeText(service, t.message ?: service.getString(R.string.screen_translate_screen_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * OCR 策略：优先尝试已安装的 PP-OCR 模型（:engine 进程），未安装或无结果时自动无缝回退 ML Kit v2。
     */
    private suspend fun recognizeScreenLines(bitmap: Bitmap): List<OcrRecognizedLine> {
        val inference = OcrDependencyAccess.inferenceService(service)
        val repo = OcrDependencyAccess.modelRepository(service)
        val catalog = OcrDependencyAccess.catalogProvider(service)
        if (inference != null && repo != null && catalog != null) {
            val ppOcrId = catalog.catalog.models
                .firstOrNull { it.engine == OcrEngines.PPOCR && repo.isInstalled(it.id) }
                ?.id
            if (ppOcrId != null) {
                val lines = runCatching { inference.recognizePpOcrLines(ppOcrId, bitmap) }.getOrNull()
                if (!lines.isNullOrEmpty()) return lines
            }
        }
        return runCatching { MlKitTextRecognizer.recognizeLines(bitmap) }.getOrDefault(emptyList())
    }

    private suspend fun takeScreenshotBitmap(): Bitmap? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        runCatching {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        if (cont.isCancelled) {
                            screenshot.hardwareBuffer.close()
                            return
                        }
                        try {
                            val wrapped = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            cont.resume(wrapped?.copy(Bitmap.Config.ARGB_8888, false))
                        } catch (_: Exception) {
                            cont.resume(null)
                        } finally {
                            screenshot.hardwareBuffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (!cont.isCancelled) cont.resume(null)
                    }
                },
            )
        }.onFailure {
            if (!cont.isCancelled) cont.resume(null)
        }
    }

    companion object {
        private const val IDLE_TIMEOUT_MS = 10 * 60 * 1000L
        private const val BASE_RESULT_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    }
}

private class ImagePreviewDragShadowBuilder(
    private val bitmap: Bitmap,
    private val density: Float,
) : View.DragShadowBuilder() {
    private val thumbW = (84 * density).roundToInt().coerceAtLeast(1)
    private val thumbH = ((thumbW.toFloat() / bitmap.width.coerceAtLeast(1)) * bitmap.height)
        .roundToInt()
        .coerceIn((64 * density).roundToInt(), (148 * density).roundToInt())
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(thumbW, thumbH)
        outShadowTouchPoint.set(thumbW / 2, thumbH / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val dst = RectF(0f, 0f, thumbW.toFloat(), thumbH.toFloat())
        canvas.drawBitmap(bitmap, null, dst, null)
        canvas.drawRect(dst, borderPaint)
    }
}

private class ScreenTranslateCanvasView(
    context: Context,
    private val density: Float,
    private val onLongPressAt: (x: Float, y: Float) -> Unit,
) : View(context) {

    private var blocks: List<ScreenTranslateBlock> = emptyList()
    private var rtl: Boolean = false
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val locOnScreen = IntArray(2)

    var interactionEnabled: Boolean = false

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                if (!interactionEnabled) return
                getLocationOnScreen(locOnScreen)
                onLongPressAt(e.x + locOnScreen[0], e.y + locOnScreen[1])
            }
        },
    )

    fun updateBlocks(newBlocks: List<ScreenTranslateBlock>, isRtl: Boolean) {
        blocks = newBlocks
        rtl = isRtl
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactionEnabled) return false
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (blocks.isEmpty()) return
        getLocationOnScreen(locOnScreen)
        val offsetX = locOnScreen[0].toFloat()
        val offsetY = locOnScreen[1].toFloat()
        val pad = 3f * density
        val radius = 6f * density

        for (block in blocks) {
            val left = block.bounds.left - offsetX
            val top = block.bounds.top - offsetY
            val right = block.bounds.right - offsetX
            val bottom = block.bounds.bottom - offsetY

            bgPaint.color = block.bgColor
            canvas.drawRoundRect(
                RectF(left - pad, top - pad, right + pad, bottom + pad),
                radius,
                radius,
                bgPaint,
            )

            textPaint.color = block.textColor
            val layout = ScreenTranslateLayoutProcessor.buildFittedLayout(
                text = block.translatedText,
                paint = textPaint,
                maxWidth = block.bounds.width(),
                maxHeight = block.bounds.height(),
                density = density,
                singleLineHint = block.singleLine,
                rtl = rtl,
            )
            canvas.save()
            val dy = top + ((block.bounds.height() - layout.height) / 2f).coerceAtLeast(0f)
            canvas.translate(left, dy)
            layout.draw(canvas)
            canvas.restore()
        }
    }
}

object ScreenTranslationController {
    private var manager: ScreenTranslationOverlayManager? = null

    fun toggle(service: AccessibilityService) {
        val current = manager
        if (current?.isActive == true) {
            current.dismiss(showToast = true)
            manager = null
            return
        }
        val created = ScreenTranslationOverlayManager()
        manager = created
        created.toggle()
    }

    fun dismissIfActive() {
        manager?.takeIf { it.isActive }?.dismiss(showToast = false)
        manager = null
    }

    fun handleBack(): Boolean {
        val current = manager
        if (current?.isActive == true) {
            current.dismiss(showToast = true)
            manager = null
            return true
        }
        return false
    }

    internal fun onManagerDismissed(dismissed: ScreenTranslationOverlayManager) {
        if (manager === dismissed) {
            manager = null
        }
    }

    val isActive: Boolean get() = manager?.isActive == true
}
