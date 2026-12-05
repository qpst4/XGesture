package com.slideindex.app.settings

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

object AggregatedImageSearchEnginePreferencesStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val listSerializer = ListSerializer(AggregatedImageSearchEngineConfig.serializer())

    fun encode(configs: List<AggregatedImageSearchEngineConfig>): String =
        json.encodeToString(listSerializer, configs.sortedBy { it.sortOrder })

    fun decode(raw: String?): List<AggregatedImageSearchEngineConfig> {
        if (raw.isNullOrBlank()) return AppSettings.defaultAggregatedImageSearchEngines()
        val stored = runCatching {
            json.decodeFromString(listSerializer, raw)
        }.getOrElse { emptyList() }
        return mergeWithCatalog(stored)
    }

    fun mergeWithCatalog(stored: List<AggregatedImageSearchEngineConfig>): List<AggregatedImageSearchEngineConfig> {
        val storedById = stored.associateBy { it.engineId }
        val knownIds = AppSettings.knownAggregatedImageSearchEngineIds.toSet()
        val orderedKnownIds = stored
            .filter { it.engineId in knownIds }
            .sortedBy { it.sortOrder }
            .map { it.engineId }
            .let { ordered ->
                val missing = AppSettings.knownAggregatedImageSearchEngineIds.filter { it !in ordered }
                ordered + missing
            }
        val mergedKnown = orderedKnownIds.mapIndexed { index, engineId ->
            storedById[engineId]?.copy(sortOrder = index)
                ?: AggregatedImageSearchEngineConfig(
                    engineId = engineId,
                    sortOrder = index,
                    showInPanel = true,
                    preloadOnOpen = true,
                )
        }
        val extras = stored
            .filter { it.engineId !in knownIds }
            .sortedBy { it.sortOrder }
            .mapIndexed { offset, config ->
                config.copy(sortOrder = mergedKnown.size + offset)
            }
        return mergedKnown + extras
    }

    /**
     * 纯投影已随模型下沉到 `:core:common`（`panelConfigs` / `preloadPanelConfigs` 扩展函数）。
     * 这里保留同名 API 只是为了不动调用方；新代码直接用扩展函数。
     */
    fun panelConfigs(configs: List<AggregatedImageSearchEngineConfig>): List<AggregatedImageSearchEngineConfig> =
        configs.panelConfigs()

    fun preloadConfigs(configs: List<AggregatedImageSearchEngineConfig>): List<AggregatedImageSearchEngineConfig> =
        configs.preloadPanelConfigs()
}
