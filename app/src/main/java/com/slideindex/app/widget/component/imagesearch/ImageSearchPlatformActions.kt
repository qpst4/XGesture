package com.slideindex.app.widget.component.imagesearch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Choreographer
import android.view.DragEvent
import android.view.View
import android.widget.Toast
import androidx.core.content.FileProvider
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragShareFallback
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardImageStore
import com.slideindex.app.clipboard.resolvedImageFileNames
import com.slideindex.app.clipboardfloat.ClipboardFloatHistoryAccess
import com.slideindex.app.overlay.ScreenPinManager
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

/**
 * 以图搜图微件对接本仓库平台能力的工具集：
 * - 无障碍截屏（[SlideIndexAccessibilityService.captureDisplayBitmap]）
 * - 钉图（[ScreenPinManager.pinImage]）
 * - 剪贴板最近图片（系统剪贴板 + [ClipboardHistoryRepository]）
 * - 结果图复制 / 保存到相册 / 打开来源 / 系统级拖出 & 拖入
 */
object ImageSearchPlatformActions {

    data class RecentClipboardThumb(
        val id: String,
        val file: File?,
        val uriString: String?,
        val bitmap: Bitmap,
    )

    suspend fun loadRecentClipboardImages(
        context: Context,
        limit: Int = 12,
    ): List<RecentClipboardThumb> = withContext(Dispatchers.IO) {
        val repo = runCatching {
            ClipboardFloatHistoryAccess.source?.invoke(context)
        }.getOrNull() ?: return@withContext emptyList()

        val page = runCatching { repo.loadPage(120) }.getOrDefault(emptyList())
        val result = mutableListOf<RecentClipboardThumb>()
        for (entry in page) {
            if (result.size >= limit) break
            if (!isImageEntry(entry)) continue
            val thumb = decodeEntryThumbnail(context, entry) ?: continue
            result.add(thumb)
        }
        result
    }

    private fun isImageEntry(entry: ClipboardEntry): Boolean {
        if (entry.resolvedImageFileNames().isNotEmpty()) return true
        val mime = entry.mimeType.orEmpty()
        return mime.startsWith("image/", ignoreCase = true)
    }

    private fun decodeEntryThumbnail(
        context: Context,
        entry: ClipboardEntry,
    ): RecentClipboardThumb? {
        val fileName = entry.resolvedImageFileNames().firstOrNull()
        if (!fileName.isNullOrBlank()) {
            val file = ClipboardImageStore.imageFile(context, fileName)
            if (file.exists() && file.isFile) {
                val bmp = decodeSampledFile(file, 360) ?: return null
                return RecentClipboardThumb(
                    id = entry.id,
                    file = file,
                    uriString = entry.uri,
                    bitmap = bmp,
                )
            }
        }
        val rawUri = entry.uri?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
        val bmp = WebImageSearchClient.decodeUriToBitmap(context, uri, 360) ?: return null
        return RecentClipboardThumb(
            id = entry.id,
            file = null,
            uriString = rawUri,
            bitmap = bmp,
        )
    }

    suspend fun loadFullThumbBitmap(
        context: Context,
        thumb: RecentClipboardThumb,
    ): Bitmap? = withContext(Dispatchers.IO) {
        thumb.file?.takeIf { it.exists() }?.let { file ->
            return@withContext decodeSampledFile(file, 2048)
        }
        thumb.uriString?.let { raw ->
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return@let null
            return@withContext WebImageSearchClient.decodeUriToBitmap(context, uri, 2048)
        }
        thumb.bitmap
    }

    private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull()
    }

    suspend fun pickLatestClipboardImage(context: Context): Result<Bitmap> {
        val appContext = context.applicationContext
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip != null && clip.itemCount > 0) {
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                val bmp = withContext(Dispatchers.IO) {
                    WebImageSearchClient.decodeUriToBitmap(appContext, uri, 2048)
                }
                if (bmp != null) return Result.success(bmp)
            }
        }
        // 兜底：从本应用剪贴板历史取最近一张图片
        val recent = loadRecentClipboardImages(appContext, limit = 1).firstOrNull()
        if (recent != null) {
            val full = loadFullThumbBitmap(appContext, recent)
            if (full != null) return Result.success(full)
        }
        return Result.failure(IllegalStateException(context.getString(R.string.image_search_clipboard_empty)))
    }

    suspend fun captureScreenForSearch(
        context: Context,
        onBeforeCapture: () -> Unit,
        onAfterCapture: () -> Unit,
    ) {
        val appContext = context.applicationContext
        onBeforeCapture()
        // 等一帧让 WindowManager 隐窗 / 摘窗生效，再留 160ms 给 SurfaceFlinger 完成合成。
        awaitNextFrame()
        delay(160L)
        val started = SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
            onAfterCapture()
            when (outcome) {
                is ScreenshotCaptureOutcome.Success -> {
                    ImageSearchSessionBus.submitBitmap(outcome.bitmap)
                }
                ScreenshotCaptureOutcome.ServiceUnavailable -> {
                    showToast(appContext, appContext.getString(R.string.image_search_need_accessibility))
                }
                ScreenshotCaptureOutcome.Throttled -> {
                    showToast(appContext, appContext.getString(R.string.image_search_screenshot_rate_limited))
                }
                is ScreenshotCaptureOutcome.Failed -> {
                    showToast(appContext, appContext.getString(R.string.image_search_screenshot_error_code, outcome.errorCode))
                }
            }
        }
        if (!started) {
            onAfterCapture()
            showToast(appContext, appContext.getString(R.string.image_search_need_accessibility))
        }
    }

    private suspend fun awaitNextFrame() = suspendCancellableCoroutine { cont ->
        val callback = Choreographer.FrameCallback {
            if (cont.isActive) cont.resume(Unit)
        }
        Choreographer.getInstance().postFrameCallback(callback)
        cont.invokeOnCancellation {
            Choreographer.getInstance().removeFrameCallback(callback)
        }
    }

    fun pinBitmapToScreen(context: Context, bitmap: Bitmap) {
        if (bitmap.isRecycled) {
            showToast(context, context.getString(R.string.image_search_no_image_to_pin))
            return
        }
        ScreenPinManager.pinImage(context.applicationContext, bitmap)
    }

    suspend fun copyBitmapToClipboard(context: Context, bitmap: Bitmap) {
        val appContext = context.applicationContext
        val uri = withContext(Dispatchers.IO) {
            writeCacheImageUri(appContext, bitmap, "img_search_copy")
        }
        if (uri == null) {
            showToast(appContext, appContext.getString(R.string.image_search_copy_failed))
            return
        }
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(
            ClipData.newUri(appContext.contentResolver, "FloatWidget_Screen", uri),
        )
        showToast(appContext, appContext.getString(R.string.image_search_copied))
    }

    suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap) {
        val appContext = context.applicationContext
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val filename = "ImageSearch_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SlideIndex")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: return@runCatching false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            }.getOrDefault(false)
        }
        showToast(
    appContext,
    appContext.getString(
        if (saved) R.string.clipboard_card_saved_to_gallery else R.string.image_search_save_failed,
    ),
)
    }

    fun openExternalUrl(context: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            showToast(context, context.getString(R.string.image_search_open_link_failed))
        }
    }

    suspend fun startResultImageDrag(
        context: Context,
        view: View,
        thumbUrl: String,
        originalUrl: String,
        onStarted: (ClipData) -> Unit = {},
    ) {
        val appContext = context.applicationContext
        val bitmap = ImageSearchSessionBus.loadNetworkBitmapCached(originalUrl.ifBlank { thumbUrl })
        val uri = bitmap?.let {
            withContext(Dispatchers.IO) { writeCacheImageUri(appContext, it, "img_search_drag") }
        }
        if (uri == null || bitmap == null) {
            showToast(appContext, appContext.getString(R.string.image_search_drag_cache_failed))
            return
        }
        val clip = ClipData.newUri(appContext.contentResolver, "FloatWidget_ImageSearch", uri)
        val shadow = BitmapDragShadowBuilder(bitmap, appContext.resources.displayMetrics.density)
        val ok = view.startDragAndDrop(
            clip,
            shadow,
            LOCAL_DRAG_TAG,
            View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
        )
        if (ok) {
            onStarted(clip)
        } else if (!ClipboardDragShareFallback.shareToForegroundHost(appContext, clip)) {
            showToast(appContext, appContext.getString(R.string.hot_news_drag_start_failed))
        }
    }

    fun extractImageUriFromDragEvent(event: DragEvent): Uri? {
        if (event.localState == LOCAL_DRAG_TAG) return null
        val clip = event.clipData ?: return null
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            item.uri?.let { return it }
            val text = item.text?.toString()?.trim().orEmpty()
            if (text.startsWith("content://") || text.startsWith("file://")) {
                return runCatching { Uri.parse(text) }.getOrNull()
            }
        }
        return null
    }

    private fun writeCacheImageUri(context: Context, bitmap: Bitmap, prefix: String): Uri? {
        return runCatching {
            val dir = File(context.cacheDir, "image_search_share").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private const val LOCAL_DRAG_TAG = "image_search_local_drag"

    private class BitmapDragShadowBuilder(
        private val bitmap: Bitmap,
        density: Float,
    ) : View.DragShadowBuilder() {
        private val sizePx = (72f * density).toInt().coerceAtLeast(48)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
            outShadowSize.set(sizePx, sizePx)
            outShadowTouchPoint.set(sizePx / 2, sizePx / 2)
        }

        override fun onDrawShadow(canvas: Canvas) {
            val dst = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
            canvas.drawBitmap(bitmap, null, dst, paint)
        }
    }
}
