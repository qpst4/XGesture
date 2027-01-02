package com.slideindex.app.util

import android.content.Context
import android.os.SystemClock
import com.slideindex.app.display.BelowZeroScrubTarget
import com.slideindex.app.display.DisplayEyeCareEngine
import com.slideindex.app.display.DisplayOpticsStore
import com.slideindex.app.diagnostic.EdgeDiag
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * 亮度 / 音量的连续调节控制器。
 *
 * 两条写入路径都必须是「主线程只更新 UI 状态、真正的系统写入丢到单线程 worker 上合并」：
 * - 音量：绝对设置被 ColorOS 拒时会退化成多次 `adjustStreamVolume`，一次 MOVE 十几轮 binder
 *   就能把主线程钉死（旧实现 253 次/秒，Choreographer 一次丢 459 帧）；
 * - 亮度：只走 Shizuku shell 时单次写入是百毫秒量级，写一次就卡一帧。
 *
 * 合并策略统一为「最新值优先」：手势期间中间值可以丢，最后一个值绝不能丢。
 */
class ContinuousAdjustController(
    private val context: Context,
    private val overlayBrightness: OverlayBrightnessControl?,
) {
    enum class Mode {
        VOLUME,
        BRIGHTNESS,
    }

    private data class BrightnessRequest(val fraction: Float, val commitAutoAdj: Boolean)

    private val appContext = context.applicationContext

    private var activeMode: Mode? = null
    private var anchorRawY = Float.NaN
    private var baselineFraction = 0f
    private var lastFraction = Float.NaN
    private var lastCommittedFraction = Float.NaN
    private var lastWriteWasDuringGesture = false

    /** 亮度写入：单线程 + 最新值优先。 */
    private val brightnessWriteExecutor = Executors.newSingleThreadExecutor()
    private val pendingBrightness = AtomicReference<BrightnessRequest?>(null)
    private val brightnessWriteRunning = AtomicBoolean(false)
    private var lastBrightnessWriteAtMs = 0L
    private var lastScrubRawY = Float.NaN
    private var scrubAccumulatorPx = 0f

    /** 音量写入：单线程 + 最新值优先（这是把主线程从 binder 里救出来的关键）。 */
    private val volumeWriteExecutor = Executors.newSingleThreadExecutor()
    private val pendingVolumeFraction = AtomicReference<Float?>(null)
    private val volumeWriteRunning = AtomicBoolean(false)
    private var lastVolumeTraceAtMs = 0L

    private var gestureStartedAtMs = 0L

    fun begin(mode: Mode, rawY: Float): Boolean {
        if (!hasAccess(mode)) return false
        if (activeMode != mode) {
            activeMode = mode
            anchorRawY = rawY
            lastScrubRawY = rawY
            scrubAccumulatorPx = 0f
            lastCommittedFraction = Float.NaN
            baselineFraction = readCurrentFraction(mode)
            lastFraction = baselineFraction
            gestureStartedAtMs = SystemClock.uptimeMillis()
            lastVolumeTraceAtMs = gestureStartedAtMs
            EdgeDiag.log(
                "adjust",
                "begin mode=$mode rawY=$rawY baseline=${"%.3f".format(baselineFraction)} " +
                    "scale=${describeScale(mode)}"
            )
        }
        return true
    }

    fun update(mode: Mode, rawY: Float) {
        if (activeMode != mode) return
        val rawFraction = rawFractionFor(rawY)
        if (mode == Mode.BRIGHTNESS) {
            val deltaPx = if (lastScrubRawY.isNaN()) 0f else lastScrubRawY - rawY
            lastScrubRawY = rawY
            scrubAccumulatorPx += deltaPx
            val steps = (scrubAccumulatorPx / SCRUB_STEP_PX).toInt()
            if (steps != 0) scrubAccumulatorPx -= steps * SCRUB_STEP_PX
            val optics = DisplayOpticsStore.read(appContext)
            if (steps < 0 && rawFraction <= 0f) {
                if (optics.belowZeroTarget != BelowZeroScrubTarget.NONE) {
                    DisplayEyeCareEngine.applyBelowZeroScrub(appContext, optics.belowZeroTarget, -steps)
                }
                applyFraction(mode, 0f)
                return
            }
            if (optics.extraDimEnabled && (steps > 0 || deltaPx > 0f)) {
                if (steps > 0) DisplayEyeCareEngine.reduceExtraDimByScrub(appContext, steps)
                holdBrightnessAt(rawY)
                return
            }
        }
        applyFraction(mode, rawFraction.coerceIn(0f, 1f))
    }

    /** 上拖被「更暗模式」吃掉时保持系统亮度不跳，等更暗退回 0 后再继续。 */
    private fun holdBrightnessAt(rawY: Float) {
        val held = if (lastFraction.isNaN()) {
            readCurrentFraction(Mode.BRIGHTNESS)
        } else {
            lastFraction.coerceIn(0f, 1f)
        }
        anchorRawY = rawY
        baselineFraction = held
        lastFraction = held
    }

    fun applyOnce(mode: Mode, anchorRawY: Float, targetRawY: Float): Float? {
        if (!begin(mode, anchorRawY)) return null
        update(mode, targetRawY)
        val fraction = currentFraction()
        end()
        return fraction
    }

    fun end() {
        val mode = activeMode ?: return
        val fraction = lastFraction
        activeMode = null
        lastScrubRawY = Float.NaN
        scrubAccumulatorPx = 0f
        anchorRawY = Float.NaN
        lastFraction = Float.NaN
        lastCommittedFraction = Float.NaN
        if (mode == Mode.BRIGHTNESS && !fraction.isNaN()) {
            flushBrightnessCommit(fraction)
        } else {
            if (mode == Mode.VOLUME && VolumeSyncAlgorithmStore.isEnabled(appContext)) {
                DirectVolumeAdjust.flushPending()
            }
            flushVolumeTrace()
            clearBrightnessPreview()
        }
        EdgeDiag.log(
            "adjust",
            "end mode=$mode fraction=${if (fraction.isNaN()) "-" else "%.3f".format(fraction)} " +
                "duration=${SystemClock.uptimeMillis() - gestureStartedAtMs}ms"
        )
    }

    fun readCurrentFraction(mode: Mode): Float = when (mode) {
        Mode.VOLUME -> VolumeControlHelper.readFraction(appContext, VolumeControlHelper.Stream.MEDIA)
        Mode.BRIGHTNESS -> BrightnessControlHelper.readBrightnessFraction(appContext)
    }

    fun clearBrightnessPreview() {
        overlayBrightness?.apply(null)
    }

    fun currentMode(): Mode? = activeMode

    fun currentFraction(): Float =
        if (lastFraction.isNaN()) 0f else lastFraction.coerceIn(0f, 1f)

    fun setFraction(mode: Mode, fraction: Float, previewOnly: Boolean = false) {
        if (!hasAccess(mode)) return
        val clamped = fraction.coerceIn(0f, 1f)
        lastFraction = clamped
        when (mode) {
            // 新算法开关：开 = 直连系统档位；关 = 原版异步队列（原逻辑不动）。
            Mode.VOLUME -> if (VolumeSyncAlgorithmStore.isEnabled(appContext)) {
                lastFraction = DirectVolumeAdjust.write(appContext, clamped)
            } else {
                queueVolumeWrite(clamped)
            }
            Mode.BRIGHTNESS -> {
                if (!BrightnessControlHelper.hasAccess(appContext)) return
                if (previewOnly) {
                    queueBrightnessWrite(BrightnessRequest(clamped, commitAutoAdj = false))
                } else {
                    flushBrightnessCommit(clamped)
                }
            }
        }
    }

    private fun hasAccess(mode: Mode): Boolean = when (mode) {
        Mode.VOLUME -> VolumeControlHelper.hasAccess(appContext)
        Mode.BRIGHTNESS -> BrightnessControlHelper.hasAccess(appContext)
    }

    private fun describeScale(mode: Mode): String = when (mode) {
        Mode.VOLUME -> runCatching {
            val manager = appContext.getSystemService(android.media.AudioManager::class.java)
            if (manager == null) "audio=null"
            else VolumeControlHelper.describeScale(manager, android.media.AudioManager.STREAM_MUSIC)
        }.getOrElse { "audio=err:${it.javaClass.simpleName}" }

        Mode.BRIGHTNESS -> BrightnessControlHelper.describeScale(appContext)
    }

    private fun rawFractionFor(rawY: Float): Float {
        if (anchorRawY.isNaN()) return baselineFraction
        // 新算法开关：开 = 音量按条长行程；关 = 原版半屏固定行程（原逻辑不动）。
        val span = if (activeMode == Mode.VOLUME && VolumeSyncAlgorithmStore.isEnabled(appContext)) {
            DirectVolumeAdjust.spanPx(appContext)
        } else {
            appContext.resources.displayMetrics.heightPixels
                .coerceAtLeast(1) * DRAG_SPAN_SCREEN_FRACTION
        }
        return baselineFraction + (anchorRawY - rawY) / span
    }

    private fun fractionFor(rawY: Float): Float = rawFractionFor(rawY).coerceIn(0f, 1f)

    private fun applyFraction(mode: Mode, fraction: Float) {
        lastFraction = fraction.coerceIn(0f, 1f)
        when (mode) {
            // 新算法开关：开 = 直连系统档位；关 = 原版异步队列（原逻辑不动）。
            Mode.VOLUME -> if (VolumeSyncAlgorithmStore.isEnabled(appContext)) {
                lastFraction = DirectVolumeAdjust.write(appContext, lastFraction)
            } else {
                queueVolumeWrite(lastFraction)
            }
            Mode.BRIGHTNESS -> queueBrightnessWrite(
                BrightnessRequest(lastFraction, commitAutoAdj = false)
            )
        }
    }

    // ---------------------------------------------------------------- 音量

    private fun queueVolumeWrite(fraction: Float) {
        if (!VolumeControlHelper.hasAccess(appContext)) return
        pendingVolumeFraction.set(fraction)
        if (volumeWriteRunning.compareAndSet(false, true)) {
            runCatching { volumeWriteExecutor.execute(::drainVolumeWrites) }
                .onFailure { volumeWriteRunning.set(false) }
        }
    }

    private fun drainVolumeWrites() {
        try {
            while (true) {
                val fraction = pendingVolumeFraction.getAndSet(null) ?: break
                runCatching {
                    VolumeControlHelper.setFraction(
                        appContext,
                        VolumeControlHelper.Stream.MEDIA,
                        fraction,
                    )
                }.onFailure {
                    EdgeDiag.log("volume", "写入抛异常 ${it.javaClass.simpleName}: ${it.message}") // i18n-ignore
                }
                maybeFlushVolumeTrace()
                if (pendingVolumeFraction.get() == null) break
            }
        } finally {
            volumeWriteRunning.set(false)
            val leftover = pendingVolumeFraction.get()
            if (leftover != null && volumeWriteRunning.compareAndSet(false, true)) {
                runCatching { volumeWriteExecutor.execute(::drainVolumeWrites) }
                    .onFailure { volumeWriteRunning.set(false) }
            }
        }
    }

    private fun maybeFlushVolumeTrace() {
        val now = SystemClock.uptimeMillis()
        if (now - lastVolumeTraceAtMs < VOLUME_TRACE_INTERVAL_MS) return
        lastVolumeTraceAtMs = now
        VolumeStepStats.take()?.let { EdgeDiag.log("volume", it) }
    }

    private fun flushVolumeTrace() {
        VolumeStepStats.take()?.let { EdgeDiag.log("volume", "手势汇总 $it") } // i18n-ignore
    }

    // ---------------------------------------------------------------- 亮度

    private fun queueBrightnessWrite(request: BrightnessRequest) {
        if (!BrightnessControlHelper.hasAccess(appContext)) return
        pendingBrightness.set(request)
        if (brightnessWriteRunning.compareAndSet(false, true)) {
            runCatching { brightnessWriteExecutor.execute(::drainBrightnessWrites) }
                .onFailure { brightnessWriteRunning.set(false) }
        }
    }

    /** 松手提交：排在所有预览值之后，且不会被中间值覆盖。 */
    private fun flushBrightnessCommit(fraction: Float) {
        if (!BrightnessControlHelper.hasAccess(appContext)) {
            clearBrightnessPreview()
            return
        }
        queueBrightnessWrite(BrightnessRequest(fraction.coerceIn(0f, 1f), commitAutoAdj = true))
        android.os.Handler(android.os.Looper.getMainLooper()).post { clearBrightnessPreview() }
    }

    private fun drainBrightnessWrites() {
        try {
            while (true) {
                val request = pendingBrightness.getAndSet(null) ?: break
                // 合并：还有更新请求时直接用它（中间值可以丢，最后一个不能丢）
                val latest = pendingBrightness.getAndSet(null) ?: request
                // 手势中的预览值按最小间隔节流：shell 单次是百毫秒级，写太密只会把 worker 塞满，
                // 松手提交（commitAutoAdj=true）不受节流，必须立刻落地。
                if (!latest.commitAutoAdj) throttlePreviewWrite()
                writeSystemBrightness(latest.fraction, latest.commitAutoAdj)
                lastBrightnessWriteAtMs = SystemClock.uptimeMillis()
                if (pendingBrightness.get() == null) break
            }
        } finally {
            brightnessWriteRunning.set(false)
            val leftover = pendingBrightness.get()
            if (leftover != null && brightnessWriteRunning.compareAndSet(false, true)) {
                runCatching { brightnessWriteExecutor.execute(::drainBrightnessWrites) }
                    .onFailure { brightnessWriteRunning.set(false) }
            }
        }
    }

    /** 只在 worker 线程里 sleep，不碰主线程。 */
    private fun throttlePreviewWrite() {
        val now = SystemClock.uptimeMillis()
        val wait = PREVIEW_WRITE_MIN_INTERVAL_MS - (now - lastBrightnessWriteAtMs)
        if (wait in 1..PREVIEW_WRITE_MIN_INTERVAL_MS) {
            runCatching { Thread.sleep(wait) }
        }
    }

    private fun writeSystemBrightness(fraction: Float, commitAutoAdj: Boolean) {
        if (!BrightnessControlHelper.hasAccess(appContext)) return
        val clamped = fraction.coerceIn(0f, 1f)
        if (!commitAutoAdj && !lastCommittedFraction.isNaN() &&
            abs(lastCommittedFraction - clamped) < FRACTION_DEDUP_EPSILON &&
            lastWriteWasDuringGesture
        ) {
            return
        }
        val startedAt = SystemClock.uptimeMillis()
        val duringGesture = !commitAutoAdj
        // 拖动中绝不走 shell：ColorOS 收到 shell 写的亮度值后会按自己的换算回写，
        // 表现为"调上去又退回去"（2026-11-15 用户日志实测）。shell 只在松手后、
        // 且 Settings 的 int 写失败时做兜底，具体由 BrightnessControlHelper 内部判断。
        val includeShell = commitAutoAdj
        val synced = BrightnessControlHelper.writeBrightnessFraction(
            appContext,
            clamped,
            duringGesture = duringGesture,
            commitAutoAdj = commitAutoAdj,
            includeShell = includeShell,
        )
        val cost = SystemClock.uptimeMillis() - startedAt
        if (synced) {
            lastCommittedFraction = clamped
            lastWriteWasDuringGesture = duringGesture
        }
        EdgeDiag.log(
            "brightness",
            "write fraction=${"%.3f".format(clamped)} synced=$synced " +
                "duringGesture=$duringGesture commitAdj=$commitAutoAdj shell=$includeShell " +
                "cost=${cost}ms path=${BrightnessControlHelper.lastWritePath}"
        )
    }

    private companion object {
        private const val DRAG_SPAN_SCREEN_FRACTION = 0.5f
        private const val VOLUME_TRACE_INTERVAL_MS = 500L
        private const val FRACTION_DEDUP_EPSILON = 0.004f

        /** 预览写入的最小间隔：Settings 快路 1~3ms，30Hz 足够跟手且不浪费。 */
        private const val PREVIEW_WRITE_MIN_INTERVAL_MS = 33L
        /** 与 Lightspeed 连续手势一致：每 28px 记一档。 */
        private const val SCRUB_STEP_PX = 28f
    }
}
