package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏与内容之间的统一间距。
 *
 * miuix 的顶栏只保证大标题下方 4dp（`TopAppBarDefaults.LargeTitleBottomPadding`），
 * 其余留白由页面负责。这里把参考项目里的两个约定集中成常量，避免各页各写一套：
 * - miuix 示例 `GlassPage`、Mishka `ProviderScreen` 的 tab 行都是 6dp / 12dp；
 * - Mishka 各列表页在标题下固定放一个 12dp 的顶部 spacer，避免第一张卡贴住标题。
 */
object MiuixTopBarContentDefaults {
    /** 大标题下方 4dp 之后，再给 bottomContent 里的行留的间距。 */
    val RowTopPadding = 6.dp

    /** bottomContent 里的行与其下内容之间的间距。 */
    val RowBottomPadding = 12.dp

    /** 顶栏与列表第一张卡之间的间距（miuix 之外额外补的部分）。 */
    val ContentTopPadding = 12.dp
}

/** 卡片之间的间距（miuix About 页、Mishka 备份页都是 12dp）。 */
object MiuixCardSpacing {
    /** 卡片底部外边距：一张卡的底 → 下一张卡的顶。 */
    val BetweenCards = 12.dp
}

/**
 * 段标题的上下间距。
 *
 * 卡与卡之间的间距由 [MiuixCardSpacing.BetweenCards] 负责（卡片底部 12dp），
 * `SmallTitle` 自带上下 8dp，合起来就是「卡 → 标题 20dp、标题 → 卡 8dp」。
 * 这里额外加值会叠加，默认 0。
 */
object MiuixSectionSpacing {
    /** 上一块内容 → 段标题。卡片已经带 [MiuixCardSpacing.BetweenCards] 的底距，这里不再叠加。 */
    val GapAbove = 0.dp

    /** 段标题 → 下一张卡（由 `SmallTitle` 自带的 insideMargin 提供，仅作文档）。 */
    val GapBelow = 8.dp
}

/** 统一段标题：自带 [MiuixSectionSpacing.GapAbove] 的上间距，其余样式与 `SmallTitle` 一致。 */
@Composable
fun MiuixSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color? = null,
    gapAbove: Dp = MiuixSectionSpacing.GapAbove,
) {
    SmallTitle(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = gapAbove),
        textColor = textColor ?: MiuixTheme.colorScheme.onBackgroundVariant,
    )
}

/**
 * [top.yukonga.miuix.kmp.basic.Scaffold] 的 `bottomContent` 里放 tab 行 / 分段行时的标准边距。
 *
 * 水平边距默认 12dp；如果行组件自己已经带水平内边距（如 `MiuixGlassSegmentedTabRow`），
 * 传 `horizontalPadding = 0.dp` 避免叠成 24dp。
 */
@Composable
fun MiuixTabRowBottomContent(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp,
    /** 顶栏第二行（如分类 tab 行）传 0：上一行的 bottom 已经提供了间距。 */
    topPadding: Dp = MiuixTopBarContentDefaults.RowTopPadding,
    /** 两行叠放时中间那行用 8dp；最后一行用默认 12dp。 */
    bottomPadding: Dp = MiuixTopBarContentDefaults.RowBottomPadding,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.padding(
            start = horizontalPadding,
            end = horizontalPadding,
            top = topPadding,
            bottom = bottomPadding,
        ),
    ) {
        content()
    }
}
