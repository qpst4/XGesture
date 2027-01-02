package com.slideindex.app.privilege.root



import android.os.Bundle

import android.os.Parcel

import android.util.Base64

import com.slideindex.app.shizuku.ITaskManagerService
import com.slideindex.app.shizuku.TaskManagerUserService

import java.io.DataInputStream

import java.io.DataOutputStream

import java.io.IOException

import java.net.InetSocketAddress

import java.net.Socket



internal object TaskManagerDaemonRpc {

    private const val HOST = "127.0.0.1"

    private const val CONNECT_TIMEOUT_MS = 800



    const val T_VOID = 0

    const val T_BOOL = 1

    const val T_INT = 2

    const val T_STR = 3

    const val T_STR_ARR = 4

    const val T_BYTES = 5

    const val OP_STREAM_MULTI_TOUCH_EVENTS = 108
    const val OP_STREAM_PHYSICAL_KEY_EVENTS = 116
    const val OP_OPEN_TOUCH_STREAM_SOCKET = 120
    const val OP_CLOSE_TOUCH_STREAM_RPC = 121
    const val OP_INTERRUPT_TOUCH_FOR_DRAG_RPC = 122

    const val OP_OPEN_NATIVE_TAKEOVER_SOCKET = 130
    const val OP_CLOSE_NATIVE_TAKEOVER = 131
    const val OP_CONFIGURE_NATIVE_TOUCH_GATE = 132
    const val OP_COMMIT_NATIVE_TOUCH_GATE = 133
    const val OP_RELEASE_NATIVE_TOUCH_GATE = 134
    const val OP_GET_NATIVE_TOUCH_GATE_STATUS = 135
    const val OP_SET_NATIVE_TOUCH_FORWARDING = 136
    const val OP_ACK_NATIVE_TOUCH_CONSUMER = 137
    const val OP_FAIL_NATIVE_TOUCH_CONSUMER = 138
    const val OP_CONSUME_SYNC_NATIVE_CANCEL = 139
    const val OP_CANCEL_FORWARDED_NATIVE_TOUCH = 140
    const val OP_SET_NATIVE_TOUCH_GRAB_ENABLED = 141
    const val OP_IS_NATIVE_TOUCH_GRABBED = 142
    const val OP_GET_NATIVE_TOUCH_DIAGNOSTICS = 143
    const val OP_QUERY_ACTIVE_AUDIO_PACKAGES = 150
    const val OP_APPLY_PER_APP_VOLUME = 151
    const val OP_REPLACE_PER_APP_VOLUME_ENTRIES = 152
    const val OP_CLEAR_PER_APP_VOLUMES = 153

    private const val STREAM_READ_TIMEOUT_MS = 90_000



    fun execute(port: Int, op: Int, args: List<String?>): RpcValue {

        Socket().use { socket ->

            socket.tcpNoDelay = true

            socket.connect(InetSocketAddress(HOST, port), CONNECT_TIMEOUT_MS)

            val output = DataOutputStream(socket.getOutputStream())

            val input = DataInputStream(socket.getInputStream())

            writeRequest(output, op, args)

            return readValue(input)

        }

    }

    /**
     * 单条 TCP 长连接事件流：建立一次连接后持续阻塞读事件，无事件时 0 轮询、0 TIME_WAIT。
     * 服务端发送空串作为保活心跳，发送 null（length = -1）表示流正常结束。
     */
    fun streamEvents(
        port: Int,
        op: Int,
        onSocketOpen: (Socket) -> Unit,
        onEvent: (String) -> Unit,
    ) {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.soTimeout = STREAM_READ_TIMEOUT_MS
            socket.connect(InetSocketAddress(HOST, port), CONNECT_TIMEOUT_MS)
            onSocketOpen(socket)
            val output = DataOutputStream(socket.getOutputStream())
            val input = DataInputStream(socket.getInputStream())
            writeRequest(output, op, emptyList())
            while (true) {
                val event = readStreamFrame(input) ?: break
                if (event.isNotEmpty()) {
                    onEvent(event)
                }
            }
        }
    }

    fun writeStreamFrame(output: DataOutputStream, value: String?) {
        writeUtf8(output, value)
        output.flush()
    }

    fun readStreamFrame(input: DataInputStream): String? = readUtf8(input)



    fun handleRequest(service: ITaskManagerService, op: Int, args: List<String?>): RpcValue {

        return when (op) {

            16777114 -> {

                runCatching { service.destroy() }

                RpcValue.Void

            }

            1 -> RpcValue.Bool(service.removeTaskById(args.string(0)))

            2 -> RpcValue.Str(service.getFrontTaskId())

            3 -> RpcValue.StrArr(service.getTaskIdsForPackage(args.string(0)))

            4 -> RpcValue.StrArr(service.getRecentTaskPackages())

            5 -> RpcValue.Bool(

                service.moveTaskToFreeWindow(

                    args.string(0),

                    args.int(1),

                    args.int(2),

                    args.int(3),

                    args.int(4),

                    args.int(5),

                ),

            )

            6 -> RpcValue.I32(service.getApiVersion())

            7 -> RpcValue.Str(service.getFrontTaskPackage())

            8 -> RpcValue.Bool(service.forceStopPackage(args.string(0)))

            9 -> RpcValue.StrArr(service.getPublishedShortcuts(args.string(0)))

            10 -> RpcValue.Bool(service.startPublishedShortcut(args.string(0), args.string(1)))

            11 -> RpcValue.StrArr(service.getRecentTasks())

            12 -> RpcValue.Bool(service.switchToTask(args.string(0), args.string(1), args.string(2)))

            13 -> RpcValue.Bool(service.showVoiceAssistant())

            14 -> RpcValue.Bool(service.runShellCommand(args.toStringArray()))

            15 -> RpcValue.Str(service.runShellCommandOutput(args.toStringArray()))

            16 -> RpcValue.Str(

                service.runShellCommandLine(

                    args.string(0),

                    args.boolean(1),

                    args.boolean(2),

                ),

            )

            17 -> RpcValue.Bool(service.probeRootAvailable())

            18 -> RpcValue.StrArr(service.getAllPublishedShortcuts())

            19 -> RpcValue.Bytes(service.getShortcutIconBytes(args.string(0), args.string(1), args.int(2)))

            100 -> RpcValue.Bool(service.startMultiTouchPolling(args.boolean(0)))

            101 -> {
                service.stopMultiTouchPolling()
                RpcValue.Void
            }

            102 -> RpcValue.StrArr(service.pollMultiTouchEvents())

            103 -> {
                service.setMultiTouchDisplay(args.int(0), args.int(1), args.int(2))
                RpcValue.Void
            }

            104 -> {
                service.setMultiTouchConfig(args.string(0), args.string(1))
                RpcValue.Void
            }

            105 -> RpcValue.Str(service.getMultiTouchDiagnostics())

            106 -> RpcValue.StrArr(service.getTouchDevices())

            107 -> {
                service.setMultiTouchTrigger(args.int(0), args.int(1), args.int(2))
                RpcValue.Void
            }

            110 -> RpcValue.Bool(service.startPhysicalKeyPolling())

            111 -> {
                service.stopPhysicalKeyPolling()
                RpcValue.Void
            }

            112 -> RpcValue.StrArr(service.pollPhysicalKeyEvents())

            113 -> RpcValue.Bool(service.isPhysicalKeyObservationRunning())

            114 -> RpcValue.Str(service.getPhysicalKeyDiagnostics())

            115 -> {
                val mapped = args.string(0).split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
                val doublePress = args.string(1).split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
                if (args.size > 2) {
                    val singlePress = args.string(2).split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
                    service.updatePhysicalKeyCustomTargets(mapped, doublePress, singlePress)
                } else {
                    service.updatePhysicalKeyTargets(mapped, doublePress)
                }
                RpcValue.Void
            }

            // 全局长按强行拖拽的 Root RPC 通道：RPC 传不了 ParcelFileDescriptor / Binder 回调，
            // 触摸流走单独 loopback 端口；打断只带 token + deadline（guard 由 app 侧先检查）。
            OP_OPEN_TOUCH_STREAM_SOCKET -> {
                val host = service as? TaskManagerUserService
                RpcValue.I32(host?.openTouchStreamSocket(args.string(0)) ?: -1)
            }

            OP_CLOSE_TOUCH_STREAM_RPC -> {
                (service as? TaskManagerUserService)?.closeTouchStreamSocket(args.string(0))
                RpcValue.Void
            }

            OP_INTERRUPT_TOUCH_FOR_DRAG_RPC -> {
                val host = service as? TaskManagerUserService
                RpcValue.Bool(
                    host?.interruptTouchForDragRpc(
                        args.string(0),
                        args.string(1),
                        args.float(2),
                        args.float(3),
                        args.int(4),
                        args.long(5),
                    ) ?: false,
                )
            }

            30 -> RpcValue.I32(service.getTetheringState())

            31 -> RpcValue.Bool(service.setTetheringEnabled(args.boolean(0)))

            45 -> {
                val encoded = args.string(2)
                if (encoded.isNullOrEmpty()) {
                    RpcValue.Bool(service.startActivityInUser(args.string(0), args.int(1), null))
                } else {
                    val options = decodeLaunchOptions(encoded)
                    if (options == null) {
                        RpcValue.Bool(false)
                    } else {
                        RpcValue.Bool(service.startActivityInUser(args.string(0), args.int(1), options))
                    }
                }
            }

            OP_OPEN_NATIVE_TAKEOVER_SOCKET -> {
                val host = service as? TaskManagerUserService
                val paths = args.string(0).split('|').filter { it.isNotBlank() }.toTypedArray()
                RpcValue.Str(
                    host?.openNativeTouchTakeoverSocket(
                        paths,
                        args.boolean(1),
                        args.int(2),
                        args.int(3),
                    ) ?: "",
                )
            }

            OP_CLOSE_NATIVE_TAKEOVER -> {
                service.closeNativeTouchTakeoverStream()
                RpcValue.Void
            }

            OP_CONFIGURE_NATIVE_TOUCH_GATE -> {
                val gatesStr = args.string(2)
                val gates = if (gatesStr.isBlank()) {
                    IntArray(0)
                } else {
                    gatesStr.split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
                }
                RpcValue.Bool(
                    service.configureNativeTouchGate(
                        args.long(0),
                        args.long(1),
                        gates,
                        args.int(3),
                        args.int(4),
                        args.int(5),
                        args.int(6),
                        args.int(7),
                        args.int(8),
                        args.int(9),
                        args.int(10),
                        args.int(11),
                    ),
                )
            }

            OP_COMMIT_NATIVE_TOUCH_GATE -> RpcValue.Bool(
                service.commitNativeTouchGate(args.long(0), args.long(1), args.int(2)),
            )

            OP_RELEASE_NATIVE_TOUCH_GATE -> RpcValue.Bool(
                service.releaseNativeTouchGate(args.long(0), args.long(1), args.int(2)),
            )

            OP_GET_NATIVE_TOUCH_GATE_STATUS -> RpcValue.I32(
                service.getNativeTouchGateStatus(args.long(0), args.long(1)),
            )

            OP_SET_NATIVE_TOUCH_FORWARDING -> RpcValue.Bool(
                service.setNativeTouchForwarding(args.long(0), args.long(1), args.boolean(2)),
            )

            OP_ACK_NATIVE_TOUCH_CONSUMER -> {
                service.ackNativeTouchConsumer(args.long(0), args.long(1), args.long(2))
                RpcValue.Void
            }

            OP_FAIL_NATIVE_TOUCH_CONSUMER -> {
                service.failNativeTouchConsumer(args.long(0), args.long(1))
                RpcValue.Void
            }

            OP_CONSUME_SYNC_NATIVE_CANCEL -> {
                val idsStr = args.string(3)
                val ids = if (idsStr.isBlank()) {
                    intArrayOf(0)
                } else {
                    idsStr.split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
                }
                RpcValue.I32(
                    service.consumeAndSynchronizeNativeCancellation(
                        args.long(0),
                        args.long(1),
                        args.int(2),
                        ids,
                    ),
                )
            }

            OP_CANCEL_FORWARDED_NATIVE_TOUCH -> RpcValue.Bool(
                service.cancelForwardedNativeTouch(args.long(0), args.long(1)),
            )

            OP_SET_NATIVE_TOUCH_GRAB_ENABLED -> {
                service.setNativeTouchGrabEnabled(args.boolean(0))
                RpcValue.Void
            }

            OP_IS_NATIVE_TOUCH_GRABBED -> RpcValue.Bool(service.isNativeTouchGrabbed())

            OP_GET_NATIVE_TOUCH_DIAGNOSTICS -> RpcValue.Str(service.getNativeTouchDiagnostics())

            OP_QUERY_ACTIVE_AUDIO_PACKAGES -> RpcValue.StrArr(service.queryActiveAudioPackages())

            OP_APPLY_PER_APP_VOLUME -> RpcValue.Bool(
                service.applyPerAppVolume(args.string(0), args.float(1)),
            )

            OP_REPLACE_PER_APP_VOLUME_ENTRIES -> {
                val raw = args.string(0)
                val entries = if (raw.isEmpty()) {
                    emptyArray()
                } else {
                    raw.split('\n').toTypedArray()
                }
                service.replacePerAppVolumeEntries(entries)
                RpcValue.Void
            }

            OP_CLEAR_PER_APP_VOLUMES -> {
                service.clearPerAppVolumes()
                RpcValue.Void
            }

            else -> throw IOException("unknown op=$op")

        }

    }

    /** app 侧用 Parcel 序列化 ActivityOptions；这里还原成 Bundle。失败返回 null。 */

    private fun decodeLaunchOptions(encoded: String): Bundle? = runCatching {

        val bytes = Base64.decode(encoded, Base64.NO_WRAP)

        val parcel = Parcel.obtain()

        try {

            parcel.unmarshall(bytes, 0, bytes.size)

            parcel.setDataPosition(0)

            parcel.readBundle()

        } finally {

            parcel.recycle()

        }

    }.getOrNull()



    fun writeRequest(output: DataOutputStream, op: Int, args: List<String?>) {

        output.writeInt(op)

        output.writeInt(args.size)

        for (arg in args) {

            if (arg == null) {

                output.writeInt(-1)

            } else {

                val bytes = arg.toByteArray(Charsets.UTF_8)

                output.writeInt(bytes.size)

                output.write(bytes)

            }

        }

        output.flush()

    }



    fun readRequest(input: DataInputStream): Pair<Int, List<String?>> {

        val op = input.readInt()

        val count = input.readInt()

        if (count < 0 || count > 64) throw IOException("bad arg count=$count")

        val args = ArrayList<String?>(count)

        repeat(count) {

            val len = input.readInt()

            if (len < 0) {

                args.add(null)

            } else {

                val bytes = ByteArray(len)

                input.readFully(bytes)

                args.add(bytes.toString(Charsets.UTF_8))

            }

        }

        return op to args

    }



    fun writeValue(output: DataOutputStream, value: RpcValue) {

        when (value) {

            RpcValue.Void -> output.writeInt(T_VOID)

            is RpcValue.Bool -> {

                output.writeInt(T_BOOL)

                output.writeInt(if (value.value) 1 else 0)

            }

            is RpcValue.I32 -> {

                output.writeInt(T_INT)

                output.writeInt(value.value)

            }

            is RpcValue.Str -> {

                output.writeInt(T_STR)

                writeUtf8(output, value.value)

            }

            is RpcValue.StrArr -> {

                output.writeInt(T_STR_ARR)

                output.writeInt(value.value.size)

                for (item in value.value) {

                    writeUtf8(output, item)

                }

            }

            is RpcValue.Bytes -> {

                output.writeInt(T_BYTES)

                val bytes = value.value

                if (bytes == null) {

                    output.writeInt(-1)

                } else {

                    output.writeInt(bytes.size)

                    output.write(bytes)

                }

            }

        }

        output.flush()

    }



    fun readValue(input: DataInputStream): RpcValue {

        return when (input.readInt()) {

            T_VOID -> RpcValue.Void

            T_BOOL -> RpcValue.Bool(input.readInt() != 0)

            T_INT -> RpcValue.I32(input.readInt())

            T_STR -> RpcValue.Str(readUtf8(input))

            T_STR_ARR -> {

                val count = input.readInt()

                if (count < 0) throw IOException("bad array count=$count")

                val items = Array(count) { readUtf8(input) ?: "" }

                RpcValue.StrArr(items)

            }

            T_BYTES -> {

                val len = input.readInt()

                if (len < 0) RpcValue.Bytes(null)

                else {

                    val bytes = ByteArray(len)

                    input.readFully(bytes)

                    RpcValue.Bytes(bytes)

                }

            }

            else -> throw IOException("bad reply type")

        }

    }



    private fun writeUtf8(output: DataOutputStream, value: String?) {

        if (value == null) {

            output.writeInt(-1)

            return

        }

        val bytes = value.toByteArray(Charsets.UTF_8)

        output.writeInt(bytes.size)

        output.write(bytes)

    }



    private fun readUtf8(input: DataInputStream): String? {

        val len = input.readInt()

        if (len < 0) return null

        val bytes = ByteArray(len)

        input.readFully(bytes)

        return bytes.toString(Charsets.UTF_8)

    }



    private fun List<String?>.string(index: Int): String = this.getOrNull(index) ?: ""



    private fun List<String?>.int(index: Int): Int = this.getOrNull(index)?.toIntOrNull() ?: 0



    private fun List<String?>.boolean(index: Int): Boolean =

        this.getOrNull(index)?.equals("true", ignoreCase = true) == true

    private fun List<String?>.float(index: Int): Float =
        this.getOrNull(index)?.toFloatOrNull() ?: 0f

    private fun List<String?>.long(index: Int): Long =
        this.getOrNull(index)?.toLongOrNull() ?: 0L



    private fun List<String?>.toStringArray(): Array<String> =

        map { it ?: "" }.toTypedArray()

}



internal sealed class RpcValue {

    data object Void : RpcValue()

    data class Bool(val value: Boolean) : RpcValue()

    data class I32(val value: Int) : RpcValue()

    data class Str(val value: String?) : RpcValue()

    data class StrArr(val value: Array<String>) : RpcValue()

    data class Bytes(val value: ByteArray?) : RpcValue()

}
