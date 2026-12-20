package com.slideindex.app.link

/** 「长按文本触发规则胶囊」的开关与独立计时（与全局拖拽长按分开）。 */
data class LinkCapsuleLongPressSettings(
    val enabled: Boolean = false,
    val durationMs: Int = DEFAULT_DURATION_MS,
) {
    companion object {
        const val MIN_DURATION_MS = 200
        const val MAX_DURATION_MS = 1500
        const val DEFAULT_DURATION_MS = 500

        fun coerceDurationMs(ms: Int): Int = ms.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
    }
}
