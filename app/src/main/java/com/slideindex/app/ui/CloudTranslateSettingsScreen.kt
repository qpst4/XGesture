package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import com.slideindex.app.translate.TranslateResult
import com.slideindex.app.ui.ai.CloudTranslationTestCard
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.translate.TranslatePromptDefaults
import com.slideindex.app.ui.ai.aiModuleBindingSubtitle
import com.slideindex.app.ui.ai.rememberAiModuleBindingState
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingExpandableSwitchRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
fun CloudTranslateSettingsScreen(
    targetLang: String,
    onTestTranslate: suspend (String, String) -> TranslateResult,
    onBack: () -> Unit,
    onOpenModelPicker: () -> Unit,
) {
    val context = LocalContext.current
    val binding = rememberAiModuleBindingState(AiModule.CLOUD_TRANSLATION)
    var promptEnabled by remember {
        mutableStateOf(AiServiceStore.isCloudTranslatePromptEnabled(context))
    }
    var promptDraft by remember {
        mutableStateOf(AiServiceStore.loadCloudTranslatePromptDraft(context))
    }
    var testInput by rememberSaveable { mutableStateOf("") }
    val activePrompt = promptDraft.takeIf { promptEnabled }
    var pendingText by remember(binding, targetLang, activePrompt, testInput) { mutableStateOf<String?>(null) }
    var testResult by remember(binding, targetLang, activePrompt, testInput) { mutableStateOf<TranslateResult?>(null) }
    LaunchedEffect(pendingText) {
        val text = pendingText ?: return@LaunchedEffect
        testResult = onTestTranslate(text, targetLang)
        pendingText = null
    }
    val boundModel = binding.model
    val modelTitle = when {
        binding.isLoading -> stringResource(R.string.ai_module_loading)
        else -> boundModel?.displayName?.ifBlank { boundModel.modelId }
            ?: stringResource(R.string.ai_module_model_unconfigured)
    }
    val modelSectionTitle = stringResource(R.string.cloud_translate_model_section)
    val promptSectionTitle = stringResource(R.string.cloud_translate_custom_prompt_section)
    val promptHint = stringResource(R.string.cloud_translate_custom_prompt_hint)
    val testTitle = stringResource(R.string.cloud_translate_test_title)

    SettingsScreenScaffold(
        title = stringResource(R.string.cloud_translate_settings_title),
        subtitle = stringResource(R.string.cloud_translate_settings_subtitle),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "cloud-translate-model",
            title = modelSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "cloud-translate-model",
            items = listOf(
                settingsCardScopeItem("model") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Translate", contentDescription = label) },
                        title = modelTitle,
                        subtitle = aiModuleBindingSubtitle(binding).ifBlank {
                            stringResource(R.string.ai_module_follow_default)
                        },
                        onClick = onOpenModelPicker,
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "cloud-translate-prompt",
            title = promptSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "cloud-translate-prompt",
            items = listOf(
                settingsCardScopeItem("prompt") {
                    SettingExpandableSwitchRow(
                        title = stringResource(R.string.cloud_translate_custom_prompt_title),
                        subtitle = stringResource(R.string.cloud_translate_custom_prompt_desc),
                        icon = { label -> SymbolsIcon("Edit", contentDescription = label) },
                        checked = promptEnabled,
                        onCheckedChange = { enabled ->
                            promptEnabled = enabled
                            AiServiceStore.saveCloudTranslatePromptEnabled(context, enabled)
                        },
                        expandedContent = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MiuixLabeledTextField(
                                    value = promptDraft,
                                    onValueChange = { value ->
                                        promptDraft = value
                                        AiServiceStore.saveCloudTranslatePromptDraft(context, value)
                                    },
                                    label = stringResource(R.string.cloud_translate_custom_prompt_label),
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
                                        text = stringResource(R.string.cloud_translate_load_generic_template),
                                        onClick = {
                                            promptDraft = TranslatePromptDefaults.TEMPLATE
                                            AiServiceStore.saveCloudTranslatePromptDraft(
                                                context,
                                                TranslatePromptDefaults.TEMPLATE,
                                            )
                                        },
                                    )
                                }
                            }
                        },
                    )
                },
            ),
        )
        settingsLazyHint(
            key = "cloud-translate-prompt-hint",
            text = promptHint,
        )
        settingsLazySmallTitle(
            key = "cloud-translate-test-title",
            title = testTitle,
        )
        LazySettingsItem(key = "cloud-translate-test") {
            CloudTranslationTestCard(
                targetLang = targetLang,
                input = testInput,
                onInputChange = { testInput = it },
                bindingReady = binding.isReady,
                testing = pendingText != null,
                result = testResult,
                onTest = {
                    testResult = null
                    pendingText = testInput
                },
                onClear = { testInput = "" },
            )
        }
    }
}
