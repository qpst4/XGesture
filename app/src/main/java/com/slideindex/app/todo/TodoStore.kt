package com.slideindex.app.todo

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object TodoStore {
    const val PREFS_NAME = "todo_prefs"
    private const val KEY_ITEMS = "items"
    private const val KEY_TAGS = "tags"
    private const val KEY_SLOTS = "slots"
    private const val KEY_IME_TRAY_HEIGHT_DP = "ime_tray_height_dp"
    private const val KEY_SIDEBAR_DEFAULTS_APPLIED = "pref_sidebar_defaults_v2"

    private const val DEFAULT_SIDEBAR_WIDTH = 69f
    private const val DEFAULT_SIDEBAR_BG_ARGB = 0x1FFFFFFF
    private const val DEFAULT_SIDEBAR_TOP_DP = 65
    private const val DEFAULT_SIDEBAR_BOTTOM_DP = 40
    private const val DEFAULT_SIDEBAR_BLUR_RADIUS = 24f
    private const val DEFAULT_SIDEBAR_BOTTOM_ALPHA = 0.11f
    private const val DEFAULT_SIDEBAR_BOTTOM_BLUR = 41f

    /** 一次性把新的侧边栏默认参数写入旧用户偏好；之后仍由用户自由修改。 */
    private fun ensureSidebarDefaults(p: android.content.SharedPreferences) {
        if (p.getBoolean(KEY_SIDEBAR_DEFAULTS_APPLIED, false)) return
        p.edit()
            .putFloat("pref_sidebar_width_percent", DEFAULT_SIDEBAR_WIDTH)
            .putInt("pref_sidebar_bg_argb", DEFAULT_SIDEBAR_BG_ARGB)
            .putBoolean("pref_sidebar_bg_follow_system", true)
            .putBoolean("pref_sidebar_tags_search_bottom", true)
            .putInt("pref_sidebar_top_inset_dp", DEFAULT_SIDEBAR_TOP_DP)
            .putInt("pref_sidebar_bottom_inset_dp", DEFAULT_SIDEBAR_BOTTOM_DP)
            .putBoolean("pref_sidebar_blur_enabled", true)
            .putString("pref_sidebar_blur_scope", TodoSidebarBlurScope.SIDEBAR.name)
            .putFloat("pref_sidebar_blur_radius_dp", DEFAULT_SIDEBAR_BLUR_RADIUS)
            .putFloat("pref_sidebar_bottom_bg_alpha", DEFAULT_SIDEBAR_BOTTOM_ALPHA)
            .putFloat("pref_sidebar_bottom_blur_radius_dp", DEFAULT_SIDEBAR_BOTTOM_BLUR)
            .putBoolean(KEY_SIDEBAR_DEFAULTS_APPLIED, true)
            .apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun newId(): String = UUID.randomUUID().toString()

    fun loadImeTrayHeightDp(context: Context): Float =
        prefs(context).getFloat(KEY_IME_TRAY_HEIGHT_DP, 310f).coerceIn(220f, 480f)

    fun saveImeTrayHeightDp(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_IME_TRAY_HEIGHT_DP, value.coerceIn(220f, 480f)).apply()
    }

    fun loadItems(context: Context): List<TodoItem> {
        val raw = prefs(context).getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(parseItem(obj))
                }
            }.sortedWith(
                compareBy<TodoItem>({ !it.pinned }, { it.completed }, { it.order }, { it.createdAtEpochMs }),
            )
        }.getOrDefault(emptyList())
    }

    fun loadTags(context: Context): List<TodoTag> {
        val raw = prefs(context).getString(KEY_TAGS, null)
        if (raw == null) {
            val defaults = defaultTags()
            saveTags(context, defaults)
            return defaults
        }
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(TodoTag(id, name, obj.optLong("color", 0xFF5B8DEF)))
                    }
                }
            }
        }.getOrDefault(defaultTags())
    }

    private fun defaultTags(): List<TodoTag> = listOf(
        TodoTag("work", "工作", 0xFF5B8DEF), // i18n-ignore
        TodoTag("pickup", "取件码", 0xFFE59A3A), // i18n-ignore
        TodoTag("memo", "备忘", 0xFF9B7BE8), // i18n-ignore
        TodoTag("todo", "待办", 0xFF43B581), // i18n-ignore
        TodoTag("life", "生活", 0xFFE86B8C), // i18n-ignore
        TodoTag("meeting", "会议", 0xFF39B8C8), // i18n-ignore
    )

    fun saveTags(context: Context, tags: List<TodoTag>) {
        val array = JSONArray()
        tags.forEach { tag ->
            array.put(JSONObject().put("id", tag.id).put("name", tag.name).put("color", tag.colorArgb))
        }
        prefs(context).edit().putString(KEY_TAGS, array.toString()).apply()
    }


    fun loadSlots(context: Context): List<TodoTimeSlot> {
        val raw = prefs(context).getString(KEY_SLOTS, null)
        if (raw != null) {
            val parsed = runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        add(
                            TodoTimeSlot(
                                id = obj.optString("id").ifBlank { newId() },
                                kind = runCatching { TodoSlotKind.valueOf(obj.optString("kind")) }
                                    .getOrDefault(TodoSlotKind.RELATIVE),
                                minutes = obj.optInt("minutes", 60),
                                dayOffset = obj.optInt("dayOffset", 0),
                                hour = obj.optInt("hour", 9),
                                minute = obj.optInt("minute", 0),
                            ),
                        )
                    }
                }
            }.getOrNull()
            if (parsed != null) {
                // 旧数据可能包含重复档位；按实际时间语义去重，保留第一次出现。
                // Only retire the old generated presets. User-created slots have
                // independent IDs, even if they use one of the same durations.
                return parsed.filterNot {
                    it.kind == TodoSlotKind.RELATIVE && it.id == "slot_${it.minutes}" &&
                        it.minutes in setOf(30, 120, 180, 360, 720)
                }.distinctBy {
                    listOf(it.kind, it.minutes, it.dayOffset, it.hour, it.minute).joinToString(":")
                }
            }
        }
        return emptyList()
    }

    fun saveSlots(context: Context, slots: List<TodoTimeSlot>) {
        val array = JSONArray()
        slots.forEach { slot ->
            array.put(
                JSONObject()
                    .put("id", slot.id)
                    .put("kind", slot.kind.name)
                    .put("minutes", slot.minutes)
                    .put("dayOffset", slot.dayOffset)
                    .put("hour", slot.hour)
                    .put("minute", slot.minute),
            )
        }
        prefs(context).edit().putString(KEY_SLOTS, array.toString()).apply()
    }

    fun upsertSlot(context: Context, slot: TodoTimeSlot) {
        val slots = loadSlots(context).toMutableList()
        val index = slots.indexOfFirst { it.id == slot.id }
        if (index >= 0) slots[index] = slot else slots.add(slot)
        saveSlots(context, slots)
    }


    fun loadPreferences(context: Context): TodoPreferences = prefs(context).let { p ->
        ensureSidebarDefaults(p)
        val share = runCatching {
            TodoShareMode.valueOf(p.getString("pref_share_mode", TodoShareMode.EDIT.name) ?: TodoShareMode.EDIT.name)
        }.getOrDefault(TodoShareMode.EDIT)
        TodoPreferences(
            calendarSync = p.getBoolean("pref_calendar_sync", true),
            calendarSyncRange = TodoCalendarSyncRange.fromId(
                p.getString("pref_calendar_sync_range", null),
            ),
            deleteSync = p.getBoolean("pref_delete_sync", true),
            completeSync = p.getBoolean("pref_complete_sync", true),
            shareMode = share,
            itemBackgroundColorEnabled = p.getBoolean("pref_item_color_enabled", false),
            showItemDateTime = p.getBoolean("pref_item_show_datetime", false),
            colorNow = p.getLong("pref_color_now", 0xFFE86B7A),
            colorPlan = p.getLong("pref_color_plan", 0xFF5B8DEF),
            colorSoon = p.getLong("pref_color_soon", 0xFFE6A23C),
            colorLater = p.getLong("pref_color_later", 0xFF9AA4B2),
            view = runCatching { TodoView.valueOf(p.getString("pref_view", TodoView.LIST.name) ?: TodoView.LIST.name) }
                .getOrDefault(TodoView.LIST),
            sort = runCatching { TodoSort.valueOf(p.getString("pref_sort", TodoSort.DEFAULT.name) ?: TodoSort.DEFAULT.name) }
                .getOrDefault(TodoSort.DEFAULT),
            filter = runCatching { TodoFilter.valueOf(p.getString("pref_filter", TodoFilter.ALL.name) ?: TodoFilter.ALL.name) }
                .getOrDefault(TodoFilter.ALL),
            calendarShowLunar = p.getBoolean("pref_calendar_show_lunar", false),
            calendarWeekMode = p.getBoolean("pref_calendar_week_mode", false),
            sidebarWidthPercent = p.getFloat("pref_sidebar_width_percent", DEFAULT_SIDEBAR_WIDTH)
                .coerceIn(40f, 96f),
            sidebarBackgroundArgb = p.getInt("pref_sidebar_bg_argb", DEFAULT_SIDEBAR_BG_ARGB),
            sidebarBackgroundFollowSystem = p.getBoolean(
                "pref_sidebar_bg_follow_system",
                true,
            ),
            sidebarTagsSearchAtBottom = p.getBoolean("pref_sidebar_tags_search_bottom", true),
            sidebarTopInsetDp = p.getInt("pref_sidebar_top_inset_dp", DEFAULT_SIDEBAR_TOP_DP).coerceIn(0, 160),
            sidebarBottomInsetDp = p.getInt("pref_sidebar_bottom_inset_dp", DEFAULT_SIDEBAR_BOTTOM_DP).coerceIn(0, 160),
            sidebarBlurEnabled = p.getBoolean("pref_sidebar_blur_enabled", true),
            sidebarBlurScope = runCatching {
                TodoSidebarBlurScope.valueOf(
                    p.getString("pref_sidebar_blur_scope", TodoSidebarBlurScope.SIDEBAR.name)
                        ?: TodoSidebarBlurScope.SIDEBAR.name,
                )
            }.getOrDefault(TodoSidebarBlurScope.SIDEBAR),
            sidebarBlurRadiusDp = p.getFloat("pref_sidebar_blur_radius_dp", DEFAULT_SIDEBAR_BLUR_RADIUS)
                .coerceIn(1f, 64f),
            sidebarBottomBackgroundAlpha = p.getFloat("pref_sidebar_bottom_bg_alpha", DEFAULT_SIDEBAR_BOTTOM_ALPHA)
                .coerceIn(0f, 1f),
            sidebarBottomBlurRadiusDp = p.getFloat("pref_sidebar_bottom_blur_radius_dp", DEFAULT_SIDEBAR_BOTTOM_BLUR)
                .coerceIn(0f, 64f),
        )
    }

    fun savePreferences(context: Context, value: TodoPreferences) {
        prefs(context).edit()
            .putBoolean("pref_calendar_sync", value.calendarSync)
            .putString("pref_calendar_sync_range", value.calendarSyncRange.id)
            .putBoolean("pref_delete_sync", value.deleteSync)
            .putBoolean("pref_complete_sync", value.completeSync)
            .putString("pref_share_mode", value.shareMode.name)
            .putBoolean("pref_item_color_enabled", value.itemBackgroundColorEnabled)
            .putBoolean("pref_item_show_datetime", value.showItemDateTime)
            .putLong("pref_color_now", value.colorNow)
            .putLong("pref_color_plan", value.colorPlan)
            .putLong("pref_color_soon", value.colorSoon)
            .putLong("pref_color_later", value.colorLater)
            .putString("pref_view", value.view.name)
            .putString("pref_sort", value.sort.name)
            .putString("pref_filter", value.filter.name)
            .putBoolean("pref_calendar_show_lunar", value.calendarShowLunar)
            .putBoolean("pref_calendar_week_mode", value.calendarWeekMode)
            .putFloat("pref_sidebar_width_percent", value.sidebarWidthPercent)
            .putInt("pref_sidebar_bg_argb", value.sidebarBackgroundArgb)
            .putBoolean("pref_sidebar_bg_follow_system", value.sidebarBackgroundFollowSystem)
            .putBoolean("pref_sidebar_tags_search_bottom", value.sidebarTagsSearchAtBottom)
            .putInt("pref_sidebar_top_inset_dp", value.sidebarTopInsetDp)
            .putInt("pref_sidebar_bottom_inset_dp", value.sidebarBottomInsetDp)
            .putBoolean("pref_sidebar_blur_enabled", value.sidebarBlurEnabled)
            .putString("pref_sidebar_blur_scope", value.sidebarBlurScope.name)
            .putFloat("pref_sidebar_blur_radius_dp", value.sidebarBlurRadiusDp)
            .putFloat("pref_sidebar_bottom_bg_alpha", value.sidebarBottomBackgroundAlpha)
            .putFloat("pref_sidebar_bottom_blur_radius_dp", value.sidebarBottomBlurRadiusDp)
            .apply()
    }

    fun loadNotificationSettings(context: Context): TodoNotificationSettings = prefs(context).let { p ->
        val style = runCatching {
            TodoNotificationStyle.valueOf(
                p.getString("notif_style", TodoNotificationStyle.SUPER_ISLAND.name)
                    ?: TodoNotificationStyle.SUPER_ISLAND.name,
            )
        }.getOrDefault(TodoNotificationStyle.SUPER_ISLAND)
        TodoNotificationSettings(
            pinnedNotificationEnabled = p.getBoolean("notif_pinned_enabled", true),
            autoPinOnReminder = p.getBoolean("notif_auto_pin", false),
            autoClearSeconds = p.getInt("notif_auto_clear", 5),
            style = style,
            bypassSuperIslandLimit = p.getBoolean("notif_bypass_island", false),
            xmsfBlindMs = p.getInt("notif_xmsf_ms", 100),
            autoExpand = p.getBoolean("notif_auto_expand", true),
            glow = p.getBoolean("notif_glow", false),
            dragShare = p.getBoolean("notif_drag_share", true),
            diagnosticLog = p.getBoolean("notif_diagnostic", false),
        )
    }

    fun saveNotificationSettings(context: Context, value: TodoNotificationSettings) {
        prefs(context).edit()
            .putBoolean("notif_pinned_enabled", value.pinnedNotificationEnabled)
            .putBoolean("notif_auto_pin", value.autoPinOnReminder)
            .putInt("notif_auto_clear", value.autoClearSeconds)
            .putString("notif_style", value.style.name)
            .putBoolean("notif_bypass_island", value.bypassSuperIslandLimit)
            .putInt("notif_xmsf_ms", value.xmsfBlindMs)
            .putBoolean("notif_auto_expand", value.autoExpand)
            .putBoolean("notif_glow", value.glow)
            .putBoolean("notif_drag_share", value.dragShare)
            .putBoolean("notif_diagnostic", value.diagnosticLog)
            .apply()
    }


    /** 语音转待办录音面板：垂直中心位于屏幕高度的百分比（0=顶部，50=居中，100=底部）。 */
    fun loadVoiceTodoPanelCenterPercent(context: Context): Float =
        prefs(context).getFloat("pref_voice_todo_panel_center_percent", 50f).coerceIn(0f, 100f)

    fun saveVoiceTodoPanelCenterPercent(context: Context, value: Float) {
        prefs(context).edit()
            .putFloat("pref_voice_todo_panel_center_percent", value.coerceIn(0f, 100f))
            .apply()
    }

    fun loadRecognitionMode(context: Context): TodoRecognitionMode = prefs(context).let { p ->
        runCatching {
            TodoRecognitionMode.valueOf(p.getString("todo_recognition_mode", TodoRecognitionMode.OCR.name) ?: TodoRecognitionMode.OCR.name)
        }.getOrDefault(TodoRecognitionMode.OCR)
    }

    fun saveRecognitionMode(context: Context, mode: TodoRecognitionMode) {
        prefs(context).edit().putString("todo_recognition_mode", mode.name).apply()
    }

    fun upsertTag(context: Context, tag: TodoTag) {
        val tags = loadTags(context).toMutableList()
        val index = tags.indexOfFirst { it.id == tag.id }
        if (index >= 0) tags[index] = tag else tags.add(tag)
        saveTags(context, tags)
    }

    fun deleteTag(context: Context, tagId: String) {
        saveTags(context, loadTags(context).filterNot { it.id == tagId })
        val items = loadItems(context).map { item ->
            if (tagId in item.tagIds) item.copy(tagIds = item.tagIds.filterNot { it == tagId }) else item
        }
        saveItems(context, items)
    }

    fun saveItems(context: Context, items: List<TodoItem>) {
        val array = JSONArray()
        items.forEach { array.put(toJson(it)) }
        prefs(context).edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    fun upsert(context: Context, item: TodoItem) {
        val items = loadItems(context).toMutableList()
        val index = items.indexOfFirst { it.id == item.id }
        val stamped = item.copy(updatedAtEpochMs = System.currentTimeMillis())
        if (index >= 0) items[index] = stamped else items.add(stamped.copy(order = items.size))
        saveItems(context, items)
    }

    fun delete(context: Context, id: String) {
        saveItems(context, loadItems(context).filterNot { it.id == id })
    }

    fun toggleCompleted(context: Context, id: String, completed: Boolean) {
        val now = System.currentTimeMillis()
        saveItems(
            context,
            loadItems(context).map { item ->
                if (item.id == id) {
                    item.copy(
                        completed = completed,
                        completedAtEpochMs = if (completed) now else null,
                        updatedAtEpochMs = now,
                    )
                } else {
                    item
                }
            },
        )
    }

    fun clearCompleted(context: Context) {
        saveItems(context, loadItems(context).filterNot { it.completed })
    }

    fun clearCompletedBefore(context: Context, cutoffEpochMs: Long) {
        saveItems(
            context,
            loadItems(context).filterNot { it.completed && (it.completedAtEpochMs ?: 0L) < cutoffEpochMs },
        )
    }

    fun exportJson(context: Context): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("items", JSONArray().also { array -> loadItems(context).forEach { array.put(toJson(it)) } })
        root.put("tags", JSONArray().also { array ->
            loadTags(context).forEach { tag ->
                array.put(JSONObject().put("id", tag.id).put("name", tag.name).put("color", tag.colorArgb))
            }
        })
        return root.toString(2)
    }

    fun exportMarkdown(context: Context): String = buildString {
        append("# 待办\n\n") // i18n-ignore
        loadItems(context).filterNot { it.completed }.forEach { item ->
            append("- [ ] ").append(item.title).append('\n')
            if (item.notes.isNotBlank()) append("  ").append(item.notes.replace("\n", "\n  ")).append('\n')
            item.subtasks.forEach { step ->
                append("  - [").append(if (step.done) 'x' else ' ').append("] ").append(step.title).append('\n')
            }
        }
        append("\n## 已完成\n\n") // i18n-ignore
        loadItems(context).filter { it.completed }.forEach { item ->
            append("- [x] ").append(item.title).append('\n')
        }
    }

    fun importJson(context: Context, raw: String): Boolean = runCatching {
        val root = JSONObject(raw)
        val itemsArray = root.optJSONArray("items") ?: return false
        val items = buildList {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                add(parseItem(obj))
            }
        }
        saveItems(context, items)
        root.optJSONArray("tags")?.let { tagsArray ->
            val tags = buildList {
                for (i in 0 until tagsArray.length()) {
                    val obj = tagsArray.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(TodoTag(id, name, obj.optLong("color", 0xFF5B8DEF)))
                    }
                }
            }
            if (tags.isNotEmpty()) saveTags(context, tags)
        }
        true
    }.getOrDefault(false)

    /** 复制到应用私有 files 目录，避免相册/选图临时授权失效。 */
    fun importBitmap(context: Context, bitmap: Bitmap): String? = runCatching {
        val dir = File(context.filesDir, "todo_images").apply { mkdirs() }
        val file = File(dir, "${newId()}.jpg")
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
        }
        file.absolutePath
    }.getOrNull()

    fun importImage(context: Context, uri: Uri): String? = runCatching {
        val dir = File(context.filesDir, "todo_images").apply { mkdirs() }
        val file = File(dir, "${newId()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        file.absolutePath
    }.getOrNull()

    private fun toJson(item: TodoItem): JSONObject = JSONObject()
        .put("id", item.id)
        .put("title", item.title)
        .put("notes", item.notes)
        .put("tagIds", JSONArray(item.tagIds))
        .put("imagePaths", JSONArray(item.imagePaths))
        .put("audioPaths", JSONArray(item.audioPaths))
        .put("priority", item.priority.name)
        .put("remindAt", item.remindAtEpochMs ?: -1L)
        .put("repeat", item.repeat.name)
        .put("completed", item.completed)
        .put("pinned", item.pinned)
        .put("completedAt", item.completedAtEpochMs ?: -1L)
        .put("createdAt", item.createdAtEpochMs)
        .put("updatedAt", item.updatedAtEpochMs)
        .put("order", item.order)
        .put("calendarEventId", item.calendarEventId ?: "")
        .put("calendarEventEnd", item.calendarEventEndEpochMs ?: -1L)
        .put("subtasks", JSONArray().also { array ->
            item.subtasks.forEach { step ->
                array.put(
                    JSONObject()
                        .put("id", step.id)
                        .put("title", step.title)
                        .put("done", step.done),
                )
            }
        })

    private fun parseItem(obj: JSONObject): TodoItem {
        val subtasks = mutableListOf<TodoSubtask>()
        obj.optJSONArray("subtasks")?.let { array ->
            for (i in 0 until array.length()) {
                val step = array.optJSONObject(i) ?: continue
                subtasks.add(
                    TodoSubtask(
                        id = step.optString("id").ifBlank { newId() },
                        title = step.optString("title"),
                        done = step.optBoolean("done", false),
                    ),
                )
            }
        }
        val remind = obj.optLong("remindAt", -1L)
        val completedAt = obj.optLong("completedAt", -1L)
        return TodoItem(
            id = obj.optString("id").ifBlank { newId() },
            title = obj.optString("title"),
            notes = obj.optString("notes"),
            tagIds = obj.optJSONArray("tagIds").stringList(),
            imagePaths = obj.optJSONArray("imagePaths").stringList(),
            audioPaths = obj.optJSONArray("audioPaths").stringList(),
            priority = runCatching { TodoPriority.valueOf(obj.optString("priority")) }
                .getOrDefault(TodoPriority.IMPORTANT_NOT_URGENT),
            remindAtEpochMs = remind.takeIf { it > 0L },
            repeat = runCatching { TodoRepeat.valueOf(obj.optString("repeat")) }
                .getOrDefault(TodoRepeat.NONE),
            subtasks = subtasks,
            completed = obj.optBoolean("completed", false),
            pinned = obj.optBoolean("pinned", false),
            completedAtEpochMs = completedAt.takeIf { it > 0L },
            createdAtEpochMs = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong(
                "updatedAt",
                obj.optLong("createdAt", System.currentTimeMillis()),
            ),
            order = obj.optInt("order", 0),
            calendarEventId = obj.optString("calendarEventId").takeIf { it.isNotBlank() },
            calendarEventEndEpochMs = obj.optLong("calendarEventEnd", -1L).takeIf { it > 0L },
        )
    }

    private fun JSONArray?.stringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i)
                if (value.isNotBlank()) add(value)
            }
        }
    }
}
