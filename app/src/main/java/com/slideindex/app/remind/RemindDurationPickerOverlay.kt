package com.slideindex.app.remind

/**
 * Portions derived from EdgeGesture (https://github.com/evilgodxu/EdgeGesture)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.util.Log
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.RemindPresets
import com.slideindex.app.ui.duration.MinutesDurationPickerCard
import com.slideindex.app.util.PermissionHelper

object RemindDurationPickerOverlay {
    private const val TAG = "RemindDurationPicker"
    private var host: OverlayComposeDialogHost? = null

    fun show(context: Context, settings: AppSettings) {
        if (!PermissionHelper.canDrawOverlays(context)) {
            context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            return
        }
        val hostContext = MessageOverlayHost.resolveHostContext(context) ?: context.applicationContext
        val dialogHost = host ?: OverlayComposeDialogHost(
            context = hostContext,
            fullScreen = false
        ).also { host = it }
        dialogHost.show {
            RemindDurationPickerContent(
                context = hostContext,
                settings = settings,
                onConfirm = { minutes ->
                    if (settings.remindUseSystemTimer) {
                        openSystemTimer(hostContext, minutes)
                    } else {
                        RemindAlarmScheduler.toggle(hostContext, minutes)
                    }
                    dialogHost.dismiss()
                },
                onDismiss = { dialogHost.dismiss() },
            )
        }
    }

    fun dismiss() {
        host?.dismiss()
    }

    /**
     * 「勾选」后的那一档：**静默**把倒计时建进系统时钟，不跳界面。
     *
     * 不能用 `resolveActivity(intent, MATCH_DEFAULT_ONLY)` 预判：`ACTION_SET_TIMER` 的
     * 时钟 App 过滤器未必带 CATEGORY_DEFAULT，一预判就会被过滤掉，然后静默回退内置闹钟
     * ——用户看到的就是"勾了也没反应"。直接 start，接不住才回退。
     *
     * 清单必须声明 `com.android.alarm.permission.SET_ALARM`：系统时钟的 SET_TIMER Activity
     * 带 `android:permission`（AOSP / HyperOS 同源），缺权限时 `startActivity` 直接抛
     * `SecurityException`。2026-12 反馈的「HyperOS 有倒计时但勾了不调用」就是这里被静默回退。
     */
    private fun openSystemTimer(context: Context, minutes: Int): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (error: SecurityException) {
            // 权限被 ROM 拒：必须明确告知 + 回退内置，不能静默——否则用户以为系统倒计时已生效。
            Log.w(TAG, "system timer blocked by permission, fallback to built-in", error)
            Toast.makeText(
                context,
                R.string.gesture_remind_system_timer_fallback,
                Toast.LENGTH_SHORT,
            ).show()
            RemindAlarmScheduler.toggle(context, minutes)
        } catch (error: ActivityNotFoundException) {
            // 没有能处理 SET_TIMER 的时钟 App：静默回退内置闹钟（历史行为）。
            Log.w(TAG, "system timer not handled, fallback to built-in", error)
            RemindAlarmScheduler.toggle(context, minutes)
        }
    }
}

@androidx.compose.runtime.Composable
private fun RemindDurationPickerContent(
    context: Context,
    settings: AppSettings,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    MinutesDurationPickerCard(
        titleRes = R.string.gesture_remind_picker_title,
        presetMinutesRes = R.string.gesture_remind_picker_preset_minutes,
        minutesLabelRes = R.string.gesture_remind_picker_minutes_label,
        minutesValueRes = R.string.gesture_remind_picker_minutes_value,
        confirmRes = R.string.gesture_remind_picker_confirm,
        cancelRes = R.string.gesture_remind_picker_cancel,
        pendingMinutesForSelection = { selectedMinutes ->
            if (RemindAlarmScheduler.isPending(context, selectedMinutes)) selectedMinutes else null
        },
        formatMinutes = { minutes ->
            context.getString(R.string.gesture_remind_picker_minutes_value, minutes)
        },
        // 预设是用户在设置里改过的那份；上限 24 小时。
        presetMinutes = settings.remindPresetMinutes,
        maxMinutes = RemindPresets.MAX_MINUTES,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
