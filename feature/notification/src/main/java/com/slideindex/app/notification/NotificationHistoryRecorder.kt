package com.slideindex.app.notification

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.slideindex.app.message.NotificationTextExtractor
import com.slideindex.app.otp.OtpCaptureDeduplicator
import com.slideindex.app.otp.OtpExtractionConfig
import com.slideindex.app.otp.OtpExtractionResult
import com.slideindex.app.otp.OtpOfficialRulesLoader
import com.slideindex.app.otp.OtpRecordFillStatus
import com.slideindex.app.otp.OtpRecordCategory
import com.slideindex.app.otp.OtpRecordsRepository
import com.slideindex.app.otp.VerificationCodeExtractor
import com.slideindex.app.settings.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking

@Singleton
class NotificationHistoryRecorder @Inject constructor(
    private val filterRepository: NotificationFilterRepository,
    private val filterPreferences: NotificationFilterPreferences,
    private val historyRepository: NotificationHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val otpOfficialRulesLoader: OtpOfficialRulesLoader,
    private val otpRecordsRepository: OtpRecordsRepository,
    private val shadeActions: NotificationShadeActions,
    private val otpSideEffects: NotificationOtpSideEffects,
) {
    private val ongoingFingerprints = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val ongoingLastCapturedAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val ongoingStatusKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun onListenerConnected(
        listener: NotificationListenerService,
        notifications: Array<StatusBarNotification>,
    ) {
        NotificationSbnCache.refreshActive(notifications.toList())
    }

    fun onPosted(
        context: Context,
        listener: NotificationListenerService,
        sbn: StatusBarNotification,
    ): Boolean {
        val notification = sbn.notification ?: return false
        val extras = notification.extras ?: return false
        val content = NotificationTextExtractor.extract(extras)
        val title = content.title
        val text = content.text
        if (title.isBlank() && text.isBlank()) return false

        NotificationSbnCache.cacheActive(sbn)

        // 常驻前台通知（代理网速、媒体播放、下载进度、系统状态等）往往每秒刷新 1~3 次。
        // 1) 核心文本指纹未变时，一律跳过昂贵的 Intent 序列化、验证码正则与历史入库；
        // 2) 属于状态/服务/媒体/进度类常驻通知，即使文本每秒变动（如实时网速），同一 key
        //    只记录首次，移除前不再重复抓包与入库（用户过滤规则的隐藏动作仍照常执行）；
        // 3) 其它 ongoing 通知也做 15s 节流，防止异常高频刷屏。
        val isOngoing = sbn.isOngoing || (notification.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0
        val isHighFreqOngoingCategory = isHighFrequencyOngoing(notification, extras)
        if (isOngoing) {
            val fingerprint = "$title\u0000$text"
            val lastFingerprint = ongoingFingerprints[sbn.key]
            if (lastFingerprint == fingerprint) {
                return false
            }
            val nowMs = android.os.SystemClock.elapsedRealtime()
            val lastCapturedAt = ongoingLastCapturedAtMs[sbn.key]
            val shouldThrottle = lastCapturedAt != null && (
                isHighFreqOngoingCategory ||
                    nowMs - lastCapturedAt < ONGOING_MIN_RECAPTURE_INTERVAL_MS
            )
            if (shouldThrottle) {
                ongoingFingerprints[sbn.key] = fingerprint
                if (isHighFreqOngoingCategory) ongoingStatusKeys.add(sbn.key)
                val matchingRules = filterRepository.findMatchingRules(sbn)
                val shouldHide = shouldHideNotification(context, sbn)
                if (matchingRules.isNotEmpty()) {
                    shadeActions.executeRules(context, listener, sbn, matchingRules)
                }
                if (!shouldHide) return false
                if (matchingRules.any { it.hidesNotification() }) return true
                shadeActions.hideFromShadeOnMain(listener, sbn)
                return true
            }
            ongoingFingerprints[sbn.key] = fingerprint
            ongoingLastCapturedAtMs[sbn.key] = nowMs
            if (isHighFreqOngoingCategory) ongoingStatusKeys.add(sbn.key)
        }

        val matchingRules = filterRepository.findMatchingRules(sbn)
        val shouldHide = shouldHideNotification(context, sbn)

        val capturedIntent = NotificationHistoryIntentCapture.capture(sbn, context)

        val settings = settingsRepository.readSnapshot()
        val officialRules = otpOfficialRulesLoader.getRules()
        val blockedApp = sbn.packageName in settings.otpBlockedPackages
        // 短信 Hook 可能尚未激活、漏勾作用域或暂时不可用，不能因为用户打开了短信捕获就
        // 让通知侧静默失效。两条路径都提取，真正的重复由 OtpCaptureDeduplicator 在副作用前拦掉。
        val extraction = if (blockedApp) {
            OtpExtractionResult(code = null, attempted = false)
        } else {
            VerificationCodeExtractor.extract(
                packageName = sbn.packageName,
                title = title,
                text = text,
                config = OtpExtractionConfig.build(
                    keywordsRegex = settings.otpKeywordsRegex,
                    officialRules = officialRules,
                    userRules = settings.otpUserMatchRules,
                    disabledOfficialRuleIds = settings.otpDisabledOfficialRuleIds,
                ),
            )
        }
        val extractedCode = extraction.code
        val postedAtMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        if (!extractedCode.isNullOrBlank()) {
            if (!OtpCaptureDeduplicator.tryConsumeExtractedCode(extractedCode)) {
                Log.d(TAG, "Skipping duplicate OTP from ${sbn.packageName}")
            } else {
                Log.i(TAG, "Extracted OTP from ${sbn.packageName}")
                val fillStatus = if (settings.otpAutoInputEnabled) {
                    OtpRecordFillStatus.PENDING
                } else {
                    OtpRecordFillStatus.NONE
                }
                val recordId = if (settings.otpRecordAppNotifyEnabled) {
                    runBlocking {
                        otpRecordsRepository.recordSuspend(
                            code = extractedCode,
                            packageName = sbn.packageName,
                            title = title,
                            text = text,
                            timestampMs = postedAtMs,
                            ruleName = extraction.ruleName,
                            autoFillStatus = fillStatus,
                            category = OtpRecordCategory.APP_NOTIFY,
                        ).getOrNull()
                    }
                } else {
                    null
                }
                otpSideEffects.onVerificationCodeExtracted(
                    context = context,
                    code = extractedCode,
                    packageName = sbn.packageName,
                    title = title,
                    text = text,
                    postedAtMs = postedAtMs,
                    ruleName = extraction.ruleName,
                    copyToClipboard = settings.otpCopyToClipboard,
                    autoInputEnabled = settings.otpAutoInputEnabled,
                    recordId = recordId,
                )
            }
        }

        val item = NotificationHistoryItem(
            packageName = sbn.packageName,
            title = title,
            text = text,
            postedAtMs = postedAtMs,
            intentUri = capturedIntent.intentUri,
            intentParcelBase64 = capturedIntent.intentParcelBase64,
            intentExtrasBase64 = capturedIntent.intentExtrasBase64,
            pendingIntentBase64 = capturedIntent.pendingIntentBase64,
            extrasBase64 = capturedIntent.extrasBase64,
            notificationKey = sbn.key,
            channelId = NotificationChannelSupport.channelIdFrom(notification),
            hidden = shouldHide,
            extractedCode = extractedCode,
            extractionAttempted = extraction.attempted,
        )
        // 「停止记录」只关这一处：过滤规则与验证码提取必须继续工作，
        // 否则用户会以为"关了滤盒，连拦截和提码都坏了"。
        if (filterPreferences.readSnapshot().notificationHistoryEnabled) {
            historyRepository.record(item)
        }

        if (matchingRules.isNotEmpty()) {
            shadeActions.executeRules(context, listener, sbn, matchingRules)
        }
        if (!shouldHide) return false
        if (matchingRules.any { it.hidesNotification() }) return true
        shadeActions.hideFromShadeOnMain(listener, sbn)
        return true
    }

    fun onRemoved(context: Context, sbn: StatusBarNotification, reason: Int) {
        ongoingFingerprints.remove(sbn.key)
        ongoingLastCapturedAtMs.remove(sbn.key)
        val wasStatusOngoing = ongoingStatusKeys.remove(sbn.key)
        NotificationSbnCache.onRemoved(sbn, reason)
        if (wasStatusOngoing) return
        if (!filterPreferences.readSnapshot().notificationHistoryEnabled) return

        val captured = NotificationHistoryIntentCapture.capture(sbn, context)
        val hasCapture = !captured.pendingIntentBase64.isNullOrBlank() ||
            !captured.intentUri.isNullOrBlank() ||
            !captured.intentParcelBase64.isNullOrBlank() ||
            !captured.extrasBase64.isNullOrBlank()
        if (!hasCapture) return
        historyRepository.updateCapture(sbn.key, captured)
    }

    private fun isHighFrequencyOngoing(
        notification: android.app.Notification,
        extras: android.os.Bundle,
    ): Boolean {
        return when (notification.category) {
            android.app.Notification.CATEGORY_STATUS,
            android.app.Notification.CATEGORY_SERVICE,
            android.app.Notification.CATEGORY_SYSTEM,
            android.app.Notification.CATEGORY_NAVIGATION,
            android.app.Notification.CATEGORY_TRANSPORT,
            android.app.Notification.CATEGORY_PROGRESS -> true
            else -> extras.containsKey("android.mediaSession") ||
                extras.getInt(android.app.Notification.EXTRA_PROGRESS_MAX, 0) > 0
        }
    }

    private fun shouldHideNotification(context: Context, sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == context.packageName) return false
        return filterRepository.matches(sbn)
    }

    private companion object {
        const val TAG = "NotifFilterRecorder"
        const val ONGOING_MIN_RECAPTURE_INTERVAL_MS = 15_000L
    }
}
