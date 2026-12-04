package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.slideindex.app.R
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BookCourseSchedule
import top.yukonga.miuix.kmp.icon.symbol.Desktop
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 底栏图标：除了「晃动」是自绘线稿，另外三个统一用 miuix 图标库里的可变符号。
 *
 * - 首页：`Desktop`
 * - 库：`BookCourseSchedule`
 * - 扩展：`GridView`
 *
 * `GlassNavigationItem` 只收 `ImageVector`，所以这里用 `VariableSymbol.toImageVector()` 物化；
 * miuix 符号没有 Material Symbols 的 FILL 轴，选中态改用**字重**表达（选中 450、未选中 350）。
 */
@Composable
fun miuixNavIcon(
    destination: MainBottomNavDestination,
    selected: Boolean = false,
): ImageVector = when (destination) {
    MainBottomNavDestination.Home -> miuixSymbolVector(MiuixIcons.Symbol.Desktop, selected)
    MainBottomNavDestination.Shake -> ImageVector.vectorResource(
        if (selected) R.drawable.ic_nav_shake else R.drawable.ic_nav_shake_outlined,
    )
    MainBottomNavDestination.Library -> miuixSymbolVector(MiuixIcons.Symbol.BookCourseSchedule, selected)
    MainBottomNavDestination.Extension -> miuixSymbolVector(MiuixIcons.Symbol.GridView, selected)
}

@Composable
private fun miuixSymbolVector(symbol: VariableSymbol, selected: Boolean): ImageVector =
    remember(symbol, selected) {
        symbol.toImageVector(weight = if (selected) SelectedWeight else UnselectedWeight)
    }

private const val SelectedWeight = 450f
private const val UnselectedWeight = 350f
