package com.slideindex.app.inject

import android.content.Context
import com.slideindex.app.R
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

    /** 上一次在面板里选中的分组：下次唤出面板直接落在这一组。 */
    private const val KEY_LAST_GROUP = "last_group"
    private const val KEY_ENTRIES = "entries"

    @Volatile
    var revision: Int = 0
        private set

    fun newId(): String = UUID.randomUUID().toString()

    fun loadGroups(context: Context): List<InjectTextGroup> {
        val raw = prefs(context).getString(KEY_GROUPS, null)
        val parsed = raw?.let { runCatching { parseGroups(it) }.getOrNull() }
            .orEmpty()
            .sortedBy { it.order }
        if (parsed.isNotEmpty()) return parsed
        // 空库：先落一个默认分组（写盘一次，之后 id 稳定）。
        // 名字走资源：它会显示在面板和设置页上，不能是硬编码中文。
        val seeded = listOf(
            InjectTextGroup(
                id = newId(),
                name = context.getString(R.string.inject_text_default_group_name),
                order = 0,
            ),
        )
        saveGroups(context, seeded)
        return seeded
    }

    fun loadEntries(context: Context): List<InjectTextEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching { parseEntries(raw) }.getOrDefault(emptyList())
            .sortedBy { it.order }
    }

    /** 长按拖动排序：按传入顺序重排分组。 */
    fun reorderGroups(context: Context, orderedIds: List<String>) {
        val byId = loadGroups(context).associateBy { it.id }
        val next = orderedIds.mapIndexedNotNull { index, id ->
            byId[id]?.copy(order = index)
        } + loadGroups(context).filter { it.id !in orderedIds }
        saveGroups(context, next)
    }

    /** 长按拖动排序：按传入顺序重排某个组内的条目。 */
    fun reorderEntries(context: Context, groupId: String, orderedIds: List<String>) {
        val byId = loadEntries(context).associateBy { it.id }
        val rest = loadEntries(context).filter { it.groupId != groupId }
        val reordered = orderedIds.mapIndexedNotNull { index, id ->
            byId[id]?.copy(order = index)
        }
        saveEntries(context, reordered + rest)
    }

    /** 只切换可见性，不动名字与顺序。 */
    fun setGroupVisible(context: Context, groupId: String, visible: Boolean) {
        saveGroups(
            context,
            loadGroups(context).map { group ->
                if (group.id == groupId) group.copy(visible = visible) else group
            },
        )
    }

    fun lastGroupId(context: Context): String? =
        prefs(context).getString(KEY_LAST_GROUP, null)?.takeIf { it.isNotBlank() }

    fun setLastGroupId(context: Context, groupId: String) {
        prefs(context).edit().putString(KEY_LAST_GROUP, groupId).apply()
    }

    fun upsertGroup(context: Context, group: InjectTextGroup) {
        val groups = loadGroups(context)
        val next = if (groups.any { it.id == group.id }) {
            groups.map { if (it.id == group.id) group else it }
        } else {
            // 新分组排到最后（顺序由长按拖动改）。
            groups + group.copy(order = (groups.maxOfOrNull { it.order } ?: -1) + 1)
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
            val sameGroup = entries.filter { it.groupId == entry.groupId }
            entries + entry.copy(
                order = (sameGroup.maxOfOrNull { it.order } ?: -1) + 1,
            )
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
            val legacyTint = obj.optLong("tint", 0xFF202124L)
            InjectTextPanelSettings(
                widthPercent = obj.optDouble("width", 0.94).toFloat()
                    .coerceIn(
                        InjectTextPanelLimits.MIN_WIDTH_PERCENT,
                        InjectTextPanelLimits.MAX_WIDTH_PERCENT,
                    ),
                tintArgb = legacyTint,
                // 旧 JSON 没有 followSystemTheme：旧版默认深色视为"没选过颜色"，继续用新版默认的跟随系统；
                // 用户改过的手选色则保留，不能因为新字段默认 true 被悄悄忽略。
                followSystemTheme = if (obj.has("followSystemTheme")) {
                    obj.optBoolean("followSystemTheme", true)
                } else {
                    legacyTint == 0xFF202124L
                },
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
                groupRows = obj.optInt("group_rows", 2).coerceIn(
                    InjectTextPanelLimits.MIN_GROUP_ROWS,
                    InjectTextPanelLimits.MAX_GROUP_ROWS,
                ),
                gridColumns = obj.optInt("columns", 3).coerceIn(
                    InjectTextPanelLimits.MIN_GRID_COLUMNS,
                    InjectTextPanelLimits.MAX_GRID_COLUMNS,
                ),
                // 旧版是「距屏幕底部」，与「距顶部」含义相反，旧值不能原样沿用；丢弃旧值，按新默认贴顶。
                topMarginPercent = obj.optDouble("topMarginPercent", 0.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_TOP_MARGIN_PERCENT,
                    InjectTextPanelLimits.MAX_TOP_MARGIN_PERCENT,
                ),
                maxHeightPercent = obj.optDouble("maxHeightPercent", 0.6).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_PANEL_HEIGHT_PERCENT,
                    InjectTextPanelLimits.MAX_PANEL_HEIGHT_PERCENT,
                ),
                entryHeightDp = obj.optDouble("entryHeight", 84.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ENTRY_HEIGHT_DP,
                    InjectTextPanelLimits.MAX_ENTRY_HEIGHT_DP,
                ),
                entryNameSizeSp = obj.optDouble("entryNameSize", 13.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ENTRY_NAME_SIZE_SP,
                    InjectTextPanelLimits.MAX_ENTRY_NAME_SIZE_SP,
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
            .put("followSystemTheme", settings.followSystemTheme)
            .put("opacity", settings.opacity.toDouble())
            .put("blur", settings.blurRadiusDp.toDouble())
            .put("group_rows", settings.groupRows)
            .put("columns", settings.gridColumns)
            .put("topMarginPercent", settings.topMarginPercent.toDouble())
            .put("maxHeightPercent", settings.maxHeightPercent.toDouble())
            .put("entryHeight", settings.entryHeightDp.toDouble())
            .put("entryNameSize", settings.entryNameSizeSp.toDouble())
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
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("order", group.order)
                    .put("visible", group.visible),
            )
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
                    .put("timeout", entry.timeoutSeconds)
                    .put("order", entry.order),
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
                add(
                    InjectTextGroup(
                        id = id,
                        name = obj.optString("name"),
                        order = obj.optInt("order", 0),
                        visible = obj.optBoolean("visible", true),
                    ),
                )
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
                        order = obj.optInt("order", 0),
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
