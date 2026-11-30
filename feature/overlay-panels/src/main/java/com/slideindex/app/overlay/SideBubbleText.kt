package com.slideindex.app.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// 标准档对应当前项目默认字号（微泡泡 font_size_type=1 运行时：tv_name=10sp、tv_content=12sp）。
private val SideBubbleTitleFontSize = 10.sp
private val SideBubbleTitleLineHeight = 11.sp
private val SideBubbleContentFontSize = 12.sp
private val SideBubbleContentLineHeight = 14.sp

private val SideBubbleCompactPlatformStyle = PlatformTextStyle(includeFontPadding = false)

private val BracketCountPattern = Regex("""\[\d+条\]""")

@Composable
fun SideBubbleTitleText(
    text: String,
    color: Color,
    fontSize: TextUnit = SideBubbleTitleFontSize,
    lineHeight: TextUnit = SideBubbleTitleLineHeight
) {
    Text(
        text = text,
        color = color,
        style = TextStyle(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Normal,
            platformStyle = SideBubbleCompactPlatformStyle
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SideBubbleContentText(
    title: String,
    text: String,
    titleColor: Color,
    contentColor: Color,
    maxLines: Int,
    fontSize: TextUnit = SideBubbleContentFontSize,
    lineHeight: TextUnit = SideBubbleContentLineHeight,
    /** 单行走马灯。 */
    marquee: Boolean = false,
    /** 文本是否被截断（用于“点击先展开”的判断）。 */
    onOverflowChange: ((Boolean) -> Unit)? = null,
) {
    val displayText = resolveSideBubbleContent(title, text)
    val content = buildSideBubbleContentText(displayText, titleColor, contentColor, fontSize)
    val style = TextStyle(
        lineHeight = lineHeight,
        platformStyle = SideBubbleCompactPlatformStyle,
    )
    if (marquee && maxLines > 1) {
        // 多行：完全按贴边卡片模型逐行慢滚，最后一次停在末行，不回顶。
        val density = LocalDensity.current
        val viewportHeight = with(density) { lineHeight.toDp() * maxLines.toFloat() }
        val viewportHeightPx = with(density) { viewportHeight.toPx() }
        var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
        val scrollOffset = remember { Animatable(0f) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = viewportHeight)
                .clipToBounds(),
        ) {
            Text(
                text = content,
                style = style,
                maxLines = Int.MAX_VALUE,
                onTextLayout = { layout ->
                    layoutResult = layout
                    onOverflowChange?.invoke(layout.size.height > viewportHeightPx)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(
                        align = androidx.compose.ui.Alignment.Top,
                        unbounded = true,
                    )
                    .offset { IntOffset(0, -scrollOffset.value.roundToInt()) },
            )
        }
        LaunchedEffect(layoutResult?.size?.height, maxLines) {
            val layout = layoutResult ?: return@LaunchedEffect
            val overflowLines = (layout.lineCount - maxLines).coerceAtLeast(0)
            if (overflowLines <= 0) {
                scrollOffset.snapTo(0f)
                return@LaunchedEffect
            }
            val maxOffset = (layout.size.height - viewportHeightPx).coerceAtLeast(0f)
            val offsets = ArrayList<Float>(overflowLines + 1)
            for (index in 0 until overflowLines) {
                offsets.add(layout.getLineTop(index).coerceAtMost(maxOffset))
            }
            offsets.add(maxOffset)
            scrollOffset.snapTo(0f)
            for (index in 0 until overflowLines) {
                val hold = (index.toLong() * 28L).coerceIn(1_200L, 4_500L)
                delay(hold)
                scrollOffset.animateTo(offsets[index + 1], tween(350))
                delay(800L)
            }
        }
    } else {
        Text(
            text = content,
            style = style,
            maxLines = if (marquee) 1 else maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { onOverflowChange?.invoke(it.hasVisualOverflow) },
            modifier = if (marquee) Modifier.fillMaxWidth().basicMarquee() else Modifier,
        )
    }
}

fun resolveSideBubbleContent(title: String, content: String): String {
    val colonIndex = content.indexOf(':')
    if (colonIndex <= 0 || colonIndex >= content.lastIndex) {
        return content.replace(BracketCountPattern, "")
    }

    val senderPart = content.substring(0, colonIndex)
        .replace(BracketCountPattern, "")
        .trim()
    val normalizedTitle = title.trim()
    if (senderPart.isNotEmpty() &&
        (normalizedTitle.equals(senderPart, ignoreCase = true) ||
            normalizedTitle.contains(senderPart, ignoreCase = true))
    ) {
        return content.substring(colonIndex + 1).trimStart()
    }
    return content.replace(BracketCountPattern, "")
}

fun buildSideBubbleContentText(
    text: String,
    titleColor: Color,
    contentColor: Color,
    fontSize: TextUnit = SideBubbleContentFontSize
): AnnotatedString {
    val contentLineStyle = SpanStyle(
        color = titleColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold
    )
    val colonIndex = text.indexOf(':')
    if (colonIndex <= 0 || colonIndex >= text.lastIndex) {
        return AnnotatedString(text, contentLineStyle)
    }

    val sender = text.substring(0, colonIndex + 1)
    val body = text.substring(colonIndex + 1).trimStart()
    return buildAnnotatedString {
        withStyle(contentLineStyle) {
            append(sender)
            if (body.isNotEmpty()) {
                append(' ')
                append(body)
            }
        }
    }
}
