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

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: ClipboardOverlayView? = null
    private var controller: ClipboardOverlayController? = null
    private var hostContext: Context? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var componentCallbacks: ComponentCallbacks? = null
    private var screenOffReceiver: BroadcastReceiver? = null

    /** 拖动结束后要把位置写回设置；拿不到依赖时只是不记忆位置。 */
    private var settingsRepository: SettingsRepository? = null
    /** 挂窗时的设置快照：位置/横竖屏都要用。 */
    private var currentSettings: AppSettings? = null
    /** 当前是否镜像（右半边从右往左排）；用迟滞判定，见 [ClipboardOverlayPlacement.shouldMirror]。 */
    private var mirrored = false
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
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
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
                controller?.onInteraction()
            },
            onWindowDrag = ::handleWindowDrag,
            onWindowDragEnd = ::handleWindowDragEnd,
        )
        val added = runCatching { wm.addView(view, params) }
            .onFailure { Log.e(TAG, "addView failed", it) }
            .isSuccess
        if (!added) return
        windowManager = wm
        overlayView = view
        controller = ctrl
        hostContext = host
        layoutParams = params
        settingsRepository = repository
        currentSettings = settings
        mirrored = false
        // 窗口是 WRAP_CONTENT：必须等实测宽高出来才能把比例换算成坐标。
        view.doOnLayout { applySavedPosition() }
        view.post { ctrl.setClipData(payload) }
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

    /** 把存下来的归一化比例换算成窗口坐标；没拖过就用默认左下角。 */
    private fun applySavedPosition() {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return
        val dm = view.resources.displayMetrics
        val margin = edgeMarginPx(dm)
        val landscape = isLandscape(view)
        val settings = currentSettings ?: AppSettings()
        val xFraction = if (landscape) {
            settings.clipboardOverlayLandscapePosXFraction
        } else {
            settings.clipboardOverlayPosXFraction
        }
        val yFraction = if (landscape) {
            settings.clipboardOverlayLandscapePosYFraction
        } else {
            settings.clipboardOverlayPosYFraction
        }
        params.x = ClipboardOverlayPlacement.denormalize(
            fraction = if (xFraction == CLIPBOARD_OVERLAY_POS_UNSET) 0f else xFraction,
            screenPx = dm.widthPixels,
            windowPx = view.width,
            marginPx = margin,
        )
        params.y = ClipboardOverlayPlacement.denormalize(
            fraction = if (yFraction == CLIPBOARD_OVERLAY_POS_UNSET) 1f else yFraction,
            screenPx = dm.heightPixels,
            windowPx = view.height,
            marginPx = margin,
        )
        runCatching { wm.updateViewLayout(view, params) }
        updateMirror(params.x, view.width, dm.widthPixels, margin, dm.density)
    }

    private fun handleWindowDrag(dx: Float, dy: Float) {
        val view = overlayView ?: return
        if (!view.isAttachedToWindow) return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        // 拖动中续命，避免自动关闭计时在拖到一半时把浮窗收掉。
        controller?.onInteraction()
        params.x += dx.roundToInt()
        params.y += dy.roundToInt()
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun handleWindowDragEnd() {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return
        val dm = view.resources.displayMetrics
        val margin = edgeMarginPx(dm)
        params.x = ClipboardOverlayPlacement.clamp(params.x, dm.widthPixels, view.width, margin)
        params.y = ClipboardOverlayPlacement.clamp(params.y, dm.heightPixels, view.height, margin)
        runCatching { wm.updateViewLayout(view, params) }
        val landscape = isLandscape(view)
        updateMirror(params.x, view.width, dm.widthPixels, margin, dm.density)
        persistPosition(params.x, params.y, dm, view.width, view.height, margin, landscape)
    }

    private fun persistPosition(
        x: Int,
        y: Int,
        dm: DisplayMetrics,
        windowWidthPx: Int,
        windowHeightPx: Int,
        marginPx: Int,
        landscape: Boolean,
    ) {
        val repository = settingsRepository ?: return
        val xFraction = ClipboardOverlayPlacement.normalize(x, dm.widthPixels, windowWidthPx, marginPx)
        val yFraction = ClipboardOverlayPlacement.normalize(y, dm.heightPixels, windowHeightPx, marginPx)
        persistScope.launch {
            runCatching {
                repository.setClipboardOverlayPosition(xFraction, yFraction, landscape)
            }
        }
    }

    /** 松手才翻面：拖过中线时用 ±迟滞 判定，避免来回抖。 */
    private fun updateMirror(
        leftPx: Int,
        windowWidthPx: Int,
        screenWidthPx: Int,
        marginPx: Int,
        density: Float,
    ) {
        val hysteresisPx = (ClipboardOverlayPlacement.MIRROR_HYSTERESIS_DP * density).roundToInt()
        val target = ClipboardOverlayPlacement.shouldMirror(
            windowLeftPx = leftPx,
            windowWidthPx = windowWidthPx,
            screenWidthPx = screenWidthPx,
            hysteresisPx = hysteresisPx,
            current = mirrored,
        )
        if (target == mirrored) return
        mirrored = target
        overlayView?.setMirrored(target)
    }

    private fun edgeMarginPx(dm: DisplayMetrics): Int =
        (ClipboardOverlayPlacement.EDGE_MARGIN_DP * dm.density).roundToInt()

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

    private fun removeImmediate() {
        val view = overlayView
        val wm = windowManager
        if (view != null && wm != null && view.isAttachedToWindow) {
            runCatching { wm.removeViewImmediate(view) }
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
    }
}
