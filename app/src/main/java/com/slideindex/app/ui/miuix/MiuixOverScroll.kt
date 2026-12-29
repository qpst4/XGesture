package com.slideindex.app.ui.miuix

/**
 * Portions derived from Mishka (https://github.com/YuKongA/Mishka)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 当前 [MiuixListScaffold] 的 [ScrollBehavior]，供 `body` 槽里的内层列表复用弹性越界与触感。 */
val LocalMiuixScrollBehavior = staticCompositionLocalOf<ScrollBehavior?> { null }

/** 给 `HorizontalPager` 内层 `LazyColumn` 补齐与 [MiuixListScaffold] 一致的触感与弹性越界。 */
@Composable
fun Modifier.miuixPagerListScroll(): Modifier {
    val scrollBehavior = LocalMiuixScrollBehavior.current
    val base = this.scrollEndHaptic()
    return if (scrollBehavior != null) base.miuixOverScrollVertical(scrollBehavior) else base
}

/**
 * 带顶栏材质回写的弹性越界：miuix 0.9.5 要求把 overscroll 位移写到
 * `TopAppBarState.overscrollOffset`，否则短内容页面（滚不动）上滑时顶栏材质/按钮胶囊不会出现。
 *
 * 与 Mishka `AdaptiveTopAppBar.kt:156` 的 `overScrollVertical(scrollBehavior)` 同一做法。
 */
@Composable
fun Modifier.miuixOverScrollVertical(scrollBehavior: ScrollBehavior): Modifier {
    val state = scrollBehavior.state
    val onOffsetChanged: (Float) -> Unit = remember(state) { { state.overscrollOffset = it } }
    return overScrollVertical(onOffsetChanged = onOffsetChanged)
}
