/*
 * 移植自 GestureEVO（https://github.com/LumiaGG/GestureEVO，GPL-3.0-only）
 *   源文件：drop/GlobalPressDragSource.kt
 * 已按本项目的包结构、设置体系与流转栏集成层改写（部分逻辑为本项目新增）；
 * 版权与许可声明见 THIRD_PARTY_NOTICES.md，文件级映射见 docs/ATTRIBUTIONS.md。
 */

package com.slideindex.app.dragpress

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ClipData
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.slideindex.app.shizuku.ITouchInterruptionGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 全局长按强行拖拽手势检测与调度器：
 * - 监听特权触摸事件流；
 * - 识别单指长按（移动限制在 36px 以内，达到时长阈值后 armed 并震动）；
 * - 用户移动手指后 fired，通过 Shizuku 注入 CANCEL 掐断源应用触摸；
 * - 挂载透明防触遮罩，抓取触摸点文字/内容，无缝唤起流转栏（DragDropFlowController）接管后续拖拽。
 */
class GlobalPressDragSource(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean,
    private val getTimeoutMs: () -> Int,
    private val isVibrateEnabled: () -> Boolean,
    private val isImmediateEnabled: () -> Boolean = { false },
    private val isEarlyTextEnabled: () -> Boolean = { false },
    /** 「规则分发 → 长按文本触发」：与拖拽**并存**——两者都从按下那一刻开始计时。 */
    private val isCapsuleEnabled: () -> Boolean = { false },
    private val getCapsuleTimeoutMs: () -> Int = { 500 },
    /** 拖拽是否启用（原来由 isEnabled 兼职，现在拆开，避免"开了胶囊就把拖拽关掉"）。 */
    private val isDragEnabled: () -> Boolean = { true },
    private val onLongPressText: ((text: String, sourcePackage: String?) -> Unit)? = null,
    private val getWhitelist: () -> Set<String> = { emptySet() },
    private val panel: () -> ContentDragTarget?,
) {
    private val context: Context get() = service
    private val main = Handler(Looper.getMainLooper())
    private val detector = PressTriggerDetector(ViewConfiguration.get(context).scaledTouchSlop.toFloat())
    private val blocker = BackgroundTouchBlocker(context)
    private val preview = DragContentPreview(context, scope)
    private val capture = PressContentCapture(service)
    private val captureGate = Mutex()

    private var sourceCheck: Job? = null
    private var preparation: Job? = null
    private var preparationTimeout: Job? = null
    private var windowCheck: Job? = null
    private var screenStartRetry: Runnable? = null
    private var interruptionAllowed: AtomicBoolean? = null
    private var sourcePackage: String? = null
    private var earlyText: String? = null
    private var downX = 0f
    private var downY = 0f
    @Volatile private var generation = 0L
    private var active = false
    private var shown = false
    private var preparing = false
    private var readyNotified = false
    val isGestureActive: Boolean get() = active || shown || preparing
    private var systemDrag = false
    private var captureX = 0f
    private var captureY = 0f
    private var latestX = 0f
    private var latestY = 0f

    private val input = TouchInputSource(context, scope, ::onPointer) { cancel("input_disconnected") }

    /** 胶囊长按计时（与拖拽计时独立，但都从按下那一刻算起）。 */
    private var capsuleFireRunnable: Runnable? = null

    private val arm = Runnable {
        if (!allowed()) {
            cancel("confirmation_not_allowed")
        } else {
            detector.arm(SystemClock.uptimeMillis())
            captureX = latestX
            captureY = latestY
            notifyReady()
            if (isImmediateEnabled() && detector.isReady) {
                prepareDrag()
            }
        }
    }

    private val expiry = Runnable { cancel("gesture_timeout") }

    fun start() {
        panel()?.setOnContentConvertedListener { convertedClip, _ ->
            if (!shown && !preparing) return@setOnContentConvertedListener
            val bounds = getScreenBounds()
            scope.launch {
                preview.show(convertedClip, latestX, latestY, bounds)
            }
        }
        if (isEnabled() && screenReady()) {
            input.start()
        } else {
            input.stop()
        }
    }

    /**
     * 开关变化时重新启停触摸流。
     *
     * [enabled] 由调用方用同一帧设置快照算好传入：`readSnapshot()` 由另一个协程异步刷新，
     * 在这里回读可能还是上一帧（开关刚打开时会被读成关闭，输入流就再也起不来）。
     */
    fun onSettingsChanged(enabled: Boolean? = null) {
        cancel("settings_changed")
        if ((enabled ?: isEnabled()) && screenReady()) {
            input.start()
        } else {
            input.stop()
        }
    }

    private fun screenReady(): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        return (power?.isInteractive == true) && (keyguard?.isKeyguardLocked != true)
    }

    private fun allowed(): Boolean = isEnabled() && active && !systemDrag && screenReady() && panel() != null

    private fun onPointer(action: Int, x: Float, y: Float, time: Long) {
        if (kotlin.math.abs(SystemClock.uptimeMillis() - time) > 1000) {
            cancel("stale_input")
            return
        }
        latestX = x
        latestY = y
        if (action == MotionEvent.ACTION_DOWN) {
            cancel("next_down")
            if (systemDrag || !isEnabled() || !screenReady() || panel() == null) return
            active = true
            downX = x
            downY = y
            // 拖拽和胶囊**共享同一次按下**：拖拽按自己的时长判定，胶囊按自己的时长判定，
            // 所以"弹出胶囊所花的时间"自然算进拖拽长按里（不会再多等一份）。
            val dragMs = getTimeoutMs().coerceIn(200, 2000).toLong()
            val capsuleMs = getCapsuleTimeoutMs()
                .coerceIn(
                    com.slideindex.app.link.LinkCapsuleLimits.MIN_LONG_PRESS_MS,
                    com.slideindex.app.link.LinkCapsuleLimits.MAX_LONG_PRESS_MS,
                )
                .toLong()
            val primaryMs = if (isDragEnabled()) dragMs else capsuleMs
            detector.start(x, y, time, primaryMs)
            checkSource(x, y)
            main.postAtTime(arm, detector.deadline())
            if (isCapsuleEnabled()) {
                val capsuleFire = Runnable { fireCapsuleLongPress() }
                capsuleFireRunnable = capsuleFire
                // 按时长弹出；图片不会被弹成胶囊（取词对图片节点直接返回 null），
                // 所以不需要靠"延后"来给拖拽让路。
                main.postAtTime(capsuleFire, time + capsuleMs)
            }
            main.postDelayed(expiry, 15_000)
            return
        }
        if (!active) return
        if (!allowed()) {
            cancel("pointer_not_allowed")
            return
        }
        if (action == MotionEvent.ACTION_UP) {
            if (shown) panel()?.updateContentDrag(x, y, release = true)
            cancel("pointer_up")
            return
        }
        detector.onPointerEvent(action, x, y, 1)
        if (!detector.isActive) {
            cancel(if (action == MotionEvent.ACTION_MOVE) "moved_before_hold" else "contact_cancelled")
            return
        }
        if (detector.isFired) {
            prepareDrag()
        }
        if (shown || preparing) {
            panel()?.updateContentDrag(x, y)
            preview.move(x, y, getScreenBounds())
        }
    }

    private fun getScreenBounds(): android.graphics.Rect {
        val wm = context.getSystemService(WindowManager::class.java)
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun checkSource(x: Float, y: Float) {
        val request = generation
        sourceCheck = scope.launch(Dispatchers.IO) {
            try {
                val origin = capture.sourcePackageAt(x, y)
                val whitelist = getWhitelist()
                val rejection = when {
                    origin == null -> "source_unavailable"
                    capture.excludedPackage(origin) -> "protected_package"
                    whitelist.isNotEmpty() && origin !in whitelist -> "package_not_whitelisted"
                    else -> null
                }
                withContext(Dispatchers.Main) {
                    if (generation != request || !allowed()) return@withContext
                    if (rejection != null || origin == null) {
                        cancel(rejection ?: "source_unavailable")
                        return@withContext
                    }
                    sourcePackage = origin
                    notifyReady()
                    if (detector.isFired || (isImmediateEnabled() && detector.isReady)) prepareDrag()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    if (generation == request) cancel("source_check_failed")
                }
            }
        }
    }

    private fun notifyReady() {
        if (readyNotified || !detector.isReady || sourcePackage == null || !allowed()) return
        readyNotified = true
        if (isVibrateEnabled()) {
            performHapticFeedback()
        }
    }

    /** 抓取手指下的文字并回调（不动触摸流、不掐断源应用）。 */
    private fun fireCapsuleLongPress() {
        val callback = onLongPressText ?: return
        // 手指已经抬起 / 手势被打断 / 已经在拖拽（准备或展示）/ 拖拽已判定成立 → 不再补弹。
        if (!active || !isCapsuleEnabled() || preparing || shown) return
        val origin = sourcePackage ?: return
        val x = captureX
        val y = captureY
        val request = generation
        scope.launch(Dispatchers.IO) {
            // ⚠️ 这里**不再抢** captureGate：那把锁是给拖拽的内容抓取用的，
            // 抢到它会让 `prepareDrag()` 的 tryLock 失败直接 cancel("capture_busy")，
            // 图片这类"抓取较慢"的内容最容易撞上，表现就是"长按图片拖拽经常失效"。
            // 竞争窗口用下面的 preparing/shown 判断收窄即可。
            try {
                val saved = earlyText
                // 廉价取词：`longClickText` 只读节点文本，**图片节点直接返回 null**，
                // 所以"图片长按"不会弹胶囊、也不会去抢拖拽要用的内容抓取通道。
                val cheap = saved ?: runCatching { capture.textAt(x, y, origin) }.getOrNull()
                // 兜底：仅当没开拖拽时才允许现场抓内容（避免与拖拽争抓取通道）。
                val text = cheap ?: if (isDragEnabled()) {
                    null
                } else {
                    runCatching {
                        capture.capture(x, y)
                    }.getOrNull()?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                }
                if (text.isNullOrBlank()) return@launch
                withContext(Dispatchers.Main) {
                    if (generation == request) callback(text, origin)
                }
            } catch (_: Exception) {
                // 抓文字失败就静默放弃：长按本身不该因为匹配失败而报错。
            }
        }
    }

    private fun performHapticFeedback() {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(20)
        }
    }

    private fun prepareDrag() {
        // 拖拽未启用时不做准备（胶囊只是"顺带匹配"，不抢占拖拽）。
        if (!isDragEnabled()) return
        // 已经进入拖拽：把没到点的胶囊计时掐掉，避免它半路插进来抢内容抓取。
        capsuleFireRunnable?.let(main::removeCallbacks)
        capsuleFireRunnable = null
        if (shown || preparing || !(detector.isFired || (isImmediateEnabled() && detector.isReady)) || !allowed()) return
        val origin = sourcePackage ?: return
        val savedText = earlyText
        preparing = true
        val request = generation
        val started = SystemClock.uptimeMillis()
        val x = captureX
        val y = captureY
        val inputX = latestX
        val inputY = latestY
        @Suppress("DEPRECATION")
        val displayId = context.getSystemService(WindowManager::class.java).defaultDisplay.displayId
        val permitted = AtomicBoolean(true).also { interruptionAllowed = it }
        val guard = object : ITouchInterruptionGuard.Stub() {
            override fun isCurrent(): Boolean = permitted.get()
        }
        preparation = scope.launch(Dispatchers.IO) {
            // 抓取锁只在"别人正在抓"时才等一小会儿；之前是 tryLock 失败立刻 cancel，
            // 任何并发的抓取（比如胶囊那边）都会让拖拽静默失败。
            val locked = withTimeoutOrNull(250) { captureGate.lock() } != null
            if (!locked) {
                withContext(Dispatchers.Main) {
                    if (generation == request) cancel("capture_busy")
                }
                return@launch
            }
            try {
                if (!capture.isSourceAppCurrent(origin)) {
                    withContext(Dispatchers.Main) {
                        if (generation == request) cancel("source_changed")
                    }
                    return@launch
                }
                coroutineScope {
                    val content = async {
                        if (savedText != null) {
                            ClipData.newPlainText("drag_text", savedText)
                        } else {
                            capture.capture(x, y)
                        }
                    }
                    val interruption = async {
                        try {
                            input.interruptSourceTouch(
                                origin,
                                inputX,
                                inputY,
                                displayId,
                                SystemClock.uptimeMillis() + 500,
                                guard
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w("GlobalPressDragSource", "interruptSourceTouch failed: ${error.message}")
                            false
                        }
                    }
                    val payload = content.await()
                    if (payload == null) {
                        withContext(Dispatchers.Main) {
                            if (generation == request) cancel("content_unavailable")
                        }
                        return@coroutineScope
                    }
                    interruption.await()
                    val sourceCurrent = capture.isSourceAppCurrent(origin)
                    withContext(Dispatchers.Main) {
                        if (generation != request || !permitted.get() || !allowed()) return@withContext
                        if (!sourceCurrent) {
                            cancel("source_app_changed")
                            return@withContext
                        }
                        if (SystemClock.uptimeMillis() - started > 1800) {
                            cancel("preparation_timeout")
                            return@withContext
                        }
                        preparationTimeout?.cancel()
                        preparationTimeout = null
                        beginPanel(payload, request)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("GlobalPressDragSource", "Press preparation failed", error)
                withContext(Dispatchers.Main) {
                    if (generation == request) cancel("preparation_failed")
                }
            } finally {
                captureGate.unlock()
            }
        }
        preparationTimeout = scope.launch(Dispatchers.Main) {
            delay(1800)
            if (generation == request && preparing && !shown) cancel("preparation_timeout")
        }
    }

    private fun beginPanel(content: ClipData, request: Long) {
        if (generation != request || !allowed()) return
        val accepted = panel()?.beginContentDrag(
            content,
            latestX,
            latestY,
            stillCurrent = { generation == request && allowed() },
            onReady = {
                if (generation == request && allowed()) {
                    preparing = false
                    shown = true
                }
            },
            onFailed = { reason ->
                if (generation == request) cancel("panel_$reason")
            }
        ) == true
        if (!accepted) {
            cancel("panel_begin_failed")
        } else {
            blocker.start(
                stillCurrent = { generation == request && allowed() },
                onExtraTap = {
                    // 挡层上的 DOWN 一定是另一根手指：主指在 evdev 流里，事件不进这个窗。
                    if (generation == request && shown && allowed()) {
                        panel()?.toggleContentConversion()
                    }
                },
            )
            scope.launch(Dispatchers.Main) {
                if (generation == request && allowed()) {
                    preview.show(content, latestX, latestY, getScreenBounds())
                }
            }
        }
    }

    fun onWindowEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            if (!isEarlyTextEnabled()) return
            val origin = sourcePackage ?: return
            if (earlyText != null || preparing || shown || !allowed() ||
                event.eventTime < detector.downTime() || event.packageName?.toString() != origin
            ) return
            earlyText = runCatching { capture.longClickText(event, downX, downY, origin) }.getOrNull()
            return
        }
        if (!active || (event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
                event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        ) return
        val origin = sourcePackage ?: return
        val request = generation
        windowCheck?.cancel()
        windowCheck = scope.launch(Dispatchers.IO) {
            try {
                val current = capture.isSourceAppCurrent(origin)
                withContext(Dispatchers.Main) {
                    if (generation == request && active && !current) cancel("source_app_changed")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    if (generation == request) cancel("source_check_failed")
                }
            }
        }
    }

    fun onSystemDragStarted() {
        systemDrag = true
        cancel("system_drag_started")
    }

    fun onSystemDragEnded() {
        systemDrag = false
    }

    /**
     * 屏幕/锁屏状态变化：熄屏停流，解锁补启。
     *
     * ACTION_USER_PRESENT 到达时 KeyguardManager 可能还报 locked（真机上见过），
     * 所以 [startInputWhenReady] 会补查几次；否则一旦误判就再没有触发点，只能重建宿主。
     */
    fun onScreenChanged() {
        cancel("screen_changed")
        screenStartRetry?.let(main::removeCallbacks)
        screenStartRetry = null
        if (!isEnabled()) {
            input.stop()
            return
        }
        startInputWhenReady(SCREEN_START_RETRY_COUNT)
    }

    private fun startInputWhenReady(retriesLeft: Int) {
        if (!isEnabled()) {
            input.stop()
            return
        }
        if (screenReady()) {
            input.start()
            return
        }
        if (retriesLeft <= 0) {
            input.stop()
            return
        }
        val retry = Runnable { startInputWhenReady(retriesLeft - 1) }
        screenStartRetry = retry
        main.postDelayed(retry, SCREEN_START_RETRY_DELAY_MS)
    }

    fun cancel(reason: String = "lifecycle") {
        // 失败原因以前完全静默，现场只能靠进程/窗口反推；只记"确实有东西被取消"的路径，
        // 避免每次 ACTION_DOWN 的 next_down 刷屏。
        if (reason != "next_down" && (active || shown || preparing)) {
            Log.d("GlobalPressDragSource", "cancel: $reason")
        }
        generation++
        capsuleFireRunnable?.let(main::removeCallbacks)
        capsuleFireRunnable = null
        interruptionAllowed?.set(false)
        interruptionAllowed = null
        preparation?.cancel()
        preparation = null
        active = false
        shown = false
        preparing = false
        readyNotified = false
        sourcePackage = null
        earlyText = null
        detector.cancel()
        main.removeCallbacks(arm)
        main.removeCallbacks(expiry)
        sourceCheck?.cancel()
        sourceCheck = null
        preparationTimeout?.cancel()
        preparationTimeout = null
        windowCheck?.cancel()
        windowCheck = null
        panel()?.cancelContentDrag()
        preview.clear()
        blocker.stop()
    }

    fun close() {
        cancel("source_closed")
        screenStartRetry?.let(main::removeCallbacks)
        screenStartRetry = null
        preview.clear()
        input.stop()
        blocker.close()
    }

    private companion object {
        /** 解锁后 KeyguardManager 可能滞后，最多补查两次（每次 500ms）。 */
        const val SCREEN_START_RETRY_COUNT = 2
        const val SCREEN_START_RETRY_DELAY_MS = 500L
    }
}
