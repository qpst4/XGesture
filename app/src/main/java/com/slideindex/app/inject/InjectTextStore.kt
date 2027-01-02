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
    private const val KEY_TAGS = "tags"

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

    @Volatile private var lastAttachmentCleanupAt = 0L
    private val attachmentCleanupExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "inject-text-attachment-cleanup").apply { isDaemon = true }
    }

    private fun parseStoredEntries(context: Context): List<InjectTextEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching { parseEntries(raw) }.getOrDefault(emptyList())
            .sortedBy { it.order }
    }

    /** 清理改到后台并读取执行时的最新条目，避免主线程遍历目录或旧快照误删刚重新引用的文件。 */
    private fun scheduleAttachmentCleanup(context: Context) {
        val appContext = context.applicationContext
        attachmentCleanupExecutor.execute {
            runCatching {
                InjectTextAttachments.cleanupUnreferencedFiles(
                    appContext,
                    parseStoredEntries(appContext),
                )
            }
        }
    }

    fun loadEntries(context: Context): List<InjectTextEntry> {
        val entries = parseStoredEntries(context)
        val now = System.currentTimeMillis()
        if (now - lastAttachmentCleanupAt > 30_000L) {
            lastAttachmentCleanupAt = now
            scheduleAttachmentCleanup(context)
        }
        return entries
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

    /**
     * 快速输入悬浮窗相对输入框的偏移，存成相对屏幕宽高的比例（与设备分辨率无关，
     * 跨设备恢复也不会把像素偏移贴到错误位置）。
     */
    fun quickWindowOffsetFraction(context: Context): Pair<Float, Float> {
        val p = prefs(context)
        val dx = p.getFloat("quick_edge_frac_dx", Float.NaN)
        val dy = p.getFloat("quick_edge_frac_dy", Float.NaN)
        if (dx.isFinite() && dy.isFinite()) return dx to dy
        // 旧版本保存的是顶边偏移，只用于一次性迁移读取。
        val oldDx = p.getFloat("quick_offset_frac_dx", Float.NaN)
        val oldDy = p.getFloat("quick_offset_frac_dy", Float.NaN)
        return if (oldDx.isFinite() && oldDy.isFinite()) oldDx to oldDy
        else Float.NaN to Float.NaN
    }

    fun quickWindowOffsetIsLegacy(context: Context): Boolean {
        val p = prefs(context)
        return p.getFloat("quick_edge_frac_dx", Float.NaN).isNaN() &&
            p.getFloat("quick_offset_frac_dx", Float.NaN).isFinite()
    }

    /** 上次保存的快速输入窗位于输入框上方（true）还是下方（false）；旧数据返回 null。 */
    fun quickWindowPlacementAbove(context: Context): Boolean? {
        val p = prefs(context)
        if (!p.contains("quick_edge_above")) return null
        return p.getBoolean("quick_edge_above", true)
    }

    fun setQuickWindowPlacementAbove(context: Context, above: Boolean) {
        prefs(context).edit().putBoolean("quick_edge_above", above).apply()
    }

    /** 新格式：quick_edge_frac_dy 存窗口顶边相对输入框顶边的偏移，不再存“近光标边”。 */
    fun quickWindowTopOffsetV2(context: Context): Boolean =
        prefs(context).getBoolean("quick_top_offset_v2", false)

    fun setQuickWindowTopOffsetV2(context: Context) {
        prefs(context).edit().putBoolean("quick_top_offset_v2", true).apply()
    }

    /** 相对真实光标坐标保存顶边偏移（v3）。 */
    fun quickWindowTopOffsetV3(context: Context): Boolean =
        prefs(context).getBoolean("quick_top_offset_v3", false)

    fun setQuickWindowTopOffsetV3(context: Context) {
        prefs(context).edit().putBoolean("quick_top_offset_v3", true).apply()
    }

    /** 悬浮窗顶边占屏幕高度的绝对比例；用于保证重复触发时纵向位置完全一致。 */
    fun quickWindowAbsoluteTopFraction(context: Context): Float =
        prefs(context).getFloat("quick_abs_top_frac", Float.NaN)

    fun setQuickWindowAbsoluteTopFraction(context: Context, fraction: Float) {
        prefs(context).edit().putFloat("quick_abs_top_frac", fraction).apply()
    }

    /** 保存绝对位置时输入框顶边在屏幕中的比例，用于输入框随键盘移动时同步平移窗口。 */
    fun quickWindowAnchorTopFraction(context: Context): Float =
        prefs(context).getFloat("quick_abs_anchor_top_frac", Float.NaN)

    fun setQuickWindowAnchorTopFraction(context: Context, fraction: Float) {
        prefs(context).edit().putFloat("quick_abs_anchor_top_frac", fraction).apply()
    }

    /** 绝对位置保存的是靠近光标侧边缘：上方时存底边，下方时存顶边。 */
    fun quickWindowAbsoluteEdgeIsBottom(context: Context): Boolean =
        prefs(context).getBoolean("quick_abs_edge_bottom", false)

    fun setQuickWindowAbsoluteEdgeIsBottom(context: Context, bottom: Boolean) {
        prefs(context).edit().putBoolean("quick_abs_edge_bottom", bottom).apply()
    }

    fun setQuickWindowOffsetFraction(context: Context, dxFraction: Float, dyFraction: Float) {
        prefs(context).edit()
            .putFloat("quick_edge_frac_dx", dxFraction)
            .putFloat("quick_edge_frac_dy", dyFraction)
            // 丢弃旧的像素偏移键（跨设备无意义）。
            .remove("quick_offset_frac_dx")
            .remove("quick_offset_frac_dy")
            .remove("quick_offset_dx")
            .remove("quick_offset_dy")
            .apply()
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
        saveTags(context, loadTags(context).filterNot { it.groupId == groupId })
    }

    fun upsertEntry(context: Context, entry: InjectTextEntry) {
        // 附件路径里的正则模式原样保存在编辑内容中，匹配展开只在使用（展示/拖拽/分享）时进行。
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
                blurScope = runCatching {
                    InjectTextBlurScope.valueOf(obj.optString("blurScope", "SCREEN"))
                }.getOrDefault(InjectTextBlurScope.SCREEN),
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
                panelPreviewSizeDp = obj.optDouble("panelPreviewSize", 44.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ATTACHMENT_PREVIEW_DP,
                    InjectTextPanelLimits.MAX_ATTACHMENT_PREVIEW_DP,
                ),
                quickShowEntryContent = obj.optBoolean("quickShowEntryContent", true),
                quickShowPreviewThumbnail = obj.optBoolean("quickShowPreviewThumbnail", true),
                quickPreviewSizeDp = obj.optDouble("quickPreviewSize", 32.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ATTACHMENT_PREVIEW_DP,
                    InjectTextPanelLimits.MAX_ATTACHMENT_PREVIEW_DP,
                ),
                entryHeightDp = obj.optDouble("entryHeight", 84.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ENTRY_HEIGHT_DP,
                    InjectTextPanelLimits.MAX_ENTRY_HEIGHT_DP,
                ),
                entryHeightUniform = obj.optBoolean("entryHeightUniform", true),
                entryNameSizeSp = obj.optDouble("entryNameSize", 13.0).toFloat().coerceIn(
                    InjectTextPanelLimits.MIN_ENTRY_NAME_SIZE_SP,
                    InjectTextPanelLimits.MAX_ENTRY_NAME_SIZE_SP,
                ),
                injectMethodAccessibility = obj.optBoolean("injectA11ySetText", true),
                injectMethodShellInput = obj.optBoolean("injectShellInput", false),
                injectMethodKeyEvents = obj.optBoolean("injectKeyEvents", false),
                injectMethodClipboard = obj.optBoolean("injectClipboard", false),
                fallbackToClipboard = obj.optBoolean("fallbackCopy", true),
                keepOpenAfterInject = obj.optBoolean("keepOpen", false),
                quickInputEnabled = obj.optBoolean("quickInputEnabled", true),
                quickNameSizeSp = obj.optDouble("quickNameSize", 14.0).toFloat()
                    .coerceIn(6f, 30f),
                quickContentSizeSp = obj.optDouble("quickContentSize", 12.0).toFloat()
                    .coerceIn(6f, 26f),
                quickScale = obj.optDouble("quickScale", 1.0).toFloat().coerceIn(0.5f, 3f),
                quickWidthDp = obj.optDouble("quickWidth", 260.0).toFloat()
                    .coerceAtLeast(1f),
                quickEntryHeightDp = obj.optDouble("quickEntryHeight", 44.0).toFloat()
                    .coerceIn(24f, 120f),
                quickWindowHeightDp = obj.optDouble("quickWindowHeight", 0.0).toFloat()
                    .coerceAtLeast(0f),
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
            .put("blurScope", settings.blurScope.name)
            .put("group_rows", settings.groupRows)
            .put("columns", settings.gridColumns)
            .put("topMarginPercent", settings.topMarginPercent.toDouble())
            .put("maxHeightPercent", settings.maxHeightPercent.toDouble())
            .put("entryHeight", settings.entryHeightDp.toDouble())
            .put("entryHeightUniform", settings.entryHeightUniform)
            .put("panelPreviewSize", settings.panelPreviewSizeDp.toDouble())
            .put("quickShowEntryContent", settings.quickShowEntryContent)
            .put("quickShowPreviewThumbnail", settings.quickShowPreviewThumbnail)
            .put("quickPreviewSize", settings.quickPreviewSizeDp.toDouble())
            .put("entryNameSize", settings.entryNameSizeSp.toDouble())
            .put("injectA11ySetText", settings.injectMethodAccessibility)
            .put("injectShellInput", settings.injectMethodShellInput)
            .put("injectKeyEvents", settings.injectMethodKeyEvents)
            .put("injectClipboard", settings.injectMethodClipboard)
            .put("fallbackCopy", settings.fallbackToClipboard)
            .put("keepOpen", settings.keepOpenAfterInject)
            .put("injectTimeout", settings.injectTimeoutSeconds)
            .put("quickInputEnabled", settings.quickInputEnabled)
            .put("quickNameSize", settings.quickNameSizeSp.toDouble())
            .put("quickContentSize", settings.quickContentSizeSp.toDouble())
            .put("quickScale", settings.quickScale.toDouble())
            .put("quickWidth", settings.quickWidthDp.toDouble())
            .put("quickEntryHeight", settings.quickEntryHeightDp.toDouble())
            .put("quickWindowHeight", settings.quickWindowHeightDp.toDouble())
        prefs(context).edit().putString(KEY_PANEL, obj.toString()).apply()
        revision++
    }

    fun loadTags(context: Context): List<InjectTextTag> {
        val raw = prefs(context).getString(KEY_TAGS, null) ?: return emptyList()
        return runCatching { parseTags(raw) }.getOrDefault(emptyList())
            .sortedWith(compareBy({ it.groupId }, { it.parentId ?: "" }, { it.order }))
    }

    fun tagsOfGroup(context: Context, groupId: String): List<InjectTextTag> =
        loadTags(context).filter { it.groupId == groupId }

    /** 新建 / 改名 / 移动标签：新标签在同层级末尾追加。 */
    fun upsertTag(context: Context, tag: InjectTextTag) {
        val tags = loadTags(context)
        val next = if (tags.any { it.id == tag.id }) {
            tags.map { if (it.id == tag.id) tag else it }
        } else {
            val sameLevel = tags.filter {
                it.groupId == tag.groupId && it.parentId == tag.parentId
            }
            tags + tag.copy(
                order = (sameLevel.maxOfOrNull { it.order } ?: -1) + 1,
            )
        }
        saveTags(context, next)
    }

    /**
     * 删标签：连同它的子标签一起删；原来挂在这些标签下的条目回退为「直接属于分组」
     * （条目本身保留，不跟着标签一起删）。
     */
    fun deleteTag(context: Context, tagId: String) {
        val tags = loadTags(context)
        val removed = HashSet<String>()
        removed += tagId
        var grew = true
        while (grew) {
            grew = false
            tags.forEach { tag ->
                if (tag.parentId != null && tag.parentId in removed && removed.add(tag.id)) {
                    grew = true
                }
            }
        }
        saveTags(context, tags.filterNot { it.id in removed })
        val entries = loadEntries(context)
        if (entries.any { it.tagId != null && it.tagId in removed }) {
            saveEntries(
                context,
                entries.map {
                    if (it.tagId != null && it.tagId in removed) it.copy(tagId = null) else it
                },
            )
        }
    }

    /** 长按拖动排序：同层级（同分组、同 parentId）内按传入顺序重排。 */
    fun reorderTags(
        context: Context,
        groupId: String,
        parentId: String?,
        orderedIds: List<String>,
    ) {
        val tags = loadTags(context)
        val scope = tags.filter { it.groupId == groupId && it.parentId == parentId }
        val byId = scope.associateBy { it.id }
        val ordered = orderedIds.mapNotNull { byId[it] } + scope.filter { it.id !in orderedIds }
        val newOrder = ordered.mapIndexed { index, tag -> tag.copy(order = index) }.associateBy { it.id }
        saveTags(context, tags.map { newOrder[it.id] ?: it })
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
                    .put("visible", group.visible)
                    .put("trigger", group.triggerWords)
                    .put("showEntryContent", group.showEntryContent),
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
                    .put("streamInjection", entry.streamInjection)
                    .put("trigger", entry.triggerWords)
                    .put("tagId", entry.tagId ?: "")
                    .put("order", entry.order)
                    .put("regexText", entry.regexText)
                    .put("regexPattern", entry.regexPattern)
                    .put(
                        "subItems",
                        JSONArray().apply {
                            entry.subItems.forEach { item ->
                                put(
                                    JSONObject()
                                        .put("name", item.name)
                                        .put("content", item.content),
                                )
                            }
                        },
                    ),
            )
        }
        prefs(context).edit().putString(KEY_ENTRIES, array.toString()).apply()
        revision++
        scheduleAttachmentCleanup(context)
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
                        triggerWords = obj.optString("trigger"),
                        showEntryContent = obj.optBoolean("showEntryContent", true),
                    ),
                )
            }
        }
    }

    private fun saveTags(context: Context, tags: List<InjectTextTag>) {
        val array = JSONArray()
        tags.forEach { tag ->
            array.put(
                JSONObject()
                    .put("id", tag.id)
                    .put("groupId", tag.groupId)
                    .put("parentId", tag.parentId ?: "")
                    .put("name", tag.name)
                    .put("order", tag.order)
                    .put("trigger", tag.triggerWords)
                    .put("showEntryContent", tag.showEntryContent),
            )
        }
        prefs(context).edit().putString(KEY_TAGS, array.toString()).apply()
        revision++
    }

    private fun parseTags(raw: String): List<InjectTextTag> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val groupId = obj.optString("groupId").takeIf { it.isNotBlank() } ?: continue
                add(
                    InjectTextTag(
                        id = id,
                        groupId = groupId,
                        parentId = obj.optString("parentId").takeIf { it.isNotBlank() },
                        name = obj.optString("name"),
                        order = obj.optInt("order", 0),
                        triggerWords = obj.optString("trigger"),
                        showEntryContent = obj.optBoolean("showEntryContent", true),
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
                        streamInjection = obj.optBoolean("streamInjection", false),
                        triggerWords = obj.optString("trigger"),
                        tagId = obj.optString("tagId").takeIf { it.isNotBlank() },
                        order = obj.optInt("order", 0),
                        regexText = obj.optString("regexText"),
                        regexPattern = obj.optString("regexPattern"),
                        subItems = obj.optJSONArray("subItems")?.let { items ->
                            buildList {
                                for (itemIndex in 0 until items.length()) {
                                    val item = items.optJSONObject(itemIndex) ?: continue
                                    add(
                                        InjectTextSubItem(
                                            name = item.optString("name"),
                                            content = item.optString("content"),
                                        ),
                                    )
                                }
                            }
                        }.orEmpty(),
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
