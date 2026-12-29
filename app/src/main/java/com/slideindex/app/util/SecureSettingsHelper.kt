package com.slideindex.app.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.slideindex.app.overlay.OverlayStatePort
import com.slideindex.app.service.AccessibilityEntryList
import com.slideindex.app.service.AccessibilityRebindLedger
import com.slideindex.app.service.RebindAction
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.service.decideRebind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SecureSettingsHelper {

    const val PERMISSION = Manifest.permission.WRITE_SECURE_SETTINGS

    /**
     * 重绑时两次写之间的默认间隔：覆盖安装/被杀之后，系统需要观察到一次真正的「解绑」。
     *
     * 真机实测（本仓库注释与线上反馈一致）：60ms 会被 ContentObserver 合并成一次写，
     * 等于没解绑；3s 稳定生效。这里取 2.5s 折中——既稳定，又不至于让恢复流程等太久。
     */
    const val DEFAULT_REBIND_GAP_MS = 2_500L
    private const val MIN_REBIND_GAP_MS = 800L

    fun hasWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun adbGrantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} $PERMISSION"

    fun grantViaPrivilegedShell(context: Context): Boolean {
        if (!TaskManagerUtil.hasPrivilegedAccess()) return false
        val packageName = context.packageName
        val granted = TaskManagerUtil.runShellCommand("pm", "grant", packageName, PERMISSION)
        return granted && hasWriteSecureSettings(context)
    }

    fun grantViaShizuku(context: Context): Boolean = grantViaPrivilegedShell(context)

    /**
     * Re-enables this app's accessibility service via Secure settings when permission is granted.
     * Returns true when accessibility is enabled after the call.
     */
    fun ensureAccessibilityEnabled(context: Context): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        if (PermissionHelper.isAccessibilityServiceEnabled(context)) return true

        val serviceId = selfServiceId(context)
        val resolver = context.contentResolver
        val before = enabledServicesRaw(context)
        val after = AccessibilityEntryList.withEntry(before, serviceId)
        if (after != before) {
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                after,
            )
        }
        Settings.Secure.putInt(
            resolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            1,
        )
        AccessibilityRebindLedger.record(context, "ensure", before, after)
        return PermissionHelper.isAccessibilityServiceEnabled(context)
    }

    /**
     * Toggles our accessibility entry in Secure settings so the system re-binds the service.
     * Use when settings show enabled but [SlideIndexAccessibilityService] is not connected yet.
     *
     * 两次写之间必须有足够间隔（[gapMs]）：AccessibilityManagerService 的 ContentObserver 会把挨在
     * 一起的两次写合并成一次，等于没有解绑，系统也就不会重新绑定（实测 60ms 无效、3s 有效）。
     * 间隔在 IO 线程上阻塞等待，调用方保持挂起，不阻塞主线程。
     */
    suspend fun nudgeAccessibilityRebind(
        context: Context,
        gapMs: Long = DEFAULT_REBIND_GAP_MS,
    ): Boolean = withContext(Dispatchers.IO) {
        nudgeAccessibilityRebindBlocking(context, gapMs)
    }

    /**
     * 上一轮「先删后写回」被进程死亡打断时，把条目补回来。
     *
     * 这是整条自愈链里唯一会“无条件下次写回”的路径，因此必须满足两个前提：
     * 1. 写权限还在；
     * 2. 落盘的中断标记仍在 TTL 内（[AccessibilityRebindLedger.PENDING_TTL_MS]）——
     *    超时只清标记，不写回，避免把用户后来手动关掉的服务又打开。
     *
     * @return 补回后条目是否处于启用状态
     */
    fun restorePendingRebindIfNeeded(context: Context): Boolean {
        val since = AccessibilityRebindLedger.pendingSince(context)
        if (since <= 0L) return false
        if (!AccessibilityRebindLedger.isPending(context)) {
            // 标记过期：只清账，不写系统设置。
            AccessibilityRebindLedger.record(context, "pending-expired")
            AccessibilityRebindLedger.clear(context)
            return false
        }
        if (!hasWriteSecureSettings(context)) return false

        val resolver = context.contentResolver
        val serviceId = selfServiceId(context)
        val before = enabledServicesRaw(context)
        val after = AccessibilityEntryList.withEntry(before, serviceId)
        if (after != before) {
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                after,
            )
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            AccessibilityRebindLedger.record(context, "restore-pending", before, after)
        }
        AccessibilityRebindLedger.clear(context)
        return PermissionHelper.isAccessibilityServiceEnabled(context)
    }

    private fun nudgeAccessibilityRebindBlocking(context: Context, gapMs: Long): Boolean {
        if (!hasWriteSecureSettings(context)) return false

        val serviceId = selfServiceId(context)
        val shortId = selfShortServiceId(context)
        val selfIds = listOf(serviceId, shortId)
        val resolver = context.contentResolver
        val before = enabledServicesRaw(context)
        val pending = AccessibilityRebindLedger.isPending(context)

        when (decideRebind(before, selfIds, OverlayStatePort.isServiceConnected(), pending)) {
            RebindAction.Noop -> return true
            // 条目不是我们删的（用户关了 / 系统或安全中心删了）：写回等于和它对抗。
            RebindAction.SkipExternalRemoval -> {
                AccessibilityRebindLedger.record(context, "skip-external-removal")
                return false
            }
            RebindAction.RestorePendingEntry -> return restorePendingRebindIfNeeded(context)
            RebindAction.Nudge -> Unit
        }

        // ⚠️ 先落“中断标记”再删：进程如果死在下面这两次写之间，下一轮巡检能据此把条目补回来。
        AccessibilityRebindLedger.markPending(context)
        val others = AccessibilityEntryList.without(before, selfIds)

        try {
            // ⚠️ 只摘掉自己这一条，**不碰** ACCESSIBILITY_ENABLED 全局开关：
            // 把它置 0 会顺手把用户开着的其它无障碍服务一起关掉，重绑失败时更是灾难。
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                others,
            )
            AccessibilityRebindLedger.record(context, "nudge.remove", before, others)

            // 给系统留出观察到「解绑」的时间：间隔太短会被 ContentObserver 合并，服务不会重绑。
            try {
                Thread.sleep(gapMs.coerceAtLeast(MIN_REBIND_GAP_MS))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }

            val restored = AccessibilityEntryList.withEntry(others, serviceId)
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                restored,
            )
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            AccessibilityRebindLedger.record(context, "nudge.restore", others, restored)
            AccessibilityRebindLedger.clear(context)
        } catch (t: Throwable) {
            // 写设置被拒（权限被撤 / 系统限制）时不要把异常抛给巡检协程：
            // 保留中断标记，下一轮会走 RestorePendingEntry 把条目补回来。
            AccessibilityRebindLedger.record(context, "nudge.failed: ${t.javaClass.simpleName}")
            return false
        }
        return PermissionHelper.isAccessibilityServiceEnabled(context)
    }

    internal fun selfServiceId(context: Context): String =
        ComponentName(context, SlideIndexAccessibilityService::class.java).flattenToString()

    private fun selfShortServiceId(context: Context): String =
        ComponentName(context, SlideIndexAccessibilityService::class.java).flattenToShortString()

    private fun enabledServicesRaw(context: Context): String =
        Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
}
