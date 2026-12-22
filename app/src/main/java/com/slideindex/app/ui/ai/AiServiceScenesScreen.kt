package com.slideindex.app.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ai.AiItemMode
import com.slideindex.app.ai.AiScene
import com.slideindex.app.ai.AiServiceClient
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ai.AiTimeRule
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AiServiceScenesScreen(
    onBack: () -> Unit,
    onOpenScene: (String?) -> Unit,
) {
    val context = LocalContext.current
    var scenes by remember { mutableStateOf(AiServiceStore.loadScenes(context)) }
    LifecycleResumeEffect(Unit) {
        scenes = AiServiceStore.loadScenes(context)
        onPauseOrDispose { }
    }
    val title = stringResource(R.string.ai_scenes_title)
    val section = stringResource(R.string.ai_scenes_section)
    val addLabel = stringResource(R.string.ai_scenes_add)
    val typeCount = stringResource(R.string.ai_scenes_builtin_count)

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        floatingActionButton = {
            FloatingActionButton(onClick = { onOpenScene(null) }) {
                Icon(Icons.Filled.Add, contentDescription = addLabel)
            }
        },
    ) {
        settingsLazySmallTitle(key = "ai-scenes-section", title = section)
        groupedCardItems(
            keyPrefix = "ai-scenes",
            items = scenes.map { scene ->
                settingsCardScopeItem("ai-scene-${scene.id}") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.File.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = scene.name,
                        subtitle = if (scene.builtIn) {
                            typeCount.format(scene.typeNames.split('、', ',', '，').count { it.isNotBlank() })
                        } else {
                            scene.typeNames.ifBlank { scene.extractionPrompt.take(40) }
                        },
                        trailingContent = {
                            Switch(
                                checked = scene.enabled,
                                onCheckedChange = { checked ->
                                    val updated = scene.copy(enabled = checked)
                                    AiServiceStore.upsertScene(context, updated)
                                    scenes = scenes.map { if (it.id == scene.id) updated else it }
                                },
                            )
                        },
                        onClick = { onOpenScene(scene.id) },
                    )
                }
            },
        )
        item(key = "ai-scenes-bottom") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun AiServiceSceneEditScreen(
    sceneId: String?,
    initialInput: String? = null,
    initialOutput: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val original = remember(sceneId) { sceneId?.let { id ->
        AiServiceStore.loadScenes(context).firstOrNull { it.id == id }
    } }
    var currentId by remember(sceneId) { mutableStateOf(original?.id) }
    var builtIn by remember(sceneId) { mutableStateOf(original?.builtIn ?: false) }
    var name by remember(sceneId) { mutableStateOf(original?.name.orEmpty()) }
    var prompt by remember(sceneId) { mutableStateOf(original?.extractionPrompt.orEmpty()) }
    var typeNames by remember(sceneId) { mutableStateOf(original?.typeNames.orEmpty()) }
    var timeRule by remember(sceneId) { mutableStateOf(original?.timeRule ?: AiTimeRule.NONE) }
    var itemMode by remember(sceneId) { mutableStateOf(original?.itemMode ?: AiItemMode.MERGE) }
    var pinTodo by remember(sceneId) { mutableStateOf(original?.pinTodo ?: true) }
    var exampleInput by remember(sceneId, initialInput) {
        mutableStateOf(original?.exampleInput ?: initialInput.orEmpty())
    }
    var exampleOutput by remember(sceneId, initialOutput) {
        mutableStateOf(original?.exampleOutput ?: initialOutput.orEmpty())
    }
    var enabled by remember(sceneId) { mutableStateOf(original?.enabled ?: true) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }

    val title = stringResource(
        if (builtIn) R.string.ai_scene_edit_builtin_title else R.string.ai_scene_edit_new_title,
    )
    val basicSection = stringResource(R.string.ai_scene_section_basic)
    val nameLabel = stringResource(R.string.ai_scene_name)
    val promptLabel = stringResource(R.string.ai_scene_prompt)
    val typeNamesLabel = stringResource(R.string.ai_scene_type_names)
    val runtimeSection = stringResource(R.string.ai_scene_section_runtime)
    val timeRuleLabel = stringResource(R.string.ai_scene_time_rule)
    val itemModeLabel = stringResource(R.string.ai_scene_item_mode)
    val pinLabel = stringResource(R.string.ai_scene_pin_todo)
    val pinSub = stringResource(R.string.ai_scene_pin_todo_sub)
    val exampleSection = stringResource(R.string.ai_scene_section_example)
    val exampleInputLabel = stringResource(R.string.ai_scene_example_input)
    val exampleOutputLabel = stringResource(R.string.ai_scene_example_output)
    val testExample = stringResource(R.string.ai_scene_test_example)
    val duplicateLabel = stringResource(R.string.ai_scene_duplicate)
    val duplicateSub = stringResource(R.string.ai_scene_duplicate_sub)
    val saveLabel = stringResource(R.string.ai_scene_save)
    val deleteLabel = stringResource(R.string.ai_scene_delete)
    val copyJsonLabel = stringResource(R.string.ai_scene_copy_json)
    val copyJsonSub = stringResource(R.string.ai_scene_copy_json_sub)
    val copiedLabel = stringResource(R.string.ai_recognition_copied)
    val testingLabel = stringResource(R.string.ai_scene_testing)
    val testResultLabel = stringResource(R.string.ai_scene_test_result)
    val requiredName = stringResource(R.string.ai_scene_required_name)
    val requiredPrompt = stringResource(R.string.ai_scene_required_prompt)
    val noConnection = stringResource(R.string.ai_recognition_no_connection)
    val noModel = stringResource(R.string.ai_recognition_no_model)
    val errorTemplate = stringResource(R.string.ai_recognition_error)
    val pickerCancel = stringResource(R.string.ai_model_picker_cancel)
    val operationTitle = stringResource(R.string.ai_scene_operation)
    val deleteConfirmTitle = stringResource(R.string.ai_scene_delete_confirm)
    val defaultSceneName = stringResource(R.string.ai_scene_default_name)
    val copySuffix = stringResource(R.string.ai_scene_copy_suffix)
    val deleteConfirmDesc = stringResource(R.string.ai_connection_delete_confirm_desc)
    val timeRules = listOf(
        stringResource(R.string.ai_scene_time_rule_direct),
        stringResource(R.string.ai_scene_time_rule_relative),
        stringResource(R.string.ai_scene_time_rule_none),
    )
    val itemModes = listOf(
        stringResource(R.string.ai_scene_item_mode_split),
        stringResource(R.string.ai_scene_item_mode_merge),
    )

    val saveScene = {
        if (name.trim().isBlank()) {
            Toast.makeText(context, requiredName, Toast.LENGTH_SHORT).show()
        } else if (prompt.trim().isBlank()) {
            Toast.makeText(context, requiredPrompt, Toast.LENGTH_SHORT).show()
        } else {
            val id = currentId ?: AiServiceStore.newId()
            val scene = AiScene(
                id = id,
                name = name.trim(),
                extractionPrompt = prompt.trim(),
                typeNames = typeNames.trim(),
                timeRule = timeRule,
                itemMode = itemMode,
                pinTodo = pinTodo,
                enabled = enabled,
                builtIn = builtIn,
                exampleInput = exampleInput,
                exampleOutput = exampleOutput,
            )
            AiServiceStore.upsertScene(context, scene)
            currentId = id
            onBack()
        }
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        actions = {
            if (currentId != null && !builtIn) {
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
        settingsLazySmallTitle(key = "ai-scene-basic", title = basicSection)
        item(key = "ai-scene-basic-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiuixLabeledTextField(value = name, onValueChange = { name = it }, label = nameLabel)
                    MiuixLabeledTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = promptLabel,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 10,
                    )
                    MiuixLabeledTextField(
                        value = typeNames,
                        onValueChange = { typeNames = it },
                        label = typeNamesLabel,
                    )
                }
            }
        }
        settingsLazySmallTitle(key = "ai-scene-runtime", title = runtimeSection)
        groupedCardItems(
            keyPrefix = "ai-scene-runtime",
            items = listOf(
                settingsCardScopeItem("ai-scene-time-rule") {
                    SettingDropdownRow(
                        title = timeRuleLabel,
                        items = timeRules,
                        selectedIndex = timeRule.ordinal,
                        onSelectedIndexChange = { timeRule = AiTimeRule.entries[it] },
                    )
                },
                settingsCardScopeItem("ai-scene-item-mode") {
                    SettingDropdownRow(
                        title = itemModeLabel,
                        items = itemModes,
                        selectedIndex = itemMode.ordinal,
                        onSelectedIndexChange = { itemMode = AiItemMode.entries[it] },
                    )
                },
                settingsCardScopeItem("ai-scene-pin") {
                    SettingSwitchRow(
                        title = pinLabel,
                        subtitle = pinSub,
                        checked = pinTodo,
                        enabled = true,
                        onCheckedChange = { pinTodo = it },
                    )
                },
            ),
        )
        settingsLazySmallTitle(key = "ai-scene-example", title = exampleSection)
        item(key = "ai-scene-example-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiuixLabeledTextField(
                        value = exampleInput,
                        onValueChange = { exampleInput = it },
                        label = exampleInputLabel,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = exampleOutput,
                        onValueChange = { exampleOutput = it },
                        label = exampleOutputLabel,
                        singleLine = false,
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (testing) return@Button
                            val settings = AiServiceStore.loadRecognitionSettings(context)
                            val connection = settings.connectionId?.let {
                                AiServiceStore.connectionById(context, it)
                            }
                            if (connection == null) {
                                Toast.makeText(context, noConnection, Toast.LENGTH_SHORT).show()
                            } else if (settings.model.isBlank()) {
                                Toast.makeText(context, noModel, Toast.LENGTH_SHORT).show()
                            } else if (exampleInput.isBlank()) {
                                Toast.makeText(context, exampleInputLabel, Toast.LENGTH_SHORT).show()
                            } else {
                                testing = true
                                scope.launch {
                                    val scene = AiScene(
                                        id = currentId ?: "draft",
                                        name = name,
                                        extractionPrompt = prompt,
                                        typeNames = typeNames,
                                        timeRule = timeRule,
                                        itemMode = itemMode,
                                        pinTodo = pinTodo,
                                        enabled = enabled,
                                        builtIn = builtIn,
                                    )
                                    val outcome = withContext(Dispatchers.IO) {
                                        AiServiceClient.recognize(
                                            baseUrl = connection.baseUrl,
                                            apiKey = connection.apiKey,
                                            model = settings.model,
                                            scene = scene,
                                            input = exampleInput,
                                            imageDataUrl = null,
                                        )
                                    }
                                    testing = false
                                    testResult = when (outcome) {
                                        is AiServiceResult.Success -> outcome.value
                                        is AiServiceResult.Failure -> errorTemplate.format(outcome.message)
                                    }
                                }
                            }
                        },
                        enabled = !testing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (testing) {
                            CircularProgressIndicator(modifier = Modifier.height(16.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (testing) testingLabel else testExample)
                    }
                }
            }
        }
        if (testResult != null) {
            settingsLazySmallTitle(key = "ai-scene-test-result-title", title = testResultLabel)
            item(key = "ai-scene-test-result") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    Text(testResult.orEmpty(), style = MiuixTheme.textStyles.body2)
                }
            }
        }
        settingsLazySmallTitle(key = "ai-scene-operation", title = operationTitle)
        groupedCardItems(
            keyPrefix = "ai-scene-operation",
            items = listOf(
                settingsCardScopeItem("ai-scene-copy-json") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Copy.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = copyJsonLabel,
                        subtitle = copyJsonSub,
                        onClick = {
                            val obj = JSONObject()
                                .put("name", name)
                                .put("extractionPrompt", prompt)
                                .put("typeNames", typeNames)
                                .put("timeRule", timeRule.name)
                                .put("itemMode", itemMode.name)
                                .put("pinTodo", pinTodo)
                                .put("enabled", enabled)
                                .put("exampleInput", exampleInput)
                                .put("exampleOutput", exampleOutput)
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("ai_scene", obj.toString(2)),
                            )
                            Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
                        },
                    )
                },
                settingsCardScopeItem("ai-scene-duplicate") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Copy.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = duplicateLabel,
                        subtitle = duplicateSub,
                        onClick = {
                            val id = AiServiceStore.newId()
                            val copy = AiScene(
                                id = id,
                                name = (name.trim().ifBlank { defaultSceneName }) + copySuffix,
                                extractionPrompt = prompt,
                                typeNames = typeNames,
                                timeRule = timeRule,
                                itemMode = itemMode,
                                pinTodo = pinTodo,
                                enabled = enabled,
                                builtIn = false,
                                exampleInput = exampleInput,
                                exampleOutput = exampleOutput,
                            )
                            AiServiceStore.upsertScene(context, copy)
                            currentId = id
                            builtIn = false
                            name = copy.name
                        },
                    )
                },
                settingsCardScopeItem("ai-scene-save") {
                    Button(
                        onClick = { saveScene() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(saveLabel)
                    }
                },
            ),
        )
        item(key = "ai-scene-bottom") { Spacer(Modifier.height(24.dp)) }
    }

    MiuixAdaptiveDialog(
            onDismissRequest = { deleteConfirm = false },
            show = deleteConfirm,
            title = deleteConfirmTitle,
            summary = deleteConfirmDesc,
            actions = listOf(
                MiuixDialogAction(pickerCancel, { deleteConfirm = false }),
                MiuixDialogAction(
                    deleteLabel,
                    onClick = {
                        currentId?.let { AiServiceStore.deleteScene(context, it) }
                        deleteConfirm = false
                        onBack()
                    },
                    destructive = true,
                ),
            ),
        ) {}
}
