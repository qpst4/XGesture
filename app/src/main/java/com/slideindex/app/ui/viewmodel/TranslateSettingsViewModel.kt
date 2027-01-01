package com.slideindex.app.ui.viewmodel

import android.content.Context
import com.slideindex.app.nativeengine.NativeEnginePackCatalogProvider
import com.slideindex.app.nativeengine.NativeEnginePackCoordinator
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.nativeengine.NativeEnginePackVersionState
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.translate.CloudLlmTranslateClient
import com.slideindex.app.translate.MlKitTranslateModelInstaller
import com.slideindex.app.translate.TranslateDownloadPhase
import com.slideindex.app.translate.TranslateDownloadState
import com.slideindex.app.translate.TranslateModelRepository
import com.slideindex.app.ui.feedback.UserMessageBus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@HiltViewModel
class TranslateSettingsViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    userMessageBus: UserMessageBus,
    @ApplicationContext context: Context,
    private val cloudTranslateClient: CloudLlmTranslateClient,
    private val modelRepository: TranslateModelRepository,
    private val modelInstaller: MlKitTranslateModelInstaller,
    private val nativeEnginePackCoordinator: NativeEnginePackCoordinator,
    private val nativeEnginePackCatalogProvider: NativeEnginePackCatalogProvider,
) : SettingsViewModel(settingsRepository, userMessageBus, context) {
    val translateEngineInstalled: Boolean
        get() = nativeEnginePackCoordinator.isPackInstalled(NativeEnginePackIds.TRANSLATE)

    val translateEngineSizeBytes: Long
        get() = nativeEnginePackCatalogProvider.findPack(NativeEnginePackIds.TRANSLATE)?.sizeBytes ?: 0L

    val translateEngineVersionState: NativeEnginePackVersionState?
        get() = nativeEnginePackCoordinator.packVersionState(NativeEnginePackIds.TRANSLATE)
    private val _installedLanguageCodes = MutableStateFlow(modelRepository.installedLanguageCodes())
    val installedLanguageCodes: StateFlow<Set<String>> = _installedLanguageCodes.asStateFlow()

    private val _downloadState = MutableStateFlow<TranslateDownloadState?>(null)
    val downloadState: StateFlow<TranslateDownloadState?> = _downloadState.asStateFlow()

    private var downloadJob: Job? = null

    init {
        refreshInstalled()
    }

    fun refreshInstalled() {
        _installedLanguageCodes.value = modelRepository.installedLanguageCodes()
    }

    suspend fun testCloudTranslation(text: String, targetLang: String) =
        cloudTranslateClient.translate(text, targetLang)

    fun setInstantTranslate(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setFloatBallInstantTranslate(enabled)
    }

    fun setTranslateEngine(engine: com.slideindex.app.settings.FloatBallTranslateEngine) =
        launchSettingsWrite {
            settingsRepository.setFloatBallTranslateEngine(engine)
        }

    fun setTranslateTargetLang(languageCode: String) = launchSettingsWrite {
        settingsRepository.setFloatBallTranslateTargetLang(languageCode)
    }

    fun setTranslateAppPackage(packageName: String) = launchSettingsWrite {
        settingsRepository.setFloatBallTranslateAppPackage(packageName)
    }

    fun setDownloadWifiOnly(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setOcrDownloadWifiOnly(enabled)
    }

    fun downloadLanguage(languageCode: String) {
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            val wifiOnly = settings.value.ocrDownloadWifiOnly
            modelInstaller.download(languageCode, wifiOnly).collect { state ->
                _downloadState.value = state
                when (state.phase) {
                    TranslateDownloadPhase.READY -> refreshInstalled()
                    TranslateDownloadPhase.FAILED,
                    TranslateDownloadPhase.CANCELLED,
                    -> refreshInstalled()
                    else -> Unit
                }
            }
        }
    }

    fun deleteTranslateEngine() = viewModelScope.launch {
        nativeEnginePackCoordinator.deletePack(NativeEnginePackIds.TRANSLATE)
    }

    fun deleteLanguage(languageCode: String) = viewModelScope.launch {
        modelInstaller.delete(languageCode)
        refreshInstalled()
    }
}
