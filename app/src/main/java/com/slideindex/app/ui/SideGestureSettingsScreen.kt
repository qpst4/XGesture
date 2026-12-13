package com.slideindex.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.slideindex.app.gesture.GestureSlotClipboardCodec
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SwipeDirectionFamily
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
import com.slideindex.app.ui.miuix.MiuixGroupedTabSettingsCard
import com.slideindex.app.ui.miuix.MiuixDialogActionButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.roundToInt

private enum class SideGestureDistanceTab {
    Short,
    Long,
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
    // 进子页再返回要停留原 tab：用 rememberSaveable，随返回栈条目一起保留。
    var selectedTab by rememberSaveable { mutableStateOf(SideGestureDistanceTab.Short) }
    val showAlignGesturesSwitch = side.isHorizontalEdge &&
        settings.triggerHandle(PanelSide.LEFT, handleId) != null &&
        settings.triggerHandle(PanelSide.RIGHT, handleId) != null

    val triggerModeSectionTitle = stringResource(R.string.side_gestures_trigger_mode_section)
    val behaviorSectionTitle = stringResource(R.string.side_gestures_behavior_section)
    val swipeDirectionsSectionTitle = stringResource(R.string.side_gestures_swipe_directions_section)
    val pressTapSectionTitle = stringResource(R.string.side_gestures_press_tap)
    val straightSectionTitle = stringResource(R.string.side_gestures_direction_straight_section)
    val hoverSectionTitle = stringResource(R.string.side_gestures_direction_pause_section)
    val hoverDurationSummary = stringResource(R.string.side_gestures_hover_duration_desc)
    val compoundHint = stringResource(R.string.side_gestures_inward_branch_hint)
    val compoundInwardGroupTitle = stringResource(R.string.side_gestures_compound_group_inward)
    val compoundAlongGroupTitle = stringResource(R.string.side_gestures_compound_group_along)
    val resources = LocalContext.current.resources
    val distanceTabs = SideGestureDistanceTab.entries.map { tab ->
        stringResource(
            when (tab) {
                SideGestureDistanceTab.Short -> R.string.side_gestures_tab_short_distance
                SideGestureDistanceTab.Long -> R.string.side_gestures_tab_long_distance
                SideGestureDistanceTab.Compound -> R.string.side_gestures_tab_compound
            },
        )
    }

    val pressTapItems = sideGestureSlotCardItems(
        settings = settings,
        slotSide = slotSide,
        handleId = handleId,
        side = side,
        triggers = GestureTriggerType.pressTapEntries(),
        titleStyle = SideGestureSlotTitleStyle.TriggerLabel,
        onOpenSlotConfig = onOpenSlotConfig,
        onLongPressSlot = openSlotMenu,
    )

    if (layoutPreviewVisible) {
        if (settings.triggerLayoutPreviewEnabled) {
            TriggerLayoutPreview(settings)
        }
        val focusedSettings = settings.takeIf { !it.triggerLayoutPreviewEnabled && (onPassthroughChange != null || selectedHandle.passthrough) }
        FocusedSideTriggerLayoutPreview(focusedSettings, side, handleId)
    }
    SettingsLazyScreenScaffold(
        title = title,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (onPassthroughChange != null && passthroughVisibility != PassthroughRowVisibility.Hidden) {
            groupedCardItems(
                keyPrefix = "trigger-passthrough",
                items = listOf(settingsCardScopeItem("enabled") {
                    val passthroughSubtitle = when {
                        passthroughVisibility == PassthroughRowVisibility.Disabled ->
                            stringResource(R.string.trigger_passthrough_module_checking)
                        moduleReady == false && selectedHandle.passthrough ->
                            stringResource(R.string.trigger_passthrough_module_inactive)
                        else -> stringResource(R.string.trigger_passthrough_desc)
                    }
                    SettingSwitchRow(
                        title = stringResource(R.string.trigger_passthrough_title),
                        subtitle = passthroughSubtitle,
                        checked = selectedHandle.passthrough,
                        enabled = serviceEnabled && passthroughVisibility == PassthroughRowVisibility.Enabled,
                        onCheckedChange = onPassthroughChange,
                    )
                }),
            )
        }
        if (selectedHandle.passthrough) {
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

        val currentTabItems = buildList {
            when (selectedTab) {
                SideGestureDistanceTab.Short -> {
                    add(
                        CardItem("short-straight-title") {
                            SmallTitle(
                                text = straightSectionTitle,
                                insideMargin = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 4.dp),
                            )
                        },
                    )
                    addAll(
                        sideGestureSlotCardItems(
                            settings = settings,
                            slotSide = slotSide,
                            handleId = handleId,
                            side = side,
                            triggers = SwipeDirectionFamily.orderedEntries().map { it.shortTrigger },
                            titleStyle = SideGestureSlotTitleStyle.SlotLabel,
                            onOpenSlotConfig = onOpenSlotConfig,
                            onLongPressSlot = openSlotMenu,
                        ),
                    )
                    add(
                        CardItem("short-hover-title") {
                            SmallTitle(
                                text = hoverSectionTitle,
                                insideMargin = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
                            )
                        },
                    )
                    addAll(
                        sideGestureSlotCardItems(
                            settings = settings,
                            slotSide = slotSide,
                            handleId = handleId,
                            side = side,
                            triggers = SwipeDirectionFamily.orderedEntries().map { it.hoverTrigger },
                            titleStyle = SideGestureSlotTitleStyle.TriggerLabel,
                            onOpenSlotConfig = onOpenSlotConfig,
                            onLongPressSlot = openSlotMenu,
                        ),
                    )
                    // 悬停时长滑条放到卡片最底部，避免把「直向」和「悬停」两组槽位夹断。
                    add(
                        CardItem("short-hover-duration") {
                            MiuixSliderRow(
                                title = stringResource(R.string.side_gestures_hover_duration),
                                summary = hoverDurationSummary,
                                value = settings.swipeHoverDurationMs.toFloat(),
                                valueRange = SwipeHoverDurationLimits.MIN_MS.toFloat()..SwipeHoverDurationLimits.MAX_MS.toFloat(),
                                enabled = serviceEnabled,
                                insideMargin = BasicComponentDefaults.InsideMargin,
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
                        },
                    )
                }

                SideGestureDistanceTab.Long -> {
                    addAll(
                        sideGestureSlotCardItems(
                            settings = settings,
                            slotSide = slotSide,
                            handleId = handleId,
                            side = side,
                            triggers = SwipeDirectionFamily.orderedEntries().map { it.longTrigger },
                            titleStyle = SideGestureSlotTitleStyle.SlotLabel,
                            onOpenSlotConfig = onOpenSlotConfig,
                            onLongPressSlot = openSlotMenu,
                        ),
                    )
                }

                SideGestureDistanceTab.Compound -> {
                    add(
                        CardItem("compound-hint") {
                            MiuixHintText(
                                text = compoundHint,
                                horizontalPadding = 16.dp,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        },
                    )
                    add(
                        CardItem("compound-inward-title") {
                            SmallTitle(
                                text = compoundInwardGroupTitle,
                                insideMargin = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 4.dp),
                            )
                        },
                    )
                    addAll(
                        sideGestureCompoundPathItems(
                            settings = settings,
                            slotSide = slotSide,
                            handleId = handleId,
                            side = side,
                            paths = inwardCompoundPaths(),
                            onOpenSlotConfig = onOpenSlotConfig,
                            onLongPressSlot = openSlotMenu,
                        ),
                    )
                    add(
                        CardItem("compound-along-title") {
                            SmallTitle(
                                text = compoundAlongGroupTitle,
                                insideMargin = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
                            )
                        },
                    )
                    addAll(
                        sideGestureCompoundPathItems(
                            settings = settings,
                            slotSide = slotSide,
                            handleId = handleId,
                            side = side,
                            paths = alongCompoundPaths(),
                            onOpenSlotConfig = onOpenSlotConfig,
                            onLongPressSlot = openSlotMenu,
                        ),
                    )
                }
            }
        }
        MiuixGroupedTabSettingsCard(
            tabs = distanceTabs,
            selectedTabIndex = selectedTab.ordinal,
            onTabSelected = { selectedTab = SideGestureDistanceTab.entries[it] },
            keyPrefix = "swipe-distance-tab",
            items = currentTabItems,
        )

        settingsLazySmallTitle(
            key = "section-press-tap",
            title = pressTapSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "side-gesture-press-tap",
            items = pressTapItems + listOf(
                // 触钮「按住不动」多久算长按：和点击/长按槽位放在同一张卡片里。
                // 注意 insideMargin 用 BasicComponentDefaults.InsideMargin（横向有 16dp）；
                // MiuixInsetCardComponentMargin 只有纵向间距，横向是 0，会把文字顶到卡片边缘。
                CardItem("edge-long-press-ms") {
                    MiuixSliderRow(
                        title = stringResource(R.string.side_gestures_long_press_duration),
                        summary = stringResource(R.string.side_gestures_long_press_duration_summary),
                        value = settings.edgeLongPressMs.toFloat(),
                        valueRange = 200f..1200f,
                        steps = 9,
                        enabled = serviceEnabled,
                        insideMargin = BasicComponentDefaults.InsideMargin,
                        commitOnFinish = true,
                        formatLabel = { ms ->
                            resources.getString(
                                R.string.side_gestures_long_press_duration_value,
                                ms.roundToInt(),
                            )
                        },
                        onValueChange = { onEdgeLongPressChange(it.roundToInt()) },
                    )
                },
            ),
        )

        // 触发模式与「布局与行为」都不属于槽位本身：前者是设一次就不动的全局缺省，
        // 后者全是跳转子页的入口，一并放在槽位之后，让首屏直接给出槽位动作列表。
        settingsLazySmallTitle(
            key = "section-trigger-mode",
            title = triggerModeSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "side-gesture-trigger-mode",
            items = buildList {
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
            },
        )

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

/** 组合页一行 = 一条路径，副标题同时给出短滑/长滑两档的动作摘要。 */
private fun sideGestureCompoundPathItems(
    settings: AppSettings,
    slotSide: PanelSide,
    handleId: String,
    side: PanelSide,
    paths: List<CompoundSlotPath>,
    onOpenSlotConfig: (GestureTriggerType) -> Unit,
    onLongPressSlot: (GestureTriggerType) -> Unit,
): List<CardItem> = buildList {
    paths.forEach { path ->
        add(
            settingsCardScopeItem("compound-path-${path.shortTrigger.name}") {
                val actions = path.tiers.associateWith { settings.slotAction(slotSide, it, handleId) }
                // 默认打开已配置的那一档；两档都空则打开短滑档。
                val target = path.tiers.firstOrNull { actions[it] !is GestureAction.None }
                    ?: path.shortTrigger
                val summaries = path.tiers.map { tier ->
                    val summary = compoundTierSummary(settings, slotSide, tier, handleId)
                    if (path.tiers.size > 1) {
                        stringResource(
                            R.string.side_gestures_compound_tier_line,
                            stringResource(
                                if (tier.isLongDistance) {
                                    R.string.side_gestures_direction_long_slot
                                } else {
                                    R.string.side_gestures_direction_short_slot
                                },
                            ),
                            summary,
                        )
                    } else {
                        summary
                    }
                }
                val compoundSeparator =
                    stringResource(R.string.side_gestures_compound_summary_separator)
                val subtitle = summaries.joinToString(" $compoundSeparator ")
                GestureSlotRow(
                    side = side,
                    trigger = target,
                    label = triggerLabel(side, path.shortTrigger),
                    action = actions[target] ?: GestureAction.None,
                    modeLabel = null,
                    subtitleOverride = subtitle,
                    onClick = { onOpenSlotConfig(target) },
                    // 组合路径里复制/粘贴作用在"点开时打开的那一档"（target），与行的点击语义一致。
                    onLongPress = { onLongPressSlot(target) },
                    insideMargin = MiuixInsetCardComponentMargin,
                )
            },
        )
    }
}

@Composable
private fun compoundTierSummary(
    settings: AppSettings,
    slotSide: PanelSide,
    trigger: GestureTriggerType,
    handleId: String,
): String {
    val actionText = gestureActionSettingSubtitle(settings.slotAction(slotSide, trigger, handleId), settings)
    val mode = settings.slotTriggerMode(slotSide, trigger, handleId)
    return if (mode == com.slideindex.app.gesture.GestureTriggerMode.DEFAULT) {
        actionText
    } else {
        "$actionText · ${triggerModeLabel(mode, includeDefault = false)}"
    }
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
private fun Modifier.gestureSlotLongPress(onLongPress: () -> Unit): Modifier {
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
