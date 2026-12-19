package com.slideindex.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * 搜索框/引擎格子/快捷轮盘/Shell 命令共用的文字图标：
 *
 * - 1 字：最大
 * - 2 字：次之，单行
 * - 3–4 字：自动两行（2+1 / 2+2）
 */
@Composable
fun SearchTextIcon(
    text: String,
    iconSize: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val spec = remember(text) { TextIconLayout.spec(text) } ?: return
    val fontSize = iconSize.value * spec.fontSizeFraction
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = spec.lines.joinToString("\n"),
            color = color,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * TextIconLayout.LINE_HEIGHT_FRACTION).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = spec.lines.size,
            overflow = TextOverflow.Clip,
            softWrap = spec.lines.size > 1,
        )
    }
}
