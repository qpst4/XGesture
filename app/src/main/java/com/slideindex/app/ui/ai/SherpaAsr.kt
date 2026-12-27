package com.slideindex.app.ui.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineZipformerCtcModelConfig
import com.k2fsa.sherpa.onnx.WaveReader
import com.slideindex.app.nativeengine.NativeEngineEntryPoint
import com.slideindex.app.nativeengine.NativeEnginePackCoordinator
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 首次访问 Sherpa 类前依次加载公共 ORT 和外置 JNI。 */
object SherpaAsr {
    private const val IDLE_RELEASE_MS = 120_000L

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SettingsEntryPoint {
        fun settingsRepository(): SettingsRepository
    }

    private val mutex = Mutex()
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleReleaseJob: Job? = null
    private var recognizer: OfflineRecognizer? = null
    private var loadedPackId: String? = null
    private var modelStamp: Long? = null

    private fun releaseRecognizerLocked() {
        recognizer?.release()
        recognizer = null
        loadedPackId = null
        modelStamp = null
    }

    private fun scheduleIdleRelease() {
        idleReleaseJob?.cancel()
        idleReleaseJob = idleScope.launch {
            delay(IDLE_RELEASE_MS)
            mutex.withLock { releaseRecognizerLocked() }
        }
    }

    private fun resolveActivePackId(
        coordinator: NativeEnginePackCoordinator,
        preferredPackId: String,
    ): String? {
        val candidates = if (preferredPackId == NativeEnginePackIds.STT_MODEL_SENSEVOICE) {
            listOf(NativeEnginePackIds.STT_MODEL_SENSEVOICE, NativeEnginePackIds.STT_MODEL)
        } else {
            listOf(NativeEnginePackIds.STT_MODEL, NativeEnginePackIds.STT_MODEL_SENSEVOICE)
        }
        return candidates.firstOrNull { coordinator.isPackInstalled(it) }
    }

    private suspend fun ensureRecognizer(context: Context): OfflineRecognizer {
        val appContext = context.applicationContext
        val coordinator = EntryPointAccessors.fromApplication(
            appContext, NativeEngineEntryPoint::class.java,
        ).nativeEnginePackCoordinator()
        val preferredPackId = EntryPointAccessors.fromApplication(
            appContext, SettingsEntryPoint::class.java,
        ).settingsRepository().readSnapshot().sttModelPackId
        val id = resolveActivePackId(coordinator, preferredPackId)
        if (id == null || !coordinator.ensurePackReady(NativeEnginePackIds.SHERPA)) {
            releaseRecognizerLocked()
            error("engine_missing")
        }
        val assetDirName = if (id == NativeEnginePackIds.STT_MODEL_SENSEVOICE) "stt-sensevoice" else "stt"
        val sttDir = coordinator.assetDirectory(id, assetDirName) ?: run {
            releaseRecognizerLocked()
            error("engine_missing")
        }
        val stamp = coordinator.installedAt(id)
        if (id == loadedPackId && stamp != null && stamp == modelStamp) {
            recognizer?.let { return it }
        }
        releaseRecognizerLocked()
        val modelFile = File(sttDir, "model.int8.onnx")
        val tokensFile = File(sttDir, "tokens.txt")
        require(modelFile.isFile && tokensFile.isFile) { "engine_missing" }
        val modelConfig = if (id == NativeEnginePackIds.STT_MODEL_SENSEVOICE) {
            OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = modelFile.absolutePath,
                    language = "",
                    useInverseTextNormalization = true,
                ),
                tokens = tokensFile.absolutePath,
                numThreads = 2,
                provider = "cpu",
                debug = false,
            )
        } else {
            OfflineModelConfig(
                zipformerCtc = OfflineZipformerCtcModelConfig(
                    model = modelFile.absolutePath,
                ),
                tokens = tokensFile.absolutePath,
                numThreads = 2,
                provider = "cpu",
                debug = false,
            )
        }
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = modelConfig,
            decodingMethod = "greedy_search",
        )
        return OfflineRecognizer(
            assetManager = null,
            config = config,
        ).also {
            recognizer = it
            loadedPackId = id
            modelStamp = stamp
        }
    }

    suspend fun transcribe(context: Context, wavPath: String): Result<String> = mutex.withLock {
        idleReleaseJob?.cancel()
        try {
            val r = try {
                ensureRecognizer(context)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                return@withLock Result.failure(error)
            }
            transcribeLoaded(r, wavPath)
        } finally {
            if (recognizer != null) scheduleIdleRelease()
        }
    }

    private fun transcribeLoaded(r: OfflineRecognizer, wavPath: String): Result<String> = runCatching {
        val wave = WaveReader.readWave(wavPath)
        val stream = r.createStream()
        try {
            stream.acceptWaveform(wave.samples, wave.sampleRate)
            r.decode(stream)
            val text = r.getResult(stream).text.trim()
            require(text.isNotBlank()) { "no_match" }
            text
        } finally {
            stream.release()
        }
    }
}
