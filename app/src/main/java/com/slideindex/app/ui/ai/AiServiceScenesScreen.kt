package com.slideindex.app.ui.ai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.ui.IconFontCatalog
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ai.AiItemMode
import com.slideindex.app.ai.AiScene
import com.slideindex.app.ai.AiSceneExample
import com.slideindex.app.ai.AiSceneType
import com.slideindex.app.ai.AiServiceClient
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ai.AiTimeRule
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import com.slideindex.app.ui.SymbolsIcon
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
    var showFabMenu by remember { mutableStateOf(false) }
    var showManualImport by remember { mutableStateOf(false) }
    var manualJson by remember { mutableStateOf("") }
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val importClipboardScene = {
        val raw = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        val scene = raw?.let { parseSceneJson(context, it) }
        if (scene != null) {
            AiServiceStore.upsertScene(context, scene)
            scenes = AiServiceStore.loadScenes(context)
            onOpenScene(scene.id)
        } else {
            Toast.makeText(context, context.getString(R.string.ai_scenes_import_failed), Toast.LENGTH_SHORT).show()
        }
    }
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
            Box {
                if (showFabMenu) {
                    val density = LocalDensity.current
                    Popup(
                        alignment = Alignment.BottomEnd,
                        offset = IntOffset(0, -with(density) { 84.dp.roundToPx() }),
                        onDismissRequest = { showFabMenu = false },
                        properties = PopupProperties(focusable = true),
                    ) {
                        Column(
                            modifier = Modifier
                                .width(190.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(vertical = 6.dp),
                        ) {
                            listOf(
                                addLabel to {
                                    showFabMenu = false
                                    onOpenScene(null)
                                },
                                stringResource(R.string.ai_scenes_menu_clipboard) to {
                                    showFabMenu = false
                                    importClipboardScene()
                                },
                                stringResource(R.string.ai_scenes_menu_manual) to {
                                    showFabMenu = false
                                    manualJson = ""
                                    showManualImport = true
                                },
                            ).forEach { (label, action) ->
                                Text(
                                    text = label,
                                    style = MiuixTheme.textStyles.body2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = action)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
                FloatingActionButton(onClick = { showFabMenu = !showFabMenu }) {
                    Icon(
                        imageVector = if (showFabMenu) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = addLabel,
                    )
                }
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
                            SceneIconVisual(
                                icon = scene.icon,
                                contentDescription = label,
                                iconSize = 20.dp,
                            )
                        },
                        title = scene.name,
                        subtitle = if (scene.builtin) {
                            typeCount.format(scene.types.size)
                        } else {
                            scene.types.joinToString("、") { it.id }.ifBlank { scene.promptFragment.take(40) } // i18n-ignore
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
    if (showManualImport) {
        MiuixAdaptiveDialog(
            onDismissRequest = { showManualImport = false },
            show = showManualImport,
            title = stringResource(R.string.ai_scenes_manual_import_title),
            actions = listOf(
                MiuixDialogAction(stringResource(R.string.ai_model_picker_cancel), { showManualImport = false }),
                MiuixDialogAction(
                    stringResource(R.string.ai_scenes_import_action),
                    onClick = {
                        val scene = parseSceneJson(context, manualJson)
                        if (scene != null) {
                            AiServiceStore.upsertScene(context, scene)
                            scenes = AiServiceStore.loadScenes(context)
                            showManualImport = false
                            onOpenScene(scene.id)
                        } else {
                            Toast.makeText(context, context.getString(R.string.ai_scenes_import_failed), Toast.LENGTH_SHORT).show()
                        }
                    },
                    primary = true,
                ),
            ),
        ) {
            MiuixLabeledTextField(
                value = manualJson,
                onValueChange = { manualJson = it },
                label = stringResource(R.string.ai_scenes_manual_import_hint),
                singleLine = false,
                minLines = 6,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
    var builtin by remember(sceneId) { mutableStateOf(original?.builtin ?: false) }
    var name by remember(sceneId) { mutableStateOf(original?.name.orEmpty()) }
    var promptFragment by remember(sceneId) { mutableStateOf(original?.promptFragment.orEmpty()) }
    var types by remember(sceneId) {
        mutableStateOf(original?.types?.joinToString("、") { it.id }.orEmpty()) // i18n-ignore
    }
    var timeRule by remember(sceneId) { mutableStateOf(original?.timeRule ?: AiTimeRule.NONE) }
    var leadMinutesText by remember(sceneId) {
        mutableStateOf((original?.leadMinutes ?: 10).toString())
    }
    var showTimeRuleSheet by remember { mutableStateOf(false) }
    var icon by remember(sceneId) { mutableStateOf(original?.icon) }
    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = result.data?.getStringExtra(
                com.slideindex.app.service.IconLibraryPickerTrampolineActivity.EXTRA_PICKED_KEY,
            )
            if (!picked.isNullOrBlank()) icon = picked
        }
    }
    var itemMode by remember(sceneId) { mutableStateOf(original?.itemMode ?: AiItemMode.MULTI) }
    var pinned by remember(sceneId) { mutableStateOf(original?.pinned ?: true) }
    var exampleInput by remember(sceneId, initialInput) {
        mutableStateOf(original?.examples?.firstOrNull()?.input ?: initialInput.orEmpty())
    }
    var exampleOutput by remember(sceneId, initialOutput) {
        mutableStateOf(original?.examples?.firstOrNull()?.output ?: initialOutput.orEmpty())
    }
    var enabled by remember(sceneId) { mutableStateOf(original?.enabled ?: true) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }

    val title = stringResource(
        if (builtin) R.string.ai_scene_edit_builtin_title else R.string.ai_scene_edit_new_title,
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
    val timeRuleLabels = mapOf(
        AiTimeRule.NONE to stringResource(R.string.ai_scene_time_rule_none),
        AiTimeRule.DIRECT to stringResource(R.string.ai_scene_time_rule_direct),
        AiTimeRule.LEAD to stringResource(R.string.ai_scene_time_rule_relative),
    )
    val timeRuleOptions = listOf(AiTimeRule.NONE, AiTimeRule.DIRECT, AiTimeRule.LEAD)
    val leadMinutesLabel = stringResource(R.string.ai_scene_advance_minutes)
    val leadMinutes = leadMinutesText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 10
    val itemModes = listOf(
        stringResource(R.string.ai_scene_item_mode_split),
        stringResource(R.string.ai_scene_item_mode_merge),
    )

    val saveScene = {
        if (name.trim().isBlank()) {
            Toast.makeText(context, requiredName, Toast.LENGTH_SHORT).show()
        } else if (promptFragment.trim().isBlank()) {
            Toast.makeText(context, requiredPrompt, Toast.LENGTH_SHORT).show()
        } else {
            val id = currentId ?: AiServiceStore.newId()
            val scene = AiScene(
                id = id,
                name = name.trim(),
                version = original?.version ?: 1,
                promptFragment = promptFragment.trim(),
                types = parseSceneTypes(types, original?.types.orEmpty()),
                timeRule = timeRule,
                leadMinutes = leadMinutes,
                itemMode = itemMode,
                pinned = pinned,
                examples = listOf(AiSceneExample(exampleInput, exampleOutput)),
                updatedAt = System.currentTimeMillis(),
                enabled = enabled,
                builtin = builtin,
                icon = icon,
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
            if (currentId != null && !builtin) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (builtin) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                SceneIconSettingVisual(icon, nameLabel, 26.dp)
                            }
                        } else {
                            SceneIconPicker(
                                icon = icon,
                                onPickIcon = {
                                    iconPicker.launch(
                                        com.slideindex.app.service.IconLibraryPickerTrampolineActivity
                                            .createIntent(context, icon),
                                    )
                                },
                                onRemoveIcon = { icon = null },
                                modifier = Modifier.width(58.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (builtin) {
                                ReadonlyInfoField(label = nameLabel, value = name)
                            } else {
                                MiuixLabeledTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = nameLabel,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    if (builtin) {
                        ReadonlyInfoField(label = promptLabel, value = promptFragment)
                        ReadonlyInfoField(label = typeNamesLabel, value = types)
                    } else {
                        MiuixLabeledTextField(
                            value = promptFragment,
                            onValueChange = { promptFragment = it },
                            label = promptLabel,
                            singleLine = false,
                            minLines = 4,
                            maxLines = 10,
                        )
                        MiuixLabeledTextField(
                            value = types,
                            onValueChange = { types = it },
                            label = typeNamesLabel,
                        )
                    }
                }
            }
        }
        settingsLazySmallTitle(key = "ai-scene-runtime", title = runtimeSection)
        groupedCardItems(
            keyPrefix = "ai-scene-runtime",
            items = buildList {
                add(settingsCardScopeItem("ai-scene-time-rule") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.File.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = timeRuleLabel,
                        subtitle = timeRuleLabels[timeRule].orEmpty(),
                        onClick = { showTimeRuleSheet = true },
                    )
                })
                if (timeRule == AiTimeRule.LEAD) {
                    add(settingsCardScopeItem("ai-scene-advance-minutes") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            MiuixLabeledTextField(
                                value = leadMinutesText,
                                onValueChange = { value ->
                                    if (value.isEmpty() || value.all { it.isDigit() }) {
                                        leadMinutesText = value
                                    }
                                },
                                label = leadMinutesLabel,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    })
                }
                add(settingsCardScopeItem("ai-scene-item-mode") {
                    SettingDropdownRow(
                        title = itemModeLabel,
                        items = itemModes,
                        selectedIndex = itemMode.ordinal,
                        onSelectedIndexChange = { itemMode = AiItemMode.entries[it] },
                    )
                })
                add(settingsCardScopeItem("ai-scene-pin") {
                    SettingSwitchRow(
                        title = pinLabel,
                        subtitle = pinSub,
                        checked = pinned,
                        enabled = true,
                        onCheckedChange = { pinned = it },
                    )
                })
            },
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
                                        version = original?.version ?: 1,
                                        promptFragment = promptFragment,
                                        types = parseSceneTypes(types, original?.types.orEmpty()),
                                        timeRule = timeRule,
                                        leadMinutes = leadMinutes,
                                        itemMode = itemMode,
                                        pinned = pinned,
                                        examples = listOf(AiSceneExample(exampleInput, exampleOutput)),
                                        updatedAt = System.currentTimeMillis(),
                                        enabled = enabled,
                                        builtin = builtin,
                                        icon = icon,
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
                            val obj = AiServiceStore.sceneToJson(
                                AiScene(
                                    id = currentId ?: AiServiceStore.newId(),
                                    name = name,
                                    version = original?.version ?: 1,
                                    promptFragment = promptFragment,
                                    types = parseSceneTypes(types, original?.types.orEmpty()),
                                    timeRule = timeRule,
                                    leadMinutes = leadMinutes,
                                    itemMode = itemMode,
                                    pinned = pinned,
                                    examples = listOf(AiSceneExample(exampleInput, exampleOutput)),
                                    updatedAt = System.currentTimeMillis(),
                                    enabled = enabled,
                                    builtin = builtin,
                                    icon = icon,
                                ),
                            )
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
                                version = original?.version ?: 1,
                                promptFragment = promptFragment,
                                types = parseSceneTypes(types, original?.types.orEmpty()),
                                timeRule = timeRule,
                                leadMinutes = leadMinutes,
                                itemMode = itemMode,
                                pinned = pinned,
                                examples = listOf(AiSceneExample(exampleInput, exampleOutput)),
                                updatedAt = System.currentTimeMillis(),
                                enabled = enabled,
                                builtin = false,
                                icon = icon,
                            )
                            AiServiceStore.upsertScene(context, copy)
                            currentId = id
                            builtin = false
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

    MiuixBottomSheet(
        show = showTimeRuleSheet,
        onDismissRequest = { showTimeRuleSheet = false },
        title = timeRuleLabel,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            timeRuleOptions.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (timeRule == option) MiuixTheme.colorScheme.primary.copy(alpha = 0.24f)
                            else Color.Transparent,
                        )
                        .clickable {
                            timeRule = option
                            showTimeRuleSheet = false
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = timeRuleLabels[option].orEmpty(),
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier.weight(1f),
                    )
                    if (timeRule == option) {
                        SymbolsIcon(
                            name = "Check",
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { showTimeRuleSheet = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(pickerCancel)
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


@Composable
private fun ReadonlyInfoField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SceneIconSettingVisual(
    icon: String?,
    contentDescription: String,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    val context = LocalContext.current
    val fontIcon = remember(icon) {
        IconFontCatalog.resolve(context, icon)
    }
    if (fontIcon != null) {
        Text(
            text = fontIcon.second,
            fontFamily = fontIcon.first,
            fontSize = iconSize.value.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
    } else {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.File.at(305f),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun SceneIconVisual(
    icon: String?,
    contentDescription: String,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier = Modifier.size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        SceneIconSettingVisual(icon, contentDescription, iconSize)
    }
}

@Composable
private fun SceneIconPicker(
    icon: String?,
    onPickIcon: () -> Unit,
    onRemoveIcon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MiuixGlassDropdownMenu(
        modifier = modifier,
        entry = DropdownEntry(
            items = buildList {
                add(
                    DropdownItem(
                        text = stringResource(R.string.action_icon_from_library),
                        onClick = onPickIcon,
                    ),
                )
                add(
                    DropdownItem(
                        text = stringResource(R.string.ai_scene_remove_icon),
                        onClick = onRemoveIcon,
                    ),
                )
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            SceneIconSettingVisual(icon, stringResource(R.string.ai_scene_name), 26.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(21.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MiuixTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                SymbolsIcon(
                    name = "Edit",
                    contentDescription = stringResource(R.string.action_icon_from_library),
                    modifier = Modifier.size(12.dp),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

private fun parseSceneTypes(
    text: String,
    existing: List<AiSceneType> = emptyList(),
): List<AiSceneType> = text
    .split('、', ',', '，')
    .map { it.trim() }
    .filter { it.isNotBlank() }
    .map { name -> existing.firstOrNull { it.id == name } ?: AiSceneType(id = name) }

private fun parseSceneJson(context: android.content.Context, raw: String): AiScene? {
    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val scene = AiServiceStore.sceneFromJson(obj)
    if (scene.name.isBlank() && scene.promptFragment.isBlank()) return null
    return scene.copy(
        id = AiServiceStore.newId(),
        name = scene.name.ifBlank { context.getString(R.string.ai_scene_default_name) },
        version = 1,
        builtin = false,
    )
}
