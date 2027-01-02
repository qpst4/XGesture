package com.slideindex.app.privilege.root



import android.os.Bundle
import android.os.Parcel
import android.util.Base64
import com.slideindex.app.shizuku.IOnMultiTouchGesture
import com.slideindex.app.shizuku.IOnPhysicalKeyGesture
import com.slideindex.app.shizuku.ITaskManagerService
import java.net.Socket



internal class TaskManagerRpcClient(

    private val port: Int,

) : ITaskManagerService.Stub() {



    override fun destroy() {

        runCatching { TaskManagerDaemonRpc.execute(port, 16777114, emptyList()) }

    }



    override fun removeTaskById(taskId: String?): Boolean =

        rpcBool(1, listOf(taskId))



    override fun getFrontTaskId(): String? =

        rpcString(2, emptyList())



    override fun getTaskIdsForPackage(packageName: String?): Array<String> =

        rpcStringArray(3, listOf(packageName))



    override fun getRecentTaskPackages(): Array<String> =

        rpcStringArray(4, emptyList())



    override fun moveTaskToFreeWindow(

        taskId: String?,

        windowingMode: Int,

        left: Int,

        top: Int,

        right: Int,

        bottom: Int,

    ): Boolean = rpcBool(

        5,

        listOf(

            taskId,

            windowingMode.toString(),

            left.toString(),

            top.toString(),

            right.toString(),

            bottom.toString(),

        ),

    )



    override fun getApiVersion(): Int =

        // daemon 掉线时会抛 ConnectException；这个方法被当作“存活探测”用，
        // 未捕获会直接崩主进程（2026-12-06 20:09 的崩溃即此）。返回 0 让上层丢弃客户端。
        runCatching { (TaskManagerDaemonRpc.execute(port, 6, emptyList()) as RpcValue.I32).value }
            .getOrDefault(0)

    /**
     * root 守护进程的 ActivityOptions 通道：Bundle 用 Parcel 序列化成字节，再 Base64 成字符串
     * 走 RPC（协议参数只有字符串）；守护进程解包后同样调 ILauncherApps。
     */
    override fun startActivityInUser(component: String?, userId: Int, options: Bundle?): Boolean {
        val encoded = encodeLaunchOptions(options) ?: return false
        return rpcBool(45, listOf(component, userId.toString(), encoded))
    }

    private fun encodeLaunchOptions(options: Bundle?): String? {
        if (options == null) return ""
        return runCatching {
            val parcel = Parcel.obtain()
            try {
                parcel.writeBundle(options)
                Base64.encodeToString(parcel.marshall(), Base64.NO_WRAP)
            } finally {
                parcel.recycle()
            }
        }.getOrNull()
    }



    override fun getFrontTaskPackage(): String? =

        rpcString(7, emptyList())



    override fun forceStopPackage(packageName: String?): Boolean =

        rpcBool(8, listOf(packageName))



    override fun getPublishedShortcuts(packageName: String?): Array<String> =

        rpcStringArray(9, listOf(packageName))



    override fun startPublishedShortcut(packageName: String?, shortcutId: String?): Boolean =

        rpcBool(10, listOf(packageName, shortcutId))



    override fun getRecentTasks(): Array<String> =

        rpcStringArray(11, emptyList())



    override fun switchToTask(taskId: String?, identifier: String?, topComponent: String?): Boolean =

        rpcBool(12, listOf(taskId, identifier, topComponent))



    override fun showVoiceAssistant(): Boolean =

        rpcBool(13, emptyList())



    override fun runShellCommand(cmd: Array<out String>?): Boolean =

        rpcBool(14, cmd?.map { it } ?: emptyList())



    override fun runShellCommandOutput(cmd: Array<out String>?): String? =

        rpcString(15, cmd?.map { it } ?: emptyList())



    override fun runShellCommandLine(command: String?, useRoot: Boolean, forceAdb: Boolean): String? =

        rpcString(16, listOf(command, useRoot.toString(), forceAdb.toString()))



    override fun probeRootAvailable(): Boolean =

        rpcBool(17, emptyList())

    /** 热点状态：旧守护进程没有 30 号命令，返回 -1 让上层降级。 */
    override fun getTetheringState(): Int =
        (runCatching { TaskManagerDaemonRpc.execute(port, 30, emptyList()) }.getOrNull()
            as? RpcValue.I32)?.value ?: -1

    override fun setTetheringEnabled(enable: Boolean): Boolean =
        (runCatching { TaskManagerDaemonRpc.execute(port, 31, listOf(enable.toString())) }
            .getOrNull() as? RpcValue.Bool)?.value ?: false



    override fun getAllPublishedShortcuts(): Array<String> =

        rpcStringArray(18, emptyList())



    override fun getShortcutIconBytes(packageName: String?, shortcutId: String?, userId: Int): ByteArray? =

        runCatching {
            (TaskManagerDaemonRpc.execute(port, 19, listOf(packageName, shortcutId, userId.toString())) as RpcValue.Bytes).value
        }.getOrNull()



    private fun rpcBool(op: Int, args: List<String?>): Boolean =

        runCatching { (TaskManagerDaemonRpc.execute(port, op, args) as RpcValue.Bool).value }
            .getOrDefault(false)



    private fun rpcString(op: Int, args: List<String?>): String? =

        runCatching { (TaskManagerDaemonRpc.execute(port, op, args) as RpcValue.Str).value }
            .getOrNull()



    private fun rpcStringArray(op: Int, args: List<String?>): Array<String> =

        runCatching { (TaskManagerDaemonRpc.execute(port, op, args) as RpcValue.StrArr).value }
            .getOrDefault(emptyArray())

    // 多指手势观察只由 Shizuku 用户服务实现；root 模式走下面的轮询接口。
    override fun startMultiTouchObservation(
        callback: IOnMultiTouchGesture,
        pathPriority: Boolean,
    ): Boolean = false

    override fun stopMultiTouchObservation() = Unit

    override fun isMultiTouchObservationRunning(): Boolean = false

    /** root 模式：服务端入队观察事件，app 轮询取走。 */
    override fun startMultiTouchPolling(pathPriority: Boolean): Boolean =
        rpcBool(100, listOf(if (pathPriority) "1" else "0"))

    override fun pollMultiTouchEvents(): Array<String> =
        rpcStringArray(102, emptyList())

    fun streamMultiTouchEvents(
        onSocketOpen: (Socket) -> Unit,
        onEvent: (String) -> Unit,
    ) {
        TaskManagerDaemonRpc.streamEvents(
            port = port,
            op = TaskManagerDaemonRpc.OP_STREAM_MULTI_TOUCH_EVENTS,
            onSocketOpen = onSocketOpen,
            onEvent = onEvent,
        )
    }

    override fun stopMultiTouchPolling() {
        runCatching { TaskManagerDaemonRpc.execute(port, 101, emptyList()) }
    }

    /** 横屏方向补偿：把显示状态推给守护进程里的观察器（旧守护进程没有 103，调用会失败，app 侧回退）。 */
    override fun setMultiTouchDisplay(rotation: Int, screenWidthPx: Int, screenHeightPx: Int) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                103,
                listOf(rotation.toString(), screenWidthPx.toString(), screenHeightPx.toString()),
            )
        }
    }

    /** 手动协议/设备覆盖（旧守护进程没有 104，调用会失败，保持 auto）。 */
    override fun setMultiTouchConfig(protocol: String?, devicePath: String?) {
        runCatching { TaskManagerDaemonRpc.execute(port, 104, listOf(protocol, devicePath)) }
    }

    /** 触摸诊断信息（旧守护进程没有 105，返回空串）。 */
    override fun getMultiTouchDiagnostics(): String =
        runCatching {
            (TaskManagerDaemonRpc.execute(port, 105, emptyList()) as RpcValue.Str).value ?: ""
        }.getOrDefault("")

    /** 触摸设备候选（旧守护进程没有 106，返回空数组）。 */
    override fun getTouchDevices(): Array<String> =
        runCatching {
            (TaskManagerDaemonRpc.execute(port, 106, emptyList()) as RpcValue.StrArr).value
        }.getOrDefault(emptyArray())

    /** 全局触发条件（旧守护进程没有 107，调用失败，行为退化为「任何地方 + 不判键盘」）。 */
    override fun setMultiTouchTrigger(area: Int, keyboardBehavior: Int, borderPx: Int) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                107,
                listOf(area.toString(), keyboardBehavior.toString(), borderPx.toString()),
            )
        }
    }

    override fun startPhysicalKeyObservation(callback: IOnPhysicalKeyGesture?): Boolean = false

    override fun stopPhysicalKeyObservation() = Unit

    override fun isPhysicalKeyObservationRunning(): Boolean =
        rpcBool(113, emptyList())

    override fun startPhysicalKeyPolling(): Boolean =
        rpcBool(110, emptyList())

    override fun pollPhysicalKeyEvents(): Array<String> =
        rpcStringArray(112, emptyList())

    fun streamPhysicalKeyEvents(
        onSocketOpen: (Socket) -> Unit,
        onEvent: (String) -> Unit,
    ) {
        TaskManagerDaemonRpc.streamEvents(
            port = port,
            op = TaskManagerDaemonRpc.OP_STREAM_PHYSICAL_KEY_EVENTS,
            onSocketOpen = onSocketOpen,
            onEvent = onEvent,
        )
    }

    override fun stopPhysicalKeyPolling() {
        runCatching { TaskManagerDaemonRpc.execute(port, 111, emptyList()) }
    }

    override fun getPhysicalKeyDiagnostics(): String =
        runCatching {
            (TaskManagerDaemonRpc.execute(port, 114, emptyList()) as? RpcValue.Str)?.value ?: ""
        }.getOrDefault("")

    override fun updatePhysicalKeyTargets(mappedKeyCodes: IntArray?, doublePressKeyCodes: IntArray?) {
        updatePhysicalKeyCustomTargets(mappedKeyCodes, doublePressKeyCodes, intArrayOf())
    }

    override fun updatePhysicalKeyCustomTargets(
        mappedKeyCodes: IntArray?,
        doublePressKeyCodes: IntArray?,
        singlePressKeyCodes: IntArray?,
    ) {
        val mappedStr = mappedKeyCodes?.joinToString(",") ?: ""
        val doublePressStr = doublePressKeyCodes?.joinToString(",") ?: ""
        val singlePressStr = singlePressKeyCodes?.joinToString(",") ?: ""
        runCatching { TaskManagerDaemonRpc.execute(port, 115, listOf(mappedStr, doublePressStr, singlePressStr)) }
    }

    override fun openTouchStream(token: String?, owner: android.os.IBinder?): android.os.ParcelFileDescriptor? = null

    /**
     * Root RPC 只能传基本类型：守护进程为这条 token 临时开一个 loopback 端口，
     * app 拿到端口后连接并发送 `SLIDE_TOUCH_CLIENT <token>` 握手，随后直接读 `SLIDE_TOUCH` 字节流。
     */
    fun openTouchStreamSocket(token: String): Int =
        runCatching {
            (TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_OPEN_TOUCH_STREAM_SOCKET,
                listOf(token),
            ) as RpcValue.I32).value
        }.getOrDefault(-1)

    override fun closeTouchStream(token: String?) {
        if (token.isNullOrBlank()) return
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_CLOSE_TOUCH_STREAM_RPC,
                listOf(token),
            )
        }
    }

    override fun interruptTouchForDrag(
        token: String?,
        sourcePackage: String?,
        x: Float,
        y: Float,
        displayId: Int,
        deadlineUptimeMs: Long,
        guard: com.slideindex.app.shizuku.ITouchInterruptionGuard?
    ): Boolean {
        if (token.isNullOrBlank() || sourcePackage.isNullOrBlank() || guard == null) return false
        // Binder 回调过不了 TCP：先在 app 侧复查 guard；root 守护进程还会校验 token/deadline。
        if (!runCatching { guard.isCurrent }.getOrDefault(false)) return false
        return rpcBool(
            TaskManagerDaemonRpc.OP_INTERRUPT_TOUCH_FOR_DRAG_RPC,
            listOf(
                token,
                sourcePackage,
                x.toString(),
                y.toString(),
                displayId.toString(),
                deadlineUptimeMs.toString(),
            ),
        )
    }

    override fun openNativeTouchTakeoverStream(
        devicePaths: Array<String>?,
        relayRequired: Boolean,
        sourceDeviceId: Int,
        detectedDisplayId: Int,
        owner: android.os.IBinder?,
    ): Bundle? = null

    fun openNativeTouchTakeoverSocket(
        devicePaths: Array<String>,
        relayRequired: Boolean,
        sourceDeviceId: Int,
        detectedDisplayId: Int,
    ): String = rpcString(
        TaskManagerDaemonRpc.OP_OPEN_NATIVE_TAKEOVER_SOCKET,
        listOf(
            devicePaths.joinToString("|"),
            relayRequired.toString(),
            sourceDeviceId.toString(),
            detectedDisplayId.toString(),
        ),
    ).orEmpty()

    override fun closeNativeTouchTakeoverStream() {
        runCatching {
            TaskManagerDaemonRpc.execute(port, TaskManagerDaemonRpc.OP_CLOSE_NATIVE_TAKEOVER, emptyList())
        }
    }

    override fun configureNativeTouchGate(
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
    ): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_CONFIGURE_NATIVE_TOUCH_GATE,
        listOf(
            session.toString(),
            configGen.toString(),
            gates?.joinToString(",") ?: "",
            panelMinX.toString(),
            panelMinY.toString(),
            panelRangeX.toString(),
            panelRangeY.toString(),
            screenW.toString(),
            screenH.toString(),
            rotation.toString(),
            edgeX.toString(),
            edgeY.toString(),
        ),
    )

    override fun commitNativeTouchGate(session: Long, ownerGen: Long, flag: Int): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_COMMIT_NATIVE_TOUCH_GATE,
        listOf(session.toString(), ownerGen.toString(), flag.toString()),
    )

    override fun releaseNativeTouchGate(session: Long, ownerGen: Long, expectedPointers: Int): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_RELEASE_NATIVE_TOUCH_GATE,
        listOf(session.toString(), ownerGen.toString(), expectedPointers.toString()),
    )

    override fun getNativeTouchGateStatus(session: Long, ownerGen: Long): Int = runCatching {
        (TaskManagerDaemonRpc.execute(
            port,
            TaskManagerDaemonRpc.OP_GET_NATIVE_TOUCH_GATE_STATUS,
            listOf(session.toString(), ownerGen.toString()),
        ) as RpcValue.I32).value
    }.getOrDefault(-1)

    override fun setNativeTouchForwarding(session: Long, ownerGen: Long, forward: Boolean): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_SET_NATIVE_TOUCH_FORWARDING,
        listOf(session.toString(), ownerGen.toString(), forward.toString()),
    )

    override fun ackNativeTouchConsumer(session: Long, ownerGen: Long, checkpoint: Long) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_ACK_NATIVE_TOUCH_CONSUMER,
                listOf(session.toString(), ownerGen.toString(), checkpoint.toString()),
            )
        }
    }

    override fun failNativeTouchConsumer(session: Long, ownerGen: Long) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_FAIL_NATIVE_TOUCH_CONSUMER,
                listOf(session.toString(), ownerGen.toString()),
            )
        }
    }

    override fun consumeAndSynchronizeNativeCancellation(
        session: Long,
        ownerGen: Long,
        displayId: Int,
        pointerIds: IntArray?,
    ): Int = runCatching {
        (TaskManagerDaemonRpc.execute(
            port,
            TaskManagerDaemonRpc.OP_CONSUME_SYNC_NATIVE_CANCEL,
            listOf(
                session.toString(),
                ownerGen.toString(),
                displayId.toString(),
                pointerIds?.joinToString(",") ?: "0",
            ),
        ) as RpcValue.I32).value
    }.getOrDefault(0)

    override fun cancelForwardedNativeTouch(session: Long, ownerGen: Long): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_CANCEL_FORWARDED_NATIVE_TOUCH,
        listOf(session.toString(), ownerGen.toString()),
    )

    override fun setNativeTouchGrabEnabled(enabled: Boolean) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_SET_NATIVE_TOUCH_GRAB_ENABLED,
                listOf(enabled.toString()),
            )
        }
    }

    override fun isNativeTouchGrabbed(): Boolean = rpcBool(
        TaskManagerDaemonRpc.OP_IS_NATIVE_TOUCH_GRABBED,
        emptyList(),
    )

    override fun getNativeTouchDiagnostics(): String =
        rpcString(TaskManagerDaemonRpc.OP_GET_NATIVE_TOUCH_DIAGNOSTICS, emptyList()).orEmpty()

    override fun queryActiveAudioPackages(): Array<String> =
        rpcStringArray(TaskManagerDaemonRpc.OP_QUERY_ACTIVE_AUDIO_PACKAGES, emptyList())

    override fun applyPerAppVolume(packageName: String?, volume: Float): Boolean =
        rpcBool(
            TaskManagerDaemonRpc.OP_APPLY_PER_APP_VOLUME,
            listOf(packageName, volume.toString()),
        )

    override fun replacePerAppVolumeEntries(entries: Array<out String>?) {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_REPLACE_PER_APP_VOLUME_ENTRIES,
                listOf(entries?.joinToString("\n") ?: ""),
            )
        }
    }

    override fun clearPerAppVolumes() {
        runCatching {
            TaskManagerDaemonRpc.execute(
                port,
                TaskManagerDaemonRpc.OP_CLEAR_PER_APP_VOLUMES,
                emptyList(),
            )
        }
    }
}
