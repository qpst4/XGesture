package com.slideindex.app.touchtakeover.service

import android.content.Context
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.Closeable
import java.io.FileInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

data class RelayState(val prefix: String, val grabbed: Boolean)

/**
 * 运行在特权用户服务进程（Shizuku shell 或 Root 守护进程）内的原生触摸接管控制器。
 *
 * 同时支持两条通道：
 * - Shizuku：返回可靠管道 [ParcelFileDescriptor]（`openStream`），绑定调用方 [IBinder.DeathRecipient]；
 * - Root：临时绑定 `127.0.0.1` loopback 端口（`openStreamSocket`），把同一份原生文本流泵到 socket，
 *   App 断开时 socket EOF 立刻结束会话并释放 EVIOCGRAB。
 */
internal class TouchTakeoverController(
    private val contextProvider: () -> Context?,
) : Closeable {
    private val lock = Any()
    private val cancellationInjector = RelayCancellationInjector()

    @Volatile
    private var activeSession: Long = 0L

    @Volatile
    private var screenMonitor: RelayScreenMonitor? = null

    @Volatile
    private var readinessMonitor: RelayReadinessMonitor? = null

    @Volatile
    private var nativeThread: Thread? = null

    @Volatile
    private var writePfd: ParcelFileDescriptor? = null

    @Volatile
    private var ownerBinder: IBinder? = null

    @Volatile
    private var deathRecipient: IBinder.DeathRecipient? = null

    @Volatile
    private var rpcServerSocket: ServerSocket? = null

    @Volatile
    private var rpcClientSocket: Socket? = null

    @Volatile
    private var lastRelayStatus: String = "idle"

    @Volatile
    private var lastScreenStatus: String = "idle"

    @Volatile
    private var lastError: String = ""

    fun openStream(
        devicePaths: Array<String>?,
        relayRequired: Boolean,
        sourceDeviceId: Int,
        detectedDisplayId: Int,
        owner: IBinder?,
    ): Bundle? {
        if (!TouchTakeoverNative.ensureLoaded(contextProvider())) {
            lastError = TouchTakeoverNative.lastLoadError() ?: "native-load-failed"
            return null
        }
        closeStream()

        val pipe = runCatching { ParcelFileDescriptor.createReliablePipe() }.getOrElse {
            lastError = "createReliablePipe failed: ${it.message}"
            return null
        }
        val readEnd = pipe[0]
        val writeEnd = pipe[1]

        val session = startNativeSession(
            writeEnd = writeEnd,
            devicePaths = devicePaths ?: emptyArray(),
            relayRequired = relayRequired,
            sourceDeviceId = sourceDeviceId,
            detectedDisplayId = detectedDisplayId,
            owner = owner,
        )
        if (session == 0L) {
            runCatching { readEnd.close() }
            runCatching { writeEnd.close() }
            return null
        }

        return Bundle().apply {
            putParcelable("stream", readEnd)
            putLong("session", session)
        }
    }

    /**
     * Root 模式专用：返回 `port:session` 字符串；App 连上 `127.0.0.1:port` 后直接接收同一份文本流。
     */
    fun openStreamSocket(
        devicePaths: Array<String>?,
        relayRequired: Boolean,
        sourceDeviceId: Int,
        detectedDisplayId: Int,
    ): String {
        if (!TouchTakeoverNative.ensureLoaded(contextProvider())) {
            lastError = TouchTakeoverNative.lastLoadError() ?: "native-load-failed"
            return ""
        }
        closeStream()

        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrElse {
            lastError = "createPipe failed: ${it.message}"
            return ""
        }
        val readEnd = pipe[0]
        val writeEnd = pipe[1]

        val server = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            }
        }.getOrElse {
            runCatching { readEnd.close() }
            runCatching { writeEnd.close() }
            lastError = "ServerSocket bind failed: ${it.message}"
            return ""
        }

        val session = startNativeSession(
            writeEnd = writeEnd,
            devicePaths = devicePaths ?: emptyArray(),
            relayRequired = relayRequired,
            sourceDeviceId = sourceDeviceId,
            detectedDisplayId = detectedDisplayId,
            owner = null,
        )
        if (session == 0L) {
            runCatching { server.close() }
            runCatching { readEnd.close() }
            runCatching { writeEnd.close() }
            return ""
        }

        synchronized(lock) {
            rpcServerSocket = server
        }

        Thread({
            pumpPipeToSocket(session, server, readEnd)
        }, "xgesture-takeover-rpc-pump").apply {
            isDaemon = true
            start()
        }

        return "${server.localPort}:$session"
    }

    private fun pumpPipeToSocket(session: Long, server: ServerSocket, readEnd: ParcelFileDescriptor) {
        var client: Socket? = null
        try {
            server.soTimeout = 5_000
            client = server.accept()
            synchronized(lock) {
                if (activeSession != session) {
                    runCatching { client.close() }
                    return
                }
                rpcClientSocket = client
            }
            client.tcpNoDelay = true
            // 监听客户端断连（EOF）立刻关闭会话释放 EVIOCGRAB
            val eofWatcher = Thread({
                runCatching {
                    val input = client.getInputStream()
                    while (input.read() >= 0) {
                        // client sends no data; wait for EOF
                    }
                }
                if (activeSession == session) {
                    Log.i(TAG, "Root takeover client disconnected, closing session $session")
                    closeStream()
                }
            }, "xgesture-takeover-rpc-eof").apply {
                isDaemon = true
                start()
            }

            val output = client.getOutputStream()
            FileInputStream(readEnd.fileDescriptor).use { input ->
                val buf = ByteArray(4096)
                while (activeSession == session) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) {
                        output.write(buf, 0, n)
                        output.flush()
                    }
                }
            }
            eofWatcher.interrupt()
        } catch (error: Throwable) {
            if (activeSession == session) {
                Log.w(TAG, "Root takeover pump stopped: ${error.message}")
            }
        } finally {
            runCatching { readEnd.close() }
            runCatching { client?.close() }
            runCatching { server.close() }
            if (activeSession == session) {
                closeStream()
            }
        }
    }

    private fun startNativeSession(
        writeEnd: ParcelFileDescriptor,
        devicePaths: Array<String>,
        relayRequired: Boolean,
        sourceDeviceId: Int,
        detectedDisplayId: Int,
        owner: IBinder?,
    ): Long {
        val session = TouchTakeoverNative.nativeBeginSession()
        if (session == 0L) {
            lastError = "native-session-busy"
            return 0L
        }
        synchronized(lock) {
            activeSession = session
            writePfd = writeEnd
            lastError = ""
            if (owner != null) {
                val recipient = IBinder.DeathRecipient {
                    Log.w(TAG, "Takeover owner binder died, releasing grab immediately")
                    closeStream()
                }
                val linked = runCatching { owner.linkToDeath(recipient, 0) }.isSuccess
                if (linked) {
                    ownerBinder = owner
                    deathRecipient = recipient
                }
            }
            if (relayRequired) {
                screenMonitor = RelayScreenMonitor { allowed, grabbed, reason ->
                    lastScreenStatus = "allowed=$allowed grabbed=$grabbed ($reason)"
                }
                readinessMonitor = RelayReadinessMonitor(
                    context = contextProvider(),
                    session = session,
                    sourceDeviceId = sourceDeviceId,
                    detectedDisplayId = detectedDisplayId,
                ) { registered, detail ->
                    lastRelayStatus = "registered=$registered ($detail)"
                }
            }
            nativeThread = Thread({
                try {
                    val rc = TouchTakeoverNative.nativeRun(
                        devicePaths = devicePaths,
                        outFd = writeEnd.fd,
                        relayRequired = relayRequired,
                        session = session,
                    )
                    if (rc != 0) {
                        lastError = "nativeRun exit=$rc"
                        Log.w(TAG, "nativeRun exited with rc=$rc")
                    }
                } catch (error: Throwable) {
                    lastError = "nativeRun exception: ${error.message}"
                    Log.e(TAG, lastError, error)
                } finally {
                    cleanupAfterRun(session)
                }
            }, "xgesture-takeover-native").apply {
                isDaemon = true
                start()
            }
        }
        return session
    }

    private fun cleanupAfterRun(session: Long) {
        synchronized(lock) {
            if (activeSession != session) return
            activeSession = 0L
            runCatching { screenMonitor?.close() }
            screenMonitor = null
            runCatching { readinessMonitor?.close() }
            readinessMonitor = null
            runCatching { TouchTakeoverNative.nativeStop() }
            runCatching { writePfd?.close() }
            writePfd = null
            val binder = ownerBinder
            val recipient = deathRecipient
            if (binder != null && recipient != null) {
                runCatching { binder.unlinkToDeath(recipient, 0) }
            }
            ownerBinder = null
            deathRecipient = null
            runCatching { rpcClientSocket?.close() }
            rpcClientSocket = null
            runCatching { rpcServerSocket?.close() }
            rpcServerSocket = null
            nativeThread = null
        }
    }

    fun closeStream() {
        val threadToJoin: Thread?
        synchronized(lock) {
            activeSession = 0L
            runCatching { screenMonitor?.close() }
            screenMonitor = null
            runCatching { readinessMonitor?.close() }
            readinessMonitor = null
            if (TouchTakeoverNative.ensureLoaded()) {
                runCatching { TouchTakeoverNative.nativeStop() }
            }
            runCatching { writePfd?.close() }
            writePfd = null
            val binder = ownerBinder
            val recipient = deathRecipient
            if (binder != null && recipient != null) {
                runCatching { binder.unlinkToDeath(recipient, 0) }
            }
            ownerBinder = null
            deathRecipient = null
            runCatching { rpcClientSocket?.close() }
            rpcClientSocket = null
            runCatching { rpcServerSocket?.close() }
            rpcServerSocket = null
            threadToJoin = nativeThread
            nativeThread = null
        }
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            runCatching { threadToJoin.join(500L) }
        }
    }

    fun configureTouchGate(
        session: Long,
        configGen: Long,
        gates: IntArray?,
        panelMinX: Int,
        panelMinY: Int,
        panelRangeX: Int,
        panelRangeY: Int,
        screenW: Int,
        screenH: Int,
        rotation: Int,
        edgeX: Int,
        edgeY: Int,
    ): Boolean {
        if (!TouchTakeoverNative.ensureLoaded() || gates == null) return false
        if (gates.size % 6 != 0 || gates.size > 3072) return false
        return TouchTakeoverNative.nativeConfigureTouchGate(
            session, configGen, gates,
            panelMinX, panelMinY, panelRangeX, panelRangeY,
            screenW, screenH, rotation, edgeX, edgeY,
        )
    }

    fun commitTouchGate(session: Long, ownerGen: Long, flag: Int): Boolean =
        TouchTakeoverNative.ensureLoaded() &&
            TouchTakeoverNative.nativeCommitTouchGate(session, ownerGen, flag)

    fun releaseTouchGate(session: Long, ownerGen: Long, expectedPointers: Int): Boolean =
        TouchTakeoverNative.ensureLoaded() &&
            TouchTakeoverNative.nativeReleaseTouchGate(session, ownerGen, expectedPointers)

    fun getTouchGateStatus(session: Long, ownerGen: Long): Int =
        if (TouchTakeoverNative.ensureLoaded()) {
            TouchTakeoverNative.nativeGetTouchGateStatus(session, ownerGen)
        } else {
            -1
        }

    fun setForwarding(session: Long, ownerGen: Long, forward: Boolean): Boolean =
        TouchTakeoverNative.ensureLoaded() &&
            TouchTakeoverNative.nativeSetForwarding(session, ownerGen, forward)

    fun ackConsumer(session: Long, ownerGen: Long, checkpoint: Long) {
        if (TouchTakeoverNative.ensureLoaded()) {
            TouchTakeoverNative.nativeAckConsumer(session, ownerGen, checkpoint)
        }
    }

    fun failConsumer(session: Long, ownerGen: Long) {
        if (TouchTakeoverNative.ensureLoaded()) {
            TouchTakeoverNative.nativeFailConsumer(session, ownerGen)
        }
    }

    fun consumeAndSynchronizeCancellation(
        session: Long,
        ownerGen: Long,
        displayId: Int,
        pointerIds: IntArray?,
    ): Int {
        if (!TouchTakeoverNative.ensureLoaded()) return 0
        val prep = TouchTakeoverNative.nativePrepareInputCancellation(session, ownerGen)
        if (prep == 0 || prep == 2) return prep
        if (!TouchTakeoverNative.nativeOwnerCurrent(session, ownerGen)) return 0
        val injected = cancellationInjector.synchronize(session, displayId, pointerIds ?: intArrayOf(0))
        if (injected) {
            return if (TouchTakeoverNative.nativeOwnerCurrent(session, ownerGen)) 2 else 0
        }
        return if (TouchTakeoverNative.nativeCancelForwardedTouch(session, ownerGen)) 1 else 0
    }

    fun cancelForwardedTouch(session: Long, ownerGen: Long): Boolean =
        TouchTakeoverNative.ensureLoaded() &&
            TouchTakeoverNative.nativeCancelForwardedTouch(session, ownerGen)

    fun setGrabEnabled(enabled: Boolean) {
        screenMonitor?.setGrabEnabled(enabled)
        if (enabled) {
            readinessMonitor?.refresh()
        }
    }

    fun currentRelay(): RelayState? {
        val session = activeSession
        if (session == 0L) return null
        val grabbed = TouchTakeoverNative.nativeIsGrabbed()
        if (activeSession != session) return null
        return RelayState(RelayRegistration.prefix(session), grabbed)
    }

    fun isGrabbed(): Boolean =
        TouchTakeoverNative.ensureLoaded() && TouchTakeoverNative.nativeIsGrabbed()

    fun getDiagnostics(): String {
        val nativeDiag = if (TouchTakeoverNative.ensureLoaded()) {
            TouchTakeoverNative.nativeGetDiagnostics()
        } else {
            "native_load_err=${TouchTakeoverNative.lastLoadError()}"
        }
        return "$nativeDiag | relay=$lastRelayStatus | screen=$lastScreenStatus | err=$lastError"
    }

    override fun close() {
        closeStream()
    }

    private companion object {
        const val TAG = "TouchTakeoverCtrl"
    }
}
