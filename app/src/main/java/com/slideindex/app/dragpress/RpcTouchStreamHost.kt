package com.slideindex.app.dragpress

import android.os.SystemClock
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Root RPC 回退通道的触摸流宿主（运行在 root 守护进程内）。
 *
 * RPC 只能传基本类型，既传不了 ParcelFileDescriptor，也传不了 ITouchInterruptionGuard。
 * 因此这个宿主为每条流临时绑一个 127.0.0.1 端口，app 连接并发送 token 握手后，
 * 直接把与 Shizuku 通道相同的 getevent 文本流写入 socket。客户端断开时通过 socket EOF
 * 结束 getevent；租约心跳仍由 [ProcessStreamRelay] 负责，避免心跳丢失后留下孤儿进程。
 */
internal class RpcTouchStreamHost : Closeable {
    private class Session(
        val token: String,
        val server: ServerSocket,
    ) {
        @Volatile var socket: Socket? = null
        @Volatile var relay: ProcessStreamRelay? = null
        @Volatile var closed = false
    }

    private val lock = Any()
    private var session: Session? = null
    private val cancelledTokens = LinkedHashSet<String>()
    private val interrupter = ShizukuTouchInterrupter()

    /**
     * 建好监听端口并立刻返回，让调用方（RPC 线程）能把 port 回给 app；accept 在独立线程等 app 连接。
     * 同一时间只允许一条触摸流。
     */
    fun open(token: String): Int {
        require(token.matches(TOKEN_REGEX)) { "Invalid token format: $token" }
        synchronized(lock) {
            check(token !in cancelledTokens) { "Token has been cancelled: $token" }
        }

        val old = synchronized(lock) {
            val current = session
            session = null
            current
        }
        old?.let(::closeSession)

        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        val created = Session(token, server)
        synchronized(lock) {
            if (token in cancelledTokens) {
                runCatching { server.close() }
                error("Token has been cancelled: $token")
            }
            session = created
        }
        Thread({ acceptLoop(created) }, "rpc-touch-accept").apply {
            isDaemon = true
            start()
        }
        return server.localPort
    }

    private fun acceptLoop(s: Session) {
        try {
            s.server.soTimeout = ACCEPT_TIMEOUT_MS
            val client = s.server.accept()
            synchronized(lock) {
                if (s.closed || session !== s) {
                    runCatching { client.close() }
                    return
                }
                s.socket = client
            }
            client.tcpNoDelay = true
            client.soTimeout = HANDSHAKE_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val hello = reader.readLine() ?: return
            if (hello != "$TOUCH_STREAM_HELLO_PREFIX${s.token}") return
            client.soTimeout = 0

            val device = TouchDeviceDiscovery.discover()
            // 不能用 BufferedOutputStream：ProcessStreamRelay 只在流结束时 flush，
            // 8192 字节缓冲会把 DOWN/MOVE 攒成一批延迟送到 app，长按判定会误走 moved_before_hold。
            // 直接写 Socket 输出流，让 getevent 的每帧即时过 loopback。
            val output = client.getOutputStream()
            output.write(
                "SLIDE_TOUCH ${device.minX} ${device.maxX} ${device.minY} ${device.maxY}\n"
                    .toByteArray(Charsets.UTF_8),
            )
            output.flush()
            val relay = ProcessStreamRelay(
                command = TouchStreamProcess.arguments(device.path),
                output = output,
                durationMs = null,
                byteLimit = null,
                stdinLease = true,
                leaseHeartbeatMs = TouchStreamProcess.HEARTBEAT_MS,
                receiverClosed = { s.closed || s.socket?.isClosed == true },
            )
            synchronized(lock) {
                if (s.closed || session !== s) {
                    runCatching { relay.close() }
                    return
                }
                s.relay = relay
            }
            // 对端只握手、不再发数据；阻塞读到 EOF 用来在 App 死亡/关连接时立即清流。
            while (true) {
                if (reader.read() < 0) break
            }
        } catch (_: Throwable) {
            // accept 超时、握手失败、对端断开或设备枚举失败：只结束本条流，由 app 侧重连。
        } finally {
            closeSession(s)
        }
    }

    /** 关闭指定 token；若期间已有新流（不同 token）挂上，不得误关新流。 */
    fun close(token: String) {
        val target: Session?
        synchronized(lock) {
            cancelledTokens.add(token)
            while (cancelledTokens.size > 16) cancelledTokens.remove(cancelledTokens.first())
            target = session?.takeIf { it.token == token }?.also { session = null }
        }
        target?.let(::closeSession)
    }

    /**
     * RPC 没有 Binder 回调可做 [ITouchInterruptionGuard] 检查：只保留 token、进程存活与
     * 500ms deadline 的校验。调用方在发起 RPC 前先检查本地 guard，临界窗口只剩本地回环 RPC。
     */
    fun interrupt(
        token: String,
        sourcePackage: String,
        x: Float,
        y: Float,
        displayId: Int,
        deadlineUptimeMs: Long,
    ): Boolean {
        val target = synchronized(lock) {
            session?.takeIf { it.token == token && !it.closed }
        } ?: return false
        fun current(): Boolean = !target.closed &&
            target.relay?.isProcessAlive() == true &&
            deadlineUptimeMs - SystemClock.uptimeMillis() in 1L..500L
        if (!current()) return false
        return interrupter.interrupt(sourcePackage, x, y, displayId, ::current)
    }

    override fun close() {
        val target = synchronized(lock) {
            session.also { session = null }
        }
        target?.let(::closeSession)
    }

    private fun closeSession(s: Session) {
        var relay: ProcessStreamRelay? = null
        var socket: Socket? = null
        synchronized(lock) {
            if (s.closed) return
            s.closed = true
            if (session === s) session = null
            relay = s.relay
            s.relay = null
            socket = s.socket
            s.socket = null
        }
        runCatching { relay?.close() }
        runCatching { socket?.close() }
        runCatching { s.server.close() }
    }

    private companion object {
        val TOKEN_REGEX = Regex("[a-f0-9-]{36}")
        const val ACCEPT_TIMEOUT_MS = 5_000
        const val HANDSHAKE_TIMEOUT_MS = 3_000
    }
}
