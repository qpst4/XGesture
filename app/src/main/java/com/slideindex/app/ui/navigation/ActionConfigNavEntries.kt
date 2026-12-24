package com.slideindex.app.ui.navigation

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.QuickWheelAnchorMode
import com.slideindex.app.gesture.QuickWheelLaunchShape
import com.slideindex.app.ui.GestureQuickLauncherActionScreen
import com.slideindex.app.ui.GestureQuickWheelActionScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder

/**
 * 动作列表里的参数配置页。
 *
 * 这些页面以前是动作选择页里的整页 `Dialog`，在配置页里再弹 Miuix 弹窗时会被
 * 外层窗口的 popup host 挡住。改成真实路由后，页面、下拉和弹窗都在当前 NavDisplay
 * 窗口内，返回栈和转场也由 Miuix NavHost 负责。
 */
fun NavEntryBuilder.actionConfigNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.QuickWheelActionConfig> { key ->
        val settings = ctx.collectAppSettings()
        GestureQuickWheelActionScreen(
            wheels = settings.launcher.quickWheels,
            initialWheelId = key.wheelId,
            initialShape = runCatching {
                QuickWheelLaunchShape.valueOf(key.shape)
            }.getOrDefault(QuickWheelLaunchShape.DEFAULT),
            initialSectorMask = key.sectorMask.takeIf { it != 0 },
            initialAnchorMode = runCatching {
                QuickWheelAnchorMode.valueOf(key.anchorMode)
            }.getOrDefault(QuickWheelAnchorMode.TOUCH_DOWN),
            onBack = { ctx.navigateBack() },
            onConfirm = { wheelId, shape, manualSectorMask, anchorMode ->
                ctx.pendingActionConfig.value = GestureAction.QuickWheel(
                    wheelId = wheelId,
                    shape = shape,
                    manualSectorMask = manualSectorMask,
                    anchorMode = anchorMode,
                )
                ctx.navigateBack()
            },
        )
    }

    hiltEntry<AppNavKey.QuickLauncherActionConfig> { key ->
        val settings = ctx.collectAppSettings()
        GestureQuickLauncherActionScreen(
            panels = settings.quickLauncherPanels,
            initialPanelId = key.panelId,
            initialPinned = key.pinned,
            initialPinCurrentApp = key.pinCurrentApp,
            onBack = { ctx.navigateBack() },
            onConfirm = { panelId, pinned, pinCurrentApp ->
                ctx.pendingActionConfig.value = GestureAction.QuickLauncher(
                    panelId = panelId,
                    pinned = pinned,
                    pinCurrentApp = pinCurrentApp,
                )
                ctx.navigateBack()
            },
        )
    }

    hiltEntry<AppNavKey.SimulateKeyEventActionConfig> { key ->
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.keyCode,
                keyName = key.keyName,
                isLongPress = key.isLongPress,
            ),
            onBack = { ctx.navigateBack() },
            onConfirm = { action ->
                ctx.pendingActionConfig.value = action
                ctx.navigateBack()
            },
        )
    }
}
