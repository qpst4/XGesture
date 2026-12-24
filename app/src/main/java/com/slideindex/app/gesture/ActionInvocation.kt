package com.slideindex.app.gesture

import android.content.Context
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 一次「没有手势起点」的动作执行结果。 */
enum class ActionInvokeResult {
    EXECUTED,
    FAILED,
    UNAVAILABLE,
}

/**
 * 执行一个脱离手势会话的动作。
 *
 * 动作详情页的「立即执行」和外部动作链接（`xgesture://open/action`）共用这一个入口：
 * 以前这段拼 [ActionExecutor] 的代码藏在导航文件里，两处各写一份必然漂移。
 *
 * 注意：这里只负责「派发」，动作内部的异步工作由各自的 runner 管理；
 * 调用方（透明 Activity）可以在返回后立刻 finish，不需要等。
 */
object ActionInvocation {

    /** 「自定义组件」里的快捷启动器条目也走同一套执行入口（应用/动作/快捷方式/小部件）。 */
    fun invokeQuickItem(
        context: Context,
        item: QuickLauncherItem,
        settings: AppSettings,
    ): ActionInvokeResult {
        val dependencies = OverlayDependencyAccess.overlayDependencies(context)
            ?: return ActionInvokeResult.UNAVAILABLE
        val executionContext = OverlayDependencyAccess.overlayHostContext() ?: context
        val executor = ActionExecutor(
            context = executionContext,
            appRepository = dependencies.appRepository,
            onShellCommandsPersist = { commands ->
                CoroutineScope(Dispatchers.IO).launch {
                    dependencies.settingsRepository.setShellCommands(commands)
                }
            },
        )
        return runCatching { executor.launchQuickItem(item, settings) }
            .fold(
                onSuccess = { ActionInvokeResult.EXECUTED },
                onFailure = { ActionInvokeResult.FAILED },
            )
    }

    fun invoke(
        context: Context,
        action: GestureAction,
        settings: AppSettings,
        longPressArmed: Boolean = false,
    ): ActionInvokeResult {
        val dependencies = OverlayDependencyAccess.overlayDependencies(context)
            ?: return ActionInvokeResult.UNAVAILABLE
        val executionContext = OverlayDependencyAccess.overlayHostContext() ?: context
        val executor = ActionExecutor(
            context = executionContext,
            appRepository = dependencies.appRepository,
            onShellCommandsPersist = { commands ->
                CoroutineScope(Dispatchers.IO).launch {
                    dependencies.settingsRepository.setShellCommands(commands)
                }
            },
        )
        // 没有手势起点：悬浮指针需要锚点才能落位，这里给屏幕中心（与动作中心一致）。
        val pointerAnchor = if (action is GestureAction.FloatingPointer) {
            val metrics = context.resources.displayMetrics
            metrics.widthPixels / 2f to metrics.heightPixels / 2f
        } else {
            null
        }
        val executed = runCatching {
            executor.execute(
                action = action,
                settings = settings,
                longPressArmed = longPressArmed,
                anchorRawX = pointerAnchor?.first,
                anchorRawY = pointerAnchor?.second,
            )
        }.getOrDefault(false)
        return if (executed) ActionInvokeResult.EXECUTED else ActionInvokeResult.FAILED
    }
}
