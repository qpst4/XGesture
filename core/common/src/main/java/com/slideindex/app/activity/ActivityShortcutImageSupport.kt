package com.slideindex.app.activity

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class ImageSourceType {
    LOCAL,
    FILE,
    URL,
}

data class ImageShortcutConfig(
    val uri: String,
    val sourceType: ImageSourceType = ImageSourceType.LOCAL,
    val openInDialog: Boolean = true,
    val clickToDismiss: Boolean = true,
    val orientation: Int = 0, // 0: 默认, 1: 竖屏, 2: 横屏
)

object ActivityShortcutImageSupport {
    const val HOST_PACKAGE = "com.slideindex.app.image"
    private const val URI_PREFIX = "cebianimage:"
    private const val STORED_URI_PREFIX = "cebianlocal:"

    fun isImageShortcut(shortcut: ActivityShortcut): Boolean =
        shortcut.packageName == HOST_PACKAGE || shortcut.intentUris.any { isImageUri(it) }

    fun isImageUri(uri: String): Boolean = uri.startsWith(URI_PREFIX)

    /** 指向应用私有目录中图片副本的内部 URI；与外部 content/file/http URI 区分。 */
    fun isStoredImageUri(uri: String): Boolean = uri.startsWith(STORED_URI_PREFIX)

    fun storedImageToken(uri: String): String? =
        uri.takeIf { isStoredImageUri(it) }?.removePrefix(STORED_URI_PREFIX)

    fun storedImageUri(token: String): String = "$STORED_URI_PREFIX$token"

    fun encodeUri(config: ImageShortcutConfig): String {
        val encodedUri = URLEncoder.encode(config.uri, StandardCharsets.UTF_8.name())
        return "${URI_PREFIX}uri=$encodedUri&sourceType=${config.sourceType.name}&openInDialog=${config.openInDialog}&clickToDismiss=${config.clickToDismiss}&orientation=${config.orientation}"
    }

    fun decodeConfig(uri: String): ImageShortcutConfig? {
        if (!isImageUri(uri)) return null
        val query = uri.removePrefix(URI_PREFIX)
        val params = query.split('&').associate { param ->
            val idx = param.indexOf('=')
            if (idx != -1) {
                param.substring(0, idx) to param.substring(idx + 1)
            } else {
                param to ""
            }
        }
        val encodedUri = params["uri"] ?: return null
        val rawUri = runCatching { URLDecoder.decode(encodedUri, StandardCharsets.UTF_8.name()) }.getOrDefault(encodedUri)
        val sourceType = runCatching { ImageSourceType.valueOf(params["sourceType"].orEmpty()) }.getOrDefault(ImageSourceType.LOCAL)
        val openInDialog = params["openInDialog"]?.toBooleanStrictOrNull() ?: true
        val clickToDismiss = params["clickToDismiss"]?.toBooleanStrictOrNull() ?: true
        val orientation = params["orientation"]?.toIntOrNull() ?: 0
        return ImageShortcutConfig(
            uri = rawUri,
            sourceType = sourceType,
            openInDialog = openInDialog,
            clickToDismiss = clickToDismiss,
            orientation = orientation,
        )
    }

    fun configFrom(shortcut: ActivityShortcut): ImageShortcutConfig? {
        val uri = shortcut.intentUris.firstOrNull { isImageUri(it) } ?: return null
        return decodeConfig(uri)
    }

    fun toShortcut(
        label: String,
        config: ImageShortcutConfig,
        iconPath: String? = null,
        id: String = UUID.randomUUID().toString(),
    ): ActivityShortcut = ActivityShortcut(
        id = id,
        label = label,
        packageName = HOST_PACKAGE,
        activityClassName = "",
        shortcutId = id,
        intentUris = listOf(encodeUri(config)),
        iconPath = iconPath,
    )
}
