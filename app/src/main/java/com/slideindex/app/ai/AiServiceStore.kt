package com.slideindex.app.ai

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.io.File

/** AI 服务的连接、场景、识别设置与 OCR 规则存储。 */
object AiServiceStore {
    const val PREFS_NAME = "ai_service_prefs"

    private const val KEY_SEEDED = "seeded"
    private const val KEY_BUILTIN_SEEDED = "builtin_connections_seeded_v2"
    private const val KEY_CONNECTIONS = "connections"
    private const val KEY_SCENES = "scenes"
    private const val KEY_RECOGNITION = "recognition"
    private const val KEY_OCR_RULES = "ocr_rules"
    private const val KEY_TEST_AUDIO = "recognition_test_audio_path"
    private const val KEY_ETA_PROVIDER_MIGRATED = "eta_provider_migrated_v1"
    private const val KEY_CLOUD_TRANSLATE_PROMPT_ENABLED = "cloud_translate_prompt_enabled"
    private const val KEY_CLOUD_TRANSLATE_PROMPT = "cloud_translate_prompt"
    private const val KEY_CLOUD_OCR_PROMPT = "cloud_ocr_prompt"
    private const val KEY_LEGACY_CLOUD_AI_MIGRATED = "legacy_cloud_ai_migrated_v1"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun builtinConnections(): List<AiConnection> = listOf(
        AiConnection(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiKey = "",
            protocol = AiProtocol.OPENAI_CHAT.wireId,
            isBuiltIn = true,
        ),
        AiConnection(
            id = "anthropic",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com/v1",
            apiKey = "",
            protocol = AiProtocol.ANTHROPIC_MESSAGES.wireId,
            isBuiltIn = true,
        ),
        AiConnection(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "",
            protocol = AiProtocol.GEMINI_GENERATE_CONTENT.wireId,
            isBuiltIn = true,
        ),
        AiConnection("zhipu", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", "", isBuiltIn = true), // i18n-ignore
        AiConnection("siliconflow", "硅基流动", "https://api.siliconflow.cn/v1", "", isBuiltIn = true), // i18n-ignore
        AiConnection("qianfan", "百度千帆", "https://qianfan.baidubce.com/v2", "", isBuiltIn = true), // i18n-ignore
        AiConnection("deepseek", "DeepSeek", "https://api.deepseek.com", "", isBuiltIn = true),
        AiConnection("dashscope", "阿里云百炼", "https://dashscope.aliyuncs.com/compatible-mode/v1", "", isBuiltIn = true), // i18n-ignore
        AiConnection("volcengine", "火山方舟", "https://ark.cn-beijing.volces.com/api/v3", "", isBuiltIn = true), // i18n-ignore
        AiConnection("moonshot", "Moonshot", "https://api.moonshot.cn/v1", "", isBuiltIn = true),
        AiConnection("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "", isBuiltIn = true),
        AiConnection("xai", "xAI", "https://api.x.ai/v1", "", isBuiltIn = true),
        AiConnection("mistral", "Mistral", "https://api.mistral.ai/v1", "", isBuiltIn = true),
        AiConnection("groq", "Groq", "https://api.groq.com/openai/v1", "", isBuiltIn = true),
    )

    private fun defaultScenes(): List<AiScene> = listOf(
        AiScene(
            id = "credentials",
            name = "凭证码", // i18n-ignore
            version = 1,
            builtin = true,
            icon = "l:credit-card",
            promptFragment = "只提取以下三类凭证：\n1. 取件码 —— 快递驿站 / 快递柜的取件凭证（例：8-2-104、16-7957）\n2. 取餐码 —— 餐饮门店 / 外卖的取餐凭证（例：#760、A23）\n3. 排队号 —— 门店排队 / 叫号的号码（例：A023、B12）\n\ntitle 写凭证号本身，去掉「取件码：」这类前缀，必须是内容中明确存在的字符。\ntype 只能是「取件码」「取餐码」「排队号」之一。\nstatus 按类型：\n  取件码 → 待取件 / 已取件\n  取餐码 → 备餐中 / 待取餐 / 已取餐\n  排队号 → 等待中 / 已叫号 / 已过号\nbrand 写商家 / 品牌名，只到「品牌 + 业态」这一层，目标 ≤ 6 字；\nplace 写地点，只保留从「街道」这一级开始的片段，目标 ≤ 14 字；\n两项都是独立字段，找不到就填 \"\"，不得推测。\nremindAt 写「该提醒用户去处理的时刻」，内容含截止时间时设在截止之前；\n无法确定就填 null。", // i18n-ignore
            types = listOf(
                AiSceneType("取件码"), // i18n-ignore
                AiSceneType("取餐码"), // i18n-ignore
                AiSceneType("排队号"), // i18n-ignore
            ),
            timeRule = AiTimeRule.DIRECT,
            itemMode = AiItemMode.SINGLE,
            leadMinutes = 10,
            pinned = true,
            enabled = true,
            examples = listOf(
                AiSceneExample(
                    input = "【菜鸟驿站】您的包裹已到站，取件码 5-2-3012，请于今日 20:00 前前往生活超市取件。", // i18n-ignore
                    output = "[{\"title\":\"5-2-3012\",\"type\":\"取件码\",\"brand\":\"菜鸟驿站\",\"place\":\"生活超市\",\"status\":\"待取件\",\"remindAt\":\"2026-10-24T19:00:00\"}]", // i18n-ignore
                ),
            ),
            updatedAt = 1798041244036L,
        ),
        AiScene(
            id = "meeting",
            name = "会议提醒", // i18n-ignore
            version = 1,
            builtin = true,
            icon = "l:calendar",
            promptFragment = "只提取需要用户亲自参加的会议 / 日程。\n\ntitle 写会议主题，不要包含「明天下午两点」这类时间词。\ntype 只能是「会议」。\ninfo 写地点、参会要求等补充信息，保持一行。\nstatus 只能是「待参加」「已参加」「已取消」之一。\neventAt 写会议开始时间，ISO 8601 格式；相对时间按当前时间换算；\n无法确定就填 null。\n忽略没有明确时间或不需要参加的普通聊天、广告与系统状态。", // i18n-ignore
            types = listOf(AiSceneType("会议")), // i18n-ignore
            timeRule = AiTimeRule.LEAD,
            itemMode = AiItemMode.SINGLE,
            leadMinutes = 10,
            pinned = false,
            enabled = true,
            examples = listOf(
                AiSceneExample(
                    input = "明天下午两点在三楼会议室召开项目周会，讨论Q3规划，请大家准时参加。", // i18n-ignore
                    output = "[{\"title\":\"项目周会\",\"type\":\"会议\",\"info\":\"三楼会议室 · 讨论Q3规划\",\"status\":\"待参加\",\"eventAt\":\"2026-10-25T14:00:00\",\"remindAt\":\"2026-10-25T13:50:00\"}]", // i18n-ignore
                ),
            ),
            updatedAt = 1798041297183L,
        ),
        AiScene(
            id = "memo",
            name = "备忘清单", // i18n-ignore
            version = 2,
            builtin = true,
            icon = "l:check-circle",
            promptFragment = "只提取需要用户去执行的生活 / 工作任务。\n\ntitle 写任务动作本身，简短明确。\ntype 只能是「备忘」。\ninfo 写补充说明，保持一行；无补充说明时填 \"\"。\nstatus 只能是「待办」「已完成」之一。\neventAt 写任务明确提到的时间，ISO 8601 格式；相对时间按当前时间换算；没有明确时间就填 null。\nremindAt 与 eventAt 保持一致；无法确定时间就填 null。\n忽略广告、营销、纯信息类内容。", // i18n-ignore
            types = listOf(AiSceneType("备忘")), // i18n-ignore
            timeRule = AiTimeRule.DIRECT,
            itemMode = AiItemMode.SINGLE,
            leadMinutes = 10,
            pinned = true,
            enabled = true,
            examples = listOf(
                AiSceneExample(
                    input = "明天早上八点买早餐，另外下班记得去超市买牛奶。", // i18n-ignore
                    output = "[{\"title\":\"买早餐\",\"type\":\"备忘\",\"info\":\"\",\"status\":\"待办\",\"eventAt\":\"2026-10-25T08:00:00\",\"remindAt\":\"2026-10-25T08:00:00\"},{\"title\":\"下班去超市买牛奶\",\"type\":\"备忘\",\"info\":\"\",\"status\":\"待办\",\"eventAt\":null,\"remindAt\":null}]", // i18n-ignore
                ),
            ),
            updatedAt = 1798041314344L,
        ),
    )

    private fun defaultOcrRules(): AiOcrRules = AiOcrRules(
        takeout = AiOcrRuleSet(
            brands = "瑞幸,luckin,星巴克,蜜雪冰城,喜茶", // i18n-ignore
            keywords = "取餐,餐号,码,展示,自取,提货", // i18n-ignore
            regexes = "#\\d{2,5}\n[A-Z]?\\d{2,5}\n[A-Z][A-Z]?\\d{3,5}",
        ),
        express = AiOcrRuleSet(
            brands = "菜鸟,驿站,丰巢,快递,速递", // i18n-ignore
            keywords = "取件,取件码,取餐,验证码,包裹,快递", // i18n-ignore
            regexes = "\\d-\\d-\\d{3,5}\n第\\d{1,5}号\n[A-Z]?\\d{3,5}", // i18n-ignore
        ),
    )

    @Synchronized
    fun loadConnections(context: Context): List<AiConnection> {
        val prefs = prefs(context)
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            val defaults = builtinConnections()
            saveConnections(context, defaults)
            prefs.edit()
                .putBoolean(KEY_SEEDED, true)
                .putBoolean(KEY_BUILTIN_SEEDED, true)
                .apply()
            return defaults
        }
        var connections = readConnections(prefs)
        if (!prefs.getBoolean(KEY_BUILTIN_SEEDED, false)) {
            val byId = connections.associateBy { it.id }
            val merged = connections.toMutableList()
            builtinConnections().forEach { builtin ->
                val existing = byId[builtin.id]
                if (existing == null) {
                    merged.add(builtin)
                } else if (!existing.isBuiltIn) {
                    val index = merged.indexOfFirst { it.id == existing.id }
                    if (index >= 0) merged[index] = existing.copy(isBuiltIn = true)
                }
            }
            connections = merged
            saveConnections(context, connections)
            prefs.edit().putBoolean(KEY_BUILTIN_SEEDED, true).apply()
        }
        return connections
    }

    private fun readConnections(prefs: SharedPreferences): List<AiConnection> {
        val raw = prefs.getString(KEY_CONNECTIONS, null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        AiConnection(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            baseUrl = obj.optString("baseUrl"),
                            apiKey = obj.optString("apiKey"),
                            selectedModels = obj.optJSONArray("selectedModels").toStringList(),
                            extraModels = obj.optJSONArray("extraModels").toStringList(),
                            protocol = AiProtocol.fromWire(obj.optString("protocol")).wireId,
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                            models = obj.optJSONArray("models").toModelEntries(),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveConnections(context: Context, connections: List<AiConnection>) {
        val array = JSONArray()
        connections.forEach { c ->
            val modelsArray = JSONArray()
            c.modelEntries.forEach { model ->
                modelsArray.put(
                    JSONObject()
                        .put("modelId", model.modelId)
                        .put("displayName", model.displayName)
                        .put("isEnabled", model.isEnabled)
                        .put("isManual", model.isManual),
                )
            }
            array.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("baseUrl", c.baseUrl)
                    .put("apiKey", c.apiKey)
                    .put("selectedModels", JSONArray(c.selectedModels))
                    .put("extraModels", JSONArray(c.extraModels))
                    .put("protocol", c.effectiveProtocol.wireId)
                    .put("isBuiltIn", c.isBuiltIn)
                    .put("models", modelsArray),
            )
        }
        prefs(context).edit().putString(KEY_CONNECTIONS, array.toString()).commit()
    }

    @Synchronized
    fun connectionById(context: Context, id: String?): AiConnection? =
        id?.let { loadConnections(context).firstOrNull { c -> c.id == it } }

    @Synchronized
    fun upsertConnection(context: Context, connection: AiConnection) {
        val list = loadConnections(context).toMutableList()
        val idx = list.indexOfFirst { it.id == connection.id }
        if (idx >= 0) list[idx] = connection else list.add(connection)
        saveConnections(context, list)
    }

    @Synchronized
    fun deleteConnection(context: Context, id: String) {
        saveConnections(context, loadConnections(context).filterNot { it.id == id })
        val rec = loadRecognitionSettings(context)
        if (rec.connectionId == id) {
            saveRecognitionSettings(context, rec.copy(enabled = false, connectionId = null, model = ""))
        }
    }

    fun newId(): String = UUID.randomUUID().toString()

    @Synchronized
    fun loadScenes(context: Context): List<AiScene> {
        val raw = prefs(context).getString(KEY_SCENES, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultScenes()
            saveScenes(context, defaults)
            return defaults
        }
        return runCatching {
            val canonicalBuiltins = defaultScenes().associateBy { it.id }
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val parsed = sceneFromJson(array.getJSONObject(i))
                    val builtin = canonicalBuiltins[parsed.id]
                    add(
                        if (builtin != null) {
                            // 内置场景的基础信息与图标固定，迁移旧数据时强制使用内置定义；
                            // 运行参数、示例等其它设置继续沿用用户保存的值。
                            val migratedTimeRule = if (
                                builtin.id == "memo" &&
                                parsed.version < builtin.version &&
                                parsed.timeRule == AiTimeRule.NONE
                            ) {
                                builtin.timeRule
                            } else {
                                parsed.timeRule
                            }
                            parsed.copy(
                                version = builtin.version,
                                builtin = true,
                                name = builtin.name,
                                icon = builtin.icon,
                                promptFragment = builtin.promptFragment,
                                types = builtin.types,
                                timeRule = migratedTimeRule,
                            )
                        } else {
                            parsed
                        },
                    )
                }
            }
        }.getOrDefault(defaultScenes())
    }

    @Synchronized
    fun saveScenes(context: Context, scenes: List<AiScene>) {
        val array = JSONArray()
        scenes.forEach { array.put(sceneToJson(it)) }
        prefs(context).edit().putString(KEY_SCENES, array.toString()).commit()
    }

    fun sceneToJson(s: AiScene): JSONObject {
        val typesArray = JSONArray()
        s.types.forEach { type ->
            typesArray.put(
                JSONObject()
                    .put("id", type.id)
                    .put("defaultStatus", type.defaultStatus)
                    .put("statuses", JSONArray(type.statuses)),
            )
        }
        val examplesArray = JSONArray()
        s.examples.forEach { example ->
            examplesArray.put(
                JSONObject()
                    .put("input", example.input)
                    .put("output", example.output),
            )
        }
        return JSONObject()
            .put("id", s.id)
            .put("name", s.name)
            .put("version", s.version)
            .put("builtin", s.builtin)
            .put("icon", s.icon ?: "")
            .put("promptFragment", s.promptFragment)
            .put("itemMode", s.itemMode.name)
            .put("timeRule", s.timeRule.name)
            .put("leadMinutes", s.leadMinutes)
            .put("pinned", s.pinned)
            .put("types", typesArray)
            .put("examples", examplesArray)
            .put("updatedAt", s.updatedAt)
            .put("enabled", s.enabled)
    }

    fun sceneFromJson(obj: JSONObject): AiScene {
        val legacyTypes = obj.optString("typeNames")
            .split('、', ',', '，')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .map { AiSceneType(id = it) }
        val types = obj.optJSONArray("types")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("id").ifBlank { continue }
                    val statuses = item.optJSONArray("statuses")?.let { values ->
                        buildList { for (j in 0 until values.length()) add(values.optString(j)) }
                    }.orEmpty()
                    add(
                        AiSceneType(
                            id = id,
                            defaultStatus = item.optString("defaultStatus"),
                            statuses = statuses,
                        ),
                    )
                }
            }
        } ?: legacyTypes
        val examples = obj.optJSONArray("examples")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(AiSceneExample(item.optString("input"), item.optString("output")))
                }
            }
        } ?: listOf(
            AiSceneExample(
                input = obj.optString("exampleInput"),
                output = obj.optString("exampleOutput"),
            ),
        )
        val prompt = obj.optString("promptFragment").ifBlank { obj.optString("extractionPrompt") }
        val builtin = if (obj.has("builtin")) obj.optBoolean("builtin") else obj.optBoolean("builtIn", false)
        val icon = obj.optString("icon").ifBlank { obj.optString("iconKey") }.takeIf { it.isNotBlank() }
        val leadMinutes = if (obj.has("leadMinutes")) obj.optInt("leadMinutes") else obj.optInt("advanceMinutes", 10)
        val pinned = if (obj.has("pinned")) obj.optBoolean("pinned") else obj.optBoolean("pinTodo", false)
        return AiScene(
            id = obj.optString("id"),
            name = obj.optString("name"),
            version = obj.optInt("version", 1),
            builtin = builtin,
            icon = icon,
            promptFragment = prompt,
            itemMode = when (obj.optString("itemMode", AiItemMode.MULTI.name)) {
                "SPLIT", "SINGLE" -> AiItemMode.SINGLE
                "MERGE", "MULTI" -> AiItemMode.MULTI
                else -> AiItemMode.MULTI
            },
            timeRule = when (obj.optString("timeRule", AiTimeRule.DIRECT.name)) {
                "RELATIVE", "LEAD" -> AiTimeRule.LEAD
                "NONE" -> AiTimeRule.NONE
                "DIRECT" -> AiTimeRule.DIRECT
                else -> AiTimeRule.DIRECT
            },
            leadMinutes = leadMinutes.coerceAtLeast(0),
            pinned = pinned,
            types = types,
            examples = examples,
            updatedAt = obj.optLong("updatedAt", 0L),
            enabled = obj.optBoolean("enabled", true),
        )
    }

    @Synchronized
    fun upsertScene(context: Context, scene: AiScene) {
        val list = loadScenes(context).toMutableList()
        val idx = list.indexOfFirst { it.id == scene.id }
        if (idx >= 0) list[idx] = scene else list.add(scene)
        saveScenes(context, list)
    }

    @Synchronized
    fun deleteScene(context: Context, id: String) {
        saveScenes(context, loadScenes(context).filterNot { it.id == id })
    }

    fun loadRecognitionTestAudioPath(context: Context): String? {
        val path = prefs(context).getString(KEY_TEST_AUDIO, null)
        if (path.isNullOrBlank()) return null
        return path.takeIf { File(it).exists() }
    }

    fun saveRecognitionTestAudioPath(context: Context, path: String?) {
        prefs(context).edit().apply {
            if (path.isNullOrBlank()) remove(KEY_TEST_AUDIO) else putString(KEY_TEST_AUDIO, path)
            apply()
        }
    }

    @Synchronized
    fun loadRecognitionSettings(context: Context): AiRecognitionSettings {
        val raw = prefs(context).getString(KEY_RECOGNITION, null) ?: return AiRecognitionSettings()
        return runCatching {
            val obj = JSONObject(raw)
            AiRecognitionSettings(
                enabled = obj.optBoolean("enabled", false),
                connectionId = obj.optString("connectionId").ifBlank { null },
                model = obj.optString("model"),
            )
        }.getOrDefault(AiRecognitionSettings())
    }

    @Synchronized
    fun saveRecognitionSettings(context: Context, settings: AiRecognitionSettings) {
        val obj = JSONObject()
            .put("enabled", settings.enabled)
            .put("connectionId", settings.connectionId ?: "")
            .put("model", settings.model)
        prefs(context).edit().putString(KEY_RECOGNITION, obj.toString()).commit()
    }

    @Synchronized
    fun loadOcrRules(context: Context): AiOcrRules {
        val raw = prefs(context).getString(KEY_OCR_RULES, null) ?: return defaultOcrRules()
        return runCatching {
            val obj = JSONObject(raw)
            AiOcrRules(
                takeout = obj.optJSONObject("takeout").toRuleSet(),
                express = obj.optJSONObject("express").toRuleSet(),
            )
        }.getOrDefault(defaultOcrRules())
    }

    @Synchronized
    fun saveOcrRules(context: Context, rules: AiOcrRules) {
        val obj = JSONObject()
            .put("takeout", rules.takeout.toJson())
            .put("express", rules.express.toJson())
        prefs(context).edit().putString(KEY_OCR_RULES, obj.toString()).commit()
    }

    fun defaultOcrRulesFor(context: Context): AiOcrRules = defaultOcrRules()

    fun isEtaProviderMigrated(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ETA_PROVIDER_MIGRATED, false)

    fun markEtaProviderMigrated(context: Context) {
        prefs(context).edit().putBoolean(KEY_ETA_PROVIDER_MIGRATED, true).commit()
    }

    fun isCloudTranslatePromptEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CLOUD_TRANSLATE_PROMPT_ENABLED, false)

    fun saveCloudTranslatePromptEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLOUD_TRANSLATE_PROMPT_ENABLED, enabled).apply()
    }

    fun loadCloudTranslatePromptDraft(context: Context): String =
        prefs(context).getString(KEY_CLOUD_TRANSLATE_PROMPT, null).orEmpty()

    fun saveCloudTranslatePromptDraft(context: Context, draft: String) {
        prefs(context).edit().apply {
            val trimmed = draft.trim()
            if (trimmed.isBlank()) remove(KEY_CLOUD_TRANSLATE_PROMPT) else putString(KEY_CLOUD_TRANSLATE_PROMPT, trimmed)
            apply()
        }
    }

    /** 云端 OCR 的模块级提示词；返回空字符串表示使用 core/ocr 的默认提示词。 */
    fun loadCloudOcrPrompt(context: Context): String =
        prefs(context).getString(KEY_CLOUD_OCR_PROMPT, null).orEmpty()

    fun saveCloudOcrPrompt(context: Context, prompt: String) {
        prefs(context).edit().apply {
            val trimmed = prompt.trim()
            if (trimmed.isBlank()) remove(KEY_CLOUD_OCR_PROMPT) else putString(KEY_CLOUD_OCR_PROMPT, trimmed)
            apply()
        }
    }

    fun isLegacyCloudAiMigrated(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LEGACY_CLOUD_AI_MIGRATED, false)

    fun markLegacyCloudAiMigrated(context: Context) {
        prefs(context).edit().putBoolean(KEY_LEGACY_CLOUD_AI_MIGRATED, true).commit()
    }

    private fun JSONObject?.toRuleSet(): AiOcrRuleSet {
        if (this == null) return AiOcrRuleSet()
        return AiOcrRuleSet(
            brands = optString("brands"),
            keywords = optString("keywords"),
            regexes = optString("regexes"),
        )
    }

    private fun AiOcrRuleSet.toJson(): JSONObject = JSONObject()
        .put("brands", brands)
        .put("keywords", keywords)
        .put("regexes", regexes)

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i)
                if (value.isNotBlank()) add(value)
            }
        }
    }

    private fun JSONArray?.toModelEntries(): List<AiModelEntry> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val obj = optJSONObject(i) ?: continue
                val modelId = obj.optString("modelId").trim()
                if (modelId.isBlank()) continue
                add(
                    AiModelEntry(
                        modelId = modelId,
                        displayName = obj.optString("displayName").ifBlank { modelId },
                        isEnabled = obj.optBoolean("isEnabled", true),
                        isManual = obj.optBoolean("isManual", false),
                    ),
                )
            }
        }
    }
}
