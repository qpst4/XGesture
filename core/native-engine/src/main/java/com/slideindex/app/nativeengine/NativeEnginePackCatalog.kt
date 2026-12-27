package com.slideindex.app.nativeengine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NativeEnginePackCatalog(
    val version: Int = 1,
    val packs: List<NativeEnginePackEntry> = emptyList(),
) {
    // 同一节点只返回一次，加载时依赖在前，删除时反向处理。
    internal fun components(id: String): List<NativeEnginePackEntry> {
        val ordered = linkedMapOf<String, NativeEnginePackEntry>()
        val visiting = mutableSetOf<String>()
        fun visit(key: String) {
            if (key in ordered) return
            check(visiting.add(key)) { "cyclic_pack_dependency:$key" }
            val entry = packs.single { it.id == key }
            entry.dependencies.forEach(::visit)
            visiting.remove(key)
            ordered[key] = entry
        }
        visit(id)
        return ordered.values.toList()
    }

    internal fun roots(): List<NativeEnginePackEntry> {
        val dependencies = packs.flatMap { it.dependencies }.toSet()
        return packs.filterNot { it.id in dependencies }
    }
}

@Serializable
data class NativeEnginePackEntry(
    val id: String,
    val sizeBytes: Long,
    val url: String,
    val mirrorUrls: List<String> = emptyList(),
    val sha256: String,
    val packRevision: Int = 1,
    val displayVersion: String? = null,
    val minAppVersionCode: Int = 1,
    val libraries: List<String> = emptyList(),
    val assetPaths: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
)

@Singleton
class NativeEnginePackCatalogProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val catalog: NativeEnginePackCatalog by lazy {
        context.assets.open("native_engine_packs.json").bufferedReader().use { reader ->
            json.decodeFromString<NativeEnginePackCatalog>(reader.readText())
        }
    }

    fun findPack(packId: String): NativeEnginePackEntry? =
        catalog.packs.firstOrNull { it.id == packId }

    fun allPacks(): List<NativeEnginePackEntry> = catalog.roots()
}
