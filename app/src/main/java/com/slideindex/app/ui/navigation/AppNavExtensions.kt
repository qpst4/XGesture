package com.slideindex.app.ui.navigation

import top.yukonga.miuix.kmp.nav.core.NavBackStack
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.FloatingPointerEdgeSide

fun PanelSide.toNavSide(): String = when (this) {
    PanelSide.LEFT -> "LEFT"
    PanelSide.RIGHT -> "RIGHT"
    PanelSide.BOTTOM -> "BOTTOM"
    PanelSide.TOP -> "TOP"
}

fun String.toPanelSide(): PanelSide = when (this) {
    "LEFT" -> PanelSide.LEFT
    "RIGHT" -> PanelSide.RIGHT
    "BOTTOM" -> PanelSide.BOTTOM
    "TOP" -> PanelSide.TOP
    else -> PanelSide.LEFT
}

fun FloatingPointerEdgeSide.toNavSide(): String = name

fun String.toFloatingPointerEdgeSide(): FloatingPointerEdgeSide =
    runCatching { FloatingPointerEdgeSide.valueOf(this) }.getOrDefault(FloatingPointerEdgeSide.TOP)

fun NavBackStack.navigate(key: AppNavKey) {
    if (key !in this) {
        add(key)
    }
}

fun NavBackStack.pop() {
    if (size > 1) {
        removeLastOrNull()
    }
}

fun NavBackStack.popUntil(predicate: (AppNavKey) -> Boolean) {
    while (size > 1 && !predicate(last() as? AppNavKey ?: return)) {
        removeAt(lastIndex)
    }
}

fun NavBackStack.navigateBackTo(key: AppNavKey) {
    if (key !in this) return
    while (size > 1 && last() != key) {
        removeAt(lastIndex)
    }
}

fun NavBackStack.replaceRoot(key: AppNavKey) {
    clear()
    add(key)
}

fun NavBackStack.currentAppNavKey(): AppNavKey? = lastOrNull() as? AppNavKey
