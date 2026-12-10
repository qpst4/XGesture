package com.slideindex.app.service

import android.content.Context
import android.content.Intent
import com.slideindex.app.clipboardfloat.ClipboardFloatImeCoordinator
import com.slideindex.app.settings.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * 旧剪贴板浮窗（[ClipboardFloatService]）的入口壳。
 *
 * 旧浮窗已由内置 `ClipboardCard` 组件接管：这里的显示类方法不再启动旧服务，
 * 旧服务代码保留（已 `@Deprecated`）仅作回滚参考。无障碍服务对窗口事件的监听不受影响。
 */
object ClipboardFloatLifecycle {
    /**
     * 同步 IME 跟随状态。
     *
     * 旧窗已下线，`clipboard_ime_auto_show`（默认 false）是唯一的自动显示闸门：
     * - false：把协调器的 `enabled` 置 false，下一次窗口事件只做收尾（不会 show 旧服务）；
     * - true：强制 `enabled=true`，让协调器把键盘可见性转发给新组件的 `showForIme`，
     *   不再要求用户同时打开旧的「剪贴板浮窗」总开关。
     */
    suspend fun syncFromSettings(context: Context, settingsRepository: SettingsRepository) {
        val settings = settingsRepository.settings.first()
        ClipboardFloatImeCoordinator.applySettings(
            settings.copy(
                clipboard = settings.clipboard.copy(
                    clipboardFloatEnabled = settings.clipboardImeAutoShow,
                ),
            ),
        )
    }

    /**
     * 旧入口：不再启动 [ClipboardFloatService]。
     *
     * 键盘可见时由 `ClipboardFloatHost.showForIme` 直接弹内置组件浮窗。
     */
    fun showForIme(context: Context, imeTop: Int, showChip: Boolean) = Unit

    /** 旧入口：不再启动 [ClipboardFloatService]；「打开剪贴板浮窗」动作已改弹内置组件。 */
    fun showExpanded(context: Context) = Unit

    /** 旧入口：旧窗从不显示，无需隐藏；空实现避免误拉起旧服务。 */
    fun hide(context: Context) = Unit

    /**
     * 若剪贴板浮窗正在显示，用新 Locale 重建 Compose 壳（不关闭浮窗）。
     *
     * 旧窗已下线：[ClipboardFloatService.isExpandedShowing] 恒为 false，这里直接跳过，
     * 避免 Locale 切换时 `startService` 把旧服务拉起来。
     */
    fun recreateForLocaleChange(context: Context) {
        if (!ClipboardFloatService.isExpandedShowing()) return
        val appContext = context.applicationContext
        appContext.startService(
            Intent(appContext, ClipboardFloatService::class.java).apply {
                action = ClipboardFloatService.ACTION_RECREATE_FOR_LOCALE
            }
        )
    }
}
