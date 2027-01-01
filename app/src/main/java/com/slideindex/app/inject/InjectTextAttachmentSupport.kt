package com.slideindex.app.inject

import androidx.compose.ui.graphics.asAndroidBitmap
import android.text.TextUtils
import android.graphics.Typeface
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.Path
import android.graphics.Paint
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragClipHelper
import com.slideindex.app.overlay.history.HistoryDragPreview
import com.slideindex.app.overlay.history.HistoryEntryDragHelper
import com.slideindex.app.clipboard.ClipboardForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlin.math.max

/** 图片 / 视频 / 文件附件：显示、缩略图、跨应用拖拽和分享的公共逻辑。 */
internal val InjectTextEntryType.isAttachment: Boolean
    get() = this == InjectTextEntryType.IMAGE ||
        this == InjectTextEntryType.VIDEO ||
        this == InjectTextEntryType.FILE

/** 文件类型的显示资源；文本类型保持原有的纯文本标签。 */
internal fun InjectTextEntryType.labelRes(): Int = when (this) {
    InjectTextEntryType.TEXT -> R.string.inject_text_type_text
    InjectTextEntryType.SHELL -> R.string.inject_text_type_shell
    InjectTextEntryType.AI -> R.string.inject_text_type_ai
    InjectTextEntryType.IMAGE -> R.string.inject_text_type_image
    InjectTextEntryType.VIDEO -> R.string.inject_text_type_video
    InjectTextEntryType.FILE -> R.string.inject_text_type_file
}

internal object InjectTextAttachments {
    /** 内置备份文件目录（位于 filesDir 下，随设置备份整目录打包）。 */
    const val INTERNAL_BACKUP_DIR = "inject_text_files"
    private const val INTERNAL_BACKUP_SCHEME = "xgfile"

    fun isInternalBackupPath(raw: String): Boolean =
        runCatching { Uri.parse(raw.trim()).scheme?.lowercase() == INTERNAL_BACKUP_SCHEME }
            .getOrDefault(false)

    /** 把内部备份 URI 解析成 filesDir/inject_text_files 下的真实文件。 */
    fun internalBackupFile(context: Context, raw: String): File? {
        val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() != INTERNAL_BACKUP_SCHEME) return null
        val segments = uri.pathSegments
        if (segments.isEmpty() || segments.any { it.isBlank() || it == "." || it == ".." }) return null
        val root = File(context.applicationContext.filesDir, INTERNAL_BACKUP_DIR)
        val target = File(root, segments.joinToString(File.separator))
        val rootPath = root.canonicalPath + File.separator
        return target.takeIf { it.canonicalPath.startsWith(rootPath) }
    }

    /** 选择文件或长按转换时，把源文件复制进内置备份目录，返回稳定的 xgfile:// URI。 */
    fun embedToInternalBackup(context: Context, rawPath: String): String? = runCatching {
        val raw = rawPath.trim()
        if (raw.isEmpty()) return null
        if (isInternalBackupPath(raw)) return raw
        val app = context.applicationContext
        val parsed = runCatching { Uri.parse(raw) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        val sourceName = when (scheme) {
            "content" -> queryDisplayName(app, parsed!!)
            "file" -> parsed?.path?.substringAfterLast('/')
            "xgfile" -> parsed?.lastPathSegment
            else -> File(raw).name
        }.orEmpty().ifBlank { fileNameFromPath(raw).ifBlank { "file" } }
        val safeName = sourceName.replace('/', '_').replace('\\', '_').trim().ifBlank { "file" }
        val id = java.util.UUID.randomUUID().toString()
        val root = File(app.filesDir, INTERNAL_BACKUP_DIR)
        val targetDir = File(root, id).apply { mkdirs() }
        val target = File(targetDir, safeName)
        val temp = File(targetDir, "$safeName.part")
        try {
            val input = when (scheme) {
                "content" -> app.contentResolver.openInputStream(parsed!!)
                "file" -> parsed?.path?.let { FileInputStream(File(it)) }
                else -> FileInputStream(File(raw))
            } ?: return null
            input.use { source ->
                temp.outputStream().use { out -> source.copyTo(out, DEFAULT_BUFFER_SIZE) }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            if (scheme == "content") {
                runCatching {
                    app.contentResolver.releasePersistableUriPermission(
                        parsed!!,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            "xgfile://inject/$id/${Uri.encode(safeName)}"
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            runCatching { targetDir.deleteRecursively() }
            throw t
        }
    }.getOrNull()

    /** 把内置 xgfile:// 路径还原成内置备份文件的真实绝对路径。 */
    fun restoreInternalBackupAbsolutePath(context: Context, raw: String): String? =
        internalBackupFile(context, raw)?.absolutePath

    /**
     * 附件条目内容里的路径行支持正则：例如 `/storage/.../本科阶段/.*.pdf`。
     * 保存时把这类模式按所在目录的真实文件名匹配，展开成多个实际文件路径；
     * 已经是真实存在的文件、内置 xgfile:// 或 content:// 路径原样保留。
     */
    fun expandPathPatterns(content: String): String {
        val lines = attachmentPaths(content)
        if (lines.isEmpty()) return content
        var changed = false
        val expanded = ArrayList<String>()
        for (raw in lines) {
            if (isInternalBackupPath(raw) || raw.startsWith("content://")) {
                expanded += raw
                continue
            }
            val localPath = if (raw.startsWith("file://")) {
                runCatching { Uri.parse(raw).path }.getOrNull() ?: raw
            } else {
                raw
            }
            if (File(localPath).exists()) {
                expanded += raw
                continue
            }
            val matches = runCatching { matchPathPattern(localPath.trim()) }
                .getOrDefault(emptyList())
            if (matches.isNotEmpty()) {
                expanded += matches
                changed = true
            } else {
                expanded += raw
            }
        }
        return if (changed) expanded.joinToString("\n") else content
    }

    /**
     * 把整条路径（含目录层级）当成正则，在最长已存在目录前缀下递归遍历文件匹配；
     * 例如 `/storage/.../证书材料/[^\/]+/.*.pdf`。目录里用到的正则也能生效。
     */
    private fun matchPathPattern(pattern: String): List<String> {
        if (pattern.isBlank()) return emptyList()
        val regex = runCatching { Regex(pattern) }.getOrNull() ?: return emptyList()
        var rootPath = pattern.trimEnd('/')
        if (rootPath.contains('/')) rootPath = rootPath.substringBeforeLast('/')
        while (rootPath.isNotEmpty() && !File(rootPath).isDirectory) {
            if (!rootPath.contains('/')) break
            rootPath = rootPath.substringBeforeLast('/', missingDelimiterValue = "")
        }
        if (rootPath.isBlank() || rootPath == "/" || !File(rootPath).isDirectory) {
            return emptyList()
        }
        val root = File(rootPath)
        val result = ArrayList<String>()
        var visited = 0
        fun walk(dir: File, depth: Int) {
            if (depth > 8 || visited > 40000) return
            val children = dir.listFiles() ?: return
            for (file in children) {
                visited++
                if (visited > 40000) return
                if (file.isDirectory) {
                    if (!file.name.startsWith(".")) walk(file, depth + 1)
                } else if (file.isFile) {
                    if (regex.matches(file.absolutePath)) result += file.absolutePath
                }
            }
        }
        walk(root, 0)
        return result.sorted()
    }

    private val resolvedPathsCache =
        java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()
    private const val RESOLVED_PATHS_CACHE_MS = 2000L

    /**
     * 展示/分享/拖拽用：把内容里的正则路径模式解析成实际文件路径列表。
     * 结果在内存里短时缓存（2 秒），避免列表每帧重组时反复扫描目录；
     * 编辑内容本身始终保留原始正则路径。
     */
    fun resolvedPaths(content: String): List<String> {
        val now = System.currentTimeMillis()
        resolvedPathsCache[content]?.let { (at, paths) ->
            if (now - at < RESOLVED_PATHS_CACHE_MS) return paths
        }
        val resolved = expandPathPatterns(content).lines().map { it.trim() }.filter { it.isNotEmpty() }
        resolvedPathsCache[content] = now to resolved
        if (resolvedPathsCache.size > 64) {
            resolvedPathsCache.entries.removeIf { now - it.value.first >= RESOLVED_PATHS_CACHE_MS }
        }
        return resolved
    }

    /** UI 渲染只读短时缓存，缓存未命中时先展示原始路径，绝不在 Compose 线程扫描目录。 */
    fun resolvedPathsCached(content: String): List<String> {
        val now = System.currentTimeMillis()
        resolvedPathsCache[content]?.let { (at, paths) ->
            if (now - at < RESOLVED_PATHS_CACHE_MS) return paths
        }
        return attachmentPaths(content)
    }

    /** 内置备份目录里的文件（不论通过 xgfile:// 还是绝对路径引用）都算被引用。 */
    private fun isInsideInternalBackupDir(context: Context, raw: String): String? {
        val app = context.applicationContext
        val root = File(app.filesDir, INTERNAL_BACKUP_DIR)
        val rootPath = runCatching { root.canonicalPath + File.separator }.getOrNull() ?: return null
        val candidate = runCatching {
            val local = if (raw.startsWith("file://")) Uri.parse(raw).path ?: raw else raw
            File(local).canonicalPath
        }.getOrNull() ?: return null
        return candidate.takeIf { it.startsWith(rootPath) }
    }

    private val activeDraftPaths =
        java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /** 编辑中的草稿路径，孤儿清理时不能误删尚未保存的新文件。 */
    fun updateDraftPaths(draftId: String, paths: Collection<String>) {
        // 草稿里的内置路径可能是 xgfile://，也可能是长按转回的备份目录绝对路径；
        // 这里全部登记，清理时再判断是否位于内置备份目录。
        activeDraftPaths[draftId] = paths.filter { it.isNotBlank() }.toSet()
    }

    fun removeDraftPaths(draftId: String) {
        activeDraftPaths.remove(draftId)
    }

    /** 删除未被任何已保存条目或编辑草稿引用的内置附件。 */
    fun cleanupUnreferencedFiles(context: Context, entries: List<InjectTextEntry>) {
        runCatching {
            val app = context.applicationContext
            val root = File(app.filesDir, INTERNAL_BACKUP_DIR)
            if (!root.isDirectory) return
            val now = System.currentTimeMillis()
            val keepRecentBefore = now - 2L * 60L * 1000L
            val referenced = HashSet<String>()
            entries.forEach { entry ->
                resolvedPaths(entry.content).forEach { path ->
                    internalBackupFile(app, path)?.let { referenced += it.canonicalPath }
                        ?: isInsideInternalBackupDir(app, path)?.let { referenced += it }
                }
            }
            activeDraftPaths.values.forEach { paths ->
                paths.forEach { path ->
                    internalBackupFile(app, path)?.let { referenced += it.canonicalPath }
                        ?: isInsideInternalBackupDir(app, path)?.let { referenced += it }
                }
            }
            root.walkBottomUp().forEach { file ->
                if (file == root) return@forEach
                // 复制中的 .part、刚改名但尚未被草稿登记的新文件都在宽限期内，不能抢删。
                if (file.lastModified() > keepRecentBefore) return@forEach
                if (file.isFile && file.canonicalPath !in referenced) {
                    runCatching { file.delete() }
                } else if (file.isDirectory && file.list()?.isEmpty() == true) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    /** 从路径或 content URI 取文件名；取不到时回退到路径尾部。 */
    fun fileNameFromPath(path: String): String {
        val raw = path.trim()
        if (raw.isEmpty()) return ""
        val parsed = runCatching { Uri.parse(raw) }.getOrNull()
        val name = when (parsed?.scheme?.lowercase()) {
            "content" -> parsed.lastPathSegment.orEmpty()
            "file" -> parsed.path?.substringAfterLast('/').orEmpty()
            "xgfile" -> parsed.lastPathSegment.orEmpty()
            else -> File(raw).name
        }
        return name.ifBlank {
            raw.trimEnd('/').substringAfterLast('/')
        }
    }

    /** 附件条目的路径集合：每行一个，空行忽略；兼容旧版的单个路径。 */
    fun attachmentPaths(content: String): List<String> =
        content.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** 编辑器用的路径行：保留空行，新增的空白路径输入框才能显示出来。 */
    fun attachmentEditorPaths(content: String): List<String> {
        if (content.isEmpty()) return listOf("")
        val rows = ArrayList<String>()
        val current = StringBuilder()
        for (ch in content) {
            if (ch == '\n') {
                rows += current.toString()
                current.clear()
            } else {
                current.append(ch)
            }
        }
        rows += current.toString()
        return rows
    }

    /** 显示名称：附件优先用户填写的名称，空则使用第一个文件路径中的文件名；其它类型沿用正文首行。 */
    fun displayName(entry: InjectTextEntry, expandedName: String? = null): String {
        val explicit = expandedName?.takeIf { it.isNotBlank() } ?: entry.name.trim()
        val fallback = if (entry.type.isAttachment) {
            fileNameFromPath(resolvedPathsCached(entry.content).firstOrNull().orEmpty())
        } else {
            entry.content.trim().lineSequence().firstOrNull().orEmpty()
        }
        return explicit.ifBlank { fallback }
    }

    /** 面板/快速输入里的路径摘要：多附件时显示第一个和剩余数量。 */
    fun pathSummary(entry: InjectTextEntry): String {
        val paths = resolvedPathsCached(entry.content)
        val first = paths.firstOrNull().orEmpty().substringAfterLast('/')
        return when {
            paths.isEmpty() -> ""
            paths.size > 1 -> "$first +${paths.size - 1}"
            else -> first
        }
    }

    fun typeLabel(entry: InjectTextEntry): String =
        typeLabel(resolvedPathsCached(entry.content).firstOrNull().orEmpty(), entry.type)

    fun typeLabel(path: String, type: InjectTextEntryType): String = when {
        type == InjectTextEntryType.VIDEO -> "VID"
        type == InjectTextEntryType.IMAGE -> "IMG"
        else -> path.trim()
            .substringAfterLast('.', "")
            .substringAfterLast('/', "")
            .uppercase()
            .take(4)
            .ifBlank { "FILE" }
    }

    /**
     * 长按拖出到其它应用。返回 true 表示系统已接受起拖。
     *
     * 附件使用 FileProvider / 媒体库 URI；纯文本条目使用 ClipData.newPlainText。
     * 起拖成功后临时隐藏来源浮窗并移除可触摸标记，否则全屏面板会挡住底层应用、
     * 拖放事件永远到不了目标输入框。拖拽结束后恢复浮窗。
     */
    fun startDrag(
        view: View,
        entry: InjectTextEntry,
        onDragEnd: (Boolean) -> Unit = {},
    ): Boolean {
        val context = view.context.applicationContext
        val shadowLabel = displayName(entry)
        var dragPaths: List<String> = emptyList()
        val baseClip: ClipData
        if (entry.type.isAttachment) {
            val paths = resolvedPaths(entry.content)
            dragPaths = paths
            val resolved = paths.mapNotNull { path ->
                val uri = resolveUri(context, path) ?: return@mapNotNull null
                uri to resolveMime(context, entry, uri, path)
            }
            if (resolved.isEmpty()) return false
            val mimeTypes = linkedSetOf<String>()
            resolved.forEach { (_, mime) ->
                mimeTypes += mime
                if (mime.contains('/')) mimeTypes += "${mime.substringBefore('/')}/*"
            }
            mimeTypes += "*/*"
            baseClip = ClipData(
                ClipDescription(shadowLabel, mimeTypes.toTypedArray()),
                ClipData.Item(resolved.first().first),
            )
            resolved.drop(1).forEach { (uri, _) -> baseClip.addItem(ClipData.Item(uri)) }
        } else {
            val text = InjectTextPlaceholders.expand(
                context,
                entry.content,
                regexText = entry.regexText,
                regexPattern = entry.regexPattern,
            ).replace(InjectTextPlaceholders.CURSOR_MARKER, "")
            if (text.isBlank()) return false
            baseClip = ClipData.newPlainText(shadowLabel, text)
        }
        // 复用剪贴板历史 / 文件浏览器已经验证过的跨应用拖拽链路：
        // 监听先于 startDrag、显式给前台包授予 URI 权限、处理媒体库镜像、
        // 拖拽期间隐藏面板。之前自己实现时漏掉了这些细节，导致底层应用收不到。
        return HistoryEntryDragHelper.startDrag(
            view = view,
            clipData = baseClip,
            preview = HistoryDragPreview(
                text = shadowLabel,
                snapshot = if (entry.type.isAttachment) {
                    buildDragSnapshot(context, entry.type, dragPaths, shadowLabel)
                } else null,
                cornerFillColor = if (entry.type.isAttachment) DRAG_SNAPSHOT_BG else null,
            ),
            onDragStart = { InjectTextOverlayWindow.hideForDrag() },
            onDragEnd = {
                InjectTextOverlayWindow.restoreAfterDrag()
                onDragEnd(true)
            },
            onDropRejected = {
                // 目标应用不接受拖放时，给出与剪贴板面板一致的分享兜底。
                if (entry.type.isAttachment) {
                    share(context, entry)
                }
            },
        )
    }

    /** 对指定路径开始跨应用拖拽（多选悬浮窗用）。 */
    fun startDragPaths(
        view: View,
        type: InjectTextEntryType,
        paths: List<String>,
        label: String,
        onDragStart: () -> Unit = {},
        onDragEnd: (Boolean) -> Unit = {},
        onDropRejected: () -> Unit = {},
    ): Boolean {
        val context = view.context.applicationContext
        val resolved = paths.mapNotNull { path ->
            val uri = resolveUri(context, path) ?: return@mapNotNull null
            val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != "*/*" && it != "application/octet-stream" }
            val ext = path.substringBefore('?').substringAfterLast('.', "").lowercase()
            val fromExt = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            uri to (fromResolver ?: fromExt ?: when (type) {
                InjectTextEntryType.IMAGE -> "image/*"
                InjectTextEntryType.VIDEO -> "video/*"
                else -> "application/octet-stream"
            })
        }
        if (resolved.isEmpty()) return false
        val mimeTypes = linkedSetOf<String>()
        resolved.forEach { (_, mime) ->
            mimeTypes += mime
            if (mime.contains('/')) mimeTypes += "${mime.substringBefore('/')}/*"
        }
        mimeTypes += "*/*"
        val clip = ClipData(
            ClipDescription(label.ifBlank { "file" }, mimeTypes.toTypedArray()),
            ClipData.Item(resolved.first().first),
        )
        resolved.drop(1).forEach { (uri, _) -> clip.addItem(ClipData.Item(uri)) }
        return HistoryEntryDragHelper.startDrag(
            view = view,
            clipData = clip,
            preview = HistoryDragPreview(
                text = label,
                snapshot = buildDragSnapshot(context, type, paths, label),
                cornerFillColor = DRAG_SNAPSHOT_BG,
            ),
            onDragStart = onDragStart,
            onDragEnd = {
                onDragEnd(true)
            },
            onDropRejected = onDropRejected,
        )
    }

    /** 点击附件时的兜底：单个走 ACTION_SEND，多个路径走 ACTION_SEND_MULTIPLE。 */
    fun share(context: Context, entry: InjectTextEntry): Boolean = runCatching {
        val paths = resolvedPaths(entry.content)
        val resolved = paths.mapNotNull { path ->
            val uri = resolveUri(context, path) ?: return@mapNotNull null
            uri to resolveMime(context, entry, uri, path)
        }
        if (resolved.isEmpty()) return false
        val mimes = resolved.map { it.second }.toSet()
        val mime = when {
            mimes.size == 1 -> mimes.first()
            mimes.all { it.startsWith("image/") } -> "image/*"
            mimes.all { it.startsWith("video/") } -> "video/*"
            else -> "*/*"
        }
        val uris = resolved.map { it.first }
        val clipList = ClipData(
            ClipDescription(displayName(entry), arrayOf(mime)),
            ClipData.Item(uris.first()),
        )
        uris.drop(1).forEach { clipList.addItem(ClipData.Item(it)) }
        val multiple = uris.size > 1
        val intent = Intent(if (multiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = mime
            if (multiple) {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            } else {
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
            clipData = clipList
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, displayName(entry)).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        true
    }.getOrDefault(false)

    private fun resolveUri(context: Context, rawPath: String): Uri? {
        val raw = rawPath.trim()
        if (raw.isEmpty()) return null
        val parsed = runCatching { Uri.parse(raw) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (scheme == "content") return parsed ?: return null
        if (scheme == "xgfile") {
            val file = internalBackupFile(context, raw) ?: return null
            if (!file.isFile) return null
            val authority = "${context.packageName}.fileprovider"
            return runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        }
        val path = if (scheme == "file") parsed?.path else raw
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val authority = "${context.packageName}.fileprovider"
        return runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrNull() ?: mirrorToCache(context, file, authority)
    }

    private fun mirrorToCache(context: Context, file: File, authority: String): Uri? = runCatching {
        val dir = File(context.cacheDir, "drag_forward").apply { mkdirs() }
        purgeOldForwardMirrors(dir)
        val safeName = file.name.ifBlank { "attachment" }
        val target = File(dir, "${System.currentTimeMillis()}-$safeName")
        file.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        FileProvider.getUriForFile(context, authority, target)
    }.getOrNull()

    /** 清理本组件之前复制到缓存的前转文件：只删带时间戳前缀「数字-」且超过一天的文件，
     * 避免和跨应用拖拽流转使用的「数字_」缓存互相误删。 */
    private fun purgeOldForwardMirrors(dir: File) {
        runCatching {
            val deadline = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            dir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name.matches(Regex("^\\d+-.*")) &&
                    file.lastModified() < deadline
                ) {
                    file.delete()
                }
            }
        }
    }

    private fun resolveMime(
        context: Context,
        entry: InjectTextEntry,
        uri: Uri,
        path: String,
    ): String {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != "*/*" }
        if (fromResolver != null && fromResolver != "application/octet-stream") return fromResolver
        val ext = (fileNameFromPath(path).substringAfterLast('.', "")
            .ifBlank { fileNameFromPath(uri.toString()).substringAfterLast('.', "") })
            .lowercase()
        val fromExt = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        return fromExt ?: fromResolver ?: when (entry.type) {
            InjectTextEntryType.IMAGE -> "image/*"
            InjectTextEntryType.VIDEO -> "video/*"
            else -> "application/octet-stream"
        }
    }

    private const val DRAG_SNAPSHOT_BG = 0xFF24252A.toInt()

    /** 长按拖拽附件时的卡片快照：左侧缩略图/类型徽标，右侧名称与数量。 */
    private fun buildDragSnapshot(
        context: Context,
        type: InjectTextEntryType,
        paths: List<String>,
        label: String,
    ): Bitmap? = runCatching {
        val density = context.resources.displayMetrics.density
        val cardW = (232f * density).toInt().coerceAtLeast(1)
        val cardH = (86f * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DRAG_SNAPSHOT_BG }
        canvas.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), bg)

        val thumbSize = 62f * density
        val thumbLeft = 12f * density
        val thumbTop = (cardH - thumbSize) / 2f
        val thumbRect = RectF(thumbLeft, thumbTop, thumbLeft + thumbSize, thumbTop + thumbSize)
        val corner = 14f * density
        val firstPath = paths.firstOrNull().orEmpty()
        val thumb = if (firstPath.isNotBlank() && type != InjectTextEntryType.FILE) {
            loadThumbnail(context, firstPath, type)?.asAndroidBitmap()
        } else null
        if (thumb != null) {
            canvas.save()
            canvas.clipPath(
                Path().apply {
                    addRoundRect(thumbRect, corner, corner, Path.Direction.CW)
                },
            )
            val scale = maxOf(
                thumbRect.width() / thumb.width.coerceAtLeast(1),
                thumbRect.height() / thumb.height.coerceAtLeast(1),
            )
            val srcW = (thumbRect.width() / scale).toInt().coerceAtLeast(1)
            val srcH = (thumbRect.height() / scale).toInt().coerceAtLeast(1)
            val srcLeft = ((thumb.width - srcW) / 2).coerceAtLeast(0)
            val srcTop = ((thumb.height - srcH) / 2).coerceAtLeast(0)
            val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                thumb,
                Rect(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH),
                thumbRect,
                imagePaint,
            )
            canvas.restore()
        } else {
            // 文件条目：用与列表预览一致的文件类型缩略图（按 PDF/Word/Excel/PPT/TXT 配色与徽标）。
            val info = runCatching { resolveInjectTextFileInfo(context, firstPath) }
                .getOrNull() ?: fallbackFileInfo(firstPath)
            val fileColor = when (info.kind) {
                InjectTextFileKind.PDF -> 0xFFD93025.toInt()
                InjectTextFileKind.WORD -> 0xFF2B579A.toInt()
                InjectTextFileKind.EXCEL -> 0xFF217346.toInt()
                InjectTextFileKind.PPT -> 0xFFD24726.toInt()
                InjectTextFileKind.TEXT -> 0xFF6B7787.toInt()
                InjectTextFileKind.OTHER -> 0xFF7A5AF8.toInt()
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fileColor
                alpha = 46
            }
            canvas.drawRoundRect(thumbRect, corner, corner, bgPaint)
            // 文件页图标：圆角页身 + 右上折角 + 两条内容横线
            val iconColor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fileColor
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * density
            }
            val pageW = thumbSize * 0.42f
            val pageH = thumbSize * 0.52f
            val pageLeft = thumbRect.centerX() - pageW / 2f
            val pageTop = thumbRect.top + thumbSize * 0.12f
            val pageRect = RectF(pageLeft, pageTop, pageLeft + pageW, pageTop + pageH)
            val fold = pageW * 0.28f
            val pagePath = Path().apply {
                moveTo(pageRect.left, pageRect.top)
                lineTo(pageRect.right - fold, pageRect.top)
                lineTo(pageRect.right, pageRect.top + fold)
                lineTo(pageRect.right, pageRect.bottom)
                lineTo(pageRect.left, pageRect.bottom)
                close()
            }
            canvas.drawPath(pagePath, iconColor)
            canvas.drawLine(
                pageRect.right - fold,
                pageRect.top,
                pageRect.right - fold,
                pageRect.top + fold,
                iconColor,
            )
            canvas.drawLine(
                pageRect.right - fold,
                pageRect.top + fold,
                pageRect.right,
                pageRect.top + fold,
                iconColor,
            )
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fileColor
                strokeWidth = 1.3f * density
                strokeCap = Paint.Cap.ROUND
            }
            val lineLeft = pageRect.left + pageW * 0.20f
            val lineRight = pageRect.right - pageW * 0.20f
            val lineTop = pageRect.top + pageH * 0.48f
            canvas.drawLine(lineLeft, lineTop, lineRight, lineTop, linePaint)
            canvas.drawLine(lineLeft, lineTop + pageH * 0.20f, lineRight, lineTop + pageH * 0.20f, linePaint)
            val badgeText = info.badge.ifBlank { "FILE" }.take(4)
            val badgePaintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fileColor
                textSize = 11f * density
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                badgeText,
                thumbRect.centerX(),
                thumbRect.bottom - 9f * density,
                badgePaintText,
            )
        }

        val textLeft = thumbLeft + thumbSize + 12f * density
        val maxTextWidth = (cardW - textLeft - 14f * density).coerceAtLeast(1f)
        val titleText = label.ifBlank { fileNameFromPath(firstPath) }.ifBlank { " " }
        val titlePaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4F5F7.toInt()
            textSize = 15f * density
            typeface = Typeface.DEFAULT_BOLD
        }
        val title = TextUtils.ellipsize(
            titleText,
            titlePaint,
            maxTextWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        val titleBaseline = cardH / 2f - 4f * density
        canvas.drawText(title, textLeft, titleBaseline, titlePaint)
        val firstType = typeLabel(firstPath, type).ifBlank { "FILE" }
        val subtitleText = if (paths.size > 1) "${paths.size} × $firstType" else firstType
        val subtitlePaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA4A7B2.toInt()
            textSize = 12f * density
        }
        val subtitle = TextUtils.ellipsize(
            subtitleText,
            subtitlePaint,
            maxTextWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(subtitle, textLeft, titleBaseline + 20f * density, subtitlePaint)
        bitmap
    }.getOrNull()

    private fun makeShadowView(context: Context, label: String): View {
        val density = context.resources.displayMetrics.density
        return TextView(context).apply {
            text = label.ifBlank { "file" }
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xFFF4F4F7.toInt())
            setPadding(
                (18 * density).toInt(),
                (12 * density).toInt(),
                (18 * density).toInt(),
                (12 * density).toInt(),
            )
            background = GradientDrawable().apply {
                cornerRadius = 18 * density
                setColor(0xE62B2B30.toInt())
            }
            measure(
                View.MeasureSpec.makeMeasureSpec((260 * density).toInt(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec((80 * density).toInt(), View.MeasureSpec.AT_MOST),
            )
            layout(0, 0, measuredWidth, measuredHeight)
        }
    }
}

private enum class InjectTextFileKind { PDF, WORD, EXCEL, PPT, TEXT, OTHER }

private data class InjectTextFileInfo(
    val kind: InjectTextFileKind,
    val badge: String,
)

private fun injectTextFileExtension(path: String): String =
    path.substringBefore('?').substringAfterLast('.', "").lowercase()

private fun injectTextFileKindFromExtension(path: String): InjectTextFileKind =
    when (injectTextFileExtension(path)) {
        "pdf" -> InjectTextFileKind.PDF
        "doc", "docx", "rtf", "odt" -> InjectTextFileKind.WORD
        "xls", "xlsx", "csv", "ods" -> InjectTextFileKind.EXCEL
        "ppt", "pptx", "odp" -> InjectTextFileKind.PPT
        "txt", "md", "log", "json", "xml", "yaml", "yml", "ini", "conf" -> InjectTextFileKind.TEXT
        else -> InjectTextFileKind.OTHER
    }

private fun injectTextFileKindFromMime(mime: String?): InjectTextFileKind? {
    val type = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (type.isEmpty()) return null
    return when {
        type == "application/pdf" -> InjectTextFileKind.PDF
        type == "application/msword" ||
            type == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            type == "application/vnd.oasis.opendocument.text" ||
            type == "application/rtf" || type == "text/rtf" -> InjectTextFileKind.WORD
        type == "application/vnd.ms-excel" ||
            type == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
            type == "application/vnd.oasis.opendocument.spreadsheet" ||
            type == "text/csv" -> InjectTextFileKind.EXCEL
        type == "application/vnd.ms-powerpoint" ||
            type == "application/vnd.openxmlformats-officedocument.presentationml.presentation" ||
            type == "application/vnd.oasis.opendocument.presentation" -> InjectTextFileKind.PPT
        type.startsWith("text/") || type == "application/json" ||
            type == "application/xml" || type == "application/x-yaml" -> InjectTextFileKind.TEXT
        else -> null
    }
}

private fun injectTextFileBadge(kind: InjectTextFileKind, path: String): String = when (kind) {
    InjectTextFileKind.PDF -> "PDF"
    InjectTextFileKind.WORD -> "DOC"
    InjectTextFileKind.EXCEL -> "XLS"
    InjectTextFileKind.PPT -> "PPT"
    InjectTextFileKind.TEXT -> "TXT"
    InjectTextFileKind.OTHER -> injectTextFileExtension(path).uppercase().take(4).ifBlank { "FILE" }
}

private fun fallbackFileInfo(path: String): InjectTextFileInfo {
    val kind = injectTextFileKindFromExtension(path)
    return InjectTextFileInfo(kind, injectTextFileBadge(kind, path))
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}.getOrNull()?.takeIf { it.isNotBlank() }

private fun resolveInjectTextFileInfo(context: Context, path: String): InjectTextFileInfo {
    val uri = runCatching { Uri.parse(path) }.getOrNull()
    val mime = runCatching { uri?.let { context.contentResolver.getType(it) } }.getOrNull()
    val displayName = when (uri?.scheme?.lowercase()) {
        "content" -> queryDisplayName(context, uri)
        "xgfile" -> uri?.lastPathSegment
        else -> File(path).name
    }
    val kind = injectTextFileKindFromMime(mime)
        ?: injectTextFileKindFromExtension(displayName ?: path)
    return InjectTextFileInfo(
        kind = kind,
        badge = injectTextFileBadge(kind, displayName ?: path),
    )
}

/** 专业文件类型图标：按 PDF / Word / Excel / PowerPoint / 文本区分配色与 Material 图标。 */
@Composable
private fun InjectTextFileTypeThumbnail(path: String, sizeDp: Int) {
    val context = LocalContext.current
    val info by produceState<InjectTextFileInfo?>(
        initialValue = null,
        path,
    ) {
        value = withContext(Dispatchers.IO) {
            resolveInjectTextFileInfo(context.applicationContext, path)
        }
    }
    val resolved = info ?: fallbackFileInfo(path)
    val kind = resolved.kind
    val color = when (kind) {
        InjectTextFileKind.PDF -> Color(0xFFD93025)
        InjectTextFileKind.WORD -> Color(0xFF2B579A)
        InjectTextFileKind.EXCEL -> Color(0xFF217346)
        InjectTextFileKind.PPT -> Color(0xFFD24726)
        InjectTextFileKind.TEXT -> Color(0xFF5F6B7A)
        InjectTextFileKind.OTHER -> Color(0xFF7A5AF8)
    }
    val icon = when (kind) {
        InjectTextFileKind.PDF -> Icons.Outlined.PictureAsPdf
        InjectTextFileKind.WORD -> Icons.Outlined.Description
        InjectTextFileKind.EXCEL -> Icons.Outlined.TableChart
        InjectTextFileKind.PPT -> Icons.Outlined.Slideshow
        InjectTextFileKind.TEXT -> Icons.Outlined.Article
        InjectTextFileKind.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }
    val badge = resolved.badge
    val textSize = (sizeDp * 0.18f).coerceAtLeast(7f).sp
    Column(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(color.copy(alpha = 0.14f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = badge,
            tint = color,
            modifier = Modifier.size((sizeDp * 0.56f).dp),
        )
        Text(
            text = badge,
            color = color,
            fontSize = textSize,
            // 固定行高，避免继承正文 24sp 行高导致图标和文字之间出现大片空白。
            lineHeight = textSize,
            maxLines = 1,
        )
    }
}

/** 面板 / 快速输入共用的附件预览：FlowRow 自适应多行多列，较小预览可换行，大预览独立成行。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InjectTextAttachmentPreview(
    entry: InjectTextEntry,
    sizeDp: Int,
    contentColor: Color,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val pathsState = produceState(
        initialValue = InjectTextAttachments.attachmentPaths(entry.content).ifEmpty { listOf("") },
        entry.content,
    ) {
        value = withContext(Dispatchers.IO) {
            InjectTextAttachments.resolvedPaths(entry.content).ifEmpty { listOf("") }
        }
    }
    val paths = pathsState.value
    val visible = paths.take(8)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        visible.forEachIndexed { index, path ->
            Box(
                modifier = Modifier.size(sizeDp.dp),
                contentAlignment = Alignment.Center,
            ) {
                InjectTextAttachmentSinglePreview(
                    path = path,
                    type = entry.type,
                    sizeDp = sizeDp,
                    contentColor = contentColor,
                )
                if (index == 7 && paths.size > 8) {
                    Box(
                        modifier = Modifier
                            .size(sizeDp.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+${paths.size - 8}",
                            color = Color.White,
                            fontSize = (sizeDp * 0.28f).sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun InjectTextAttachmentSinglePreview(
    path: String,
    type: InjectTextEntryType,
    sizeDp: Int,
    contentColor: Color,
) {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(
        initialValue = null,
        path,
        type,
    ) {
        value = if (type == InjectTextEntryType.IMAGE || type == InjectTextEntryType.VIDEO) {
            withContext(Dispatchers.IO) {
                loadThumbnail(context.applicationContext, path, type)
            }
        } else {
            null
        }
    }
    val badge = InjectTextAttachments.typeLabel(path, type)
    if (type == InjectTextEntryType.FILE) {
        InjectTextFileTypeThumbnail(path = path, sizeDp = sizeDp)
        return
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(contentColor.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(sizeDp.dp),
            )
        } else {
            Text(
                text = badge,
                color = contentColor,
                fontSize = (sizeDp * 0.30f).sp,
                maxLines = 1,
            )
        }
    }
}

private fun loadThumbnail(
    context: Context,
    path: String,
    type: InjectTextEntryType,
): ImageBitmap? {
    if (path.isBlank()) return null
    val uri = runCatching { Uri.parse(path) }.getOrNull()
    return if (type == InjectTextEntryType.VIDEO) {
        loadVideoThumbnail(context, path, uri)
    } else {
        loadImageThumbnail(context, path, uri)
    }
}

private fun openStream(context: Context, raw: String, uri: Uri?): InputStream? = runCatching {
    val scheme = uri?.scheme?.lowercase()
    if (scheme == "content") {
        context.contentResolver.openInputStream(uri ?: return null)
    } else if (scheme == "xgfile") {
        InjectTextAttachments.internalBackupFile(context, raw)?.takeIf { it.isFile }
            ?.let { FileInputStream(it) }
    } else {
        val path = if (scheme == "file") uri?.path else raw
        path?.let { FileInputStream(File(it)) }
    }
}.getOrNull()

private fun loadImageThumbnail(context: Context, raw: String, uri: Uri?): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(context, raw, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = max(1, max(bounds.outWidth, bounds.outHeight) / 256)
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = openStream(context, raw, uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return null
    fitThumbnail(bitmap, 256).asImageBitmap()
}.getOrNull()

private fun loadVideoThumbnail(context: Context, raw: String, uri: Uri?): ImageBitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        val scheme = uri?.scheme?.lowercase()
        if (scheme == "content") {
            retriever.setDataSource(context, uri ?: return null)
        } else if (scheme == "xgfile") {
            val file = InjectTextAttachments.internalBackupFile(context, raw) ?: return null
            retriever.setDataSource(file.absolutePath)
        } else {
            val path = if (scheme == "file") uri?.path else raw
            if (path.isNullOrBlank()) return null
            retriever.setDataSource(path)
        }
        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.getFrameAtTime()
            ?: return null
        fitThumbnail(frame, 256).asImageBitmap()
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun fitThumbnail(bitmap: Bitmap, maxSize: Int): Bitmap {
    val largest = max(bitmap.width, bitmap.height)
    if (largest <= maxSize) return bitmap
    val scale = maxSize.toFloat() / largest
    val scaled = Bitmap.createScaledBitmap(
        bitmap,
        max(1, (bitmap.width * scale).toInt()),
        max(1, (bitmap.height * scale).toInt()),
        true,
    )
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

/**
 * 附件路径编辑区：同一张卡片里放多行紧凑输入框 + “选择文件”按钮。
 * 每一行独立选择文件，选中后路径直接回填到对应输入框；可继续添加/移除行。
 */
@Composable
internal fun InjectTextAttachmentPathsEditor(
    paths: List<String>,
    onPathsChange: (List<String>) -> Unit,
    contentColor: Color,
    mutedColor: Color,
    pathPlaceholder: String,
    pickFileLabel: String,
    addPathLabel: String,
    removePathLabel: String,
    onPickFile: (Int, (String?) -> Unit) -> Unit,
) {
    val rows = paths.ifEmpty { listOf("") }
    val latestPaths by rememberUpdatedState(paths.ifEmpty { listOf("") })
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draftId = remember { java.util.UUID.randomUUID().toString() }
    LaunchedEffect(paths) {
        InjectTextAttachments.updateDraftPaths(draftId, paths.ifEmpty { listOf("") })
    }
    DisposableEffect(draftId) {
        onDispose { InjectTextAttachments.removeDraftPaths(draftId) }
    }
    fun replace(index: Int, value: String) {
        val copy = latestPaths.toMutableList()
        if (index in copy.indices) copy[index] = value
        onPathsChange(copy)
    }
    fun embedAndReplace(index: Int, rawPath: String, fallback: String?) {
        if (rawPath.isBlank()) return
        scope.launch {
            val embedded = withContext(Dispatchers.IO) {
                InjectTextAttachments.embedToInternalBackup(context.applicationContext, rawPath)
            }
            if (embedded != null) {
                replace(index, embedded)
            } else if (fallback != null) {
                replace(index, fallback)
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(contentColor.copy(alpha = 0.07f))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEachIndexed { index, path ->
            // 用 TextFieldValue 保留光标位置；纯 String 受控输入会在每次重组时重置光标。
            var fieldValue by remember(index) {
                mutableStateOf(TextFieldValue(path, selection = TextRange(path.length)))
            }
            LaunchedEffect(path) {
                if (fieldValue.text != path) {
                    fieldValue = TextFieldValue(
                        text = path,
                        selection = TextRange(path.length),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { value ->
                        fieldValue = value
                        replace(index, value.text)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = contentColor),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(contentColor.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (path.isEmpty()) {
                                Text(
                                    text = pathPlaceholder,
                                    color = mutedColor.copy(alpha = 0.75f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                            }
                            inner()
                        }
                    },
                )
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(contentColor.copy(alpha = 0.12f))
                        .combinedClickable(
                            onClick = {
                                onPickFile(index) { picked ->
                                    if (!picked.isNullOrBlank()) {
                                        embedAndReplace(index, picked, fallback = picked)
                                    }
                                }
                            },
                            onLongClick = {
                                val currentPath = latestPaths.getOrNull(index).orEmpty()
                                if (currentPath.isNotBlank()) {
                                    if (InjectTextAttachments.isInternalBackupPath(currentPath)) {
                                        // 再次长按：把内置 xgfile:// 路径还原成文件绝对路径。
                                        val restored = InjectTextAttachments
                                            .restoreInternalBackupAbsolutePath(context, currentPath)
                                        if (restored != null) replace(index, restored)
                                    } else {
                                        embedAndReplace(index, currentPath, fallback = null)
                                    }
                                }
                            },
                        )
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = pickFileLabel,
                        color = contentColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                if (rows.size > 1) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onPathsChange(rows.filterIndexed { i, _ -> i != index })
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "×", color = mutedColor, fontSize = 18.sp)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onPathsChange(rows + "") }
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Text(
                text = addPathLabel,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}


/**
 * 附件条目的“名称左栏 + 预览右栏”布局。
 * 右栏宽度随可见预览列数增长（向左挤压名称栏），预览图在右栏内按宽度自动换行。
 */
@Composable
internal fun InjectTextAttachmentEntryContent(
    entry: InjectTextEntry,
    displayName: String,
    nameSizeSp: Float,
    previewSizeDp: Float,
    contentColor: Color,
) {
    val pathCountState = produceState(
        initialValue = InjectTextAttachments.attachmentPaths(entry.content).size.coerceAtLeast(1),
        entry.content,
    ) {
        value = withContext(Dispatchers.IO) {
            InjectTextAttachments.resolvedPaths(entry.content).size.coerceAtLeast(1)
        }
    }
    val pathCount = pathCountState.value
    val previewSize = previewSizeDp.toInt().coerceAtLeast(12)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val gap = 3
        val nameReserve = 28
        val maxPreviewWidth = (maxWidth.value - nameReserve).coerceAtLeast(previewSize.toFloat())
        val maxColumns = ((maxPreviewWidth + gap) / (previewSize + gap))
            .toInt().coerceAtLeast(1)
        val columns = pathCount.coerceAtMost(maxColumns)
        val rightWidth = (previewSize * columns + gap * (columns - 1)).dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = displayName,
                color = contentColor,
                fontSize = nameSizeSp.sp,
                lineHeight = (nameSizeSp * 1.2f).sp,
                textAlign = TextAlign.Start,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            InjectTextAttachmentPreview(
                entry = entry,
                sizeDp = previewSize,
                contentColor = contentColor,
                modifier = Modifier.width(rightWidth),
            )
        }
    }
}
