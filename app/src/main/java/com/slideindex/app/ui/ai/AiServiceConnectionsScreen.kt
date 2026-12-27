package com.slideindex.app.ui.ai

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ai.AiConnection
import com.slideindex.app.ai.AiServiceClient
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AiServiceConnectionsScreen(
    onBack: () -> Unit,
    onOpenConnection: (String?) -> Unit,
) {
    val context = LocalContext.current
    var connections by remember { mutableStateOf(AiServiceStore.loadConnections(context)) }
    LifecycleResumeEffect(Unit) {
        connections = AiServiceStore.loadConnections(context)
        onPauseOrDispose { }
    }
    val title = stringResource(R.string.ai_service_models_title)
    val section = stringResource(R.string.ai_models_saved_section)
    val empty = stringResource(R.string.ai_models_empty)
    val missingKey = stringResource(R.string.ai_models_missing_key)
    val configured = stringResource(R.string.ai_models_configured)
    val addLabel = stringResource(R.string.ai_connection_new_title)

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        actions = {
            MiuixTopBarIconButton(onClick = { onOpenConnection(null) }) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Add.at(305f),
                    contentDescription = addLabel,
                )
            }
        },
    ) {
        item(key = "ai-models-section") {
            Text(
                text = section,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            )
        }
        if (connections.isEmpty()) {
            item(key = "ai-models-empty") {
                CardSegment(isFirst = true, isLast = true, insidePadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
                    Text(
                        text = empty,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        } else {
            groupedCardItems(
                keyPrefix = "ai-models",
                items = connections.map { connection ->
                    settingsCardScopeItem("ai-model-${connection.id}") {
                        SettingNavigationRow(
                            icon = { label ->
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Settings.at(305f),
                                    contentDescription = label,
                                )
                            },
                            title = connection.name,
                            subtitle = if (connection.hasRequiredCredentials) configured else missingKey,
                            onClick = { onOpenConnection(connection.id) },
                        )
                    }
                },
            )
        }
        item(key = "ai-models-bottom") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun AiServiceConnectionEditScreen(
    connectionId: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existing = remember(connectionId) {
        if (connectionId == null) null else AiServiceStore.connectionById(context, connectionId)
    }
    var name by remember(connectionId) { mutableStateOf(existing?.name.orEmpty()) }
    var baseUrl by remember(connectionId) { mutableStateOf(existing?.baseUrl.orEmpty()) }
    var apiKey by remember(connectionId) { mutableStateOf(existing?.apiKey.orEmpty()) }
    var showKey by remember { mutableStateOf(false) }
    var selectedModels by remember(connectionId) { mutableStateOf(existing?.selectedModels.orEmpty()) }
    var extraModels by remember(connectionId) { mutableStateOf(existing?.extraModels.orEmpty()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var pickerModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetching by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var extraModelPicker by remember { mutableStateOf(false) }
    var extraModelInput by remember(connectionId) {
        mutableStateOf(existing?.extraModels?.firstOrNull().orEmpty())
    }
    var deleteConfirm by remember { mutableStateOf(false) }

    val title = stringResource(
        if (connectionId == null) R.string.ai_connection_new_title else R.string.ai_connection_edit_title,
    )
    val configSection = stringResource(R.string.ai_connection_section_config)
    val nameLabel = stringResource(R.string.ai_connection_name)
    val baseUrlLabel = stringResource(R.string.ai_connection_base_url)
    val apiKeyLabel = stringResource(R.string.ai_connection_api_key)
    val extraModelsLabel = stringResource(R.string.ai_connection_extra_model)
    val extraModelsDialogTitle = stringResource(R.string.ai_connection_extra_model_dialog_title)
    val extraModelsHint = stringResource(R.string.ai_connection_extra_model_hint)
    val visionHint = stringResource(R.string.ai_connection_vision_hint)
    val fetchModelsLabel = stringResource(R.string.ai_connection_fetch_models)
    val selectedCountLabel = stringResource(R.string.ai_connection_selected_count)
    val testLabel = stringResource(R.string.ai_connection_test)
    val saveLabel = stringResource(R.string.ai_connection_save)
    val deleteLabel = stringResource(R.string.ai_connection_delete)
    val deleteConfirmTitle = stringResource(R.string.ai_connection_delete_confirm)
    val deleteConfirmDesc = stringResource(R.string.ai_connection_delete_confirm_desc)
    val testingLabel = stringResource(R.string.ai_connection_testing)
    val pickerTitle = stringResource(R.string.ai_model_picker_title)
    val pickerDesc = stringResource(R.string.ai_model_picker_desc)
    val pickerSearch = stringResource(R.string.ai_model_picker_search)
    val pickerAvailable = stringResource(R.string.ai_model_picker_available)
    val pickerSelected = stringResource(R.string.ai_model_picker_selected)
    val pickerSelectCurrent = stringResource(R.string.ai_model_picker_select_current)
    val pickerClear = stringResource(R.string.ai_model_picker_clear)
    val pickerCancel = stringResource(R.string.ai_model_picker_cancel)
    val pickerConfirm = stringResource(R.string.ai_model_picker_confirm)
    val pickerEmpty = stringResource(R.string.ai_model_picker_empty)
    val extraFetchFirst = stringResource(R.string.ai_connection_fetch_first)
    val loadFailed = stringResource(R.string.ai_connection_load_failed)
    val testOk = stringResource(R.string.ai_connection_test_ok)
    val testFail = stringResource(R.string.ai_connection_test_fail)
    val requiredName = stringResource(R.string.ai_connection_required_name)
    val requiredUrl = stringResource(R.string.ai_connection_required_url)
    val savedLabel = stringResource(R.string.ai_connection_saved)
    val deleteLabelShort = stringResource(R.string.ai_connection_delete)

    val save = {
        if (name.trim().isBlank()) {
            Toast.makeText(context, requiredName, Toast.LENGTH_SHORT).show()
        } else if (baseUrl.trim().isBlank()) {
            Toast.makeText(context, requiredUrl, Toast.LENGTH_SHORT).show()
        } else {
            val extra = (extraModels + extraModelInput.trim())
                .map { it.trim() }
                .filter { it.isNotBlank() && it !in selectedModels }
                .distinct()
            val connection = AiConnection(
                id = existing?.id ?: AiServiceStore.newId(),
                name = name.trim(),
                baseUrl = baseUrl.trim(),
                apiKey = apiKey.trim(),
                selectedModels = selectedModels.distinct(),
                extraModels = extra,
            )
            AiServiceStore.upsertConnection(context, connection)
            Toast.makeText(context, savedLabel, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        actions = {
            if (existing != null) {
                MiuixTopBarIconButton(onClick = { deleteConfirm = true }) {
                    MiuixSymbolIcon(
                        icon = MiuixIcons.Symbol.Delete.at(305f),
                        contentDescription = deleteLabel,
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }
        },
    ) {
        item(key = "ai-connection-section") {
            Text(
                text = configSection,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            )
        }
        item(key = "ai-connection-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiuixLabeledTextField(value = name, onValueChange = { name = it }, label = nameLabel)
                    MiuixLabeledTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = baseUrlLabel)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(apiKeyLabel) },
                        singleLine = true,
                        visualTransformation = if (showKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            MiuixTopBarIconButton(onClick = { showKey = !showKey }) {
                                MiuixSymbolIcon(
                                    icon = (if (showKey) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.Show).at(305f),
                                    contentDescription = apiKeyLabel,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = extraModelInput,
                        onValueChange = { extraModelInput = it },
                        label = extraModelsLabel,
                        trailingIcon = {
                            MiuixTopBarIconButton(onClick = { extraModelPicker = true }) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = extraModelsLabel,
                                )
                            }
                        },
                    )
                    Text(
                        text = visionHint,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                    Button(
                        onClick = {
                            if (baseUrl.trim().isBlank()) {
                                Toast.makeText(context, requiredUrl, Toast.LENGTH_SHORT).show()
                            } else if (fetching) {
                                Unit
                            } else {
                                fetching = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        AiServiceClient.fetchModels(baseUrl, apiKey)
                                    }
                                    fetching = false
                                    when (result) {
                                        is AiServiceResult.Success -> {
                                            pickerModels = result.value
                                            pickerOpen = true
                                        }
                                        is AiServiceResult.Failure ->
                                            Toast.makeText(
                                                context,
                                                loadFailed.format(result.message),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        if (fetching) {
                            CircularProgressIndicator(modifier = Modifier.height(16.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("$fetchModelsLabel · ${selectedCountLabel.format(selectedModels.size)}")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                if (testing) return@Button
                                testing = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        AiServiceClient.testConnection(baseUrl, apiKey)
                                    }
                                    testing = false
                                    val text = when (result) {
                                        is AiServiceResult.Success -> testOk.format(result.value)
                                        is AiServiceResult.Failure -> testFail.format(result.message)
                                    }
                                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(),
                        ) {
                            Text(if (testing) testingLabel else testLabel)
                        }
                        Button(
                            onClick = save,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(saveLabel)
                        }
                    }
                }
            }
        }
        item(key = "ai-connection-bottom") { Spacer(Modifier.height(24.dp)) }
    }

    if (pickerOpen) {
        val allModels = remember(pickerModels, extraModels) { (pickerModels + extraModels).distinct().sorted() }
        var query by remember { mutableStateOf("") }
        var selected by remember(selectedModels) { mutableStateOf(selectedModels.toSet()) }
        val visible = remember(allModels, query) {
            if (query.isBlank()) allModels else allModels.filter { it.contains(query, ignoreCase = true) }
        }
        MiuixBottomSheet(
            show = pickerOpen,
            onDismissRequest = { pickerOpen = false },
            title = pickerTitle,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = pickerDesc,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                MiuixLabeledTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = pickerSearch,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = pickerAvailable.format(allModels.size),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { selected = selected + visible },
                        colors = ButtonDefaults.buttonColors(),
                    ) { Text(pickerSelectCurrent) }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { selected = emptySet() },
                        colors = ButtonDefaults.buttonColors(),
                    ) { Text(pickerClear) }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                ) {
                    items(visible) { model ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selected = if (model in selected) selected - model else selected + model }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = model,
                                style = MiuixTheme.textStyles.body2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Checkbox(
                                checked = model in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + model else selected - model
                                },
                            )
                        }
                    }
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                text = pickerEmpty,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { pickerOpen = false },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(),
                    ) { Text(pickerCancel) }
                    Button(
                        onClick = {
                            selectedModels = selected.toList()
                            pickerOpen = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) { Text(pickerConfirm.format(selected.size)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    MiuixBottomSheet(
        show = extraModelPicker,
        onDismissRequest = { extraModelPicker = false },
        title = extraModelsDialogTitle,
        insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
    ) {
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            if (pickerModels.isEmpty()) {
                item {
                    Text(
                        text = extraFetchFirst,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(pickerModels) { model ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            extraModelInput = model
                            extraModelPicker = false
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = model,
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier.weight(1f),
                    )
                    RadioButton(
                        selected = extraModelInput == model,
                        onClick = {
                            extraModelInput = model
                            extraModelPicker = false
                        },
                    )
                }
            }
        }
    }

    MiuixAdaptiveDialog(
            onDismissRequest = { deleteConfirm = false },
            show = deleteConfirm,
            title = deleteConfirmTitle,
            summary = deleteConfirmDesc,
            actions = listOf(
                MiuixDialogAction(pickerCancel, { deleteConfirm = false }),
                MiuixDialogAction(
                    deleteLabelShort,
                    onClick = {
                        existing?.let { AiServiceStore.deleteConnection(context, it.id) }
                        deleteConfirm = false
                        onBack()
                    },
                    destructive = true,
                ),
            ),
        ) {}
}
