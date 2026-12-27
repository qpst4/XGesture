package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.CloudStorageConfigCodec
import com.slideindex.app.cloudstorage.CloudStorageSettings
import com.slideindex.app.diagnostic.CloudStorageTrace
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 云存储配置的读写入口。
 *
 * 持久化落在 DataStore 的一个字符串键上（见 [SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON]），
 * 因此它会随 `settings.json` 一起被本地备份带走、也能被恢复回来；
 * 这里只负责"JSON ↔ 领域模型"和配置列表的增删改，协议细节全在 `:core:cloud-storage`。
 *
 * 多进程说明：`SettingsPreferencesEditor` 用的是 MultiProcessDataStore，
 * `:overlay` 进程也能读到同一份配置。
 */
@Singleton
class CloudStorageConfigRepository @Inject constructor(
    private val editor: SettingsPreferencesEditor,
    @ApplicationContext private val context: Context,
) {
    val settings: Flow<CloudStorageSettings> = editor.cloudStorageSettingsJson
        .map(CloudStorageConfigCodec::decode)

    suspend fun read(): CloudStorageSettings =
        CloudStorageConfigCodec.decode(editor.readRawPreferences()[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON])

    suspend fun save(settings: CloudStorageSettings): Result<Unit> = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON] = CloudStorageConfigCodec.encode(settings)
    }

    /**
     * 所有增删改都从同一次 DataStore edit 里读改写。
     *
     * 之前 upsert / setActive 各自 read() 再 save()，“保存 + 设为当前”由 UI 连续启动两个
     * 协程，可能互相覆盖或 setActive 看不到刚新增的配置（反馈 #9/#22：始终切不过去）。
     * DataStore 只保证单次 edit 原子，所以业务上的一个保存动作也必须落在同一次 edit。
     */
    private suspend fun edit(
        operation: String? = null,
        transform: (CloudStorageSettings) -> CloudStorageSettings,
    ): Result<Unit> {
        var before: CloudStorageSettings? = null
        var after: CloudStorageSettings? = null
        val result = editor.edit { prefs ->
            val current = CloudStorageConfigCodec.decode(
                prefs[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON],
            )
            before = current
            val next = transform(current)
            after = next
            prefs[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON] =
                CloudStorageConfigCodec.encode(next)
        }
        if (operation != null) {
            val failure = result.exceptionOrNull()
            CloudStorageTrace.record(
                context,
                buildString {
                    append(operation)
                    append(if (failure == null) " edit=ok" else " edit=fail")
                    append(" changed=").append(before != after)
                    append(" before=").append(describeConfigs(before))
                    append(" after=").append(describeConfigs(after))
                    if (failure != null) {
                        append(" error=").append(CloudStorageTrace.brief(failure))
                    }
                },
            )
        }
        return result
    }

    /** 诊断摘要：只放 id、类型、当前选中项和条数；名称/地址/账号/口令都不进日志。 */
    private fun describeConfigs(settings: CloudStorageSettings?): String {
        if (settings == null) return "none"
        val configs = settings.configs.joinToString(",") { config ->
            "${config.javaClass.simpleName}:${config.id}"
        }
        return "count=${settings.configs.size} configs=[$configs] active=${settings.activeConfigId ?: "-"}"
    }

    /** 新增或按 id 覆盖；新配置如果还没有当前选中项，会自动被选为当前项。 */
    suspend fun upsert(config: CloudStorageConfig): Result<Unit> = edit(
        "upsert id=${config.id} type=${config.javaClass.simpleName}",
    ) { current ->
        current.copy(
            configs = current.configs.filterNot { it.id == config.id } + config,
            activeConfigId = current.activeConfigId ?: config.id,
        )
    }

    /** 保存编辑页结果；[makeActive] 为 true 时在同一次原子 edit 内同时切换当前配置。 */
    suspend fun saveAndSetActive(
        config: CloudStorageConfig,
        makeActive: Boolean,
    ): Result<Unit> = edit(
        "saveAndSetActive id=${config.id} type=${config.javaClass.simpleName} makeActive=$makeActive",
    ) { current ->
        current.copy(
            configs = current.configs.filterNot { it.id == config.id } + config,
            activeConfigId = if (makeActive) config.id else (current.activeConfigId ?: config.id),
        )
    }

    suspend fun remove(configId: String): Result<Unit> {
        var missing = false
        val result = edit("remove id=$configId") { current ->
            if (current.configs.none { it.id == configId }) {
                missing = true
                current
            } else {
                val configs = current.configs.filterNot { it.id == configId }
                current.copy(
                    configs = configs,
                    activeConfigId = if (current.activeConfigId == configId) {
                        configs.firstOrNull()?.id
                    } else {
                        current.activeConfigId
                    },
                )
            }
        }
        // 以前找不到 id 也返回成功：界面正常返回、列表却没变，像“删除没反应”。
        // 现在明确失败（并留下上面的 edit changed=false + 下面这条日志），由调用方提示并导出诊断。
        if (result.isSuccess && missing) {
            CloudStorageTrace.record(context, "remove id=$configId NOT_FOUND")
            return Result.failure(IllegalStateException("Cloud storage configuration not found: $configId"))
        }
        return result
    }

    suspend fun setActive(configId: String): Result<Unit> = edit("setActive id=$configId") { current ->
        if (current.configs.none { it.id == configId }) current
        else current.copy(activeConfigId = configId)
    }

    /** 保留份数：小于等于 0 表示不限制（与 [CloudStorageSettings.hasRetentionLimit] 一致）。 */
    suspend fun setRetentionCount(count: Int): Result<Unit> = edit("setRetentionCount count=$count") { current ->
        current.copy(retentionCount = count.coerceIn(0, CloudStorageSettings.MAX_RETENTION_COUNT))
    }
}
