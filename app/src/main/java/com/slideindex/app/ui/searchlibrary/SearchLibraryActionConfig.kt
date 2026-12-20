package com.slideindex.app.ui.searchlibrary

import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionTestKind
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.ui.navigation.actionSettingsRoute
import com.slideindex.app.ui.picker.hasInlineDetailSettings

/**
 * 一条库动作的「打开配置」应该落到哪里。
 *
 * 搜索面板与圆环共用。之前所有动作都被塞给只支持快速启动器/快捷轮盘参数页的
 * `ActionConfigActivity`，冰箱、侧边栏、放大镜等动作点下去会把自己立刻 finish 掉。
 */
internal sealed interface SearchLibraryActionConfigTarget {
    data object None : SearchLibraryActionConfigTarget

    /** 快速启动器 / 快捷轮盘的参数页（`ActionConfigActivity`）。 */
    data object Params : SearchLibraryActionConfigTarget

    /** 有独立设置页的动作，直接跳到对应设置页。 */
    data class SettingsPage(val route: AppNavKey) : SearchLibraryActionConfigTarget

    /** 没有独立设置页、在动作详情页里展开内联配置的动作。 */
    data object ActionDetail : SearchLibraryActionConfigTarget
}

internal fun searchLibraryActionConfigTarget(type: GestureActionType): SearchLibraryActionConfigTarget {
    if (type == GestureActionType.QUICK_LAUNCHER || type == GestureActionType.QUICK_WHEEL) {
        return SearchLibraryActionConfigTarget.Params
    }
    actionSettingsRoute(type)?.let { route ->
        return SearchLibraryActionConfigTarget.SettingsPage(route)
    }
    val testKind = ActionCenterCatalog.entryOf(type)?.testKind
    val hasDetailForm = testKind == ActionTestKind.OPEN_LINK ||
        testKind == ActionTestKind.SHELL ||
        testKind == ActionTestKind.KEY ||
        testKind == ActionTestKind.REMIND
    return if (type.hasInlineDetailSettings || hasDetailForm) {
        SearchLibraryActionConfigTarget.ActionDetail
    } else {
        SearchLibraryActionConfigTarget.None
    }
}
