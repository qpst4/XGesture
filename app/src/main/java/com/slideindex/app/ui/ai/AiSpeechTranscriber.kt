package com.slideindex.app.ui.ai

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

/** 用系统语音识别把已录好的 WAV 转成文字；Android 13+ 支持 EXTRA_AUDIO_SOURCE。 */
class AiSpeechTranscriber(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var audioPfd: ParcelFileDescriptor? = null
    private var pcmFile: File? = null
    private var finished = false
    private var currentWavPath: String? = null
    private var currentOnDevice = false
    private var resultCallback: ((String) -> Unit)? = null
    private var errorCallback: ((String) -> Unit)? = null
    private var retriedWithStandard = false

    fun transcribe(
        wavPath: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        cancel()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onError("unsupported")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("unavailable")
            return
        }
        val wav = File(wavPath)
        if (!wav.exists() || wav.length() <= 44L) {
            onError("empty")
            return
        }
        currentWavPath = wavPath
        resultCallback = onResult
        errorCallback = onError
        retriedWithStandard = false
        val onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
                .getOrDefault(false)
        startRecognition(onDevice)
    }

    private fun startRecognition(useOnDevice: Boolean) {
        val wavPath = currentWavPath ?: return
        val wav = File(wavPath)
        if (!wav.exists() || wav.length() <= 44L) {
            callError("empty")
            return
        }
        val pcm = File(context.cacheDir, "ai_stt_${System.currentTimeMillis()}.pcm")
        pcmFile = pcm
        val copied = runCatching {
            FileInputStream(wav).use { input ->
                input.skip(44L)
                FileOutputStream(pcm).use { output -> input.copyTo(output) }
            }
        }.isSuccess
        if (!copied || pcm.length() <= 0L) {
            callError("empty")
            return
        }
        val r = runCatching {
            if (useOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrNull()
        if (r == null) {
            cleanup()
            if (useOnDevice && !retriedWithStandard) {
                retriedWithStandard = true
                startRecognition(false)
            } else {
                callError("unavailable")
            }
            return
        }
        recognizer = r
        currentOnDevice = useOnDevice
        finished = false
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onResults(results: Bundle?) {
                if (finished) return
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                finish()
                if (text.isBlank()) callError("no_match") else resultCallback?.invoke(text)
            }

            override fun onError(error: Int) {
                if (finished) return
                val wasOnDevice = currentOnDevice
                finish()
                // 设备端识别器经常没有当前语种的离线模型；第一次失败时再用系统在线识别器试一次。
                if (wasOnDevice && !retriedWithStandard) {
                    retriedWithStandard = true
                    startRecognition(false)
                } else {
                    callError(errorName(error))
                }
            }
        })
        val fd = runCatching {
            ParcelFileDescriptor.open(pcm, ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()
        if (fd == null) {
            cleanup()
            if (useOnDevice && !retriedWithStandard) {
                retriedWithStandard = true
                startRecognition(false)
            } else {
                callError("error")
            }
            return
        }
        audioPfd = fd
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, fd)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        }
        runCatching { r.startListening(intent) }.onFailure {
            val wasOnDevice = useOnDevice
            cleanup()
            if (wasOnDevice && !retriedWithStandard) {
                retriedWithStandard = true
                startRecognition(false)
            } else {
                callError("error")
            }
        }
    }

    private fun errorName(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH -> "no_match"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network"
        SpeechRecognizer.ERROR_AUDIO -> "audio"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "permission"
        else -> "error"
    }

    private fun callError(reason: String) {
        cleanup()
        errorCallback?.invoke(reason)
        currentWavPath = null
        resultCallback = null
        errorCallback = null
    }

    fun cancel() {
        finished = true
        resultCallback = null
        errorCallback = null
        currentWavPath = null
        runCatching { recognizer?.cancel() }
        cleanup()
    }

    private fun finish() {
        finished = true
        cleanup()
    }

    private fun cleanup() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { audioPfd?.close() }
        audioPfd = null
        runCatching { pcmFile?.delete() }
        pcmFile = null
    }
}
