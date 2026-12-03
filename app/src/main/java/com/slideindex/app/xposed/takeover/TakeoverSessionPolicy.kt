package com.slideindex.app.xposed.takeover

/**
 * 输入层接管会话状态机（纯逻辑，便于单测）。
 *
 * 只有“DOWN 命中接管区域 + 桥可用 + 单指 + 非注入事件”才开启会话；
 * 会话期间吞掉整条触摸流并转发给 app；UP/CANCEL、桥断开、换了一条触摸流都会结束会话。
 *
 * ⚠️ **不用“静默了多久”判断手指是否离开**：按住不动是合法手势（长按、按住拖动、放大镜），
 * 静止时本来就没有事件。早期实现把“2 秒没有新事件”当成会话过期，于是“长按超过 2 秒再松手”
 * 会把抬手事件直接放走：app 收不到 UP，持续触发的快捷轮盘 / 圆环就永久停在跟手态，而它们的
 * 窗口是全屏可触摸的 —— 真机表现是整屏点不动，只有再按一次触钮才恢复。
 *
 * 现在改用**触摸流身份**判断：`MotionEvent.downTime` 在同一次按压内恒定，换值就说明上一条流的
 * UP/CANCEL 丢了（过滤器被换、系统吞了、我们漏看）。这时先显式结束旧会话并通知 app，再按新流
 * 处理；手指一直按着（downTime 不变）就永远不会被误判成“已离开”。真的再也没有下一个事件时
 * 留着会话也无害：没有事件就没有在吞任何东西。
 */
class TakeoverSessionPolicy {
  data class Decision(
    /** true 时该事件不进入系统正常派发。 */
    val swallow: Boolean,
    /** true 时把该事件通过事件桥转发给 app 现有手势引擎。 */
    val forwardToApp: Boolean,
    val sessionId: Long,
    val sideId: Int,
    val isSessionStart: Boolean,
    /** true 时需要给 app 发一次 onSessionEnd（对应 [sessionId]）。 */
    val notifyAppEnd: Boolean,
    val endReason: Int,
    /**
     * 需要**额外**结束的旧会话（[NO_SESSION] = 没有）。
     *
     * 发现事件属于另一条触摸流时，旧流即使没等到 UP 也必须给 app 发一次收尾 ——
     * 否则 app 侧的跟手浮层会一直挂在屏上（见类注释）。
     */
    val endedSessionId: Long = NO_SESSION,
    val endedReason: Int = REASON_NONE,
  )

  private data class Session(
    val id: Long,
    val sideId: Int,
    /** 本次按压的 downTime；同一次按压内恒定，换值 = 换了一条触摸流。 */
    val downTime: Long,
    var appDetached: Boolean = false,
    var keepRegionalPick: Boolean = false,
  )

  private var session: Session? = null
  private var nextSessionId: Long = 1L

  val hasActiveSession: Boolean get() = session != null

  fun activeSessionId(): Long = session?.id ?: NO_SESSION
  fun activeSideId(): Int = session?.takeUnless { it.appDetached }?.sideId ?: NO_SIDE

  /** 当前会话的 downTime（触摸流身份）；没有会话时返回 [NO_DOWN_TIME]。 */
  fun activeDownTime(): Long = session?.downTime ?: NO_DOWN_TIME

  /** 丢弃当前会话并返回其 id（用于屏幕关闭、配置变更等场景）。 */
  fun reset(): Long {
    val id = session?.id ?: NO_SESSION
    session = null
    return id
  }

  fun onEvent(
    actionMasked: Int,
    pointerCount: Int,
    x: Float,
    y: Float,
    /** 本次按压的 downTime（`MotionEvent.getDownTime()`）。 */
    downTimeMs: Long,
    injected: Boolean,
    bridgeAvailable: Boolean,
    rects: List<TakeoverRect>,
    keepRegionalPick: Boolean = false,
    primaryPointerLifted: Boolean = false,
  ): Decision {
    if (injected) return pass()

    var active = session
    var endedSessionId = NO_SESSION
    var endedReason = REASON_NONE
    if (active != null) {
      if (!bridgeAvailable) {
        // 桥断了：连“会话结束”都送不出去，只能本地作废；下一条流会重新开始。
        session = null
        return pass()
      }
      if (downTimeMs != active.downTime) {
        // 上一条流的 UP/CANCEL 丢了：先结束旧会话（由调用方补发 onSessionEnd），再按新流处理。
        session = null
        endedSessionId = active.id
        endedReason = REASON_STALE_STREAM
        active = null
      }
    }

    if (active != null) {
      val ending = actionMasked == ACTION_UP || actionMasked == ACTION_CANCEL
      if (ending) {
        val decision = Decision(
          swallow = true,
          forwardToApp = !active.appDetached,
          sessionId = active.id,
          sideId = active.sideId,
          isSessionStart = false,
          notifyAppEnd = true,
          endReason = if (actionMasked == ACTION_CANCEL) REASON_CANCEL else REASON_UP,
        )
        session = null
        return decision
      }

      if (pointerCount > 1) {
        if (keepRegionalPick) active.keepRegionalPick = true
        if (active.keepRegionalPick && !active.appDetached && !primaryPointerLifted) {
          return Decision(
            swallow = true,
            forwardToApp = false,
            sessionId = active.id,
            sideId = active.sideId,
            isSessionStart = false,
            notifyAppEnd = false,
            endReason = REASON_NONE,
          )
        }
        // 多指：保持吞流以免半条流漏给系统，同时让 app 放弃当前手势。
        val notify = !active.appDetached
        active.appDetached = true
        return Decision(
          swallow = true,
          forwardToApp = false,
          sessionId = active.id,
          sideId = active.sideId,
          isSessionStart = false,
          notifyAppEnd = notify,
          endReason = REASON_MULTI_TOUCH,
        )
      }
      return Decision(
        swallow = true,
        forwardToApp = !active.appDetached,
        sessionId = active.id,
        sideId = active.sideId,
        isSessionStart = false,
        notifyAppEnd = false,
        endReason = REASON_NONE,
      )
    }

    if (actionMasked != ACTION_DOWN || pointerCount > 1 || !bridgeAvailable) {
      return pass(endedSessionId, endedReason)
    }
    val matched = rects.firstOrNull { it.contains(x, y) }
      ?: return pass(endedSessionId, endedReason)
    val newSession = Session(
      id = nextSessionId++,
      sideId = matched.sideId,
      downTime = downTimeMs,
    )
    session = newSession
    return Decision(
      swallow = true,
      forwardToApp = true,
      sessionId = newSession.id,
      sideId = newSession.sideId,
      isSessionStart = true,
      notifyAppEnd = false,
      endReason = REASON_NONE,
      endedSessionId = endedSessionId,
      endedReason = endedReason,
    )
  }

  private fun pass(
    endedSessionId: Long = NO_SESSION,
    endedReason: Int = REASON_NONE,
  ): Decision = Decision(
    swallow = false,
    forwardToApp = false,
    sessionId = NO_SESSION,
    sideId = NO_SIDE,
    isSessionStart = false,
    notifyAppEnd = false,
    endReason = REASON_NONE,
    endedSessionId = endedSessionId,
    endedReason = endedReason,
  )

  companion object {
    const val NO_SESSION = -1L
    const val NO_SIDE = -1

    /** 没有会话时的 downTime 哨兵（真实 downTime 恒为正）。 */
    const val NO_DOWN_TIME = -1L

    const val REASON_NONE = 0
    const val REASON_UP = 1
    const val REASON_CANCEL = 2
    const val REASON_MULTI_TOUCH = 3
    const val REASON_BRIDGE_LOST = 4
    const val REASON_RESET = 5

    /** 发现事件属于另一条触摸流：上一条流的 UP/CANCEL 丢了，会话被显式作废。 */
    const val REASON_STALE_STREAM = 6

    private const val ACTION_DOWN = 0
    private const val ACTION_UP = 1
    private const val ACTION_CANCEL = 3
  }
}
