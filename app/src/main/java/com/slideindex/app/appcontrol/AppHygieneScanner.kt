package com.slideindex.app.appcontrol

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.slideindex.app.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AppHygieneEntry(
    val packageName: String,
    val label: String,
    val targetSdk: Int,
    val lastUpdateTime: Long,
    val firstInstallTime: Long,
    val daysSinceUsed: Int?,
    val noUsageRecord: Boolean,
    val flags: Int,
) {
    val isLowSdk: Boolean get() = flags and AppHygieneScanner.FLAG_LOW_SDK != 0
    val isStale: Boolean get() = flags and AppHygieneScanner.FLAG_STALE != 0
    val isDormant: Boolean get() = flags and (AppHygieneScanner.FLAG_DORMANT_30 or AppHygieneScanner.FLAG_DORMANT_90) != 0
    val flagCount: Int
        get() = Integer.bitCount(flags and (AppHygieneScanner.FLAG_LOW_SDK or AppHygieneScanner.FLAG_STALE)) + if (isDormant) 1 else 0
}

internal data class AppHygieneScan(
    val entries: List<AppHygieneEntry>,
    val hasUsageAccess: Boolean,
    val scannedAtMs: Long,
)

/**
 * 原版 Culprit Hunter「Old Apps」页的三类卫生信号：低 targetSdk、长期未更新、长期未使用。
 * 没有 Usage Access 时不会把未知的“未使用”当成休眠，和原版一致。
 */
internal object AppHygieneScanner {
    const val LOW_SDK_BELOW = 31
    const val STALE_MONTHS = 12
    const val DORMANT_SOFT_DAYS = 30
    const val DORMANT_HARD_DAYS = 60
    const val FILTER_ALL = "all"
    const val FILTER_SDK = "sdk"
    const val FILTER_STALE = "stale"
    const val FILTER_DORMANT = "dormant"

    const val FLAG_LOW_SDK = 1
    const val FLAG_STALE = 2
    const val FLAG_DORMANT_30 = 4
    const val FLAG_DORMANT_90 = 8
    private const val DAY_MS = 86_400_000L
    private const val USAGE_WINDOW_DAYS = 365L
    private const val AVG_MONTH_MS = 2_629_800_000L

    data class Evaluation(val flags: Int, val daysSinceUsed: Int?, val noUsageRecord: Boolean)

    fun evaluate(
        targetSdkVersion: Int,
        lastUpdateTime: Long,
        firstInstallTime: Long,
        lastUsedTime: Long?,
        usageReliable: Boolean,
        now: Long = System.currentTimeMillis(),
    ): Evaluation {
        var flags = 0
        if (targetSdkVersion < LOW_SDK_BELOW) flags = flags or FLAG_LOW_SDK
        if (lastUpdateTime in 1 until now - STALE_MONTHS * AVG_MONTH_MS) flags = flags or FLAG_STALE
        var days: Int? = null
        var noRecord = false
        if (usageReliable) {
            val lastUsed = lastUsedTime ?: 0L
            if (lastUsed > 0L) days = ((now - lastUsed) / DAY_MS).toInt().coerceAtLeast(0)
            else if (firstInstallTime in 1..(now - DORMANT_HARD_DAYS * DAY_MS)) noRecord = true
            val effectiveDays = days ?: if (noRecord) DORMANT_HARD_DAYS else 0
            flags = when {
                effectiveDays >= DORMANT_HARD_DAYS -> flags or FLAG_DORMANT_90
                effectiveDays >= DORMANT_SOFT_DAYS -> flags or FLAG_DORMANT_30
                else -> flags
            }
        }
        return Evaluation(flags, days, noRecord)
    }

    suspend fun scan(context: Context): AppHygieneScan = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val usageMap = if (PermissionHelper.hasUsageAccess(context)) {
            lastUsedByPackage(context, now)
        } else {
            null
        }
        val usageReliable = !usageMap.isNullOrEmpty()
        val packages = try {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        } catch (_: Throwable) {
            emptyList()
        }
        val out = ArrayList<AppHygieneEntry>()
        for (pi in packages) {
            val ai = pi.applicationInfo ?: continue
            if (!ai.enabled) continue
            if (pi.packageName == context.packageName) continue
            val isSystem = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val isUpdatedSystem = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
            if (isSystem || isUpdatedSystem) continue
            val overlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ai.isResourceOverlay
            if (overlay) continue
            if (pm.getLaunchIntentForPackage(pi.packageName) == null) continue
            val eval = evaluate(
                targetSdkVersion = ai.targetSdkVersion,
                lastUpdateTime = pi.lastUpdateTime,
                firstInstallTime = pi.firstInstallTime,
                lastUsedTime = usageMap?.get(pi.packageName),
                usageReliable = usageReliable,
                now = now,
            )
            if (eval.flags == 0) continue
            out += AppHygieneEntry(
                packageName = pi.packageName,
                label = try {
                    pm.getApplicationLabel(ai).toString()
                } catch (_: Throwable) {
                    pi.packageName
                },
                targetSdk = ai.targetSdkVersion,
                lastUpdateTime = pi.lastUpdateTime,
                firstInstallTime = pi.firstInstallTime,
                daysSinceUsed = eval.daysSinceUsed,
                noUsageRecord = eval.noUsageRecord,
                flags = eval.flags,
            )
        }
        out.sortWith(compareByDescending<AppHygieneEntry> { it.flagCount }.thenBy { it.lastUpdateTime })
        AppHygieneScan(out, usageReliable, now)
    }

    private fun lastUsedByPackage(context: Context, now: Long): Map<String, Long>? = try {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        usm?.queryAndAggregateUsageStats(now - USAGE_WINDOW_DAYS * DAY_MS, now)
            ?.mapValues { it.value.lastTimeUsed }
    } catch (_: Throwable) {
        null
    }
}
