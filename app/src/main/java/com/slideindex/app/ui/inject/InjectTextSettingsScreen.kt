package com.slideindex.app.ui.inject

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.inject.InjectTextEntry
import com.slideindex.app.inject.InjectTextEntryType
import com.slideindex.app.inject.InjectTextGroup
import com.slideindex.app.inject.InjectTextLimits
import com.slideindex.app.inject.InjectTextPanelLimits
import com.slideindex.app.inject.InjectTextPanelContent
import com.slideindex.app.inject.InjectTextOverlayWindow
import com.slideindex.app.inject.InjectTextPanelSettings
import com.slideindex.app.inject.InjectTextPlaceholders
import com.slideindex.app.inject.InjectTextStore
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Edit
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 「注入文本」管理页（扩展 → 工具 → 注入文本；库里的动作详情也有同一个入口）。
 *
 * 结构：预览 → 面板外观 → 分组。条目不再是平铺的一长列，而是点分组进去看
 * （[InjectTextGroupEntriesScreen]）——分组多了以后混在一个列表里根本找不到。
 */
@Composable
fun InjectTextSettingsScreen(
    onBack: () -> Unit,
    onOpenGroup: (String) -> Unit,
) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf(InjectTextStore.loadGroups(context)) }
    var entries by remember { mutableStateOf(InjectTextStore.loadEntries(context)) }
    var panel by remember { mutableStateOf(InjectTextStore.loadPanelSettings(context)) }
    var groupPrompt by remember { mutableStateOf<GroupPrompt?>(null) }
    // 分组列表：长按拖动排序（仓库统一用 sh.calvin.reorderable，禁止手写 translationY）。
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("group-")
        val toId = (to.key as? String)?.removePrefix("group-")
        val fromIndex = groups.indexOfFirst { it.id == fromId }
        val toIndex = groups.indexOfFirst { it.id == toId }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            groups = groups.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }

    LifecycleResumeEffect(Unit) {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.loadEntries(context)
        panel = InjectTextStore.loadPanelSettings(context)
        onPauseOrDispose { }
    }

    val reload = {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.loadEntries(context)
    }

    val sectionPreviewTitle = stringResource(R.string.inject_text_section_preview)
    val sectionPanelTitle = stringResource(R.string.inject_text_section_panel)
    val sectionGroupTitle = stringResource(R.string.inject_text_section_groups)

    SettingsScreenScaffold(
        listState = listState,
        title = stringResource(R.string.gesture_action_inject_text),
        subtitle = stringResource(R.string.inject_text_page_subtitle),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "inject_text_preview_section", title = sectionPreviewTitle)
        groupedCardItems(
            keyPrefix = "inject-text-preview",
            items = buildList {
                add(
                    settingsCardScopeItem("preview") {
                        PanelPreview(panel = panel)
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "inject_text_panel_section", title = sectionPanelTitle)
        groupedCardItems(
            keyPrefix = "inject-text-panel",
            items = buildList {
                add(
                    settingsCardScopeItem("panel-top-margin") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_top_margin),
                            value = panel.topMarginPercent,
                            range = InjectTextPanelLimits.MIN_TOP_MARGIN_PERCENT..
                                InjectTextPanelLimits.MAX_TOP_MARGIN_PERCENT,
                            label = stringResource(
                                R.string.inject_text_percent_value,
                                (panel.topMarginPercent * 100).toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(topMarginPercent = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-width") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_width),
                            value = panel.widthPercent,
                            range = InjectTextPanelLimits.MIN_WIDTH_PERCENT..
                                InjectTextPanelLimits.MAX_WIDTH_PERCENT,
                            label = stringResource(
                                R.string.inject_text_percent_value,
                                (panel.widthPercent * 100).toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(widthPercent = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-max-height") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_height),
                            value = panel.maxHeightPercent,
                            range = InjectTextPanelLimits.MIN_PANEL_HEIGHT_PERCENT..
                                InjectTextPanelLimits.MAX_PANEL_HEIGHT_PERCENT,
                            label = stringResource(
                                R.string.inject_text_percent_value,
                                (panel.maxHeightPercent * 100).toInt(),
                            ),
                            onValueChange = { value ->
                                // 以 5% 为一档，避免出现 61% 这种怪值。
                                val snapped = (value * 20f).toInt() / 20f
                                panel = panel.copy(maxHeightPercent = snapped)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )

                add(
                    settingsCardScopeItem("panel-tint") {
                        TintRow(
                            panel = panel,
                            onPickAuto = {
                                panel = panel.copy(followSystemTheme = true)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                            onPickTint = { argb ->
                                panel = panel.copy(
                                    tintArgb = argb,
                                    followSystemTheme = false,
                                )
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-opacity") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_opacity),
                            value = panel.opacity,
                            range = InjectTextPanelLimits.MIN_OPACITY..
                                InjectTextPanelLimits.MAX_OPACITY,
                            label = stringResource(
                                R.string.inject_text_percent_value,
                                (panel.opacity * 100).toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(opacity = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-blur") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_blur),
                            value = panel.blurRadiusDp,
                            range = InjectTextPanelLimits.MIN_BLUR_DP..
                                InjectTextPanelLimits.MAX_BLUR_DP,
                            label = stringResource(
                                R.string.inject_text_blur_value,
                                panel.blurRadiusDp.toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(blurRadiusDp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-group-rows") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_group_rows),
                            value = panel.groupRows.toFloat(),
                            range = InjectTextPanelLimits.MIN_GROUP_ROWS.toFloat()..
                                InjectTextPanelLimits.MAX_GROUP_ROWS.toFloat(),
                            label = stringResource(
                                R.string.inject_text_group_rows_value,
                                panel.groupRows,
                            ),
                            steps = InjectTextPanelLimits.MAX_GROUP_ROWS -
                                InjectTextPanelLimits.MIN_GROUP_ROWS - 1,
                            onValueChange = { value ->
                                panel = panel.copy(groupRows = value.toInt())
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-columns") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_columns),
                            value = panel.gridColumns.toFloat(),
                            range = InjectTextPanelLimits.MIN_GRID_COLUMNS.toFloat()..
                                InjectTextPanelLimits.MAX_GRID_COLUMNS.toFloat(),
                            label = stringResource(
                                R.string.inject_text_columns_value,
                                panel.gridColumns,
                            ),
                            steps = InjectTextPanelLimits.MAX_GRID_COLUMNS -
                                InjectTextPanelLimits.MIN_GRID_COLUMNS - 1,
                            onValueChange = { value ->
                                panel = panel.copy(gridColumns = value.toInt())
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("entry-height") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_entry_height),
                            value = panel.entryHeightDp,
                            range = InjectTextPanelLimits.MIN_ENTRY_HEIGHT_DP..
                                InjectTextPanelLimits.MAX_ENTRY_HEIGHT_DP,
                            label = stringResource(
                                R.string.inject_text_blur_value,
                                panel.entryHeightDp.toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(entryHeightDp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("entry-name-size") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_entry_name_size),
                            value = panel.entryNameSizeSp,
                            range = InjectTextPanelLimits.MIN_ENTRY_NAME_SIZE_SP..
                                InjectTextPanelLimits.MAX_ENTRY_NAME_SIZE_SP,
                            label = stringResource(
                                R.string.inject_text_sp_value,
                                panel.entryNameSizeSp.toInt(),
                            ),
                            onValueChange = { value ->
                                panel = panel.copy(entryNameSizeSp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("inject-fallback") {
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = stringResource(R.string.inject_text_fallback_copy),
                            summary = stringResource(R.string.inject_text_fallback_copy_summary),
                            onClick = {
                                val next = !panel.fallbackToClipboard
                                panel = panel.copy(fallbackToClipboard = next)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                            endActions = {
                                Switch(
                                    checked = panel.fallbackToClipboard,
                                    onCheckedChange = { checked ->
                                        panel = panel.copy(fallbackToClipboard = checked)
                                        InjectTextStore.savePanelSettings(context, panel)
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("inject-keep-open") {
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = stringResource(R.string.inject_text_keep_open),
                            summary = stringResource(R.string.inject_text_keep_open_summary),
                            onClick = {
                                val next = !panel.keepOpenAfterInject
                                panel = panel.copy(keepOpenAfterInject = next)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                            endActions = {
                                Switch(
                                    checked = panel.keepOpenAfterInject,
                                    onCheckedChange = { checked ->
                                        panel = panel.copy(keepOpenAfterInject = checked)
                                        InjectTextStore.savePanelSettings(context, panel)
                                    },
                                )
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("inject-timeout") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_inject_timeout),
                            value = panel.injectTimeoutSeconds.toFloat(),
                            range = InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS.toFloat()..
                                InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS.toFloat(),
                            label = stringResource(
                                R.string.inject_text_timeout_value,
                                panel.injectTimeoutSeconds,
                            ),
                            steps = InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS -
                                InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS - 1,
                            onValueChange = { value ->
                                panel = panel.copy(injectTimeoutSeconds = value.toInt())
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "inject_text_group_section", title = sectionGroupTitle)
        groupedCardItems(
            keyPrefix = "inject-text-group-add",
            items = buildList {
                add(
                    settingsCardScopeItem("group-add") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Add", contentDescription = label) },
                            title = stringResource(R.string.inject_text_group_add),
                            subtitle = stringResource(R.string.inject_text_group_add_desc),
                            onClick = { groupPrompt = GroupPrompt(group = null, name = "") },
                        )
                    },
                )
            },
        )
        item(key = "inject-text-groups-gap") { Spacer(modifier = Modifier.height(12.dp)) }
        groups.forEachIndexed { index, group ->
            val itemKey = "group-${group.id}"
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    BasicComponent(
                        modifier = Modifier
                            .miuixGroupedCardItem(index, groups.size)
                            .longPressDraggableHandle(
                                onDragStarted = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    InjectTextStore.reorderGroups(context, groups.map { it.id })
                                },
                            ),
                        title = group.name,
                        summary = stringResource(
                            R.string.inject_text_group_entries_count,
                            entries.count { it.groupId == group.id },
                        ),
                        onClick = { onOpenGroup(group.id) },
                        endActions = {
                            // 编辑图标：重命名 / 删除（长按是拖动排序，不能再兼作编辑入口）。
                            IconButton(
                                onClick = {
                                    groupPrompt = GroupPrompt(group = group, name = group.name)
                                },
                            ) {
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Edit.at(320f),
                                    contentDescription = stringResource(
                                        R.string.inject_text_group_edit,
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            // 可见性：关掉后只在设置页留着，悬浮面板里不显示。
                            Switch(
                                checked = group.visible,
                                onCheckedChange = { visible ->
                                    InjectTextStore.setGroupVisible(context, group.id, visible)
                                    groups = InjectTextStore.loadGroups(context)
                                },
                            )
                        },
                    )
                }
            }
        }
        item(key = "inject-text-groups-gap-end") {
            Spacer(modifier = Modifier.height(12.dp))
        }

        item(key = "inject-text-hint") {
            Text(
                text = stringResource(R.string.inject_text_page_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }
    }

    // 弹窗常驻组合，只由 show 驱动；数据在关闭动画结束后才清（check-dialog-exit 的硬规则）。
    GroupPromptDialog(
        show = groupPrompt != null,
        prompt = groupPrompt,
        onNameChange = { groupPrompt = groupPrompt?.copy(name = it) },
        onDismiss = { groupPrompt = null },
        onSave = {
            groupPrompt?.let { prompt ->
                val name = prompt.name.trim().take(InjectTextLimits.MAX_GROUP_NAME_LENGTH)
                if (name.isNotBlank()) {
                    val target = prompt.group
                        ?: InjectTextGroup(id = InjectTextStore.newId(), name = name)
                    InjectTextStore.upsertGroup(context, target.copy(name = name))
                    reload()
                }
            }
            groupPrompt = null
        },
        onDelete = {
            groupPrompt?.group?.let { group -> InjectTextStore.deleteGroup(context, group.id) }
            reload()
            groupPrompt = null
        },
        onDismissFinished = { groupPrompt = null },
    )
}

/** 某个分组内部的条目列表（从 [InjectTextSettingsScreen] 点分组进来）。 */
@Composable
fun InjectTextGroupEntriesScreen(
    groupId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf(InjectTextStore.loadGroups(context)) }
    var entries by remember { mutableStateOf(InjectTextStore.entriesOf(context, groupId)) }
    var entryEditor by remember { mutableStateOf<EntryEditor?>(null) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("entry-")
        val toId = (to.key as? String)?.removePrefix("entry-")
        val fromIndex = entries.indexOfFirst { it.id == fromId }
        val toIndex = entries.indexOfFirst { it.id == toId }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            entries = entries.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }

    LifecycleResumeEffect(Unit) {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.entriesOf(context, groupId)
        onPauseOrDispose { }
    }

    val reload = {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.entriesOf(context, groupId)
    }
    val groupName = groups.firstOrNull { it.id == groupId }?.name.orEmpty()

    SettingsScreenScaffold(
        listState = listState,
        title = groupName.ifBlank { stringResource(R.string.inject_text_section_entries) },
        subtitle = stringResource(R.string.inject_text_group_entries_count, entries.size),
        onBack = onBack,
    ) {
        groupedCardItems(
            keyPrefix = "inject-text-entry-add",
            items = buildList {
                add(
                    settingsCardScopeItem("entry-add") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Add", contentDescription = label) },
                            title = stringResource(R.string.inject_text_entry_new),
                            subtitle = stringResource(R.string.inject_text_entry_new_desc),
                            onClick = {
                                entryEditor = EntryEditor(
                                    entry = null,
                                    groupId = groupId,
                                    name = "",
                                    type = InjectTextEntryType.TEXT,
                                    content = "",
                                    timeoutSeconds = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                                )
                            },
                        )
                    },
                )
            },
        )
        item(key = "inject-text-entries-gap") { Spacer(modifier = Modifier.height(12.dp)) }
        entries.forEachIndexed { index, entry ->
            val itemKey = "entry-${entry.id}"
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    BasicComponent(
                        modifier = Modifier
                            .miuixGroupedCardItem(index, entries.size)
                            .longPressDraggableHandle(
                                onDragStarted = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    InjectTextStore.reorderEntries(
                                        context = context,
                                        groupId = groupId,
                                        orderedIds = entries.map { it.id },
                                    )
                                },
                            ),
                        title = entry.name.ifBlank {
                            entry.content.lineSequence().firstOrNull().orEmpty()
                                .take(InjectTextLimits.MAX_NAME_LENGTH)
                        },
                        summary = if (entry.type == InjectTextEntryType.SHELL) {
                            stringResource(
                                R.string.inject_text_entry_shell_summary,
                                entry.timeoutSeconds,
                            )
                        } else {
                            stringResource(R.string.inject_text_type_text)
                        },
                        onClick = {
                            entryEditor = EntryEditor(
                                entry = entry,
                                groupId = entry.groupId,
                                name = entry.name,
                                type = entry.type,
                                content = entry.content,
                                timeoutSeconds = entry.timeoutSeconds,
                            )
                        },
                    )
                }
            }
        }
        item(key = "inject-text-entries-gap-end") {
            Spacer(modifier = Modifier.height(12.dp))
        }
        if (entries.isEmpty()) {
            item(key = "inject-text-entries-empty") {
                Text(
                    text = stringResource(R.string.inject_text_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }

    EntryEditorDialog(
        show = entryEditor != null,
        state = entryEditor,
        onChange = { entryEditor = it },
        onDismiss = { entryEditor = null },
        onSave = {
            entryEditor?.let { state ->
                val name = state.name.trim().take(InjectTextLimits.MAX_NAME_LENGTH)
                val entry = (state.entry ?: InjectTextEntry(
                    id = InjectTextStore.newId(),
                    groupId = state.groupId,
                    name = "",
                )).copy(
                    groupId = state.groupId,
                    name = name.ifBlank {
                        state.content.trim().lineSequence().firstOrNull().orEmpty()
                            .take(InjectTextLimits.MAX_NAME_LENGTH)
                    },
                    type = state.type,
                    content = state.content,
                    timeoutSeconds = state.timeoutSeconds.coerceIn(
                        InjectTextLimits.MIN_TIMEOUT_SECONDS,
                        InjectTextLimits.MAX_TIMEOUT_SECONDS,
                    ),
                )
                InjectTextStore.upsertEntry(context, entry)
                reload()
            }
            entryEditor = null
        },
        onDelete = {
            entryEditor?.entry?.let { InjectTextStore.deleteEntry(context, it.id) }
            reload()
            entryEditor = null
        },
        onDismissFinished = { entryEditor = null },
    )

}

/** 编辑弹窗里"当前光标在哪个框"，决定占位符插到哪里。 */
private enum class EditorField { NAME, CONTENT }

private data class GroupPrompt(val group: InjectTextGroup?, val name: String)

private data class EntryEditor(
    val entry: InjectTextEntry?,
    val groupId: String,
    val name: String,
    val type: InjectTextEntryType,
    val content: String,
    val timeoutSeconds: Int,
)

@Composable
private fun InjectSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
        )
    }
}

/**
 * 面板色调选择：第一块是「自动（跟随系统亮/暗主题）」，后面是预设色。
 *
 * 布局：4 列圆角色块（选中 = 主色实线框 + 对勾），比原来 24dp 的圆点更好点、也更容易分辨。
 */
@Composable
private fun TintRow(
    panel: InjectTextPanelSettings,
    onPickAuto: () -> Unit,
    onPickTint: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.inject_text_panel_tint),
            style = MaterialTheme.typography.bodyLarge,
        )
        val options: List<Long?> = listOf(null) + InjectTextPanelLimits.TINTS
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.chunked(4).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowOptions.forEach { argb ->
                        if (argb == null) {
                            AutoTintSwatch(
                                selected = panel.followSystemTheme,
                                onClick = onPickAuto,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            TintSwatch(
                                argb = argb,
                                selected = !panel.followSystemTheme && argb == panel.tintArgb,
                                onClick = { onPickTint(argb) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(4 - rowOptions.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
        Text(
            text = if (panel.followSystemTheme) {
                stringResource(R.string.inject_text_panel_tint_auto_desc)
            } else {
                stringResource(R.string.inject_text_panel_tint_custom_desc)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TintSwatch(
    argb: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swatch = Color(argb)
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(swatch)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            val luminance = 0.299f * swatch.red + 0.587f * swatch.green + 0.114f * swatch.blue
            val checkColor = if (luminance > 0.55f) Color(0xFF1B1B1F) else Color.White
            androidx.compose.material3.Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = checkColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AutoTintSwatch(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val gradient = androidx.compose.ui.graphics.Brush.horizontalGradient(
        listOf(Color(0xFF1C1C1E), Color(0xFFF4F4F7)),
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(gradient)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                // 自动色块从左深到右浅，白图标在浅色一端会看不清；垫深色圆底保证对比度。
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                imageVector = if (selected) {
                    Icons.Default.Check
                } else {
                    Icons.Filled.BrightnessAuto
                },
                contentDescription = stringResource(R.string.inject_text_panel_tint_auto),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GroupChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GroupPromptDialog(
    show: Boolean,
    prompt: GroupPrompt?,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    MiuixAdaptiveDialog(
        onDismissRequest = onDismiss,
        show = show,
        onDismissFinished = onDismissFinished,
        title = stringResource(
            if (prompt?.group == null) {
                R.string.inject_text_group_new
            } else {
                R.string.inject_text_group_edit
            },
        ),
        content = {
            prompt?.let { current ->
                // 光标位置必须由输入框自己持有：父层的 prompt 每次输入都会被 copy 成新对象，
                // 直接用 String 回填会把 selection 重置（表现为"光标跳到前面"）。
                var nameField by remember(current.group?.id ?: "new-group") {
                    mutableStateOf(
                        androidx.compose.ui.text.input.TextFieldValue(current.name),
                    )
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { value ->
                            nameField = value
                            onNameChange(value.text)
                        },
                        label = { Text(stringResource(R.string.inject_text_group_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (current.group != null) {
                            TextButton(onClick = onDelete) {
                                Text(
                                    text = stringResource(R.string.inject_text_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.inject_text_cancel))
                        }
                        Button(onClick = onSave) {
                            Text(stringResource(R.string.inject_text_save))
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun EntryEditorDialog(
    show: Boolean,
    state: EntryEditor?,
    onChange: (EntryEditor) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    MiuixAdaptiveDialog(
        onDismissRequest = onDismiss,
        show = show,
        onDismissFinished = onDismissFinished,
        title = stringResource(
            if (state?.entry == null) {
                R.string.inject_text_entry_new
            } else {
                R.string.inject_text_entry_edit
            },
        ),
        content = {
            state?.let { current ->
                // 同上：名称与内容各自持有 TextFieldValue，输入时光标不被父层重建打断。
                var nameField by remember(current.entry?.id ?: "new-entry") {
                    mutableStateOf(
                        androidx.compose.ui.text.input.TextFieldValue(current.name),
                    )
                }
                var contentField by remember(current.entry?.id ?: "new-entry") {
                    mutableStateOf(
                        androidx.compose.ui.text.input.TextFieldValue(current.content),
                    )
                }
                // 占位符插到"当前有光标的那个框"：名称还是内容。
                var focusedField by remember(current.entry?.id ?: "new-entry") {
                    mutableStateOf(EditorField.CONTENT)
                }
                val insertToken: (String) -> Unit = { token ->
                    fun insertInto(
                        value: androidx.compose.ui.text.input.TextFieldValue,
                    ): androidx.compose.ui.text.input.TextFieldValue {
                        val start = value.selection.start.coerceIn(0, value.text.length)
                        val end = value.selection.end.coerceIn(0, value.text.length)
                        val from = minOf(start, end)
                        val to = maxOf(start, end)
                        val text = value.text.replaceRange(from, to, token)
                        return androidx.compose.ui.text.input.TextFieldValue(
                            text = text,
                            selection = androidx.compose.ui.text.TextRange(from + token.length),
                        )
                    }
                    when (focusedField) {
                        EditorField.NAME -> {
                            nameField = insertInto(nameField)
                            onChange(current.copy(name = nameField.text))
                        }
                        EditorField.CONTENT -> {
                            contentField = insertInto(contentField)
                            onChange(current.copy(content = contentField.text))
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { value ->
                            nameField = value
                            onChange(current.copy(name = value.text))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { state ->
                                if (state.isFocused) focusedField = EditorField.NAME
                            },
                        label = { Text(stringResource(R.string.inject_text_name)) },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TypeChip(
                            text = stringResource(R.string.inject_text_type_text),
                            selected = current.type == InjectTextEntryType.TEXT,
                            onClick = { onChange(current.copy(type = InjectTextEntryType.TEXT)) },
                        )
                        TypeChip(
                            text = stringResource(R.string.inject_text_type_shell),
                            selected = current.type == InjectTextEntryType.SHELL,
                            onClick = {
                                onChange(current.copy(type = InjectTextEntryType.SHELL))
                            },
                        )
                    }
                    OutlinedTextField(
                        value = contentField,
                        onValueChange = { value ->
                            contentField = value
                            onChange(current.copy(content = value.text))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { state ->
                                if (state.isFocused) focusedField = EditorField.CONTENT
                            },
                        label = {
                            Text(
                                stringResource(
                                    if (current.type == InjectTextEntryType.SHELL) {
                                        R.string.inject_text_content_shell
                                    } else {
                                        R.string.inject_text_content_text
                                    },
                                ),
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                    )
                    // 占位符：多行铺开，点一下追加到内容末尾
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        InjectTextPlaceholders.KEYS.chunked(4).forEach { rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowKeys.forEach { key ->
                                    TextButton(
                                        onClick = {
                                            insertToken(InjectTextPlaceholders.token(key))
                                        },
                                    ) {
                                        Text(
                                            text = InjectTextPlaceholders.describe(key),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (current.type == InjectTextEntryType.SHELL) {
                        Text(
                            text = stringResource(
                                R.string.inject_text_timeout_value,
                                current.timeoutSeconds,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Slider(
                            value = current.timeoutSeconds.toFloat(),
                            onValueChange = {
                                onChange(current.copy(timeoutSeconds = it.toInt()))
                            },
                            valueRange = InjectTextLimits.MIN_TIMEOUT_SECONDS.toFloat()..
                                InjectTextLimits.MAX_TIMEOUT_SECONDS.toFloat(),
                            steps = InjectTextLimits.MAX_TIMEOUT_SECONDS -
                                InjectTextLimits.MIN_TIMEOUT_SECONDS - 1,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (current.entry != null) {
                            TextButton(onClick = onDelete) {
                                Text(
                                    text = stringResource(R.string.inject_text_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.inject_text_cancel))
                        }
                        Button(onClick = onSave) {
                            Text(stringResource(R.string.inject_text_save))
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun TypeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/**
 * 面板外观预览：尺寸 / 色调 / 透明度 / 网格列数一起看。
 *
 * 毛玻璃没法在 Compose 里预览（真效果来自系统跨窗口模糊），所以这里只画背景，
 * 提示文字里说明这一点，免得用户以为"调了没反应"。
 */
/**
 * 面板预览：**直接复用真面板的 composable**（`InjectTextPanelContent`），
 * 只是画在页面里、关掉交互。
 *
 * 以前这里是手画的一套"示意格子"，和真面板永远对不上——参数一改，预览是预览、面板是面板。
 * 现在两者同一份 UI，尺寸 / 色调 / 透明度 / 网格列数一定一致。
 */
@Composable
private fun PanelPreview(panel: InjectTextPanelSettings) {
    val context = LocalContext.current
    // 组合期先取好文案：remember 的 lambda 不是 @Composable，里面不能调 stringResource。
    val sampleTextLabel = stringResource(R.string.inject_text_preview_sample_text)
    val sampleShellLabel = stringResource(R.string.inject_text_preview_sample_shell)
    val groups = remember { InjectTextStore.loadGroups(context) }
    val firstGroup = groups.firstOrNull()
    val realEntries = remember(groups) {
        firstGroup?.let { InjectTextStore.entriesOf(context, it.id) }.orEmpty()
    }
    val entries = if (realEntries.isNotEmpty()) {
        realEntries.take(6)
    } else {
        // 空库也要看得出排布，给两条示例（仅预览，不写库）
        listOf(
            InjectTextEntry(
                id = "preview-1",
                groupId = firstGroup?.id.orEmpty(),
                name = sampleTextLabel,
                type = InjectTextEntryType.TEXT,
            ),
            InjectTextEntry(
                id = "preview-2",
                groupId = firstGroup?.id.orEmpty(),
                name = sampleShellLabel,
                type = InjectTextEntryType.SHELL,
            ),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.inject_text_preview_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            InjectTextPanelContent(
                groups = groups,
                selectedGroupId = groups.firstOrNull()?.id,
                entries = entries,
                panel = panel,
                interactive = false,
            )
        }
        Button(
            onClick = { InjectTextOverlayWindow.show(context) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.inject_text_run_now))
        }
    }
}
