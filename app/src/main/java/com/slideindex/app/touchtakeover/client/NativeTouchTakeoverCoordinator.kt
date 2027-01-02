package com.slideindex.app.touchtakeover.client

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.Display
import android.view.MotionEvent
import androidx.core.os.BundleCompat
import com.slideindex.app.R
import com.slideindex.app.overlay.FloatBallScreenMetrics
import com.slideindex.app.overlay.KeyboardTriggerImeState
import com.slideindex.app.privilege.root.RootTaskManagerServiceHost
import com.slideindex.app.privilege.root.TaskManagerRpcClient
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.PrivilegeMode
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.shizuku.ITaskManagerService
import com.slideindex.app.shizuku.ShizukuUserServiceHost
import com.slideindex.app.touchtakeover.service.TouchTakeoverNative
import com.slideindex.app.xposed.takeover.TakeoverSessionPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku

data class NativeTouchTakeoverStatus(
    val enabled: Boolean = false,
    val running: Boolean = false,
    val grabbed: Boolean = false,
    val relayReady: Boolean = false,
    /** "shizuku" / "root" / "" */
    val channel: String = "",
    val devicePath: String = "",
    val gateCount: Int = 0,
    val diagnostics: String = "",
    val lastError: String = "",
)

/**
 * 原生触摸接管总协调器（App 主进程，同时支持 Shizuku 与 Root 通道）。
 *
 * 首期覆盖四边触钮：原生层按触钮热区扣住物理触摸并把屏幕坐标经事件流回传，
 * 本协调器校验宿主可用性后直接喂给 [SlideIndexAccessibilityService.handleModuleGestureTouch]；
 * 宿主不可用时立即 `releaseNativeTouchGate` 让原生层原样回放到 uinput，确保永不吞死触摸。
 */
@Singleton
class NativeTouchTakeoverCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val applicationScope: CoroutineScope,
) {
    private val syncMutex = Mutex()
    private val ownership = TouchOwnership()
    private val consumption = TouchConsumptionState(ownership)
    private val configGenCounter = AtomicLong(0L)
    private val ownerToken = Binder()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(NativeTouchTakeoverStatus())
    val status: StateFlow<NativeTouchTakeoverStatus> = _status.asStateFlow()

    @Volatile
    private var started = false

    @Volatile
    private var activeService: ITaskManagerService? = null

    @Volatile
    private var activeChannel: String = ""

    @Volatile
    private var streamThread: Thread? = null

    @Volatile
    private var streamPfd: ParcelFileDescriptor? = null

    @Volatile
    private var streamSocket: Socket? = null

    @Volatile
    private var panelBounds: PanelBounds? = null

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    @Volatile
    private var activeForwardedSessionGen: Long = 0L

    private var reconnectJob: Job? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    @Volatile
    private var retryJob: Job? = null
    @Volatile
    private var retryAttempt: Int = 0

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        requestSync("shizuku-binder")
    }

    private val shizukuPermissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                requestSync("shizuku-permission")
            }
        }

    private val activityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            requestSync("activity-resumed")
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private data class PanelBounds(
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
        val devicePath: String,
    )

    fun start() {
        if (started) return
        started = true

        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        if (dm != null) {
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId == Display.DEFAULT_DISPLAY && activeService != null) {
                        applicationScope.launch(Dispatchers.IO) { pushGateConfiguration() }
                    }
                }
            }
            displayListener = listener
            runCatching { dm.registerDisplayListener(listener, mainHandler) }
        }

        applicationScope.launch(Dispatchers.IO) {
            settingsRepository.settings.collect { settings ->
                latestSettings = settings
                syncState(settings)
            }
        }
        runCatching { Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermissionResultListener) }
        (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(
            activityLifecycleCallbacks,
        )
        applicationScope.launch(Dispatchers.IO) {
            SlideIndexAccessibilityService.dockTakeoverRevision.collect {
                if (activeService != null && panelBounds != null) {
                    pushGateConfiguration()
                }
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            KeyboardTriggerImeState.revision.collect {
                if (activeService != null && panelBounds != null) {
                    pushGateConfiguration()
                }
            }
        }
    }

    private fun requestSync(reason: String) {
        if (!started) return
        applicationScope.launch(Dispatchers.IO) {
            Log.d(TAG, "resync: $reason")
            syncState(latestSettings)
        }
    }

    fun refreshStatus() {
        applicationScope.launch(Dispatchers.IO) {
            val svc = activeService
            if (svc != null) {
                val grabbed = runCatching { svc.isNativeTouchGrabbed() }.getOrDefault(false)
                val diag = runCatching { svc.getNativeTouchDiagnostics() }.getOrDefault("")
                _status.value = _status.value.copy(
                    grabbed = grabbed,
                    diagnostics = diag,
                )
            } else {
                syncState(latestSettings)
            }
        }
    }

    /**
     * 一键释放触摸（应急按钮）：立刻停抓、关流并关闭总开关。
     */
    fun emergencyRelease() {
        applicationScope.launch(Dispatchers.IO) {
            runCatching { activeService?.setNativeTouchGrabEnabled(false) }
            resetPrivilegeRetry()
            stopLocked()
            runCatching { settingsRepository.setNativeTouchTakeoverEnabled(false) }
            _status.value = _status.value.copy(
                enabled = false,
                running = false,
                grabbed = false,
                relayReady = false,
                lastError = "",
            )
        }
    }

    private suspend fun syncState(settings: AppSettings, resetRetryBudget: Boolean = true) {
        syncMutex.withLock {
            if (resetRetryBudget) resetPrivilegeRetry()
            val runNeeded = shouldRun(settings)

            _status.value = _status.value.copy(enabled = settings.nativeTouchTakeoverEnabled)

            if (!runNeeded) {
                resetPrivilegeRetry()
                stopLocked()
                return
            }

            val currentSvc = activeService
            val alive = currentSvc != null && when (activeChannel) {
                "shizuku" -> runCatching { currentSvc.asBinder().pingBinder() }.getOrDefault(false)
                "root" -> runCatching { (currentSvc as? TaskManagerRpcClient)?.apiVersion ?: 0 }.getOrDefault(0) > 0
                else -> false
            }

            if (alive && streamThread?.isAlive == true) {
                resetPrivilegeRetry()
                pushGateConfiguration()
                return
            }

            stopLocked()
            startLocked(settings)
            if (_status.value.running) {
                resetPrivilegeRetry()
            } else {
                schedulePrivilegeRetry(settings)
            }
        }
    }

    private fun startLocked(settings: AppSettings) {
        val (channel, service) = acquirePrivilegedService(settings.privilegeMode)
        if (service == null) {
            _status.value = _status.value.copy(
                running = false,
                grabbed = false,
                relayReady = false,
                channel = "",
                lastError = context.getString(R.string.native_touch_takeover_err_no_privilege),
            )
            return
        }

        val apiVersion = runCatching { service.apiVersion }.getOrDefault(0)
        if (apiVersion < REQUIRED_SERVICE_BUILD) {
            _status.value = _status.value.copy(
                running = false,
                grabbed = false,
                relayReady = false,
                channel = channel,
                lastError = context.getString(
                    R.string.native_touch_takeover_err_service_outdated,
                    apiVersion,
                    REQUIRED_SERVICE_BUILD,
                ),
            )
            return
        }

        if (channel == "shizuku") {
            val bundle = runCatching {
                service.openNativeTouchTakeoverStream(
                    emptyArray(),
                    true,
                    -1,
                    Display.DEFAULT_DISPLAY,
                    ownerToken,
                )
            }.getOrNull()
            val pfd = bundle?.let {
                BundleCompat.getParcelable(it, "stream", ParcelFileDescriptor::class.java)
            }
            val session = bundle?.getLong("session", 0L) ?: 0L
            if (pfd == null || session == 0L) {
                val diag = runCatching { service.getNativeTouchDiagnostics() }.getOrDefault("")
                _status.value = _status.value.copy(
                    running = false,
                    channel = channel,
                    diagnostics = diag,
                    lastError = context.getString(R.string.native_touch_takeover_err_stream_start_failed),
                )
                return
            }
            activeService = service
            activeChannel = channel
            streamPfd = pfd
            ownership.open(session)
            consumption.reset()
            panelBounds = null
            _status.value = _status.value.copy(
                running = true,
                channel = channel,
                lastError = "",
            )
            streamThread = Thread({
                readStreamLoop(
                    service = service,
                    reader = BufferedReader(InputStreamReader(ParcelFileDescriptor.AutoCloseInputStream(pfd))),
                    session = session,
                )
            }, "xgesture-takeover-reader").apply {
                isDaemon = true
                start()
            }
        } else {
            val rpcClient = service as? TaskManagerRpcClient ?: return
            val portAndSession = runCatching {
                rpcClient.openNativeTouchTakeoverSocket(
                    emptyArray(),
                    true,
                    -1,
                    Display.DEFAULT_DISPLAY,
                )
            }.getOrDefault("")
            val parts = portAndSession.split(':')
            val port = parts.getOrNull(0)?.toIntOrNull() ?: -1
            val session = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            if (port <= 0 || session == 0L) {
                val diag = runCatching { service.getNativeTouchDiagnostics() }.getOrDefault("")
                _status.value = _status.value.copy(
                    running = false,
                    channel = channel,
                    diagnostics = diag,
                    lastError = context.getString(R.string.native_touch_takeover_err_root_stream_failed),
                )
                return
            }
            val socket = runCatching {
                Socket().apply {
                    tcpNoDelay = true
                    connect(InetSocketAddress("127.0.0.1", port), 1_500)
                }
            }.getOrNull()
            if (socket == null) {
                runCatching { service.closeNativeTouchTakeoverStream() }
                _status.value = _status.value.copy(
                    running = false,
                    channel = channel,
                    lastError = context.getString(R.string.native_touch_takeover_err_root_socket_failed),
                )
                return
            }
            activeService = service
            activeChannel = channel
            streamSocket = socket
            ownership.open(session)
            consumption.reset()
            panelBounds = null
            _status.value = _status.value.copy(
                running = true,
                channel = channel,
                lastError = "",
            )
            streamThread = Thread({
                readStreamLoop(
                    service = service,
                    reader = BufferedReader(InputStreamReader(socket.getInputStream())),
                    session = session,
                )
            }, "xgesture-takeover-root-reader").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun readStreamLoop(
        service: ITaskManagerService,
        reader: BufferedReader,
        session: Long,
    ) {
        try {
            reader.use { br ->
                while (ownership.session == session) {
                    val line = br.readLine() ?: break
                    handleControlLine(service, session, line)
                }
            }
        } catch (error: Throwable) {
            if (ownership.session == session) {
                Log.w(TAG, "takeover stream read ended: ${error.message}")
            }
        } finally {
            endForwardedSessionIfActive(TakeoverSessionPolicy.REASON_CANCEL)
            if (ownership.session == session) {
                _status.value = _status.value.copy(
                    running = false,
                    grabbed = false,
                    relayReady = false,
                )
                scheduleReconnectIfNeeded()
            }
        }
    }

    private fun handleControlLine(service: ITaskManagerService, session: Long, line: String) {
        when {
            line.startsWith("xg-panel:") -> {
                val parts = line.removePrefix("xg-panel:").split(':', limit = 5)
                if (parts.size >= 5) {
                    val minX = parts[0].toIntOrNull() ?: return
                    val maxX = parts[1].toIntOrNull() ?: return
                    val minY = parts[2].toIntOrNull() ?: return
                    val maxY = parts[3].toIntOrNull() ?: return
                    val devPath = parts[4]
                    panelBounds = PanelBounds(minX, maxX, minY, maxY, devPath)
                    _status.value = _status.value.copy(devicePath = devPath)
                    pushGateConfiguration()
                }
            }

            line.startsWith("xg-owner:") -> {
                val parts = line.removePrefix("xg-owner:").split(':')
                val sess = parts.getOrNull(0)?.toLongOrNull() ?: return
                val gen = parts.getOrNull(1)?.toLongOrNull() ?: return
                ownership.accept(sess, gen)
            }

            line.startsWith("xg-ready:") -> {
                val state = line.removePrefix("xg-ready:").toIntOrNull() ?: return
                val ready = (state == 1)
                _status.value = _status.value.copy(relayReady = ready)
                if (ready) {
                    pushGateConfiguration()
                }
            }

            line.startsWith("xg-relay:") -> {
                val grabbed = line.removePrefix("xg-relay:").toIntOrNull() == 1
                _status.value = _status.value.copy(grabbed = grabbed)
                if (grabbed) {
                    pushGateConfiguration()
                }
            }

            line.startsWith("xg-check:") -> {
                val seq = line.removePrefix("xg-check:").toLongOrNull() ?: return
                val owner = ownership.latest
                if (ownership.current(owner)) {
                    runCatching { service.ackNativeTouchConsumer(owner.session, owner.generation, seq) }
                }
            }

            line.startsWith("xg-down:") -> {
                handleTouchEventLine(service, session, MotionEvent.ACTION_DOWN, line.removePrefix("xg-down:"))
            }

            line.startsWith("xg-move:") -> {
                handleTouchEventLine(service, session, MotionEvent.ACTION_MOVE, line.removePrefix("xg-move:"))
            }

            line.startsWith("xg-up:") -> {
                handleTouchEventLine(service, session, MotionEvent.ACTION_UP, line.removePrefix("xg-up:"))
            }

            line.startsWith("xg-cancel:") -> {
                endForwardedSessionIfActive(TakeoverSessionPolicy.REASON_CANCEL)
            }

            line == "xg-drop" -> {
                endForwardedSessionIfActive(TakeoverSessionPolicy.REASON_CANCEL)
            }
        }
    }

    private fun handleTouchEventLine(
        service: ITaskManagerService,
        session: Long,
        action: Int,
        payload: String,
    ) {
        val parts = payload.split(':')
        if (parts.size < 7) return
        val sess = parts[0].toLongOrNull() ?: return
        val gen = parts[1].toLongOrNull() ?: return
        val sideId = parts[2].toIntOrNull() ?: return
        val x = parts[3].toFloatOrNull() ?: return
        val y = parts[4].toFloatOrNull() ?: return
        val eventTime = parts[5].toLongOrNull() ?: return
        val downTime = parts[6].toLongOrNull() ?: return
        if (sess != session) return

        val owner = ownership.accept(sess, gen)
        if (!ownership.current(owner)) return

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                endForwardedSessionIfActive(TakeoverSessionPolicy.REASON_STALE_STREAM)
                val canAccept = SlideIndexAccessibilityService.canHandleForwardedTargetAt(sideId, x, y)
                if (!canAccept) {
                    // 宿主未就绪或该目标不可用：立刻释放门控，让原生层把事件回放到 uinput
                    runCatching { service.releaseNativeTouchGate(sess, gen, 1) }
                    return
                }
                val rev = consumption.begin(owner)
                if (rev < 0L) return
                val committed = runCatching {
                    service.commitNativeTouchGate(sess, gen, TouchTakeoverNative.GATE_FLAG_DIRECT_CAPTURE)
                }.getOrDefault(false)
                if (!committed) {
                    consumption.complete(owner, rev, false)
                    return
                }
                consumption.complete(owner, rev, true)
                val accepted = SlideIndexAccessibilityService.handleModuleGestureTouch(
                    sessionId = gen,
                    sideId = sideId,
                    action = MotionEvent.ACTION_DOWN,
                    x = x,
                    y = y,
                    eventTime = eventTime,
                    downTime = downTime,
                    metaState = 0,
                )
                if (accepted) {
                    activeForwardedSessionGen = gen
                } else {
                    runCatching { service.releaseNativeTouchGate(sess, gen, 1) }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (activeForwardedSessionGen != gen) return
                SlideIndexAccessibilityService.handleModuleGestureTouch(
                    sessionId = gen,
                    sideId = sideId,
                    action = MotionEvent.ACTION_MOVE,
                    x = x,
                    y = y,
                    eventTime = eventTime,
                    downTime = downTime,
                    metaState = 0,
                )
            }

            MotionEvent.ACTION_UP -> {
                if (activeForwardedSessionGen != gen) return
                SlideIndexAccessibilityService.handleModuleGestureTouch(
                    sessionId = gen,
                    sideId = sideId,
                    action = MotionEvent.ACTION_UP,
                    x = x,
                    y = y,
                    eventTime = eventTime,
                    downTime = downTime,
                    metaState = 0,
                )
                activeForwardedSessionGen = 0L
                SlideIndexAccessibilityService.handleModuleGestureSessionEnd(
                    gen,
                    TakeoverSessionPolicy.REASON_UP,
                )
                consumption.endContact(owner)
            }
        }
    }

    private fun endForwardedSessionIfActive(reason: Int) {
        val gen = activeForwardedSessionGen
        if (gen != 0L) {
            activeForwardedSessionGen = 0L
            SlideIndexAccessibilityService.handleModuleGestureSessionEnd(gen, reason)
        }
    }

    private fun pushGateConfiguration() {
        val service = activeService ?: return
        val session = ownership.session
        val bounds = panelBounds ?: return
        if (session == 0L) return

        val (screenW, screenH) = FloatBallScreenMetrics.sizePx(context)
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val rotation = runCatching { dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation }.getOrNull() ?: 0

        val payload = TouchTakeoverRectBuilder.buildTriggerHandleGates(
            context = context,
            settings = latestSettings,
            panelMinX = bounds.minX,
            panelMaxX = bounds.maxX,
            panelMinY = bounds.minY,
            panelMaxY = bounds.maxY,
            screenW = screenW,
            screenH = screenH,
            rotation = rotation,
            dockHitBox = SlideIndexAccessibilityService.currentDockTakeoverHitBox(),
        ) ?: return

        val gen = configGenCounter.incrementAndGet()
        val ok = runCatching {
            service.configureNativeTouchGate(
                session,
                gen,
                payload.gates,
                payload.panelMinX,
                payload.panelMinY,
                payload.panelRangeX,
                payload.panelRangeY,
                payload.screenW,
                payload.screenH,
                payload.rotation,
                payload.edgeX,
                payload.edgeY,
            )
        }.getOrDefault(false)

        if (ok) {
            val diag = runCatching { service.getNativeTouchDiagnostics() }.getOrDefault("")
            _status.value = _status.value.copy(
                gateCount = payload.gateCount,
                diagnostics = diag,
            )
        }
    }

    private fun stopLocked() {
        reconnectJob?.cancel()
        reconnectJob = null
        endForwardedSessionIfActive(TakeoverSessionPolicy.REASON_RESET)
        ownership.close()
        consumption.reset()
        panelBounds = null
        val svc = activeService
        activeService = null
        activeChannel = ""
        runCatching { svc?.closeNativeTouchTakeoverStream() }
        runCatching { streamPfd?.close() }
        streamPfd = null
        runCatching { streamSocket?.close() }
        streamSocket = null
        streamThread?.interrupt()
        streamThread = null
        _status.value = _status.value.copy(
            running = false,
            grabbed = false,
            relayReady = false,
            channel = "",
            gateCount = 0,
        )
    }

    private fun scheduleReconnectIfNeeded() {
        reconnectJob?.cancel()
        reconnectJob = applicationScope.launch(Dispatchers.IO) {
            delay(1_500L)
            if (latestSettings.nativeTouchTakeoverEnabled && latestSettings.serviceEnabled) {
                syncState(latestSettings)
            }
        }
    }

    private fun shouldRun(settings: AppSettings): Boolean =
        settings.serviceEnabled &&
            settings.nativeTouchTakeoverEnabled &&
            (
                settings.nativeTouchTakeoverTop ||
                    settings.nativeTouchTakeoverSides ||
                    settings.nativeTouchTakeoverBottom
                )

    private fun resetPrivilegeRetry() {
        retryAttempt = 0
        retryJob?.cancel()
        retryJob = null
    }

    private fun schedulePrivilegeRetry(settings: AppSettings) {
        if (!shouldRun(settings) || retryJob?.isActive == true) return
        val attempt = retryAttempt
        if (attempt >= PRIVILEGE_RETRY_DELAYS_MS.size) return
        retryAttempt = attempt + 1
        val delayMs = PRIVILEGE_RETRY_DELAYS_MS[attempt]
        retryJob = applicationScope.launch(Dispatchers.IO) {
            delay(delayMs)
            retryJob = null
            if (shouldRun(latestSettings)) {
                syncState(latestSettings, resetRetryBudget = false)
            }
        }
    }

    private fun acquirePrivilegedService(mode: PrivilegeMode): Pair<String, ITaskManagerService?> {
        fun tryShizuku(): ITaskManagerService? {
            if (!ShizukuUserServiceHost.hasShizukuPermission(context)) return null
            return runCatching { ShizukuUserServiceHost.ensure(context) }.getOrNull()
        }

        fun tryRoot(): ITaskManagerService? {
            var root = runCatching { RootTaskManagerServiceHost.ensure(context) }.getOrNull()
            val api = root?.let { runCatching { it.apiVersion }.getOrDefault(0) } ?: 0
            if (root == null || api < REQUIRED_SERVICE_BUILD) {
                runCatching { RootTaskManagerServiceHost.restart(context) }
                root = runCatching { RootTaskManagerServiceHost.ensure(context) }.getOrNull()
            }
            return root
        }

        return when (mode) {
            PrivilegeMode.ROOT -> "root" to tryRoot()
            PrivilegeMode.SHIZUKU -> "shizuku" to tryShizuku()
        }
    }

    private companion object {
        const val TAG = "NativeTouchTakeover"
        const val REQUIRED_SERVICE_BUILD = 85
        val PRIVILEGE_RETRY_DELAYS_MS = longArrayOf(1_500L, 3_000L, 6_000L, 12_000L, 24_000L)
    }
}
