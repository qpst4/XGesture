package com.slideindex.app.overlay.history

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.slideindex.app.overlay.share.ShareSheetLauncher
import com.slideindex.app.overlay.share.ShareSheetPayload
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 闪念富笔记（图文/语音）的 Markdown 导出与分享（issue #132）。
 *
 * - 纯文本 / 无附件：直接生成 `.md` 文件并分享（`text/markdown`）。
 * - 含图片或语音附件：打包为 `.zip`（内含 `note.md` 与 `assets/`），
 *   `note.md` 内使用相对路径引用，避免接收方裂图或音频失效。
 */
internal object StashRichShare {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SHARE_CACHE_DIR = "float_ball_share"

    fun shareAsync(
        context: Context,
        text: String,
        imageFileNames: List<String>,
        loadBitmap: (String) -> Bitmap?,
        audioFiles: List<File> = emptyList(),
        dismissSource: (() -> Unit)?,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val images = imageFileNames.mapNotNull { name ->
                runCatching { loadBitmap(name) }.getOrNull()
            }
            val validAudios = audioFiles.filter { it.isFile && it.length() > 0L }
            val shareResult = try {
                if (images.isEmpty() && validAudios.isEmpty()) {
                    val md = buildMarkdown(text, emptyList(), emptyList())
                    val uri = writeMarkdownFile(appContext, md)
                    uri to "text/markdown"
                } else {
                    val imagePaths = images.indices.map { "assets/image_${it + 1}.png" }
                    val audioPaths = validAudios.mapIndexed { index, f ->
                        val ext = f.extension.lowercase(Locale.US).ifBlank { "m4a" }
                        "assets/voice_${index + 1}.$ext"
                    }
                    val md = buildMarkdown(text, imagePaths, audioPaths)
                    val uri = writeZipBundle(appContext, md, images, imagePaths, validAudios, audioPaths)
                    uri to "application/zip"
                }
            } catch (_: Throwable) {
                null
            } finally {
                images.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
            }
            withContext(Dispatchers.Main.immediate) {
                if (shareResult != null) {
                    ShareSheetLauncher.share(
                        context = appContext,
                        payload = ShareSheetPayload.Files(
                            uris = listOf(shareResult.first),
                            mimeType = shareResult.second,
                        ),
                        dismissSource = dismissSource,
                    )
                } else if (text.isNotBlank()) {
                    ShareSheetLauncher.share(
                        context = appContext,
                        payload = ShareSheetPayload.Text(text),
                        dismissSource = dismissSource,
                    )
                }
            }
        }
    }

    internal fun buildMarkdown(
        text: String,
        relativeImagePaths: List<String>,
        relativeAudioPaths: List<String> = emptyList(),
    ): String = buildString {
        val body = text.trim()
        if (body.isNotEmpty()) {
            append(body)
        }
        if (relativeImagePaths.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            relativeImagePaths.forEachIndexed { index, path ->
                append("![image ")
                append(index + 1)
                append("](")
                append(path)
                append(")\n")
            }
        }
        if (relativeAudioPaths.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            relativeAudioPaths.forEachIndexed { index, path ->
                append("[audio ")
                append(index + 1)
                append("](")
                append(path)
                append(")\n")
                append("<audio controls src=\"")
                append(path)
                append("\"></audio>\n")
            }
        }
    }.ifEmpty { "" }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun writeMarkdownFile(context: Context, markdown: String): Uri {
        val dir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "note_${stamp()}.md")
        file.writeText(markdown, Charsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun writeZipBundle(
        context: Context,
        markdown: String,
        images: List<Bitmap>,
        relativeImagePaths: List<String>,
        audios: List<File>,
        relativeAudioPaths: List<String>,
    ): Uri {
        val dir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "note_${stamp()}.zip")
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("note.md"))
            zip.write(markdown.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            images.forEachIndexed { index, bitmap ->
                val buffer = ByteArrayOutputStream()
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer)) { "png compress failed" }
                zip.putNextEntry(ZipEntry(relativeImagePaths[index]))
                zip.write(buffer.toByteArray())
                zip.closeEntry()
            }

            audios.forEachIndexed { index, audioFile ->
                zip.putNextEntry(ZipEntry(relativeAudioPaths[index]))
                audioFile.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
