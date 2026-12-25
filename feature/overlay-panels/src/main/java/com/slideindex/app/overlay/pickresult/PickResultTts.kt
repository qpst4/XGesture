package com.slideindex.app.overlay.pickresult

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import com.slideindex.app.overlay.panels.R
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 取词面板的「朗读」：单实例 TTS，再点一次即停止（issue #50）。
 *
 * 生命周期跟着进程走：面板关闭不主动 shutdown（TTS 初始化要几百毫秒，反复开关面板会明显卡顿），
 * 只在 [stop] 时打断当前播报。
 */
object PickResultTts {
    private const val TAG = "PickResultTts"

    private var engine: TextToSpeech? = null
    private var initialized = false
    private var pendingText: String? = null

    /** 是否正在播报；面板上的图标据此在「朗读 / 停止」之间切换。 */
    var isSpeaking by mutableStateOf(false)
        private set

    fun toggle(context: Context, text: String) {
        if (isSpeaking) {
            stop()
            return
        }
        val body = text.trim()
        if (body.isEmpty()) return
        if (initialized) {
            speak(context, body)
        } else {
            pendingText = body
            ensureEngine(context)
        }
    }

    fun stop() {
        engine?.stop()
        isSpeaking = false
    }

    private fun ensureEngine(context: Context) {
        if (engine != null) return
        val appContext = context.applicationContext
        engine = TextToSpeech(appContext) { status ->
            initialized = status == TextToSpeech.SUCCESS
            if (!initialized) {
                Log.w(TAG, "TTS init failed: $status")
                pendingText = null
                return@TextToSpeech
            }
            engine?.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                    }
                }
            )
            pendingText?.let { speak(appContext, it) }
            pendingText = null
        }
    }

    private fun speak(context: Context, text: String) {
        val tts = engine ?: return
        val target = detectLocale(text)
        // 不能直接拿 defaultVoice 的语言去判断：回退值可能是英文，中文文本就会误报
        // “缺少语音包”。优先从系统已安装 voices 中找与文本语言一致的一份（本地语音优先），
        // 找不到再让系统按目标语言/仅语言代码选择。
        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        val candidates = voices.filter {
            it.locale.language.equals(target.language, ignoreCase = true)
        }
        val voice = candidates.firstOrNull {
            !it.isNetworkConnectionRequired &&
                it.locale.country.equals(target.country, ignoreCase = true)
        } ?: candidates.firstOrNull { !it.isNetworkConnectionRequired }
            ?: candidates.firstOrNull()

        val selected = voice != null && runCatching { tts.setVoice(voice) }.getOrDefault(
            TextToSpeech.ERROR,
        ) == TextToSpeech.SUCCESS
        val languageAvailable = selected ||
            runCatching { tts.setLanguage(target) }.getOrDefault(
                TextToSpeech.LANG_NOT_SUPPORTED,
            ) >= TextToSpeech.LANG_AVAILABLE ||
            (target.country.isNotEmpty() &&
                runCatching { tts.setLanguage(Locale(target.language)) }.getOrDefault(
                    TextToSpeech.LANG_NOT_SUPPORTED,
                ) >= TextToSpeech.LANG_AVAILABLE)
        if (!languageAvailable) {
            Toast.makeText(
                context.applicationContext,
                R.string.pick_result_tts_unavailable,
                Toast.LENGTH_SHORT,
            ).show()
            isSpeaking = false
            return
        }
        isSpeaking = true
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pick-${System.nanoTime()}")
    }

    private fun detectLocale(text: String): Locale {
        if (text.any { it in '\u4e00'..'\u9fff' }) return Locale.SIMPLIFIED_CHINESE
        if (text.any { it in '\u3040'..'\u30ff' }) return Locale.JAPANESE
        if (text.any { it in '\uac00'..'\ud7af' }) return Locale.KOREAN
        if (text.any { it in '\u0400'..'\u04ff' }) return Locale("ru", "RU")
        if (text.any { it in '\u0600'..'\u06ff' }) return Locale("ar", "SA")
        if (text.any { it in '\u0590'..'\u05ff' }) return Locale("he", "IL")
        if (text.any { it in '\u0e00'..'\u0e7f' }) return Locale("th", "TH")
        if (text.any { it in '\u0900'..'\u097f' }) return Locale("hi", "IN")
        return Locale.getDefault()
    }
}
