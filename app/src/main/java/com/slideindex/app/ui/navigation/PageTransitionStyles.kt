package com.slideindex.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.slideindex.app.settings.PageTransitionStyle
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 一套转场所需的 `NavDisplay` 参数；样式切换只换这一份。 */
data class PageTransitionSpec(
    val transition: NavTransition,
    val effects: NavDisplayEffects,
)

/**
 * 按设置解析当前转场。
 *
 * - [PageTransitionStyle.MIUIX]：与改造前完全一致（默认滑入 + 系统圆角裁剪 + 默认 0.5 变暗）。
 * - [PageTransitionStyle.CARD]：AOSP 卡片动画。圆角裁剪必须裁四边（[NavCornerClipMode.All]），
 *   平台圆角为 0 时兜底 32dp（否则移动中是一块直角卡片）；同时铺 `surface` 背板，
 *   缩放时露出的才是页面底色而不是透明。
 */
@Composable
fun rememberPageTransitionSpec(styleId: Int): PageTransitionSpec {
    val systemCornerRadius = rememberNavSystemCornerRadius()
    val surface = MiuixTheme.colorScheme.surface
    val isDark = LocalAppDarkTheme.current
    return remember(styleId, systemCornerRadius, surface, isDark) {
        when (PageTransitionStyle.fromId(styleId)) {
            PageTransitionStyle.MIUIX -> PageTransitionSpec(
                transition = NavTransitions.MiuixDefault,
                effects = NavDisplayEffects(cornerClipRadius = systemCornerRadius),
            )

            PageTransitionStyle.CARD -> PageTransitionSpec(
                transition = CrossActivityTransition,
                effects = NavDisplayEffects(
                    enableCornerClip = true,
                    cornerClipRadius = if (systemCornerRadius > 0.dp) systemCornerRadius else 32.dp,
                    cornerClipMode = NavCornerClipMode.All,
                    // 与示例同口径：卡片动画下浅色 0.2、深色 0.8。
                    dimAmount = if (isDark) 0.8f else 0.2f,
                    blockInputDuringTransition = false,
                    backdropColor = surface,
                ),
            )
        }
    }
}
