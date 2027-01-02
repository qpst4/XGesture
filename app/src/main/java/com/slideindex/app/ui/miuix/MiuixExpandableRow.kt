package com.slideindex.app.ui.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 项目统一的卡片行展开收起：点击标题行切换，箭头旋转，内容做高度展开/收起。
 * 不绑定设置页的卡片作用域，可放在任意卡片容器的列内使用。
 */
@Composable
fun MiuixExpandableRow(
    title: String,
    expanded: Boolean,
    enabled: Boolean = true,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color? = null,
    endActions: (@Composable () -> Unit)? = null,
    expandedContent: @Composable () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(200),
    )
    val resolvedTitleColor = if (titleColor != null) {
        BasicComponentDefaults.titleColor(color = titleColor)
    } else {
        BasicComponentDefaults.titleColor()
    }

    BasicComponent(
        modifier = modifier.fillMaxWidth(),
        title = title,
        summary = subtitle,
        enabled = enabled,
        titleColor = resolvedTitleColor,
        onClick = { if (enabled) onExpandedChange(!expanded) },
        endActions = {
            if (endActions != null) {
                endActions()
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(rotation),
            )
        },
    )
    AnimatedVisibility(
        visible = expanded && enabled,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            expandedContent()
        }
    }
}
