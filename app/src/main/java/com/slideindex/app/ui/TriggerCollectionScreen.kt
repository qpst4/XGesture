package com.slideindex.app.ui

import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.TriggerCollectionEntry
import com.slideindex.app.gesture.TriggerHandle
import com.slideindex.app.gesture.isEffective
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.KeyboardTriggerBehavior
import com.slideindex.app.settings.actionFor
import com.slideindex.app.settings.allTriggerHandles
import com.slideindex.app.settings.forLandscapeEditing
import com.slideindex.app.settings.gestureConfigSide
import com.slideindex.app.settings.keyboardTriggerBehavior
import com.slideindex.app.settings.keyboardTriggerNarrowPercent
import com.slideindex.app.settings.triggerCollectionEntries
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingExpandableDropdownRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.SwitchNavigationTrailingContent
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.trigger.TriggerSettingsLandscapeSession
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class PendingSideRemove(val side: PanelSide, val handleId: String)

private data class OverviewHitTarget(
    val side: PanelSide,
    val handleId: String,
    val bounds: Rect,
)

/**
 * 触钮集合页。
 *
 * [profileScope] 为 null = 全局；非 null = 「按应用分档」里某个档的同构整页。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TriggerCollectionScreen(
    settings: AppSettings,
    serviceEnabled: Boolean,
    profileScope: GestureProfileScopeUi? = null,
    initialManualLandscapeOverride: Boolean? = null,
    onEnsureLandscapeInitialized: () -> Unit = {},
    onCopyPortraitToLandscape: () -> Unit = {},
    onBack: () -> Unit,
    onOpenLeftTrigger: (handleId: String) -> Unit,
    onOpenRightTrigger: (handleId: String) -> Unit,
    onOpenBottomTrigger: (handleId: String) -> Unit,
    onOpenTopTrigger: (handleId: String) -> Unit,
    onAddTriggerPair: () -> Unit,
    onAddBottomTrigger: () -> Unit,
    onAddTopTrigger: () -> Unit,
    onRemoveTriggerHandle: (PanelSide, String) -> Unit,
    onTriggerHandleEnabledChange: (PanelSide, String, Boolean) -> Unit,
    onLayoutPreviewEnabledChange: (Boolean) -> Unit,
    layoutPreviewVisible: Boolean,
    /** 档内键盘触发行为（按当前展示的竖/横屏分别写该档快照）。 */
    onProfileKeyboardTriggerBehaviorChange: (Boolean, KeyboardTriggerBehavior) -> Unit = { _, _ -> },
    onProfileKeyboardTriggerNarrowPercentChange: (Boolean, Int) -> Unit = { _, _ -> },
) {
    val configuration = LocalConfiguration.current
    val systemLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val activity = LocalActivity.current
    var manualLandscapeDisplay by remember {
        mutableStateOf(
            TriggerSettingsLandscapeSession.manualLandscapeDisplay ?: initialManualLandscapeOverride,
        )
    }
    LaunchedEffect(initialManualLandscapeOverride) {
        if (initialManualLandscapeOverride != null && manualLandscapeDisplay == null) {
            manualLandscapeDisplay = initialManualLandscapeOverride
            TriggerSettingsLandscapeSession.manualLandscapeDisplay = initialManualLandscapeOverride
        }
    }
    val landscapeMode = manualLandscapeDisplay ?: systemLandscape

    DisposableEffect(landscapeMode) {
        TriggerSettingsLandscapeSession.manualLandscapeDisplay = manualLandscapeDisplay
        TriggerSettingsLandscapeSession.updateActive(landscapeMode, activity)
        onDispose { }
    }
    LaunchedEffect(landscapeMode) {
        if (landscapeMode) {
            onEnsureLandscapeInitialized()
        }
    }

    val openLeftTrigger: (String) -> Unit = { handleId ->
        TriggerSettingsLandscapeSession.active = landscapeMode
        onOpenLeftTrigger(handleId)
    }
    val openRightTrigger: (String) -> Unit = { handleId ->
        TriggerSettingsLandscapeSession.active = landscapeMode
        onOpenRightTrigger(handleId)
    }
    val openBottomTrigger: (String) -> Unit = { handleId ->
        TriggerSettingsLandscapeSession.active = landscapeMode
        onOpenBottomTrigger(handleId)
    }
    val openTopTrigger: (String) -> Unit = { handleId ->
        TriggerSettingsLandscapeSession.active = landscapeMode
        onOpenTopTrigger(handleId)
    }

    val displaySettings = if (landscapeMode) settings.forLandscapeEditing() else settings
    var pendingRemove by remember { mutableStateOf<PendingSideRemove?>(null) }
    var showRestoreProfileConfirm by remember { mutableStateOf(false) }
    var showCopyPortraitConfirm by remember { mutableStateOf(false) }
    val entries = displaySettings.triggerCollectionEntries()
    val bottomHandles = displaySettings.allTriggerHandles(PanelSide.BOTTOM)
    val topHandles = displaySettings.allTriggerHandles(PanelSide.TOP)
    val colorIndices = remember(displaySettings) { triggerHandleColorIndices(displaySettings) }
    val hasIncompletePair = entries.any { (it.left == null) xor (it.right == null) }

    // 档内页保留独立副本提示；全局页保持清爽直接展示总览卡。
    val pageHint = profileScope?.let {
        stringResource(R.string.gesture_app_profiles_not_following_global)
    }

    val screenTitle = profileScope?.let {
        stringResource(R.string.gesture_app_profiles_detail_title, it.profileName)
    } ?: stringResource(
        if (landscapeMode) R.string.trigger_collection_landscape_title else R.string.trigger_collection_title,
    )

    // ⚠️ DSL 里的 `settingsLazySmallTitle` 不是 @Composable，文案要在组合期先取好。
    val profileBoundAppsTitle = stringResource(R.string.gesture_app_profiles_configured)
    val profileKeyboardEntries = KeyboardTriggerBehavior.selectable
    val profileKeyboardLabels = profileKeyboardEntries.map { keyboardTriggerBehaviorLabel(it) }
    val profileKeyboardBehavior = displaySettings.keyboardTriggerBehavior(landscapeMode)
    val profileKeyboardBehaviorLabel = keyboardTriggerBehaviorLabel(profileKeyboardBehavior)
    val profileKeyboardNarrowPercent = displaySettings.keyboardTriggerNarrowPercent(landscapeMode)
    val profileKeyboardTitle = stringResource(R.string.keyboard_trigger_behavior_title)
    val profileKeyboardNarrowTitle = stringResource(R.string.keyboard_trigger_narrow_percent_title)

    val sideSectionTitle = stringResource(R.string.trigger_collection_side)
    val bottomSectionTitle = stringResource(R.string.trigger_collection_bottom)
    val topSectionTitle = stringResource(R.string.trigger_collection_top)

    if (layoutPreviewVisible) TriggerLayoutPreview(displaySettings)
    SettingsLazyScreenScaffold(
        title = screenTitle,
        pageHint = pageHint,
        onBack = onBack,
        actions = {
            if (landscapeMode) {
                MiuixTopBarIconButton(onClick = { showCopyPortraitConfirm = true }) {
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.Copy.at(430f),
                        contentDescription = stringResource(R.string.trigger_copy_portrait),
                    )
                }
            }
            MiuixTopBarIconButton(
                onClick = {
                    val nextLandscape = !(manualLandscapeDisplay ?: systemLandscape)
                    manualLandscapeDisplay = nextLandscape
                    TriggerSettingsLandscapeSession.setDisplayLandscape(nextLandscape, activity)
                },
            ) {
                Icon(
                    Icons.Default.ScreenRotation,
                    contentDescription = stringResource(
                        if (landscapeMode) {
                            R.string.trigger_collection_back_portrait
                        } else {
                            R.string.trigger_collection_open_landscape
                        },
                    ),
                )
            }
        },
    ) {
        if (profileScope != null) {
            settingsLazySmallTitle(
                key = "profile-bound-apps-section",
                title = profileBoundAppsTitle,
            )
            when {
                profileScope.boundAppEntries.isEmpty() -> {
                    managedAppListEmpty(key = "profile-bound-apps-empty") {
                        stringResource(R.string.gesture_app_profiles_empty)
                    }
                }
                else -> {
                    managedAppPackageRows(
                        keyPrefix = "profile-bound-apps",
                        entries = profileScope.boundAppEntries,
                        actionIcon = materialSymbol("Close"),
                        actionDescription = { stringResource(R.string.gesture_app_profiles_remove) },
                        missingIcon = Icons.Default.Block,
                        onAction = { entry -> profileScope.onUnbindApp(entry.packageName) },
                    )
                }
            }
            if (profileScope.boundAppEntries.isNotEmpty()) {
                LazySettingsItem(key = "profile-bound-apps-gap") {
                    Spacer(Modifier.height(12.dp))
                }
            }
            managedAppListAddRow(
                key = "profile-bound-apps-add",
                title = { stringResource(R.string.gesture_app_profiles_add) },
                onClick = profileScope.onOpenBindApp,
            )
            groupedCardItems(
                keyPrefix = "profile-restore-from-global",
                items = listOf(
                    settingsCardScopeItem("profile-restore-from-global-row") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Restore", contentDescription = label) },
                            title = stringResource(R.string.gesture_app_profiles_restore_from_global),
                            subtitle = stringResource(
                                R.string.gesture_app_profiles_restore_from_global_desc,
                            ),
                            onClick = { showRestoreProfileConfirm = true },
                        )
                    },
                ),
            )
            settingsLazySmallTitle(
                key = "profile-keyboard-trigger-section",
                title = profileKeyboardTitle,
            )
            groupedCardItems(
                keyPrefix = "profile-keyboard-trigger",
                items = listOf(
                    settingsCardScopeItem("profile-keyboard-trigger-row") {
                        SettingExpandableDropdownRow(
                            title = profileKeyboardTitle,
                            subtitle = profileKeyboardBehaviorLabel,
                            items = profileKeyboardLabels,
                            selectedIndex = profileKeyboardEntries.indexOf(profileKeyboardBehavior).coerceAtLeast(0),
                            expanded = profileKeyboardBehavior == KeyboardTriggerBehavior.NARROW,
                            enabled = true,
                            onSelectedIndexChange = { index ->
                                onProfileKeyboardTriggerBehaviorChange(
                                    landscapeMode,
                                    profileKeyboardEntries[index],
                                )
                            },
                        ) {
                            SettingsSliderRow(
                                title = profileKeyboardNarrowTitle,
                                value = profileKeyboardNarrowPercent.toFloat(),
                                valueRange = 1f..99f,
                                enabled = true,
                                label = "$profileKeyboardNarrowPercent%",
                                formatLabel = { "${it.roundToInt()}%" },
                                onValueChange = { value ->
                                    onProfileKeyboardTriggerNarrowPercentChange(
                                        landscapeMode,
                                        value.roundToInt(),
                                    )
                                },
                            )
                        }
                    },
                ),
            )
            LazySettingsItem(key = "profile-after-keyboard-gap") {
                Spacer(Modifier.height(12.dp))
            }
        }

        // ── 总览示意图卡（含位置预览开关，点击边缘色条直达编辑） ──
        LazySettingsItem(key = "trigger-overview-card") {
            TriggerCollectionOverviewCard(
                entries = entries,
                bottomHandles = bottomHandles,
                topHandles = topHandles,
                colorIndices = colorIndices,
                landscape = landscapeMode,
                previewEnabled = settings.triggerLayoutPreviewEnabled,
                onPreviewEnabledChange = onLayoutPreviewEnabledChange,
                onSelectHandle = { side, handleId ->
                    when (side) {
                        PanelSide.LEFT -> openLeftTrigger(handleId)
                        PanelSide.RIGHT -> openRightTrigger(handleId)
                        PanelSide.BOTTOM -> openBottomTrigger(handleId)
                        PanelSide.TOP -> openTopTrigger(handleId)
                    }
                },
            )
        }

        // ── 侧边触钮组 ──
        item(key = "trigger-side-title") {
            Spacer(Modifier.height(12.dp))
            SmallTitle(text = sideSectionTitle)
        }
        val sideItems = buildList {
            entries.forEachIndexed { entryIndex, entry ->
                val dotColor = triggerPairColor(
                    triggerColorIndexOf(colorIndices, PanelSide.LEFT, entry.handleId, entryIndex),
                )
                val pairIndex = if (entries.size > 1) entryIndex + 1 else null
                entry.left?.let { left ->
                    add(
                        settingsCardScopeItem("side-left-${entry.handleId}") {
                            val summary = if (left.passthrough) {
                                stringResource(R.string.trigger_passthrough_title)
                            } else {
                                triggerHandleActionSummary(
                                    displaySettings,
                                    displaySettings.gestureConfigSide(PanelSide.LEFT, entry.handleId),
                                    entry.handleId,
                                )
                            }
                            TriggerHandleRow(
                                indicatorColor = dotColor,
                                title = formatSideHandleTitle(
                                    stringResource(R.string.trigger_side_left_item),
                                    pairIndex,
                                ),
                                summary = summary,
                                handleEnabled = left.enabled,
                                enabled = serviceEnabled,
                                overrideBadge = profileOverrideBadge(
                                    scope = profileScope,
                                    side = PanelSide.LEFT,
                                    handleId = entry.handleId,
                                    landscape = landscapeMode,
                                ),
                                onClick = { openLeftTrigger(entry.handleId) },
                                onLongClick = if (serviceEnabled) {
                                    { pendingRemove = PendingSideRemove(PanelSide.LEFT, entry.handleId) }
                                } else {
                                    null
                                },
                                onHandleEnabledChange = {
                                    onTriggerHandleEnabledChange(PanelSide.LEFT, entry.handleId, it)
                                },
                            )
                        },
                    )
                }
                entry.right?.let { right ->
                    add(
                        settingsCardScopeItem("side-right-${entry.handleId}") {
                            val isMirroredFromLeft = right.alignOppositeGestures && entry.left != null
                            val summary = when {
                                right.passthrough -> stringResource(R.string.trigger_passthrough_title)
                                isMirroredFromLeft -> stringResource(R.string.trigger_summary_mirrored_from_left)
                                else -> triggerHandleActionSummary(
                                    displaySettings,
                                    displaySettings.gestureConfigSide(PanelSide.RIGHT, entry.handleId),
                                    entry.handleId,
                                )
                            }
                            TriggerHandleRow(
                                indicatorColor = dotColor,
                                title = formatSideHandleTitle(
                                    stringResource(R.string.trigger_side_right_item),
                                    pairIndex,
                                ),
                                summary = summary,
                                handleEnabled = right.enabled,
                                enabled = serviceEnabled,
                                overrideBadge = profileOverrideBadge(
                                    scope = profileScope,
                                    side = PanelSide.RIGHT,
                                    handleId = entry.handleId,
                                    landscape = landscapeMode,
                                ),
                                onClick = { openRightTrigger(entry.handleId) },
                                onLongClick = if (serviceEnabled) {
                                    { pendingRemove = PendingSideRemove(PanelSide.RIGHT, entry.handleId) }
                                } else {
                                    null
                                },
                                onHandleEnabledChange = {
                                    onTriggerHandleEnabledChange(PanelSide.RIGHT, entry.handleId, it)
                                },
                            )
                        },
                    )
                }
            }
            add(
                settingsCardScopeItem("side-add-action") {
                    TriggerAddActionRow(
                        label = stringResource(
                            if (hasIncompletePair) {
                                R.string.trigger_handles_restore_opposite
                            } else {
                                R.string.trigger_handles_add
                            },
                        ),
                        enabled = serviceEnabled,
                        onClick = onAddTriggerPair,
                    )
                },
            )
        }
        groupedCardItems(
            keyPrefix = "trigger-side-group",
            items = sideItems,
        )

        // ── 底部触钮组 ──
        item(key = "trigger-bottom-title") {
            Spacer(Modifier.height(12.dp))
            SmallTitle(text = bottomSectionTitle)
        }
        val bottomItems = buildList {
            bottomHandles.forEachIndexed { index, handle ->
                add(
                    settingsCardScopeItem("bottom-${handle.id}") {
                        val summary = if (handle.passthrough) {
                            stringResource(R.string.trigger_passthrough_title)
                        } else {
                            triggerHandleActionSummary(displaySettings, PanelSide.BOTTOM, handle.id)
                        }
                        TriggerHandleRow(
                            indicatorColor = triggerPairColor(
                                triggerColorIndexOf(colorIndices, PanelSide.BOTTOM, handle.id, index),
                            ),
                            title = triggerCollectionHandleTitle(
                                PanelSide.BOTTOM,
                                handle.id,
                                index,
                                bottomHandles.size,
                            ),
                            summary = summary,
                            handleEnabled = handle.enabled,
                            enabled = serviceEnabled,
                            overrideBadge = profileOverrideBadge(
                                scope = profileScope,
                                side = PanelSide.BOTTOM,
                                handleId = handle.id,
                                landscape = landscapeMode,
                            ),
                            onClick = { openBottomTrigger(handle.id) },
                            onLongClick = if (serviceEnabled) {
                                { pendingRemove = PendingSideRemove(PanelSide.BOTTOM, handle.id) }
                            } else {
                                null
                            },
                            onHandleEnabledChange = {
                                onTriggerHandleEnabledChange(PanelSide.BOTTOM, handle.id, it)
                            },
                        )
                    },
                )
            }
            add(
                settingsCardScopeItem("bottom-add-action") {
                    TriggerAddActionRow(
                        label = stringResource(R.string.trigger_collection_add_bottom),
                        enabled = serviceEnabled && bottomHandles.size < 10,
                        onClick = onAddBottomTrigger,
                    )
                },
            )
        }
        groupedCardItems(
            keyPrefix = "trigger-bottom-group",
            items = bottomItems,
        )

        // ── 顶部触钮组 ──
        item(key = "trigger-top-title") {
            Spacer(Modifier.height(12.dp))
            SmallTitle(text = topSectionTitle)
        }
        val topItems = buildList {
            topHandles.forEachIndexed { index, handle ->
                add(
                    settingsCardScopeItem("top-${handle.id}") {
                        val summary = if (handle.passthrough) {
                            stringResource(R.string.trigger_passthrough_title)
                        } else {
                            triggerHandleActionSummary(displaySettings, PanelSide.TOP, handle.id)
                        }
                        TriggerHandleRow(
                            indicatorColor = triggerPairColor(
                                triggerColorIndexOf(colorIndices, PanelSide.TOP, handle.id, index),
                            ),
                            title = triggerCollectionHandleTitle(
                                PanelSide.TOP,
                                handle.id,
                                index,
                                topHandles.size,
                            ),
                            summary = summary,
                            handleEnabled = handle.enabled,
                            enabled = serviceEnabled,
                            overrideBadge = profileOverrideBadge(
                                scope = profileScope,
                                side = PanelSide.TOP,
                                handleId = handle.id,
                                landscape = landscapeMode,
                            ),
                            onClick = { openTopTrigger(handle.id) },
                            onLongClick = if (serviceEnabled && handle.id != TriggerHandle.DEFAULT_ID) {
                                { pendingRemove = PendingSideRemove(PanelSide.TOP, handle.id) }
                            } else {
                                null
                            },
                            onHandleEnabledChange = {
                                onTriggerHandleEnabledChange(PanelSide.TOP, handle.id, it)
                            },
                        )
                    },
                )
            }
            add(
                settingsCardScopeItem("top-add-action") {
                    TriggerAddActionRow(
                        label = stringResource(R.string.trigger_collection_add_top),
                        enabled = serviceEnabled && topHandles.size < 10,
                        onClick = onAddTopTrigger,
                    )
                },
            )
        }
        groupedCardItems(
            keyPrefix = "trigger-top-group",
            items = topItems,
        )

        item(key = "trigger-collection-bottom-spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }

    val removeTarget = pendingRemove
    val sideLabel = removeTarget?.let { pending ->
        when (pending.side) {
            PanelSide.LEFT -> stringResource(R.string.trigger_side_left_item)
            PanelSide.RIGHT -> stringResource(R.string.trigger_side_right_item)
            PanelSide.BOTTOM -> stringResource(R.string.trigger_collection_bottom)
            PanelSide.TOP -> stringResource(R.string.trigger_collection_top)
        }
    }
    MiuixConfirmDialog(
        show = removeTarget != null,
        onDismissRequest = { pendingRemove = null },
        title = sideLabel?.let {
            stringResource(R.string.trigger_remove_side_confirm_title, it)
        }.orEmpty(),
        message = stringResource(R.string.trigger_remove_side_confirm_message),
        onConfirm = {
            removeTarget?.let { pending ->
                onRemoveTriggerHandle(pending.side, pending.handleId)
                pendingRemove = null
            }
        },
    )

    MiuixConfirmDialog(
        show = showCopyPortraitConfirm,
        onDismissRequest = { showCopyPortraitConfirm = false },
        title = stringResource(R.string.trigger_copy_portrait_confirm_title),
        message = stringResource(R.string.trigger_copy_portrait_confirm_message),
        onConfirm = {
            onCopyPortraitToLandscape()
            showCopyPortraitConfirm = false
        },
    )

    MiuixConfirmDialog(
        show = showRestoreProfileConfirm,
        onDismissRequest = { showRestoreProfileConfirm = false },
        title = stringResource(R.string.gesture_app_profiles_restore_confirm_title),
        message = stringResource(R.string.gesture_app_profiles_restore_confirm_message),
        onConfirm = { profileScope?.onRestoreFromGlobal() },
    )
}

@Composable
private fun TriggerCollectionOverviewCard(
    entries: List<TriggerCollectionEntry>,
    bottomHandles: List<TriggerHandle>,
    topHandles: List<TriggerHandle>,
    colorIndices: Map<String, Int>,
    landscape: Boolean,
    previewEnabled: Boolean,
    onPreviewEnabledChange: (Boolean) -> Unit,
    onSelectHandle: (PanelSide, String) -> Unit,
) {
    val outlineColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.45f)
    val screenTopColor = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    val screenBottomColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.92f)
    val disabledColor = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val hitTargets = remember { mutableListOf<OverviewHitTarget>() }
    val badgeTextPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD,
            )
        }
    }

    CardSegment(
        isFirst = true,
        isLast = true,
        outerHorizontalPadding = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.trigger_collection_overview_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.trigger_layout_preview_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = labelColor,
                    )
                    Switch(
                        checked = previewEnabled,
                        onCheckedChange = onPreviewEnabledChange,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val canvasWidth = if (landscape) 276.dp else 164.dp
            val canvasHeight = if (landscape) 152.dp else 264.dp
            Canvas(
                modifier = Modifier
                    .width(canvasWidth)
                    .height(canvasHeight)
                    .pointerInput(entries, bottomHandles, topHandles, landscape, colorIndices) {
                        detectTapGestures { offset ->
                            val hit = hitTargets.lastOrNull { it.bounds.contains(offset) }
                            if (hit != null) {
                                onSelectHandle(hit.side, hit.handleId)
                            }
                        }
                    },
            ) {
                hitTargets.clear()
                val padX = 8.dp.toPx()
                val padY = 6.dp.toPx()
                val phoneLeft = padX
                val phoneTop = padY
                val phoneW = (size.width - padX * 2).coerceAtLeast(1f)
                val phoneH = (size.height - padY * 2).coerceAtLeast(1f)
                val cornerPx = 22.dp.toPx()
                val corner = CornerRadius(cornerPx, cornerPx)
                val phonePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = phoneLeft,
                            top = phoneTop,
                            right = phoneLeft + phoneW,
                            bottom = phoneTop + phoneH,
                            cornerRadius = corner,
                        ),
                    )
                }

                // 屏幕渐变底色
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(screenTopColor, screenBottomColor),
                        startY = phoneTop,
                        endY = phoneTop + phoneH,
                    ),
                    topLeft = Offset(phoneLeft, phoneTop),
                    size = Size(phoneW, phoneH),
                    cornerRadius = corner,
                )

                val bandThickness = 14.dp.toPx()
                val hitPad = 10.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                val minBarLen = 20.dp.toPx()
                val strokeWidth = 1.5.dp.toPx()
                val badgeRadius = 6.5.dp.toPx()
                badgeTextPaint.textSize = 8.5.dp.toPx()

                // 所有触钮色带均裁剪在手机圆角内部，既准确反映 0..1 长度又绝不戳出圆角。
                clipPath(phonePath) {
                    // 极简顶部摄像头/灵动岛 & 底部导航条装饰
                    if (landscape) {
                        drawRoundRect(
                            color = outlineColor.copy(alpha = 0.25f),
                            topLeft = Offset(phoneLeft + 10.dp.toPx(), phoneTop + phoneH * 0.42f),
                            size = Size(4.dp.toPx(), phoneH * 0.16f),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    } else {
                        val islandW = 28.dp.toPx()
                        val islandH = 5.dp.toPx()
                        drawRoundRect(
                            color = outlineColor.copy(alpha = 0.25f),
                            topLeft = Offset(
                                phoneLeft + (phoneW - islandW) / 2f,
                                phoneTop + 10.dp.toPx(),
                            ),
                            size = Size(islandW, islandH),
                            cornerRadius = CornerRadius(islandH / 2f, islandH / 2f),
                        )
                    }
                    val pillW = phoneW * (if (landscape) 0.24f else 0.34f)
                    val pillH = 3.dp.toPx()
                    drawRoundRect(
                        color = outlineColor.copy(alpha = 0.35f),
                        topLeft = Offset(
                            phoneLeft + (phoneW - pillW) / 2f,
                            phoneTop + phoneH - 10.dp.toPx(),
                        ),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                    )

                    fun drawEdgeBand(
                        side: PanelSide,
                        handle: TriggerHandle,
                        colorIndex: Int,
                    ) {
                        val baseColor = triggerPairColor(colorIndex)
                        val color = if (handle.enabled) baseColor else disabledColor
                        val fillAlpha = if (handle.enabled) {
                            if (handle.passthrough) 0.12f else 0.28f
                        } else {
                            0.14f
                        }
                        val startFrac = handle.topFraction.coerceIn(0f, 1f)
                        val endFrac = handle.bottomFraction.coerceIn(startFrac, 1f)
                        val rect: Rect
                        when (side) {
                            PanelSide.LEFT, PanelSide.RIGHT -> {
                                val top = phoneTop + phoneH * startFrac
                                val h = (phoneH * (endFrac - startFrac))
                                    .coerceAtLeast(minBarLen)
                                    .coerceAtMost(phoneH)
                                val clampedTop = top.coerceAtMost(phoneTop + phoneH - h)
                                val left = if (side == PanelSide.LEFT) {
                                    phoneLeft
                                } else {
                                    phoneLeft + phoneW - bandThickness
                                }
                                rect = Rect(left, clampedTop, left + bandThickness, clampedTop + h)
                            }
                            PanelSide.TOP, PanelSide.BOTTOM -> {
                                val left = phoneLeft + phoneW * startFrac
                                val w = (phoneW * (endFrac - startFrac))
                                    .coerceAtLeast(minBarLen)
                                    .coerceAtMost(phoneW)
                                val clampedLeft = left.coerceAtMost(phoneLeft + phoneW - w)
                                val top = if (side == PanelSide.TOP) {
                                    phoneTop
                                } else {
                                    phoneTop + phoneH - bandThickness
                                }
                                rect = Rect(clampedLeft, top, clampedLeft + w, top + bandThickness)
                            }
                        }

                        drawRect(
                            color = color.copy(alpha = fillAlpha),
                            topLeft = rect.topLeft,
                            size = rect.size,
                        )
                        drawRect(
                            color = color,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            style = Stroke(
                                width = strokeWidth,
                                pathEffect = if (handle.passthrough) dash else null,
                            ),
                        )

                        if (handle.enabled) {
                            val cx = rect.center.x
                            val cy = rect.center.y
                            drawCircle(
                                color = baseColor,
                                radius = badgeRadius,
                                center = Offset(cx, cy),
                            )
                            badgeTextPaint.color = android.graphics.Color.WHITE
                            val fm = badgeTextPaint.fontMetrics
                            val baseline = cy - (fm.ascent + fm.descent) / 2f
                            drawContext.canvas.nativeCanvas.drawText(
                                (colorIndex + 1).toString(),
                                cx,
                                baseline,
                                badgeTextPaint,
                            )
                        }

                        hitTargets.add(
                            OverviewHitTarget(
                                side = side,
                                handleId = handle.id,
                                bounds = Rect(
                                    left = rect.left - hitPad,
                                    top = rect.top - hitPad,
                                    right = rect.right + hitPad,
                                    bottom = rect.bottom + hitPad,
                                ),
                            ),
                        )
                    }

                    entries.forEachIndexed { index, entry ->
                        val sideColorIdx = triggerColorIndexOf(colorIndices, PanelSide.LEFT, entry.handleId, index)
                        entry.left?.let { drawEdgeBand(PanelSide.LEFT, it, sideColorIdx) }
                        entry.right?.let { drawEdgeBand(PanelSide.RIGHT, it, sideColorIdx) }
                    }
                    bottomHandles.forEachIndexed { index, handle ->
                        val bottomColorIdx = triggerColorIndexOf(colorIndices, PanelSide.BOTTOM, handle.id, index)
                        drawEdgeBand(PanelSide.BOTTOM, handle, bottomColorIdx)
                    }
                    topHandles.forEachIndexed { index, handle ->
                        val topColorIdx = triggerColorIndexOf(colorIndices, PanelSide.TOP, handle.id, index)
                        drawEdgeBand(PanelSide.TOP, handle, topColorIdx)
                    }
                }

                // 最外层手机圆角边框压在色带上方，收口利落。
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(phoneLeft, phoneTop),
                    size = Size(phoneW, phoneH),
                    cornerRadius = corner,
                    style = Stroke(width = 1.75.dp.toPx()),
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.trigger_collection_overview_hint),
                style = MaterialTheme.typography.bodySmall,
                color = labelColor,
            )
        }
    }
}

/**
 * 档内每个触钮组行尾的「已覆盖 / 跟随全局」只读徽标。
 */
@Composable
private fun profileOverrideBadge(
    scope: GestureProfileScopeUi?,
    side: PanelSide,
    handleId: String,
    landscape: Boolean,
): (@Composable () -> Unit)? {
    if (scope == null) return null
    return { TriggerProfileOverrideBadge(scope, side, handleId, landscape) }
}

@Composable
private fun TriggerProfileOverrideBadge(
    scope: GestureProfileScopeUi,
    side: PanelSide,
    handleId: String,
    landscape: Boolean,
) {
    val overridden = scope.groupOverridden(side, handleId, landscape)
    Text(
        text = stringResource(
            if (overridden) {
                R.string.gesture_app_profiles_slot_overridden
            } else {
                R.string.gesture_app_profiles_slot_follow_global
            },
        ),
        style = MaterialTheme.typography.labelMedium,
        color = if (overridden) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun TriggerHandleRow(
    indicatorColor: Color,
    title: String,
    summary: String,
    handleEnabled: Boolean,
    enabled: Boolean,
    overrideBadge: (@Composable () -> Unit)?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onHandleEnabledChange: (Boolean) -> Unit,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(
            if (onLongClick != null) {
                Modifier.combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
            } else {
                Modifier
            },
        )
    BasicComponent(
        modifier = rowModifier,
        insideMargin = BasicComponentDefaults.InsideMargin,
        title = title,
        summary = summary,
        enabled = enabled,
        onClick = if (onLongClick == null) onClick else null,
        startAction = {
            val dotColor = if (handleEnabled) {
                indicatorColor
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        },
        endActions = {
            overrideBadge?.invoke()
            SwitchNavigationTrailingContent(
                checked = handleEnabled,
                enabled = enabled,
                onCheckedChange = onHandleEnabledChange,
            )
        },
    )
}

@Composable
private fun TriggerAddActionRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

@Composable
private fun formatSideHandleTitle(
    base: String,
    pairIndex: Int?,
): String {
    return if (pairIndex == null) {
        base
    } else {
        "$base · ${stringResource(R.string.trigger_pair_index, pairIndex)}"
    }
}

@Composable
private fun triggerCollectionHandleTitle(
    side: PanelSide,
    handleId: String,
    index: Int,
    count: Int,
): String {
    val base = when (side) {
        PanelSide.BOTTOM -> stringResource(R.string.trigger_bottom_default_title)
        PanelSide.TOP -> stringResource(R.string.trigger_top_default_title)
        else -> handleId
    }
    return if (count <= 1) base else "$base · ${stringResource(R.string.trigger_pair_index, index + 1)}"
}

@Composable
private fun triggerHandleActionSummary(
    settings: AppSettings,
    side: PanelSide,
    handleId: String,
): String {
    val labels = buildList {
        GestureTriggerType.shortDistanceEntries().forEach { trigger ->
            val action = settings.actionFor(side, trigger, handleId)
            if (action.isEffective()) add(gestureActionLabel(action))
        }
        GestureTriggerType.compoundGestureEntries().forEach { trigger ->
            val action = settings.actionFor(side, trigger, handleId)
            if (action.isEffective()) add(gestureActionLabel(action))
        }
        GestureTriggerType.pressTapEntries().forEach { trigger ->
            val action = settings.actionFor(side, trigger, handleId)
            if (action.isEffective()) add(gestureActionLabel(action))
        }
        GestureTriggerType.longDistanceEntries().forEach { trigger ->
            val action = settings.actionFor(side, trigger, handleId)
            if (action.isEffective()) add(gestureActionLabel(action))
        }
    }.distinct()
    return when {
        labels.isEmpty() -> stringResource(R.string.trigger_collection_not_configured)
        labels.size <= 3 -> stringResource(
            R.string.trigger_summary_count_and_actions,
            labels.size,
            labels.joinToString(" · "),
        )
        else -> stringResource(
            R.string.trigger_summary_count_and_actions,
            labels.size,
            labels.take(3).joinToString(" · "),
        )
    }
}
