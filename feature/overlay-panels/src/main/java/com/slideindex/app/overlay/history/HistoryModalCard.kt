package com.slideindex.app.overlay.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop

/** 居中浮窗的圆角（设计稿 `.composer` / `.editbar`：`--r-2xl`）。 */
val HistoryModalCornerRadius: Dp = 28.dp

/** 居中浮窗的投影（设计稿 `0 18px 40px -18px`）。 */
val HistoryModalShadowElevation: Dp = 18.dp

/** 居中浮窗的内边距（设计稿 `padding: 26px 26px 22px`）。 */
val HistoryModalPadding: PaddingValues =
    PaddingValues(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 22.dp)

/**
 * 闪念面板里**四块居中浮窗**（记一条 / 标签管理 / 提醒选择器 / 就地编辑条）**唯一**的卡面实现。
 *
 * 抽出来的原因：四块浮窗在 plan 里被要求"长得一样"，而卡面现在有**两种材质**（实心 / 磨砂），
 * 材质再各写一份必然会漂移。改材质只应该改这里。
 *
 * ## 两种材质的区别
 * - [frosted] = false：`glassSolid` 不透明白板（模糊关闭 / 仅背景模式）。
 * - [frosted] = true：外层铺半透明 `glassFill`，上面再垫 `LocalFrostedGlassBackdrop` 的真·区域模糊 +
 *   微光（仅面板 / 全部模式）。磨砂生效时 fill 被 backdrop 盖住，观感看 backdrop 的 tint；
 *   磨砂不可用（总开关关 / 系统关跨窗模糊 / 隐藏 API 被拒）时 backdrop 要么自己铺
 *   [theme.glassSolidTop] 实色、要么整层不画 —— 后一种情况由那层 `glassFill` 兜住，
 *   所以卡片**永远不会**塌成透明。
 *
 * ⚠️ 顺序是**底色 → backdrop → 内容**（Box 的 background 先画、子节点后画）：这与面板本体
 * （`HistoryPanelScreen` 那个 `.background(...)` + `LocalFrostedGlassBackdrop`）同一套，别把
 * backdrop 放到后面，否则它会把内容和描边一起盖掉。
 *
 * ⚠️ 区域模糊只能糊"**窗口背后**"的像素：面板内的浮窗与面板列表在同一个窗口里，透出来的是被糊掉的
 * 桌面而不是被糊掉的列表 —— 这是系统 API 的边界，不是 bug。
 */
@Composable
fun HistoryModalCard(
    frosted: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = HistoryModalPadding,
    shadowElevation: Dp = HistoryModalShadowElevation,
    drawBorder: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = historyTheme()
    val shape = RoundedCornerShape(HistoryModalCornerRadius)
    val cornerPx = with(LocalDensity.current) { HistoryModalCornerRadius.toPx() }

    Box(
        modifier = modifier
            .then(
                if (shadowElevation > 0.dp) Modifier.shadow(shadowElevation, shape) else Modifier,
            )
            .clip(shape)
            // 底色铺在外层（**在 backdrop 之下**）：
            // - 磨砂生效时它被 backdrop 整块盖住，观感由 backdrop 的 tint 决定（与面板本体同一套）；
            // - 磨砂不可用（总开关关 / 系统关跨窗模糊）时 backdrop 可能**整层都不画**，
            //   这时靠这层半透明 fill 兜住，卡片不会塌成透明的。
            // ⚠️ 别把这层挪到 Column 上：那样磨砂生效时会把 blur 盖掉（半透明 fill 也挡不住）。
            .background(if (frosted) theme.glassFill else theme.glassSolid),
    ) {
        if (frosted) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = cornerPx,
                drawBorder = false,
                solidFallbackColor = theme.glassSolidTop.toArgb(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 卡片本体吃点击：不然点在卡片空白处会穿到"点空白关闭"的遮罩上（§0.16.9）。
                .historyConsumeTaps()
                .then(
                    if (drawBorder) Modifier.border(1.dp, theme.glassBorder, shape) else Modifier,
                )
                .padding(contentPadding),
            content = content,
        )
    }
}
