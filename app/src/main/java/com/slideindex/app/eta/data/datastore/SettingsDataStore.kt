package com.slideindex.app.eta.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.slideindex.app.eta.data.model.Settings
import com.slideindex.app.settings.DataStorePreferencesBackupCodec
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Eta 模型提供商子系统使用的持久化键值。
 *
 * 这里保留 Eta `SettingsDataStore` 中与模型提供商选择、模型目录版本有关的部分：
 * 选中的 Provider / Model、按 Provider 记忆的 Model、官方模型目录 revision。
 * Eta 中与 Agent 对话、外观、语音等无关设置不在本应用范围。
 */
internal object SettingsDataStore {
    private const val STORE_NAME = "eta_provider_settings"
    private val SELECTED_PROVIDER_ID = stringPreferencesKey("selected_provider_id")
    private val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
    private val OFFICIAL_MODEL_CATALOG_REVISION = intPreferencesKey("official_model_catalog_revision")
    private const val SELECTED_MODEL_BY_PROVIDER_PREFIX = "selected_model_id_by_provider."
    private const val MODULE_PROVIDER_PREFIX = "module_provider_id."
    private const val MODULE_MODEL_PREFIX = "module_model_id."

    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = STORE_NAME)

    @Volatile
    private lateinit var dataStore: DataStore<Preferences>

    @Volatile
    private var cachedSettings: Settings? = null

    fun init(context: Context) {
        if (!::dataStore.isInitialized) {
            dataStore = context.applicationContext.dataStore
        }
    }

    fun cachedSettingsOrNull(): Settings? = cachedSettings

    fun settingsFlow(): Flow<Settings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw cause
                }
            }
            .map { preferences -> preferences.toSettings().also { cachedSettings = it } }
    }

    suspend fun settings(): Settings = settingsFlow().first()

    suspend fun officialModelCatalogRevision(): Int {
        ensureInitialized()
        return dataStore.data.first()[OFFICIAL_MODEL_CATALOG_REVISION] ?: 0
    }

    suspend fun setOfficialModelCatalogRevision(revision: Int) {
        ensureInitialized()
        dataStore.edit { preferences ->
            preferences[OFFICIAL_MODEL_CATALOG_REVISION] = revision
        }
    }

    fun selectedProviderIdFlow(): Flow<String?> =
        settingsFlow().map { it.selectedProviderId }

    suspend fun exportBackupJson(): String? {
        ensureInitialized()
        val preferences = dataStore.data.first()
        if (preferences.asMap().isEmpty()) return null
        return DataStorePreferencesBackupCodec.export(preferences)
    }

    suspend fun importBackupJson(raw: String) {
        ensureInitialized()
        DataStorePreferencesBackupCodec.import(dataStore, raw)
        cachedSettings = null
    }

    fun selectedModelIdFlow(): Flow<String?> =
        settingsFlow().map { it.selectedModelId }

    data class ModuleSelection(
        val providerId: String,
        val modelId: String,
    )

    /** 功能模块的显式模型绑定；null 表示跟随全局默认模型。 */
    fun moduleSelectionFlow(moduleKey: String): Flow<ModuleSelection?> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw cause
                }
            }
            .map { preferences ->
                val providerId = preferences[moduleProviderKey(moduleKey)]
                val modelId = preferences[moduleModelKey(moduleKey)]
                if (providerId.isNullOrBlank() || modelId.isNullOrBlank()) {
                    null
                } else {
                    ModuleSelection(providerId = providerId, modelId = modelId)
                }
            }
    }

    suspend fun moduleSelection(moduleKey: String): ModuleSelection? {
        ensureInitialized()
        return moduleSelectionFlow(moduleKey).first()
    }

    suspend fun setModuleSelection(moduleKey: String, providerId: String, modelId: String) {
        ensureInitialized()
        dataStore.edit { preferences ->
            preferences[moduleProviderKey(moduleKey)] = providerId
            preferences[moduleModelKey(moduleKey)] = modelId
        }
    }

    suspend fun clearModuleSelection(moduleKey: String) {
        ensureInitialized()
        dataStore.edit { preferences ->
            preferences.remove(moduleProviderKey(moduleKey))
            preferences.remove(moduleModelKey(moduleKey))
        }
    }

    suspend fun selectedModelIdForProvider(providerId: String): String? {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw cause
                }
            }
            .map { prefs -> prefs[selectedModelByProviderKey(providerId)] }
            .first()
    }

    suspend fun setSelectedProviderId(id: String?) {
        updateSettings { it.copy(selectedProviderId = id) }
    }

    suspend fun setSelectedModelId(id: String?) {
        updateSettings { it.copy(selectedModelId = id) }
    }

    suspend fun setSelection(providerId: String?, modelId: String?) {
        ensureInitialized()
        dataStore.edit { prefs ->
            val previousProviderId = prefs[SELECTED_PROVIDER_ID]
            val previousModelId = prefs[SELECTED_MODEL_ID]
            if (previousProviderId != null && previousModelId != null) {
                prefs[selectedModelByProviderKey(previousProviderId)] = previousModelId
            }

            prefs.putOrRemove(SELECTED_PROVIDER_ID, providerId)
            prefs.putOrRemove(SELECTED_MODEL_ID, modelId)
            if (providerId != null && modelId != null) {
                prefs[selectedModelByProviderKey(providerId)] = modelId
            }
        }
    }

    suspend fun clearSelectedModelIdForProvider(providerId: String) {
        ensureInitialized()
        dataStore.edit { prefs ->
            prefs.remove(selectedModelByProviderKey(providerId))
        }
    }

    private suspend fun updateSettings(transform: (Settings) -> Settings) {
        ensureInitialized()
        dataStore.edit { prefs ->
            val current = prefs.toSettings()
            val updated = transform(current)
            prefs.putOrRemove(SELECTED_PROVIDER_ID, updated.selectedProviderId)
            prefs.putOrRemove(SELECTED_MODEL_ID, updated.selectedModelId)
        }
    }

    private fun ensureInitialized() {
        check(::dataStore.isInitialized) {
            "SettingsDataStore.init(context) must be called in Application.onCreate()"
        }
    }

    private fun selectedModelByProviderKey(providerId: String): Preferences.Key<String> =
        stringPreferencesKey("$SELECTED_MODEL_BY_PROVIDER_PREFIX$providerId")

    private fun moduleProviderKey(moduleKey: String): Preferences.Key<String> =
        stringPreferencesKey("$MODULE_PROVIDER_PREFIX$moduleKey")

    private fun moduleModelKey(moduleKey: String): Preferences.Key<String> =
        stringPreferencesKey("$MODULE_MODEL_PREFIX$moduleKey")

    private fun MutablePreferences.putOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value.isNullOrBlank()) {
            remove(key)
        } else {
            this[key] = value
        }
    }

    private fun Preferences.toSettings(): Settings = Settings(
        selectedProviderId = this[SELECTED_PROVIDER_ID],
        selectedModelId = this[SELECTED_MODEL_ID],
    )
}
