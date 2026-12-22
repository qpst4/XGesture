package com.slideindex.app.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** AI 服务的连接、场景、识别设置与 OCR 规则存储。 */
object AiServiceStore {
    const val PREFS_NAME = "ai_service_prefs"

    private const val KEY_SEEDED = "seeded"
    private const val KEY_CONNECTIONS = "connections"
    private const val KEY_SCENES = "scenes"
    private const val KEY_RECOGNITION = "recognition"
    private const val KEY_OCR_RULES = "ocr_rules"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun defaultConnections(): List<AiConnection> = listOf(
        AiConnection("zhipu", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", ""), // i18n-ignore
        AiConnection("siliconflow", "硅基流动", "https://api.siliconflow.cn/v1", ""), // i18n-ignore
        AiConnection("qianfan", "百度千帆", "https://qianfan.baidubce.com/v2", ""), // i18n-ignore
        AiConnection("deepseek", "deepseek", "https://api.deepseek.com/v1", ""),
    )

    private fun defaultScenes(): List<AiScene> = listOf(
        AiScene(
            id = "credentials",
            name = "凭证码", // i18n-ignore
            extractionPrompt = "只提取以下三类凭证：\n1. 取件码 —— 快递驿站 / 快递柜的取件凭证（例：8-2-104、16-7957）\n2. 取餐码 —— 餐饮门店 / 外卖的取餐凭证（例：#760、A23）\n3. 排队号 —— 门店排队 / 叫号的号码（例：A023、B12）\n\ntitle 写凭证号本身，去掉「取件码：」这类前缀，必须是内容中明确存在的字符。", // i18n-ignore
            typeNames = "取件码、取餐码、排队号", // i18n-ignore
            timeRule = AiTimeRule.DIRECT,
            pinTodo = true,
            enabled = true,
            builtIn = true,
            exampleInput = "【菜鸟驿站】您的包裹已到站，取件码 5-2-3012，请于今日 20:00 前前往生活超市取件。", // i18n-ignore
            exampleOutput = "[{\"title\":\"5-2-3012\",\"type\":\"取件码\",\"brand\":\"菜鸟驿站\",\"place\":\"生活超市\",\"status\":\"待取件\",\"remindAt\":\"2026-10-24T19:00:00\"}]", // i18n-ignore
        ),
        AiScene(
            id = "meeting",
            name = "会议提醒", // i18n-ignore
            extractionPrompt = "提取会议或日程的主题、开始时间、结束时间、地点、参与人和备注，输出 JSON 数组。不能确定时间时不要编造。", // i18n-ignore
            typeNames = "会议提醒", // i18n-ignore
            timeRule = AiTimeRule.DIRECT,
            pinTodo = false,
            enabled = true,
            builtIn = true,
            exampleInput = "明天 14:30 在 3 号会议室开产品评审会，请产品、设计和研发同学参加。", // i18n-ignore
            exampleOutput = "[{\"title\":\"产品评审会\",\"type\":\"会议提醒\",\"remindAt\":\"2026-10-25T14:30:00\",\"place\":\"3 号会议室\",\"participants\":\"产品、设计、研发\"}]", // i18n-ignore
        ),
        AiScene(
            id = "memo",
            name = "备忘清单", // i18n-ignore
            extractionPrompt = "提取内容中的待办事项、购物清单或笔记条目，逐条输出 JSON 数组；保留原文里明确存在的时间、数量和地点。", // i18n-ignore
            typeNames = "备忘清单", // i18n-ignore
            timeRule = AiTimeRule.NONE,
            itemMode = AiItemMode.SPLIT,
            pinTodo = true,
            enabled = true,
            builtIn = true,
            exampleInput = "周末要买牛奶两盒、鸡蛋一打，记得给物业打电话。", // i18n-ignore
            exampleOutput = "[{\"title\":\"牛奶两盒\",\"type\":\"备忘清单\"},{\"title\":\"鸡蛋一打\",\"type\":\"备忘清单\"},{\"title\":\"给物业打电话\",\"type\":\"备忘清单\"}]", // i18n-ignore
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
            val defaults = defaultConnections()
            saveConnections(context, defaults)
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
            return defaults
        }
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
            array.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("baseUrl", c.baseUrl)
                    .put("apiKey", c.apiKey)
                    .put("selectedModels", JSONArray(c.selectedModels))
                    .put("extraModels", JSONArray(c.extraModels)),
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
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        AiScene(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            extractionPrompt = obj.optString("extractionPrompt"),
                            typeNames = obj.optString("typeNames"),
                            timeRule = runCatching {
                                AiTimeRule.valueOf(obj.optString("timeRule", "DIRECT"))
                            }.getOrDefault(AiTimeRule.DIRECT),
                            itemMode = runCatching {
                                AiItemMode.valueOf(obj.optString("itemMode", "SPLIT"))
                            }.getOrDefault(AiItemMode.SPLIT),
                            pinTodo = obj.optBoolean("pinTodo", false),
                            enabled = obj.optBoolean("enabled", true),
                            builtIn = obj.optBoolean("builtIn", false),
                            exampleInput = obj.optString("exampleInput"),
                            exampleOutput = obj.optString("exampleOutput"),
                        ),
                    )
                }
            }
        }.getOrDefault(defaultScenes())
    }

    @Synchronized
    fun saveScenes(context: Context, scenes: List<AiScene>) {
        val array = JSONArray()
        scenes.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("extractionPrompt", s.extractionPrompt)
                    .put("typeNames", s.typeNames)
                    .put("timeRule", s.timeRule.name)
                    .put("itemMode", s.itemMode.name)
                    .put("pinTodo", s.pinTodo)
                    .put("enabled", s.enabled)
                    .put("builtIn", s.builtIn)
                    .put("exampleInput", s.exampleInput)
                    .put("exampleOutput", s.exampleOutput),
            )
        }
        prefs(context).edit().putString(KEY_SCENES, array.toString()).commit()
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
}
