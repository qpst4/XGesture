package com.slideindex.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.IndexCustomization
import com.slideindex.app.settings.IndexCustomizationCodec
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

private data class CustomIndexItemEditDraft(
    val id: String,
    val label: String,
    val actionType: String,
    val payload: String,
    val iconKey: String?,
)

/**
 * 应用索引自定义：往应用索引添加动作或快捷方式，并支持改名、改图标。
 *
 * 已按反馈精简掉冗余的“应用改名/改图标”区块（应用本身已在索引中）。
 * 添加动作复用 [GestureActionPickerScreen]；添加快捷方式复用 [MyShortcutsFolderScreen]。
 */
@Composable
fun IndexCustomizationScreen(
    settings: AppSettings,
    onUpdate: ((IndexCustomization) -> IndexCustomization) -> Unit,
    onPickNewAction: () -> Unit,
    onRepickAction: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val customization = remember(settings.customIndexJson) {
        IndexCustomizationCodec.decode(settings.customIndexJson)
    }
    var itemDraft by remember { mutableStateOf<CustomIndexItemEditDraft?>(null) }
    var lastEditingItem by remember { mutableStateOf<CustomIndexItemEditDraft?>(null) }
    if (itemDraft != null) lastEditingItem = itemDraft
    val customItemsSectionTitle = stringResource(R.string.index_custom_items_section)
    val customEmptyText = stringResource(R.string.index_custom_empty)

    SettingsScreenScaffold(
        title = stringResource(R.string.index_customization_title),
        pageHint = stringResource(R.string.index_customization_desc),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "index-custom-items-title",
            title = customItemsSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "index-custom-items",
            items = buildList {
                add(
                    settingsCardScopeItem("add-custom-index-item") {
                        SettingNavigationRow(
                            icon = { label -> Icon(Icons.Outlined.Add, contentDescription = label) },
                            title = stringResource(R.string.index_custom_add_item),
                            subtitle = stringResource(R.string.index_custom_add_item_desc),
                            onClick = onPickNewAction,
                        )
                    },
                )
                customization.items.forEach { item ->
                    val resolvedAction = run {
                        val type = GestureActionType.entries.firstOrNull {
                            it.name.equals(item.actionType, ignoreCase = true)
                        }
                        type?.let { runCatching { GestureAction.from(it, item.payload) }.getOrNull() }
                    }
                    val actionDisplayName = resolvedAction?.let {
                        gestureActionLabelText(context, it)
                    } ?: item.actionType
                    add(
                        settingsCardScopeItem("custom-index-${item.id}") {
                            SettingNavigationRow(
                                icon = { _ ->
                                    if (resolvedAction != null) {
                                        ActionIconView(
                                            action = resolvedAction,
                                            iconKey = item.iconKey,
                                            sizeDp = 24,
                                            showBackground = false,
                                        )
                                    } else {
                                        Icon(Icons.Outlined.Edit, contentDescription = null)
                                    }
                                },
                                title = item.label.ifBlank { actionDisplayName },
                                subtitle = actionDisplayName,
                                onClick = {
                                    itemDraft = CustomIndexItemEditDraft(
                                        id = item.id,
                                        label = item.label.ifBlank { actionDisplayName },
                                        actionType = item.actionType,
                                        payload = item.payload,
                                        iconKey = item.iconKey,
                                    )
                                },
                            )
                        },
                    )
                }
            },
        )
        if (customization.items.isEmpty()) {
            settingsLazyHint(
                key = "index-custom-empty",
                text = customEmptyText,
            )
        }
    }

    val editingItem = itemDraft ?: lastEditingItem
    if (editingItem != null) {
        val previewAction = remember(editingItem.actionType, editingItem.payload) {
            val type = GestureActionType.entries.firstOrNull {
                it.name.equals(editingItem.actionType, ignoreCase = true)
            }
            type?.let { runCatching { GestureAction.from(it, editingItem.payload) }.getOrNull() }
                ?: GestureAction.Back
        }
        val actionSummary = remember(previewAction) {
            gestureActionLabelText(context, previewAction)
        }
        MiuixAdaptiveDialog(
            show = itemDraft != null,
            title = stringResource(R.string.index_custom_item_title),
            summary = actionSummary,
            onDismissRequest = { itemDraft = null },
            onDismissFinished = { lastEditingItem = null },
            actions = listOf(
                MiuixDialogAction(
                    text = stringResource(R.string.index_custom_delete),
                    destructive = true,
                    onClick = {
                        val id = editingItem.id
                        onUpdate { current ->
                            current.copy(items = current.items.filterNot { it.id == id })
                        }
                        itemDraft = null
                    },
                ),
                MiuixDialogAction(
                    text = stringResource(R.string.cancel),
                    onClick = { itemDraft = null },
                ),
                MiuixDialogAction(
                    text = stringResource(R.string.shell_panel_save),
                    primary = true,
                    onClick = {
                        val label = editingItem.label.trim().ifEmpty { actionSummary }
                        onUpdate { current ->
                            current.copy(
                                items = current.items.map { item ->
                                    if (item.id == editingItem.id) {
                                        item.copy(
                                            label = label,
                                            iconKey = editingItem.iconKey,
                                        )
                                    } else {
                                        item
                                    }
                                },
                            )
                        }
                        itemDraft = null
                    },
                ),
            ),
        ) {
            Column(Modifier.fillMaxWidth()) {
                ActionIconPickerHost(
                    action = previewAction,
                    iconKey = editingItem.iconKey,
                    sizeDp = 44,
                    storageKey = "index-custom:${editingItem.id}",
                    onIconChange = { key -> itemDraft = itemDraft?.copy(iconKey = key) },
                )
                Spacer(Modifier.height(12.dp))
                MiuixLabeledTextField(
                    value = editingItem.label,
                    onValueChange = { itemDraft = itemDraft?.copy(label = it) },
                    label = stringResource(R.string.index_custom_label),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = stringResource(R.string.index_custom_action_type),
                    summary = actionSummary,
                    onClick = {
                        val id = editingItem.id
                        itemDraft = null
                        onRepickAction(id)
                    },
                )
            }
        }
    }
}
