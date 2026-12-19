package com.slideindex.app.overlay.dragdrop

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Translate
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 流转栏内置动作使用的 miuix 符号图标。
 * 与 GestureActionOutlinedIcons 保持同一字重（Normal）和 24dp 尺寸。
 */
internal object DragFlowIcons {
    val Share: ImageVector by lazy {
        MiuixIcons.Symbol.Share.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
    }
    val Translate: ImageVector by lazy {
        MiuixIcons.Symbol.Translate.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
    }
    val Pin: ImageVector by lazy {
        MiuixIcons.Symbol.Pin.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
    }
    val Copy: ImageVector by lazy {
        MiuixIcons.Symbol.Copy.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
    }
    val Search: ImageVector by lazy {
        MiuixIcons.Symbol.Search.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp)
    }
}
