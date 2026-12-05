package com.slideindex.app.ui.picker

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.ui.miuix.MiuixTabRowContourHost
import com.slideindex.app.ui.miuix.MiuixGlassSegmentedTabRow
import top.yukonga.miuix.kmp.basic.TabRowColors
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import com.slideindex.app.ui.miuix.miuixTabRowContourColors

/**
 * 挑应用页面统一的 tab 条（动作 / 应用程序 / 快捷方式 / 小组件 的任意子集）。
 *
 * 六个容器（手势动作、快捷启动器悬浮版/全屏版、蜂窝、小组件面板、展开面板）原本各写一遍
 * `MiuixTabRowWithContour`，样式与间距容易漂移；统一到这里后，改样式只需要改一处。
 *
 * 各页面**内容**仍然自己实现：小组件面板有「小组件」页、展开面板有槽位专属操作、
 * 动作页有窗口模式弹窗——这些不是同一张列表能覆盖的，所以只收口 tab 条本身。
 *
 * 有背板时用 OS4 玻璃分段 tab（与「通知滤盒」「图标库」一致）：内容滚到栏下才升起玻璃，
 * 空列表/未滚动退回纯色；选中项用主题主色。没有背板（模糊不可用）时回退轮廓 tab。
 */
@Composable
fun AppPickerTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    // 宿主容器（顶栏搜索区 / 悬浮面板 / 展开面板）已经提供 12dp 水平留白，
    // 这里默认 0，避免再叠一层把 tab 槽缩进 24dp。
    contentHorizontalPadding: Dp = 0.dp,
    verticalPadding: Dp = 4.dp,
    contourHost: MiuixTabRowContourHost = MiuixTabRowContourHost.AppScaffold,
    colors: TabRowColors = miuixTabRowContourColors(contourHost),
    /** false = 强制走轮廓 tab（个别要求完全不透明的页面用）。 */
    glass: Boolean = true,
    /**
     * true = 内容溢出时横向滚动（玻璃分段行是等宽布局，放不下只会把字挤成省略号，不会滚）。
     * 开启后放弃玻璃胶囊，改走轮廓 tab：有玻璃栏时用半透明胶囊轨道，既能看到胶囊又保留一点模糊。
     */
    scrollable: Boolean = false,
    /** 轮廓行高度（只有 [scrollable] 路径用）。 */
    height: Dp = TabRowDefaults.TabRowWithContourHeight,
    /** 轮廓行选中块圆角（只有 [scrollable] 路径用）；胶囊 = (height - 10dp) / 2。 */
    cornerRadius: Dp = TabRowDefaults.TabRowWithContourCornerRadius,
) {
    MiuixGlassSegmentedTabRow(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        modifier = modifier,
        listState = listState,
        contentHorizontalPadding = contentHorizontalPadding,
        verticalPadding = verticalPadding,
        contourHost = contourHost,
        colors = colors,
        glass = glass,
        scrollable = scrollable,
        height = height,
        cornerRadius = cornerRadius,
    )
}
