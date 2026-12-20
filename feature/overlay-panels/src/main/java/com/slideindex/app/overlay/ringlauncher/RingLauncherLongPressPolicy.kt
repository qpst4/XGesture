package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.launcher.QuickLauncherItemType

/**
 * 圆环里只有应用和快捷方式支持「长按切换全屏/小窗」。
 *
 * 内置动作、组合动作、手势宏、微件组件等没有小窗语义，不能显示长按进度、
 * "-小窗/-全屏"后缀或画中画角标。
 */
internal fun ringLauncherLongPressLaunchEligible(type: QuickLauncherItemType): Boolean =
    type == QuickLauncherItemType.APP || type == QuickLauncherItemType.SHORTCUT
