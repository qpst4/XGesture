package com.slideindex.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CustomIndexItem
import com.slideindex.app.settings.IndexAppOverride
import com.slideindex.app.settings.IndexCustomization
import com.slideindex.app.settings.IndexCustomizationCodec
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import java.util.UUID

private data class CustomIndexItemDraft(
    val id: String = UUID.randomUUID().toString(),
    val originalId: String? = null,
    val label: String = "",
    val actionType: String = GestureActionType.BACK.name,
    val payload: String = "",
    val iconKey: String? = null,
)

private data class AppIndexOverrideDraft(
    val originalPackage: String? = null,
    val packageName: String = "",
    val label: String = "",
    val iconKey: String? = null,
)

/**
 * 应用索引自定义：改名/改图标的普通应用 + 点击执行任意动作的自定义项目。
 *
 * 自定义项目用虚拟包名挂进索引，点击时由 GestureSession 映射回 GestureAction。
 * 写入统一走 IndexCustomization JSON（现有设置 DataStore，随设置备份）。
 */
@Composable
fun IndexCustomizationScreen(
    settings: AppSettings,
    onUpdate: ((IndexCustomization) -> IndexCustomization) -> Unit,
    onBack: () -> Unit,
) {
    val customization = remember(settings.customIndexJson) {
        IndexCustomizationCodec.decode(settings.customIndexJson)
    }
    var itemDraft by remember { mutableStateOf<CustomIndexItemDraft?>(null) }
    var appDraft by remember { mutableStateOf<AppIndexOverrideDraft?>(null) }
    val customItemsSectionTitle = stringResource(R.string.index_custom_items_section)
    val customEmptyText = stringResource(R.string.index_custom_empty)
    val appOverridesSectionTitle = stringResource(R.string.index_app_overrides_section)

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
                            icon = { label -> Icon(Icons.Outlined.Settings, contentDescription = label) },
                            title = stringResource(R.string.index_custom_add_item),
                            subtitle = stringResource(R.string.index_custom_add_item_desc),
                            onClick = { itemDraft = CustomIndexItemDraft() },
                        )
                    },
                )
                customization.items.forEach { item ->
                    add(
                        settingsCardScopeItem("custom-index-${item.id}") {
                            SettingNavigationRow(
                                icon = { label -> Icon(Icons.Outlined.Edit, contentDescription = label) },
                                title = item.label.ifBlank { item.actionType },
                                subtitle = buildString {
                                    append(item.actionType)
                                    if (item.payload.isNotEmpty()) {
                                        append(" · ")
                                        append(item.payload.take(80))
                                    }
                                },
                                onClick = {
                                    itemDraft = CustomIndexItemDraft(
                                        id = item.id,
                                        originalId = item.id,
                                        label = item.label,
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

        settingsLazySmallTitle(
            key = "index-app-overrides-title",
            title = appOverridesSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "index-app-overrides",
            items = buildList {
                add(
                    settingsCardScopeItem("add-app-override") {
                        SettingNavigationRow(
                            icon = { label -> Icon(Icons.Outlined.Edit, contentDescription = label) },
                            title = stringResource(R.string.index_app_override_add),
                            subtitle = stringResource(R.string.index_app_override_add_desc),
                            onClick = { appDraft = AppIndexOverrideDraft() },
                        )
                    },
                )
                customization.appOverrides.forEach { (packageName, override) ->
                    add(
                        settingsCardScopeItem("app-override-$packageName") {
                            SettingNavigationRow(
                                icon = { label -> Icon(Icons.Outlined.Edit, contentDescription = label) },
                                title = override.label?.takeIf { it.isNotBlank() } ?: packageName,
                                subtitle = packageName,
                                onClick = {
                                    appDraft = AppIndexOverrideDraft(
                                        originalPackage = packageName,
                                        packageName = packageName,
                                        label = override.label.orEmpty(),
                                        iconKey = override.iconKey,
                                    )
                                },
                            )
                        },
                    )
                }
            },
        )
    }

    val editingItem = itemDraft ?: CustomIndexItemDraft(id = "", label = "", actionType = "BACK")
        val previewType = GestureActionType.entries.firstOrNull {
            it.name.equals(editingItem.actionType.trim(), ignoreCase = true)
        }
        val itemPreviewAction = previewType?.let { type ->
            runCatching { GestureAction.from(type, editingItem.payload) }.getOrNull()
        } ?: GestureAction.Back
        MiuixAdaptiveDialog(
            show = itemDraft != null,
            title = stringResource(R.string.index_custom_item_title),
            onDismissRequest = { itemDraft = null },
            actions = buildList {
                if (editingItem.originalId != null) {
                    add(
                        MiuixDialogAction(
                            text = stringResource(R.string.index_custom_delete),
                            destructive = true,
                            onClick = {
                                val id = editingItem.originalId
                                onUpdate { current ->
                                    current.copy(items = current.items.filterNot { it.id == id })
                                }
                                itemDraft = null
                            },
                        ),
                    )
                }
                add(MiuixDialogAction(text = stringResource(R.string.cancel), onClick = { itemDraft = null }))
                add(
                    MiuixDialogAction(
                        text = stringResource(R.string.shell_panel_save),
                        primary = true,
                        onClick = {
                            val label = editingItem.label.trim()
                            val type = previewType
                            if (label.isNotEmpty() && type != null) {
                                val saved = CustomIndexItem(
                                    id = editingItem.id,
                                    label = label,
                                    actionType = type.name,
                                    payload = editingItem.payload,
                                    iconKey = editingItem.iconKey,
                                )
                                onUpdate { current ->
                                    current.copy(
                                        items = if (editingItem.originalId == null) {
                                            current.items + saved
                                        } else {
                                            current.items.map { if (it.id == saved.id) saved else it }
                                        },
                                    )
                                }
                                itemDraft = null
                            }
                        },
                    ),
                )
            },
        ) {
            Column(Modifier.fillMaxWidth()) {
                ActionIconPickerHost(
                    action = itemPreviewAction,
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
                Spacer(Modifier.height(8.dp))
                MiuixLabeledTextField(
                    value = editingItem.actionType,
                    onValueChange = { itemDraft = itemDraft?.copy(actionType = it) },
                    label = stringResource(R.string.index_custom_action_type),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                MiuixLabeledTextField(
                    value = editingItem.payload,
                    onValueChange = { itemDraft = itemDraft?.copy(payload = it) },
                    label = stringResource(R.string.index_custom_payload),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (previewType == null) {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Text(
                        text = stringResource(R.string.external_invocation_action_type_invalid),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

    val editingApp = appDraft ?: AppIndexOverrideDraft()
        val appPreviewAction = editingApp.packageName.takeIf { it.isNotBlank() }
            ?.let { GestureAction.LaunchApp(it) }
            ?: GestureAction.Back
        MiuixAdaptiveDialog(
            show = appDraft != null,
            title = stringResource(R.string.index_app_override_title),
            onDismissRequest = { appDraft = null },
            actions = buildList {
                if (editingApp.originalPackage != null) {
                    add(
                        MiuixDialogAction(
                            text = stringResource(R.string.index_custom_delete),
                            destructive = true,
                            onClick = {
                                val pkg = editingApp.originalPackage
                                onUpdate { current ->
                                    current.copy(appOverrides = current.appOverrides - pkg)
                                }
                                appDraft = null
                            },
                        ),
                    )
                }
                add(MiuixDialogAction(text = stringResource(R.string.cancel), onClick = { appDraft = null }))
                add(
                    MiuixDialogAction(
                        text = stringResource(R.string.shell_panel_save),
                        primary = true,
                        onClick = {
                            val pkg = editingApp.packageName.trim()
                            if (pkg.isNotEmpty()) {
                                val newOverride = IndexAppOverride(
                                    label = editingApp.label.trim().takeIf { it.isNotEmpty() },
                                    iconKey = editingApp.iconKey,
                                )
                                onUpdate { current ->
                                    val oldPkg = editingApp.originalPackage
                                    val map = current.appOverrides.toMutableMap()
                                    if (oldPkg != null && oldPkg != pkg) map.remove(oldPkg)
                                    if (newOverride.label == null && newOverride.iconKey == null) {
                                        map.remove(pkg)
                                    } else {
                                        map[pkg] = newOverride
                                    }
                                    current.copy(appOverrides = map)
                                }
                                appDraft = null
                            }
                        },
                    ),
                )
            },
        ) {
            Column(Modifier.fillMaxWidth()) {
                ActionIconPickerHost(
                    action = appPreviewAction,
                    iconKey = editingApp.iconKey,
                    sizeDp = 44,
                    storageKey = "index-app:${editingApp.originalPackage ?: editingApp.packageName.ifBlank { "draft" }}",
                    onIconChange = { key -> appDraft = appDraft?.copy(iconKey = key) },
                )
                Spacer(Modifier.height(12.dp))
                MiuixLabeledTextField(
                    value = editingApp.packageName,
                    onValueChange = { appDraft = appDraft?.copy(packageName = it) },
                    label = stringResource(R.string.index_app_override_package),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                MiuixLabeledTextField(
                    value = editingApp.label,
                    onValueChange = { appDraft = appDraft?.copy(label = it) },
                    label = stringResource(R.string.index_app_override_label),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        }
}
