package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.TabRowColors
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全 app 统一的**玻璃分段 Tab 条**（OS4 分段胶囊）。
 *
 * 这是「选择操作类型」页那套 tab 的唯一实现，之前被抄在
 * `AppPickerTabRow`、`ActionCenterScreen`、`GlobalIconLibraryScreen`、
 * `NotificationHistoryFilterBar` 四处，现在收口到这里。
 *
 * 三种走法，按优先级：
 * - **`scrollable = true`**（tab 可能多到放不下、需要横向滚动）
 *   → [MiuixTabRowWithContour] 透明轮廓行（内部是 `LazyRow`：按最长 tab 文案保证最小宽度、
 *   溢出横向滚动、选中居中）。
 *   有栏级背板时用半透明胶囊轨道（`surfaceContainer` 0.7，见 `GlassTopBarTrackAlpha`），无背板时用实底轮廓。
 * - **有背板**（[LocalMiuixScreenBackdrop] 非空）且 `scrollable = false`
 *   → `GlassSegmentedTabRow`；玻璃材质透明度由 [LocalMiuixContentUnderBar] 驱动：
 *   内容还没滚到栏下时 `surfaceAlpha = 0`（纯分段、无玻璃底），滚到栏下才升起玻璃 ——
 *   这是 miuix 示例 `GlassPage` 的做法，也是我们四处的既定行为。
 * - **无背板**（模糊不可用 / 纯不透明页面）
 *   → 回退 [MiuixTabRowWithContour] 轮廓 tab，保证任何设备都不崩、不空白。
 *
 * 注意：**不要**把页面录制的背板直接塞给整条 `GlassTabRow` —— 那条 Tab 行若处在
 * 被录制的画面里，会自采样导致渲染树无限嵌套（HWUI 爆栈闪退）。本组件用
 * `GlassSegmentedTabRow` + `surfaceAlpha` 的门控，不会出现该问题。
 */
@Composable
fun MiuixGlassSegmentedTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    contentHorizontalPadding: Dp = 0.dp,
    verticalPadding: Dp = 4.dp,
    contourHost: MiuixTabRowContourHost = MiuixTabRowContourHost.AppScaffold,
    colors: TabRowColors = miuixTabRowContourColors(contourHost),
    /** false = 强制走轮廓 tab（个别要求完全不透明的页面用）。 */
    glass: Boolean = true,
    /**
     * true = 内容溢出时横向滚动。
     *
     * 玻璃分段行是等宽布局（每个 tab `weight(1f)`），放不下时只会把文字挤成省略号，
     * 不会滚；basic 的 `TabRowWithContour` 内部是 `LazyRow`，能滚、选中项还会自动居中，
     * 但它是纯色轮廓行。开启后放弃玻璃胶囊，改走轮廓 tab：
     * 有栏级背板时用半透明胶囊轨道（既能看到胶囊，又保留一点栏的模糊），无背板时退回实底轮廓。
     * 可滚模式下按当前所有 tab 文案的加粗宽度动态计算最小 tab 宽度，避免中文长标题被截断。
     */
    scrollable: Boolean = false,
    /** 轮廓行高度（只有 [scrollable] 路径用；玻璃分段路径走它自己的 `height`）。 */
    height: Dp = TabRowDefaults.TabRowWithContourHeight,
    /**
     * 轮廓行选中块圆角（只有 [scrollable] 路径用）。外层轨道 = 它 + 5dp。
     * 想要胶囊：`cornerRadius = (height - 10.dp) / 2`。
     */
    cornerRadius: Dp = TabRowDefaults.TabRowWithContourCornerRadius,
    /** 可滚模式按最长 tab 文案自适应；显式传入时覆盖该计算。 */
    minWidth: Dp? = null,
    maxWidth: Dp? = null,
) {
    // 只用「栏级」背板（由 MiuixScaffold 录制、不含栏本身）。
    // **不能**退回 LocalMiuixPageBackdrop：那是整页录制，包含本 Tab 行自己，
    // 采样到自身会让 HWUI 渲染树无限嵌套直接爆栈（OCR 模型页闪退就是这个）。
    // 拿不到栏级背板时一律走轮廓 tab 兜底。
    val backdrop = LocalMiuixScreenBackdrop.current
    // 只有「有玻璃栏 + 页面仍要玻璃」时才透出栏的模糊；否则轮廓行用实底。
    val onGlassBar = backdrop != null && glass
    // Miuix 的 TabRowWithContour 默认 minWidth=62dp：九个中文 tab 会被挤成等比窄条并省略。
    // 它本身就是 LazyRow，把最小宽度提到最长文案的实测宽度（加一点左右留白）即可完整显示并横滑。
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val tabTextStyle = MiuixTheme.textStyles.body2
    val fittedMinWidth = remember(tabs, textMeasurer, tabTextStyle, density, scrollable) {
        if (!scrollable) {
            TabRowDefaults.TabRowWithContourMinWidth
        } else {
            val widestText = tabs.maxOfOrNull { text ->
                textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = tabTextStyle.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false,
                ).size.width
            } ?: 0
            with(density) {
                (widestText.toDp() + 16.dp).coerceAtLeast(TabRowDefaults.TabRowWithContourMinWidth)
            }
        }
    }
    val resolvedMinWidth = minWidth ?: fittedMinWidth
    val resolvedMaxWidth = maxWidth ?: maxOf(resolvedMinWidth, TabRowDefaults.TabRowWithContourMaxWidth)
    if (!scrollable && glass && backdrop != null) {
        GlassSegmentedTabRow(
            tabs = tabs,
            selectedIndex = selectedTabIndex,
            onSelect = onTabSelected,
            backdrop = backdrop,
            surfaceAlpha = if (LocalMiuixContentUnderBar.current.value) 1f else 0f,
            selectedContentColor = MiuixTheme.colorScheme.primary,
            contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = modifier.padding(
                horizontal = contentHorizontalPadding,
                vertical = verticalPadding,
            ),
        )
        return
    }
    MiuixTabRowWithContour(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        modifier = modifier,
        listState = listState,
        contentHorizontalPadding = contentHorizontalPadding,
        verticalPadding = verticalPadding,
        contourHost = contourHost,
        // 玻璃栏上用半透明胶囊轨道，而不是实底，避免把顶栏的实时模糊整片盖掉。
        colors = if (onGlassBar) {
            miuixTabRowContourColors(MiuixTabRowContourHost.GlassTopBar)
        } else {
            colors
        },
        height = height,
        cornerRadius = cornerRadius,
        minWidth = resolvedMinWidth,
        maxWidth = resolvedMaxWidth,
    )
}
