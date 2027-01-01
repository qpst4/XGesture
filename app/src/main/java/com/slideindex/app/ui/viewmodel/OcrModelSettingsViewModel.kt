package com.slideindex.app.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.viewModelScope
import com.slideindex.app.common.llm.CloudAiClient
import com.slideindex.app.download.DownloadProgressChannel
import com.slideindex.app.download.OcrModelDownloadChannel
import com.slideindex.app.nativeengine.NativeEnginePackCoordinator
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.nativeengine.NativeEnginePackVersionState
import com.slideindex.app.ocr.OcrInferenceService
import com.slideindex.app.ocr.OcrModelCatalogProvider
import com.slideindex.app.ocr.OcrModelDownloadPhase
import com.slideindex.app.ocr.OcrModelDownloadState
import com.slideindex.app.ocr.OcrModelDownloader
import com.slideindex.app.ocr.OcrModelEntry
import com.slideindex.app.ocr.OcrModelRepository
import com.slideindex.app.ocr.OcrRecognizeResult
import com.slideindex.app.ocr.OcrModelSelection
import com.slideindex.app.ocr.OcrEngines
import com.slideindex.app.ocr.vlm.VlmFormulaOcrEngine
import com.slideindex.app.service.OcrModelDownloadService
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.ui.feedback.UserMessageBus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OcrModelSettingsViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    userMessageBus: UserMessageBus,
    @ApplicationContext private val context: Context,
    private val catalogProvider: OcrModelCatalogProvider,
    private val modelRepository: OcrModelRepository,
    private val downloader: OcrModelDownloader,
    private val inferenceService: OcrInferenceService,
    private val nativeEnginePackCoordinator: NativeEnginePackCoordinator,
    private val cloudAiClient: CloudAiClient,
) : SettingsViewModel(settingsRepository, userMessageBus, context) {
    val catalogModels: List<OcrModelEntry> = catalogProvider.allModels()

    fun showWarning(message: String) {
        userMessageBus.showError(message)
    }

    val ocrEngineInstalled: Boolean
        get() = nativeEnginePackCoordinator.isPackInstalled(NativeEnginePackIds.OCR)

    val ocrEngineSizeBytes: Long
        get() = nativeEnginePackCoordinator.packSizeBytes(NativeEnginePackIds.OCR)

    val ocrEngineVersionState: NativeEnginePackVersionState?
        get() = nativeEnginePackCoordinator.packVersionState(NativeEnginePackIds.OCR)

    private val _installedModelIds = MutableStateFlow(modelRepository.installedModelIds())
    val installedModelIds: StateFlow<Set<String>> = _installedModelIds.asStateFlow()

    private val _downloadState = MutableStateFlow<OcrModelDownloadState?>(null)
    val downloadState: StateFlow<OcrModelDownloadState?> = _downloadState.asStateFlow()

    init {
        refreshInstalled()
        viewModelScope.launch {
            var previousPhase: OcrModelDownloadPhase? = null
            var firstEmission = true
            // 进度来自 :engine（下载服务所在进程）的跨进程通道；
            // OcrModelDownloadController 是进程内单例，在主进程永远是初始值。
            DownloadProgressChannel.observe(context, OcrModelDownloadChannel.ID).collect { bundle ->
                val decoded = bundle?.let(OcrModelDownloadChannel::decode)
                val state = if (decoded != null && !DownloadProgressChannel.isFresh(bundle)) {
                    // 过期快照：可能是发布方被硬杀留下的"进行中"，也可能是很久以前的终态。
                    // 都不能当作现状，清掉。
                    DownloadProgressChannel.clear(context, OcrModelDownloadChannel.ID)
                    null
                } else {
                    decoded
                }
                _downloadState.value = state
                val phase = state?.phase
                // 首次发射（快照）只当基线：历史快照不该在打开页面时改用户选中。
                if (!firstEmission) {
                    if (phase == OcrModelDownloadPhase.READY &&
                        previousPhase != OcrModelDownloadPhase.READY
                    ) {
                        refreshInstalled()
                        if (!OcrModelSelection.isCloud(settings.value.floatBallOcrModelId)) {
                            selectModel(state.modelId)
                        }
                    } else if (
                        (phase == OcrModelDownloadPhase.FAILED ||
                            phase == OcrModelDownloadPhase.CANCELLED) &&
                        phase != previousPhase
                    ) {
                        refreshInstalled()
                    }
                }
                firstEmission = false
                previousPhase = phase
            }
        }
    }

    private fun isInProgress(phase: OcrModelDownloadPhase): Boolean =
        phase == OcrModelDownloadPhase.DOWNLOADING ||
            phase == OcrModelDownloadPhase.VERIFYING ||
            phase == OcrModelDownloadPhase.FINALIZING

    fun refreshInstalled() {
        _installedModelIds.value = modelRepository.installedModelIds()
    }

    fun selectModel(modelId: String) = launchSettingsWrite {
        if (!OcrModelSelection.isCloud(modelId)) {
            settingsRepository.setFloatBallOcrLocalModelId(modelId)
        }
        settingsRepository.setFloatBallOcrModelId(modelId).also {
            inferenceService.invalidateIfModelChanged(modelId)
        }
    }

    fun clearSelectedModel() = launchSettingsWrite {
        settingsRepository.setFloatBallOcrLocalModelId("")
        settingsRepository.setFloatBallOcrModelId("").also {
            inferenceService.invalidateIfModelChanged(null)
        }
    }

    /**
     * 切换“使用云端 OCR”。
     *
     * 开启云端时把当前本地模型单独记下来；关闭时恢复上次本地模型，
     * 没有历史记录就选第一个已安装的本地模型。这样开关不会再把本地选择清空。
     */
    fun setCloudOcrEnabled(enabled: Boolean) = launchSettingsWrite {
        if (enabled) {
            val current = settings.value.floatBallOcrModelId
            if (current.isNotBlank() && !OcrModelSelection.isCloud(current)) {
                settingsRepository.setFloatBallOcrLocalModelId(current)
            }
            settingsRepository.setFloatBallOcrModelId(OcrModelSelection.CLOUD_MODEL_ID).also {
                inferenceService.invalidateIfModelChanged(OcrModelSelection.CLOUD_MODEL_ID)
            }
        } else {
            val fallback = resolveLocalOcrFallback()
            if (fallback != null) {
                settingsRepository.setFloatBallOcrLocalModelId(fallback)
                settingsRepository.setFloatBallOcrModelId(fallback).also {
                    inferenceService.invalidateIfModelChanged(fallback)
                }
            } else {
                settingsRepository.setFloatBallOcrModelId("").also {
                    inferenceService.invalidateIfModelChanged(null)
                }
            }
        }
    }

    private fun resolveLocalOcrFallback(): String? {
        val installed = _installedModelIds.value
        val remembered = settings.value.floatBallOcrLocalModelId
            .takeIf { it.isNotBlank() && !OcrModelSelection.isCloud(it) && it in installed }
        if (remembered != null) return remembered
        val active = settings.value.floatBallOcrModelId
            .takeIf { it.isNotBlank() && !OcrModelSelection.isCloud(it) && it in installed }
        if (active != null) return active
        return catalogModels.firstOrNull { entry ->
            entry.engine != OcrEngines.VLM_FORMULA && entry.id in installed
        }?.id
    }

    fun setDownloadWifiOnly(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setOcrDownloadWifiOnly(enabled)
    }

    fun downloadModel(modelId: String) {
        if (downloader.isDownloading(modelId)) return
        // 跨进程看：正在跑的是通道里那个任务，而不是本进程的 activeModelId。
        val active = _downloadState.value
        if (active != null && active.modelId != modelId && isInProgress(active.phase)) {
            _downloadState.value =
                OcrModelDownloadState(
                    modelId = modelId,
                    phase = OcrModelDownloadPhase.FAILED,
                    errorMessage = "another_download_in_progress",
                )
            return
        }
        val wifiOnly = settings.value.ocrDownloadWifiOnly
        OcrModelDownloadService.start(context, modelId, wifiOnly)
    }

    fun deleteOcrEngine() = viewModelScope.launch {
        nativeEnginePackCoordinator.deletePack(NativeEnginePackIds.OCR)
        // 引擎包已删：无条件作废内存里的旧会话。
        // 原来传的是"当前选中的模型 id"，与已加载模型相等时不会释放
        // （invalidateIfModelChanged 只在两者不同才释放），属于"包删了还在用旧引擎"的脏状态。
        inferenceService.invalidateEngine()
    }

    fun deleteModel(modelId: String) = viewModelScope.launch {
        downloader.deleteModel(modelId)
        refreshInstalled()
        if (settings.value.floatBallOcrModelId == modelId) {
            clearSelectedModel()
        }
        inferenceService.invalidateIfModelChanged(settings.value.floatBallOcrModelId.ifBlank { null })
    }

    /** 用真实图片走一次云端 OCR 请求；不改变本地/云端引擎选择。 */
    suspend fun recognizeCloudOcrForTest(bitmap: Bitmap): OcrRecognizeResult =
        VlmFormulaOcrEngine.recognize(context, bitmap, cloudAiClient)
}
