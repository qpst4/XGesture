package com.slideindex.app.privilege.root



import android.system.ErrnoException

import android.system.Os

import android.util.Log

import com.slideindex.app.shizuku.ITaskManagerService
import com.slideindex.app.shizuku.TaskManagerUserService

import java.io.DataInputStream

import java.io.DataOutputStream

import java.io.File

import java.net.InetSocketAddress

import java.net.ServerSocket

import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger



internal object TaskManagerRpcServer {

    private const val TAG = "RootTaskRpc"
    private const val STREAM_HEARTBEAT_MS = 45_000L
    private val workerSeq = AtomicInteger(0)
    private val workers = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "RootTaskRpcWorker-${workerSeq.incrementAndGet()}").apply {
            isDaemon = true
        }
    }



    fun start(portFilePath: String, service: ITaskManagerService): ServerSocket? {

        return runCatching {

            File(portFilePath).delete()

            val server = ServerSocket()

            server.reuseAddress = true

            server.bind(InetSocketAddress("127.0.0.1", 0))

            val port = server.localPort

            File(portFilePath).writeText(port.toString())

            chmodWorldReadable(portFilePath)

            Thread(

                {

                    Log.i(TAG, "listening on 127.0.0.1:$port file=$portFilePath")

                    while (true) {

                        val client = server.accept()

                        workers.execute {
                            runCatching { handleClient(client, service) }
                                .onFailure { error -> Log.w(TAG, "rpc client: ${error.message}") }
                        }

                    }

                },

                "RootTaskRpc",

            ).apply {

                isDaemon = true

                start()

            }

            server

        }.onFailure { error ->

            Log.e(TAG, "rpc server start failed", error)

        }.getOrNull()

    }



    private fun handleClient(socket: Socket, service: ITaskManagerService) {

        socket.use { client ->

            client.tcpNoDelay = true

            val input = DataInputStream(client.getInputStream())

            val output = DataOutputStream(client.getOutputStream())

            val (op, args) = TaskManagerDaemonRpc.readRequest(input)

            when (op) {
                TaskManagerDaemonRpc.OP_STREAM_MULTI_TOUCH_EVENTS -> {
                    streamMultiTouchEvents(output, service)
                    return
                }

                TaskManagerDaemonRpc.OP_STREAM_PHYSICAL_KEY_EVENTS -> {
                    streamPhysicalKeyEvents(output, service)
                    return
                }
            }

            val result = runCatching { TaskManagerDaemonRpc.handleRequest(service, op, args) }

                .getOrElse { RpcValue.Str(it.message ?: "rpc error") }

            TaskManagerDaemonRpc.writeValue(output, result)

        }

    }

    private fun streamMultiTouchEvents(output: DataOutputStream, service: ITaskManagerService) {
        val userService = service as? TaskManagerUserService
        if (userService == null) {
            TaskManagerDaemonRpc.writeStreamFrame(output, null)
            return
        }
        val gen = userService.acquireMultiTouchStreamGen()
        while (userService.isMultiTouchStreamCurrent(gen)) {
            val event = try {
                userService.takeMultiTouchEvent(STREAM_HEARTBEAT_MS)
            } catch (_: InterruptedException) {
                break
            }
            if (!userService.isMultiTouchStreamCurrent(gen)) break
            if (event == TaskManagerUserService.STREAM_WAKE_SENTINEL) continue
            // null = 超时保活心跳（发空串），非空 = 立即推送事件
            TaskManagerDaemonRpc.writeStreamFrame(output, event ?: "")
        }
        runCatching { TaskManagerDaemonRpc.writeStreamFrame(output, null) }
    }

    private fun streamPhysicalKeyEvents(output: DataOutputStream, service: ITaskManagerService) {
        val userService = service as? TaskManagerUserService
        if (userService == null) {
            TaskManagerDaemonRpc.writeStreamFrame(output, null)
            return
        }
        val gen = userService.acquirePhysicalKeyStreamGen()
        while (userService.isPhysicalKeyStreamCurrent(gen)) {
            val event = try {
                userService.takePhysicalKeyEvent(STREAM_HEARTBEAT_MS)
            } catch (_: InterruptedException) {
                break
            }
            if (!userService.isPhysicalKeyStreamCurrent(gen)) break
            if (event == TaskManagerUserService.STREAM_WAKE_SENTINEL) continue
            TaskManagerDaemonRpc.writeStreamFrame(output, event ?: "")
        }
        runCatching { TaskManagerDaemonRpc.writeStreamFrame(output, null) }
    }



    private fun chmodWorldReadable(path: String) {

        runCatching {

            Os.chmod(path, 438) // 0666

        }.onFailure { error ->

            if (error is ErrnoException) {

                Log.w(TAG, "chmod($path) errno=${error.errno}")

            }

        }

    }

}


