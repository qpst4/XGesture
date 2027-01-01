package com.slideindex.app.clipboardoverlay.capsule

/**
 * 胶囊协调器的请求序号与剪贴板去重状态。
 *
 * 旧路径与「松手取词」开启后的新路径各用一套字段：开启模式下的一次长按/剪贴板回调，
 * 不能作废旧路径的在途请求，也不能把去重记录带到关闭开关之后的旧路径里。
 */
internal class ClipboardLinkCapsuleModeState {
    private var legacyLastTextHash: Int? = null
    private var legacyLastAtMs = 0L
    private var releasePickLastTextHash: Int? = null
    private var releasePickLastAtMs = 0L
    private var legacyRequestSerial = 0L
    private var releasePickRequestSerial = 0L

    fun nextRequest(releasePickMode: Boolean): Long =
        if (releasePickMode) {
            ++releasePickRequestSerial
        } else {
            ++legacyRequestSerial
        }

    fun acceptText(
        textHash: Int,
        nowMs: Long,
        releasePickMode: Boolean,
        dedupWindowMs: Long,
    ): Boolean {
        val duplicate = if (releasePickMode) {
            textHash == releasePickLastTextHash && nowMs - releasePickLastAtMs < dedupWindowMs
        } else {
            textHash == legacyLastTextHash && nowMs - legacyLastAtMs < dedupWindowMs
        }
        if (duplicate) return false
        recordHandledText(textHash, nowMs, releasePickMode)
        return true
    }

    fun recordHandledText(textHash: Int, nowMs: Long, releasePickMode: Boolean) {
        if (releasePickMode) {
            releasePickLastTextHash = textHash
            releasePickLastAtMs = nowMs
        } else {
            legacyLastTextHash = textHash
            legacyLastAtMs = nowMs
        }
    }

    fun isCurrent(request: Long, releasePickMode: Boolean): Boolean =
        request == if (releasePickMode) releasePickRequestSerial else legacyRequestSerial

    fun invalidateAll() {
        legacyRequestSerial++
        releasePickRequestSerial++
    }
}
