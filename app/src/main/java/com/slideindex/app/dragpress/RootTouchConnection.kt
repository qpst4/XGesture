package com.slideindex.app.dragpress

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.slideindex.app.privilege.root.RootTaskManagerServiceHost
import com.slideindex.app.privilege.root.TaskManagerRpcClient
import com.slideindex.app.shizuku.ITaskManagerService
import com.slideindex.app.shizuku.ITouchInterruptionGuard
import com.slideindex.app.shizuku.ShizukuUserServiceHost
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Root 模式下的特权触摸连接。
 *
 * 优先复用 Root 守护进程的 Binder 通道（与 Shizuku 走同一套 AIDL）；
 * ROM 不允许 App 查 ServiceManager 时 `RootTaskManagerServiceHost` 会退回本机 RPC，
 * 此时 ParcelFileDescriptor 与 Binder 回调都传不过来，改走带 token 握手的 loopback 事件端口，
 * 打断则由 [TaskManagerRpcClient] 在 RPC 前检查本地 guard 后发起无 binder 回调的 root 注入。
 */
internal class RootTouchConnection(
    private val context: Context,
) : PrivilegedTouchConnection {
    private val token = UUID.randomUUID().toString()
    private val owner = Binder()
    private val death = IBinder.DeathRecipient { close() }

    private var closed = false
    private var binderLinked = false
    private var remote: ITaskManagerService? = null
    private var descriptor: ParcelFileDescriptor? = null
    private var socket: Socket? = null

    override suspend fun open(): InputStream = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val service = RootTaskManagerServiceHost.ensure(
            context,
            minApi = ShizukuUserServiceHost.SERVICE_BUILD,
        ) ?: error("Root privileged service unavailable")
        currentCoroutineContext().ensureActive()
        synchronized(this@RootTouchConnection) {
            check(!closed) { "Root touch input cancelled" }
            remote = service
        }

        if (service is TaskManagerRpcClient) {
            val port = service.openTouchStreamSocket(token)
            check(port > 0) { "Failed to open root touch stream port" }
            val client = Socket()
            client.tcpNoDelay = true
            client.connect(InetSocketAddress("127.0.0.1", port), ROOT_STREAM_CONNECT_TIMEOUT_MS)
            client.getOutputStream().write("$TOUCH_STREAM_HELLO_PREFIX$token\n".toByteArray(Charsets.UTF_8))
            client.getOutputStream().flush()
            synchronized(this@RootTouchConnection) {
                if (closed) {
                    runCatching { client.close() }
                    error("Root touch input cancelled")
                }
                socket = client
            }
            client.getInputStream()
        } else {
            synchronized(this@RootTouchConnection) {
                check(!closed) { "Root touch input cancelled" }
                service.asBinder().linkToDeath(death, 0)
                binderLinked = true
            }
            val pipe = service.openTouchStream(token, owner)
                ?: error("Failed to open touch stream from root")
            synchronized(this@RootTouchConnection) {
                if (closed) {
                    runCatching { pipe.close() }
                    error("Root touch input cancelled")
                }
                descriptor = pipe
            }
            ParcelFileDescriptor.AutoCloseInputStream(pipe)
        }
    }

    override suspend fun interrupt(
        sourcePackage: String,
        x: Float,
        y: Float,
        displayId: Int,
        deadlineUptimeMs: Long,
        guard: ITouchInterruptionGuard,
    ): Boolean = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val service = synchronized(this@RootTouchConnection) {
            if (closed) null else remote
        } ?: return@withContext false
        service.interruptTouchForDrag(token, sourcePackage, x, y, displayId, deadlineUptimeMs, guard)
    }

    override fun close() {
        val service: ITaskManagerService?
        val linked: Boolean
        synchronized(this@RootTouchConnection) {
            if (closed) return
            closed = true
            runCatching { descriptor?.close() }
            descriptor = null
            runCatching { socket?.close() }
            socket = null
            service = remote
            remote = null
            linked = binderLinked
            binderLinked = false
        }
        if (linked) {
            runCatching { service?.asBinder()?.unlinkToDeath(death, 0) }
        }
        runCatching { service?.closeTouchStream(token) }
    }

    private companion object {
        const val ROOT_STREAM_CONNECT_TIMEOUT_MS = 3_000
    }
}
