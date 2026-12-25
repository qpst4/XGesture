package com.slideindex.app.appcontrol

import kotlin.math.roundToLong

/**
 * 应用后台消耗诊断里可展示的一条 CPU 信号。
 *
 * [percent] 是 `dumpsys cpuinfo` 本次采样窗口内的进程占用合计，不是单核百分比，
 * 多个进程的合计可能超过 100。
 */
internal data class CpuAppLoad(
    val packageName: String,
    val percent: Float,
    val processCount: Int,
    val cpuTimeSec: Long = 0L,
    val foregroundMinutes: Long? = null,
    val backgroundHog: Boolean = false,
)

/**
 * 当前仍被持有的 WakeLock 按应用聚合后的结果。
 *
 * [names] 只保留可读的锁名用于排错，不参与展示归并。
 */
internal data class WakeLockAppLoad(
    val packageName: String,
    val lockCount: Int,
    val totalHeldMs: Long,
    val longestHeldMs: Long,
    val names: List<String>,
    /** 原版叫 BG AWAKE ACTIVITY：没有活跃锁时，用 CPU 活动估算的替代条目。 */
    val estimatedFromCpu: Boolean = false,
)

/**
 * `dumpsys batterystats --charged` 的「Estimated power use (mAh)」段落，按应用聚合。
 */
internal data class BatteryAppUse(
    val packageName: String,
    val estimatedMah: Float,
    val foregroundMs: Long,
    val backgroundMs: Long,
    val foregroundServiceMs: Long,
    val cachedMs: Long,
)

/**
 * 解析 `dumpsys` 纯文本。这里不访问 Android API，方便直接写 JVM 单测固定各种 ROM 文本口径。
 */
internal object AppDrainParsers {
    private val CPU_LINE = Regex("""^\s*([0-9]+(?:\.[0-9]+)?)%\s+\d+/(\S+).*$""")
    private val PS_LINE = Regex("""^\s*([0-9]+(?:\.[0-9]+)?)\s+(?:(\d+)-)?(?:(\d+):)?(\d+):(\d+)\s+([a-zA-Z0-9._]+)(?::\S+)?\s*$""")
    private val WAKE_LOCK_LINE = Regex("""^\s*([A-Z0-9_]+_WAKE_LOCK)\s+'([^']*)'(.*)$""")
    private val DIRECT_UID = Regex("""\buid=(\d+)""")
    private val WORK_SOURCE = Regex("""\bws=WorkSource\{(.*?)\}""")
    private val WORK_SOURCE_UID = Regex("""(?<!\d)(\d{3,7})(?!\d)""")
    private val ACQ = Regex("""\bACQ=([+-]?[0-9A-Za-z.]+)""")
    private val DURATION_TOKEN = Regex("""(\d+(?:\.\d+)?)\s*(ms|d|h|m|s)""")
    private val BATTERY_LINE = Regex("""^\s*UID\s+(\S+):\s+([0-9]+(?:\.[0-9]+)?)\s*(.*)$""")
    private val BATTERY_PART = Regex("""\b(fgs|fg|bg|cached):\s*([0-9]+(?:\.[0-9]+)?)(?:\s*\(([^)]+)\))?""")
    private val USER_APP_UID = Regex("""^u(\d+)a(\d+)$""")

    /**
     * CPU 行形如 `63% 9020/com.example.app: 42% user + 20% kernel`。
     * 同一包可能有 `:push` / `:remote` 等多进程，按主包名合并。
     */
    fun parseCpuInfo(
        output: String,
        knownPackages: Set<String>,
        foregroundMinutes: Map<String, Long>? = null,
    ): List<CpuAppLoad> {
        data class Acc(var percent: Float = 0f, var processCount: Int = 0, var cpuTimeSec: Long = 0L)

        val stats = linkedMapOf<String, Acc>()
        val sections = output.split("===PS===", limit = 2)
        sections[0].lineSequence().forEach { line ->
            val match = CPU_LINE.matchEntire(line.trimEnd()) ?: return@forEach
            val percent = match.groupValues[1].toFloatOrNull() ?: return@forEach
            if (percent <= 0f) return@forEach
            val processName = match.groupValues[2].trimEnd(':')
            val packageName = processName.substringBefore(':')
            if (packageName !in knownPackages) return@forEach
            val acc = stats.getOrPut(packageName) { Acc() }
            acc.percent += percent
            acc.processCount += 1
        }
        if (sections.size == 2) {
            sections[1].lineSequence().forEach { line ->
                val match = PS_LINE.matchEntire(line) ?: return@forEach
                val pct = match.groupValues[1].toFloatOrNull() ?: return@forEach
                val days = match.groupValues[2].toLongOrNull() ?: 0L
                val hours = match.groupValues[3].toLongOrNull() ?: 0L
                val mins = match.groupValues[4].toLongOrNull() ?: 0L
                val secs = match.groupValues[5].toLongOrNull() ?: 0L
                val packageName = match.groupValues[6].substringBefore(':')
                if (packageName !in knownPackages) return@forEach
                val totalSec = days * 86_400L + hours * 3_600L + mins * 60L + secs
                if (pct <= 0.1f && totalSec < 15L) return@forEach
                val acc = stats.getOrPut(packageName) { Acc() }
                if (pct > acc.percent) acc.percent = pct
                if (acc.processCount == 0) acc.processCount = 1
                acc.cpuTimeSec += totalSec
            }
        }
        return stats.map { (packageName, acc) ->
            val percent = acc.percent
            val fgMin = foregroundMinutes?.get(packageName)
            val cpuMin = acc.cpuTimeSec / 60L
            val backgroundHog = fgMin != null &&
                (percent >= 2.0f || cpuMin >= 8L) &&
                fgMin <= maxOf(2L, cpuMin / 4L)
            CpuAppLoad(
                packageName = packageName,
                percent = percent,
                processCount = acc.processCount,
                cpuTimeSec = acc.cpuTimeSec,
                foregroundMinutes = fgMin,
                backgroundHog = backgroundHog,
            )
        }.sortedWith(
            compareByDescending<CpuAppLoad> { it.percent }.thenBy { it.packageName }
        )
    }

    /**
     * 只解析 `dumpsys power` 当前活跃的 `Wake Locks` 行。锁的 UID 可能属于系统进程，
     * 真正的应用调用方在 `ws=WorkSource{...}` 里，所以两处 UID 都收集并按已安装包过滤。
     */
    fun parseActiveWakeLocks(
        output: String,
        uidToPackages: Map<Int, List<String>>,
    ): List<WakeLockAppLoad> {
        val locks = linkedMapOf<String, WakeLockAccumulator>()
        output.lineSequence().forEach { line ->
            val match = WAKE_LOCK_LINE.matchEntire(line) ?: return@forEach
            val lockName = match.groupValues[2].ifBlank { match.groupValues[1] }
            val tail = match.groupValues[3]
            val workSource = WORK_SOURCE.find(tail)?.groupValues?.get(1).orEmpty()
            val sourceUids = WORK_SOURCE_UID.findAll(workSource)
                .map { it.groupValues[1].toInt() }
                .toList()
            val directUid = DIRECT_UID.find(tail)?.groupValues?.get(1)?.toIntOrNull()
            val candidateUids = (sourceUids + listOfNotNull(directUid)).distinct()
            val packages = candidateUids.flatMap { uidToPackages[it].orEmpty() }.distinct()
            if (packages.isEmpty()) return@forEach
            val heldMs = parseDurationToMs(ACQ.find(tail)?.groupValues?.get(1).orEmpty())
            packages.forEach { packageName ->
                val acc = locks.getOrPut(packageName) { WakeLockAccumulator() }
                acc.lockCount += 1
                acc.totalHeldMs += heldMs
                acc.longestHeldMs = maxOf(acc.longestHeldMs, heldMs)
                if (acc.names.size < MAX_LOCK_NAMES) acc.names += lockName
            }
        }
        return locks.map { (packageName, acc) ->
            WakeLockAppLoad(
                packageName = packageName,
                lockCount = acc.lockCount,
                totalHeldMs = acc.totalHeldMs,
                longestHeldMs = acc.longestHeldMs,
                names = acc.names,
            )
        }.sortedWith(
            compareByDescending<WakeLockAppLoad> { it.totalHeldMs }
                .thenByDescending { it.lockCount }
                .thenBy { it.packageName }
        )
    }

    /**
     * 只解析 `Estimated power use (mAh)` 小节，避免把其它段落里同名 UID 行混进来。
     * UID 形如 `u0a383`，对应主用户 UID 10383。
     */
    fun parseBatteryUsage(
        output: String,
        uidToPackages: Map<Int, List<String>>,
    ): List<BatteryAppUse> {
        val totals = linkedMapOf<String, BatteryAccumulator>()
        var inSection = false
        var sawEntry = false
        for (rawLine in output.lineSequence()) {
            val trimmed = rawLine.trim()
            if (!inSection) {
                if (trimmed.startsWith("Estimated power use (mAh)")) inSection = true
                continue
            }
            if (trimmed.startsWith("UID ")) {
                val match = BATTERY_LINE.matchEntire(rawLine) ?: continue
                val uid = parseBatteryUid(match.groupValues[1]) ?: continue
                val packages = uidToPackages[uid] ?: continue
                val estimatedMah = match.groupValues[2].toFloatOrNull() ?: continue
                val rest = match.groupValues[3]
                val parts = BATTERY_PART.findAll(rest).associate { part ->
                    part.groupValues[1] to part.groupValues[3]
                }
                val fg = parseDurationToMs(parts["fg"].orEmpty())
                val bg = parseDurationToMs(parts["bg"].orEmpty())
                val fgs = parseDurationToMs(parts["fgs"].orEmpty())
                val cached = parseDurationToMs(parts["cached"].orEmpty())
                sawEntry = true
                packages.forEach { packageName ->
                    val acc = totals.getOrPut(packageName) { BatteryAccumulator() }
                    acc.mah += estimatedMah
                    acc.foregroundMs += fg
                    acc.backgroundMs += bg
                    acc.foregroundServiceMs += fgs
                    acc.cachedMs += cached
                }
            } else if (sawEntry) {
                // 第一段 UID 列表之后遇到空行/其它小节就结束，防止继续扫到其它表。
                break
            }
        }
        return totals.map { (packageName, acc) ->
            BatteryAppUse(
                packageName = packageName,
                estimatedMah = acc.mah,
                foregroundMs = acc.foregroundMs,
                backgroundMs = acc.backgroundMs,
                foregroundServiceMs = acc.foregroundServiceMs,
                cachedMs = acc.cachedMs,
            )
        }.filter { it.estimatedMah > 0f }
            .sortedWith(
                compareByDescending<BatteryAppUse> { it.estimatedMah }
                    .thenBy { it.packageName }
            )
    }

    /**
     * `dumpsys` 的时长格式：`59m 41s 708ms`、`4m55s362ms`、`1h 10m 53s 643ms`。
     * 兼容有无空格，返回毫秒；无法解析时返回 0。
     */
    fun parseDurationToMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        var total = 0.0
        DURATION_TOKEN.findAll(raw).forEach { match ->
            val value = match.groupValues[1].toDoubleOrNull() ?: return@forEach
            val multiplier = when (match.groupValues[2]) {
                "d" -> 86_400_000.0
                "h" -> 3_600_000.0
                "m" -> 60_000.0
                "s" -> 1_000.0
                "ms" -> 1.0
                else -> 0.0
            }
            total += value * multiplier
        }
        return total.roundToLong()
    }

    /** 给 UI 用的紧凑时长，不依赖 Locale，避免 unit 文案分裂。 */
    fun formatDurationCompact(ms: Long): String {
        if (ms <= 0L) return "0s"
        val totalSeconds = ms / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> if (minutes > 0L) "${hours}h ${minutes}m" else "${hours}h"
            minutes > 0L -> if (seconds > 0L) "${minutes}m ${seconds}s" else "${minutes}m"
            else -> "${seconds}s"
        }
    }

    private fun parseBatteryUid(raw: String): Int? {
        USER_APP_UID.matchEntire(raw)?.let { match ->
            val user = match.groupValues[1].toIntOrNull() ?: return null
            val appId = match.groupValues[2].toIntOrNull() ?: return null
            return user * 100_000 + 10_000 + appId
        }
        return raw.toIntOrNull()
    }

    private data class WakeLockAccumulator(
        var lockCount: Int = 0,
        var totalHeldMs: Long = 0L,
        var longestHeldMs: Long = 0L,
        val names: MutableList<String> = mutableListOf(),
    )

    private data class BatteryAccumulator(
        var mah: Float = 0f,
        var foregroundMs: Long = 0L,
        var backgroundMs: Long = 0L,
        var foregroundServiceMs: Long = 0L,
        var cachedMs: Long = 0L,
    )

    private const val MAX_LOCK_NAMES = 4
}
