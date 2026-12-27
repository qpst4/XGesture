package com.slideindex.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

sealed interface AiServiceResult<out T> {
    data class Success<T>(val value: T) : AiServiceResult<T>
    data class Failure(val message: String) : AiServiceResult<Nothing>
}

/** 新「AI 服务」使用的 OpenAI 兼容接口客户端（连接、模型列表、识别测试）。 */
object AiServiceClient {
    private val http = OkHttpClient.Builder()
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalize(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return trimmed
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun okhttp3.HttpUrl.isLoopback() =
        host == "localhost" || host == "127.0.0.1" || host == "::1"

    fun allowsKeylessConnection(baseUrl: String): Boolean {
        val url = normalize(baseUrl).toHttpUrlOrNull() ?: return false
        return !url.isHttps && url.isLoopback()
    }

    private fun requestBuilder(endpoint: String, apiKey: String): Request.Builder {
        val url = endpoint.toHttpUrl()
        val request = Request.Builder().url(url)
        if (url.isHttps) {
            require(apiKey.isNotBlank()) { "缺少 API Key" } // i18n-ignore
            return request.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }
        require(url.isLoopback()) { "远程模型服务请使用 HTTPS" } // i18n-ignore
        require(apiKey.isBlank()) { "本机 HTTP 服务请留空 API Key" } // i18n-ignore
        return request
    }

    private fun modelsEndpoint(baseUrl: String): String {
        val base = normalize(baseUrl)
        return when {
            base.endsWith("/models", ignoreCase = true) -> base
            Regex("/(v\\d+[a-zA-Z0-9]*)$").containsMatchIn(base) -> "$base/models"
            else -> "$base/v1/models"
        }
    }

    private fun chatEndpoint(baseUrl: String): String {
        val base = normalize(baseUrl)
        return when {
            base.endsWith("/chat/completions", ignoreCase = true) -> base
            Regex("/(v\\d+[a-zA-Z0-9]*)$").containsMatchIn(base) -> "$base/chat/completions"
            else -> "$base/v1/chat/completions"
        }
    }

    fun fetchModels(baseUrl: String, apiKey: String): AiServiceResult<List<String>> {
        if (baseUrl.isBlank()) return AiServiceResult.Failure("缺少接口地址") // i18n-ignore
        return runCatching {
            val request = requestBuilder(modelsEndpoint(baseUrl), apiKey)
                .get()
                .build()
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AiServiceResult.Failure("HTTP ${response.code}")
                }
                val array = JSONObject(body).optJSONArray("data")
                    ?: return AiServiceResult.Failure("返回格式不支持") // i18n-ignore
                val ids = buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optString("id").trim()
                        if (id.isNotBlank()) add(id)
                    }
                }.distinct().sorted()
                if (ids.isEmpty()) AiServiceResult.Failure("模型列表为空") // i18n-ignore
                else AiServiceResult.Success(ids)
            }
        }.getOrElse { AiServiceResult.Failure(it.message ?: "网络错误") } // i18n-ignore
    }

    fun testConnection(
        baseUrl: String,
        apiKey: String,
        model: String? = null,
    ): AiServiceResult<String> {
        return when (val result = fetchModels(baseUrl, apiKey)) {
            is AiServiceResult.Failure -> result
            is AiServiceResult.Success -> {
                val target = model?.trim().orEmpty()
                if (target.isNotBlank() && target !in result.value) {
                    AiServiceResult.Failure("模型列表中找不到 $target") // i18n-ignore
                } else {
                    AiServiceResult.Success("连接成功，共 ${result.value.size} 个模型") // i18n-ignore
                }
            }
        }
    }

    /** 将选中的测试图片压缩后转成 OpenAI 兼容的 data URL。 */
    fun imageDataUrl(context: Context, uri: Uri): String? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val maxSide = 1600
            val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height).coerceAtLeast(1))
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                source
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (bitmap !== source) bitmap.recycle()
            source.recycle()
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }


    private fun inputWithTimeContext(input: String): String {
        val now = ZonedDateTime.now()
        val time = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss XXX"))
        return "当前时间：$time\n时区：${ZoneId.systemDefault().id}\n\n$input" // i18n-ignore
    }

    private fun appendTimeRule(builder: StringBuilder, scene: AiScene) {
        val lead = scene.leadMinutes.coerceAtLeast(0)
        when (scene.timeRule) {
            AiTimeRule.LEAD -> builder.append(
                "\n时间规则：事件提前提醒（提前 $lead 分钟）。" + // i18n-ignore
                    "eventAt 写事件实际发生时间；remindAt 写 eventAt 减去 $lead 分钟后的提醒时间。" + // i18n-ignore
                    "无法确定 eventAt 时 remindAt 填 null。", // i18n-ignore
            ) // i18n-ignore
            AiTimeRule.DIRECT -> builder.append(
                "\n时间规则：直接提醒。eventAt 写事件发生时间，remindAt 与 eventAt 相同，不要提前。", // i18n-ignore
            ) // i18n-ignore
            AiTimeRule.NONE -> builder.append(
                "\n时间规则：不生成提醒。eventAt 可以为空，remindAt 一律填 null。", // i18n-ignore
            ) // i18n-ignore
        }
    }

    /** 合并多个启用场景的提示词，用于一次识别请求（而不是向模型发多轮测试）。 */
    private fun buildCombinedPrompt(scenes: List<AiScene>): String = buildString {
        append("请根据以下识别场景对输入内容进行结构化提取，只返回 JSON 数组，不要输出 Markdown 代码块或解释。\n") // i18n-ignore
        scenes.forEach { scene ->
            append("\n【").append(scene.name).append("】\n") // i18n-ignore
            append(scene.promptFragment.trim())
            val typeNames = scene.types.joinToString("、") { it.id } // i18n-ignore
            if (typeNames.isNotBlank()) {
                append("\n类型名称：").append(typeNames.trim()) // i18n-ignore
            }
            appendTimeRule(this, scene)
        }
        append("\n\n每个结果必须包含 title 和 type；不要编造输入中不存在的信息。") // i18n-ignore
    }

    /**
     * 流式识别：OpenAI 兼容 `/chat/completions` 的 `stream=true` SSE 响应。
     * 有图片时只发送图片，不再附加待测文本；否则只发送待测文本。
     * 每收到一段增量就回调 [onDelta]，最后返回累计的完整内容。
     */
    suspend fun recognizeStream(
        baseUrl: String,
        apiKey: String,
        model: String,
        scenes: List<AiScene>,
        input: String,
        imageDataUrl: String?,
        onDelta: suspend (String) -> Unit,
        audioBase64: String? = null,
        audioFormat: String? = "wav",
    ): AiServiceResult<String> {
        val first = recognizeStreamOnce(
            baseUrl, apiKey, model, scenes, input, imageDataUrl, onDelta,
            audioBase64, audioFormat, "input_audio",
        )
        if (audioBase64.isNullOrBlank() || first !is AiServiceResult.Failure ||
            !first.message.contains("HTTP 400") ||
            first.message.contains("input_audio")
        ) {
            return first
        }
        // 部分 OpenAI 兼容服务只接受 audio_url 的音频内容格式，400 时再试一次。
        return recognizeStreamOnce(
            baseUrl, apiKey, model, scenes, input, imageDataUrl, onDelta,
            audioBase64, audioFormat, "audio_url",
        )
    }

    private suspend fun recognizeStreamOnce(
        baseUrl: String,
        apiKey: String,
        model: String,
        scenes: List<AiScene>,
        input: String,
        imageDataUrl: String?,
        onDelta: suspend (String) -> Unit,
        audioBase64: String?,
        audioFormat: String?,
        audioContentType: String,
    ): AiServiceResult<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext AiServiceResult.Failure("缺少接口地址") // i18n-ignore
        if (model.isBlank()) return@withContext AiServiceResult.Failure("请选择模型") // i18n-ignore
        if (scenes.isEmpty()) return@withContext AiServiceResult.Failure("没有启用的识别场景") // i18n-ignore
        val systemPrompt = buildCombinedPrompt(scenes)
        val contextualInput = inputWithTimeContext(input)
        val audioPart = if (audioContentType == "audio_url") {
            JSONObject()
                .put("type", "audio_url")
                .put(
                    "audio_url",
                    JSONObject().put(
                        "url",
                        "data:audio/${audioFormat ?: "wav"};base64,$audioBase64",
                    ),
                )
        } else {
            JSONObject()
                .put("type", "input_audio")
                .put(
                    "input_audio",
                    JSONObject()
                        .put("data", audioBase64)
                        .put("format", audioFormat ?: "wav"),
                )
        }
        val userContent: Any = if (!audioBase64.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", contextualInput))
                .put(audioPart)
        } else if (!imageDataUrl.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", contextualInput))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", imageDataUrl)),
                )
        } else {
            contextualInput
        }
        val payload = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userContent)),
            )
            .put("temperature", 0.1)
            .put("stream", true)
        try {
            val request = requestBuilder(chatEndpoint(baseUrl), apiKey)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val detail = runCatching { response.body?.string()?.take(400) }.getOrNull().orEmpty()
                    return@withContext AiServiceResult.Failure(
                        "HTTP ${response.code}" + if (detail.isNotBlank()) ": $detail" else "",
                    )
                }
                val source = response.body?.source()
                    ?: return@withContext AiServiceResult.Failure("返回内容为空") // i18n-ignore
                val accumulated = StringBuilder()
                var sawSse = false
                val plainBody = StringBuilder()
                while (true) {
                    val rawLine = source.readUtf8Line() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("data:")) {
                        sawSse = true
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val delta = obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content")
                            .orEmpty()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            onDelta(delta)
                        }
                    } else if (!sawSse) {
                        plainBody.append(line)
                    }
                }
                if (!sawSse && plainBody.isNotEmpty()) {
                    val content = runCatching {
                        JSONObject(plainBody.toString())
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                    }.getOrDefault("")
                    if (content.isNotBlank()) {
                        accumulated.append(content)
                        onDelta(content)
                    }
                }
                if (accumulated.isEmpty()) {
                    AiServiceResult.Failure("返回内容为空") // i18n-ignore
                } else {
                    AiServiceResult.Success(accumulated.toString())
                }
            }
        } catch (error: Exception) {
            AiServiceResult.Failure(error.message ?: "网络错误") // i18n-ignore
        }
    }

    /** 给注入文本的 AI 条目调用：普通聊天补全（非流式），返回完整回答。 */
    suspend fun chatText(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
    ): AiServiceResult<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext AiServiceResult.Failure("缺少接口地址") // i18n-ignore
        if (model.isBlank()) return@withContext AiServiceResult.Failure("请选择模型") // i18n-ignore
        val payload = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", prompt)),
            )
        try {
            val request = requestBuilder(chatEndpoint(baseUrl), apiKey)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiServiceResult.Failure("HTTP ${response.code}")
                }
                val content = JSONObject(response.body?.string().orEmpty())
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (content.isBlank()) {
                    AiServiceResult.Failure("返回内容为空") // i18n-ignore
                } else {
                    AiServiceResult.Success(content)
                }
            }
        } catch (error: Exception) {
            AiServiceResult.Failure(error.message ?: "网络错误") // i18n-ignore
        }
    }

    /** 给注入文本的 AI 条目调用：流式聊天补全，逐段回调增量。 */
    suspend fun chatTextStream(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        onDelta: suspend (String) -> Unit,
    ): AiServiceResult<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext AiServiceResult.Failure("缺少接口地址") // i18n-ignore
        if (model.isBlank()) return@withContext AiServiceResult.Failure("请选择模型") // i18n-ignore
        val payload = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", prompt)),
            )
            .put("stream", true)
        try {
            val request = requestBuilder(chatEndpoint(baseUrl), apiKey)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiServiceResult.Failure("HTTP ${response.code}")
                }
                val source = response.body?.source()
                    ?: return@withContext AiServiceResult.Failure("返回内容为空") // i18n-ignore
                val accumulated = StringBuilder()
                var sawSse = false
                val plainBody = StringBuilder()
                while (true) {
                    val rawLine = source.readUtf8Line() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("data:")) {
                        sawSse = true
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val delta = obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content")
                            .orEmpty()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            onDelta(delta)
                        }
                    } else if (!sawSse) {
                        plainBody.append(line)
                    }
                }
                if (!sawSse && plainBody.isNotEmpty()) {
                    val content = runCatching {
                        JSONObject(plainBody.toString())
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                    }.getOrDefault("")
                    if (content.isNotBlank()) {
                        accumulated.append(content)
                        onDelta(content)
                    }
                }
                if (accumulated.isEmpty()) {
                    AiServiceResult.Failure("返回内容为空") // i18n-ignore
                } else {
                    AiServiceResult.Success(accumulated.toString())
                }
            }
        } catch (error: Exception) {
            AiServiceResult.Failure(error.message ?: "网络错误") // i18n-ignore
        }
    }

    fun recognize(
        baseUrl: String,
        apiKey: String,
        model: String,
        scene: AiScene,
        input: String,
        imageDataUrl: String?,
    ): AiServiceResult<String> {
        if (baseUrl.isBlank()) return AiServiceResult.Failure("缺少接口地址") // i18n-ignore
        if (model.isBlank()) return AiServiceResult.Failure("请选择模型") // i18n-ignore
        val systemPrompt = buildString {
            append(scene.promptFragment.trim())
            val typeNames = scene.types.joinToString("、") { it.id } // i18n-ignore
            if (typeNames.isNotBlank()) {
                append("\n\n类型名称：").append(typeNames.trim()) // i18n-ignore
            }
            appendTimeRule(this, scene)
            append("\n\n请只返回 JSON 数组，不要输出 Markdown 代码块或解释。") // i18n-ignore
        }
        val contextualInput = inputWithTimeContext(input)
        val userContent: Any = if (!imageDataUrl.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", contextualInput))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", imageDataUrl)),
                )
        } else {
            contextualInput
        }
        val payload = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userContent)),
            )
            .put("temperature", 0.1)
        return runCatching {
            val request = requestBuilder(chatEndpoint(baseUrl), apiKey)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AiServiceResult.Failure("HTTP ${response.code}")
                }
                val content = JSONObject(body)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (content.isBlank()) AiServiceResult.Failure("返回内容为空") // i18n-ignore
                else AiServiceResult.Success(content)
            }
        }.getOrElse { AiServiceResult.Failure(it.message ?: "网络错误") } // i18n-ignore
    }
}
