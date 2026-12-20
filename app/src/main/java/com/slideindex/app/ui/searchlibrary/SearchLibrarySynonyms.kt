// i18n-ignore-file: 本文件的汉字是搜索同义词数据表（仅用于匹配），不是 UI 文案。

package com.slideindex.app.ui.searchlibrary

import com.slideindex.app.gesture.GestureActionType

/**
 * 动作的口语别名（同义词）。
 *
 * 为什么需要：结果里的标题是**动作本名**（例如「屏幕录制」），但用户常按口语搜「录屏」；
 * 纯首字母匹配救不了这种情况（录屏 = lp，屏幕录制 = pmzz）。这里补一层人工同义词，
 * 但只作为**中文原文**检索目标，不生成首字母——所以「截屏」不会因为
 * 同义词「截图」被 JT 搜出来。
 */
object SearchLibrarySynonyms {

    private val map: Map<GestureActionType, List<String>> = mapOf(
        GestureActionType.SCREEN_RECORD to listOf("录屏", "录像", "屏幕录像"),
        GestureActionType.SCREENSHOT to listOf("截图", "截屏", "屏幕截图"),
        GestureActionType.SMART_SCREENSHOT to listOf("智能截图", "截屏"),
        GestureActionType.FULLSCREEN_SCREENSHOT_PICK to listOf("全屏截图", "截图"),
        GestureActionType.REGIONAL_SCREENSHOT_PICK to listOf("区域截图", "长截图", "截图"),
        GestureActionType.BACK to listOf("返回", "后退"),
        GestureActionType.HOME to listOf("桌面", "主屏", "回桌面"),
        GestureActionType.RECENTS to listOf("最近任务", "多任务", "后台"),
        GestureActionType.OPEN_NOTIFICATIONS to listOf("通知栏", "下拉通知", "通知"),
        GestureActionType.TOGGLE_DND to listOf("免打扰", "勿扰"),
        GestureActionType.FLASHLIGHT to listOf("手电筒", "闪光灯"),
        GestureActionType.LOCK_SCREEN to listOf("锁屏", "息屏"),
        GestureActionType.SCREEN_OFF_KEEP_AWAKE to listOf("息屏", "常亮"),
        GestureActionType.OPEN_CLIPBOARD_PANEL to listOf("剪贴板", "剪贴"),
        GestureActionType.PREVIOUS_APP to listOf("上个应用", "切回上个应用"),
        GestureActionType.TASK_SWITCHER to listOf("任务切换", "多任务"),
        GestureActionType.QUICK_LAUNCHER to listOf("启动器", "快捷启动"),
        GestureActionType.QUICK_WHEEL to listOf("轮盘", "快捷轮盘"),
        GestureActionType.APP_RING_LAUNCHER to listOf("圆环", "圆环启动器"),
        GestureActionType.SEARCH_PANEL to listOf("搜索面板", "全局搜索"),
        GestureActionType.SCREEN_TRANSLATE to listOf("翻译", "屏幕翻译"),
        GestureActionType.CIRCLE_TO_SEARCH to listOf(
            "圈选",
            "谷歌搜索",
            "circle to search",
            "google",
            "micts",
        ),
    )

    fun keywords(type: GestureActionType): List<String> = map[type].orEmpty()
}
