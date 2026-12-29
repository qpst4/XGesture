package com.slideindex.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureAngle
import com.slideindex.app.gesture.GestureSlotClipboardCodec
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SwipeDirection
import com.slideindex.app.gesture.SwipeDirectionFamily
import com.slideindex.app.gesture.forSide
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SwipeHoverDurationLimits
import com.slideindex.app.settings.slotAction
import com.slideindex.app.settings.defaultTriggerModeFor
import com.slideindex.app.settings.slotTriggerMode
import com.slideindex.app.settings.gestureConfigSide
import com.slideindex.app.settings.primaryTriggerHandle
import com.slideindex.app.settings.triggerGroupCount
import com.slideindex.app.settings.triggerGroupIndexOf
import com.slideindex.app.settings.triggerHandle
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixHintText
import com.slideindex.app.ui.miuix.MiuixInsetCardComponentMargin
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.miuix.MiuixTabSettingsCard
import com.slideindex.app.ui.miuix.MiuixDialogActionButton
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SideGestureDistanceTab {
    Dial,
    Hover,
    Compound,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SideGestureSettingsScreen(
    side: PanelSide,
    handleId: String,
    settings: AppSettings,
    serviceEnabled: Boolean,
    layoutPreviewVisible: Boolean,
    onBack: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenDesignSettings: () -> Unit,
    onOpenDefaultModePick: () -> Unit,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    /** 长按「粘贴」：把复制来的「操作类型 + 触发模式」写到目标槽位（可跨触钮/跨侧/跨档）。 */
    onApplySlotConfig: (GestureTriggerType, GestureAction, GestureTriggerMode) -> Unit =
        { _, _, _ -> },
    onAlignOppositeGesturesChange: (enabled: Boolean, mirrorSourceSide: PanelSide?) -> Unit = { _, _ -> },
    onSwipeHoverDurationChange: (Int) -> Unit = {},
    onEdgeLongPressChange: (Int) -> Unit = {},
    onPreviewStart: () -> Unit = {},
    onPreviewStop: () -> Unit = {},
    onPassthroughChange: ((Boolean) -> Unit)? = null,
) {
    // 序号按「该侧」取：底部 / 顶部与左右无关，不能拿只含左右的 `triggerCollectionEntries()` 去查
    // （那样永远兜底成 1，见 `triggerGroupIndexOf`）。
    val groupIndex = settings.triggerGroupIndexOf(side, handleId)
    val groupCount = settings.triggerGroupCount(side)
    val selectedHandle = settings.triggerHandle(side, handleId)
        ?: settings.primaryTriggerHandle(side)
    val baseTitle = when (side) {
        PanelSide.LEFT -> stringResource(R.string.side_gestures_left_title)
        PanelSide.RIGHT -> stringResource(R.string.side_gestures_right_title)
        PanelSide.BOTTOM -> stringResource(R.string.side_gestures_bottom_title)
        PanelSide.TOP -> stringResource(R.string.side_gestures_top_title)
    }
    val title = if (groupCount > 1 && groupIndex != null) {
        "$baseTitle · ${groupIndex + 1}"
    } else {
        baseTitle
    }

    // 「边缘透传」只对装了 LSPosed 且模块生效的用户展示：未生效时关着就整行隐藏，
    // 避免日常用户每天看到一张点了也没反应的卡；状态未知先置灰等探针。
    val moduleReady = rememberPassthroughModuleReady(enabled = onPassthroughChange != null)
    val passthroughVisibility = triggerPassthroughVisibility(moduleReady, selectedHandle.passthrough)

    TriggerHandlePreviewLifecycle(
        enabled = serviceEnabled && !settings.triggerLayoutPreviewEnabled &&
            (onPassthroughChange != null || !selectedHandle.passthrough),
        side = side,
        handleId = handleId,
        onPreviewStart = { _, _ -> onPreviewStart() },
        onPreviewStop = onPreviewStop,
    )

    val slotSide = settings.gestureConfigSide(side, handleId)
    val context = LocalContext.current
    // 长按弹出的「复制 / 粘贴」菜单：记录目标手势，并先看一眼剪贴板里有没有可粘贴的设置。
    var slotMenuTrigger by remember { mutableStateOf<GestureTriggerType?>(null) }
    var slotClipboardAvailable by remember { mutableStateOf(false) }
    val openSlotMenu: (GestureTriggerType) -> Unit = { trigger ->
        slotMenuTrigger = trigger
        slotClipboardAvailable =
            GestureSlotClipboardCodec.decode(readClipboardText(context)) != null
    }
    var showMirrorDirectionDialog by remember { mutableStateOf(false) }
    // 进子页再返回要停留原 tab：用 rememberPagerState（自动 saveable 随返回栈保留）。
    val pagerState = rememberPagerState(pageCount = { SideGestureDistanceTab.entries.size })
    val pagerScope = rememberCoroutineScope()
    val showAlignGesturesSwitch = side.isHorizontalEdge &&
        settings.triggerHandle(PanelSide.LEFT, handleId) != null &&
        settings.triggerHandle(PanelSide.RIGHT, handleId) != null

    val triggerModeSectionTitle = stringResource(R.string.side_gestures_trigger_mode_section)
    val behaviorSectionTitle = stringResource(R.string.side_gestures_behavior_section)
    val swipeDirectionsSectionTitle = stringResource(R.string.side_gestures_swipe_directions_section)
    val hoverDurationSummary = stringResource(R.string.side_gestures_hover_duration_desc)
    val compoundHint = stringResource(R.string.side_gestures_inward_branch_hint)
    val compoundInwardGroupTitle = stringResource(R.string.side_gestures_compound_group_inward)
    val compoundAlongGroupTitle = stringResource(R.string.side_gestures_compound_group_along)
    val upFirstGroupTitle = stringResource(R.string.side_gestures_compound_group_up_first)
    val downFirstGroupTitle = stringResource(R.string.side_gestures_compound_group_down_first)
    val longPressDurationTitle = stringResource(R.string.side_gestures_long_press_duration)
    val longPressDurationSummary = stringResource(R.string.side_gestures_long_press_duration_summary)
    val hoverDurationTitle = stringResource(R.string.side_gestures_hover_duration)
    val resources = LocalContext.current.resources
    val distanceTabs = SideGestureDistanceTab.entries.map { tab ->
        stringResource(
            when (tab) {
                SideGestureDistanceTab.Dial -> R.string.side_gestures_tab_direct_dial
                SideGestureDistanceTab.Hover -> R.string.side_gestures_tab_hover
                SideGestureDistanceTab.Compound -> R.string.side_gestures_tab_compound
            },
        )
    }

    if (layoutPreviewVisible) {
        if (settings.triggerLayoutPreviewEnabled) {
            TriggerLayoutPreview(settings)
        }
        val focusedSettings = settings.takeIf { !it.triggerLayoutPreviewEnabled && (onPassthroughChange != null || selectedHandle.passthrough) }
        FocusedSideTriggerLayoutPreview(focusedSettings, side, handleId)
    }
    val showPassthroughRow = onPassthroughChange != null &&
        passthroughVisibility != PassthroughRowVisibility.Hidden
    val passthroughSubtitle = when {
        passthroughVisibility == PassthroughRowVisibility.Disabled ->
            stringResource(R.string.trigger_passthrough_module_checking)
        moduleReady == false && selectedHandle.passthrough ->
            stringResource(R.string.trigger_passthrough_module_inactive)
        else -> stringResource(R.string.trigger_passthrough_desc)
    }

    SettingsLazyScreenScaffold(
        title = title,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (selectedHandle.passthrough) {
            if (showPassthroughRow) {
                groupedCardItems(
                    keyPrefix = "trigger-passthrough",
                    items = listOf(settingsCardScopeItem("enabled") {
                        SettingSwitchRow(
                            title = stringResource(R.string.trigger_passthrough_title),
                            subtitle = passthroughSubtitle,
                            checked = selectedHandle.passthrough,
                            enabled = serviceEnabled && passthroughVisibility == PassthroughRowVisibility.Enabled,
                            onCheckedChange = onPassthroughChange!!,
                        )
                    }),
                )
            }
            groupedCardItems(
                keyPrefix = "passthrough-layout",
                items = listOf(settingsCardScopeItem("layout") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Animation", contentDescription = label) },
                        title = stringResource(R.string.side_gestures_handle_section),
                        subtitle = stringResource(R.string.trigger_passthrough_desc),
                        onClick = onOpenAppearanceSettings,
                    )
                }),
            )
            return@SettingsLazyScreenScaffold
        }
        settingsLazySmallTitle(
            key = "section-swipe-directions",
            title = swipeDirectionsSectionTitle,
        )

        val mirrorActive = showAlignGesturesSwitch && selectedHandle.alignOppositeGestures
        item(key = "swipe-distance-tab-card") {
            MiuixTabSettingsCard(
                tabs = distanceTabs,
                selectedTabIndex = pagerState.targetPage,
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
                    when (SideGestureDistanceTab.entries[page]) {
                        SideGestureDistanceTab.Dial -> {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SideGestureDialBoard(
                                    side = side,
                                    slotSide = slotSide,
                                    handleId = handleId,
                                    settings = settings,
                                    angle = settings.gestureAngles.forSide(side),
                                    hoverMode = false,
                                    mirrorActive = mirrorActive,
                                    onOpenSlotConfig = onOpenSlotConfig,
                                    onLongPressSlot = openSlotMenu,
                                )
                                MiuixSliderRow(
                                    title = longPressDurationTitle,
                                    summary = longPressDurationSummary,
                                    value = settings.edgeLongPressMs.toFloat(),
                                    valueRange = 200f..1200f,
                                    steps = 9,
                                    enabled = serviceEnabled,
                                    insideMargin = PaddingValues(top = 6.dp, bottom = 2.dp),
                                    commitOnFinish = true,
                                    formatLabel = { ms ->
                                        resources.getString(
                                            R.string.side_gestures_long_press_duration_value,
                                            ms.roundToInt(),
                                        )
                                    },
                                    onValueChange = { onEdgeLongPressChange(it.roundToInt()) },
                                )
                            }
                        }

                        SideGestureDistanceTab.Hover -> {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SideGestureDialBoard(
                                    side = side,
                                    slotSide = slotSide,
                                    handleId = handleId,
                                    settings = settings,
                                    angle = settings.gestureAngles.forSide(side),
                                    hoverMode = true,
                                    mirrorActive = mirrorActive,
                                    onOpenSlotConfig = onOpenSlotConfig,
                                    onLongPressSlot = openSlotMenu,
                                )
                                MiuixSliderRow(
                                    title = hoverDurationTitle,
                                    summary = hoverDurationSummary,
                                    value = settings.swipeHoverDurationMs.toFloat(),
                                    valueRange = SwipeHoverDurationLimits.MIN_MS.toFloat()..SwipeHoverDurationLimits.MAX_MS.toFloat(),
                                    enabled = serviceEnabled,
                                    insideMargin = PaddingValues(top = 6.dp, bottom = 2.dp),
                                    steps = 0,
                                    showKeyPoints = true,
                                    keyPoints = SwipeHoverDurationLimits.UI_KEY_POINTS,
                                    commitOnFinish = true,
                                    formatLabel = { ms ->
                                        resources.getString(
                                            R.string.side_gestures_hover_duration_value,
                                            ms.roundToInt(),
                                        )
                                    },
                                    onValueChange = { onSwipeHoverDurationChange(it.roundToInt()) },
                                )
                            }
                        }

                        SideGestureDistanceTab.Compound -> {
                            CompoundGestureDialBoard(
                                side = side,
                                slotSide = slotSide,
                                handleId = handleId,
                                settings = settings,
                                compoundHint = compoundHint,
                                inwardGroupTitle = compoundInwardGroupTitle,
                                upFirstGroupTitle = upFirstGroupTitle,
                                downFirstGroupTitle = downFirstGroupTitle,
                                mirrorActive = mirrorActive,
                                onOpenSlotConfig = onOpenSlotConfig,
                                onLongPressSlot = openSlotMenu,
                            )
                        }
                    }
                }
            }
        }

        // 触发模式与「布局与行为」都不属于槽位本身：前者是设一次就不动的全局缺省，
        // 后者全是跳转子页的入口，一并放在槽位之后，让首屏直接给出槽位动作列表。
        val triggerModeItems = buildList {
            if (showAlignGesturesSwitch) {
                add(
                    settingsCardScopeItem("align-opposite-gestures") {
                        SettingSwitchRow(
                            title = stringResource(R.string.align_opposite_gestures),
                            subtitle = stringResource(R.string.align_opposite_gestures_desc),
                            checked = selectedHandle.alignOppositeGestures,
                            enabled = serviceEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    showMirrorDirectionDialog = true
                                } else {
                                    onAlignOppositeGesturesChange(false, null)
                                }
                            },
                        )
                    },
                )
            }
            if (showPassthroughRow) {
                add(
                    settingsCardScopeItem("trigger-passthrough") {
                        SettingSwitchRow(
                            title = stringResource(R.string.trigger_passthrough_title),
                            subtitle = passthroughSubtitle,
                            checked = selectedHandle.passthrough,
                            enabled = serviceEnabled && passthroughVisibility == PassthroughRowVisibility.Enabled,
                            onCheckedChange = onPassthroughChange!!,
                        )
                    },
                )
            }
        }
        if (triggerModeItems.isNotEmpty()) {
            settingsLazySmallTitle(
                key = "section-trigger-mode",
                title = triggerModeSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "side-gesture-trigger-mode",
                items = triggerModeItems,
            )
        }

        settingsLazySmallTitle(
            key = "section-behavior",
            title = behaviorSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "side-gesture-behavior",
            items = buildList {
                add(
                    settingsCardScopeItem("trigger-design") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Brush", contentDescription = label) },
                            title = stringResource(R.string.trigger_design_title),
                            subtitle = triggerDesignSummary(selectedHandle.design),
                            onClick = onOpenDesignSettings,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("trigger-appearance") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Animation", contentDescription = label) },
                            title = stringResource(R.string.trigger_appearance_title),
                            subtitle = triggerAppearanceSummary(settings, side, handleId),
                            onClick = onOpenAppearanceSettings,
                        )
                    },
                )
            },
        )

        item(key = "side-gesture-bottom-spacer") {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    AlignOppositeGesturesMirrorDialog(
        show = showMirrorDirectionDialog,
        currentSide = side,
        onDismiss = { showMirrorDirectionDialog = false },
        onCopyCurrentToOpposite = {
            showMirrorDirectionDialog = false
            onAlignOppositeGesturesChange(true, side)
        },
        onCopyOppositeToCurrent = {
            showMirrorDirectionDialog = false
            onAlignOppositeGesturesChange(true, side.opposite())
        },
    )

    SlotClipboardDialog(
        show = slotMenuTrigger != null,
        title = slotMenuTrigger?.let { triggerLabel(side, it) }.orEmpty(),
        clipboardAvailable = slotClipboardAvailable,
        onCopy = {
            val trigger = slotMenuTrigger
            if (trigger != null) {
                val action = settings.slotAction(slotSide, trigger, handleId)
                val mode = settings.slotTriggerMode(slotSide, trigger, handleId)
                writeClipboardText(context, GestureSlotClipboardCodec.encode(action, mode))
                Toast.makeText(
                    context,
                    R.string.side_gestures_slot_copy_done,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            slotMenuTrigger = null
        },
        onPaste = {
            val trigger = slotMenuTrigger
            val snapshot = GestureSlotClipboardCodec.decode(readClipboardText(context))
            if (trigger != null && snapshot != null) {
                onApplySlotConfig(
                    trigger,
                    snapshot.action,
                    GestureSlotClipboardCodec.resolvePasteMode(snapshot, trigger),
                )
                Toast.makeText(
                    context,
                    R.string.side_gestures_slot_paste_done,
                    Toast.LENGTH_SHORT,
                ).show()
            } else if (trigger != null) {
                Toast.makeText(
                    context,
                    R.string.side_gestures_slot_paste_empty,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            slotMenuTrigger = null
        },
        onDismiss = { slotMenuTrigger = null },
    )
}

/**
 * 长按手势行弹出的「复制 / 粘贴」菜单。
 *
 * 复制的只有**操作类型 + 触发模式**（看见的那一行副标题就是这两样），
 * 所以粘贴可以跨触钮、跨左右侧、跨「按应用分档」，因为它只是一段文本。
 */
@Composable
private fun SlotClipboardDialog(
    show: Boolean,
    title: String,
    clipboardAvailable: Boolean,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
) {
    MiuixAdaptiveDialog(
        show = show,
        title = title,
        onDismissRequest = onDismiss,
        summary = stringResource(R.string.side_gestures_slot_clipboard_summary),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            MiuixDialogActionButton(
                text = stringResource(R.string.side_gestures_slot_copy),
                onClick = onCopy,
                modifier = Modifier.fillMaxWidth(),
                role = GlassDialogButtonRole.Primary,
            )
            // 剪贴板里不是手势设置时直接置灰，避免点了没反应。
            MiuixDialogActionButton(
                text = stringResource(R.string.side_gestures_slot_paste),
                onClick = onPaste,
                modifier = Modifier.fillMaxWidth(),
                enabled = clipboardAvailable,
            )
            MiuixDialogActionButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 读剪贴板第一项纯文本；没有文本 / 读不到（后台无焦点）都返回 null。 */
private fun readClipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = runCatching { manager.primaryClip }.getOrNull() ?: return null
    if (clip.itemCount == 0) return null
    return runCatching { clip.getItemAt(0).coerceToText(context)?.toString() }.getOrNull()
}

private fun writeClipboardText(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    runCatching { manager.setPrimaryClip(ClipData.newPlainText(CLIPBOARD_LABEL, text)) }
}

private const val CLIPBOARD_LABEL = "XGesture"

/** 组合页的一条路径：短滑档 + 可选长滑档（折返只有短滑档）。 */
private data class CompoundSlotPath(
    val shortTrigger: GestureTriggerType,
    val longTrigger: GestureTriggerType? = null,
) {
    val tiers: List<GestureTriggerType> get() = listOfNotNull(shortTrigger, longTrigger)
}

/** 先向内侧滑（内滑起手）的组合路径。 */
private fun inwardCompoundPaths(): List<CompoundSlotPath> = listOf(
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_IN_UP, GestureTriggerType.LONG_SWIPE_IN_UP),
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_IN_DOWN, GestureTriggerType.LONG_SWIPE_IN_DOWN),
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_IN_AND_BACK),
)

/** 先沿边滑（上/下起手，顶底边为左/右）的组合路径。 */
private fun alongCompoundPaths(): List<CompoundSlotPath> = listOf(
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_UP_IN, GestureTriggerType.LONG_SWIPE_UP_IN),
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_DOWN_IN, GestureTriggerType.LONG_SWIPE_DOWN_IN),
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_UP_AND_BACK),
    CompoundSlotPath(GestureTriggerType.SHORT_SWIPE_DOWN_AND_BACK),
)

private enum class SideGestureSlotTitleStyle {
    SlotLabel,
    TriggerLabel,
}

private fun sideGestureSlotCardItems(
    settings: AppSettings,
    slotSide: PanelSide,
    handleId: String,
    side: PanelSide,
    triggers: List<GestureTriggerType>,
    titleStyle: SideGestureSlotTitleStyle,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
    rowInsideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
): List<CardItem> = buildList {
    triggers.forEach { trigger ->
        add(
            settingsCardScopeItem("slot-${trigger.name}") {
                val label = when (titleStyle) {
                    SideGestureSlotTitleStyle.SlotLabel -> triggerSlotLabel(side, trigger)
                    SideGestureSlotTitleStyle.TriggerLabel -> triggerLabel(side, trigger)
                }
                GestureSlotRow(
                    side = side,
                    trigger = trigger,
                    label = label,
                    action = settings.slotAction(slotSide, trigger, handleId),
                    appSettings = settings,
                    // 单击/双击固定松手触发、不可选，行里就不再挂触发模式标签，避免显示"默认"误导。
                    modeLabel = if (trigger.isTapFixedOnRelease) {
                        null
                    } else {
                        triggerModeLabel(settings.slotTriggerMode(slotSide, trigger, handleId))
                    },
                    onClick = { onOpenSlotConfig(trigger) },
                    onLongPress = { onLongPressSlot(trigger) },
                    insideMargin = rowInsideMargin,
                )
            },
        )
    }
}

@Composable
private fun AlignOppositeGesturesMirrorDialog(
    show: Boolean,
    currentSide: PanelSide,
    onDismiss: () -> Unit,
    onCopyCurrentToOpposite: () -> Unit,
    onCopyOppositeToCurrent: () -> Unit,
) {
    val currentSideLabel = horizontalGestureSideLabel(currentSide)
    val oppositeSideLabel = horizontalGestureSideLabel(currentSide.opposite())

    // show 由调用方状态驱动，关闭时保留组合才有退出动画。
    MiuixAdaptiveDialog(
        show = show,
        title = stringResource(R.string.align_opposite_gestures_mirror_title),
        onDismissRequest = onDismiss,
        summary = stringResource(R.string.align_opposite_gestures_mirror_message),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            MiuixDialogActionButton(
                text = stringResource(R.string.align_opposite_gestures_use_this_side, currentSideLabel),
                onClick = onCopyCurrentToOpposite,
                modifier = Modifier.fillMaxWidth(),
                role = GlassDialogButtonRole.Primary,
            )
            MiuixDialogActionButton(
                text = stringResource(R.string.align_opposite_gestures_use_opposite_side, oppositeSideLabel),
                onClick = onCopyOppositeToCurrent,
                modifier = Modifier.fillMaxWidth(),
            )
            MiuixDialogActionButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun horizontalGestureSideLabel(side: PanelSide): String = when (side) {
    PanelSide.LEFT -> stringResource(R.string.trigger_side_left_item)
    PanelSide.RIGHT -> stringResource(R.string.trigger_side_right_item)
    else -> side.name
}

@Composable
private fun SettingsCardScope.GestureSlotRow(
    side: PanelSide,
    trigger: GestureTriggerType,
    label: String,
    action: GestureAction,
    appSettings: AppSettings? = null,
    modeLabel: String?,
    onClick: () -> Unit,
    /** 长按这一行（弹「复制 / 粘贴」菜单）；null = 不挂长按。 */
    onLongPress: (() -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    subtitleOverride: String? = null,
) {
    val baseSubtitle = gestureActionSettingSubtitle(action, appSettings)
    val subtitle = subtitleOverride ?: if (modeLabel == null) {
        baseSubtitle
    } else {
        listOf(baseSubtitle, modeLabel).joinToString(" · ")
    }
    val row: @Composable () -> Unit = {
        SettingNavigationRow(
            icon = { contentDescription ->
                GestureTriggerIcon(
                    side = side,
                    trigger = trigger,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(22.dp),
                )
            },
            title = label,
            subtitle = subtitle,
            onClick = onClick,
            insideMargin = insideMargin,
        )
    }
    if (onLongPress == null) {
        row()
    } else {
        // 标准行（Miuix ArrowPreference）在 Main 阶段就把按下一路消费掉了，所以**不能**用
        // combinedClickable 包一层：那个长按检测一旦发现事件被消费就提前放弃。
        // 这里改在 Initial 阶段（父节点先于子节点收到事件）自己计时，见 gestureSlotLongPress。
        val haptics = LocalHapticFeedback.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .gestureSlotLongPress {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
        ) {
            row()
        }
    }
}

/**
 * 给"自带点击"的行挂长按：在 [PointerEventPass.Initial] 阶段计时，不消费按下本身。
 *
 * 为什么必须用 Initial：Miuix 的行内部是 `clickable`，它在 Main 阶段按下就 `consume()`，
 * 于是 Main 阶段开始的任何长按检测（`combinedClickable`、`awaitLongPressOrCancellation`）
 * 都会因为"事件已被消费"直接返回 null —— 表现就是"长按没反应"。
 * Initial 阶段父节点比子节点先收到事件，此时还没人消费，计时才可靠。
 *
 * 真的触发了长按，就在 Initial 阶段把后续事件吞掉：行的 clickable 在 Main 阶段看到
 * consumed 会取消点击，于是松手不会再跳进配置页。
 */
@Composable
internal fun Modifier.gestureSlotLongPress(onLongPress: () -> Unit): Modifier {
    val current by rememberUpdatedState(onLongPress)
    // PointerInputScope 里没有 view（这个 Compose 版本没暴露），从组合里取。
    val hostView = LocalView.current
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var fired = false
            // 计时用主线程 postDelayed：Compose 里那个 AwaitPointerEventScope.withTimeoutOrNull 是
            // internal，公开的 awaitLongPressOrCancellation 又会因为"按下已被消费"提前返回；
            // postDelayed 与两者无关，稳。
            val longPressRunnable = Runnable {
                fired = true
                current()
            }
            hostView.postDelayed(longPressRunnable, viewConfiguration.longPressTimeoutMillis)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (fired) {
                        // 长按已触发：把后续事件（含抬手）全部吞掉，行自己的 clickable 就不会再跑 onClick。
                        event.changes.forEach { it.consume() }
                        if (change == null || !change.pressed) break
                        continue
                    }
                    if (change == null) break
                    val moved = (change.position - down.position).getDistance() >
                        viewConfiguration.touchSlop
                    if (!change.pressed || moved) break
                }
            } finally {
                hostView.removeCallbacks(longPressRunnable)
            }
        }
    }
}

@Composable
fun SettingsCardScope.SideGesturesEntryCard(onOpenLeft: () -> Unit, onOpenRight: () -> Unit) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("ArrowForward", contentDescription = label, mirrored = true) },
        title = stringResource(R.string.side_gestures_entry_left),
        subtitle = stringResource(R.string.side_gestures_entry_desc),
        onClick = onOpenLeft,
    )
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("ArrowForward", contentDescription = label, mirrored = true) },
        title = stringResource(R.string.side_gestures_entry_right),
        subtitle = stringResource(R.string.side_gestures_entry_desc),
        onClick = onOpenRight,
    )
}

private fun SwipeDirection.toFamily(): SwipeDirectionFamily = when (this) {
    SwipeDirection.IN -> SwipeDirectionFamily.IN
    SwipeDirection.UP_RIGHT -> SwipeDirectionFamily.UP_RIGHT
    SwipeDirection.DOWN_RIGHT -> SwipeDirectionFamily.DOWN_RIGHT
    SwipeDirection.UP -> SwipeDirectionFamily.UP
    SwipeDirection.DOWN -> SwipeDirectionFamily.DOWN
}

@Composable
private fun dialDirectionLabel(
    direction: SwipeDirection,
    side: PanelSide = PanelSide.LEFT,
): String = when (side) {
    PanelSide.TOP -> when (direction) {
        SwipeDirection.UP -> stringResource(R.string.side_gestures_dial_dir_left)
        SwipeDirection.UP_RIGHT -> stringResource(R.string.side_gestures_dial_dir_down_left)
        SwipeDirection.IN -> stringResource(R.string.side_gestures_dial_dir_in)
        SwipeDirection.DOWN_RIGHT -> stringResource(R.string.side_gestures_dial_dir_down_right)
        SwipeDirection.DOWN -> stringResource(R.string.side_gestures_dial_dir_right)
    }
    PanelSide.BOTTOM -> when (direction) {
        SwipeDirection.UP -> stringResource(R.string.side_gestures_dial_dir_left)
        SwipeDirection.UP_RIGHT -> stringResource(R.string.side_gestures_dial_dir_up_left)
        SwipeDirection.IN -> stringResource(R.string.side_gestures_dial_dir_in)
        SwipeDirection.DOWN_RIGHT -> stringResource(R.string.side_gestures_dial_dir_up_right)
        SwipeDirection.DOWN -> stringResource(R.string.side_gestures_dial_dir_right)
    }
    PanelSide.LEFT, PanelSide.RIGHT -> when (direction) {
        SwipeDirection.UP -> stringResource(R.string.side_gestures_dial_dir_up)
        SwipeDirection.UP_RIGHT -> stringResource(R.string.side_gestures_dial_dir_up_in)
        SwipeDirection.IN -> stringResource(R.string.side_gestures_dial_dir_in)
        SwipeDirection.DOWN_RIGHT -> stringResource(R.string.side_gestures_dial_dir_down_in)
        SwipeDirection.DOWN -> stringResource(R.string.side_gestures_dial_dir_down)
    }
}

@Composable
private fun dialTapLabel(trigger: GestureTriggerType): String = when {
    trigger.isSingleTap -> stringResource(R.string.side_gestures_dial_tap_single)
    trigger.isDoubleTap -> stringResource(R.string.side_gestures_dial_tap_double)
    trigger.isLongPress -> stringResource(R.string.side_gestures_dial_tap_long)
    else -> trigger.name
}

internal val DialSectorColors = listOf(
    Color(0xFFB39DDB),
    Color(0xFFF48FB1),
    Color(0xFF90CAF9),
    Color(0xFFA5D6A7),
    Color(0xFFFFCC80),
)

internal val DialSectorStrongColors = listOf(
    Color(0xFF7C4DFF),
    Color(0xFFD81B60),
    Color(0xFF2E7CF6),
    Color(0xFF2E9E5B),
    Color(0xFFEF6C00),
)

@Composable
private fun SideGestureDialBoard(
    side: PanelSide,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    angle: GestureAngle,
    hoverMode: Boolean,
    mirrorActive: Boolean,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val outline = MiuixTheme.colorScheme.outline
    val surface = MiuixTheme.colorScheme.surfaceContainerHigh
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val shortBadge = stringResource(R.string.side_gestures_dial_short_badge)
    val longBadge = stringResource(R.string.side_gestures_dial_long_badge)
    val hintText = stringResource(
        if (mirrorActive) R.string.side_gestures_dial_mirror_hint else R.string.side_gestures_dial_hint,
    )

    val directions = remember { SwipeDirection.ordered() }
    val tapTriggers = remember {
        listOf(
            GestureTriggerType.SHORT_SINGLE_TAP,
            GestureTriggerType.SHORT_DOUBLE_TAP,
            GestureTriggerType.SHORT_LONG_PRESS,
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
            // 背景层：柔和 5 方向彩色扇环 + 辐射分割线 + 贴边触钮指示条
            Canvas(
                modifier = Modifier
                    .matchParentSize(),
            ) {
                val radius = when (side) {
                    PanelSide.LEFT, PanelSide.RIGHT -> minOf(size.width * 0.92f, size.height * 0.52f)
                    PanelSide.BOTTOM, PanelSide.TOP -> minOf(size.width * 0.52f, size.height * 0.92f)
                }
                val center = when (side) {
                    PanelSide.LEFT -> Offset(0f, size.height / 2f)
                    PanelSide.RIGHT -> Offset(size.width, size.height / 2f)
                    PanelSide.BOTTOM -> Offset(size.width / 2f, size.height)
                    PanelSide.TOP -> Offset(size.width / 2f, 0f)
                }
                val ringRadius = radius * 0.88f
                val strokeWidth = 10.dp.toPx()
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                val boundaries = List(4) { angle.getDegree(it) }

                directions.forEachIndexed { index, _ ->
                    val startDeg = if (index == 0) 0f else boundaries[index - 1]
                    val endDeg = if (index == directions.lastIndex) 180f else boundaries[index]
                    val sweep = (endDeg - startDeg).coerceAtLeast(0f)
                    val startAngle = gestureDegreeToComposeAngle(side, startDeg)
                    val sweepAngle = if (side == PanelSide.RIGHT) -sweep else sweep
                    drawArc(
                        color = DialSectorColors[index % DialSectorColors.size].copy(alpha = 0.28f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth),
                    )
                    if (index > 0) {
                        val rad = Math.toRadians(gestureDegreeToComposeAngle(side, startDeg).toDouble())
                        drawLine(
                            color = outline.copy(alpha = 0.16f),
                            start = center,
                            end = Offset(
                                x = center.x + (radius * cos(rad)).toFloat(),
                                y = center.y + (radius * sin(rad)).toFloat(),
                            ),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                // 贴边触钮示意条
                val barThickness = 5.dp.toPx()
                when (side) {
                    PanelSide.LEFT -> drawRoundRect(
                        color = primary.copy(alpha = 0.72f),
                        topLeft = Offset(0f, size.height * 0.24f),
                        size = Size(barThickness, size.height * 0.52f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barThickness),
                    )
                    PanelSide.RIGHT -> drawRoundRect(
                        color = primary.copy(alpha = 0.72f),
                        topLeft = Offset(size.width - barThickness, size.height * 0.24f),
                        size = Size(barThickness, size.height * 0.52f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barThickness),
                    )
                    PanelSide.BOTTOM -> drawRoundRect(
                        color = primary.copy(alpha = 0.72f),
                        topLeft = Offset(size.width * 0.24f, size.height - barThickness),
                        size = Size(size.width * 0.52f, barThickness),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barThickness),
                    )
                    PanelSide.TOP -> drawRoundRect(
                        color = primary.copy(alpha = 0.72f),
                        topLeft = Offset(size.width * 0.24f, 0f),
                        size = Size(size.width * 0.52f, barThickness),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barThickness),
                    )
                }
            }

            if (side == PanelSide.BOTTOM || side == PanelSide.TOP) {
                HorizontalEdgeDialContent(
                    side = side,
                    slotSide = slotSide,
                    handleId = handleId,
                    settings = settings,
                    directions = directions,
                    tapTriggers = tapTriggers,
                    hoverMode = hoverMode,
                    shortBadge = shortBadge,
                    longBadge = longBadge,
                    onOpenSlotConfig = onOpenSlotConfig,
                    onLongPressSlot = onLongPressSlot,
                )
            } else {
                VerticalEdgeDialContent(
                    side = side,
                    slotSide = slotSide,
                    handleId = handleId,
                    settings = settings,
                    directions = directions,
                    tapTriggers = tapTriggers,
                    hoverMode = hoverMode,
                    shortBadge = shortBadge,
                    longBadge = longBadge,
                    onOpenSlotConfig = onOpenSlotConfig,
                    onLongPressSlot = onLongPressSlot,
                )
            }
        }

        Text(
            text = hintText,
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
private fun VerticalEdgeDialContent(
    side: PanelSide,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    directions: List<SwipeDirection>,
    tapTriggers: List<GestureTriggerType>,
    hoverMode: Boolean,
    shortBadge: String,
    longBadge: String,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val isRight = side == PanelSide.RIGHT
    val tapColumn: @Composable () -> Unit = {
        Column(
            modifier = Modifier.width(86.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            tapTriggers.forEach { trigger ->
                DialSlotChip(
                    label = dialTapLabel(trigger),
                    action = settings.slotAction(slotSide, trigger, handleId),
                    settings = settings,
                    showLabelWhenBound = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenSlotConfig(trigger) },
                    onLongPress = { onLongPressSlot(trigger) },
                )
            }
        }
    }
    val sectorColumn: @Composable (Modifier) -> Unit = { colModifier ->
        Column(
            modifier = colModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            directions.forEachIndexed { index, dir ->
                val indent = when (dir) {
                    SwipeDirection.UP, SwipeDirection.DOWN -> 0.dp
                    SwipeDirection.UP_RIGHT, SwipeDirection.DOWN_RIGHT -> 14.dp
                    SwipeDirection.IN -> 26.dp
                }
                val family = dir.toFamily()
                val padModifier = if (isRight) {
                    Modifier.padding(end = indent)
                } else {
                    Modifier.padding(start = indent)
                }
                DialDirectionGroup(
                    side = side,
                    direction = dir,
                    accent = DialSectorColors[index % DialSectorColors.size],
                    slotSide = slotSide,
                    handleId = handleId,
                    settings = settings,
                    hoverMode = hoverMode,
                    shortTrigger = family.shortTrigger,
                    longTrigger = family.longTrigger,
                    hoverTrigger = family.hoverTrigger,
                    shortBadge = shortBadge,
                    longBadge = longBadge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(padModifier),
                    onOpenSlotConfig = onOpenSlotConfig,
                    onLongPressSlot = onLongPressSlot,
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isRight) 12.dp else 14.dp,
                end = if (isRight) 14.dp else 12.dp,
                top = 14.dp,
                bottom = 14.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isRight) {
            sectorColumn(Modifier.weight(1f))
            tapColumn()
        } else {
            tapColumn()
            sectorColumn(Modifier.weight(1f))
        }
    }
}

@Composable
private fun HorizontalEdgeDialContent(
    side: PanelSide,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    directions: List<SwipeDirection>,
    tapTriggers: List<GestureTriggerType>,
    hoverMode: Boolean,
    shortBadge: String,
    longBadge: String,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val isTop = side == PanelSide.TOP
    val tapRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tapTriggers.forEach { trigger ->
                DialSlotChip(
                    label = dialTapLabel(trigger),
                    action = settings.slotAction(slotSide, trigger, handleId),
                    settings = settings,
                    showLabelWhenBound = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSlotConfig(trigger) },
                    onLongPress = { onLongPressSlot(trigger) },
                )
            }
        }
    }
    val directionsGrid: @Composable () -> Unit = {
        val dirGroup: @Composable (SwipeDirection, Modifier) -> Unit = { dir, groupModifier ->
            val index = directions.indexOf(dir).coerceAtLeast(0)
            val family = dir.toFamily()
            DialDirectionGroup(
                side = side,
                direction = dir,
                accent = DialSectorColors[index % DialSectorColors.size],
                slotSide = slotSide,
                handleId = handleId,
                settings = settings,
                hoverMode = hoverMode,
                shortTrigger = family.shortTrigger,
                longTrigger = family.longTrigger,
                hoverTrigger = family.hoverTrigger,
                shortBadge = shortBadge,
                longBadge = longBadge,
                modifier = groupModifier,
                onOpenSlotConfig = onOpenSlotConfig,
                onLongPressSlot = onLongPressSlot,
            )
        }
        val wingRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dirGroup(SwipeDirection.UP, Modifier.weight(1f))
                dirGroup(SwipeDirection.DOWN, Modifier.weight(1f))
            }
        }
        val diagRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dirGroup(SwipeDirection.UP_RIGHT, Modifier.weight(1f))
                dirGroup(SwipeDirection.DOWN_RIGHT, Modifier.weight(1f))
            }
        }
        val inwardRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Spacer(modifier = Modifier.weight(0.45f))
                dirGroup(SwipeDirection.IN, Modifier.weight(1.1f))
                Spacer(modifier = Modifier.weight(0.45f))
            }
        }
        // 对称 2 + 2 + 1 居中布局：顶边向内朝下，底边向内朝上。
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isTop) {
                wingRow()
                diagRow()
                inwardRow()
            } else {
                inwardRow()
                diagRow()
                wingRow()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isTop) {
            tapRow()
            directionsGrid()
        } else {
            directionsGrid()
            tapRow()
        }
    }
}

@Composable
private fun DialDirectionGroup(
    side: PanelSide,
    direction: SwipeDirection,
    accent: Color,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    hoverMode: Boolean,
    shortTrigger: GestureTriggerType,
    longTrigger: GestureTriggerType,
    hoverTrigger: GestureTriggerType,
    shortBadge: String,
    longBadge: String,
    modifier: Modifier = Modifier,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.08f))
            .border(0.75.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val dirLabel = dialDirectionLabel(direction, side)
            GestureTriggerIcon(
                side = side,
                trigger = if (hoverMode) hoverTrigger else shortTrigger,
                contentDescription = dirLabel,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = dirLabel,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
            )
        }
        if (hoverMode) {
            DialSlotChip(
                label = stringResource(R.string.side_gestures_tab_hover),
                action = settings.slotAction(slotSide, hoverTrigger, handleId),
                settings = settings,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenSlotConfig(hoverTrigger) },
                onLongPress = { onLongPressSlot(hoverTrigger) },
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DialSlotChip(
                    label = shortBadge,
                    action = settings.slotAction(slotSide, shortTrigger, handleId),
                    settings = settings,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSlotConfig(shortTrigger) },
                    onLongPress = { onLongPressSlot(shortTrigger) },
                )
                DialSlotChip(
                    label = longBadge,
                    action = settings.slotAction(slotSide, longTrigger, handleId),
                    settings = settings,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSlotConfig(longTrigger) },
                    onLongPress = { onLongPressSlot(longTrigger) },
                )
            }
        }
    }
}

@Composable
private fun CompoundGestureDialBoard(
    side: PanelSide,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    compoundHint: String,
    inwardGroupTitle: String,
    upFirstGroupTitle: String,
    downFirstGroupTitle: String,
    mirrorActive: Boolean,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surfaceContainerHigh
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val shortBadge = stringResource(R.string.side_gestures_dial_short_badge)
    val longBadge = stringResource(R.string.side_gestures_dial_long_badge)
    val hintText = stringResource(
        if (mirrorActive) R.string.side_gestures_dial_mirror_hint else R.string.side_gestures_dial_hint,
    )
    val inwardPaths = remember { inwardCompoundPaths() }
    val alongPaths = remember { alongCompoundPaths() }
    val upFirstPaths = remember(alongPaths) {
        listOfNotNull(alongPaths.getOrNull(0), alongPaths.getOrNull(2))
    }
    val downFirstPaths = remember(alongPaths) {
        listOfNotNull(alongPaths.getOrNull(1), alongPaths.getOrNull(3))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompoundStartGroupSection(
            title = inwardGroupTitle,
            side = side,
            slotSide = slotSide,
            handleId = handleId,
            settings = settings,
            paths = inwardPaths,
            accent = DialSectorColors[2],
            foreground = DialSectorStrongColors[2],
            shortBadge = shortBadge,
            longBadge = longBadge,
            onOpenSlotConfig = onOpenSlotConfig,
            onLongPressSlot = onLongPressSlot,
        )

        CompoundStartGroupSection(
            title = upFirstGroupTitle,
            side = side,
            slotSide = slotSide,
            handleId = handleId,
            settings = settings,
            paths = upFirstPaths,
            accent = DialSectorColors[0],
            foreground = DialSectorStrongColors[0],
            shortBadge = shortBadge,
            longBadge = longBadge,
            onOpenSlotConfig = onOpenSlotConfig,
            onLongPressSlot = onLongPressSlot,
        )

        CompoundStartGroupSection(
            title = downFirstGroupTitle,
            side = side,
            slotSide = slotSide,
            handleId = handleId,
            settings = settings,
            paths = downFirstPaths,
            accent = DialSectorColors[3],
            foreground = DialSectorStrongColors[3],
            shortBadge = shortBadge,
            longBadge = longBadge,
            onOpenSlotConfig = onOpenSlotConfig,
            onLongPressSlot = onLongPressSlot,
        )

        Text(
            text = hintText,
            style = MiuixTheme.textStyles.body2,
            color = summaryColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(
            text = compoundHint,
            style = MiuixTheme.textStyles.footnote1,
            color = summaryColor.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun CompoundStartGroupSection(
    title: String,
    side: PanelSide,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    paths: List<CompoundSlotPath>,
    accent: Color,
    foreground: Color,
    shortBadge: String,
    longBadge: String,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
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
                text = title,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.SemiBold,
                color = foreground,
            )
        }
        paths.forEachIndexed { index, path ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(accent.copy(alpha = 0.16f)),
                )
            }
            CompoundPathRowCard(
                side = side,
                path = path,
                foreground = foreground,
                slotSide = slotSide,
                handleId = handleId,
                settings = settings,
                shortBadge = shortBadge,
                longBadge = longBadge,
                onOpenSlotConfig = onOpenSlotConfig,
                onLongPressSlot = onLongPressSlot,
            )
        }
    }
}

@Composable
private fun compoundShortEndLabel(trigger: GestureTriggerType): String = when (trigger) {
    GestureTriggerType.SHORT_SWIPE_IN_UP,
    GestureTriggerType.LONG_SWIPE_IN_UP,
    -> stringResource(R.string.side_gestures_dial_dir_up)
    GestureTriggerType.SHORT_SWIPE_IN_DOWN,
    GestureTriggerType.LONG_SWIPE_IN_DOWN,
    -> stringResource(R.string.side_gestures_dial_dir_down)
    GestureTriggerType.SHORT_SWIPE_UP_IN,
    GestureTriggerType.LONG_SWIPE_UP_IN,
    GestureTriggerType.SHORT_SWIPE_DOWN_IN,
    GestureTriggerType.LONG_SWIPE_DOWN_IN,
    -> stringResource(R.string.side_gestures_dial_dir_in)
    GestureTriggerType.SHORT_SWIPE_IN_AND_BACK,
    GestureTriggerType.SHORT_SWIPE_UP_AND_BACK,
    GestureTriggerType.SHORT_SWIPE_DOWN_AND_BACK,
    -> stringResource(R.string.message_return_chip_label)
    else -> trigger.name
}

@Composable
private fun CompoundPathRowCard(
    side: PanelSide,
    path: CompoundSlotPath,
    foreground: Color,
    slotSide: PanelSide,
    handleId: String,
    settings: AppSettings,
    shortBadge: String,
    longBadge: String,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
) {
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val shortEndLabel = compoundShortEndLabel(path.shortTrigger)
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
                side = side,
                trigger = path.shortTrigger,
                color = foreground,
                modifier = Modifier.size(width = 40.dp, height = 28.dp),
            )
            Text(
                text = shortEndLabel,
                style = MiuixTheme.textStyles.footnote2,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DialSlotChip(
                label = shortBadge,
                action = settings.slotAction(slotSide, path.shortTrigger, handleId),
                settings = settings,
                modifier = Modifier.weight(1f),
                onClick = { onOpenSlotConfig(path.shortTrigger) },
                onLongPress = { onLongPressSlot(path.shortTrigger) },
            )
            val longTrigger = path.longTrigger
            if (longTrigger != null) {
                DialSlotChip(
                    label = longBadge,
                    action = settings.slotAction(slotSide, longTrigger, handleId),
                    settings = settings,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSlotConfig(longTrigger) },
                    onLongPress = { onLongPressSlot(longTrigger) },
                )
            }
        }
    }
}

/**
 * 组合手势迷你轨迹图：起点实心小圆点代表贴边按下的位置，折线/圆弧折返箭头直观标示两段滑动方向。
 * 以 [PanelSide.LEFT] 为基准定义坐标，其余侧边做镜像/旋转变换。
 */
@Composable
internal fun CompoundTrajectoryIcon(
    side: PanelSide,
    trigger: GestureTriggerType,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val trackMuted = MiuixTheme.colorScheme.outline.copy(alpha = 0.28f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 2.2.dp.toPx()
        val headLen = 5.5.dp.toPx()

        fun mapPt(nx: Float, ny: Float): Offset {
            // 基准坐标系：PanelSide.LEFT，nx=0 靠左边缘，ny=0 顶部，ny=1 底部
            val px = when (side) {
                PanelSide.LEFT -> nx
                PanelSide.RIGHT -> 1f - nx
                PanelSide.BOTTOM -> ny
                PanelSide.TOP -> 1f - ny
            }
            val py = when (side) {
                PanelSide.LEFT, PanelSide.RIGHT -> ny
                PanelSide.BOTTOM -> 1f - nx
                PanelSide.TOP -> nx
            }
            return Offset(px * w, py * h)
        }

        val isUTurn = trigger == GestureTriggerType.SHORT_SWIPE_IN_AND_BACK ||
            trigger == GestureTriggerType.SHORT_SWIPE_UP_AND_BACK ||
            trigger == GestureTriggerType.SHORT_SWIPE_DOWN_AND_BACK

        val path = Path()
        val startPt: Offset
        val prevPt: Offset
        val endPt: Offset

        if (isUTurn) {
            when (trigger) {
                GestureTriggerType.SHORT_SWIPE_IN_AND_BACK -> {
                    val p0 = mapPt(0.16f, 0.34f)
                    val p1 = mapPt(0.64f, 0.34f)
                    val ctrl = mapPt(0.88f, 0.50f)
                    val p2 = mapPt(0.64f, 0.66f)
                    val p3 = mapPt(0.22f, 0.66f)
                    path.moveTo(p0.x, p0.y)
                    path.lineTo(p1.x, p1.y)
                    path.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    path.lineTo(p3.x, p3.y)
                    startPt = p0
                    prevPt = p2
                    endPt = p3
                }
                GestureTriggerType.SHORT_SWIPE_UP_AND_BACK -> {
                    val p0 = mapPt(0.34f, 0.78f)
                    val p1 = mapPt(0.34f, 0.32f)
                    val ctrl = mapPt(0.49f, 0.10f)
                    val p2 = mapPt(0.64f, 0.32f)
                    val p3 = mapPt(0.64f, 0.74f)
                    path.moveTo(p0.x, p0.y)
                    path.lineTo(p1.x, p1.y)
                    path.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    path.lineTo(p3.x, p3.y)
                    startPt = p0
                    prevPt = p2
                    endPt = p3
                }
                else -> {
                    val p0 = mapPt(0.34f, 0.22f)
                    val p1 = mapPt(0.34f, 0.68f)
                    val ctrl = mapPt(0.49f, 0.90f)
                    val p2 = mapPt(0.64f, 0.68f)
                    val p3 = mapPt(0.64f, 0.26f)
                    path.moveTo(p0.x, p0.y)
                    path.lineTo(p1.x, p1.y)
                    path.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    path.lineTo(p3.x, p3.y)
                    startPt = p0
                    prevPt = p2
                    endPt = p3
                }
            }
        } else {
            val pts: List<Offset> = when (trigger) {
                GestureTriggerType.SHORT_SWIPE_IN_UP,
                GestureTriggerType.LONG_SWIPE_IN_UP,
                -> listOf(mapPt(0.16f, 0.72f), mapPt(0.68f, 0.72f), mapPt(0.68f, 0.22f))

                GestureTriggerType.SHORT_SWIPE_IN_DOWN,
                GestureTriggerType.LONG_SWIPE_IN_DOWN,
                -> listOf(mapPt(0.16f, 0.28f), mapPt(0.68f, 0.28f), mapPt(0.68f, 0.78f))

                GestureTriggerType.SHORT_SWIPE_UP_IN,
                GestureTriggerType.LONG_SWIPE_UP_IN,
                -> listOf(mapPt(0.24f, 0.78f), mapPt(0.24f, 0.28f), mapPt(0.80f, 0.28f))

                GestureTriggerType.SHORT_SWIPE_DOWN_IN,
                GestureTriggerType.LONG_SWIPE_DOWN_IN,
                -> listOf(mapPt(0.24f, 0.22f), mapPt(0.24f, 0.72f), mapPt(0.80f, 0.72f))

                else -> listOf(mapPt(0.18f, 0.5f), mapPt(0.80f, 0.5f))
            }
            path.moveTo(pts.first().x, pts.first().y)
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x, pts[i].y)
            }
            startPt = pts.first()
            prevPt = pts[pts.size - 2]
            endPt = pts.last()
        }

        drawPath(
            path = path,
            color = trackMuted,
            style = Stroke(width = stroke + 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = color.copy(alpha = 0.9f),
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // 终点箭头
        val dx = endPt.x - prevPt.x
        val dy = endPt.y - prevPt.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val ux = dx / len
        val uy = dy / len
        val nx = -uy
        val ny = ux
        val arrowPath = Path().apply {
            moveTo(endPt.x - ux * headLen + nx * (headLen * 0.55f), endPt.y - uy * headLen + ny * (headLen * 0.55f))
            lineTo(endPt.x, endPt.y)
            lineTo(endPt.x - ux * headLen - nx * (headLen * 0.55f), endPt.y - uy * headLen - ny * (headLen * 0.55f))
        }
        drawPath(
            path = arrowPath,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // 起点圆点
        drawCircle(color = color, radius = 3.2.dp.toPx(), center = startPt)
    }
}

@Composable
internal fun DialSlotChip(
    label: String,
    action: GestureAction,
    settings: AppSettings,
    modifier: Modifier = Modifier,
    showLabelWhenBound: Boolean = false,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val isBound = action !is GestureAction.None
    val primary = MiuixTheme.colorScheme.primary
    val onSurface = MiuixTheme.colorScheme.onSurface
    val muted = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val containerColor = if (isBound) {
        primary.copy(alpha = 0.14f)
    } else {
        MiuixTheme.colorScheme.surface.copy(alpha = 0.85f)
    }
    val borderColor = if (isBound) {
        primary.copy(alpha = 0.36f)
    } else {
        MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)
    }
    val haptics = LocalHapticFeedback.current
    val actionText = if (isBound) gestureActionLabel(action, settings) else label
    val chipHeight = if (showLabelWhenBound && isBound) 46.dp else 40.dp
    val longPressMod = if (onLongPress != null) {
        Modifier.gestureSlotLongPress {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongPress()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .height(chipHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(10.dp))
            .then(longPressMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isBound && showLabelWhenBound) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.footnote2,
                    color = primary.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    GestureActionTargetIcon(
                        action = action,
                        activityShortcuts = settings.activityShortcuts,
                        shellCommands = settings.shellCommands,
                        size = 14.dp,
                        contentDescription = actionText,
                    )
                    Text(
                        text = actionText,
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = onSurface,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            animationMode = MarqueeAnimationMode.Immediately,
                            initialDelayMillis = 2000,
                            repeatDelayMillis = 2500,
                            velocity = 20.dp,
                        ),
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (isBound) {
                    GestureActionTargetIcon(
                        action = action,
                        activityShortcuts = settings.activityShortcuts,
                        shellCommands = settings.shellCommands,
                        size = 15.dp,
                        contentDescription = actionText,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(muted.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = muted,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Text(
                    text = actionText,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (isBound) FontWeight.Medium else FontWeight.Normal,
                    color = if (isBound) onSurface else muted,
                    maxLines = 1,
                    overflow = if (isBound) TextOverflow.Clip else TextOverflow.Ellipsis,
                    modifier = if (isBound) {
                        Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            animationMode = MarqueeAnimationMode.Immediately,
                            initialDelayMillis = 2000,
                            repeatDelayMillis = 2500,
                            velocity = 20.dp,
                        )
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

private fun gestureDegreeToComposeAngle(side: PanelSide, degree: Float): Float = when (side) {
    PanelSide.LEFT -> degree - 90f
    PanelSide.RIGHT -> -90f - degree
    PanelSide.BOTTOM -> 180f + degree
    PanelSide.TOP -> degree
}
