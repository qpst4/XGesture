package com.slideindex.app.screendraw

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ComposeView
import com.slideindex.app.R
import com.slideindex.app.imageeditor.ImageEditorSavedImageDeleteScheduler
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatBallTextPick
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.GlobalOverlayDismissHelper
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayDisplayRotationMonitor
import com.slideindex.app.overlay.OverlayPanelTheme
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenOffDismissReceiver
import com.slideindex.app.overlay.ScreenPinManager
import com.slideindex.app.overlay.dragdrop.DragFlowSession
import com.slideindex.app.overlay.dragdrop.DragFlowSource
import com.slideindex.app.overlay.screenshot.ScreenshotStorage
import com.slideindex.app.overlay.screenshot.SmartScreenshotOcr
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.roundToInt

/**
 * 「屏幕绘制」：全屏实时标注层。
 *
 * 画布是透明全屏窗口，直接盖在实时屏幕上；
 * 工具栏包含 14 项完整操作，工具配置面板通过 Compose 磨砂胶囊实时展开，
 * 包含文字变换、序号角标、马赛克、框选矩形高亮等完整功能。
 */
object ScreenDrawOverlay {

    private const val TAG = "ScreenDraw"
    private const val CAPTURE_DELAY_MS = 150L

    private data class ComposedScreenDraw(
        val bitmap: Bitmap,
        val screenRect: Rect?,
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private val canvasAttachment = com.slideindex.app.overlay.WindowAttachment("screen-draw-canvas")
    private val toolbarAttachment = com.slideindex.app.overlay.WindowAttachment("screen-draw-toolbar")
    private val ballAttachment = com.slideindex.app.overlay.WindowAttachment("screen-draw-ball")
    private var hostContext: Context? = null
    private var canvas: ScreenDrawCanvasView? = null
    private var canvasHost: FrameLayout? = null
    private var canvasParams: WindowManager.LayoutParams? = null
    private var toolbar: View? = null
    private var toolbarParams: WindowManager.LayoutParams? = null
    private var toolbarOwner: OverlayComposeOwner? = null
    private var toolbarBlurEnabled = false
    /**
     * 主题设置快照：浮窗创建时**同步**取一次（readSnapshot），首帧就用用户主题渲染，
     * 不再先按 AppSettings() 默认（静谧蓝）画一帧再切到自定义颜色 —— 那就是拉起小窗时
     * 看到的"色调一瞬间切换"。
     */
    private val themeSettingsState = mutableStateOf<com.slideindex.app.settings.AppSettings?>(null)
    private var settingsRepository: com.slideindex.app.settings.SettingsRepository? = null
    private val orientationState = mutableStateOf(ScreenDrawOrientation.HORIZONTAL)
    private val currentToolState = mutableStateOf(ScreenDrawTool.PEN)
    private val popupOptionsToolState = mutableStateOf<ScreenDrawTool?>(null)
    private val isFinishActionsShowingState = mutableStateOf(false)
    private var isOptionsPopupShowing = false
    private var optionsPopupView: View? = null
    private val optionsPopupAllowNativeBlurState = mutableStateOf(true)
    private var optionsOwner: OverlayComposeOwner? = null
    private val passthroughState = mutableStateOf(false)
    private val canUndoState = mutableStateOf(false)
    private val canRedoState = mutableStateOf(false)
    private val strokeWidthState = mutableStateOf(3f)
    private val textFontSizeState = mutableStateOf(24f)
    private val numberSizeState = mutableStateOf(48f)
    private val mosaicRadiusState = mutableStateOf(28f)
    /** 「背景」工具的毛玻璃模糊强度 0..100（0 = 关闭）。 */
    private val backgroundBlurState = mutableStateOf(0f)
    /** 「背景」工具的纯色填充色；透明 = 不填充。 */
    private val backgroundColorState = mutableStateOf(Color.TRANSPARENT)
    private val eraserRadiusState = mutableStateOf(20f)
    private val colorState = mutableStateOf(ScreenDrawCanvasView.DEFAULT_COLOR)
    /** 形状填充色：默认透明。 */
    private val shapeFillColorState = mutableStateOf(android.graphics.Color.TRANSPARENT)
    /** 小窗是否被"上滑拉出"（变高，显示更多控件）。 */
    private val optionsPanelExpandedState = mutableStateOf(false)
    private val shapeState = mutableStateOf(ScreenDrawShape.RECTANGLE)
    private val textBackgroundColorState = mutableStateOf(Color.TRANSPARENT)

    /** 当前选中文字的样式（null = 没选中）；属性面板显示的就是它。 */
    private val selectedTextState = mutableStateOf<SelectedTextStyle?>(null)
    /** 选中的形状样式：面板的"颜色/粗细"两行在选中形状时改的是这一条。 */
    private val selectedShapeState = mutableStateOf<SelectedShapeStyle?>(null)

    /** 面板是不是"因为选中了文字"才自动弹出来的：是的话，取消选中就把它收回去。 */
    private var optionsOpenedForSelection = false
    private val numberStyleState = mutableStateOf(ScreenDrawNumberStyle.SOLID_CIRCLE)
    private val eraserModeState = mutableStateOf(ScreenDrawEraserMode.STROKE)
    private var passthrough = false
    private var minimized = false
    private var ballView: View? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var ballOwner: OverlayComposeOwner? = null
    private var ballLastX: Int? = null
    private var ballLastY: Int? = null
    private var textEditor: LinearLayout? = null
    private var textInput: EditText? = null
    private var textCallback: ((String) -> Unit)? = null

    private var density = 1f
    /** App 的「界面缩放」系数（1f = 100%）。Compose 内容按它缩放，窗口尺寸也要跟着乘。 */
    private var uiScale = 1f
    private var screenWidth = 1
    private var screenHeight = 1
    private var saving = false
    private var overlaysSuppressed = false

    private var rotationMonitor: OverlayDisplayRotationMonitor? = null
    private var screenOffReceiver: ScreenOffDismissReceiver? = null

    val isShowing: Boolean get() = canvas != null

    /** 绘制开/关回调（供录制 dock 等外部悬浮 UI 避让，不用轮询）。 */
    var onShowingChanged: ((Boolean) -> Unit)? = null

    fun toggle(context: Context): Boolean {
        if (isShowing) {
            dismiss()
            return true
        }
        val shown = show(context)
        if (shown) onShowingChanged?.invoke(true)
        return shown
    }

    fun show(context: Context): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context) }
            return true
        }
        if (isShowing) return true

        val service = SlideIndexAccessibilityService.accessibilityInstance()
        if (service == null) {
            toast(context, R.string.screen_draw_accessibility_required)
            return false
        }
        val host = SlideIndexAccessibilityService.overlayHostContext() ?: context.applicationContext
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm == null) return false

        val metrics = OverlayScreenMetrics.sizePx(host)
        val overlayDeps = runCatching {
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(context)
        }.getOrNull()
        val repo = overlayDeps?.settingsRepository
        settingsRepository = repo
        val snapshot = runCatching { repo?.readSnapshot() }.getOrNull()
        themeSettingsState.value = snapshot
        uiScale = snapshot?.uiDensityScale?.takeIf { it > 0f } ?: 1f
        screenWidth = metrics.first.coerceAtLeast(1)
        screenHeight = metrics.second.coerceAtLeast(1)
        density = host.resources.displayMetrics.density
        hostContext = host
        windowManager = wm
        saving = false
        passthrough = false
        passthroughState.value = false
        canUndoState.value = false
        canRedoState.value = false
        minimized = false
        val initialOrientation = ScreenDrawPrefs.resolveInitialOrientation(host)
        orientationState.value = initialOrientation
        currentToolState.value = ScreenDrawPrefs.resolveInitialTool(host)
        popupOptionsToolState.value = null
        isOptionsPopupShowing = false
        strokeWidthState.value = 3f
        textFontSizeState.value = 24f
        numberSizeState.value = 48f
        mosaicRadiusState.value = 28f
        backgroundBlurState.value = 0f
        backgroundColorState.value = Color.TRANSPARENT
        eraserRadiusState.value = 20f
        colorState.value = rememberColorFor(host, currentToolState.value)
            ?: ScreenDrawCanvasView.DEFAULT_COLOR
        shapeState.value = ScreenDrawPrefs.resolveInitialShape(host)
        textBackgroundColorState.value = ScreenDrawPrefs.readTextBackgroundColor(host)
        shapeFillColorState.value = ScreenDrawPrefs.readShapeFillColor(host)
        selectedTextState.value = null
        selectedShapeState.value = null
        optionsOpenedForSelection = false
        numberStyleState.value = ScreenDrawNumberStyle.SOLID_CIRCLE
        eraserModeState.value = ScreenDrawEraserMode.STROKE

        val drawCanvas = ScreenDrawCanvasView(host) { dismiss() }
        drawCanvas.tool = currentToolState.value
        // 记忆色只进面板不画布会让"第一笔仍是默认红"，这里必须同步给画布。
        drawCanvas.color = colorState.value
        drawCanvas.shape = shapeState.value
        drawCanvas.shapeFillColor = shapeFillColorState.value
        drawCanvas.textBackgroundColor = textBackgroundColorState.value
        // 选中/取消选中、以及面板改值时同步面板显示；选中一条文字就顺手把面板打开，不然用户不知道能改。
        drawCanvas.onSelectedTextChanged = { style ->
            selectedTextState.value = style
            if (style != null) {
                if (!isOptionsPopupShowing) {
                    optionsOpenedForSelection = true
                    showOptionsPopup(ScreenDrawTool.TEXT)
                }
            } else if (optionsOpenedForSelection) {
                // 取消选中（或把选中文字删掉）→ 自动弹出的面板跟着收起，不留一张空面板。
                optionsOpenedForSelection = false
                hideOptionsPopup()
            }
        }
        // 选中一个已画好的形状：面板里的颜色/粗细就要改它，顺手把面板打开。
        drawCanvas.onSelectedShapeChanged = { style ->
            selectedShapeState.value = style
            if (style != null) {
                if (!isOptionsPopupShowing) {
                    optionsOpenedForSelection = true
                    showOptionsPopup(ScreenDrawTool.SHAPE)
                }
            } else if (optionsOpenedForSelection &&
                popupOptionsToolState.value == ScreenDrawTool.SHAPE
            ) {
                optionsOpenedForSelection = false
                hideOptionsPopup()
            }
        }
        drawCanvas.onTouchDown = {
            hideOptionsPopup()
        }
        val canvasHost = FrameLayout(host).apply {
            addView(
                drawCanvas,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        // 独立的配置面板卡片（挂在全屏透明 canvasHost 内，横排 316×148dp，竖排 148×316dp，默认 GONE，决不自动打开）
        val optionsOwner = OverlayComposeOwner()
        OverlayCompose.bindOwners(canvasHost, optionsOwner)
        val optionsView = OverlayCompose.createComposeView(host, optionsOwner).apply {
            visibility = View.GONE
            setContent {
                val initialThemeSettings = themeSettingsState.value
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    settingsRepository?.settings?.collect { updated ->
                        themeSettingsState.value = updated
                    }
                }
                OverlayAwareModuleTheme(settings = initialThemeSettings ?: com.slideindex.app.settings.AppSettings()) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalScreenDrawAllowNativeBlur provides optionsPopupAllowNativeBlurState.value,
                    ) {
                    if (isFinishActionsShowingState.value) {
                        ScreenDrawFinishActionsCard(
                            orientation = orientationState.value,
                            onAction = { action ->
                                handleFinishAction(action)
                            },
                        )
                    } else {
                        ScreenDrawOptionsPanelCompose(
                            orientation = orientationState.value,
                            activeTool = popupOptionsToolState.value,
                            shape = shapeState.value,
                            color = colorState.value,
                            widthDp = strokeWidthState.value,
                            textFontSizeSp = textFontSizeState.value,
                            textBackgroundColor = textBackgroundColorState.value,
                            selectedText = selectedTextState.value,
                            selectedShape = selectedShapeState.value,
                            panelExpanded = optionsPanelExpandedState.value,
                            onPanelExpandedChange = { expanded ->
                                if (optionsPanelExpandedState.value != expanded) {
                                    optionsPanelExpandedState.value = expanded
                                    // 高度变了要重算窗口尺寸与位置（否则内容会被裁掉）。
                                    popupOptionsToolState.value?.let { showOptionsPopup(it) }
                                }
                            },
                            shapeFillColor = selectedShapeState.value?.fillColor
                                ?: shapeFillColorState.value,
                            onShapeFill = {
                                shapeFillColorState.value = it
                                canvas?.shapeFillColor = it
                                hostContext?.let { ctx -> ScreenDrawPrefs.writeShapeFillColor(ctx, it) }
                                // 选中了某个形状 → 直接改它的填充色。
                                canvas?.applyStyleToSelection(fillColor = it)
                            },
                            numberStyle = numberStyleState.value,
                            numberSizeDp = numberSizeState.value,
                            mosaicRadiusDp = mosaicRadiusState.value,
                            backgroundBlurStrength = backgroundBlurState.value,
                            backgroundColor = backgroundColorState.value,
                            eraserMode = eraserModeState.value,
                            eraserRadiusDp = eraserRadiusState.value,
                            onShape = {
                                shapeState.value = it
                                canvas?.shape = it
                                // 选中了某个形状 → 形状选择器改的是那一个形状的类型。
                                canvas?.applyStyleToSelection(shape = it)
                                // 「记忆」与默认形状设置都要读到最后一次实际用的形状。
                                hostContext?.let { ctx -> ScreenDrawPrefs.writeLastShape(ctx, it) }
                            },
                            onColor = {
                                colorState.value = it
                                canvas?.color = it
                                canvas?.applyStyleToSelection(color = it)
                                // 记忆：按当前工具分别落盘（文字/形状/画笔互不覆盖）。
                                hostContext?.let { ctx ->
                                    when (popupOptionsToolState.value ?: currentToolState.value) {
                                        ScreenDrawTool.TEXT ->
                                            ScreenDrawPrefs.writeTextColor(ctx, it)
                                        ScreenDrawTool.SHAPE ->
                                            ScreenDrawPrefs.writeShapeColor(ctx, it)
                                        else -> Unit
                                    }
                                }
                            },
                            onWidth = {
                                strokeWidthState.value = it
                                canvas?.widthPx = it * density
                                // 统一走"选中项写入"入口：改完会把最新快照推回面板。
                                canvas?.applyStyleToSelection(widthPx = it * density)
                            },
                            onTextFontSize = {
                                textFontSizeState.value = it
                                canvas?.textFontSizeSp = it
                            },
                            onTextBackground = {
                                textBackgroundColorState.value = it
                                canvas?.textBackgroundColor = it
                                // 面板里改过的底色记下来，下次打开绘制直接沿用。
                                hostContext?.let { ctx -> ScreenDrawPrefs.writeTextBackgroundColor(ctx, it) }
                            },
                            onNumberStyle = {
                                numberStyleState.value = it
                                canvas?.numberStyle = it
                            },
                            onNumberSize = {
                                numberSizeState.value = it
                                canvas?.numberSizePx = it * density
                            },
                            onMosaicRadius = {
                                mosaicRadiusState.value = it
                                canvas?.mosaicRadiusPx = it * density
                            },
                            onBackgroundBlur = {
                                backgroundBlurState.value = it
                                // 画布内部再按 0..100 收敛；这里整型化是为了让同值拖动不重建模糊图。
                                canvas?.backgroundBlurStrength = it.roundToInt()
                            },
                            onBackgroundColor = {
                                backgroundColorState.value = it
                                canvas?.backgroundFillColor = it
                            },
                            onEraserMode = {
                                eraserModeState.value = it
                                canvas?.eraserMode = it
                            },
                            onEraserRadius = {
                                eraserRadiusState.value = it
                                canvas?.eraserRadiusPx = it * density
                            },
                        )
                    }
                    }
                }
            }
        }
        canvasHost.addView(
            optionsView,
            FrameLayout.LayoutParams(dp(316f), dp(148f)),
        )
        this.optionsPopupView = optionsView
        this.optionsOwner = optionsOwner

        val editor = buildTextEditor(host)
        canvasHost.addView(
            editor,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
                topMargin = (screenHeight * 0.22f).roundToInt()
                leftMargin = dp(28f)
                rightMargin = dp(28f)
            },
        )
        val canvasLayout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        if (!canvasAttachment.attach(
                com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
                canvasHost,
                canvasLayout,
            )
        ) {
            Log.e(TAG, "add canvas failed")
            return false
        }
        this.canvasHost = canvasHost
        canvas = drawCanvas
        canvasParams = canvasLayout
        textEditor = editor
        drawCanvas.requestFocus()

        drawCanvas.onContentChanged = {
            canUndoState.value = drawCanvas.canUndo
            canRedoState.value = drawCanvas.canRedo
        }
        drawCanvas.onRequestTextInput = { x, y, initial, onDone ->
            showTextEditor(x, y, initial, onDone)
        }
        drawCanvas.onRequestDragAndDrop = { cropRect ->
            startDragAndDropShare(cropRect)
        }

        // 底图必须"先收浮层、等一帧再截"：从快速启动器进绘制时面板还没退场，
        // 直接截会把面板烘进底图，之后长按拖出的整屏图就带着它（用户实测踩过）。
        // 抓底图期间绘制工具栏必须先保持不可见且不可触摸：整屏截图会把自家无障碍浮层一起拍进去，
        // 工具栏烘进 backgroundSnapshot 后，长按拖拽合成（startDragAndDropShare）就会把它带上。
        suppressOtherOverlays()
        android.view.Choreographer.getInstance().postFrameCallback {
            mainHandler.postDelayed({
                val accepted = SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                    if (canvas !== drawCanvas) return@captureDisplayBitmap
                    if (outcome is ScreenshotCaptureOutcome.Success) {
                        drawCanvas.backgroundSnapshot = outcome.bitmap
                    }
                    revealToolbarAfterBaseCapture(drawCanvas)
                }
                if (!accepted) revealToolbarAfterBaseCapture(drawCanvas)
            }, 200L)
        }

        // 独立的主工具栏窗口（尺寸永久固定，零抖动，零重排）
        val toolbarOwner = OverlayComposeOwner()
        val drawToolbar = OverlayCompose.createComposeView(host, toolbarOwner).apply {
            setContent {
                val initialThemeSettings = themeSettingsState.value
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    settingsRepository?.settings?.collect { updated ->
                        themeSettingsState.value = updated
                    }
                }
                OverlayAwareModuleTheme(settings = initialThemeSettings ?: com.slideindex.app.settings.AppSettings()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxSize()
                            .padding(SHADOW_MARGIN_DP.dp),
                    ) {
                    ScreenDrawMainToolbarCompose(
                        orientation = orientationState.value,
                        passthrough = passthroughState.value,
                        canUndo = canUndoState.value,
                        canRedo = canRedoState.value,
                        currentTool = currentToolState.value,
                        shape = shapeState.value,
                        isFinishActionsShowing = isFinishActionsShowingState.value,
                        onToolClick = { target ->
                            handleToolClick(target)
                        },
                        onUndo = { canvas?.undo() },
                        onRedo = { canvas?.redo() },
                        onClear = {
                            canvas?.clear()
                            // 背景调整属于"这一张画"：清空时一起还原，浮窗上的两个值也要归零。
                            canvas?.resetBackground()
                            backgroundBlurState.value = 0f
                            backgroundColorState.value = Color.TRANSPARENT
                        },
                        onTogglePassthrough = { setPassthrough(!passthrough) },
                        onToggleOrientation = { toggleOrientation() },
                        onMinimize = { minimizeDraw() },
                        onFinish = { toggleFinishActions() },
                        onExit = { dismiss() },
                        onBlurEnabled = { setToolbarBlur(it) },
                        onMoveBy = { dx, dy -> moveToolbarBy(dx, dy) },
                        onMoveFinished = {},
                    )
                    }
                }
            }
        }

        val (tbWidth, tbHeight) = toolbarSizePx(initialOrientation)
        val (initialX, initialY) = initialToolbarPosition(initialOrientation, tbWidth, tbHeight)
        val toolbarLayout = WindowManager.LayoutParams(
            tbWidth,
            tbHeight,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        drawToolbar.alpha = 0f
        if (!toolbarAttachment.attach(
                com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
                drawToolbar,
                toolbarLayout,
            )
        ) {
            Log.e(TAG, "add toolbar failed")
            canvasAttachment.detach()
            canvas = null
            canvasParams = null
            return false
        }
        toolbar = drawToolbar
        toolbarParams = toolbarLayout
        this.toolbarOwner = toolbarOwner
        setToolbarBlur(toolbarBlurEnabled)
        // 淡入与恢复触摸都等底图抓完（见 revealToolbarAfterBaseCapture），避免工具栏被截进底图。

        screenOffReceiver = ScreenOffDismissReceiver { dismiss() }.also { it.register(host) }
        rotationMonitor = OverlayDisplayRotationMonitor(host) { dismiss() }.also { it.start() }

        suppressOtherOverlays()

        Log.i(TAG, "shown")
        return true
    }

    /**
     * 取某个工具记忆的颜色；文字/形状各自有记忆，其它工具返回 null。
     *
     * 其它工具没有独立记忆：切换过去时保持当前颜色不变（旧版本切工具本来就不清色），
     * 打开绘制时由调用方回落到默认色。
     */
    private fun rememberColorFor(ctx: android.content.Context, tool: ScreenDrawTool): Int? =
        when (tool) {
            ScreenDrawTool.TEXT -> ScreenDrawPrefs.readTextColor(ctx)
            ScreenDrawTool.SHAPE -> ScreenDrawPrefs.readShapeColor(ctx)
            else -> null
        }

    private fun handleToolClick(target: ScreenDrawTool) {
        val current = currentToolState.value
        val canvasView = canvas ?: return
        canvasView.tool = target
        currentToolState.value = target
        // 文字/形状切过去套用上次用过的颜色；其它工具保持当前颜色（没有独立记忆）。
        hostContext?.let { ctx ->
            rememberColorFor(ctx, target)?.let { remembered ->
                colorState.value = remembered
                canvasView.color = remembered
            }
        }
        // 「记忆」选项要读到"上次实际用过的工具"，所以每次切换都落盘。
        hostContext?.let { ScreenDrawPrefs.writeLastTool(it, target) }

        if (isFinishActionsShowingState.value) {
            hideOptionsPopup()
        }

        if (target == ScreenDrawTool.BOX_SELECT) {
            hideOptionsPopup()
            return
        }

        if (current == target) {
            if (isOptionsPopupShowing && !isFinishActionsShowingState.value) {
                hideOptionsPopup()
            } else {
                showOptionsPopup(target)
            }
        } else {
            if (isOptionsPopupShowing && !isFinishActionsShowingState.value) {
                showOptionsPopup(target)
            } else {
                hideOptionsPopup()
            }
        }
    }

    private fun showOptionsPopup(tool: ScreenDrawTool) {
        if (popupOptionsToolState.value != tool) optionsPanelExpandedState.value = false
        val popup = optionsPopupView ?: return
        val tbParams = toolbarParams ?: return
        val isVertical = orientationState.value == ScreenDrawOrientation.VERTICAL
        val tbWidth = tbParams.width
        val tbHeight = tbParams.height
        val panelWidth = if (isVertical) scaledDp(148f) else scaledDp(316f)
        val panelHeight = dp(
            getOptionsPanelHeightDp(
                orientation = orientationState.value,
                tool = tool,
                isFinishActions = false,
                hasSelectedText = selectedTextState.value != null,
                expanded = optionsPanelExpandedState.value,
            ),
        )
        val gap = dp(8f)

        val lp = popup.layoutParams as? FrameLayout.LayoutParams
        if (lp != null && (lp.width != panelWidth || lp.height != panelHeight)) {
            lp.width = panelWidth
            lp.height = panelHeight
            popup.layoutParams = lp
        }

        val targetX: Float
        val targetY: Float

        if (isVertical) {
            // 竖排模式：工具栏高 316dp，宽 96dp。面板在左方或右方，高度 316dp，与工具栏齐高
            val tbCenterX = tbParams.x + tbWidth / 2f
            val rawX = if (tbCenterX > screenWidth / 2f) {
                (tbParams.x - panelWidth - gap).toFloat()
            } else {
                (tbParams.x + tbWidth + gap).toFloat()
            }
            targetX = rawX.coerceIn(dp(10f).toFloat(), (screenWidth - panelWidth - dp(10f)).toFloat())
            val rawY = tbParams.y + (tbHeight - panelHeight) / 2f
            targetY = rawY.coerceIn(dp(16f).toFloat(), (screenHeight - panelHeight - dp(16f)).toFloat())
        } else {
            // 横排模式：工具栏宽 316dp，高 80dp。面板在上方或下方，高度根据工具内容自适应
            val tbCenterY = tbParams.y + tbHeight / 2f
            if (tbCenterY > screenHeight * 0.45f) {
                // 工具栏在下半部，面板在上方，面板底部紧贴工具栏上方（相距 8dp）
                targetY = (tbParams.y - panelHeight - gap).toFloat()
            } else {
                // 工具栏在上半部，面板在下方，面板顶部紧贴工具栏下方（相距 8dp）
                targetY = (tbParams.y + tbHeight + gap).toFloat()
            }
            // 水平居中对齐工具栏，限制在安全屏幕内
            val rawX = tbParams.x + (tbWidth - panelWidth) / 2f
            targetX = rawX.coerceIn(dp(12f).toFloat(), (screenWidth - panelWidth - dp(12f)).toFloat())
        }

        isFinishActionsShowingState.value = false
        popupOptionsToolState.value = tool
        optionsPopupAllowNativeBlurState.value = true
        if (!isOptionsPopupShowing) {
            popup.translationX = targetX
            popup.translationY = targetY
            popup.alpha = 0f
            popup.visibility = View.VISIBLE
            popup.animate().alpha(1f).setDuration(140L).start()
            isOptionsPopupShowing = true
        } else {
            popup.animate().translationX(targetX).translationY(targetY).alpha(1f).setDuration(140L).start()
        }
    }

    private fun showFinishActionsPopup() {
        val popup = optionsPopupView ?: return
        val tbParams = toolbarParams ?: return
        val isVertical = orientationState.value == ScreenDrawOrientation.VERTICAL
        val tbWidth = tbParams.width
        val tbHeight = tbParams.height
        val panelWidth = if (isVertical) scaledDp(52f) else scaledDp(264f)
        val panelHeight = if (isVertical) dp(264f) else dp(52f)
        val gap = dp(8f)

        val lp = popup.layoutParams as? FrameLayout.LayoutParams
        if (lp != null && (lp.width != panelWidth || lp.height != panelHeight)) {
            lp.width = panelWidth
            lp.height = panelHeight
            popup.layoutParams = lp
        }

        val targetX: Float
        val targetY: Float

        if (isVertical) {
            val tbCenterX = tbParams.x + tbWidth / 2f
            val rawX = if (tbCenterX > screenWidth / 2f) {
                (tbParams.x - panelWidth - gap).toFloat()
            } else {
                (tbParams.x + tbWidth + gap).toFloat()
            }
            targetX = rawX.coerceIn(dp(10f).toFloat(), (screenWidth - panelWidth - dp(10f)).toFloat())
            val rawY = tbParams.y + (tbHeight - panelHeight) / 2f
            targetY = rawY.coerceIn(dp(16f).toFloat(), (screenHeight - panelHeight - dp(16f)).toFloat())
        } else {
            val tbCenterY = tbParams.y + tbHeight / 2f
            if (tbCenterY > screenHeight * 0.45f) {
                targetY = (tbParams.y - panelHeight - gap).toFloat()
            } else {
                targetY = (tbParams.y + tbHeight + gap).toFloat()
            }
            val rawX = tbParams.x + (tbWidth - panelWidth) / 2f
            targetX = rawX.coerceIn(dp(12f).toFloat(), (screenWidth - panelWidth - dp(12f)).toFloat())
        }

        popup.translationX = targetX
        popup.translationY = targetY
        popupOptionsToolState.value = null
        isFinishActionsShowingState.value = true
        optionsPopupAllowNativeBlurState.value = true
        if (!isOptionsPopupShowing) {
            popup.alpha = 0f
            popup.visibility = View.VISIBLE
            popup.animate().alpha(1f).setDuration(140L).start()
            isOptionsPopupShowing = true
        }
    }

    private fun toggleFinishActions() {
        if (isFinishActionsShowingState.value && isOptionsPopupShowing) {
            hideOptionsPopup()
        } else {
            showFinishActionsPopup()
        }
    }

    private fun hideOptionsPopup() {
        val popup = optionsPopupView ?: return
        isFinishActionsShowingState.value = false
        if (!isOptionsPopupShowing) return
        isOptionsPopupShowing = false
        // 退场动画开始时立刻撤掉原生模糊层，仅留半透明底色随 popup.alpha 同步淡出。
        optionsPopupAllowNativeBlurState.value = false
        popup.animate().alpha(0f).setDuration(120L).withEndAction {
            popup.visibility = View.GONE
            popupOptionsToolState.value = null
        }.start()
    }

    private fun toggleOrientation() {
        hideOptionsPopup()
        val isVertical = orientationState.value == ScreenDrawOrientation.VERTICAL
        val nextOrientation = if (isVertical) ScreenDrawOrientation.HORIZONTAL else ScreenDrawOrientation.VERTICAL
        orientationState.value = nextOrientation
        hostContext?.let { ScreenDrawPrefs.writeLastOrientation(it, nextOrientation) }

        val view = toolbar ?: return
        val params = toolbarParams ?: return
        val wm = windowManager ?: return

        val (width, height) = toolbarSizePx(nextOrientation)
        val (x, y) = initialToolbarPosition(nextOrientation, width, height)
        params.width = width
        params.height = height
        params.x = x
        params.y = y
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun toolbarSizePx(orientation: ScreenDrawOrientation): Pair<Int, Int> {
        // 窗口比胶囊大一圈：GlassCapsule 的阴影画在内容外，窗口正好等于内容时
        // 底部阴影会被窗口边缘裁掉，底部两角露成直角（反馈）。
        val margin = SHADOW_MARGIN_DP * 2f
        return if (orientation == ScreenDrawOrientation.VERTICAL) {
            scaledDp(86f + margin) to scaledDp(316f + margin)
        } else {
            scaledDp(316f + margin) to scaledDp(86f + margin)
        }
    }

    /** 窗口尺寸要用「界面缩放后」的 dp：Compose 内容跟 uiScale 走，窗口不跟就会靠左留白。 */
    private fun scaledDp(value: Float): Int = dp(value * uiScale)

    private fun initialToolbarPosition(
        orientation: ScreenDrawOrientation,
        width: Int,
        height: Int,
    ): Pair<Int, Int> = if (orientation == ScreenDrawOrientation.VERTICAL) {
        (screenWidth - width - dp(16f)).coerceAtLeast(0) to
            ((screenHeight - height) / 2).coerceAtLeast(0)
    } else {
        ((screenWidth - width) / 2).coerceAtLeast(0) to
            (screenHeight - height - dp(28f)).coerceAtLeast(0)
    }

    private fun moveToolbarBy(dx: Float, dy: Float) {
        val view = toolbar ?: return
        val params = toolbarParams ?: return
        val wm = windowManager ?: return
        val width = params.width
        val height = params.height
        params.x = (params.x + dx.roundToInt()).coerceIn(0, (screenWidth - width).coerceAtLeast(0))
        params.y = (params.y + dy.roundToInt()).coerceIn(0, (screenHeight - height).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
        hideOptionsPopup()
    }

    private fun setToolbarBlur(enabled: Boolean) {
        toolbarBlurEnabled = enabled
    }

    /**
     * 「操作屏幕」：把触摸**和焦点**一起还给下面的 App。
     *
     * 只加 [WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE] 不够：画布窗默认是可聚焦窗口
     * （要收返回键、要让文字工具的输入法挂上来，见 `show()` 里的 `requestFocus()`）。
     * 只关掉触摸时窗口焦点仍在本窗 —— 下面的 App 收得到点击，却不是焦点窗口，
     * 输入法不会挂到它上面，于是"点得到输入框、弹不出键盘"。
     *
     * `minimizeDraw()` 那条路径之所以没这问题，就是因为它同时加了 `FLAG_NOT_FOCUSABLE`；
     * 这里补齐同一个位，穿透态才真正等同"把屏幕交给下面的 App"。
     *
     * 代价（有意为之）：穿透态下画布收不到返回键，返回交给下面的 App —— 「操作屏幕」本来就是这个语义；
     * 退出绘制仍可用工具栏的 ×。
     */
    private fun setPassthrough(enabled: Boolean) {
        val view = canvasHost ?: return
        val params = canvasParams ?: return
        val wm = windowManager ?: return
        passthrough = enabled
        passthroughState.value = enabled
        params.flags = if (enabled) {
            params.flags or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            params.flags and
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        }
        runCatching { wm.updateViewLayout(view, params) }
        // 窗口焦点由系统在 flags 变更后重算；视图侧也同步清/要一次，避免残留只对 view 有效的焦点。
        if (enabled) {
            canvas?.clearFocus()
        } else {
            canvas?.requestFocus()
        }
    }

    private fun minimizeDraw() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { minimizeDraw() }
            return
        }
        if (minimized) return
        minimized = true
        Log.i(TAG, "minimizeDraw: minimizing screen draw")
        hideOptionsPopup()
        val cView = canvasHost
        val cParams = canvasParams
        val wm = windowManager ?: return
        if (cView != null && cParams != null) {
            cView.visibility = View.GONE
            cParams.flags = cParams.flags or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { wm.updateViewLayout(cView, cParams) }
                .onFailure { Log.e(TAG, "minimizeDraw: cView updateViewLayout failed", it) }
        }
        val tView = toolbar
        val tParams = toolbarParams
        if (tView != null && tParams != null) {
            tView.visibility = View.GONE
            tParams.flags = tParams.flags or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { wm.updateViewLayout(tView, tParams) }
                .onFailure { Log.e(TAG, "minimizeDraw: tView updateViewLayout failed", it) }
        }

        val host = hostContext ?: return
        val size = dp(48f)

        val owner = OverlayComposeOwner()
        val ballComposeView = OverlayCompose.createComposeView(host, owner).apply {
            setContent {
                val initialThemeSettings = themeSettingsState.value
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    settingsRepository?.settings?.collect { updated ->
                        themeSettingsState.value = updated
                    }
                }
                OverlayAwareModuleTheme(settings = initialThemeSettings ?: com.slideindex.app.settings.AppSettings()) {
                    ScreenDrawMinimizedBallCompose(
                        currentTool = currentToolState.value,
                        shape = shapeState.value,
                        color = colorState.value,
                        onClick = {
                            Log.i(TAG, "ball Compose onClick triggered")
                            restoreDraw()
                        },
                    )
                }
            }
        }

        val ballContainer = object : FrameLayout(host) {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startWindowX = 0
            private var startWindowY = 0
            private var isDragging = false
            private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop

            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                val p = ballParams ?: return super.dispatchTouchEvent(ev)
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downRawX = ev.rawX
                        downRawY = ev.rawY
                        startWindowX = p.x
                        startWindowY = p.y
                        isDragging = false
                        super.dispatchTouchEvent(ev)
                        return true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = ev.rawX - downRawX
                        val dy = ev.rawY - downRawY
                        if (!isDragging && (dx * dx + dy * dy > slop * slop)) {
                            isDragging = true
                            val cancel = android.view.MotionEvent.obtain(ev).apply {
                                action = android.view.MotionEvent.ACTION_CANCEL
                            }
                            super.dispatchTouchEvent(cancel)
                            cancel.recycle()
                        }
                        if (isDragging) {
                            p.x = (startWindowX + dx.roundToInt())
                                .coerceIn(0, (screenWidth - size).coerceAtLeast(0))
                            p.y = (startWindowY + dy.roundToInt())
                                .coerceIn(0, (screenHeight - size).coerceAtLeast(0))
                            ballLastX = p.x
                            ballLastY = p.y
                            runCatching { wm.updateViewLayout(this, p) }
                            return true
                        }
                        return super.dispatchTouchEvent(ev)
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        if (isDragging) {
                            isDragging = false
                            return true
                        }
                        return super.dispatchTouchEvent(ev)
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        isDragging = false
                        return super.dispatchTouchEvent(ev)
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            OverlayCompose.bindOwners(this, owner)
            addView(
                ballComposeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        val defaultX = (screenWidth - size - dp(12f)).coerceAtLeast(0)
        val defaultY = ((screenHeight - size) / 2).coerceAtLeast(0)
        val targetX = (ballLastX ?: defaultX).coerceIn(0, (screenWidth - size).coerceAtLeast(0))
        val targetY = (ballLastY ?: defaultY).coerceIn(0, (screenHeight - size).coerceAtLeast(0))

        val params = WindowManager.LayoutParams(
            size,
            size,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }

        val ballAttached = ballAttachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            ballContainer,
            params,
        )
        if (ballAttached) {
            Log.i(TAG, "minimizeDraw: ballContainer added at ($targetX, $targetY)")
        } else {
            Log.e(TAG, "minimizeDraw: ball attach failed")
        }
        ballView = ballContainer
        ballParams = params
        ballOwner = owner
    }

    private fun restoreDraw() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreDraw() }
            return
        }
        if (!minimized) return
        minimized = false
        Log.i(TAG, "restoreDraw: restoring screen draw full canvas and toolbar")
        val view = ballView
        val owner = ballOwner
        val compose = (view as? FrameLayout)?.getChildAt(0) as? ComposeView ?: view as? ComposeView
        view?.let { v ->
            ballAttachment.detach()
            OverlayCompose.clearViewTreeOwners(v)
        }
        OverlayCompose.teardownOverlayCompose(compose, owner)
        ballView = null
        ballParams = null
        ballOwner = null
        val cView = canvasHost
        val cParams = canvasParams
        val wm = windowManager
        if (cView != null && cParams != null && wm != null) {
            cView.visibility = View.VISIBLE
            // 穿透态恢复时**不要**清 NOT_FOCUSABLE：否则焦点又被画布抢回去，下面 App 的键盘再次弹不出来。
            if (!passthrough) {
                cParams.flags = cParams.flags and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            }
            runCatching { wm.updateViewLayout(cView, cParams) }
                .onFailure { Log.e(TAG, "restoreDraw: cView updateViewLayout failed", it) }
        }
        val tView = toolbar
        val tParams = toolbarParams
        if (tView != null && tParams != null && wm != null) {
            // 尺寸**必须**从 toolbarSizePx() 取：它含「胶囊 + 40dp 阴影外扩」和 uiScale 两项。
            // 这里曾手写 dp(316f)/dp(86f)，于是「缩小成球再展开」后窗口比内容小 40dp：
            // 第二行被压成 0 高（只剩第一行），第一行也被夹窄，等于把 5878fa124 的阴影修复回退了。
            val (tbWidth, tbHeight) = toolbarSizePx(orientationState.value)
            tParams.width = tbWidth
            tParams.height = tbHeight
            tView.visibility = View.VISIBLE
            tParams.flags = tParams.flags and
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            runCatching { wm.updateViewLayout(tView, tParams) }
                .onFailure { Log.e(TAG, "restoreDraw: tView updateViewLayout failed", it) }
        }
    }

    private fun buildTextEditor(context: Context): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(14f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * density
                setColor(0xEE20232A.toInt()) // 深色半透明磨砂质感
                setStroke((1f * density).roundToInt(), 0x33FFFFFF)
            }
            com.slideindex.app.overlay.OverlayShadowState.bindElevation(this, 16f * density)
            visibility = View.GONE
            isClickable = true
        }

        val input = EditText(context).apply {
            hint = context.getString(R.string.screen_draw_overlay_text_hint)
            setSingleLine(false)
            maxLines = 4
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0x77FFFFFF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * density
                setColor(0x33000000)
                setStroke((1f * density).roundToInt(), 0x22FFFFFF)
            }
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    confirmText()
                    true
                } else {
                    false
                }
            }
        }
        container.addView(
            input,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(12f)
            }
            layoutParams = lp
        }

        val cancel = TextView(context).apply {
            text = context.getString(android.R.string.cancel)
            textSize = 14f
            setTextColor(0xCCFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setColor(0x22FFFFFF)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { hideTextEditor() }
        }

        val confirm = TextView(context).apply {
            text = context.getString(android.R.string.ok)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setColor(0xFF3897F0.toInt())
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { confirmText() }
        }

        row.addView(cancel)
        row.addView(
            confirm,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                leftMargin = dp(10f)
            },
        )
        container.addView(row)
        textInput = input
        return container
    }

    private fun showTextEditor(x: Float, y: Float, initial: String = "", onDone: (String) -> Unit) {
        textCallback = onDone
        val editor = textEditor ?: return
        textInput?.setText(initial)
        if (initial.isNotEmpty()) {
            textInput?.setSelection(initial.length)
        }
        // 隐藏工具栏，避让软键盘
        toolbar?.visibility = View.GONE
        editor.visibility = View.VISIBLE
        textInput?.requestFocus()
        val input = textInput ?: return
        val imm = hostContext?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        input.post { runCatching { imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) } }
    }

    private fun hideTextEditor() {
        textEditor?.visibility = View.GONE
        // 恢复工具栏悬浮窗
        toolbar?.visibility = View.VISIBLE
        val input = textInput
        val imm = hostContext?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        if (input != null) {
            runCatching { imm?.hideSoftInputFromWindow(input.windowToken, 0) }
        }
        canvas?.requestFocus()
    }

    private fun confirmText() {
        val text = textInput?.text?.toString().orEmpty()
        textCallback?.invoke(text)
        textCallback = null
        hideTextEditor()
    }

    private fun handleFinishAction(action: ScreenDrawFinishAction) {
        if (saving) return
        val drawCanvas = canvas ?: return
        val host = hostContext ?: return

        saving = true
        hideTextEditor()
        hideOptionsPopup()
        toolbar?.visibility = View.GONE
        drawCanvas.visibility = View.INVISIBLE
        suppressOtherOverlays()

        mainHandler.postDelayed({
            val accepted = SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                when (outcome) {
                    is ScreenshotCaptureOutcome.Success -> {
                        val composedResult = compose(drawCanvas, outcome.bitmap)
                        outcome.bitmap.recycle()
                        if (composedResult != null) {
                            dispatchFinishAction(host, action, composedResult.bitmap, composedResult.screenRect)
                        } else {
                            failSave()
                        }
                    }
                    else -> failSave()
                }
            }
            if (!accepted) failSave()
        }, CAPTURE_DELAY_MS)
    }

    private fun dispatchFinishAction(
        host: Context,
        action: ScreenDrawFinishAction,
        composed: Bitmap,
        screenRect: Rect?,
    ) {
        when (action) {
            ScreenDrawFinishAction.EDIT -> {
                val ok = FloatBallTextPick.openBuiltinImageEditor(host, composed, screenRect, null)
                composed.recycle()
                if (ok) {
                    restoreOtherOverlays()
                    dismiss()
                } else {
                    failSave()
                }
            }

            ScreenDrawFinishAction.OCR -> {
                SmartScreenshotOcr.pickTextFromBitmap(host, composed, screenRect, null)
                composed.recycle()
                restoreOtherOverlays()
                dismiss()
            }

            ScreenDrawFinishAction.COPY -> {
                val uri = ScreenshotStorage.createClipboardUri(host, composed)
                val ok = uri != null && ScreenshotStorage.copyToClipboard(host, uri)
                composed.recycle()
                if (ok) {
                    toast(host, R.string.screen_draw_copied)
                    restoreOtherOverlays()
                    dismiss()
                } else {
                    failSave()
                }
            }

            ScreenDrawFinishAction.SAVE -> {
                val uri = ScreenshotStorage.saveToGallery(host, composed)
                composed.recycle()
                if (uri != null) {
                    toast(host, R.string.screen_draw_saved)
                    restoreOtherOverlays()
                    dismiss()
                } else {
                    failSave()
                }
            }

            ScreenDrawFinishAction.SAVE_TEMP -> {
                val uri = FloatBallTextPick.saveScreenshotReturningUri(host, composed, ingestToHistory = false)
                composed.recycle()
                if (uri != null) {
                    ImageEditorSavedImageDeleteScheduler.scheduleDeleteAfterMinutes(host, uri, 5L)
                    toast(host, R.string.inspire_image_edit_save_auto_delete)
                    restoreOtherOverlays()
                    dismiss()
                } else {
                    failSave()
                }
            }

            ScreenDrawFinishAction.SHARE -> {
                val uri = ScreenshotStorage.createShareUri(host, composed)
                val ok = uri != null && ScreenshotStorage.share(host, uri)
                composed.recycle()
                if (ok) {
                    toast(host, R.string.screen_draw_shared)
                    restoreOtherOverlays()
                    dismiss()
                } else {
                    failSave()
                }
            }

            ScreenDrawFinishAction.PIN -> {
                ScreenPinManager.pinImage(host, composed, screenRect, null)
                composed.recycle()
                restoreOtherOverlays()
                dismiss()
            }
        }
    }

    private fun compose(canvasView: ScreenDrawCanvasView, screenshot: Bitmap): ComposedScreenDraw? {
        val strokes = canvasView.snapshotBitmap() ?: return null
        val result = screenshot.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        val target = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        target.drawBitmap(
            strokes,
            null,
            Rect(0, 0, result.width, result.height),
            paint,
        )
        strokes.recycle()

        // 若用户框选了区域，则截取该局部区域截图输出，并返回对应的 screenRect
        val boxRect = canvasView.currentBoxSelectRect()
        if (boxRect != null && boxRect.width() > 10f && boxRect.height() > 10f) {
            val left = boxRect.left.toInt().coerceIn(0, result.width - 1)
            val top = boxRect.top.toInt().coerceIn(0, result.height - 1)
            val right = boxRect.right.toInt().coerceIn(left + 1, result.width)
            val bottom = boxRect.bottom.toInt().coerceIn(top + 1, result.height)
            val cropW = right - left
            val cropH = bottom - top
            if (cropW > 0 && cropH > 0) {
                val cropped = Bitmap.createBitmap(result, left, top, cropW, cropH)
                result.recycle()
                return ComposedScreenDraw(cropped, Rect(left, top, right, bottom))
            }
        }
        return ComposedScreenDraw(result, Rect(0, 0, result.width, result.height))
    }

    private fun startDragAndDropShare(cropRect: RectF?): Boolean {
        val drawCanvas = canvas ?: return false
        val host = hostContext ?: return false
        val screenshot = drawCanvas.backgroundSnapshot
        val strokes = drawCanvas.snapshotBitmap() ?: return false
        val base = screenshot?.copy(Bitmap.Config.ARGB_8888, true)
            ?: Bitmap.createBitmap(drawCanvas.width, drawCanvas.height, Bitmap.Config.ARGB_8888)
        val cvs = Canvas(base)
        cvs.drawBitmap(strokes, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        strokes.recycle()

        val finalBitmap: Bitmap
        if (cropRect != null && cropRect.width() > 10f && cropRect.height() > 10f) {
            val l = cropRect.left.toInt().coerceIn(0, base.width - 1)
            val t = cropRect.top.toInt().coerceIn(0, base.height - 1)
            val r = cropRect.right.toInt().coerceIn(l + 1, base.width)
            val b = cropRect.bottom.toInt().coerceIn(t + 1, base.height)
            val w = r - l
            val h = b - t
            if (w <= 0 || h <= 0) {
                base.recycle()
                return false
            }
            finalBitmap = Bitmap.createBitmap(base, l, t, w, h)
            base.recycle()
        } else {
            finalBitmap = base
        }

        val shareUri = ScreenshotStorage.createShareUri(host, finalBitmap)
        if (shareUri == null) {
            finalBitmap.recycle()
            return false
        }

        val clipData = ClipData.newUri(host.contentResolver, "Screenshot", shareUri)
        val shadowBuilder = object : View.DragShadowBuilder(drawCanvas) {
            override fun onProvideShadowMetrics(outShadowSize: android.graphics.Point, outShadowTouchPoint: android.graphics.Point) {
                val maxW = (screenWidth * 0.40f).toInt().coerceAtLeast(120)
                val maxH = (screenHeight * 0.40f).toInt().coerceAtLeast(120)
                val scale = minOf(maxW.toFloat() / finalBitmap.width, maxH.toFloat() / finalBitmap.height, 1f)
                val sw = (finalBitmap.width * scale).toInt().coerceAtLeast(1)
                val sh = (finalBitmap.height * scale).toInt().coerceAtLeast(1)
                outShadowSize.set(sw, sh)
                outShadowTouchPoint.set(sw / 2, sh / 2)
            }
            override fun onDrawShadow(canvas: Canvas) {
                val maxW = (screenWidth * 0.40f).toInt().coerceAtLeast(120)
                val maxH = (screenHeight * 0.40f).toInt().coerceAtLeast(120)
                val scale = minOf(maxW.toFloat() / finalBitmap.width, maxH.toFloat() / finalBitmap.height, 1f)
                val sw = (finalBitmap.width * scale).toInt().coerceAtLeast(1)
                val sh = (finalBitmap.height * scale).toInt().coerceAtLeast(1)
                val dest = Rect(0, 0, sw, sh)
                canvas.drawBitmap(finalBitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = 230
                })
            }
        }

        val flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
        // 起拖前登记：流转栏按落点决定"把画布放回来"（恢复）还是"退出绘制"（关掉）。
        val dragFlowSource = DragFlowSource(
            onRestore = { restoreFromDragFlow() },
            onDiscard = { dismiss() },
        )
        DragFlowSession.begin(dragFlowSource)
        val success = drawCanvas.startDragAndDrop(clipData, shadowBuilder, null, flags)
        if (success) {
            tempHideForDragFlow()
            // 兜底：若流转栏没开/没收到这次拖拽，别让会话一直挂着被下一次拖拽误认领。
            // 只清会话，不动画布（拖拽可能还没结束）。
            mainHandler.postDelayed({ DragFlowSession.end(dragFlowSource) }, 30_000L)
            toast(host, R.string.screen_draw_overlay_drag_picked_up)
        } else {
            DragFlowSession.end(dragFlowSource)
        }
        return success
    }

    /**
     * 底图抓完后再显示绘制工具栏。
     *
     * 底图是在工具栏挂上后延后 200ms 截的整屏图，会把自家无障碍浮层一起拍进去；
     * 工具栏若此时已可见，就会被合成进长按拖拽预览。所以抓底图期间工具栏保持
     * alpha=0 且不可触摸，等结果回来再淡入。
     */
    private fun revealToolbarAfterBaseCapture(drawCanvas: ScreenDrawCanvasView) {
        if (canvas !== drawCanvas) return
        val tView = toolbar ?: return
        val tParams = toolbarParams ?: return
        if (tParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0) {
            tParams.flags = tParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            windowManager?.let { wm ->
                runCatching { wm.updateViewLayout(tView, tParams) }
                    .onFailure { Log.e(TAG, "reveal toolbar: updateViewLayout failed", it) }
            }
        }
        tView.animate().alpha(1f).setDuration(120L).start()
    }

    fun tempHideForDragFlow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { tempHideForDragFlow() }
            return
        }
        if (canvasHost == null) return
        hideOptionsPopup()
        canvasHost?.visibility = View.GONE
        toolbar?.visibility = View.GONE
    }

    fun restoreFromDragFlow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreFromDragFlow() }
            return
        }
        if (canvasHost == null) return
        canvasHost?.visibility = View.VISIBLE
        toolbar?.visibility = View.VISIBLE
        canvas?.requestFocus()
    }

    private fun failSave() {
        saving = false
        toolbar?.visibility = View.VISIBLE
        canvas?.visibility = View.VISIBLE
        restoreOtherOverlays()
        hostContext?.let { toast(it, R.string.screen_draw_save_failed) }
    }

    private fun suppressOtherOverlays() {
        if (overlaysSuppressed) return
        overlaysSuppressed = true
        runCatching { GlobalOverlayDismissHelper.dismissAllPanels() }
        runCatching { FloatingPointerOverlayWindow.suppressForScreenshotCapture() }
        runCatching { FloatBallOverlay.suppressForScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.suppressForScreenshotCapture() }
    }

    private fun restoreOtherOverlays() {
        if (!overlaysSuppressed) return
        overlaysSuppressed = false
        runCatching { FloatingPointerOverlayWindow.restoreAfterScreenshotCapture() }
        runCatching { FloatBallOverlay.restoreAfterScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.restoreAfterScreenshotCapture() }
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        restoreOtherOverlays()
        val wm = windowManager
        val bView = ballView
        val bOwner = ballOwner
        val bCompose = (bView as? FrameLayout)?.getChildAt(0) as? ComposeView ?: bView as? ComposeView
        bView?.let { view ->
            ballAttachment.detach()
            OverlayCompose.clearViewTreeOwners(view)
        }
        OverlayCompose.teardownOverlayCompose(bCompose, bOwner)
        ballView = null
        ballParams = null
        ballOwner = null
        ballLastX = null
        ballLastY = null
        minimized = false
        val toolbarView = toolbar
        if (toolbarView != null) {
            toolbarAttachment.detach()
        }
        OverlayCompose.teardownOverlayCompose(toolbarView as? ComposeView, toolbarOwner)
        toolbar = null
        toolbarParams = null
        toolbarOwner = null
        val hostView = canvasHost
        if (hostView != null) {
            canvasAttachment.detach()
        }
        hideOptionsPopup()
        OverlayCompose.teardownOverlayCompose(optionsPopupView as? ComposeView, optionsOwner)
        hostView?.let { OverlayCompose.clearViewTreeOwners(it) }
        optionsPopupView = null
        optionsOwner = null
        canvasHost = null
        canvas = null
        textEditor = null
        textInput = null
        canvasParams = null

        screenOffReceiver?.unregister()
        screenOffReceiver = null
        rotationMonitor?.stop()
        rotationMonitor = null

        windowManager = null
        hostContext = null
        saving = false
        Log.i(TAG, "dismissed")
        onShowingChanged?.invoke(false)
    }

    private fun toast(context: Context, resId: Int) {
        runCatching {
            Toast.makeText(context.applicationContext, context.getString(resId), Toast.LENGTH_SHORT).show()
        }
    }

    private fun toast(context: Context, text: CharSequence) {
        runCatching {
            Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
        }
    }

    /** 工具条窗口给阴影留的外扩（dp，单边）。 */
    private val SHADOW_MARGIN_DP = 20f

    private fun dp(value: Float): Int = (value * density).roundToInt()

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
}
