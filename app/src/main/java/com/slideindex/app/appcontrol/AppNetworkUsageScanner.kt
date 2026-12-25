package com.slideindex.app.appcontrol

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import com.slideindex.app.data.AppInfo
import com.slideindex.app.util.PermissionHelper
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AppNetworkUsageEntry(
    val packageName: String,
    val label: String,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val cellRxBytes: Long,
    val cellTxBytes: Long,
    val isSystemSpecial: Boolean,
) {
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
    val cellTotalBytes: Long get() = cellRxBytes + cellTxBytes
    val totalBytes: Long get() = wifiTotalBytes + cellTotalBytes
}

internal data class AppNetworkUsageSnapshot(
    val spanKey: String,
    val hasUsageAccess: Boolean,
    val deviceWifiRx: Long = 0L,
    val deviceWifiTx: Long = 0L,
    val deviceCellRx: Long = 0L,
    val deviceCellTx: Long = 0L,
    val entries: List<AppNetworkUsageEntry> = emptyList(),
    val queriedAtMs: Long = 0L,
) {
    val deviceWifiTotal: Long get() = deviceWifiRx + deviceWifiTx
    val deviceCellTotal: Long get() = deviceCellRx + deviceCellTx
}

/** 原版 SHIELD · Network traffic：按 Wi-Fi / 蜂窝统计每个应用的收发字节。 */
internal object AppNetworkUsageScanner {
    val SPAN_OPTIONS = listOf("1H", "TODAY", "7D", "30D")
    val TRANSPORT_OPTIONS = listOf("ALL", "WIFI", "CELL")

    fun resolveWindow(spanKey: String, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val start = when (spanKey) {
            "1H" -> (nowMs - 3_600_000L).coerceAtLeast(0L)
            "TODAY" -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            "30D" -> (nowMs - 30L * 24L * 3_600_000L).coerceAtLeast(0L)
            else -> (nowMs - 7L * 24L * 3_600_000L).coerceAtLeast(0L)
        }
        return start to nowMs
    }

    suspend fun scan(
        context: Context,
        spanKey: String,
        apps: List<AppInfo>,
    ): AppNetworkUsageSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!PermissionHelper.hasUsageAccess(context)) {
            return@withContext AppNetworkUsageSnapshot(spanKey, hasUsageAccess = false, queriedAtMs = now)
        }
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext AppNetworkUsageSnapshot(spanKey, hasUsageAccess = false, queriedAtMs = now)
        val (startMs, endMs) = resolveWindow(spanKey, now)
        val uidWifi = HashMap<Int, LongArray>()
        val uidCell = HashMap<Int, LongArray>()
        val (sumWRx, sumWTx) = collectUidBuckets(
            nsm, ConnectivityManager.TYPE_WIFI, startMs, endMs, uidWifi,
        )
        val hasCellular = AppFirewallControl.hasCellularCapability(context)
        val (sumCRx, sumCTx) = if (hasCellular) {
            collectUidBuckets(nsm, ConnectivityManager.TYPE_MOBILE, startMs, endMs, uidCell)
        } else {
            0L to 0L
        }
        val (devWRx, devWTx) = queryDeviceTotals(nsm, ConnectivityManager.TYPE_WIFI, startMs, endMs)
        val (devCRx, devCTx) = if (hasCellular) {
            queryDeviceTotals(nsm, ConnectivityManager.TYPE_MOBILE, startMs, endMs)
        } else {
            0L to 0L
        }
        val labels = apps.associate { it.packageName to it.label }
        val pm = context.packageManager
        val merged = linkedMapOf<String, AppNetworkUsageEntry>()
        val allUids = uidWifi.keys + uidCell.keys
        for (uid in allUids) {
            val w = uidWifi[uid]
            val c = uidCell[uid]
            val wRx = w?.get(0) ?: 0L
            val wTx = w?.get(1) ?: 0L
            val cRx = c?.get(0) ?: 0L
            val cTx = c?.get(1) ?: 0L
            if (wRx + wTx + cRx + cTx <= 0L) continue
            val identity = resolveUidIdentity(pm, uid, labels)
            val existing = merged[identity.first]
            merged[identity.first] = if (existing == null) {
                AppNetworkUsageEntry(identity.first, identity.second, wRx, wTx, cRx, cTx, identity.third)
            } else {
                existing.copy(
                    wifiRxBytes = existing.wifiRxBytes + wRx,
                    wifiTxBytes = existing.wifiTxBytes + wTx,
                    cellRxBytes = existing.cellRxBytes + cRx,
                    cellTxBytes = existing.cellTxBytes + cTx,
                )
            }
        }
        AppNetworkUsageSnapshot(
            spanKey = spanKey,
            hasUsageAccess = true,
            deviceWifiRx = maxOf(devWRx, sumWRx),
            deviceWifiTx = maxOf(devWTx, sumWTx),
            deviceCellRx = maxOf(devCRx, sumCRx),
            deviceCellTx = maxOf(devCTx, sumCTx),
            entries = merged.values.sortedByDescending { it.totalBytes },
            queriedAtMs = now,
        )
    }

    private fun collectUidBuckets(
        nsm: NetworkStatsManager,
        networkType: Int,
        startMs: Long,
        endMs: Long,
        out: MutableMap<Int, LongArray>,
    ): Pair<Long, Long> {
        var rxTotal = 0L
        var txTotal = 0L
        var stats: NetworkStats? = null
        try {
            stats = nsm.querySummary(networkType, null, startMs, endMs)
            val bucket = NetworkStats.Bucket()
            while (stats != null && stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val rx = bucket.rxBytes.coerceAtLeast(0L)
                val tx = bucket.txBytes.coerceAtLeast(0L)
                if (rx == 0L && tx == 0L) continue
                rxTotal += rx
                txTotal += tx
                val arr = out.getOrPut(bucket.uid) { LongArray(2) }
                arr[0] += rx
                arr[1] += tx
            }
        } catch (_: Throwable) {
            // OEM 可能限制历史 UID bucket；返回已收集部分，不伪造数据。
        } finally {
            try {
                stats?.close()
            } catch (_: Throwable) {
            }
        }
        return rxTotal to txTotal
    }

    private fun queryDeviceTotals(
        nsm: NetworkStatsManager,
        networkType: Int,
        startMs: Long,
        endMs: Long,
    ): Pair<Long, Long> {
        try {
            val bucket = nsm.querySummaryForDevice(networkType, null, startMs, endMs) ?: return 0L to 0L
            return bucket.rxBytes.coerceAtLeast(0L) to bucket.txBytes.coerceAtLeast(0L)
        } catch (_: Throwable) {
            return 0L to 0L
        }
    }

    private fun resolveUidIdentity(
        pm: android.content.pm.PackageManager,
        uid: Int,
        labels: Map<String, String>,
    ): Triple<String, String, Boolean> {
        when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> return Triple("uid:removed", "Removed Apps", true)
            NetworkStats.Bucket.UID_TETHERING -> return Triple("uid:tethering", "Hotspot & Tethering", true)
            Process.SYSTEM_UID -> return Triple("android", "Android OS", true)
            0 -> return Triple("uid:root", "Android Kernel / OS", true)
        }
        val pkgs = try {
            pm.getPackagesForUid(uid)
        } catch (_: Throwable) {
            null
        }
        if (pkgs.isNullOrEmpty()) return Triple("uid:$uid", "System Service ($uid)", true)
        val primary = pkgs.firstOrNull { labels.containsKey(it) }
            ?: pkgs.firstOrNull {
                try {
                    pm.getLaunchIntentForPackage(it) != null
                } catch (_: Throwable) {
                    false
                }
            }
            ?: pkgs[0]
        val label = labels[primary] ?: try {
            pm.getApplicationLabel(pm.getApplicationInfo(primary, 0)).toString()
        } catch (_: Throwable) {
            primary
        }
        return Triple(primary, label, false)
    }
}
