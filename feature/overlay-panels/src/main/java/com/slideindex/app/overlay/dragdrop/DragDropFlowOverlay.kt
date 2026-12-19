package com.slideindex.app.overlay.dragdrop

import com.slideindex.app.overlay.overlayHostContext
import com.slideindex.app.util.ImageDecodeGuard

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect as AndroidRect
import android.graphics.Region
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.overlay.FloatBallPickResult
import com.slideindex.app.ocr.OcrRecognizeResult
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.overlay.filebrowser.FileBrowserMediaPermissionActivity
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayTouchableRegion
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.PickResultContentOrigin
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.pickresult.PickResultTextMode
import com.slideindex.app.overlay.screenshot.ScreenshotStorage
import com.slideindex.app.overlay.share.ShareSheetLauncher
import com.slideindex.app.overlay.share.ShareSheetPayload
import com.slideindex.app.overlay.pickresult.resolveSearchEngineBitmap
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.DragDropFlowPosition
import com.slideindex.app.settings.SearchEngineCatalog
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.settings.effectiveLongPressDurationMs
import com.slideindex.app.stash.StashCoordinator
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * 全局拖拽流转（Drag & Drop Flow）悬浮窗控制器：
 * - 待机时在屏幕边缘挂载一个 1px × 1px 无感透明锚点，用于监听系统全局拖放广播（DRAG_FLAG_GLOBAL）；
 * - 捕获到用户在任意 App 拖拽图片或文字时（ACTION_DRAG_STARTED），瞬时扩展为全屏并呈现毛玻璃流转栏；
 * - 支持将内容释放至各目标引擎或【恢复】/【取消】。
 */
class DragDropFlowController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        private const val TAG = "DragDropFlow"

        /** 诊断埋点 tag：随「分享诊断报告」一起导出，release 正式包默认不记录。 */
        private const val DIAG_TAG = "DragFlow"

        /** 转发缓存目录：拖进来的外部文件先落一份在这里，再经 FileProvider 转交给目标应用。 */
        private const val FORWARD_CACHE_DIR = "drag_forward"

        /** 转发缓存的保留时长。目标应用读完后没人会删，落新文件时顺手清掉过期的。 */
        private const val FORWARD_CACHE_TTL_MS = 10 * 60 * 1000L

        /** 盘旋在「操作」项上多久才展开动作菜单。太短会误触，太长会让人以为没反应。 */
        private const val HUB_DWELL_MS = 400L

        /** 认领源后等 ACTION_DRAG_ENDED 的上限；超时就把源放回来，别让它永久藏着。 */
        private const val SOURCE_WATCHDOG_MS = 15_000L

        /**
         * 展开/收起的窗口尺寸过渡时长（ms）。
         *
         * 之前是直接 `updateViewLayout` 一步到位 —— 内容与窗口尺寸对不齐就会跳一下；
         * 现在逐帧插值，每帧都重排，过渡连续、观感更丝滑。
         */
        private const val BAR_RESIZE_MS = 220L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var composeView: ComposeView? = null
    private val anchorAttachment = com.slideindex.app.overlay.WindowAttachment("drag-drop-anchor")
    private val previewAttachment = com.slideindex.app.overlay.WindowAttachment("drag-drop-preview")
    private var composeOwner: OverlayComposeOwner? = null
    private var anchorParams: WindowManager.LayoutParams? = null
    private var fullParams: WindowManager.LayoutParams? = null
    private var previewComposeView: ComposeView? = null
    private var previewComposeOwner: OverlayComposeOwner? = null

    private var settingsJob: Job? = null
    private var isExpanded = false

    private val visibleState = mutableStateOf(false)
    private val positionState = mutableStateOf(DragDropFlowPosition.BOTTOM)
    private val hapticEnabledState = mutableStateOf(true)
    private val itemsState = mutableStateOf<List<DragDropFlowItem>>(emptyList())
    private val dragPositionState = mutableStateOf<Offset?>(null)
    /** 可见栏体（窗口内坐标）；仅在 AUTO + 动态追踪的全屏窗口里替代“整个窗口”判断。 */
    private var barBounds: Rect? = null
    /** 侧栏展开时按「每列个数」算出的需要高度（dp）；0 = 用收起态高度。 */
    private var sideExpandedHeightDp = 0f
    /** 侧栏展开时按「列数上限 / 实际列数」算出的宽度（dp）。 */
    private var sideExpandedWidthDp = 0f
    /** 当前条状栏是否处于展开态（尺寸回调变化时要据此重算窗口）。 */
    private var barExpanded = false
    /** 展开/收起的窗口尺寸动画（逐帧 updateViewLayout）。 */
    private var barSizeAnimator: android.animation.ValueAnimator? = null
    /** 本次拖拽第一次进入浮层的坐标：环形以此为圆心展开。 */
    private val dragAnchorState = mutableStateOf<Offset?>(null)
    /** 环形模式当前允许接收触摸/拖放的区域；null = 不限制（全窗口）。 */
    @Volatile
    private var ringTouchArea: DragFlowRingTouchArea? = null
    private val hoveredIdState = mutableStateOf<String?>(null)
    private var currentHoveredId: String? = null
        set(value) {
            field = value
            hoveredIdState.value = value
        }

    /** 当前这次拖拽的「收起态」列表（操作枢纽 + 用户配置的目标）。 */
    private var dockItems: List<DragDropFlowItem> = emptyList()

    /** 枢纽展开后整列替换成的动作列表。 */
    private var actionItems: List<DragDropFlowItem> = emptyList()
    private val hubExpandedState = mutableStateOf(false)
    private var dwellJob: Job? = null

    /** 本次拖拽是否登记了可恢复的源（侧边面板 / 剪贴板浮窗 / 文件浏览器 / 屏幕绘制 / 全局复制）。 */
    private val restoreAvailableState = mutableStateOf(false)
    private var claimedSource: DragFlowSource? = null

    /** 认领源后的兜底：个别 OEM 会漏发 ACTION_DRAG_ENDED，别把源永久藏住。 */
    private var sourceWatchdog: Runnable? = null
    /** sourceWatchdog 的最近一次拖拽活动时间（uptimeMillis）；判断是否真的静默超时。 */
    private var sourceWatchdogLastActivityMs = 0L

    /** 供 Compose 读取的状态：设置变更必须触发重组，否则参数（如列数上限）会一直是旧值。 */
    private val settingsState = mutableStateOf(AppSettings())

    private var latestSettings: AppSettings
        get() = settingsState.value
        set(value) {
            settingsState.value = value
        }
    private var isHandlingDrop = false
    private var internalDragClip: ClipData? = null
    var onContentConverted: ((ClipData, Bitmap?) -> Unit)? = null
    private var conversionHoverJob: Job? = null

    /** 第二指轻点触发的转换任务：单独跟踪，拖拽一结束就取消，避免松手后状态"复活"。 */
    private var conversionJob: Job? = null
    private var isConverting = false
    private var conversionLockedUntilExit = false
    private var conversionCooldownUntil = 0L

    /** 本次拖拽的会话号：转换任务回来时用它确认还是同一轮。 */
    private var contentDragSerial = 0

    /**
     * 流转栏的「同坐标停住」长按。
     *
     * 判定基准是**坐标**不是格子：手指停住那一刻记下锚点，位移超过 touchSlop 就清零重计；
     * 成立后锁到当时命中的目标，手指挪到别的目标即解除。
     */
    private var holdTargetId: String? = null
    private var holdAnchorX = 0f
    private var holdAnchorY = 0f
    private var holdArmed = false
    private var holdJob: Job? = null

    private fun holdSlopPx(): Float =
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private fun clearHold() {
        holdJob?.cancel()
        holdJob = null
        holdTargetId = null
        holdArmed = false
    }

    private fun updateHoldTracking(targetId: String?) {
        if (targetId == null) {
            clearHold()
            return
        }
        if (targetId != holdTargetId) {
            holdTargetId = targetId
            holdArmed = false
            val pos = dragPositionState.value
            holdAnchorX = pos?.x ?: 0f
            holdAnchorY = pos?.y ?: 0f
            restartHoldJob()
        } else if (!holdArmed) {
            restartHoldJob()
        }
    }

    private fun updateHoldCoordinate(x: Float, y: Float) {
        if (holdTargetId == null || holdArmed) return
        if (kotlin.math.hypot(x - holdAnchorX, y - holdAnchorY) > holdSlopPx()) {
            holdAnchorX = x
            holdAnchorY = y
            restartHoldJob()
        }
    }

    private fun restartHoldJob() {
        holdJob?.cancel()
        val id = holdTargetId ?: return
        holdJob = scope.launch {
            kotlinx.coroutines.delay(latestSettings.effectiveLongPressDurationMs().toLong())
            if (holdTargetId == id && currentHoveredId == id) {
                holdArmed = true
                triggerConversionHaptic()
            }
        }
    }

    /**
     * 本次拖拽里已经用第二指转过一次：松手落在转换格上时不再执行那套「直接转/分享」动作，
     * 否则松手会二次执行（例如图转文后松手又拉起分享面板）。手指移出转换格后自动解除。
     */
    private var convertCellConsumedByTap = false

    fun start() {
        // 系统拖拽只会把位置派给"手指所在窗口"，流转栏窗口之外收不到；
        // 源应用（同进程全屏窗口）通过 DragFlowSession 把位置补过来。
        com.slideindex.app.overlay.dragdrop.DragFlowSession.setPointerObserver { x, y ->
            // ⚠️ 不要用 internalDragClip 作为门槛：设置页「试一试」是纯系统拖拽，
            // 没有走 DragFlowSession.begin()，internalDragClip 一直是 null，
            // 之前就是这里把补报的位置全部丢弃了（表现为不切换）。
            if (composeView != null && isExpanded) {
                updateAutoEdgeForPoint(x, y)
            }
        }
        settingsJob?.cancel()
        settingsJob = scope.launch {
            settingsRepository.settings.collectLatest { s ->
                latestSettings = s
                // AUTO 只是"待解析"的意图：真正展示前会用触点位置解析成 BOTTOM/LEFT/RIGHT，
                // 所以这里不要把 AUTO 写进 positionState（否则布局分支会落到 else）。
                if (s.dragDropFlowPosition != DragDropFlowPosition.AUTO) {
                    positionState.value = s.dragDropFlowPosition
                }
                hapticEnabledState.value = s.dragDropFlowHapticEnabled
                withContext(Dispatchers.Main) {
                    if (s.dragDropFlowEnabled) {
                        ensureAnchorAttached()
                    } else {
                        destroyWindow()
                    }
                }
            }
        }
    }

    fun stop() {
        barSizeAnimator?.cancel()
        barSizeAnimator = null
        com.slideindex.app.overlay.dragdrop.DragFlowSession.setPointerObserver(null)
        settingsJob?.cancel()
        settingsJob = null
        mainHandler.post {
            destroyWindow()
        }
    }

    /**
     * 由全局长按触摸监听等外部源主动唤起拖拽流转。
     */
    fun beginContentDrag(
        clip: ClipData,
        x: Float,
        y: Float,
        stillCurrent: () -> Boolean,
        onReady: () -> Unit,
        onFailed: (String) -> Unit,
    ): Boolean {
        if (!stillCurrent() || clip.itemCount == 0) {
            onFailed("content_unavailable")
            return false
        }
        // 锚点窗体是流转栏的宿主；建不出来时不能继续走 onReady/blocker，
        // 否则会挂起全屏挡层但没有可见面板（表现为"屏幕突然点不动"）。
        if (!ensureAnchorAttached()) {
            onFailed("anchor_unavailable")
            return false
        }
        val desc = clip.description ?: return false
        val hasImage = desc.hasMimeType("image/*")
        val hasAudio = desc.hasMimeType("audio/*") || desc.hasMimeType("audio/mp4")
        val hasFile = hasAudio || desc.hasMimeType("application/*") || desc.hasMimeType("video/*")
        val hasText = desc.hasMimeType("text/*") ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)

        if (!hasImage && !hasText && !hasFile) {
            onFailed("unsupported_mime")
            return false
        }

        // 新一轮拖拽：清掉上一轮可能残留的转换任务/闸门。源端在 begin 前已经 cancel 过，
        // 这里只是兜底，避免异常收尾把 isConverting / 冷却带进下一轮。
        conversionJob?.cancel()
        conversionJob = null
        contentDragSerial++
        conversionLockedUntilExit = false
        conversionCooldownUntil = 0L
        convertCellConsumedByTap = false

        internalDragClip = clip
        actionItems = if (hasImage || hasText) {
            buildActionItems(hasImage = hasImage, allowConvert = true)
        } else {
            emptyList()
        }
        dockItems = buildDockItems(
            hasImage = hasImage,
            hasText = hasText,
            hasFile = hasFile,
            actions = actionItems,
            allowConvert = true,
        )
        cancelDwell()
        hubExpandedState.value = false
        itemsState.value = dockItems
        currentHoveredId = null
        isHandlingDrop = false

        // 「自适应」：用本次按下的屏幕坐标决定贴哪条边。
        applyAutoPositionIfNeeded(x, y)
        expandToActiveRegion()
        // 全局强制拖拽没有系统 ACTION_DRAG_STARTED，必须在这里把按下点写成锚点，
        // 否则环形会等第一次 ACTION_DRAG_LOCATION 才出现，跟随触发点就丢了。
        val anchorLoc = IntArray(2)
        composeView?.getLocationOnScreen(anchorLoc)
        dragAnchorState.value = if (positionState.value == DragDropFlowPosition.RING) {
            // 环形窗口是全屏 TOP|START，origin 为 (0,0)；此处必须用屏幕坐标，
            // 不能再减 updateViewLayout 尚未生效的旧窗口位置。
            Offset(x, y)
        } else {
            Offset(x - anchorLoc[0], y - anchorLoc[1])
        }
        visibleState.value = true
        onReady()
        updateContentDrag(x, y, release = false)
        return true
    }

    fun updateContentDrag(x: Float, y: Float, release: Boolean = false) {
        val clip = internalDragClip ?: return
        val view = composeView ?: return
        if (!isExpanded) {
            if (release) cancelContentDrag()
            return
        }
        // ⚠️ 必须先判边/过渡区再检查可见性：
        // 之前把 visibleState 放进上面的早退条件，一旦过渡区把面板隐藏，
        // 后续事件就到不了这里，面板永远显示不回来（"拖动时全部不显示"）。
        if (!release) updateAutoEdgeForPoint(x, y)
        if (!visibleState.value) {
            if (release) cancelContentDrag()
            return
        }

        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val isRing = positionState.value == DragDropFlowPosition.RING
        val localX = if (isRing) x else x - loc[0]
        val localY = if (isRing) y else y - loc[1]

        val inBounds = localX >= 0 && localY >= 0 && localX < view.width && localY < view.height
        if (inBounds) {
            dragPositionState.value = Offset(localX, localY)
            // 强行拖拽这条路径没有 DragEvent，位置更新只能从这里喂给长按判定。
            updateHoldCoordinate(localX, localY)
        } else {
            dragPositionState.value = null
            collapseHub()
        }

        if (release) {
            val targetId = currentHoveredId
            if (targetId != null && targetId != DRAG_DROP_FLOW_HUB_ID) {
                if (DragConversionPolicy.isConversionTarget(targetId) && convertCellConsumedByTap) {
                    // 这一格刚被第二指转过：本次松手不再执行另一套「直接转/分享」动作。
                    EdgeDiag.log(DIAG_TAG, "skip convert drop after extra tap target=$targetId")
                } else {
                    isHandlingDrop = true
                    when (targetId) {
                        "__cancel__" -> {
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_cancelled), Toast.LENGTH_SHORT).show()
                        }
                        "__restore__" -> {
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_restored), Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            processDrop(targetId, clip)
                        }
                    }
                }
            }
            cancelContentDrag()
        }
    }

    fun cancelContentDrag() {
        cancelPendingEdgeSwitch()
        conversionJob?.cancel()
        conversionJob = null
        contentDragSerial++
        convertCellConsumedByTap = false
        clearHold()
        if (internalDragClip == null) return
        internalDragClip = null
        dragPositionState.value = null
        cancelDwell()
        conversionHoverJob?.cancel()
        conversionHoverJob = null
        conversionLockedUntilExit = false
        conversionCooldownUntil = 0L
        cancelSourceWatchdog()
        hubExpandedState.value = false
        dockItems = emptyList()
        actionItems = emptyList()
        currentHoveredId = null
        visibleState.value = false
        // 先播"收起"的尺寸动画，再缩回锚点：否则展开态会直接消失、没有收起过程。
        setBottomBarExpanded(false)
        mainHandler.postDelayed({
            if (!visibleState.value) {
                collapseToAnchor()
            }
        }, 420)
    }

    private fun ensureAnchorAttached(): Boolean {
        if (composeView != null) return true

        val overlayContext = OverlayCompose.themedContext(context)
        val owner = OverlayComposeOwner()

        val view = OverlayCompose.createComposeView(overlayContext, owner).apply {
            visibility = View.VISIBLE
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO

            setContent {
                OverlayAwareModuleTheme {
                    DragDropFlowBarLayout(
                        visible = visibleState.value,
                        position = positionState.value,
                        items = itemsState.value,
                        dragPosition = dragPositionState.value,
                        onBottomBarExpanded = ::setBottomBarExpanded,
                        handleLengthDp = latestSettings.dragDropFlowHandleLengthDp,
                        handleOffsetDp = latestSettings.dragDropFlowHandleOffsetDp,
                        gridColumns = latestSettings.dragDropFlowGridColumns,
                        expandByDefault = latestSettings.dragDropFlowExpandByDefault,
                        onExpandedHeightDp = { dp ->
                            sideExpandedHeightDp = dp
                            // 展开状态下尺寸变化要立刻应用，否则要等下一次触发才生效。
                            if (barExpanded) setBottomBarExpanded(true)
                        },
                        onExpandedWidthDp = { dp ->
                            sideExpandedWidthDp = dp
                            if (barExpanded) setBottomBarExpanded(true)
                        },
                        onBarBoundsChanged = { bounds -> barBounds = bounds },
                        maxColumns = latestSettings.dragDropFlowMaxColumns,
                        itemAnimation = latestSettings.dragDropFlowItemAnimation,
                        dragAnchor = dragAnchorState.value,
                        sidePanelWidthDp = run {
                            val density = context.resources.displayMetrics.density
                            expandedSideWidthPx(density) / density
                        },
                        hapticEnabled = hapticEnabledState.value,
                        hubExpanded = hubExpandedState.value,
                        canRestore = restoreAvailableState.value,
                        ringPlateStyle = latestSettings.dragDropFlowRingPlateStyle,
                        ringCount = latestSettings.dragDropFlowRingCount,
                        ring1Capacity = latestSettings.dragDropFlowRing1Capacity,
                        ring2Capacity = latestSettings.dragDropFlowRing2Capacity,
                        ring3Capacity = latestSettings.dragDropFlowRing3Capacity,
                        showLabels = latestSettings.dragDropFlowShowLabels,
                        ringAnchorMode = latestSettings.dragDropFlowRingAnchorMode,
                        ringOffsetYDp = latestSettings.dragDropFlowRingOffsetYDp,
                        ringRadiusDp = latestSettings.dragDropFlowRingRadiusDp,
                        ringIconSizeDp = latestSettings.dragDropFlowRingIconSizeDp,
                        onHoverChanged = { id ->
                            currentHoveredId = id
                            updateHoldTracking(id)
                            handleConversionHover(id)
                        },
                        onHubHoverChanged = { active -> handleHubHover(active) },
                        onLeavePanel = { collapseHub() },
                        onSelectTarget = { /* handled on drop */ },
                        onRingTouchAreaChanged = { area -> ringTouchArea = area },
                    )
                }
            }

            // 核心全局拖拽监听
            setOnDragListener { _, event ->
                handleDragEvent(event)
            }
        }

        val anchor = WindowManager.LayoutParams(
            1,
            1,
            OverlayWindowTypes.overlayWindowType(context),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "XG:drag-anchor"
            gravity = Gravity.BOTTOM or Gravity.END
        }

        val added = anchorAttachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(windowManager),
            view,
            anchor,
        )
        if (!added) {
            Log.e(TAG, "anchor attach failed")
            EdgeDiag.log(DIAG_TAG, "anchor attach failed")
            OverlayCompose.clearViewTreeOwners(view)
            owner.destroy()
            return false
        }

        this.composeView = view
        this.composeOwner = owner
        this.anchorParams = anchor
        this.isExpanded = false

        // 环形窗口是全屏的；只把环带和药丸声明为可触摸区域，
        // 其余位置交给系统透传给下层 app（否则 drop 永远到不了输入框）。
        view.post {
            OverlayTouchableRegion.installRegion(view) { buildRingTouchableRegion() }
        }

        Log.d(TAG, "DragDropFlow anchor window attached (1px idle)")
        EdgeDiag.log(DIAG_TAG, "anchor attached")
        return true
    }

    /**
     * 环形窗口的可触摸区域：环带 + 恢复/取消药丸。
     *
     * 注意这里是**窗口坐标**，不是屏幕坐标；全屏 RING 窗口原点为 (0,0)，
     * 两者一致，但不要拿它去和 bar 窗口的局部坐标混用。
     */
    private fun buildRingTouchableRegion(): Region? {
        val area = ringTouchArea ?: return null
        val view = composeView ?: return null
        if (view.width <= 0 || view.height <= 0) return null
        if (area.outerRadiusPx <= area.innerRadiusPx) return null

        val clip = Region(0, 0, view.width, view.height)
        val region = Region()
        region.setPath(
            Path().apply {
                addCircle(
                    area.center.x,
                    area.center.y,
                    area.outerRadiusPx,
                    Path.Direction.CW,
                )
            },
            clip,
        )
        if (area.innerRadiusPx > 0f) {
            val innerRegion = Region()
            innerRegion.setPath(
                Path().apply {
                    addCircle(
                        area.center.x,
                        area.center.y,
                        area.innerRadiusPx,
                        Path.Direction.CW,
                    )
                },
                clip,
            )
            region.op(innerRegion, Region.Op.DIFFERENCE)
        }

        // 少数 ROM / API 对 Path→Region 支持不完整：环带为空时退回扇区矩形并集。
        if (region.isEmpty) {
            addAnnulusSectorRects(region, area)
        }

        area.pillRects.forEach { pill ->
            region.union(
                AndroidRect(
                    pill.left.toInt(),
                    pill.top.toInt(),
                    pill.right.toInt(),
                    pill.bottom.toInt(),
                )
            )
        }
        return region.takeIf { !it.isEmpty }
    }

    /** 把圆环近似成若干扇区的包围盒并集，作为 [Region.setPath] 的兜底。 */
    private fun addAnnulusSectorRects(region: Region, area: DragFlowRingTouchArea) {
        val steps = 72
        val inner = area.innerRadiusPx.coerceAtLeast(0f)
        val outer = area.outerRadiusPx
        for (i in 0 until steps) {
            val a0 = 2.0 * Math.PI * i / steps
            val a1 = 2.0 * Math.PI * (i + 1) / steps
            val points = floatArrayOf(
                (area.center.x + inner * cos(a0)).toFloat(),
                (area.center.y + inner * sin(a0)).toFloat(),
                (area.center.x + outer * cos(a0)).toFloat(),
                (area.center.y + outer * sin(a0)).toFloat(),
                (area.center.x + inner * cos(a1)).toFloat(),
                (area.center.y + inner * sin(a1)).toFloat(),
                (area.center.x + outer * cos(a1)).toFloat(),
                (area.center.y + outer * sin(a1)).toFloat(),
            )
            val minX = points.filterIndexed { index, _ -> index % 2 == 0 }.minOrNull() ?: continue
            val maxX = points.filterIndexed { index, _ -> index % 2 == 0 }.maxOrNull() ?: continue
            val minY = points.filterIndexed { index, _ -> index % 2 == 1 }.minOrNull() ?: continue
            val maxY = points.filterIndexed { index, _ -> index % 2 == 1 }.maxOrNull() ?: continue
            region.union(
                AndroidRect(
                    kotlin.math.floor(minX).toInt(),
                    kotlin.math.floor(minY).toInt(),
                    kotlin.math.ceil(maxX).toInt(),
                    kotlin.math.ceil(maxY).toInt(),
                )
            )
        }
    }

    private fun getActiveLayoutParams(position: DragDropFlowPosition): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
        // AUTO + 动态追踪需要持续收到手指位置。激活窗只有一条边大小时，手指离开它系统就不
        // 再派 ACTION_DRAG_LOCATION；此时整屏透明窗只活在整个拖拽期间，栏体 bounds 才是
        // “在面板上”的判据（见 updateAutoEdgeForPoint），窗口本身不再算面板。
        if (latestSettings.dragDropFlowPosition == DragDropFlowPosition.AUTO &&
            latestSettings.dragDropFlowAutoTrack
        ) {
            val metrics = context.resources.displayMetrics
            return WindowManager.LayoutParams(
                metrics.widthPixels,
                metrics.heightPixels,
                OverlayWindowTypes.overlayWindowType(context),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
        }
        return when (position) {
            DragDropFlowPosition.BOTTOM -> {
                WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    // 固定用展开高度：收起/展开只让**内容**在窗口内动画，
                    // 窗口不再 resize（resize 与 Compose 重排互相踩就是抖动来源）。
                    (context.resources.displayMetrics.heightPixels * 0.34f).toInt(),
                    OverlayWindowTypes.overlayWindowType(context),
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
            }
            DragDropFlowPosition.LEFT -> {
                WindowManager.LayoutParams(
                    // 同样固定为展开宽度，内容在里面动画。
                    expandedSideWidthPx(density),
                    sideBarHeightPx(density),
                    OverlayWindowTypes.overlayWindowType(context),
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                }
            }
            DragDropFlowPosition.RIGHT -> {
                WindowManager.LayoutParams(
                    expandedSideWidthPx(density),
                    sideBarHeightPx(density),
                    OverlayWindowTypes.overlayWindowType(context),
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                }
            }
            DragDropFlowPosition.RING -> {
                // 全屏透明层：圆心要能落在任意触发点；固定 92% 方块会把跟随触点限制在几 dp 内。
                val metrics = context.resources.displayMetrics
                WindowManager.LayoutParams(
                    metrics.widthPixels,
                    metrics.heightPixels,
                    OverlayWindowTypes.overlayWindowType(context),
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
            }
            // AUTO 只是"待解析"的意图，展示前一定已被解析成具体边；
            // 真走到这里按底边兜底，避免布局落空。
            DragDropFlowPosition.AUTO -> getActiveLayoutParams(DragDropFlowPosition.BOTTOM)
        }
    }

    private fun handleDragEvent(event: DragEvent): Boolean {
        if (event.action != DragEvent.ACTION_DRAG_STARTED) noteSourceDragActivity()
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                val desc = event.clipDescription ?: return false
                val mimes = (0 until desc.mimeTypeCount).mapNotNull { index ->
                    runCatching { desc.getMimeType(index) }.getOrNull()
                }
                val hasImage = desc.hasMimeType("image/*")
                val hasAudio = desc.hasMimeType("audio/*") ||
                    desc.hasMimeType("audio/mp4")
                val hasFile = hasAudio || desc.hasMimeType("application/*") ||
                    desc.hasMimeType("video/*")
                val hasText = desc.hasMimeType("text/*") ||
                    desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                    desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)

                if (!hasImage && !hasText && !hasFile) {
                    EdgeDiag.log(DIAG_TAG, "ignored mimes=$mimes")
                    return false
                }

                // 新一次拖拽开始前先作废上一轮残留的切边倒计时。
                cancelPendingEdgeSwitch()

                // 系统原生 Drag & Drop 同样给「提取文字 / 转图片」：拖拽期间拿不到 ClipData，
                // 但落格时能拿到，转换就在落格那一刻做（见 processDrop 的 CONVERT_* 分支）。
                // 系统原生拖拽拿不到内容，但**自家源**（剪贴板 / 闪念 / 屏幕绘制 / 取词）在
                // startDragAndDrop 之前把完整 ClipData 登记进了 DragFlowSession。取回来之后
                // 「文字↔图片互转」才能像应用内拖拽一样工作；外部应用的拖拽仍然只能落格时处理。
                cancelSourceWatchdog()
                claimedSource = DragFlowSession.claim()
                internalDragClip = if (claimedSource != null) {
                    DragFlowSession.peekClipData()
                } else {
                    null
                }
                conversionLockedUntilExit = false
                conversionCooldownUntil = 0L
                convertCellConsumedByTap = false
                restoreAvailableState.value = claimedSource != null
                claimedSource?.let { source ->
                    val runnable = object : Runnable {
                        override fun run() {
                            if (claimedSource !== source) return
                            val idleMs = SystemClock.uptimeMillis() - sourceWatchdogLastActivityMs
                            if (idleMs < SOURCE_WATCHDOG_MS) {
                                // 手指还在移动/拖拽还活着：按剩余时间再等，绝不在拖拽中途恢复源。
                                mainHandler.postDelayed(this, SOURCE_WATCHDOG_MS - idleMs)
                                return
                            }
                            sourceWatchdog = null
                            claimedSource = null
                            restoreAvailableState.value = false
                            source.restore()
                            DragFlowSession.end(source)
                        }
                    }
                    sourceWatchdogLastActivityMs = SystemClock.uptimeMillis()
                    sourceWatchdog = runnable
                    mainHandler.postDelayed(runnable, SOURCE_WATCHDOG_MS)
                }

                // 准备候选项目列表：收起态默认是「操作枢纽 + 用户目标」，展开态是动作菜单。
                // 动作菜单在两处都要用（枢纽展开后 / 开关打开时直接平铺），所以先构建它。
                actionItems = if (hasImage || hasText) {
                    buildActionItems(hasImage = hasImage, allowConvert = true)
                } else {
                    emptyList()
                }
                dockItems = buildDockItems(
                    hasImage = hasImage,
                    hasText = hasText,
                    hasFile = hasFile,
                    actions = actionItems,
                    allowConvert = true,
                )
                cancelDwell()
                hubExpandedState.value = false
                itemsState.value = dockItems
                currentHoveredId = null
                isHandlingDrop = false
                EdgeDiag.log(
                    DIAG_TAG,
                    "started mimes=$mimes items=${dockItems.joinToString(",") { it.id }}",
                )

                // 瞬时展开为边缘带状窗并展示流转栏
                val loc = IntArray(2)
                composeView?.getLocationOnScreen(loc)
                val startAnchor = Offset(event.x + loc[0], event.y + loc[1])
                // 「自适应」：这里只有窗口内坐标，换算成屏幕坐标再判边。
                applyAutoPositionIfNeeded(startAnchor.x, startAnchor.y)
                dragAnchorState.value = startAnchor.takeIf {
                    event.x != 0f || event.y != 0f
                }
                expandToActiveRegion()
                visibleState.value = true
                return true
            }

            DragEvent.ACTION_DRAG_LOCATION -> {
                // event.x/y 是**窗口内**坐标；判边/过渡区需要屏幕坐标。
                val loc = IntArray(2)
                composeView?.getLocationOnScreen(loc)
                val screenX = event.x + loc[0]
                val screenY = event.y + loc[1]
                // 「自适应 + 动态追踪」：系统原生拖拽（含设置里的「试一试」）也走同一套判边。
                updateAutoEdgeForPoint(screenX, screenY)
                // 换边后窗口位置变了，必须重新取一次本地坐标，否则命中全错位。
                val loc2 = IntArray(2)
                composeView?.getLocationOnScreen(loc2)
                val position = Offset(screenX - loc2[0], screenY - loc2[1])
                if (dragAnchorState.value == null) dragAnchorState.value = position
                dragPositionState.value = position
                // 「同坐标停住」长按：靠位置事件判定，而不是靠"还停在这一格里"。
                updateHoldCoordinate(position.x, position.y)
                return true
            }

            DragEvent.ACTION_DROP -> {
                // 松手即结束本次拖拽：先取消待定切边，避免它在 ACTION_DRAG_ENDED 之后把面板重新显示出来。
                cancelPendingEdgeSwitch()
                val targetId = currentHoveredId
                val clipData = internalDragClip ?: event.clipData
                val droppedTextLength = runCatching {
                    clipData?.getItemAt(0)?.text?.length ?: -1
                }.getOrDefault(-1)
                EdgeDiag.log(
                    DIAG_TAG,
                    "drop hovered=$targetId clipItems=${clipData?.itemCount ?: -1} " +
                        "textLen=$droppedTextLength",
                )

                // 只松在「操作」枢纽上（还没展开到动作项）不算选中任何目标：
                // 不消费这次 drop，也别把「已处理」的标记打上。
                if (targetId == DRAG_DROP_FLOW_HUB_ID) {
                    collapseHub()
                    return false
                }

                // 松在栏内空白处：不消费，交给 ACTION_DRAG_ENDED 按 result 决定源去留。
                // （以前这里会先把 isHandlingDrop 置 true，导致空白处松手后源永远藏着。）
                if (targetId == null) return false

                isHandlingDrop = true

                when (targetId) {
                    "__cancel__" -> {
                        Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_cancelled), Toast.LENGTH_SHORT).show()
                        // 取消 = 不再需要这个源：面板 / 浮窗 / 画布 / 选区直接关掉。
                        claimedSource?.discard()
                    }
                    "__restore__" -> {
                        Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_restored), Toast.LENGTH_SHORT).show()
                        // 恢复 = 把源原样放回来（侧边面板回到原位、画布回来、选区回来）。
                        claimedSource?.restore()
                    }
                    else -> {
                        if (clipData != null) {
                            processDrop(targetId, clipData)
                        }
                        // 内容已经交给目标了：源留在原地只会挡住目标应用，直接关掉。
                        claimedSource?.discard()
                    }
                }
                // 决策已经落定，兜底计时器不用再等（ENDED 也可能被 OEM 吞掉）。
                cancelSourceWatchdog()
                // 仅当命中流转栏项目时消费 Drop，避免拦截正常页面拖拽
                return true
            }

            DragEvent.ACTION_DRAG_ENDED -> {
                cancelPendingEdgeSwitch()
                dragPositionState.value = null
                internalDragClip = null
                clearHold()
                conversionHoverJob?.cancel()
                conversionHoverJob = null
                conversionJob?.cancel()
                conversionJob = null
                conversionLockedUntilExit = false
                conversionCooldownUntil = 0L
                convertCellConsumedByTap = false
                cancelDwell()
                cancelSourceWatchdog()
                hubExpandedState.value = false
                dockItems = emptyList()
                actionItems = emptyList()
                val droppedTarget = currentHoveredId
                currentHoveredId = null
                visibleState.value = false
                EdgeDiag.log(
                    DIAG_TAG,
                    "ended result=${event.result} handled=$isHandlingDrop target=$droppedTarget",
                )

                // 没落在本栏的项上（或落在空白处）时才由这里定案：
                // result=true = 内容已被某个目标接收（在其它应用里松的手），关掉源；
                // result=false = 这次拖拽没有接收方（取消），把源放回来。
                val source = claimedSource
                claimedSource = null
                restoreAvailableState.value = false
                if (!isHandlingDrop && source != null) {
                    if (event.result) source.discard() else source.restore()
                }
                DragFlowSession.end(source)

                // 先播"收起"的尺寸动画（展开态不能直接消失），淡出+收缩完成后再缩回锚点
                setBottomBarExpanded(false)
                mainHandler.postDelayed({
                    if (!visibleState.value) {
                        collapseToAnchor()
                    }
                }, 420)
                return true
            }

            DragEvent.ACTION_DRAG_ENTERED -> return true
            DragEvent.ACTION_DRAG_EXITED -> {
                // 手指离开我们的窗口后系统就不再派位置事件了，不清掉的话高亮会冻在
                // 最后一格，看起来像“拖到圆外还选着某个应用”。
                dragPositionState.value = null
                collapseHub()
                return true
            }
            else -> return false
        }
    }

    /**
     * 未展开时底栏窗口的高度。
     *
     * 显示名称时格子会变高（图标 + 一行文字），175dp 会把标签裁掉，
     * 所以按「是否显示名称」给两档高度。
     */
    /** 侧栏（左/右纵向）未展开时的宽度：dock 78 + 拉杆 22 + 外边距 10 = 110dp 固定。
     *  「显示文字标签」只让格子变高、不改宽，之前按它改成 132/104 反而让左边距忽大忽小。 */
    private fun collapsedSideWidthPx(density: Float): Int {
        return (110f * density).toInt()
    }

    /** 侧栏展开时的窗口宽度（px）：由「列数上限 / 实际列数」决定，不保留空列。 */
    private fun expandedSideWidthPx(density: Float): Int {
        val metrics = context.resources.displayMetrics
        val perColumn = latestSettings.dragDropFlowGridColumns.coerceIn(2, 15)
        val maxCols = latestSettings.dragDropFlowMaxColumns.coerceIn(2, 8)
        val actionCount = itemsState.value.count { it.isAction }
        val engineCount = itemsState.value.count { !it.isAction }
        val actionCols = (actionCount + perColumn - 1) / perColumn
        val engineCols = (engineCount + perColumn - 1) / perColumn
        val needed = (actionCols + engineCols).coerceAtLeast(1)
        val cols = needed.coerceAtMost(maxCols)
        // 始终预留 22dp 内侧空间：默认展开时那里没有拉杆（Compose 用 Spacer 占位），
        // 但投影需要这 22dp 才不会被窗口边缘裁掉。
        val handleDp = 22f
        // SideFlowContent 最外层 Column 还有 10dp 的 absolutePadding。
        // 漏算会让 Dock 比网格窄 10dp，展开后贴边一列的文字和图标被横向裁掉。
        val outerPaddingDp = 10f
        val wantedDp = cols * 56f + (cols - 1) * 8f + 16f + handleDp + outerPaddingDp
        return (wantedDp.coerceAtMost(metrics.widthPixels / density * 0.92f) * density).toInt()
    }

    /**
     * 侧栏（左/右纵向）高度：收起与展开**同一个值**，都按「每列个数」适配。
     *
     * 一格按 64dp（图标+间距）算，另加 16dp 容器内边距；上限屏幕 86%。
     */
    private fun sideBarHeightPx(density: Float): Int {
        val metrics = context.resources.displayMetrics
        val perColumn = latestSettings.dragDropFlowGridColumns.coerceIn(2, 15)
        // Compose 侧会用 TextMeasurer 精确量出（含系统字体缩放）的窗口高度，
        // 这里优先用它；还没拿到时按"无标签 54dp / 有标签 76dp"估算。
        val wantedDp = if (sideExpandedHeightDp > 0f) {
            sideExpandedHeightDp
        } else {
            val cellDp = if (latestSettings.dragDropFlowShowLabels) 76f else 54f
            perColumn * cellDp + (perColumn - 1) * 8f + 16f + 60f
        }
        val capDp = (metrics.heightPixels / density) * 0.96f
        return (wantedDp.coerceAtMost(capDp) * density).toInt()
    }

    private fun collapsedBarHeightPx(density: Float): Int {
        val baseDp = if (latestSettings.dragDropFlowShowLabels) 214f else 168f
        return (baseDp * density).toInt()
    }

    /**
     * 记录展开/收起状态。
     *
     * ⚠️ 这里**不再改窗口尺寸**：窗口创建时就固定成"展开尺寸"，
     * 收起/展开只让 Compose 内容在窗口内做尺寸动画（`animateContentSize`）。
     * 之前两种做法（一次性 resize / 逐帧 resize）都会和 Compose 重排互相踩，
     * 表现为展开或收起时"抖一下"。
     */
    fun setBottomBarExpanded(expanded: Boolean) {
        barExpanded = expanded
    }

    /**
     * 「自适应」：按触点位置就近选一条边（仅左 / 右 / 底边参与，环形不参与）。
     *
     * 取到屏幕边缘的三段距离里最小的那条边。
     */
    private fun resolveAutoPosition(x: Float, y: Float): DragDropFlowPosition {
        val metrics = context.resources.displayMetrics
        val toLeft = x
        val toRight = metrics.widthPixels - x
        val toBottom = metrics.heightPixels - y
        return when {
            toBottom <= toLeft && toBottom <= toRight -> DragDropFlowPosition.BOTTOM
            toLeft <= toRight -> DragDropFlowPosition.LEFT
            else -> DragDropFlowPosition.RIGHT
        }
    }

    /** 若配置是 AUTO，就用触点解析出具体边；否则沿用配置。 */
    private fun applyAutoPositionIfNeeded(x: Float, y: Float) {
        if (latestSettings.dragDropFlowPosition != DragDropFlowPosition.AUTO) return
        positionState.value = resolveAutoPosition(x, y)
    }

    /**
     * 「动态追踪」：拖动过程中持续判断最近的边，就近切换面板（其它隐藏）。
     *
     * 只在位置=自适应且开关打开时生效；带 24dp 迟滞，避免边界来回抖。
     */
    /** 切边过渡：A 隐藏 → 等待 transitionMs → B 出现。 */
    private var pendingEdgeSwitch: Runnable? = null
    private var pendingEdgeTarget: DragDropFlowPosition? = null

    private fun cancelPendingEdgeSwitch() {
        pendingEdgeSwitch?.let { mainHandler.removeCallbacks(it) }
        pendingEdgeSwitch = null
        pendingEdgeTarget = null
    }

    private fun hidePanelForSwitch() {
        if (!visibleState.value) return
        visibleState.value = false
        hubExpandedState.value = false
        currentHoveredId = null
        dragPositionState.value = null
        // 预览窗不在这里销毁（重建 Compose 视图较重，过渡区来回划会卡），
        // 换边时由 applyPendingEdgeSwitch 把它挪到新边即可。
    }

    private fun showPanel() {
        if (visibleState.value) return
        visibleState.value = true
        attachOrUpdatePreviewWindow(positionState.value)
    }

    /** 等过渡时长结束，把目标边的面板显示出来。 */
    private fun applyPendingEdgeSwitch() {
        val target = pendingEdgeTarget ?: return
        pendingEdgeSwitch = null
        pendingEdgeTarget = null
        if (!isExpanded) return
        positionState.value = target
        hubExpandedState.value = false
        // 旧面板的悬停/命中全部作废，避免切边后残留高亮或误落点。
        currentHoveredId = null
        dragPositionState.value = null
        dragAnchorState.value = null
        runCatching {
            composeView?.let {
                windowManager.updateViewLayout(it, getActiveLayoutParams(target))
            }
        }
        if (latestSettings.dragDropFlowExpandByDefault) setBottomBarExpanded(true)
        // 预览窗位置是按边算的：换边后必须重算，否则一直停在初始那条边上。
        attachOrUpdatePreviewWindow(target)
        showPanel()
    }

    /**
     * 「自适应」的边解析 + 「动态追踪」+ 过渡区/过渡时长。
     *
     * - 过渡区（可关）：最近边与次近边的距离差 < 56dp 时不显示任何流转栏；
     * - 切边：先把 A 隐藏，等 `transitionMs` 再把 B 显示出来；
     * - 开「动态追踪」才会在拖动中换边，否则只认起始触点所在的那条边。
     */
    /** 触点是否落在当前展开的**实际栏体**上（窗口坐标 → 屏幕坐标）。 */
    private fun isPointInsideBar(x: Float, y: Float): Boolean {
        val bar = barBounds ?: return false
        val view = composeView ?: return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        // 只留 8dp 容差。之前和 Compose 的枢纽热区共用 96dp，AUTO 手指移出栏体后仍被
        // 当成“在面板上”而一直跳过就近边判断，切边/恢复都不会发生。
        val slop = 8f * context.resources.displayMetrics.density
        return x >= loc[0] + bar.left - slop && x < loc[0] + bar.right + slop &&
            y >= loc[1] + bar.top - slop && y < loc[1] + bar.bottom + slop
    }

    /** 触点是否落在当前面板窗口内（窗口坐标 → 屏幕坐标）。 */
    private fun isPointInsidePanelWindow(x: Float, y: Float): Boolean {
        val view = composeView ?: return false
        if (view.width <= 0 || view.height <= 0) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return x >= loc[0] && x < loc[0] + view.width &&
            y >= loc[1] && y < loc[1] + view.height
    }

    private fun updateAutoEdgeForPoint(x: Float, y: Float) {
        if (latestSettings.dragDropFlowPosition != DragDropFlowPosition.AUTO) return
        // ⚠️ 已经展开且在**面板窗口内**拖动时，不做判边/切边/过渡区隐藏：
        // 底栏横跨整屏，手指拖到它左右两端时"最近边"会变成左/右边，
        // 于是面板被切走/隐藏，看起来就是"在面板里拖到两侧就自动收起"。
        // 面板内的操作（悬停、滚动、落点）一律优先于边缘自适应。
        val fullScreenTracking = latestSettings.dragDropFlowPosition == DragDropFlowPosition.AUTO &&
            latestSettings.dragDropFlowAutoTrack
        val insidePanel = if (fullScreenTracking) isPointInsideBar(x, y) else isPointInsidePanelWindow(x, y)
        if (isExpanded && insidePanel) {
            cancelPendingEdgeSwitch()
            if (!visibleState.value) showPanel()
            return
        }
        val metrics = context.resources.displayMetrics
        val dLeft = x
        val dRight = metrics.widthPixels - x
        val dBottom = metrics.heightPixels - y
        val sorted = listOf(dLeft, dRight, dBottom).sorted()
        val bandPx = 56f * metrics.density

        if (latestSettings.dragDropFlowTransitionZone && sorted[1] - sorted[0] < bandPx) {
            cancelPendingEdgeSwitch()
            hidePanelForSwitch()
            return
        }

        val nearest = when {
            dBottom <= dLeft && dBottom <= dRight -> DragDropFlowPosition.BOTTOM
            dLeft <= dRight -> DragDropFlowPosition.LEFT
            else -> DragDropFlowPosition.RIGHT
        }
        val current = positionState.value
        val canSwitch = latestSettings.dragDropFlowAutoTrack &&
            current != DragDropFlowPosition.RING

        if (canSwitch && nearest != current) {
            if (pendingEdgeTarget != nearest) {
                cancelPendingEdgeSwitch()
                hidePanelForSwitch()
                pendingEdgeTarget = nearest
                val delayMs = latestSettings.dragDropFlowTransitionMs.toLong().coerceIn(0L, 1000L)
                val runnable = Runnable { applyPendingEdgeSwitch() }
                pendingEdgeSwitch = runnable
                mainHandler.postDelayed(runnable, delayMs)
            }
            return
        }

        // 不需要换边（或已回到当前边）：取消待定切换并确保显示。
        cancelPendingEdgeSwitch()
        showPanel()
    }

    private fun expandToActiveRegion() {
        val view = composeView ?: return
        // 先停掉尺寸动画：它每帧都会改写 layoutParams，和新参数互相打架会抖。
        barSizeAnimator?.cancel()
        barSizeAnimator = null
        val activeParams = getActiveLayoutParams(positionState.value)
        runCatching { windowManager.updateViewLayout(view, activeParams) }
        attachOrUpdatePreviewWindow(positionState.value)
        isExpanded = true
    }

    private fun collapseToAnchor() {
        // 停下来不及跑完的尺寸动画，避免它随后又把窗口改大一点、造成"收起后又抖一下"。
        barSizeAnimator?.cancel()
        barSizeAnimator = null
        detachPreviewWindow()
        val view = composeView ?: return
        val anchor = anchorParams ?: return
        if (isExpanded) {
            runCatching { windowManager.updateViewLayout(view, anchor) }
            isExpanded = false
        }
    }

    @android.annotation.SuppressLint("RtlHardcoded")
    private fun getPreviewLayoutParams(position: DragDropFlowPosition): WindowManager.LayoutParams {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val sizePx = (116 * density).toInt()
        val screenWidth = metrics.widthPixels.coerceAtLeast(sizePx)
        val screenHeight = metrics.heightPixels.coerceAtLeast(sizePx)
        val horizontalFraction = when (position) {
            DragDropFlowPosition.LEFT -> 0.70f
            DragDropFlowPosition.RIGHT -> 0.30f
            else -> 0.50f
        }
        val verticalFraction = when (position) {
            DragDropFlowPosition.LEFT, DragDropFlowPosition.RIGHT -> 0.25f
            else -> 0.33f
        }
        val targetX = (screenWidth * horizontalFraction - sizePx / 2f).toInt()
            .coerceIn(0, (screenWidth - sizePx).coerceAtLeast(0))
        val targetY = (screenHeight * verticalFraction - sizePx / 2f).toInt()
            .coerceIn(0, (screenHeight - sizePx).coerceAtLeast(0))

        return WindowManager.LayoutParams(
            sizePx,
            sizePx,
            OverlayWindowTypes.overlayWindowType(context),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "XG:drag-action-preview"
            gravity = Gravity.TOP or Gravity.LEFT
            x = targetX
            y = targetY
        }
    }

    private fun attachOrUpdatePreviewWindow(position: DragDropFlowPosition) {
        if (position == DragDropFlowPosition.RING) {
            detachPreviewWindow()
            return
        }
        val params = getPreviewLayoutParams(position)
        val existing = previewComposeView
        if (existing != null) {
            runCatching { windowManager.updateViewLayout(existing, params) }
            return
        }
        val overlayContext = OverlayCompose.themedContext(context)
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, owner).apply {
            visibility = View.VISIBLE
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent {
                OverlayAwareModuleTheme {
                    val activeHoveredItem = if (visibleState.value && positionState.value != DragDropFlowPosition.RING) {
                        val id = hoveredIdState.value
                        if (id != null && id != "__cancel__" && id != "__restore__") {
                            itemsState.value.firstOrNull { it.id == id }
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                    DragActionPreviewBubble(item = activeHoveredItem)
                }
            }
        }
        val added = previewAttachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(windowManager),
            view,
            params,
        )
        if (!added) {
            OverlayCompose.clearViewTreeOwners(view)
            owner.destroy()
            return
        }
        previewComposeView = view
        previewComposeOwner = owner
    }

    private fun detachPreviewWindow() {
        val view = previewComposeView
        val owner = previewComposeOwner
        previewComposeView = null
        previewComposeOwner = null
        if (view != null) {
            previewAttachment.detach()
            OverlayCompose.teardownOverlayCompose(view, owner)
        }
    }

    /**
     * 手指是否停在「操作」枢纽上。
     *
     * 停在上面满 [HUB_DWELL_MS] 就把整列换成动作菜单；离开或本次拖拽结束都要把计时取消，
     * 否则下一次拖拽会带着上一次的展开状态进来。
     */
    private fun handleHubHover(active: Boolean) {
        if (!visibleState.value || hubExpandedState.value) return
        if (!active) {
            cancelDwell()
            return
        }
        if (dwellJob?.isActive == true) return
        dwellJob = scope.launch {
            delay(HUB_DWELL_MS)
            if (visibleState.value && !hubExpandedState.value && actionItems.isNotEmpty()) {
                hubExpandedState.value = true
                currentHoveredId = null
                itemsState.value = actionItems
            }
        }
    }

    private fun cancelDwell() {
        dwellJob?.cancel()
        dwellJob = null
    }

    private fun cancelSourceWatchdog() {
        sourceWatchdog?.let(mainHandler::removeCallbacks)
        sourceWatchdog = null
    }

    /**
     * 拖拽活动续期：只要还有 ACTION_DRAG_LOCATION/ENTERED/EXITED 等事件，
     * 就把“漏发 ENDED”的兜底恢复往后推。固定 15 秒计时会把正在长拖的侧边栏源提前 restore。
     */
    private fun noteSourceDragActivity() {
        if (sourceWatchdog != null) {
            sourceWatchdogLastActivityMs = SystemClock.uptimeMillis()
        }
    }

    /** 收起动作菜单，整列换回「枢纽 + 用户目标」。 */
    private fun collapseHub() {
        cancelDwell()
        if (!hubExpandedState.value) return
        hubExpandedState.value = false
        currentHoveredId = null
        if (visibleState.value) {
            itemsState.value = dockItems
        }
    }

    private fun actionItem(
        id: String,
        titleRes: Int,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        /** null = 用主题强调色（内置操作统一色调，避免"花红柳绿"）。 */
        tint: Color? = null,
    ) = DragDropFlowItem(
        id = id,
        title = context.getString(titleRes),
        iconVector = icon,
        iconTintColor = tint,
        isAction = true,
    )

    private fun actionDrawableItem(
        id: String,
        titleRes: Int,
        iconRes: Int,
        tint: Color? = null,
    ) = DragDropFlowItem(
        id = id,
        title = context.getString(titleRes),
        iconDrawableRes = iconRes,
        iconTintColor = tint,
        isAction = true,
    )

    private fun handleConversionHover(targetId: String?) {
        if (targetId != "convert_to_image" && targetId != "convert_to_text") {
            conversionHoverJob?.cancel()
            conversionHoverJob = null
            if (!isConverting) {
                conversionLockedUntilExit = false
                // 手指已经离开转换格：下一次落到格上松手，恢复「直接转/分享」的原有语义。
                convertCellConsumedByTap = false
            }
            return
        }
        if (isConverting || conversionLockedUntilExit) return
        if (conversionHoverJob != null) return
        conversionHoverJob = scope.launch(Dispatchers.Main) {
            try {
                delay(500)
                if (currentHoveredId == targetId && !isConverting && !conversionLockedUntilExit) {
                    conversionLockedUntilExit = true
                    performContentConversion(targetId)
                }
            } finally {
                conversionHoverJob = null
            }
        }
    }

    /**
     * 第二根手指轻点：在当前拖拽内容上做一次图文反向转换（继续拖着，不结束本次拖拽）。
     *
     * 与悬停路径共用 [performContentConversion]，但它把「悬停计时」和「松手直接转」两条旧路径
     * 都先按住：否则主指恰好停在转换格上时，500ms 悬停会立刻转回去，松手还会再执行一次 drop。
     *
     * @return true = 已受理（转换在后台进行）；false = 当前不可转换 / 正在转换 / 冷却中。
     */
    fun toggleContentConversion(): Boolean {
        val clip = internalDragClip ?: return false
        if (!visibleState.value || isConverting) return false
        if (conversionJob?.isActive == true) return false
        if (android.os.SystemClock.uptimeMillis() < conversionCooldownUntil) return false
        val desc = clip.description ?: return false
        val hasImage = desc.hasMimeType("image/*")
        val hasText = desc.hasMimeType("text/*") ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        val targetId = DragConversionPolicy.targetFor(hasImage = hasImage, hasText = hasText) ?: return false
        if (targetId == DragConversionPolicy.CONVERT_TO_TEXT &&
            (0 until clip.itemCount).none { index -> clip.getItemAt(index).uri != null }
        ) {
            // 纯文字描述图片的 ClipData 没有 URI：不提前拦下就会"点了没反应"。
            Toast.makeText(context, R.string.drag_drop_flow_toast_image_unreadable, Toast.LENGTH_SHORT).show()
            return false
        }

        // 主指可能正压在转换格上：先撤掉悬停计时并上锁，避免 500ms 后又被悬停路径转一次。
        conversionHoverJob?.cancel()
        conversionHoverJob = null
        conversionLockedUntilExit = true
        convertCellConsumedByTap = true
        Toast.makeText(
            context,
            if (targetId == DragConversionPolicy.CONVERT_TO_TEXT) {
                R.string.drag_drop_flow_converting_to_text
            } else {
                R.string.drag_drop_flow_converting_to_image
            },
            Toast.LENGTH_SHORT,
        ).show()
        EdgeDiag.log(DIAG_TAG, "extra tap conversion target=$targetId")

        val serial = contentDragSerial
        conversionJob?.cancel()
        conversionJob = scope.launch(Dispatchers.Main) {
            try {
                performContentConversion(targetId)
            } finally {
                if (serial == contentDragSerial) conversionJob = null
            }
        }
        return true
    }

    private suspend fun performContentConversion(targetId: String) {
        val clip = internalDragClip ?: return
        isConverting = true
        try {
            when (targetId) {
                DragConversionPolicy.CONVERT_TO_IMAGE -> {
                    val text = withContext(Dispatchers.IO) {
                        (0 until clip.itemCount).mapNotNull {
                            clip.getItemAt(it).coerceToText(context)?.toString()
                        }.filter { it.isNotBlank() }.joinToString("\n")
                    }
                    if (text.isBlank()) {
                        Toast.makeText(context, R.string.drag_drop_flow_toast_text_unreadable, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val bitmap = withContext(Dispatchers.IO) { DragTextImageRenderer.render(text) }
                    if (bitmap == null) {
                        Toast.makeText(context, R.string.drag_drop_flow_toast_image_generate_failed, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val uri = ScreenshotStorage.createShareUri(context, bitmap)
                    if (uri == null) {
                        Toast.makeText(context, R.string.drag_drop_flow_toast_image_generate_failed, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val newClip = ClipData.newUri(context.contentResolver, "image", uri)
                    internalDragClip = newClip
                    releaseTapDropSuppressionIfFingerLeftConvertCell()
                    conversionCooldownUntil = android.os.SystemClock.uptimeMillis() + 650L
                    val newActions = buildActionItems(hasImage = true, allowConvert = true)
                    actionItems = newActions
                    dockItems = buildDockItems(hasImage = true, hasText = false, hasFile = false, actions = newActions, allowConvert = true)
                    itemsState.value = if (hubExpandedState.value) newActions else dockItems
                    triggerConversionHaptic()
                    Toast.makeText(context, R.string.drag_drop_flow_toast_converted_to_image, Toast.LENGTH_SHORT).show()
                    DragFlowSession.updateDragShadow(newClip, bitmap)
                    onContentConverted?.invoke(newClip, bitmap)
                }
                DragConversionPolicy.CONVERT_TO_TEXT -> {
                    val uri = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.firstOrNull()
                    if (uri == null) {
                        Toast.makeText(context, R.string.drag_drop_flow_toast_image_unreadable, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val bitmap = decodeBitmapFromUri(uri)
                    if (bitmap == null) {
                        Toast.makeText(context, R.string.drag_drop_flow_toast_image_unreadable, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val recognizedText = withContext(Dispatchers.IO) {
                        runCatching { com.slideindex.app.ocr.MlKitTextRecognizer.recognize(bitmap) }.getOrNull()
                    }
                    if (recognizedText.isNullOrBlank()) {
                        Toast.makeText(context, R.string.drag_drop_flow_convert_empty, Toast.LENGTH_SHORT).show()
                        return
                    }
                    val newClip = ClipData.newPlainText("text", recognizedText)
                    internalDragClip = newClip
                    releaseTapDropSuppressionIfFingerLeftConvertCell()
                    conversionCooldownUntil = android.os.SystemClock.uptimeMillis() + 650L
                    val newActions = buildActionItems(hasImage = false, allowConvert = true)
                    actionItems = newActions
                    dockItems = buildDockItems(hasImage = false, hasText = true, hasFile = false, actions = newActions, allowConvert = true)
                    itemsState.value = if (hubExpandedState.value) newActions else dockItems
                    triggerConversionHaptic()
                    Toast.makeText(context, R.string.drag_drop_flow_toast_converted_to_text, Toast.LENGTH_SHORT).show()
                    DragFlowSession.updateDragShadow(newClip, null)
                    onContentConverted?.invoke(newClip, null)
                }
            }
        } finally {
            isConverting = false
        }
    }

    /**
     * 转换成功后，主指已经不在转换格上时，解除这次轻点留下的两道闸门：
     * 松手不再执行「直接转/分享」的抑制、以及悬停路径的锁定。
     *
     * 主指还压着转换格时必须保留，否则轻微抖动后悬停会立刻转回去、松手还会二次执行。
     */
    private fun releaseTapDropSuppressionIfFingerLeftConvertCell() {
        if (DragConversionPolicy.isConversionTarget(currentHoveredId)) return
        convertCellConsumedByTap = false
        conversionLockedUntilExit = false
    }

    private fun triggerConversionHaptic() {
        if (!hapticEnabledState.value) return
        val view = composeView ?: return
        // 用 View 的 HapticFeedbackConstants（线性马达的清脆反馈），不要用 Vibrator 原始脉冲
        // —— 后者在真机上就是"嗡"的一声长震，用户能明显分辨。
        com.slideindex.app.util.HapticHelper.longPress(view, latestSettings)
    }

    /**
     * 内置动作图标配色：跟随主题返回 null；彩色模式用动作自己的默认色；
     * 指定色则所有内置动作都用同一个颜色。
     * Dock 里的转换项和「操作」菜单里的动作必须共用这一处，否则会出现同屏异色。
     */
    private fun dragFlowActionTint(defaultArgb: Long): Color? {
        val mode = latestSettings.dragDropFlowActionTint
        return when (mode) {
            com.slideindex.app.settings.DragDropFlowActionTint.FOLLOW_THEME -> null
            com.slideindex.app.settings.DragDropFlowActionTint.MULTI_COLOR -> Color(defaultArgb)
            else -> Color(mode)
        }
    }

    /**
     * 收起态列表。
     *
     * - 开关关着：`[操作枢纽] + 用户目标`，内置动作留给枢纽的展开态；
     * - 开关打开：`内置动作 + 用户目标`，动作本身就是一级入口，不再需要枢纽；
     * - 文件拖拽没有动作菜单（[actions] 为空），两种开关下都只有用户目标。
     */
    private fun buildDockItems(
        hasImage: Boolean,
        hasText: Boolean,
        hasFile: Boolean,
        actions: List<DragDropFlowItem>,
        allowConvert: Boolean = false,
    ): List<DragDropFlowItem> {
        val targets = buildTargetItems(hasImage = hasImage, hasText = hasText, hasFile = hasFile)
        val convertItem = if (!allowConvert) {
            null
        } else if (hasText) {
            actionDrawableItem(
                "convert_to_image",
                R.string.drag_drop_flow_action_text_to_image,
                R.drawable.ic_text_image_convert_24,
                dragFlowActionTint(0xFF009688L),
            )
        } else if (hasImage) {
            actionDrawableItem(
                "convert_to_text",
                R.string.drag_drop_flow_action_convert_to_text,
                R.drawable.ic_text_image_convert_24,
                dragFlowActionTint(0xFF009688L),
            )
        } else null

        // 默认展开时必然是网格形态，内置操作必须平铺（设置项会被禁用并显示为开）。
        val inlineActions = latestSettings.dragDropFlowActionsInline ||
            latestSettings.dragDropFlowExpandByDefault
        if (!DragDropFlowLayoutPolicy.shouldKeepHub(hasImage, hasText, inlineActions)) {
            return actions + targets
        }
        return listOfNotNull(
            convertItem,
            DragDropFlowItem(
                id = DRAG_DROP_FLOW_HUB_ID,
                title = context.getString(R.string.drag_drop_flow_hub),
                iconVector = Icons.Default.MoreVert,
                iconTintColor = Color(0xFF5F6368),
            )
        ) + targets
    }

    /**
     * 动作菜单。顺序与设置里的目标无关，保证两次拖拽之间不会跳位。
     *
     * 开关打开时整列会直接平铺到流转栏上：底栏一屏大约只放得下 5 格，
     * 所以把「分词 / 钉住」这两个别处没有入口的动作排在最前，别让它们落进滚动区。
     */
    private fun buildActionItems(hasImage: Boolean, allowConvert: Boolean = false): List<DragDropFlowItem> {
        /** 共用配色规则；彩色模式用动作自己的颜色，否则用统一色（null = 跟随主题）。 */
        fun tintOf(defaultArgb: Long): Color? = dragFlowActionTint(defaultArgb)

        val base = if (hasImage) {
            listOfNotNull(
                if (allowConvert) actionDrawableItem("convert_to_text", R.string.drag_drop_flow_action_convert_to_text, R.drawable.ic_text_image_convert_24, tintOf(0xFF009688L)) else null,
                actionDrawableItem("segment_image", R.string.drag_drop_flow_action_segment, R.drawable.ic_drag_flow_segment_24, tintOf(0xFF3F51B5L)),
                actionItem("copy_image", R.string.drag_drop_flow_target_copy_image, DragFlowIcons.Copy, tintOf(0xFF4CAF50L)),
                // 短按 = 临时保存（5 分钟后自动删除）；同一坐标停住再松手 = 长久保存。
                actionDrawableItem("save_image", R.string.drag_drop_flow_action_save_image, R.drawable.ic_drag_flow_save_image_24, tintOf(0xFF795548L)),
                // 直接拿拖进来的图片进内置编辑器（不弹系统相册）。
                actionDrawableItem("edit_image", R.string.drag_drop_flow_action_edit_image, R.drawable.ic_drag_flow_edit_image_24, tintOf(0xFF607D8BL)),
                actionDrawableItem("search_image", R.string.drag_drop_flow_action_search, R.drawable.ic_drag_flow_image_search_24, tintOf(0xFF2196F3L)),
                actionItem("system_share_image", R.string.drag_drop_flow_target_share_image, DragFlowIcons.Share, tintOf(0xFFFF9800L)),
                actionItem("pin_image", R.string.drag_drop_flow_action_pin, DragFlowIcons.Pin, tintOf(0xFFE91E63L)),
            )
        } else {
            listOfNotNull(
                if (allowConvert) actionDrawableItem("convert_to_image", R.string.drag_drop_flow_action_text_to_image, R.drawable.ic_text_image_convert_24, tintOf(0xFF009688L)) else null,
                actionDrawableItem("segment_text", R.string.drag_drop_flow_action_segment, R.drawable.ic_drag_flow_segment_24, tintOf(0xFF3F51B5L)),
                actionItem("pin_text", R.string.drag_drop_flow_action_pin, DragFlowIcons.Pin, tintOf(0xFFE91E63L)),
                actionItem("search_text", R.string.drag_drop_flow_action_search, DragFlowIcons.Search, tintOf(0xFF2196F3L)),
                actionItem("copy_text", R.string.drag_drop_flow_target_copy_text, DragFlowIcons.Copy, tintOf(0xFF4CAF50L)),
                actionItem("translate_text", R.string.drag_drop_flow_target_translate, DragFlowIcons.Translate, tintOf(0xFF9C27B0L)),
                actionItem("system_share_text", R.string.drag_drop_flow_target_share_text, DragFlowIcons.Share, tintOf(0xFFFF9800L)),
            )
        }
        // 用户在「流转栏预览」里排过序就按它显示；没排过的动作保持默认位次、排在后面。
        val order = latestSettings.dragDropFlowActionOrder
        if (order.isEmpty()) return base
        return base.sortedBy { item ->
            order.indexOf(item.id).let { if (it < 0) Int.MAX_VALUE else it }
        }
    }

    private fun buildTargetItems(hasImage: Boolean, hasText: Boolean, hasFile: Boolean): List<DragDropFlowItem> {
        val list = mutableListOf<DragDropFlowItem>()

        if (hasImage) {
            // 图片：这里只放用户配置的图搜/分享引擎。复制、分享、以图搜图是内置动作，
            // 开关关着时收在「操作」菜单里，开着时由 buildDockItems 平铺到前面。
            for (engine in SearchEngineStore.imageFlowEngines(latestSettings.searchEngines)) {
                if (engine.targetPackage.isNullOrBlank()) continue
                // 图片目标：优先「应用当前图标」（图标库/主题一改立刻跟），取不到才退回引擎快照。
                // 旧主题快照不该再赢过当前图标——用户恢复默认图标后看到的仍是旧图就是这个原因。
                val livePkgIcon = engine.targetPackage
                    ?.takeIf { it.isNotBlank() }
                    ?.let { pkg ->
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks
                            .iconOverrideBitmap?.invoke(context, pkg, 96)
                            ?: runCatching {
                                context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96)
                            }.getOrNull()
                    }
                val icon = livePkgIcon ?: resolveSearchEngineBitmap(context, engine)
                if (icon != null) {
                    list.add(
                        DragDropFlowItem(
                            id = "image_engine_${engine.id}",
                            title = engine.name,
                            iconBitmap = icon,
                        )
                    )
                }
            }
        } else if (hasFile) {
            // 通用文件/音频流转项：动态读取用户配置的文件分享引擎
            val engines = SearchEngineStore.fileSharePanelEngines(latestSettings.searchEngines)
            for (engine in engines) {
                if (engine.targetPackage == null) continue
                val icon = resolveSearchEngineBitmap(context, engine)
                if (icon != null) {
                    list.add(
                        DragDropFlowItem(
                            id = "file_engine_${engine.id}",
                            title = engine.name,
                            iconBitmap = icon,
                        )
                    )
                }
            }

            // 系统分享文件
            list.add(
                DragDropFlowItem(
                    id = "system_share_file",
                    title = context.getString(R.string.drag_drop_flow_target_share_file),
                    iconVector = DragFlowIcons.Share,
                    iconTintColor = Color(0xFFFF9800),
                )
            )
        } else {
            // 文本：只放用户在「文字搜索引擎」页配置的命令（独立副本，按卡内顺序）。
            // 复制、翻译、分享、分词同样是内置动作，开关关着时收在「操作」菜单里。
            for (engine in latestSettings.dragFlowTextEngines.sortedBy { it.sortOrder }) {
                // 副本只保存 id 与顺序；名字/图标取全局引擎的**当前值**。
                // 以前副本把 icon 字段也一起拷死了，在「文字搜索引擎」页换完图标，
                // 拖拽栏仍然显示旧图（用户实测）。
                val live = latestSettings.searchEngines.firstOrNull { it.id == engine.id } ?: engine
                val icon = resolveSearchEngineBitmap(context, live)
                list.add(
                    DragDropFlowItem(
                        id = "engine_${engine.id}",
                        title = live.name,
                        iconBitmap = icon,
                        iconVector = if (icon == null) DragFlowIcons.Search else null,
                        iconTintColor = Color(0xFF2196F3),
                    )
                )
            }
        }

        return list
    }

    private fun processDrop(targetId: String, clipData: ClipData) {
        // 松手这一刻的手势语义：在同一坐标停住够久、且落的就是成立时那格 → 按"长按"处理（小窗）。
        val longPressed = holdArmed && targetId == holdTargetId
        // 自家源有完整内容时，"落在转换格上"就是一次真正的转换（转换后流转栏继续可用），
        // 不能走下面那条只给系统拖拽用的一次性副作用分支。
        if (internalDragClip != null && DragConversionPolicy.isConversionTarget(targetId)) {
            scope.launch(Dispatchers.Main) {
                performContentConversion(targetId)
                conversionCooldownUntil = android.os.SystemClock.uptimeMillis() + 650L
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            val item = clipData.getItemAt(0) ?: return@launch
            val uri = item.uri
            // 纯文本优先，其次 HTML（网页 / 部分编辑器只给 htmlText）。两者都没有时 text 为 null，
            // 下面引擎分支会明确提示，而不是静默什么都不做。
            val text = item.text?.toString()?.takeIf { it.isNotBlank() }
                ?: item.htmlText?.takeIf { it.isNotBlank() }

            withContext(Dispatchers.Main) {
                when {
                    // 系统拖拽落到「提取文字 / 转图片」：拖拽期间只有 ClipDescription、没有内容，
                    // 所以转换只能在落格这一刻做。不接这两个分支，那两格就是"点了没反应"的死按钮。
                    targetId == DragConversionPolicy.CONVERT_TO_TEXT &&
                        internalDragClip == null && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        } else {
                            val recognized = withContext(Dispatchers.IO) {
                                runCatching {
                                    com.slideindex.app.ocr.MlKitTextRecognizer.recognize(bitmap)
                                }.getOrNull()
                            }
                            if (recognized.isNullOrBlank()) {
                                Toast.makeText(context, R.string.drag_drop_flow_convert_empty, Toast.LENGTH_SHORT).show()
                            } else {
                                com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                                    context,
                                    recognized,
                                    com.slideindex.app.clipboard.ClipboardSourceKind.PICKED,
                                )
                                Toast.makeText(context, R.string.drag_drop_flow_toast_converted_to_text, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    targetId == DragConversionPolicy.CONVERT_TO_IMAGE &&
                        internalDragClip == null && !text.isNullOrBlank() -> {
                        val rendered = withContext(Dispatchers.IO) { DragTextImageRenderer.render(text) }
                        if (rendered == null) {
                            Toast.makeText(context, R.string.drag_drop_flow_toast_image_generate_failed, Toast.LENGTH_SHORT).show()
                        } else {
                            // 系统拖拽换不了拖拽载荷，转换只能做成「一次结果交付」：
                            // 文字→图片必须把图放进剪贴板，否则只是存了个没人用的临时文件。
                            com.slideindex.app.overlay.panels.PanelStashWriteHooks
                                .copyImage?.invoke(context, rendered)
                            Toast.makeText(
                                context,
                                R.string.drag_drop_flow_toast_converted_to_image,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    targetId == "builtin_image_search" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap != null) {
                            com.slideindex.app.overlay.panels.PanelRuntimeHooks.showImageSearchPanel?.invoke(context, bitmap)
                        } else {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                    targetId.startsWith("image_engine_") && uri != null -> {
                        val engineId = targetId.removePrefix("image_engine_")
                        val engine = SearchEngineStore.imageFlowEngines(latestSettings.searchEngines)
                            .find { it.id == engineId }
                        val bitmap = decodeBitmapFromUri(uri)
                        if (engine != null && bitmap != null) {
                            val launched = com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchImageShareSearch?.invoke(
                                context,
                                engine,
                                bitmap,
                                latestSettings.searchEngines,
                                longPressed,
                            ) == true
                            if (!launched) {
                                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_launch_failed), Toast.LENGTH_SHORT).show()
                            }
                        } else if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                    targetId.startsWith("file_engine_") && uri != null -> {
                        val engineId = targetId.removePrefix("file_engine_")
                        val engines = SearchEngineStore.fileSharePanelEngines(latestSettings.searchEngines)
                        val engine = engines.find { it.id == engineId }
                        val pkg = engine?.targetPackage
                        if (pkg != null) {
                            val forwarded = stageForForward(uri)
                            if (forwarded == null) {
                                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_file_unreadable), Toast.LENGTH_SHORT).show()
                            } else {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = forwarded.intentType
                                    putExtra(Intent.EXTRA_STREAM, forwarded.uri)
                                    this.clipData = forwarded.clipData
                                    val act = engine.targetActivity
                                    if (!act.isNullOrBlank()) {
                                        component = android.content.ComponentName(pkg, act)
                                    } else {
                                        setPackage(pkg)
                                    }
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startShare(sendIntent, context.getString(R.string.drag_drop_flow_target_share_file))
                            }
                        }
                    }
                    targetId == "system_share_file" && uri != null -> {
                        val forwarded = stageForForward(uri)
                        if (forwarded == null) {
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_file_unreadable), Toast.LENGTH_SHORT).show()
                        } else {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = forwarded.intentType
                                putExtra(Intent.EXTRA_STREAM, forwarded.uri)
                                this.clipData = forwarded.clipData
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startChooser(intent, context.getString(R.string.drag_drop_flow_target_share_file))
                        }
                    }
                    targetId == "copy_image" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap != null) {
                            com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyImage?.invoke(context, bitmap)
                        } else {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                    targetId == "save_image" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        } else {
                            // 长按（同一坐标停住）→ 长久保存；否则临时保存 5 分钟。
                            val saved = if (longPressed) {
                                com.slideindex.app.overlay.screenshot.DragFlowImageSaver.savePermanently(context, bitmap)
                            } else {
                                com.slideindex.app.overlay.screenshot.DragFlowImageSaver.saveTemporarily(context, bitmap)
                            }
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (!saved) {
                                        R.string.drag_drop_flow_toast_image_unreadable
                                    } else if (longPressed) {
                                        R.string.drag_drop_flow_toast_image_saved
                                    } else {
                                        R.string.drag_drop_flow_toast_image_saved_temporary
                                    },
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    targetId == "edit_image" && uri != null -> {
                        // 直接拿拖进来的图片进内置图片编辑器（等价于「库→内置动作→相册图片编辑」，
                        // 只是不再弹系统相册挑图）。编辑器启动统一走宿主桥，
                        // 与文件浏览器/取词面板进编辑器同一条路。
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        } else {
                            val launched = com.slideindex.app.overlay.filebrowser.FileBrowserHostCalls
                                .launchImageEditor(context, bitmap)
                            EdgeDiag.log(DIAG_TAG, "edit_image launched=$launched")
                            if (!launched) {
                                handleImageDecodeFailure { processDrop(targetId, clipData) }
                            }
                        }
                    }
                    targetId == "system_share_image" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap != null) {
                            val shareUri = com.slideindex.app.overlay.panels.PanelRuntimeHooks.createShareImageUri?.invoke(context, bitmap)
                            if (shareUri != null) {
                                ShareSheetLauncher.share(
                                    context = context,
                                    payload = ShareSheetPayload.Image(shareUri, "image/*"),
                                    // 流转载具是全屏浮窗：不收起的话目标 App 会被它盖住。
                                    dismissSource = { collapseToAnchor() },
                                )
                            }
                        } else {
                            // 以前这里完全静默：图片解不出来时用户只看到"没反应"。
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                    targetId.startsWith("engine_") && !text.isNullOrBlank() -> {
                        val engineId = targetId.removePrefix("engine_")
                        val engine = latestSettings.dragFlowTextEngines.find { it.id == engineId }
                        if (engine != null) {
                            // 统一走 launchText：「分享到 App」的引擎由它转去 launchTextShare。
                            // 这里再自己判断 engineType 就会再次漏掉分享类（历史 bug：拖到 QQ 松手没反应）。
                            // longPressed = 在同一坐标停住够久，交给「应用启动方式」决定这次全屏还是小窗。
                            val launched = com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchTextSearchWithLongPress
                                ?.invoke(context, engine, text, latestSettings, longPressed) == true
                            EdgeDiag.log(
                                DIAG_TAG,
                                "engine id=${engine.id} type=${engine.engineType} " +
                                    "pkg=${engine.targetPackage} launched=$launched",
                            )
                        } else {
                            EdgeDiag.log(DIAG_TAG, "engine missing id=$engineId")
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_target_missing), Toast.LENGTH_SHORT).show()
                        }
                    }
                    targetId.startsWith("engine_") -> {
                        // 拖过来的只有 URI 或纯 HTML，没有可交给引擎的文字：明确提示，别静默。
                        EdgeDiag.log(DIAG_TAG, "engine dropped without text id=$targetId")
                        Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_text_unreadable), Toast.LENGTH_SHORT).show()
                    }
                    targetId == "copy_text" && !text.isNullOrBlank() -> {
                        com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                            context,
                            text,
                            com.slideindex.app.clipboard.ClipboardSourceKind.PICKED,
                        )
                        Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_text_copied), Toast.LENGTH_SHORT).show()
                    }
                    targetId == "segment_text" && !text.isNullOrBlank() -> {
                        openWordSegmentation(text)
                    }
                    targetId == "search_text" && !text.isNullOrBlank() -> {
                        // 进我们自己的搜索面板，不要 ACTION_WEB_SEARCH 弹系统窗口。
                        val hostContext = overlayHostContext() ?: context
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks.rememberSearchQuery?.invoke(context, text)
                        if (com.slideindex.app.overlay.panels.PanelRuntimeHooks.showSearchPanelWindow?.invoke(hostContext) != true) {
                            Toast.makeText(context, context.getString(R.string.shortcut_panel_open_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                    targetId == "pin_text" && !text.isNullOrBlank() -> {
                        StashCoordinator.pinTextToScreen(context, text)
                        Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_pinned), Toast.LENGTH_SHORT).show()
                    }
                    targetId == "pin_image" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap != null) {
                            StashCoordinator.pinImageToScreen(context, bitmap)
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_pinned), Toast.LENGTH_SHORT).show()
                        } else {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                    targetId == "search_image" && uri != null -> {
                        // 不直接弹以图搜图：先把图送进搜索面板，由面板决定用哪个图搜引擎。
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        } else {
                            val hostContext = overlayHostContext() ?: context
                            com.slideindex.app.overlay.panels.PanelRuntimeHooks.pushSearchPanelImage?.invoke(bitmap)
                            if (com.slideindex.app.overlay.panels.PanelRuntimeHooks.showSearchPanelWindow?.invoke(hostContext) != true) {
                                com.slideindex.app.overlay.panels.PanelRuntimeHooks.pushSearchPanelImage?.invoke(null)
                                com.slideindex.app.overlay.panels.PanelRuntimeHooks.showImageSearchPanel?.invoke(context, bitmap)
                            }
                        }
                    }
                    targetId == "segment_image" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap == null) {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        } else {
                            segmentImage(bitmap)
                        }
                    }
                    targetId == "translate_text" && !text.isNullOrBlank() -> {
                        // 与取词面板 / 剪贴板智能翻译同一条链路：引擎与「即时翻译」开关都生效；
                        // 选「本地 App」或关掉即时翻译时不会打开取词面板。
                        val hostContext = overlayHostContext() ?: context
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks.translateFromExternalEntry
                            ?.invoke(hostContext, text) { openTextPickPanel(hostContext, it) }
                    }
                    targetId == "system_share_text" && !text.isNullOrBlank() -> {
                        ShareSheetLauncher.share(
                            context = context,
                            payload = ShareSheetPayload.Text(text),
                            dismissSource = { collapseToAnchor() },
                        )
                    }
                    (targetId == "convert_to_image" || targetId == "text_to_image") && !text.isNullOrBlank() -> {
                        val bitmap = DragTextImageRenderer.render(text)
                        if (bitmap != null) {
                            val uri = ScreenshotStorage.createShareUri(context, bitmap)
                            if (uri != null) {
                                ShareSheetLauncher.share(
                                    context = context,
                                    payload = ShareSheetPayload.Image(uri = uri, mimeType = "image/png"),
                                    dismissSource = { collapseToAnchor() },
                                )
                                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_image_generated), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_image_generate_failed), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_image_generate_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                    targetId == "convert_to_text" && uri != null -> {
                        val bitmap = decodeBitmapFromUri(uri)
                        if (bitmap != null) {
                            val recognized = com.slideindex.app.ocr.MlKitTextRecognizer.recognize(bitmap)
                            if (!recognized.isNullOrBlank()) {
                                com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                                    context,
                                    recognized,
                                    com.slideindex.app.clipboard.ClipboardSourceKind.PICKED,
                                )
                                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_text_copied), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, R.string.drag_drop_flow_convert_empty, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            handleImageDecodeFailure { processDrop(targetId, clipData) }
                        }
                    }
                }
            }
        }
    }

    /**
     * 分词：把拖进来的文字直接送进取词面板的分词模式，复用那边现成的词块点选与复制。
     * 走的是和全局取词相同的入口，锚点交给面板自己算（没有手指坐标可用）。
     */
    private fun openWordSegmentation(text: String) {
        val hostContext = overlayHostContext() ?: context
        openTextPickPanel(hostContext, text)
    }

    /**
     * 把一段文字显示进取词结果面板：分词与翻译共用。
     *
     * 翻译会在面板显示后再调 `FloatBallTranslateCoordinator` 往面板里灌译文
     * （`showTranslateLoading` 要求面板已 show），所以这里只负责「先把原文放上面板」。
     */
    private fun openTextPickPanel(hostContext: Context, text: String) {
        val host = com.slideindex.app.overlay.pickresult.PickResultHostAccess.host ?: return
        host.show(
            hostContext,
            hostContext.resources.displayMetrics.widthPixels / 2f,
            hostContext.resources.displayMetrics.heightPixels / 2f,
            result = FloatBallPickResult(
                a11yText = text,
                ocrText = null,
                screenshot = null,
                screenRect = null,
                activeSource = PickResultTextSource.A11Y,
                contentOrigin = PickResultContentOrigin.SCREEN_PICK,
            ),
            PickResultTextMode.WORD_TAP,
        )
    }

    /**
     * 图片分词：先 OCR 出文字，再按文字分词处理。
     * 没有配置/没装 OCR 引擎时直接提示，不去跑一次注定失败的识别。
     */
    private fun segmentImage(bitmap: Bitmap) {
        val appContext = context.applicationContext
        scope.launch {
            val settings = runCatching {
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(appContext)
            }.getOrNull()
            val modelId = settings?.floatBallOcrModelId.orEmpty()
            val installed = modelId.isNotBlank() &&
                runCatching {
                    com.slideindex.app.overlay.panels.PanelRuntimeHooks.isOcrModelInstalled?.invoke(appContext, modelId) == true
                }.getOrDefault(false)
            if (!installed) {
                Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_ocr_unavailable), Toast.LENGTH_SHORT).show()
                return@launch
            }

            val recognized = withContext(Dispatchers.IO) {
                runCatching { com.slideindex.app.overlay.panels.PanelRuntimeHooks.recognizeBitmap?.invoke(appContext, modelId, bitmap) }.getOrNull()
            }
            val text = (recognized as? OcrRecognizeResult.Success)?.text?.trim()
            withContext(Dispatchers.Main) {
                if (text.isNullOrEmpty()) {
                    Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_no_text), Toast.LENGTH_SHORT).show()
                } else {
                    openWordSegmentation(text)
                }
            }
        }
    }

    /** 已落盘、可以安全转交的分享目标。 */
    private data class ForwardFile(
        val uri: Uri,
        val mime: String,
        val clipData: ClipData,
    ) {
        /** Intent 的 type：认不出类型时退回通配符 MIME，跟旧实现一致，别把选择器收窄到一个都匹配不到。 */
        val intentType: String get() = if (mime == "application/octet-stream") "*/*" else mime
    }

    /**
     * 把拖进来的外部 URI 落成本应用缓存文件，再换成自己的 FileProvider URI。
     *
     * 外部 URI（相册 / 文件管理器的 `content://media/...`）的读权限只在来源应用手里，
     * 直接塞进 `EXTRA_STREAM` 转授给第三方时，AMS 会判定“越权转授”并当场抛
     * SecurityException（crash_20261022_213208：`UID 10486 does not have permission
     * to content://media/external_primary/file/1000048190`）。先复制成自己的缓存文件，
     * 再用 FileProvider + ClipData 授权，权限就全在自己手里，接收方也读得到。
     *
     * 返回 null 表示源文件读不出来：调用方应提示失败，而不是硬发一个谁都读不了的 URI。
     */
    private suspend fun stageForForward(uri: Uri): ForwardFile? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolveForwardMime(uri)
            val dir = forwardCacheDir()
            purgeForwardCache(dir)
            val target = newForwardFile(dir, forwardDisplayName(uri, mime))
            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } != null
            }.getOrDefault(false)
            if (!copied || target.length() <= 0L) {
                // 拷一半失败也要清掉，别在缓存里留个半截文件。
                target.delete()
                return@runCatching null
            }
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target,
            )
            ForwardFile(
                uri = shareUri,
                mime = mime,
                clipData = ClipData.newUri(resolver, target.name, shareUri),
            )
        }.onFailure {
            Log.w(TAG, "stage forward failed, uri=$uri", it)
        }.getOrNull()
    }

    /**
     * MIME 必须自己定：目标应用只认 intent 的 `type`。
     *
     * 外部 URI 的 getType 会拿不到结果——没授权时抛 SecurityException，纯数字 ID 的
     * 相册 URI 还会返回 application/octet-stream——所以再按 URI 后缀、显示名后缀兜底。
     */
    private fun resolveForwardMime(uri: Uri): String {
        val declared = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != "*/*" && it != "application/octet-stream" }
        if (declared != null) return declared
        mimeFromExtension(extensionOf(uri.lastPathSegment))?.let { return it }
        mimeFromExtension(extensionOf(queryDisplayName(uri)))?.let { return it }
        return "application/octet-stream"
    }

    private fun mimeFromExtension(extension: String?): String? =
        extension?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }

    private fun extensionOf(raw: String?): String? =
        raw?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() && it.length in 1..8 }

    /**
     * 缓存文件必须带后缀：相册在 Android 14+ 给出的 URI 常常是纯数字 ID
     * （`.../file/1000048190`），没后缀时接收方会把它当成未知文件。
     */
    private fun forwardDisplayName(uri: Uri, mime: String): String {
        val raw = queryDisplayName(uri) ?: uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "drag"
        // 只取末段文件名，别让外部给的名字带出目录分隔符跑到缓存目录外面。
        val base = raw.replace('\\', '/').substringAfterLast('/').trim().ifBlank { "drag" }
        if (extensionOf(base) != null) return base
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        return "$base.$extension"
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun newForwardFile(dir: File, displayName: String): File {
        val candidate = File(dir, displayName)
        if (!candidate.exists()) return candidate
        // 同名再拖一次时不要覆盖上一份：那份可能正被目标应用读着。
        return File(dir, "${System.currentTimeMillis()}_$displayName")
    }

    private fun forwardCacheDir(): File =
        File(context.cacheDir, FORWARD_CACHE_DIR).apply { mkdirs() }

    /** 目标应用读完不会主动删，落新文件时顺手清掉过期的，缓存目录就不会越攒越大。 */
    private fun purgeForwardCache(dir: File) {
        val deadline = System.currentTimeMillis() - FORWARD_CACHE_TTL_MS
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.lastModified() < deadline) file.delete()
            }
        }
    }

    /** 先按目标应用直接拉起，失败再退系统选择器。异常不能带走浮层进程。 */
    private fun startShare(intent: Intent, chooserTitle: String) {
        val failure = runCatching { context.startActivity(intent) }.exceptionOrNull() ?: return
        Log.w(TAG, "direct share failed, fallback to chooser", failure)
        startChooser(intent, chooserTitle)
    }

    private fun startChooser(intent: Intent, chooserTitle: String) {
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, chooserTitle)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Log.w(TAG, "chooser failed", it)
            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_share_failed), Toast.LENGTH_SHORT).show()
        }
    }

    /** 拖入图片读不出来时：缺权限就引导授权（授权成功自动重试），否则明确报"无法读取"。 */
    private fun handleImageDecodeFailure(retry: () -> Unit) {
        if (hasMediaReadPermission()) {
            Toast.makeText(context, context.getString(R.string.drag_drop_flow_toast_image_unreadable), Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(context, context.getString(R.string.drag_drop_flow_need_media_permission), Toast.LENGTH_LONG).show()
        FileBrowserMediaPermissionActivity.launch(context, mediaPermissionsToRequest()) {
            if (hasMediaReadPermission()) retry()
        }
    }

    private fun mediaPermissionsToRequest(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    /**
     * 是否有读拖入图片的权限。
     *
     * 标准 Android 的跨应用拖拽会临时授予 URI 读权限，不需要这个；但部分 OEM（ColorOS 中转站实测）
     * 不授这个临时权限，只能靠 App 自己的相册权限硬读。所以这里按"任一可读权限已授"判断，
     * 14+ 的"选中的照片"（READ_MEDIA_VISUAL_USER_SELECTED）也算。
     */
    private fun hasMediaReadPermission(): Boolean {
        val candidates = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return candidates.any { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    private suspend fun decodeBitmapFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        ImageDecodeGuard.decodeUri(
            context = context,
            uri = uri,
            maxSidePx = ImageDecodeGuard.MAX_DISPLAY_SIDE_PX,
        )
    }

    private fun destroyWindow() {
        detachPreviewWindow()
        val view = composeView
        val owner = composeOwner
        composeView = null
        composeOwner = null
        anchorParams = null
        fullParams = null
        ringTouchArea = null
        isExpanded = false

        if (view != null) {
            anchorAttachment.detach()
            OverlayCompose.teardownOverlayCompose(view, owner)
        }
    }
}
