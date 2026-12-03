package com.slideindex.app.xposed.takeover

import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoverSessionPolicyTest {
  private val rect = TakeoverRect(
    sideId = ModuleHookBridgeContract.SIDE_BOTTOM,
    left = 0f,
    top = 1900f,
    right = 1000f,
    bottom = 2000f,
  )

  private fun TakeoverSessionPolicy.down(downTimeMs: Long = 1_000L) = onEvent(
    actionMasked = ACTION_DOWN,
    pointerCount = 1,
    x = 500f,
    y = 1950f,
    downTimeMs = downTimeMs,
    injected = false,
    bridgeAvailable = true,
    rects = listOf(rect),
  )

  @Test
  fun downInsideRegion_startsSwallowingAndForwards() {
    val policy = TakeoverSessionPolicy()

    val decision = policy.down()

    assertTrue(decision.swallow)
    assertTrue(decision.forwardToApp)
    assertTrue(decision.isSessionStart)
    assertEquals(ModuleHookBridgeContract.SIDE_BOTTOM, decision.sideId)
    assertEquals(TakeoverSessionPolicy.NO_SESSION, decision.endedSessionId)
    assertTrue(policy.hasActiveSession)
  }

  @Test
  fun downOutsideRegion_passesThrough() {
    val policy = TakeoverSessionPolicy()

    val decision = policy.onEvent(
      actionMasked = ACTION_DOWN,
      pointerCount = 1,
      x = 500f,
      y = 800f,
      downTimeMs = 1_000L,
      injected = false,
      bridgeAvailable = true,
      rects = listOf(rect),
    )

    assertFalse(decision.swallow)
    assertFalse(policy.hasActiveSession)
  }

  @Test
  fun injectedOrBridgeMissingOrMultiTouchDown_passesThrough() {
    val policy = TakeoverSessionPolicy()

    val injected = policy.onEvent(ACTION_DOWN, 1, 500f, 1950f, 1_000L, true, true, listOf(rect))
    val noBridge = policy.onEvent(ACTION_DOWN, 1, 500f, 1950f, 1_000L, false, false, listOf(rect))
    val multiTouch = policy.onEvent(ACTION_DOWN, 2, 500f, 1950f, 1_000L, false, true, listOf(rect))

    assertFalse(injected.swallow)
    assertFalse(noBridge.swallow)
    assertFalse(multiTouch.swallow)
  }

  @Test
  fun moveAndUp_keepSwallowingAndEndSession() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    val move = policy.onEvent(ACTION_MOVE, 1, 500f, 1900f, 1_000L, false, true, listOf(rect))
    val up = policy.onEvent(ACTION_UP, 1, 500f, 1850f, 1_000L, false, true, listOf(rect))

    assertTrue(move.swallow)
    assertTrue(move.forwardToApp)
    assertTrue(up.swallow)
    assertTrue(up.notifyAppEnd)
    assertEquals(TakeoverSessionPolicy.REASON_UP, up.endReason)
    assertFalse(policy.hasActiveSession)
  }

  /**
   * 回归：按住超过 2 秒不动再松手，不能被当成“手指已离开”。
   *
   * 旧实现按“距上一条事件 >2s”判定会话过期，于是抬手事件既不吞也不转发，app 的快捷轮盘
   * 收不到 UP、永久卡在屏上（真机：整屏点不动，只能再按一次触钮）。
   */
  @Test
  fun longHoldWithoutMove_keepsSessionAndForwardsUp() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    // 中间 8 秒没有任何事件（手指一动不动），然后抬手。
    val up = policy.onEvent(ACTION_UP, 1, 500f, 1950f, 1_000L, false, true, listOf(rect))

    assertTrue(up.swallow)
    assertTrue(up.forwardToApp)
    assertTrue(up.notifyAppEnd)
    assertEquals(TakeoverSessionPolicy.REASON_UP, up.endReason)
    assertFalse(policy.hasActiveSession)
  }

  /** 上一条流的 UP 丢了：下一次按下（downTime 变了）必须结束旧会话并通知 app，同时开新会话。 */
  @Test
  fun newStreamDown_endsLostSessionAndStartsNewOne() {
    val policy = TakeoverSessionPolicy()
    val first = policy.down(downTimeMs = 1_000L)

    val second = policy.down(downTimeMs = 9_000L)

    assertEquals(first.sessionId, second.endedSessionId)
    assertEquals(TakeoverSessionPolicy.REASON_STALE_STREAM, second.endedReason)
    assertTrue(second.isSessionStart)
    assertTrue(second.swallow)
    assertTrue(second.forwardToApp)
    assertTrue(first.sessionId != second.sessionId)
    assertTrue(policy.hasActiveSession)
  }

  /** 旧流丢了 UP、下一条事件又不是 DOWN 时：只补发旧会话收尾，事件本身放行。 */
  @Test
  fun newStreamMove_endsLostSessionAndPassesThrough() {
    val policy = TakeoverSessionPolicy()
    val first = policy.down(downTimeMs = 1_000L)

    val move = policy.onEvent(ACTION_MOVE, 1, 500f, 1900f, 9_000L, false, true, listOf(rect))

    assertFalse(move.swallow)
    assertEquals(first.sessionId, move.endedSessionId)
    assertEquals(TakeoverSessionPolicy.REASON_STALE_STREAM, move.endedReason)
    assertFalse(policy.hasActiveSession)
  }

  @Test
  fun secondFinger_detachesAppButKeepsSwallowingUntilUp() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    val pointerDown = policy.onEvent(ACTION_POINTER_DOWN, 2, 600f, 1950f, 1_000L, false, true, listOf(rect))
    val moveWhileDetached = policy.onEvent(ACTION_MOVE, 2, 620f, 1940f, 1_000L, false, true, listOf(rect))
    val up = policy.onEvent(ACTION_UP, 2, 620f, 1940f, 1_000L, false, true, listOf(rect))

    assertTrue(pointerDown.swallow)
    assertFalse(pointerDown.forwardToApp)
    assertTrue(pointerDown.notifyAppEnd)
    assertEquals(TakeoverSessionPolicy.REASON_MULTI_TOUCH, pointerDown.endReason)
    assertTrue(moveWhileDetached.swallow)
    assertFalse(moveWhileDetached.forwardToApp)
    assertTrue(up.swallow)
    assertFalse(policy.hasActiveSession)
  }

  @Test
  fun regionalPick_continuesAfterTheSecondFingerLifts() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    val secondDown = policy.onEvent(ACTION_POINTER_DOWN, 2, 600f, 1950f, 1_000L, false, true, listOf(rect), keepRegionalPick = true)
    val bothMove = policy.onEvent(ACTION_MOVE, 2, 600f, 1950f, 1_000L, false, true, listOf(rect))
    val secondUp = policy.onEvent(ACTION_POINTER_UP, 2, 600f, 1950f, 1_000L, false, true, listOf(rect))
    val primaryMove = policy.onEvent(ACTION_MOVE, 1, 600f, 1950f, 1_000L, false, true, listOf(rect))

    listOf(secondDown, bothMove, secondUp).forEach { decision ->
      assertTrue(decision.swallow)
      assertFalse(decision.forwardToApp)
      assertFalse(decision.notifyAppEnd)
    }
    assertTrue(primaryMove.forwardToApp)
  }

  @Test
  fun regionalPick_abortsWhenThePrimaryFingerLiftsAndSwallowsTheTail() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    val secondDown = policy.onEvent(ACTION_POINTER_DOWN, 2, 600f, 1950f, 1_000L, false, true, listOf(rect), keepRegionalPick = true)
    val primaryUp = policy.onEvent(ACTION_POINTER_UP, 2, 600f, 1950f, 1_000L, false, true, listOf(rect), primaryPointerLifted = true)
    val tail = policy.onEvent(ACTION_UP, 1, 600f, 1950f, 1_000L, false, true, listOf(rect))

    assertTrue(secondDown.swallow)
    assertTrue(primaryUp.notifyAppEnd)
    assertEquals(TakeoverSessionPolicy.REASON_MULTI_TOUCH, primaryUp.endReason)
    assertTrue(tail.swallow)
    assertFalse(tail.forwardToApp)
  }

  @Test
  fun bridgeLossDuringSession_endsSessionAndPasses() {
    val policy = TakeoverSessionPolicy()
    policy.down()

    val decision = policy.onEvent(ACTION_MOVE, 1, 500f, 1940f, 1_000L, false, false, listOf(rect))

    assertFalse(decision.swallow)
    assertFalse(policy.hasActiveSession)
  }

  private companion object {
    const val ACTION_DOWN = 0
    const val ACTION_UP = 1
    const val ACTION_MOVE = 2
    const val ACTION_POINTER_DOWN = 5
    const val ACTION_POINTER_UP = 6
  }
}
