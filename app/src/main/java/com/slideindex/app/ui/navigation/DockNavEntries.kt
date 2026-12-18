package com.slideindex.app.ui.navigation

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.settings.DockPinnedItem
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.dock.DockPinnedActionsScreen
import com.slideindex.app.ui.dock.DockSettingsScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import java.util.UUID

private fun applyDockPinnedAction(
    context: Context,
    itemId: String?,
    action: GestureAction,
) {
    DockSettingsStore.update(context) { current ->
        if (action.type == GestureActionType.NONE) {
            if (itemId == null) current
            else current.copy(pinnedItems = current.pinnedItems.filterNot { it.id == itemId })
        } else if (itemId == null) {
            val newItem = DockPinnedItem(
                id = UUID.randomUUID().toString(),
                actionTypeId = action.type.id,
                // 与快速启动器 / 圆环同用一套动作正文编码：LaunchApp 要带上
                // cloneUserId 与启动形态，直接存 action.payload 会把它们丢掉。
                actionPayload = QuickLauncherItemCodec.encodeActionBody(action),
            )
            current.copy(pinnedItems = current.pinnedItems + newItem)
        } else {
            current.copy(
                pinnedItems = current.pinnedItems.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            actionTypeId = action.type.id,
                            actionPayload = QuickLauncherItemCodec.encodeActionBody(action),
                            label = "",
                        )
                    } else {
                        item
                    }
                },
            )
        }
    }
}

fun NavEntryBuilder.dockNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.DockSettings> {
        DockSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onOpenPinnedActions = { ctx.navigate(AppNavKey.DockPinnedActions) },
            bottomContentPadding = ctx.rootBottomContentPadding,
        )
    }

    hiltEntry<AppNavKey.DockPinnedActions> {
        DockPinnedActionsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.DockSettings) },
            onAddAction = { ctx.navigate(AppNavKey.DockPinnedActionPick(itemId = null)) },
            onReplaceAction = { itemId -> ctx.navigate(AppNavKey.DockPinnedActionPick(itemId = itemId)) },
            bottomContentPadding = ctx.rootBottomContentPadding,
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionPick> { key ->
        val context = LocalContext.current
        val config by DockSettingsStore.config.collectAsStateWithLifecycle()
        val currentAction = key.itemId?.let { id ->
            config.pinnedItems.firstOrNull { it.id == id }?.toGestureAction()
        } ?: GestureAction.None

        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SINGLE_TAP,
            current = currentAction,
            catalogPolicy = ActionPickerCatalogPolicy.EdgeGesture,
            onDismiss = { ctx.navigateBackTo(AppNavKey.DockPinnedActions) },
            onSelect = { action ->
                applyDockPinnedAction(context, key.itemId, action)
                ctx.navigateBackTo(AppNavKey.DockPinnedActions)
            },
            onOpenMyShortcuts = {
                ctx.navigate(AppNavKey.DockPinnedActionMyShortcuts(key.itemId))
            },
            onOpenPresetShortcuts = {
                ctx.navigate(AppNavKey.DockPinnedActionPresetShortcuts(key.itemId))
            },
            onOpenPickApp = {
                ctx.navigate(AppNavKey.DockPinnedActionPickApp(key.itemId))
            },
            onOpenExecuteShellCommand = { command ->
                ctx.navigate(AppNavKey.DockPinnedActionShellCommand(key.itemId, command))
            },
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionMyShortcuts> { key ->
        val context = LocalContext.current
        val extensionViewModel: ExtensionSettingsViewModel = hiltViewModel()
        val appSettings by extensionViewModel.settings.collectAsStateWithLifecycle()
        val config by DockSettingsStore.config.collectAsStateWithLifecycle()
        val current = key.itemId?.let { id ->
            config.pinnedItems.firstOrNull { it.id == id }?.toGestureAction()
        } ?: GestureAction.None

        MyShortcutsFolderScreen(
            activityShortcuts = appSettings.activityShortcuts,
            onBack = { ctx.navigateBackTo(AppNavKey.DockPinnedActionPick(key.itemId)) },
            onBrowseNewShortcut = { ctx.navigate(AppNavKey.DockPinnedActionPickApp(key.itemId)) },
            currentAction = current,
            onSelectRadio = { action ->
                applyDockPinnedAction(context, key.itemId, action)
                ctx.navigateBackTo(AppNavKey.DockPinnedActions)
            },
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionPresetShortcuts> { key ->
        val context = LocalContext.current
        val config by DockSettingsStore.config.collectAsStateWithLifecycle()
        val current = key.itemId?.let { id ->
            config.pinnedItems.firstOrNull { it.id == id }?.toGestureAction()
        } ?: GestureAction.None

        PresetShortcutsFolderScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.DockPinnedActionPick(key.itemId)) },
            currentAction = current,
            onSelectRadio = { action ->
                applyDockPinnedAction(context, key.itemId, action)
                ctx.navigateBackTo(AppNavKey.DockPinnedActions)
            },
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionPickApp> { key ->
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.DockPinnedActionPick(key.itemId)) },
            onSelectApp = { app ->
                ctx.navigate(AppNavKey.DockPinnedActionPickActivity(key.itemId, app.packageName))
            },
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionPickActivity> { key ->
        val context = LocalContext.current
        ActivityShortcutPickActivityScreen(
            packageName = key.appPackageName,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelectActivity = { activity ->
                applyDockPinnedAction(
                    context,
                    key.itemId,
                    GestureAction.LaunchShortcut.component(
                        "${activity.packageName}/${activity.className}",
                        activity.label,
                    ),
                )
                ctx.navigateBackTo(AppNavKey.DockPinnedActions)
            },
        )
    }

    hiltEntry<AppNavKey.DockPinnedActionShellCommand> { key ->
        val context = LocalContext.current
        val extensionViewModel: ExtensionSettingsViewModel = hiltViewModel()
        val appSettings by extensionViewModel.settings.collectAsStateWithLifecycle()

        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = appSettings.shellCommands,
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { command ->
                applyDockPinnedAction(context, key.itemId, GestureAction.ExecuteShellCommand(command))
                ctx.navigateBackTo(AppNavKey.DockPinnedActions)
            },
        )
    }
}
