package com.slideindex.app.ui.composite

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.gesturepicker.gestureActionLabel
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import java.util.Locale
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class CompositeEditorStep(
    val id: Long,
    val action: GestureAction,
)

/**
 * 组合动作编辑页：真实 Miuix 页面，卡片分组 + 正常导航。
 * 「添加动作」直接复用项目现成的选择操作类型页，不再自己维护动作列表。
 */
@Composable
fun CompositePresetEditorScreen(
    initial: CompositeActionPreset?,
    draft: com.slideindex.app.ui.navigation.MainNavContext.CompositeDraft,
    pickedAction: GestureAction?,
    onPickedActionConsumed: () -> Unit,
    onAddAction: () -> Unit,
    onBack: () -> Unit,
    onSave: (name: String, actions: List<GestureAction>) -> Unit,
) {
    val isNew = initial == null
    // name 与 steps 以 MainNavContext 里的草稿为准：编辑器每次从子页返回都会重建，
    // 状态若只在 remember 里，新建组合时会被空 initial 重置（加第 2 条动作丢第 1 条）。
    val name = draft.name
    val initialSteps = draft.actions.mapIndexed { index, action ->
        CompositeEditorStep(index.toLong(), action)
    }
    var steps by remember { mutableStateOf(initialSteps) }
    var nextStepId by remember { mutableLongStateOf(initialSteps.size.toLong()) }
    var delayDialogVisible by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // steps 每次变化同步回草稿，重建后据此恢复。
    LaunchedEffect(steps) {
        val actions = steps.map { it.action }
        if (draft.actions.toList() != actions) {
            draft.actions.clear()
            draft.actions.addAll(actions)
        }
    }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("composite-step-")?.toLongOrNull()
        val toId = (to.key as? String)?.removePrefix("composite-step-")?.toLongOrNull()
        val fromIndex = steps.indexOfFirst { it.id == fromId }
        val toIndex = steps.indexOfFirst { it.id == toId }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            steps = steps.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }
    val addStep: (GestureAction) -> Unit = { action ->
        steps = steps + CompositeEditorStep(nextStepId++, action)
    }

    LaunchedEffect(pickedAction) {
        if (pickedAction != null) {
            addStep(pickedAction)
            onPickedActionConsumed()
        }
    }

    val screenTitle = stringResource(
        if (isNew) R.string.composite_library_new_title
        else R.string.composite_library_edit_title,
    )
    val nameLabel = stringResource(R.string.composite_library_name)
    val nameTitle = stringResource(R.string.composite_library_name)
    val actionsTitle = stringResource(R.string.composite_library_actions)
    val emptyText = stringResource(R.string.composite_library_no_steps)
    val addActionText = stringResource(R.string.composite_library_add_step)
    val addActionSubtitle = stringResource(R.string.composite_library_add_step_desc)
    val addDelayText = stringResource(R.string.composite_library_add_delay)
    val addDelaySubtitle = stringResource(R.string.composite_library_add_delay_desc)
    val saveText = stringResource(R.string.composite_library_save)

    SettingsScreenScaffold(
        title = screenTitle,
        onBack = onBack,
        listState = listState,
        actions = {
            MiuixTopBarIconButton(
                onClick = { onSave(name.trim(), steps.map { it.action }) },
            ) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Ok.at(430f),
                    contentDescription = saveText,
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
    ) {
        editorCards(
            name = name,
            nameLabel = nameLabel,
            nameTitle = nameTitle,
            actionsTitle = actionsTitle,
            emptyText = emptyText,
            addActionText = addActionText,
            addActionSubtitle = addActionSubtitle,
            addDelayText = addDelayText,
            addDelaySubtitle = addDelaySubtitle,
            steps = steps,
            reorderState = reorderState,
            onNameChange = { draft.name = it },
            onRemoveStep = { id -> steps = steps.filterNot { it.id == id } },
            onPickStep = onAddAction,
            onAddDelay = { delayDialogVisible = true },
        )
    }

    CompositeDelayDialog(
        show = delayDialogVisible,
        onDismiss = { delayDialogVisible = false },
        onConfirm = { ms ->
            delayDialogVisible = false
            addStep(GestureAction.Delay(ms))
        },
    )
}

private fun LazyListScope.editorCards(
    name: String,
    nameLabel: String,
    nameTitle: String,
    actionsTitle: String,
    emptyText: String,
    addActionText: String,
    addActionSubtitle: String,
    addDelayText: String,
    addDelaySubtitle: String,
    steps: List<CompositeEditorStep>,
    reorderState: sh.calvin.reorderable.ReorderableLazyListState,
    onNameChange: (String) -> Unit,
    onRemoveStep: (Long) -> Unit,
    onPickStep: () -> Unit,
    onAddDelay: () -> Unit,
) {
    settingsLazySmallTitle(key = "composite-name-title", title = nameTitle)
    groupedCardItems(
        keyPrefix = "composite-name",
        items = listOf(
            settingsCardScopeItem("name") {
                MiuixLabeledTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = nameLabel,
                    singleLine = true,
                    useLabelAsPlaceholder = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            },
        ),
    )

    LazySettingsItem(key = "composite-gap-name-steps") {
        Spacer(modifier = Modifier.height(12.dp))
    }
    settingsLazySmallTitle(key = "composite-actions-title", title = actionsTitle)

    if (steps.isEmpty()) {
        groupedCardItems(
            keyPrefix = "composite-actions-empty",
            items = listOf(
                settingsCardScopeItem("empty") {
                    Text(
                        text = emptyText,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                },
            ),
        )
    } else {
        steps.forEachIndexed { index, step ->
            val itemKey = "composite-step-${step.id}"
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    val action = step.action
                    BasicComponent(
                        modifier = Modifier
                            .miuixGroupedCardItem(index, steps.size)
                            .longPressDraggableHandle(
                                onDragStarted = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                            ),
                        startAction = {
                            SymbolsIcon("DragHandle", contentDescription = null)
                        },
                        title = "${index + 1}. ${gestureActionLabel(action)}",
                        summary = if (action is GestureAction.Delay) {
                            stringResource(
                                R.string.composite_library_delay_summary,
                                String.format(Locale.US, "%.1f", action.durationMs / 1000f),
                            )
                        } else {
                            stringResource(R.string.composite_library_step_hint)
                        },
                        endActions = {
                            IconButton(onClick = { onRemoveStep(step.id) }) {
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Delete.at(305f),
                                    contentDescription = stringResource(R.string.composite_library_delete_step),
                                    tint = MiuixTheme.colorScheme.error,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    LazySettingsItem(key = "composite-gap-steps-add") {
        Spacer(modifier = Modifier.height(12.dp))
    }
    groupedCardItems(
        keyPrefix = "composite-add",
        items = buildList {
            add(
                settingsCardScopeItem("add-action") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Add", contentDescription = label) },
                        title = addActionText,
                        subtitle = addActionSubtitle,
                        onClick = onPickStep,
                    )
                },
            )
            add(
                settingsCardScopeItem("add-delay") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Timer", contentDescription = label) },
                        title = addDelayText,
                        subtitle = addDelaySubtitle,
                        onClick = onAddDelay,
                    )
                },
            )
        },
    )
}
