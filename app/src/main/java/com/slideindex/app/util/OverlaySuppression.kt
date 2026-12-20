package com.slideindex.app.util

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.Configuration
import android.view.WindowManager
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ExcludedAppScopes

enum class OverlaySuppressionScope {
    TRIGGER,
    CORNER_WHEEL,
    FLOAT_BALL,
    MULTI_TOUCH,
    PHYSICAL_KEY,
    DOCK,
}

object OverlaySuppression {
    fun shouldSuppress(
        settings: AppSettings,
        context: Context,
        foregroundPackage: String?,
        scope: OverlaySuppressionScope,
    ): Boolean {
        // Dock 的按应用隐藏只查 excludedAppScopes；暂停悬浮层、锁屏隐藏是其它浮层的历史语义，
        // 不应因为新增 DOCK scope 而顺带改变 Dock 的行为。
        if (scope != OverlaySuppressionScope.DOCK) {
            if (OverlaySnoozeController.isActive()) return true
            if (scope != OverlaySuppressionScope.PHYSICAL_KEY && settings.hideTriggerOnLockScreen && isLockScreenActive(context)) return true
            if (scope == OverlaySuppressionScope.TRIGGER) {
                if (settings.hideTriggerInLandscape && isLandscape(context)) return true
                if (settings.hideTriggerOnLauncher) {
                    val pkg = AccessibilityForegroundResolver.resolve(context)
                        ?: foregroundPackage
                        ?: return false
                    if (LauncherUtils.isHomePackage(context, pkg)) return true
                }
            }
        }
        // Dock 跟宿主已确认的当前前台包名走，避免解析器缓存的旧值让按应用隐藏慢一拍。
        val pkg = (if (scope == OverlaySuppressionScope.DOCK) {
            foregroundPackage?.takeIf { it.isNotBlank() }
                ?: AccessibilityForegroundResolver.resolve(context)
        } else {
            AccessibilityForegroundResolver.resolve(context) ?: foregroundPackage
        }) ?: return false
        val scopes = settings.excludedAppScopes[pkg] ?: return false
        return scopes.suppresses(scope)
    }

    fun isLandscape(context: Context): Boolean {
        val wm = context.getSystemService(WindowManager::class.java)
        val bounds = runCatching { wm?.currentWindowMetrics?.bounds }.getOrNull()
        if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            return bounds.width() > bounds.height()
        }
        val metrics = context.resources.displayMetrics
        if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
            return metrics.widthPixels > metrics.heightPixels
        }
        return context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun isLockScreenActive(context: Context): Boolean {
        if (TriggerEnvironmentState.lockScreenActive) return true
        // LockScreenState.detectActive 只读 KeyguardManager，不使用 windows 列表；
        // 这里绝不再同步跨进程拉 context.windows，避免每次切 App / 进页面被三连触发。
        return LockScreenState.detectActive(context)
    }
}

private fun ExcludedAppScopes.suppresses(scope: OverlaySuppressionScope): Boolean =
    when (scope) {
        OverlaySuppressionScope.TRIGGER -> suppressTriggers
        OverlaySuppressionScope.CORNER_WHEEL -> suppressCornerWheel
        OverlaySuppressionScope.FLOAT_BALL -> suppressFloatBall
        OverlaySuppressionScope.MULTI_TOUCH -> suppressMultiTouch
        OverlaySuppressionScope.PHYSICAL_KEY -> suppressPhysicalKey
        OverlaySuppressionScope.DOCK -> suppressDock
    }
