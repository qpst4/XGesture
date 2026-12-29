package com.slideindex.app.ui



import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.filled.Edit

import androidx.compose.material.icons.outlined.Apps

import androidx.compose.material.icons.outlined.Tune

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

import androidx.compose.material3.Icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.ui.unit.dp

import com.slideindex.app.R

import com.slideindex.app.floatball.FloatBallGestureGroup

import com.slideindex.app.floatball.FloatBallGestureType

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.overlay.PanelSide

import com.slideindex.app.settings.AppSettings

import com.slideindex.app.ui.miuix.MiuixTabSettingsCard
import com.slideindex.app.ui.miuix.groupedCardItems
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

import com.slideindex.app.ui.settings.components.SettingNavigationRow

import com.slideindex.app.ui.settings.components.SettingsCardScope

import com.slideindex.app.ui.settings.components.SettingsScreenScaffold

import com.slideindex.app.ui.settings.components.settingsCardScopeItem

import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class FloatBallGestureTab {
    Dial,
    Compound,
}



@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

@Composable

fun FloatBallGestureSettingsScreen(

    settings: AppSettings,

    accessibilityGranted: Boolean,

    onBack: () -> Unit,

    onOpenActionPick: (FloatBallGestureType) -> Unit,

    onOpenShellCommand: (FloatBallGestureType, String) -> Unit,

    /**
     * 该手势绑了「快速启动器」时，点右侧齿轮去选要打开的面板（页面）。
     * 与侧滑触钮的同名入口一致：快速启动器可以有多页，不指定就只能打开默认页。
     */
    onOpenQuickLauncherPanel: (FloatBallGestureType, String) -> Unit,

    /** 进入「识别与定位」子页（滑动距离 / 长按触发时长 / 启动器位置） */
    onOpenTuning: () -> Unit,

    /** 进入「自定义手势」列表（FV 里这一行叫 `v_setting_custom_gesture`） */
    onOpenCustomGesture: () -> Unit,

    /** 非 null = 正在编辑某个 App 的独立手势；用于页面提示。 */

    scopeName: String? = null,

    /** 按 App 编辑时隐藏「自定义手势」「识别与定位」这两个全局入口。 */

    showGlobalOnlyEntries: Boolean = true,

    /** 已配置按应用手势的 App 数（仅全局页入口副标题用）。 */

    appGestureCount: Int = 0,

    /** 打开「按应用手势」列表。 */

    onOpenAppGestures: () -> Unit = {}

) {

    val tuningSectionTitle = stringResource(R.string.float_ball_gesture_tuning_section)
    val tuningEntryTitle = stringResource(R.string.float_ball_gesture_tuning_title)
    // FV「自定义手势」入口的文案同样必须在 Lazy 作用域外解析（见下面对 settingsLazySmallTitle 的调用）。
    val customGestureSectionTitle = stringResource(R.string.fv_custom_gesture_section)
    val customGestureEntryTitle = stringResource(R.string.fv_custom_gesture_title)
    val customGestureEntrySummary = stringResource(R.string.fv_custom_gesture_summary)
    val appGestureSectionTitle = stringResource(R.string.float_ball_gesture_app_section)
    val appGestureEntryTitle = stringResource(R.string.float_ball_gesture_app_title)
    val pagerState = rememberPagerState(pageCount = { FloatBallGestureTab.entries.size })
    val pagerScope = rememberCoroutineScope()
    val dialTabs = listOf(
        stringResource(R.string.side_gestures_tab_direct_dial),
        stringResource(R.string.side_gestures_tab_compound),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.float_ball_gesture_settings_title),
        pageHint = if (scopeName != null) {

            stringResource(R.string.float_ball_gesture_app_scope_hint, scopeName)

        } else {

            stringResource(R.string.float_ball_gesture_settings_summary)

        },
        onBack = onBack
    ) {

        // 「按应用手势」只属于全局页：按 App 编辑时不再展示，避免"套娃"。
        if (showGlobalOnlyEntries) {
            settingsLazySmallTitle(
                key = "section-app-gestures",
                title = appGestureSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "float-ball-app-gestures",
                items = listOf(
                    settingsCardScopeItem("entry") {
                        SettingNavigationRow(
                            icon = { label ->
                                Icon(
                                    Icons.Outlined.Apps,
                                    contentDescription = label,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            title = appGestureEntryTitle,
                            subtitle = if (appGestureCount > 0) {
                                pluralStringResource(
                                    R.plurals.float_ball_gesture_app_count,
                                    appGestureCount,
                                    appGestureCount,
                                )
                            } else {
                                stringResource(R.string.float_ball_gesture_app_summary)
                            },
                            onClick = onOpenAppGestures,
                        )
                    },
                ),
            )
        }

        val onSlotLongPress: (FloatBallGestureType) -> Unit = { type ->
            val action = settings.floatBallGestureActions[type] ?: GestureAction.None
            when (action) {
                is GestureAction.ExecuteShellCommand -> onOpenShellCommand(type, action.command)
                is GestureAction.QuickLauncher -> onOpenQuickLauncherPanel(type, action.panelId)
                else -> Unit
            }
        }
        item(key = "float-ball-gesture-tab-card") {
            MiuixTabSettingsCard(
                tabs = dialTabs,
                selectedTabIndex = pagerState.currentPage,
                onTabSelected = { index ->
                    pagerScope.launch {
                        pagerState.springAnimateToPage(index)
                    }
                },
            ) {
                val flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = PagerNavigationSpringSpec,
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    userScrollEnabled = true,
                    verticalAlignment = Alignment.Top,
                    pageSpacing = 12.dp,
                    flingBehavior = flingBehavior,
                    key = { it },
                ) { page ->
                    when (FloatBallGestureTab.entries[page]) {
                        FloatBallGestureTab.Dial -> {
                            FloatBallDialBoard(
                                settings = settings,
                                onOpenActionPick = onOpenActionPick,
                                onLongPressSlot = onSlotLongPress,
                            )
                        }
                        FloatBallGestureTab.Compound -> {
                            FloatBallCompoundBoard(
                                settings = settings,
                                onOpenActionPick = onOpenActionPick,
                                onLongPressSlot = onSlotLongPress,
                            )
                        }
                    }
                }
            }
        }

        // 与 FV 一致：自定义手势入口（v_setting_custom_gesture）紧跟在 8 个方向手势之后。
        // 手势本身在列表页里增删改（FV 的 FooSettingCustomGuesture），这里只做一个导航行。
        if (showGlobalOnlyEntries) settingsLazySmallTitle(
            key = "section-custom-gesture",
            title = customGestureSectionTitle,
        )
        if (showGlobalOnlyEntries) groupedCardItems(
            keyPrefix = "float-ball-custom-gesture",
            items = listOf(
                settingsCardScopeItem("custom-gesture-entry") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = label,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        title = customGestureEntryTitle,
                        subtitle = customGestureEntrySummary,
                        enabled = true,
                        onClick = onOpenCustomGesture,
                    )
                }
            )
        )

        // 滑动距离 / 长按触发时长 / 启动器位置属于低频参数，收进「识别与定位」子页；
        // 入口放在页面最底下，这样 8 个方向手势能直接顶到页面最上面。副标题带当前值摘要，
        // 不进入子页也能确认参数现状（排查“滑不动”时不用盲找）。
        if (showGlobalOnlyEntries) settingsLazySmallTitle(
            key = "section-tuning",
            title = tuningSectionTitle,
        )
        if (showGlobalOnlyEntries) groupedCardItems(
            keyPrefix = "float-ball-gesture-tuning",
            items = listOf(
                settingsCardScopeItem("tuning-entry") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = label,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        title = tuningEntryTitle,
                        subtitle = floatBallGestureTuningSummary(settings),
                        enabled = true,
                        onClick = onOpenTuning,
                    )
                }
            )
        )

    }

}

@Composable
private fun FloatBallDialBoard(
    settings: AppSettings,
    onOpenActionPick: (FloatBallGestureType) -> Unit,
    onLongPressSlot: (FloatBallGestureType) -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val outline = MiuixTheme.colorScheme.outline
    val surface = MiuixTheme.colorScheme.surfaceContainerHigh
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val shortBadge = stringResource(R.string.side_gestures_dial_short_badge)
    val longBadge = stringResource(R.string.side_gestures_dial_long_badge)
    val tapTypes = remember {
        listOf(
            FloatBallGestureType.SINGLE_TAP,
            FloatBallGestureType.DOUBLE_TAP,
            FloatBallGestureType.LONG_PRESS,
        )
    }
    val dirGroups = remember {
        listOf(
            Triple(
                GestureTriggerType.SHORT_SWIPE_UP,
                FloatBallGestureType.SWIPE_UP_SHORT,
                FloatBallGestureType.SWIPE_UP_LONG,
            ),
            Triple(
                GestureTriggerType.SHORT_SWIPE_IN,
                FloatBallGestureType.SWIPE_SIDE_SHORT,
                FloatBallGestureType.SWIPE_SIDE_LONG,
            ),
            Triple(
                GestureTriggerType.SHORT_SWIPE_DOWN,
                FloatBallGestureType.SWIPE_DOWN_SHORT,
                FloatBallGestureType.SWIPE_DOWN_LONG,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(surface.copy(alpha = 0.45f)),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val radius = minOf(size.width * 0.90f, size.height * 0.56f)
                val center = Offset(0f, size.height / 2f)
                val ringRadius = radius * 0.86f
                val strokeWidth = 10.dp.toPx()
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                listOf(DialSectorColors[0], DialSectorColors[2], DialSectorColors[4]).forEachIndexed { idx, color ->
                    drawArc(
                        color = color.copy(alpha = 0.28f),
                        startAngle = -90f + idx * 60f,
                        sweepAngle = 60f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth),
                    )
                }
                drawCircle(
                    color = primary.copy(alpha = 0.72f),
                    radius = 7.dp.toPx(),
                    center = Offset(10.dp.toPx(), size.height / 2f),
                )
                drawCircle(
                    color = outline.copy(alpha = 0.16f),
                    radius = radius * 0.56f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.width(86.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    tapTypes.forEach { type ->
                        val action = settings.floatBallGestureActions[type] ?: GestureAction.None
                        val hasParams = action is GestureAction.ExecuteShellCommand ||
                            action is GestureAction.QuickLauncher
                        DialSlotChip(
                            label = when (type) {
                                FloatBallGestureType.SINGLE_TAP -> stringResource(R.string.side_gestures_dial_tap_single)
                                FloatBallGestureType.DOUBLE_TAP -> stringResource(R.string.side_gestures_dial_tap_double)
                                else -> stringResource(R.string.side_gestures_dial_tap_long)
                            },
                            action = action,
                            settings = settings,
                            showLabelWhenBound = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenActionPick(type) },
                            onLongPress = if (hasParams) ({ onLongPressSlot(type) }) else null,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    dirGroups.forEachIndexed { index, (iconTrigger, shortType, longType) ->
                        val indent = if (index == 1) 18.dp else 0.dp
                        val accent = listOf(DialSectorColors[0], DialSectorColors[2], DialSectorColors[4])[index]
                        val dirLabel = when (index) {
                            0 -> stringResource(R.string.side_gestures_dial_dir_up)
                            1 -> stringResource(R.string.side_gestures_dial_dir_in)
                            else -> stringResource(R.string.side_gestures_dial_dir_down)
                        }
                        val shortAction = settings.floatBallGestureActions[shortType] ?: GestureAction.None
                        val longAction = settings.floatBallGestureActions[longType] ?: GestureAction.None
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indent)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.08f))
                                .border(0.75.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GestureTriggerIcon(
                                    side = PanelSide.LEFT,
                                    trigger = iconTrigger,
                                    contentDescription = dirLabel,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = dirLabel,
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = summaryColor,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DialSlotChip(
                                    label = shortBadge,
                                    action = shortAction,
                                    settings = settings,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onOpenActionPick(shortType) },
                                    onLongPress = if (shortAction is GestureAction.ExecuteShellCommand ||
                                        shortAction is GestureAction.QuickLauncher
                                    ) {
                                        { onLongPressSlot(shortType) }
                                    } else {
                                        null
                                    },
                                )
                                DialSlotChip(
                                    label = longBadge,
                                    action = longAction,
                                    settings = settings,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onOpenActionPick(longType) },
                                    onLongPress = if (longAction is GestureAction.ExecuteShellCommand ||
                                        longAction is GestureAction.QuickLauncher
                                    ) {
                                        { onLongPressSlot(longType) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.side_gestures_dial_hint),
            style = MiuixTheme.textStyles.body2,
            color = summaryColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun FloatBallCompoundBoard(
    settings: AppSettings,
    onOpenActionPick: (FloatBallGestureType) -> Unit,
    onLongPressSlot: (FloatBallGestureType) -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surfaceContainerHigh
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val groups = remember {
        listOf(
            Triple(
                R.string.side_gestures_compound_group_up_first,
                DialSectorColors[0] to DialSectorStrongColors[0],
                listOf(
                    FloatBallGestureType.SWIPE_UP_RETURN to GestureTriggerType.SHORT_SWIPE_UP_AND_BACK,
                    FloatBallGestureType.SWIPE_UP_IN to GestureTriggerType.SHORT_SWIPE_UP_IN,
                ),
            ),
            Triple(
                R.string.side_gestures_compound_group_inward,
                DialSectorColors[2] to DialSectorStrongColors[2],
                listOf(
                    FloatBallGestureType.SWIPE_SIDE_RETURN to GestureTriggerType.SHORT_SWIPE_IN_AND_BACK,
                    FloatBallGestureType.SWIPE_IN_UP to GestureTriggerType.SHORT_SWIPE_IN_UP,
                    FloatBallGestureType.SWIPE_IN_DOWN to GestureTriggerType.SHORT_SWIPE_IN_DOWN,
                ),
            ),
            Triple(
                R.string.side_gestures_compound_group_down_first,
                DialSectorColors[3] to DialSectorStrongColors[3],
                listOf(
                    FloatBallGestureType.SWIPE_DOWN_RETURN to GestureTriggerType.SHORT_SWIPE_DOWN_AND_BACK,
                    FloatBallGestureType.SWIPE_DOWN_IN to GestureTriggerType.SHORT_SWIPE_DOWN_IN,
                ),
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groups.forEach { (titleRes, colorPair, items) ->
            val (accent, foreground) = colorPair
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.08f))
                    .border(0.75.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(foreground),
                    )
                    Text(
                        text = stringResource(titleRes),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = foreground,
                    )
                }
                items.forEachIndexed { index, (type, iconTrigger) ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(accent.copy(alpha = 0.16f)),
                        )
                    }
                    val action = settings.floatBallGestureActions[type] ?: GestureAction.None
                    val shortLabel = when (type) {
                        FloatBallGestureType.SWIPE_UP_RETURN,
                        FloatBallGestureType.SWIPE_SIDE_RETURN,
                        FloatBallGestureType.SWIPE_DOWN_RETURN,
                        -> stringResource(R.string.message_return_chip_label)
                        FloatBallGestureType.SWIPE_UP_IN,
                        FloatBallGestureType.SWIPE_DOWN_IN,
                        -> stringResource(R.string.side_gestures_dial_dir_in)
                        FloatBallGestureType.SWIPE_IN_UP -> stringResource(R.string.side_gestures_dial_dir_up)
                        FloatBallGestureType.SWIPE_IN_DOWN -> stringResource(R.string.side_gestures_dial_dir_down)
                        else -> floatBallGestureLabel(type)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.width(54.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            CompoundTrajectoryIcon(
                                side = PanelSide.LEFT,
                                trigger = iconTrigger,
                                color = foreground,
                                modifier = Modifier.size(width = 40.dp, height = 28.dp),
                            )
                            Text(
                                text = shortLabel,
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.Medium,
                                color = summaryColor,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DialSlotChip(
                            label = shortLabel,
                            action = action,
                            settings = settings,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenActionPick(type) },
                            onLongPress = if (action is GestureAction.ExecuteShellCommand ||
                                action is GestureAction.QuickLauncher
                            ) {
                                { onLongPressSlot(type) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 手势分组小标题（穷尽 when，新增分组会编译报错提醒补文案）。 */
@Composable

internal fun floatBallGestureGroupTitle(group: FloatBallGestureGroup): String = when (group) {

    FloatBallGestureGroup.DOWN_SWIPE -> stringResource(R.string.float_ball_gesture_group_down_swipe)

    FloatBallGestureGroup.UP_SWIPE -> stringResource(R.string.float_ball_gesture_group_up_swipe)

    FloatBallGestureGroup.SIDE_SWIPE -> stringResource(R.string.float_ball_gesture_group_side_swipe)

    FloatBallGestureGroup.TAP -> stringResource(R.string.float_ball_gesture_group_tap)

}



@Composable

private fun SettingsCardScope.FloatBallGestureActionRow(

    type: FloatBallGestureType,

    settings: AppSettings,

    title: String,

    action: GestureAction,

    enabled: Boolean,

    showSettings: Boolean,

    onClick: () -> Unit,

    onSettingsClick: (() -> Unit)? = null

) {

    SettingNavigationRow(

        icon = { label ->

            FloatBallGestureIcon(

                type = type,

                settings = settings,

                contentDescription = label,

                modifier = Modifier.size(22.dp)

            )

        },

        title = title,

        subtitle = gestureActionSettingSubtitle(action, settings),

        enabled = enabled,

        onClick = onClick,

        trailingContent = {

            GestureActionSettingTrailing(

                action = action,

                enabled = enabled,

                showSettings = showSettings,

                onSettingsClick = onSettingsClick,

                activityShortcuts = settings.activityShortcuts,

                shellCommands = settings.shellCommands,

                onClick = onClick

            )

        }

    )

}



@Composable

fun floatBallGestureLabel(type: FloatBallGestureType): String = when (type) {

    FloatBallGestureType.SWIPE_UP_SHORT -> stringResource(R.string.float_ball_gesture_swipe_up_short)

    FloatBallGestureType.SWIPE_UP_LONG -> stringResource(R.string.float_ball_gesture_swipe_up_long)

    FloatBallGestureType.SWIPE_UP_RETURN -> stringResource(R.string.float_ball_gesture_swipe_up_return)

    FloatBallGestureType.SWIPE_UP_IN -> stringResource(R.string.float_ball_gesture_swipe_up_in)

    FloatBallGestureType.SWIPE_DOWN_SHORT -> stringResource(R.string.float_ball_gesture_swipe_down_short)

    FloatBallGestureType.SWIPE_DOWN_LONG -> stringResource(R.string.float_ball_gesture_swipe_down_long)

    FloatBallGestureType.SWIPE_DOWN_RETURN -> stringResource(R.string.float_ball_gesture_swipe_down_return)

    FloatBallGestureType.SWIPE_DOWN_IN -> stringResource(R.string.float_ball_gesture_swipe_down_in)

    FloatBallGestureType.SWIPE_SIDE_SHORT -> stringResource(R.string.float_ball_gesture_swipe_side_short)

    FloatBallGestureType.SWIPE_SIDE_LONG -> stringResource(R.string.float_ball_gesture_swipe_side_long)

    FloatBallGestureType.SWIPE_SIDE_RETURN -> stringResource(R.string.float_ball_gesture_swipe_side_return)

    FloatBallGestureType.SWIPE_IN_DOWN -> stringResource(R.string.float_ball_gesture_swipe_in_down)

    FloatBallGestureType.SWIPE_IN_UP -> stringResource(R.string.float_ball_gesture_swipe_in_up)

    FloatBallGestureType.SINGLE_TAP -> stringResource(R.string.float_ball_gesture_single_tap)

    FloatBallGestureType.DOUBLE_TAP -> stringResource(R.string.float_ball_gesture_double_tap)

    FloatBallGestureType.LONG_PRESS -> stringResource(R.string.float_ball_gesture_long_press)

}


