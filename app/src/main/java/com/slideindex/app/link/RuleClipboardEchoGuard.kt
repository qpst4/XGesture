package com.slideindex.app.link

import android.os.SystemClock

/**
 * 规则胶囊写入剪贴板后的回环抑制。
 *
 * 只用于协调器这一层：写入的是「展开后的内容」，系统随后会把它当一次普通复制回调回来。
 * [shouldSuppress] 按去首尾空白后的完整内容比对，窗口内同一内容不再触发第二组规则胶囊。
 */
internal class RuleClipboardEchoGuard(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var contentKey: String? = null
    private var markedAtMs = 0L

    @Synchronized
    fun markWritten(content: String) {
        contentKey = content.trim()
        markedAtMs = clock()
    }

    @Synchronized
    fun clear() {
        contentKey = null
        markedAtMs = 0L
    }

    @Synchronized
    fun shouldSuppress(incomingText: String): Boolean {
        val key = contentKey ?: return false
        if (key != incomingText.trim()) return false
        if (clock() - markedAtMs > windowMs) {
            clear()
            return false
        }
        return true
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3_000L
    }
}
