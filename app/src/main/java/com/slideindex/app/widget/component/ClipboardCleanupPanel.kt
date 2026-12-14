package com.slideindex.app.widget.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardCleanupPreview
import com.slideindex.app.clipboard.ClipboardCleanupScope
import com.slideindex.app.clipboard.ClipboardCleanupType
import com.slideindex.app.clipboardfloat.ClipboardFloatHistorySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

/** 类型选项的固定顺序。 */
private val ClipboardCleanupTypes = listOf(
    ClipboardCleanupType.IMAGE,
    ClipboardCleanupType.FILE,
    ClipboardCleanupType.LINK,
    ClipboardCleanupType.TEXT,
)

private val ClipboardCleanupScopes = listOf(
    ClipboardCleanupScope.UNSTARRED,
    ClipboardCleanupScope.STARRED,
    ClipboardCleanupScope.ALL,
)

/**
 * 清理面板（浮窗内覆盖层，长按卡头「多选」进入）。
 *
 * 类型只覆盖上游既有且 SQL 可精确判定的四类：图片 / 文件 / 链接 / 文本（验证码并入文本）。
 * 范围是正交维度：未收藏（默认）/ 已收藏 / 全部。
 *
 * 外观按大尺寸表单卡片设计：大字号标题与副标题、带勾选框的类型行（右侧逐类条数）、
 * 带说明的范围内单行、底部预计清理汇总与「取消 / 清理 (n)」。
 * 流程：选择条件 → 每类与汇总实时统计 → 点击「清理」→ 二次确认后执行 → 显示结果 → 关闭。
 */
@Composable
internal fun ClipboardCleanupPanel(
    source: ClipboardFloatHistorySource?,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val scope = rememberCoroutineScope()
    var types by remember { mutableStateOf(ClipboardCleanupTypes.toSet()) }
    var cleanupScope by remember { mutableStateOf(ClipboardCleanupScope.UNSTARRED) }
    var confirmArmed by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var doneCount by remember { mutableStateOf<Int?>(null) }

    // 每类按当前范围分别取条数与字节，汇总由所选类型相加 —— 逐行数字与底部汇总必然一致。
    val perType by produceState<Map<ClipboardCleanupType, ClipboardCleanupPreview>?>(
        initialValue = null,
        cleanupScope,
        source,
    ) {
        value = if (source == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    ClipboardCleanupTypes.associateWith { type ->
                        source.previewCleanup(setOf(type), cleanupScope)
                    }
                }.getOrNull()
            }
        }
    }
    val selectedPreview: ClipboardCleanupPreview? = perType?.let { map ->
        ClipboardCleanupPreview(
            count = types.sumOf { map[it]?.count ?: 0 },
            jsonBytes = types.sumOf { map[it]?.jsonBytes ?: 0L },
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surface),
    ) {
        val done = doneCount
        if (done != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.clipboard_cleanup_title),
                    style = MiuixTheme.textStyles.title4,
                    color = scheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.clipboard_cleanup_done, done),
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurface,
                    fontSize = 14.sp,
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    CleanupTextButton(
                        label = stringResource(R.string.clipboard_cleanup_action_close),
                        primary = true,
                        onClick = onDismiss,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.clipboard_cleanup_title),
                    style = MiuixTheme.textStyles.title4,
                    color = scheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.clipboard_cleanup_subtitle),
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                )

                Spacer(Modifier.height(2.dp))
                CleanupSectionLabel(stringResource(R.string.clipboard_cleanup_types))

                ClipboardCleanupTypes.forEach { type ->
                    CleanupTypeRow(
                        label = stringResource(type.labelRes()),
                        count = perType?.get(type)?.count,
                        checked = type in types,
                        onClick = {
                            confirmArmed = false
                            types = if (type in types) types - type else types + type
                        },
                    )
                }

                Spacer(Modifier.height(2.dp))
                CleanupSectionLabel(stringResource(R.string.clipboard_cleanup_scope))

                ClipboardCleanupScopes.forEach { item ->
                    CleanupScopeRow(
                        label = stringResource(item.labelRes()),
                        description = stringResource(item.descriptionRes()),
                        selected = item == cleanupScope,
                        onClick = {
                            confirmArmed = false
                            cleanupScope = item
                        },
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (selectedPreview == null) {
                        stringResource(R.string.clipboard_cleanup_preview_loading)
                    } else {
                        stringResource(
                            R.string.clipboard_cleanup_summary,
                            selectedPreview.count,
                            formatCleanupBytes(selectedPreview.jsonBytes),
                        )
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (selectedPreview?.count == 0) {
                        scheme.onSurfaceVariantSummary
                    } else {
                        scheme.onSurface
                    },
                    fontSize = 12.sp,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    CleanupTextButton(
                        label = stringResource(R.string.clipboard_card_action_cancel),
                        primary = false,
                        enabled = !running,
                        onClick = onDismiss,
                    )
                    val count = selectedPreview?.count ?: 0
                    val canRun = !running && count > 0
                    CleanupTextButton(
                        label = when {
                            running -> stringResource(R.string.clipboard_cleanup_action_running)
                            confirmArmed -> stringResource(R.string.clipboard_cleanup_action_confirm)
                            else -> stringResource(R.string.clipboard_cleanup_action_clear_count, count)
                        },
                        primary = true,
                        enabled = canRun,
                        onClick = {
                            if (!canRun) return@CleanupTextButton
                            // 第一步先「装备」确认，第二次点击才真的删 —— 清理不可撤销。
                            if (!confirmArmed) {
                                confirmArmed = true
                                return@CleanupTextButton
                            }
                            running = true
                            scope.launch {
                                val deleted = withContext(Dispatchers.IO) {
                                    runCatching {
                                        source?.deleteCleanup(types, cleanupScope)?.size ?: 0
                                    }.getOrDefault(0)
                                }
                                running = false
                                doneCount = deleted
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupSectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun CleanupTypeRow(
    label: String,
    count: Int?,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckMark(checked)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = scheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (count == null) {
                stringResource(R.string.clipboard_cleanup_preview_loading)
            } else {
                stringResource(R.string.clipboard_cleanup_type_count, count)
            },
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(17.dp)
            .clip(shape)
            .background(if (checked) scheme.primary else androidx.compose.ui.graphics.Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (checked) scheme.primary else scheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Canvas(Modifier.size(10.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.12f, h * 0.52f)
                    lineTo(w * 0.42f, h * 0.82f)
                    lineTo(w * 0.90f, h * 0.20f)
                }
                drawPath(
                    path = path,
                    color = scheme.onPrimary,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CleanupScopeRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(17.dp)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = scheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = description,
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CleanupTextButton(
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val color = when {
        !enabled -> scheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
        primary -> scheme.primary
        else -> scheme.onSurfaceVariantSummary
    }
    Text(
        text = label,
        style = MiuixTheme.textStyles.body2,
        color = color,
        fontSize = 13.sp,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

private fun ClipboardCleanupType.labelRes(): Int = when (this) {
    ClipboardCleanupType.IMAGE -> R.string.clipboard_card_tab_image
    ClipboardCleanupType.FILE -> R.string.clipboard_card_tab_file
    ClipboardCleanupType.LINK -> R.string.clipboard_card_tab_link
    ClipboardCleanupType.TEXT -> R.string.clipboard_card_tab_text
}

private fun ClipboardCleanupScope.labelRes(): Int = when (this) {
    ClipboardCleanupScope.UNSTARRED -> R.string.clipboard_cleanup_scope_unstarred
    ClipboardCleanupScope.STARRED -> R.string.clipboard_cleanup_scope_starred
    ClipboardCleanupScope.ALL -> R.string.clipboard_cleanup_scope_all
}

private fun ClipboardCleanupScope.descriptionRes(): Int = when (this) {
    ClipboardCleanupScope.UNSTARRED -> R.string.clipboard_cleanup_scope_unstarred_desc
    ClipboardCleanupScope.STARRED -> R.string.clipboard_cleanup_scope_starred_desc
    ClipboardCleanupScope.ALL -> R.string.clipboard_cleanup_scope_all_desc
}

/** 字节数展示：整数 KB / 一位小数 MB，足够面板用。 */
private fun formatCleanupBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
