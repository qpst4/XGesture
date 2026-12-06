package com.slideindex.app.clipboardoverlay

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.doOnLayout
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardPayload
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CLIPBOARD_OVERLAY_POS_UNSET
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.util.LockScreenState
import com.slideindex.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Third-party host for AOSP Clipboard Overlay: WindowManager + public overlay types.
 */
@SuppressLint("StaticFieldLeak")
object ClipboardOverlayWindow {
    private const val TAG = "ClipboardOverlayWindow"

    /** 左滑关闭动画最长约 1.1s；退场兜底要留足余量，超过这个时间还没收窗就强制摘。 */
    private const val EXIT_FALLBACK_MS = 1_800L

    /** 挂窗后迟迟没入场（入场动画没跑起来）：窗会一直透明，直接摘掉，别留一块看不见的窗。 */
    private const val ENTER_FALLBACK_MS = 8_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: ClipboardOverlayView? = null
    private var controller: ClipboardOverlayController? = null
    private var hostContext: Context? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var componentCallbacks: ComponentCallbacks? = null
    private var screenOffReceiver: BroadcastReceiver? = null
    /** 退场兜底：动画回调没来（取消 / 丢帧 / 冻结恢复后不再续）也要把窗摘掉。 */
    private var exitFallback: Runnable? = null
    /** 入场兜底：挂窗后一直没变可见就把窗摘掉。 */
    private var enterFallback: Runnable? = null
    /** 本次挂窗的卡片是否已经走完入场；只有入场完成后才允许接收触摸。 */
    private var chipEntered = false

    /** 拖动结束后要把位置写回设置；拿不到依赖时只是不记忆位置。 */
    private var settingsRepository: SettingsRepository? = null
    /** 挂窗时的设置快照：位置/横竖屏都要用。 */
    private var currentSettings: AppSettings? = null
    /** 当前是否镜像（右半边从右往左排）；用迟滞判定，见 [ClipboardOverlayPlacement.shouldMirror]。 */
    private var mirrored = false
    /**
     * 本次会话最近一次拖动值（x/y 与是否右锚定）。
     *
     * 拖动结束是异步写 DataStore，紧接着重新触发时 `readSnapshot()` 可能还没看到新值；
     * 这里留一份内存快照，下一次显示优先用它，落盘只负责跨进程/重启后的持久化。
     */
    private var sessionPosition: FloatArray? = null
    /** 上面这份内存快照属于哪个朝向；转屏后就不该再用它。 */
    private var sessionPositionLandscape = false
    /** 用户已经手动拖过：之后不再自动校正位置（否则内容变化会把刚拖好的位置顶走）。 */
    private var positionPinned = false
    private var draggingWindow = false
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val isShowing: Boolean
        get() = overlayView?.isAttachedToWindow == true

    fun show(context: Context, payload: ClipboardPayload) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, payload) }
            return
        }
        if (LockScreenState.isActive(context)) return
        val host = MessageOverlayHost.resolveHostContext(context) ?: return
        if (!PermissionHelper.canDrawOverlays(host) &&
            host !is android.accessibilityservice.AccessibilityService
        ) {
            Log.w(TAG, "overlay permission missing")
            return
        }
        val existing = controller
        if (existing != null && overlayView?.isAttachedToWindow == true) {
            existing.setClipData(payload)
            return
        }
        attach(host, payload)
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        controller?.animateOut() ?: removeImmediate()
    }

    private fun attach(host: Context, payload: ClipboardPayload) {
        val existing = controller
        if (existing != null) {
            existing.hideImmediate()
        } else {
            removeImmediate()
        }
        runCatching {
            attachUnchecked(host, payload)
        }.onFailure {
            Log.e(TAG, "attach failed", it)
            removeImmediate()
        }
    }

    private fun attachUnchecked(host: Context, payload: ClipboardPayload) {
        val repository = OverlayDependencyAccess.overlayDependencies(host)?.settingsRepository
        val settings = repository?.readSnapshot() ?: AppSettings()
        val (themed, scheme) = host.clipboardOverlayThemedContext(settings)
        val view = LayoutInflater.from(themed)
            .inflate(R.layout.clipboard_overlay, null, false) as ClipboardOverlayView
        view.applyAppColorScheme(scheme)
        val overlaySpec = OverlayMaterialSpec.fromContext(host)
        val isDark = (host.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        view.applyGlassStyle(settings.clipboardOverlayGlassEnabled, overlaySpec, isDark)
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or
                // 挂窗到"入场动画结束"之间卡片是 alpha=0 的透明态：这段时间不许吃触摸。
                // 只在 onChipEntered() 里去掉这个位，见下方说明。
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // 坐标自己算（默认落右下/左下），这样才能拖动；BOTTOM 重力的 y 语义是反的，不用它。
            gravity = Gravity.TOP or Gravity.START
            title = "ClipboardOverlay"
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        val ctrl = ClipboardOverlayController(
            context = themed,
            view = view,
            onRemoved = { removeImmediate() },
            onWindowDragStart = {
                draggingWindow = true
                positionPinned = false
                controller?.onInteraction()
            },
            onWindowDrag = ::handleWindowDrag,
            onWindowDragEnd = ::handleWindowDragEnd,
            onEntered = ::onChipEntered,
            onExitStarted = ::onChipExitStarted,
        )
        // 先把窗口量出来、把坐标算好，再 addView。
        // 否则窗口第一帧会落在 (0,0)（屏幕左上角），入场动画先开始、定位后到，
        // 看起来就是"从左上角移出到位"。离线 measure + layout 之后子 View 坐标也可用，
        // 贴边补偿（visualContentInsets）同样能算准。
        currentSettings = settings
        mirrored = anchorIsRightAnchored(view)
        if (mirrored) view.setMirrored(true)
        runCatching {
            val measureSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            view.measure(measureSpec, measureSpec)
            val initialWidth = view.measuredWidth
            val initialHeight = view.measuredHeight
            if (initialWidth > 0 && initialHeight > 0) {
                view.layout(0, 0, initialWidth, initialHeight)
                computeAnchorPosition(initialWidth, initialHeight, view)?.let { position ->
                    params.x = position[0]
                    params.y = position[1]
                }
            }
        }
        val added = runCatching { wm.addView(view, params) }
            .onFailure { Log.e(TAG, "addView failed", it) }
            .isSuccess
        if (!added) {
            currentSettings = null
            return
        }
        windowManager = wm
        overlayView = view
        controller = ctrl
        hostContext = host
        layoutParams = params
        settingsRepository = repository
        currentSettings = settings
        draggingWindow = false
        positionPinned = false
        chipEntered = false
        scheduleEnterFallback()
        // 入场动画（以及内容渲染）必须等定位落地之后再开始，否则会先在左上角淡入再被挪走。
        view.doOnLayout {
            applySavedPosition()
            ctrl.setClipData(payload)
        }
        // 首帧之后 insets padding / 内容高度还会变（图片预览、指示条、操作条），
        // 继续按锚点校正顶边，直到用户真正拖动过一次。
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (!positionPinned) applySavedPosition()
        }
        registerConfigCallbacks(host, view, ctrl)
        registerScreenOff(host)
    }

    private fun registerConfigCallbacks(
        host: Context,
        view: ClipboardOverlayView,
        ctrl: ClipboardOverlayController,
    ) {
        val callbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                val insets = host.getSystemService(WindowManager::class.java)
                    .currentWindowMetrics.windowInsets
                ctrl.onWindowInsetsChanged(insets)
                // 横竖屏各存一套位置；转屏后按新的屏幕尺寸重算，并夹回屏内。
                currentSettings = settingsRepository?.readSnapshot() ?: currentSettings
                view.post { applySavedPosition() }
            }
            override fun onLowMemory() {}
        }
        host.registerComponentCallbacks(callbacks)
        componentCallbacks = callbacks
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insetsCompat ->
            val platform = insetsCompat.toWindowInsets()
            if (platform != null) ctrl.onWindowInsetsChanged(platform)
            insetsCompat
        }
    }

    /**
     * 把存下来的**锚点**换算成窗口坐标（顶边 + 靠近的那条竖边），没拖过就用默认左下角。
     *
     * 关键点：y 只用屏幕高度换算，**不再乘窗口高度**——窗口高随内容变化时，顶边不会漂。
     * 内容/insets 定稿前 `view.height` 可能还没变，所以挂一次 layout 监听持续校正，
     * 直到用户真正拖动过（[positionPinned]）。
     */
    private fun applySavedPosition() {
        if (draggingWindow) return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return
        val position = computeAnchorPosition(view.width, view.height, view) ?: return
        // 镜像必须独立于"位置是否变化"：定位在 addView 前就完成了，这里坐标通常已经相等，
        // 若把镜像挂在位置更新后面，就永远不会执行（表现为"记住了右边、组件却还是从左往右"）。
        applyMirrorState(anchorIsRightAnchored(view))
        if (position[0] == params.x && position[1] == params.y) return
        params.x = position[0]
        params.y = position[1]
        runCatching { wm.updateViewLayout(view, params) }
    }

    /**
     * 依据"顶边 + 近边锚点"算出窗口坐标；窗口尺寸由调用方给（未挂窗时用离线测量值）。
     *
     * 返回 null 表示当前拿不到设备信息（屏幕宽高为 0），调用方保持原坐标即可。
     */
    private fun computeAnchorPosition(
        windowWidthPx: Int,
        windowHeightPx: Int,
        view: ClipboardOverlayView,
    ): IntArray? {
        val dm = view.resources.displayMetrics
        if (dm.widthPixels <= 0 || dm.heightPixels <= 0) return null
        val margin = edgeMarginPx(dm)
        val landscape = isLandscape(view)
        val session = sessionPosition?.takeIf { sessionPositionLandscape == landscape }
        val storedX: Float
        val storedY: Float
        if (session != null) {
            storedX = session[0]
            storedY = session[1]
        } else {
            val settings = currentSettings ?: AppSettings()
            val rawX = if (landscape) {
                settings.clipboardOverlayLandscapePosXFraction
            } else {
                settings.clipboardOverlayPosXFraction
            }
            val rawY = if (landscape) {
                settings.clipboardOverlayLandscapePosYFraction
            } else {
                settings.clipboardOverlayPosYFraction
            }
            storedX = if (rawX == CLIPBOARD_OVERLAY_POS_UNSET) 0f else rawX
            storedY = if (rawY == CLIPBOARD_OVERLAY_POS_UNSET) 1f else rawY
        }
        val nextX = ClipboardOverlayPlacement.decodeX(storedX, dm.widthPixels, windowWidthPx, margin)
        val nextY = ClipboardOverlayPlacement.decodeY(storedY, dm.heightPixels, windowHeightPx, margin)
        val bounds = visibleClampBounds(view, dm, margin)
        return intArrayOf(
            nextX.coerceIn(bounds[0], bounds[1]),
            nextY.coerceIn(bounds[2], bounds[3]),
        )
    }

    /** 当前锚定的是不是右侧（x 存进 `[-0.5, -1]` = 右锚定）。 */
    private fun anchorIsRightAnchored(view: ClipboardOverlayView): Boolean {
        val landscape = isLandscape(view)
        val session = sessionPosition?.takeIf { sessionPositionLandscape == landscape }
        if (session != null) return ClipboardOverlayPlacement.isRightAnchored(session[0])
        val settings = currentSettings ?: return false
        val rawX = if (landscape) {
            settings.clipboardOverlayLandscapePosXFraction
        } else {
            settings.clipboardOverlayPosXFraction
        }
        return ClipboardOverlayPlacement.isRightAnchored(rawX)
    }

    private fun handleWindowDrag(dx: Float, dy: Float) {
        val view = overlayView ?: return
        if (!view.isAttachedToWindow) return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        // 拖动中续命，避免自动关闭计时在拖到一半时把浮窗收掉。
        controller?.onInteraction()
        val dm = view.resources.displayMetrics
        val bounds = visibleClampBounds(view, dm, edgeMarginPx(dm))
        params.x = (params.x + dx.roundToInt()).coerceIn(bounds[0], bounds[1])
        params.y = (params.y + dy.roundToInt()).coerceIn(bounds[2], bounds[3])
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun handleWindowDragEnd() {
        draggingWindow = false
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return
        val dm = view.resources.displayMetrics
        val margin = edgeMarginPx(dm)
        val landscape = isLandscape(view)
        val bounds = visibleClampBounds(view, dm, margin)
        params.x = params.x.coerceIn(bounds[0], bounds[1])
        params.y = params.y.coerceIn(bounds[2], bounds[3])
        runCatching { wm.updateViewLayout(view, params) }
        positionPinned = true
        val mirroredNow = ClipboardOverlayPlacement.shouldMirror(
            windowLeftPx = params.x,
            windowWidthPx = view.width,
            screenWidthPx = dm.widthPixels,
            hysteresisPx = (ClipboardOverlayPlacement.MIRROR_HYSTERESIS_DP * dm.density).roundToInt(),
            current = mirrored,
        )
        applyMirrorState(mirroredNow)
        // 先更新内存快照（下一次显示立刻生效），再异步落盘。
        val xStored = ClipboardOverlayPlacement.encodeX(
            leftPx = params.x,
            screenPx = dm.widthPixels,
            windowPx = view.width,
            rightAnchored = mirroredNow,
        )
        val yStored = ClipboardOverlayPlacement.encodeY(params.y, dm.heightPixels)
        sessionPosition = floatArrayOf(xStored, yStored)
        sessionPositionLandscape = landscape
        persistPosition(xStored, yStored, landscape)
    }

    private fun persistPosition(xStored: Float, yStored: Float, landscape: Boolean) {
        val repository = settingsRepository ?: return
        persistScope.launch {
            runCatching {
                repository.setClipboardOverlayPosition(xStored, yStored, landscape)
            }
        }
    }

    /** 应用镜像状态（内容从右往左排）；侧别没变就不动，避免多余 relayout。 */
    private fun applyMirrorState(target: Boolean) {
        if (target == mirrored) return
        mirrored = target
        overlayView?.setMirrored(target)
    }

    private fun edgeMarginPx(dm: DisplayMetrics): Int =
        (ClipboardOverlayPlacement.EDGE_MARGIN_DP * dm.density).roundToInt()

    /**
     * 窗口坐标允许范围：按**可见卡片**算，不是按窗口矩形算。
     *
     * 浮窗本体在窗口里有内缩（预览块外框 12dp、操作条右侧 20dp、底部系统栏 padding），
     * 只夹窗口的话会"窗口贴边、卡还离边一大截"。这里把内缩补偿掉，
     * 允许窗口少量越出屏幕（越出的部分本来也是透明的）。
     */
    private fun visibleClampBounds(
        view: ClipboardOverlayView,
        dm: DisplayMetrics,
        margin: Int,
    ): IntArray {
        val insets = view.visualContentInsets()
        val minX = margin - insets.left
        val minY = margin - insets.top
        val maxX = (dm.widthPixels - view.width - margin + insets.right).coerceAtLeast(minX)
        val maxY = (dm.heightPixels - view.height - margin + insets.bottom).coerceAtLeast(minY)
        return intArrayOf(minX, maxX, minY, maxY)
    }

    private fun isLandscape(view: View): Boolean =
        view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun registerScreenOff(host: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (Intent.ACTION_SCREEN_OFF == intent.action) {
                    dismiss()
                }
            }
        }
        ContextCompat.registerReceiver(
            host,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        screenOffReceiver = receiver
    }

    /**
     * 入场动画结束、卡片真的可见之后才允许吃触摸。
     *
     * `clipboard_overlay.xml` 根布局是 `alpha=0`，从挂窗到入场动画跑完之间这块窗是"纯透明"的。
     * 此时若就可触摸，一旦入场动画没跑起来（进程被冻结、动画被取消、代码提前 return），
     * 就会留下一块**看不见、却把所有触摸都吞掉**的窗（实测现场：左下角 224×142dp 点不动）。
     */
    private fun onChipEntered() {
        chipEntered = true
        cancelEnterFallback()
        cancelExitFallback()
        setWindowTouchable(true)
    }

    /**
     * 开始退场（淡出 / 左滑关闭）：立刻停止吃触摸，并挂一个"到点一定摘窗"的兜底。
     *
     * 退场动画只有约 400ms，但动画回调可能因取消 / 丢帧 / 进程冻结而永远不来；
     * 只要窗口还挂着，那块区域就点不动。摘窗不能只交给回调的可靠性。
     */
    private fun onChipExitStarted() {
        chipEntered = false
        setWindowTouchable(false)
        scheduleExitFallback()
    }

    /** 只按需增删 [WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE]，保留其它位。 */
    private fun setWindowTouchable(touchable: Boolean) {
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val currentlyTouchable = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
        if (touchable == currentlyTouchable) return
        params.flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "updateViewLayout(touchable=$touchable) failed", it) }
    }

    private fun scheduleExitFallback() {
        cancelExitFallback()
        val handle = Runnable {
            exitFallback = null
            Log.w(TAG, "exit fallback: force remove")
            controller?.hideImmediate()
            removeImmediate()
        }
        exitFallback = handle
        mainHandler.postDelayed(handle, EXIT_FALLBACK_MS)
    }

    private fun cancelExitFallback() {
        exitFallback?.let { mainHandler.removeCallbacks(it) }
        exitFallback = null
    }

    private fun scheduleEnterFallback() {
        cancelEnterFallback()
        val handle = Runnable {
            enterFallback = null
            if (chipEntered) return@Runnable
            Log.w(TAG, "enter fallback: chip never became visible, remove window")
            controller?.hideImmediate()
            removeImmediate()
        }
        enterFallback = handle
        mainHandler.postDelayed(handle, ENTER_FALLBACK_MS)
    }

    private fun cancelEnterFallback() {
        enterFallback?.let { mainHandler.removeCallbacks(it) }
        enterFallback = null
    }

    private fun removeImmediate() {
        cancelEnterFallback()
        cancelExitFallback()
        val view = overlayView
        val wm = windowManager
        // 先无条件尝试摘窗，再清状态。反过来的写法（先判 isAttachedToWindow、为假就跳过 removeView
        // 却照样清空状态）会留下"状态没了、窗还在"的僵尸窗：之后 dismiss() / 熄屏都找不到它，
        // 只能等窗口 token 自己死掉，而它在这期间一直吃触摸。
        if (view != null && wm != null) {
            runCatching { wm.removeViewImmediate(view) }
                .onFailure {
                    Log.w(TAG, "removeViewImmediate failed", it)
                    runCatching { wm.removeView(view) }
                }
        }
        hostContext?.let { host ->
            componentCallbacks?.let { runCatching { host.unregisterComponentCallbacks(it) } }
            screenOffReceiver?.let { runCatching { host.unregisterReceiver(it) } }
        }
        overlayView = null
        controller = null
        windowManager = null
        hostContext = null
        layoutParams = null
        componentCallbacks = null
        screenOffReceiver = null
        settingsRepository = null
        currentSettings = null
        mirrored = false
        draggingWindow = false
        chipEntered = false
        positionPinned = false
    }
}
