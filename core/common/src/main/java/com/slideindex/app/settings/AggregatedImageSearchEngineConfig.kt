package com.slideindex.app.settings

import kotlinx.serialization.Serializable

/*
 * 聚合图片搜索的条目配置。与 [SearchEngineConfig] 同批下沉到 `:core:common`，理由见该文件头部。
 */

@Serializable
data class AggregatedImageSearchEngineConfig(
    val engineId: String,
    val sortOrder: Int = 0,
    val showInPanel: Boolean = true,
    /** When true, search starts when the panel opens; otherwise only after the user selects the tab. */
    val preloadOnOpen: Boolean = true,
    /** 可选自定义图标；与文字搜索引擎复用同一套 iconType / path / app package / text 字段。 */
    val iconType: SearchIconType = SearchIconType.OTHER,
    val iconPath: String? = null,
    val iconSourcePackage: String? = null,
    val textIcon: String? = null,
) {
    fun hasCustomIcon(): Boolean =
        iconType != SearchIconType.OTHER ||
            !iconPath.isNullOrBlank() ||
            !iconSourcePackage.isNullOrBlank() ||
            !textIcon.isNullOrBlank()
}

/**
 * 面板/预加载筛选是纯投影，与存储编解码无关，因此放在模型旁边，
 * 供 `:core:search` 的 `toPanelImageSearchEngines()` / `toPreloadImageSearchEngines()` 直接使用。
 */
fun List<AggregatedImageSearchEngineConfig>.panelConfigs(): List<AggregatedImageSearchEngineConfig> =
    filter { it.showInPanel }.sortedBy { it.sortOrder }

fun List<AggregatedImageSearchEngineConfig>.preloadPanelConfigs(): List<AggregatedImageSearchEngineConfig> =
    panelConfigs().filter { it.preloadOnOpen }
