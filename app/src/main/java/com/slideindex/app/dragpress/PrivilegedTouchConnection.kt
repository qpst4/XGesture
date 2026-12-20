package com.slideindex.app.dragpress

import com.slideindex.app.shizuku.ITouchInterruptionGuard
import java.io.Closeable
import java.io.InputStream

/**
 * 全局长按强行拖拽使用的特权触摸通道（Shizuku / Root 共用）。
 *
 * [open] 返回原始 getevent 行字节流（首行是 `SLIDE_TOUCH minX maxX minY maxY`）；
 * [interrupt] 在源应用仍处于前台时注入 DOWN → CANCEL，让后续手指交给流转栏接管。
 */
internal interface PrivilegedTouchConnection : Closeable {
    suspend fun open(): InputStream

    suspend fun interrupt(
        sourcePackage: String,
        x: Float,
        y: Float,
        displayId: Int,
        deadlineUptimeMs: Long,
        guard: ITouchInterruptionGuard,
    ): Boolean
}

/** Root RPC 的触摸事件流使用独立的 loopback TCP 连接，先发这一行握手再读事件。 */
internal const val TOUCH_STREAM_HELLO_PREFIX = "SLIDE_TOUCH_CLIENT "
