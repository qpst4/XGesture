package com.slideindex.app.ui.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.R
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.settings.SearchGroupKind
import com.slideindex.app.settings.materializeFloatBallAppGestures
import com.slideindex.app.settings.toMinimalAppSettings
import com.slideindex.app.search.SearchEngineShare
import com.slideindex.app.ui.AppPackageEntry
import com.slideindex.app.ui.FloatBallAppearanceSettingsScreen
import com.slideindex.app.ui.FloatBallGestureAppsScreen
import com.slideindex.app.ui.FloatBallGestureSettingsScreen
import com.slideindex.app.ui.FloatBallGestureTuningScreen
import com.slideindex.app.ui.floatBallGestureLabel
import com.slideindex.app.ui.FloatBallPickHandfeelSettingsScreen
import com.slideindex.app.ui.FloatBallPickHintStyleScreen
import com.slideindex.app.ui.FloatBallPickPanelLayoutBehaviorSettingsScreen
import com.slideindex.app.ui.FloatBallPickSettingsScreen
import com.slideindex.app.ui.FloatBallSettingsScreen
import com.slideindex.app.ui.FloatBallStyleSettingsScreen
import com.slideindex.app.ui.CloudTranslateModelPickerScreen
import com.slideindex.app.ui.CloudTranslateSettingsScreen
import com.slideindex.app.ocr.vlm.VlmProvider
import com.slideindex.app.ui.FloatBallTranslationSettingsScreen
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.ImageSearchEngineDetailScreen
import com.slideindex.app.ui.ImageSearchEngineSettingsScreen
import com.slideindex.app.ui.OcrModelSettingsScreen
import com.slideindex.app.ui.QuickLauncherPanelPickScreen
import com.slideindex.app.ui.SearchEngineEditorCategory
import com.slideindex.app.ui.SearchEngineEditorScreen
import com.slideindex.app.ui.SearchEnginePreviewSortScreen
import com.slideindex.app.ui.SearchEngineSettingsScreen
import com.slideindex.app.ui.SearchGroupEditorScreen
import com.slideindex.app.ui.SearchGroupMemberPickerScreen
import com.slideindex.app.ui.ShareImageOcrHistoryScreen
import com.slideindex.app.ui.TranslateModelSettingsScreen
import com.slideindex.app.ui.VlmOcrSettingsScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.picker.ShareImageTargetPickScreen
import com.slideindex.app.ui.picker.ShareTargetBatchPickScreen
import com.slideindex.app.ui.picker.TranslateAppPickScreen
import com.slideindex.app.ui.picker.ShareTargetPickScreen
import com.slideindex.app.ui.rememberAppPackageEntries
import com.slideindex.app.ui.resolveImageSearchEngine
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import com.slideindex.app.ui.viewmodel.FloatBallPickSettingsViewModel
import com.slideindex.app.ui.viewmodel.CloudTranslateSettingsViewModel
import com.slideindex.app.ui.viewmodel.OcrModelSettingsViewModel
import com.slideindex.app.ui.viewmodel.SearchEngineSettingsViewModel
import com.slideindex.app.ui.viewmodel.ShareImageOcrHistoryViewModel
import com.slideindex.app.ui.viewmodel.TranslateSettingsViewModel
import kotlinx.coroutines.launch

fun NavEntryBuilder.floatBallNavEntries(ctx: MainNavContext) {
    nativeEnginePackNavEntry(ctx)
    hiltEntry<AppNavKey.FloatBall> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        FloatBallSettingsScreen(
            settings = settings,
            accessibilityGranted = permissions.accessibilityGranted,
            onBack = { ctx.navigateBackTo(AppNavKey.HomeMain) },
            onEnabledChange = viewModel::setFloatBallEnabled,
            onDragPickEnabledChange = viewModel::setFloatBallDragPickEnabled,
            onDragPasteEnabledChange = viewModel::setFloatBallDragPasteEnabled,
            onOpenAppearanceSettings = { ctx.navigate(AppNavKey.FloatBallAppearance) },
            onOpenGestureSettings = { ctx.navigate(AppNavKey.FloatBallGesture) },
            onOpenPickHandfeelSettings = { ctx.navigate(AppNavKey.FloatBallPickHandfeel) },
        )
    }

    hiltEntry<AppNavKey.FloatBallSearchEngine> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        SearchEngineSettingsScreen(
            settings = settings,
            onBack = { ctx.backStack.removeLastOrNull() },
            onOpenPresetPicker = { ctx.navigate(AppNavKey.FloatBallSearchEnginePresetPicker) },
            onUpsertEngine = viewModel::upsertEngine,
            onDeleteEngine = viewModel::deleteEngine,
            onMoveEngine = viewModel::moveEngine,
            onUpdateEngines = viewModel::updateTextEngines,
            onOpenPreviewSort = { ctx.navigate(AppNavKey.FloatBallSearchEnginePreviewSort) },
            onOpenEditor = { engineId ->
                val engine = engineId?.let { id -> settings.searchEngines.find { it.id == id } }
                if (engine?.engineType == SearchEngineType.SEARCH_GROUP) {
                    ctx.navigate(
                        AppNavKey.FloatBallSearchGroupEditor(
                            groupId = engine.id,
                            kind = engine.groupKind.name,
                        ),
                    )
                } else {
                    ctx.navigate(AppNavKey.FloatBallSearchEngineEditor(engineId.orEmpty()))
                }
            },
            onCreateGroup = {
                ctx.navigate(
                    AppNavKey.FloatBallSearchGroupEditor(kind = SearchGroupKind.TEXT.name),
                )
            },
            onImportParsed = viewModel::importParsedJson,
            dragFlowTextEngines = settings.dragFlowTextEngines,
            onAddDragFlowTextEngine = viewModel::addDragFlowTextEngine,
            onRemoveDragFlowTextEngine = viewModel::removeDragFlowTextEngine,
            onReorderDragFlowTextEngines = viewModel::reorderDragFlowTextEngines,
        )
    }

    hiltEntry<AppNavKey.FloatBallSearchEnginePresetPicker> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        com.slideindex.app.ui.PresetSearchEnginePickerScreen(
            currentEngines = settings.searchEngines,
            onBack = { ctx.backStack.removeLastOrNull() },
            onAddEngines = viewModel::addEngines,
        )
    }

    hiltEntry<AppNavKey.FloatBallSearchEngineEditor> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        ClearDraftOnEntryDestroy(ctx.activity) { viewModel.clearDraft() }
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val initialEngine = key.engineId.takeIf { it.isNotEmpty() }
            ?.let { id -> settings.searchEngines.find { it.id == id } }
        LaunchedEffect(key.engineId, initialEngine?.id) {
            viewModel.initDraft(initialEngine, SearchEngineEditorCategory.TEXT)
        }
        val draft by viewModel.editorDraft.collectAsStateWithLifecycle()
        draft?.let { currentDraft ->
            SearchEngineEditorScreen(
                initialEngine = initialEngine,
                draft = currentDraft,
                editorCategory = SearchEngineEditorCategory.TEXT,
                onBack = {
                    ctx.navigateBack()
                },
                onSave = { result ->
                    viewModel.upsertEngine(result)
                    ctx.navigateBack()
                },
                onShare = { engine ->
                    SearchEngineShare.share(ctx.activity, engine, settings.searchEngines)
                },
                onUpdateDraft = viewModel::updateDraft,
                onPickApp = { target, titleResId, pkg ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickApp(
                            isImageSearch = false,
                            target = target,
                            titleResId = titleResId,
                            selectedPackageName = pkg,
                        ),
                    )
                },
                onPickActivity = { pkg, cls ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickActivity(
                            isImageSearch = false,
                            packageName = pkg,
                            selectedClassName = cls,
                        ),
                    )
                },
                onPickShareTarget = { pkg, cls ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickShareTarget(
                            isImageSearch = false,
                            selectedPackageName = pkg,
                            selectedActivityClassName = cls,
                        ),
                    )
                },
            )
        }
    }

    hiltEntry<AppNavKey.SearchEnginePickApp> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
        val returnKey = if (key.isImageSearch) {
            AppNavKey.FloatBallImageSearchEngineEditor(editorDraft?.engineId.orEmpty())
        } else {
            AppNavKey.FloatBallSearchEngineEditor(editorDraft?.engineId.orEmpty())
        }
        ActivityShortcutPickAppScreen(
            titleResId = key.titleResId,
            selectedPackageName = key.selectedPackageName,
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                when (key.target) {
                    "TARGET" -> {
                        viewModel.updateDraft { draft ->
                            val previousPackage = draft.targetPackage
                            draft.copy(
                                targetPackage = app.packageName,
                                targetActivity = if (previousPackage != app.packageName) "" else draft.targetActivity,
                            )
                        }
                        ctx.navigateBackTo(returnKey)
                    }
                    "EXTERN" -> {
                        viewModel.updateDraft { it.copy(externJumpPackage = app.packageName) }
                        ctx.navigateBackTo(returnKey)
                    }
                    "APP_ICON" -> {
                        // 不落快照：记录「跟随这个应用」，之后图标库改图会自动跟着变。
                        viewModel.updateDraft {
                            it.copy(
                                pendingIconSourcePackage = app.packageName,
                                pendingIconPath = null,
                                pendingIconUri = null,
                                pendingTextIcon = null,
                            )
                        }
                        ctx.navigateBackTo(returnKey)
                    }
                }
            },
        )
    }

    hiltEntry<AppNavKey.SearchEnginePickActivity> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
        val returnKey = if (key.isImageSearch) {
            AppNavKey.FloatBallImageSearchEngineEditor(editorDraft?.engineId.orEmpty())
        } else {
            AppNavKey.FloatBallSearchEngineEditor(editorDraft?.engineId.orEmpty())
        }
        ActivityShortcutPickActivityScreen(
            packageName = key.packageName,
            selectedClassName = key.selectedClassName,
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectActivity = { activity ->
                viewModel.updateDraft { it.copy(targetActivity = activity.className) }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.SearchEnginePickShareTarget> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
        if (key.batchMode) {
            // 「批量添加图片分享引擎」：勾选多个接口后一次性建引擎，不经过编辑器。
            ShareTargetBatchPickScreen(
                onBack = { ctx.backStack.removeLastOrNull() },
                onAddTargets = { targets ->
                    viewModel.addShareEngines(targets, SearchEngineType.SHARE_IMAGE_TO_APP)
                    ctx.navigateBackTo(AppNavKey.FloatBallImageSearchEngine)
                },
            )
        } else {
            val returnKey = if (key.isImageSearch) {
                AppNavKey.FloatBallImageSearchEngineEditor(editorDraft?.engineId.orEmpty())
            } else {
                AppNavKey.FloatBallSearchEngineEditor(editorDraft?.engineId.orEmpty())
            }
            ShareTargetPickScreen(
                forImage = key.isImageSearch,
                selectedPackageName = key.selectedPackageName,
                selectedActivityClassName = key.selectedActivityClassName,
                onBack = { ctx.navigateBackTo(returnKey) },
                onSelectTarget = { target ->
                    viewModel.updateDraft { draft ->
                        val nextName = if (draft.name.isBlank()) target.appLabel.ifBlank { target.label } else draft.name
                        draft.copy(
                            targetPackage = target.packageName,
                            targetActivity = target.activityClassName,
                            name = nextName,
                            // 分享目标的图标走「跟随」：不落快照，运行期实时取该应用的当前图标。
                            pendingIconSourcePackage = target.packageName,
                            pendingIconPath = null,
                            pendingIconUri = null,
                            pendingTextIcon = null,
                        )
                    }
                    ctx.navigateBackTo(returnKey)
                },
            )
        }
    }

    hiltEntry<AppNavKey.FloatBallSearchEnginePreviewSort> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        SearchEnginePreviewSortScreen(
            settings = settings,
            onBack = { ctx.backStack.removeLastOrNull() },
            onReorder = viewModel::reorderPickPanelEngines,
        )
    }

    hiltEntry<AppNavKey.FloatBallAppearance> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        FloatBallAppearanceSettingsScreen(
            settings = settings,
            accessibilityGranted = permissions.accessibilityGranted,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBall) },
            onSizeChange = viewModel::setFloatBallSizeDp,
            onOpacityChange = viewModel::setFloatBallOpacity,
            onHideWhenIdleChange = viewModel::setFloatBallHideWhenIdle,
            onIdleFreezeGifChange = viewModel::setFloatBallIdleFreezeGif,
            onIdleOpacityChange = viewModel::setFloatBallIdleOpacity,
            onIdleDelayChange = viewModel::setFloatBallIdleDelayMs,
            onPositionModeChange = viewModel::setFloatBallPositionMode,
            onPositionXChange = viewModel::setFloatBallCustomCenterXFraction,
            onEdgeInsetChange = viewModel::setFloatBallEdgeInsetDp,
            onPositionYChange = viewModel::setFloatBallPositionYFraction,
            onLineHeightChange = viewModel::setFloatBallLineHeightFraction,
            onLineWidthChange = viewModel::setFloatBallLineWidthDp,
            onLineOpacityChange = viewModel::setFloatBallLineOpacity,
            onOpenStyleSettings = { ctx.navigate(AppNavKey.FloatBallStyle) },
            onStripZonePreviewStart = { ctx.startFloatBallStripZonePreview() },
            onStripZonePreviewStop = { ctx.stopFloatBallStripZonePreview() },
            onPositionYPreviewStart = { /* preview starts on first drag tick */ },
            onPositionYPreviewChange = { ctx.previewFloatBallPositionY(it) },
            onPositionYPreviewStop = { restore -> ctx.endFloatBallPositionYPreview(restore) },
            onPositionXPreviewStart = { /* preview starts on first drag tick */ },
            onPositionXPreviewChange = { ctx.previewFloatBallPositionX(it) },
            onPositionXPreviewStop = { restore -> ctx.endFloatBallPositionXPreview(restore) },
            onPreviewAppearance = { size, opacity, edgeInset, lineHeight, lineWidthDp, lineOpacity ->
                ctx.previewFloatBallAppearance(
                    sizeDp = size,
                    opacity = opacity,
                    // 传输层的第三个 Float 槽现在承载"距边缘距离（dp）"。
                    visibleFraction = edgeInset,
                    lineHeightFraction = lineHeight,
                    lineWidthDp = lineWidthDp,
                    lineOpacity = lineOpacity,
                )
            },
            onAppearancePreviewCommit = { ctx.clearFloatBallAppearancePreviewRestore() },
            onAppearancePreviewRestore = { ctx.endFloatBallAppearancePreview(true) },
        )
    }

    hiltEntry<AppNavKey.FloatBallStyle> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        FloatBallStyleSettingsScreen(
            settings = settings,
            enabled = true,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallAppearance) },
            onStyleTypeChange = viewModel::setFloatBallStyleType,
            onCustomImageUriChange = viewModel::setFloatBallCustomImageUri,
            onCustomImageNoCropChange = viewModel::setFloatBallCustomImageNoCrop,
            onSlideshowUrisChange = viewModel::setFloatBallSlideshowUris,
            onSlideshowIntervalChange = viewModel::setFloatBallSlideshowIntervalSeconds,
            onGifUriChange = viewModel::setFloatBallGifUri,
        )
    }

    hiltEntry<AppNavKey.FloatBallGesture> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val permissions = ctx.collectPermissions()
        FloatBallGestureSettingsScreen(
            settings = settings,
            accessibilityGranted = permissions.accessibilityGranted,
            appGestureCount = settings.floatBallAppGestureActions.size,
            onOpenAppGestures = { ctx.navigate(AppNavKey.FloatBallGestureApps) },
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBall) },
            onOpenActionPick = { type ->
                ctx.navigate(AppNavKey.FloatBallGestureActionPick(type.id))
            },
            onOpenShellCommand = { type, command ->
                ctx.navigate(AppNavKey.FloatBallGestureShellCommand(type.id, command))
            },
            onOpenQuickLauncherPanel = { type, panelId ->
                ctx.navigate(AppNavKey.FloatBallGestureQuickLauncherPanel(type.id, panelId))
            },
            onOpenTuning = { ctx.navigate(AppNavKey.FloatBallGestureTuning) },
            // FooView「自定义手势」列表页（由 fvCustomGestureNavEntries 注册）
            onOpenCustomGesture = { ctx.navigate(AppNavKey.FvCustomGesture) },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureApps> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallGestureAppsScreen(
            packages = settings.floatBallAppGestureActions.keys,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallGesture) },
            onAddApp = { ctx.navigate(AppNavKey.FloatBallGestureAppPick) },
            onRemoveApp = viewModel::removeFloatBallAppGestureOverride,
            onOpenApp = { packageName ->
                ctx.navigate(AppNavKey.FloatBallGestureAppEdit(packageName))
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureAppPick> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        ActivityShortcutPickAppScreen(
            titleResId = R.string.float_ball_gesture_apps_add,
            excludePackageNames = settings.floatBallAppGestureActions.keys,
            // 按包名匹配前台，无法区分分身：显示但不可选。
            cloneMode = com.slideindex.app.ui.picker.AppClonePickMode.DISABLED,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallGestureApps) },
            onSelectApp = { app ->
                viewModel.addFloatBallAppGestureOverride(app.packageName)
                // 先把选择页从返回栈里弹掉，再进编辑页：系统返回时回到列表，而不是又回到选择页。
                ctx.navigateBackTo(AppNavKey.FloatBallGestureApps)
                ctx.navigate(AppNavKey.FloatBallGestureAppEdit(app.packageName))
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureAppEdit> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val allSettings by viewModel.settings.collectAsStateWithLifecycle()
        val settings = remember(allSettings, key.packageName) {
            allSettings.materializeFloatBallAppGestures(key.packageName)
        }
        val appLabel = rememberAppPackageEntryLabel(key.packageName)
        val permissions = ctx.collectPermissions()
        FloatBallGestureSettingsScreen(
            settings = settings,
            accessibilityGranted = permissions.accessibilityGranted,
            scopeName = appLabel,
            showGlobalOnlyEntries = false,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallGestureApps) },
            onOpenActionPick = { type ->
                ctx.navigate(AppNavKey.FloatBallGestureActionPick(type.id, key.packageName))
            },
            onOpenShellCommand = { type, command ->
                ctx.navigate(AppNavKey.FloatBallGestureShellCommand(type.id, command, key.packageName))
            },
            onOpenQuickLauncherPanel = { type, panelId ->
                ctx.navigate(AppNavKey.FloatBallGestureQuickLauncherPanel(type.id, panelId, key.packageName))
            },
            // 识别与定位 / 自定义手势是全局设置，按 App 编辑时不展示。
            onOpenTuning = {},
            onOpenCustomGesture = {},
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureTuning> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallGestureTuningScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallGesture) },
            onDownSwipeShortPercentChange = viewModel::setFloatBallDownSwipeShortPercent,
            onSideSwipeShortPercentChange = viewModel::setFloatBallSideSwipeShortPercent,
            onUpSwipeShortPercentChange = viewModel::setFloatBallUpSwipeShortPercent,
            onLongPressMsChange = viewModel::setFloatBallLongPressMs,
            onOverlayAnchorAtTouchDownChange = viewModel::setFloatBallOverlayAnchorAtTouchDown,
            onGestureHapticChange = viewModel::setFloatBallGestureHapticEnabled,
            onBackGestureHapticChange = viewModel::setFloatBallBackGestureHapticEnabled,
            onRingAutoSelectChange = viewModel::setFloatBallLongPressAutoSelectRingSlot,
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureActionPick> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val settings = if (appPackage == null) {
            val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
            overlaySettings.toMinimalAppSettings()
        } else {
            rememberAppGestureSettings(appPackage)
        }
        val returnKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        FloatBallGestureActionPickRoute(
            ctx = ctx,
            gestureTypeId = key.gestureTypeId,
            appPackage = appPackage,
            current = settings.floatBallGestureActions[gestureType] ?: GestureAction.None,
            returnKey = returnKey,
            onSelect = { action ->
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureMyShortcuts> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val settings = if (appPackage == null) {
            val appSettings by viewModel.settings.collectAsStateWithLifecycle()
            appSettings
        } else {
            rememberAppGestureSettings(appPackage)
        }
        val returnKey = AppNavKey.FloatBallGestureActionPick(key.gestureTypeId, appPackage)
        val backKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        MyShortcutsFolderScreen(
            activityShortcuts = settings.activityShortcuts,
            onBack = { ctx.navigateBackTo(returnKey) },
            onBrowseNewShortcut = {
                ctx.navigate(AppNavKey.FloatBallGesturePickApp(key.gestureTypeId, appPackage))
            },
            currentAction = settings.floatBallGestureActions[gestureType] ?: GestureAction.None,
            onSelectRadio = { action ->
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
                ctx.navigateBackTo(backKey)
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGesturePresetShortcuts> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val settings = if (appPackage == null) {
            val appSettings by viewModel.settings.collectAsStateWithLifecycle()
            appSettings
        } else {
            rememberAppGestureSettings(appPackage)
        }
        val returnKey = AppNavKey.FloatBallGestureActionPick(key.gestureTypeId, appPackage)
        val backKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        PresetShortcutsFolderScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            currentAction = settings.floatBallGestureActions[gestureType] ?: GestureAction.None,
            onSelectRadio = { action ->
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
                ctx.navigateBackTo(backKey)
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGesturePickApp> { key ->
        val appPackage = key.appPackage
        val returnKey = AppNavKey.FloatBallGestureActionPick(key.gestureTypeId, appPackage)
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(returnKey) },
            onSelectApp = { app ->
                ctx.navigate(AppNavKey.FloatBallGesturePickActivity(key.gestureTypeId, app.packageName, appPackage))
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGesturePickActivity> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val returnKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        ActivityShortcutPickActivityScreen(
            packageName = key.packageName,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelectActivity = { activity ->
                val action = GestureAction.LaunchShortcut.component(
                    "${activity.packageName}/${activity.className}",
                    activity.label,
                )
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureShellCommand> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val settings = if (appPackage == null) {
            val appSettings by viewModel.settings.collectAsStateWithLifecycle()
            appSettings
        } else {
            rememberAppGestureSettings(appPackage)
        }
        val returnKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = settings.shellCommands,
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { command ->
                val action = GestureAction.ExecuteShellCommand(command)
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    /**
     * 悬浮球手势绑的是「快速启动器」时，选要打开哪一个面板（页面）。
     * 与侧滑触钮那条 `AppNavKey.HomeSideGestureSlotQuickLauncherPanel` 同构，用同一个选择页。
     */
    hiltEntry<AppNavKey.FloatBallGestureQuickLauncherPanel> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val returnKey = if (appPackage == null) {
            AppNavKey.FloatBallGesture
        } else {
            AppNavKey.FloatBallGestureAppEdit(appPackage)
        }
        // 面板列表只随**手势切片**投影出来：`OverlaySettings` 里没有 `quickLauncherPanels`，
        // 用它会让选择页的 `effectivePanels(emptyList())` 恒等于一个兜底默认面板
        // （真机上表现为「建了两个面板，这里只列出一个」），选中还会写进不存在的面板 id。
        // 按 App 编辑时用全量设置 materialize（同样包含 `quickLauncherPanels`）。
        val settings = if (appPackage == null) {
            val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
            gestureSettings.toMinimalAppSettings()
        } else {
            rememberAppGestureSettings(appPackage)
        }
        QuickLauncherPanelPickScreen(
            settings = settings,
            currentPanelId = key.panelId,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelect = { panel ->
                val action = GestureAction.QuickLauncher(panel.id)
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, action)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, action)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallGestureSimulateKeyEvent> { key ->
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureType = FloatBallGestureType.fromId(key.gestureTypeId) ?: FloatBallGestureType.SINGLE_TAP
        val appPackage = key.appPackage
        val returnKey = if (appPackage == null) {
            AppNavKey.FloatBallGestureActionPick(key.gestureTypeId)
        } else {
            AppNavKey.FloatBallGestureActionPick(key.gestureTypeId, appPackage)
        }
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.initialKeyCode,
                keyName = key.initialKeyName,
                isLongPress = key.initialIsLongPress,
            ),
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { keyEventAction ->
                if (appPackage == null) {
                    viewModel.setFloatBallGestureAction(gestureType, keyEventAction)
                } else {
                    viewModel.setFloatBallAppGestureAction(appPackage, gestureType, keyEventAction)
                }
                ctx.navigateBackTo(returnKey)
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallImageSearchEngine> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        ImageSearchEngineSettingsScreen(
            settings = settings,
            onBack = { ctx.backStack.removeLastOrNull() },
            onUpsertEngine = viewModel::upsertEngine,
            onDeleteEngine = viewModel::deleteEngine,
            onReorderShareEngines = viewModel::reorderImageShareEngines,
            onReorderAggregatedEngines = viewModel::reorderAggregatedImageSearchEngines,
            onOpenAggregatedEngine = { engineId ->
                ctx.navigate(AppNavKey.FloatBallImageSearchEngineDetail(engineId))
            },
            onOpenEditor = { engineId ->
                val engine = engineId?.let { id -> settings.searchEngines.find { it.id == id } }
                if (engine?.engineType == SearchEngineType.SEARCH_GROUP) {
                    ctx.navigate(
                        AppNavKey.FloatBallSearchGroupEditor(
                            groupId = engine.id,
                            kind = engine.groupKind.name,
                        ),
                    )
                } else {
                    ctx.navigate(AppNavKey.FloatBallImageSearchEngineEditor(engineId.orEmpty()))
                }
            },
            onOpenBatchPicker = {
                ctx.navigate(
                    AppNavKey.SearchEnginePickShareTarget(
                        isImageSearch = true,
                        selectedPackageName = "",
                        selectedActivityClassName = "",
                        batchMode = true,
                    ),
                )
            },
            onCreateGroup = {
                ctx.navigate(
                    AppNavKey.FloatBallSearchGroupEditor(
                        kind = SearchGroupKind.IMAGE_SHARE.name,
                    ),
                )
            },
            onImportParsed = viewModel::importParsedJson,
            onSetShowAggregatedImageEntry = viewModel::setSearchPanelShowAggregatedImageEntry,
        )
    }

    hiltEntry<AppNavKey.FloatBallImageSearchEngineEditor> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        ClearDraftOnEntryDestroy(ctx.activity) { viewModel.clearDraft() }
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val initialEngine = key.engineId.takeIf { it.isNotEmpty() }
            ?.let { id -> settings.searchEngines.find { it.id == id } }
        LaunchedEffect(key.engineId, initialEngine?.id) {
            viewModel.initDraft(initialEngine, SearchEngineEditorCategory.IMAGE_SHARE)
        }
        val draft by viewModel.editorDraft.collectAsStateWithLifecycle()
        draft?.let { currentDraft ->
            SearchEngineEditorScreen(
                initialEngine = initialEngine,
                draft = currentDraft,
                editorCategory = SearchEngineEditorCategory.IMAGE_SHARE,
                onBack = {
                    ctx.navigateBack()
                },
                onSave = { result ->
                    viewModel.upsertEngine(result)
                    ctx.navigateBack()
                },
                onShare = { engine ->
                    SearchEngineShare.share(ctx.activity, engine, settings.searchEngines)
                },
                onUpdateDraft = viewModel::updateDraft,
                onPickApp = { target, titleResId, pkg ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickApp(
                            isImageSearch = true,
                            target = target,
                            titleResId = titleResId,
                            selectedPackageName = pkg,
                        ),
                    )
                },
                onPickActivity = { pkg, cls ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickActivity(
                            isImageSearch = true,
                            packageName = pkg,
                            selectedClassName = cls,
                        ),
                    )
                },
                onPickShareTarget = { pkg, cls ->
                    ctx.navigate(
                        AppNavKey.SearchEnginePickShareTarget(
                            isImageSearch = true,
                            selectedPackageName = pkg,
                            selectedActivityClassName = cls,
                        ),
                    )
                },
            )
        }
    }

    hiltEntry<AppNavKey.FloatBallSearchGroupEditor> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        ClearDraftOnEntryDestroy(ctx.activity) { viewModel.clearGroupDraft() }
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val kind = runCatching { SearchGroupKind.valueOf(key.kind) }
            .getOrDefault(SearchGroupKind.TEXT)
        val initialEngine = key.groupId.takeIf { it.isNotEmpty() }
            ?.let { id -> settings.searchEngines.find { it.id == id } }
        LaunchedEffect(key.groupId, kind, initialEngine?.id) {
            viewModel.initGroupDraft(initialEngine, kind)
        }
        val draft by viewModel.groupDraft.collectAsStateWithLifecycle()
        draft?.let { currentDraft ->
            SearchGroupEditorScreen(
                kind = kind,
                draft = currentDraft,
                allEngines = settings.searchEngines,
                onBack = {
                    ctx.navigateBack()
                },
                onSave = {
                    viewModel.saveGroupDraft {
                        ctx.navigateBack()
                    }
                },
                onShare = { engine ->
                    SearchEngineShare.share(ctx.activity, engine, settings.searchEngines)
                },
                onDelete = if (currentDraft.isNew) {
                    null
                } else {
                    {
                        viewModel.deleteGroup(currentDraft.groupId) {
                            ctx.navigateBack()
                        }
                    }
                },
                onUpdateDraft = viewModel::updateGroupDraft,
                onReorderMembers = viewModel::reorderGroupMembers,
                onRemoveMember = viewModel::removeGroupMember,
                onAddMember = {
                    ctx.navigate(
                        AppNavKey.FloatBallSearchGroupMemberPicker(kind = kind.name),
                    )
                },
            )
        }
    }

    hiltEntry<AppNavKey.FloatBallSearchGroupMemberPicker> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel(ctx.activity)
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val kind = runCatching { SearchGroupKind.valueOf(key.kind) }
            .getOrDefault(SearchGroupKind.TEXT)
        val draft by viewModel.groupDraft.collectAsStateWithLifecycle()
        val candidates = remember(settings.searchEngines, kind, draft?.groupId) {
            val all = settings.searchEngines
            val currentGroupId = draft?.groupId.orEmpty()
            when (kind) {
                SearchGroupKind.TEXT -> all.filter {
                    it.id != currentGroupId &&
                        it.engineType != SearchEngineType.SEARCH_GROUP &&
                        it.engineType in setOf(
                            SearchEngineType.DIRECT_LINK,
                            SearchEngineType.EXTERN_JUMP_LINK,
                            SearchEngineType.JUMP_TO_ACTIVITY,
                            // 运行时 SearchEngineLauncher.launchText 本来就分派 SHARE_TO_APP；
                            // 候选过滤漏了它，已添加的京东文字分享目标因此不进搜索组（反馈 #21）。
                            SearchEngineType.SHARE_TO_APP,
                        )
                }.sortedBy { it.sortOrder }
                SearchGroupKind.IMAGE_SHARE -> all.filter {
                    it.id != currentGroupId &&
                        it.engineType == SearchEngineType.SHARE_IMAGE_TO_APP
                }.sortedBy { it.sortOrder }
            }
        }
        SearchGroupMemberPickerScreen(
            kind = kind,
            candidates = candidates,
            selectedIds = draft?.memberIds?.toSet().orEmpty(),
            onBack = { ctx.backStack.removeLastOrNull() },
            onConfirm = { ids ->
                viewModel.addGroupMembers(
                    candidates.filter { it.id in ids }.map { it.id },
                )
                ctx.backStack.removeLastOrNull()
            },
        )
    }

    hiltEntry<AppNavKey.FloatBallImageSearchEngineDetail> { key ->
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val config = settings.aggregatedImageSearchEngines.find { it.engineId == key.engineId }
        val engine = resolveImageSearchEngine(key.engineId)
        if (config == null || engine == null) {
            LaunchedEffect(Unit) {
                ctx.navigateBackTo(AppNavKey.FloatBallImageSearchEngine)
            }
        } else {
            ImageSearchEngineDetailScreen(
                engine = engine,
                config = config,
                onBack = { ctx.navigateBackTo(AppNavKey.FloatBallImageSearchEngine) },
                onShowInPanelChange = { enabled ->
                    viewModel.setAggregatedImageSearchEngineShowInPanel(key.engineId, enabled)
                },
                onPreloadChange = { enabled ->
                    viewModel.setAggregatedImageSearchEnginePreload(key.engineId, enabled)
                },
                onIconChange = { iconType, iconPath, iconSourcePackage, textIcon ->
                    viewModel.setAggregatedImageSearchEngineIcon(
                        engineId = key.engineId,
                        iconType = iconType,
                        iconPath = iconPath,
                        iconSourcePackage = iconSourcePackage,
                        textIcon = textIcon,
                    )
                },
            )
        }
    }

    hiltEntry<AppNavKey.FloatBallPick> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val pickViewModel: FloatBallPickSettingsViewModel = hiltViewModel()
        val historyViewModel: ShareImageOcrHistoryViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val imageViewerOptions by pickViewModel.imageViewerOptions.collectAsStateWithLifecycle()
        val historyEntries by historyViewModel.historyRepository.entries.collectAsStateWithLifecycle()
        val permissions = ctx.collectPermissions()
        FloatBallPickSettingsScreen(
            settings = settings,
            historyCount = historyEntries.size,
            imageViewerOptions = imageViewerOptions,
            onOcrFallbackChange = viewModel::setFloatBallOcrFallbackEnabled,
            onShareImageOcrHistoryEnabledChange = viewModel::setShareImageOcrHistoryEnabled,
            onDefaultImageViewerPackageChange = viewModel::setDefaultImageViewerPackage,
            onPickImageTapActionChange = viewModel::setPickImageTapAction,
            onImageEditorDelayDeleteChange = viewModel::setImageEditorDelayDeleteEnabled,
            onImageEditorGradientBackgroundChange = viewModel::setImageEditorGradientBackgroundEnabled,
            onOpenOcrModels = { ctx.navigate(AppNavKey.OcrModels) },
            onOpenShareImageOcrHistory = { ctx.navigate(AppNavKey.ShareImageOcrHistory) },
            onOpenTranslationSettings = { ctx.navigate(AppNavKey.FloatBallTranslation) },
            onOpenPanelLayoutBehaviorSettings = { ctx.navigate(AppNavKey.FloatBallPickPanelLayoutBehavior) },
            onOpenHintStyleSettings = { ctx.navigate(AppNavKey.FloatBallPickHintStyle) },
            onOpenPickHandfeelSettings = { ctx.navigate(AppNavKey.FloatBallPickHandfeel) },
            onOpenSearchEngineSettings = { ctx.navigate(AppNavKey.FloatBallSearchEngine) },
            onOpenImageSearchEngineSettings = { ctx.navigate(AppNavKey.FloatBallImageSearchEngine) },
            onDefaultSearchEngineChange = viewModel::setFloatBallPickDefaultSearchEngineId,
            onBack = { ctx.backStack.removeLastOrNull() },
        )
    }

    // 取词提示样式：三态颜色/边框/圆角，指针、悬浮球、区域取词共用同一份设置。
    hiltEntry<AppNavKey.FloatBallPickHintStyle> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallPickHintStyleScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallPick) },
            onCustomEnabledChange = viewModel::setFloatingPointerHintStyleCustom,
            onTextPointerColorChange = viewModel::setFloatingPointerTextPointerColor,
            onTextIconColorChange = viewModel::setFloatingPointerTextIconColor,
            onTextIconBgColorChange = viewModel::setFloatingPointerTextIconBgColor,
            onTextBorderColorChange = viewModel::setFloatingPointerTextBorderColor,
            onTextFillColorChange = viewModel::setFloatingPointerTextFillColor,
            onTextBorderStyleChange = viewModel::setFloatingPointerTextBorderStyle,
            onTextBorderCornerChange = viewModel::setFloatingPointerTextBorderCorner,
            onTextBorderFlowChange = viewModel::setFloatingPointerTextBorderFlow,
            onTextBorderFlowSpeedChange = viewModel::setFloatingPointerTextBorderFlowSpeed,
            onTextIconTextChange = viewModel::setFloatingPointerTextIconText,
            onTextIconBackgroundEnabledChange = viewModel::setFloatingPointerTextIconBackgroundEnabled,
            onHoverBorderColorChange = viewModel::setFloatingPointerHoverBorderColor,
            onHoverFillColorChange = viewModel::setFloatingPointerHoverFillColor,
            onHoverBorderStyleChange = viewModel::setFloatingPointerHoverBorderStyle,
            onHoverBorderCornerChange = viewModel::setFloatingPointerHoverBorderCorner,
            onHoverBorderFlowChange = viewModel::setFloatingPointerHoverBorderFlow,
            onHoverBorderFlowSpeedChange = viewModel::setFloatingPointerHoverBorderFlowSpeed,
            onCaptureBorderColorChange = viewModel::setFloatingPointerCaptureBorderColor,
            onCaptureFillColorChange = viewModel::setFloatingPointerCaptureFillColor,
            onCaptureBorderStyleChange = viewModel::setFloatingPointerCaptureBorderStyle,
            onCaptureBorderCornerChange = viewModel::setFloatingPointerCaptureBorderCorner,
            onCaptureBorderFlowChange = viewModel::setFloatingPointerCaptureBorderFlow,
            onCaptureBorderFlowSpeedChange = viewModel::setFloatingPointerCaptureBorderFlowSpeed,
        )
    }

    // 从取词页或悬浮球页均可进入，返回键回到各自的来源页。
    hiltEntry<AppNavKey.FloatBallPickHandfeel> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallPickHandfeelSettingsScreen(
            settings = settings,
            onPickCrossArmChange = viewModel::setFloatBallPickCrossArmDp,
            onPickOffsetChange = viewModel::setFloatBallPickOffsetDp,
            onPickBottomTransitionChange = viewModel::setFloatBallPickBottomTransitionFraction,
            onPointerSpeedChange = viewModel::setFloatBallPointerSpeedFraction,
            onPointerSpeedVerticalChange = viewModel::setFloatBallPointerSpeedVerticalFraction,
            onPickAccelZoneChange = viewModel::setFloatBallPickAccelZoneFraction,
            onPointerSlopChange = viewModel::setFloatBallPointerSlopDp,
            onHoverPauseDelayMsChange = viewModel::setFloatBallHoverPauseDelayMs,
            onRegionalCancelSlopDpChange = viewModel::setFloatBallRegionalCancelSlopDp,
            onBack = { ctx.backStack.removeLastOrNull() },
        )
    }

    hiltEntry<AppNavKey.FloatBallPickPanelLayoutBehavior> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallPickPanelLayoutBehaviorSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallPick) },
            onPickPanelStyleChange = viewModel::setFloatBallPickPanelStyle,
            onPickSourceChipStyleChange = viewModel::setFloatBallPickSourceChipStyle,
            onPickTabHeaderPlainChange = viewModel::setFloatBallPickTabHeaderPlain,
            onPickTextSourcePreferenceChange = viewModel::setFloatBallPickTextSourcePreference,
            onPickPanelPlacementChange = viewModel::setFloatBallPickPanelPlacement,
            onPickPanelCustomBottomInsetChange = viewModel::setFloatBallPickPanelCustomBottomInsetDp,
            onPickSearchGridDefaultStateChange = viewModel::setFloatBallPickSearchGridDefaultState,
            onPickTextModeDefaultChange = viewModel::setFloatBallPickTextModeDefault,
            onPickWordTapGranularityChange = viewModel::setFloatBallPickWordTapGranularity,
            onPickMergeLinksChange = viewModel::setFloatBallPickMergeLinks,
            onPickTextFirstPanelChange = viewModel::setFloatBallPickTextFirstPanel,
            onPickAutoSelectAllChange = viewModel::setFloatBallPickAutoSelectAll,
            onPickCopyDismissPanelChange = viewModel::setFloatBallPickCopyDismissPanel,
            onPickClearSelectionOnCopyChange = viewModel::setFloatBallPickClearSelectionOnCopy,
            onPickBarcodeFirstChange = viewModel::setFloatBallPickBarcodeFirst,
            onPickCopyButtonPositionChange = viewModel::setFloatBallPickCopyButtonPosition,
            onPickImageToolbarPositionChange = viewModel::setFloatBallPickImageToolbarPosition,
            onPickIconBarEnabledChange = viewModel::setFloatBallPickIconBarEnabled,
            onPickBarTextOrderChange = viewModel::setFloatBallPickTextBarOrder,
            onPickBarTextHiddenChange = viewModel::setFloatBallPickTextBarHidden,
            onPickBarImageOrderChange = viewModel::setFloatBallPickImageBarOrder,
            onPickBarImageHiddenChange = viewModel::setFloatBallPickImageBarHidden,
            onResetPickBarButtons = viewModel::resetFloatBallPickBarButtons,
            onPickTextSizeChange = viewModel::setFloatBallPickTextSizeSp,
            onPickHapticEnabledChange = viewModel::setFloatBallPickHapticEnabled,
            onPickPanelEnterAnimationMsChange = viewModel::setFloatBallPickPanelEnterAnimationMs,
            onPickPanelExitAnimationMsChange = viewModel::setFloatBallPickPanelExitAnimationMs,
        )
    }

    hiltEntry<AppNavKey.ShareImageOcrHistory> {
        val viewModel: ShareImageOcrHistoryViewModel = hiltViewModel()
        ShareImageOcrHistoryScreen(
            repository = viewModel.historyRepository,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallPick) },
            onClear = viewModel::clearHistory,
        )
    }

    hiltEntry<AppNavKey.FloatBallTranslation> {
        val viewModel: TranslateSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        FloatBallTranslationSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallPick) },
            onInstantTranslateChange = viewModel::setInstantTranslate,
            onEngineChange = viewModel::setTranslateEngine,
            onTargetLangChange = viewModel::setTranslateTargetLang,
            onOpenMlKitModels = { ctx.navigate(AppNavKey.TranslateModels) },
            onOpenCloudTranslateSettings = { ctx.navigate(AppNavKey.CloudTranslateSettings) },
            onOpenTranslateAppPicker = { ctx.navigate(AppNavKey.TranslateAppPicker) },
        )
    }

    hiltEntry<AppNavKey.TranslateAppPicker> {
        val viewModel: TranslateSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        TranslateAppPickScreen(
            selectedPackageName = overlaySettings.floatBallTranslateAppPackage,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallTranslation) },
            onSelect = { packageName ->
                viewModel.setTranslateAppPackage(packageName)
                ctx.navigateBackTo(AppNavKey.FloatBallTranslation)
            },
        )
    }

    hiltEntry<AppNavKey.CloudTranslateSettings> {
        val viewModel: CloudTranslateSettingsViewModel = hiltViewModel()
        val remoteModels by viewModel.remoteModels.collectAsStateWithLifecycle()
        val connectionTest by viewModel.connectionTest.collectAsStateWithLifecycle()
        CloudTranslateSettingsScreen(
            vlmConfigManager = viewModel.vlmConfigManager,
            remoteModelsState = remoteModels,
            connectionTestState = connectionTest,
            onLoadRemoteModels = viewModel::loadRemoteModels,
            onTestConnection = viewModel::testConnection,
            onApiCredentialsChanged = viewModel::onApiCredentialsChanged,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallTranslation) },
            onOpenModelPicker = { providerId ->
                ctx.navigate(AppNavKey.CloudTranslateModelPicker(providerId))
            },
        )
    }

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

    hiltEntry<AppNavKey.CloudTranslateModelPicker> { key ->
        val viewModel: CloudTranslateSettingsViewModel = hiltViewModel()
        val remoteModels by viewModel.remoteModels.collectAsStateWithLifecycle()
        val provider = VlmProvider.fromId(key.providerId)
        CloudTranslateModelPickerScreen(
            provider = provider,
            vlmConfigManager = viewModel.vlmConfigManager,
            remoteModelsState = remoteModels,
            onLoadRemoteModels = { viewModel.loadRemoteModels(provider, false) },
            onSelectModel = { modelId ->
                viewModel.vlmConfigManager.setTranslateModel(provider, modelId)
                ctx.navigateBackTo(AppNavKey.CloudTranslateSettings)
            },
            onBack = { ctx.navigateBackTo(AppNavKey.CloudTranslateSettings) },
        )
    }

    hiltEntry<AppNavKey.TranslateModels> {
        val viewModel: TranslateSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val installedLanguageCodes by viewModel.installedLanguageCodes.collectAsStateWithLifecycle()
        val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
        TranslateModelSettingsScreen(
            settings = settings,
            installedLanguageCodes = installedLanguageCodes,
            downloadState = downloadState,
            translateEngineInstalled = viewModel.translateEngineInstalled,
            translateEngineSizeBytes = viewModel.translateEngineSizeBytes,
            translateEngineVersionState = viewModel.translateEngineVersionState,
            onBack = { ctx.navigateBackTo(AppNavKey.FloatBallTranslation) },
            onDownloadLanguage = viewModel::downloadLanguage,
            onDeleteLanguage = viewModel::deleteLanguage,
            onDeleteTranslateEngine = viewModel::deleteTranslateEngine,
            onOpenEngineManagement = { ctx.navigate(AppNavKey.NativeEnginePacks) },
            onWifiOnlyChange = viewModel::setDownloadWifiOnly,
        )
    }

    hiltEntry<AppNavKey.OcrModels> {
        val viewModel: OcrModelSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val installedModelIds by viewModel.installedModelIds.collectAsStateWithLifecycle()
        val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
        OcrModelSettingsScreen(
            settings = settings,
            catalogModels = viewModel.catalogModels,
            installedModelIds = installedModelIds,
            downloadState = downloadState,
            ocrEngineInstalled = viewModel.ocrEngineInstalled,
            ocrEngineSizeBytes = viewModel.ocrEngineSizeBytes,
            ocrEngineVersionState = viewModel.ocrEngineVersionState,
            // OCR 模型页有多个入口（取词设置 / AI 服务 / 搜索），返回来源页而不是固定跳回取词。
            onBack = { ctx.navigateBack() },
            onSelectModel = viewModel::selectModel,
            onClearSelectedModel = viewModel::clearSelectedModel,
            onDownloadModel = viewModel::downloadModel,
            onDeleteModel = viewModel::deleteModel,
            onDeleteOcrEngine = viewModel::deleteOcrEngine,
            onOpenEngineManagement = { ctx.navigate(AppNavKey.NativeEnginePacks) },
            onWifiOnlyChange = viewModel::setDownloadWifiOnly,
            vlmConfigManager = viewModel.vlmConfigManager,
            onNavigateToVlmSettings = { providerId -> ctx.navigate(AppNavKey.VlmOcrSettings(providerId)) },
            onSelectProviderAndModel = viewModel::selectProviderAndModel,
        )
    }

    hiltEntry<AppNavKey.VlmOcrSettings> { key ->
        val viewModel: OcrModelSettingsViewModel = hiltViewModel()
        VlmOcrSettingsScreen(
            vlmConfigManager = viewModel.vlmConfigManager,
            providerId = key.providerId,
            onBack = { ctx.navigateBackTo(AppNavKey.OcrModels) },
            onUpdateVlmConfig = { apiKey, baseUrl, model, promptEnabled, promptDraft ->
                viewModel.updateVlmConfig(apiKey, baseUrl, model, promptEnabled, promptDraft)
            },
            onUpdateProviderConfig = { provider, apiKey, baseUrl, model, modelAuto, promptEnabled, promptDraft ->
                viewModel.updateProviderConfig(
                    provider,
                    apiKey,
                    baseUrl,
                    model,
                    modelAuto,
                    promptEnabled,
                    promptDraft,
                )
            },
            onNotifyWarning = viewModel::showWarning,
        )
    }
}

/**
 * 按 App 编辑球手势时：把**全量**设置 materialize 成「全局 + 该 App 覆盖」。
 *
 * 不能用手势切片：切片里 `floatBall` 是默认值，动作会显示成出厂表。
 */
@Composable
private fun rememberAppGestureSettings(packageName: String): AppSettings {
    val viewModel: ExtensionSettingsViewModel = hiltViewModel()
    val allSettings by viewModel.settings.collectAsStateWithLifecycle()
    return remember(allSettings, packageName) {
        allSettings.materializeFloatBallAppGestures(packageName)
    }
}

/** 悬浮球手势的动作选择页：全局与按 App 编辑共用，只把「当前动作 / 返回键 / 写入口」参数化。 */
@Composable
private fun FloatBallGestureActionPickRoute(
    ctx: MainNavContext,
    gestureTypeId: Int,
    appPackage: String?,
    current: GestureAction,
    returnKey: AppNavKey,
    onSelect: (GestureAction) -> Unit,
) {
    GestureActionPickerScreen(
        trigger = GestureTriggerType.SHORT_SINGLE_TAP,
        current = current,
        catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.OverlayTap),
        onDismiss = { ctx.navigateBackTo(returnKey) },
        onSelect = { action ->
            onSelect(action)
            ctx.navigateBackTo(returnKey)
        },
        onOpenMyShortcuts = {
            ctx.navigate(AppNavKey.FloatBallGestureMyShortcuts(gestureTypeId, appPackage))
        },
        onOpenPresetShortcuts = {
            ctx.navigate(AppNavKey.FloatBallGesturePresetShortcuts(gestureTypeId, appPackage))
        },
        onOpenPickApp = {
            ctx.navigate(AppNavKey.FloatBallGesturePickApp(gestureTypeId, appPackage))
        },
        onOpenExecuteShellCommand = { cmd ->
            ctx.navigate(AppNavKey.FloatBallGestureShellCommand(gestureTypeId, cmd, appPackage))
        },
        onOpenSimulateKeyEvent = { keyEvent ->
            ctx.navigate(
                AppNavKey.FloatBallGestureSimulateKeyEvent(
                    gestureTypeId,
                    keyEvent.keyCode,
                    keyEvent.keyName,
                    keyEvent.isLongPress,
                    appPackage,
                ),
            )
        },
    )
}

@Composable
private fun rememberAppPackageEntryLabel(packageName: String): String {
    val entry = rememberAppPackageEntries(listOf(packageName)).firstOrNull()
    return when (entry) {
        is AppPackageEntry.Installed -> entry.app.label
        is AppPackageEntry.Missing -> entry.packageName
        null -> packageName
    }
}

@androidx.compose.runtime.Composable
private fun ClearDraftOnEntryDestroy(
    activity: Activity,
    clear: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY && !activity.isChangingConfigurations) {
                clear()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
