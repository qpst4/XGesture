package com.slideindex.app.overlay.pickresult

/**
 * 复制的触发通道。
 *
 * 接线（动作条 / 选中文本工具条）只报告"哪个手势触发了复制"；
 * "复制后收不收面板"集中在 sink（FloatBallPickResultPanel）按设置判定：
 * 点击 = 随「复制后自动收起面板」开关，长按 = 镜像，选中文本复制 = 恒保留。
 */
enum class CopyTrigger {
    /** 复制按钮点击。 */
    Click,

    /** 复制按钮长按。 */
    LongPress,

    /** 选中文本工具条的复制（恒保留面板，不随开关翻转）。 */
    SelectionCopy,
}