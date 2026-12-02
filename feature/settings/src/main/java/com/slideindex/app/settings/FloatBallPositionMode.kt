package com.slideindex.app.settings

enum class FloatBallPositionMode(val storageKey: String) {
    LEFT("left"),
    RIGHT("right"),
    /** 一边球、对边一条线。 */
    BOTH_EDGES("both_edges"),
    /** 两侧都显示同规格的线：球只在拖动时从按下的那条线浮现。 */
    BOTH_LINES("both_lines"),

    /**
     * 自由位置：球停在屏幕任意位置（不贴边）。
     *
     * 由**长按挪球**（手势动作「移动悬浮球」直接跟手拖动 / 圆环工具栏「移动」）在抬手时写入
     * 横竖比例；不再按落点选边吸附。必须能被持久化，否则抬手后下一次设置回流/重启就会被读回
     * [RIGHT]，球又弹回边上。
     */
    CUSTOM("custom"),
    ;

    companion object {
        val selectable: List<FloatBallPositionMode> = listOf(LEFT, RIGHT, BOTH_EDGES, BOTH_LINES, CUSTOM)

        fun fromStorageKey(key: String?): FloatBallPositionMode =
            entries.firstOrNull { it.storageKey == key } ?: RIGHT
    }
}

enum class FloatBallSide(val storageKey: String) {
    LEFT("left"),
    RIGHT("right"),
    ;

    companion object {
        fun fromStorageKey(key: String?): FloatBallSide =
            entries.firstOrNull { it.storageKey == key } ?: RIGHT

        fun opposite(side: FloatBallSide): FloatBallSide = when (side) {
            LEFT -> RIGHT
            RIGHT -> LEFT
        }
    }
}
