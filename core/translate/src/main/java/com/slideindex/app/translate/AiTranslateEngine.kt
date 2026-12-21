package com.slideindex.app.translate

import android.util.Log
import com.slideindex.app.common.llm.VlmModelCatalog
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * AI 翻译语种枚举（对齐「AI 翻译」微件与「屏幕翻译」控制条）。
 */
enum class AiTranslationLanguage(
    val id: String,
    val promptName: String?,
    val bcp47: String,
) {
    AUTO("auto", null, "auto"),
    ZH("zh", "简体中文", "zh-CN"), // i18n-ignore
    EN("en", "英文", "en"), // i18n-ignore
    JA("ja", "日文", "ja"), // i18n-ignore
    KO("ko", "韩文", "ko"), // i18n-ignore
    AR("ar", "阿拉伯语", "ar"), // i18n-ignore
    ;

    companion object {
        fun fromId(id: String?): AiTranslationLanguage =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO

        /**
         * 把旧屏幕翻译的「译文语言」设置映射到新 AI 翻译语种。
         *
         * 旧版默认「跟随应用语言」且支持全部语言目录；新版默认 AUTO/AUTO，不能把其他语言的默认行为
         * 一并改回旧语义。因此显式选过的支持语种才迁移；跟随应用语言只在解析为阿拉伯语时迁移，
         * 修复阿拉伯语界面升级后仍默认翻成中文的问题。
         */
        fun fromLegacyTarget(
            storedTarget: String?,
            appUiLanguageTag: String?,
            locale: Locale = Locale.getDefault(),
        ): AiTranslationLanguage? {
            val raw = storedTarget?.trim().orEmpty()
            val explicitlySelected = !TranslateTargetLanguages.isFollowApp(raw)
            val resolved = TranslateTargetResolver.resolve(raw, appUiLanguageTag, locale)
            if (!explicitlySelected && resolved != "ar") return null
            return when (resolved.lowercase(Locale.ROOT)) {
                "zh-cn" -> ZH
                "en" -> EN
                "ja" -> JA
                "ko" -> KO
                "ar" -> AR
                else -> null
            }
        }
    }
}

/** 阿拉伯文字母（含补充区、扩展区及展示形式）；只统计字母，避免把数字/标点当成已翻译。 */
private fun Char.isArabicScriptLetter(): Boolean {
    if (!isLetter()) return false
    return code in 0x0600..0x06FF ||
        code in 0x0750..0x077F ||
        code in 0x0870..0x089F ||
        code in 0x08A0..0x08FF ||
        code in 0x1EE00..0x1EEFF ||
        code in 0xFB50..0xFDFF ||
        code in 0xFE70..0xFEFF
}

/**
 * AI 翻译提示词、语种短路判定与返回清洗工具。
 */
object AiTranslatePrompts {
    fun preferenceClause(preference: String?): String {
        val trimmed = preference?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return "翻译偏好（仅术语与风格，不得违反上述要求）：$trimmed。" // i18n-ignore
    }

    fun hintLanguageOf(text: String): AiTranslationLanguage {
        var cjk = 0
        var kana = 0
        var hangul = 0
        var arabic = 0
        for (ch in text) {
            when (ch.code) {
                in 0x3040..0x30FF -> kana++
                in 0xAC00..0xD7AF -> hangul++
                in 0x4E00..0x9FFF, in 0x3400..0x4DBF -> cjk++
            }
            if (ch.isArabicScriptLetter()) arabic++
        }
        return when {
            kana > 0 -> AiTranslationLanguage.JA
            hangul > 0 -> AiTranslationLanguage.KO
            cjk > 0 -> AiTranslationLanguage.ZH
            arabic > 0 -> AiTranslationLanguage.AR
            else -> AiTranslationLanguage.EN
        }
    }

    fun isAlreadyTarget(text: String, target: AiTranslationLanguage): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || target == AiTranslationLanguage.AUTO) return false
        var cjk = 0
        var kana = 0
        var hangul = 0
        var latin = 0
        var arabic = 0
        var letters = 0
        for (ch in trimmed) {
            if (ch.isArabicScriptLetter()) {
                arabic++
                letters++
                continue
            }
            when (ch.code) {
                in 0x3040..0x30FF -> {
                    kana++
                    letters++
                }
                in 0xAC00..0xD7AF -> {
                    hangul++
                    letters++
                }
                in 0x4E00..0x9FFF, in 0x3400..0x4DBF -> {
                    cjk++
                    letters++
                }
                in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> {
                    latin++
                    letters++
                }
            }
        }
        if (letters == 0) return false
        return when (target) {
            AiTranslationLanguage.ZH -> cjk > 0 && kana == 0 && hangul == 0 && cjk >= latin
            AiTranslationLanguage.JA -> kana > 0
            AiTranslationLanguage.KO -> hangul > 0
            AiTranslationLanguage.EN -> latin > 0 && cjk == 0 && kana == 0 && hangul == 0 && arabic == 0
            AiTranslationLanguage.AR -> arabic > 0
            AiTranslationLanguage.AUTO -> false
        }
    }

    fun resolveEffectiveTarget(
        text: String,
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
    ): AiTranslationLanguage {
        if (target != AiTranslationLanguage.AUTO) return target
        if (source == AiTranslationLanguage.ZH) return AiTranslationLanguage.EN
        if (source != AiTranslationLanguage.AUTO) return AiTranslationLanguage.ZH
        return when (hintLanguageOf(text)) {
            AiTranslationLanguage.ZH -> AiTranslationLanguage.EN
            else -> AiTranslationLanguage.ZH
        }
    }

    fun singleTranslationPrompt(
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
        text: String,
        preference: String? = null,
    ): String {
        val pref = preferenceClause(preference)
        val effectiveTarget = resolveEffectiveTarget(text, source, target)
        val targetName = effectiveTarget.promptName ?: "简体中文" // i18n-ignore
        return when {
            source == AiTranslationLanguage.AUTO && target == AiTranslationLanguage.AUTO -> {
                val lead = when (hintLanguageOf(text)) {
                    AiTranslationLanguage.ZH -> "把下面的中文翻译成英文。" // i18n-ignore
                    AiTranslationLanguage.JA -> "把下面的日文翻译成简体中文。" // i18n-ignore
                    AiTranslationLanguage.KO -> "把下面的韩文翻译成简体中文。" // i18n-ignore
                    else -> "把下面的文本翻译成简体中文。" // i18n-ignore
                }
                "${lead}只输出译文本身，不要任何解释、不要引号、不要重复原文、不要输出“译文：”这类前缀。$pref\n\n$text" // i18n-ignore
            }
            source != AiTranslationLanguage.AUTO -> {
                val srcName = source.promptName ?: "原文" // i18n-ignore
                "把下面的文本从${srcName}翻译成${targetName}。只输出译文本身，不要任何解释、不要引号、不要重复原文。如果原文已经是${targetName}，就原样输出。$pref\n\n$text" // i18n-ignore
            }
            else -> {
                "把下面的文本翻译成${targetName}。只输出译文本身，不要任何解释、不要引号、不要重复原文。如果原文已经是${targetName}，就原样输出。$pref\n\n$text" // i18n-ignore
            }
        }
    }

    fun plainFallbackPrompt(
        target: AiTranslationLanguage,
        text: String,
        preference: String? = null,
    ): String {
        val targetName = target.promptName ?: "简体中文" // i18n-ignore
        val pref = preferenceClause(preference)
        val singleLine = text.replace('\n', ' ')
        return buildString {
            append("把下面这一行翻译成").append(targetName).append("。\n") // i18n-ignore
            if (pref.isNotEmpty()) append(pref).append('\n')
            append("只输出译文，不要引号、不要解释、不要 JSON、不要 Markdown。\n") // i18n-ignore
            append("# 输入\n") // i18n-ignore
            append(singleLine)
        }
    }

    fun batchTranslationPrompt(
        target: AiTranslationLanguage,
        lines: List<String>,
        preference: String? = null,
    ): String {
        val targetName = target.promptName ?: "简体中文" // i18n-ignore
        val pref = preferenceClause(preference)
        return buildString {
            append("把下面每一行翻译成").append(targetName) // i18n-ignore
            append("；如果该行已经是").append(targetName).append("，则原样输出。\n") // i18n-ignore
            if (pref.isNotEmpty()) append(pref).append('\n')
            append("必须保持行数与顺序，不要合并、拆分或遗漏任何一行。\n") // i18n-ignore
            append("只输出 JSON 对象：{\"translations\":[\"第1行译文\",\"第2行译文\"]}，数组长度必须等于输入行数（") // i18n-ignore
            append(lines.size)
            append(" 行），顺序与输入完全一致；不要 Markdown、不要解释。\n") // i18n-ignore
            append("# 输入\n") // i18n-ignore
            lines.forEachIndexed { idx, line ->
                append(idx + 1).append(". ").append(line.replace('\n', ' ')).append('\n')
            }
        }
    }

    fun cleanTranslation(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val end = text.lastIndexOf("```")
            if (end > 3) {
                text = text.substring(3, end).trim()
                val nl = text.indexOf('\n')
                if (nl > 0 && text.substring(0, nl).all { it.isLetter() || it == '-' }) {
                    text = text.substring(nl + 1).trim()
                }
            }
        }
        text = text.trim()
        if (text.length >= 2) {
            val first = text.first()
            val last = text.last()
            if ((first == '"' && last == '"') || (first == '“' && last == '”')) {
                text = text.substring(1, text.length - 1).trim()
            }
        }
        for (prefix in listOf("译文：", "译文:")) { // i18n-ignore
            if (text.startsWith(prefix)) {
                text = text.removePrefix(prefix).trim()
            }
        }
        return text
    }
}

/**
 * 面向「AI 翻译微件」与「屏幕翻译」的增强翻译客户端：
 * - 单条翻译（支持源/目标语言、偏好、语种短路）
 * - 批量翻译（并发分块 + 严格 JSON 契约 + 修复一次 + 递归拆半 + 单行降级）
 * - 若未配置 Cloud LLM，按需回退到已有 [TranslateService]（Google / ML Kit）
 */
@Singleton
class AiTranslatorEngine @Inject constructor(
    private val config: CloudLlmTranslateConfig,
    private val translateService: TranslateService,
) {
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(TRANSLATION_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TRANSLATION_TIMEOUT_SECONDS + 5, TimeUnit.SECONDS)
        .callTimeout(TRANSLATION_TIMEOUT_SECONDS + 5, TimeUnit.SECONDS)
        .build()

    fun isCloudConfigured(): Boolean = config.current().isConfigured

    suspend fun translateSingle(
        text: String,
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
        preference: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No text to translate"))
        }
        val effectiveTarget = AiTranslatePrompts.resolveEffectiveTarget(trimmed, source, target)
        if (AiTranslatePrompts.isAlreadyTarget(trimmed, effectiveTarget)) {
            return@withContext Result.success(trimmed)
        }
        val credentials = config.current()
        if (!credentials.isConfigured) {
            return@withContext fallbackViaLocalEngine(trimmed, effectiveTarget)
        }
        val prompt = AiTranslatePrompts.singleTranslationPrompt(source, target, trimmed, preference)
        requestChat(
            credentials = credentials,
            prompt = prompt,
            maxTokens = 4096,
            jsonMode = false,
            temperature = null,
        ).map { raw ->
            AiTranslatePrompts.cleanTranslation(raw).ifBlank {
                throw IllegalStateException("Model returned empty translation")
            }
        }
    }

    suspend fun translateBatch(
        lines: List<String>,
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
        preference: String? = null,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext Result.success(emptyList())
        val credentials = config.current()
        if (!credentials.isConfigured) {
            return@withContext translateBatchFallback(lines, source, target)
        }
        val results = lines.toMutableList()
        val semaphore = Semaphore(MAX_PARALLEL_BATCHES)
        val n = min(MAX_PARALLEL_BATCHES, ceil(lines.size / MIN_LINES_PER_BATCH.toDouble()).toInt().coerceAtLeast(1))
        val chunkSize = min(BATCH_SIZE, ceil(lines.size / n.toDouble()).toInt().coerceAtLeast(1))
        val indexedLines = lines.mapIndexed { idx, line -> idx to line }
        val chunks = indexedLines.chunked(chunkSize)

        runCatching {
            coroutineScope {
                chunks.map { chunk ->
                    async {
                        semaphore.withPermit {
                            translateChunk(
                                credentials = credentials,
                                chunk = chunk,
                                source = source,
                                target = target,
                                preference = preference,
                                results = results,
                            )
                        }
                    }
                }.awaitAll()
            }
            results.toList()
        }
    }

    private suspend fun translateBatchFallback(
        lines: List<String>,
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
    ): Result<List<String>> = runCatching {
        val semaphore = Semaphore(MAX_PARALLEL_BATCHES)
        coroutineScope {
            lines.map { line ->
                async {
                    semaphore.withPermit {
                        val effectiveTarget = AiTranslatePrompts.resolveEffectiveTarget(line, source, target)
                        if (AiTranslatePrompts.isAlreadyTarget(line, effectiveTarget)) {
                            line
                        } else {
                            fallbackViaLocalEngine(line, effectiveTarget).getOrDefault(line)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun fallbackViaLocalEngine(
        text: String,
        target: AiTranslationLanguage,
    ): Result<String> {
        return when (val r = translateService.translate(text, target.bcp47, TranslateEngine.GOOGLE)) {
            is TranslateResult.Success -> Result.success(r.translatedText)
            is TranslateResult.Failure -> {
                when (val ml = translateService.translate(text, target.bcp47, TranslateEngine.ML_KIT)) {
                    is TranslateResult.Success -> Result.success(ml.translatedText)
                    is TranslateResult.Failure -> Result.failure(
                        IllegalStateException(
                            "AI endpoint not configured and fallback failed (${r.message} / ${ml.message})",
                        ),
                    )
                }
            }
        }
    }

    private suspend fun translateChunk(
        credentials: CloudLlmTranslateCredentials,
        chunk: List<Pair<Int, String>>,
        source: AiTranslationLanguage,
        target: AiTranslationLanguage,
        preference: String?,
        results: MutableList<String>,
    ) {
        val pendingByTarget = linkedMapOf<AiTranslationLanguage, MutableList<Pair<Int, String>>>()
        for ((idx, text) in chunk) {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) continue
            val effectiveTarget = AiTranslatePrompts.resolveEffectiveTarget(trimmed, source, target)
            if (AiTranslatePrompts.isAlreadyTarget(trimmed, effectiveTarget)) {
                results[idx] = text
                continue
            }
            pendingByTarget.getOrPut(effectiveTarget) { mutableListOf() }.add(idx to trimmed)
        }
        for ((effectiveTarget, group) in pendingByTarget) {
            if (group.size == 1) {
                val (idx, text) = group[0]
                val prompt = AiTranslatePrompts.plainFallbackPrompt(effectiveTarget, text, preference)
                val translated = requestChat(
                    credentials = credentials,
                    prompt = prompt,
                    maxTokens = 1024,
                    jsonMode = false,
                    temperature = 0.0,
                ).getOrNull()?.let(AiTranslatePrompts::cleanTranslation)
                if (!translated.isNullOrBlank()) {
                    results[idx] = translated
                }
                continue
            }
            val translatedGroup = translateGroup(
                credentials = credentials,
                texts = group.map { it.second },
                target = effectiveTarget,
                preference = preference,
            )
            group.forEachIndexed { localIdx, (originalIdx, originalText) ->
                val out = translatedGroup.getOrNull(localIdx)?.trim()
                results[originalIdx] = if (!out.isNullOrEmpty()) out else originalText
            }
        }
    }

    private suspend fun translateGroup(
        credentials: CloudLlmTranslateCredentials,
        texts: List<String>,
        target: AiTranslationLanguage,
        preference: String?,
    ): List<String> {
        if (texts.size == 1) {
            val prompt = AiTranslatePrompts.plainFallbackPrompt(target, texts[0], preference)
            val single = requestChat(
                credentials = credentials,
                prompt = prompt,
                maxTokens = 1024,
                jsonMode = false,
                temperature = 0.0,
            ).getOrNull()?.let(AiTranslatePrompts::cleanTranslation)
            return listOf(if (!single.isNullOrBlank()) single else texts[0])
        }

        val prompt = AiTranslatePrompts.batchTranslationPrompt(target, texts, preference)
        val firstRawResult = requestChat(
            credentials = credentials,
            prompt = prompt,
            maxTokens = 4096,
            jsonMode = true,
            temperature = 0.0,
        )
        val firstRaw = firstRawResult.getOrElse { firstErr ->
            if (firstErr.message?.contains("timeout", ignoreCase = true) == true) {
                throw firstErr
            }
            // 服务端不支持 json_object 模式时降级普通模式试一次
            requestChat(
                credentials = credentials,
                prompt = prompt,
                maxTokens = 4096,
                jsonMode = false,
                temperature = 0.0,
            ).getOrThrow()
        }

        parseStrictBatch(firstRaw, texts.size)?.let { return it }

        // 修复一次
        val repairPrompt = "上次输出无法解析（${firstRaw.take(120)}），请严格按格式重新输出：\n$prompt" // i18n-ignore
        val repairedRaw = requestChat(
            credentials = credentials,
            prompt = repairPrompt,
            maxTokens = 4096,
            jsonMode = false,
            temperature = 0.0,
        ).getOrNull()
        if (repairedRaw != null) {
            parseStrictBatch(repairedRaw, texts.size)?.let { return it }
        }

        // 递归拆半重试
        val mid = texts.size / 2
        val left = translateGroup(credentials, texts.subList(0, mid), target, preference)
        val right = translateGroup(credentials, texts.subList(mid, texts.size), target, preference)
        return left + right
    }

    private fun parseStrictBatch(raw: String, expectedSize: Int): List<String>? {
        val objStart = raw.indexOf('{')
        val objEnd = raw.lastIndexOf('}')
        if (objStart in 0 until objEnd) {
            val sub = raw.substring(objStart, objEnd + 1)
            runCatching {
                val arr = jsonParser.parseToJsonElement(sub).jsonObject["translations"]?.jsonArray
                if (arr != null) {
                    parseTranslationArray(arr, expectedSize)?.let { return it }
                }
            }
        }
        val arrStart = raw.indexOf('[')
        val arrEnd = raw.lastIndexOf(']')
        if (arrStart in 0 until arrEnd) {
            val sub = raw.substring(arrStart, arrEnd + 1)
            runCatching {
                val arr = jsonParser.parseToJsonElement(sub).jsonArray
                parseTranslationArray(arr, expectedSize)?.let { return it }
            }
        }
        return null
    }

    private fun parseTranslationArray(arr: JsonArray, expectedSize: Int): List<String>? {
        if (arr.size != expectedSize) return null
        val first = arr.firstOrNull() ?: return null
        if (first is JsonObject) {
            val mapped = arrayOfNulls<String>(expectedSize)
            for (el in arr) {
                val obj = el as? JsonObject ?: return null
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
                if (id !in 1..expectedSize) return null
                val text = obj["text"]?.jsonPrimitive?.content
                    ?.let(AiTranslatePrompts::cleanTranslation)
                    ?.takeIf { it.isNotEmpty() } ?: return null
                if (mapped[id - 1] != null) return null
                mapped[id - 1] = text
            }
            return mapped.map { it ?: return null }
        }
        val list = arr.map { el ->
            el.jsonPrimitive.content
                .let(AiTranslatePrompts::cleanTranslation)
                .takeIf { it.isNotEmpty() } ?: return null
        }
        return list
    }

    private fun requestChat(
        credentials: CloudLlmTranslateCredentials,
        prompt: String,
        maxTokens: Int,
        jsonMode: Boolean,
        temperature: Double?,
    ): Result<String> {
        val cleanBaseUrl = credentials.baseUrl.trim()
            .let { if (it.endsWith("/chat/completions", ignoreCase = true)) it.dropLast(17) else it }
            .trimEnd('/')
        val endpoint = "$cleanBaseUrl/chat/completions"
        val profile = VlmModelCatalog.requestProfile(credentials.model)

        val bodyJson = buildJsonObject {
            put("model", credentials.model)
            put("max_tokens", maxTokens)
            put("stream", false)
            if (jsonMode) {
                put("response_format", buildJsonObject { put("type", "json_object") })
            }
            if (temperature != null && profile.supportsTemperature) {
                put("temperature", temperature)
            }
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        return runCatching {
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${credentials.apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val responseStr = response.body.string()
                if (!response.isSuccessful) {
                    val serverMsg = extractServerMessage(responseStr)
                    val msg = when (response.code) {
                        401 -> "Invalid or unauthorized API key"
                        403 -> "Access denied: insufficient permissions or model not enabled"
                        404 -> "Endpoint not found (404); check if /v1 is missing"
                        429 -> "Rate limited or quota exceeded (429)"
                        in 500..599 -> "Server error (${response.code})"
                        else -> "Request failed (${response.code})"
                    }
                    val detail = if (serverMsg.isNotBlank()) "$msg: $serverMsg" else msg
                    throw IllegalStateException(detail)
                }
                val root = jsonParser.parseToJsonElement(responseStr).jsonObject
                val choices = root["choices"]?.jsonArray
                    ?: throw IllegalStateException("Response missing valid choices")
                val firstChoice = choices.firstOrNull()?.jsonObject
                    ?: throw IllegalStateException("Response missing valid choices")
                val msgObj = firstChoice["message"]?.jsonObject
                    ?: throw IllegalStateException("Response missing valid message")
                val content = msgObj["content"]?.jsonPrimitive?.content
                    ?: msgObj["reasoning_content"]?.jsonPrimitive?.content
                    ?: ""
                if (content.isBlank()) {
                    throw IllegalStateException("Model returned empty content; check model name (${credentials.model})")
                }
                content
            }
        }.onFailure { err ->
            Log.w(TAG, "AI translation request failed: ${err.message}")
        }
    }

    private fun extractServerMessage(body: String): String = runCatching {
        val obj = jsonParser.parseToJsonElement(body).jsonObject
        obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
            ?: obj["message"]?.jsonPrimitive?.content
            ?: ""
    }.getOrDefault("")

    companion object {
        private const val TAG = "AiTranslatorEngine"
        private const val TRANSLATION_TIMEOUT_SECONDS = 45L
        private const val BATCH_SIZE = 20
        private const val MAX_PARALLEL_BATCHES = 3
        private const val MIN_LINES_PER_BATCH = 8
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
