package com.slideindex.app.settings

import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.CloudStorageConfigCodec
import com.slideindex.app.cloudstorage.CloudStorageSettings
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
    private suspend fun edit(transform: (CloudStorageSettings) -> CloudStorageSettings): Result<Unit> =
        editor.edit { prefs ->
            val current = CloudStorageConfigCodec.decode(
                prefs[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON],
            )
            prefs[SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON] =
                CloudStorageConfigCodec.encode(transform(current))
        }

    /** 新增或按 id 覆盖；新配置如果还没有当前选中项，会自动被选为当前项。 */
    suspend fun upsert(config: CloudStorageConfig): Result<Unit> = edit { current ->
        current.copy(
            configs = current.configs.filterNot { it.id == config.id } + config,
            activeConfigId = current.activeConfigId ?: config.id,
        )
    }

    /** 保存编辑页结果；[makeActive] 为 true 时在同一次原子 edit 内同时切换当前配置。 */
    suspend fun saveAndSetActive(
        config: CloudStorageConfig,
        makeActive: Boolean,
    ): Result<Unit> = edit { current ->
        current.copy(
            configs = current.configs.filterNot { it.id == config.id } + config,
            activeConfigId = if (makeActive) config.id else (current.activeConfigId ?: config.id),
        )
    }

    suspend fun remove(configId: String): Result<Unit> = edit { current ->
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

    suspend fun setActive(configId: String): Result<Unit> = edit { current ->
        if (current.configs.none { it.id == configId }) current
        else current.copy(activeConfigId = configId)
    }

    /** 保留份数：小于等于 0 表示不限制（与 [CloudStorageSettings.hasRetentionLimit] 一致）。 */
    suspend fun setRetentionCount(count: Int): Result<Unit> = edit { current ->
        current.copy(retentionCount = count.coerceIn(0, CloudStorageSettings.MAX_RETENTION_COUNT))
    }
}
