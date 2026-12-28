package com.slideindex.app.touchtakeover.client

/**
 * 触摸会话与接触代际所有权（对象身份判定，防旧代际异步结果串扰新触摸）。
 */
class TouchOwnership {
    class Owner(
        val session: Long,
        val generation: Long,
    )

    companion object {
        val NONE = Owner(0L, 0L)
    }

    @Volatile
    var session: Long = 0L
        private set

    @Volatile
    var latest: Owner = NONE
        private set

    fun open(newSession: Long) {
        session = newSession
        latest = NONE
    }

    fun close() {
        session = 0L
        latest = NONE
    }

    fun accept(sess: Long, generation: Long): Owner {
        if (sess == session && sess != 0L && generation > 0L) {
            val cur = latest
            if (cur.session != sess || cur.generation != generation) {
                latest = Owner(sess, generation)
            }
            return latest
        }
        return NONE
    }

    fun current(owner: Owner): Boolean =
        owner !== NONE && owner.session == session && owner === latest

    fun invalidate(owner: Owner) {
        if (owner === latest) {
            latest = NONE
        }
    }
}

/**
 * 消费事务版本号与状态锁，防止过期的 Binder 返回污染下一次接触。
 */
class TouchConsumptionState(
    private val ownership: TouchOwnership,
) {
    private var revision: Long = 0L
    private var consumed: TouchOwnership.Owner = TouchOwnership.NONE
    private var ended: TouchOwnership.Owner = TouchOwnership.NONE

    @Synchronized
    fun begin(owner: TouchOwnership.Owner): Long {
        if (!ownership.current(owner)) return -1L
        return ++revision
    }

    @Synchronized
    fun beginActive(owner: TouchOwnership.Owner): Long {
        if (owner === ended) return -1L
        return begin(owner)
    }

    @Synchronized
    fun complete(owner: TouchOwnership.Owner, rev: Long, isConsumed: Boolean) {
        if (rev == revision && ownership.current(owner)) {
            consumed = if (isConsumed) owner else TouchOwnership.NONE
        }
    }

    @Synchronized
    fun endContact(owner: TouchOwnership.Owner) {
        if (ownership.current(owner)) {
            revision++
            ended = owner
            consumed = TouchOwnership.NONE
        }
    }

    @Synchronized
    fun isConsumed(owner: TouchOwnership.Owner): Boolean =
        consumed === owner && ownership.current(consumed)

    @Synchronized
    fun reset() {
        revision++
        consumed = TouchOwnership.NONE
        ended = TouchOwnership.NONE
    }
}
