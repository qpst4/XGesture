package com.slideindex.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ToggleOff
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.ui.miuix.MiuixSettingsTipCard
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.link.BrowserAppOption
import com.slideindex.app.link.BrowserSelectorActivity
import com.slideindex.app.link.LinkConfigBackup
import com.slideindex.app.link.LinkConfigCodec
import com.slideindex.app.link.LinkConfigTransfer
import com.slideindex.app.link.LinkDispatchResult
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkDispatcher
import com.slideindex.app.link.LinkExemptDomain
import com.slideindex.app.link.LinkExtractPattern
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.link.LinkMatchType
import com.slideindex.app.link.LinkResolveStrategy
import com.slideindex.app.link.LinkRouteTrace
import com.slideindex.app.link.LinkCapsuleAnimation
import com.slideindex.app.link.LinkCapsuleAnimationDirection
import com.slideindex.app.link.LinkCapsuleExitMode
import com.slideindex.app.link.LinkCapsuleDisplay
import com.slideindex.app.link.LinkCapsuleLimits
import com.slideindex.app.link.LinkCapsuleSettings
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.link.LinkAppIcon
import com.slideindex.app.ui.link.LinkRuleIcon
import com.slideindex.app.ui.link.LinkTemplateImportDialog
import com.slideindex.app.ui.link.linkAppNameCache
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.LocalMiuixSheetHeaderPadding
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixRadioSelectDialog
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingExpandableRow
import com.slideindex.app.ui.settings.components.SettingsCardScopeContent
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 链接分发与雷达主设置页面。
 *
 * 结合 Gevo 全折叠仪表盘架构 + LinkGo-X 分门别类机制：
 * 1. 所有功能块默认折叠（极简一屏展示所有控制台大块）；
 * 2. 规则列表按「分发规则 (短链重分发)」与「跳转规则 (应用直达)」分栏清晰展示；
 * 3. 规则展示项全面精致化（40dp 图标 + 等宽 Pattern 微标签 + 胶囊徽章 + Switch）；
 * 4. 具备系统默认浏览器与备选兜底浏览器能力；
 * 5. 顶栏提供独立「跳转记录」流水日志入口。
 */
@Composable
fun LinkDispatchSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onNavigateToRules: () -> Unit = {},
    onNavigateToEditRule: (String?) -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    val pageTitle = stringResource(R.string.link_dispatch_title)

    val rules by LinkRuleRepository.observeRules(context).collectAsStateWithLifecycle(initialValue = emptyList())
    val exempts by LinkRuleRepository.observeExemptDomains(context).collectAsStateWithLifecycle(initialValue = emptyList())
    val extracts by LinkRuleRepository.observeExtractPatterns(context).collectAsStateWithLifecycle(initialValue = emptyList())
    val openInSmallWindow by LinkRuleRepository.observeOpenInSmallWindow(context).collectAsStateWithLifecycle(initialValue = true)
    val radarScreenContent by LinkRuleRepository.observeRadarScreenContent(context).collectAsStateWithLifecycle(initialValue = true)
    val radarPointer by LinkRuleRepository.observeRadarPointer(context).collectAsStateWithLifecycle(initialValue = true)
    val radarHoverHoldMs by LinkRuleRepository.observeRadarHoverHoldMs(context).collectAsStateWithLifecycle(
        initialValue = LinkRuleRepository.DEFAULT_RADAR_HOVER_HOLD_MS,
    )
    val fallbackBrowser by LinkRuleRepository.observeFallbackBrowser(context).collectAsStateWithLifecycle(initialValue = null)
    val capsuleSettings by LinkRuleRepository.observeCapsuleSettings(context)
        .collectAsStateWithLifecycle(initialValue = LinkCapsuleSettings())

    val holdValues = listOf(650, 800, 1000, 1250, 1500, 2000, 3000, 0)
    val holdLabels = listOf(
        stringResource(R.string.link_disp_hold_seconds, "0.65"),
        stringResource(R.string.link_disp_hold_seconds, "0.8"),
        stringResource(R.string.link_disp_hold_seconds, "1"),
        stringResource(R.string.link_disp_hold_seconds, "1.25"),
        stringResource(R.string.link_disp_hold_seconds, "1.5"),
        stringResource(R.string.link_disp_hold_seconds, "2"),
        stringResource(R.string.link_disp_hold_seconds, "3"),
        stringResource(R.string.link_disp_hold_always),
    )
    val currentHoldIndex = holdValues.indexOf(radarHoverHoldMs).let { if (it < 0) 2 else it }

    var searchQuery by rememberSaveable { mutableStateOf("") }

    val haptic = LocalHapticFeedback.current
    var isSelectionMode by rememberSaveable { mutableStateOf(false) }
    val selectedRuleIds = remember { mutableStateListOf<String>() }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedRuleIds.clear()
    }

    // Gevo 风格全折叠仪表盘状态（默认全部折叠）
    var behaviorExpanded by rememberSaveable { mutableStateOf(false) }
    var capsuleExpanded by rememberSaveable { mutableStateOf(false) }
    var fallbackExpanded by rememberSaveable { mutableStateOf(false) }
    var toolsExpanded by rememberSaveable { mutableStateOf(false) }

    val selectorTimerEnabled by LinkRuleRepository.observeSelectorTimerEnabled(context).collectAsStateWithLifecycle(initialValue = false)
    val selectorTimerSeconds by LinkRuleRepository.observeSelectorTimerSeconds(context).collectAsStateWithLifecycle(initialValue = LinkRuleRepository.DEFAULT_SELECTOR_TIMER_SECONDS)

    var showBuiltinImportDialog by remember { mutableStateOf(false) }
    var clipboardParsedBackup by remember { mutableStateOf<LinkConfigBackup?>(null) }
    var showExemptsSheet by remember { mutableStateOf(false) }
    var showBrowserPickerSheet by remember { mutableStateOf(false) }
    var showHoldPickerSheet by remember { mutableStateOf(false) }
    var appNamesVersion by remember { mutableStateOf(0) }

    var fallbackAppDisplayName by remember(fallbackBrowser) { mutableStateOf("") }

    // 预解析规则中的目标应用中文名
    LaunchedEffect(rules, fallbackBrowser) {
        var changed = false
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val packagesToResolve = (rules.map { it.targetPackage } + listOfNotNull(fallbackBrowser))
                .filter { it.isNotBlank() }
                .distinct()

            packagesToResolve.forEach { pkg ->
                if (!linkAppNameCache.containsKey(pkg)) {
                    val label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrNull()
                    if (!label.isNullOrBlank()) {
                        linkAppNameCache[pkg] = label
                        changed = true
                    }
                }
            }
        }
        if (changed) appNamesVersion++
        if (!fallbackBrowser.isNullOrBlank()) {
            fallbackAppDisplayName = linkAppNameCache[fallbackBrowser].orEmpty().ifBlank { fallbackBrowser!! }
        } else {
            fallbackAppDisplayName = ""
        }
    }

    val lazyListState = rememberLazyListState()
    val enabledCount = remember(rules) { rules.count { it.isEnabled } }

    SettingsScreenScaffold(
        title = pageTitle,
        onBack = onBack,
        actions = {
            MiuixTopBarIconButton(onClick = onNavigateToHistory) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = stringResource(R.string.link_disp_history_action),
                )
            }
        },
    ) {
        // 页面简述
        item(key = "link_dispatch_desc_tip") {
            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                MiuixSettingsTipCard(
                    text = stringResource(R.string.link_dispatch_desc),
                )
            }
        }

        // ==========================================
        // 模块 1：【分发规则】（独立页面导航卡片）
        // ==========================================
        item(key = "rule_navigation_card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                outerHorizontalPadding = 12.dp,
                outerBottomPadding = 12.dp,
            ) {
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(R.string.link_rules_title),
                    summary = stringResource(R.string.link_disp_rules_summary, rules.size, enabledCount),
                    onClick = onNavigateToRules,
                    endActions = {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.link_disp_enter_rules),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
        }

        // ==========================================
        // 胶囊消息：紧挨「分发规则」，展开调外观（尺寸 / 队列间距 / 显示内容）
        // ==========================================
        groupedCardItems(
            keyPrefix = "link-capsule",
            items = listOf(
                settingsCardScopeItem("capsule-appearance") {
                val capsuleSummary = if (!capsuleSettings.enabled) {
                    stringResource(R.string.link_capsule_enable_summary)
                } else {
                    stringResource(R.string.link_capsule_summary) + " · " +
                        capsuleSettings.sizeDp.toInt() + "dp / " +
                        capsuleSettings.spacingDp.toInt() + "dp"
                }
                SettingExpandableRow(
                    title = stringResource(R.string.link_capsule_title),
                    subtitle = capsuleSummary,
                    expanded = capsuleExpanded,
                    onExpandedChange = { capsuleExpanded = it },
                    expandedContent = {
                        // 总开关放最上面：关掉时下面几个控件仍可调（提前配好，下次打开就生效）。
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = stringResource(R.string.link_capsule_enable),
                            summary = stringResource(R.string.link_capsule_enable_summary),
                            onClick = {
                                val next = !capsuleSettings.enabled
                                scope.launch { LinkRuleRepository.setCapsuleEnabled(context, next) }
                                if (!next) com.slideindex.app.link.LinkCapsuleOverlay.dismiss()
                            },
                            endActions = {
                                Switch(
                                    checked = capsuleSettings.enabled,
                                    onCheckedChange = { checked ->
                                        scope.launch {
                                            LinkRuleRepository.setCapsuleEnabled(context, checked)
                                        }
                                        if (!checked) {
                                            com.slideindex.app.link.LinkCapsuleOverlay.dismiss()
                                        }
                                    },
                                )
                            },
                        )
                        CapsuleSliderRow(
                            title = stringResource(R.string.link_capsule_size),
                            value = capsuleSettings.sizeDp,
                            range = LinkCapsuleLimits.MIN_SIZE_DP..LinkCapsuleLimits.MAX_SIZE_DP,
                            label = "${capsuleSettings.sizeDp.toInt()} dp",
                            onValueChange = { value ->
                                scope.launch { LinkRuleRepository.setCapsuleSizeDp(context, value) }
                            },
                        )
                        CapsuleSliderRow(
                            title = stringResource(R.string.link_capsule_duration),
                            value = capsuleSettings.dismissSeconds,
                            range = LinkCapsuleLimits.MIN_DURATION_SECONDS..
                                LinkCapsuleLimits.MAX_DURATION_SECONDS,
                            label = stringResource(
                                R.string.link_capsule_duration_value,
                                capsuleSettings.dismissSeconds.toInt(),
                            ),
                            onValueChange = { value ->
                                scope.launch {
                                    LinkRuleRepository.setCapsuleDismissSeconds(context, value)
                                }
                            },
                        )
                        CapsuleSliderRow(
                            title = stringResource(R.string.link_capsule_spacing),
                            value = capsuleSettings.spacingDp,
                            range = LinkCapsuleLimits.MIN_SPACING_DP..LinkCapsuleLimits.MAX_SPACING_DP,
                            label = "${capsuleSettings.spacingDp.toInt()} dp",
                            onValueChange = { value ->
                                scope.launch { LinkRuleRepository.setCapsuleSpacingDp(context, value) }
                            },
                        )
                        // 「显示内容」「弹出动画」都是三选一，横向排开比三行竖排省一半高度。
                        CapsuleSegmentedRow(
                            title = stringResource(R.string.link_capsule_display),
                            options = listOf(
                                stringResource(R.string.link_capsule_display_icon),
                                stringResource(R.string.link_capsule_display_name),
                                stringResource(R.string.link_capsule_display_both),
                            ),
                            selectedIndex = LinkCapsuleDisplay.entries
                                .indexOf(capsuleSettings.display)
                                .coerceAtLeast(0),
                            onSelect = { index ->
                                LinkCapsuleDisplay.entries.getOrNull(index)?.let { display ->
                                    scope.launch {
                                        LinkRuleRepository.setCapsuleDisplay(context, display)
                                    }
                                }
                            },
                        )
                        CapsuleSegmentedRow(
                            title = stringResource(R.string.link_capsule_animation),
                            options = listOf(
                                stringResource(R.string.link_capsule_animation_slide),
                                stringResource(R.string.link_capsule_animation_fade),
                                stringResource(R.string.link_capsule_animation_scale),
                            ),
                            selectedIndex = LinkCapsuleAnimation.entries
                                .indexOf(capsuleSettings.animation)
                                .coerceAtLeast(0),
                            onSelect = { index ->
                                LinkCapsuleAnimation.entries.getOrNull(index)?.let { animation ->
                                    scope.launch {
                                        LinkRuleRepository.setCapsuleAnimation(context, animation)
                                    }
                                }
                            },
                        )
                        CapsuleSliderRow(
                            title = stringResource(R.string.link_capsule_stagger),
                            value = capsuleSettings.staggerMs.toFloat(),
                            range = LinkCapsuleLimits.MIN_STAGGER_MS.toFloat()..
                                LinkCapsuleLimits.MAX_STAGGER_MS.toFloat(),
                            label = stringResource(
                                R.string.link_capsule_stagger_value,
                                capsuleSettings.staggerMs,
                            ),
                            steps = 9,
                            onValueChange = { value ->
                                scope.launch {
                                    LinkRuleRepository.setCapsuleStaggerMs(context, value.toInt())
                                }
                            },
                        )
                        MiuixText(
                            text = stringResource(R.string.link_capsule_direction),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                        )
                        // 7 个方向：分两行铺开（一行放不下）。
                        LinkCapsuleAnimationDirection.entries.chunked(4).forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { direction ->
                                    val selected = capsuleSettings.direction == direction
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (selected) {
                                                    MiuixTheme.colorScheme.primary
                                                        .copy(alpha = 0.14f)
                                                } else {
                                                    MiuixTheme.colorScheme.surface
                                                },
                                            )
                                            .clickable {
                                                scope.launch {
                                                    LinkRuleRepository.setCapsuleDirection(
                                                        context,
                                                        direction,
                                                    )
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        MiuixText(
                                            text = stringResource(
                                                when (direction) {
                                                    LinkCapsuleAnimationDirection.AUTO ->
                                                        R.string.link_capsule_dir_auto
                                                    LinkCapsuleAnimationDirection.INNER_TO_OUTER ->
                                                        R.string.link_capsule_dir_inner_out
                                                    LinkCapsuleAnimationDirection.OUTER_TO_INNER ->
                                                        R.string.link_capsule_dir_outer_in
                                                    LinkCapsuleAnimationDirection.LEFT_TO_RIGHT ->
                                                        R.string.link_capsule_dir_ltr
                                                    LinkCapsuleAnimationDirection.RIGHT_TO_LEFT ->
                                                        R.string.link_capsule_dir_rtl
                                                    LinkCapsuleAnimationDirection.TOP_TO_BOTTOM ->
                                                        R.string.link_capsule_dir_ttb
                                                    LinkCapsuleAnimationDirection.BOTTOM_TO_TOP ->
                                                        R.string.link_capsule_dir_btt
                                                },
                                            ),
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = if (selected) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                                            },
                                        )
                                    }
                                }
                                repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                        MiuixText(
                            text = stringResource(R.string.link_capsule_exit_mode),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                        )
                        CapsuleSliderRow(
                            title = stringResource(R.string.link_capsule_damping),
                            value = capsuleSettings.damping,
                            range = LinkCapsuleLimits.MIN_DAMPING..
                                LinkCapsuleLimits.MAX_DAMPING,
                            label = String.format("%.2f", capsuleSettings.damping),
                            steps = 11,
                            onValueChange = { value ->
                                scope.launch {
                                    LinkRuleRepository.setCapsuleDamping(context, value)
                                }
                            },
                        )
                        CapsuleSegmentedRow(
                            title = stringResource(R.string.link_capsule_exit_mode),
                            options = listOf(
                                stringResource(R.string.link_capsule_exit_together),
                                stringResource(R.string.link_capsule_exit_sequential),
                            ),
                            selectedIndex = LinkCapsuleExitMode.entries
                                .indexOf(capsuleSettings.exitMode)
                                .coerceAtLeast(0),
                            onSelect = { index ->
                                LinkCapsuleExitMode.entries.getOrNull(index)?.let { mode ->
                                    scope.launch {
                                        LinkRuleRepository.setCapsuleExitMode(context, mode)
                                    }
                                }
                            },
                        )
},
                )
                },
            ),
        )

        // ==========================================
        // 模块 2：【分发与雷达行为】（折叠控制台）
        // ==========================================
        groupedCardItems(
            keyPrefix = "link-behavior",
            items = listOf(
                settingsCardScopeItem("block") {
                    val stateOn = stringResource(R.string.link_dispatch_state_on)
                    val stateOff = stringResource(R.string.link_dispatch_state_off)
                    val holdText = if (radarHoverHoldMs == 0) {
                        stringResource(R.string.link_dispatch_hold_always)
                    } else {
                        "${radarHoverHoldMs}ms"
                    }
                    val behaviorSummary = stringResource(
                        R.string.link_dispatch_behavior_summary,
                        if (radarPointer) stateOn else stateOff,
                        if (radarScreenContent) stateOn else stateOff,
                        holdText,
                        if (openInSmallWindow) stateOn else stateOff,
                    )
                    // 共享折叠卡：点击标题行展开，内容在同卡内动画展开，段间没有空隙。
                    SettingExpandableRow(
                        title = stringResource(R.string.link_dispatch_behavior_title),
                        subtitle = behaviorSummary,
                        expanded = behaviorExpanded,
                        onExpandedChange = { behaviorExpanded = it },
                        expandedContent = {
                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_radar_pointer),
                                summary = stringResource(R.string.link_disp_radar_pointer_summary),
                                onClick = {
                                    scope.launch { LinkRuleRepository.setRadarPointerEnabled(context, !radarPointer) }
                                },
                                endActions = {
                                    Switch(
                                        checked = radarPointer,
                                        onCheckedChange = { checked ->
                                            scope.launch { LinkRuleRepository.setRadarPointerEnabled(context, checked) }
                                        },
                                    )
                                },
                            )
                            val holdDropdownEntry = remember(radarHoverHoldMs) {
                                DropdownEntry(
                                    items = holdValues.mapIndexed { idx, ms ->
                                        DropdownItem(
                                            text = holdLabels[idx],
                                            selected = radarHoverHoldMs == ms,
                                            onClick = {
                                                scope.launch { LinkRuleRepository.setRadarHoverHoldMs(context, ms) }
                                            },
                                        )
                                    },
                                )
                            }

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_radar_hold_title),
                                summary = stringResource(R.string.link_disp_radar_hold_summary),
                                endActions = {
                                    MiuixGlassDropdownMenu(entry = holdDropdownEntry) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.5f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                        ) {
                                            MiuixText(
                                                text = holdLabels[currentHoldIndex],
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_radar_screen_title),
                                summary = stringResource(R.string.link_disp_radar_screen_summary),
                                onClick = {
                                    scope.launch { LinkRuleRepository.setRadarScreenContentEnabled(context, !radarScreenContent) }
                                },
                                endActions = {
                                    Switch(
                                        checked = radarScreenContent,
                                        onCheckedChange = { checked ->
                                            scope.launch { LinkRuleRepository.setRadarScreenContentEnabled(context, checked) }
                                        },
                                    )
                                },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_small_window_title),
                                summary = stringResource(R.string.link_disp_small_window_summary),
                                onClick = {
                                    scope.launch { LinkRuleRepository.setOpenInSmallWindowEnabled(context, !openInSmallWindow) }
                                },
                                endActions = {
                                    Switch(
                                        checked = openInSmallWindow,
                                        onCheckedChange = { checked ->
                                            scope.launch { LinkRuleRepository.setOpenInSmallWindowEnabled(context, checked) }
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            ),
        )

        // 模块 3：【系统默认与兜底设置】（折叠控制台）
        // ==========================================
        groupedCardItems(
            keyPrefix = "link-fallback",
            items = listOf(
                settingsCardScopeItem("block") {
                    val fallbackSummary = if (fallbackBrowser.isNullOrBlank()) {
                        stringResource(R.string.link_disp_fallback_none)
                    } else {
                        stringResource(R.string.link_disp_fallback_summary, fallbackAppDisplayName, fallbackBrowser.orEmpty())
                    }
                    SettingExpandableRow(
                        title = stringResource(R.string.link_dispatch_fallback_title),
                        subtitle = fallbackSummary,
                        expanded = fallbackExpanded,
                        onExpandedChange = { fallbackExpanded = it },
                        expandedContent = {
                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_default_browser_title),
                                summary = stringResource(R.string.link_disp_default_browser_summary),
                                startAction = {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInBrowser,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                                onClick = {
                                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        Toast.makeText(context, resources.getString(R.string.link_disp_set_default_browser_toast), Toast.LENGTH_LONG).show()
                                    }
                                },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_fallback_browser_title),
                                summary = if (fallbackBrowser.isNullOrBlank()) {
                                    stringResource(R.string.link_disp_fallback_unset)
                                } else {
                                    "$fallbackAppDisplayName · $fallbackBrowser"
                                },
                                startAction = if (!fallbackBrowser.isNullOrBlank()) {
                                    {
                                        Box(modifier = Modifier.padding(end = 12.dp)) {
                                            LinkAppIcon(packageName = fallbackBrowser!!, size = 36.dp)
                                        }
                                    }
                                } else null,
                                endActions = if (!fallbackBrowser.isNullOrBlank()) {
                                    {
                                        MiuixTextButton(
                                            text = stringResource(R.string.link_disp_fallback_clear),
                                            onClick = {
                                                scope.launch { LinkRuleRepository.setFallbackBrowser(context, null) }
                                            },
                                        )
                                    }
                                } else null,
                                onClick = { showBrowserPickerSheet = true },
                            )
                            if (fallbackBrowser.isNullOrBlank()) {

                                BasicComponent(
                                    modifier = Modifier.fillMaxWidth(),
                                    title = stringResource(R.string.link_dispatch_selector_timer_title),
                                    summary = stringResource(R.string.link_disp_selector_timer_summary),
                                    onClick = {
                                        scope.launch {
                                            LinkRuleRepository.setSelectorTimerEnabled(context, !selectorTimerEnabled)
                                        }
                                    },
                                    endActions = {
                                        Switch(
                                            checked = selectorTimerEnabled,
                                            onCheckedChange = { checked ->
                                                scope.launch {
                                                    LinkRuleRepository.setSelectorTimerEnabled(context, checked)
                                                }
                                            },
                                        )
                                    },
                                )
                                if (selectorTimerEnabled) {
                                    val timerOptions = listOf(
                                        3 to stringResource(R.string.link_disp_timer_seconds_recommended, 3),
                                        5 to stringResource(R.string.link_disp_timer_seconds, 5),
                                        8 to stringResource(R.string.link_disp_timer_seconds, 8),
                                    )
                                    val timerDropdownEntry = remember(selectorTimerSeconds) {
                                        DropdownEntry(
                                            items = timerOptions.map { (sec, label) ->
                                                DropdownItem(
                                                    text = label,
                                                    selected = selectorTimerSeconds == sec,
                                                    onClick = {
                                                        scope.launch {
                                                            LinkRuleRepository.setSelectorTimerSeconds(context, sec)
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    }

                                    BasicComponent(
                                        modifier = Modifier.fillMaxWidth(),
                                        title = stringResource(R.string.link_dispatch_selector_seconds_title),
                                        summary = stringResource(R.string.link_disp_selector_seconds_summary),
                                        endActions = {
                                            MiuixGlassDropdownMenu(entry = timerDropdownEntry) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.5f))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                ) {
                                                    val currentLabel = timerOptions
                                                        .firstOrNull { it.first == selectorTimerSeconds }?.second
                                                        ?: stringResource(R.string.link_disp_timer_seconds, selectorTimerSeconds)
                                                    MiuixText(
                                                        text = currentLabel,
                                                        style = MiuixTheme.textStyles.footnote1,
                                                        color = MiuixTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Default.ArrowDropDown,
                                                        contentDescription = null,
                                                        tint = MiuixTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    )
                },
            ),
        )

        // 模块 5：【工具与数据管理】（折叠控制台）
        // ==========================================
        groupedCardItems(
            keyPrefix = "link-tools",
            items = listOf(
                settingsCardScopeItem("block") {
                    val toolsSummary = stringResource(R.string.link_disp_tools_summary, exempts.size, extracts.size)
                    SettingExpandableRow(
                        title = stringResource(R.string.link_dispatch_tools_title),
                        subtitle = toolsSummary,
                        expanded = toolsExpanded,
                        onExpandedChange = { toolsExpanded = it },
                        expandedContent = {
                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_templates_title),
                                summary = stringResource(R.string.link_disp_templates_summary),
                                startAction = {
                                    Icon(
                                        imageVector = Icons.Default.LibraryAdd,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                },
                                endActions = {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                },
                                onClick = { showBuiltinImportDialog = true },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_exempt_domains_title),
                                summary = if (exempts.isEmpty()) {
                                    stringResource(R.string.link_disp_exempt_summary_empty)
                                } else {
                                    stringResource(R.string.link_disp_exempt_count, exempts.size)
                                },
                                startAction = {
                                    Icon(
                                        imageVector = Icons.Default.Block,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                },
                                endActions = {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                },
                                onClick = { showExemptsSheet = true },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_export_clipboard),
                                summary = stringResource(R.string.link_disp_export_summary),
                                startAction = {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    scope.launch {
                                        val success = LinkConfigTransfer.exportToClipboard(context)
                                        if (success) {
                                            Toast.makeText(context, resources.getString(R.string.link_disp_export_success), Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, resources.getString(R.string.link_disp_clipboard_unavailable), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            )

                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.link_dispatch_import_title),
                                summary = stringResource(R.string.link_disp_import_summary),
                                startAction = {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    val parsed = LinkConfigTransfer.parseClipboardBackup(context)
                                    if (parsed == null || (parsed.rules.isEmpty() && parsed.exempts.isEmpty() && parsed.extracts.isEmpty())) {
                                        Toast.makeText(context, resources.getString(R.string.link_disp_clipboard_invalid), Toast.LENGTH_SHORT).show()
                                    } else {
                                        clipboardParsedBackup = parsed
                                    }
                                },
                            )
                        },
                    )
                },
            ),
        )

        item(key = "link_dispatch_bottom_spacer") {
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    // 常用模板导入弹窗
    LinkTemplateImportDialog(
        show = showBuiltinImportDialog,
        existingRules = rules,
        onDismissRequest = { showBuiltinImportDialog = false },
        onImport = { selectedRules ->
            scope.launch {
                LinkRuleRepository.updateRules(context) { list ->
                    val existingPatterns = list.map { it.pattern }.toSet()
                    var nextPriority = (list.maxOfOrNull { it.priority } ?: -1) + 1
                    val toAdd = selectedRules
                        .filter { it.pattern !in existingPatterns }
                        .map { it.copy(priority = nextPriority++) }
                    list + toAdd
                }
            }
        },
    )

    // 剪贴板导入弹窗
    val activeClipboardBackup = clipboardParsedBackup
    LinkTemplateImportDialog(
        show = activeClipboardBackup != null,
        existingRules = rules,
        customCandidates = activeClipboardBackup?.rules,
        dialogTitle = stringResource(R.string.link_disp_clipboard_import_title),
        dialogDescription = stringResource(R.string.link_disp_parsed_rules, activeClipboardBackup?.rules?.size ?: 0),
        preselectAllAvailable = true,
        onDismissRequest = { clipboardParsedBackup = null },
        onImport = { selectedRules ->
            val backupToImport = activeClipboardBackup?.copy(rules = selectedRules)
            clipboardParsedBackup = null
            if (backupToImport != null) {
                scope.launch {
                    LinkRuleRepository.importConfig(context, backupToImport)
                }
            }
        },
    )

    // 豁免域名弹窗
    LinkExemptsBottomSheet(
        show = showExemptsSheet,
        exempts = exempts,
        onDismissRequest = { showExemptsSheet = false },
        onAdd = { newExempt ->
            scope.launch {
                LinkRuleRepository.updateExemptDomains(context) { it + newExempt }
            }
        },
        onDelete = { toDelete ->
            scope.launch {
                LinkRuleRepository.updateExemptDomains(context) { list ->
                    list.filterNot { it.domain == toDelete.domain }
                }
            }
        },
        onToggle = { target, enabled ->
            scope.launch {
                LinkRuleRepository.updateExemptDomains(context) { list ->
                    list.map { if (it.domain == target.domain) it.copy(isEnabled = enabled) else it }
                }
            }
        },
    )

    // 兜底备选浏览器选择弹窗
    if (showBrowserPickerSheet) {
        var installedBrowsers by remember { mutableStateOf<List<BrowserAppOption>>(emptyList()) }
        LaunchedEffect(Unit) {
            installedBrowsers = withContext(Dispatchers.IO) {
                BrowserSelectorActivity.queryBrowsers(context)
            }
        }
        MiuixBottomSheet(
            show = true,
            title = stringResource(R.string.link_disp_browser_picker_title),
            onDismissRequest = { showBrowserPickerSheet = false },
            scrollUnderHeader = true,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (installedBrowsers.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        MiuixText(text = stringResource(R.string.link_disp_browser_none), style = MiuixTheme.textStyles.body2)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        
                        contentPadding = LocalMiuixSheetHeaderPadding.current,
                    ) {
                        items(items = installedBrowsers, key = { it.packageName }) { browser ->
                            CardSegment(isFirst = true, isLast = true, outerHorizontalPadding = 0.dp) {
                                BasicComponent(
                                    modifier = Modifier.fillMaxWidth(),
                                    title = browser.label,
                                    summary = browser.packageName,
                                    startAction = {
                                        Box(modifier = Modifier.padding(end = 12.dp)) {
                                            LinkAppIcon(packageName = browser.packageName, size = 36.dp)
                                        }
                                    },
                                    onClick = {
                                        scope.launch {
                                            LinkRuleRepository.setFallbackBrowser(context, browser.packageName)
                                            showBrowserPickerSheet = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkExemptsBottomSheet(
    show: Boolean,
    exempts: List<LinkExemptDomain>,
    onDismissRequest: () -> Unit,
    onAdd: (LinkExemptDomain) -> Unit,
    onDelete: (LinkExemptDomain) -> Unit,
    onToggle: (LinkExemptDomain, Boolean) -> Unit,
) {
    if (!show) return
    var newDomain by remember { mutableStateOf("") }

    MiuixBottomSheet(
        show = true,
        title = stringResource(R.string.link_disp_exempt_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiuixText(
                text = stringResource(R.string.link_disp_exempt_desc),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    MiuixLabeledTextField(
                        value = newDomain,
                        onValueChange = { newDomain = it },
                        label = stringResource(R.string.link_disp_exempt_hint),
                        useLabelAsPlaceholder = false,
                        singleLine = true,
                    )
                }
                GlassDialogButton(
                    role = GlassDialogButtonRole.Primary,
                    enabled = newDomain.trim().isNotBlank(),
                    onClick = {
                        val trimmed = newDomain.trim()
                        if (trimmed.isNotEmpty()) {
                            onAdd(LinkExemptDomain(domain = trimmed))
                            newDomain = ""
                        }
                    },
                ) {
                    MiuixText(
                        text = stringResource(R.string.link_disp_exempt_add),
                        style = MiuixTheme.textStyles.button,
                        maxLines = 1,
                    )
                }
            }

            if (exempts.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    MiuixText(text = stringResource(R.string.link_disp_exempt_empty), style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    
                ) {
                    items(items = exempts, key = { it.domain }) { item ->
                        CardSegment(isFirst = true, isLast = true, outerHorizontalPadding = 0.dp) {
                            BasicComponent(
                                modifier = Modifier.fillMaxWidth(),
                                title = item.domain,
                                endActions = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = item.isEnabled,
                                            onCheckedChange = { onToggle(item, it) },
                                        )
                                        IconButton(onClick = { onDelete(item) }) {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = stringResource(R.string.link_disp_exempt_delete),
                                                tint = MiuixTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 胶囊设置里的滑杆行（标题 + 当前值 + 滑杆），风格与页面其它行一致。 */
@Composable
private fun CapsuleSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiuixText(text = title, style = MiuixTheme.textStyles.body2)
            MiuixText(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
        )
    }
}

/**
 * 胶囊设置里的横向分段选择（显示内容 / 弹出动画）。
 *
 * 三选一竖向排列要占 3 行（≈150dp），横排成一行分段按钮只要 ≈50dp，
 * 折叠卡展开后不至于长到需要滚动。
 */
@Composable
private fun CapsuleSegmentedRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MiuixText(
            text = title,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) {
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MiuixTheme.colorScheme.surface
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) {
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)
                            },
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = option,
                        style = MiuixTheme.textStyles.footnote1,
                        color = if (selected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
