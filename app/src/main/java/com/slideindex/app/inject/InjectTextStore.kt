package com.slideindex.app.inject

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 「注入文本」库：分组 + 条目，存成一份 SharedPreferences 里的 JSON。
 *
 * 与「组合动作库」（[com.slideindex.app.ui.composite.CompositeActionPresetStore]）同一套做法：
 * - 一份小 JSON，不做迁移框架；坏数据整份丢弃（宁可空库，也不要让面板打不开）；
 * - [revision] 是数据代次，任何写操作 +1：面板里的标签 / 图标缓存都带这一代次，
 *   否则改了名字面板上还是旧字；
 * - 恢复备份走 `SharedPreferencesBackupCodec` 整份写 prefs，不经过本类的写方法，
 *   所以导入后必须调 [refreshAfterImport] 补一次代次自增。
 */
object InjectTextStore {

    const val PREFS_NAME = "inject_text_library"

    private const val KEY_GROUPS = "groups"
    private const val KEY_PANEL = "panel"
    private const val KEY_ENTRIES = "entries"

    /** 首次打开时给一个默认分组，否则空面板连"加到哪一组"都没有。 */
    private const val DEFAULT_GROUP_NAME = "默认分组"

    @Volatile
    var revision: Int = 0
        private set

    fun newId(): String = UUID.randomUUID().toString()

    fun loadGroups(context: Context): List<InjectTextGroup> {
        val raw = prefs(context).getString(KEY_GROUPS, null)
        val parsed = raw?.let { runCatching { parseGroups(it) }.getOrNull() }.orEmpty()
        if (parsed.isNotEmpty()) return parsed
        // 空库：先落一个默认分组（写盘一次，之后 id 稳定）。
        val seeded = listOf(InjectTextGroup(id = newId(), name = DEFAULT_GROUP_NAME))
        saveGroups(context, seeded)
        return seeded
    }

    fun loadEntries(context: Context): List<InjectTextEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching { parseEntries(raw) }.getOrDefault(emptyList())
    }

    fun upsertGroup(context: Context, group: InjectTextGroup) {
        val groups = loadGroups(context)
        val next = if (groups.any { it.id == group.id }) {
            groups.map { if (it.id == group.id) group else it }
        } else {
            groups + group
        }
        saveGroups(context, next)
    }

    /** 删分组：组里的条目一起删（面板按组渲染，留孤条目没有入口能看到）。 */
    fun deleteGroup(context: Context, groupId: String) {
        val groups = loadGroups(context).filterNot { it.id == groupId }
        saveGroups(context, groups)
        saveEntries(context, loadEntries(context).filterNot { it.groupId == groupId })
    }

    fun upsertEntry(context: Context, entry: InjectTextEntry) {
        val entries = loadEntries(context)
        val next = if (entries.any { it.id == entry.id }) {
            entries.map { if (it.id == entry.id) entry else it }
        } else {
            entries + entry
        }
        saveEntries(context, next)
    }

    fun deleteEntry(context: Context, entryId: String) {
        saveEntries(context, loadEntries(context).filterNot { it.id == entryId })
    }

    fun loadPanelSettings(context: Context): InjectTextPanelSettings {
        val raw = prefs(context).getString(KEY_PANEL, null) ?: return InjectTextPanelSettings()
        return runCatching {
            val obj = JSONObject(raw)
            InjectTextPanelSettings(
                widthPercent = obj.optDouble("width", 0.94).toFloat()
                    .coerceIn(
                        InjectTextPanelLimits.MIN_WIDTH_PERCENT,
                        InjectTextPanelLimits.MAX_WIDTH_PERCENT,
                    ),
                tintArgb = obj.optLong("tint", 0xFF202124),
                opacity = obj.optDouble("opacity", 1.0).toFloat()
                    .coerceIn(
                        InjectTextPanelLimits.MIN_OPACITY,
                        InjectTextPanelLimits.MAX_OPACITY,
                    ),
                blurRadiusDp = obj.optDouble("blur", 0.0).toFloat()
                    .coerceIn(
                        InjectTextPanelLimits.MIN_BLUR_DP,
                        InjectTextPanelLimits.MAX_BLUR_DP,
                    ),
                gridColumns = obj.optInt("columns", 3).coerceIn(
                    InjectTextPanelLimits.MIN_GRID_COLUMNS,
                    InjectTextPanelLimits.MAX_GRID_COLUMNS,
                ),
                bottomMarginPercent = obj.optDouble("bottomMarginPercent", 0.0).toFloat()
                    .coerceIn(
                        InjectTextPanelLimits.MIN_BOTTOM_MARGIN_PERCENT,
                        InjectTextPanelLimits.MAX_BOTTOM_MARGIN_PERCENT,
                    ),
                entryHeightDp = obj.optDouble("entryHeight", 84.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ENTRY_HEIGHT_DP,
                    InjectTextPanelLimits.MAX_ENTRY_HEIGHT_DP,
                ),
                fallbackToClipboard = obj.optBoolean("fallbackCopy", true),
                keepOpenAfterInject = obj.optBoolean("keepOpen", false),
                injectTimeoutSeconds = obj.optInt("injectTimeout", 3).coerceIn(
                    InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS,
                    InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS,
                ),
            )
        }.getOrDefault(InjectTextPanelSettings())
    }

    fun savePanelSettings(context: Context, settings: InjectTextPanelSettings) {
        val obj = JSONObject()
            .put("width", settings.widthPercent.toDouble())
            .put("tint", settings.tintArgb)
            .put("opacity", settings.opacity.toDouble())
            .put("blur", settings.blurRadiusDp.toDouble())
            .put("columns", settings.gridColumns)
            .put("bottomMarginPercent", settings.bottomMarginPercent.toDouble())
            .put("entryHeight", settings.entryHeightDp.toDouble())
            .put("fallbackCopy", settings.fallbackToClipboard)
            .put("keepOpen", settings.keepOpenAfterInject)
            .put("injectTimeout", settings.injectTimeoutSeconds)
        prefs(context).edit().putString(KEY_PANEL, obj.toString()).apply()
        revision++
    }

    fun entriesOf(context: Context, groupId: String): List<InjectTextEntry> =
        loadEntries(context).filter { it.groupId == groupId }

    fun entryById(context: Context, entryId: String): InjectTextEntry? =
        loadEntries(context).firstOrNull { it.id == entryId }

    /** 备份恢复后调用：恢复走 codec 整份写 prefs，不经过本类写方法。 */
    fun refreshAfterImport() {
        revision++
    }

    private fun saveGroups(context: Context, groups: List<InjectTextGroup>) {
        val array = JSONArray()
        groups.forEach { group ->
            array.put(JSONObject().put("id", group.id).put("name", group.name))
        }
        prefs(context).edit().putString(KEY_GROUPS, array.toString()).apply()
        revision++
    }

    private fun saveEntries(context: Context, entries: List<InjectTextEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("groupId", entry.groupId)
                    .put("name", entry.name)
                    .put("type", entry.type.storageKey)
                    .put("content", entry.content)
                    .put("timeout", entry.timeoutSeconds),
            )
        }
        prefs(context).edit().putString(KEY_ENTRIES, array.toString()).apply()
        revision++
    }

    private fun parseGroups(raw: String): List<InjectTextGroup> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                add(InjectTextGroup(id = id, name = obj.optString("name")))
            }
        }
    }

    private fun parseEntries(raw: String): List<InjectTextEntry> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val groupId = obj.optString("groupId").takeIf { it.isNotBlank() } ?: continue
                add(
                    InjectTextEntry(
                        id = id,
                        groupId = groupId,
                        name = obj.optString("name"),
                        type = InjectTextEntryType.fromStorageKey(obj.optString("type")),
                        content = obj.optString("content"),
                        timeoutSeconds = obj.optInt(
                            "timeout",
                            InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                        ).coerceIn(
                            InjectTextLimits.MIN_TIMEOUT_SECONDS,
                            InjectTextLimits.MAX_TIMEOUT_SECONDS,
                        ),
                    ),
                )
            }
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
