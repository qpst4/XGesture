package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.slideindex.app.ui.LocalMainNavContentStartInset
import com.slideindex.app.ui.mainNavStartInset
import com.slideindex.app.ui.LocalMainNavTitleAlpha
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop

/**
 * 非懒加载的 Miuix 子页骨架：顶栏/毛玻璃/insets 与 [MiuixSettingsScreenScaffold] 同一套，
 * 但内容区交给调用方自己布局（网格、分页、Canvas 这类塞不进 `LazyColumn` 的内容）。
 *
 * 主要用于「添加条目」这类既有整页、又有可滚动网格/列表的页面，避免它们各写一套
 * `Material3.Surface` + 手写状态栏 padding 的假页面壳。
 */
@Composable
fun MiuixContentScaffold(
    title: String,
    modifier: Modifier = Modifier,
    pageHint: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val barBackdrop = rememberMiuixBlurBackdrop()
    PublishPageBackdrop(barBackdrop)
    // 让顶栏 actions 与内容区的玻璃浮层都能取到页面背板（玻璃菜单采样用）。
    CompositionLocalProvider(
        LocalMiuixScreenBackdrop provides barBackdrop,
        LocalMiuixPageBackdrop provides (LocalMiuixPageBackdrop.current ?: barBackdrop),
    ) {
        Scaffold(
        contentWindowInsets = MiuixScaffoldContentWindowInsets,
            modifier = modifier
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .imePadding(),
            topBar = {
                MiuixGlassTopBar(
                    title = title,
                    scrollBehavior = scrollBehavior,
                    backdrop = barBackdrop,
                    navigationIcon = {
                        if (onBack != null) MiuixGlassBackNavigationIcon(onBack)
                    },
                    actions = actions,
                    bottomContent = bottomContent,
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // layerBackdrop 必须先于 padding：录整屏，弹窗在后段采样。
                    .then(barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                    .padding(innerPadding)
                    .horizontalCutoutPadding(),
            ) {
                if (pageHint != null) {
                    SettingsPageHintCard(pageHint)
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    content = content,
                )
            }
        }
    }
}

/**
 * [MiuixContentScaffold] 的「内容画到顶栏下面」版本，用于预览图、Canvas 这类本身就占满整屏的页面。
 *
 * 与 [MiuixContentScaffold] 的差别只有两点：
 * - 内容不再被 `innerPadding` 整体下移，而是把 insets 交给调用方，自己决定哪些内容留在栏下、
 *   哪些内容滚到栏下（顶栏毛玻璃就靠这部分采样）；
 * - 内容层挂上 `layerBackdrop`，顶栏的 [MiuixGlassTopBar] 才有可采样的图层。
 *
 * 调用方通常把 `padding.calculateTopPadding()` 作为**滚动内容**的顶部留白：静止时图片从顶栏下方
 * 开始，向上滚动后图片进入栏下，毛玻璃才真正出现。
 */
@Composable
fun MiuixContentScaffoldUnderBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val barBackdrop = rememberMiuixBlurBackdrop()
    PublishPageBackdrop(barBackdrop)
    CompositionLocalProvider(
        LocalMiuixScreenBackdrop provides barBackdrop,
        // 同一层内容也作为整页背板：玻璃确认框（MiuixConfirmDialog）据此走
        // GlassDialog，而不是回退成不透明的 WindowDialog。
        LocalMiuixPageBackdrop provides (LocalMiuixPageBackdrop.current ?: barBackdrop),
    ) {
        Scaffold(
            contentWindowInsets = MiuixScaffoldContentWindowInsets,
            modifier = modifier
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .imePadding(),
            topBar = {
                MiuixGlassTopBar(
                    title = title,
                    scrollBehavior = scrollBehavior,
                    backdrop = barBackdrop,
                    // 页面内容始终铺到栏下：材质常驻，滚动时直接采样图片。
                    contentUnderBar = true,
                    navigationIcon = {
                        if (onBack != null) MiuixGlassBackNavigationIcon(onBack)
                    },
                    actions = actions,
                    bottomContent = bottomContent,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // layerBackdrop 必须先于 cutout padding，否则刘海/横屏会缩窄采样层。
                    .then(barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                    .horizontalCutoutPadding(),
            ) {
                content(innerPadding)
            }
        }
    }
}
