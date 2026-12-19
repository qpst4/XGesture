package com.slideindex.app.overlay

/*
 * Portions derived from FanFreeform / Hyper手势 (https://github.com/oxohang/FanFreeform)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.resolveHoneycombLongPressArmed
import com.slideindex.app.util.PermissionHelper

@SuppressLint("StaticFieldLeak") // Overlay singleton; controller cleared in releaseOverlayState()
object HoneycombAppPickerOverlayWindow {
    private const val TAG = "HoneycombOverlay"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var controller: HoneycombOverlayController? = null
    private var appContext: Context? = null
    private val screenOffDismissReceiver = ScreenOffDismissReceiver { dismiss() }
    /** Browse mode stays open after the edge gesture session ends. */
    private var persistAfterSessionEnd = false

    val isShowing: Boolean get() = controller?.isVisible == true

    fun show(
        context: Context,
        settings: AppSettings,
        anchorRawX: Float,
        anchorRawY: Float,
        externalTracking: Boolean,
        onLaunch: (QuickLauncherItem, Boolean) -> Unit,
        /** 触发侧；左右侧触发时优先按它决定蜂窝开在左角还是右角，不再看手指坐标。 */
        panelSide: PanelSide? = null,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            var result = false
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                result = show(
                    context,
                    settings,
                    anchorRawX,
                    anchorRawY,
                    externalTracking,
                    onLaunch,
                    panelSide,
                )
                latch.countDown()
            }
            runCatching { latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
            return result
        }

        val items = settings.honeycombLauncher.honeycombRuntimeItems()
        if (items.isEmpty()) {
            Log.w(TAG, "show: honeycomb launcher list is empty")
            return false
        }
        if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
            Log.w(TAG, "show: accessibility service not enabled")
            return false
        }

        val hostContext = overlayHostContext()
            ?: run {
                Log.w(TAG, "show: accessibility service not connected")
                return false
            }
        val deps = OverlayDependencyAccess.overlayDependencies(hostContext)
        val appRepository = deps?.appRepository
        val apps = appRepository?.getCachedApps().orEmpty()
        val appsByPackage = apps.associateBy { it.packageName }
        // 图标底板要按蜂窝实际使用的形状来烤；形状算在解析图标之前
        val displayConfig = HoneycombDisplayConfig.from(settings)
        val targets = HoneycombTargetResolver.resolve(
            hostContext,
            items,
            appsByPackage,
            appRepository,
            settings.activityShortcuts,
            settings.shellCommands,
            displayConfig.iconShape,
        )
        if (targets.isEmpty()) {
            Log.w(TAG, "show: no resolvable honeycomb targets")
            return false
        }

        // 按住滑选的前提是「调用方之后会持续喂手指坐标」：目前只有触钮持续触发（槽位直接绑
        // 蜂窝）和悬浮球长按会这么做。没有人喂坐标的入口——快速启动器条目、圆环/轮盘槽位、
        // 悬浮球单击、宏等——若仍按按住滑选打开，overlay 会等一个永远不会到来的 MOVE：
        // 表现为冻住不跟手，或被边缘自走逻辑带着乱飘；桥接会话结束还会把它顺手收掉。
        // 因此模式在这里按「有没有流」派生，不再读用户设置（设置页的两种模式已删除）。
        val browseMode = !externalTracking
        val effectiveConfig = if (browseMode) {
            displayConfig.copy(honeycombMode = HoneycombDisplayConfig.MODE_BROWSE)
        } else {
            displayConfig
        }
        val screenWidth = hostContext.resources.displayMetrics.widthPixels
        val corner = when (panelSide) {
            PanelSide.LEFT -> HoneycombCorner.LEFT
            PanelSide.RIGHT -> HoneycombCorner.RIGHT
            else -> if (anchorRawX < screenWidth * 0.5f) {
                HoneycombCorner.LEFT
            } else {
                HoneycombCorner.RIGHT
            }
        }

        val overlayController = controller ?: HoneycombOverlayController(hostContext, mainHandler).also {
            controller = it
        }
        persistAfterSessionEnd = browseMode || externalTracking

        val launchCallback = onLaunch
        if (appRepository != null) {
            val iconSizePx = (
                displayConfig.honeycombIconSizeDp *
                    hostContext.resources.displayMetrics.density
                ).toInt()
            HoneycombIconLoader.warmAppIcons(appRepository, items, iconSizePx)
        }
        val shown = overlayController.show(
            targets,
            corner,
            anchorRawX,
            anchorRawY,
            effectiveConfig,
            object : HoneycombOverlayController.Listener {
                override fun onLaunch(target: HoneycombRuntimeTarget, selectionPressDurationMs: Long) {
                    val longPressArmed = resolveLaunchLongPressArmed(
                        settings = settings,
                        selectionPressDurationMs = selectionPressDurationMs
                    )
                    screenOffDismissReceiver.unregister()
                    releaseOverlayState()
                    launchCallback(target.item, longPressArmed)
                }

                override fun onClosed() {
                    screenOffDismissReceiver.unregister()
                    releaseOverlayState()
                }
            }
        )
        if (!shown) return false

        appContext = hostContext
        screenOffDismissReceiver.register(hostContext)
        if (externalTracking) {
            overlayController.externalMove(anchorRawX, anchorRawY)
        }
        if (appRepository != null && targets.any { it.icon == null }) {
            HoneycombIconLoader.loadMissingIconsAsync(
                context = hostContext,
                targets = targets,
                appsByPackage = appsByPackage,
                appRepository = appRepository,
                activityShortcuts = settings.activityShortcuts,
                shellCommands = settings.shellCommands,
                iconShape = displayConfig.iconShape,
                onIconsReady = {
                    if (controller === overlayController && overlayController.isVisible) {
                        overlayController.refreshIcons()
                    }
                }
            )
        }
        return true
    }

    fun updatePointer(rawX: Float, rawY: Float) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updatePointer(rawX, rawY) }
            return
        }
        controller?.externalMove(rawX, rawY)
    }

    /** 持续触发 / 悬浮球长按松手：把最后坐标交给 overlay，由它决定启动还是收起。 */
    fun confirmSelection(rawX: Float, rawY: Float) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { confirmSelection(rawX, rawY) }
            return
        }
        updatePointer(rawX, rawY)
        controller?.externalUp(rawX, rawY, false)
    }

    /** Called when the edge gesture session ends; browse-mode overlays may stay open. */
    fun onGestureSessionEnd() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onGestureSessionEnd() }
            return
        }
        if (persistAfterSessionEnd) return
        dismiss()
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        controller?.removeNow()
        screenOffDismissReceiver.unregister()
        releaseOverlayState()
    }

    private fun releaseOverlayState() {
        controller = null
        appContext = null
        persistAfterSessionEnd = false
    }

    private fun resolveLaunchLongPressArmed(
        settings: AppSettings,
        selectionPressDurationMs: Long
    ): Boolean = settings.resolveHoneycombLongPressArmed(selectionPressDurationMs.coerceAtLeast(0L))
}
