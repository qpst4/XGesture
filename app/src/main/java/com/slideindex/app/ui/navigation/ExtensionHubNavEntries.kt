package com.slideindex.app.ui.navigation

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.R
import com.slideindex.app.gesture.ActionInvocation
import com.slideindex.app.gesture.ActionInvokeResult
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionPermissionAuditor
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.ui.ActionCenterScreen
import com.slideindex.app.ui.ActionDetailScreen
import com.slideindex.app.ui.AppCarouselSwitcherSettingsScreen
import com.slideindex.app.ui.CloudBackupScreen
import com.slideindex.app.ui.CloudStorageConfigEditorScreen
import com.slideindex.app.ui.CloudStorageSettingsScreen
import com.slideindex.app.ui.DiagnosticLogDetailScreen
import com.slideindex.app.ui.DiagnosticLogListScreen
import com.slideindex.app.ui.ExtensionAboutScreen
import com.slideindex.app.ui.ExtensionHubScreen
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.ExternalInvocationHelpScreen
import com.slideindex.app.ui.FreezerAppsPickerScreen
import com.slideindex.app.ui.FreezerHomeScreen
import com.slideindex.app.ui.FreezerSettingsScreen
import com.slideindex.app.ui.LicenseTextScreen
import com.slideindex.app.ui.LauncherShortcutMenuScreen
import com.slideindex.app.ui.MissingGesturePermissionsScreen
import com.slideindex.app.ui.MultiTouchGestureSettingsScreen
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.MultiTouchPathRecordScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.multitouch.MultiPointerGesture
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.multitouch.MultiPointerBinding
import com.slideindex.app.multitouch.decodePathStrokes
import com.slideindex.app.multitouch.encodePathStrokes
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import com.slideindex.app.ui.PrivacyPolicyScreen
import com.slideindex.app.ui.SettingsBackupScreen
import com.slideindex.app.ui.ThirdPartyNoticesScreen
import com.slideindex.app.ui.ToastHistoryScreen
import com.slideindex.app.ui.viewmodel.CloudBackupViewModel
import com.slideindex.app.ui.viewmodel.CloudStorageSettingsViewModel
import com.slideindex.app.ui.viewmodel.DiagnosticLogViewModel
import com.slideindex.app.ui.viewmodel.ExtensionHubViewModel
import com.slideindex.app.ui.viewmodel.NotificationHubViewModel
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import com.slideindex.app.ui.viewmodel.HomeDetailSettingsViewModel
import com.slideindex.app.ui.viewmodel.MultiTouchGestureViewModel
import com.slideindex.app.ui.viewmodel.SettingsBackupViewModel
import com.slideindex.app.ui.viewmodel.ToastHistoryViewModel
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.ui.viewmodel.SearchEngineSettingsViewModel

fun NavEntryBuilder.extensionHubNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.ExtensionHub> {
        val permissions = ctx.collectPermissions()
        val viewModel: ExtensionHubViewModel = hiltViewModel()
        val hubSettings by viewModel.extensionHubSettings.collectAsStateWithLifecycle()
        val clipboardEntryCount by viewModel.clipboardEntryCount.collectAsStateWithLifecycle()
        // 消息中心并入扩展后，这一屏直接复用消息页的统计口径（提醒开关 / 滤盒条数）。
        val messageViewModel: NotificationHubViewModel = hiltViewModel()
        val messageSettings by messageViewModel.messageReminderSettings.collectAsStateWithLifecycle()
        val visibleHistoryCount by messageViewModel.visibleHistoryCount.collectAsStateWithLifecycle()
        ExtensionHubScreen(
            settings = hubSettings,
            clipboardEntryCount = clipboardEntryCount,
            messageReminderEnabled = messageSettings.enabled &&
                messageSettings.hasAnyStyleEnabled(),
            messageReminderSettings = messageSettings,
            notificationHistoryCount = visibleHistoryCount,
            notificationListenerEnabled = permissions.notificationListenerEnabled,
            bottomContentPadding = ctx.rootBottomContentPadding,
            bottomNavReselectCount = ctx.bottomNavReselectCount,
            onOpenMessageReminder = { ctx.navigate(AppNavKey.MessageReminder) },
            onOpenNotificationHistory = { ctx.navigate(AppNavKey.NotificationHistory) },
            onOpenOtpHub = { ctx.navigate(AppNavKey.OtpHub) },
            onOpenExternalInvocations = { ctx.navigate(AppNavKey.ExtensionExternalInvocations) },
            onOpenStashClipboard = { ctx.navigate(AppNavKey.StashClipboard) },
            onOpenDragDropFlow = { ctx.navigate(AppNavKey.DragDropFlowSettings) },
            onOpenShareSheet = { ctx.navigate(AppNavKey.ShareSheetSettings) },
            onOpenFreezer = { ctx.navigate(AppNavKey.ExtensionFreezer) },
            onOpenMasterCloak = { ctx.navigate(AppNavKey.MasterCloakSettings) },
            onOpenInjectText = { ctx.navigate(AppNavKey.InjectTextSettings) },
            onOpenTodoReminders = { ctx.navigate(AppNavKey.TodoReminders) },
            onOpenSettingsBackup = { ctx.navigate(AppNavKey.ExtensionBackup) },
            onOpenNativeEnginePacks = { ctx.navigate(AppNavKey.NativeEnginePacks) },
            onOpenDiagnosticLogs = { ctx.navigate(AppNavKey.ExtensionDiagnosticLogs) },
            onOpenLinkDispatch = { ctx.navigate(AppNavKey.LinkDispatchSettings) },
            onOpenIconLibrary = { ctx.navigate(AppNavKey.GlobalIconLibrary) },
            onOpenIconTheme = { ctx.navigate(AppNavKey.IconThemeSettings) },
            onOpenAbout = { ctx.navigate(AppNavKey.ExtensionAbout) },
        )
    }

    hiltEntry<AppNavKey.MasterCloakSettings> {
        com.slideindex.app.ui.MasterCloakSettingsScreen(
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.DualRingLauncherSettings> {
        val appSettings = remember { ctx.deps.settingsRepository.readSnapshot() }
        val context = LocalContext.current
        com.slideindex.app.ui.DualRingLauncherSettingsScreen(
            settings = appSettings,
            onBack = { ctx.navigateBack() },
            onExecuteAction = { action ->
                val metrics = context.resources.displayMetrics
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.defaultGestureRunner?.run(
                    action = action,
                    settings = appSettings,
                    longPressArmed = false,
                    anchorRawX = metrics.widthPixels / 2f,
                    anchorRawY = metrics.heightPixels / 2f,
                    panelSide = null,
                )
            },
        )
    }

    hiltEntry<AppNavKey.ToastHistory> {
        val viewModel: ToastHistoryViewModel = hiltViewModel()
        val records by viewModel.records.collectAsStateWithLifecycle()
        ToastHistoryScreen(
            records = records,
            onBack = { ctx.navigateBack() },
            onClear = viewModel::clear,
        )
    }

    hiltEntry<AppNavKey.TodoReminders> {
        com.slideindex.app.ui.todo.TodoScreen(
            onBack = { ctx.navigateBack() },
            onOpenNotificationSettings = { ctx.navigate(AppNavKey.TodoNotificationSettings) },
            onOpenTodoPreferences = { ctx.navigate(AppNavKey.TodoPreferences) },
            onOpenTodoRecognition = { ctx.navigate(AppNavKey.TodoRecognitionSettings) },
        )
    }

    hiltEntry<AppNavKey.TodoPreferences> {
        com.slideindex.app.ui.todo.TodoPreferencesScreen(onBack = { ctx.navigateBack() })
    }

    hiltEntry<AppNavKey.TodoNotificationSettings> {
        com.slideindex.app.ui.todo.TodoNotificationSettingsScreen(onBack = { ctx.navigateBack() })
    }

    hiltEntry<AppNavKey.TodoRecognitionSettings> {
        com.slideindex.app.ui.todo.TodoRecognitionSettingsScreen(
            onBack = { ctx.navigateBack() },
            onOpenAiRecognition = { ctx.navigate(AppNavKey.AiServiceRecognition) },
            onOpenOcrRules = { ctx.navigate(AppNavKey.AiServiceOcrRules) },
        )
    }

    hiltEntry<AppNavKey.TodoSidebarSettings> {
        com.slideindex.app.ui.todo.TodoSidebarSettingsScreen(onBack = { ctx.navigateBack() })
    }

    hiltEntry<AppNavKey.InjectTextSettings> {
        com.slideindex.app.ui.inject.InjectTextSettingsScreen(
            onBack = { ctx.navigateBack() },
            onOpenGroup = { groupId ->
                ctx.navigate(AppNavKey.InjectTextGroupEntries(groupId))
            },
            onOpenAiService = { ctx.navigate(AppNavKey.AiServiceHub) },
        )
    }

    hiltEntry<AppNavKey.InjectTextGroupEntries> { key ->
        com.slideindex.app.ui.inject.InjectTextGroupEntriesScreen(
            groupId = key.groupId,
            onBack = { ctx.navigateBack() },
            onOpenAiService = { ctx.navigate(AppNavKey.AiServiceHub) },
        )
    }

    hiltEntry<AppNavKey.ExtensionCompositePresets> {
        com.slideindex.app.ui.composite.CompositeActionPresetsScreen(
            onBack = { ctx.navigateBack() },
            onEditPreset = { preset ->
                ctx.navigate(AppNavKey.CompositePresetEditor(preset?.id))
            },
        )
    }

    hiltEntry<AppNavKey.CompositePresetEditor> { key ->
        val context = LocalContext.current
        val draftViewModel: com.slideindex.app.ui.composite.CompositeEditorDraftViewModel = viewModel()
        val preset = remember(key.presetId) {
            key.presetId?.let { id ->
                com.slideindex.app.ui.composite.CompositeActionPresetStore
                    .load(context)
                    .firstOrNull { it.id == id }
            }
        }
        var pickedAction by remember { mutableStateOf<GestureAction?>(null) }
        LifecycleResumeEffect(Unit) {
            pickedAction = ctx.consumePendingCompositeAction()
            onPauseOrDispose { }
        }
        val draft = draftViewModel.draftFor(preset)
        com.slideindex.app.ui.composite.CompositePresetEditorScreen(
            initial = preset,
            draft = draft,
            pickedAction = pickedAction,
            onPickedActionConsumed = { pickedAction = null },
            onAddAction = { ctx.navigate(AppNavKey.CompositePresetActionPick(preset?.id)) },
            onBack = { ctx.navigateBack() },
            onSave = { name, actions ->
                val id = preset?.id ?: com.slideindex.app.ui.composite.CompositeActionPresetStore.newId()
                com.slideindex.app.ui.composite.CompositeActionPresetStore.upsert(
                    context,
                    com.slideindex.app.ui.composite.CompositeActionPreset(
                        id = id,
                        name = name,
                        actions = actions,
                    ),
                )
                ctx.navigateBack()
            },
        )
    }

    hiltEntry<AppNavKey.CompositePresetActionPick> { key ->
        GestureActionPickerScreen(
            trigger = com.slideindex.app.gesture.GestureTriggerType.SHORT_SINGLE_TAP,
            current = GestureAction.None,
            onDismiss = { ctx.navigateBack() },
            onSelect = { action ->
                ctx.setPendingCompositeAction(action)
                ctx.navigateBack()
            },
            onOpenMyShortcuts = { },
            onOpenPresetShortcuts = { },
            onOpenPickApp = { },
            // 「执行 Shell 命令」「模拟按键 (KeyEvent)」不是"点了就绑定"：它们有各自的编辑页。
            // 以前这里给的是空 lambda，点条目什么都不发生 —— 表现就是"组合里加不了这两个动作"。
            onOpenExecuteShellCommand = { initial ->
                ctx.navigate(AppNavKey.CompositePresetShellCommand(key.presetId, initial))
            },
            onOpenSimulateKeyEvent = { current ->
                ctx.navigate(
                    AppNavKey.CompositePresetSimulateKeyEvent(
                        presetId = key.presetId,
                        initialKeyCode = current.keyCode,
                        initialKeyName = current.keyName,
                        initialIsLongPress = current.isLongPress,
                    ),
                )
            },
            includePointerGestureActions = false,
            includeCornerInnerZoneActions = false,
            pinNoneAtTop = false,
            catalogPolicy = com.slideindex.app.gesture.ActionPickerCatalogPolicy.EdgeGesture,
        )
    }

    hiltEntry<AppNavKey.CompositePresetShellCommand> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.CompositePresetActionPick(key.presetId)
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = settings.shellCommands,
            onBack = { ctx.navigateBackTo(returnKey) },
            onConfirm = { command ->
                // 填完命令直接回编辑器：编辑器在 ON_RESUME 里消费待添加动作，不用再点一次。
                ctx.setPendingCompositeAction(GestureAction.ExecuteShellCommand(command))
                ctx.navigateBackTo(AppNavKey.CompositePresetEditor(key.presetId))
            },
        )
    }

    hiltEntry<AppNavKey.CompositePresetSimulateKeyEvent> { key ->
        val returnKey = AppNavKey.CompositePresetActionPick(key.presetId)
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.initialKeyCode,
                keyName = key.initialKeyName,
                isLongPress = key.initialIsLongPress,
            ),
            onBack = { ctx.navigateBackTo(returnKey) },
            onConfirm = { keyEventAction ->
                ctx.setPendingCompositeAction(keyEventAction)
                ctx.navigateBackTo(AppNavKey.CompositePresetEditor(key.presetId))
            },
        )
    }

    hiltEntry<AppNavKey.BuiltinComponentDetail> { key ->
        val context = LocalContext.current
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.BuiltinComponentDetailScreen(
            componentType = key.componentType,
            onBack = { ctx.navigateBack() },
            onPreviewFloat = { action -> runActionTest(context, action, settings) },
            onOpenAppLauncherFavorites = { ctx.navigate(AppNavKey.AppLauncherFavoriteApps) },
            onOpenHotNewsSources = { ctx.navigate(AppNavKey.HotNewsSettings) },
            onOpenHotNews = { ctx.navigate(AppNavKey.HotNews) },
            onOpenClipboardFloatSettings = {
                // 复用「详情 → 配置页」的返回覆盖：返回时回到画廊详情而不是 StashClipboard。
                ctx.navigateFromActionDetail(AppNavKey.ClipboardFloatSettings)
            },
        )
    }

    hiltEntry<AppNavKey.ActionDetail> { key ->
        val context = LocalContext.current
        val actionType = remember(key.actionType) {
            runCatching { GestureActionType.valueOf(key.actionType) }.getOrNull()
        }
        val entry = remember(actionType, key.componentType) {
            // 同一个 type 在库里可能展开成多条（微件组件），按 componentType 取回具体那条；
            // 取不到（旧深链只带 actionType）时退回该 type 的默认条目。
            actionType?.let { ActionCenterCatalog.entryOf(it, key.componentType) }
        }
        if (entry != null) {
            val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ActionDetailScreen(
                action = entry.sample,
                entry = entry,
                onBack = { ctx.navigateBack() },
                onOpenSettings = actionDetailSettingsRoute(entry.componentType, entry.type)
                    ?.let { route ->
                        { ctx.navigateFromActionDetail(route) }
                    },
                onTest = { action -> runActionTest(context, action, settings) },
                taskSwitcherWidthDp = settings.taskSwitcherPanelWidthDp,
                onTaskSwitcherWidthChange = viewModel::setTaskSwitcherPanelWidthDp,
                taskSwitcherCloseMode = settings.taskSwitcherCloseMode,
                onTaskSwitcherCloseModeChange = viewModel::setTaskSwitcherCloseMode,
                taskSwitcherOffsetXDp = settings.taskSwitcherOffsetXDp,
                onTaskSwitcherOffsetXDpChange = viewModel::setTaskSwitcherOffsetXDp,
                taskSwitcherOffsetYDp = settings.taskSwitcherOffsetYDp,
                onTaskSwitcherOffsetYDpChange = viewModel::setTaskSwitcherOffsetYDp,
                taskSwitcherCursorEnabled = settings.taskSwitcherCursorEnabled,
                onTaskSwitcherCursorEnabledChange = viewModel::setTaskSwitcherCursorEnabled,
                taskSwitcherCursorScale = settings.taskSwitcherCursorScale,
                onTaskSwitcherCursorScaleChange = viewModel::setTaskSwitcherCursorScale,
                taskSwitcherCursorDismissSec = settings.taskSwitcherCursorDismissSec,
                onTaskSwitcherCursorDismissSecChange = viewModel::setTaskSwitcherCursorDismissSec,
                taskSwitcherCursorCancelSec = settings.taskSwitcherCursorCancelSec,
                onTaskSwitcherCursorCancelSecChange = viewModel::setTaskSwitcherCursorCancelSec,
                previousAppMode = settings.previousAppMode,
                onPreviousAppModeChange = viewModel::setPreviousAppMode,
                previousAppSmallWindow = settings.previousAppSmallWindow,
                onPreviousAppSmallWindowChange = viewModel::setPreviousAppSmallWindow,
                musicRecognitionEngine = settings.musicRecognitionEngine,
                onMusicRecognitionEngineChange = viewModel::setMusicRecognitionEngine,
                screenshotTrimStatusBar = settings.screenshotTrimStatusBar,
                onScreenshotTrimStatusBarChange = viewModel::setScreenshotTrimStatusBar,
                screenOffAnimationEnabled = settings.screenOffAnimationEnabled,
                onScreenOffAnimationEnabledChange = viewModel::setScreenOffAnimationEnabled,
                screenOffAnimationStyle = settings.screenOffAnimationStyle,
                onScreenOffAnimationStyleChange = viewModel::setScreenOffAnimationStyle,
                screenOffAnimationDurationMs = settings.screenOffAnimationDurationMs,
                onScreenOffAnimationDurationChange = viewModel::setScreenOffAnimationDurationMs,
                remindPresetMinutes = settings.remindPresetMinutes,
                onRemindPresetMinutesChange = viewModel::setRemindPresetMinutes,
                remindUseSystemTimer = settings.remindUseSystemTimer,
                onRemindUseSystemTimerChange = viewModel::setRemindUseSystemTimer,
                appCarouselSwitcher = settings.appCarouselSwitcher,
                onAppCarouselSwitcherChange = viewModel::setAppCarouselSwitcherSettings,
                freeWindowSwapExisting = settings.freeWindowSwapExisting,
                onFreeWindowSwapExistingChange = viewModel::setFreeWindowSwapExisting,
                circleToSearch = settings.circleToSearch,
                onCircleToSearchChange = viewModel::setCircleToSearchSettings,
                expandPanelCentered = settings.expandPanelCentered,
                onExpandPanelCenteredChange = viewModel::setExpandPanelCentered,
                expandPanelBottomMarginDp = settings.expandPanelBottomMarginDp,
                onExpandPanelBottomMarginDpChange = viewModel::setExpandPanelBottomMarginDp,
            )
        }
    }

    hiltEntry<AppNavKey.NotificationCenterSettings> {
        com.slideindex.app.ui.NotificationCenterSettingsScreen(
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.AppLauncherSettings> {
        com.slideindex.app.ui.AppLauncherSettingsScreen(
            onBack = { ctx.navigateBack() },
            onOpenFavoriteApps = { ctx.navigate(AppNavKey.AppLauncherFavoriteApps) },
        )
    }

    hiltEntry<AppNavKey.AppLauncherFavoriteApps> {
        com.slideindex.app.ui.AppLauncherFavoriteAppsScreen(
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.RunningStatusSettings> {
        com.slideindex.app.ui.RunningStatusSettingsScreen(
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.CustomWidgetEditor> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val config = remember(settings.customWidgetsJson, key.componentId) {
            com.slideindex.app.settings.CustomWidgetCodec.findById(
                settings.customWidgetsJson,
                key.componentId,
            )
        }
        com.slideindex.app.ui.CustomWidgetEditorScreen(
            config = config,
            settings = settings,
            onUpdateConfig = { transform ->
                viewModel.updateCustomWidgets { list ->
                    list.map { if (it.id == key.componentId) transform(it) else it }
                }
            },
            onDeleteComponent = {
                viewModel.updateCustomWidgets { list ->
                    list.filterNot { it.id == key.componentId }
                }
                ctx.navigateBack()
            },
            onPickAction = { ctx.navigate(AppNavKey.CustomWidgetPickAction(key.componentId)) },
            onEditItem = { editedItem ->
                ctx.navigate(AppNavKey.CustomWidgetItemEdit(key.componentId, editedItem.appWidgetId))
            },
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.CustomWidgetItemEdit> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val config = remember(settings.customWidgetsJson, key.componentId) {
            com.slideindex.app.settings.CustomWidgetCodec.findById(
                settings.customWidgetsJson,
                key.componentId,
            )
        }
        val page = remember(config) { config?.toWidgetPanelPage() }
        val item = remember(page, key.appWidgetId) {
            page?.items?.firstOrNull { it.appWidgetId == key.appWidgetId }
        }
        com.slideindex.app.ui.widgetpanel.WidgetPanelItemEditScreen(
            initialItem = item,
            editKey = key.componentId to key.appWidgetId,
            onSaveItem = { updatedItem ->
                viewModel.updateCustomWidgets { list ->
                    list.map { current ->
                        if (current.id != key.componentId) return@map current
                        val currentPage = current.toWidgetPanelPage()
                        val updatedPage = currentPage.copy(
                            items = currentPage.items.map {
                                if (it.appWidgetId == key.appWidgetId) updatedItem else it
                            },
                        )
                        current.withWidgetPanelPage(updatedPage)
                    }
                }
            },
            onPickAction = { isLongPress ->
                ctx.navigate(
                    AppNavKey.CustomWidgetItemActionPicker(
                        key.componentId,
                        key.appWidgetId,
                        isLongPress,
                    ),
                )
            },
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.CustomWidgetItemActionPicker> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val returnKey = AppNavKey.CustomWidgetItemEdit(key.componentId, key.appWidgetId)
        val config = remember(settings.customWidgetsJson, key.componentId) {
            com.slideindex.app.settings.CustomWidgetCodec.findById(
                settings.customWidgetsJson,
                key.componentId,
            )
        }
        val page = remember(config) { config?.toWidgetPanelPage() }
        val item = remember(page, key.appWidgetId) {
            page?.items?.firstOrNull { it.appWidgetId == key.appWidgetId }
        }
        val rawPayload = if (key.isLongPress) {
            item?.longPressActionPayload.orEmpty()
        } else {
            item?.clickActionPayload.orEmpty()
        }
        val currentAction = if (rawPayload.isNotBlank()) {
            com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(rawPayload)
                ?: com.slideindex.app.gesture.GestureAction.None
        } else {
            com.slideindex.app.gesture.GestureAction.None
        }
        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SINGLE_TAP,
            current = currentAction,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(com.slideindex.app.gesture.SlotPickerKind.OverlayTap),
            onDismiss = { ctx.navigateBackTo(returnKey) },
            onSelect = { action ->
                viewModel.updateCustomWidgets { list ->
                    list.map { current ->
                        if (current.id != key.componentId) return@map current
                        val currentPage = current.toWidgetPanelPage()
                        val target = currentPage.items.firstOrNull { it.appWidgetId == key.appWidgetId }
                            ?: return@map current
                        val encoded = if (action == com.slideindex.app.gesture.GestureAction.None) {
                            ""
                        } else {
                            com.slideindex.app.launcher.QuickLauncherItemCodec.encodeActionPayload(action)
                        }
                        val updatedItem = if (key.isLongPress) {
                            target.copy(longPressActionPayload = encoded)
                        } else {
                            target.copy(clickActionPayload = encoded)
                        }
                        val updatedPage = currentPage.copy(
                            items = currentPage.items.map {
                                if (it.appWidgetId == key.appWidgetId) updatedItem else it
                            },
                        )
                        current.withWidgetPanelPage(updatedPage)
                    }
                }
                ctx.navigateBackTo(returnKey)
            },
            onOpenMyShortcuts = {},
            onOpenPresetShortcuts = {},
            onOpenPickApp = {},
            onOpenExecuteShellCommand = {},
        )
    }

    hiltEntry<AppNavKey.CustomWidgetPickApp> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val context = LocalContext.current
        val returnKey = AppNavKey.CustomWidgetEditor(key.componentId)
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                viewModel.updateCustomWidgets { list ->
                    list.map { config ->
                        if (config.id != key.componentId) return@map config
                        val page = config.toWidgetPanelPage().copy(
                            rowCount = com.slideindex.app.settings.CustomWidgetConfig.MAX_ROWS,
                        )
                        val updated = com.slideindex.app.widget.WidgetPanelMutator.addAppToPage(
                            context = context,
                            pages = listOf(page),
                            pageIndex = 0,
                            packageName = app.packageName,
                            className = "",
                            label = app.label,
                            cloneUserId = 0,
                        )?.firstOrNull() ?: return@map config
                        config.withWidgetPanelPage(updated)
                    }
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.CustomWidgetPickShortcut> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val returnKey = AppNavKey.CustomWidgetEditor(key.componentId)
        MyShortcutsFolderScreen(
            activityShortcuts = settings.activityShortcuts,
            onBack = { ctx.navigateBackTo(returnKey) },
            onBrowseNewShortcut = { ctx.navigate(AppNavKey.CustomWidgetPickApp(key.componentId)) },
            currentAction = GestureAction.None,
            onSelectRadio = { action ->
                val autoLabel = com.slideindex.app.ui.gesturepicker
                    .gestureActionLabelText(context, action)
                val actionPayload = com.slideindex.app.launcher.QuickLauncherItemCodec
                    .encodeActionPayload(action)
                viewModel.updateCustomWidgets { list ->
                    list.map { config ->
                        if (config.id != key.componentId) return@map config
                        val page = config.toWidgetPanelPage().copy(
                            rowCount = com.slideindex.app.settings.CustomWidgetConfig.MAX_ROWS,
                        )
                        val updated = com.slideindex.app.widget.WidgetPanelMutator.addActionToPage(
                            context = context,
                            pages = listOf(page),
                            pageIndex = 0,
                            actionPayload = actionPayload,
                            label = autoLabel,
                        )?.firstOrNull() ?: return@map config
                        config.withWidgetPanelPage(updated)
                    }
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.CustomWidgetPickAction> { key ->
        val viewModel: HomeDetailSettingsViewModel = hiltViewModel()
        val context = LocalContext.current
        val returnKey = AppNavKey.CustomWidgetEditor(key.componentId)
        val appendAction: (GestureAction) -> Unit = { action ->
            if (action !is GestureAction.None) {
                val autoLabel = com.slideindex.app.ui.gesturepicker
                    .gestureActionLabelText(context, action)
                val actionPayload = com.slideindex.app.launcher.QuickLauncherItemCodec
                    .encodeActionPayload(action)
                viewModel.updateCustomWidgets { list ->
                    list.map { config ->
                        if (config.id != key.componentId) return@map config
                        val page = config.toWidgetPanelPage().copy(
                            rowCount = com.slideindex.app.settings.CustomWidgetConfig.MAX_ROWS,
                        )
                        val updated = com.slideindex.app.widget.WidgetPanelMutator.addActionToPage(
                            context = context,
                            pages = listOf(page),
                            pageIndex = 0,
                            actionPayload = actionPayload,
                            label = autoLabel,
                        )?.firstOrNull() ?: return@map config
                        config.withWidgetPanelPage(updated)
                    }
                }
            }
            ctx.navigateBackTo(returnKey)
        }
        GestureActionPickerScreen(
            trigger = com.slideindex.app.gesture.GestureTriggerType.SHORT_SWIPE_IN,
            current = GestureAction.None,
            catalogPolicy = ActionPickerCatalogPolicy.EdgeGesture,
            onDismiss = { ctx.navigateBackTo(returnKey) },
            onSelect = appendAction,
            onOpenMyShortcuts = { ctx.navigate(AppNavKey.CustomWidgetPickShortcut(key.componentId)) },
            onOpenPresetShortcuts = { ctx.navigateBackTo(returnKey) },
            onOpenPickApp = { ctx.navigate(AppNavKey.CustomWidgetPickApp(key.componentId)) },
            onOpenExecuteShellCommand = { cmd ->
                appendAction(GestureAction.ExecuteShellCommand(cmd))
            },
            pinNoneAtTop = false,
        )
    }

    // 热榜页在扩展也注册一份（hub 入口跳它）；首页那份保留，悬浮球流程不受影响。
    // HotNewsSettings 同注册：热榜页右上角「设置」按钮在扩展栈里也要跳得动。
    hiltEntry<AppNavKey.HotNews> {
        com.slideindex.app.ui.HotNewsScreen(
            onBack = { ctx.navigateBack() },
            onOpenSettings = { ctx.navigate(AppNavKey.HotNewsSettings) },
        )
    }

    hiltEntry<AppNavKey.HotNewsSettings> {
        com.slideindex.app.ui.HotNewsSettingsScreen(
            onBack = { ctx.navigateBack() },
        )
    }

    hiltEntry<AppNavKey.AppCarouselSwitcherSettings> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        AppCarouselSwitcherSettingsScreen(
            settings = settings.appCarouselSwitcher,
            onBack = { ctx.navigateBack() },
            onSettingsChange = viewModel::setAppCarouselSwitcherSettings,
        )
    }

    multiTouchNavEntries(ctx, AppNavKey.ExtensionHub)
    physicalKeyNavEntries(ctx, AppNavKey.ExtensionHub)

    hiltEntry<AppNavKey.DragDropFlowSettings> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.DragDropFlowSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onOpenAppearanceSettings = { ctx.navigate(AppNavKey.DragDropFlowAppearanceSettings) },
            onEnabledChange = viewModel::setDragDropFlowEnabled,
            onPositionChange = viewModel::setDragDropFlowPosition,
            onRingPlateStyleChange = viewModel::setDragDropFlowRingPlateStyle,
            onRingCountChange = viewModel::setDragDropFlowRingCount,
            onRing1CapacityChange = viewModel::setDragDropFlowRing1Capacity,
            onRing2CapacityChange = viewModel::setDragDropFlowRing2Capacity,
            onRing3CapacityChange = viewModel::setDragDropFlowRing3Capacity,
            onShowLabelsChange = viewModel::setDragDropFlowShowLabels,
            onRingAnchorModeChange = viewModel::setDragDropFlowRingAnchorMode,
            onRingOffsetYChange = viewModel::setDragDropFlowRingOffsetYDp,
            onRingRadiusChange = viewModel::setDragDropFlowRingRadiusDp,
            onRingIconSizeChange = viewModel::setDragDropFlowRingIconSizeDp,
            onHapticChange = viewModel::setDragDropFlowHapticEnabled,
            onActionsInlineChange = viewModel::setDragDropFlowActionsInline,
            onActionTintChange = viewModel::setDragDropFlowActionTint,
            onHandleLengthChange = viewModel::setDragDropFlowHandleLengthDp,
            onGridColumnsChange = viewModel::setDragDropFlowGridColumns,
            onMaxColumnsChange = viewModel::setDragDropFlowMaxColumns,
            onExpandByDefaultChange = viewModel::setDragDropFlowExpandByDefault,
            onAutoTrackChange = viewModel::setDragDropFlowAutoTrack,
            onTransitionZoneChange = viewModel::setDragDropFlowTransitionZone,
            onItemAnimationChange = viewModel::setDragDropFlowItemAnimation,
            onTransitionMsChange = viewModel::setDragDropFlowTransitionMs,
            onHandleOffsetChange = viewModel::setDragDropFlowHandleOffsetDp,
            onActionOrderChange = viewModel::setDragDropFlowActionOrder,
            onGlobalPressEnabledChange = viewModel::setDragDropFlowGlobalPressEnabled,
            onGlobalPressTimeoutChange = viewModel::setDragDropFlowGlobalPressTimeout,
            onGlobalPressVibrateChange = viewModel::setDragDropFlowGlobalPressVibrate,
            onGlobalPressImmediateChange = viewModel::setDragDropFlowGlobalPressImmediate,
            onGlobalPressReleasePickChange = viewModel::setDragDropFlowGlobalPressReleasePick,
            onOpenAdvancedSettings = { ctx.navigate(AppNavKey.DragDropFlowGlobalPressAdvancedSettings) },
            onOpenTextSearchEngines = { ctx.navigate(AppNavKey.FloatBallSearchEngine) },
            onOpenImageSearchEngines = { ctx.navigate(AppNavKey.FloatBallImageSearchEngine) },
            onOpenFileShareEngines = { ctx.navigate(AppNavKey.FileShareEngineSettings) },
        )
    }

    hiltEntry<AppNavKey.DragDropFlowAppearanceSettings> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.DragDropFlowAppearanceSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBack() },
            onPositionChange = viewModel::setDragDropFlowPosition,
            onRingPlateStyleChange = viewModel::setDragDropFlowRingPlateStyle,
            onRingCountChange = viewModel::setDragDropFlowRingCount,
            onRing1CapacityChange = viewModel::setDragDropFlowRing1Capacity,
            onRing2CapacityChange = viewModel::setDragDropFlowRing2Capacity,
            onRing3CapacityChange = viewModel::setDragDropFlowRing3Capacity,
            onShowLabelsChange = viewModel::setDragDropFlowShowLabels,
            onRingAnchorModeChange = viewModel::setDragDropFlowRingAnchorMode,
            onRingOffsetYChange = viewModel::setDragDropFlowRingOffsetYDp,
            onRingRadiusChange = viewModel::setDragDropFlowRingRadiusDp,
            onRingIconSizeChange = viewModel::setDragDropFlowRingIconSizeDp,
            onHapticChange = viewModel::setDragDropFlowHapticEnabled,
            onActionsInlineChange = viewModel::setDragDropFlowActionsInline,
            onActionTintChange = viewModel::setDragDropFlowActionTint,
            onHandleLengthChange = viewModel::setDragDropFlowHandleLengthDp,
            onHandleOffsetChange = viewModel::setDragDropFlowHandleOffsetDp,
            onGridColumnsChange = viewModel::setDragDropFlowGridColumns,
            onMaxColumnsChange = viewModel::setDragDropFlowMaxColumns,
            onExpandByDefaultChange = viewModel::setDragDropFlowExpandByDefault,
            onAutoTrackChange = viewModel::setDragDropFlowAutoTrack,
            onTransitionZoneChange = viewModel::setDragDropFlowTransitionZone,
            onItemAnimationChange = viewModel::setDragDropFlowItemAnimation,
            onTransitionMsChange = viewModel::setDragDropFlowTransitionMs,
        )
    }

    hiltEntry<AppNavKey.DragDropFlowGlobalPressAdvancedSettings> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.DragDropFlowGlobalPressAdvancedScreen(
            settings = settings,
            onBack = { ctx.navigateBack() },
            onGlobalPressEarlyTextChange = viewModel::setDragDropFlowGlobalPressEarlyText,
            onGlobalPressWhitelistChange = viewModel::setDragDropFlowGlobalPressWhitelist,
        )
    }

    hiltEntry<AppNavKey.FileShareEngineSettings> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.FileShareEngineSettingsScreen(
            settings = settings,
            onBack = { ctx.backStack.removeLastOrNull() },
            onAddTarget = { ctx.navigate(AppNavKey.FileSharePickApp) },
            onDeleteEngine = viewModel::deleteEngine,
            onReorderEngines = viewModel::reorderFileShareEngines,
        )
    }

    hiltEntry<AppNavKey.ShareSheetSettings> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        com.slideindex.app.ui.ShareSheetSettingsScreen(
            settings = settings,
            onBack = { ctx.backStack.removeLastOrNull() },
            onEnabledChange = viewModel::setShareSheetEnabled,
        )
    }

    hiltEntry<AppNavKey.FileSharePickApp> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        com.slideindex.app.ui.picker.ShareFileTargetPickScreen(
            onBack = { ctx.backStack.removeLastOrNull() },
            onAddTargets = { targets ->
                viewModel.addShareEngines(targets, SearchEngineType.SHARE_FILE_TO_APP)
                ctx.backStack.removeLastOrNull()
            },
        )
    }

    hiltEntry<AppNavKey.GlobalIconLibrary> {
        com.slideindex.app.ui.GlobalIconLibraryScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
        )
    }

    hiltEntry<AppNavKey.IconThemeSettings> {
        com.slideindex.app.ui.IconThemeSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
        )
    }

    hiltEntry<AppNavKey.ExtensionFreezer> {
        FreezerHomeScreen(
            settingsRepository = ctx.deps.settingsRepository,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onOpenManageApps = { ctx.navigate(AppNavKey.ExtensionFreezerApps) },
        )
    }

    hiltEntry<AppNavKey.ExtensionFreezerApps> {
        FreezerAppsPickerScreen(
            settingsRepository = ctx.deps.settingsRepository,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionFreezer) },
            onOpenSettings = { ctx.navigate(AppNavKey.ExtensionFreezerSettings) },
        )
    }

    hiltEntry<AppNavKey.ExtensionFreezerSettings> {
        FreezerSettingsScreen(
            settingsRepository = ctx.deps.settingsRepository,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionFreezerApps) },
        )
    }

    hiltEntry<AppNavKey.ExtensionExternalInvocations> {
        ExternalInvocationHelpScreen(
            onOpenLauncherShortcutMenu = { ctx.navigate(AppNavKey.ExtensionLauncherShortcutMenu) },
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
        )
    }

    hiltEntry<AppNavKey.ExtensionLauncherShortcutMenu> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        LauncherShortcutMenuScreen(
            launcherShortcutOrder = settings.launcherShortcutMenuOrder,
            launcherShortcutDisabled = settings.launcherShortcutMenuDisabled,
            onLauncherShortcutOrderChange = viewModel::setLauncherShortcutMenuOrder,
            onLauncherShortcutDisabledChange = viewModel::setLauncherShortcutMenuDisabled,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionExternalInvocations) },
        )
    }

    hiltEntry<AppNavKey.ExtensionAbout> {
        val updateViewModel: com.slideindex.app.update.UpdateViewModel = hiltViewModel(ctx.activity)
        val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
        ExtensionAboutScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onOpenPrivacyPolicy = { ctx.navigate(AppNavKey.ExtensionPrivacy) },
            onOpenThirdPartyNotices = { ctx.navigate(AppNavKey.ExtensionThirdPartyNotices) },
            onCheckUpdate = updateViewModel::checkManually,
            autoCheckUpdate = updateUiState.autoCheckUpdate,
            onAutoCheckUpdateChange = updateViewModel::setAutoCheckUpdate,
        )
    }

    hiltEntry<AppNavKey.ExtensionDiagnosticLogs> {
        val viewModel: DiagnosticLogViewModel = hiltViewModel()
        DiagnosticLogListScreen(
            viewModel = viewModel,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onOpenDetail = { fileName ->
                ctx.navigate(AppNavKey.ExtensionDiagnosticLogDetail(fileName))
            },
        )
    }

    hiltEntry<AppNavKey.ExtensionDiagnosticLogDetail> { key ->
        val viewModel: DiagnosticLogViewModel = hiltViewModel()
        DiagnosticLogDetailScreen(
            fileName = key.fileName,
            viewModel = viewModel,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionDiagnosticLogs) },
        )
    }

    hiltEntry<AppNavKey.ExtensionThirdPartyNotices> {
        ThirdPartyNoticesScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionAbout) },
            onOpenLicenseText = { fileName ->
                ctx.navigate(AppNavKey.ExtensionLicenseText(fileName))
            },
        )
    }

    hiltEntry<AppNavKey.ExtensionLicenseText> { key ->
        LicenseTextScreen(
            assetFileName = key.assetFileName,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionThirdPartyNotices) },
        )
    }

    hiltEntry<AppNavKey.ExtensionPrivacy> {
        PrivacyPolicyScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
        )
    }

    hiltEntry<AppNavKey.ExtensionBackup> {
        val viewModel: SettingsBackupViewModel = hiltViewModel()
        val importPreviewState by viewModel.importPreviewState.collectAsStateWithLifecycle()
        val navigateToMissingPermissions by viewModel.navigateToMissingPermissions.collectAsStateWithLifecycle()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val context = LocalContext.current
        var missingCount by remember {
            mutableIntStateOf(GestureActionPermissionAuditor.auditMissingPermissions(context, settings).size)
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, settings) {
            missingCount = GestureActionPermissionAuditor.auditMissingPermissions(context, settings).size
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    missingCount = GestureActionPermissionAuditor.auditMissingPermissions(context, settings).size
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
        LaunchedEffect(navigateToMissingPermissions) {
            if (navigateToMissingPermissions) {
                ctx.navigate(AppNavKey.ExtensionMissingPermissions)
                viewModel.consumeNavigateToMissingPermissions()
            }
        }
        SettingsBackupScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onExport = viewModel::exportSettings,
            onImport = viewModel::previewImport,
            importPreviewState = importPreviewState,
            onDismissPreview = viewModel::dismissPreview,
            onConfirmImport = { uri, modules -> viewModel.confirmImport(uri, modules) },
            missingPermissionCount = missingCount,
            onOpenMissingPermissions = { ctx.navigate(AppNavKey.ExtensionMissingPermissions) },
            onOpenCloudBackup = { ctx.navigate(AppNavKey.ExtensionCloudBackup) },
        )
    }

    hiltEntry<AppNavKey.ExtensionCloudBackup> {
        val viewModel: CloudBackupViewModel = hiltViewModel()
        val cloudSettings by viewModel.cloudSettings.collectAsStateWithLifecycle()
        val backups by viewModel.backups.collectAsStateWithLifecycle()
        val loadingBackups by viewModel.loadingBackups.collectAsStateWithLifecycle()
        val backupsLoaded by viewModel.backupsLoaded.collectAsStateWithLifecycle()
        val busy by viewModel.busy.collectAsStateWithLifecycle()
        val progress by viewModel.progress.collectAsStateWithLifecycle()
        val includeSensitiveData by viewModel.includeSensitiveData.collectAsStateWithLifecycle()
        val restorePreview by viewModel.restorePreview.collectAsStateWithLifecycle()
        val pendingDelete by viewModel.pendingDelete.collectAsStateWithLifecycle()

        CloudBackupScreen(
            settings = cloudSettings,
            backups = backups,
            loadingBackups = loadingBackups,
            backupsLoaded = backupsLoaded,
            busy = busy,
            progress = progress,
            includeSensitiveData = includeSensitiveData,
            restorePreview = restorePreview,
            pendingDelete = pendingDelete,
            onRefresh = viewModel::refresh,
            onBackupNow = viewModel::backupNow,
            onSetIncludeSensitive = viewModel::setIncludeSensitiveData,
            onRestore = viewModel::startRestore,
            onConfirmRestore = viewModel::confirmRestore,
            onDismissRestore = viewModel::dismissRestorePreview,
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onPruneNow = viewModel::pruneNow,
            onCancel = viewModel::cancelRunning,
            onOpenStorageSettings = { ctx.navigate(AppNavKey.ExtensionCloudStorageSettings) },
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionBackup) },
        )
    }

    hiltEntry<AppNavKey.ExtensionCloudStorageSettings> {
        val viewModel: CloudStorageSettingsViewModel = hiltViewModel()
        val cloudSettings by viewModel.cloudSettings.collectAsStateWithLifecycle()

        CloudStorageSettingsScreen(
            settings = cloudSettings,
            onOpenEditor = { configId -> ctx.navigate(AppNavKey.ExtensionCloudStorageEditor(configId)) },
            onSetRetention = viewModel::setRetentionCount,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionCloudBackup) },
        )
    }

    hiltEntry<AppNavKey.ExtensionCloudStorageEditor> { key ->
        val viewModel: CloudStorageSettingsViewModel = hiltViewModel()
        val cloudSettings by viewModel.cloudSettings.collectAsStateWithLifecycle()
        val connectionTest by viewModel.connectionTest.collectAsStateWithLifecycle()
        // 配置从 DataStore 流出，首帧可能还没有：编辑已有配置时必须等它到位，
        // 否则会先渲染一份空表单（编辑器以 id 为种子 key，配置到达后会自行重填）。
        val initial = cloudSettings.configs.firstOrNull { it.id == key.configId }

        CloudStorageConfigEditorScreen(
            initial = initial,
            requestedConfigId = key.configId,
            isActiveTarget = cloudSettings.activeConfigId == key.configId,
            connectionTest = connectionTest,
            onTestConnection = viewModel::testConnection,
            onDismissConnectionTest = viewModel::dismissConnectionTest,
            onSave = { config, makeActive ->
                viewModel.saveConfig(config, makeActive) {
                    ctx.navigateBackTo(AppNavKey.ExtensionCloudStorageSettings)
                }
            },
            onRemove = { configId ->
                viewModel.removeConfig(configId) {
                    ctx.navigateBackTo(AppNavKey.ExtensionCloudStorageSettings)
                }
            },
            onListDirectories = viewModel::listDirectories,
            onCreateDirectory = viewModel::createDirectory,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionCloudStorageSettings) },
        )
    }

    hiltEntry<AppNavKey.ExtensionMissingPermissions> {
        val viewModel: SettingsBackupViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        MissingGesturePermissionsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionBackup) },
        )
    }
}

/** 动作中心详情页的“测试”：用当前参数拼一个动作直接执行，结果用 toast 提示。 */
private fun runActionTest(
    context: Context,
    action: GestureAction,
    settings: AppSettings,
) {
    val result = ActionInvocation.invoke(context, action, settings)
    val messageRes = when (result) {
        ActionInvokeResult.EXECUTED -> R.string.action_center_test_success
        ActionInvokeResult.FAILED -> R.string.action_center_test_failed
        ActionInvokeResult.UNAVAILABLE -> R.string.action_center_test_unavailable
    }
    Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
}

/**
 * 动作详情页「设置」入口的目标路由。
 *
 * - 通知聚合：自己的配置页（排序方式 / 单击打开方式）；
 * - 热点资讯与普通动作：沿用按动作类型的 [actionSettingsRoute]；
 * - 剪贴板：浮动剪贴板设置页；
 * - 其它微件组件没有独立配置页，返回 null，让详情页显示「不可配置」提示。
 */
internal fun actionDetailSettingsRoute(
    componentType: String?,
    type: GestureActionType,
): AppNavKey? = when {
    componentType == BuiltinComponentCatalog.TYPE_NOTIFICATION_CENTER ->
        AppNavKey.NotificationCenterSettings
    componentType == BuiltinComponentCatalog.TYPE_APP_LAUNCHER ->
        AppNavKey.AppLauncherSettings
    componentType == BuiltinComponentCatalog.TYPE_RUNNING_STATUS ->
        AppNavKey.RunningStatusSettings
    componentType == BuiltinComponentCatalog.TYPE_CLIPBOARD ->
        AppNavKey.ClipboardFloatSettings
    componentType != null && BuiltinComponentCatalog.extractCustomWidgetId(componentType) != null ->
        AppNavKey.CustomWidgetEditor(
            BuiltinComponentCatalog.extractCustomWidgetId(componentType)!!,
        )
    componentType == null || componentType == BuiltinComponentCatalog.TYPE_HOT_NEWS ->
        actionSettingsRoute(type)
    else -> null
}

/** 动作详情页“相关设置”的跳转；没有独立设置页的动作返回 null。 */
internal fun actionSettingsRoute(type: GestureActionType): AppNavKey? = when (type) {
    GestureActionType.OPEN_INDEX -> AppNavKey.HomeLayout
    GestureActionType.FLOATING_POINTER -> AppNavKey.FloatingPointer
    GestureActionType.FREE_WINDOW_CURRENT_APP -> AppNavKey.HomeFreeWindow
    GestureActionType.SHELL_COMMAND_PANEL -> AppNavKey.ShellCommands
    GestureActionType.QUICK_LAUNCHER -> AppNavKey.QuickLauncher
    GestureActionType.HONEYCOMB_LAUNCHER -> AppNavKey.HoneycombLauncher
    GestureActionType.APP_RING_LAUNCHER -> AppNavKey.RingLauncherSettings
    GestureActionType.HOLOGRAPHIC_LAUNCHER -> AppNavKey.HolographicLauncherSettings
    GestureActionType.DUAL_RING_LAUNCHER -> AppNavKey.DualRingLauncherSettings
    GestureActionType.MASTER_CLOAK -> AppNavKey.MasterCloakSettings
    GestureActionType.WIDGET_POPUP_OVERLAY -> AppNavKey.WidgetPanel
    GestureActionType.FLOAT_COMPONENT -> AppNavKey.HotNewsSettings
    GestureActionType.QUICK_WHEEL -> AppNavKey.QuickWheelList
    GestureActionType.RUN_MACRO -> AppNavKey.MacroList
    GestureActionType.SHAKE_MENU -> AppNavKey.ShakeMenuSettings
    GestureActionType.INJECT_TEXT -> AppNavKey.InjectTextSettings
    GestureActionType.SEARCH_PANEL -> AppNavKey.SearchPanel
    GestureActionType.FREEZER_PANEL -> AppNavKey.ExtensionFreezer
    GestureActionType.OPEN_STASH_PANEL -> AppNavKey.StashPanelSettings
    GestureActionType.TODO_RECOGNIZE -> AppNavKey.TodoRecognitionSettings
    GestureActionType.TODO_SIDEBAR -> AppNavKey.TodoSidebarSettings
    GestureActionType.OPEN_CLIPBOARD_PANEL,
    GestureActionType.CLIPBOARD_PICK,
    GestureActionType.CLIPBOARD_PASTE,
    -> AppNavKey.StashClipboard
    GestureActionType.OPEN_CLIPBOARD_FLOAT -> AppNavKey.ClipboardFloatSettings
    GestureActionType.CORNER_INNER_CANCEL,
    GestureActionType.CORNER_INNER_PIN_WHEEL,
    -> AppNavKey.HomeCornerGestureSlots
    GestureActionType.SIMULATE_POINTER_SWIPE,
    GestureActionType.POINTER_GESTURE_RECORDER,
    GestureActionType.POINTER_REALTIME_GESTURE,
    GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU,
    GestureActionType.REALTIME_PINCH,
    GestureActionType.REALTIME_SCROLL,
    -> AppNavKey.FloatingPointer
    else -> null
}
