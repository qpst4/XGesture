package com.slideindex.app.ui

import kotlin.math.roundToInt

import android.content.ClipData
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.DragDropFlowPosition
import com.slideindex.app.settings.PrivilegeMode
import com.slideindex.app.util.TaskManagerUtil
import com.slideindex.app.ui.link.LinkAppIcon
import com.slideindex.app.ui.link.linkAppNameCache
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 下拉框按枚举顺序展示，文案走资源，别再在这里写死中文。 */
private val DragDropFlowPosition.labelRes: Int
    get() = when (this) {
        DragDropFlowPosition.BOTTOM -> R.string.drag_drop_flow_position_bottom
        DragDropFlowPosition.LEFT -> R.string.drag_drop_flow_position_left
        DragDropFlowPosition.RIGHT -> R.string.drag_drop_flow_position_right
        DragDropFlowPosition.RING -> R.string.drag_drop_flow_position_ring
        DragDropFlowPosition.AUTO -> R.string.drag_drop_flow_position_auto
    }

@Composable
fun DragDropFlowSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onPositionChange: (DragDropFlowPosition) -> Unit,
    onRingPlateStyleChange: (com.slideindex.app.settings.RingPlateStyle) -> Unit,
    onRingCountChange: (Int) -> Unit,
    /** 各圈容量（第一圈=最里圈）：该圈按设定个数均匀分布。 */
    onRing1CapacityChange: (Int) -> Unit = {},
    onRing2CapacityChange: (Int) -> Unit = {},
    onRing3CapacityChange: (Int) -> Unit = {},
    onShowLabelsChange: (Boolean) -> Unit,
    onRingAnchorModeChange: (com.slideindex.app.settings.RingAnchorMode) -> Unit,
    onRingOffsetYChange: (Float) -> Unit,
    /** 圈距：相邻图标沿圆周的间距（dp）。 */
    /** 罗盘半径（dp）：直接决定罗盘大小，图标大小不再影响它。 */
    onRingRadiusChange: (Float) -> Unit,
    /** 图标大小（dp，图标方块边长）。 */
    onRingIconSizeChange: (Float) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onActionsInlineChange: (Boolean) -> Unit,
    /** 内置操作图标配色（ARGB，0 = 跟随主题）。 */
    onActionTintChange: (Long) -> Unit = {},
    /** 底栏拉杆：轴向尺寸（长度，dp）与轴向偏移（dp）。 */
    onHandleLengthChange: (Float) -> Unit = {},
    onHandleOffsetChange: (Float) -> Unit = {},
    /** 底栏抬升后网格每行/每列的个数（2–15）。 */
    onGridColumnsChange: (Int) -> Unit = {},
    /** 侧栏展开的列数上限（2–8）。 */
    onMaxColumnsChange: (Int) -> Unit = {},
    /** 底栏是否默认展开成网格。 */
    onExpandByDefaultChange: (Boolean) -> Unit = {},
    /** 自适应位置：拖动中是否持续跟踪最近边。 */
    onAutoTrackChange: (Boolean) -> Unit = {},
    /** 面板内引擎入场动画开关。 */
    onItemAnimationChange: (Boolean) -> Unit = {},
    /** 自适应：过渡区开关。 */
    onTransitionZoneChange: (Boolean) -> Unit = {},
    /** 自适应：切边过渡时长（ms）。 */
    onTransitionMsChange: (Int) -> Unit = {},
    onActionOrderChange: ((List<String>) -> Unit)? = null,
    onGlobalPressEnabledChange: (Boolean) -> Unit = {},
    onGlobalPressTimeoutChange: (Int) -> Unit = {},
    onGlobalPressVibrateChange: (Boolean) -> Unit = {},
    onGlobalPressImmediateChange: (Boolean) -> Unit = {},
    onGlobalPressReleasePickChange: (Boolean) -> Unit = {},
    onGlobalPressEarlyTextChange: (Boolean) -> Unit = {},
    onGlobalPressWhitelistChange: (String) -> Unit = {},
    onOpenTextSearchEngines: (() -> Unit)? = null,
    onOpenImageSearchEngines: (() -> Unit)? = null,
    onOpenFileShareEngines: (() -> Unit)? = null,
) {
    val context = LocalContext.current

    // LazyListScope 顶层（settingsLazySmallTitle / settingsLazyTipCard）不是 @Composable 上下文，
    // 文案必须在这里先取出来。
    val sectionBasic = stringResource(R.string.drag_drop_flow_section_basic)
    val triggerHint = stringResource(R.string.drag_drop_flow_trigger_hint)
    val sectionLayout = stringResource(R.string.drag_drop_flow_section_layout)
    val sectionTargets = stringResource(R.string.drag_drop_flow_section_targets)
    val sectionGlobalPress = stringResource(R.string.drag_drop_flow_section_global_press)
    val guideText = stringResource(R.string.drag_drop_flow_guide)
    val hasPrivilegedAccess = if (settings.privilegeMode == PrivilegeMode.ROOT) {
        // 组合期间不阻塞探 root；未探测时按可用处理，真正启用时由 root 服务再判定。
        TaskManagerUtil.peekPrivilegedAccess()
    } else {
        com.slideindex.app.shizuku.ShizukuUserServiceHost.hasShizukuPermission(context)
    }
    val timeoutValues = listOf(300, 500, 700, 1000, 1250, 1500, 1750, 2000)
    val timeoutLabels = listOf(
        "300 ms",
        "500 ms",
        "700 ms",
        stringResource(R.string.drag_drop_flow_timeout_1s),
        stringResource(R.string.drag_drop_flow_timeout_1_25s),
        stringResource(R.string.drag_drop_flow_timeout_1_5s),
        stringResource(R.string.drag_drop_flow_timeout_1_75s),
        stringResource(R.string.drag_drop_flow_timeout_2s),
    )
    val currentTimeoutIndex = timeoutValues.indexOf(settings.dragDropFlowGlobalPressTimeoutMs).let {
        if (it < 0) 3 else it
    }
    var showWhitelistSheet by remember { mutableStateOf(false) }
    val whitelistPackages = remember(settings.dragDropFlowGlobalPressWhitelist) {
        if (settings.dragDropFlowGlobalPressWhitelist.isBlank()) {
            emptySet()
        } else {
            settings.dragDropFlowGlobalPressWhitelist
                .split('|', ',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.drag_drop_flow_title),
        onBack = onBack,
    ) {
        settingsLazyTipCard(
            key = "drag_drop_flow_trigger_hint",
            text = triggerHint,
        )
        settingsLazySmallTitle(
            key = "drag_drop_flow_basic_section",
            title = sectionBasic,
        )
        groupedCardItems(
            keyPrefix = "drag_drop_flow_basic",
            items = buildList {
                add(
                    settingsCardScopeItem("switch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_enable_title),
                            subtitle = stringResource(R.string.drag_drop_flow_enable_summary),
                            icon = { label: String -> SymbolsIcon("PowerSettingsNew", contentDescription = label) },
                            checked = settings.dragDropFlowEnabled,
                            enabled = true,
                            onCheckedChange = { checked ->
                                onEnabledChange(checked)
                                if (checked) {
                                    Toast.makeText(
                                        context,
                                        R.string.drag_drop_flow_enabled_toast,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }
                )
            }
        )

        if (settings.dragDropFlowEnabled) {
            item(key = "drag_drop_flow_try_it") {
                DragFlowTryItCard()
            }
        }

        groupedCardItems(
            keyPrefix = "drag_drop_flow_layout_entry",
            items = listOf(
                settingsCardScopeItem("appearance") {
                    SettingNavigationRow(
                        title = sectionLayout,
                        subtitle = stringResource(settings.dragDropFlowPosition.labelRes),
                        icon = { label: String -> SymbolsIcon("OpenWith", contentDescription = label) },
                        enabled = settings.dragDropFlowEnabled,
                        onClick = onOpenAppearanceSettings,
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "drag_drop_flow_targets_section",
            title = sectionTargets,
        )
        groupedCardItems(
            keyPrefix = "drag_drop_flow_targets",
            items = buildList {
                if (onOpenTextSearchEngines != null) {
                    add(
                        settingsCardScopeItem("text_engines") {
                            SettingNavigationRow(
                                title = stringResource(R.string.drag_drop_flow_text_engines_title),
                                subtitle = stringResource(R.string.drag_drop_flow_text_engines_summary),
                                icon = { label: String -> SymbolsIcon("Search", contentDescription = label) },
                                enabled = settings.dragDropFlowEnabled,
                                onClick = onOpenTextSearchEngines,
                            )
                        }
                    )
                }
                if (onOpenImageSearchEngines != null) {
                    add(
                        settingsCardScopeItem("image_engines") {
                            SettingNavigationRow(
                                title = stringResource(R.string.drag_drop_flow_image_engines_title),
                                subtitle = stringResource(R.string.drag_drop_flow_image_engines_summary),
                                icon = { label: String -> SymbolsIcon("ImageSearch", contentDescription = label) },
                                enabled = settings.dragDropFlowEnabled,
                                onClick = onOpenImageSearchEngines,
                            )
                        }
                    )
                }
                if (onOpenFileShareEngines != null) {
                    add(
                        settingsCardScopeItem("file_targets") {
                            SettingNavigationRow(
                                title = stringResource(R.string.drag_drop_flow_file_engines_title),
                                subtitle = stringResource(R.string.drag_drop_flow_file_engines_summary),
                                icon = { label: String -> SymbolsIcon("FolderShared", contentDescription = label) },
                                enabled = settings.dragDropFlowEnabled,
                                onClick = onOpenFileShareEngines,
                            )
                        }
                    )
                }
            }
        )

        settingsLazySmallTitle(
            key = "drag_drop_flow_global_press_section",
            title = sectionGlobalPress,
        )
        groupedCardItems(
            keyPrefix = "drag_drop_flow_global_press",
            items = buildList {
                add(
                    settingsCardScopeItem("global_press_switch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_global_press_title),
                            subtitle = if (!hasPrivilegedAccess) {
                                stringResource(R.string.drag_drop_flow_global_press_need_shizuku)
                            } else {
                                stringResource(R.string.drag_drop_flow_global_press_summary)
                            },
                            icon = { label: String -> SymbolsIcon("TouchApp", contentDescription = label) },
                            checked = settings.dragDropFlowGlobalPressEnabled,
                            enabled = settings.dragDropFlowEnabled,
                            onCheckedChange = { checked ->
                                if (checked && !hasPrivilegedAccess) {
                                    Toast.makeText(context, R.string.drag_drop_flow_global_press_need_shizuku, Toast.LENGTH_SHORT).show()
                                }
                                onGlobalPressEnabledChange(checked)
                            },
                        )
                    }
                )
                if (settings.dragDropFlowGlobalPressEnabled) {
                    add(
                        settingsCardScopeItem("global_press_timeout") {
                            SettingDropdownRow(
                                title = stringResource(R.string.drag_drop_flow_global_press_timeout_title),
                                subtitle = stringResource(R.string.drag_drop_flow_global_press_timeout_summary, settings.dragDropFlowGlobalPressTimeoutMs),
                                items = timeoutLabels,
                                selectedIndex = currentTimeoutIndex,
                                enabled = settings.dragDropFlowEnabled,
                                icon = { label: String -> SymbolsIcon("Timer", contentDescription = label) },
                                onSelectedIndexChange = { index ->
                                    onGlobalPressTimeoutChange(timeoutValues[index])
                                },
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("global_press_vibrate") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_global_press_vibrate_title),
                                subtitle = stringResource(R.string.drag_drop_flow_global_press_vibrate_summary),
                                icon = { label: String -> SymbolsIcon("Vibration", contentDescription = label) },
                                checked = settings.dragDropFlowGlobalPressVibrate,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onGlobalPressVibrateChange,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("global_press_release_pick") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_global_press_release_pick_title),
                                subtitle = stringResource(R.string.drag_drop_flow_global_press_release_pick_summary),
                                icon = { label: String -> SymbolsIcon("TextFields", contentDescription = label) },
                                checked = settings.dragDropFlowGlobalPressReleasePick,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onGlobalPressReleasePickChange,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("global_press_immediate") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_global_press_immediate_title),
                                subtitle = stringResource(R.string.drag_drop_flow_global_press_immediate_summary),
                                icon = { label: String -> SymbolsIcon("Bolt", contentDescription = label) },
                                checked = settings.dragDropFlowGlobalPressImmediate,
                                enabled = settings.dragDropFlowEnabled && !settings.dragDropFlowGlobalPressReleasePick,
                                onCheckedChange = onGlobalPressImmediateChange,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("global_press_early_text") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_global_press_early_text_title),
                                subtitle = stringResource(R.string.drag_drop_flow_global_press_early_text_summary),
                                icon = { label: String -> SymbolsIcon("AutoAwesome", contentDescription = label) },
                                checked = settings.dragDropFlowGlobalPressEarlyText,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onGlobalPressEarlyTextChange,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("global_press_whitelist") {
                            val whitelistSummary = if (whitelistPackages.isEmpty()) {
                                stringResource(R.string.drag_drop_flow_global_press_whitelist_all_hint)
                            } else {
                                stringResource(
                                    R.string.drag_drop_flow_global_press_whitelist_limited,
                                    whitelistPackages.size,
                                )
                            }
                            SettingNavigationRow(
                                title = stringResource(R.string.drag_drop_flow_whitelist_title),
                                subtitle = whitelistSummary,
                                icon = { label: String -> SymbolsIcon("Apps", contentDescription = label) },
                                enabled = settings.dragDropFlowEnabled,
                                onClick = { showWhitelistSheet = true },
                            )
                        }
                    )
                }
            }
        )

        settingsLazyTipCard(
            key = "drag_drop_flow_guide_tip",
            text = guideText,
        )
    }

    GlobalPressWhitelistBottomSheet(
        show = showWhitelistSheet,
        selectedPackages = whitelistPackages,
        onDismissRequest = { showWhitelistSheet = false },
        onSave = { selected ->
            onGlobalPressWhitelistChange(selected.joinToString("|"))
            showWhitelistSheet = false
        },
    )
}

private data class WhitelistAppItem(
    val packageName: String,
    val label: String,
)

@Composable
private fun GlobalPressWhitelistBottomSheet(
    show: Boolean,
    selectedPackages: Set<String>,
    onDismissRequest: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    if (!show) return

    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeight = (screenHeightDp * 0.52f).coerceIn(320f, 500f).dp
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var allApps by remember { mutableStateOf<List<WhitelistAppItem>>(emptyList()) }
    val currentSelection = remember(selectedPackages) {
        mutableStateListOf<String>().apply { addAll(selectedPackages) }
    }

    LaunchedEffect(selectedPackages) {
        isLoading = true
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
            val list = resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = runCatching { info.loadLabel(pm).toString() }.getOrNull().orEmpty().ifBlank { pkg }
                    linkAppNameCache[pkg] = label
                    WhitelistAppItem(packageName = pkg, label = label)
                }
                .distinctBy { it.packageName }
                .sortedWith(
                    compareByDescending<WhitelistAppItem> { it.packageName in selectedPackages }
                        .thenBy { it.label.lowercase() }
                )
            allApps = list
        }
        isLoading = false
    }

    val filteredApps = remember(allApps, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allApps
        else allApps.filter {
            it.label.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
        }
    }

    MiuixBottomSheet(
        show = true,
        title = stringResource(R.string.drag_drop_flow_whitelist_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiuixText(
                text = stringResource(R.string.drag_drop_flow_global_press_whitelist_desc),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            MiuixLabeledTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = stringResource(R.string.drag_drop_flow_global_press_whitelist_search_hint),
                useLabelAsPlaceholder = false,
                singleLine = true,
            )

            if (isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    MiuixText(
                        text = stringResource(R.string.drag_drop_flow_global_press_whitelist_loading),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                val selectedCount = currentSelection.size
                val itemShape = RoundedCornerShape(16.dp)
                val primaryColor = MiuixTheme.colorScheme.primary

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isSelected = app.packageName in currentSelection
                        val cardBgColor = if (isSelected) {
                            primaryColor.copy(alpha = 0.12f)
                        } else {
                            MiuixTheme.colorScheme.surfaceContainer
                        }
                        val cardBorderColor = if (isSelected) {
                            primaryColor.copy(alpha = 0.55f)
                        } else {
                            Color.Transparent
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(itemShape)
                                .background(cardBgColor)
                                .border(width = 1.dp, color = cardBorderColor, shape = itemShape)
                                .clickable {
                                    if (isSelected) currentSelection.remove(app.packageName)
                                    else currentSelection.add(app.packageName)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LinkAppIcon(packageName = app.packageName, size = 40.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                MiuixText(
                                    text = app.label,
                                    style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                MiuixText(
                                    text = app.packageName,
                                    style = MiuixTheme.textStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Checkbox(
                                state = if (isSelected) ToggleableState.On else ToggleableState.Off,
                                onClick = {
                                    if (isSelected) currentSelection.remove(app.packageName)
                                    else currentSelection.add(app.packageName)
                                },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = if (selectedCount == 0) {
                            stringResource(R.string.drag_drop_flow_global_press_whitelist_current_all)
                        } else {
                            stringResource(
                                R.string.drag_drop_flow_global_press_whitelist_selected,
                                selectedCount,
                            )
                        },
                        style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                        color = primaryColor,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (selectedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentSelection.clear() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                MiuixText(
                                    text = stringResource(R.string.drag_drop_flow_global_press_whitelist_clear),
                                    style = MiuixTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                                    color = primaryColor,
                                )
                            }
                        } else if (filteredApps.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        currentSelection.clear()
                                        filteredApps.forEach { currentSelection.add(it.packageName) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                MiuixText(
                                    text = stringResource(R.string.drag_drop_flow_select_all),
                                    style = MiuixTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                                    color = primaryColor,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.14f),
                    thickness = 0.5.dp,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(primaryColor.copy(alpha = 0.16f))
                        .clickable {
                            onSave(currentSelection.toSet())
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = stringResource(R.string.drag_drop_flow_save),
                        style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * 「试一试」：长按拖起一段示例文字，验证流转栏能不能被唤出。
 *
 * 走系统拖拽（[View.DRAG_FLAG_GLOBAL]），与真实场景是同一条链路：起拖后常驻的
 * 1px 锚点收到 ACTION_DRAG_STARTED，才会把流转栏展开。用户问"怎么触发"时，
 * 让他在这里拖一次比看十行说明快。
 */
@Composable
private fun DragFlowTryItCard() {
    // 系统拖拽的位置事件只派给"手指所在窗口"：流转栏窗口之外（比如本页其它区域）
    // 它收不到，动态追踪就会失效。这里在**本页全屏窗口**上再挂一个 DragListener，
    // 把屏幕坐标报过去补上那一段。
    val rootView = androidx.compose.ui.platform.LocalView.current.rootView
    androidx.compose.runtime.DisposableEffect(rootView) {
        rootView.setOnDragListener { _, event ->
            if (event.action == android.view.DragEvent.ACTION_DRAG_LOCATION) {
                val loc = IntArray(2)
                rootView.getLocationOnScreen(loc)
                com.slideindex.app.overlay.dragdrop.DragFlowSession.reportPointer(
                    event.x + loc[0],
                    event.y + loc[1],
                )
            }
            // 不消费事件，避免影响本页其它拖放目标。
            false
        }
        onDispose { rootView.setOnDragListener(null) }
    }

    val scheme = MaterialTheme.colorScheme
    val sample = stringResource(R.string.drag_drop_flow_demo_sample)
    val textColor = scheme.onSurface.toArgb()
    val chipColor = scheme.primary.copy(alpha = 0.12f).toArgb()

    CardSegment(
        isFirst = true,
        isLast = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = stringResource(R.string.drag_drop_flow_demo_title),
                style = MaterialTheme.typography.titleSmall,
                color = MiuixTheme.colorScheme.onSurfaceContainer,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.drag_drop_flow_demo_body),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface.copy(alpha = 0.62f),
            )
            Spacer(Modifier.height(10.dp))
            AndroidView(
                factory = { context ->
                    TextView(context).apply {
                        text = sample
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        setTextColor(textColor)
                        setPadding(28, 22, 28, 22)
                        background = GradientDrawable().apply {
                            cornerRadius = 24f
                            setColor(chipColor)
                        }
                        isClickable = true
                        isLongClickable = true
                        setOnLongClickListener { target ->
                            val clip = ClipData.newPlainText("text", text)
                            target.startDragAndDrop(
                                clip,
                                View.DragShadowBuilder(target),
                                null,
                                View.DRAG_FLAG_GLOBAL,
                            )
                        }
                    }
                },
                update = { view -> view.text = sample },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DragDropFlowAppearanceSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onPositionChange: (DragDropFlowPosition) -> Unit,
    onRingPlateStyleChange: (com.slideindex.app.settings.RingPlateStyle) -> Unit,
    onRingCountChange: (Int) -> Unit,
    onRing1CapacityChange: (Int) -> Unit = {},
    onRing2CapacityChange: (Int) -> Unit = {},
    onRing3CapacityChange: (Int) -> Unit = {},
    onShowLabelsChange: (Boolean) -> Unit,
    onRingAnchorModeChange: (com.slideindex.app.settings.RingAnchorMode) -> Unit,
    onRingOffsetYChange: (Float) -> Unit,
    onRingRadiusChange: (Float) -> Unit,
    onRingIconSizeChange: (Float) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onActionsInlineChange: (Boolean) -> Unit,
    onActionTintChange: (Long) -> Unit = {},
    onHandleLengthChange: (Float) -> Unit = {},
    onHandleOffsetChange: (Float) -> Unit = {},
    onGridColumnsChange: (Int) -> Unit = {},
    onMaxColumnsChange: (Int) -> Unit = {},
    onExpandByDefaultChange: (Boolean) -> Unit = {},
    onAutoTrackChange: (Boolean) -> Unit = {},
    onItemAnimationChange: (Boolean) -> Unit = {},
    onTransitionZoneChange: (Boolean) -> Unit = {},
    onTransitionMsChange: (Int) -> Unit = {},
) {
    val currentPosition = settings.dragDropFlowPosition
    val positionLabels = DragDropFlowPosition.entries.map { stringResource(it.labelRes) }
    val positionIndex = currentPosition.id.coerceIn(0, DragDropFlowPosition.entries.lastIndex)
    SettingsScreenScaffold(
        title = stringResource(R.string.drag_drop_flow_section_layout),
        onBack = onBack,
        // 首项直接是卡片：补上顶栏下方标准 12dp 间距（不补只有 4dp）。
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
    ) {
        groupedCardItems(
            keyPrefix = "drag_drop_flow_layout",
            items = buildList {
                add(
                    settingsCardScopeItem("position") {
                        SettingDropdownRow(
                            title = stringResource(R.string.drag_drop_flow_position_title),
                            subtitle = stringResource(R.string.drag_drop_flow_position_summary),
                            items = positionLabels,
                            selectedIndex = positionIndex,
                            enabled = settings.dragDropFlowEnabled,
                            icon = { label: String -> SymbolsIcon("OpenWith", contentDescription = label) },
                            onSelectedIndexChange = { index ->
                                val target = DragDropFlowPosition.fromId(index)
                                onPositionChange(target)
                            },
                        )
                    }
                )
                // 自适应：只暴露「默认展开」「动态追踪」两项，
                // 其余形态参数（每行/每列个数、列数上限、拉杆）沿用各自的原有配置。
                val isAutoPosition = currentPosition == DragDropFlowPosition.AUTO
                if (isAutoPosition) {
                    add(
                        settingsCardScopeItem("transition-zone") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_transition_zone),
                                subtitle = stringResource(
                                    R.string.drag_drop_flow_transition_zone_desc,
                                ),
                                checked = settings.dragDropFlowTransitionZone,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onTransitionZoneChange,
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("transition-ms") {
                            SettingsSliderRow(
                                title = stringResource(R.string.drag_drop_flow_transition_ms),
                                value = settings.dragDropFlowTransitionMs.toFloat(),
                                valueRange = 0f..1000f,
                                // 0..1000 每 100ms 一档 → 11 档 → steps = 9
                                steps = 9,
                                enabled = settings.dragDropFlowEnabled,
                                label = stringResource(
                                    R.string.drag_drop_flow_transition_ms_value,
                                    settings.dragDropFlowTransitionMs,
                                ),
                                onValueChange = { onTransitionMsChange(it.roundToInt()) },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("auto-track") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_auto_track),
                                subtitle = stringResource(R.string.drag_drop_flow_auto_track_desc),
                                checked = settings.dragDropFlowAutoTrack,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onAutoTrackChange,
                            )
                        },
                    )
                }
                // 底边横向 / 左侧纵向 / 右侧纵向 都用这套"拉杆 + 网格"参数；
                // 只有环形罗盘与自适应不适用（自适应继承各边原有配置）。
                if (currentPosition != DragDropFlowPosition.RING && !isAutoPosition) {
                    add(
                        settingsCardScopeItem("max-columns") {
                            SettingsSliderRow(
                                title = stringResource(R.string.drag_drop_flow_max_columns),
                                value = settings.dragDropFlowMaxColumns.toFloat(),
                                valueRange = 2f..8f,
                                // 2..8 共 7 档 → 中间 5 个刻度（steps = 档数 - 2）。
                                steps = 5,
                                enabled = settings.dragDropFlowEnabled,
                                label = stringResource(
                                    R.string.drag_drop_flow_grid_columns_value,
                                    settings.dragDropFlowMaxColumns,
                                ),
                                onValueChange = {
                                    onMaxColumnsChange(it.roundToInt().coerceIn(2, 8))
                                },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("grid-columns") {
                            SettingsSliderRow(
                                // 底边横向＝每行个数；左/右纵向＝每列个数（轴向不同，叫法要分开）。
                                title = stringResource(
                                    if (currentPosition == DragDropFlowPosition.BOTTOM) {
                                        R.string.drag_drop_flow_grid_columns
                                    } else {
                                        R.string.drag_drop_flow_grid_columns_vertical
                                    },
                                ),
                                value = settings.dragDropFlowGridColumns.toFloat(),
                                valueRange = 2f..15f,
                                // 2..15 共 14 档 → 中间 12 个刻度（steps = 档数 - 2）。
                                steps = 12,
                                enabled = settings.dragDropFlowEnabled,
                                label = stringResource(
                                    R.string.drag_drop_flow_grid_columns_value,
                                    settings.dragDropFlowGridColumns,
                                ),
                                onValueChange = {
                                    onGridColumnsChange(it.roundToInt().coerceIn(2, 15))
                                },
                            )
                        },
                    )
                    }
                if (currentPosition != DragDropFlowPosition.RING) {
                    add(
                        settingsCardScopeItem("item-animation") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_item_animation),
                                subtitle = stringResource(
                                    R.string.drag_drop_flow_item_animation_desc,
                                ),
                                checked = settings.dragDropFlowItemAnimation,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onItemAnimationChange,
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("expand-by-default") {
                            SettingSwitchRow(
                                title = stringResource(R.string.drag_drop_flow_expand_by_default),
                                subtitle = stringResource(
                                    R.string.drag_drop_flow_expand_by_default_desc,
                                ),
                                checked = settings.dragDropFlowExpandByDefault,
                                enabled = settings.dragDropFlowEnabled,
                                onCheckedChange = onExpandByDefaultChange,
                            )
                        },
                    )
                    // 自适应沿用各边原有配置，不在这里改拉杆参数。
                    if (!isAutoPosition && !settings.dragDropFlowExpandByDefault) {
                    add(
                        settingsCardScopeItem("handle-length") {
                            SettingsSliderRow(
                                title = stringResource(R.string.drag_drop_flow_handle_length),
                                value = settings.dragDropFlowHandleLengthDp,
                                valueRange = 24f..160f,
                                steps = 0,
                                enabled = settings.dragDropFlowEnabled,
                                label = "${settings.dragDropFlowHandleLengthDp.toInt()} dp",
                                onValueChange = {
                                    onHandleLengthChange(it.roundToInt().toFloat())
                                },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("handle-offset") {
                            SettingsSliderRow(
                                title = stringResource(R.string.drag_drop_flow_handle_offset),
                                value = settings.dragDropFlowHandleOffsetDp,
                                valueRange = -160f..160f,
                                steps = 0,
                                enabled = settings.dragDropFlowEnabled,
                                label = "${settings.dragDropFlowHandleOffsetDp.toInt()} dp",
                                onValueChange = {
                                    onHandleOffsetChange(it.roundToInt().toFloat())
                                },
                            )
                        },
                    )
                    }
                }
                if (currentPosition == DragDropFlowPosition.RING) {
                add(
                    settingsCardScopeItem("ring-plate-style") {
                        val plateEntries = com.slideindex.app.settings.RingPlateStyle.entries
                        SettingDropdownRow(
                            title = stringResource(R.string.drag_drop_flow_ring_plate_style),
                            items = plateEntries.map { style ->
                                stringResource(
                                    when (style) {
                                        com.slideindex.app.settings.RingPlateStyle.SEPARATE ->
                                            R.string.drag_drop_flow_ring_plate_separate
                                        com.slideindex.app.settings.RingPlateStyle.UNIFIED_DISC ->
                                            R.string.drag_drop_flow_ring_plate_unified
                                    },
                                )
                            },
                            selectedIndex = plateEntries.indexOf(settings.dragDropFlowRingPlateStyle)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onRingPlateStyleChange(plateEntries[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("ring-count") {
                        val counts = listOf(1, 2, 3)
                        SettingDropdownRow(
                            title = stringResource(R.string.drag_drop_flow_ring_count),
                            items = counts.map {
                                stringResource(R.string.drag_drop_flow_ring_count_value, it)
                            },
                            selectedIndex = counts.indexOf(settings.dragDropFlowRingCount)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onRingCountChange(counts[it]) },
                        )
                    },
                )
                // 各圈容量：调大 → 该圈图标更密（按设定个数均匀分布）。
                // 最后一圈是兜底圈（DragDropFlowBarCompose 里 `take = remainingItems`），容量不参与分配，
                // 所以只给非末圈显示滑条，避免出现“调了完全没效果”的选项。
                val ringCountForCapacity = settings.dragDropFlowRingCount.coerceIn(1, 3)
                val capacities = 1..12
                if (ringCountForCapacity >= 2) {
                add(
                    settingsCardScopeItem("ring1-capacity") {
                        SettingsSliderRow(
                            title = stringResource(R.string.drag_drop_flow_ring1_capacity),
                            value = settings.dragDropFlowRing1Capacity.toFloat(),
                            valueRange = 1f..12f,
                            steps = 10,
                            enabled = settings.dragDropFlowEnabled,
                            label = stringResource(
                                R.string.drag_drop_flow_ring_capacity_value,
                                settings.dragDropFlowRing1Capacity,
                            ),
                            onValueChange = { onRing1CapacityChange(it.toInt()) },
                        )
                    },
                )
                }
                if (ringCountForCapacity >= 3) {
                add(
                    settingsCardScopeItem("ring2-capacity") {
                        SettingsSliderRow(
                            title = stringResource(R.string.drag_drop_flow_ring2_capacity),
                            value = settings.dragDropFlowRing2Capacity.toFloat(),
                            valueRange = 1f..12f,
                            steps = 10,
                            enabled = settings.dragDropFlowEnabled,
                            label = stringResource(
                                R.string.drag_drop_flow_ring_capacity_value,
                                settings.dragDropFlowRing2Capacity,
                            ),
                            onValueChange = { onRing2CapacityChange(it.toInt()) },
                        )
                    },
                )
                }
                add(
                    settingsCardScopeItem("ring-anchor-mode") {
                        val anchorEntries = com.slideindex.app.settings.RingAnchorMode.entries
                        SettingDropdownRow(
                            title = stringResource(R.string.drag_drop_flow_ring_anchor_mode),
                            items = anchorEntries.map { mode ->
                                stringResource(
                                    when (mode) {
                                        com.slideindex.app.settings.RingAnchorMode.CENTER ->
                                            R.string.drag_drop_flow_ring_anchor_center
                                        com.slideindex.app.settings.RingAnchorMode.FOLLOW_TOUCH ->
                                            R.string.drag_drop_flow_ring_anchor_follow
                                    },
                                )
                            },
                            selectedIndex = anchorEntries.indexOf(settings.dragDropFlowRingAnchorMode)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onRingAnchorModeChange(anchorEntries[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("ring-offset-y") {
                        SettingsSliderRow(
                            title = stringResource(R.string.drag_drop_flow_ring_offset_y),
                            value = settings.dragDropFlowRingOffsetYDp,
                            valueRange = -200f..200f,
                            steps = 39,
                            enabled = settings.dragDropFlowEnabled,
                            label = "${settings.dragDropFlowRingOffsetYDp.toInt()} dp",
                            onValueChange = onRingOffsetYChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("ring-radius") {
                        SettingsSliderRow(
                            title = stringResource(R.string.drag_drop_flow_ring_radius),
                            value = settings.dragDropFlowRingRadiusDp,
                            valueRange = com.slideindex.app.settings.DragDropFlowRingLimits.MIN_RADIUS_DP..
                                com.slideindex.app.settings.DragDropFlowRingLimits.MAX_RADIUS_DP,
                            steps = 0,
                            enabled = settings.dragDropFlowEnabled,
                            label = "${settings.dragDropFlowRingRadiusDp.toInt()} dp",
                            onValueChange = onRingRadiusChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("ring-icon-size") {
                        SettingsSliderRow(
                            title = stringResource(R.string.drag_drop_flow_ring_icon_size),
                            value = settings.dragDropFlowRingIconSizeDp,
                            valueRange = com.slideindex.app.settings.DragDropFlowRingLimits.MIN_ICON_DP..
                                com.slideindex.app.settings.DragDropFlowRingLimits.MAX_ICON_DP,
                            steps = 0,
                            enabled = settings.dragDropFlowEnabled,
                            label = "${settings.dragDropFlowRingIconSizeDp.toInt()} dp",
                            onValueChange = onRingIconSizeChange,
                        )
                    },
                )
                }

                add(
                    settingsCardScopeItem("show-labels") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_show_labels),
                            subtitle = stringResource(R.string.drag_drop_flow_show_labels_desc),
                            checked = settings.dragDropFlowShowLabels,
                            enabled = true,
                            onCheckedChange = onShowLabelsChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("haptic") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_haptic_title),
                            subtitle = stringResource(R.string.drag_drop_flow_haptic_summary),
                            icon = { label: String -> SymbolsIcon("Vibration", contentDescription = label) },
                            checked = settings.dragDropFlowHapticEnabled,
                            enabled = settings.dragDropFlowEnabled,
                            onCheckedChange = onHapticChange,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("actions_tint") {
                        // 只给"内置操作"用：跟主题 / 白 / 深灰 / 蓝 / 青 / 绿 / 橙 / 紫。
                        val tintPresets = listOf(
                            0L,
                            com.slideindex.app.settings.DragDropFlowActionTint.MULTI_COLOR,
                            0xFFFFFFFFL,
                            0xFF4B5563L,
                            0xFF2563EBL,
                            0xFF0EA5E9L,
                            0xFF10B981L,
                            0xFFF59E0BL,
                            0xFF8B5CF6L,
                        )
                        val labels = listOf(
                            stringResource(R.string.drag_drop_flow_action_tint_theme),
                            stringResource(R.string.drag_drop_flow_action_tint_multi),
                            stringResource(R.string.drag_drop_flow_action_tint_white),
                            stringResource(R.string.drag_drop_flow_action_tint_gray),
                            stringResource(R.string.drag_drop_flow_action_tint_blue),
                            stringResource(R.string.drag_drop_flow_action_tint_sky),
                            stringResource(R.string.drag_drop_flow_action_tint_green),
                            stringResource(R.string.drag_drop_flow_action_tint_orange),
                            stringResource(R.string.drag_drop_flow_action_tint_purple),
                        )
                        SettingDropdownRow(
                            title = stringResource(R.string.drag_drop_flow_action_tint_title),
                            items = labels,
                            selectedIndex = tintPresets
                                .indexOf(settings.dragDropFlowActionTint)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onActionTintChange(tintPresets[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("actions_inline") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_inline_actions_title),
                            subtitle = stringResource(R.string.drag_drop_flow_inline_actions_summary),
                            icon = { label: String -> SymbolsIcon("Apps", contentDescription = label) },
                            // 勾了「默认展开」就一定是网格：内置操作必须平铺，这项锁定为开。
                            checked = settings.dragDropFlowActionsInline ||
                                settings.dragDropFlowExpandByDefault,
                            enabled = settings.dragDropFlowEnabled &&
                                !settings.dragDropFlowExpandByDefault,
                            onCheckedChange = onActionsInlineChange,
                        )
                    }
                )
            }
        )

    }
}
