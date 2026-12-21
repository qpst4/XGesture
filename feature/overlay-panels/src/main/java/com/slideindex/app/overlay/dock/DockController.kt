package com.slideindex.app.overlay.dock

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockRecentAppsStore
import com.slideindex.app.settings.DockSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Dock 栏生命周期与可见性状态机控制器。
 * 由 `EdgeOverlayHost` 构造持有并随无障碍服务生命周期启停。
 */
class DockController(
    private val hostContext: Context,
    private val scope: CoroutineScope,
    private val foregroundTargetFlow: StateFlow<AppTarget?>,
    private val onExecuteAction: (action: GestureAction, rawX: Float, rawY: Float) -> Unit,
    private val onLaunchApp: (packageName: String, cloneUserId: Int) -> Unit,
    private val onLaunchAppFreeform: (packageName: String, cloneUserId: Int) -> Unit,
    private val onCloseApp: (packageName: String) -> Unit,
    private val onForceStopApp: (packageName: String) -> Unit,
    private val onOpenAppInfo: (packageName: String) -> Unit,
    private val onOpenDockSettings: () -> Unit,
    private val onResolveActionLabel: (action: GestureAction, customLabel: String) -> String,
    private val hasBrightnessAccess: () -> Boolean = { true },
    private val readBrightnessFraction: () -> Float = { 0.5f },
    private val writeBrightnessFraction: (fraction: Float, duringGesture: Boolean, commitAutoAdj: Boolean) -> Boolean = { _, _, _ -> false },
    private val readAutoBrightnessEnabled: () -> Boolean = { false },
    private val toggleAutoBrightness: () -> Boolean? = { null },
    private val notEnabledToastText: () -> String,
) {
    private val manager = DockOverlayManager(
        hostContext = hostContext,
        scope = scope,
        callbacks = object : DockHostCallbacks {
            override fun executeAction(action: GestureAction, rawX: Float, rawY: Float) {
                onExecuteAction(action, rawX, rawY)
            }

            override fun launchApp(packageName: String, cloneUserId: Int) {
                onLaunchApp(packageName, cloneUserId)
            }

            override fun launchAppFreeform(packageName: String, cloneUserId: Int) {
                onLaunchAppFreeform(packageName, cloneUserId)
            }

            override fun closeApp(packageName: String) {
                onCloseApp(packageName)
            }

            override fun forceStopApp(packageName: String) {
                onForceStopApp(packageName)
            }

            override fun openAppInfo(packageName: String) {
                onOpenAppInfo(packageName)
            }

            override fun openDockSettings() {
                onOpenDockSettings()
            }

            override fun resolveActionLabel(action: GestureAction, customLabel: String): String {
                return onResolveActionLabel(action, customLabel)
            }

            override fun hasBrightnessAccess(): Boolean = this@DockController.hasBrightnessAccess()

            override fun readBrightnessFraction(): Float = this@DockController.readBrightnessFraction()

            override fun writeBrightnessFraction(
                fraction: Float,
                duringGesture: Boolean,
                commitAutoAdj: Boolean,
            ): Boolean = this@DockController.writeBrightnessFraction(fraction, duringGesture, commitAutoAdj)

            override fun readAutoBrightnessEnabled(): Boolean = this@DockController.readAutoBrightnessEnabled()

            override fun toggleAutoBrightness(): Boolean? = this@DockController.toggleAutoBrightness()
        },
    )

    private var collectJob: Job? = null
    private val excludedRecentPackagesFlow = MutableStateFlow<Set<String>>(emptySet())
    private var latestConfig: DockConfig = DockConfig()
    private var latestRecents: List<AppTarget> = emptyList()
    private var latestForeground: AppTarget? = null
    private var imeVisible: Boolean = false
    private var tempHidden: Boolean = false
    private var isLandscape: Boolean = false
    private var foregroundAppSuppressed: Boolean = false
    private var started: Boolean = false

    fun start() {
        if (started) return
        started = true
        DockSettingsStore.read(hostContext)
        DockRecentAppsStore.ensureLoaded(hostContext)
        isLandscape = hostContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        collectJob = scope.launch {
            combine(
                DockSettingsStore.config,
                DockRecentAppsStore.recentTargets,
                foregroundTargetFlow,
                excludedRecentPackagesFlow,
            ) { config, recents, fg, excluded ->
                Quad(config, recents, fg, excluded)
            }.collect { (config, recents, fg, excluded) ->
                latestConfig = config
                latestRecents = recents
                latestForeground = fg
                manager.updateData(config, recents, fg, excluded)
                evaluateVisibility()
            }
        }
    }

    fun updateExcludedRecentPackages(packages: Set<String>) {
        excludedRecentPackagesFlow.value = packages
    }

    fun setGlobalHapticEnabled(enabled: Boolean) {
        manager.setGlobalHapticEnabled(enabled)
    }

    fun stop() {
        started = false
        collectJob?.cancel()
        collectJob = null
        manager.destroy()
    }

    fun onConfigurationChanged() {
        isLandscape = hostContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        manager.onConfigurationChanged()
        evaluateVisibility()
    }

    fun setImeVisible(visible: Boolean) {
        if (imeVisible == visible) return
        imeVisible = visible
        evaluateVisibility()
    }

    /** 应用内语言切换后重建 Dock 的 Compose 窗口，使常驻浮窗立即换用新语言。 */
    fun recreateForLocaleChange() {
        if (!started) return
        manager.recreateForLocaleChange()
    }

    /** 当前前台 App 的「按应用禁用 → Dock 栏」命中结果，由宿主按统一口径算好传入。 */
    fun setForegroundAppSuppressed(suppressed: Boolean) {
        if (foregroundAppSuppressed == suppressed) return
        foregroundAppSuppressed = suppressed
        evaluateVisibility()
    }

    fun setTempHidden(hidden: Boolean) {
        if (tempHidden == hidden) return
        tempHidden = hidden
        evaluateVisibility()
    }

    /** 全局 ToggleDock 动作入口：处理临时隐藏恢复、展开/收起切换与未开启提示。 */
    fun handleGlobalToggleDock() {
        if (!latestConfig.enabled) {
            Toast.makeText(hostContext.applicationContext, notEnabledToastText(), Toast.LENGTH_SHORT).show()
            return
        }
        // 按应用禁用优先：隐藏态下不能悄悄改 collapsed，也不能绕过规则重新挂出 Dock。
        if (foregroundAppSuppressed) return
        if (tempHidden) {
            tempHidden = false
            evaluateVisibility()
            return
        }
        if (manager.isAttached) {
            manager.toggleCollapsed()
        } else {
            evaluateVisibility()
        }
    }

    private fun evaluateVisibility() {
        if (!started) return
        val cfg = latestConfig
        val landscapeBlocked = cfg.hideInLandscape && isLandscape
        val imeBlocked = cfg.hideWhenImeVisible && imeVisible
        val appBlocked = foregroundAppSuppressed
        val canShow = cfg.enabled && !tempHidden && !landscapeBlocked && !imeBlocked && !appBlocked

        if (canShow) {
            manager.show(animated = true)
        } else if (cfg.enabled && !landscapeBlocked && (tempHidden || imeBlocked || appBlocked)) {
            // 临时隐藏、IME 隐藏与按应用隐藏都保留窗口，避免切 App 时反复 remove/add。
            manager.hide(removeWindow = false, animated = true)
        } else {
            manager.hide(removeWindow = true, animated = true)
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
