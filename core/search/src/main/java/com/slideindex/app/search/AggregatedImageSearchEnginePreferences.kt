package com.slideindex.app.search

import com.slideindex.app.settings.AggregatedImageSearchEngineConfig
import com.slideindex.app.settings.panelConfigs
import com.slideindex.app.settings.preloadPanelConfigs

fun List<AggregatedImageSearchEngineConfig>.toPanelImageSearchEngines(): List<ImageSearchEngine> =
    panelConfigs()
        .mapNotNull { config -> ImageSearchEngine.entries.find { it.name == config.engineId } }

fun List<AggregatedImageSearchEngineConfig>.toPreloadImageSearchEngines(): List<ImageSearchEngine> =
    preloadPanelConfigs()
        .mapNotNull { config -> ImageSearchEngine.entries.find { it.name == config.engineId } }
