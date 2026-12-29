package com.slideindex.app.duallauncher

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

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

    internal fun encodeSets(sets: List<DualRingGearSet>): String {
        val arr = JSONArray()
        sets.forEach { set ->
            arr.put(
                JSONObject().apply {
                    put("id", set.id)
                    put("name", set.name)
                    put("outer", encodeSlots(set.outerSlots))
                    put("inner", encodeSlots(set.innerSlots))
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
                    add(
                        DualRingGearSet(
                            id = id,
                            name = obj.optString("name").ifBlank { id },
                            outerSlots = decodeSlots(obj.optJSONArray("outer")),
                            innerSlots = decodeSlots(obj.optJSONArray("inner")),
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
