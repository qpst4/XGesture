package com.slideindex.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.CopyOnWriteArraySet

/**
 * 动态管理无障碍服务的 [AccessibilityServiceInfo.flags]，以租约制按需升降级：
 * - 待机只保留基础标志，剥离 `FLAG_INCLUDE_NOT_IMPORTANT_VIEWS`、`FLAG_REPORT_VIEW_IDS` 与
 *   `FLAG_REQUEST_FILTER_KEY_EVENTS`，降低日常滑动时的跨进程节点打包与按键分发开销；
 * - 物理按键映射开启时按需挂起按键拦截；
 * - 取词 / 自动填充 / 全局复制 / 悬浮指针等主动扫描场景申请短暂租约，到期自动收回；
 * - 写入前做幂等比对，标志位未变化绝不发起 `setServiceInfo` Binder IPC。
 */
object AccessibilityFlagCoordinator {

    private const val TAG = "A11yFlagCoord"
    private const val MIN_LEASE_MS = 500L
    private const val MAX_LEASE_MS = 15_000L
    private const val DEFAULT_LEASE_MS = 5_000L

    internal const val BASE_FLAGS: Int =
        AccessibilityServiceInfo.DEFAULT or
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
            AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR

    internal const val DEEP_SCAN_FLAGS: Int =
        AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS

    internal const val KEY_FILTER_FLAG: Int =
        AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS

    private val mainHandler = Handler(Looper.getMainLooper())
    private val deepScanHolders = CopyOnWriteArraySet<String>()

    @Volatile
    private var keyFilterRequired: Boolean = false

    @Volatile
    private var deepScanLeaseUntilUptimeMs: Long = 0L

    @Volatile
    private var serviceRef: AccessibilityService? = null

    private val leaseExpiryRunnable = Runnable {
        syncFlags(serviceRef)
    }

    internal fun computeDesiredFlags(
        nowUptimeMs: Long,
        keyFilter: Boolean,
        hasActiveHolders: Boolean,
        leaseUntilMs: Long,
    ): Int {
        var flags = BASE_FLAGS
        if (keyFilter) {
            flags = flags or KEY_FILTER_FLAG
        }
        if (hasActiveHolders || nowUptimeMs < leaseUntilMs) {
            flags = flags or DEEP_SCAN_FLAGS
        }
        return flags
    }

    fun attach(service: AccessibilityService) {
        serviceRef = service
        syncFlags(service)
    }

    fun detach(service: AccessibilityService) {
        if (serviceRef === service) {
            serviceRef = null
        }
        mainHandler.removeCallbacks(leaseExpiryRunnable)
    }

    fun setKeyFilterRequired(required: Boolean) {
        if (keyFilterRequired == required) return
        keyFilterRequired = required
        syncFlags(serviceRef)
    }

    fun acquireDeepScanHolder(tag: String) {
        if (deepScanHolders.add(tag)) {
            syncFlags(serviceRef)
        }
    }

    fun releaseDeepScanHolder(tag: String) {
        if (deepScanHolders.remove(tag)) {
            syncFlags(serviceRef)
        }
    }

    fun acquireDeepScanLease(durationMs: Long = DEFAULT_LEASE_MS) {
        val clamped = durationMs.coerceIn(MIN_LEASE_MS, MAX_LEASE_MS)
        val now = SystemClock.uptimeMillis()
        val targetUntil = now + clamped
        if (targetUntil > deepScanLeaseUntilUptimeMs) {
            deepScanLeaseUntilUptimeMs = targetUntil
        }
        syncFlags(serviceRef)
        mainHandler.removeCallbacks(leaseExpiryRunnable)
        mainHandler.postDelayed(leaseExpiryRunnable, clamped + 50L)
    }

    fun syncFlags(service: AccessibilityService? = serviceRef) {
        val target = service ?: return
        val apply = {
            runCatching {
                val info = target.serviceInfo ?: return@runCatching
                val desired = computeDesiredFlags(
                    nowUptimeMs = SystemClock.uptimeMillis(),
                    keyFilter = keyFilterRequired,
                    hasActiveHolders = deepScanHolders.isNotEmpty(),
                    leaseUntilMs = deepScanLeaseUntilUptimeMs,
                )
                if (info.flags == desired) return@runCatching
                info.flags = desired
                target.serviceInfo = info
                Log.i(
                    TAG,
                    "syncFlags: applied flags=0x${Integer.toHexString(desired)} " +
                        "(keyFilter=$keyFilterRequired holders=${deepScanHolders.size})",
                )
            }.onFailure {
                Log.w(TAG, "syncFlags failed: ${it.javaClass.simpleName}: ${it.message}")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            apply()
        } else {
            mainHandler.post { apply() }
        }
    }
}
