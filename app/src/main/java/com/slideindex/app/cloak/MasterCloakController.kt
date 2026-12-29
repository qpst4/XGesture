package com.slideindex.app.cloak

import android.content.Context
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.overlay.GlobalOverlayDismissHelper
import com.slideindex.app.service.AccessibilityEntryList
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.SecureSettingsHelper
import com.slideindex.app.util.TaskManagerUtil
import java.util.concurrent.Executors

/**
 * 一键隐身（Master Cloak）控制器。
 *
 * - 进入隐身：先挂起看门狗（防止自动拉活）→ 记录当前开启的无障碍服务快照 → 收起浮窗 →
 *   通过 `WRITE_SECURE_SETTINGS`（或 Shizuku/Root 授权）摘除自身与勾选的第三方无障碍条目；
 * - 退出隐身：按快照精准恢复原先开启的无障碍条目并解除隐身态。
 * - 无特权时退化为：挂起自身悬浮层 + 引导跳转系统无障碍设置页。
 */
object MasterCloakController {
    private const val TAG = "MasterCloak"

    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "MasterCloak").apply { isDaemon = true }
    }

    @Volatile
    private var watchdogSuspended: Boolean = false

    fun isCloaked(context: Context): Boolean = MasterCloakStore.read(context).cloaked

    fun isWatchdogSuspended(): Boolean = watchdogSuspended

    fun toggle(context: Context, showToast: Boolean = true): Boolean {
        val appCtx = context.applicationContext
        val currentlyCloaked = isCloaked(appCtx)
        return if (currentlyCloaked) {
            restore(appCtx, showToast)
            false
        } else {
            cloak(appCtx, showToast)
            true
        }
    }

    fun cloak(context: Context, showToast: Boolean = true) {
        val appCtx = context.applicationContext
        watchdogSuspended = true
        val config = MasterCloakStore.read(appCtx)

        if (config.pauseOverlays) {
            GlobalOverlayDismissHelper.dismissAllPanels()
            SlideIndexAccessibilityService.suspendAllEdgeOverlays()
        }

        val currentRaw = runCatching {
            Settings.Secure.getString(
                appCtx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        val currentEntries = AccessibilityEntryList.entries(currentRaw)
        val selfId = SecureSettingsHelper.selfServiceId(appCtx)
        val selfShortId = "${appCtx.packageName}/${SlideIndexAccessibilityService::class.java.name.removePrefix(appCtx.packageName)}"
        val selfWasEnabled = PermissionHelper.isAccessibilityServiceEnabled(appCtx)

        val toRemove = buildList {
            add(selfId)
            add(selfShortId)
            addAll(config.companionA11yServices)
        }
        val snapshotToRestore = currentEntries.filter { entry ->
            config.companionA11yServices.any { target -> target.equals(entry, ignoreCase = true) }
        }.toSet()

        MasterCloakStore.update(appCtx) {
            it.copy(
                cloaked = true,
                snapshotSelfEnabled = selfWasEnabled,
                snapshotEnabledServices = snapshotToRestore,
            )
        }

        worker.execute {
            if (!SecureSettingsHelper.hasWriteSecureSettings(appCtx)) {
                SecureSettingsHelper.grantViaShizuku(appCtx)
            }
            if (SecureSettingsHelper.hasWriteSecureSettings(appCtx)) {
                val nextRaw = AccessibilityEntryList.without(currentRaw, toRemove)
                runCatching {
                    Settings.Secure.putString(
                        appCtx.contentResolver,
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                        nextRaw,
                    )
                    if (nextRaw.isBlank()) {
                        Settings.Secure.putInt(
                            appCtx.contentResolver,
                            Settings.Secure.ACCESSIBILITY_ENABLED,
                            0,
                        )
                    }
                }.onFailure {
                    Log.w(TAG, "cloak write secure settings failed: ${it.message}")
                }
            } else {
                Log.w(TAG, "cloak: WRITE_SECURE_SETTINGS unavailable, suspended overlays only")
            }
            if (showToast) {
                showMainToast(appCtx, appCtx.getString(R.string.master_cloak_toast_on))
            }
        }
    }

    fun restore(context: Context, showToast: Boolean = true) {
        val appCtx = context.applicationContext
        val config = MasterCloakStore.read(appCtx)
        watchdogSuspended = false

        MasterCloakStore.update(appCtx) {
            it.copy(cloaked = false)
        }

        worker.execute {
            if (!SecureSettingsHelper.hasWriteSecureSettings(appCtx)) {
                SecureSettingsHelper.grantViaShizuku(appCtx)
            }
            if (SecureSettingsHelper.hasWriteSecureSettings(appCtx)) {
                var raw = runCatching {
                    Settings.Secure.getString(
                        appCtx.contentResolver,
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    )
                }.getOrNull().orEmpty()
                val toRestore = buildList {
                    if (config.snapshotSelfEnabled) {
                        add(SecureSettingsHelper.selfServiceId(appCtx))
                    }
                    addAll(config.snapshotEnabledServices)
                }
                toRestore.forEach { id ->
                    raw = AccessibilityEntryList.withEntry(raw, id)
                }
                if (toRestore.isNotEmpty()) {
                    runCatching {
                        Settings.Secure.putString(
                            appCtx.contentResolver,
                            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            raw,
                        )
                        Settings.Secure.putInt(
                            appCtx.contentResolver,
                            Settings.Secure.ACCESSIBILITY_ENABLED,
                            1,
                        )
                    }.onFailure {
                        Log.w(TAG, "restore write secure settings failed: ${it.message}")
                    }
                }
            } else if (config.snapshotSelfEnabled) {
                runCatching {
                    appCtx.startActivity(
                        PermissionHelper.accessibilitySettingsIntent().addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
            if (config.pauseOverlays) {
                SlideIndexAccessibilityService.resumeAllEdgeOverlays()
            }
            if (showToast) {
                showMainToast(appCtx, appCtx.getString(R.string.master_cloak_toast_off))
            }
        }
    }

    /** 枚举设备上已安装的其他无障碍服务（供隐身清单勾选）。 */
    fun listCompanionAccessibilityServices(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
            ?: return emptyList()
        return runCatching {
            am.installedAccessibilityServiceList
                .filter { it.resolveInfo?.serviceInfo?.packageName != selfPkg }
                .map { info ->
                    val si = info.resolveInfo.serviceInfo
                    val id = "${si.packageName}/${si.name}"
                    val label = info.resolveInfo.loadLabel(pm)?.toString().orEmpty().ifBlank { si.packageName }
                    id to label
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())
    }

    private fun showMainToast(context: Context, text: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}
