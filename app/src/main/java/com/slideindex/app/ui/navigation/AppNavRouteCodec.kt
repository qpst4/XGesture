package com.slideindex.app.ui.navigation

import java.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 把任意已编入设置搜索索引的 [AppNavKey] 放进一条 Intent 路由，供浮层/中转 Activity
 * 拉起对应设置页。
 *
 * 只用于应用内部深链，不做外部 URL 兼容；Base64Url 避免 JSON 里的引号、冒号进入路由串。
 */
object AppNavRouteCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(key: AppNavKey): String {
        val raw = json.encodeToString(AppNavKey.serializer(), key)
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toByteArray(Charsets.UTF_8))
    }

    fun decode(encoded: String): AppNavKey? = runCatching {
        val raw = Base64.getUrlDecoder().decode(encoded).toString(Charsets.UTF_8)
        json.decodeFromString(AppNavKey.serializer(), raw)
    }.getOrNull()
}
