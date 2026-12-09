package com.slideindex.app.message

import android.content.Context

/**
 * 打开「通知聚合」浮窗，由 :app 实现。
 *
 * 浮窗宿主在 :app，`feature:message` 不能反向依赖，所以走端口。没有悬浮窗权限等导致浮窗打不开时，
 * 由实现方自己兜底（打开 App 内通知历史页 / 提示），返回值只表示「动作已受理」，不代表浮窗已经显示。
 */
interface MessageNotificationCenterPort {
    fun openNotificationCenter(context: Context): Boolean
}
