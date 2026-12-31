package com.slideindex.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ocr.vlm.VlmCustomPreset
import com.slideindex.app.ocr.vlm.VlmFormulaOcrEngine
import com.slideindex.app.ocr.vlm.VlmOcrConfigManager
import com.slideindex.app.ocr.vlm.VlmProvider
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSecretTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VlmOcrSettingsScreen(
    vlmConfigManager: VlmOcrConfigManager,
    providerId: String? = null,
    onBack: () -> Unit,
    onUpdateVlmConfig: (
        apiKey: String,
        baseUrl: String,
        model: String,
        promptEnabled: Boolean,
        promptDraft: String,
    ) -> Unit,
    onUpdateProviderConfig: ((
        provider: com.slideindex.app.ocr.vlm.VlmProvider,
        apiKey: String,
        baseUrl: String,
        model: String,
        modelAuto: Boolean,
        promptEnabled: Boolean,
        promptDraft: String,
    ) -> Unit)? = null,
    onNotifyWarning: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val targetProvider = remember(providerId) {
        com.slideindex.app.ocr.vlm.VlmProvider.fromId(providerId ?: vlmConfigManager.activeProviderId)
    }

    var apiKey by remember(targetProvider) { mutableStateOf(vlmConfigManager.getApiKey(targetProvider)) }
    var baseUrl by remember(targetProvider) { mutableStateOf(vlmConfigManager.getBaseUrl(targetProvider)) }
    var model by remember(targetProvider) { mutableStateOf(vlmConfigManager.getModel(targetProvider)) }
    var modelAuto by remember(targetProvider) {
        mutableStateOf(vlmConfigManager.isModelAuto(targetProvider))
    }
    var useCustomPrompt by remember(targetProvider) {
        mutableStateOf(vlmConfigManager.isProviderPromptEnabled(targetProvider))
    }
    var customPrompt by remember(targetProvider) {
        mutableStateOf(vlmConfigManager.getProviderPromptDraft(targetProvider))
    }
    val savedApiKey = remember(targetProvider) { vlmConfigManager.getApiKey(targetProvider) }
    val savedBaseUrl = remember(targetProvider) { vlmConfigManager.getBaseUrl(targetProvider) }
    val savedModel = remember(targetProvider) { vlmConfigManager.getModel(targetProvider) }
    val savedModelAuto = remember(targetProvider) { vlmConfigManager.isModelAuto(targetProvider) }
    val savedUseCustomPrompt = remember(targetProvider) {
        vlmConfigManager.isProviderPromptEnabled(targetProvider)
    }
    val savedCustomPrompt = remember(targetProvider) {
        vlmConfigManager.getProviderPromptDraft(targetProvider)
    }
    val savedCustomModels = remember(targetProvider) {
        vlmConfigManager.getCustomModels(targetProvider)
            .filter { it !in targetProvider.presetModels }
            .sorted()
    }

    var isTesting by remember { mutableStateOf(false) }
    var testStatusText by remember { mutableStateOf<String?>(null) }
    var lastTestSucceeded by remember { mutableStateOf<Boolean?>(null) }
    var showKey by remember(targetProvider) { mutableStateOf(false) }
    var modelPickerOpen by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val modelDeprecation = vlmConfigManager.deprecationOf(targetProvider, model)

    val connectionTestFailedSaved = stringResource(R.string.vlm_ocr_connection_test_failed_saved)
    val connectionSuccessPrefix = stringResource(R.string.vlm_ocr_connection_success_prefix)
    val testingConnectionText = stringResource(R.string.vlm_ocr_testing_connection)
    val sectionApiTitle = stringResource(R.string.vlm_ocr_section_api)
    val sectionModelTitle = stringResource(R.string.vlm_ocr_section_model)
    val sectionPromptTitle = stringResource(R.string.vlm_ocr_section_prompt)
    val customPromptHint = stringResource(R.string.vlm_ocr_custom_prompt_hint, targetProvider.displayName(context))
    val defaultEndpointHint = stringResource(R.string.vlm_ocr_default_endpoint, targetProvider.defaultBaseUrl)
    val autoModelLabel = stringResource(R.string.vlm_model_auto)
    val pickModelLabel = stringResource(R.string.vlm_ocr_pick_model)
    val resolvedModel = if (modelAuto) targetProvider.defaultModel else model.trim()
    val hasUnsavedChanges = apiKey.trim() != savedApiKey.trim() ||
        baseUrl.trim() != savedBaseUrl.trim() ||
        resolvedModel != savedModel.trim() ||
        modelAuto != savedModelAuto ||
        useCustomPrompt != savedUseCustomPrompt ||
        customPrompt.trim() != savedCustomPrompt.trim()
    val requestBack = {
        if (hasUnsavedChanges) showDiscardConfirm = true else onBack()
    }

    val onSaveAndBack = {
        if (lastTestSucceeded == false) {
            onNotifyWarning?.invoke(connectionTestFailedSaved)
        }
        val promptDraft = customPrompt.trim()
        if (onUpdateProviderConfig != null) {
            onUpdateProviderConfig(
                targetProvider,
                apiKey.trim(),
                baseUrl.trim(),
                resolvedModel,
                modelAuto,
                useCustomPrompt,
                promptDraft,
            )
        } else {
            vlmConfigManager.setApiKey(targetProvider, apiKey.trim())
            vlmConfigManager.setBaseUrl(targetProvider, baseUrl.trim())
            if (modelAuto) {
                vlmConfigManager.setModelAuto(targetProvider)
            } else {
                vlmConfigManager.setModel(targetProvider, resolvedModel)
            }
            vlmConfigManager.setProviderPromptConfig(targetProvider, useCustomPrompt, promptDraft)
            onUpdateVlmConfig(apiKey.trim(), baseUrl.trim(), resolvedModel, useCustomPrompt, promptDraft)
        }
        onBack()
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.vlm_ocr_provider_config_title, targetProvider.displayName(context)),
        subtitle = targetProvider.description(context),
        onBack = requestBack,
        actions = {
            MiuixTopBarIconButton(onClick = onSaveAndBack) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Ok.at(430f),
                    contentDescription = stringResource(R.string.gesture_angle_save),
                )
            }
        },
    ) {
        settingsLazySmallTitle(
            key = "section-api",
            title = sectionApiTitle,
        )

        item(key = "api-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = targetProvider.websiteHint(context),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )

                    if (targetProvider == VlmProvider.CUSTOM) {
                        Text(
                            text = stringResource(R.string.vlm_custom_preset_title),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VlmCustomPreset.visionPresets().forEach { preset ->
                                val isPresetSelected =
                                    baseUrl.trim().trimEnd('/') == preset.baseUrl.trimEnd('/')
                                Button(
                                    onClick = {
                                        baseUrl = preset.baseUrl
                                        model = preset.visionModel
                                        modelAuto = false
                                        testStatusText = null
                                        lastTestSucceeded = null
                                    },
                                    colors = if (isPresetSelected) {
                                        ButtonDefaults.buttonColorsPrimary()
                                    } else {
                                        ButtonDefaults.buttonColors()
                                    },
                                ) {
                                    Text(preset.displayName, style = MiuixTheme.textStyles.body2)
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.vlm_custom_preset_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }

                    MiuixSecretTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            testStatusText = null
                            lastTestSucceeded = null
                        },
                        label = stringResource(R.string.vlm_ocr_api_key_label),
                        visible = showKey,
                        trailingIcon = {
                            MiuixTopBarIconButton(onClick = { showKey = !showKey }) {
                                SymbolsIcon(
                                    name = if (showKey) "VisibilityOff" else "Visibility",
                                    contentDescription = stringResource(R.string.vlm_ocr_api_key_label),
                                )
                            }
                        },
                    )

                    MiuixLabeledTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            testStatusText = null
                            lastTestSucceeded = null
                        },
                        label = stringResource(R.string.vlm_ocr_base_url_label),
                        singleLine = true,
                    )
                }
            }
        }

        settingsLazyTipCard(key = "api-hint",
            text = defaultEndpointHint,
        )

        settingsLazySmallTitle(
            key = "section-model",
            title = sectionModelTitle,
        )

        item(key = "model-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiuixLabeledTextField(
                        value = model,
                        onValueChange = {
                            model = it
                            modelAuto = false
                            testStatusText = null
                            lastTestSucceeded = null
                        },
                        label = stringResource(R.string.vlm_ocr_model_label),
                        singleLine = true,
                    )

                    val modelSummary = if (modelAuto) {
                        "$autoModelLabel · ${targetProvider.defaultModel}"
                    } else {
                        model.ifBlank { "—" }
                    }
                    val pickerShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(pickerShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .clickable { modelPickerOpen = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pickModelLabel,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                            Text(
                                text = modelSummary,
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                        SymbolsIcon(
                            "ExpandMore",
                            contentDescription = pickModelLabel,
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }

                    modelDeprecation?.let { deprecation ->
                        Text(
                            text = stringResource(
                                R.string.vlm_model_deprecated_warning,
                                deprecation.replacement,
                            ),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.error,
                        )
                        Button(
                            onClick = {
                                model = deprecation.replacement
                                modelAuto = false
                                testStatusText = null
                                lastTestSucceeded = null
                            },
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.vlm_model_deprecated_switch,
                                    deprecation.replacement,
                                ),
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                isTesting = true
                                testStatusText = testingConnectionText
                                coroutineScope.launch {
                                    val (success, msg) = VlmFormulaOcrEngine.testConnection(
                                        context = context,
                                        apiKey = apiKey.trim(),
                                        baseUrl = baseUrl.trim(),
                                        model = model.trim(),
                                    )
                                    testStatusText = msg
                                    lastTestSucceeded = success
                                    isTesting = false
                                }
                            },
                            enabled = !isTesting && apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank(),
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(stringResource(R.string.vlm_ocr_test_connection))
                        }

                        testStatusText?.let { status ->
                            Text(
                                text = status,
                                style = MiuixTheme.textStyles.body2,
                                color = if (status.startsWith(connectionSuccessPrefix)) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.error
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        settingsLazySmallTitle(
            key = "section-prompt",
            title = sectionPromptTitle,
        )

        item(key = "prompt-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
            ) {
                Column {
                    SwitchPreference(
                        title = stringResource(R.string.vlm_ocr_custom_prompt_title),
                        summary = if (useCustomPrompt) {
                            stringResource(R.string.vlm_ocr_custom_prompt_enabled)
                        } else {
                            stringResource(R.string.vlm_ocr_custom_prompt_disabled)
                        },
                        checked = useCustomPrompt,
                        onCheckedChange = { useCustomPrompt = it },
                    )

                    AnimatedVisibility(
                        visible = useCustomPrompt,
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiuixLabeledTextField(
                                value = customPrompt,
                                onValueChange = { customPrompt = it },
                                label = stringResource(R.string.vlm_ocr_custom_prompt_label),
                                singleLine = false,
                                minLines = 5,
                                maxLines = 12,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    text = stringResource(R.string.vlm_ocr_load_generic_template),
                                    onClick = {
                                        customPrompt = vlmConfigManager.commonPrompt
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        settingsLazyHint(
            key = "prompt-hint",
            text = customPromptHint,
        )
    }

    val pickerOptions = remember(targetProvider, savedCustomModels) {
        (targetProvider.presetModels + savedCustomModels).distinct()
    }
    if (modelPickerOpen) {
        MiuixBottomSheet(
            show = modelPickerOpen,
            onDismissRequest = { modelPickerOpen = false },
            title = pickModelLabel,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                item(key = "auto") {
                    ModelOptionRow(
                        text = autoModelLabel,
                        selected = modelAuto,
                        onClick = {
                            modelAuto = true
                            model = targetProvider.defaultModel
                            testStatusText = null
                            lastTestSucceeded = null
                            modelPickerOpen = false
                        },
                    )
                }
                items(pickerOptions) { option ->
                    ModelOptionRow(
                        text = option,
                        selected = !modelAuto && model.trim() == option,
                        onClick = {
                            model = option
                            modelAuto = false
                            testStatusText = null
                            lastTestSucceeded = null
                            modelPickerOpen = false
                        },
                    )
                }
            }
        }
    }

    MiuixAdaptiveDialog(
        show = showDiscardConfirm,
        onDismissRequest = { showDiscardConfirm = false },
        title = stringResource(R.string.activity_shortcut_discard_title),
        summary = stringResource(R.string.activity_shortcut_discard_message),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.cancel), { showDiscardConfirm = false }),
            MiuixDialogAction(
                stringResource(R.string.activity_shortcut_discard_confirm),
                onClick = {
                    showDiscardConfirm = false
                    onBack()
                },
                destructive = true,
            ),
        ),
        content = {},
    )
}

@Composable
private fun ModelOptionRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body1,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}
