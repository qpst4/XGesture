package com.slideindex.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Launcher icons loaded during [AppRepository.loadApps] on a background thread.
 * Overlay code rasterizes to small bitmaps without calling PackageManager on the UI thread.
 */
@Singleton
class AppLaunchIconCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val pm get() = context.packageManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val iconLoadPermits = Semaphore(MAX_CONCURRENT_ICON_LOADS)

    /**
     * 缓存按**字节**算，不再按条目数算。
     *
     * 原实现是 `LruCache<String, Drawable>(最多 384 条)`，而 Flyme/MIUI 的主题图标是
     * 每个约 288×288 的位图（≈330 KB），384 条上限意味着常驻上百 MB——堆快照实测
     * `BitmapDrawable$BitmapState` 一项就有 256 张 / 81 MB。现在统一栅格化成
     * [ICON_CACHE_PX] 的位图并按字节淘汰，两档合计 18 MB 封顶。
     */
    private val drawableCache = object : LruCache<String, Bitmap>(DRAWABLE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(BITMAP_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val pendingRequests = ConcurrentHashMap<String, Job>()

    private val packageVersions = ConcurrentHashMap<String, Long>()

    private val diskGeneration = AtomicLong(0L)

    private val diskDirectory = File(context.cacheDir, DISK_CACHE_DIR)

    private val diskLock = Any()

    @Volatile
    private var warmJob: Job? = null

    fun clear() {
        diskGeneration.incrementAndGet()
        cancelPendingRequests()
        warmJob?.cancel()
        warmJob = null
        packageVersions.clear()
        drawableCache.evictAll()
        bitmapCache.evictAll()
    }

    /** 系统主题/图标包或尺寸配置变化后调用；磁盘里只有最终小图，可整体丢弃重建。 */
    fun clearDiskCache() {
        diskGeneration.incrementAndGet()
        synchronized(diskLock) {
            diskDirectory.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    fun retainPackages(packageNames: Collection<String>) {
        val keep = packageNames.toSet()
        drawableCache.snapshot().keys.filter { it !in keep }.forEach { drawableCache.remove(it) }
        bitmapCache.evictAll()
        cancelPendingRequestsOutside(keep)
    }

    fun loadDrawable(applicationInfo: ApplicationInfo) {
        val pkg = applicationInfo.packageName
        if (drawableCache.get(pkg) != null) return
        runCatching {
            loadDrawable(pkg, applicationInfo)
        }
    }

    fun loadDrawable(packageName: String) {
        if (drawableCache.get(packageName) != null) return
        runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            loadDrawable(packageName, appInfo)
        }
    }

    private fun loadDrawable(pkg: String, applicationInfo: ApplicationInfo) {
        if (drawableCache.get(pkg) != null) return

        val generation = diskGeneration.get()
        val diskKey = diskKey(pkg)
        readDisk(diskKey)?.let { cached ->
            drawableCache.put(pkg, cached)
            return
        }

        val raw = pm.getApplicationIcon(applicationInfo)
        val bitmap = rasterize(raw, ICON_CACHE_PX)
        drawableCache.put(pkg, bitmap)
        if (diskGeneration.get() == generation) {
            writeDisk(diskKey, bitmap)
        }
    }

    /** Returns a cached launcher icon without touching PackageManager. */
    fun peekDrawable(packageName: String): Drawable? {
        val cached = drawableCache.get(packageName) ?: return null
        return BitmapDrawable(context.resources, cached)
    }

    /** Loads from PackageManager when missing, then returns a fresh drawable instance. */
    fun drawableFor(packageName: String): Drawable? {
        if (drawableCache.get(packageName) == null) {
            loadDrawable(packageName)
        }
        return peekDrawable(packageName)
    }

    /** Returns a warmed bitmap without loading from PackageManager. */
    fun peekBitmap(packageName: String, sizePx: Int): Bitmap? {
        val size = sizePx.coerceAtLeast(1)
        return bitmapCache.get(bitmapKey(packageName, size))
    }

    fun bitmapFor(packageName: String, sizePx: Int): Bitmap {
        val size = sizePx.coerceAtLeast(1)
        val key = bitmapKey(packageName, size)
        bitmapCache.get(key)?.let { return it }
        if (drawableCache.get(packageName) == null) {
            loadDrawable(packageName)
        }
        val source = drawableCache.get(packageName)
        val bitmap = if (source != null) rasterizeBitmap(source, size) else createTransparent(size)
        bitmapCache.put(key, bitmap)
        return bitmap
    }

    fun warmBitmapsAsync(packageNames: Collection<String>, sizePx: Int) {
        warmJob?.cancel()
        warmJob = null
        if (packageNames.isEmpty()) return
        val names = packageNames.toList()
        warmJob = scope.launch {
            warmBitmaps(names, sizePx)
        }
    }

    /**
     * 后台加载单个图标，完成后回到主线程通知调用方重绘。
     *
     * 供浮层绘制路径使用：绘制时只 [peekBitmap]，未命中就提交这里 ——
     * 主线程绝不能同步调 PackageManager（Flyme/MIUI 的主题图标重建会卡到 ANR）。
     * 同一个 size 的重复请求会被合并。
     */
    fun requestBitmapAsync(packageName: String, sizePx: Int, onReady: () -> Unit) {
        if (packageName.isBlank()) {
            onReady()
            return
        }
        val size = sizePx.coerceAtLeast(1)
        val key = bitmapKey(packageName, size)
        if (bitmapCache.get(key) != null) {
            onReady()
            return
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                iconLoadPermits.withPermit {
                    bitmapFor(packageName, size)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // 保持透明占位，下一帧仍可重试。
            }
            withContext(Dispatchers.Main) { onReady() }
        }
        val previous = pendingRequests.putIfAbsent(key, job)
        if (previous != null) {
            job.cancel()
            return
        }
        job.invokeOnCompletion { pendingRequests.remove(key, job) }
        job.start()
    }

    /** 取消当前可见集合之外的排队加载；正在执行的阻塞 PackageManager 调用无法打断，排队中的会立即取消。 */
    fun cancelPendingRequestsOutside(packageNames: Collection<String>) {
        val keep = packageNames.toSet()
        pendingRequests.forEach { (key, job) ->
            if (key.substringBefore('\u0000') !in keep && pendingRequests.remove(key, job)) {
                job.cancel()
            }
        }
    }

    fun cancelPendingRequests() {
        pendingRequests.forEach { (key, job) ->
            if (pendingRequests.remove(key, job)) {
                job.cancel()
            }
        }
    }

    suspend fun warmBitmaps(packageNames: Collection<String>, sizePx: Int) {
        val size = sizePx.coerceAtLeast(1)
        withContext(Dispatchers.IO) {
            packageNames.forEach { pkg ->
                iconLoadPermits.withPermit {
                    bitmapFor(pkg, size)
                }
                yield()
            }
        }
    }

    private fun rasterize(drawable: Drawable, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val d = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
        return bitmap
    }

    private fun rasterizeBitmap(source: Bitmap, size: Int): Bitmap {
        if (source.width == size && source.height == size) {
            return source
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawBitmap(
            source,
            null,
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        return bitmap
    }

    private fun createTransparent(size: Int): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    private fun bitmapKey(packageName: String, sizePx: Int): String = "$packageName\u0000$sizePx"

    private fun diskKey(packageName: String): String {
        val version = packageVersions.getOrPut(packageName) {
            runCatching { pm.getPackageInfo(packageName, 0).lastUpdateTime }.getOrDefault(0L)
        }
        val configuration = context.resources.configuration
        val nightMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return "$DISK_FORMAT_VERSION|$packageName|$version|${configuration.densityDpi}|$nightMode|$ICON_CACHE_PX"
    }

    private fun diskFile(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(diskDirectory, "$name.png")
    }

    private fun readDisk(key: String): Bitmap? = synchronized(diskLock) {
        val file = diskFile(key)
        if (!file.isFile) return null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth != ICON_CACHE_PX || bounds.outHeight != ICON_CACHE_PX) {
                file.delete()
                return null
            }
            val bitmap = BitmapFactory.decodeFile(file.path)
            if (bitmap == null) {
                file.delete()
                return null
            }
            file.setLastModified(System.currentTimeMillis())
            bitmap
        } catch (_: Throwable) {
            file.delete()
            null
        }
    }

    private fun writeDisk(key: String, bitmap: Bitmap) {
        if (bitmap.width != ICON_CACHE_PX || bitmap.height != ICON_CACHE_PX) return
        synchronized(diskLock) {
            var temporary: File? = null
            try {
                if (!diskDirectory.isDirectory && !diskDirectory.mkdirs()) return
                val file = diskFile(key)
                if (file.isFile) {
                    file.setLastModified(System.currentTimeMillis())
                    return
                }
                val temp = File.createTempFile("icon-", ".tmp", diskDirectory)
                temporary = temp
                val saved = temp.outputStream().use { output ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                }
                if (!saved) return
                if (!temp.renameTo(file)) {
                    file.delete()
                    if (!temp.renameTo(file)) return
                }
                trimDiskCacheLocked()
            } catch (_: Throwable) {
                // 磁盘缓存只是加速手段，失败不影响本次显示。
            } finally {
                temporary?.let { if (it.exists()) it.delete() }
            }
        }
    }

    private fun trimDiskCacheLocked() {
        val files = diskDirectory.listFiles()
            ?.filter { it.isFile && it.extension == "png" }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        var total = 0L
        files.forEach { file ->
            total += file.length()
            if (total > DISK_CACHE_BYTES) file.delete()
        }
    }

    private companion object {
        /** 缓存图标边长上限：1080p（~3x）下 48dp = 144px，1:1 物理像素零清晰度损失，单张体积比 192px 省 44%。 */
        const val ICON_CACHE_PX = 144

        /** 两档缓存都以字节计，合计 18 MB 封顶（可常驻 ~200 张常用高清图标）。 */
        const val DRAWABLE_CACHE_BYTES = 10 * 1024 * 1024
        const val BITMAP_CACHE_BYTES = 8 * 1024 * 1024

        const val DISK_CACHE_BYTES = 16L * 1024 * 1024
        const val DISK_CACHE_DIR = "app-icons-v1"
        const val DISK_FORMAT_VERSION = 1
        const val MAX_CONCURRENT_ICON_LOADS = 4
    }
}
