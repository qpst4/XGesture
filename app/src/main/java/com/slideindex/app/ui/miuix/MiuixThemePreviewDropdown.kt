package com.slideindex.app.ui.miuix

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 下拉选项的预览：label + 该选项在当前主题下真实生成的三枚角色色。 */
data class ThemePreviewOption(
    val label: String,
    val colors: List<Color>,
)

/**
 * 带配色预览的 Miuix 玻璃下拉。
 *
 * 不用 [MiuixGlassDropdownPreference] 的原因：它底层的
 * `GlassDropdownPreference(items: List<String>)` 在 miuix 0.9.5-rc06 只有字符串重载，
 * 没法给每个选项塞 Composable 预览。这里直接用 `GlassDropdownPopup`，
 * 选项行按 `GlassPopupItem` 的尺寸自绘：三点预览 + 文本 + 选中勾。
 */
@Composable
fun MiuixThemePreviewDropdownPreference(
    title: String,
    summary: String?,
    options: List<ThemePreviewOption>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
) {
    if (options.isEmpty()) return
    val safeSelectedIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val selected = options[safeSelectedIndex]
    val backdrop = LocalMiuixPageBackdrop.current ?: LocalMiuixScreenBackdrop.current
    val sizing = rememberAutoGlassPopupSizing(options.size)
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }

    BasicComponent(
        modifier = modifier.onGloballyPositioned { anchorBounds = it.boundsInWindow() },
        title = title,
        summary = summary,
        startAction = startAction,
        onClick = { expanded = true },
        endActions = {
            ThemePreviewDots(selected.colors)
            Spacer(Modifier.width(10.dp))
            Text(
                text = selected.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(20.dp),
            )
        },
    )

    TopLayer {
        GlassDropdownPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
            anchorBounds = anchorBounds,
            backdrop = backdrop,
            sizing = sizing,
        ) {
            options.forEachIndexed { index, option ->
                ThemePreviewDropdownItem(
                    option = option,
                    selected = index == safeSelectedIndex,
                    onClick = {
                        expanded = false
                        onSelected(index)
                    },
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewDropdownItem(
    option: ThemePreviewOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceContainer
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GlassPopupDefaults.ItemMinHeight)
            .clip(RoundedCornerShape(GlassPopupDefaults.ItemPressRadius))
            .selectable(selected = selected, onClick = onClick)
            .padding(
                horizontal = GlassPopupDefaults.ItemPaddingHorizontal,
                vertical = GlassPopupDefaults.ItemPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemePreviewDots(option.colors)
        Spacer(Modifier.width(GlassPopupDefaults.ItemIconGap))
        Text(
            text = option.label,
            modifier = Modifier.weight(1f),
            color = contentColor,
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(GlassPopupDefaults.ItemTickSize),
            )
        }
    }
}

/** 三枚小圆点：用在选项与当前值行上，规格对齐 Box 的 42dp 宽 / 10dp 点 / 4dp 间距。 */
@Composable
fun ThemePreviewDots(
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.width(42.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        colors.take(3).forEach { color ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
