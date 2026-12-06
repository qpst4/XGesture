package com.slideindex.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 状态机的规则表。
 *
 * 2026-12 的现场问题：条目被系统删掉时 `notifyOffline` 直接 return，用户什么都收不到；
 * 同时“补回被中断的写回”和“外部删除”在代码里长得一样。这组用例把两者的区别钉死：
 * **只有我们删的才自动写回**，别人删的只通知。
 */
class AccessibilityRecoveryPolicyTest {

    private fun obs(
        now: Long = 10_000L,
        appEnabled: Boolean = true,
        entryPresent: Boolean = true,
        connected: Boolean = true,
        fresh: Boolean = true,
        canWrite: Boolean = true,
        pending: Boolean = false,
        phase: RecoveryPhase = RecoveryPhase.Idle,
        failures: Int = 0,
        lastAttempt: Long = 0L,
    ) = AccessibilityObservation(
        nowMs = now,
        appEnabled = appEnabled,
        entryPresent = entryPresent,
        connected = connected,
        stateFresh = fresh,
        hasWritePermission = canWrite,
        pendingSelfRemoval = pending,
        phase = phase,
        failures = failures,
        lastAttemptAtMs = lastAttempt,
    )

    @Test
    fun appDisabledDoesNothing() {
        val d = AccessibilityRecoveryPolicy.decide(obs(appEnabled = false, connected = false, fresh = false))
        assertEquals(RecoveryAction.Noop, d.action)
        assertEquals(AccessibilityState.Unknown, d.state)
    }

    @Test
    fun healthyLinkIsNoopConnected() {
        val d = AccessibilityRecoveryPolicy.decide(obs())
        assertEquals(RecoveryAction.Noop, d.action)
        assertEquals(AccessibilityState.Connected, d.state)
    }

    @Test
    fun pendingSelfRemovalRestoresEntry() {
        // 我们自己摘掉、进程死在写回之前：允许自动写回。
        val d = AccessibilityRecoveryPolicy.decide(obs(entryPresent = false, pending = true))
        assertEquals(RecoveryAction.RestoreEntry, d.action)
        assertEquals(AccessibilityState.Recovering, d.state)
    }

    @Test
    fun pendingSelfRemovalWithoutPermissionDoesNotWriteBack() {
        val d = AccessibilityRecoveryPolicy.decide(obs(entryPresent = false, pending = true, canWrite = false))
        assertEquals(RecoveryAction.NotifyDisabled, d.action)
        assertEquals(AccessibilityState.ExternalDisabled, d.state)
    }

    @Test
    fun externallyRemovedEntryOnlyNotifies() {
        // 用户/系统/安全中心删的：不能写回，但必须让用户知道（这就是之前静默的那条路）。
        val d = AccessibilityRecoveryPolicy.decide(obs(entryPresent = false, pending = false))
        assertEquals(RecoveryAction.NotifyDisabled, d.action)
        assertEquals(AccessibilityState.ExternalDisabled, d.state)
        assertTrue(AccessibilityRecoveryPolicy.needsUserAttention(d.state))
    }

    @Test
    fun connectedButStaleStartsWithWake() {
        val d = AccessibilityRecoveryPolicy.decide(obs(fresh = false))
        assertEquals(RecoveryAction.Wake, d.action)
        assertEquals(AccessibilityState.Suspect, d.state)
    }

    @Test
    fun wakeFailedUpgradesToProbe() {
        val d = AccessibilityRecoveryPolicy.decide(obs(connected = false, fresh = false, phase = RecoveryPhase.Waking))
        assertEquals(RecoveryAction.Probe, d.action)
    }

    @Test
    fun probeDeadRebindsWhenPermissionPresent() {
        val d = AccessibilityRecoveryPolicy.decide(obs(connected = false, fresh = false, phase = RecoveryPhase.Probing))
        assertEquals(RecoveryAction.Rebind, d.action)
        assertEquals(AccessibilityState.Broken, d.state)
    }

    @Test
    fun probeDeadWithoutPermissionAsksUser() {
        val d = AccessibilityRecoveryPolicy.decide(
            obs(connected = false, fresh = false, phase = RecoveryPhase.Probing, canWrite = false),
        )
        assertEquals(RecoveryAction.NotifyFailed, d.action)
    }

    @Test
    fun rebindingIsQuietInsideWindow() {
        val d = AccessibilityRecoveryPolicy.decide(
            obs(connected = false, fresh = false, phase = RecoveryPhase.Rebinding, lastAttempt = 8_000L),
        )
        assertEquals(RecoveryAction.Noop, d.action)
        assertEquals(AccessibilityState.Recovering, d.state)
    }

    @Test
    fun rebindingRetriesAfterBackoff() {
        val d = AccessibilityRecoveryPolicy.decide(
            obs(
                now = 100_000L,
                connected = false,
                fresh = false,
                phase = RecoveryPhase.Rebinding,
                lastAttempt = 100_000L - AccessibilityRecoveryPolicy.RETRY_BACKOFF_MS,
            ),
        )
        assertEquals(RecoveryAction.Wake, d.action)
    }

    @Test
    fun failuresExhaustedStopsAutomaticRecovery() {
        val d = AccessibilityRecoveryPolicy.decide(
            obs(
                connected = false,
                fresh = false,
                phase = RecoveryPhase.Waking,
                failures = AccessibilityRecoveryPolicy.MAX_REBIND_ATTEMPTS,
            ),
        )
        assertEquals(RecoveryAction.NotifyFailed, d.action)
        assertEquals(AccessibilityState.GivingUp, d.state)
        assertTrue(AccessibilityRecoveryPolicy.needsUserAttention(d.state))
    }

    @Test
    fun healthyStateDoesNotNeedAttention() {
        assertFalse(AccessibilityRecoveryPolicy.needsUserAttention(AccessibilityState.Connected))
        assertFalse(AccessibilityRecoveryPolicy.needsUserAttention(AccessibilityState.Recovering))
        assertFalse(AccessibilityRecoveryPolicy.needsUserAttention(AccessibilityState.Suspect))
    }

    @Test
    fun stateTransitionIsDeterministic() {
        // 同一组输入必须给出同一个动作（纯函数，无副作用）。
        val o = obs(connected = false, fresh = false, phase = RecoveryPhase.Probing)
        assertEquals(AccessibilityRecoveryPolicy.decide(o), AccessibilityRecoveryPolicy.decide(o))
    }
}
