package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow

/**
 * 顶栏第二行：可滚动的玻璃分类 tab（动作列表的分类切换用）。
 *
 * 只能在顶栏的 `bottomContent` 里用：拿到的是栏级背板；放进列表会自采样导致 HWUI 递归闪退。
 */
@Composable
fun MiuixGlassGroupTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalMiuixScreenBackdrop.current ?: return
    GlassScrollableTabRow(
        tabs = labels,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = backdrop,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        // 左右边距只由上面的 12dp 负责；miuix 的可滚动行已自带阴影出血处理，不再额外留 4dp。
        contentPadding = PaddingValues(0.dp),
    )
}
