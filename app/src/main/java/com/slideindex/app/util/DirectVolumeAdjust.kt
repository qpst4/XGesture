package com.slideindex.app.util

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlin.math.roundToInt

/**
 * 音量直连系统档位（新算法，独立文件；原版 ContinuousAdjustController / VolumeControlHelper 的原逻辑保持不动）。
 *
 * 每次滑动：
 * 1. 把目标档位一次性 `setStreamVolume` 写入系统（无退避、无 10 级网格吸附、无异步队列）；
 * 2. 回读系统真实档位，若未到位按方向 `adjustStreamVolume` ±1 单步修正一次；
 * 3. 返回系统真实 fraction（0..1），调用方直接用于显示。
 *
 * 行程：按调节条轨道高度换算（整条高度 = 0→100%）。
 */
internal object DirectVolumeAdjust {
    private const val TAG = "DirectVolumeAdjust"

    /** 与 AdjustLevelIndicatorLayoutEngine.layout 的 iconArea / labelArea 对齐。 */
    private const val TRACK_ICON_AREA_DP = 36f
    private const val TRACK_LABEL_AREA_DP = 22f

    /** 条长行程（px）：整条轨道高度对应 0→100%。 */
    fun spanPx(context: Context): Float {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        return (com.slideindex.app.overlay.AdjustLevelIndicator.PILL_HEIGHT_DP -
            TRACK_ICON_AREA_DP - TRACK_LABEL_AREA_DP)
            .coerceAtLeast(1f) * density
    }

    /** 写入媒体音量并返回系统真实 fraction（0..1）。 */
    fun write(context: Context, fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        if (!VolumeControlHelper.hasAccess(context)) return clamped
        val manager = context.getSystemService(AudioManager::class.java) ?: return clamped
        val stream = AudioManager.STREAM_MUSIC
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getStreamMinVolume(stream)
        } else {
            0
        }
        val max = manager.getStreamMaxVolume(stream).coerceAtLeast(min + 1)
        val want = (clamped * (max - min)).roundToInt() + min
        runCatching { manager.setStreamVolume(stream, want, 0) }
            .onFailure { Log.w(TAG, "setStreamVolume failed want=$want", it) }
        var actual = manager.getStreamVolume(stream).coerceIn(min, max)
        if (actual != want) {
            runCatching {
                manager.adjustStreamVolume(
                    stream,
                    if (want > actual) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    0,
                )
            }.onFailure { Log.w(TAG, "adjustStreamVolume failed", it) }
            actual = manager.getStreamVolume(stream).coerceIn(min, max)
        }
        return (actual - min).toFloat() / (max - min)
    }
}
