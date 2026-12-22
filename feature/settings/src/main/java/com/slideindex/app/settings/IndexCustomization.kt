package com.slideindex.app.settings

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 应用索引里新增的自定义项目：显示的自定义名称/图标 + 点击后执行的任意动作。 */
@Serializable
data class CustomIndexItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val actionType: String,
    val payload: String = "",
    /** ActionIconKeyCodec 的 key；null = 用动作自带图标。 */
    val iconKey: String? = null,
)

/** 对某个桌面应用在应用索引里的显示覆盖：原名/原图标不改，只改索引这一处。 */
@Serializable
data class IndexAppOverride(
    val label: String? = null,
    val iconKey: String? = null,
)

@Serializable
data class IndexCustomization(
    val items: List<CustomIndexItem> = emptyList(),
    val appOverrides: Map<String, IndexAppOverride> = emptyMap(),
)

object IndexCustomizationCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun decode(raw: String?): IndexCustomization {
        if (raw.isNullOrBlank()) return IndexCustomization()
        return runCatching { json.decodeFromString<IndexCustomization>(raw) }.getOrDefault(IndexCustomization())
    }

    fun encode(value: IndexCustomization): String = json.encodeToString(value)
}
