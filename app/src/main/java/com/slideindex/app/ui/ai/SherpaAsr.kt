package com.slideindex.app.ui.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineZipformerCtcModelConfig
import com.k2fsa.sherpa.onnx.WaveReader
import java.io.File

/** 离线中文语音识别：使用随包携带的 sherpa-onnx zipformer CTC 小模型。 */
object SherpaAsr {
    @Volatile
    private var recognizer: OfflineRecognizer? = null

    @Synchronized
    private fun ensureRecognizer(context: Context): OfflineRecognizer {
        recognizer?.let { return it }
        val sttDir = File(context.filesDir, "native-engine-packs/stt-engine/assets/stt")
        val modelFile = File(sttDir, "model.int8.onnx")
        val tokensFile = File(sttDir, "tokens.txt")
        require(modelFile.isFile && tokensFile.isFile) { "engine_missing" }
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                zipformerCtc = OfflineZipformerCtcModelConfig(
                    model = modelFile.absolutePath,
                ),
                tokens = tokensFile.absolutePath,
                numThreads = 2,
                provider = "cpu",
                debug = false,
            ),
            decodingMethod = "greedy_search",
        )
        return OfflineRecognizer(
            assetManager = null,
            config = config,
        ).also { recognizer = it }
    }

    @Synchronized
    fun transcribe(context: Context, wavPath: String): Result<String> = runCatching {
        val r = ensureRecognizer(context)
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
