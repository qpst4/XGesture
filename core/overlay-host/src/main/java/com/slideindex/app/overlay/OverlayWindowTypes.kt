package com.slideindex.app.overlay

/*
 * Portions derived from SideGesture (https://github.com/aaronzzx/gulugulu)
 * Licensed under Apache-2.0. Modified for com.slideindex.app.
 */

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * WindowManager overlay types and flags aligned with SideGesture (gulugulu):
 * prefer [TYPE_ACCESSIBILITY_OVERLAY] when the accessibility service is active.
 */
object OverlayWindowTypes {

    private const val PERMISSION_HIDE_OVERLAY_WINDOWS = "android.permission.HIDE_OVERLAY_WINDOWS"
    private const val OPLUS_ANTI_FRAUD_MAX_ALPHA = 0.94f
    private const val OPLUS_ANTI_FRAUD_AREA_THRESHOLD = 0.94f
    private val OPLUS_SAFECENTER_PACKAGES = listOf(
        "com.oplus.safecenter",
        "com.coloros.safecenter",
    )
    private val oplusAntiFraudDetectorCache = AtomicReference<Boolean?>(null)
    private val hideOverlayPermissionCache = ConcurrentHashMap<String, Boolean>()

    fun isOplusAntiFraudRom(
        manufacturer: String = Build.MANUFACTURER,
        brand: String = Build.BRAND,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        val identity = "$manufacturer $brand".lowercase()
        return identity.contains("oneplus") ||
            identity.contains("oppo") ||
            identity.contains("oplus") ||
            identity.contains("realme")
    }

    internal fun clearOplusDetectorCacheForTest() {
        oplusAntiFraudDetectorCache.set(null)
    }

    internal fun hasOplusAntiFraudDetector(
        sdkInt: Int,
        isPackageInstalled: (String) -> Boolean?,
        fallbackBrandCheck: () -> Boolean = { isOplusAntiFraudRom(sdkInt = sdkInt) },
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        var queryFailed = false
        for (pkg in OPLUS_SAFECENTER_PACKAGES) {
            when (isPackageInstalled(pkg)) {
                true -> return true
                false -> Unit
                null -> queryFailed = true
            }
        }
        return if (queryFailed) fallbackBrandCheck() else false
    }

    /**
     * Detects whether Oplus SafeCenter (`com.oplus.safecenter` / `com.coloros.safecenter`) is
     * present on Android 15+, falling back to manufacturer/brand matching only if package lookup
     * fails unexpectedly. This covers ColorOS/OxygenOS/Realme UI ports and future sub-brands
     * while leaving AOSP/LineageOS/PixelOS custom ROMs on OnePlus/OPPO hardware untouched.
     */
    fun hasOplusAntiFraudDetector(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        oplusAntiFraudDetectorCache.get()?.let { return it }
        val detected = hasOplusAntiFraudDetector(
            sdkInt = Build.VERSION.SDK_INT,
            isPackageInstalled = { pkg ->
                try {
                    context.packageManager.getPackageInfo(pkg, 0)
                    true
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                } catch (_: Throwable) {
                    null
                }
            },
        )
        oplusAntiFraudDetectorCache.set(detected)
        return detected
    }

    internal fun sanitizeOplusAntiFraudParams(
        params: WindowManager.LayoutParams,
        displayWidthPx: Int,
        displayHeightPx: Int,
        isOplusRom: Boolean = isOplusAntiFraudRom(),
    ): Boolean {
        if (!isOplusRom || displayWidthPx <= 0 || displayHeightPx <= 0) return false
        val isMonitoredOverlay =
            params.type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY ||
                params.type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        if (!isMonitoredOverlay) return false

        val effectiveWidth = if (params.width == WindowManager.LayoutParams.MATCH_PARENT || params.width >= displayWidthPx) {
            displayWidthPx
        } else {
            params.width
        }
        val effectiveHeight = if (params.height == WindowManager.LayoutParams.MATCH_PARENT || params.height >= displayHeightPx) {
            displayHeightPx
        } else {
            params.height
        }
        if (effectiveWidth <= 0 || effectiveHeight <= 0) return false

        val areaFraction = (effectiveWidth.toDouble() * effectiveHeight.toDouble()) /
            (displayWidthPx.toDouble() * displayHeightPx.toDouble())
        if (areaFraction < OPLUS_ANTI_FRAUD_AREA_THRESHOLD) return false
        if (params.alpha <= OPLUS_ANTI_FRAUD_MAX_ALPHA) return false

        params.alpha = OPLUS_ANTI_FRAUD_MAX_ALPHA
        return true
    }

    /**
     * Clamps alpha on full-screen `TYPE_ACCESSIBILITY_OVERLAY` and `TYPE_APPLICATION_OVERLAY`
     * windows below Oplus SafeCenter's "black floating window" anti-fraud detector threshold
     * (size_percent=95, alpha_percent=95) without cropping window height.
     */
    fun sanitizeOplusAntiFraudOverlay(
        params: WindowManager.LayoutParams,
        context: Context,
    ): Boolean {
        if (!hasOplusAntiFraudDetector(context)) return false
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val bounds = runCatching { wm?.currentWindowMetrics?.bounds }.getOrNull()
        val displayWidth = bounds?.width()?.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        val displayHeight = bounds?.height()?.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
        return sanitizeOplusAntiFraudParams(params, displayWidth, displayHeight, isOplusRom = true)
    }

    internal fun clearHideOverlayCacheForTest() {
        hideOverlayPermissionCache.clear()
    }

    internal fun packageHidesApplicationOverlays(
        packageName: String?,
        selfPackage: String,
        checkPermission: (String) -> Boolean,
    ): Boolean {
        if (packageName.isNullOrBlank() || packageName == selfPackage) return false
        hideOverlayPermissionCache[packageName]?.let { return it }
        val result = runCatching { checkPermission(packageName) }.getOrNull() ?: return false
        return hideOverlayPermissionCache.putIfAbsent(packageName, result) ?: result
    }

    /**
     * Returns true when the current foreground application holds
     * `android.permission.HIDE_OVERLAY_WINDOWS` (e.g., banking/brokerage apps),
     * meaning `WindowManager` will force-hide `TYPE_APPLICATION_OVERLAY` windows.
     */
    fun foregroundHidesApplicationOverlays(context: Context): Boolean {
        val service = OverlayHostRuntime.accessibilityHostContext?.invoke() as? AccessibilityService
            ?: return false
        val selfPkg = context.packageName
        val foregroundPkg = runCatching {
            val appWindows = service.windows.orEmpty()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPictureMode }
            val focusedFirst = appWindows.sortedByDescending { it.isFocused }
            // Apps that set filterTouchesWhenObscured hide their root from services not declared as
            // accessibility tools, so a front window without a root counts as protected. Not cached:
            // a transient null root only affects the current call.
            for (window in focusedFirst) {
                val root = runCatching { window.root }
                if (root.isSuccess && root.getOrNull() == null) return true
                if (root.getOrNull()?.packageName?.toString() != selfPkg) break
            }
            focusedFirst.firstNotNullOfOrNull { window ->
                val pkg = runCatching { window.root?.packageName?.toString() }.getOrNull()
                pkg?.takeIf { it.isNotBlank() && it != selfPkg }
            }
        }.getOrNull() ?: runCatching {
            service.rootInActiveWindow?.packageName?.toString()
                ?.takeIf { it.isNotBlank() && it != selfPkg }
        }.getOrNull()

        return packageHidesApplicationOverlays(foregroundPkg, selfPkg) { targetPkg ->
            context.packageManager.checkPermission(PERMISSION_HIDE_OVERLAY_WINDOWS, targetPkg) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    /** Prevent overlay windows from overriding system brightness (OEM bugs if unset or re-added). */
    fun ensureNoBrightnessOverride(params: WindowManager.LayoutParams) {
        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        params.buttonBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }

    fun overlayWindowType(context: Context): Int {
        val a11yHost = OverlayHostRuntime.accessibilityHostContext?.invoke()
        val base = unwrapOverlayHost(context)
        val hostBase = a11yHost?.let { unwrapOverlayHost(it) }
        val isA11yContext = base is android.accessibilityservice.AccessibilityService ||
            (hostBase != null && base == hostBase)
        val a11yEnabled = OverlayHostRuntime.isAccessibilityServiceEnabled?.invoke(context) ?: false
        return if (isA11yContext && a11yEnabled) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
    }

    /** 剥除 [ContextThemeWrapper] / [android.window.WindowContext] 包装，用于窗口类型判定。 */
    internal fun unwrapOverlayHost(context: Context): Context {
        var current = context
        while (current is ContextThemeWrapper) {
            current = current.baseContext
        }
        if (current.javaClass.name == "android.window.WindowContext") {
            val base = (current as? ContextWrapper)?.baseContext
            if (base != null) {
                current = base
            }
        }
        return current
    }

    /**
     * FV 风格圆环启动器及全屏启动器面板：
     * 优先使用 [TYPE_APPLICATION_OVERLAY]，彻底避免部分 OEM（如 Meizu Flyme）对 [TYPE_ACCESSIBILITY_OVERLAY] 窗口强制叠加 80% alpha（0.7998047）导致面板背景发灰、图标发虚半透明的底层系统限制。
     */
    fun fullscreenLauncherWindowType(context: Context): Int {
        if (android.provider.Settings.canDrawOverlays(context) &&
            !foregroundHidesApplicationOverlays(context)
        ) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        return overlayWindowType(context)
    }

    /**
     * 取词/搜图/搜索等内容面板：默认 [TYPE_APPLICATION_OVERLAY]，
     * 使 [overlayWindowType] 的 chrome（悬浮球、边缘触钮）稳定叠在面板之上；
     * 若当前前台应用声明了 `HIDE_OVERLAY_WINDOWS`，且无障碍服务可用，
     * 临时提升至 [TYPE_ACCESSIBILITY_OVERLAY] 避免被系统强制隐藏。
     */
    fun contentPanelWindowType(context: Context): Int {
        if (foregroundHidesApplicationOverlays(context)) {
            val a11yType = overlayWindowType(context)
            if (a11yType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                return a11yType
            }
        }
        return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    }

    /**
     * 边缘捕获/触钮视觉等小块 overlay：统一使用 [overlayWindowType]，
     * 避免因 Window Type 差异导致 TYPE_ACCESSIBILITY_OVERLAY 面板强行压在 TYPE_APPLICATION_OVERLAY 悬浮球上方。
     */
    fun captureOverlayWindowType(context: Context): Int = overlayWindowType(context)

    fun createCaptureParams(
        context: Context,
        title: String? = null,
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            captureOverlayWindowType(context),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).also {
            title?.let { name -> it.title = name }
            ensureNoBrightnessOverride(it)
            it.flags = it.flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            it.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            applyCaptureTouchFlags(it)
        }
    }

    fun createPresentationParams(context: Context): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(context),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).also {
            ensureNoBrightnessOverride(it)
            applyPresentationPassthroughFlags(it)
        }
    }

    fun applyFullScreen(params: WindowManager.LayoutParams) {
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 0
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        params.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    fun applyCaptureTouchFlags(params: WindowManager.LayoutParams) {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    fun applyPresentationPassthroughFlags(params: WindowManager.LayoutParams) {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    fun applyPresentationInteractiveFlags(params: WindowManager.LayoutParams) {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    fun applyPreviewPresentationFlags(params: WindowManager.LayoutParams) {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    fun applyExclusionPassthroughFlags(params: WindowManager.LayoutParams) {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }
}
