package com.slideindex.app.audio

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSessionManager
import android.os.SystemClock
import com.slideindex.app.service.MediaNotificationListener
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.util.MediaSessionHelper

/**
 * 分应用音量面板的候选应用来源。
 *
 * 活跃播放由特权服务枚举；这里补上暂时没有出声、但仍保留媒体会话的应用，
 * 以及画中画/小窗里的应用。窗口扫描有缓存，避免一秒轮询反复跨进程读取无障碍窗口。
 */
internal object AudioAppDiscovery {
    private const val WINDOW_CACHE_MS = 3_000L

    @Volatile
    private var windowCacheAtMs = 0L

    @Volatile
    private var windowCache: Set<String> = emptySet()

    fun ignoredPackages(context: Context): Set<String> = setOf(
        context.applicationContext.packageName,
        "com.android.systemui",
        "android",
    )

    fun discoverPackages(context: Context): Set<String> {
        val appContext = context.applicationContext
        val packages = linkedSetOf<String>()
        packages.addAll(mediaSessionPackages(appContext))
        packages.addAll(floatingWindowPackages())
        return packages
    }

    /**
     * 排序约定：正在出声的应用 > 媒体会话/悬浮小窗 > 已保存过音量的应用。
     * 后两组按包名排序，避免轮询时列表无规律跳动。
     */
    internal fun mergePackages(
        activePackages: Iterable<String>,
        discoveredPackages: Iterable<String>,
        configuredPackages: Iterable<String>,
        ignored: Set<String>,
    ): List<String> {
        val result = ArrayList<String>()
        val seen = HashSet<String>()

        fun add(pkg: String) {
            if (pkg.isBlank() || pkg in ignored || !seen.add(pkg)) return
            result.add(pkg)
        }

        activePackages.forEach(::add)
        discoveredPackages.filter { it !in ignored }.sorted().forEach(::add)
        configuredPackages.filter { it !in ignored }.sorted().forEach(::add)
        return result
    }

    private fun mediaSessionPackages(context: Context): Set<String> {
        if (!MediaSessionHelper.isNotificationListenerEnabled(context)) return emptySet()
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return emptySet()
        val component = ComponentName(context, MediaNotificationListener::class.java)
        val controllers = runCatching { manager.getActiveSessions(component) }
            .getOrNull()
            .orEmpty()
        return controllers.mapNotNull { it.packageName }.toSet()
    }

    @Synchronized
    private fun floatingWindowPackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - windowCacheAtMs < WINDOW_CACHE_MS) return windowCache
        val packages = SlideIndexAccessibilityService.audioCandidateWindowPackages()
        windowCacheAtMs = now
        windowCache = packages
        return packages
    }
}
