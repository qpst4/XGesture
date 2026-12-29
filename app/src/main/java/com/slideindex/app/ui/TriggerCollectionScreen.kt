package com.slideindex.app.ui

/**
 * Note: The full-width edge-zone overview layout and mini phone-edge row icons are
 * visually inspired by EdgeX (GPLv3). All Canvas drawing code here is an independent
 * Jetpack Compose implementation for this project.
 */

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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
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
            MiuixTopBarIconButton(
                onClick = { onLayoutPreviewEnabledChange(!settings.triggerLayoutPreviewEnabled) },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_eye_preview),
                    contentDescription = stringResource(R.string.trigger_layout_preview_title),
                    tint = if (settings.triggerLayoutPreviewEnabled) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    },
                )
            }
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

        // ── 总览示意图（含位置预览开关已移至顶栏右上角） ──
        LazySettingsItem(key = "trigger-overview-card") {
            TriggerCollectionOverviewCard(
                entries = entries,
                bottomHandles = bottomHandles,
                topHandles = topHandles,
                colorIndices = colorIndices,
                landscape = landscapeMode,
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
                val colorIndex = triggerColorIndexOf(colorIndices, PanelSide.LEFT, entry.handleId, entryIndex)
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
                                side = PanelSide.LEFT,
                                handle = left,
                                colorIndex = colorIndex,
                                title = stringResource(R.string.trigger_side_left_item),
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
                                side = PanelSide.RIGHT,
                                handle = right,
                                colorIndex = colorIndex,
                                title = stringResource(R.string.trigger_side_right_item),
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
                            side = PanelSide.BOTTOM,
                            handle = handle,
                            colorIndex = triggerColorIndexOf(colorIndices, PanelSide.BOTTOM, handle.id, index),
                            title = stringResource(R.string.trigger_bottom_default_title),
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
                            side = PanelSide.TOP,
                            handle = handle,
                            colorIndex = triggerColorIndexOf(colorIndices, PanelSide.TOP, handle.id, index),
                            title = stringResource(R.string.trigger_top_default_title),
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
    onSelectHandle: (PanelSide, String) -> Unit,
) {
    // 随深浅色主题自适应的现代通透手机屏（浅色陶瓷白灰渐变 / 深色柔和石墨渐变）。
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val screenTopColor = if (isDark) Color(0xFF262930) else Color(0xFFFFFFFF)
    val screenBottomColor = if (isDark) Color(0xFF1B1E24) else Color(0xFFEEF2F7)
    val screenHairline = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF1A2230).copy(alpha = 0.07f)
    val skeletonColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF1A2230).copy(alpha = 0.045f)
    val bezelStroke = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF1A2230).copy(alpha = 0.12f)
    val disabledColor = if (isDark) Color.White.copy(alpha = 0.28f) else Color(0xFF8A93A0).copy(alpha = 0.45f)
    val decorColor = if (isDark) Color.White.copy(alpha = 0.22f) else Color(0xFF1A2230).copy(alpha = 0.16f)
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val hitTargets = remember { mutableListOf<OverviewHitTarget>() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.trigger_collection_overview_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.trigger_collection_overview_hint),
                style = MaterialTheme.typography.bodySmall,
                color = labelColor,
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(14.dp))

        val phoneModifier = if (landscape) {
            Modifier
                .fillMaxWidth(0.94f)
                .aspectRatio(1.92f)
        } else {
            Modifier
                .fillMaxWidth(0.82f)
                .aspectRatio(0.56f)
        }

        Canvas(
            modifier = phoneModifier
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
            val phoneW = size.width
            val phoneH = size.height
            val cornerPx = 30.dp.toPx()
            val corner = CornerRadius(cornerPx, cornerPx)
            val phonePath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = phoneW,
                        bottom = phoneH,
                        cornerRadius = corner,
                    ),
                )
            }

            // 现代通透手机屏幕渐变底
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(screenTopColor, screenBottomColor),
                    startY = 0f,
                    endY = phoneH,
                ),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = corner,
            )

            val bandThickness = if (landscape) 18.dp.toPx() else 20.dp.toPx()
            val hitPad = 14.dp.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
            val minBarLen = 28.dp.toPx()
            val strokeWidth = 1.5.dp.toPx()

            // 所有触钮色带与细分隔线均裁剪在手机圆角内部，绝不戳出圆角。
            clipPath(phonePath) {
                // 内边缘导轨细线
                drawLine(
                    color = screenHairline,
                    start = Offset(bandThickness, 0f),
                    end = Offset(bandThickness, phoneH),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = screenHairline,
                    start = Offset(phoneW - bandThickness, 0f),
                    end = Offset(phoneW - bandThickness, phoneH),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = screenHairline,
                    start = Offset(0f, bandThickness),
                    end = Offset(phoneW, bandThickness),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = screenHairline,
                    start = Offset(0f, phoneH - bandThickness),
                    end = Offset(phoneW, phoneH - bandThickness),
                    strokeWidth = 1.dp.toPx(),
                )

                // 极淡桌面骨架剪影，让预览屏显得通透有生命感而不抢色带焦点
                if (!landscape) {
                    val contentLeft = bandThickness + 16.dp.toPx()
                    val contentW = (phoneW - contentLeft * 2).coerceAtLeast(1f)
                    val cardCorner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    // 顶部时间/天气条剪影
                    drawRoundRect(
                        color = skeletonColor,
                        topLeft = Offset(contentLeft, bandThickness + 28.dp.toPx()),
                        size = Size(contentW * 0.52f, 20.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                    drawRoundRect(
                        color = skeletonColor,
                        topLeft = Offset(contentLeft, bandThickness + 56.dp.toPx()),
                        size = Size(contentW * 0.34f, 10.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    )
                    // 卡片骨架
                    drawRoundRect(
                        color = skeletonColor,
                        topLeft = Offset(contentLeft, phoneH * 0.30f),
                        size = Size(contentW, phoneH * 0.16f),
                        cornerRadius = cardCorner,
                    )
                    drawRoundRect(
                        color = skeletonColor,
                        topLeft = Offset(contentLeft, phoneH * 0.50f),
                        size = Size(contentW, phoneH * 0.12f),
                        cornerRadius = cardCorner,
                    )
                    drawRoundRect(
                        color = skeletonColor,
                        topLeft = Offset(contentLeft, phoneH * 0.66f),
                        size = Size(contentW, phoneH * 0.12f),
                        cornerRadius = cardCorner,
                    )
                }

                // 极简听筒/摄像头条 + 底部指示条
                if (landscape) {
                    val slotW = 3.5.dp.toPx()
                    val slotH = 26.dp.toPx()
                    drawRoundRect(
                        color = decorColor,
                        topLeft = Offset(bandThickness / 2f - slotW / 2f, (phoneH - slotH) / 2f),
                        size = Size(slotW, slotH),
                        cornerRadius = CornerRadius(slotW / 2f, slotW / 2f),
                    )
                } else {
                    val slotW = 28.dp.toPx()
                    val slotH = 3.5.dp.toPx()
                    drawRoundRect(
                        color = decorColor,
                        topLeft = Offset((phoneW - slotW) / 2f, bandThickness / 2f - slotH / 2f),
                        size = Size(slotW, slotH),
                        cornerRadius = CornerRadius(slotH / 2f, slotH / 2f),
                    )
                    val homeW = phoneW * 0.30f
                    val homeH = 3.dp.toPx()
                    drawRoundRect(
                        color = decorColor,
                        topLeft = Offset((phoneW - homeW) / 2f, phoneH - bandThickness / 2f - homeH / 2f),
                        size = Size(homeW, homeH),
                        cornerRadius = CornerRadius(homeH / 2f, homeH / 2f),
                    )
                }

                fun drawEdgeBand(
                    side: PanelSide,
                    handle: TriggerHandle,
                    colorIndex: Int,
                ) {
                    val baseColor = triggerPairColor(colorIndex)
                    val color = if (handle.enabled) baseColor else disabledColor
                    val fillAlpha = if (handle.enabled) {
                        if (handle.passthrough) 0.10f else if (isDark) 0.28f else 0.19f
                    } else {
                        if (isDark) 0.10f else 0.12f
                    }
                    val startFrac = handle.topFraction.coerceIn(0f, 1f)
                    val endFrac = handle.bottomFraction.coerceIn(startFrac, 1f)
                    val rect: Rect
                    when (side) {
                        PanelSide.LEFT, PanelSide.RIGHT -> {
                            val top = phoneH * startFrac
                            val h = (phoneH * (endFrac - startFrac))
                                .coerceAtLeast(minBarLen)
                                .coerceAtMost(phoneH)
                            val clampedTop = top.coerceAtMost(phoneH - h)
                            val left = if (side == PanelSide.LEFT) 0f else phoneW - bandThickness
                            rect = Rect(left, clampedTop, left + bandThickness, clampedTop + h)
                        }
                        PanelSide.TOP, PanelSide.BOTTOM -> {
                            val left = phoneW * startFrac
                            val w = (phoneW * (endFrac - startFrac))
                                .coerceAtLeast(minBarLen)
                                .coerceAtMost(phoneW)
                            val clampedLeft = left.coerceAtMost(phoneW - w)
                            val top = if (side == PanelSide.TOP) 0f else phoneH - bandThickness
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

            // 外层极细边框收口
            drawRoundRect(
                color = bezelStroke,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx()),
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
private fun TriggerHandleMiniIcon(
    side: PanelSide,
    handle: TriggerHandle,
    colorIndex: Int,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val baseColor = triggerPairColor(colorIndex)
    val activeColor = if (handle.enabled) {
        baseColor
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
    }
    val containerColor = if (handle.enabled) {
        baseColor.copy(alpha = if (isDark) 0.18f else 0.12f)
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.45f else 0.7f)
    }
    val phoneOutline = if (isDark) {
        Color.White.copy(alpha = 0.35f)
    } else {
        Color(0xFF1A2230).copy(alpha = 0.30f)
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 24.dp)) {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            drawRoundRect(
                color = phoneOutline,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            val barT = 2.6.dp.toPx()
            val startFrac = handle.topFraction.coerceIn(0f, 1f)
            val endFrac = handle.bottomFraction.coerceIn(startFrac, 1f)
            val minLen = 5.dp.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
            val strokeStyle = if (handle.passthrough) {
                Stroke(width = 1.3.dp.toPx(), pathEffect = dash)
            } else {
                null
            }
            when (side) {
                PanelSide.LEFT, PanelSide.RIGHT -> {
                    val segH = (h * (endFrac - startFrac)).coerceAtLeast(minLen).coerceAtMost(h)
                    val top = (h * startFrac).coerceAtMost(h - segH)
                    val left = if (side == PanelSide.LEFT) -barT / 2f else w - barT / 2f
                    val r = CornerRadius(barT / 2f, barT / 2f)
                    if (strokeStyle != null) {
                        drawRoundRect(
                            color = activeColor,
                            topLeft = Offset(left, top),
                            size = Size(barT, segH),
                            cornerRadius = r,
                            style = strokeStyle,
                        )
                    } else {
                        drawRoundRect(
                            color = activeColor,
                            topLeft = Offset(left, top),
                            size = Size(barT, segH),
                            cornerRadius = r,
                        )
                    }
                }
                PanelSide.TOP, PanelSide.BOTTOM -> {
                    val segW = (w * (endFrac - startFrac)).coerceAtLeast(minLen).coerceAtMost(w)
                    val left = (w * startFrac).coerceAtMost(w - segW)
                    val top = if (side == PanelSide.TOP) -barT / 2f else h - barT / 2f
                    val r = CornerRadius(barT / 2f, barT / 2f)
                    if (strokeStyle != null) {
                        drawRoundRect(
                            color = activeColor,
                            topLeft = Offset(left, top),
                            size = Size(segW, barT),
                            cornerRadius = r,
                            style = strokeStyle,
                        )
                    } else {
                        drawRoundRect(
                            color = activeColor,
                            topLeft = Offset(left, top),
                            size = Size(segW, barT),
                            cornerRadius = r,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TriggerHandleRow(
    side: PanelSide,
    handle: TriggerHandle,
    colorIndex: Int,
    title: String,
    summary: String,
    handleEnabled: Boolean,
    enabled: Boolean,
    overrideBadge: (@Composable () -> Unit)?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onHandleEnabledChange: (Boolean) -> Unit,
) {
    val badgeColor = if (handleEnabled) {
        triggerPairColor(colorIndex)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
    }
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
                Modifier.clickable(enabled = enabled, onClick = onClick)
            },
        )
        .padding(horizontal = 16.dp, vertical = 14.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriggerHandleMiniIcon(
            side = side,
            handle = handle,
            colorIndex = colorIndex,
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline1,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) {
                        MiuixTheme.colorScheme.onSurface
                    } else {
                        MiuixTheme.colorScheme.disabledOnSecondaryVariant
                    },
                )
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                )
            }
            Text(
                text = summary,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.width(12.dp))
        overrideBadge?.invoke()
        SwitchNavigationTrailingContent(
            checked = handleEnabled,
            enabled = enabled,
            onCheckedChange = onHandleEnabledChange,
        )
    }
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
