package com.slideindex.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.service.VolumeWriteBridgeActivity
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 音量直连系统档位（通用版 H+A；原版 ContinuousAdjustController / VolumeControlHelper 的原逻辑保持不动）。
 *
 * 保留直连的三个特性，只对「绝对设置没到位」做通用兜底：
 * 1. 行程按调节条轨道高度换算（整条高度 = 0→100%），而不是原版的半屏固定行程；
 * 2. 目标档位线性换算、逐 1 级，无异步队列、无 10 级网格吸附；
 * 3. 同步 `setStreamVolume` 后立即回读，返回系统真实 fraction 用于显示。
 *
 * H（前台桥）：Android 17 后台音频强化下，浮层面板没有可见 Activity，ColorOS 等启用强制阻断的 ROM
 * 会静默忽略 `setStreamVolume`，只留下 10 级 `adjustStreamVolume` 步进（不跳级但无法 1% 递进）。
 * 连续写入被拒时按需拉起透明 [VolumeWriteBridgeActivity]，在面板调节期间保持可见以获得前台豁免，
 * 停止调节后超时自动释放；正常 ROM 一次写入即到位，桥永不启动，手感零变化。
 *
 * A（算法兜底）：绝对设置未到位时，后台单线程复用 [VolumeControlHelper.applyStreamLevel] 的回读校验、
 * 实测步长缓存、网格吸附与单调推进，不在主线程调用 `adjustStreamVolume`。该兜底依赖 ROM 仍允许
 * `adjustStreamVolume`；Android 17 严格模式会连步进一起忽略，此时只能靠前台桥恢复写入。
 */
internal object DirectVolumeAdjust {
    private const val TAG = "DirectVolumeAdjust"

    /** 连续多少次绝对写入被拒后才拉起前台桥（抑制 vivo/小米单帧回读滞后的误触发）。 */
    private const val BRIDGE_REJECT_THRESHOLD = 2

    /** 偏差小于该档数视为四舍五入误差，不算被强化拦截。 */
    private const val BRIDGE_MIN_GAP = 2

    private const val BRIDGE_RELEASE_DELAY_MS = 1_500L
    private const val BRIDGE_LAUNCH_THROTTLE_MS = 1_000L
    private const val BRIDGE_START_TIMEOUT_MS = 1_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val fallbackExecutor = Executors.newSingleThreadExecutor()
    private val fallbackGate = FallbackGate()

    @Volatile private var bridgeVisible = false
    @Volatile private var bridgeStarting = false
    @Volatile private var bridgeActivityRef: Activity? = null
    private var lastLaunchAtMs = 0L
    private var consecutiveRejects = 0
    private var lastWriteContext: Context? = null
    private var lastWriteFraction = Float.NaN

    private val releaseBridgeTask = Runnable { releaseBridgeNow() }
    private val clearBridgeStartingTask = Runnable { bridgeStarting = false }

    // 诊断包埋点（EdgeDiag 仅 debug 生效）：记录目标档位与系统回读，定位 ColorOS 的静默忽略/步长异常。
    private val diagHandler = Handler(Looper.getMainLooper())
    private var diagContext: Context? = null
    @Volatile private var lastDiagWant = -1
    private val delayedReadback = Runnable {
        val ctx = diagContext ?: return@Runnable
        val manager = ctx.getSystemService(AudioManager::class.java) ?: return@Runnable
        val stream = AudioManager.STREAM_MUSIC
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getStreamMinVolume(stream)
        } else {
            0
        }
        val max = manager.getStreamMaxVolume(stream).coerceAtLeast(min + 1)
        val after = manager.getStreamVolume(stream).coerceIn(min, max)
        EdgeDiag.log("volume", "directDelayed +200ms want=$lastDiagWant actual=$after range=$min..$max") // i18n-ignore
    }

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
        lastWriteContext = context.applicationContext
        lastWriteFraction = clamped
        runCatching { manager.setStreamVolume(stream, want, 0) }
            .onFailure { Log.w(TAG, "setStreamVolume failed want=$want", it) }
        val actual = manager.getStreamVolume(stream).coerceIn(min, max)
        var fallbackApplied = "none"
        if (actual != want) {
            if (abs(actual - want) >= BRIDGE_MIN_GAP) {
                consecutiveRejects++
                maybeLaunchBridge(context)
            } else {
                consecutiveRejects = 0
            }
            fallbackApplied = "asyncFallback"
            scheduleFallback(context.applicationContext, stream, min, max, want)
        } else {
            consecutiveRejects = 0
            fallbackGate.cancel()
        }
        scheduleBridgeRelease()
        EdgeDiag.log(
            "volume",
            "direct fraction=${String.format(Locale.US, "%.4f", clamped)} want=$want " +
                "setActual=$actual fallback=$fallbackApplied bridge=$bridgeVisible range=$min..$max", // i18n-ignore
        )
        diagContext = context.applicationContext
        lastDiagWant = want
        diagHandler.removeCallbacks(delayedReadback)
        diagHandler.postDelayed(delayedReadback, 200L)
        return (actual - min).toFloat() / (max - min)
    }

    /** 手势结束时把最新目标再写一次，避免 6ms 预算内没收敛完就停在中途。 */
    fun flushPending() {
        val ctx = lastWriteContext ?: return
        val fraction = lastWriteFraction
        if (fraction.isNaN()) return
        write(ctx, fraction)
    }

    fun onBridgeCreated(activity: Activity) {
        mainHandler.removeCallbacks(clearBridgeStartingTask)
        bridgeStarting = false
        bridgeActivityRef = activity
        scheduleBridgeRelease()
    }

    /** 桥进入前台可见：重写最新目标档位，恢复逐 1 级写入。 */
    fun onBridgeVisible(activity: Activity) {
        if (bridgeActivityRef !== activity) return
        mainHandler.removeCallbacks(clearBridgeStartingTask)
        bridgeStarting = false
        bridgeVisible = true
        consecutiveRejects = 0
        scheduleBridgeRelease()
        val ctx = lastWriteContext ?: return
        val fraction = lastWriteFraction
        if (fraction.isNaN()) return
        mainHandler.post { write(ctx, fraction) }
    }

    fun onBridgeHidden(activity: Activity) {
        if (bridgeActivityRef !== activity) return
        bridgeVisible = false
    }

    fun onBridgeDestroyed(activity: Activity) {
        if (bridgeActivityRef !== activity) return
        bridgeActivityRef = null
        bridgeVisible = false
        bridgeStarting = false
        consecutiveRejects = 0
    }

    /** 释放桥：停止调节后的超时任务调用，也可由面板关闭路径主动调用。 */
    fun releaseBridgeNow() {
        mainHandler.removeCallbacks(releaseBridgeTask)
        mainHandler.removeCallbacks(clearBridgeStartingTask)
        bridgeActivityRef?.let { activity ->
            runCatching {
                if (!activity.isFinishing) activity.finish()
            }
        }
        bridgeActivityRef = null
        bridgeVisible = false
        bridgeStarting = false
        consecutiveRejects = 0
    }

    private fun maybeLaunchBridge(context: Context) {
        if (consecutiveRejects < BRIDGE_REJECT_THRESHOLD || bridgeVisible || bridgeStarting) return
        val now = SystemClock.uptimeMillis()
        if (now - lastLaunchAtMs < BRIDGE_LAUNCH_THROTTLE_MS) return
        lastLaunchAtMs = now
        bridgeStarting = true
        mainHandler.removeCallbacks(clearBridgeStartingTask)
        mainHandler.postDelayed(clearBridgeStartingTask, BRIDGE_START_TIMEOUT_MS)
        val intent = Intent(context, VolumeWriteBridgeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { context.startActivity(intent) }
            .onFailure {
                bridgeStarting = false
                mainHandler.removeCallbacks(clearBridgeStartingTask)
                Log.w(TAG, "launch volume bridge failed", it)
            }
        EdgeDiag.log("volume", "bridgeLaunch rejects=$consecutiveRejects") // i18n-ignore
    }

    private fun scheduleBridgeRelease() {
        mainHandler.removeCallbacks(releaseBridgeTask)
        mainHandler.postDelayed(releaseBridgeTask, BRIDGE_RELEASE_DELAY_MS)
    }

    /** 后台单线程收敛：只在最新目标仍未到位时复用原版的回读校验与自适应步长。 */
    private fun scheduleFallback(
        appContext: Context,
        stream: Int,
        min: Int,
        max: Int,
        want: Int,
    ) {
        val token = fallbackGate.schedule(want)
        runCatching {
            fallbackExecutor.execute {
                val target = fallbackGate.takeIfCurrent(token) ?: return@execute
                val manager = appContext.getSystemService(AudioManager::class.java)
                    ?: run {
                        fallbackGate.clearIfCurrent(token, target)
                        return@execute
                    }
                val current = manager.getStreamVolume(stream).coerceIn(min, max)
                if (current == target) {
                    fallbackGate.clearIfCurrent(token, target)
                    return@execute
                }
                val finalLevel = runCatching {
                    VolumeControlHelper.applyStreamLevel(manager, stream, target, min, max) {
                        !bridgeVisible && fallbackGate.isCurrent(token, target)
                    }
                }.getOrElse {
                    Log.w(TAG, "fallback applyStreamLevel failed", it)
                    manager.getStreamVolume(stream).coerceIn(min, max)
                }
                if (fallbackGate.clearIfCurrent(token, target)) {
                    EdgeDiag.log(
                        "volume",
                        "directFallback target=$target actual=$finalLevel range=$min..$max", // i18n-ignore
                    )
                }
            }
        }.onFailure { Log.w(TAG, "fallback schedule failed", it) }
    }
}

/**
 * 后备任务的「最新目标」闸门。
 *
 * 每次调度或取消都会换一个 generation；旧任务只能继续处理与当前 generation + target
 * 完全一致的请求。不可变状态 + CAS 保证主线程的成功写入/新目标不会被旧 worker 清掉。
 */
internal class FallbackGate {
    private data class State(val generation: Long, val pending: Int)

    private val state = AtomicReference(State(0L, NONE))

    fun schedule(want: Int): Long {
        while (true) {
            val current = state.get()
            val next = State(current.generation + 1, want)
            if (state.compareAndSet(current, next)) return next.generation
        }
    }

    fun cancel() {
        while (true) {
            val current = state.get()
            if (state.compareAndSet(current, State(current.generation + 1, NONE))) return
        }
    }

    fun takeIfCurrent(token: Long): Int? {
        val current = state.get()
        if (current.generation != token) return null
        return current.pending.takeUnless { it == NONE }
    }

    fun isCurrent(token: Long, want: Int): Boolean {
        val current = state.get()
        return current.generation == token && current.pending == want
    }

    /** 只有仍是这次请求的主人时才清空，返回是否清空成功。 */
    fun clearIfCurrent(token: Long, want: Int): Boolean {
        while (true) {
            val current = state.get()
            if (current.generation != token || current.pending != want) return false
            if (state.compareAndSet(current, State(current.generation + 1, NONE))) return true
        }
    }

    private companion object {
        const val NONE = Int.MIN_VALUE
    }
}
