package com.slideindex.app.inject

/** 注入方式的选用与超时判定（纯逻辑，方便单测）。 */
object InjectTextInjectionPolicy {
    enum class Method { ACCESSIBILITY_SET_TEXT, SHELL_INPUT_TEXT, SHELL_KEY_EVENTS }

    /** 按优先级返回开启的非剪贴板方式。 */
    fun nonClipboardMethods(settings: InjectTextPanelSettings): List<Method> = buildList {
        if (settings.injectMethodAccessibility) add(Method.ACCESSIBILITY_SET_TEXT)
        if (settings.injectMethodShellInput) add(Method.SHELL_INPUT_TEXT)
        if (settings.injectMethodKeyEvents) add(Method.SHELL_KEY_EVENTS)
    }

    /** 当前时间是否仍在注入超时预算内（之前才允许继续尝试下一种方式/兜底）。 */
    fun canContinue(nowUptimeMs: Long, deadlineUptimeMs: Long): Boolean = nowUptimeMs < deadlineUptimeMs

    /** 离截止时间还剩多少毫秒；已超时返回 0。 */
    fun remainingMillis(nowUptimeMs: Long, deadlineUptimeMs: Long): Long =
        (deadlineUptimeMs - nowUptimeMs).coerceAtLeast(0L)

    /** Shell 注入只有在确实读到了写入前后文本、且两者不同时才算成功。 */
    fun shellTextChanged(before: String?, after: String?): Boolean =
        before != null && after != null && before != after

    /** 是否允许在非剪贴板方式全部失败后尝试剪贴板粘贴。 */
    fun shouldAttemptClipboard(
        settings: InjectTextPanelSettings,
        serviceAvailable: Boolean,
        nowUptimeMs: Long,
        deadlineUptimeMs: Long,
    ): Boolean = settings.injectMethodClipboard && serviceAvailable &&
        canContinue(nowUptimeMs, deadlineUptimeMs)
}
