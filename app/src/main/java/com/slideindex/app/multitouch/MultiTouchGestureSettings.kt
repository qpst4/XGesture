package com.slideindex.app.multitouch

import android.content.Context
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.multitouch.MultiPointerGesture
import com.slideindex.app.gesture.multitouch.MultiTouchGestureEntry
import com.slideindex.app.gesture.multitouch.MultiTouchTriggerArea
import com.slideindex.app.gesture.multitouch.PathPoint
import com.slideindex.app.gesture.multitouch.PathStroke
import com.slideindex.app.launcher.QuickLauncherItemCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 多指手势设置：手势条目列表（类型 + 接触点数 + 动作）。
 *
 * 每个条目只声明一种类型，识别器按条目匹配，不存在“谁优先”的全局开关。
 */
data class MultiTouchGestureSettings(
    val enabled: Boolean = false,
    /** 触摸协议：auto / type_a / type_b（auto 时由事件流嗅探）。 */
    val protocol: String = PROTOCOL_AUTO,
    /** 指定触摸设备（`/dev/input/eventX`）；空串 = 自动挑最合适的。 */
    val devicePath: String = "",
    val entries: List<MultiTouchGestureEntry> = defaultEntries(),
    /** 键盘可见时的策略（全局一条，对齐 GMD）。 */
    val keyboardBehavior: String = KEYBOARD_ABOVE,
    /** 所有手势的起点是否避开屏幕四边（全局一条）。 */
    val avoidTriggerEdges: Boolean = false,
    /** 避边留白下限（毫米）；该边有触钮时还会按触钮宽度自动加宽。 */
    val edgeAvoidWidthMm: Float = DEFAULT_EDGE_AVOID_WIDTH_MM,
) {
    companion object {
        const val PROTOCOL_AUTO = "auto"
        const val PROTOCOL_TYPE_A = "type_a"
        const val PROTOCOL_TYPE_B = "type_b"

        const val KEYBOARD_BLOCKED = "blocked"
        const val KEYBOARD_ABOVE = "above"
        const val KEYBOARD_EVERYWHERE = "everywhere"

        const val DEFAULT_EDGE_AVOID_WIDTH_MM = 5f
        const val MAX_EDGE_AVOID_WIDTH_MM = 20f

        val keyboardBehaviorOptions: List<String> = listOf(
            KEYBOARD_BLOCKED,
            KEYBOARD_ABOVE,
            KEYBOARD_EVERYWHERE,
        )

        fun normalizeKeyboardBehavior(raw: String?): String = when (raw) {
            KEYBOARD_BLOCKED -> KEYBOARD_BLOCKED
            KEYBOARD_EVERYWHERE -> KEYBOARD_EVERYWHERE
            else -> KEYBOARD_ABOVE
        }

        fun normalizeEdgeAvoidWidthMm(raw: Float): Float =
            raw.coerceIn(0f, MAX_EDGE_AVOID_WIDTH_MM)

        fun defaultEntries(): List<MultiTouchGestureEntry> = listOf(
            entry("pinch3", MultiPointerGesture.PINCH, 3, GestureAction.Home),
            entry("spread3", MultiPointerGesture.SPREAD, 3, GestureAction.Screenshot),
            entry("down3", MultiPointerGesture.SWIPE_DOWN, 3, GestureAction.Back),
            entry("up3", MultiPointerGesture.SWIPE_UP, 3, GestureAction.OpenNotifications),
            entry("right3", MultiPointerGesture.SWIPE_RIGHT, 3, GestureAction.PreviousApp),
            entry("pinch4", MultiPointerGesture.PINCH, 4, GestureAction.Recents),
            entry("ccw4", MultiPointerGesture.ROTATE_COUNTER_CLOCKWISE, 4, GestureAction.LockScreen),
        )

        private fun entry(
            id: String,
            kind: MultiPointerGesture,
            fingers: Int,
            action: GestureAction,
        ): MultiTouchGestureEntry = MultiTouchGestureEntry(
            id = "default_$id",
            kind = kind,
            fingerCount = fingers,
            action = action,
        )
    }
}

/** 可以在设置页选择的预设手势类型（路径单独走录制页）。 */
val multiTouchPresetKinds: List<MultiPointerGesture> = listOf(
    MultiPointerGesture.SWIPE_LEFT,
    MultiPointerGesture.SWIPE_RIGHT,
    MultiPointerGesture.SWIPE_UP,
    MultiPointerGesture.SWIPE_DOWN,
    MultiPointerGesture.SWIPE_UP_LEFT,
    MultiPointerGesture.SWIPE_UP_RIGHT,
    MultiPointerGesture.SWIPE_DOWN_LEFT,
    MultiPointerGesture.SWIPE_DOWN_RIGHT,
    MultiPointerGesture.PINCH,
    MultiPointerGesture.SPREAD,
    MultiPointerGesture.ROTATE_CLOCKWISE,
    MultiPointerGesture.ROTATE_COUNTER_CLOCKWISE,
    MultiPointerGesture.TAP,
    MultiPointerGesture.DOUBLE_TAP,
    MultiPointerGesture.TRIPLE_TAP,
    MultiPointerGesture.LONG_PRESS,
    MultiPointerGesture.TOUCH,
)

@Singleton
class MultiTouchGestureSettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<MultiTouchGestureSettings> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        if (_state.value.enabled == enabled) return
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.value = _state.value.copy(enabled = enabled)
    }

    /** 触摸协议：auto / type_a / type_b。 */
    fun setProtocol(protocol: String) {
        val normalized = when (protocol) {
            MultiTouchGestureSettings.PROTOCOL_TYPE_A,
            MultiTouchGestureSettings.PROTOCOL_TYPE_B -> protocol
            else -> MultiTouchGestureSettings.PROTOCOL_AUTO
        }
        if (_state.value.protocol == normalized) return
        prefs.edit().putString(KEY_PROTOCOL, normalized).apply()
        _state.value = _state.value.copy(protocol = normalized)
    }

    /** 指定触摸设备路径；空串 = 自动。 */
    fun setDevicePath(path: String) {
        val normalized = path.trim()
        if (_state.value.devicePath == normalized) return
        prefs.edit().putString(KEY_DEVICE_PATH, normalized).apply()
        _state.value = _state.value.copy(devicePath = normalized)
    }

    /** 键盘可见时的策略：blocked / above / everywhere（对齐 GMD，全局一条）。 */
    fun setKeyboardBehavior(behavior: String) {
        val normalized = MultiTouchGestureSettings.normalizeKeyboardBehavior(behavior)
        if (_state.value.keyboardBehavior == normalized) return
        prefs.edit().putString(KEY_KEYBOARD_BEHAVIOR, normalized).apply()
        _state.value = _state.value.copy(keyboardBehavior = normalized)
    }

    /** 所有手势的起点是否避开屏幕四边。 */
    fun setAvoidTriggerEdges(avoid: Boolean) {
        if (_state.value.avoidTriggerEdges == avoid) return
        prefs.edit().putBoolean(KEY_AVOID_TRIGGER_EDGES, avoid).apply()
        _state.value = _state.value.copy(avoidTriggerEdges = avoid)
    }

    /** 避边留白下限（毫米）。 */
    fun setEdgeAvoidWidthMm(widthMm: Float) {
        val normalized = MultiTouchGestureSettings.normalizeEdgeAvoidWidthMm(widthMm)
        if (_state.value.edgeAvoidWidthMm == normalized) return
        prefs.edit().putFloat(KEY_EDGE_AVOID_WIDTH_MM, normalized).apply()
        _state.value = _state.value.copy(edgeAvoidWidthMm = normalized)
    }

    /**
     * 修改某个手势的生效区域。
     *
     * 预设类型（非 PATH）按「类型 + 接触点数 + 区域」唯一：改成和另一条完全相同时，优先保留
     * 当前这条，另一条移除（否则两条都命中，结果取决于顺序）。
     *
     * **绘制手势（PATH）不做这个去重**：它们靠录制的轨迹区分，`kind` 恒为 PATH、
     * 单指录制时 `fingerCount` 恒为 1，用「类型 + 手指数 + 区域」当唯一键会把用户录好的
     * 其他手势当成重复项删掉（反馈：改一条的区域，其余单指手势全不见了）。这也与
     * [applyEntry]「绘制手势允许同触点数多条」的规则对齐。
     */
    fun setEntryArea(entryId: String, area: MultiTouchTriggerArea) {
        val current = _state.value
        val target = current.entries.firstOrNull { it.id == entryId } ?: return
        val kept = if (target.isPath) {
            current.entries
        } else {
            current.entries.filterNot { other ->
                other.id != entryId && other.kind == target.kind &&
                    other.fingerCount == target.fingerCount && other.triggerArea == area
            }
        }
        val updated = kept.map { entry ->
            if (entry.id == entryId) entry.copy(triggerArea = area) else entry
        }
        persist(sortEntries(updated))
        _state.value = current.copy(entries = sortEntries(updated))
    }

    /**
     * 保存/更新一个条目。
     *
     * 唯一键是「类型 + 接触点数 + 生效区域」：同一区域内重复添加会覆盖原条目；
     * 区域不同的同名手势可以共存（例如 3 指上滑：上半=Home、下半=Back）。
     * 绘制手势（PATH）允许同触点数多条，只有带 [entryId] 编辑时才按 id 覆盖，否则总是新增。
     */
    fun applyEntry(
        kind: MultiPointerGesture,
        fingerCount: Int,
        pendingStrokes: List<PathStroke>,
        action: GestureAction,
        entryId: String = "",
    ) {
        val current = _state.value
        val strokes = if (kind == MultiPointerGesture.PATH) pendingStrokes else emptyList()
        val byId = entryId.takeIf { it.isNotBlank() }
            ?.let { id -> current.entries.firstOrNull { it.id == id } }
        val existing = byId ?: if (kind == MultiPointerGesture.PATH) {
            null
        } else {
            // 新条目默认「任何地方」：只覆盖同样在「任何地方」的旧条目，不同区域各留一条。
            current.entries.firstOrNull {
                it.kind == kind && it.fingerCount == fingerCount &&
                    it.triggerArea == MultiTouchTriggerArea.ANYWHERE
            }
        }
        val entry = if (existing != null) {
            existing.copy(
                kind = kind,
                fingerCount = fingerCount,
                action = action,
                pathStrokes = strokes,
            )
        } else {
            MultiTouchGestureEntry(
                id = "entry_${System.currentTimeMillis()}",
                kind = kind,
                fingerCount = fingerCount,
                action = action,
                pathStrokes = strokes,
                // 新条目排在末尾：老数据的 order 全为 0，用 size 起步才不会插到最前面。
                order = (current.entries.maxOfOrNull { it.order } ?: 0) + 1,
            )
        }
        val updated = if (existing != null) {
            current.entries.map { if (it.id == existing.id) entry else it }
        } else {
            current.entries + entry
        }
        val sorted = sortEntries(updated)
        persist(sorted)
        _state.value = current.copy(entries = sorted)
    }

    /** 重录路径手势：只覆盖轨迹，动作保留。 */
    fun updatePathStrokes(entryId: String, strokes: List<PathStroke>) {
        val current = _state.value
        if (current.entries.none { it.id == entryId }) return
        val updated = current.entries.map { entry ->
            if (entry.id == entryId) {
                entry.copy(pathStrokes = strokes, fingerCount = strokes.size)
            } else {
                entry
            }
        }
        val sorted = sortEntries(updated)
        persist(sorted)
        _state.value = current.copy(entries = sorted)
    }

    fun removeEntry(id: String) {
        val current = _state.value
        val updated = current.entries.filterNot { it.id == id }
        if (updated.size == current.entries.size) return
        val sorted = sortEntries(updated)
        persist(sorted)
        _state.value = current.copy(entries = sorted)
    }

    /** 按接触点数升序；同数量按类型固定顺序。 */
    private fun sortEntries(entries: List<MultiTouchGestureEntry>): List<MultiTouchGestureEntry> =
        entries.sortedWith(
            compareBy({ it.order }, { it.fingerCount }, { kindOrder(it.kind) }),
        )

    /** 重排：把 [entryId] 挪到 [toId] 所在位置，并把整张列表重写成 0..n-1 的顺序。 */
    fun moveEntry(entryId: String, toId: String) {
        val current = _state.value
        val from = current.entries.indexOfFirst { it.id == entryId }
        val to = current.entries.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return
        val reordered = current.entries.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to.coerceIn(0, reordered.size), moved)
        val ordered = reordered.mapIndexed { index, entry -> entry.copy(order = index) }
        persist(ordered)
        _state.value = current.copy(entries = ordered)
    }

    /** 重命名（空串 = 恢复自动名称）。 */
    fun setEntryName(entryId: String, name: String) {
        updateEntry(entryId) { it.copy(name = name.trim()) }
    }

    /** 单条启用/停用。 */
    fun setEntryEnabled(entryId: String, enabled: Boolean) {
        updateEntry(entryId) { it.copy(enabled = enabled) }
    }

    /** 单条是否弹文字提示胶囊。 */
    fun setEntryShowHint(entryId: String, showHint: Boolean) {
        updateEntry(entryId) { it.copy(showHint = showHint) }
    }

    private fun updateEntry(entryId: String, transform: (MultiTouchGestureEntry) -> MultiTouchGestureEntry) {
        val current = _state.value
        if (current.entries.none { it.id == entryId }) return
        val updated = current.entries.map { entry ->
            if (entry.id == entryId) transform(entry) else entry
        }
        if (updated == current.entries) return
        persist(updated)
        _state.value = current.copy(entries = updated)
    }

    private fun kindOrder(kind: MultiPointerGesture): Int = when (kind) {
        MultiPointerGesture.PINCH -> 0
        MultiPointerGesture.SPREAD -> 1
        MultiPointerGesture.SWIPE_UP -> 2
        MultiPointerGesture.SWIPE_DOWN -> 3
        MultiPointerGesture.SWIPE_LEFT -> 4
        MultiPointerGesture.SWIPE_RIGHT -> 5
        MultiPointerGesture.SWIPE_UP_LEFT -> 6
        MultiPointerGesture.SWIPE_UP_RIGHT -> 7
        MultiPointerGesture.SWIPE_DOWN_LEFT -> 8
        MultiPointerGesture.SWIPE_DOWN_RIGHT -> 9
        MultiPointerGesture.ROTATE_CLOCKWISE -> 10
        MultiPointerGesture.ROTATE_COUNTER_CLOCKWISE -> 11
        MultiPointerGesture.TAP -> 12
        MultiPointerGesture.DOUBLE_TAP -> 13
        MultiPointerGesture.TRIPLE_TAP -> 14
        MultiPointerGesture.LONG_PRESS -> 15
        MultiPointerGesture.TOUCH -> 16
        MultiPointerGesture.PATH -> 17
    }

    private fun persist(entries: List<MultiTouchGestureEntry>) {
        prefs.edit().putString(KEY_ENTRIES, serialize(entries)).apply()
    }

    /**
     * 备份用：开关 + 键盘策略 + 避边 + 全部条目（含生效区域与手绘轨迹）。
     *
     * 触摸协议 [protocol] 与触摸设备 [devicePath] **刻意不导出**：它们跟具体的触摸屏驱动
     * 绑定，换设备恢复只会把识别打坏。导入时保留当前值（见 [importRawJson]）。
     */
    fun exportRawJson(): String {
        val current = _state.value
        return JSONObject()
            .put("enabled", current.enabled)
            .put("keyboardBehavior", current.keyboardBehavior)
            .put("avoidTriggerEdges", current.avoidTriggerEdges)
            .put("edgeAvoidWidthMm", current.edgeAvoidWidthMm.toDouble())
            .put("entries", JSONArray(serialize(current.entries)))
            .toString()
    }

    /**
     * 恢复用：写回 prefs 并同步内存态。
     *
     * 备份文件里的条目就是完整列表，不再和默认条目合并；否则用户删掉的默认手势会复活。
     * 旧备份里的全局 `triggerArea` 忽略：区域现在跟着条目走，缺失时按「任何地方」。
     */
    fun importRawJson(raw: String) {
        if (raw.isBlank()) return
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val enabled = obj.optBoolean("enabled", false)
        val keyboardBehavior = MultiTouchGestureSettings.normalizeKeyboardBehavior(
            obj.optString("keyboardBehavior").takeIf { it.isNotBlank() },
        )
        val parsed = runCatching {
            parse(obj.optJSONArray("entries")?.toString() ?: "[]")
        }.getOrDefault(emptyList())
        val migrated = migrateLegacyMiddle(parsed)
        val avoidTriggerEdges = obj.optBoolean("avoidTriggerEdges", false) ||
            migrated.second
        val edgeAvoidWidthMm = MultiTouchGestureSettings.normalizeEdgeAvoidWidthMm(
            obj.optDouble(
                "edgeAvoidWidthMm",
                MultiTouchGestureSettings.DEFAULT_EDGE_AVOID_WIDTH_MM.toDouble(),
            ).toFloat(),
        )
        val sorted = sortEntries(migrated.first).ifEmpty {
            MultiTouchGestureSettings.defaultEntries()
        }
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_KEYBOARD_BEHAVIOR, keyboardBehavior)
            .putBoolean(KEY_AVOID_TRIGGER_EDGES, avoidTriggerEdges)
            .putFloat(KEY_EDGE_AVOID_WIDTH_MM, edgeAvoidWidthMm)
            .putString(KEY_ENTRIES, serialize(sorted))
            .putBoolean(KEY_DEFAULTS_MERGED, true)
            .apply()
        _state.value = MultiTouchGestureSettings(
            enabled = enabled,
            protocol = _state.value.protocol,
            devicePath = _state.value.devicePath,
            entries = sorted,
            keyboardBehavior = keyboardBehavior,
            avoidTriggerEdges = avoidTriggerEdges,
            edgeAvoidWidthMm = edgeAvoidWidthMm,
        )
    }

    private fun read(): MultiTouchGestureSettings {
        val all = prefs.all
        val raw = all[KEY_ENTRIES] as? String
        val parsed = if (!raw.isNullOrBlank()) parse(raw) else migrateLegacy(all)
        val migrated = migrateLegacyMiddle(parsed)
        // 首次从旧版本升级时补一次默认条目（补过就标记，用户删除后不会复活）。
        val defaultsMerged = all[KEY_DEFAULTS_MERGED] == true
        val merged = if (defaultsMerged) {
            migrated.first
        } else {
            mergeDefaults(migrated.first).also { value ->
                if (raw.isNullOrBlank()) persist(value)
                prefs.edit().putBoolean(KEY_DEFAULTS_MERGED, true).apply()
            }
        }
        if (migrated.second) {
            persist(sortEntries(merged))
            prefs.edit().putBoolean(KEY_AVOID_TRIGGER_EDGES, true).apply()
        }
        return MultiTouchGestureSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            protocol = prefs.getString(KEY_PROTOCOL, MultiTouchGestureSettings.PROTOCOL_AUTO)
                ?: MultiTouchGestureSettings.PROTOCOL_AUTO,
            devicePath = prefs.getString(KEY_DEVICE_PATH, "") ?: "",
            entries = sortEntries(merged).ifEmpty { MultiTouchGestureSettings.defaultEntries() },
            keyboardBehavior = MultiTouchGestureSettings.normalizeKeyboardBehavior(
                prefs.getString(KEY_KEYBOARD_BEHAVIOR, null),
            ),
            avoidTriggerEdges = prefs.getBoolean(KEY_AVOID_TRIGGER_EDGES, false) ||
                migrated.second,
            edgeAvoidWidthMm = MultiTouchGestureSettings.normalizeEdgeAvoidWidthMm(
                prefs.getFloat(
                    KEY_EDGE_AVOID_WIDTH_MM,
                    MultiTouchGestureSettings.DEFAULT_EDGE_AVOID_WIDTH_MM,
                ),
            ),
        )
    }

    /**
     * 旧版每手势的 `MIDDLE` 档迁移成全局「避开屏幕边缘」。
     *
     * 每手势 middle 只在本地实验版出现过；迁移后条目回到「任何地方」，
     * 并把全局开关打开，保持原来的避边效果。
     */
    private fun migrateLegacyMiddle(
        entries: List<MultiTouchGestureEntry>,
    ): Pair<List<MultiTouchGestureEntry>, Boolean> {
        var legacy = false
        val migrated = entries.map { entry ->
            if (entry.triggerArea == MultiTouchTriggerArea.MIDDLE) {
                legacy = true
                entry.copy(triggerArea = MultiTouchTriggerArea.ANYWHERE)
            } else {
                entry
            }
        }
        return migrated to legacy
    }

    /** 迁移后把缺失的默认条目补回来（旧版本默认就是这些绑定）。 */
    private fun mergeDefaults(
        entries: List<MultiTouchGestureEntry>,
    ): List<MultiTouchGestureEntry> {
        if (entries.isEmpty()) return MultiTouchGestureSettings.defaultEntries()
        val existing = entries.map { it.kind to it.fingerCount }.toSet()
        val defaults = MultiTouchGestureSettings.defaultEntries()
            .filter { (it.kind to it.fingerCount) !in existing }
        return entries + defaults
    }

    /** 旧版本存的是固定绑定表 + 路径列表；这里一次性转成条目。 */
    private fun migrateLegacy(all: Map<String, *>): List<MultiTouchGestureEntry> {
        val entries = ArrayList<MultiTouchGestureEntry>()
        val bindingKinds = mapOf(
            "PINCH" to MultiPointerGesture.PINCH,
            "SPREAD" to MultiPointerGesture.SPREAD,
            "SWIPE_UP" to MultiPointerGesture.SWIPE_UP,
            "SWIPE_DOWN" to MultiPointerGesture.SWIPE_DOWN,
            "SWIPE_LEFT" to MultiPointerGesture.SWIPE_LEFT,
            "SWIPE_RIGHT" to MultiPointerGesture.SWIPE_RIGHT,
            "ROTATE_CLOCKWISE" to MultiPointerGesture.ROTATE_CLOCKWISE,
            "ROTATE_COUNTER_CLOCKWISE" to MultiPointerGesture.ROTATE_COUNTER_CLOCKWISE,
        )
        for ((key, value) in all) {
            if (!key.startsWith("action_")) continue
            val binding = key.removePrefix("action_")
            val parts = binding.split(':')
            if (parts.size != 2) continue
            val fingers = parts[0].toIntOrNull() ?: continue
            val kind = bindingKinds[parts[1]] ?: continue
            val action = decodeAction(value) ?: continue
            entries += MultiTouchGestureEntry(
                id = "migrated_$binding",
                kind = kind,
                fingerCount = fingers,
                action = action,
            )
        }
        val rawPaths = all["path_gestures"] as? String
        if (!rawPaths.isNullOrBlank()) {
            entries += parseLegacyPaths(rawPaths)
        }
        return entries
    }

    private fun serialize(entries: List<MultiTouchGestureEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("kind", entry.kind.name)
            obj.put("fingers", entry.fingerCount)
            obj.put("action", encodeAction(entry.action))
            obj.put("area", entry.triggerArea.key)
            if (entry.name.isNotBlank()) obj.put("name", entry.name)
            if (!entry.enabled) obj.put("enabled", false)
            if (!entry.showHint) obj.put("hint", false)
            if (entry.order != 0) obj.put("order", entry.order)
            if (entry.pathStrokes.isNotEmpty()) {
                obj.put("strokes", encodePathStrokes(entry.pathStrokes))
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun parse(raw: String): List<MultiTouchGestureEntry> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val kind = MultiPointerGesture.fromName(obj.optString("kind")) ?: return@mapNotNull null
            val fingers = obj.optInt("fingers", 3).coerceIn(1, 5)
            val action = decodeAction(obj.optString("action").ifBlank { null })
                ?: GestureAction.None
            val strokes = decodePathStrokes(obj.optString("strokes"))
            MultiTouchGestureEntry(
                id = obj.optString("id").ifBlank { "entry_${index}" },
                kind = kind,
                fingerCount = fingers,
                action = action,
                pathStrokes = strokes,
                triggerArea = MultiTouchTriggerArea.fromKey(obj.optString("area")),
                name = obj.optString("name").orEmpty().trim(),
                enabled = obj.optBoolean("enabled", true),
                showHint = obj.optBoolean("hint", true),
                order = obj.optInt("order", 0),
            )
        }
    }.getOrDefault(emptyList())

    private fun parseLegacyPaths(raw: String): List<MultiTouchGestureEntry> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val strokes = decodePathStrokes(obj.optString("strokes"))
            if (strokes.size < 2) return@mapNotNull null
            MultiTouchGestureEntry(
                id = obj.optString("id").ifBlank { "path_$index" },
                kind = MultiPointerGesture.PATH,
                fingerCount = strokes.size,
                action = decodeAction(obj.optString("action").ifBlank { null })
                    ?: GestureAction.None,
                pathStrokes = strokes,
            )
        }
    }.getOrDefault(emptyList())

    /** 完整动作编码：`类型 id + 动作正文`。 */
    private fun encodeAction(action: GestureAction): String =
        "${action.type.id}\u001F${QuickLauncherItemCodec.encodeActionBody(action)}"

    private fun decodeAction(raw: Any?): GestureAction? = when (raw) {
        is String -> decodeActionString(raw)
        is Int -> gestureActionFromTypeId(raw)
        else -> null
    }

    private fun decodeActionString(raw: String): GestureAction {
        if (raw.isBlank()) return GestureAction.None
        val separator = raw.indexOf('\u001F')
        if (separator < 0) {
            return gestureActionFromTypeId(raw.toIntOrNull() ?: 0)
        }
        val type = GestureActionType.fromId(raw.substring(0, separator).toIntOrNull() ?: 0)
        return QuickLauncherItemCodec.decodeActionBody(type, raw.substring(separator + 1))
            ?: GestureAction.None
    }

    private companion object {
        const val PREFS_NAME = "multitouch_gesture_settings"
        const val KEY_ENABLED = "enabled"
        const val KEY_ENTRIES = "gesture_entries"
        const val KEY_DEFAULTS_MERGED = "defaults_merged"
        const val KEY_PROTOCOL = "touch_protocol"
        const val KEY_DEVICE_PATH = "touch_device_path"
        const val KEY_KEYBOARD_BEHAVIOR = "keyboard_behavior"
        const val KEY_AVOID_TRIGGER_EDGES = "avoid_trigger_edges"
        const val KEY_EDGE_AVOID_WIDTH_MM = "edge_avoid_width_mm"
    }
}

fun gestureActionFromTypeId(id: Int): GestureAction = when (GestureActionType.fromId(id)) {
    GestureActionType.BACK -> GestureAction.Back
    GestureActionType.HOME -> GestureAction.Home
    GestureActionType.RECENTS -> GestureAction.Recents
    GestureActionType.PREVIOUS_APP -> GestureAction.PreviousApp
    GestureActionType.SCREENSHOT -> GestureAction.Screenshot
    GestureActionType.LOCK_SCREEN -> GestureAction.LockScreen
    GestureActionType.OPEN_NOTIFICATIONS -> GestureAction.OpenNotifications
    GestureActionType.READ_LATEST_MESSAGE -> GestureAction.ReadLatestMessage
    GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW -> GestureAction.ReadLatestMessageInSmallWindow
    GestureActionType.CLEAR_NOTIFICATIONS -> GestureAction.ClearNotifications
    GestureActionType.OPEN_QUICK_SETTINGS -> GestureAction.OpenQuickSettings
    else -> GestureAction.None
}

/** 路径草稿的导航编码：轨迹之间 `|`，点之间 `;`，坐标 `x,y`。 */
fun encodePathStrokes(strokes: List<PathStroke>): String =
    strokes.joinToString("|") { stroke ->
        stroke.points.joinToString(";") { point -> "${point.x},${point.y}" }
    }

fun decodePathStrokes(raw: String): List<PathStroke> {
    if (raw.isBlank()) return emptyList()
    return raw.split('|').mapNotNull { strokeRaw ->
        val points = strokeRaw.split(';').mapNotNull { item ->
            val separator = item.indexOf(',')
            if (separator <= 0) return@mapNotNull null
            val x = item.substring(0, separator).toFloatOrNull() ?: return@mapNotNull null
            val y = item.substring(separator + 1).toFloatOrNull() ?: return@mapNotNull null
            PathPoint(x, y)
        }
        if (points.size < 2) null else PathStroke(points)
    }
}
