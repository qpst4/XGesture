package com.slideindex.app.settings

/**
 * 「上一个应用程序」动作的切换方式。
 *
 * - [AUTO]：有 Shizuku / root 时按任务栈切换（与 OHO+ 一致：任务被划掉就顺延到下一个），
 *   没有特权时退回按包名重新启动；
 * - [TASK]：只走任务级切换；没有特权时提示用户，不静默改成「重新打开」；
 * - [RELAUNCH]：保持旧行为，按包名历史重新启动应用。
 */
enum class PreviousAppMode(val id: Int) {
    AUTO(0),
    TASK(1),
    RELAUNCH(2);

    companion object {
        fun fromId(id: Int): PreviousAppMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}
