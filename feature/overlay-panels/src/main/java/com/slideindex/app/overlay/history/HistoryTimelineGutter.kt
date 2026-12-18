package com.slideindex.app.overlay.history

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.stash.StashEntry
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 左侧时间轴槽（设计稿 `ui_demo_capsule.html` 的 `.grp` / `.vline` / `.item .node`）。
 *
 * 旧设计稿的固定几何（也是长译文时的兜底）：
 * - `.grp { padding-left: 62px }` → 内容整体右移 [HistoryTimelineGutterWidth]
 * - `.grp .vline { left: 54px; width: 1.5px }` → 竖线
 * - `.item .node { left: -8.5px; top: 17px; 7×7 }` → 节点圆点
 * - `.item .when { margin: 0 0 6px 2px }` → 时间行在**卡片外**、卡片左缘再进 2dp
 *
 * 有意偏离设计稿的地方：
 * - 左侧槽位按当前语言的分组名自然宽度自适应（[rememberHistoryTimelineGeometry]）：
 *   放得下时，分组名从 [HistoryContentHorizontalInset] 起笔，竖线紧跟在最宽分组名后 6dp，
 *   卡片起点跟着竖线左移（竖线到内容仍是 8dp），把省下来的宽度留给卡片。
 *   中文两字下竖线约 47dp、槽约 55dp（原来是 54/62dp）；长译文放不下时保持 54/62dp 兜底。
 * - 竖线是**一根连续的轨道**：逐行无缝相接，换组的表头也从行顶起画，全列表共用同一档
 *   低透明度。原稿按组渐隐，且 `.vline { bottom:-14px }` 只把下一组表头前的 26px 空档
 *   缩到 12px，看起来像时间线断了一截。
 * - 设计稿里节点是 `left:-8.5px`、竖线在 54px（两者中心差 2.25dp，是设计稿自己的
 *   取整）。这里把节点**中心对齐到竖线**，比照抄坐标更整齐。
 */
val HistoryTimelineGutterWidth = 62.dp

/** 旧固定几何的竖线位置；长译文放不下时整条列表回退到它（槽宽仍是 [HistoryTimelineGutterWidth]）。 */
private val TimelineLineXFallback = 54.dp

/** 竖线左缘到内容左缘的固定间距（62 − 54 = 8dp）；左移时两者一起走。 */
private val TimelineLineToContentGap = 8.dp

private val TimelineLineWidth = 1.5.dp
private val TimelineNodeSize = 7.dp
private val TimelineNodeTop = 17.dp

/** 设计稿 `.item.fresh .node { box-shadow: 0 0 0 4px var(--accent-soft) }`。 */
private val TimelineNodeHaloSpread = 4.dp
private const val TimelineNodeHaloAlpha = 0.14f

/** 设计稿 `.item .node { background: color-mix(in srgb, var(--text) 26%, transparent) }`。 */
private const val TimelineNodeAlpha = 0.26f

/** 分组名与竖线之间的最小留白（原设计为 48 与 54 之间的 6px）。 */
private val TimelineGroupLabelLineGap = 6.dp

/** 长译文回退到原设计 `.grp > .glabel { width: 48px; text-align: right }` 时的宽度。 */
private val TimelineGroupLabelWidth = TimelineLineXFallback - TimelineGroupLabelLineGap

/** 设计稿 `.grp { margin-top: 18px }` + `.glabel { top: 1px }`。 */
private val TimelineGroupTopGap = 18.dp
private val TimelineGroupLabelTop = TimelineGroupTopGap + 1.dp

/** 设计稿 `.item { margin-bottom: 10px }`（竖线要穿过这段空隙，所以做进行高而不是行间距）。 */
private val TimelineEntryRowGap = 10.dp

/** 设计稿 `.item .when { margin: 0 0 6px 2px }`。 */
private val TimelineTimeRowStart = 2.dp
private val TimelineTimeRowGap = 6.dp
private val TimelineTimeRowItemGap = 7.dp

/** 时间轴当前的几何；真机、不同语言 / 字体缩放都从 [rememberHistoryTimelineGeometry] 取同一份。 */
data class HistoryTimelineGeometry(
    val lineX: Dp,
    val gutterWidth: Dp,
    /** true = 分组名从 16dp 左缘起笔；false = 长译文兜底，继续贴线右对齐。 */
    val labelsStartAtInset: Boolean,
)

private val TimelineGroupLabelStyle = androidx.compose.ui.text.TextStyle(
    fontSize = 11.5.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 1.sp,
)

/**
 * 按当前语言里三个分组名的自然宽度算整套时间轴几何。
 *
 * 当三个名字都能放进「[HistoryContentHorizontalInset] 左缘 → 旧竖线 54dp 前 6dp」时：
 * 最宽的标签决定了竖线应有的最小位置，竖线、卡片起点一起左移（槽里省出的宽度全部给卡片）。
 * 只要有一个名字放不下（Yesterday / Anteriormente 等），整条列表回退到原稿的 54/62dp
 * 与 48dp 右对齐 —— 几何是所有行共享的，不能让同一列里今天左对齐、昨天右对齐。
 *
 * 注意：Miuix Text 会把传入的 style 合到主题的 main 上，所以测量时用同一个合并后的样式。
 */
@Composable
fun rememberHistoryTimelineGeometry(): HistoryTimelineGeometry {
    val labels = listOf(
        stringResource(R.string.stash_group_today),
        stringResource(R.string.stash_group_yesterday),
        stringResource(R.string.stash_group_earlier),
    )
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val mainTextStyle = MiuixTheme.textStyles.main
    return remember(labels, mainTextStyle, density, textMeasurer) {
        val measuredStyle = mainTextStyle.merge(TimelineGroupLabelStyle)
        val maxLabelWidthPx = labels.maxOf { label ->
            textMeasurer.measure(
                text = label,
                style = measuredStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
        }
        val maxLabelWidth = with(density) { maxLabelWidthPx.toDp() }
        val requiredLineX =
            HistoryContentHorizontalInset + maxLabelWidth + TimelineGroupLabelLineGap
        val labelsStartAtInset = requiredLineX <= TimelineLineXFallback
        val lineX = if (labelsStartAtInset) requiredLineX else TimelineLineXFallback
        HistoryTimelineGeometry(
            lineX = lineX,
            gutterWidth = lineX + TimelineLineToContentGap,
            labelsStartAtInset = labelsStartAtInset,
        )
    }
}

/**
 * 分组表头：分组名 + 竖线的起始段。
 *
 * 分组名**不吸顶** —— 设计稿里它就在左侧槽里（`docs/capsule-refactor-plan.md` §0 已作废吸顶那条）。
 *
 * [staggerDelayMs] = 首屏错开淡入的延迟（0 = 不播，见 [rememberTimelineReveal]）。
 */
@Composable
fun HistoryTimelineGroupHeader(
    group: HistoryDayGroup,
    geometry: HistoryTimelineGeometry,
    staggerDelayMs: Int = 0,
) {
    val theme = historyTheme()
    val reveal = rememberTimelineReveal(staggerDelayMs)
    val label = stringResource(historyDayGroupLabelRes(group))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawTimelineLine(color = theme.text, lineX = geometry.lineX)
            },
    ) {
        // 轴槽里的字专门提一档（10.5sp/灰 -> 11.5sp/正文色 88%）：它们直接浮在玻璃上，最吃对比。
        Text(
            text = label,
            style = TimelineGroupLabelStyle,
            color = theme.text.copy(alpha = 0.88f),
            textAlign = if (geometry.labelsStartAtInset) TextAlign.Start else TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier
                .graphicsLayer {
                    alpha = reveal
                    translationY = (1f - reveal) * TIMELINE_REVEAL_OFFSET.toPx()
                }
                .padding(top = TimelineGroupLabelTop)
                .then(
                    if (geometry.labelsStartAtInset) {
                        Modifier.padding(start = HistoryContentHorizontalInset)
                    } else {
                        Modifier.width(TimelineGroupLabelWidth)
                    }
                ),
        )
    }
}

/**
 * 一条闪念的时间轴行：竖线段 + 节点圆点 + **卡片外的时间行** + 卡片本身。
 *
 * [card] 由调用方（`HistoryPanelScreen`）传入，这样这里不需要知道卡片的一大堆回调。
 * [staggerDelayMs] = 首屏错开淡入的延迟（0 = 不播）。
 * [reminderAtMs] = 已设的提醒时间（设计稿 `.item .remind`，跟时间同一行）。
 * [reminderOverdue] = 这条提醒**已经响过**了（§0.16.15）：这时**不隐藏**那一行，
 * 而是换成灰色 + 前缀「已提醒」—— 用户实测的抱怨正是"设了提醒的条目后来那行 ⏰ 不见了"，
 * 而那其实只说明"它响过了、你还没处理"。默认 false 让既有调用点不用改。
 */
@Composable
fun HistoryTimelineEntryRow(
    entry: StashEntry,
    group: HistoryDayGroup,
    geometry: HistoryTimelineGeometry,
    staggerDelayMs: Int = 0,
    reminderAtMs: Long? = null,
    reminderOverdue: Boolean = false,
    card: @Composable () -> Unit,
) {
    val theme = historyTheme()
    val fresh = group == HistoryDayGroup.Today
    val reveal = rememberTimelineReveal(staggerDelayMs)
    // 设计稿：今天 = --accent（还带一圈 accent-soft 光晕），星标 = --accent-solid，其余 = text 26%。
    val nodeColor = when {
        fresh -> theme.accent
        entry.starred -> theme.accentSolid
        else -> theme.text.copy(alpha = TimelineNodeAlpha)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                // 轨道是整条列表的静态底：不能跟着每行各自的入场动画位移/淡入，
                // 否则相邻行的进度不同，就会在行界处撕开一段空档。
                drawTimelineLine(color = theme.text, lineX = geometry.lineX)
            },
    ) {
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = reveal
                    translationY = (1f - reveal) * TIMELINE_REVEAL_OFFSET.toPx()
                }
                .drawBehind {
                    val radius = TimelineNodeSize.toPx() / 2f
                    val center = Offset(
                        x = geometry.lineX.toPx() + TimelineLineWidth.toPx() / 2f,
                        y = TimelineNodeTop.toPx() + radius,
                    )
                    if (fresh) {
                        drawCircle(
                            color = theme.accentSoft,
                            radius = radius + TimelineNodeHaloSpread.toPx(),
                            center = center,
                        )
                    }
                    drawCircle(color = nodeColor, radius = radius, center = center)
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal
                    translationY = (1f - reveal) * TIMELINE_REVEAL_OFFSET.toPx()
                }
                .padding(start = geometry.gutterWidth, bottom = TimelineEntryRowGap),
        ) {
            Row(
                modifier = Modifier.padding(start = TimelineTimeRowStart, bottom = TimelineTimeRowGap),
                horizontalArrangement = Arrangement.spacedBy(TimelineTimeRowItemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatHistoryRelativeTime(entry.createdAtEpochMs),
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                    ),
                    color = theme.text.copy(alpha = 0.80f),
                )
                // 已设提醒：设计稿 `.item .remind`（时钟 + 主题色粗体）。
                //
                // §0.16.15：**过期也显示** —— 只是换成灰调 + 前缀「已提醒」。以前这里虽然没写
                // "只画未来时间"的过滤，但过期提醒会被数据层收尾删掉（`clearExpiredReminders`），
                // 于是这一行整行消失，看起来就像"提醒没了"。现在数据层会留下 `firedAt`，
                // 传进来的是"曾经响过的时间"，这里负责把它画成"已提醒 昨天 21:30"那种过去式的样子。
                reminderAtMs?.let { at ->
                    val reminderColor = if (reminderOverdue) {
                        // 灰掉用 `theme.sub`（和"今天/昨天"那行小字同一档），而不是再定义一种颜色：
                        // 语义就是"这条不再醒目了"，和"次要信息"是同一个视觉档位。
                        theme.sub
                    } else {
                        theme.accentSolid
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = reminderColor,
                            modifier = Modifier.size(TimelineReminderIconSize),
                        )
                        if (reminderOverdue) {
                            // 「已提醒」在**时间前面**：中文/日文读起来是"已提醒 昨天 21:30"，
                            // 阿拉伯语等 RTL 语言由布局自己镜像，前缀仍然贴着图标。
                            Text(
                                text = stringResource(R.string.stash_remind_overdue_label),
                                style = androidx.compose.ui.text.TextStyle(
                                    fontSize = HistoryFontSizes.tiny,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.3.sp,
                                ),
                                color = reminderColor,
                            )
                        }
                        Text(
                            text = formatReminderTime(at),
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = HistoryFontSizes.tiny,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                            ),
                            color = reminderColor,
                        )
                    }
                }
            }
            card()
        }
    }
}

@StringRes
private fun historyDayGroupLabelRes(group: HistoryDayGroup): Int = when (group) {
    HistoryDayGroup.Today -> R.string.stash_group_today
    HistoryDayGroup.Yesterday -> R.string.stash_group_yesterday
    HistoryDayGroup.Earlier -> R.string.stash_group_earlier
}

/** 首屏错开淡入：一行的步长（列表里第 n 行延迟 n × 这个值）。 */
const val HistoryRowStaggerStepMs = 40

/** 只对首屏这么多行做错开（设计稿列表只 stagger 首屏；再多会和 Lazy 虚拟化打架）。 */
const val HistoryRowStaggerMaxCount = 8

/** 设计稿 `.item .remind svg { width: 11px }`。 */
private val TimelineReminderIconSize = 11.dp

private const val TimelineRevealDurationMs = 280
private val TIMELINE_REVEAL_OFFSET = 24.dp

/**
 * 首屏错开淡入的进度（0 → 1）：[delayMs] <= 0 的行恒为 1（不播）。
 *
 * ⚠️ `LaunchedEffect` 的 key 必须是 `Unit`，**不能是 delayMs**：错开窗口结束后
 * `staggerPlaying` 翻成 false、参数变成 0，key 一变就会**取消**正在跑的动画，
 * 那一行会永远停在 alpha 0（我踩过）。
 */
@Composable
private fun rememberTimelineReveal(delayMs: Int): Float {
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (delayMs <= 0) return@LaunchedEffect
        alpha.snapTo(0f)
        delay(delayMs.toLong())
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = TimelineRevealDurationMs),
        )
    }
    return alpha.value
}

/**
 * 画本行负责的竖线段：从行顶到行底，整条列表统一透明度。
 *
 * 行与行之间没有 verticalArrangement 间距、换组的表头也从行顶画起，所以上一行的终点
 * 就是下一行的起点；不要把这里改回按组算 alpha，否则换日处会重新出现亮度跳变。
 */
private fun DrawScope.drawTimelineLine(color: Color, lineX: Dp) {
    val height = size.height
    if (height <= 0f) return
    drawRect(
        color = color.copy(alpha = color.alpha * HistoryTimelineLineAlpha),
        topLeft = Offset(lineX.toPx(), 0f),
        size = Size(TimelineLineWidth.toPx(), height),
    )
}
