package com.slideindex.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 当前选中 tab 注册给宿主的 FAB 描述；null 表示不显示。 */
data class MainTabFabSpec(
    val contentDescription: String,
    val onClick: () -> Unit,
)

/**
 * 主 Tab 宿主 Scaffold 的 FAB 槽。
 *
 * 必须由**持有底栏的那个 Scaffold** 渲染：miuix `Scaffold` 只有在同一个 `bottomBar` 槽里
 * 才能把 FAB 摆到栏上方（`FabSpacing` 12dp），页面内嵌的 Scaffold 不知道宿主底栏高度。
 */
@Composable
fun MainTabFab(
    state: MutableState<MainTabFabSpec?>,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val spec = state.value ?: return
    GlassFloatingActionButton(
        onClick = spec.onClick,
        modifier = modifier,
        backdrop = backdrop,
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = spec.contentDescription,
            tint = MiuixTheme.colorScheme.onPrimary,
        )
    }
}
