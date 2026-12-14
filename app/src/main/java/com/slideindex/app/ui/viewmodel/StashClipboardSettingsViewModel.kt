package com.slideindex.app.ui.viewmodel

import android.content.Context
import com.slideindex.app.clipboard.ClipboardHistoryRepository
import com.slideindex.app.clipboardfloat.ClipboardFloatImeCoordinator
import com.slideindex.app.service.HistoryFloatLifecycle
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ClipboardLinkCapsuleLimits
import com.slideindex.app.settings.ClipboardMonitoringMode
import com.slideindex.app.settings.ClipboardMonitoringCapture
import com.slideindex.app.settings.ClipboardMonitoringChannel
import com.slideindex.app.settings.ClipboardOverlayScale
import com.slideindex.app.settings.HistoryFloatHandleAppearance
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.settings.StashPanelHandleOpenTab
import com.slideindex.app.settings.StashPanelWidthMode
import com.slideindex.app.stash.StashRepository
import com.slideindex.app.ui.feedback.UserMessageBus
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StashClipboardSettingsViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    userMessageBus: UserMessageBus,
    @ApplicationContext context: Context,
    val clipboardHistoryRepository: ClipboardHistoryRepository,
    val stashRepository: StashRepository,
) : SettingsViewModel(settingsRepository, userMessageBus, context) {
    fun setClipboardBackgroundMonitoring(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardBackgroundMonitoring = enabled)) },
    ) {
        settingsRepository.setClipboardBackgroundMonitoring(enabled).also { result ->
            if (result.isSuccess) {
                restartMonitoring()
            }
        }
    }

    fun setClipboardBackgroundMonitoringMode(mode: ClipboardMonitoringMode) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardBackgroundMonitoringMode = mode)) },
    ) {
        settingsRepository.setClipboardBackgroundMonitoringMode(mode).also { result ->
            if (result.isSuccess) {
                restartMonitoring()
            }
        }
    }

    fun setClipboardOverlayEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardOverlayEnabled = enabled)) },
    ) {
        settingsRepository.setClipboardOverlayEnabled(enabled).also { result ->
            if (result.isSuccess && !enabled) {
                com.slideindex.app.clipboardoverlay.ClipboardOverlayWindow.dismiss()
            }
        }
    }

    fun setClipboardOverlayScalePercent(percent: Int) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardOverlayScalePercent = ClipboardOverlayScale.coerce(percent),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardOverlayScalePercent(percent)
    }

    fun setClipboardOverlayGlassEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(clipboardOverlayGlassEnabled = enabled))
        },
    ) {
        settingsRepository.setClipboardOverlayGlassEnabled(enabled)
    }

    fun setClipboardLinkCapsuleEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(clipboardLinkCapsuleEnabled = enabled))
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleEnabled(enabled).also { result ->
            // 关掉就立刻收掉当前这颗，别让它挂着等倒计时。
            if (result.isSuccess && !enabled) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleCoordinator
                    .dismissAll(appContext)
            }
        }
    }

    fun setClipboardLinkCapsuleAutoDismissSeconds(seconds: Int) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardLinkCapsuleAutoDismissSeconds =
                        ClipboardLinkCapsuleLimits.coerceAutoDismissSeconds(seconds),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleAutoDismissSeconds(seconds)
    }

    fun setClipboardLinkCapsuleMaxItems(count: Int) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardLinkCapsuleMaxItems = ClipboardLinkCapsuleLimits.coerceMaxItems(count),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleMaxItems(count)
    }

    fun setClipboardLinkCapsuleDismissOnTouchOutside(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(clipboardLinkCapsuleDismissOnTouchOutside = enabled))
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleDismissOnTouchOutside(enabled)
    }

    fun setClipboardLinkCapsuleNotifyEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(clipboardLinkCapsuleNotifyEnabled = enabled))
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleNotifyEnabled(enabled).also { result ->
            if (result.isSuccess && !enabled) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkActivityNotification
                    .dismiss(appContext)
            }
        }
    }

    fun setClipboardLinkCapsuleSizeDp(value: Float) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardLinkCapsuleSizeDp = ClipboardLinkCapsuleLimits.coerceSizeDp(value),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleSizeDp(value).also { result ->
            // 尺寸立即生效：收掉当前这颗，下次按新尺寸弹。
            if (result.isSuccess) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleOverlay.dismiss()
            }
        }
    }

    fun setClipboardLinkCapsuleSpacingDp(value: Float) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardLinkCapsuleSpacingDp = ClipboardLinkCapsuleLimits.coerceSpacingDp(value),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleSpacingDp(value).also { result ->
            if (result.isSuccess) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleOverlay.dismiss()
            }
        }
    }

    fun setClipboardLinkCapsuleDisplayStyle(style: String) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardLinkCapsuleDisplayStyle =
                        ClipboardLinkCapsuleLimits.normalizeDisplayStyle(style),
                ),
            )
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleDisplayStyle(style).also { result ->
            if (result.isSuccess) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleOverlay.dismiss()
            }
        }
    }

    fun setClipboardLinkCapsuleHideWhenUnmatched(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(clipboardLinkCapsuleHideWhenUnmatched = enabled))
        },
    ) {
        settingsRepository.setClipboardLinkCapsuleHideWhenUnmatched(enabled)
    }

    /** 「重置胶囊位置」：只清停靠锚点，不动开关与时长；顺手收掉当前这颗让新位置立即生效。 */
    fun resetClipboardLinkCapsulePosition() = launchSettingsWrite {
        settingsRepository.setClipboardLinkCapsuleAnchor(
            edge = ClipboardLinkCapsuleLimits.EDGE_DEFAULT,
            yRatio = ClipboardLinkCapsuleLimits.Y_RATIO_DEFAULT,
        ).also { result ->
            if (result.isSuccess) {
                com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleOverlay.dismiss()
            }
        }
    }

    fun setClipboardScreenshotMonitoring(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardScreenshotMonitoring = enabled)) },
    ) {
        settingsRepository.setClipboardScreenshotMonitoring(enabled).also { result ->
            if (result.isSuccess) {
                restartMonitoring()
            }
        }
    }

    fun setClipboardPasteFvStyleEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardPasteFvStyleEnabled = enabled)) },
    ) {
        settingsRepository.setClipboardPasteFvStyleEnabled(enabled)
    }

    fun setClipboardHistoryMaxEntries(maxEntries: Int) = launchSettingsWrite {
        settingsRepository.setClipboardHistoryMaxEntries(maxEntries).also { result ->
            if (result.isSuccess) {
                clipboardHistoryRepository.trimToConfiguredMax()
            }
        }
    }

    fun setClipboardHistoryFloatEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatEnabled = enabled)) },
    ) {
        settingsRepository.setClipboardHistoryFloatEnabled(enabled).also { result ->
            if (result.isSuccess) {
                HistoryFloatLifecycle.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    fun setClipboardHistoryFloatLockPosition(lock: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatLockPosition = lock)) },
    ) {
        settingsRepository.setClipboardHistoryFloatLockPosition(lock).also { result ->
            if (result.isSuccess) {
                HistoryFloatLifecycle.applyRuntimeConfig(
                    context = appContext,
                    side = settingsRepository.readSnapshot().clipboardHistoryFloatHandleSide,
                    lockPosition = lock,
                    landscapeEnabled = settingsRepository.readSnapshot().clipboardHistoryFloatEnabledLandscape,
                )
            }
        }
    }

    fun setClipboardHistoryFloatHandleWidthDp(value: Float) {
        val clamped = HistoryFloatHandleAppearance.coerceWidthDp(value)
        launchOptimisticSettingsWrite(
            optimisticUpdate = {
                it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatHandleWidthDp = clamped))
            },
        ) {
            settingsRepository.setClipboardHistoryFloatHandleWidthDp(clamped)
        }
    }

    fun setClipboardHistoryFloatHandleHeightDp(value: Float) {
        val clamped = HistoryFloatHandleAppearance.coerceHeightDp(value)
        launchOptimisticSettingsWrite(
            optimisticUpdate = {
                it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatHandleHeightDp = clamped))
            },
        ) {
            settingsRepository.setClipboardHistoryFloatHandleHeightDp(clamped)
        }
    }

    fun setClipboardHistoryFloatHandleAlpha(value: Float) {
        val clamped = HistoryFloatHandleAppearance.coerceAlpha(value)
        launchOptimisticSettingsWrite(
            optimisticUpdate = {
                it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatHandleAlpha = clamped))
            },
        ) {
            settingsRepository.setClipboardHistoryFloatHandleAlpha(clamped)
        }
    }

    fun setClipboardHistoryFloatEnabledLandscape(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardHistoryFloatEnabledLandscape = enabled)) },
    ) {
        settingsRepository.setClipboardHistoryFloatEnabledLandscape(enabled).also { result ->
            if (result.isSuccess) {
                HistoryFloatLifecycle.applyRuntimeConfig(
                    context = appContext,
                    side = settingsRepository.readSnapshot().clipboardHistoryFloatHandleSide,
                    lockPosition = settingsRepository.readSnapshot().clipboardHistoryFloatLockPosition,
                    landscapeEnabled = enabled,
                )
            }
        }
    }

    fun setStashPanelHandleOpenTab(tab: StashPanelHandleOpenTab) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(stashPanelHandleOpenTab = tab)) },
    ) {
        settingsRepository.setStashPanelHandleOpenTab(tab)
    }

    fun setStashPanelWidthMode(mode: StashPanelWidthMode) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(stashPanelWidthMode = mode)) },
    ) {
        settingsRepository.setStashPanelWidthMode(mode)
    }

    fun setStashPanelHeightMode(
        mode: com.slideindex.app.settings.StashPanelHeightMode,
    ) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(stashPanelHeightMode = mode))
        },
    ) {
        settingsRepository.setStashPanelHeightMode(mode)
    }

    fun setStashPanelCustomHeightFraction(fraction: Float?) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(clipboard = it.clipboard.copy(stashPanelCustomHeightFraction = fraction))
        },
    ) {
        settingsRepository.setStashPanelCustomHeightFraction(fraction)
    }

    fun syncHistoryFloatFromSettings() {
        viewModelScope.launch {
            HistoryFloatLifecycle.syncFromSettings(appContext, settingsRepository)
        }
    }

    fun setClipboardFloatEnabled(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatEnabled = enabled)) },
    ) {
        settingsRepository.setClipboardFloatEnabled(enabled).also { result ->
            if (result.isSuccess) {
                ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    /** 「键盘弹出时显示」：总开关关掉时这一项不生效，由协调器的 `enabled` 一起判。 */
    fun setClipboardImeAutoShow(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardImeAutoShow = enabled)) },
    ) {
        settingsRepository.setClipboardImeAutoShow(enabled).also { result ->
            if (result.isSuccess) {
                ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    fun setClipboardFloatShowChip(showChip: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatShowChip = showChip)) },
    ) {
        settingsRepository.setClipboardFloatShowChip(showChip).also { result ->
            if (result.isSuccess) {
                ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    fun setClipboardFloatListStyle(style: com.slideindex.app.settings.ClipboardFloatListStyle) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatListStyleId = style.id)) },
    ) {
        settingsRepository.setClipboardFloatListStyle(style)
    }

    fun setClipboardFloatNewestAtBottom(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatNewestAtBottom = enabled)) },
    ) {
        settingsRepository.setClipboardFloatNewestAtBottom(enabled)
    }

    fun setClipboardFloatTabsAtBottom(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatTabsAtBottom = enabled)) },
    ) {
        settingsRepository.setClipboardFloatTabsAtBottom(enabled)
    }

    fun setClipboardFloatEntryClickAction(
        action: com.slideindex.app.settings.ClipboardFloatEntryClickAction,
    ) = launchOptimisticSettingsWrite(
        optimisticUpdate = {
            it.copy(
                clipboard = it.clipboard.copy(
                    clipboardFloatEntryClickAction = action.storageValue,
                ),
            )
        },
    ) {
        settingsRepository.setClipboardFloatEntryClickAction(action)
    }

    fun setClipboardFloatAutoDimWhenUnfocused(enabled: Boolean) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatAutoDimWhenUnfocused = enabled)) },
    ) {
        settingsRepository.setClipboardFloatAutoDimWhenUnfocused(enabled)
    }

    fun setClipboardFloatAutoCloseSeconds(seconds: Int) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardFloatAutoCloseSeconds = seconds)) },
    ) {
        settingsRepository.setClipboardFloatAutoCloseSeconds(seconds)
    }

    fun addClipboardFloatBlockedPackage(packageName: String) = launchSettingsWrite {
        settingsRepository.addClipboardFloatBlockedPackage(packageName).also { result ->
            if (result.isSuccess) {
                ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    fun removeClipboardFloatBlockedPackage(packageName: String) = launchSettingsWrite {
        settingsRepository.removeClipboardFloatBlockedPackage(packageName).also { result ->
            if (result.isSuccess) {
                ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
            }
        }
    }

    fun setClipboardMonitoringChannel(channel: ClipboardMonitoringChannel) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardMonitoringChannel = channel)) },
    ) {
        settingsRepository.setClipboardMonitoringChannel(channel).also { result ->
            // 通道变了要让监听按新模式重启，否则状态行与常驻通知还停在旧通道。
            if (result.isSuccess) {
                restartMonitoring()
            }
        }
    }

    fun setClipboardMonitoringCapture(capture: ClipboardMonitoringCapture) = launchOptimisticSettingsWrite(
        optimisticUpdate = { it.copy(clipboard = it.clipboard.copy(clipboardMonitoringCapture = capture)) },
    ) {
        settingsRepository.setClipboardMonitoringCapture(capture).also { result ->
            if (result.isSuccess) {
                restartMonitoring()
            }
        }
    }

    fun addClipboardLsposedWhitelistPackage(packageName: String) = launchSettingsWrite {
        // 白名单变化由 ModuleHookConfigSync 的签名比对自动重新下发，无需额外同步。
        settingsRepository.addClipboardLsposedWhitelistPackage(packageName)
    }

    fun removeClipboardLsposedWhitelistPackage(packageName: String) = launchSettingsWrite {
        settingsRepository.removeClipboardLsposedWhitelistPackage(packageName)
    }

    fun syncClipboardFloatFromSettings() {
        viewModelScope.launch {
            ClipboardFloatImeCoordinator.syncFromSettings(appContext, settingsRepository)
        }
    }

    fun clearClipboardHistory() = launchRepositoryWrite {
        runCatching { clipboardHistoryRepository.clearAll() }
    }

    fun clearStash() = launchRepositoryWrite {
        runCatching { stashRepository.clearAll() }
    }

    private fun restartMonitoring() {
        clipboardHistoryRepository.restartClipboardMonitoringFromSettings()
        com.slideindex.app.overlay.OverlayStatePort.sendCommand(
            appContext,
            com.slideindex.app.overlay.OverlayStatePort.COMMAND_SYNC_SCREENSHOT_MONITORING,
        )
    }
}
