package com.slideindex.app.widget.component.aitranslate

import android.content.Context
import android.content.SharedPreferences
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.translate.AiTranslationLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

data class AiTranslateSettingsState(
    val sourceLanguage: AiTranslationLanguage = AiTranslationLanguage.AUTO,
    val targetLanguage: AiTranslationLanguage = AiTranslationLanguage.AUTO,
    val preference: String = "",
    val ballXRatio: Float = -1f,
    val ballYRatio: Float = 0.42f,
)

/**
 * 「AI 翻译」微件与「屏幕翻译」共用的全局持久化状态。
 *
 * 独立 SharedPreferences（已在 SettingsBackupExternalStore 登记），
 * 确保微件和屏幕翻译悬浮控制条之间语言对实时同步。
 */
object AiTranslatePrefs {
    const val PREFS_NAME = "ai_translate_prefs"

    private const val KEY_SOURCE = "translation_source_language"
    private const val KEY_TARGET = "translation_target_language"
    private const val KEY_PREFERENCE = "translation_preference"
    private const val KEY_BALL_X = "translation_ball_x_ratio"
    private const val KEY_BALL_Y = "translation_ball_y_ratio"

    private val _state = MutableStateFlow(AiTranslateSettingsState())
    val state: StateFlow<AiTranslateSettingsState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context): AiTranslateSettingsState {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = prefs(context)
                    migrateLegacyTargetIfNeeded(context, prefs)
                    _state.value = readFrom(prefs)
                    loaded = true
                }
            }
        }
        return _state.value
    }

    fun setSourceLanguage(context: Context, lang: AiTranslationLanguage) {
        ensureLoaded(context)
        prefs(context).edit().putString(KEY_SOURCE, lang.id).apply()
        _state.update { it.copy(sourceLanguage = lang) }
    }

    fun setTargetLanguage(context: Context, lang: AiTranslationLanguage) {
        ensureLoaded(context)
        prefs(context).edit().putString(KEY_TARGET, lang.id).apply()
        _state.update { it.copy(targetLanguage = lang) }
    }

    fun swapLanguages(context: Context) {
        val current = ensureLoaded(context)
        if (current.sourceLanguage == AiTranslationLanguage.AUTO ||
            current.targetLanguage == AiTranslationLanguage.AUTO
        ) {
            return
        }
        val newSource = current.targetLanguage
        val newTarget = current.sourceLanguage
        prefs(context).edit()
            .putString(KEY_SOURCE, newSource.id)
            .putString(KEY_TARGET, newTarget.id)
            .apply()
        _state.update { it.copy(sourceLanguage = newSource, targetLanguage = newTarget) }
    }

    fun setPreference(context: Context, preference: String) {
        ensureLoaded(context)
        val trimmed = preference.trim()
        prefs(context).edit().putString(KEY_PREFERENCE, trimmed).apply()
        _state.update { it.copy(preference = trimmed) }
    }

    fun setBallPosition(context: Context, xRatio: Float, yRatio: Float) {
        ensureLoaded(context)
        val clampedX = xRatio.coerceIn(0f, 1f)
        val clampedY = yRatio.coerceIn(0f, 1f)
        prefs(context).edit()
            .putFloat(KEY_BALL_X, clampedX)
            .putFloat(KEY_BALL_Y, clampedY)
            .apply()
        _state.update { it.copy(ballXRatio = clampedX, ballYRatio = clampedY) }
    }

    fun exportJson(context: Context): String {
        val s = ensureLoaded(context)
        return JSONObject().apply {
            put(KEY_SOURCE, s.sourceLanguage.id)
            put(KEY_TARGET, s.targetLanguage.id)
            put(KEY_PREFERENCE, s.preference)
            put(KEY_BALL_X, s.ballXRatio.toDouble())
            put(KEY_BALL_Y, s.ballYRatio.toDouble())
        }.toString()
    }

    fun importJson(context: Context, raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val source = AiTranslationLanguage.fromId(obj.optString(KEY_SOURCE, "auto"))
        val target = AiTranslationLanguage.fromId(obj.optString(KEY_TARGET, "auto"))
        val pref = obj.optString(KEY_PREFERENCE, "")
        val bx = obj.optDouble(KEY_BALL_X, -1.0).toFloat()
        val by = obj.optDouble(KEY_BALL_Y, 0.42).toFloat()
        prefs(context).edit()
            .putString(KEY_SOURCE, source.id)
            .putString(KEY_TARGET, target.id)
            .putString(KEY_PREFERENCE, pref)
            .putFloat(KEY_BALL_X, bx)
            .putFloat(KEY_BALL_Y, by)
            .apply()
        _state.value = AiTranslateSettingsState(source, target, pref, bx, by)
        loaded = true
    }

    /**
     * 新 AI 翻译上线时没有带走旧的译文语言设置。只在新偏好从未落盘时迁移一次：
     * 显式选过的支持语种直接迁移；旧版默认「跟随应用语言」仅在当前解析为阿拉伯语时迁移，
     * 其余语言保留新版 AUTO/AUTO 的默认行为。
     */
    private fun migrateLegacyTargetIfNeeded(context: Context, prefs: SharedPreferences) {
        if (prefs.contains(KEY_SOURCE) || prefs.contains(KEY_TARGET)) return
        val settings = runCatching {
            OverlayDependencyAccess.overlayDependencies(context)?.settingsRepository?.readSnapshot()
        }.getOrNull() ?: return
        val appLocale = context.resources.configuration.locales[0]
        val migrated = AiTranslationLanguage.fromLegacyTarget(
            storedTarget = settings.floatBallTranslateTargetLang,
            appUiLanguageTag = settings.appUiLanguageTag,
            locale = appLocale,
        ) ?: return
        prefs.edit().putString(KEY_TARGET, migrated.id).apply()
    }

    private fun readFrom(prefs: SharedPreferences): AiTranslateSettingsState = AiTranslateSettingsState(
        sourceLanguage = AiTranslationLanguage.fromId(prefs.getString(KEY_SOURCE, "auto")),
        targetLanguage = AiTranslationLanguage.fromId(prefs.getString(KEY_TARGET, "auto")),
        preference = prefs.getString(KEY_PREFERENCE, "").orEmpty(),
        ballXRatio = prefs.getFloat(KEY_BALL_X, -1f),
        ballYRatio = prefs.getFloat(KEY_BALL_Y, 0.42f),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
