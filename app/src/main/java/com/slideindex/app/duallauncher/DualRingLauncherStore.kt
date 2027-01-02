package com.slideindex.app.duallauncher

import android.content.Context
import android.content.SharedPreferences
import com.slideindex.app.gesture.GestureActionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class DualRingRing(val id: String) {
    OUTER("outer"),
    INNER("inner"),
    ;

    companion object {
        fun fromId(raw: String?): DualRingRing? = entries.firstOrNull { it.id == raw }
    }
}

data class DualRingSlot(
    val label: String,
    val actionTypeId: Int,
    val actionPayload: String = "",
)

data class DualRingGearSet(
    val id: String,
    val name: String,
    val outerSlots: List<DualRingSlot> = emptyList(),
    val innerSlots: List<DualRingSlot> = emptyList(),
    /**
     * 是否已经由用户配置过槽位。
     *
     * 旧版本没有槽位编辑入口，空列表表示“此组尚未配置”，悬浮窗应继续显示内置默认槽位；
     * 配过之后允许把某一环清空，不能再把空列表误判为未配置。
     */
    val slotsConfigured: Boolean = false,
)

data class DualRingConfig(
    val shape: DualRingShape = DualRingShape.GEAR,
    val dpiIndependent: Boolean = true,
    val activeSetId: String = "default",
    val sets: List<DualRingGearSet> = listOf(DualRingGearSet(id = "default", name = "Default")),
) {
    fun activeSet(): DualRingGearSet =
        sets.firstOrNull { it.id == activeSetId } ?: sets.firstOrNull() ?: DualRingGearSet("default", "Default")
}

/**
 * 双环齿轮启动器配置持久化（支持多组 Gear Sets 与内外环全能动作槽位）。
 */
object DualRingLauncherStore {
    internal const val PREFS_NAME = "dual_ring_launcher_prefs"

    private const val KEY_SHAPE = "shape"
    private const val KEY_DPI_INDEPENDENT = "dpi_independent"
    private const val KEY_ACTIVE_SET_ID = "active_set_id"
    private const val KEY_SETS_JSON = "sets_json"

    private val _state = MutableStateFlow(DualRingConfig())
    val state: StateFlow<DualRingConfig> = _state.asStateFlow()

    private val defaultOuterSlots = listOf(
        DualRingSlot("Home", GestureActionType.HOME.id),
        DualRingSlot("Back", GestureActionType.BACK.id),
        DualRingSlot("Recents", GestureActionType.RECENTS.id),
        DualRingSlot("Search", GestureActionType.SEARCH_PANEL.id),
        DualRingSlot("A/V", GestureActionType.AV_CONTROL_CENTER.id),
        DualRingSlot("Quick", GestureActionType.QUICK_MENU.id),
    )

    private val defaultInnerSlots = listOf(
        DualRingSlot("Clip", GestureActionType.CLIPBOARD_PICK.id),
        DualRingSlot("Shot", GestureActionType.SCREENSHOT.id),
        DualRingSlot("DND", GestureActionType.TOGGLE_DND.id),
        DualRingSlot("Torch", GestureActionType.FLASHLIGHT.id),
    )

    @Volatile
    private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): DualRingConfig {
        if (!loaded) reload(context)
        return _state.value
    }

    fun reload(context: Context): DualRingConfig {
        val p = prefs(context)
        val shape = DualRingShape.fromId(p.getString(KEY_SHAPE, DualRingShape.GEAR.id))
        val dpiIndependent = p.getBoolean(KEY_DPI_INDEPENDENT, true)
        val activeId = p.getString(KEY_ACTIVE_SET_ID, "default").orEmpty().ifBlank { "default" }
        val sets = decodeSets(p.getString(KEY_SETS_JSON, null)).ifEmpty {
            listOf(DualRingGearSet(id = "default", name = "Default"))
        }
        val cfg = DualRingConfig(
            shape = shape,
            dpiIndependent = dpiIndependent,
            activeSetId = activeId,
            sets = sets,
        )
        loaded = true
        _state.value = cfg
        return cfg
    }

    fun update(context: Context, transform: (DualRingConfig) -> DualRingConfig): DualRingConfig {
        val next = transform(read(context))
        prefs(context).edit()
            .putString(KEY_SHAPE, next.shape.id)
            .putBoolean(KEY_DPI_INDEPENDENT, next.dpiIndependent)
            .putString(KEY_ACTIVE_SET_ID, next.activeSetId)
            .putString(KEY_SETS_JSON, encodeSets(next.sets))
            .apply()
        loaded = true
        _state.value = next
        return next
    }

    fun defaultSlots(ring: DualRingRing): List<DualRingSlot> =
        if (ring == DualRingRing.OUTER) defaultOuterSlots else defaultInnerSlots

    fun effectiveSlots(set: DualRingGearSet, ring: DualRingRing): List<DualRingSlot> =
        if (set.slotsConfigured) {
            if (ring == DualRingRing.OUTER) set.outerSlots else set.innerSlots
        } else {
            defaultSlots(ring)
        }

    fun updateActiveSet(
        context: Context,
        transform: (DualRingGearSet) -> DualRingGearSet,
    ): DualRingConfig = update(context) { config ->
        val active = config.activeSet()
        val updated = transform(active)
        config.copy(
            sets = config.sets.map { set -> if (set.id == active.id) updated else set },
        )
    }

    /**
     * 写入当前齿轮组某一环的槽位。`slot == null` 表示删除；`index == 当前槽位数` 表示追加。
     */
    fun setSlot(
        context: Context,
        ring: DualRingRing,
        index: Int,
        slot: DualRingSlot?,
    ): DualRingConfig = updateActiveSet(context) { set ->
        val outer = effectiveSlots(set, DualRingRing.OUTER).toMutableList()
        val inner = effectiveSlots(set, DualRingRing.INNER).toMutableList()
        val next = if (ring == DualRingRing.OUTER) outer else inner
        if (slot == null) {
            if (index in next.indices) next.removeAt(index)
        } else if (index in next.indices) {
            next[index] = slot
        } else if (index == next.size) {
            next.add(slot)
        }
        set.copy(
            outerSlots = outer,
            innerSlots = inner,
            slotsConfigured = true,
        )
    }

    internal fun encodeSets(sets: List<DualRingGearSet>): String {
        val arr = JSONArray()
        sets.forEach { set ->
            arr.put(
                JSONObject().apply {
                    put("id", set.id)
                    put("name", set.name)
                    put("outer", encodeSlots(set.outerSlots))
                    put("inner", encodeSlots(set.innerSlots))
                    put("configured", set.slotsConfigured)
                },
            )
        }
        return arr.toString()
    }

    internal fun decodeSets(raw: String?): List<DualRingGearSet> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    val outer = decodeSlots(obj.optJSONArray("outer"))
                    val inner = decodeSlots(obj.optJSONArray("inner"))
                    add(
                        DualRingGearSet(
                            id = id,
                            name = obj.optString("name").ifBlank { id },
                            outerSlots = outer,
                            innerSlots = inner,
                            slotsConfigured = obj.optBoolean(
                                "configured",
                                outer.isNotEmpty() || inner.isNotEmpty(),
                            ),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSlots(slots: List<DualRingSlot>): JSONArray =
        JSONArray().apply {
            slots.forEach { slot ->
                put(
                    JSONObject().apply {
                        put("label", slot.label)
                        put("typeId", slot.actionTypeId)
                        put("payload", slot.actionPayload)
                    },
                )
            }
        }

    private fun decodeSlots(arr: JSONArray?): List<DualRingSlot> {
        arr ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    DualRingSlot(
                        label = obj.optString("label"),
                        actionTypeId = obj.optInt("typeId", 7),
                        actionPayload = obj.optString("payload"),
                    ),
                )
            }
        }
    }
}
