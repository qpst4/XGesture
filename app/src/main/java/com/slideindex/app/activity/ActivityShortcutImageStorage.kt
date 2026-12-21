package com.slideindex.app.activity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.slideindex.app.util.ImageDecodeGuard
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * 应用内直达图片的本地副本。
 *
 * 选图器返回的 content URI 只是临时授权，不能作为长期存储地址。保存时把原始字节复制到
 * filesDir 下的专用目录，配置里只保存由快捷方式 id 推导出的稳定内部 URI：
 * - 同一 id 换图时覆盖同一文件，已经写进快速启动器 / 手势的引用不会指向旧文件；
 * - 路径相对 filesDir 推导，不保存绝对路径，换设备或换用户后仍可还原。
 */
object ActivityShortcutImageStorage {
    private const val DIR = "shortcut_images"
    private const val FILE_SUFFIX = ".img"
    private val TOKEN_PATTERN = Regex("[0-9a-f]{64}")
    private val HEX = "0123456789abcdef".toCharArray()

    fun storedUriForShortcut(shortcutId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(shortcutId.toByteArray(Charsets.UTF_8))
        return ActivityShortcutImageSupport.storedImageUri(hex(digest))
    }

    /** 只解析本存储自己生成的 URI，非法 token 和目录穿越一律返回 null。 */
    fun resolveFile(context: Context, uri: String): File? {
        val token = ActivityShortcutImageSupport.storedImageToken(uri) ?: return null
        if (!TOKEN_PATTERN.matches(token)) return null
        return File(File(context.filesDir, DIR), "$token$FILE_SUFFIX")
    }

    fun loadBitmap(
        context: Context,
        uri: String,
        maxSidePx: Int = ImageDecodeGuard.MAX_DISPLAY_SIDE_PX,
    ): Bitmap? {
        val file = resolveFile(context, uri)?.takeIf { it.isFile } ?: return null
        return ImageDecodeGuard.decodeFile(file.absolutePath, maxSidePx)
    }

    /**
     * 把外部 URI 的字节复制成该快捷方式的稳定副本。
     *
     * 先写入同目录临时文件并校验可解码，再原子替换目标文件；任一步失败都保持旧副本不动。
     * 成功返回内部 URI，失败返回 null。
     */
    fun importFromUri(context: Context, sourceUri: Uri, shortcutId: String): String? {
        val storedUri = storedUriForShortcut(shortcutId)
        val target = resolveFile(context, storedUri) ?: return null
        val dir = target.parentFile ?: return null
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val temp = try {
            File.createTempFile("incoming-", ".tmp", dir)
        } catch (_: IOException) {
            return null
        }
        return try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            input.use { source ->
                temp.outputStream().use { output -> source.copyTo(output) }
            }
            if (temp.length() <= 0L || !hasImageBounds(temp)) return null
            replaceFile(temp, target)
            storedUri
        } catch (_: Exception) {
            null
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun hasImageBounds(file: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth > 0 && options.outHeight > 0
    }

    private fun replaceFile(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun hex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { index, byte ->
            val value = byte.toInt() and 0xff
            out[index * 2] = HEX[value ushr 4]
            out[index * 2 + 1] = HEX[value and 0x0f]
        }
        return String(out)
    }
}
