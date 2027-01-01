package com.slideindex.app.todo

import android.content.Context
import android.net.Uri
import com.slideindex.app.ai.AiOcrRuleSet
import com.slideindex.app.ai.AiScene
import com.slideindex.app.ai.AiServiceClient
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ai.AiTimeRule
import com.slideindex.app.service.AccessibilityTextExtractor
import com.slideindex.app.service.SlideIndexAccessibilityService
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.io.File

private data class RecognizedTodo(
    val title: String,
    val type: String,
    val notes: String,
    val status: String,
    val completed: Boolean,
    val remindAtEpochMs: Long?,
    val pinned: Boolean,
)

data class TodoDraftRecognition(
    val title: String,
    val type: String,
    val notes: String,
    val status: String,
    val remindAtEpochMs: Long?,
    val pinned: Boolean,
)

object TodoRecognitionRunner {
    private val codeRegex = Regex("(?i)([A-Z]-?\\d(?:-\\d{2,5})?|#?\\d{2,5}|[A-Z]{1,2}\\d{2,4})")
    private val clockRegex = Regex("(今天|明天|后天)?\\s*(上午|下午|晚上|中午)?\\s*(\\d{1,2})[:：](\\d{2})") // i18n-ignore
    private val dateRegex = Regex("(\\d{1,2})月(\\d{1,2})日") // i18n-ignore

    suspend fun run(context: Context, mode: TodoRecognitionMode): Result<Int> =
        runWithInput(context, captureScreenText(context), mode)

    suspend fun runWithInput(
        context: Context,
        input: String,
        mode: TodoRecognitionMode,
        imagePath: String? = null,
        audioPath: String? = null,
    ): Result<Int> {
        if (input.isBlank()) return Result.failure(IllegalStateException("未获取到屏幕文字")) // i18n-ignore
        val drafts = when (mode) {
            TodoRecognitionMode.OCR -> recognizeWithRules(context, input)
            TodoRecognitionMode.AI -> recognizeWithAi(context, input).getOrElse { return Result.failure(it) }
        }
        if (drafts.isEmpty()) return Result.success(0)
        saveDrafts(context, drafts, imagePath, audioPath)
        return Result.success(drafts.size)
    }

    fun addDirectTodo(
        context: Context,
        text: String,
        pinned: Boolean,
        imagePath: String? = null,
        audioPath: String? = null,
    ): Boolean {
        val lines = text.trim().lines().map { it.trim() }.filter { it.isNotBlank() }
        val title = lines.firstOrNull()?.take(120)?.ifBlank { null }
            ?: return false
        val notes = lines.drop(1).joinToString("\n")
        val now = System.currentTimeMillis()
        val item = TodoItem(
            id = TodoStore.newId(),
            title = title,
            notes = notes,
            imagePaths = listOfNotNull(imagePath),
            audioPaths = listOfNotNull(audioPath),
            pinned = pinned,
            createdAtEpochMs = now,
        )
        TodoStore.upsert(context, item)
        return true
    }

    suspend fun recognizeTextDraft(
        context: Context,
        input: String,
    ): Result<TodoDraftRecognition?> {
        if (input.isBlank()) return Result.failure(IllegalStateException("未获取到文字")) // i18n-ignore
        val settings = AiServiceStore.loadRecognitionSettings(context)
        val connection = settings.connectionId?.let { AiServiceStore.connectionById(context, it) }
            ?: return Result.failure(IllegalStateException("请先在模型接入中配置服务商和 API Key")) // i18n-ignore
        if (settings.model.isBlank()) {
            return Result.failure(IllegalStateException("请选择模型")) // i18n-ignore
        }
        val scenes = AiServiceStore.loadScenes(context).filter { it.enabled }
        if (scenes.isEmpty()) {
            return Result.failure(IllegalStateException("没有启用的识别场景")) // i18n-ignore
        }
        val outcome = AiServiceClient.recognizeStream(
            baseUrl = connection.baseUrl,
            apiKey = connection.apiKey,
            model = settings.model,
            scenes = scenes,
            input = input,
            imageDataUrl = null,
            onDelta = {},
        )
        val raw = when (outcome) {
            is AiServiceResult.Success -> outcome.value
            is AiServiceResult.Failure -> return Result.failure(IllegalStateException(outcome.message))
        }
        val draft = parseAiResult(raw, scenes).firstOrNull()
        return Result.success(
            draft?.let {
                TodoDraftRecognition(
                    title = it.title,
                    type = it.type,
                    notes = it.notes,
                    status = it.status,
                    remindAtEpochMs = it.remindAtEpochMs,
                    pinned = it.pinned,
                )
            },
        )
    }

    suspend fun recognizeImageDraft(
        context: Context,
        imagePath: String,
        hint: String = "",
    ): Result<TodoDraftRecognition?> {
        val settings = AiServiceStore.loadRecognitionSettings(context)
        val connection = settings.connectionId?.let { AiServiceStore.connectionById(context, it) }
            ?: return Result.failure(IllegalStateException("请先在模型接入中配置服务商和 API Key")) // i18n-ignore
        if (settings.model.isBlank()) {
            return Result.failure(IllegalStateException("请选择模型")) // i18n-ignore
        }
        val scenes = AiServiceStore.loadScenes(context).filter { it.enabled }
        if (scenes.isEmpty()) {
            return Result.failure(IllegalStateException("没有启用的识别场景")) // i18n-ignore
        }
        val imageData = AiServiceClient.imageDataUrl(context, Uri.fromFile(File(imagePath)))
            ?: return Result.failure(IllegalStateException("图片读取失败")) // i18n-ignore
        val outcome = AiServiceClient.recognizeStream(
            baseUrl = connection.baseUrl,
            apiKey = connection.apiKey,
            model = settings.model,
            scenes = scenes,
            input = hint,
            imageDataUrl = imageData,
            onDelta = {},
        )
        val raw = when (outcome) {
            is AiServiceResult.Success -> outcome.value
            is AiServiceResult.Failure -> return Result.failure(IllegalStateException(outcome.message))
        }
        val draft = parseAiResult(raw, scenes).firstOrNull()
        return Result.success(
            draft?.let {
                TodoDraftRecognition(
                    title = it.title,
                    type = it.type,
                    notes = it.notes,
                    status = it.status,
                    remindAtEpochMs = it.remindAtEpochMs,
                    pinned = it.pinned,
                )
            },
        )
    }

    fun saveAiRecognitionResult(
        context: Context,
        raw: String,
        scenes: List<AiScene>,
        imagePath: String? = null,
    ): Int {
        val drafts = parseAiResult(raw, scenes)
        if (drafts.isNotEmpty()) saveDrafts(context, drafts, imagePath)
        return drafts.size
    }

    fun saveOcrRecognitionResult(context: Context, text: String): Int {
        val drafts = recognizeWithRules(context, text)
        if (drafts.isNotEmpty()) saveDrafts(context, drafts)
        return drafts.size
    }

    private fun captureScreenText(context: Context): String {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return ""
        val blocks = AccessibilityTextExtractor.collectAllScreenTextBlocks(
            service,
            excludePackageNames = setOf(context.packageName),
        )
        return blocks
            .sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
    }

    private fun recognizeWithRules(context: Context, input: String): List<RecognizedTodo> {
        val rules = AiServiceStore.loadOcrRules(context)
        val drafts = mutableListOf<RecognizedTodo>()
        listOf(
            Triple(rules.takeout, "取餐码", "待取餐"), // i18n-ignore
            Triple(rules.express, "取件码", "待取件"), // i18n-ignore
        ).forEach { (rule, defaultType, defaultStatus) ->
            val keywords = splitValues(rule.keywords)
            val brands = splitValues(rule.brands)
            val regexes = rule.regexes.lines().map { it.trim() }.filter { it.isNotBlank() }
                .mapNotNull { runCatching { Regex(it) }.getOrNull() }
            input.lines().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.length < 2) return@forEach
                val brand = brands.firstOrNull { line.contains(it, ignoreCase = true) }
                val matchedKeyword = keywords.firstOrNull { line.contains(it, ignoreCase = true) }
                if (brand == null && matchedKeyword == null) return@forEach
                val code = regexes.firstNotNullOfOrNull { it.find(line)?.value }
                    ?: codeRegex.find(line)?.groupValues?.getOrNull(1)
                    ?: return@forEach
                if (code.isBlank()) return@forEach
                val type = when {
                    line.contains("取餐") -> "取餐码" // i18n-ignore
                    line.contains("排队") || line.contains("叫号") -> "排队号" // i18n-ignore
                    else -> defaultType
                }
                val remindAt = parseLineTime(line)
                drafts += RecognizedTodo(
                    title = code.trim(),
                    type = type,
                    notes = line,
                    status = defaultStatus,
                    completed = false,
                    remindAtEpochMs = remindAt,
                    pinned = true,
                )
            }
        }
        return drafts.distinctBy { it.title to it.remindAtEpochMs }
    }

    private suspend fun recognizeWithAi(
        context: Context,
        input: String,
    ): Result<List<RecognizedTodo>> {
        val settings = AiServiceStore.loadRecognitionSettings(context)
        val connection = settings.connectionId?.let { AiServiceStore.connectionById(context, it) }
        if (connection == null) return Result.failure(IllegalStateException("请先在模型接入中配置服务商和 API Key")) // i18n-ignore
        if (settings.model.isBlank()) return Result.failure(IllegalStateException("请选择模型")) // i18n-ignore
        val scenes = AiServiceStore.loadScenes(context).filter { it.enabled }
        if (scenes.isEmpty()) return Result.failure(IllegalStateException("没有启用的识别场景")) // i18n-ignore
        val outcome = AiServiceClient.recognizeStream(
            baseUrl = connection.baseUrl,
            apiKey = connection.apiKey,
            model = settings.model,
            scenes = scenes,
            input = input,
            imageDataUrl = null,
            onDelta = {},
        )
        val raw = (outcome as? AiServiceResult.Success)?.value
            ?: return Result.failure(IllegalStateException((outcome as? AiServiceResult.Failure)?.message ?: "AI 识别失败")) // i18n-ignore
        return runCatching { parseAiResult(raw, scenes) }
    }

    private fun parseAiResult(raw: String, scenes: List<AiScene>): List<RecognizedTodo> {
        val json = extractJsonArray(raw)
        val typesToScene = scenes.flatMap { scene -> scene.types.map { it.id to scene } }.toMap()
        val result = mutableListOf<RecognizedTodo>()
        for (i in 0 until json.length()) {
            val obj = json.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            val type = obj.optString("type").trim()
            val scene = typesToScene[type]
                ?: scenes.firstOrNull {
                    it.id == type || it.name == type || it.types.any { t -> t.id == type }
                }
                ?: scenes.firstOrNull()
            val status = obj.optString("status").trim()
            val info = obj.optString("info").trim()
            val brand = obj.optString("brand").trim()
            val place = obj.optString("place").trim()
            val notes = buildList {
                if (info.isNotBlank()) add(info)
                if (brand.isNotBlank()) add("品牌：$brand") // i18n-ignore
                if (place.isNotBlank()) add("地点：$place") // i18n-ignore
            }.joinToString("\n")
            val eventAt = parseIsoTime(obj.optString("eventAt"))
            val explicitRemindAt = parseIsoTime(obj.optString("remindAt"))
            val remindAt = when (scene?.timeRule) {
                AiTimeRule.LEAD -> eventAt?.minus(
                    scene.leadMinutes.coerceAtLeast(0) * 60_000L,
                ) ?: explicitRemindAt
                AiTimeRule.NONE -> null
                AiTimeRule.DIRECT -> explicitRemindAt ?: eventAt
                null -> explicitRemindAt ?: eventAt
            }
            result += RecognizedTodo(
                title = title,
                type = type,
                notes = notes,
                status = status,
                completed = isCompletedStatus(status),
                remindAtEpochMs = remindAt,
                pinned = scene?.pinned == true,
            )
        }
        return result
    }

    private fun saveDrafts(
        context: Context,
        drafts: List<RecognizedTodo>,
        imagePath: String? = null,
        audioPath: String? = null,
    ) {
        val tags = TodoStore.loadTags(context).toMutableList()
        val colors = listOf(0xFF5B8DEF, 0xFF43B581, 0xFFE59A3A, 0xFFE86B8C, 0xFF9B7BE8)
        drafts.forEachIndexed { index, draft ->
            val tag = if (draft.type.isNotBlank()) {
                tags.firstOrNull { it.name == draft.type } ?: TodoTag(
                    id = TodoStore.newId(),
                    name = draft.type,
                    colorArgb = colors[index % colors.size],
                ).also {
                    tags += it
                    TodoStore.upsertTag(context, it)
                }
            } else {
                null
            }
            val now = System.currentTimeMillis()
            val item = TodoItem(
                id = TodoStore.newId(),
                title = draft.title,
                notes = draft.notes,
                imagePaths = listOfNotNull(imagePath),
                audioPaths = listOfNotNull(audioPath),
                tagIds = listOfNotNull(tag?.id),
                priority = TodoPriority.IMPORTANT_NOT_URGENT,
                remindAtEpochMs = draft.remindAtEpochMs,
                completed = draft.completed,
                pinned = draft.pinned,
                completedAtEpochMs = if (draft.completed) now else null,
                createdAtEpochMs = now,
            )
            TodoStore.upsert(context, item)
            if (draft.completed) {
                TodoReminderScheduler.cancel(context, item.id)
            } else if (draft.remindAtEpochMs != null) {
                TodoReminderScheduler.schedule(context, item)
            }
        }
    }

    private fun splitValues(raw: String): List<String> =
        raw.split(',', '，', '、', '\n').map { it.trim() }.filter { it.isNotBlank() }

    private fun isCompletedStatus(status: String): Boolean =
        listOf("已完成", "已取件", "已取餐", "已参加", "已取消", "已过号", "已叫号").any { // i18n-ignore
            status.contains(it)
        }

    private fun extractJsonArray(raw: String): JSONArray {
        val text = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        if (start >= 0 && end > start) {
            runCatching { JSONArray(text.substring(start, end + 1)) }.getOrNull()?.let { return it }
        }
        return runCatching { JSONArray(text) }.getOrDefault(JSONArray())
    }

    private fun parseIsoTime(raw: String): Long? {
        val value = raw.trim().trim('"').let {
            if (it.length >= 10 && it[4] == '-' && it.getOrNull(5) == '-' && ' ' in it) {
                it.replaceFirst(' ', 'T')
            } else {
                it
            }
        }
        if (value.isBlank() || value == "null") return null
        return runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrNull()
    }

    private fun parseLineTime(line: String): Long? {
        val dateMatch = dateRegex.find(line)
        val clockMatch = clockRegex.find(line) ?: return null
        val date = if (dateMatch != null) {
            runCatching {
                LocalDate.of(ZonedDateTime.now().year, dateMatch.groupValues[1].toInt(), dateMatch.groupValues[2].toInt())
            }.getOrNull() ?: LocalDate.now()
        } else {
            when (clockMatch.groupValues[1]) {
                "明天" -> LocalDate.now().plusDays(1) // i18n-ignore
                "后天" -> LocalDate.now().plusDays(2) // i18n-ignore
                else -> LocalDate.now()
            }
        }
        var hour = clockMatch.groupValues[3].toIntOrNull() ?: return null
        val minute = clockMatch.groupValues[4].toIntOrNull() ?: return null
        if (clockMatch.groupValues[2] == "下午" || clockMatch.groupValues[2] == "晚上") { // i18n-ignore
            if (hour < 12) hour += 12
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return date.atTime(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
