package com.slideindex.app.settings

/** 槽位换位的纯函数，供边角轮盘主槽位与二级菜单共用。 */
object CornerSlotOrder {
    /**
     * 插入语义：取出 [from] 插到 [to]，区间内其它元素整体平移一格。
     * 越界或 from == to 返回原列表（不复制）。
     */
    fun <T> move(items: List<T>, from: Int, to: Int): List<T> {
        if (from == to || from !in items.indices || to !in items.indices) return items
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        return mutable
    }
}
