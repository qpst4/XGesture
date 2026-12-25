package com.slideindex.app.settings

import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.S3StorageConfig
import com.slideindex.app.cloudstorage.WebDavStorageConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 云存储配置的二维码文本。
 *
 * 只用于“把一套自建存储配置从一台设备带到另一台”：不写 `id`，导入时沿用当前编辑页的
 * `configId`，避免覆盖/重复远端账号。导入兼容 ClipShare 导出的 WebDAV JSON
 * （字段 `server / username / password / baseDir / displayName / userAgent`）；
 * S3 同时接受 `endpoint|endPoint`、`bucket|bucketName`，其余字段与我们的配置对齐。
 *
 * 二维码里包含明文凭据，UI 必须提示不要公开分享。
 */
object CloudStorageConfigQrCodec {

    private const val VERSION = 1

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(config: CloudStorageConfig): String = buildJsonObject {
        put("v", VERSION)
        put("displayName", config.displayName)
        put("baseDir", config.baseDir)
        when (config) {
            is WebDavStorageConfig -> {
                put("type", "webdav")
                put("server", config.server)
                put("username", config.username)
                put("password", config.password)
                config.userAgent?.let { put("userAgent", it) }
            }

            is S3StorageConfig -> {
                put("type", "s3")
                put("endpoint", config.endpoint)
                put("accessKey", config.accessKey)
                put("secretKey", config.secretKey)
                put("bucket", config.bucket)
                config.region?.let { put("region", it) }
                put("pathStyle", config.pathStyle)
                config.userAgent?.let { put("userAgent", it) }
            }
        }
    }.toString()

    /**
     * 解析二维码文本；不是可识别的存储配置时返回 null。
     *
     * [id] 为导入后这条配置使用的 id（编辑页的稳定 id）。
     */
    fun decode(raw: String, id: String): CloudStorageConfig? {
        val obj = runCatching {
            json.parseToJsonElement(raw) as? JsonObject
        }.getOrNull() ?: return null

        return decodeWebDav(obj, id) ?: decodeS3(obj, id)
    }

    private fun decodeWebDav(obj: JsonObject, id: String): CloudStorageConfig? {
        val server = obj.string("server")?.takeIf { it.isNotBlank() } ?: return null
        val username = obj.string("username")?.takeIf { it.isNotBlank() } ?: return null
        val password = obj.string("password")?.takeIf { it.isNotBlank() } ?: return null
        return WebDavStorageConfig(
            id = id,
            displayName = obj.string("displayName").orEmpty().ifBlank { "WebDAV" },
            baseDir = obj.string("baseDir").orEmpty().ifBlank { DEFAULT_BASE_DIR },
            server = server,
            username = username,
            password = password,
            userAgent = obj.string("userAgent")?.takeIf { it.isNotBlank() },
        )
    }

    private fun decodeS3(obj: JsonObject, id: String): CloudStorageConfig? {
        val endpoint = obj.string("endpoint")
            ?: obj.string("endPoint")
            ?: return null
        if (endpoint.isBlank()) return null
        val accessKey = obj.string("accessKey")?.takeIf { it.isNotBlank() } ?: return null
        val secretKey = obj.string("secretKey")?.takeIf { it.isNotBlank() } ?: return null
        val bucket = obj.string("bucket") ?: obj.string("bucketName") ?: return null
        if (bucket.isBlank()) return null
        return S3StorageConfig(
            id = id,
            displayName = obj.string("displayName").orEmpty().ifBlank { "S3" },
            baseDir = obj.string("baseDir").orEmpty().ifBlank { DEFAULT_BASE_DIR },
            endpoint = endpoint,
            accessKey = accessKey,
            secretKey = secretKey,
            bucket = bucket,
            region = obj.string("region")?.takeIf { it.isNotBlank() },
            pathStyle = obj.bool("pathStyle") ?: false,
            userAgent = obj.string("userAgent")?.takeIf { it.isNotBlank() },
        )
    }

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean? =
        (get(key) as? JsonPrimitive)?.booleanOrNull

    private const val DEFAULT_BASE_DIR = "/cebian"
}
