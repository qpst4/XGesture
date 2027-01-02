package com.slideindex.app.audio

import android.content.Context
import android.os.IBinder
import android.os.SystemClock
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.privilege.root.RootTaskManagerServiceHost
import com.slideindex.app.shizuku.ITaskManagerService
import com.slideindex.app.shizuku.ShizukuUserServiceHost
import com.slideindex.app.util.TaskManagerUtil
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 分应用音量引擎（app 侧）：偏好持久化 + 特权服务调用。
 *
 * 真正的活跃播放枚举、真实 UID 解析和 PlayerProxy.setVolume
 * 全部在 Shizuku UID 2000 / root 的 TaskManagerUserService 内完成；普通 app 进程
 * 拿到的 AudioPlaybackConfiguration 是匿名化副本，不能用来识别/控制其他应用。
 */
object PerAppVolumeEngine {
    data class ActiveAudioApp(
        val packageName: String,
        val label: String,
        val volume: Float,
        val hasLiveSession: Boolean,
    )

    private const val RETRY_INTERVAL_MS = 3_000L

    private val applyExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PerAppVolumeApply").apply { isDaemon = true }
    }
    private val pendingVolumes = ConcurrentHashMap<String, Float>()
    private val writeRunning = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var cachedService: ITaskManagerService? = null
    @Volatile
    private var lastFailureAtMs = 0L
    @Volatile
    private var syncedBinder: IBinder? = null

    fun isPrivilegeAvailable(context: Context): Boolean =
        resolveService(context.applicationContext) != null

    fun listActiveApps(context: Context): List<ActiveAudioApp> {
        val appCtx = context.applicationContext
        this.appContext = appCtx
        val service = resolveService(appCtx) ?: return emptyList()
        syncPersistedVolumes(appCtx, service)
        val activePackages = runCatching {
            service.queryActiveAudioPackages().toList()
        }.getOrDefault(emptyList()).filter { it.isNotBlank() }.toSet()
        val ignored = AudioAppDiscovery.ignoredPackages(appCtx)
        val packages = AudioAppDiscovery.mergePackages(
            activePackages = activePackages,
            discoveredPackages = AudioAppDiscovery.discoverPackages(appCtx),
            configuredPackages = PerAppVolumeStore.allCustom(appCtx).keys,
            ignored = ignored,
        )
        val pm = appCtx.packageManager
        return packages.map { pkg ->
            val label = runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(pkg)
            ActiveAudioApp(
                packageName = pkg,
                label = label,
                volume = PerAppVolumeStore.get(appCtx, pkg),
                hasLiveSession = pkg in activePackages,
            )
        }
    }

    fun setAppVolume(context: Context, packageName: String, volume: Float): Float {
        val appCtx = context.applicationContext
        this.appContext = appCtx
        val clamped = PerAppVolumeStore.set(appCtx, packageName, volume)
        pendingVolumes[packageName] = clamped
        scheduleDrain()
        return clamped
    }

    fun resetAll(context: Context) {
        val appCtx = context.applicationContext
        this.appContext = appCtx
        pendingVolumes.clear()
        PerAppVolumeStore.resetAll(appCtx)
        syncedBinder = null
        applyExecutor.execute {
            val service = resolveService(appCtx)
            runCatching { service?.clearPerAppVolumes() }
        }
    }

    private fun scheduleDrain() {
        if (!writeRunning.compareAndSet(false, true)) return
        runCatching { applyExecutor.execute(::drainPendingVolumes) }
            .onFailure { writeRunning.set(false) }
    }

    private fun drainPendingVolumes() {
        try {
            while (true) {
                val entry = pendingVolumes.entries.firstOrNull() ?: break
                if (!pendingVolumes.remove(entry.key, entry.value)) continue
                val ctx = appContext ?: continue
                val service = resolveService(ctx) ?: continue
                runCatching { service.applyPerAppVolume(entry.key, entry.value) }
            }
        } finally {
            writeRunning.set(false)
            if (pendingVolumes.isNotEmpty()) scheduleDrain()
        }
    }

    private fun syncPersistedVolumes(appCtx: Context, service: ITaskManagerService) {
        val binder = service.asBinder()
        if (syncedBinder === binder) return
        val entries = PerAppVolumeStore.allCustom(appCtx).map { (pkg, volume) ->
            "$pkg\t$volume"
        }.toTypedArray()
        val ok = runCatching {
            service.replacePerAppVolumeEntries(entries)
            true
        }.getOrDefault(false)
        if (ok) syncedBinder = binder
    }

    private fun resolveService(context: Context): ITaskManagerService? {
        cachedService?.let { live ->
            val alive = runCatching { live.asBinder().pingBinder() }.getOrDefault(false)
            if (alive) return live
            cachedService = null
            syncedBinder = null
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastFailureAtMs < RETRY_INTERVAL_MS) return null
        val service = if (!TaskManagerUtil.hasPermission()) {
            null
        } else {
            when {
                PrivilegeGateway.isShizukuMode() && ShizukuUserServiceHost.hasShizukuPermission(context) ->
                    ShizukuUserServiceHost.ensure(context, minApi = ShizukuUserServiceHost.SERVICE_BUILD)
                PrivilegeGateway.isRootMode() ->
                    RootTaskManagerServiceHost.ensure(context, minApi = ShizukuUserServiceHost.SERVICE_BUILD)
                else -> null
            }
        }
        if (service != null) {
            cachedService = service
            lastFailureAtMs = 0L
        } else {
            lastFailureAtMs = now
        }
        return service
    }
}
