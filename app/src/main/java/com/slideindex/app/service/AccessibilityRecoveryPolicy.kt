package com.slideindex.app.service

/**
 * 无障碍链路的**持久状态**。
 *
 * 与现有的 `AccessibilityRecoverOutcome` / `OverlayGuard.GuardResult` 的区别：那两个是
 * “这一次操作的结果”，用完就丢；这里是“现在处于什么状态”，用来决定**下一步该做什么**，
 * 以及诊断报告里该显示什么。
 *
 * 背景：这条链路此前有 4 个“是否掉线”的判据（系统条目、Service 实例、心跳新鲜度、
 * 真实失败证据）和 6 条驱动路径（12s 巡检、25s 看门狗、onUnbind、开机重绑、启动重试、
 * 通知去重），各自有阈值。同一个现象（条目被系统删掉）在不同路径里会被判成不同结果，
 * 最典型的是 `AccessibilityRecoverNotifier.notifyOffline` 在“条目不存在”时直接 return，
 * 于是最需要提示用户的场景反而完全静默。
 */
enum class AccessibilityState {
    /** 还没拿到任何证据。 */
    Unknown,

    /** 条目在、实例在、心跳新鲜。 */
    Connected,

    /** 有失败迹象，但还没确认。 */
    Suspect,

    /** 已确认断开（条目还在）。 */
    Broken,

    /** 正在改写系统条目 / 等待重绑生效，期间应静默。 */
    Recovering,

    /** 系统条目被用户、系统或安全中心删掉了；不能写回，只能提示。 */
    ExternalDisabled,

    /** 重绑多次失败，已提示用户，等人工处理。 */
    GivingUp,
}

/** 下一次该执行的动作。 */
enum class RecoveryAction {
    /** 什么都不做。 */
    Noop,

    /** 先真实探活（`Service.windows` 是否为空），避免误拆窗口。 */
    Probe,

    /** 唤醒 :overlay 进程并要一帧状态。 */
    Wake,

    /** 改写系统无障碍条目强制重绑。 */
    Rebind,

    /** 补回我们自己摘掉、但因进程死亡没写回的条目。 */
    RestoreEntry,

    /** 条目被外部删除：只通知，不写回。 */
    NotifyDisabled,

    /** 重绑失败：通知用户手动处理。 */
    NotifyFailed,

    /** 放弃自动恢复（次数用尽 / 无权限）。 */
    GiveUp,
}

/** 重绑流程的当前阶段；由驱动方（看门狗/巡检）推进。 */
enum class RecoveryPhase {
    Idle,
    Waking,
    Probing,
    Rebinding,
}

/** 一次判定所需的全部输入；不可变，便于单测穷举。 */
data class AccessibilityObservation(
    val nowMs: Long,
    val appEnabled: Boolean,
    val entryPresent: Boolean,
    val connected: Boolean,
    val stateFresh: Boolean,
    val hasWritePermission: Boolean,
    /** [AccessibilityRebindLedger] 里还有未完成的“先删后写回”。 */
    val pendingSelfRemoval: Boolean,
    val phase: RecoveryPhase = RecoveryPhase.Idle,
    val failures: Int = 0,
    val lastAttemptAtMs: Long = 0L,
)

/** 判定结果。 */
data class RecoveryDecision(
    val action: RecoveryAction,
    val state: AccessibilityState,
    val reason: String,
)

/**
 * 纯函数状态机：输入观测 → 输出动作与状态。
 *
 * 刻意不碰 Android：所有阈值、优先级、静默期都在这里，既能单测，也能在诊断报告里
 * 解释“上次为什么决定重绑 / 为什么只通知”。
 */
object AccessibilityRecoveryPolicy {

    /** 连续重绑失败几次后放弃自动恢复。 */
    const val MAX_REBIND_ATTEMPTS = 3

    /** 重绑期间静默：这段时间内其它路径不得再触发。 */
    const val QUIET_AFTER_ACTION_MS = 5_000L

    /** 两次重绑尝试之间的退避。 */
    const val RETRY_BACKOFF_MS = 60_000L

    fun decide(o: AccessibilityObservation): RecoveryDecision = when {
        // 1. 用户自己关了总开关：任何自动动作都不做。
        !o.appEnabled ->
            RecoveryDecision(RecoveryAction.Noop, AccessibilityState.Unknown, "app-disabled")

        // 2. 我们自己摘掉、进程死在写回之前：补回去（这是唯一允许自动写回缺失条目的情况）。
        o.pendingSelfRemoval && !o.entryPresent && o.hasWritePermission ->
            RecoveryDecision(RecoveryAction.RestoreEntry, AccessibilityState.Recovering, "restore-pending-entry")

        // 3. 条目不在、也不是我们删的：只通知，绝不写回（写回等于和系统/用户对打）。
        !o.entryPresent ->
            RecoveryDecision(RecoveryAction.NotifyDisabled, AccessibilityState.ExternalDisabled, "external-removal-notify-only")

        // 4. 一切正常：清掉失败计数。
        o.connected && o.stateFresh ->
            RecoveryDecision(RecoveryAction.Noop, AccessibilityState.Connected, "healthy")

        // 5. 重绑静默期：任何路径都不许插队。
        o.phase == RecoveryPhase.Rebinding && o.nowMs - o.lastAttemptAtMs < QUIET_AFTER_ACTION_MS ->
            RecoveryDecision(RecoveryAction.Noop, AccessibilityState.Recovering, "rebinding-quiet")

        // 6. 次数用尽：交给用户。
        o.failures >= MAX_REBIND_ATTEMPTS ->
            RecoveryDecision(RecoveryAction.NotifyFailed, AccessibilityState.GivingUp, "retries-exhausted")

        // 7. 逐步升级：唤醒 → 探活 → 重绑。
        o.phase == RecoveryPhase.Idle ->
            RecoveryDecision(RecoveryAction.Wake, AccessibilityState.Suspect, "wake")

        o.phase == RecoveryPhase.Waking ->
            RecoveryDecision(RecoveryAction.Probe, AccessibilityState.Suspect, "probe")

        o.phase == RecoveryPhase.Probing ->
            if (o.hasWritePermission) {
                RecoveryDecision(RecoveryAction.Rebind, AccessibilityState.Broken, "rebind")
            } else {
                RecoveryDecision(RecoveryAction.NotifyFailed, AccessibilityState.Broken, "no-write-permission")
            }

        // 8. 重绑没生效：退避后重来，退避期内保持静默。
        o.phase == RecoveryPhase.Rebinding ->
            if (o.nowMs - o.lastAttemptAtMs >= RETRY_BACKOFF_MS) {
                RecoveryDecision(RecoveryAction.Wake, AccessibilityState.Broken, "wake-after-backoff")
            } else {
                RecoveryDecision(RecoveryAction.Noop, AccessibilityState.Broken, "rebinding-backoff")
            }

        else ->
            RecoveryDecision(RecoveryAction.Noop, AccessibilityState.Unknown, "no-rule")
    }

    /** 诊断报告用：状态是否属于“用户需要知道”的一类。 */
    fun needsUserAttention(state: AccessibilityState): Boolean =
        state == AccessibilityState.ExternalDisabled || state == AccessibilityState.GivingUp
}
