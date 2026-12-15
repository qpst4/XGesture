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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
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

    private var latestSettings: AppSettings = AppSettings()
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
        settingsJob?.cancel()
        settingsJob = scope.launch {
            settingsRepository.settings.collectLatest { s ->
                latestSettings = s
                positionState.value = s.dragDropFlowPosition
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
        if (!isExpanded || !visibleState.value) {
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
        mainHandler.postDelayed({
            if (!visibleState.value) {
                collapseToAnchor()
            }
        }, 180)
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
                        dragAnchor = dragAnchorState.value,
                        hapticEnabled = hapticEnabledState.value,
                        hubExpanded = hubExpandedState.value,
                        canRestore = restoreAvailableState.value,
                        ringPlateStyle = latestSettings.dragDropFlowRingPlateStyle,
                        ringCount = latestSettings.dragDropFlowRingCount,
                        showLabels = latestSettings.dragDropFlowShowLabels,
                        ringAnchorMode = latestSettings.dragDropFlowRingAnchorMode,
                        ringOffsetYDp = latestSettings.dragDropFlowRingOffsetYDp,
                        ringSpacingDp = latestSettings.dragDropFlowRingSpacingDp,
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
        return when (position) {
            DragDropFlowPosition.BOTTOM -> {
                WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    (175 * density).toInt(),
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
                    (120 * density).toInt(),
                    WindowManager.LayoutParams.MATCH_PARENT,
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
                    (120 * density).toInt(),
                    WindowManager.LayoutParams.MATCH_PARENT,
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
        }
    }

    private fun handleDragEvent(event: DragEvent): Boolean {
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
                    val runnable = Runnable {
                        if (claimedSource === source) {
                            claimedSource = null
                            restoreAvailableState.value = false
                            source.restore()
                            DragFlowSession.end(source)
                        }
                    }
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
                dragAnchorState.value = startAnchor.takeIf {
                    event.x != 0f || event.y != 0f
                }
                expandToActiveRegion()
                visibleState.value = true
                return true
            }

            DragEvent.ACTION_DRAG_LOCATION -> {
                val position = Offset(event.x, event.y)
                if (dragAnchorState.value == null) dragAnchorState.value = position
                dragPositionState.value = position
                // 「同坐标停住」长按：靠位置事件判定，而不是靠"还停在这一格里"。
                updateHoldCoordinate(position.x, position.y)
                return true
            }

            DragEvent.ACTION_DROP -> {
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

                // 等待淡出动画完成后还原为 1px 待机
                mainHandler.postDelayed({
                    if (!visibleState.value) {
                        collapseToAnchor()
                    }
                }, 180)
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

    private fun expandToActiveRegion() {
        val view = composeView ?: return
        val activeParams = getActiveLayoutParams(positionState.value)
        runCatching { windowManager.updateViewLayout(view, activeParams) }
        attachOrUpdatePreviewWindow(positionState.value)
        isExpanded = true
    }

    private fun collapseToAnchor() {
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
        tint: Color,
    ) = DragDropFlowItem(
        id = id,
        title = context.getString(titleRes),
        iconVector = icon,
        iconTintColor = tint,
    )

    private fun actionDrawableItem(
        id: String,
        titleRes: Int,
        iconRes: Int,
        tint: Color,
    ) = DragDropFlowItem(
        id = id,
        title = context.getString(titleRes),
        iconDrawableRes = iconRes,
        iconTintColor = tint,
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
            actionDrawableItem("convert_to_image", R.string.drag_drop_flow_action_text_to_image, R.drawable.ic_text_image_convert_24, Color(0xFF009688))
        } else if (hasImage) {
            actionDrawableItem("convert_to_text", R.string.drag_drop_flow_action_convert_to_text, R.drawable.ic_text_image_convert_24, Color(0xFF009688))
        } else null

        if (!DragDropFlowLayoutPolicy.shouldKeepHub(hasImage, hasText, latestSettings.dragDropFlowActionsInline)) {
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
        val base = if (hasImage) {
            listOfNotNull(
                if (allowConvert) actionDrawableItem("convert_to_text", R.string.drag_drop_flow_action_convert_to_text, R.drawable.ic_text_image_convert_24, Color(0xFF009688)) else null,
                actionItem("segment_image", R.string.drag_drop_flow_action_segment, Icons.Outlined.TextFields, Color(0xFF3F51B5)),
                actionItem("copy_image", R.string.drag_drop_flow_target_copy_image, Icons.Outlined.ContentCopy, Color(0xFF4CAF50)),
                // 短按 = 临时保存（5 分钟后自动删除）；同一坐标停住再松手 = 长久保存。
                actionItem("save_image", R.string.drag_drop_flow_action_save_image, Icons.Outlined.Save, Color(0xFF795548)),
                actionItem("search_image", R.string.drag_drop_flow_action_search, Icons.Outlined.ImageSearch, Color(0xFF2196F3)),
                actionItem("system_share_image", R.string.drag_drop_flow_target_share_image, Icons.Outlined.Share, Color(0xFFFF9800)),
                actionItem("pin_image", R.string.drag_drop_flow_action_pin, Icons.Outlined.PushPin, Color(0xFFE91E63)),
            )
        } else {
            listOfNotNull(
                if (allowConvert) actionDrawableItem("convert_to_image", R.string.drag_drop_flow_action_text_to_image, R.drawable.ic_text_image_convert_24, Color(0xFF009688)) else null,
                actionItem("segment_text", R.string.drag_drop_flow_action_segment, Icons.Outlined.TextFields, Color(0xFF3F51B5)),
                actionItem("pin_text", R.string.drag_drop_flow_action_pin, Icons.Outlined.PushPin, Color(0xFFE91E63)),
                actionItem("search_text", R.string.drag_drop_flow_action_search, Icons.Outlined.Search, Color(0xFF2196F3)),
                actionItem("copy_text", R.string.drag_drop_flow_target_copy_text, Icons.Outlined.ContentCopy, Color(0xFF4CAF50)),
                actionItem("translate_text", R.string.drag_drop_flow_target_translate, Icons.Outlined.Translate, Color(0xFF9C27B0)),
                actionItem("system_share_text", R.string.drag_drop_flow_target_share_text, Icons.Outlined.Share, Color(0xFFFF9800)),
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
                    iconVector = Icons.Outlined.Share,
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
                        iconVector = if (icon == null) Icons.Outlined.Search else null,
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
