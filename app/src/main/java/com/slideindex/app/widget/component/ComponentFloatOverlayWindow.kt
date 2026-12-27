package com.slideindex.app.widget.component

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.R
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.overlay.OverlayBlurGate
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.canBlurInOverlay
import com.slideindex.app.overlay.isBackgroundBlurDrawable
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.setupBackgroundBlur
import com.slideindex.app.settings.ClipboardFloatWindowMetrics
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 组件浮窗外壳是否拿到系统级跨窗毛玻璃：内容据此决定用半透明配色还是实色底。
 *
 * 外壳负责开窗与 [setupBackgroundBlur]，内容读不到窗口本身，只能通过这个局部值判断。
 */
val LocalComponentFloatWindowBlur = staticCompositionLocalOf { false }

/**
 * 组件浮窗外壳的卡片圆角（dp）；null 表示不在组件浮窗宿主中。
 *
 * 外壳的窗口底色、描边和边框使用全局卡片圆角。内容卡片必须用同一个半径，
 * 否则全局设为 12dp 时，12dp 外壳会和 20dp 卡片在四角叠出两层弧形底板。
 */
val LocalComponentFloatCardCornerRadius = staticCompositionLocalOf<Dp?> { null }

/** 生成与组件浮窗外壳一致的卡片形状；非组件浮窗宿主退回组件自己的 [fallback]。 */
@Composable
fun componentFloatCardShape(fallback: Dp): RoundedCornerShape =
    RoundedCornerShape(LocalComponentFloatCardCornerRadius.current ?: fallback)

/**
 * 组件浮窗的共享外壳（热点资讯、通知聚合等复用）。
 *
 * 外壳负责窗口本身，内容只提供卡片：
 * - 顶部 24dp 透明拖动热区：不占布局高度、叠在内容上，拖动移动悬浮窗位置（不消费点击）；
 * - 底部常显小横条：上滑超过 [SwipeUpDismissThreshold] 松手关闭；
 * - 右下角贴边圆弧手柄：拖拽实时缩放，松手按 `componentType` 落盘尺寸；
 * - 尺寸记忆：独立 prefs `component_float_prefs`，键 `w_<componentType>` / `h_<componentType>`；
 * - 位置记忆（所有组件通用）：同一份 prefs 按 `componentType` 记「可移动范围的比例」
 *   （键 `xr_<componentType>` / `yr_<componentType>`），拖动后防抖落盘、[dismiss] 前再存一次，
 *   下一次 [show] 回到上次的位置；首次没有记录时仍用居中 / 偏上的默认位置；
 * - 材质实时跟随全局设置：圆角 / 描边 / 模糊半径 / 染色都取自 [rememberOverlayMaterialSpec]，
 *   已打开的浮窗在设置页调整后立即重铺背景；模糊条件不成立时铺带 `opacityPercent` alpha
 *   的纯色底，不透明度设置仍然生效。
 *
 * 同一时间只承载一个组件：换 [show] 的 `componentType` 会先关掉上一个，
 * 同类型重复 [show] 视为已显示直接返回 true。外壳不再为顶部 chrome 预留高度，
 * 内容从窗口顶部开始画（自己留 6–8dp 内边距即可），[CHROME_TOP_HEIGHT] 恒为 0。
 */
object ComponentFloatOverlayWindow {

    /**
     * 兼容常量：外壳已不预留顶部 chrome 高度，内容直接贴窗口顶（自己给 6–8dp 内边距）。
     *
     * 两处浮窗宿主仍把它加进 `topExtraPadding`，所以这里必须保持 0dp；新代码不要引用。
     */
    val CHROME_TOP_HEIGHT: Dp = 0.dp

    private val SwipeUpDismissThreshold: Dp = 40.dp

    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootFrame: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null
    private var currentComponentType: String? = null
    /** 当前窗口的 LayoutParams：搜索聚焦 / 收起成球都要原地改 flags 与宽高，不能重建窗口。 */
    private var currentParams: WindowManager.LayoutParams? = null
    /** 外部拖拽期间暂时隐藏的窗口根；拖拽结束或超时后恢复，旧窗迟到的回调不会动到新窗。 */
    private var externalDragFrame: FrameLayout? = null
    private var externalDragSavedVisibility: Int = View.VISIBLE
    private var externalDragRestoreRunnable: Runnable? = null

    /**
     * 钉住状态：窗口级 `ACTION_OUTSIDE` 监听与自动关闭定时器读它，Compose 壳里的 pin 按钮写它。
     *
     * 新窗默认 `true`：首次打开就钉住（点窗外不关、定时器也不关），用户可以在外壳面板里取消
     * 钉住；取值按 `componentType` 落盘（[ComponentFloatPrefs.pinned] 的默认值同样是 true）。
     */
    private var pinnedState = true

    /** 「失焦自动半透明」当前是否处于变暗态；窗口级触摸监听写它，Compose 侧读它算 alpha。 */
    private val dimmedState = mutableStateOf(false)

    /** 自动关闭计时器（`clipboardFloatAutoCloseSeconds`）；每次用户触摸都会重排。 */
    private var autoCloseRunnable: Runnable? = null

    /** 收起成球：compose 内容据此在卡片与 chip 之间切换。 */
    private val collapsedState = mutableStateOf(false)

    /** 收起前的窗口几何：展开时原样恢复（用户拖过/缩过之后也不会跳回默认值）。 */
    private var expandedWidthPx = 0
    private var expandedHeightPx = 0
    private var expandedX = 0
    private var expandedY = 0
    /** 球的独立位置；null 表示还没有单独记过，首次按展开窗右边缘推导。 */
    private var chipX: Int? = null
    private var chipY: Int? = null

    /** 临时挂起（外部系统 UI 在上面时隐藏窗口）；与 [dismiss] 区别：不动 Compose 状态，回来就恢复。 */
    private var suspendedForExternalUi = false
    private var savedFlagsForExternalUi: Int? = null

    val isShowing: Boolean get() = rootFrame != null

    /**
     * 拉起系统相册 / 编辑器等外部 UI 前调用：把浮窗临时隐藏（置 GONE + 不可触摸）。
     * 不隐藏的话，TYPE_APPLICATION_OVERLAY 浮窗会一直盖在相册选择器上面。
     */
    fun suspendForExternalUi() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { suspendForExternalUi() }
            return
        }
        val frame = rootFrame ?: return
        if (suspendedForExternalUi) return
        suspendedForExternalUi = true
        val params = currentParams
        savedFlagsForExternalUi = params?.flags
        if (params != null) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { windowManager?.updateViewLayout(frame, params) }
                .onFailure { android.util.Log.w("ComponentFloatOverlay", "suspendForExternalUi failed", it) }
        }
        frame.visibility = View.GONE
    }

    /** [suspendForExternalUi] 的恢复；外部 UI 结束（含取消）后调用。 */
    fun resumeAfterExternalUi() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { resumeAfterExternalUi() }
            return
        }
        if (!suspendedForExternalUi) return
        suspendedForExternalUi = false
        val frame = rootFrame ?: return
        frame.visibility = View.VISIBLE
        val params = currentParams
        savedFlagsForExternalUi?.let { params?.flags = it }
        savedFlagsForExternalUi = null
        if (params != null) {
            runCatching { windowManager?.updateViewLayout(frame, params) }
                .onFailure { android.util.Log.w("ComponentFloatOverlay", "resumeAfterExternalUi failed", it) }
        }
    }

    /** 指定组件是否正显示（共用宿主同一时间只承载一个组件）。 */
    fun isComponentShowing(componentType: String): Boolean =
        rootFrame != null && currentComponentType == componentType

    fun isCollapsed(componentType: String): Boolean =
        isComponentShowing(componentType) && collapsedState.value

    /**
     * 在已显示的大窗与收起 chip 之间切换；未显示该组件时不创建窗口。
     * 供文本编辑工具栏的剪贴板入口复用当前浮窗，而不是再次 show（同类型 show 是 no-op）。
     */
    fun toggleCollapsed(componentType: String): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            error("ComponentFloatOverlayWindow.toggleCollapsed must be called on the main thread")
        }
        if (!isComponentShowing(componentType)) return false
        if (collapsedState.value) expandFromChip() else collapseToChip()
        return true
    }

    /**
     * 以独立悬浮窗显示 [componentType] 的 [content]。
     *
     * 必须在主线程调用；没有悬浮窗权限时返回 false。内容铺满整个窗口（顶部不再留 chrome 高度）。
     *
     * @param windowBlur 是否给整扇窗铺系统级跨窗毛玻璃（[setupBackgroundBlur]）。
     *   false 时一次都不调用它，改铺带 `opacityPercent` alpha 的纯色底，不透明度设置仍生效；
     *   需要卡间缝隙透出后景的分体式浮窗，玻璃由内容自己按卡画，不能依赖整窗底色。
     *   窗口始终按透明窗口处理——`PixelFormat.TRANSLUCENT`，不加 `FLAG_BLUR_BEHIND`、不设 dim。
     * @param startCollapsed 首帧就按 chip 态开窗（IME 弹出时「先显示入口按钮」勾选的情形），
     *   不经过一次「大窗闪一下再缩成球」。
     *
     * 剪贴板组件有两项窗口级设置，外壳自己读一次设置快照：
     * - 自动关闭秒数（`clipboardFloatAutoCloseSeconds`）：无操作到点自动 [dismiss]；
     *   钉住时到点跳过（不关窗），取消钉住后重新按该秒数计时；
     * - 失焦自动半透明（`clipboardFloatAutoDimWhenUnfocused`）：钉住时点窗外变暗、点回恢复。
     * 只有剪贴板这一个 `componentType` 走这套判定，别的组件浮窗不受影响。
     */
    fun show(
        context: Context,
        componentType: String,
        windowBlur: Boolean = true,
        startCollapsed: Boolean = false,
        content: @Composable () -> Unit,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            error("ComponentFloatOverlayWindow.show must be called on the main thread")
        }
        require(componentType.isNotBlank()) { "componentType must not be blank" }
        if (isShowing) {
            if (currentComponentType == componentType) return true
            dismiss()
        }
        if (!Settings.canDrawOverlays(context)) return false
        val hostContext = context.applicationContext
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false

        // 剪贴板组件的窗口级设置：读不到快照（预览 / 极早期启动）时按「不拦截」处理。
        val clipboardSettings = if (componentType == BuiltinComponentCatalog.TYPE_CLIPBOARD) {
            runCatching {
                OverlayDependencyAccess.overlayDependencies(hostContext)
                    ?.settingsRepository
                    ?.readSnapshot()
            }.getOrNull()
        } else {
            null
        }
        val autoCloseSeconds = clipboardSettings?.clipboardFloatAutoCloseSeconds ?: 0
        val autoDimWhenUnfocused = clipboardSettings?.clipboardFloatAutoDimWhenUnfocused ?: false

        val (widthDp, heightDp) = ComponentFloatPrefs.size(hostContext, componentType)
        val dm = hostContext.resources.displayMetrics
        val density = dm.density
        val widthPx = (widthDp * density).roundToInt()
        val heightPx = (heightDp * density).roundToInt()
        val dismissThresholdPx = SwipeUpDismissThreshold.value * density

        // 位置记忆（所有组件通用）：按 componentType 恢复上次位置；没有记录时用当前的默认位置
        // （水平居中、纵向 0.22 屏高）。存的是「可移动范围的比例」，旋转 / 换分辨率 / 改尺寸后
        // 仍然落在同一相对位置，像素坐标则会把窗顶到屏外。
        val defaultX = ((dm.widthPixels - widthPx) / 2f).roundToInt().coerceAtLeast(0)
        val defaultY = (dm.heightPixels * 0.22f).roundToInt()
        val rememberedPosition = ComponentFloatPrefs.position(
            context = hostContext,
            componentType = componentType,
            screenWidthPx = dm.widthPixels,
            screenHeightPx = dm.heightPixels,
            widthPx = widthPx,
            heightPx = heightPx,
        )
        val initialX = rememberedPosition?.first ?: defaultX
        val initialY = rememberedPosition?.second ?: defaultY
        val chipPx = ((ChipSizeDp + ChipShadowInsetDp * 2) * density).roundToInt()
        val rememberedChipPosition = ComponentFloatPrefs.position(
            context = hostContext,
            componentType = componentType,
            screenWidthPx = dm.widthPixels,
            screenHeightPx = dm.heightPixels,
            widthPx = chipPx,
            heightPx = chipPx,
            forChip = true,
        )
        chipX = rememberedChipPosition?.first
        chipY = rememberedChipPosition?.second

        // 材质不在 show() 里捕获：圆角 / 描边 / 模糊 / 染色全部在 setContent 内跟随
        // rememberOverlayMaterialSpec() 的实时值，否则设置改了已打开的浮窗不会更新。
        val container = ComponentFloatWindowRoot(hostContext).apply {
            clipChildren = false
            clipToPadding = false
        }
        val composeOwner = OverlayComposeOwner()
        container.setViewTreeLifecycleOwner(composeOwner)
        container.setViewTreeViewModelStoreOwner(composeOwner)
        container.setViewTreeSavedStateRegistryOwner(composeOwner)
        val view = OverlayCompose.createComposeView(hostContext, composeOwner)
        container.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        // 透明窗口：TRANSLUCENT + 不设 FLAG_BLUR_BEHIND / dimAmount，窗口自身不铺任何底色；
        // 背景（模糊或纯色底）由 setContent 里跟随实时材质规范的 LaunchedEffect 挂到 ComposeView 上。
        // NOT_TOUCH_MODAL + WATCH_OUTSIDE_TOUCH：点窗外（其它 App / 桌面）既照常落到下层，又能
        // 收到 ACTION_OUTSIDE —— 「未钉住时点外部关闭」就是靠这一对 flags 实现的。
        val lp = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            dimAmount = 0f
        }
        currentParams = lp
        // 钉住默认开（首次）：新窗先钉住，点窗外不会关；用户在外壳面板取消后按秒数自动关闭。
        val initialPinned = ComponentFloatPrefs.pinned(hostContext, componentType)
        pinnedState = initialPinned
        collapsedState.value = false
        dimmedState.value = false
        expandedWidthPx = widthPx
        expandedHeightPx = heightPx
        expandedX = lp.x
        expandedY = lp.y
        if (startCollapsed) {
            // 首帧就是 chip：按 collapseToChip 的算法先把窗口参数缩成球再 addView，
            // 避免「大窗闪一下再缩成球」。
            lp.width = chipPx
            lp.height = chipPx
            lp.x = chipX ?: (expandedX + expandedWidthPx - chipPx)
                .coerceIn(0, (dm.widthPixels - chipPx).coerceAtLeast(0))
            lp.y = chipY ?: expandedY.coerceIn(0, (dm.heightPixels - chipPx).coerceAtLeast(0))
            chipX = lp.x
            chipY = lp.y
            collapsedState.value = true
        }

        // 自动关闭：任何一次按下都重排计时；到点先看钉住状态，未钉住才 dismiss。
        // 钉住时只跳过这次触发、不再自我重排；取消钉住由 onTogglePinned 重新起算（见下）。
        val autoCloseMs = autoCloseSeconds.coerceAtLeast(0) * 1000L
        fun resetAutoClose() {
            autoCloseRunnable?.let(mainHandler::removeCallbacks)
            autoCloseRunnable = null
            if (autoCloseMs <= 0L) return
            val runnable = Runnable {
                autoCloseRunnable = null
                if (pinnedState) return@Runnable
                dismiss()
            }
            autoCloseRunnable = runnable
            mainHandler.postDelayed(runnable, autoCloseMs)
        }

        // 位置落盘防抖：拖动每帧都在改 lp，不能每帧写 SharedPreferences；
        // 松手后 [PositionSaveDebounceMs] 内没有新位移才写一次，收起 / 关闭前另有兜底。
        val positionSaveRunnable = Runnable {
            // 只写在仍是这一扇窗的时候：show() 重入后旧回调不能改到新窗的位置。
            if (rootFrame === container) persistCurrentPosition()
        }
        fun schedulePositionSave() {
            mainHandler.removeCallbacks(positionSaveRunnable)
            mainHandler.postDelayed(positionSaveRunnable, PositionSaveDebounceMs)
        }

        container.onTouchDown = {
            resetAutoClose()
            // 「回焦恢复」：点回浮窗就撤销失焦半透明。
            if (dimmedState.value) dimmedState.value = false
        }

        // 手势回调只碰本窗口的局部变量，不读字段：show 重入时不会串到上一扇窗。
        fun applyLayout() {
            runCatching { wm.updateViewLayout(container, lp) }
        }

        // 点窗外：钉住 / 收起成球时不关；只有展开且未钉住时才收起整扇窗口。
        // 钉住 + 开了「失焦自动半透明」时改为变暗（点回浮窗由 onTouchDown 恢复）。
        container.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && !collapsedState.value) {
                if (!pinnedState) {
                    dismiss()
                } else if (autoDimWhenUnfocused) {
                    dimmedState.value = true
                }
            }
            false
        }

        view.setContent {
            // 材质实时跟随全局设置：圆角 / 描边 / 模糊半径 / 染色都从这份 live spec 派生，
            // 不再使用 show() 时捕获的常量，已打开的浮窗在设置页调整后立即刷新。
            val spec = rememberOverlayMaterialSpec()
            val isDark = isSystemInDarkTheme()
            val density = LocalDensity.current.density
            // 模糊半径完全跟随全局材质规范：0 就是关闭，不再设人为下限，
            // 否则用户在设置里调 0/4dp 都会被打回同一个值，看起来“调了没用”。
            val blurRadiusPx = spec.blurRadiusPx(density)
            // 与设置页/其它浮层共用同一套判断：窗口允许模糊 × 该面板卡片模糊模式开启 ×
            // 半径 > 0 × 系统支持跨窗模糊（S+）。任何一项不成立都退回纯色底。
            // 系统那半边（省电模式 / ROM 关掉跨窗模糊）也要问：setupBackgroundBlur 拿不到 drawable 时
            // 只会静默留一层 tint，内容若继续按「有模糊」画透明底，就塌成 OverlayBlurGate 约定里
            // 明确禁止的半透明 tint（见 LocalComponentFloatWindowBlur 的消费者）。
            val blurActive = windowBlur &&
                spec.isWidgetPanelCardBlurEnabled &&
                blurRadiusPx > 0 &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                OverlayBlurGate.isSystemBlurEnabled(wm)
            val cornerRadiusPx = spec.cornerRadiusPx(density)
            val tintColor = spec.tintColor(isDark)
            val borderColor = spec.innerBorderColor(isDark)
            // 内容 alpha 与钉住状态均按 componentType 落盘到 component_float_prefs，各自记住上次状态。
            var contentAlpha by remember {
                mutableFloatStateOf(ComponentFloatPrefs.alpha(hostContext, componentType))
            }
            var pinned by remember(componentType) { mutableStateOf(initialPinned) }
            val collapsed = collapsedState.value
            // 失焦自动半透明：只在「钉住 + 设置开启」时由窗口级 ACTION_OUTSIDE 置位，
            // 内容 alpha 乘一个系数；点回浮窗（onTouchDown）立刻复位。
            val dimmed = dimmedState.value
            val renderAlpha = if (dimmed) {
                (contentAlpha * ComponentFloatDimFactor).coerceIn(0.2f, 1f)
            } else {
                contentAlpha
            }

            // 内容 alpha 低于该值就关掉窗口模糊：只留内容（含外壳 chrome），
            // 否则调到 20% 时背后的模糊层还是满的，看起来“透明度没生效”。
            val blurWanted = blurActive && renderAlpha >= ComponentFloatBlurMinContentAlpha
            // setupBackgroundBlur 失败（反射被拒 / 软件渲染 / 重挂后重建失败）时不能继续让
            // 内容按“有模糊”画透明底，否则会塌成半透明 tint。失败后本次组合周期内不再自动重试，
            // 等 blurWanted 条件变化（开关 / 透明度跨越阈值 / 材质变化）再重铺。
            var blurBackgroundReady by remember { mutableStateOf(true) }
            val blurVisible = blurWanted && blurBackgroundReady

            // 窗口背景（BackgroundBlurDrawable / 纯色层）的 alpha 跟滑条同步：
            // 纯色层要乘上 tintColor 自带的 alpha，避免 setAlpha 覆盖掉物料不透明度。
            fun applyWindowBackgroundAlpha(alpha: Float = renderAlpha) {
                val background = view.background ?: return
                val effectiveAlpha = alpha.coerceIn(0f, 1f)
                if (background is ColorDrawable) {
                    val baseAlpha = (tintColor ushr 24) and 0xFF
                    background.alpha = (baseAlpha * effectiveAlpha).roundToInt().coerceIn(0, 255)
                } else {
                    background.alpha = (effectiveAlpha * 255).roundToInt().coerceIn(0, 255)
                }
            }

            /**
             * 系统 `BackgroundBlurDrawable` 的浓度由它自己的 alpha 决定，父 View.alpha 不会乘进去。
             * 上滑进度 / 退场 / 回弹时同步驱动它，毛玻璃才会跟普通画面一起变淡或恢复。
             */
            fun syncBlurAlphaWithViewAlpha() {
                val background = view.background ?: return
                if (!isBackgroundBlurDrawable(background)) return
                val alpha = renderAlpha.coerceIn(0f, 1f) * view.alpha.coerceIn(0f, 1f)
                background.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
            }

            fun solidWindowBackground(): GradientDrawable = GradientDrawable().apply {
                setColor(spec.solidFallbackColor(isDark))
                cornerRadius = cornerRadiusPx
            }

            // 材质一变就重铺窗口背景：setupBackgroundBlur 内部会按 ViewRootImpl 复用/重建自己的
            // BackgroundBlurDrawable，所以纯色底（或其它旧背景）先摘掉再由它接管，避免旧底色
            // 与模糊叠层；模糊条件不成立时改铺纯色底，保证 opacityPercent 仍然可见。
            LaunchedEffect(collapsed, blurWanted, cornerRadiusPx, blurRadiusPx, tintColor) {
                when {
                    collapsed -> {
                        blurBackgroundReady = true
                        // 收起成球时彻底撤掉大窗背景/磨砂，避免在图标外再套一层大圆角方块。
                        view.background = null
                    }
                    blurWanted -> {
                        val previousBackground = view.background
                        if (previousBackground != null &&
                            !isBackgroundBlurDrawable(previousBackground)
                        ) {
                            view.background = null
                        }
                        val ready = setupBackgroundBlur(
                            view = view,
                            cornerRadiusPx = cornerRadiusPx,
                            blurRadiusPx = blurRadiusPx,
                            tintColor = tintColor,
                        )
                        if (ready) {
                            blurBackgroundReady = true
                        } else {
                            // setupBackgroundBlur 内部可能 post 一次重试；检查排在重试之后。
                            view.post {
                                if (!view.isAttachedToWindow) return@post
                                if (isBackgroundBlurDrawable(view.background)) {
                                    blurBackgroundReady = true
                                } else {
                                    blurBackgroundReady = false
                                    view.background = solidWindowBackground()
                                    applyWindowBackgroundAlpha()
                                }
                            }
                        }
                    }

                    // alpha < 0.5：关闭窗口模糊，只留内容，避免“20% 还糊着”。
                    blurActive -> {
                        blurBackgroundReady = true
                        view.background = null
                    }

                    // 模糊不可用：卡片走不透明实色后，窗口底也必须是不透明 + 同圆角，
                    // 否则卡片 20dp 圆角外会露出四个方角（越不透明越明显）。
                    else -> {
                        blurBackgroundReady = true
                        view.background = solidWindowBackground()
                    }
                }
                applyWindowBackgroundAlpha()
                // 窗口刚挂上时 setupBackgroundBlur 可能走它自己的 post 重试拿 drawable；
                // 再补一拍，确保重试成功后背景 alpha 也已经和滑条对齐。
                view.post { applyWindowBackgroundAlpha() }
            }

            // 滑条每一帧只改背景 alpha，不重铺背景（重铺会反复反射拿 drawable）。
            LaunchedEffect(renderAlpha) {
                applyWindowBackgroundAlpha()
            }

            val cardCornerRadius = (cornerRadiusPx / density).dp
            CompositionLocalProvider(
                LocalComponentFloatWindowBlur provides blurVisible,
                LocalComponentFloatCardCornerRadius provides cardCornerRadius,
            ) {
                ComponentFloatShell(
                    componentType = componentType,
                    cornerRadiusDp = cardCornerRadius,
                    borderColorArgb = borderColor,
                    dismissThresholdPx = dismissThresholdPx,
                    pinned = pinned,
                    onTogglePinned = {
                        pinned = !pinned
                        pinnedState = pinned
                        ComponentFloatPrefs.setPinned(hostContext, componentType, pinned)
                        // 从钉住切回未钉住：钉住期间定时器到点是跳过的（且不自我重排），
                        // 这里按设置里的秒数重新起算，否则这一窗取消钉住后再也不会自动关闭。
                        if (!pinned) resetAutoClose()
                    },
                    collapsed = collapsed,
                    onExpand = ::expandFromChip,
                    onCollapse = ::collapseToChip,
                    contentAlpha = contentAlpha,
                    dimmed = dimmed,
                    onContentAlphaChange = { contentAlpha = it },
                    onContentAlphaChangeFinished = {
                        ComponentFloatPrefs.setAlpha(hostContext, componentType, contentAlpha)
                    },
                    onSwipeProgress = { offsetY ->
                        view.animate().cancel()
                        val clampedY = offsetY.coerceAtMost(0f)
                        val progress = (-clampedY / dismissThresholdPx).coerceIn(0f, 1f)
                        val scale = 1f - progress * 0.12f
                        view.translationY = clampedY * 0.55f
                        view.scaleX = scale
                        view.scaleY = scale
                        view.alpha = 1f - progress * 0.72f
                        syncBlurAlphaWithViewAlpha()
                    },
                    onSwipeRelease = { shouldDismiss ->
                        view.animate().cancel()
                        if (shouldDismiss) {
                            // 保留系统模糊层，由 update 回调按 view.alpha 同步衰减它自己的 alpha；
                            // 不能只动画 View.alpha，SurfaceFlinger 的模糊区域不会跟着淡出。
                            view.animate()
                                .translationY(-dismissThresholdPx * 1.4f)
                                .scaleX(0.84f)
                                .scaleY(0.84f)
                                .alpha(0f)
                                .setDuration(150L)
                                .setInterpolator(DecelerateInterpolator())
                                .setUpdateListener { syncBlurAlphaWithViewAlpha() }
                                .withEndAction { dismiss() }
                                .start()
                        } else {
                            view.animate()
                                .translationY(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(200L)
                                .setInterpolator(DecelerateInterpolator())
                                .setUpdateListener { syncBlurAlphaWithViewAlpha() }
                                .start()
                        }
                    },
                    onMove = { dx, dy ->
                        val maxX = (dm.widthPixels - lp.width / 3).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - lp.height / 3).coerceAtLeast(0)
                        lp.x = (lp.x + dx).coerceIn(-lp.width * 2 / 3, maxX)
                        lp.y = (lp.y + dy).coerceIn(0, maxY)
                        if (collapsedState.value) {
                            chipX = lp.x
                            chipY = lp.y
                        } else {
                            expandedX = lp.x
                            expandedY = lp.y
                        }
                        applyLayout()
                        schedulePositionSave()
                    },
                    onResize = { dw, dh ->
                        lp.width = (lp.width + dw).coerceIn(
                            (MIN_WIDTH_DP * density).roundToInt(),
                            (MAX_WIDTH_DP * density).roundToInt(),
                        )
                        lp.height = (lp.height + dh).coerceIn(
                            (MIN_HEIGHT_DP * density).roundToInt(),
                            (MAX_HEIGHT_DP * density).roundToInt(),
                        )
                        applyLayout()
                    },
                    onResizeFinished = {
                        ComponentFloatPrefs.setSize(
                            hostContext,
                            componentType,
                            (lp.width / density).roundToInt(),
                            (lp.height / density).roundToInt(),
                        )
                        // 尺寸变了「可移动范围」跟着变：同一像素位置按新范围重算比例，
                        // 否则下次恢复会按旧范围反推，窗口往左/上偏一截。
                        persistCurrentPosition()
                    },
                    onClose = ::dismiss,
                    content = content,
                )
            }
        }

        rootFrame = container
        composeView = view
        owner = composeOwner
        windowManager = wm
        currentComponentType = componentType

        return runCatching {
            wm.addView(container, lp)
            // 开窗即开始计时：没人碰就按设置里的秒数自动关掉。
            resetAutoClose()
            true
        }.getOrElse {
            dismiss()
            false
        }
    }

    /**
     * 这扇浮窗是不是 [view] 的窗口根（剪贴板卡片据此判断该不该改本窗口的输入焦点）。
     *
     * 卡片也被 `WidgetPopupOverlayWindow` 等其它宿主复用，那些窗口没有这套能力，不能一律改。
     */
    fun isHosting(view: View): Boolean {
        val frame = rootFrame ?: return false
        return view === frame || view.rootView === frame
    }

    /**
     * 卡片发起跨应用 Drag & Drop 成功后再调：保留窗口和源视图 attached，只暂时隐藏并透传触摸。
     *
     * 不能在 startDragAndDrop() 前 dismiss：removeViewImmediate 会同步把源视图 detach，
     * View.startDragAndDrop 对 detached view 直接返回 false。这里也不拆 ComposeView，
     * 这样 ACTION_DRAG_ENDED 仍能送回源视图，用来恢复浮窗并回收拖拽镜像。
     *
     * 只处理 [view] 所在的这扇组件浮窗；卡片在小组件面板等其它宿主时返回 false。
     * 窗口根收到 ACTION_DRAG_ENDED 会自动恢复，另有超时兜底防止收不到结束事件时永久隐身。
     */
    fun hideForExternalDrag(view: View): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideForExternalDrag(view) }
            return true
        }
        val frame = rootFrame ?: return false
        if (!isHosting(view)) return false
        val params = currentParams ?: return false
        val wm = windowManager ?: return false
        if (externalDragFrame === frame) return true
        cancelExternalDragRestore()
        externalDragFrame = frame
        frame.setOnDragListener { _, event ->
            if (event.action == DragEvent.ACTION_DRAG_ENDED) restoreExternalDrag(frame)
            true
        }
        // 不重建窗口、不销毁 ComposeView：用 INVISIBLE 让整棵视图停止绘制（包括 BackgroundBlurDrawable），
        // 再加 FLAG_NOT_TOUCHABLE 让下面的 App 成为投放目标。不能用 frame.alpha = 0：
        // 普通内容会透明，但 SurfaceFlinger 的模糊层不认父 View.alpha，会留在原位成一层雾。
        externalDragSavedVisibility = frame.visibility
        frame.visibility = View.INVISIBLE
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(frame, params) }
        val restore = Runnable {
            if (externalDragFrame === frame) restoreExternalDrag(frame)
        }
        externalDragRestoreRunnable = restore
        mainHandler.postDelayed(restore, ExternalDragRestoreTimeoutMs)
        return true
    }

    /** 拖拽结束：把暂时隐藏的组件浮窗恢复为原可见性与可触摸。 */
    fun restoreAfterExternalDrag(view: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterExternalDrag(view) }
            return
        }
        val frame = externalDragFrame ?: return
        if (!isHosting(view)) return
        restoreExternalDrag(frame)
    }

    private fun restoreExternalDrag(frame: FrameLayout) {
        if (externalDragFrame !== frame || rootFrame !== frame) return
        externalDragFrame = null
        externalDragRestoreRunnable?.let(mainHandler::removeCallbacks)
        externalDragRestoreRunnable = null
        frame.setOnDragListener(null)
        frame.visibility = externalDragSavedVisibility
        val params = currentParams ?: return
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { windowManager?.updateViewLayout(frame, params) }
    }

    private fun cancelExternalDragRestore() {
        externalDragRestoreRunnable?.let(mainHandler::removeCallbacks)
        externalDragRestoreRunnable = null
        externalDragFrame?.setOnDragListener(null)
        externalDragFrame = null
    }

    /**
     * 搜索态切换窗口输入焦点（剪贴板卡在展开 / 收起搜索框时调用）。
     *
     * 进入搜索：去掉 `FLAG_NOT_FOCUSABLE`、`softInputMode = ADJUST_RESIZE`，请求窗口焦点并
     * `showSoftInput`；退出搜索：恢复 `FLAG_NOT_FOCUSABLE`、清焦点并隐藏键盘。
     *
     * 窗口原地 `updateViewLayout`，不重建窗口：重建会丢掉当前输入内容与卡片滚动位置。
     * 返回 false 表示当前没有可操作的窗口（或调用线程不可处理），调用方无需补偿。
     */
    fun setSearchFocus(active: Boolean): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setSearchFocus(active) }
            return true
        }
        val frame = rootFrame ?: return false
        val params = currentParams ?: return false
        val wm = windowManager ?: return false
        val view = composeView ?: return false
        val focusable = (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        if (focusable == active) return true
        if (active) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        } else {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
            runCatching {
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as? InputMethodManager
                imm?.hideSoftInputFromWindow(view.windowToken, 0)
            }
            view.clearFocus()
        }
        val updated = runCatching { wm.updateViewLayout(frame, params) }.isSuccess
        if (active && updated) {
            // 等 updateViewLayout 真正把窗口设为可获焦后再抢焦点 / 起键盘；直接同步调用时
            // WindowManager 还没完成 focus 事务，Compose 的文本框拿不到 IME。
            view.postDelayed(
                {
                    if (rootFrame === frame) {
                        frame.requestFocus()
                        view.requestFocus()
                        runCatching {
                            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE)
                                as? InputMethodManager
                            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                        }
                    }
                },
                SearchFocusDelayMs,
            )
        }
        return updated
    }

    /** 收起成球：窗口缩到 chip 尺寸，Compose 侧切到 chip；展开时恢复收起前的几何。 */
    private fun collapseToChip() {
        val frame = rootFrame ?: return
        val params = currentParams ?: return
        val wm = windowManager ?: return
        if (collapsedState.value) return
        // 两种形态各自记位置：先把当前展开位置落盘，收起后再保存球位置。
        persistCurrentPosition()
        expandedWidthPx = params.width
        expandedHeightPx = params.height
        expandedX = params.x
        expandedY = params.y
        val dm = frame.resources.displayMetrics
        val chipPx = ((ChipSizeDp + ChipShadowInsetDp * 2) * dm.density).roundToInt()
        val fallbackX = (expandedX + expandedWidthPx - chipPx)
            .coerceIn(0, (dm.widthPixels - chipPx).coerceAtLeast(0))
        val fallbackY = expandedY.coerceIn(0, (dm.heightPixels - chipPx).coerceAtLeast(0))
        params.width = chipPx
        params.height = chipPx
        params.x = (chipX ?: fallbackX).coerceIn(0, (dm.widthPixels - chipPx).coerceAtLeast(0))
        params.y = (chipY ?: fallbackY).coerceIn(0, (dm.heightPixels - chipPx).coerceAtLeast(0))
        chipX = params.x
        chipY = params.y
        collapsedState.value = true
        runCatching { wm.updateViewLayout(frame, params) }
        persistCurrentPosition()
    }

    private fun expandFromChip() {
        val frame = rootFrame ?: return
        val params = currentParams ?: return
        val wm = windowManager ?: return
        if (!collapsedState.value) return
        persistCurrentPosition()
        val dm = frame.resources.displayMetrics
        val width = expandedWidthPx.takeIf { it > 0 } ?: (DEFAULT_WIDTH_DP * dm.density).roundToInt()
        val height = expandedHeightPx.takeIf { it > 0 } ?: (DEFAULT_HEIGHT_DP * dm.density).roundToInt()
        val minX = -width * 2 / 3
        val maxX = (dm.widthPixels - width / 3).coerceAtLeast(minX)
        val maxY = (dm.heightPixels - height / 3).coerceAtLeast(0)
        params.width = width
        params.height = height
        params.x = expandedX.coerceIn(minX, maxX)
        params.y = expandedY.coerceIn(0, maxY)
        expandedX = params.x
        expandedY = params.y
        collapsedState.value = false
        runCatching { wm.updateViewLayout(frame, params) }
        persistCurrentPosition()
    }

    /** 把当前形态（球或展开窗）的位置按 `componentType` 分别落盘。 */
    private fun persistCurrentPosition() {
        val frame = rootFrame ?: return
        val type = currentComponentType ?: return
        val params = currentParams ?: return
        val collapsed = collapsedState.value
        val x = params.x
        val y = params.y
        val width = params.width
        val height = params.height
        val dm = frame.resources.displayMetrics
        ComponentFloatPrefs.setPosition(
            context = frame.context,
            componentType = type,
            screenWidthPx = dm.widthPixels,
            screenHeightPx = dm.heightPixels,
            xPx = x,
            yPx = y,
            widthPx = width,
            heightPx = height,
            forChip = collapsed,
        )
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        autoCloseRunnable?.let(mainHandler::removeCallbacks)
        autoCloseRunnable = null
        // 关闭前先落盘位置：下一次 show() 从同一位置继续（不等防抖回调也不会丢）。
        persistCurrentPosition()
        val frame = rootFrame ?: return
        cancelExternalDragRestore()
        rootFrame = null
        currentComponentType = null
        currentParams = null
        suspendedForExternalUi = false
        savedFlagsForExternalUi = null
        // 回到「新窗默认钉住」；下一次 show 会重新从 prefs 读用户选择。
        pinnedState = true
        collapsedState.value = false
        dimmedState.value = false
        val contentView = composeView
        contentView?.animate()?.cancel()
        // 关闭前先摘掉模糊背景：removeView 会先销毁硬件渲染器再异步 detach，
        // 中间同帧的重绘若还挂着 BackgroundBlurDrawable 会走软件绘制崩溃。
        if (isBackgroundBlurDrawable(contentView?.background)) {
            contentView?.background = null
        }
        composeView = null
        runCatching { windowManager?.removeViewImmediate(frame) }
        owner?.destroy()
        owner = null
        windowManager = null
    }
}

/**
 * 组件浮窗的独立存储：按 `componentType` 分别记忆尺寸、位置、内容 alpha 与钉住状态。
 *
 * 键：`w_` / `h_`（dp）、`xr_` / `yr_`（展开窗位置比例）、`cxr_` / `cyr_`（球位置比例）、
 * `a_`（内容 alpha）、`p_`（钉住）。
 */
private object ComponentFloatPrefs {

    const val PREFS_NAME = "component_float_prefs"

    private const val KEY_WIDTH_PREFIX = "w_"
    private const val KEY_HEIGHT_PREFIX = "h_"
    private const val KEY_X_RATIO_PREFIX = "xr_"
    private const val KEY_Y_RATIO_PREFIX = "yr_"
    private const val KEY_CHIP_X_RATIO_PREFIX = "cxr_"
    private const val KEY_CHIP_Y_RATIO_PREFIX = "cyr_"
    private const val KEY_ALPHA_PREFIX = "a_"
    private const val KEY_PINNED_PREFIX = "p_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun size(context: Context, componentType: String): Pair<Int, Int> = prefs(context).let {
        val width = it.getInt(KEY_WIDTH_PREFIX + componentType, DEFAULT_WIDTH_DP)
            .coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP)
        val height = it.getInt(KEY_HEIGHT_PREFIX + componentType, DEFAULT_HEIGHT_DP)
            .coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
        width to height
    }

    /**
     * 上次记住的窗口位置；`null` 表示这个组件还没记过位置（调用方用默认居中 / 偏上）。
     *
     * 存的是「可移动范围的比例」：0 = 贴左 / 贴上，1 = 贴右 / 贴下。比例而不是像素，旋转、
     * 换分辨率或窗口改尺寸之后仍然落在同一相对位置；[widthPx] / [heightPx] 是本次窗口尺寸，
     * 用来把比例换算成当前可移动范围里的像素，并夹回屏内。
     */
    fun position(
        context: Context,
        componentType: String,
        screenWidthPx: Int,
        screenHeightPx: Int,
        widthPx: Int,
        heightPx: Int,
        forChip: Boolean = false,
    ): Pair<Int, Int>? {
        val store = prefs(context)
        val xKey = (if (forChip) KEY_CHIP_X_RATIO_PREFIX else KEY_X_RATIO_PREFIX) + componentType
        val yKey = (if (forChip) KEY_CHIP_Y_RATIO_PREFIX else KEY_Y_RATIO_PREFIX) + componentType
        if (!store.contains(xKey) || !store.contains(yKey)) return null
        val travelX = (screenWidthPx - widthPx).coerceAtLeast(0)
        val travelY = (screenHeightPx - heightPx).coerceAtLeast(0)
        val x = (store.getFloat(xKey, 0f) * travelX).roundToInt().coerceIn(0, travelX)
        val y = (store.getFloat(yKey, 0f) * travelY).roundToInt().coerceIn(0, travelY)
        return x to y
    }

    /** 落盘位置：换算成「可移动范围的比例」存，窗口尺寸变了也不会把窗顶到屏外。 */
    fun setPosition(
        context: Context,
        componentType: String,
        screenWidthPx: Int,
        screenHeightPx: Int,
        xPx: Int,
        yPx: Int,
        widthPx: Int,
        heightPx: Int,
        forChip: Boolean = false,
    ) {
        val travelX = (screenWidthPx - widthPx).coerceAtLeast(1)
        val travelY = (screenHeightPx - heightPx).coerceAtLeast(1)
        val xKey = (if (forChip) KEY_CHIP_X_RATIO_PREFIX else KEY_X_RATIO_PREFIX) + componentType
        val yKey = (if (forChip) KEY_CHIP_Y_RATIO_PREFIX else KEY_Y_RATIO_PREFIX) + componentType
        prefs(context).edit()
            .putFloat(
                xKey,
                xPx.toFloat().div(travelX).coerceIn(0f, 1f),
            )
            .putFloat(
                yKey,
                yPx.toFloat().div(travelY).coerceIn(0f, 1f),
            )
            .apply()
    }

    /** 内容 alpha：0.2 是下限，再低文字就完全不可读；默认 1（与旧行为一致）。 */
    fun alpha(context: Context, componentType: String): Float =
        prefs(context).getFloat(KEY_ALPHA_PREFIX + componentType, 1f).coerceIn(0.2f, 1f)

    fun setAlpha(context: Context, componentType: String, alpha: Float) {
        prefs(context).edit()
            .putFloat(KEY_ALPHA_PREFIX + componentType, alpha.coerceIn(0.2f, 1f))
            .apply()
    }

    /**
     * 钉住：默认 true（首次打开就钉住）。用户在外壳面板取消后落盘 false，下次仍按用户选择。
     */
    fun pinned(context: Context, componentType: String): Boolean =
        prefs(context).getBoolean(KEY_PINNED_PREFIX + componentType, true)

    fun setPinned(context: Context, componentType: String, pinned: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_PINNED_PREFIX + componentType, pinned)
            .apply()
    }

    fun setSize(context: Context, componentType: String, widthDp: Int, heightDp: Int) {
        prefs(context).edit()
            .putInt(KEY_WIDTH_PREFIX + componentType, widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP))
            .putInt(
                KEY_HEIGHT_PREFIX + componentType,
                heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
            )
            .apply()
    }
}

private const val DEFAULT_WIDTH_DP = 310
private const val DEFAULT_HEIGHT_DP = 420

/**
 * chip 的内容边长 / 投影 inset / 投影高度：直接复用老剪贴板 chip 的常量
 * （`ClipboardFloatWindowMetrics` 的 44 / 6 / 4），两套浮窗的球必须一样大，改一处一起变。
 */
private val ChipSizeDp = ClipboardFloatWindowMetrics.CHIP_SIZE_DP.toFloat()
private val ChipShadowInsetDp = ClipboardFloatWindowMetrics.CHIP_SHADOW_INSET_DP.toFloat()
private val ChipShadowElevationDp = ClipboardFloatWindowMetrics.CHIP_SHADOW_ELEVATION_DP.toFloat()

/** chip 圆角：与老 `ClipboardFloatChipShape` 的 16dp 一致。 */
private const val ChipCornerRadiusDp = 16f

/** chip 磨砂半径：复用老 chip 压过的 16dp 上限（大窗那档 24dp 会把 44dp 糊成一块实色）。 */
private val ChipBlurRadiusDp = ClipboardFloatWindowMetrics.CHIP_BLUR_MAX_RADIUS_DP.toFloat()

/** chip 磨砂生效时的底色透明度；磨砂不可用 / 挂不上时回退成不透明的 `surfaceContainer`。 */
private const val ChipSurfaceAlpha = 0.60f

/** 搜索态放开 `FLAG_NOT_FOCUSABLE` 后，等 WindowManager 完成焦点事务再起键盘的延时。 */
private const val SearchFocusDelayMs = 160L

/** 跨应用拖拽迟迟收不到 ACTION_DRAG_ENDED 时，兜底恢复浮窗可见与可触摸的时限。 */
private const val ExternalDragRestoreTimeoutMs = 10_000L

/**
 * 拖动停下多久后把窗口位置落盘。
 *
 * 拖动每帧都会改 `lp`，直接写 SharedPreferences 太浪费；400ms 内没有新位移说明松手了。
 * 真正关闭窗口时 [ComponentFloatOverlayWindow.dismiss] 还会同步补存一次，不会因为防抖丢位置。
 */
private const val PositionSaveDebounceMs = 400L

/**
 * 内容 alpha 的下限阈值：低于它就把窗口模糊整个关掉。
 *
 * 背景 alpha 已经跟滑条同步，但模糊半径并不会随 alpha 变小；20% 内容配满强度模糊会看起来
 * 像“窗口根本没变透明”。所以 < 0.5 直接摘掉背景，只留内容（外壳 chrome 仍保持可见）。
 */
private const val ComponentFloatBlurMinContentAlpha = 0.5f

/**
 * 「失焦自动半透明」的系数：钉住时点窗外，内容 alpha 乘这个值。
 *
 * 0.45 是“明显变淡但仍能看清是哪条记录”的位置；再低就盖不住桌面而看不清正文。
 */
private const val ComponentFloatDimFactor = 0.45f

/**
 * 浮窗窗口根：唯一职责是把「用户按下」这一下告诉外壳。
 *
 * 为什么不能用 `setOnTouchListener`：Compose 内容会把 DOWN 消费掉，`onTouchEvent` 那条路
 * 根本收不到；只有重写 `dispatchTouchEvent`（在分发给子 View 之前）才拿得到每一次按下。
 * 自动关闭计时与「失焦自动半透明」的复位都挂在这里。
 */
private class ComponentFloatWindowRoot(context: Context) : FrameLayout(context) {

    var onTouchDown: (() -> Unit)? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) onTouchDown?.invoke()
        return super.dispatchTouchEvent(ev)
    }
}

/** 浮窗外壳圆角；顶层声明，供 object 与 [ComponentFloatShell] 共用。 */
private val ShellCornerRadius: Dp = 20.dp

/** 顶部透明拖动热区的高度：叠在内容上、不占布局高度，只用于拖动窗口。 */
private val TopDragZoneHeight: Dp = 24.dp

private const val MIN_WIDTH_DP = 220
private const val MAX_WIDTH_DP = 900
private const val MIN_HEIGHT_DP = 180
private const val MAX_HEIGHT_DP = 1200

@Composable
private fun ComponentFloatShell(
    componentType: String,
    cornerRadiusDp: Dp,
    borderColorArgb: Int,
    dismissThresholdPx: Float,
    pinned: Boolean,
    onTogglePinned: () -> Unit,
    collapsed: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    contentAlpha: Float,
    dimmed: Boolean,
    onContentAlphaChange: (Float) -> Unit,
    onContentAlphaChangeFinished: () -> Unit,
    onSwipeProgress: (Float) -> Unit,
    onSwipeRelease: (Boolean) -> Unit,
    onMove: (Int, Int) -> Unit,
    onResize: (Int, Int) -> Unit,
    onResizeFinished: () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    // 收起态整窗只剩一颗球：不画卡片 chrome，点击球展开。
    if (collapsed) {
        ComponentFloatChip(
            componentType = componentType,
            onClick = onExpand,
            onMove = onMove,
        )
        return
    }
    val isDark = isSystemInDarkTheme()
    val chromeColor = if (isDark) Color(0x78FFFFFF) else Color(0x661A1C20)
    var dragUp by remember { mutableFloatStateOf(0f) }
    var controlsOpen by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 顶部透明拖动热区：内容贴窗口顶之后，拖动入口不能再占一行高度。
            .componentFloatTopDragZone(height = TopDragZoneHeight, onMove = onMove)
            .then(
                if (borderColorArgb != 0) {
                    Modifier.border(
                        width = 0.75.dp,
                        color = Color(borderColorArgb),
                        shape = RoundedCornerShape(cornerRadiusDp),
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        // 内容 alpha 只作用于组件本身；外壳 chrome（三点 / 底条 / 缩放手柄 / 设置面板）保持可见，
        // 否则 alpha 调到 20% 后用户连“怎么调回去”都看不到。
        // 「失焦自动半透明」在此基础上再乘一个系数，只影响内容，外壳仍然清晰可点。
        val shellAlpha = if (dimmed) {
            (contentAlpha * ComponentFloatDimFactor).coerceIn(0.2f, 1f)
        } else {
            contentAlpha
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shellAlpha },
        ) {
            content()
        }

        // 顶部居中三点手柄：点一下展开外壳设置（alpha 滑条 / 钉住 / 收起成球 / 关闭）。
        // 拖动仍由根节点的顶部透明热区处理：tap 归这里，拖拽在 slop 之后由父层 consume。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(88.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    controlsOpen = !controlsOpen
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(chromeColor),
                    )
                }
            }
        }

        if (controlsOpen) {
            ComponentFloatChromePanel(
                pinned = pinned,
                onTogglePinned = onTogglePinned,
                onCollapse = {
                    controlsOpen = false
                    onCollapse()
                },
                onClose = onClose,
                contentAlpha = contentAlpha,
                onAlphaChange = onContentAlphaChange,
                onAlphaChangeFinished = onContentAlphaChangeFinished,
            )
        }

        // 底部常显小横条：实时跟手上滑收缩渐隐，超过阈值松手关闭
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(108.dp)
                .height(20.dp)
                .pointerInput(dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onDragStart = { dragUp = 0f },
                        onDragEnd = {
                            val shouldDismiss = -dragUp >= dismissThresholdPx
                            dragUp = 0f
                            onSwipeRelease(shouldDismiss)
                        },
                        onDragCancel = {
                            dragUp = 0f
                            onSwipeRelease(false)
                        },
                        onVerticalDrag = { change, delta ->
                            change.consume()
                            dragUp = (dragUp + delta).coerceAtMost(0f)
                            onSwipeProgress(dragUp)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .size(width = 60.dp, height = 3.5.dp)
                    .clip(CircleShape)
                    .background(chromeColor),
            )
        }

        // 右下角贴边圆弧手柄：拖拽缩放尺寸
        ComponentFloatResizeArcHandle(
            cornerRadius = cornerRadiusDp,
            color = chromeColor,
            onResize = onResize,
            onResizeFinished = onResizeFinished,
        )
    }
}

/** 外壳设置面板：钉住 / 收起成球 / 关闭 + 内容 alpha 滑条。 */
@Composable
private fun BoxScope.ComponentFloatChromePanel(
    pinned: Boolean,
    onTogglePinned: () -> Unit,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    contentAlpha: Float,
    onAlphaChange: (Float) -> Unit,
    onAlphaChangeFinished: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(14.dp)
    val panelColor = if (isDark) Color(0xF01E2026) else Color(0xF0F7F8FA)
    val contentColor = if (isDark) Color(0xFFF2F3F5) else Color(0xFF1A1C20)
    val accent = if (isDark) Color(0xFF4ED6A6) else Color(0xFF1E9E6A)
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 26.dp)
            .widthIn(min = 190.dp, max = 280.dp)
            .clip(shape)
            .background(panelColor)
            .border(1.dp, contentColor.copy(alpha = 0.12f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComponentFloatChromeIconButton(
                iconRes = R.drawable.ic_iconoir_pin,
                description = stringResource(R.string.component_float_pin),
                tint = if (pinned) accent else contentColor,
                onClick = onTogglePinned,
            )
            ComponentFloatChromeIconButton(
                iconRes = R.drawable.ic_iconoir_reduce,
                description = stringResource(R.string.component_float_collapse),
                tint = contentColor,
                onClick = onCollapse,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.component_float_alpha_percent, (contentAlpha * 100).roundToInt()),
                color = contentColor,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            ComponentFloatChromeIconButton(
                iconRes = R.drawable.ic_iconoir_xmark,
                description = stringResource(R.string.component_float_close),
                tint = contentColor,
                onClick = onClose,
            )
        }
        Spacer(Modifier.height(6.dp))
        ComponentFloatAlphaSlider(
            alpha = contentAlpha,
            onAlphaChange = onAlphaChange,
            onAlphaChangeFinished = onAlphaChangeFinished,
        )
    }
}

@Composable
private fun ComponentFloatChromeIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 内容 alpha 滑条：自绘而不是塞 Material3 Slider —— 外壳不依赖 MaterialTheme，
 * 自绘的轨道 / 滑块颜色跟深色 / 浅色面板一致，也不会引入一套独立的主题。
 */
@Composable
private fun ComponentFloatAlphaSlider(
    alpha: Float,
    onAlphaChange: (Float) -> Unit,
    onAlphaChangeFinished: () -> Unit,
) {
    val activeColor = Color(0xFF4ED6A6)
    val trackColor = Color(0x38FFFFFF)
    var widthPx by remember { mutableIntStateOf(1) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    onAlphaChange((down.position.x / widthPx).coerceIn(0.2f, 1f))
                    drag(down.id) { change ->
                        change.consume()
                        onAlphaChange((change.position.x / widthPx).coerceIn(0.2f, 1f))
                    }
                    onAlphaChangeFinished()
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            val radius = size.height / 2f
            drawRoundRect(color = trackColor, cornerRadius = CornerRadius(radius))
            drawRoundRect(
                color = activeColor,
                size = Size(size.width * alpha, size.height),
                cornerRadius = CornerRadius(radius),
            )
        }
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (widthPx * alpha).roundToInt().coerceIn(0, widthPx) - 5,
                        y = 0,
                    )
                }
                .size(10.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * 收起态的球：视觉与老剪贴板 chip 对齐（44dp / 16dp 圆角 / 0.60 半透明底 + 16dp 区域磨砂 /
 * 0.5dp 描边 / 4dp 投影），点一下展开，拖动移动窗口。
 *
 * 配色必须问 [MiuixTheme]：外层窗口的 `ComposeView` 没有 Miuix 主题，所以这里自带
 * [OverlayAwareModuleTheme]（同 `ClipboardItemMenuOverlayWindow` 的写法）。
 * 但主题会按用户的「界面缩放」改写 [LocalDensity]，而窗口尺寸是按**真实密度**算出来的
 * （见 `collapseToChip`），球会因此比窗口大一圈被裁掉 —— 所以进主题后先把密度还原回去。
 */
@Composable
private fun ComponentFloatChip(
    componentType: String,
    onClick: () -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val windowDensity = LocalDensity.current
    OverlayAwareModuleTheme {
        CompositionLocalProvider(LocalDensity provides windowDensity) {
            ComponentFloatChipBody(
                componentType = componentType,
                onClick = onClick,
                onMove = onMove,
            )
        }
    }
}

/**
 * 球的实体：[ComponentFloatChip] 负责主题与密度，这里只管画。
 *
 * 磨砂能不能糊只问 [canBlurInOverlay]（`OverlayBlurGate` 的唯一入口：用户悬浮窗模糊总开关 ×
 * 系统跨窗模糊能力 × 窗口硬件加速），与老 chip 同一套判断，不再看「组件卡片模糊模式」——
 * 那是面板卡片的轴，球没有卡片这一层。
 * 磨砂挂不上时（反射失败 / ROM 关掉跨窗模糊）由 [RegionBlurBackdrop] 回调降级为纯色底，
 * 不会只剩一层半透明 tint。
 */
@Composable
private fun ComponentFloatChipBody(
    componentType: String,
    onClick: () -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(ChipCornerRadiusDp.dp)
    val blurAllowed = canBlurInOverlay()
    var blurReady by remember(blurAllowed) { mutableStateOf(false) }
    val chipIcon = remember(componentType) {
        com.slideindex.app.ui.gestureActionImageVector(
            com.slideindex.app.gesture.GestureAction.FloatComponent(componentType),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(ChipShadowInsetDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ChipSizeDp.dp)
                .shadow(ChipShadowElevationDp.dp, shape, clip = false)
                .clip(shape)
                .background(
                    if (blurAllowed && blurReady) Color.Transparent else scheme.surfaceContainer,
                )
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onMove(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (blurAllowed) {
                RegionBlurBackdrop(
                    modifier = Modifier.matchParentSize(),
                    radiusDp = ChipBlurRadiusDp,
                    cornerDp = ChipCornerRadiusDp,
                    color = scheme.surfaceContainer.copy(alpha = ChipSurfaceAlpha).toArgb(),
                    alpha = 1f,
                    onBlurAvailableChanged = { blurReady = it },
                )
            }
            Icon(
                imageVector = chipIcon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(0.5.dp, scheme.onSurface.copy(alpha = 0.12f), shape),
            )
        }
    }
}

/**
 * 顶部透明拖动热区：只认窗口顶部 [height] 高的一条，叠在内容上、不占布局高度。
 *
 * 挂在根 Box 上而不是另起一层 24dp 的 Box：Compose 的命中测试里上面的兄弟节点会挡住下层，
 * 真放一层覆盖层会把下面卡片的点击/长按一起吃掉。这里等到超过 touch slop、确认是拖动之后
 * 才 consume；轻点、长按照旧落到内容上，所以只拦拖动、不消费点击。
 */
@Composable
private fun Modifier.componentFloatTopDragZone(
    height: Dp,
    onMove: (Int, Int) -> Unit,
): Modifier {
    val currentOnMove by rememberUpdatedState(onMove)
    val bandHeightPx = with(LocalDensity.current) { height.toPx() }
    return pointerInput(bandHeightPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.y > bandHeightPx) return@awaitEachGesture
            val dragStart = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                change.consume()
                currentOnMove(overSlop.x.roundToInt(), overSlop.y.roundToInt())
            } ?: return@awaitEachGesture
            drag(dragStart.id) { change ->
                change.consume()
                val delta = change.position - change.previousPosition
                currentOnMove(delta.x.roundToInt(), delta.y.roundToInt())
            }
        }
    }
}

@Composable
private fun BoxScope.ComponentFloatResizeArcHandle(
    cornerRadius: Dp,
    color: Color,
    onResize: (Int, Int) -> Unit,
    onResizeFinished: () -> Unit,
) {
    val touchSize = (cornerRadius.value + 12f).coerceAtLeast(30f).dp
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(touchSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onResizeFinished() },
                    onDragCancel = { onResizeFinished() },
                ) { change, dragAmount ->
                    change.consume()
                    onResize(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Canvas(
            modifier = Modifier
                .padding(end = 2.dp, bottom = 2.dp)
                .size(cornerRadius),
        ) {
            val radius = size.minDimension
            val strokeWidth = 2.dp.toPx()
            val inset = strokeWidth / 2f
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(-radius + inset, -radius + inset),
                size = Size((radius - inset) * 2f, (radius - inset) * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
    }
}
