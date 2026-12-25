package com.slideindex.app.widget.component

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.slideindex.app.R
import com.slideindex.app.di.AppGraphEntryPoint
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.shell.ShellExecutionMode
import com.slideindex.app.util.FreeWindowLauncher
import com.slideindex.app.util.TaskManagerUtil
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 「运行情况」微件的数据采集、三级缓存与进程操作仓库。
 *
 * - 采集通道：统一复用仓库现有 [PrivilegeGateway] + [TaskManagerUtil]（Shizuku / Root），
 *   无特权时降级为仅展示系统内存指标的 [PrivilegeChannel.NONE]。
 * - 三级首屏缓存：内存快照 → `cacheDir/running_status_snapshot.cache`（JSON + 版本校验，10s 节流）
 *   → 仅含 `ActivityManager.MemoryInfo` 的过渡快照。
 */
object RunningStatusRepository {

    private const val TAG = "RunningStatusRepo"
    private const val CACHE_FILE_NAME = "running_status_snapshot.cache"
    private const val CACHE_VERSION = 3
    private const val DISK_WRITE_THROTTLE_MS = 10_000L
    private const val ROOT_PROBE_TTL_MS = 30_000L
    private const val MAX_CPU_HISTORY = 24
    private const val MAX_TOP_HOGS = 4
    private const val SHELL_TIMEOUT_MS = 6_000L
    private const val PSS_TIMEOUT_MS = 30_000L
    private const val PSS_REFRESH_INTERVAL_MS = 20_000L
    private const val PSS_COMMAND =
        """dumpsys meminfo 2>/dev/null | sed -n '/Total PSS by process:/,/^$/p'"""
    private val pssPidLine = Regex("""^\s*([\d,]+)K:\s+.*\(pid\s+(\d+).*$""")

    @Volatile
    var cachedSnapshot: RunningStatusSnapshot? = null
        private set

    private var lastDiskWriteElapsedMs = 0L
    private var lastRootProbeElapsedMs = 0L
    private var cachedRootAvailable = false
    private val pssScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pssLock = Any()
    private var pssRefresh: Deferred<Map<Int, Float>>? = null
    private var pssRefreshStartedAtMs = 0L

    @Volatile
    private var cachedPssByPidKb: Map<Int, Float> = emptyMap()

    private var lastTotalJiffies = 0L
    private var lastIdleJiffies = 0L
    private var lastPidJiffies = HashMap<Int, Long>()
    private val cpuHistoryBuffer = ArrayDeque<Float>(MAX_CPU_HISTORY)
    private val appMetaCache = HashMap<String, AppMetadata>()

    private data class AppMetadata(
        val label: String,
        val uid: Int,
        val hasIcon: Boolean,
        val isLaunchable: Boolean,
        val isSystemApp: Boolean,
    )

    private data class PidStatSample(
        val utimeStime: Long,
        val state: String,
        val threads: Int,
    )

    private data class PsEntry(
        val pid: Int,
        val uid: Int,
        val rssMb: Float,
        val state: String,
        val name: String,
    )

    fun resolvePrivilegeChannel(): PrivilegeChannel {
        if (PrivilegeGateway.isRootMode()) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastRootProbeElapsedMs > ROOT_PROBE_TTL_MS) {
                cachedRootAvailable = runCatching {
                    PrivilegeGateway.probeDirectRootAvailable()
                }.getOrDefault(false)
                lastRootProbeElapsedMs = now
            }
            if (cachedRootAvailable) return PrivilegeChannel.ROOT
        }
        if (TaskManagerUtil.hasShizukuPermission()) {
            return PrivilegeChannel.SHIZUKU
        }
        return PrivilegeChannel.NONE
    }

    /**
     * 同步获取首帧快照（三级降级，保证首帧永不空白）。
     */
    fun getInitialSnapshot(context: Context): RunningStatusSnapshot {
        cachedSnapshot?.let { return it }
        readDiskSnapshot(context)?.let { disk ->
            cachedSnapshot = disk
            return disk
        }
        return buildMemoryOnlySnapshot(context, resolvePrivilegeChannel())
    }

    fun buildMemoryOnlySnapshot(
        context: Context,
        channel: PrivilegeChannel = resolvePrivilegeChannel(),
    ): RunningStatusSnapshot {
        val (usedMb, maxMb, percent) = readSystemMemoryMb(context)
        return RunningStatusSnapshot(
            totalCpuPercent = 0f,
            totalMemUsedMb = usedMb,
            totalMemMaxMb = maxMb,
            memPercent = percent,
            cpuHistory = emptyList(),
            topHogs = emptyList(),
            processes = emptyList(),
            channel = channel,
            topPackage = "",
        )
    }

    /**
     * 采集完整运行情况快照（在 IO 线程执行）。
     */
    suspend fun collectSnapshot(
        context: Context,
        requireFreshPss: Boolean = false,
    ): RunningStatusSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val channel = resolvePrivilegeChannel()
        val (usedMb, maxMb, memPercent) = readSystemMemoryMb(appContext)

        if (channel == PrivilegeChannel.NONE) {
            val snap = RunningStatusSnapshot(
                totalCpuPercent = 0f,
                totalMemUsedMb = usedMb,
                totalMemMaxMb = maxMb,
                memPercent = memPercent,
                cpuHistory = cpuHistoryBuffer.toList(),
                topHogs = emptyList(),
                processes = emptyList(),
                channel = channel,
                topPackage = "",
            )
            cachedSnapshot = snap
            return@withContext snap
        }

        if (requireFreshPss) {
            awaitPssRefreshIfStale(channel)
        } else {
            requestPssRefreshIfStale(channel)
        }
        val pssByPidKb = cachedPssByPidKb

        val cmd = buildString {
            append("dumpsys activity activities | grep -E 'mResumedActivity|ResumedActivity'; ")
            append("echo '===RECENTS==='; ")
            append("dumpsys activity recents; ")
            append("echo '===CPU==='; ")
            append("cat /proc/stat | head -n 1; ")
            append("echo '===PS==='; ")
            append("ps -A -o PID,UID,RSS,S,NAME 2>/dev/null; ")
            append("echo '===STAT==='; ")
            append("head -n 1 /proc/[0-9]*/stat 2>/dev/null; ")
            append("echo '===SWAP==='; ")
            append("grep '^VmSwap:' /proc/[0-9]*/status 2>/dev/null")
        }

        val raw = execShell(channel, cmd)
        if (raw.isNullOrBlank()) {
            val fallback = (cachedSnapshot ?: buildMemoryOnlySnapshot(appContext, channel)).copy(
                totalMemUsedMb = usedMb,
                totalMemMaxMb = maxMb,
                memPercent = memPercent,
                channel = channel,
            )
            cachedSnapshot = fallback
            return@withContext fallback
        }

        val sections = splitSections(raw)
        val topPackage = parseTopPackage(sections["HEADER"].orEmpty())
        val recentPackages = parseRecentPackages(sections["RECENTS"].orEmpty())
        val (totalJiffies, idleJiffies) = parseTotalCpuJiffies(sections["CPU"].orEmpty())
        val psEntries = parsePsEntries(sections["PS"].orEmpty())
        val pidStats = parsePidStats(sections["STAT"].orEmpty())
        val pidSwapMb = parsePidSwapMb(sections["SWAP"].orEmpty())

        val deltaTotal = if (lastTotalJiffies > 0L && totalJiffies > lastTotalJiffies) {
            totalJiffies - lastTotalJiffies
        } else {
            0L
        }
        val deltaIdle = if (lastTotalJiffies > 0L && idleJiffies >= lastIdleJiffies) {
            idleJiffies - lastIdleJiffies
        } else {
            0L
        }
        val totalCpuPercent = if (deltaTotal > 0L) {
            (((deltaTotal - deltaIdle).toFloat() / deltaTotal.toFloat()) * 100f).coerceIn(0f, 100f)
        } else {
            cachedSnapshot?.totalCpuPercent ?: 0f
        }
        lastTotalJiffies = totalJiffies
        lastIdleJiffies = idleJiffies

        if (cpuHistoryBuffer.size >= MAX_CPU_HISTORY) {
            cpuHistoryBuffer.removeFirst()
        }
        cpuHistoryBuffer.addLast(totalCpuPercent)

        val pm = appContext.packageManager
        val newPidJiffies = HashMap<Int, Long>(pidStats.size)
        val processes = ArrayList<RunningProcess>(psEntries.size)

        for (entry in psEntries) {
            val stat = pidStats[entry.pid]
            val procJiffies = stat?.utimeStime ?: 0L
            if (stat != null) {
                newPidJiffies[entry.pid] = procJiffies
            }
            val prevProcJiffies = lastPidJiffies[entry.pid]
            val procCpu = if (deltaTotal > 0L && prevProcJiffies != null && procJiffies >= prevProcJiffies) {
                (((procJiffies - prevProcJiffies).toFloat() / deltaTotal.toFloat()) * 100f)
                    .coerceIn(0f, 100f)
            } else {
                0f
            }

            val rawName = entry.name.trim()
            if (rawName.isEmpty() || rawName == "ps" || rawName == "head" || rawName == "cat") continue
            // 过滤掉内核线程（通常名字带方括号或 rss == 0 且 uid == 0 且无点号）
            if (rawName.startsWith("[") && rawName.endsWith("]")) continue

            val basePkg = extractPackageName(rawName)
            val meta = resolveAppMetadata(pm, basePkg, entry.uid)
            val isSystemApp = meta?.isSystemApp ?: (entry.uid < 10_000)
            val isLaunchable = meta?.isLaunchable ?: false
            val isForeground = topPackage.isNotEmpty() && basePkg == topPackage
            val isRecent = recentPackages.contains(basePkg)
            val category = classifyProcess(
                rawName = rawName,
                uid = entry.uid,
                isSystemApp = isSystemApp,
                isLaunchable = isLaunchable,
                isForeground = isForeground,
                isRecentTask = isRecent,
                isInstalledApp = meta != null,
            )
            val displayName = buildDisplayName(rawName, basePkg, meta?.label)
            val stateLabel = formatProcessState(
                stateChar = stat?.state ?: entry.state,
                isForeground = isForeground,
            )
            val pssKb = pssByPidKb[entry.pid] ?: 0f

            processes.add(
                RunningProcess(
                    packageName = basePkg,
                    name = displayName,
                    pid = entry.pid,
                    state = stateLabel,
                    threads = stat?.threads ?: 1,
                    cpuPercent = procCpu,
                    memoryMb = if (pssKb > 0f) pssKb / 1024f else entry.rssMb,
                    isRecentTask = isRecent,
                    isSystem = category == ProcessCategory.SYSTEM,
                    isForeground = isForeground,
                    uid = entry.uid,
                    category = category,
                    hasAppIcon = meta?.hasIcon == true,
                    swapMb = pidSwapMb[entry.pid] ?: 0f,
                    pssMb = pssKb / 1024f,
                ),
            )
        }
        lastPidJiffies = newPidJiffies

        // 高占用进程与任务页共用按包聚合口径：同一应用的多进程 PSS/CPU 相加，
        // 否则高占用页取单个进程、任务页取整包合计，两页同一应用数字会不一致。
        val showSystem = RunningStatusPrefs.showSystem(appContext)
        val visibleProcesses = if (showSystem) {
            processes
        } else {
            processes.filter { it.category != ProcessCategory.SYSTEM }
        }
        val aggregatedHogs = visibleProcesses.groupBy { it.packageName }.values.map { children ->
            val first = children.maxByOrNull { it.cpuPercent } ?: return@map null
            if (children.size == 1) {
                first
            } else {
                first.copy(
                    name = first.name.substringBefore(" ("),
                    pid = -1,
                    state = appContext.getString(R.string.running_status_proc_count, children.size),
                    threads = children.sumOf { it.threads },
                    cpuPercent = children.sumOf { it.cpuPercent.toDouble() }.toFloat(),
                    memoryMb = children.sumOf { it.memoryMb.toDouble() }.toFloat(),
                    isRecentTask = children.any { it.isRecentTask },
                    isSystem = children.all { it.isSystem },
                    isForeground = children.any { it.isForeground },
                    category = children.minBy { it.category.ordinal }.category,
                    hasAppIcon = children.any { it.hasAppIcon },
                    swapMb = children.sumOf { it.swapMb.toDouble() }.toFloat(),
                    pssMb = children.sumOf { it.pssMb.toDouble() }.toFloat(),
                )
            }
        }.filterNotNull()
        val topHogs = aggregatedHogs
            .filter { it.category != ProcessCategory.SYSTEM && (it.cpuPercent > 0f || it.memoryMb >= 20f) }
            .ifEmpty { aggregatedHogs.filter { it.memoryMb >= 20f } }
            .sortedWith(
                compareByDescending<RunningProcess> { it.cpuPercent * 12f + it.memoryMb / 100f }
                    .thenByDescending { it.memoryMb },
            )
            .take(MAX_TOP_HOGS)

        val snapshot = RunningStatusSnapshot(
            totalCpuPercent = totalCpuPercent,
            totalMemUsedMb = usedMb,
            totalMemMaxMb = maxMb,
            memPercent = memPercent,
            cpuHistory = cpuHistoryBuffer.toList(),
            topHogs = topHogs,
            processes = processes,
            channel = channel,
            topPackage = topPackage,
            memoryIsPss = pssByPidKb.isNotEmpty() && processes.any { it.pssMb > 0f },
        )
        cachedSnapshot = snapshot
        writeDiskSnapshotThrottled(appContext, snapshot)
        snapshot
    }

    /**
     * 一键清理后台缓存进程（`am kill-all`）。
     */
    suspend fun killAllBackground(context: Context): Boolean = withContext(Dispatchers.IO) {
        val channel = resolvePrivilegeChannel()
        if (channel == PrivilegeChannel.NONE) return@withContext false
        val mode = if (channel == PrivilegeChannel.ROOT) ShellExecutionMode.ROOT else ShellExecutionMode.SHIZUKU
        val res = TaskManagerUtil.runShellCommandLineExplicit(
            command = "am kill-all",
            mode = mode,
            timeoutMs = SHELL_TIMEOUT_MS,
        )
        res.exitCode == 0
    }

    /**
     * 强制停止指定包名应用。
     */
    suspend fun forceStopPackage(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (resolvePrivilegeChannel() == PrivilegeChannel.NONE) return@withContext false
        runCatching { TaskManagerUtil.forceStopPackage(packageName) }.getOrDefault(false)
    }

    /**
     * 全屏启动应用。
     */
    fun launchFullscreen(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse { error ->
            Log.e(TAG, "launchFullscreen failed for $packageName", error)
            false
        }
    }

    /**
     * 小窗启动应用（复用仓库 [FreeWindowLauncher] 全平台适配）。
     */
    suspend fun launchFreeWindow(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        val settings = readAppSettings(context)
        return withContext(Dispatchers.Main) {
            runCatching {
                FreeWindowLauncher.launch(
                    context = context,
                    intent = intent,
                    settings = settings,
                    fullscreen = false,
                )
                true
            }.getOrElse { error ->
                Log.e(TAG, "launchFreeWindow failed for $packageName", error)
                false
            }
        }
    }

    /**
     * 打开系统应用详情页。
     */
    fun openAppDetails(context: Context, packageName: String): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse { error ->
            Log.e(TAG, "openAppDetails failed for $packageName", error)
            false
        }
    }

    private suspend fun readAppSettings(context: Context): AppSettings = withContext(Dispatchers.IO) {
        runCatching {
            val deps = EntryPointAccessors.fromApplication(
                context.applicationContext,
                AppGraphEntryPoint::class.java,
            ).dependencies()
            deps.settingsRepository.readSnapshot() ?: deps.settingsRepository.settings.first()
        }.getOrDefault(AppSettings())
    }

    private fun execShell(
        channel: PrivilegeChannel,
        command: String,
        timeoutMs: Long = SHELL_TIMEOUT_MS,
    ): String? {
        val mode = when (channel) {
            PrivilegeChannel.ROOT -> ShellExecutionMode.ROOT
            PrivilegeChannel.SHIZUKU -> ShellExecutionMode.SHIZUKU
            PrivilegeChannel.NONE -> return null
        }
        val res = TaskManagerUtil.runShellCommandLineExplicit(
            command = command,
            mode = mode,
            timeoutMs = timeoutMs,
        )
        return if (res.exitCode == 0 || res.output.isNotBlank()) res.output else null
    }

    /**
     * 原版 PSS 刷新与 1.5 秒 CPU 轮询分离：微件每 20 秒在后台异步取一次
     * `dumpsys meminfo`，其余轮询继续沿用最近一次 PSS；应用管控中心强制等一次新鲜结果。
     */
    private fun requestPssRefreshIfStale(channel: PrivilegeChannel) {
        if (channel == PrivilegeChannel.NONE) return
        val now = SystemClock.elapsedRealtime()
        synchronized(pssLock) {
            val running = pssRefresh
            if (running != null && running.isActive) return
            if (cachedPssByPidKb.isNotEmpty() && now - pssRefreshStartedAtMs < PSS_REFRESH_INTERVAL_MS) return
            pssRefreshStartedAtMs = now
            pssRefresh = pssScope.async { fetchPss(channel) }
        }
    }

    private suspend fun awaitPssRefreshIfStale(channel: PrivilegeChannel) {
        if (channel == PrivilegeChannel.NONE) return
        val now = SystemClock.elapsedRealtime()
        val job = synchronized(pssLock) {
            val running = pssRefresh
            when {
                running != null && running.isActive -> running
                cachedPssByPidKb.isNotEmpty() && now - pssRefreshStartedAtMs < PSS_REFRESH_INTERVAL_MS -> null
                else -> {
                    pssRefreshStartedAtMs = now
                    pssScope.async { fetchPss(channel) }.also { pssRefresh = it }
                }
            }
        }
        if (job != null) {
            runCatching { job.await() }.onFailure { Log.w(TAG, "await PSS failed", it) }
        }
    }

    private suspend fun fetchPss(channel: PrivilegeChannel): Map<Int, Float> {
        val raw = runCatching { execShell(channel, PSS_COMMAND, PSS_TIMEOUT_MS) }
            .getOrElse {
                Log.w(TAG, "PSS shell failed: ${it.message.orEmpty()}")
                null
            }
        val parsed = raw?.let(::parsePssByPidKb).orEmpty()
        if (parsed.isNotEmpty()) {
            cachedPssByPidKb = parsed
        }
        return parsed
    }

    /** 解析 `Total PSS by process:` 输出，返回 pid → PSS kB；PSS 不可用时返回空 map。 */
    internal fun parsePssByPidKb(section: String): Map<Int, Float> {
        val map = HashMap<Int, Float>()
        section.lineSequence().forEach { line ->
            val match = pssPidLine.matchEntire(line.trim()) ?: return@forEach
            val pssKb = match.groupValues[1].replace(",", "").toFloatOrNull() ?: return@forEach
            val pid = match.groupValues[2].toIntOrNull() ?: return@forEach
            if (pssKb > 0f) map[pid] = pssKb
        }
        return map
    }

    private fun readSystemMemoryMb(context: Context): Triple<Float, Float, Float> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return Triple(0f, 1f, 0f)
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalMb = max(1f, info.totalMem / (1024f * 1024f))
        val availMb = max(0f, info.availMem / (1024f * 1024f))
        val usedMb = max(0f, totalMb - availMb)
        val percent = ((usedMb / totalMb) * 100f).coerceIn(0f, 100f)
        return Triple(usedMb, totalMb, percent)
    }

    private fun splitSections(raw: String): Map<String, String> {
        val map = HashMap<String, String>()
        var currentKey = "HEADER"
        val sb = StringBuilder()
        raw.lineSequence().forEach { line ->
            when (line.trim()) {
                "===RECENTS===" -> {
                    map[currentKey] = sb.toString()
                    sb.clear()
                    currentKey = "RECENTS"
                }
                "===CPU===" -> {
                    map[currentKey] = sb.toString()
                    sb.clear()
                    currentKey = "CPU"
                }
                "===PS===" -> {
                    map[currentKey] = sb.toString()
                    sb.clear()
                    currentKey = "PS"
                }
                "===STAT===" -> {
                    map[currentKey] = sb.toString()
                    sb.clear()
                    currentKey = "STAT"
                }
                "===SWAP===" -> {
                    map[currentKey] = sb.toString()
                    sb.clear()
                    currentKey = "SWAP"
                }
                else -> sb.append(line).append('\n')
            }
        }
        map[currentKey] = sb.toString()
        return map
    }

    private val topPkgRegex = Regex("([a-zA-Z0-9._]+)/")
    private val recentsPkgRegex = Regex("realActivity=\\{?([a-zA-Z0-9._]+)")

    private fun parseTopPackage(header: String): String {
        val match = topPkgRegex.find(header)
        return match?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun parseRecentPackages(recents: String): Set<String> {
        if (recents.isBlank()) return emptySet()
        return recentsPkgRegex.findAll(recents)
            .mapNotNull { it.groupValues.getOrNull(1) }
            .toSet()
    }

    private fun parseTotalCpuJiffies(cpuSection: String): Pair<Long, Long> {
        val line = cpuSection.lineSequence().firstOrNull { it.startsWith("cpu ") } ?: return 0L to 0L
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 8) return 0L to 0L
        var total = 0L
        for (i in 1..minOf(7, parts.lastIndex)) {
            total += parts[i].toLongOrNull() ?: 0L
        }
        val idle = (parts.getOrNull(4)?.toLongOrNull() ?: 0L) +
            (parts.getOrNull(5)?.toLongOrNull() ?: 0L)
        return total to idle
    }

    private fun parsePsEntries(psSection: String): List<PsEntry> {
        val list = ArrayList<PsEntry>()
        psSection.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("PID")) return@forEach
            val parts = trimmed.split(Regex("\\s+"), limit = 5)
            if (parts.size < 5) return@forEach
            val pid = parts[0].toIntOrNull() ?: return@forEach
            val uid = parseUidString(parts[1])
            val rssKb = parts[2].toFloatOrNull() ?: 0f
            val state = parts[3]
            val name = parts[4]
            list.add(
                PsEntry(
                    pid = pid,
                    uid = uid,
                    rssMb = rssKb / 1024f,
                    state = state,
                    name = name,
                ),
            )
        }
        return list
    }

    private fun parseUidString(raw: String): Int {
        raw.toIntOrNull()?.let { return it }
        return when {
            raw == "root" -> 0
            raw == "system" -> 1000
            raw == "shell" -> 2000
            raw.startsWith("u") && raw.contains("_a") -> {
                val appIdx = raw.substringAfter("_a").toIntOrNull() ?: 0
                10_000 + appIdx
            }
            else -> 1000
        }
    }

    // 解析 grep '^VmSwap:' /proc/[0-9]*/status 输出，例如
    // /proc/1234/status:VmSwap:\t 1536 kB，只认 VmSwap，返回 pid → MB。
    internal fun parsePidSwapMb(section: String): Map<Int, Float> {
        val map = HashMap<Int, Float>()
        for (line in section.lineSequence()) {
            val match = swapStatusRegex.matchEntire(line.trim()) ?: continue
            val pid = match.groupValues[1].toIntOrNull() ?: continue
            val kb = match.groupValues[2].replace(",", "").toFloatOrNull() ?: continue
            if (kb > 0f) {
                map[pid] = kb / 1024f
            }
        }
        return map
    }

    private val swapStatusRegex = Regex("""^/proc/(\d+)/status:\s*VmSwap:\s*([\d,]+)\s+kB\s*$""")

    private fun parsePidStats(statSection: String): Map<Int, PidStatSample> {
        val map = HashMap<Int, PidStatSample>()
        statSection.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("==>")) return@forEach
            val rparen = trimmed.lastIndexOf(')')
            if (rparen <= 0) return@forEach
            val pid = trimmed.substringBefore(' ').toIntOrNull() ?: return@forEach
            val rest = trimmed.substring(rparen + 1).trim().split(Regex("\\s+"))
            if (rest.size < 18) return@forEach
            val state = rest[0]
            val utime = rest[11].toLongOrNull() ?: 0L
            val stime = rest[12].toLongOrNull() ?: 0L
            val threads = rest[17].toIntOrNull() ?: 1
            map[pid] = PidStatSample(
                utimeStime = utime + stime,
                state = state,
                threads = max(1, threads),
            )
        }
        return map
    }

    private fun extractPackageName(rawName: String): String {
        val clean = rawName.substringBefore(' ')
        return clean.substringBefore(':')
    }

    private fun resolveAppMetadata(
        pm: PackageManager,
        packageName: String,
        uid: Int,
    ): AppMetadata? {
        if (!packageName.contains('.')) return null
        appMetaCache[packageName]?.let { return it }
        val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull() ?: return null
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(packageName)
        val isLaunchable = runCatching { pm.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val meta = AppMetadata(
            label = label.ifBlank { packageName },
            uid = uid,
            hasIcon = appInfo.icon != 0,
            isLaunchable = isLaunchable,
            isSystemApp = isSystem,
        )
        appMetaCache[packageName] = meta
        return meta
    }

    private fun classifyProcess(
        rawName: String,
        uid: Int,
        isSystemApp: Boolean,
        isLaunchable: Boolean,
        isForeground: Boolean,
        isRecentTask: Boolean,
        isInstalledApp: Boolean,
    ): ProcessCategory {
        if (uid < 10_000 || !isInstalledApp) {
            return ProcessCategory.SYSTEM
        }
        if (isSystemApp && !isLaunchable && !isForeground && !isRecentTask) {
            return ProcessCategory.SYSTEM
        }
        if (rawName.contains(':') && !isForeground) {
            return ProcessCategory.BACKGROUND
        }
        if (isForeground || isRecentTask || isLaunchable) {
            return ProcessCategory.APP
        }
        return ProcessCategory.BACKGROUND
    }

    private fun buildDisplayName(rawName: String, basePkg: String, appLabel: String?): String {
        if (appLabel.isNullOrBlank()) return rawName
        val suffix = rawName.substringAfter(':', "")
        return if (suffix.isNotEmpty() && !rawName.contains(' ')) {
            "$appLabel ($suffix)"
        } else {
            appLabel
        }
    }

    private fun formatProcessState(stateChar: String, isForeground: Boolean): String {
        if (isForeground) return "Foreground"
        return when (stateChar) {
            "R" -> "Running"
            "S" -> "Sleeping"
            "D" -> "DiskSleep"
            "Z" -> "Zombie"
            "T" -> "Stopped"
            else -> stateChar
        }
    }

    private fun readDiskSnapshot(context: Context): RunningStatusSnapshot? {
        val file = File(context.applicationContext.cacheDir, CACHE_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            if (obj.optInt("version", 0) != CACHE_VERSION) return null
            val channelName = obj.optString("channel", PrivilegeChannel.NONE.name)
            val channel = runCatching { PrivilegeChannel.valueOf(channelName) }.getOrDefault(PrivilegeChannel.NONE)
            val historyArr = obj.optJSONArray("cpuHistory") ?: JSONArray()
            val history = buildList {
                for (i in 0 until historyArr.length()) {
                    add(historyArr.optDouble(i, 0.0).toFloat())
                }
            }
            val topHogs = parseProcessArray(obj.optJSONArray("topHogs"))
            val processes = parseProcessArray(obj.optJSONArray("processes"))
            RunningStatusSnapshot(
                totalCpuPercent = obj.optDouble("totalCpuPercent", 0.0).toFloat(),
                totalMemUsedMb = obj.optDouble("totalMemUsedMb", 0.0).toFloat(),
                totalMemMaxMb = obj.optDouble("totalMemMaxMb", 1.0).toFloat(),
                memPercent = obj.optDouble("memPercent", 0.0).toFloat(),
                cpuHistory = history,
                topHogs = topHogs,
                processes = processes,
                channel = channel,
                topPackage = obj.optString("topPackage", ""),
                memoryIsPss = obj.optBoolean("memoryIsPss", false),
            )
        }.getOrNull()
    }

    private fun writeDiskSnapshotThrottled(context: Context, snapshot: RunningStatusSnapshot) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastDiskWriteElapsedMs < DISK_WRITE_THROTTLE_MS) return
        lastDiskWriteElapsedMs = now
        runCatching {
            val obj = JSONObject().apply {
                put("version", CACHE_VERSION)
                put("totalCpuPercent", snapshot.totalCpuPercent.toDouble())
                put("totalMemUsedMb", snapshot.totalMemUsedMb.toDouble())
                put("totalMemMaxMb", snapshot.totalMemMaxMb.toDouble())
                put("memPercent", snapshot.memPercent.toDouble())
                put("channel", snapshot.channel.name)
                put("topPackage", snapshot.topPackage)
                put("memoryIsPss", snapshot.memoryIsPss)
                put("cpuHistory", JSONArray().apply {
                    snapshot.cpuHistory.forEach { put(it.toDouble()) }
                })
                put("topHogs", encodeProcessArray(snapshot.topHogs))
                put("processes", encodeProcessArray(snapshot.processes))
            }
            File(context.applicationContext.cacheDir, CACHE_FILE_NAME).writeText(obj.toString())
        }.onFailure { error ->
            Log.w(TAG, "writeDiskSnapshot failed", error)
        }
    }

    private fun encodeProcessArray(list: List<RunningProcess>): JSONArray = JSONArray().apply {
        list.forEach { proc ->
            put(
                JSONObject().apply {
                    put("packageName", proc.packageName)
                    put("name", proc.name)
                    put("pid", proc.pid)
                    put("state", proc.state)
                    put("threads", proc.threads)
                    put("cpuPercent", proc.cpuPercent.toDouble())
                    put("memoryMb", proc.memoryMb.toDouble())
                    put("isRecentTask", proc.isRecentTask)
                    put("isSystem", proc.isSystem)
                    put("isForeground", proc.isForeground)
                    put("uid", proc.uid)
                    put("category", proc.category.name)
                    put("hasAppIcon", proc.hasAppIcon)
                    put("swapMb", proc.swapMb.toDouble())
                    put("pssMb", proc.pssMb.toDouble())
                },
            )
        }
    }

    private fun parseProcessArray(arr: JSONArray?): List<RunningProcess> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val catName = o.optString("category", ProcessCategory.APP.name)
                val cat = runCatching { ProcessCategory.valueOf(catName) }.getOrDefault(ProcessCategory.APP)
                add(
                    RunningProcess(
                        packageName = o.optString("packageName"),
                        name = o.optString("name"),
                        pid = o.optInt("pid", 0),
                        state = o.optString("state"),
                        threads = o.optInt("threads", 1),
                        cpuPercent = o.optDouble("cpuPercent", 0.0).toFloat(),
                        memoryMb = o.optDouble("memoryMb", 0.0).toFloat(),
                        isRecentTask = o.optBoolean("isRecentTask", false),
                        isSystem = o.optBoolean("isSystem", false),
                        isForeground = o.optBoolean("isForeground", false),
                        uid = o.optInt("uid", 0),
                        category = cat,
                        hasAppIcon = o.optBoolean("hasAppIcon", false),
                        swapMb = o.optDouble("swapMb", 0.0).toFloat(),
                        pssMb = o.optDouble("pssMb", 0.0).toFloat(),
                    ),
                )
            }
        }
    }
}
