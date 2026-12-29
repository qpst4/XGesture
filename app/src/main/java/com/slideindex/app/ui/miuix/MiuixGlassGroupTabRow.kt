package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow

/**
 * 顶栏第二行：可滚动的分类 tab（动作列表 / 启动器添加页的分类切换用）。
 *
 * 只能在顶栏的 `bottomContent` 里用：拿到的是栏级背板；放进列表会自采样导致 HWUI 递归闪退。
 *
 * ⚠️ **拿不到背板时必须画出兜底行，不能直接 return**。
 * 背板来自 `rememberMiuixBlurBackdrop()`，它依赖 RuntimeShader（API 33+）：
 * Android 12 / 12L（本项目 minSdk 31）与浮层内（`MiuixOverlayComposeLocals` 关了模糊）
 * 永远拿到 null。而调用方的 `showGroupTabs` 只看**数据**（分类数 > 1），并不看这一行是否
 * 真的画出来了 —— 一旦这里静默 return，列表仍按“已选分类”过滤，用户就只剩下一个分类
 * 的动作、且没有任何切换入口（只能靠搜索才找得到别的分类，见「触钮 → 选择操作类型」）。
 * 所以兜底与 [MiuixGlassSegmentedTabRow] 的约定保持一致：无背板 → 轮廓 tab 行。
 */
@Composable
fun MiuixGlassGroupTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalMiuixScreenBackdrop.current
    if (backdrop != null) {
        GlassScrollableTabRow(
            tabs = labels,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = backdrop,
            surfaceAlpha = if (LocalMiuixContentUnderBar.current.value) 1f else 0f,
            // 水平边距由外层容器（MiuixScaffoldSearchTabBottomContent 已有 12dp）负责；
            // 这里再加一份会变成 24dp，和库页对不上。
            modifier = modifier.fillMaxWidth(),
            // 与库页 ActionCenterTabRow 对齐：外层 12dp + 这里的 4dp = 首个 tab 距屏幕 16dp。
            contentPadding = PaddingValues(horizontal = 4.dp),
        )
        return
    }
    // 兜底行：与上一行（AppPickerPageTabRow 的轮廓路径）同一套 40dp 胶囊参数，
    // 保证 Android 12 上两行 tab 的高度与视觉一致，而不是一行玻璃一行实底。
    MiuixTabRowWithContour(
        tabs = labels,
        selectedTabIndex = selectedIndex,
        onTabSelected = onSelect,
        modifier = modifier.fillMaxWidth(),
        contentHorizontalPadding = 4.dp,
        height = 40.dp,
        cornerRadius = 15.dp,
    )
}
