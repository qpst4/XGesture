package com.slideindex.app.appcontrol

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlin.math.roundToInt

internal enum class PrivacyCheckStatus { PASS, WARN, FAIL, NA }

internal data class PrivacyCheckResult(
    val id: String,
    val label: String,
    val status: PrivacyCheckStatus,
    val deduction: Int,
    val isCritical: Boolean,
    val rationale: String,
)

internal data class AppPrivacyProfile(
    val score: Int,
    val hasInternet: Boolean,
    val flags: List<String>,
    val grantedCount: Int = 0,
    val requestedSensitiveCount: Int = 0,
    val isFirewallEnforced: Boolean = false,
    val checks: List<PrivacyCheckResult> = emptyList(),
    val criticalCapApplied: Int? = null,
    val isLanBlocked: Boolean = false,
) {
    val summary: String get() = if (flags.isEmpty()) "OFFLINE" else flags.take(4).joinToString("+")
}

internal data class PrivacyRubricInputs(
    val requested: Set<String>,
    val granted: Set<String>,
    val firewallBlocked: Boolean,
    val firewallEnforced: Boolean,
    val isDebuggable: Boolean,
    val usesCleartext: Boolean,
    val targetSdk: Int,
    val trackerCount: Int,
)

internal data class PrivacyRubricOutcome(
    val score: Int,
    val hasInternet: Boolean,
    val flags: List<String>,
    val grantedSensitiveCount: Int,
    val requestedSensitiveCount: Int,
    val checks: List<PrivacyCheckResult>,
    val capApplied: Int?,
)

/**
 * 原版 100 分隐私画像：同一套权限域、扣分、严重项上限和 manifest 安全姿态逻辑。
 * 仅省略了原版的 check mute 持久化；结果未持久化，页面打开时现读。
 */
internal object AppPrivacyProfiler {
    private const val CRITICAL_CAP_SINGLE = 45
    private const val CRITICAL_CAP_MULTIPLE = 25

    private data class Domain(
        val id: String,
        val label: String,
        val tag: String,
        val weight: Int,
        val critical: Boolean,
        val rationale: String,
        val permissions: List<String>,
    )

    private val domains = listOf(
        Domain("mic", "Microphone", "MIC", 18, true, "App can record audio from the microphone.", listOf(Manifest.permission.RECORD_AUDIO)),
        Domain("sms", "SMS messages", "SMS", 18, true, "App can read or receive SMS verification codes and texts.", listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)),
        Domain("call_log", "Call logs", "CALL", 15, true, "App can read your call history and phone numbers.", listOf(Manifest.permission.READ_CALL_LOG)),
        Domain("contacts", "Contacts", "CNT", 14, false, "App can read your address book contacts.", listOf(Manifest.permission.READ_CONTACTS)),
        Domain("camera", "Camera", "CAM", 12, false, "App can capture photos and video.", listOf(Manifest.permission.CAMERA)),
        Domain("calendar", "Calendar", "CAL", 8, false, "App can read your calendar events.", listOf(Manifest.permission.READ_CALENDAR)),
        Domain("body_sensors", "Body sensors", "BODY", 8, false, "App can access biometric or heart-rate sensors.", listOf(Manifest.permission.BODY_SENSORS, "android.permission.health.READ_HEART_RATE")),
        Domain("query_all_apps", "Installed app list", "APPS", 10, false, "App can enumerate every package installed on this device.", listOf("android.permission.QUERY_ALL_PACKAGES")),
    )
    private val storageFullPermissions = listOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
    )
    private const val PERM_MEDIA_LIMITED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    private const val PERM_BG_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    private const val PERM_AD_ID = "com.google.android.gms.permission.AD_ID"
    private val trackerPrefixes = listOf(
        "com.facebook.ads.", "com.appsflyer.", "com.adjust.sdk.",
        "com.google.android.gms.measurement.", "com.google.firebase.analytics.",
        "com.unity3d.ads.", "com.applovin.", "com.ironsource.",
        "com.branch.referral.", "com.amplitude.", "com.mixpanel.",
    )

    fun evaluate(input: PrivacyRubricInputs): PrivacyRubricOutcome {
        val hasInternet = Manifest.permission.INTERNET in input.requested
        val onlinePath = hasInternet && !input.firewallEnforced
        val localScale = if (onlinePath) 1f else 0.5f
        val activeFlags = mutableListOf<String>()
        if (hasInternet) activeFlags += "NET"
        val checks = ArrayList<PrivacyCheckResult>()
        var requestedSensitive = 0
        var grantedSensitive = 0
        fun add(id: String, label: String, status: PrivacyCheckStatus, deduction: Int, critical: Boolean, why: String) {
            checks += PrivacyCheckResult(id, label, status, deduction, critical, why)
        }
        when {
            !hasInternet -> add("internet", "Internet access", PrivacyCheckStatus.PASS, 0, false, "App declares no Internet permission and stays strictly offline.")
            input.firewallEnforced -> add("internet", "Internet access", PrivacyCheckStatus.PASS, 4, false, "Internet permission declared, currently blocked by the firewall.")
            input.firewallBlocked -> add("internet", "Internet access", PrivacyCheckStatus.WARN, 10, false, "Marked blocked, but privilege is inactive so traffic is not enforced.")
            else -> add("internet", "Internet access", PrivacyCheckStatus.WARN, 15, false, "App can transmit data over Wi-Fi or cellular networks.")
        }
        val locRequested = PERM_BG_LOCATION in input.requested ||
            Manifest.permission.ACCESS_FINE_LOCATION in input.requested ||
            Manifest.permission.ACCESS_COARSE_LOCATION in input.requested
        if (locRequested) {
            requestedSensitive++
            when {
                PERM_BG_LOCATION in input.granted -> {
                    grantedSensitive++; activeFlags += "LOC+"
                    add("location", "Background location", PrivacyCheckStatus.FAIL, (25 * localScale).roundToInt(), true, "App can read device location even when closed in the background.")
                }
                Manifest.permission.ACCESS_FINE_LOCATION in input.granted -> {
                    grantedSensitive++; activeFlags += "LOC"
                    add("location", "Precise location", PrivacyCheckStatus.WARN, (15 * localScale).roundToInt(), false, "App has access to precise GPS coordinates while in use.")
                }
                Manifest.permission.ACCESS_COARSE_LOCATION in input.granted -> {
                    grantedSensitive++; activeFlags += "LOC"
                    add("location", "Approximate location", PrivacyCheckStatus.WARN, (10 * localScale).roundToInt(), false, "App has access to approximate network location.")
                }
                else -> add("location", "Location", PrivacyCheckStatus.PASS, 0, false, "Location permission is requested but currently denied.")
            }
        } else {
            add("location", "Location", PrivacyCheckStatus.NA, 0, false, "App does not request location permissions.")
        }
        for (d in domains) {
            if (d.permissions.none { it in input.requested }) continue
            requestedSensitive++
            if (d.permissions.any { it in input.granted }) {
                grantedSensitive++
                activeFlags += d.tag
                add(d.id, d.label, if (d.critical) PrivacyCheckStatus.FAIL else PrivacyCheckStatus.WARN, (d.weight * localScale).roundToInt(), d.critical, d.rationale)
            } else {
                add(d.id, d.label, PrivacyCheckStatus.PASS, 0, false, "${d.label} permission is requested but currently denied.")
            }
        }
        val storageRequested = storageFullPermissions.any { it in input.requested } || PERM_MEDIA_LIMITED in input.requested
        if (storageRequested) {
            requestedSensitive++
            when {
                storageFullPermissions.any { it in input.granted } -> {
                    grantedSensitive++; activeFlags += "STRG"
                    add("storage", "Shared media & files", PrivacyCheckStatus.WARN, (10 * localScale).roundToInt(), false, "App can read your shared photos, videos, or audio files.")
                }
                PERM_MEDIA_LIMITED in input.granted -> {
                    grantedSensitive++; activeFlags += "STRG"
                    add("storage", "Selected media", PrivacyCheckStatus.PASS, (4 * localScale).roundToInt(), false, "Scoped to specific photos or videos you explicitly selected.")
                }
                else -> add("storage", "Shared media & files", PrivacyCheckStatus.PASS, 0, false, "Media storage permission is currently denied.")
            }
        }
        if (onlinePath && PERM_AD_ID in input.granted) {
            requestedSensitive++; grantedSensitive++; activeFlags += "AD"
            add("ad_id", "Advertising ID", PrivacyCheckStatus.WARN, 6, false, "App can read the device Advertising ID for cross-app profiling.")
        }
        if (input.isDebuggable) {
            activeFlags += "DBG"
            add("debuggable", "Debuggable build", PrivacyCheckStatus.FAIL, 20, true, "App has android:debuggable enabled, exposing process memory to inspection.")
        }
        if (input.usesCleartext && hasInternet) {
            add("cleartext", "Unencrypted traffic", PrivacyCheckStatus.WARN, 8, false, "App allows plaintext HTTP connections without TLS encryption.")
        }
        if (input.targetSdk in 1 until 31) {
            add("legacy_sdk", "Legacy Android target", PrivacyCheckStatus.WARN, 6, false, "Targets Android API ${input.targetSdk}, missing modern runtime permission guards.")
        }
        if (input.trackerCount > 0 && onlinePath) {
            activeFlags += "TRK"
            add("trackers", "Embedded tracker SDKs", PrivacyCheckStatus.WARN, (input.trackerCount * 4).coerceAtMost(12), false, "Detected ${input.trackerCount} analytics or ad SDK component(s) in manifest.")
        }
        val totalDeduction = checks.sumOf { it.deduction }
        val criticalFails = checks.count { it.isCritical && it.status == PrivacyCheckStatus.FAIL }
        val cap = when {
            criticalFails >= 2 -> CRITICAL_CAP_MULTIPLE
            criticalFails == 1 -> CRITICAL_CAP_SINGLE
            else -> null
        }
        val uncapped = (100 - totalDeduction).coerceIn(5, 100)
        val score = if (cap != null) minOf(uncapped, cap) else uncapped
        return PrivacyRubricOutcome(
            score = score,
            hasInternet = hasInternet,
            flags = activeFlags,
            grantedSensitiveCount = grantedSensitive,
            requestedSensitiveCount = requestedSensitive,
            checks = checks,
            capApplied = if (cap != null && uncapped > cap) cap else null,
        )
    }

    fun profile(
        context: Context,
        packageName: String,
        privilegeActive: Boolean,
        rules: AppFirewallRules,
        internetBlocked: Boolean,
    ): AppPrivacyProfile {
        if (packageName.isBlank()) return AppPrivacyProfile(100, false, emptyList())
        return try {
            @Suppress("DEPRECATION")
            val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
            val pi: PackageInfo = context.packageManager.getPackageInfo(packageName, flags)
            val perms = pi.requestedPermissions ?: emptyArray()
            val grantFlags = pi.requestedPermissionsFlags ?: IntArray(0)
            val requested = HashSet<String>(perms.size)
            val granted = HashSet<String>(perms.size)
            for (i in perms.indices) {
                val perm = perms[i] ?: continue
                requested.add(perm)
                if (i < grantFlags.size && (grantFlags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                    granted.add(perm)
                }
            }
            val ai = pi.applicationInfo
            val isDebug = ai != null && ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            val cleartext = ai != null && ai.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0
            val trackers = HashSet<String>()
            pi.services?.forEach { svc ->
                val name = svc.name ?: return@forEach
                trackerPrefixes.firstOrNull { name.startsWith(it) }?.let { trackers.add(it) }
            }
            pi.receivers?.forEach { receiver ->
                val name = receiver.name ?: return@forEach
                trackerPrefixes.firstOrNull { name.startsWith(it) }?.let { trackers.add(it) }
            }
            val enforced = internetBlocked && privilegeActive
            val outcome = evaluate(
                PrivacyRubricInputs(
                    requested = requested,
                    granted = granted,
                    firewallBlocked = internetBlocked,
                    firewallEnforced = enforced,
                    isDebuggable = isDebug,
                    usesCleartext = cleartext,
                    targetSdk = ai?.targetSdkVersion ?: 34,
                    trackerCount = trackers.size,
                )
            )
            AppPrivacyProfile(
                score = outcome.score,
                hasInternet = outcome.hasInternet,
                flags = outcome.flags,
                grantedCount = outcome.grantedSensitiveCount,
                requestedSensitiveCount = outcome.requestedSensitiveCount,
                isFirewallEnforced = enforced,
                checks = outcome.checks,
                criticalCapApplied = outcome.capApplied,
                isLanBlocked = packageName in rules.lanBlocked,
            )
        } catch (_: Throwable) {
            AppPrivacyProfile(score = -1, hasInternet = false, flags = emptyList())
        }
    }
}
