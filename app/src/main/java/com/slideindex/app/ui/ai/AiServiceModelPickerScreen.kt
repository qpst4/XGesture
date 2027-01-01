package com.slideindex.app.ui.ai

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.eta.data.datastore.SettingsDataStore
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.provider.BuiltinProviders
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class LoadedModuleSelection(
    val value: SettingsDataStore.ModuleSelection?,
)

/**
 * 统一的模型选择器。
 *
 * [module] 为 null 时编辑全局默认模型；否则只修改该功能自己的绑定，
 * 并可显式选择“跟随默认模型”。云端 OCR 在这里只列出允许图片输入的模型。
 */
@Composable
internal fun AiServiceModelPickerScreen(
    module: AiModule?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val providerState by ProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val providers = providerState.orEmpty()
    val defaultSelectionFlow = remember {
        combine(
            RuntimeConfigRepository.selectedProviderIdFlow(),
            RuntimeConfigRepository.selectedModelIdFlow(),
        ) { providerId, modelId -> providerId to modelId }
            .map<Pair<String?, String?>, Pair<String?, String?>?> { it }
    }
    val defaultSelection by defaultSelectionFlow
        .collectAsStateWithLifecycle(initialValue = null)
    val selectionFlow = remember(module?.key) {
        RuntimeConfigRepository.moduleSelectionFlow(module?.key ?: "")
            .map<SettingsDataStore.ModuleSelection?, LoadedModuleSelection> {
                LoadedModuleSelection(it)
            }
    }
    val loadedSelection by selectionFlow
        .collectAsStateWithLifecycle(initialValue = null)
    val selection = loadedSelection?.value
    val defaultProviderId = defaultSelection?.first
    val defaultModelId = defaultSelection?.second
    val loaded = providerState != null && defaultSelection != null && loadedSelection != null

    val defaultProvider = providers.firstOrNull { it.id == defaultProviderId }
    val defaultModel = defaultProvider?.models?.firstOrNull {
        it.id == defaultModelId && it.isEnabled
    }
    val defaultAllowed = defaultProvider != null &&
        defaultModel != null &&
        AiProviderStatus.isReady(defaultProvider) &&
        (module?.requiresVision != true || !defaultModel.isKnownTextOnly)
    val selectedProviderId = selection?.providerId ?: defaultProviderId
    val selectedModelId = if (module == null) defaultModelId else selection?.modelId
    val visibleProviders = remember(providers, module, selectedProviderId) {
        providers
            .filter { provider ->
                provider.isEnabled && AiProviderStatus.isReady(provider)
            }
            .map { provider ->
                provider to provider.models
                    .filter { model ->
                        model.isEnabled && (module?.requiresVision != true || !model.isKnownTextOnly)
                    }
                    .sortedBy { it.sortOrder }
            }
            .filter { (_, models) -> models.isNotEmpty() }
            .sortedWith(
                compareBy<Pair<ProviderSetting, List<Model>>> { (provider, _) ->
                    provider.id != selectedProviderId
                }.thenBy { (provider, _) -> provider.sortOrder },
            )
    }
    val title = if (module == null) {
        stringResource(R.string.ai_model_picker_default_title)
    } else {
        stringResource(R.string.ai_model_picker_module_title, stringResource(module.labelRes()))
    }
    val subtitle = if (module == null) {
        stringResource(R.string.ai_model_picker_default_subtitle)
    } else {
        stringResource(R.string.ai_model_picker_module_subtitle, stringResource(module.labelRes()))
    }
    val noProvidersText = stringResource(R.string.ai_model_picker_no_providers)
    val loadingText = stringResource(R.string.ai_module_loading)

    val choose: (ProviderSetting, Model) -> Unit = { provider, model ->
        scope.launch {
            if (module == null) {
                RuntimeConfigRepository.setSelectedModelId(model.id)
            } else {
                RuntimeConfigRepository.setModuleSelection(module.key, provider.id, model.id)
            }
            onBack()
        }
    }

    SettingsScreenScaffold(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
    ) {
        if (!loaded) {
            settingsLazyHint(
                key = "ai-picker-loading",
                text = loadingText,
            )
        }
        if (module != null && loaded) {
            groupedCardItems(
                keyPrefix = "ai-picker-follow-default",
                items = listOf(
                    settingsCardItem("follow-default") {
                        val providerName = defaultProvider?.let {
                            BuiltinProviders.localizedDisplayName(it.id, it.name)
                        }.orEmpty()
                        val modelName = defaultModel?.displayName?.ifBlank { defaultModel.modelId }.orEmpty()
                        val followSubtitle = when {
                            defaultProvider == null || defaultModel == null ->
                                stringResource(R.string.ai_module_model_unconfigured)
                            !AiProviderStatus.isReady(defaultProvider) ->
                                stringResource(R.string.ai_module_credentials_missing)
                            module.requiresVision && defaultModel.isKnownTextOnly ->
                                stringResource(R.string.ai_module_vision_required)
                            else -> stringResource(
                                R.string.ai_model_picker_default_value,
                                providerName,
                                modelName,
                            )
                        }
                        ModelChoiceRow(
                            title = stringResource(R.string.ai_module_follow_default),
                            subtitle = followSubtitle,
                            enabled = defaultAllowed,
                            selected = selection == null && defaultAllowed,
                            onClick = {
                                scope.launch {
                                    RuntimeConfigRepository.clearModuleSelection(module.key)
                                    onBack()
                                }
                            },
                        )
                    },
                ),
            )
        }

        if (loaded && visibleProviders.isEmpty()) {
            settingsLazyHint(
                key = "ai-picker-empty",
                text = noProvidersText,
            )
        }
        visibleProviders.forEach { (provider, models) ->
            val providerName = BuiltinProviders.localizedDisplayName(provider.id, provider.name)
            settingsLazySmallTitle(
                key = "ai-picker-provider-${provider.id}",
                title = providerName,
            )
            groupedCardItems(
                keyPrefix = "ai-picker-models-${provider.id}",
                items = models.map { model ->
                    settingsCardItem("model-${model.id}") {
                        val modelName = model.displayName.ifBlank { model.modelId }
                        val selected = if (module == null) {
                            selectedProviderId == provider.id && selectedModelId == model.id
                        } else {
                            selection != null &&
                                selectedProviderId == provider.id &&
                                selectedModelId == model.id
                        }
                        ModelChoiceRow(
                            title = modelName,
                            subtitle = model.modelId.takeIf { it != modelName } ?: providerName,
                            selected = selected,
                            onClick = { choose(provider, model) },
                        )
                    }
                },
            )
        }
        item(key = "ai-picker-bottom-spacer") {
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ModelChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = subtitle,
        enabled = enabled,
        onClick = { if (enabled) onClick() },
        endActions = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.ai_model_picker_selected_value),
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
    )
}

internal fun AiModule.labelRes(): Int = when (this) {
    AiModule.RECOGNITION -> R.string.ai_service_recognition_title
    AiModule.INJECT_TEXT -> R.string.inject_text_title
    AiModule.CLOUD_TRANSLATION -> R.string.ai_service_cloud_translate_title
    AiModule.CLOUD_OCR -> R.string.ai_service_cloud_ocr_title
}
