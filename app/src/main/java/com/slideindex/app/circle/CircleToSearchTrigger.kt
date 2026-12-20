/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.circle

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.settings.CircleToSearchSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * 移植自 MiCTS 的即圈即搜触发入口（GPL-3.0，见 THIRD_PARTY_NOTICES.md）。
 *
 * 真正唤起 Google 圈定即搜的是系统隐藏的语音交互服务；XGesture 只负责调用以及提供
 * LSPosed 侧的 CSHelper / CSService 适配。默认延迟和异步触发语义与 MiCTS 一致。
 */
object CircleToSearchTrigger {
    private const val TAG = "XGestureCircleToSearch"
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * 按 MiCTS 应用设置触发：默认延迟 0，异步触发关闭时同步等待后调用、打开时后台延迟调用。
     *
     * @return 已经派发或同步触发成功时为 true；同步触发失败返回 false。
     */
    fun execute(context: Context, settings: CircleToSearchSettings): Boolean {
        val delayMs = settings.defaultTriggerDelayMs.coerceIn(
            CircleToSearchSettings.TRIGGER_DELAY_MIN_MS,
            CircleToSearchSettings.TRIGGER_DELAY_MAX_MS,
        )
        val vibrate = settings.vibrate
        if (delayMs > 0L && !settings.asyncTrigger) {
            runBlocking { delay(delayMs) }
            return executeAndNotify(context, vibrate)
        }
        if (settings.asyncTrigger) {
            val appContext = context.applicationContext
            mainHandler.postDelayed(
                { executeAndNotify(appContext, vibrate) },
                delayMs,
            )
            return true
        }
        return executeAndNotify(context, vibrate)
    }

    private fun executeAndNotify(context: Context, vibrate: Boolean): Boolean {
        val triggered = trigger(CircleToSearchProtocol.DEFAULT_ENTRY_POINT, context, vibrate)
        if (!triggered) {
            runCatching {
                Toast.makeText(
                    context.applicationContext,
                    R.string.circle_to_search_trigger_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
        return triggered
    }

    /** 与 MiCTS `triggerCircleToSearch` 相同的隐藏接口调用；模块 Hook 也复用此入口。 */
    @SuppressLint("PrivateApi")
    fun trigger(entryPoint: Int, context: Context?, vibrate: Boolean): Boolean {
        val result = runCatching {
            val bundle = Bundle().apply {
                putLong(CircleToSearchProtocol.INVOCATION_TIME_KEY, SystemClock.elapsedRealtime())
                putInt(CircleToSearchProtocol.ENTRY_POINT_KEY, entryPoint)
                putBoolean(CircleToSearchProtocol.TRIGGER_MARKER, true)
            }
            val vimsClass = Class.forName("com.android.internal.app.IVoiceInteractionManagerService")
            val service = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "voiceinteraction")
            val vims = Class.forName("com.android.internal.app.IVoiceInteractionManagerService\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, service)
            val shown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HiddenApiBypass.invoke(
                    vimsClass,
                    vims,
                    "showSessionFromSession",
                    null,
                    bundle,
                    7,
                    "hyperOS_home",
                )
            } else {
                HiddenApiBypass.invoke(
                    vimsClass,
                    vims,
                    "showSessionFromSession",
                    null,
                    bundle,
                    7,
                )
            }
            shown as? Boolean ?: false
        }.onFailure { error ->
            Log.e(TAG, "triggerCircleToSearch invoke omni failed", error)
        }.getOrDefault(false)

        if (result && vibrate && context != null) {
            runCatching {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setFlags(128)
                    .build()
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK), attributes)
            }.onFailure { error ->
                Log.e(TAG, "triggerCircleToSearch vibrate failed", error)
            }
        }
        return result
    }
}
