package com.slideindex.app.ui.miuix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.SymbolIcon
import com.slideindex.app.ui.miuix.at
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.LocalContentColor

/**
 * miuix 0.9.5-rc03 起图标体系从 `ImageVector` 换成可变字重的 [VariableSymbol]：
 * `MiuixIcons.Symbol.Ok.at(430f)` 这类"每个字重一份 ImageVector"的写法没有了，只剩
 * `MiuixIcons.Symbol.Ok` 一个字形 + `weight`（`150f..700f`）参数。
 *
 * 这里把"字形 + 字重"打包成一个值，避免每个调用点各写一遍 `rememberSymbolPainter`，
 * 也让数据类/组件参数能从 `ImageVector` 平滑换成符号（[SymbolIcon]）。
 *
 * 字重对应关系（旧 -> 新）：`Light 250 / Normal 305 / Regular 330 / Medium 430 / Demibold 500`，
 * 见 [SymbolWeights]。旧代码里的 `MiuixIcons.Symbol.Medium.at(330f).*` 统一按 [SymbolWeights.Medium] 迁移。
 */
@Immutable
data class SymbolIcon(
    val symbol: VariableSymbol,
    val weight: Float = SymbolWeights.Regular,
)

/** `MiuixIcons.Symbol.Ok.at(SymbolWeights.Medium)` 这样的读法，比再包一层构造器短。 */
fun VariableSymbol.at(weight: Float): SymbolIcon = SymbolIcon(this, weight)

/**
 * 用 miuix 变量符号画一个图标。
 *
 * 默认 `tint` 取 miuix 主题的 `LocalContentColor`，与 miuix 自带 `Icon` 的默认值一致，
 * 所以从 `Icon(imageVector = ...)` 迁过来时颜色不会变。
 */
@Composable
fun MiuixSymbolIcon(
    icon: SymbolIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = rememberSymbolPainter(icon.symbol, icon.weight),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}
