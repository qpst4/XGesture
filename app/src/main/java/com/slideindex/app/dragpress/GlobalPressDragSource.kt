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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 全局长按强行拖拽手势检测与调度器：
 * - 监听特权触摸事件流；
 * - 识别单指长按（移动限制在 36px 以内，达到时长阈值后 armed 并震动）；
 * - 用户移动手指后 fired，通过特权通道（Shizuku / Root）注入 CANCEL 掐断源应用触摸；
 * - 挂载透明防触遮罩，抓取触摸点文字/内容，无缝唤起流转栏（DragDropFlowController）接管后续拖拽。
 */
class GlobalPressDragSource(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean,
    private val getTimeoutMs: () -> Int,
    private val isVibrateEnabled: () -> Boolean,
    private val isImmediateEnabled: () -> Boolean = { false },
    /** 「长按松手取词」：长按就绪后原地松手打开取词分词，与 [isImmediateEnabled] 互斥。 */
    private val isReleasePickEnabled: () -> Boolean = { false },
    private val isEarlyTextEnabled: () -> Boolean = { false },
    /** 「规则分发 → 长按文本触发」：与拖拽并存，各自从按下那一刻开始计时。 */
    private val isCapsuleEnabled: () -> Boolean = { false },
    private val getCapsuleTimeoutMs: () -> Int = { 500 },
    /** 拖拽是否启用：与 isEnabled 拆开，避免开了胶囊把拖拽一起禁用。 */
    private val isDragEnabled: () -> Boolean = { true },
    /**
     * 旧的「链接胶囊 → 长按文本触发」入口：开关关闭时走这里，保持 PR 之前的单节点/抓取兜底与去重行为。
     */
    private val onLongPressText: ((text: String, sourcePackage: String?) -> Unit)? = null,
    /**
     * 开启「松手取词」后的链接胶囊匹配入口：抓取到文字后走规则匹配，返回本次是否弹出了胶囊
     * （[com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleCoordinator.tryLongPressCapsule]）。
     */
    private val onReleasePickCapsuleMatch: (suspend (text: String, sourcePackage: String) -> Boolean)? = null,
    /**
     * 长按就绪后原地松手：回调松手坐标与源包名，由宿主走标准取词链路
     * （[com.slideindex.app.service.SlideIndexAccessibilityService.pickFloatBallOnRelease]：无障碍 + OCR 兜底 + 识码），
     * 因此这里不预先抓字——抓字失败也要让宿主有机会走 OCR。
     */
    private val onReleasePick: ((x: Float, y: Float, origin: String) -> Unit)? = null,
    /** 松手取词进入「等胶囊判定」前先弹出加载态，不让用户觉得松手没反应。 */
    private val onReleasePickLoading: ((x: Float, y: Float) -> Unit)? = null,
    /** 这次松手取词被胶囊抢先（或手势已失效）时收起加载态。 */
    private val onReleasePickDismiss: (() -> Unit)? = null,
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
    /** 旧胶囊匹配任务；只在开关关闭的手势里使用。 */
    private var capsuleJob: Job? = null

    /** 胶囊优先判定：松手取词要等胶囊匹配有结果后再决定是否取词。 */
    private var capsuleMatchState = CapsuleMatchState.IDLE
    private var capsuleMatchSource = CapsuleMatchSource.NONE
    private var capsuleMatchRequest = 0L
    private var capsuleMatchJob: Job? = null
    private var pendingReleasePick: PendingReleasePick? = null
    /** 本次手势是否启用「松手取词」；在 ACTION_DOWN 锁存，手势期间不再回读设置。 */
    private var releasePickGesture = false

    private enum class CapsuleMatchState { IDLE, MATCHING, SHOWN, NONE }

    /** 胶囊命中来源：直接按在文字上（DIRECT）还是空白/邻近兜底匹配（FALLBACK）。 */
    private enum class CapsuleMatchSource { NONE, DIRECT, FALLBACK }

    private data class PendingReleasePick(val x: Float, val y: Float, val origin: String)

    /** 「长按超时直接开始」只在未开启松手取词时生效（设置层也会互斥落盘，这里再做一道兜底）。 */
    private fun canStartOnImmediateHold(): Boolean =
        if (releasePickGesture) {
            LongPressReleasePickPolicy.immediateHoldDragEnabled(isImmediateEnabled(), true)
        } else {
            isImmediateEnabled()
        }

    private val arm = Runnable {
        if (!allowed()) {
            cancel("confirmation_not_allowed")
        } else {
            detector.arm(SystemClock.uptimeMillis())
            captureX = latestX
            captureY = latestY
            notifyReady()
            if (canStartOnImmediateHold() && detector.isReady) {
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
            releasePickGesture = isReleasePickEnabled()
            downX = x
            downY = y
            // 拖拽和胶囊共享同一次按下：两者按各自时长独立判定。
            val dragMs = getTimeoutMs().coerceIn(200, 2000).toLong()
            val capsuleMs = com.slideindex.app.link.LinkCapsuleLongPressSettings
                .coerceDurationMs(getCapsuleTimeoutMs())
                .toLong()
            val primaryMs = if (isDragEnabled()) dragMs else capsuleMs
            detector.start(x, y, time, primaryMs)
            checkSource(x, y)
            main.postAtTime(arm, detector.deadline())
            // 胶囊与松手取词共用同一次长按：到点先尝试弹胶囊；未命中时松手再走取词。
            if (isCapsuleEnabled()) {
                val capsuleFire = Runnable {
                    if (releasePickGesture) requestCapsuleMatch() else fireLegacyCapsuleLongPress()
                }
                capsuleFireRunnable = capsuleFire
                // 图片不会被弹成胶囊（取词对图片节点直接返回 null），不需要靠延后来给拖拽让路。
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
            val origin = sourcePackage
            val pickOnRelease = LongPressReleasePickPolicy.shouldPickOnRelease(
                releasePickEnabled = releasePickGesture,
                ready = detector.isReady,
                fired = detector.isFired,
                preparing = preparing,
                shown = shown,
                hasSource = origin != null,
            )
            if (shown) panel()?.updateContentDrag(x, y, release = true)
            if (pickOnRelease && origin != null) dispatchReleasePick(origin)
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
                    if (detector.isFired || (canStartOnImmediateHold() && detector.isReady)) prepareDrag()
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
        if (
            isVibrateEnabled() &&
            LongPressReleasePickPolicy.vibrationAppliesToGesture(
                dragEnabled = isDragEnabled(),
                releasePickEnabled = releasePickGesture,
            )
        ) {
            performHapticFeedback()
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

    /**
     * 开关关闭时沿用旧的长按胶囊链路：只取按压点单节点文字，必要时走抓取兜底，不做多级扫描。
     */
    private fun fireLegacyCapsuleLongPress() {
        val callback = onLongPressText ?: return
        if (!active || !isCapsuleEnabled() || preparing || shown) return
        val origin = sourcePackage ?: return
        val x = downX
        val y = downY
        val request = generation
        capsuleJob?.cancel()
        capsuleJob = scope.launch(Dispatchers.IO) {
            try {
                val saved = earlyText
                val cheap = saved ?: runCatching { capture.textAt(x, y, origin) }.getOrNull()
                val text = cheap ?: if (isDragEnabled()) {
                    null
                } else {
                    runCatching {
                        capture.capture(x, y)
                    }.getOrNull()?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                }
                if (text.isNullOrBlank()) return@launch
                withContext(Dispatchers.Main) {
                    if (generation == request && active && !preparing && !shown && allowed()) {
                        callback(text, origin)
                    }
                }
            } catch (_: Exception) {
                // 抓文字失败就静默放弃：长按本身不该因为匹配失败而报错。
            }
        }
    }

    /**
     * 松手取词与「链接胶囊 → 长按文本触发」共用同一次原地长按：**胶囊优先**。
     *
     * - 胶囊已弹出且是**直接按在匹配文字上**（省事不乱弹词）→ 只留胶囊，不再取词；
     * - 胶囊是从**空白处/邻近文本兜底**匹配出来的 → 胶囊先留着，松手照常走取词面板；
     * - 胶囊匹配中（长按到点时已触发）：等结果，命中留胶囊，未命中再取词；
     * - 胶囊还没开始匹配（松手早于胶囊时长）：立刻补一次匹配，同样命中优先；
     * - 胶囊未启用或已确认未命中：直接走宿主的取词管线。
     */
    private fun dispatchReleasePick(origin: String) {
        val pick = PendingReleasePick(downX, downY, origin)
        if (!isCapsuleEnabled() || onReleasePickCapsuleMatch == null) {
            startReleasePick(pick)
            return
        }
        when (capsuleMatchState) {
            // 胶囊已经弹出：直接按在链接文本上只留胶囊；空白兜底命中的仍照常松手取词。
            CapsuleMatchState.SHOWN ->
                if (capsuleMatchSource == CapsuleMatchSource.DIRECT) Unit else startReleasePick(pick)
            CapsuleMatchState.NONE -> startReleasePick(pick)
            CapsuleMatchState.MATCHING -> {
                // 先出加载态再等胶囊结果：命中的话收起加载态留胶囊，未命中直接接上取词管线。
                onReleasePickLoading?.invoke(pick.x, pick.y)
                pendingReleasePick = pick
            }
            CapsuleMatchState.IDLE -> {
                onReleasePickLoading?.invoke(pick.x, pick.y)
                pendingReleasePick = pick
                capsuleFireRunnable?.let(main::removeCallbacks)
                capsuleFireRunnable = null
                requestCapsuleMatch()
            }
        }
    }

    private fun startReleasePick(pick: PendingReleasePick) {
        onReleasePickLoading?.invoke(pick.x, pick.y)
        onReleasePick?.invoke(pick.x, pick.y, pick.origin)
    }

    /**
     * 抓取手指下的文字并交给链接胶囊规则匹配（不动触摸流、不掐断源应用）。
     *
     * 结果写回 [capsuleMatchState]；若有松手取词在等胶囊优先判定（[pendingReleasePick]），
     * 未命中胶囊就继续交给宿主走取词管线。
     */
    private fun requestCapsuleMatch() {
        val callback = onReleasePickCapsuleMatch ?: return
        // 手势已被打断 / 已经在拖拽（准备或展示）时不再补弹。
        if (!active || !isCapsuleEnabled() || preparing || shown) return
        val origin = sourcePackage ?: return
        // 胶囊时长可以短于拖拽时长：此时 arm 还没跑，captureX/captureY 仍是旧值；用按下坐标。
        val x = downX
        val y = downY
        val saved = earlyText
        val request = ++capsuleMatchRequest
        capsuleMatchState = CapsuleMatchState.MATCHING
        capsuleMatchJob?.cancel()
        capsuleMatchJob = scope.launch {
            val tried = HashSet<String>()
            suspend fun tryOnce(candidate: String?): Boolean {
                val text = candidate?.trim().orEmpty()
                if (text.isEmpty() || !tried.add(text)) return false
                return try {
                    callback(text, origin)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 匹配失败按「无胶囊」处理：长按本身不该因为匹配失败而报错。
                    false
                }
            }

            var matchedDirect = false
            val shown = try {
                // 按「由近到远」依次尝试三档文本，前两档取不到就往后兜：
                // 1) 正下方节点自身文本（原逻辑，命中链接文本最准）；
                // 2) 正下方节点子树的聚合文本（空白处/段落间隙/WebView 留白）；
                // 3) 按压点上下若干行的横向条带（标签、标题旁边的链接）。
                // 只读无障碍节点文本，不抢 captureGate、不触发截图，避免和拖拽抓取打架。
                var matched = tryOnce(
                    saved ?: withContext(Dispatchers.IO) {
                        runCatching { capture.textAt(x, y, origin) }.getOrNull()
                    }
                )
                matchedDirect = matched
                if (!matched) {
                    matched = tryOnce(
                        withContext(Dispatchers.IO) {
                            runCatching { capture.aggregateTextAt(x, y, origin) }.getOrNull()
                        }
                    )
                }
                if (!matched) {
                    matched = tryOnce(
                        withContext(Dispatchers.IO) {
                            runCatching { capture.nearbyTextAt(y) }.getOrNull()
                        }
                    )
                }
                matched
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (capsuleMatchRequest != request) return@launch
            capsuleMatchState = if (shown) CapsuleMatchState.SHOWN else CapsuleMatchState.NONE
            capsuleMatchSource = when {
                !shown -> CapsuleMatchSource.NONE
                matchedDirect -> CapsuleMatchSource.DIRECT
                else -> CapsuleMatchSource.FALLBACK
            }
            capsuleMatchJob = null
            deliverPendingReleasePick()
        }
    }

    /** 胶囊匹配有结果后，把等着的松手取词放行（命中胶囊时只留胶囊）。 */
    private fun deliverPendingReleasePick() {
        if (capsuleMatchState == CapsuleMatchState.MATCHING) return
        val pending = pendingReleasePick ?: return
        pendingReleasePick = null
        if (capsuleMatchState == CapsuleMatchState.SHOWN) {
            if (capsuleMatchSource == CapsuleMatchSource.DIRECT) {
                // 直接按在匹配文字上：胶囊抢先，收起松手时先弹的取词加载态。
                onReleasePickDismiss?.invoke()
                return
            }
            // 空白/邻近兜底命中：胶囊先弹着，取词面板照常继续（加载态已显示）。
            onReleasePick?.invoke(pending.x, pending.y, pending.origin)
            return
        }
        onReleasePick?.invoke(pending.x, pending.y, pending.origin)
    }

    /** 拖拽接管或手势中断时，撤掉胶囊计时并作废在途匹配。 */
    private fun cancelCapsuleMatch() {
        capsuleFireRunnable?.let(main::removeCallbacks)
        capsuleFireRunnable = null
        capsuleMatchRequest++
        capsuleMatchJob?.cancel()
        capsuleMatchJob = null
        capsuleMatchState = CapsuleMatchState.IDLE
        capsuleMatchSource = CapsuleMatchSource.NONE
        if (pendingReleasePick != null) {
            pendingReleasePick = null
            onReleasePickDismiss?.invoke()
        }
    }

    private fun prepareDrag() {
        // 拖拽未启用时不做准备（胶囊只是顺带匹配，不抢占拖拽）。
        if (!isDragEnabled()) return
        // 已经进入拖拽：把没到点的胶囊计时掐掉，避免它半路插进来抢内容抓取。
        if (releasePickGesture) {
            cancelCapsuleMatch()
        } else {
            capsuleFireRunnable?.let(main::removeCallbacks)
            capsuleFireRunnable = null
            capsuleJob?.cancel()
            capsuleJob = null
        }
        if (shown || preparing || !(detector.isFired || (canStartOnImmediateHold() && detector.isReady)) || !allowed()) return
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
            if (!captureGate.tryLock()) {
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
        if (releasePickGesture) {
            // 新链路：松手后还要等胶囊结果来定夺是否取词，保留在途匹配；
            // 其它取消路径（新按下、熄屏、关闭等）才把胶囊匹配一并作废。
            if (reason != "pointer_up") cancelCapsuleMatch()
        } else {
            // 旧链路：保持原来的取消语义。
            capsuleJob?.cancel()
            capsuleJob = null
        }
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
