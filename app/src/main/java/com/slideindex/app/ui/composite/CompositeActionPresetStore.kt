package com.slideindex.app.ui.composite

import android.content.Context
import com.slideindex.app.gesture.GestureAction
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 可命名保存的组合动作（动作选择器里选中后以内联快照绑定）。 */
data class CompositeActionPreset(
    val id: String,
    val name: String,
    val actions: List<GestureAction>,
)

/**
 * 组合动作库存储。
 *
 * 用独立 SharedPreferences 存 JSON；动作本身复用 Composite 的 payload 编码，
 * 不引入新的序列化格式。
 */
object CompositeActionPresetStore {

    internal const val PREFS = "composite_action_presets"
    private const val KEY = "presets"

    /**
     * 组合库数据代次：任何写操作后 +1。
     *
     * 条目里只存 `presetId`，名字是渲染时现查库的；而面板标签 / 图标都带缓存
     * （见 `QuickLauncherOverlayController.quickLauncherItemCacheKey`）。
     * 缓存键必须带上这一代次，否则改了组合名之后面板上还是旧字。
     * 做法与 `MacroStore.revision` 一致。
     */
    @Volatile
    var revision: Int = 0
        private set

    fun newId(): String = UUID.randomUUID().toString()

    /** 按 id 取一条；id 为空或已删除时返回 null（调用方负责给失效文案）。 */
    fun byId(context: Context, id: String): CompositeActionPreset? =
        if (id.isBlank()) null else load(context).firstOrNull { it.id == id }

    fun load(context: Context): List<CompositeActionPreset> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name")
                    val payload = obj.optString("actions")
                    add(
                        CompositeActionPreset(
                            id = id,
                            name = name,
                            actions = GestureAction.Composite.parse(payload).actions,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(context: Context, preset: CompositeActionPreset) {
        val next = load(context).filterNot { it.id == preset.id } + preset
        save(context, next)
    }

    fun delete(context: Context, id: String) {
        save(context, load(context).filterNot { it.id == id })
    }

    fun save(context: Context, presets: List<CompositeActionPreset>) {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(
                JSONObject()
                    .put("id", preset.id)
                    .put("name", preset.name)
                    .put("actions", GestureAction.Composite(preset.actions).payload),
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
        revision++
    }

    /**
     * 备份恢复后调用。
     *
     * 恢复走的是 `SharedPreferencesBackupCodec` 直接整份写 prefs，不经过 [save]，
     * 所以必须补一次代次自增，否则面板上的组合名 / 图标还是旧值。
     */
    fun refreshAfterImport() {
        revision++
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
