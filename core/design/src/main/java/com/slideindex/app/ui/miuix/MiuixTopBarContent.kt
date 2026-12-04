package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
