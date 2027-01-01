package com.slideindex.app.dragpress

/**
 * 「长按松手取词」的判定规则（纯函数，便于单测）。
 *
 * - 只有长按已锁定（[ready]）且没有进入拖动准备 / 流转栏展示时，松手才走取词；
 * - 长按后一旦移动触发拖动（[fired]），仍按原有流转栏链路处理；
 * - 开启后必须让位「长按超时直接开始」：否则按住到达时长就会直接起拖，永远等不到松手。
 */
internal object LongPressReleasePickPolicy {

    fun shouldPickOnRelease(
        releasePickEnabled: Boolean,
        ready: Boolean,
        fired: Boolean,
        preparing: Boolean,
        shown: Boolean,
        hasSource: Boolean,
    ): Boolean = releasePickEnabled && ready && !fired && !preparing && !shown && hasSource

    fun immediateHoldDragEnabled(
        immediateEnabled: Boolean,
        releasePickEnabled: Boolean,
    ): Boolean = immediateEnabled && !releasePickEnabled

    /**
     * 长按就绪震动只属于拖拽 / 松手取词。
     *
     * 仅开启链接胶囊长按时，触摸流仍会为胶囊匹配保持监听，但不能把拖拽就绪震动带出来。
     */
    fun vibrationAppliesToGesture(
        dragEnabled: Boolean,
        releasePickEnabled: Boolean,
    ): Boolean = dragEnabled || releasePickEnabled
}
