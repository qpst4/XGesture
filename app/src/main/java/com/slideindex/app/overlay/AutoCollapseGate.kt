package com.slideindex.app.overlay

/**
 * 贴边卡"自动收起"定时器的代次闸门。
 *
 * 为什么需要它（2026-12 审计）：定时器在"用户正按住卡片"时会把自己重新 post 一次
 * （`postDelayed(this, USER_INTERACTION_GRACE_MS)`），而旧实现在重排前先把
 * `entry.autoCollapse` 置成 null —— 句柄就此丢失，之后 `cancelAutoCollapse` 的
 * `removeCallbacks` 再也抓不到这一份。一旦卡片在手指按住期间被移除（数量淘汰、熄屏、
 * 撤回消息），触摸流不会再来 UP/CANCEL，`interacting` 永远为 true，于是这条回调
 * **每 1.5 秒唤醒一次主线程并永不停止**，还强引用 entry → EdgeCardView → Context。
 *
 * 用「发号器 + 当前有效号」而不是「计数器递增」做取消依据：
 * 如果取消只是把计数器加一，那么"作废后的值"本身就是一个合法 token，
 * 与某个已发出的 token 撞号（单测 `invalidateWithoutArm_neverMatchesAnyToken` 就是撞出来的）。
 * 这里 [arm] 只发新号、[invalidate] 把有效号清成哨兵值，二者不会互相冒充。
 */
class AutoCollapseGate {

    private var issued = 0L
    private var current = INVALID

    /** 开始一轮计时，返回本轮 token（会同时作废上一轮）。 */
    fun arm(): Long {
        issued += 1
        current = issued
        return current
    }

    /** 作废当前计时：之后任何 token 都不再有效，直到下一次 [arm]。 */
    fun invalidate() {
        current = INVALID
    }

    /** 这轮计时是否仍然有效。 */
    fun isCurrent(token: Long): Boolean = token != INVALID && token == current

    private companion object {
        /** 哨兵值：`arm()` 从 1 开始发号，0 永远不会是合法 token。 */
        const val INVALID = 0L
    }
}
