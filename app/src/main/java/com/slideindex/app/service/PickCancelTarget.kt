package com.slideindex.app.service

/**
 * 输入层接管判定"多指按下该取消哪一路取词"的纯决策。
 *
 * 拆成纯函数的原因：这段判定跑在 binder 线程（模块问 app "这一下第二指算不算取消选中"），
 * 上面挂着三个单例的实时状态。直接写在 `cancelModuleRegionalPickSelection` 里既没法测，
 * 也很难确认优先级（同时命中时只能取消一路，否则会双重回红）。
 *
 * 优先级：区域取词 > 悬浮球 > 悬浮指针。
 * - 区域取词有独立窗口且状态最"重"，先收它；
 * - 悬浮球与指针互斥（同一时刻只有一个取词会话），顺序只影响极端竞态。
 */
enum class PickCancelTarget {
    /** 区域截图&取词 */
    REGIONAL,

    /** 悬浮球黄框 / 区域选择 */
    FLOAT_BALL,

    /** 悬浮指针暂停黄框 / 区域选择 */
    POINTER,

    /** 当前没有可取消的选中态：让模块按默认多指语义结束会话 */
    NONE,
}

fun resolvePickCancelTarget(
    regionalPickConsuming: Boolean,
    ballPickCancelable: Boolean,
    pointerPickCancelable: Boolean,
): PickCancelTarget = when {
    regionalPickConsuming -> PickCancelTarget.REGIONAL
    ballPickCancelable -> PickCancelTarget.FLOAT_BALL
    pointerPickCancelable -> PickCancelTarget.POINTER
    else -> PickCancelTarget.NONE
}
