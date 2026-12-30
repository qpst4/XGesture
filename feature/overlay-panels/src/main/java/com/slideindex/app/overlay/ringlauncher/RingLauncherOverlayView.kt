package com.slideindex.app.overlay.ringlauncher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.media.AudioManager
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayPanelTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import com.slideindex.app.settings.FvRingLauncherAxis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.slideindex.app.settings.FvRingLauncherAxisMergeDirection
import com.slideindex.app.settings.toAxis
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.AppRepository
import com.slideindex.app.data.AppSearchMatcher
import com.slideindex.app.data.SearchAppPrefs
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.overlay.HoneycombRuntimeTarget
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.layout.FvRingLauncherSide
import com.slideindex.app.overlay.layout.FvCircleLayoutEngine
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.overlay.layout.FvPanelLayout
import com.slideindex.app.overlay.layout.FvToolbarButton
import com.slideindex.app.search.NameSearchMatch
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FvRingLauncherLinkFlags
import com.slideindex.app.settings.FvRingLauncherSettings
import com.slideindex.app.settings.effectiveLongPressDurationMs
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.settings.launchPolicyLongPressEligible
import com.slideindex.app.settings.moveFvRingLauncherSlot
import com.slideindex.app.util.HapticHelper
import kotlin.math.roundToInt
import com.slideindex.app.ui.miuix.theme.ModuleTheme

@SuppressLint("ViewConstructor")
class RingLauncherOverlayView(
    context: Context,
    private val onLaunch: (HoneycombRuntimeTarget, Boolean) -> Unit,
    private val onClosed: () -> Unit,
    private val onCircleCountChange: (Int) -> Unit,
    var onSettingsChange: (FvRingLauncherSettings) -> Unit = {},
    var onLinkAppearanceAxesChange: (Boolean, FvRingLauncherAxisMergeDirection?) -> Unit = { _, _ -> },
    var onLinkSlotAxesChange: (Boolean, FvRingLauncherAxisMergeDirection?) -> Unit = { _, _ -> },
    private val onEditModeChanged: (Boolean) -> Unit = {},
    private val onMenuVisualActiveChange: (Boolean) -> Unit = {},
    private val onPrepareDirectTouch: () -> Unit = {},
    private val onSlotsSwapped: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    /** 搜索面板同款检索能力；null 时退化为仅应用名匹配（别名/隐藏规则保持一致）。 */
    private val searchHost: RingLauncherSearchHost? = null,
) : View(context) {

    private enum class SessionMode { NORMAL, EDIT }

    private val composeDialogHost = OverlayComposeDialogHost(
        context = context,
        applyTheme = { content -> ModuleTheme(settings = settings) { content() } },
    )

    private var settings = AppSettings()
    private var fvSettings = FvRingLauncherSettings()
    private var fvLinkAppearanceAxes = FvRingLauncherLinkFlags.DEFAULT_LINK_APPEARANCE_AXES
    private var fvLinkSlotAxes = FvRingLauncherLinkFlags.DEFAULT_LINK_SLOT_AXES
    private var density = 1f
    private var layoutScreenWidth = 0f
    private var targets: List<HoneycombRuntimeTarget?> = emptyList()
    /** 手写检索条的查询串（只认字母/数字，由识别结果与三按钮维护）。 */
    private var searchQuery: String = ""
    /**
     * 检索结果，按下标铺进圆环槽位；**null 表示没在检索**，圆环显示原配置。
     *
     * 命中结果优先占满可显示槽位（包括原本固定了应用/动作/组合的槽位），只有显式设为
     * 「透明（固定留空）」的槽位保持空白。清空输入后恢复成原配置。
     */
    private var searchResultTargets: List<HoneycombRuntimeTarget?>? = null
    /**
     * 圆环自身配置的槽位快照：检索结果每次都从它重建。
     *
     * 不从 [targets] 取，是因为检索期间 [targets] 可能被刷新成含结果的列表，
     * 那样"删字后命中变少"时会残留上轮结果的图标（第三圈最下边那个幽灵图标）。
     */
    private var originalTargets: List<HoneycombRuntimeTarget?> = emptyList()
    /** 最匹配的条目：画在圆环中心并放大，点它直接启动或打开配置。 */
    private var centerTarget: HoneycombRuntimeTarget? = null
    /** 中心项对应的检索候选（用于判断是否打开配置）。 */
    private var centerCandidate: RingLauncherSearchCandidate? = null
    /** 每个被检索结果占用的槽位对应的候选。 */
    private var slotCandidates: Map<Int, RingLauncherSearchCandidate> = emptyMap()
    /** 后台检索任务；新输入会取消旧任务，避免慢结果覆盖新结果。 */
    private var searchJob: Job? = null
    private var searchGeneration = 0
    /** 命中项占用的槽位下标（画红色轮廓）；自动填充与原配置不算。 */
    private var searchMatchedSlots: Set<Int> = emptySet()
    /** 真正被检索结果替换掉的槽位；只有这些槽位不再沿用原槽位的自定义图标。 */
    private var searchReplacedSlots: Set<Int> = emptySet()
    private var centerHighlighted = false
    /** 中心按下时刻：抬起时据此判断"长按=小窗"的启动策略。 */
    private var centerDownTime = 0L
    /**
     * 手写检索条的运行时状态。
     *
     * 输入条与四按钮组都会避让圆环和输入条；四按钮组的垂直位置按避让后的
     * 剩余显示区域映射（见 [ensureSearchLayout]）；
     * 手写区是**整屏**（对齐 FooView），笔迹直接画在这层 Canvas 上，不另开窗口 ——
     * 圆环窗本来就是全屏直触，再来一扇全屏窗会把圆环的触摸全吞掉。
     */
    private var searchEnabled = false
    private var searchCursor = 0
    private var searchRecognizing = false
    private var searchFailed = false
    /**
     * 顶部输入条是否已经出现。
     *
     * 开环时先不画，避免空状态白条占住屏幕顶部并吞掉那一片触摸；第一次画出有效笔迹后才出现，
     * 之后保持到本次圆环关闭。
     */
    private var searchFieldVisible = false
    /** true = 数字墨水模型不可用（要去"运行时引擎"下载），用于给出准确的失败文案。 */
    private var searchModelMissing = false
    private val inkStrokes = mutableListOf<MutableList<PointF>>()
    private var inkStroke: MutableList<PointF>? = null
    private val inkScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var inkRecognizeJob: Job? = null
    private val searchFieldRect = RectF()
    private val deleteBtnRect = RectF()
    private val prevBtnRect = RectF()
    private val nextBtnRect = RectF()
    /** 确认打开：删除按钮对角（左下），启动中心那个"最匹配应用"。 */
    private val confirmBtnRect = RectF()
    /** 四按钮的共同底座：视觉和触摸都用这一块外框。 */
    private val searchActionsRect = RectF()
    /** 圆环当前实际占用的范围（槽位 / 工具栏 / 圆心放大图标），检索 UI 避让它。 */
    private val searchPanelBounds = RectF()
    /** 输入条外扩一圈的避让框，按钮组的垂直位置映射会跳过它。 */
    private val searchFieldAvoidRect = RectF()
    /** 布局计算的临时矩形，避免每帧分配。 */
    private val searchScratchRect = RectF()
    private var deleteHoldRunnable: Runnable? = null
    private var deleteLongPressFired = false
    /** 确认打开按钮的长按（= 按启动策略开小窗），与槽位一致。 */
    private var confirmHoldRunnable: Runnable? = null
    private var confirmLongPressFired = false
    /** 确认打开按钮按下时刻，用于长按进度预览。 */
    private var confirmDownTime = 0L
    /** 当前被按住（显示按压态）的检索按钮。 */
    private var pressedSearchButton: SearchButtonIcon? = null
    /** 这次手势按在哪个检索按钮上（禁用按钮也要吃掉抬手，不能穿透关环）。 */
    private var searchButtonGesture: SearchButtonIcon? = null
    /** 这次手势按在输入条上；MOVE/UP 都要继续吃掉。 */
    private var searchChromeTouchDown = false
    private val uiFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val uiGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val searchLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inkOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val searchPrevIcon by lazy {
        context.getDrawable(R.drawable.ic_ring_search_prev)?.mutate()
    }
    private val searchNextIcon by lazy {
        context.getDrawable(R.drawable.ic_ring_search_next)?.mutate()
    }
    private val searchDeleteIcon by lazy {
        context.getDrawable(R.drawable.ic_ring_search_delete)?.mutate()
    }
    private val searchConfirmIcon by lazy {
        context.getDrawable(R.drawable.ic_ring_search_open)?.mutate()
    }
    private val searchPrevLabel by lazy { context.getString(R.string.ring_launcher_search_prev) }
    private val searchNextLabel by lazy { context.getString(R.string.ring_launcher_search_next) }
    private val searchDeleteLabel by lazy { context.getString(R.string.ring_launcher_search_delete_short) }
    private val searchConfirmLabel by lazy { context.getString(R.string.ring_launcher_search_confirm) }
    private var appsByPackage: Map<String, AppInfo> = emptyMap()
    private var appRepository: AppRepository? = null

    private var activeSide: FvRingLauncherSide? = null
    private var screenAnchorX = 0f
    private var screenAnchorY = 0f
    private var panelPinned = false
    private var sessionMode = SessionMode.NORMAL
    private var sessionActive = false
    private var externalTracking = false
    private var highlightedSlot = -1
    /**
     * 长按呼出时自动选中的槽位（-1 = 不做自动选中）。
     *
     * 手指仍在圆环内圈死区时，画面上高亮它、松手也启动它，这样「长按 → 松手」就能直接启动
     * 悬浮球正下方的第一个槽位；手指一旦移到别的槽位，一切照旧以手指为准。
     */
    private var autoSelectedSlot = -1
    /**
     * 「圆环弹出那一刻手指的位置」——"动过没有"的判定基准（屏幕 raw 坐标）。
     *
     * 不能拿圆环锚点当基准：球侧锚点固定在贴边 20dp 处，与按下点天生差一段偏置
     * （48dp 球心在 24dp，按在球边更远），拿锚点算会把这段偏置先算进容差里，
     * 于是"只有按在球心才生效"。详见 [RingAutoSelectTracker]。
     */
    private var autoSelectOriginX = 0f
    private var autoSelectOriginY = 0f
    private var autoSelectSlopPx = 0f
    /**
     * 圆环弹出后手指是否移动过。一旦 [RingAutoSelectTracker.moved] 为 true 就永久作废
     * "自动选中"，之后空白/空隙一律不选（松手即取消）。
     */
    private var autoSelectTracker: RingAutoSelectTracker? = null
    private var highlightedToolbarButton: FvToolbarButton? = null
    private var lastHapticToolbarButton: FvToolbarButton? = null
    private var lastHapticHighlightedSlot = -1
    private var menuRevealProgress = 0f
    private var revealAnimator: ValueAnimator? = null
    private var panelLayout: FvPanelLayout? = null
    private var slotPressIndex = -1
    private var slotPressDownTime = 0L
    /** 提示卡片进度线自己记的"当前槽位 / 进入时间"（与 slotPress* 解耦，避免被清掉）。 */
    private var hintRingSlot = -1
    private var hintRingEnteredAt = 0L
    private var slotLongPressArmed = false
    private var slotLongPressTrackingIndex = -1
    private var slotLongPressRunnable: Runnable? = null
    private var editDragFromSlot = -1
    private var editDragX = 0f
    private var editDragY = 0f
    private var pendingEditDragSlot = -1
    private var pendingEditDragStartX = 0f
    private var pendingEditDragStartY = 0f
    private var editDragLongPressRunnable: Runnable? = null
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val frostedGlassDrawable = LocalFrostedGlassDrawable { this }
    private val fullScreenBounds = RectF()
    private var menuVisualActive = false

    private companion object {
        private const val EDIT_DRAG_LONG_PRESS_MS = 180L
        private const val EDIT_DRAG_SLOP_DP = 10f
        /** 手指离开"按下点"多远算"动过"（超过即永久取消自动选中）。 */
        private const val AUTO_SELECT_SLOP_DP = 16f
        /** 删除按钮长按多久算"清空"（与系统长按手感一致）。 */
        private const val DELETE_LONG_PRESS_MS = 600L
        /** 分级防抖的「快档」：已有多笔/横向铺开时，抬笔 0.45s 就识别。 */
        private const val INK_RECOGNIZE_DEBOUNCE_MS = 450L
        /**
         * 分级防抖的「慢档」：只有一笔、且又窄又高（像 1 / 竖笔）时用。
         *
         * 写 B/P/R 常常先写一竖再补齐，这一竖单独识别就会被认成 1/P；给它 1.1s
         * 的续写窗口，手指一动新笔画就取消本次识别。
         */
        private const val INK_RECOGNIZE_DEBOUNCE_SLOW_MS = 1100L
        /** 短于这个长度的笔迹视为误触，不送识别、不留在屏幕上。 */
        private const val MIN_INK_LENGTH_DP = 8f
        /** 中心放大图标的热区半径（相对于槽位尺寸）。 */
        private const val CENTER_HIT_SCALE = 0.85f
        /** 中心图标的放大倍数：与 RingLauncherRenderer 的 CENTER_ICON_SCALE 保持一致。 */
        private const val CENTER_ICON_SCALE = 2.4f

        /** 手写检索条与四按钮组的布局常量。 */
        private const val SEARCH_FIELD_HEIGHT_DP = 54f
        private const val SEARCH_FIELD_TOP_DP = 46f
        private const val SEARCH_LAYOUT_GAP_DP = 8f
        /** 等圆环浮窗退场后再拉起配置页，避免后台启动被拦。 */
        private const val SEARCH_CONFIG_OPEN_DELAY_MS = 160L
        private const val SEARCH_ACTION_GAP_DP = 6f
        private const val SEARCH_ACTION_PADDING_DP = 6f
        private const val SEARCH_ACTION_CONTAINER_RADIUS_DP = 20f
        private const val SEARCH_ACTION_GLYPH_RATIO = 0.36f
        private const val SEARCH_ACTION_LABEL_RATIO = 0.17f

        private const val SEARCH_ACTIONS_SURFACE_LIGHT = 0xF5FFFFFF.toInt()
        private const val SEARCH_ACTIONS_SURFACE_DARK = 0xF21E2328.toInt()
        private const val SEARCH_ACTIONS_BORDER_LIGHT = 0x1F111827
        private const val SEARCH_ACTIONS_BORDER_DARK = 0x33FFFFFF
        private const val SEARCH_ACTIONS_SHADOW_LIGHT = 0x22000000
        private const val SEARCH_ACTIONS_SHADOW_DARK = 0x55000000
        private const val SEARCH_ACTION_GLYPH_LIGHT = 0xFF111827.toInt()
        private const val SEARCH_ACTION_GLYPH_DARK = 0xFFF3F4F6.toInt()
        private const val SEARCH_ACTION_GLYPH_DISABLED_LIGHT = 0x66111827
        private const val SEARCH_ACTION_GLYPH_DISABLED_DARK = 0x66F3F4F6
        private const val SEARCH_ACTION_PRESSED_LIGHT = 0x1F115E59
        private const val SEARCH_ACTION_PRESSED_DARK = 0x33FFFFFF
    }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
    }

    /** 图标库里改了应用图标：圆环是 Canvas 绘制，必须主动重绘。 */
    private val iconChangeListener: () -> Unit = { invalidate() }

    /** 系统铃声状态变化：圆环上的「声音模式 · 切换」图标要跟着变。 */
    private var ringerModeReceiver: BroadcastReceiver? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.addIconChangeListener?.invoke(iconChangeListener)
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) invalidate()
            }
        }
        ringerModeReceiver = receiver
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    fun configure(
        settings: AppSettings,
        fvSettings: FvRingLauncherSettings,
        fvLinkAppearanceAxes: Boolean,
        fvLinkSlotAxes: Boolean,
        targets: List<HoneycombRuntimeTarget?>,
        appsByPackage: Map<String, AppInfo>,
        appRepository: AppRepository?,
        side: FvRingLauncherSide,
        anchorX: Float,
        anchorY: Float,
        externalTracking: Boolean,
        layoutDensity: Float,
        screenWidth: Float,
        initialHighlightSlot: Int = -1,
        autoSelectOriginX: Float? = null,
        autoSelectOriginY: Float? = null,
    ) {
        this.settings = settings
        this.fvSettings = fvSettings
        this.fvLinkAppearanceAxes = fvLinkAppearanceAxes
        this.fvLinkSlotAxes = fvLinkSlotAxes
        this.targets = targets
        this.originalTargets = targets
        this.appsByPackage = appsByPackage
        this.appRepository = appRepository
        this.activeSide = side
        this.screenAnchorX = anchorX
        this.screenAnchorY = anchorY
        this.externalTracking = externalTracking
        this.density = layoutDensity
        this.layoutScreenWidth = screenWidth
        this.autoSelectedSlot = initialHighlightSlot
        // 基准点缺省退回圆环锚点：老调用方（线条侧、边缘手势、设置页预览）的锚点本来就是
        // 按下点，行为不变；悬浮球侧由调用方显式传入"按下那一刻的手指位置"。
        this.autoSelectOriginX = autoSelectOriginX ?: anchorX
        this.autoSelectOriginY = autoSelectOriginY ?: anchorY
        this.autoSelectSlopPx = AUTO_SELECT_SLOP_DP * layoutDensity
        this.searchQuery = ""
        this.searchJob?.cancel()
        this.searchJob = null
        this.searchGeneration++
        this.clearSearchResults()
        this.searchEnabled = fvSettings.searchEnabled
        this.searchCursor = 0
        this.searchRecognizing = false
        this.searchFailed = false
        this.searchFieldVisible = false
        this.inkStrokes.clear()
        this.inkStroke = null
        resetAutoSelectTracking()
        rebuildLayout()
    }

    fun refreshTargets(
        fvSettings: FvRingLauncherSettings,
        targets: List<HoneycombRuntimeTarget?>,
        appsByPackage: Map<String, AppInfo>,
        appRepository: AppRepository?,
    ) {
        this.fvSettings = fvSettings
        this.targets = targets
        this.originalTargets = targets
        this.appsByPackage = appsByPackage
        this.appRepository = appRepository
        if (searchQuery.isNotEmpty()) applySearchMatches()
        rebuildLayout()
        invalidate()
    }

    fun refreshSession(
        fvSettings: FvRingLauncherSettings,
        fvLinkAppearanceAxes: Boolean,
        fvLinkSlotAxes: Boolean,
        targets: List<HoneycombRuntimeTarget?>,
        appsByPackage: Map<String, AppInfo>,
    ) {
        this.fvSettings = fvSettings
        this.fvLinkAppearanceAxes = fvLinkAppearanceAxes
        this.fvLinkSlotAxes = fvLinkSlotAxes
        this.targets = targets
        this.originalTargets = targets
        this.appsByPackage = appsByPackage
        if (searchQuery.isNotEmpty()) applySearchMatches()
        rebuildLayout()
        invalidate()
    }

    /** 当前要画/要响应的槽位：检索命中优先，否则是圆环自己的配置。 */
    private fun activeTargets(): List<HoneycombRuntimeTarget?> =
        searchResultTargets ?: targets

    /** 圆环中心 + 所有槽位能承接的结果数。 */
    private fun searchCapacity(): Int {
        val layout = panelLayout
        val slotCount = layout?.slots?.size ?: fvSettings.slotCount()
        return slotCount + 1
    }

    /**
     * 用当前查询串触发混合检索（应用 / 动作 / 组件 / 组合 / 宏 / 我的直达）。
     *
     * 检索在后台线程执行，避免每次手写识别都卡主线程；旧请求会取消，序号也保证慢结果
     * 不会覆盖新输入。匹配规则、隐藏与别名语义全部由宿主按搜索面板同一套实现。
     */
    private fun applySearchMatches() {
        val rawQuery = searchQuery
        val query = normalizeHandwritingQuery(rawQuery)
        searchGeneration++
        val generation = searchGeneration
        searchJob?.cancel()
        searchJob = null
        if (query.isEmpty()) {
            clearSearchResults()
            searchFailed = false
            invalidate()
            return
        }
        searchFailed = false
        val capacity = searchCapacity()
        // 应用候选与搜索面板使用同一份搜索索引（含分身/已停用应用），
        // 缓存缺失时退回圆环当前的应用表。
        val searchApps = appRepository?.getCachedAppsForSearch()
            ?.takeIf { it.isNotEmpty() }
            ?: appsByPackage.values.toList()
        val host = searchHost
        if (host == null) {
            // 兜底只搜应用；真实入口都会传入 :app 的混合检索宿主。
            applySearchCandidates(
                generation = generation,
                results = fallbackApplicationSearch(query, capacity, searchApps),
                rawQuery = rawQuery,
            )
            return
        }
        val request = RingLauncherSearchRequest(
            query = query,
            apps = searchApps,
            activityShortcuts = settings.activityShortcuts.toList(),
            settings = settings,
            maxResults = capacity,
        )
        searchJob = inkScope.launch {
            val results = withContext(Dispatchers.IO) {
                runCatching { host.search(request) }.getOrDefault(emptyList())
            }
            if (generation != searchGeneration || searchQuery != rawQuery) return@launch
            applySearchCandidates(generation, results, rawQuery)
        }
        invalidate()
    }

    /**
     * 没有注入宿主时的应用检索兜底。
     * 规则与搜索面板一致：隐藏优先于别名；设别名后只匹配别名。
     */
    private fun fallbackApplicationSearch(
        query: String,
        limit: Int,
        apps: List<AppInfo>,
    ): List<RingLauncherSearchCandidate> {
        if (!settings.searchPanelAppSearchEnabled) return emptyList()
        val hidden = SearchAppPrefs.hiddenTargets(context)
        val aliases = SearchAppPrefs.aliases(context)
        val normalized = query.trim().lowercase()
        return apps
            .distinctBy { AppTarget.encode(it.packageName, it.cloneUserId) }
            .mapNotNull { app ->
                val target = AppTarget.encode(app.packageName, app.cloneUserId)
                val alias = aliases[target].orEmpty().trim().ifEmpty { null }
                if (target in hidden) return@mapNotNull null
                val match = AppSearchMatcher.score(app, normalized, alias)
                    ?: return@mapNotNull null
                match to RingLauncherSearchCandidate(
                    key = "app:$target",
                    title = app.label,
                    subtitle = alias.orEmpty(),
                    item = QuickLauncherItem.app(app.packageName, app.label, app.cloneUserId),
                )
            }
            .sortedWith(
                compareBy<Pair<NameSearchMatch, RingLauncherSearchCandidate>> { it.first }
                    .thenBy { it.second.title.length }
                    .thenBy { it.second.title.lowercase() }
                    .thenBy { it.second.key },
            )
            .distinctBy { it.second.key }
            .take(limit)
            .map { it.second }
    }

    private fun applySearchCandidates(
        generation: Int,
        results: List<RingLauncherSearchCandidate>,
        rawQuery: String,
    ) {
        if (!sessionActive || generation != searchGeneration || searchQuery != rawQuery) return
        val visible = results.take(searchCapacity())
        if (visible.isEmpty()) {
            clearSearchResults()
            searchFailed = true
            invalidate()
            return
        }
        val runtime = visible.map(::runtimeTargetFor)
        centerTarget = runtime.first()
        centerCandidate = visible.first()
        val layout = panelLayout
        val slotCount = layout?.slots?.size ?: fvSettings.slotCount()
        val fillOrder = if (layout != null) {
            orderedSlotIndices(layout)
        } else {
            (0 until slotCount).toList()
        }
        val plan = planRingLauncherSearchSlots(
            slotCount = slotCount,
            originalTargets = originalTargets,
            runtimeTargets = runtime,
            candidates = visible,
            fillOrder = fillOrder,
            explicitlyEmpty = { slot -> fvSettings.isExplicitlyEmpty(slot) },
        )
        searchResultTargets = plan.targets
        searchMatchedSlots = plan.matchedSlots
        searchReplacedSlots = plan.replacedSlots
        slotCandidates = plan.slotCandidates
        searchFailed = false
        if (highlightedSlot >= 0 && plan.targets.getOrNull(highlightedSlot) == null) {
            highlightedSlot = -1
        }
        invalidate()
    }

    private fun runtimeTargetFor(candidate: RingLauncherSearchCandidate): HoneycombRuntimeTarget =
        HoneycombRuntimeTarget(
            item = candidate.item,
            label = candidate.title.ifBlank { candidate.item.label },
            icon = null,
            isClone = candidate.item.appTarget?.isClone == true,
        )

    private fun clearSearchResults() {
        searchResultTargets = null
        centerTarget = null
        centerCandidate = null
        slotCandidates = emptyMap()
        searchMatchedSlots = emptySet()
        searchReplacedSlots = emptySet()
        centerHighlighted = false
    }

    /**
     * 槽位填充顺序：**最外圈 → 最内圈**；同一圈内按 **下→上、右→左**。
     *
     * 半径按 dp 取整分层，避免浮点误差把相邻两圈混在一起；圆心距离相同即同一圈。
     */
    private fun orderedSlotIndices(layout: FvPanelLayout): List<Int> =
        layout.slots.mapIndexed { index, slot ->
            val dx = slot.centerX - layout.anchorX
            val dy = slot.centerY - layout.anchorY
            SlotFillOrder(
                index = index,
                radiusDp = kotlin.math.sqrt(dx * dx + dy * dy) / density,
                x = slot.centerX,
                y = slot.centerY,
            )
        }
            .groupBy { it.radiusDp.roundToInt() }
            .toSortedMap(compareByDescending { it })
            .values
            .flatMap { ring ->
                ring.sortedWith(compareByDescending<SlotFillOrder> { it.y }.thenByDescending { it.x })
            }
            .map { it.index }

    private data class SlotFillOrder(
        val index: Int,
        val radiusDp: Float,
        val x: Float,
        val y: Float,
    )

    /**
     * 手写/输入框统一只保留 ASCII 字母与数字（手写识别结果本身也按这个规则清洗）。
     * 匹配规则交给搜索面板同一套 NameSearchMatcher，不再在这里做数字↔字母折叠。
     */
    private fun normalizeHandwritingQuery(raw: String): String {
        return raw.filter { it.isLetterOrDigit() && it.code < 128 }.trim()
    }

    fun isVisibleSession(): Boolean = sessionActive

    fun isPinned(): Boolean = panelPinned && sessionActive

    fun beginSession(startingInEdit: Boolean, triggerHapticked: Boolean = false) {
        rebuildLayout()
        sessionActive = true
        panelPinned = false
        // 与窗口层的自动填充共用同一次判定，未保存槽位时也可能已有可启动的应用。
        sessionMode = if (startingInEdit) SessionMode.EDIT else SessionMode.NORMAL
        resetAutoSelectTracking()
        highlightedSlot = if (sessionMode == SessionMode.NORMAL && autoSelectedSlot >= 0) {
            autoSelectedSlot
        } else {
            -1
        }
        lastHapticHighlightedSlot = highlightedSlot
        highlightedToolbarButton = null
        menuRevealProgress = if (externalTracking) 1f else 0f
        cancelSlotLongPress()
        cancelEditDrag()
        revealAnimator?.cancel()
        if (!externalTracking) {
            animateMenuReveal(triggerHapticked)
        } else {
            setMenuVisualActive(true)
            // 触发方（悬浮球手势）已经震过就不再叠第二下。
            if (!triggerHapticked) HapticHelper.gestureStart(this, settings)
        }
        invalidate()
    }

    fun onExternalMove(rawX: Float, rawY: Float) {
        if (!sessionActive) return
        updateInteraction(rawX, rawY, System.currentTimeMillis())
        invalidate()
    }

    fun onExternalUp(rawX: Float, rawY: Float, cancelled: Boolean) {
        if (!sessionActive) return
        if (cancelled) {
            dismissPanel()
            return
        }
        handleRelease(rawX, rawY, System.currentTimeMillis(), fromPinned = false)
    }

    fun onExternalCancel() {
        dismissPanel()
    }

    fun enableDirectTouch() {
        externalTracking = false
    }

    fun pinForLeaveOpen() {
        if (!sessionActive || panelPinned) return
        pinPanel()
    }

    fun dismissNow() {
        inkRecognizeJob?.cancel()
        inkRecognizeJob = null
        searchJob?.cancel()
        searchJob = null
        searchGeneration++
        deleteHoldRunnable?.let { removeCallbacks(it) }
        deleteHoldRunnable = null
        confirmHoldRunnable?.let { removeCallbacks(it) }
        confirmHoldRunnable = null
        searchButtonGesture = null
        searchChromeTouchDown = false
        pressedSearchButton = null
        inkStrokes.clear()
        inkStroke = null
        searchFieldVisible = false
        dismissPanel()
    }

    private fun rebuildLayout() {
        val side = activeSide ?: return
        val screenWidth = if (layoutScreenWidth > 0f) {
            layoutScreenWidth
        } else {
            resources.displayMetrics.widthPixels.toFloat()
        }
        panelLayout = RingLauncherRenderer.buildLayout(
            circleCount = fvSettings.circleCount,
            side = side,
            anchorX = screenAnchorX,
            anchorY = screenAnchorY,
            screenWidth = screenWidth,
            density = density,
            iconSizeDp = fvSettings.iconSizeDp,
            iconShape = fvSettings.iconShape.resolve(settings.globalIconShape),
            baseRadiusDp = fvSettings.baseRadiusDp,
            layerGapDp = fvSettings.layerGapDp,
            endMarginDeg = fvSettings.endMarginDeg,
        )
    }

    private fun updateInteraction(localX: Float, localY: Float, eventTime: Long) {
        val layout = panelLayout ?: return
        val toolbarActive = fvSettings.showToolbar && (panelPinned || externalTracking)
        highlightedToolbarButton = if (toolbarActive) {
            FvCircleLayoutEngine.toolbarButtonAt(layout, localX, localY)
        } else {
            null
        }
        if (highlightedToolbarButton != lastHapticToolbarButton && highlightedToolbarButton != null) {
            lastHapticToolbarButton = highlightedToolbarButton
            HapticHelper.appTick(this, settings)
        } else if (highlightedToolbarButton == null) {
            lastHapticToolbarButton = null
        }
        val pointerSlot = if (highlightedToolbarButton == null &&
            !FvCircleLayoutEngine.isOutsidePanel(layout, localX, localY, layout.itemSizePx * 0.35f)
        ) {
            FvCircleLayoutEngine.slotIndexAt(layout, localX, localY)
        } else {
            -1
        }
        // 自动选中只属于"手指还没动"的那一刻：以**圆环弹出时手指所在的位置**为基准，
        // 走开超过阈值就永久作废（拿圆环锚点当基准会让"按在球边"天生就超阈值，
        // 表现为只有按球心才生效）。作废后一切以手指指向为准，空白/空隙一律不选（松手即取消）。
        autoSelectTracker?.update(localX, localY)
        val autoSelectAlive = autoSelectTracker?.moved == false
        val slot = if (pointerSlot < 0 &&
            autoSelectedSlot >= 0 &&
            autoSelectAlive &&
            sessionMode == SessionMode.NORMAL &&
            highlightedToolbarButton == null
        ) {
            autoSelectedSlot
        } else {
            pointerSlot
        }
        // 普通模式下空槽位（透明 / 未配置）不绘制，也不该响应：否则悬停震动、长按、提示卡片
        // 都会指向一个看不见的格子。编辑模式下空槽位画成「+」，仍然可点。
        val interactiveSlot = if (sessionMode == SessionMode.EDIT || slot < 0 ||
            activeTargets().getOrNull(slot) != null
        ) {
            slot
        } else {
            -1
        }
        if (interactiveSlot != highlightedSlot) {
            highlightedSlot = interactiveSlot
            // 提示卡片的进度线自己记"进到这个槽位的时间"：不依赖 slotPressIndex，
            // 避免长按触发后底层把 press 状态清掉导致进度线消失。
            if (interactiveSlot != hintRingSlot) {
                hintRingSlot = interactiveSlot
                hintRingEnteredAt = SystemClock.uptimeMillis()
            }
            if (interactiveSlot >= 0 && interactiveSlot != lastHapticHighlightedSlot) {
                lastHapticHighlightedSlot = interactiveSlot
                HapticHelper.appTick(this, settings)
            } else if (interactiveSlot < 0) {
                lastHapticHighlightedSlot = -1
            }
        }
        if (sessionMode == SessionMode.EDIT) {
            syncEditDragTracking(interactiveSlot, localX, localY)
        }
        syncSlotPressTracking(interactiveSlot, eventTime)
    }

    /** 每次（重新）开始会话前复位"手指动过没有"：基准点还是配置时那个按下点。 */
    private fun resetAutoSelectTracking() {
        autoSelectTracker = if (autoSelectedSlot >= 0) {
            RingAutoSelectTracker(
                originX = autoSelectOriginX,
                originY = autoSelectOriginY,
                slopPx = autoSelectSlopPx,
            )
        } else {
            null
        }
    }

    private fun syncEditDragTracking(slot: Int, localX: Float, localY: Float) {
        if (editDragFromSlot >= 0) {
            editDragX = localX
            editDragY = localY
            return
        }
        if (pendingEditDragSlot >= 0 && slot != pendingEditDragSlot) {
            val slop = EDIT_DRAG_SLOP_DP * density
            val dx = localX - pendingEditDragStartX
            val dy = localY - pendingEditDragStartY
            if (dx * dx + dy * dy > slop * slop) {
                cancelPendingEditDrag()
            }
        }
    }

    private fun syncSlotPressTracking(slot: Int, eventTime: Long) {
        if (editDragFromSlot >= 0 || pendingEditDragSlot >= 0) return
        if (slot >= 0) {
            if (slot != slotPressIndex) {
                slotPressIndex = slot
                slotPressDownTime = eventTime
                slotLongPressArmed = false
                scheduleSlotLongPress(slot)
            }
        } else if (!slotLongPressArmed) {
            cancelSlotLongPress()
        } else {
            cancelSlotLongPressPending()
        }
    }

    private fun handleRelease(localX: Float, localY: Float, eventTime: Long, fromPinned: Boolean): Boolean {
        val layout = panelLayout ?: return false
        // 先记住"松手前画面上高亮的槽位"：长按不动时它就是自动选中的那一格。
        // 松手时再算一次交互可能因为手指最后几像素的抖动把高亮清掉，导致"看着选中了却没启动"。
        val highlightedBefore = highlightedSlot
        updateInteraction(localX, localY, eventTime)
        val toolbarButton = if (fvSettings.showToolbar) {
            FvCircleLayoutEngine.toolbarButtonAt(layout, localX, localY)
        } else {
            null
        }
        val slot = FvCircleLayoutEngine.slotIndexAt(layout, localX, localY)
        val outside = FvCircleLayoutEngine.isOutsidePanel(layout, localX, localY, layout.itemSizePx * 0.35f) &&
            toolbarButton == null
        // 只有"从圆环弹出到现在手指一直没动过"才允许松手启动自动选中格。
        // 动过的判断在 updateInteraction 里已经永久生效（autoSelectTracker），这里再以
        // "松手前画面上确实高亮着它"（highlightedBefore）确认一次，避免松手那一下的重算干扰。
        val autoActive = autoSelectedSlot >= 0 &&
            sessionMode == SessionMode.NORMAL &&
            !outside &&
            autoSelectTracker?.moved == false &&
            highlightedBefore == autoSelectedSlot
        val releaseSlot = when {
            slot >= 0 -> slot
            autoActive -> autoSelectedSlot
            else -> -1
        }

        when {
            toolbarButton == FvToolbarButton.PIN -> {
                val wasEdit = sessionMode == SessionMode.EDIT
                prepareForToolbarAction()
                pinPanel()
                if (wasEdit) exitEditMode() else enterEditMode()
                return true
            }
            toolbarButton == FvToolbarButton.MOVE -> {
                prepareForToolbarAction()
                dismissPanel()
                // 「移动」＝把悬浮球切到自由位置模式（保持当前所在位置），之后在屏幕上拖动球即可移动它。
                // 原先这里只是 dismissPanel()，与「−」完全重复，等于没做功能。
                com.slideindex.app.overlay.panels.PanelFloatBallHooks.enterFreeMoveMode?.invoke()
                return true
            }
            toolbarButton == FvToolbarButton.SETTINGS -> {
                prepareForToolbarAction()
                pinPanel()
                post { showAppearanceDialog() }
                return true
            }
            toolbarButton == FvToolbarButton.KEYBOARD -> {
                val wasEdit = sessionMode == SessionMode.EDIT
                prepareForToolbarAction()
                pinPanel()
                if (wasEdit) enterEditMode()
                // 这里必须用 switchInputMethod（与圆环槽位/手势里的「切换输入法」同一入口）：
                // 裸调 InputMethodManager.showInputMethodPicker() 要求**当前窗口持有输入法焦点**，
                // 圆环是 overlay 窗口拿不到 IME 焦点，会被系统静默忽略（点了像没反应）。
                // switchInputMethod 内部有"临时挂一个可获焦点的 accessibility overlay"兜底。
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.switchInputMethod?.invoke(context)
                return true
            }
            sessionMode == SessionMode.EDIT && editDragFromSlot >= 0 -> {
                commitEditDrag(slot)
                return true
            }
            sessionMode == SessionMode.EDIT && slot >= 0 -> {
                prepareForToolbarAction()
                openSlotPicker(slot)
                return true
            }
            fromPinned && outside -> {
                dismissPanel()
                return true
            }
            fromPinned && slot >= 0 -> {
                launchSlot(slot, eventTime)
                return true
            }
            !fromPinned && releaseSlot >= 0 -> {
                launchSlot(releaseSlot, eventTime)
                return true
            }
            !fromPinned -> {
                val wasEdit = sessionMode == SessionMode.EDIT
                if (fvSettings.showToolbar && FvCircleLayoutEngine.isNearToolbar(layout, localX, localY)) {
                    prepareForToolbarAction()
                    pinPanel()
                    if (wasEdit) enterEditMode()
                } else {
                    dismissPanel()
                }
                return true
            }
            else -> {
                dismissPanel()
                return true
            }
        }
    }

    private fun prepareForToolbarAction() {
        if (!externalTracking) return
        onPrepareDirectTouch()
        externalTracking = false
    }

    private fun launchSlot(slot: Int, eventTime: Long) {
        val target = activeTargets().getOrNull(slot) ?: return
        val longPressArmed = slotLongPressTriggered(slot, eventTime)
        if (longPressArmed) {
            HapticHelper.confirmLaunch(this, settings)
        }
        cancelSlotLongPress()
        val candidate = slotCandidates[slot]
        if (candidate?.opensConfig == true && !longPressArmed) {
            openSearchConfig(candidate, target, longPressArmed)
            return
        }
        dismissPanel()
        onLaunch(target, longPressArmed)
    }

    /**
     * 检索结果勾了「打开配置」时先收起圆环再打开配置页；宿主判断无需打开时回退为普通执行。
     */
    private fun openSearchConfig(
        candidate: RingLauncherSearchCandidate,
        target: HoneycombRuntimeTarget,
        longPressArmed: Boolean,
    ) {
        val host = searchHost
        if (host == null) {
            dismissPanel()
            onLaunch(target, longPressArmed)
            return
        }
        val key = candidate.key
        dismissPanel()
        Handler(Looper.getMainLooper()).postDelayed({
            val handled = runCatching { host.openConfig(key) }.getOrDefault(false)
            if (!handled) onLaunch(target, longPressArmed)
        }, SEARCH_CONFIG_OPEN_DELAY_MS)
    }

    /** 中心项（短按/长按）的统一出口：打开配置或在配置不可用时执行。 */
    private fun launchCenterResult(target: HoneycombRuntimeTarget, longPressArmed: Boolean) {
        val candidate = centerCandidate
        if (candidate?.opensConfig == true && !longPressArmed) {
            openSearchConfig(candidate, target, longPressArmed)
        } else {
            onLaunch(target, longPressArmed)
        }
    }

    private fun slotLongPressTriggered(slot: Int, eventTime: Long): Boolean {
        if (slotLongPressArmed) return true
        if (!settings.launchPolicyLongPressEligible()) return false
        val target = activeTargets().getOrNull(slot) ?: return false
        if (!ringLauncherLongPressLaunchEligible(target.item.type)) return false
        if (slotPressIndex < 0 || slotPressIndex != slot) return false
        return eventTime - slotPressDownTime >= settings.effectiveLongPressDurationMs()
    }

    private fun pinPanel() {
        val wasEdit = sessionMode == SessionMode.EDIT
        revealAnimator?.cancel()
        panelPinned = true
        sessionActive = true
        sessionMode = SessionMode.NORMAL
        setMenuVisualActive(true)
        menuRevealProgress = 1f
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedToolbarButton = null
        cancelSlotLongPress()
        cancelEditDrag()
        prepareForToolbarAction()
        if (wasEdit) {
            onEditModeChanged(false)
        }
        invalidate()
    }

    private fun enterEditMode() {
        panelPinned = true
        sessionMode = SessionMode.EDIT
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        cancelSlotLongPress()
        cancelEditDrag()
        onEditModeChanged(true)
        invalidate()
    }

    private fun exitEditMode() {
        panelPinned = true
        sessionMode = SessionMode.NORMAL
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        cancelSlotLongPress()
        cancelEditDrag()
        onEditModeChanged(false)
        invalidate()
    }

    private fun showAppearanceDialog() {
        composeDialogHost.show {
            RingLauncherAppearanceDialogContent(
                currentSettings = fvSettings,
                activeAxis = activeSide?.toAxis() ?: FvRingLauncherAxis.VERTICAL,
                linkAppearanceAxes = fvLinkAppearanceAxes,
                linkSlotAxes = fvLinkSlotAxes,
                onSettingsChange = { next ->
                    fvSettings = next
                    rebuildLayout()
                    invalidate()
                    this@RingLauncherOverlayView.onSettingsChange(next)
                },
                onLinkAppearanceAxesChange = { enabled, mergeDirection ->
                    if (enabled) fvLinkAppearanceAxes = true
                    else fvLinkAppearanceAxes = false
                    this@RingLauncherOverlayView.onLinkAppearanceAxesChange(enabled, mergeDirection)
                },
                onLinkSlotAxesChange = { enabled, mergeDirection ->
                    if (enabled) fvLinkSlotAxes = true
                    else fvLinkSlotAxes = false
                    this@RingLauncherOverlayView.onLinkSlotAxesChange(enabled, mergeDirection)
                },
                onDismiss = {
                    composeDialogHost.dismiss()
                },
            )
        }
    }

    private fun dismissPanel() {
        revealAnimator?.cancel()
        composeDialogHost.dismiss()
        clearSessionState()
        onClosed()
    }

    private fun clearSessionState() {
        sessionActive = false
        searchJob?.cancel()
        searchJob = null
        searchGeneration++
        panelPinned = false
        sessionMode = SessionMode.NORMAL
        setMenuVisualActive(false)
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedToolbarButton = null
        lastHapticToolbarButton = null
        menuRevealProgress = 0f
        cancelSlotLongPress()
        cancelEditDrag()
        invalidate()
    }

    private fun scheduleEditDrag(slot: Int, localX: Float, localY: Float) {
        cancelPendingEditDrag()
        if (activeTargets().getOrNull(slot) == null) return
        pendingEditDragSlot = slot
        pendingEditDragStartX = localX
        pendingEditDragStartY = localY
        val runnable = Runnable {
            if (pendingEditDragSlot != slot) return@Runnable
            editDragFromSlot = slot
            editDragX = pendingEditDragStartX
            editDragY = pendingEditDragStartY
            pendingEditDragSlot = -1
            cancelSlotLongPress()
            HapticHelper.appTick(this, settings)
            invalidate()
        }
        editDragLongPressRunnable = runnable
        postDelayed(runnable, EDIT_DRAG_LONG_PRESS_MS)
    }

    private fun cancelPendingEditDrag() {
        editDragLongPressRunnable?.let { removeCallbacks(it) }
        editDragLongPressRunnable = null
        pendingEditDragSlot = -1
    }

    private fun cancelEditDrag() {
        cancelPendingEditDrag()
        editDragFromSlot = -1
        editDragX = 0f
        editDragY = 0f
    }

    private fun commitEditDrag(dropSlot: Int) {
        val fromSlot = editDragFromSlot
        val toSlot = if (dropSlot >= 0) dropSlot else highlightedSlot
        cancelEditDrag()
        if (fromSlot < 0 || toSlot < 0 || fromSlot == toSlot) return
        applyLocalSlotMove(fromSlot, toSlot)
        onSlotsSwapped(fromSlot, toSlot)
    }

    private fun applyLocalSlotMove(fromSlot: Int, toSlot: Int) {
        val mutableTargets = targets.toMutableList()
        if (!mutableTargets.indices.contains(fromSlot) || !mutableTargets.indices.contains(toSlot)) return
        val fromTarget = mutableTargets[fromSlot] ?: return
        val toTarget = mutableTargets[toSlot]
        mutableTargets[fromSlot] = toTarget
        mutableTargets[toSlot] = fromTarget
        targets = mutableTargets

        val mutableSlots = fvSettings.slots.toMutableMap()
        if (!mutableSlots.moveFvRingLauncherSlot(fromSlot, toSlot)) return
        fvSettings = fvSettings.copy(slots = mutableSlots)
        invalidate()
    }

    private fun setMenuVisualActive(active: Boolean) {
        if (menuVisualActive == active) return
        menuVisualActive = active
        onMenuVisualActiveChange(active)
    }

    private fun animateMenuReveal(triggerHapticked: Boolean = false) {
        revealAnimator?.cancel()
        revealAnimator = ValueAnimator.ofFloat(menuRevealProgress, 1f).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                menuRevealProgress = animator.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    setMenuVisualActive(true)
                    if (!triggerHapticked) {
                        HapticHelper.gestureStart(this@RingLauncherOverlayView, settings)
                    }
                }
            })
            start()
        }
    }

    private fun scheduleSlotLongPress(slot: Int) {
        cancelSlotLongPressPending()
        if (!settings.launchPolicyLongPressEligible()) return
        val target = activeTargets().getOrNull(slot) ?: return
        if (!ringLauncherLongPressLaunchEligible(target.item.type)) return
        slotLongPressTrackingIndex = slot
        val runnable = Runnable {
            if (slotPressIndex == slotLongPressTrackingIndex && slotLongPressTrackingIndex >= 0) {
                slotLongPressArmed = true
                HapticHelper.longThreshold(this, settings)
                invalidate()
            }
        }
        slotLongPressRunnable = runnable
        postDelayed(runnable, settings.effectiveLongPressDurationMs().toLong())
    }

    private fun cancelSlotLongPressPending() {
        slotLongPressRunnable?.let { removeCallbacks(it) }
        slotLongPressRunnable = null
        slotLongPressTrackingIndex = -1
    }

    private fun cancelSlotLongPress() {
        cancelSlotLongPressPending()
        slotLongPressArmed = false
        slotPressIndex = -1
        slotPressDownTime = 0L
    }

    private fun openSlotPicker(slotIndex: Int) {
        RingLauncherOverlayWindow.openSlotPicker(slotIndex)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!sessionActive) return false
        // 检索条优先：顶部输入框/右下三按钮/整屏手写都在这条路径上，
        // 只有落在圆环图标上的按下才放行给下面的圆环逻辑。
        if (handleSearchTouch(event)) return true
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                updateInteraction(event.rawX, event.rawY, event.eventTime)
                if (sessionMode == SessionMode.EDIT && highlightedToolbarButton == null) {
                    val layout = panelLayout
                    val slot = if (layout != null) {
                        FvCircleLayoutEngine.slotIndexAt(layout, event.rawX, event.rawY)
                    } else {
                        -1
                    }
                    if (slot >= 0 && activeTargets().getOrNull(slot) != null) {
                        scheduleEditDrag(slot, event.rawX, event.rawY)
                    }
                }
                invalidate()
                true
            }
            MotionEvent.ACTION_MOVE -> {
                updateInteraction(event.rawX, event.rawY, event.eventTime)
                invalidate()
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPendingEditDrag()
                val handled = handleRelease(event.rawX, event.rawY, event.eventTime, fromPinned = panelPinned)
                if (handled) performClick()
                handled
            }
            else -> false
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = panelLayout ?: return
        val revealProgress = if (panelPinned || externalTracking) 1f else menuRevealProgress
        val hintRing = hintRingProgress()
        val (modeSuffix, modePip) = hintLongPressMode()
        // 按住期间逐帧刷新（进度线按"按住时长"实时推进）
        if (hintRing in 0f..0.999f) postInvalidateOnAnimation()
        // 中心的长按进度：与槽位同一套时长，转满即"松手走小窗"。
        val centerHint = if (centerHighlighted && centerLongPressEligible()) {
            val duration = settings.effectiveLongPressDurationMs().coerceAtLeast(1)
            val elapsed = (SystemClock.uptimeMillis() - centerDownTime).coerceAtLeast(0L)
            (elapsed.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            -1f
        }
        if (centerHint in 0f..0.999f) postInvalidateOnAnimation()
        // 打开按钮长按：与中心图标/槽位共用同一套长按反馈；策略不使用长按时不显示。
        val confirmPreview = pressedSearchButton == SearchButtonIcon.CONFIRM &&
            centerLongPressEligible()
        val confirmHint = if (confirmPreview) {
            val duration = settings.effectiveLongPressDurationMs().coerceAtLeast(1)
            val elapsed = (SystemClock.uptimeMillis() - confirmDownTime).coerceAtLeast(0L)
            (elapsed.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            -1f
        }
        if (confirmHint in 0f..0.999f) postInvalidateOnAnimation()
        val previewHighlighted = centerHighlighted || confirmPreview
        val previewHintProgress = when {
            centerHighlighted -> centerHint
            confirmPreview -> confirmHint
            else -> -1f
        }
        drawBackgroundMask(canvas, revealProgress)
        // 手写笔迹画在图标之下、遮罩之上：整屏可写，但不会盖住圆环图标。
        drawInk(canvas)
        // 每次按当前窗口/安全区/圆环面板重算检索条位置。
        if (searchEnabled && sessionMode != SessionMode.EDIT) ensureSearchLayout()
        // 输入框在圆环之前画：选中项的名称/图标要压在它上面（需求：展示高于输入框）。
        drawSearchFieldLayer(canvas)
        val previewInsetPx = selectionPreviewInsetPx(layout.side)
        // 被检索结果临时占用的槽位不能再套用原槽位的自定义图标，否则命中项会显示成
        // 原来固定应用的图标（看起来像"搜到的动作变成了某个 App"）。
        val activeSlotIconOverrides = if (searchReplacedSlots.isEmpty()) {
            fvSettings.slotIconOverrides
        } else {
            fvSettings.slotIconOverrides.filterKeys { it !in searchReplacedSlots }
        }
        RingLauncherRenderer.draw(
            context = context,
            canvas = canvas,
            layout = layout,
            targets = activeTargets(),
            editMode = sessionMode == SessionMode.EDIT,
            highlightedSlot = highlightedSlot,
            highlightedToolbarButton = highlightedToolbarButton,
            showToolbar = fvSettings.showToolbar && (panelPinned || externalTracking),
            density = density,
            revealProgress = revealProgress,
            appsByPackage = appsByPackage,
            activityShortcuts = settings.activityShortcuts,
            shellCommands = settings.shellCommands,
            appRepository = appRepository,
            editDragFromSlot = editDragFromSlot,
            editDragX = editDragX,
            editDragY = editDragY,
            slotIconOverrides = activeSlotIconOverrides,
            matchedSlots = searchMatchedSlots,
            hintRingProgress = hintRing,
            hintLabelSuffix = modeSuffix,
            hintPipArmed = modePip,
            centerTarget = centerTarget,
            centerHighlighted = previewHighlighted,
            centerHintProgress = previewHintProgress,
            centerLabelSuffix = if (centerLongPressEligible()) modeSuffix else "",
            centerPipArmed = centerLongPressEligible() && modePip,
            selectionPreviewInsetPx = previewInsetPx,
        )
        // 编辑按钮在圆环之后画：任何时候都要能点到。
        drawSearchActionsLayer(canvas)
    }

    /**
     * 按当前窗口尺寸、系统安全区和圆环面板位置摆放输入条与四按钮组。
     *
     * 输入条优先在屏幕顶部；顶部会压到圆环（含圆心放大图标）时退到可用底部。
     * 四按钮组：水平位置以左手触发为基准，0 = 屏幕左、1 = 屏幕右；右手触发时按屏幕中线镜像。
     * 垂直位置把 0–100% 映射到避让输入条和圆环后剩余的显示区域（0 = 最下，100 = 最上），
     * 这样垂直滑条仍然全程有效且不会压到它们。
     * 每次绘制/触摸都调用，窗口尺寸、旋转、识别结果变化后不依赖旧的缓存矩形。
     */
    private fun ensureSearchLayout() {
        if (!searchEnabled) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val safety = rootWindowInsets?.getInsets(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
        )
        val insetLeft = safety?.left?.toFloat() ?: 0f
        val insetTop = safety?.top?.toFloat() ?: 0f
        val insetRight = safety?.right?.toFloat() ?: 0f
        val insetBottom = safety?.bottom?.toFloat() ?: 0f
        val margin = 20f * density
        val layoutGap = SEARCH_LAYOUT_GAP_DP * density
        val safeLeft = insetLeft + margin
        val safeRight = w - insetRight - margin
        val safeTop = insetTop + margin
        val safeBottom = h - insetBottom - margin

        updateSearchPanelBounds(layoutGap)

        val fieldHeight = SEARCH_FIELD_HEIGHT_DP * density
        val fieldWidth = (safeRight - safeLeft).coerceAtLeast(1f)
            .coerceAtMost(460f * density)
        val fieldLeft = safeLeft + ((safeRight - safeLeft) - fieldWidth) / 2f
        val fieldTop = maxOf(SEARCH_FIELD_TOP_DP * density, safeTop)
        searchFieldRect.set(fieldLeft, fieldTop, fieldLeft + fieldWidth, fieldTop + fieldHeight)
        val bottomFieldTop = (safeBottom - fieldHeight).coerceAtLeast(fieldTop)
        searchScratchRect.set(
            fieldLeft,
            bottomFieldTop,
            fieldLeft + fieldWidth,
            bottomFieldTop + fieldHeight,
        )
        val topOverlap = searchOverlapArea(searchFieldRect, searchPanelBounds)
        val bottomOverlap = searchOverlapArea(searchScratchRect, searchPanelBounds)
        if (bottomOverlap < topOverlap) {
            searchFieldRect.set(searchScratchRect)
        }
        searchFieldAvoidRect.set(searchFieldRect)
        searchFieldAvoidRect.inset(-layoutGap, -layoutGap)

        // 四按钮组：水平/垂直位置按用户配置，外加一个圆角底座（视觉与边界都由它负责）。
        val btn = fvSettings.searchButtonsSizeDp * density
        val actionGap = SEARCH_ACTION_GAP_DP * density
        val containerPad = SEARCH_ACTION_PADDING_DP * density
        val containerSize = btn * 2f + actionGap + containerPad * 2f
        // 水平以左手触发为基准：0 = 贴左、1 = 贴右；夹在安全区里，两端正好贴安全边缘。
        // 右手触发时按屏幕中线镜像（0 = 贴右、1 = 贴左）。
        val horizontalFraction = fvSettings.searchButtonsHorizontalFraction.coerceIn(0f, 1f)
        val verticalFraction = fvSettings.searchButtonsVerticalFraction.coerceIn(0f, 1f)
        val effectiveHorizontalFraction = when (searchHandOnRight()) {
            true -> 1f - horizontalFraction
            false, null -> horizontalFraction
        }
        val minCenterX = insetLeft + containerSize / 2f
        val maxCenterX = (w - insetRight - containerSize / 2f).coerceAtLeast(minCenterX)
        val centerX = (w * effectiveHorizontalFraction).coerceIn(minCenterX, maxCenterX)
        val preferredLeft = centerX - containerSize / 2f
        val verticalMin = safeTop
        val verticalMax = (safeBottom - containerSize).coerceAtLeast(verticalMin)

        // 垂直百分比映射到「避让输入框和圆环后剩下的显示区域」。
        // 障碍只在横向与按钮组重叠时，才占用按钮组可用的纵向位置。
        val blockedTopRanges = mutableListOf<Pair<Float, Float>>()
        fun blockFor(rect: RectF) {
            if (rect.isEmpty || rect.right <= preferredLeft || rect.left >= preferredLeft + containerSize) {
                return
            }
            val start = rect.top - containerSize
            val end = rect.bottom
            if (end <= verticalMin || start >= verticalMax) return
            blockedTopRanges += start to end
        }
        blockFor(searchPanelBounds)
        blockFor(searchFieldAvoidRect)
        blockedTopRanges.sortBy { it.first }
        val freeTopRanges = mutableListOf<Pair<Float, Float>>()
        var cursor = verticalMin
        for ((rawStart, rawEnd) in blockedTopRanges) {
            val start = rawStart.coerceIn(verticalMin, verticalMax)
            val end = rawEnd.coerceIn(verticalMin, verticalMax)
            if (end <= cursor) continue
            if (start > cursor) freeTopRanges += cursor to start
            cursor = end
            if (cursor >= verticalMax) break
        }
        if (cursor < verticalMax) freeTopRanges += cursor to verticalMax
        val configuredTop = if (freeTopRanges.isEmpty()) {
            verticalMax
        } else {
            // 0% = 剩余区域最下，100% = 最上；跨障碍时百分比连续跳过障碍占用的区段。
            val totalLength = freeTopRanges.sumOf { (it.second - it.first).toDouble() }.toFloat()
            var remaining = verticalFraction * totalLength
            var result = freeTopRanges.first().first
            for (index in freeTopRanges.indices.reversed()) {
                val (start, end) = freeTopRanges[index]
                val length = end - start
                if (remaining <= length) {
                    result = end - remaining
                    break
                }
                remaining -= length
            }
            result
        }

        searchActionsRect.set(
            preferredLeft,
            configuredTop,
            preferredLeft + containerSize,
            configuredTop + containerSize,
        )
        val buttonLeft = preferredLeft + containerPad
        val buttonTop = configuredTop + containerPad
        // 2×2：上排「上一个 | 删除」，下排「确认打开 | 下一个」。
        prevBtnRect.set(buttonLeft, buttonTop, buttonLeft + btn, buttonTop + btn)
        deleteBtnRect.set(
            buttonLeft + btn + actionGap,
            buttonTop,
            buttonLeft + btn * 2f + actionGap,
            buttonTop + btn,
        )
        confirmBtnRect.set(
            buttonLeft,
            buttonTop + btn + actionGap,
            buttonLeft + btn,
            buttonTop + btn * 2f + actionGap,
        )
        nextBtnRect.set(
            buttonLeft + btn + actionGap,
            buttonTop + btn + actionGap,
            buttonLeft + btn * 2f + actionGap,
            buttonTop + btn * 2f + actionGap,
        )
    }

    /**
     * 操作手所在侧：左右方向看圆环触发侧；上下方向看锚点偏左还是偏右。
     *
     * 拿不到明确手侧（没有布局，或上下方向水平居中）返回 null，此时按左手触发基准摆放，不镜像。
     */
    private fun searchHandOnRight(): Boolean? {
        val layout = panelLayout ?: return null
        return when (layout.side) {
            FvRingLauncherSide.LEFT -> false
            FvRingLauncherSide.RIGHT -> true
            FvRingLauncherSide.TOP, FvRingLauncherSide.BOTTOM -> {
                val w = width.toFloat()
                if (w <= 0f || kotlin.math.abs(layout.anchorX - w / 2f) < w * 0.08f) {
                    null
                } else {
                    layout.anchorX > w / 2f
                }
            }
        }
    }

    /** 当前圆环实际占用范围：槽位、工具栏按钮、以及检索命中后放大的中心图标。 */
    private fun updateSearchPanelBounds(paddingPx: Float) {
        val layout = panelLayout
        if (layout == null) {
            searchPanelBounds.setEmpty()
            return
        }
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        var any = false
        fun include(cx: Float, cy: Float, half: Float) {
            any = true
            left = minOf(left, cx - half)
            top = minOf(top, cy - half)
            right = maxOf(right, cx + half)
            bottom = maxOf(bottom, cy + half)
        }
        val slotHalf = layout.itemSizePx * 0.5f + paddingPx
        layout.slots.forEach { slot -> include(slot.centerX, slot.centerY, slotHalf) }
        if (fvSettings.showToolbar && (panelPinned || externalTracking)) {
            val toolbarHalf = layout.toolbarButtonRadiusPx * 1.5f + paddingPx
            layout.toolbarButtonCenters.forEach { (cx, cy) -> include(cx, cy, toolbarHalf) }
        }
        if (centerTarget != null) {
            include(
                layout.anchorX,
                layout.anchorY,
                layout.itemSizePx * CENTER_ICON_SCALE * 0.5f + paddingPx,
            )
        }
        if (any) {
            searchPanelBounds.set(left, top, right, bottom)
        } else {
            searchPanelBounds.setEmpty()
        }
    }

    private fun searchOverlapArea(first: RectF, second: RectF): Float {
        if (first.width() <= 0f || first.height() <= 0f ||
            second.width() <= 0f || second.height() <= 0f
        ) {
            return 0f
        }
        val overlapWidth = minOf(first.right, second.right) - maxOf(first.left, second.left)
        val overlapHeight = minOf(first.bottom, second.bottom) - maxOf(first.top, second.top)
        return if (overlapWidth > 0f && overlapHeight > 0f) overlapWidth * overlapHeight else 0f
    }

    private fun ringPanelContains(rawX: Float, rawY: Float): Boolean {
        val layout = panelLayout ?: return false
        val slot = FvCircleLayoutEngine.slotIndexAt(layout, rawX, rawY)
        return slot >= 0 && activeTargets().getOrNull(slot) != null
    }

    /** @return true 表示这次事件已被检索条/手写吃掉，圆环不再处理。 */
    private fun handleSearchTouch(event: MotionEvent): Boolean {
        if (!searchEnabled) return false
        // 编辑模式是"拖槽位"的专用态，检索条让位，避免两种拖拽语义打架。
        if (sessionMode == SessionMode.EDIT) return false
        // 搜索手势被系统取消时只清状态，不能落到 handleRelease 误启动手指最后悬停的槽位。
        if (event.actionMasked == MotionEvent.ACTION_CANCEL &&
            (centerHighlighted || highlightedSlot >= 0)
        ) {
            centerHighlighted = false
            clearSlotHoverForCenter()
            invalidate()
            return true
        }
        ensureSearchLayout()
        val x = event.rawX
        val y = event.rawY
        val actionsVisible = searchQuery.isNotEmpty()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                searchButtonGesture = null
                searchChromeTouchDown = false
                pressedSearchButton = null
                when {
                    // 确认打开：直接启动中心放大那个"最匹配应用"。
                    actionsVisible && confirmBtnRect.contains(x, y) -> {
                        searchButtonGesture = SearchButtonIcon.CONFIRM
                        searchChromeTouchDown = true
                        confirmLongPressFired = false
                        if (searchActionEnabled(SearchButtonIcon.CONFIRM)) {
                            pressedSearchButton = SearchButtonIcon.CONFIRM
                            confirmDownTime = event.eventTime
                            if (centerLongPressEligible()) {
                                val runnable = Runnable {
                                    confirmLongPressFired = true
                                    HapticHelper.longThreshold(this, settings)
                                }
                                confirmHoldRunnable = runnable
                                postDelayed(runnable, settings.effectiveLongPressDurationMs().toLong())
                            }
                        }
                        invalidate()
                        return true
                    }
                    actionsVisible && deleteBtnRect.contains(x, y) -> {
                        searchButtonGesture = SearchButtonIcon.DELETE
                        searchChromeTouchDown = true
                        deleteLongPressFired = false
                        if (searchActionEnabled(SearchButtonIcon.DELETE)) {
                            pressedSearchButton = SearchButtonIcon.DELETE
                            val runnable = Runnable {
                                deleteLongPressFired = true
                                clearSearchText()
                                HapticHelper.appTick(this, settings)
                            }
                            deleteHoldRunnable = runnable
                            postDelayed(runnable, DELETE_LONG_PRESS_MS)
                        }
                        invalidate()
                        return true
                    }
                    actionsVisible && prevBtnRect.contains(x, y) -> {
                        searchButtonGesture = SearchButtonIcon.PREV
                        searchChromeTouchDown = true
                        if (searchActionEnabled(SearchButtonIcon.PREV)) {
                            pressedSearchButton = SearchButtonIcon.PREV
                            moveSearchCursor(-1)
                        }
                        invalidate()
                        return true
                    }
                    actionsVisible && nextBtnRect.contains(x, y) -> {
                        searchButtonGesture = SearchButtonIcon.NEXT
                        searchChromeTouchDown = true
                        if (searchActionEnabled(SearchButtonIcon.NEXT)) {
                            pressedSearchButton = SearchButtonIcon.NEXT
                            moveSearchCursor(1)
                        }
                        invalidate()
                        return true
                    }
                    searchFieldVisible && searchFieldRect.contains(x, y) -> {
                        searchChromeTouchDown = true
                        return true
                    }
                }
                // 中心放大图标：按下即高亮，抬起仍在热区内就启动。
                if (centerTarget != null && distanceToAnchor(x, y) <= centerHitRadiusPx()) {
                    centerHighlighted = true
                    centerDownTime = event.eventTime
                    clearSlotHoverForCenter()
                    invalidate()
                    return true
                }
                // 操作工具栏（移动/钉住/设置/键盘）不是槽位：不先放行的话，按下会被当成
                // 手写起点，工具栏就"点不动"。
                val toolbarActive = fvSettings.showToolbar && (panelPinned || externalTracking)
                val layout = panelLayout
                if (toolbarActive && layout != null &&
                    FvCircleLayoutEngine.toolbarButtonAt(layout, x, y) != null
                ) {
                    return false
                }
                // 起点落在槽位上就交回圆环：上一版让"槽位上也能起笔"，把点击/拖动换选
                // 吞掉了（真机反馈"点槽位无效"），已按反馈回退到该行为。
                if (ringPanelContains(x, y)) return false
                val stroke = mutableListOf(PointF(x, y))
                inkStroke = stroke
                inkStrokes += stroke
                highlightedSlot = -1
                searchFailed = false
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (searchChromeTouchDown) return true
                val stroke = inkStroke
                if (stroke != null) {
                    stroke.add(PointF(x, y))
                    invalidate()
                    return true
                }
                // 手指在检索结果间滑动时，中心和槽位的选中态只能有一个。
                val overCenter = centerTarget != null &&
                    distanceToAnchor(x, y) <= centerHitRadiusPx()
                if (overCenter) {
                    if (!centerHighlighted) {
                        centerHighlighted = true
                        centerDownTime = event.eventTime
                        clearSlotHoverForCenter()
                    }
                    invalidate()
                    return true
                }
                if (centerHighlighted) {
                    centerHighlighted = false
                    invalidate()
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val gestureButton = searchButtonGesture
                val chromeTouch = searchChromeTouchDown
                searchButtonGesture = null
                searchChromeTouchDown = false
                if (pressedSearchButton != null) {
                    pressedSearchButton = null
                    invalidate()
                }
                deleteHoldRunnable?.let { removeCallbacks(it) }
                deleteHoldRunnable = null
                confirmHoldRunnable?.let { removeCallbacks(it) }
                confirmHoldRunnable = null
                val onConfirm = gestureButton == SearchButtonIcon.CONFIRM &&
                    confirmBtnRect.contains(x, y)
                val confirmArmed = confirmLongPressFired
                confirmLongPressFired = false
                if (onConfirm) {
                    val target = centerTarget
                    if (target != null && event.actionMasked == MotionEvent.ACTION_UP) {
                        // 短按 = 按启动策略正常打开；长按 = 策略里的另一档（通常是小窗）。
                        HapticHelper.appTick(this, settings)
                        launchCenterResult(target, confirmArmed)
                    }
                    return true
                }
                val onDelete = gestureButton == SearchButtonIcon.DELETE &&
                    deleteBtnRect.contains(x, y)
                val longPressFired = deleteLongPressFired
                deleteLongPressFired = false
                if (centerHighlighted) {
                    centerHighlighted = false
                    val target = centerTarget
                    if (target != null &&
                        event.actionMasked == MotionEvent.ACTION_UP &&
                        distanceToAnchor(x, y) <= centerHitRadiusPx()
                    ) {
                        HapticHelper.appTick(this, settings)
                        // 长按 = 按启动策略开小窗；短按 = 正常打开（与槽位一致）。
                        val armed = centerLongPressEligible() &&
                            event.eventTime - centerDownTime >=
                            settings.effectiveLongPressDurationMs()
                        launchCenterResult(target, armed)
                    }
                    invalidate()
                    return true
                }
                val stroke = inkStroke
                if (stroke != null) {
                    inkStroke = null
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        if (strokeLengthPx(stroke) < minInkLengthPx()) {
                            // 轻点/抖动不算字：丢掉笔迹，并当作"点空白"关闭圆环
                            // （不想搜索时的退出方式，与搜索关闭时点空白一致）。
                            inkStrokes.remove(stroke)
                            invalidate()
                            dismissPanel()
                            return true
                        } else {
                            // 第一次真正画出有效笔迹后才显示顶部输入条；轻点 / 太短的笔迹仍走关闭。
                            searchFieldVisible = true
                            scheduleInkRecognition()
                        }
                    }
                    invalidate()
                    return true
                }
                if (onDelete) {
                    if (!longPressFired && event.actionMasked == MotionEvent.ACTION_UP) {
                        deleteSearchChar()
                    }
                    return true
                }
                // 检索按钮/输入条上的手势一律吃掉：否则会落到圆环 handleRelease，
                // 表现为"点一下删除按钮，整个圆环被取消"。
                if (gestureButton != null || chromeTouch) return true
                if (searchFieldVisible && searchFieldRect.contains(x, y)) return true
                return false
            }
        }
        return false
    }

    private fun searchActionEnabled(icon: SearchButtonIcon): Boolean = when (icon) {
        SearchButtonIcon.PREV -> searchCursor > 0
        SearchButtonIcon.NEXT -> searchCursor < searchQuery.length
        SearchButtonIcon.DELETE -> searchQuery.isNotEmpty()
        SearchButtonIcon.CONFIRM -> centerTarget != null
    }

    private fun strokeLengthPx(stroke: List<PointF>): Float {
        if (stroke.size < 2) return 0f
        var total = 0f
        for (i in 1 until stroke.size) {
            val dx = stroke[i].x - stroke[i - 1].x
            val dy = stroke[i].y - stroke[i - 1].y
            total += kotlin.math.sqrt(dx * dx + dy * dy)
        }
        return total
    }

    private fun minInkLengthPx(): Float = MIN_INK_LENGTH_DP * density


    private fun distanceToAnchor(rawX: Float, rawY: Float): Float {
        val layout = panelLayout ?: return Float.MAX_VALUE
        val dx = rawX - layout.anchorX
        val dy = rawY - layout.anchorY
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun centerHitRadiusPx(): Float {
        val layout = panelLayout ?: return 0f
        return layout.itemSizePx * CENTER_HIT_SCALE
    }

    /** 圆心项是否支持长按切换启动形态；动作/组合/宏/组件一律不支持。 */
    private fun centerLongPressEligible(): Boolean {
        val target = centerTarget ?: return false
        return settings.launchPolicyLongPressEligible() &&
            ringLauncherLongPressLaunchEligible(target.item.type)
    }

    /**
     * 检索条显示时，选中提示卡片必须让开它；否则长按/悬停的提示图标会压在输入框上。
     * 返回 null 表示用渲染器的默认位置（92dp）。
     */
    private fun selectionPreviewInsetPx(side: FvRingLauncherSide): Float? {
        if (!searchFieldVisible || searchQuery.isEmpty() || searchFieldRect.isEmpty) return null
        val defaultInset = 92f * density
        val iconRadius = 27f * density
        val gap = 8f * density
        val previewAtTop = side != FvRingLauncherSide.TOP
        val fieldAtTop = searchFieldRect.centerY() < height / 2f
        return when {
            previewAtTop && fieldAtTop ->
                maxOf(defaultInset, searchFieldRect.bottom + iconRadius + gap)
            !previewAtTop && !fieldAtTop ->
                maxOf(defaultInset, height - searchFieldRect.top + iconRadius + gap)
            else -> null
        }
    }

    /**
     * 中心项和槽位共用同一张选中提示卡片，必须互斥：
     * 中心激活时清掉槽位的悬停/长按状态，避免两张提示叠在一起。
     */
    private fun clearSlotHoverForCenter() {
        cancelSlotLongPress()
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        hintRingSlot = -1
        hintRingEnteredAt = 0L
    }

    private fun clearSearchText() {
        inkStrokes.clear()
        inkStroke = null
        setSearchText("", 0)
    }

    private fun deleteSearchChar() {
        val at = searchCursor.coerceIn(0, searchQuery.length)
        if (at <= 0) {
            if (searchQuery.isNotEmpty()) setSearchText("", 0)
            return
        }
        setSearchText(searchQuery.substring(0, at - 1) + searchQuery.substring(at), at - 1)
    }

    private fun moveSearchCursor(delta: Int) {
        searchCursor = (searchCursor + delta).coerceIn(0, searchQuery.length)
        invalidate()
    }

    /** 统一入口：改文本 → 重算过滤 → 重绘。 */
    private fun setSearchText(text: String, cursor: Int) {
        searchQuery = text
        searchCursor = cursor.coerceIn(0, text.length)
        if (text.isEmpty()) {
            searchJob?.cancel()
            searchJob = null
            searchGeneration++
            searchFailed = false
            clearSearchResults()
        } else {
            applySearchMatches()
        }
        if (highlightedSlot >= 0 && activeTargets().getOrNull(highlightedSlot) == null) {
            highlightedSlot = -1
        }
        invalidate()
    }

    /** 抬笔后停顿一会儿再识别：连续写多笔时不会每笔都跑一次 OCR。 */
    private fun scheduleInkRecognition() {
        if (inkStrokes.isEmpty()) return
        inkRecognizeJob?.cancel()
        inkRecognizeJob = inkScope.launch {
            delay(pendingInkDebounceMs())
            if (inkStrokes.isEmpty()) return@launch
            val snapshot = inkStrokes.map { it.toList() }
            searchRecognizing = true
            invalidate()
            var text: String? = null
            var modelReady = false
            try {
                // 首选 ML Kit 数字墨水识别（专为手写训练，字母数字又快又准）；
                // 它不可用（模型下载失败 / 设备不支持）时才回退到"位图 → OCR"的老路。
                modelReady = RingHandwritingRecognizer.ensureReady(context)
                val inkText = if (modelReady) {
                    RingHandwritingRecognizer.recognize(snapshot)
                } else {
                    null
                }
                text = inkText ?: run {
                    val bitmap = renderInkToBitmap(snapshot)
                    if (bitmap == null) {
                        null
                    } else {
                        withContext(Dispatchers.Default) {
                            runCatching {
                                com.slideindex.app.overlay.panels.PanelRuntimeHooks.recognizeBitmap
                                    ?.invoke(context, settings.floatBallOcrModelId, bitmap)
                            }.getOrNull()?.textOrNull()
                        }.also { bitmap.recycle() }
                    }
                }
            } finally {
                // 无论成功/失败/异常都要复位，否则界面会永远停在"识别中"。
                searchRecognizing = false
            }
            // 只认字母与数字：手写用来打应用名的首字母/英文名，中文一律丢弃。
            val clean = text.orEmpty()
                .filter { it.isLetterOrDigit() && it.code < 128 }
                .uppercase()
            if (clean.isNotEmpty()) {
                val at = searchCursor.coerceIn(0, searchQuery.length)
                setSearchText(
                    searchQuery.substring(0, at) + clean + searchQuery.substring(at),
                    at + clean.length,
                )
                // 识别成功清空手写面板，输入框内容保留，可以接着写下一段。
                inkStrokes.clear()
                searchFailed = false
            } else {
                searchFailed = true
                // 区分"模型没下下来"和"就是没认出来"：前者要去运行时引擎下载。
                searchModelMissing = !modelReady
            }
            invalidate()
        }
    }

    /**
     * 分级防抖：单笔「窄高」笔画按慢档，其它按快档。
     *
     * 窄高 = 包围盒宽/高 < 0.45，典型的「先写一竖」；B/P/R 这类先竖后弧的字母因此
     * 有足够时间补笔，而 C/O/8 这类一笔横向展开的字母仍然秒出。
     */
    private fun pendingInkDebounceMs(): Long {
        val strokes = inkStrokes
        if (strokes.size != 1) return INK_RECOGNIZE_DEBOUNCE_MS
        val points = strokes[0]
        if (points.size < 2) return INK_RECOGNIZE_DEBOUNCE_MS
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        points.forEach { p ->
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val width = maxX - minX
        val height = maxY - minY
        if (height <= 1f) return INK_RECOGNIZE_DEBOUNCE_MS
        return if (width / height < 0.45f) {
            INK_RECOGNIZE_DEBOUNCE_SLOW_MS
        } else {
            INK_RECOGNIZE_DEBOUNCE_MS
        }
    }

    /** 只裁笔迹包围盒再 2 倍渲染：整屏截图会让 OCR 把小字当成噪点。 */
    private fun renderInkToBitmap(strokes: List<List<PointF>>): Bitmap? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        strokes.forEach { stroke ->
            stroke.forEach { p ->
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
        }
        if (minX > maxX) return null
        val pad = 24f * density
        minX -= pad
        minY -= pad
        maxX += pad
        maxY += pad
        val w = (maxX - minX).toInt().coerceAtLeast(1)
        val h = (maxY - minY).toInt().coerceAtLeast(1)
        // 3 倍：OCR 识别前会把图缩到 32~48px 高，原图太小会让字母糊成一团。
        val scale = 3
        val bitmap = Bitmap.createBitmap(w * scale, h * scale, Bitmap.Config.ARGB_8888)
        val inkCanvas = Canvas(bitmap)
        inkCanvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.size == 1) {
                inkCanvas.drawCircle(
                    (stroke[0].x - minX) * scale,
                    (stroke[0].y - minY) * scale,
                    paint.strokeWidth / 2f,
                    paint,
                )
                return@forEach
            }
            val path = android.graphics.Path()
            path.moveTo((stroke[0].x - minX) * scale, (stroke[0].y - minY) * scale)
            for (i in 1 until stroke.size) {
                path.lineTo((stroke[i].x - minX) * scale, (stroke[i].y - minY) * scale)
            }
            inkCanvas.drawPath(path, paint)
        }
        return bitmap
    }

    private fun drawInk(canvas: Canvas) {
        if (inkStrokes.isEmpty()) return
        // 白芯 + 黑描边：亮壁纸和白底 App 上都能看清（之前单色笔迹在浅色画面里几乎不可见）。
        val core = 3.6f * density
        inkPaint.color = 0xFFFFFFFF.toInt()
        inkPaint.style = Paint.Style.STROKE
        inkPaint.strokeWidth = core
        inkPaint.strokeCap = Paint.Cap.ROUND
        inkPaint.strokeJoin = Paint.Join.ROUND
        inkOutlinePaint.color = 0xCC000000.toInt()
        inkOutlinePaint.style = Paint.Style.STROKE
        inkOutlinePaint.strokeWidth = core + 2.4f * density
        inkOutlinePaint.strokeCap = Paint.Cap.ROUND
        inkOutlinePaint.strokeJoin = Paint.Join.ROUND
        inkStrokes.forEach { stroke ->
            if (stroke.size == 1) {
                canvas.drawCircle(stroke[0].x, stroke[0].y, core, inkOutlinePaint)
                canvas.drawCircle(stroke[0].x, stroke[0].y, core / 2f + 0.4f * density, inkPaint)
                return@forEach
            }
            val path = android.graphics.Path()
            path.moveTo(stroke[0].x, stroke[0].y)
            for (i in 1 until stroke.size) path.lineTo(stroke[i].x, stroke[i].y)
            canvas.drawPath(path, inkOutlinePaint)
            canvas.drawPath(path, inkPaint)
        }
    }

    private fun isDarkUi(): Boolean =
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconPlateCurrentDark?.invoke() == true

    /** 输入框这一层画在圆环之前：选中项的名称/图标必须压在输入框上面（否则被挡住）。 */
    private fun drawSearchFieldLayer(canvas: Canvas) {
        if (!searchEnabled) return
        if (sessionMode == SessionMode.EDIT) return
        if (!searchFieldVisible) return
        drawSearchField(canvas)
    }

    /** 四按钮画在圆环之后：共享一个圆角底座，图标 + 短标签，按压/禁用都有明确反馈。 */
    private fun drawSearchActionsLayer(canvas: Canvas) {
        if (!searchEnabled) return
        if (sessionMode == SessionMode.EDIT) return
        if (!searchFieldVisible) return
        // 输入框为空时整组隐藏，保持界面整洁。
        if (searchQuery.isEmpty()) return
        val dark = isDarkUi()
        drawSearchActionsSurface(canvas, dark)
        drawSearchButton(
            canvas,
            prevBtnRect,
            searchPrevIcon,
            searchPrevLabel,
            dark,
            searchActionEnabled(SearchButtonIcon.PREV),
            pressedSearchButton == SearchButtonIcon.PREV,
        )
        drawSearchButton(
            canvas,
            deleteBtnRect,
            searchDeleteIcon,
            searchDeleteLabel,
            dark,
            searchActionEnabled(SearchButtonIcon.DELETE),
            pressedSearchButton == SearchButtonIcon.DELETE,
        )
        drawSearchButton(
            canvas,
            confirmBtnRect,
            searchConfirmIcon,
            searchConfirmLabel,
            dark,
            searchActionEnabled(SearchButtonIcon.CONFIRM),
            pressedSearchButton == SearchButtonIcon.CONFIRM,
        )
        drawSearchButton(
            canvas,
            nextBtnRect,
            searchNextIcon,
            searchNextLabel,
            dark,
            searchActionEnabled(SearchButtonIcon.NEXT),
            pressedSearchButton == SearchButtonIcon.NEXT,
        )
    }

    private fun drawSearchActionsSurface(canvas: Canvas, dark: Boolean) {
        val radius = minOf(
            SEARCH_ACTION_CONTAINER_RADIUS_DP * density,
            searchActionsRect.width() / 2f,
        )
        uiFillPaint.style = Paint.Style.FILL
        uiFillPaint.color = if (dark) SEARCH_ACTIONS_SHADOW_DARK else SEARCH_ACTIONS_SHADOW_LIGHT
        val save = canvas.save()
        canvas.translate(0f, 2f * density)
        canvas.drawRoundRect(searchActionsRect, radius, radius, uiFillPaint)
        canvas.restoreToCount(save)
        uiFillPaint.color = if (dark) SEARCH_ACTIONS_SURFACE_DARK else SEARCH_ACTIONS_SURFACE_LIGHT
        canvas.drawRoundRect(searchActionsRect, radius, radius, uiFillPaint)
        uiGlyphPaint.style = Paint.Style.STROKE
        uiGlyphPaint.strokeWidth = 1f * density
        uiGlyphPaint.color = if (dark) SEARCH_ACTIONS_BORDER_DARK else SEARCH_ACTIONS_BORDER_LIGHT
        canvas.drawRoundRect(searchActionsRect, radius, radius, uiGlyphPaint)
    }

    /**
     * 顶部输入框：**直接对齐搜索面板（SearchPanelScreen）的搜索框观感**
     * —— 白色胶囊 + 墨绿放大镜 + 墨绿光标 + 右侧图片检索图标，让两个入口看起来是同一个软件。
     */
    private fun drawSearchField(canvas: Canvas) {
        val radius = searchFieldRect.height() / 2f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22000000 }
        canvas.drawRoundRect(
            RectF(
                searchFieldRect.left,
                searchFieldRect.top + 2f * density,
                searchFieldRect.right,
                searchFieldRect.bottom + 3f * density,
            ),
            radius,
            radius,
            shadow,
        )
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF7FFFFFF.toInt() }
        canvas.drawRoundRect(searchFieldRect, radius, radius, fill)

        val accent = 0xFF115E59.toInt()
        // 输入框保持搜索面板的白色胶囊底，但图标与占位提示都由需求方要求去掉：
        // 空输入时就是一条干净的白条，只显示识别出的文本与光标。
        val textLeft = searchFieldRect.left + 20f * density
        val rightLimit = searchFieldRect.right - 20f * density
        // 右侧显示"最匹配应用名"（即圆环中心那个）；没有匹配项就什么都不显示。
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // 与左侧输入内容同字号（需求：字体大小一致）
            textSize = 17f * density
            color = 0xFF6B7280.toInt()
            textAlign = Paint.Align.RIGHT
        }
        val labelMax = searchFieldRect.width() * 0.45f
        val labelText = centerTarget?.label
            ?.takeIf { it.isNotBlank() }
            ?.let { ellipsize(it, labelMax, labelPaint) }
        val labelWidth = if (labelText != null) labelPaint.measureText(labelText) else 0f
        val available = (rightLimit - labelWidth - if (labelText != null) 12f * density else 0f) - textLeft
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f * density }
        val baseline = searchFieldRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        if (searchQuery.isNotEmpty()) {
            textPaint.color = 0xFF111827.toInt()
            canvas.drawText(ellipsize(searchQuery, available, textPaint), textLeft, baseline, textPaint)
            val before = searchQuery.take(searchCursor.coerceIn(0, searchQuery.length))
            val caretX = (textLeft + textPaint.measureText(before))
                .coerceAtMost(searchFieldRect.right - 20f * density)
            uiFillPaint.style = Paint.Style.FILL
            uiFillPaint.color = accent
            canvas.drawRect(
                caretX,
                searchFieldRect.centerY() - 10f * density,
                caretX + 2f * density,
                searchFieldRect.centerY() + 10f * density,
                uiFillPaint,
            )
        } else if (searchRecognizing || searchFailed) {
            // 只在"正在识别/识别失败"时给一行状态，空态不显示任何占位文案。
            textPaint.color = 0xFF9AA0A6.toInt()
            val status = when {
                searchRecognizing -> context.getString(R.string.ring_launcher_search_recognizing)
                searchModelMissing -> context.getString(R.string.ring_launcher_search_model_missing)
                else -> context.getString(R.string.ring_launcher_search_failed)
            }
            canvas.drawText(ellipsize(status, available, textPaint), textLeft, baseline, textPaint)
        }
        if (labelText != null) {
            canvas.drawText(labelText, rightLimit, baseline, labelPaint)
        }
    }

    private fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
        return android.text.TextUtils.ellipsize(
            text,
            android.text.TextPaint(paint),
            maxWidth,
            android.text.TextUtils.TruncateAt.END,
        ).toString()
    }

    /** 检索条的四个动作按钮；图标/文字统一走底座，按压态沿用圆环的「图标形状」设置。 */
    private enum class SearchButtonIcon { PREV, NEXT, DELETE, CONFIRM }

    private fun drawSearchButton(
        canvas: Canvas,
        rect: RectF,
        iconDrawable: Drawable?,
        label: String,
        dark: Boolean,
        enabled: Boolean,
        pressed: Boolean,
    ) {
        if (pressed && enabled) {
            val shape = fvSettings.iconShape.resolve(settings.globalIconShape)
            uiFillPaint.style = Paint.Style.FILL
            uiFillPaint.color = if (dark) SEARCH_ACTION_PRESSED_DARK else SEARCH_ACTION_PRESSED_LIGHT
            val save = canvas.save()
            val clip = android.graphics.Path()
            com.slideindex.app.overlay.QuickLauncherIconMask.outlinePathFor(shape, rect, clip)
            canvas.clipPath(clip)
            canvas.drawRect(rect, uiFillPaint)
            canvas.restoreToCount(save)
        }
        val glyphColor = when {
            !enabled -> if (dark) {
                SEARCH_ACTION_GLYPH_DISABLED_DARK
            } else {
                SEARCH_ACTION_GLYPH_DISABLED_LIGHT
            }
            dark -> SEARCH_ACTION_GLYPH_DARK
            else -> SEARCH_ACTION_GLYPH_LIGHT
        }
        val buttonSize = rect.width()
        searchLabelPaint.textSize = (buttonSize * SEARCH_ACTION_LABEL_RATIO)
            .coerceIn(9f * density, 11f * density)
        searchLabelPaint.textAlign = Paint.Align.CENTER
        searchLabelPaint.color = glyphColor
        val glyphSize = buttonSize * SEARCH_ACTION_GLYPH_RATIO
        val glyphGap = buttonSize * 0.04f
        val labelHeight = searchLabelPaint.descent() - searchLabelPaint.ascent()
        val labelFits = searchLabelPaint.measureText(label) <= buttonSize * 0.92f
        val contentHeight = glyphSize + if (labelFits) glyphGap + labelHeight else 0f
        val contentTop = rect.centerY() - contentHeight / 2f
        val glyphLeft = rect.centerX() - glyphSize / 2f
        iconDrawable?.let { drawable ->
            drawable.setTint(glyphColor)
            drawable.setBounds(
                glyphLeft.roundToInt(),
                contentTop.roundToInt(),
                (glyphLeft + glyphSize).roundToInt(),
                (contentTop + glyphSize).roundToInt(),
            )
            drawable.draw(canvas)
        }
        if (labelFits) {
            val baseline = contentTop + glyphSize + glyphGap - searchLabelPaint.ascent()
            canvas.drawText(label, rect.centerX(), baseline, searchLabelPaint)
        }
    }

    /**
     * 提示卡片里图标外圈的进度（0..1）；**-1 = 不画**。
     *
     * 就是"按住这个图标多久了"的长按倒计时：按下开始走、走满停住、抬手消失。
     * 与快捷轮盘提示条里的那条线同源同时长（`effectiveLongPressDurationMs()`）。
     */
    private fun hintRingProgress(): Float {
        if (sessionMode == SessionMode.EDIT) return -1f
        // 只在小窗功能开着、且启动策略是「长按触发」那一档时才画。
        if (!settings.launchPolicyLongPressEligible()) return -1f
        val slot = hintRingSlot
        if (slot < 0 || slot != highlightedSlot) return -1f
        val target = activeTargets().getOrNull(slot) ?: return -1f
        // 只给 App / 快捷方式画：内置动作、Shell 命令、控件、文件夹这些槽位
        // 长按没有"小窗/全屏"语义。
        if (!ringLauncherLongPressLaunchEligible(target.item.type)) return -1f
        val elapsed = SystemClock.uptimeMillis() - hintRingEnteredAt
        if (elapsed < 0) return -1f
        val duration = settings.effectiveLongPressDurationMs().coerceAtLeast(1)
        return (elapsed.toFloat() / duration).coerceIn(0f, 1f)
    }

    /**
     * 长按到时间后，名字后面的后缀与"小窗"角标。
     *
     * 目标形态由启动策略决定（`shouldLaunchFullscreen(longPressTriggered = true)`）：
     * 全屏 → "-全屏"、不画角标；小窗 → "-小窗" + 图标右下角画中画角标。
     */
    private fun hintLongPressMode(): Pair<String, Boolean> {
        // 不再要求"小窗功能已开"：到时间就把目标形态写出来（小窗没开时就是 -全屏），
        // 这样用户能立刻看到长按到底会发生什么。PiP 角标只在目标是小窗时才画。
        return if (settings.shouldLaunchFullscreen(longPressTriggered = true)) {
            context.getString(R.string.fv_hint_suffix_fullscreen) to false
        } else {
            context.getString(R.string.fv_hint_suffix_free_window) to true
        }
    }

    private fun drawBackgroundMask(canvas: Canvas, progress: Float) {
        if (progress <= 0.01f) return
        fullScreenBounds.set(0f, 0f, width.toFloat(), height.toFloat())
        val spec = OverlayMaterialSpec.fromContext(context)
        val isDark = OverlayPanelTheme.isDarkTheme(context)
        val blurRadiusPx = spec.backdropBlurRadiusPx(density)
        val tintColor = spec.backdropDimColor(alphaScale = 1f)
        val blurDrawn = frostedGlassDrawable.draw(
            canvas = canvas,
            bounds = fullScreenBounds,
            spec = spec,
            density = density,
            isDark = isDark,
            cornerRadiusPx = 0f,
            blurRadiusPx = blurRadiusPx,
            tintColor = tintColor,
            alpha = progress,
            enabled = spec.backdropBlurEnabled,
        )
        if (!blurDrawn) {
            dimPaint.color = spec.backdropDimColor(alphaScale = progress)
            canvas.drawRect(fullScreenBounds, dimPaint)
        }
    }

    override fun onDetachedFromWindow() {
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.removeIconChangeListener?.invoke(iconChangeListener)
        ringerModeReceiver?.let { receiver ->
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
        }
        ringerModeReceiver = null
        super.onDetachedFromWindow()
        composeDialogHost.dismiss()
    }
}

@Composable
fun RingLauncherAppearanceDialogContent(
    currentSettings: FvRingLauncherSettings,
    activeAxis: FvRingLauncherAxis,
    linkAppearanceAxes: Boolean,
    linkSlotAxes: Boolean,
    onSettingsChange: (FvRingLauncherSettings) -> Unit,
    onLinkAppearanceAxesChange: (Boolean, FvRingLauncherAxisMergeDirection?) -> Unit,
    onLinkSlotAxesChange: (Boolean, FvRingLauncherAxisMergeDirection?) -> Unit,
    onDismiss: () -> Unit,
) {
    var settingsState by remember(currentSettings) { mutableStateOf(currentSettings) }
    var linkAppearanceState by remember(linkAppearanceAxes) { mutableStateOf(linkAppearanceAxes) }
    var linkSlotState by remember(linkSlotAxes) { mutableStateOf(linkSlotAxes) }
    var pendingMergeTarget by remember { mutableStateOf<FvRingLauncherLinkMergeTarget?>(null) }
    val scrollState = rememberScrollState()

    fun update(transform: (FvRingLauncherSettings) -> FvRingLauncherSettings) {
        val next = transform(settingsState)
        settingsState = next
        onSettingsChange(next)
    }

    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val isLandscape = windowSize.width > windowSize.height
    val dialogMaxHeight = with(density) { windowSize.height.toDp() * 0.9f }
    val surfaceVerticalPadding = if (isLandscape) 12.dp else 24.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.9f)
                .heightIn(max = dialogMaxHeight)
                .padding(vertical = surfaceVerticalPadding)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp),
            tonalElevation = 6.dp,
            shadowElevation = if (com.slideindex.app.overlay.rememberOverlayShadowEnabled()) 16.dp else 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                ) {
                    Text(
                        text = stringResource(R.string.fv_ring_launcher_appearance_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.fv_ring_launcher_circle_count_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FvRingLauncherLinkSwitchRow(
                                title = stringResource(R.string.fv_ring_launcher_link_appearance_axes_title),
                                description = stringResource(R.string.fv_ring_launcher_link_appearance_axes_desc),
                                checked = linkAppearanceState,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onCheckedChange = { checked ->
                                    if (checked) return@FvRingLauncherLinkSwitchRow
                                    linkAppearanceState = false
                                    onLinkAppearanceAxesChange(false, null)
                                },
                                onRequestEnable = { pendingMergeTarget = FvRingLauncherLinkMergeTarget.APPEARANCE },
                            )
                            FvRingLauncherLinkSwitchRow(
                                title = stringResource(R.string.fv_ring_launcher_link_slot_axes_title),
                                description = stringResource(R.string.fv_ring_launcher_link_slot_axes_desc),
                                checked = linkSlotState,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onCheckedChange = { checked ->
                                    if (checked) return@FvRingLauncherLinkSwitchRow
                                    linkSlotState = false
                                    onLinkSlotAxesChange(false, null)
                                },
                                onRequestEnable = { pendingMergeTarget = FvRingLauncherLinkMergeTarget.SLOTS },
                            )
                        }
                    } else {
                        FvRingLauncherLinkSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_link_appearance_axes_title),
                            description = stringResource(R.string.fv_ring_launcher_link_appearance_axes_desc),
                            checked = linkAppearanceState,
                            onCheckedChange = { checked ->
                                if (checked) return@FvRingLauncherLinkSwitchRow
                                linkAppearanceState = false
                                onLinkAppearanceAxesChange(false, null)
                            },
                            onRequestEnable = { pendingMergeTarget = FvRingLauncherLinkMergeTarget.APPEARANCE },
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FvRingLauncherLinkSwitchRow(
                            title = stringResource(R.string.fv_ring_launcher_link_slot_axes_title),
                            description = stringResource(R.string.fv_ring_launcher_link_slot_axes_desc),
                            checked = linkSlotState,
                            onCheckedChange = { checked ->
                                if (checked) return@FvRingLauncherLinkSwitchRow
                                linkSlotState = false
                                onLinkSlotAxesChange(false, null)
                            },
                            onRequestEnable = { pendingMergeTarget = FvRingLauncherLinkMergeTarget.SLOTS },
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.fv_ring_launcher_circle_count_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FvRingLauncherAppearanceChipGrid(
                        isLandscape = isLandscape,
                        labels = listOf(
                            stringResource(R.string.fv_ring_launcher_circle_1),
                            stringResource(R.string.fv_ring_launcher_circle_2),
                            stringResource(R.string.fv_ring_launcher_circle_3),
                            stringResource(R.string.fv_ring_launcher_circle_4),
                        ),
                        selectedIndex = settingsState.circleCount - 1,
                        onSelected = { index -> update { it.copy(circleCount = index + 1) } },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.fv_ring_launcher_icon_shape_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FvRingLauncherAppearanceChipGrid(
                        isLandscape = isLandscape,
                        labels = listOf(
                            stringResource(R.string.icon_shape_follow_global),
                            stringResource(R.string.fv_icon_shape_squircle),
                            stringResource(R.string.fv_icon_shape_circle),
                            stringResource(R.string.fv_icon_shape_rounded_rect),
                            stringResource(R.string.fv_icon_shape_original),
                        ),
                        selectedIndex = listOf(
                            PanelIconShape.FOLLOW_GLOBAL,
                            PanelIconShape.SQUIRCLE,
                            PanelIconShape.CIRCLE,
                            PanelIconShape.ROUNDED_RECT,
                            PanelIconShape.ORIGINAL,
                        ).indexOf(settingsState.iconShape).coerceAtLeast(0),
                        onSelected = { index ->
                            val shape = listOf(
                                PanelIconShape.FOLLOW_GLOBAL,
                                PanelIconShape.SQUIRCLE,
                                PanelIconShape.CIRCLE,
                                PanelIconShape.ROUNDED_RECT,
                                PanelIconShape.ORIGINAL,
                            )[index]
                            update { it.copy(iconShape = shape) }
                        },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    AppearanceSliderRow(
                        title = stringResource(R.string.fv_ring_launcher_icon_size_title),
                        valueText = "${settingsState.iconSizeDp.toInt()} dp",
                        value = settingsState.iconSizeDp,
                        range = FvRingLauncherSettings.MIN_ICON_SIZE_DP..FvRingLauncherSettings.MAX_ICON_SIZE_DP,
                        steps = ((FvRingLauncherSettings.MAX_ICON_SIZE_DP - FvRingLauncherSettings.MIN_ICON_SIZE_DP) / 2f).toInt() - 1,
                        onValueChange = { update { s -> s.copy(iconSizeDp = (it / 2f).roundToInt() * 2f) } },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppearanceSliderRow(
                        title = stringResource(R.string.fv_ring_launcher_base_radius_title),
                        valueText = "${settingsState.baseRadiusDp.toInt()} dp",
                        value = settingsState.baseRadiusDp,
                        range = FvRingLauncherSettings.MIN_BASE_RADIUS_DP..FvRingLauncherSettings.MAX_BASE_RADIUS_DP,
                        steps = ((FvRingLauncherSettings.MAX_BASE_RADIUS_DP - FvRingLauncherSettings.MIN_BASE_RADIUS_DP) / 2f).toInt() - 1,
                        onValueChange = { update { s -> s.copy(baseRadiusDp = (it / 2f).roundToInt() * 2f) } },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppearanceSliderRow(
                        title = stringResource(R.string.fv_ring_launcher_layer_gap_title),
                        valueText = "${settingsState.layerGapDp.toInt()} dp",
                        value = settingsState.layerGapDp,
                        range = FvRingLauncherSettings.MIN_LAYER_GAP_DP..FvRingLauncherSettings.MAX_LAYER_GAP_DP,
                        steps = ((FvRingLauncherSettings.MAX_LAYER_GAP_DP - FvRingLauncherSettings.MIN_LAYER_GAP_DP) / 2f).toInt() - 1,
                        onValueChange = { update { s -> s.copy(layerGapDp = (it / 2f).roundToInt() * 2f) } },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppearanceSliderRow(
                        title = stringResource(R.string.fv_ring_launcher_end_margin_title),
                        valueText = "${settingsState.endMarginDeg.toInt()}°",
                        value = settingsState.endMarginDeg,
                        range = FvRingLauncherSettings.MIN_END_MARGIN_DEG..FvRingLauncherSettings.MAX_END_MARGIN_DEG,
                        steps = ((FvRingLauncherSettings.MAX_END_MARGIN_DEG - FvRingLauncherSettings.MIN_END_MARGIN_DEG) / 2f).toInt() - 1,
                        onValueChange = { update { s -> s.copy(endMarginDeg = (it / 2f).roundToInt() * 2f) } },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    FvRingLauncherLinkSwitchRow(
                        title = stringResource(R.string.fv_ring_launcher_show_toolbar_title),
                        description = stringResource(R.string.fv_ring_launcher_show_toolbar_desc),
                        checked = settingsState.showToolbar,
                        onCheckedChange = { checked -> update { it.copy(showToolbar = checked) } },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            val reset = FvRingLauncherSettings(
                                circleCount = settingsState.circleCount,
                                slots = settingsState.slots,
                            )
                            update { reset }
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.fv_ring_launcher_reset_defaults),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fv_ring_launcher_done),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        pendingMergeTarget?.let { target ->
            val mergeKindLabel = stringResource(
                when (target) {
                    FvRingLauncherLinkMergeTarget.APPEARANCE ->
                        R.string.fv_ring_launcher_link_merge_appearance_kind
                    FvRingLauncherLinkMergeTarget.SLOTS ->
                        R.string.fv_ring_launcher_link_merge_slot_kind
                },
            )
            FvRingLauncherLinkMergeOverlay(
                mergeKindLabel = mergeKindLabel,
                activeAxis = activeAxis,
                onDismiss = { pendingMergeTarget = null },
                onConfirm = { mergeDirection ->
                    when (target) {
                        FvRingLauncherLinkMergeTarget.APPEARANCE -> {
                            linkAppearanceState = true
                            onLinkAppearanceAxesChange(true, mergeDirection)
                        }
                        FvRingLauncherLinkMergeTarget.SLOTS -> {
                            linkSlotState = true
                            onLinkSlotAxesChange(true, mergeDirection)
                        }
                    }
                    pendingMergeTarget = null
                },
            )
        }
    }
}

private enum class FvRingLauncherLinkMergeTarget {
    APPEARANCE,
    SLOTS,
}

@Composable
private fun FvRingLauncherAppearanceChipGrid(
    isLandscape: Boolean,
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    if (isLandscape) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (row in 0..1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (col in 0..1) {
                        val index = row * 2 + col
                        val selected = selectedIndex == index
                        FilterChip(
                            selected = selected,
                            onClick = { onSelected(index) },
                            label = {
                                Text(
                                    text = labels[index],
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = selectedIndex == index
                FilterChip(
                    selected = selected,
                    onClick = { onSelected(index) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FvRingLauncherLinkSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRequestEnable: () -> Unit = { onCheckedChange(true) },
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = { enabled ->
                if (enabled) {
                    onRequestEnable()
                } else {
                    onCheckedChange(false)
                }
            },
        )
    }
}

@Composable
private fun FvRingLauncherLinkMergeOverlay(
    mergeKindLabel: String,
    activeAxis: FvRingLauncherAxis,
    onDismiss: () -> Unit,
    onConfirm: (FvRingLauncherAxisMergeDirection) -> Unit,
) {
    val currentAxisLabel = stringResource(
        if (activeAxis == FvRingLauncherAxis.VERTICAL) {
            R.string.fv_ring_launcher_axis_vertical
        } else {
            R.string.fv_ring_launcher_axis_horizontal
        },
    )
    val otherAxisLabel = stringResource(
        if (activeAxis == FvRingLauncherAxis.VERTICAL) {
            R.string.fv_ring_launcher_axis_horizontal
        } else {
            R.string.fv_ring_launcher_axis_vertical
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LocalFrostedGlassBackdrop(modifier = Modifier.matchParentSize())
        Surface(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth(0.88f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(8.dp),
            tonalElevation = 8.dp,
            shadowElevation = if (com.slideindex.app.overlay.rememberOverlayShadowEnabled()) 12.dp else 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Text(
                    text = stringResource(R.string.fv_ring_launcher_link_merge_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.fv_ring_launcher_link_merge_message,
                        mergeKindLabel,
                        currentAxisLabel,
                        otherAxisLabel,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = { onConfirm(FvRingLauncherAxisMergeDirection.USE_OTHER_AXIS) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.fv_ring_launcher_link_merge_use_other))
                }
                TextButton(
                    onClick = { onConfirm(FvRingLauncherAxisMergeDirection.USE_CURRENT_AXIS) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.fv_ring_launcher_link_merge_use_current))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val sliderState = androidx.compose.material3.rememberSliderState(
            value = value,
            steps = steps.coerceAtLeast(0),
            trackRange = range,
        )
        androidx.compose.runtime.LaunchedEffect(value) {
            if (!sliderState.isDragging && sliderState.value != value) {
                sliderState.value = value
            }
        }
        Slider(
            state = sliderState,
            onValueChange = { next ->
                sliderState.value = next
                onValueChange(next)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
