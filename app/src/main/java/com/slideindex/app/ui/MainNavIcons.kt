package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.slideindex.app.R
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.All
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.BookCourseSchedule
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Home
import top.yukonga.miuix.kmp.icon.symbol.HomeFill
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 底栏图标：除了「晃动」是自绘线稿，另外三个统一用 miuix 图标库里的可变符号。
 *
 * - 首页：`Home`（选中 `HomeFill`）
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
    MainBottomNavDestination.Home ->
        miuixSymbolVector(if (selected) MiuixIcons.Symbol.HomeFill else MiuixIcons.Symbol.Home)
    MainBottomNavDestination.Shake -> ImageVector.vectorResource(
        if (selected) R.drawable.ic_nav_shake else R.drawable.ic_nav_shake_outlined,
    )
    MainBottomNavDestination.Library ->
        miuixSymbolVector(if (selected) MiuixIcons.Symbol.Book else MiuixIcons.Symbol.BookCourseSchedule)
    MainBottomNavDestination.Extension ->
        miuixSymbolVector(if (selected) MiuixIcons.Symbol.All else MiuixIcons.Symbol.GridView)
}

@Composable
private fun miuixSymbolVector(symbol: VariableSymbol): ImageVector =
    remember(symbol) { symbol.toImageVector(weight = NavIconWeight) }

/** 与改造前 Material Symbols 生成时用的字重保持一致。 */
private const val NavIconWeight = 350f
