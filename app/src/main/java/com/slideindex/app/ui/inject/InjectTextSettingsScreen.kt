package com.slideindex.app.ui.inject

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.service.InjectTextFilePickerTrampolineActivity
import com.slideindex.app.inject.InjectTextAttachments
import com.slideindex.app.inject.InjectTextAttachmentPathsEditor
import com.slideindex.app.inject.InjectTextBlurScope
import com.slideindex.app.inject.isAttachment
import com.slideindex.app.inject.labelRes
import com.slideindex.app.inject.InjectTextEntry
import com.slideindex.app.inject.InjectTextEntryType
import com.slideindex.app.inject.InjectTextTag
import com.slideindex.app.inject.InjectTextGroup
import com.slideindex.app.inject.InjectTextLimits
import com.slideindex.app.inject.InjectTextPanelLimits
import com.slideindex.app.inject.InjectTextPanelContent
import com.slideindex.app.inject.InjectTextOverlayWindow
import com.slideindex.app.inject.InjectTextPanelSettings
import com.slideindex.app.inject.InjectTextPlaceholders
import com.slideindex.app.inject.InjectTextStore
import com.slideindex.app.inject.InjectTextSubItem
import com.slideindex.app.inject.InjectTextGroupChip
import com.slideindex.app.inject.InjectTextGroupChipsRow
import com.slideindex.app.inject.InjectTextTagRow
import com.slideindex.app.inject.InjectTextAddTile
import com.slideindex.app.inject.InjectTextEntryTile
import com.slideindex.app.inject.injectTextChildTags
import com.slideindex.app.inject.injectTextEntriesForTag
import com.slideindex.app.inject.injectTextTopLevelTags
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSliderRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingRadioRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

/**
 * 「注入文本」管理页（扩展 → 工具 → 注入文本；库里的动作详情也有同一个入口）。
 *
 * 结构：预览 → 面板外观 → 分组 → 两层标签 → 条目。分组、标签、条目都在本页完成，
 * 不再跳转到单独的条目页；布局与注入文本悬浮窗一致（分组芯片行 + 两层标签芯片行 + 条目按钮网格）。
 */
@Composable
fun InjectTextSettingsScreen(
    onBack: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenAiService: () -> Unit = {},
) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf(InjectTextStore.loadGroups(context)) }
    var entries by remember { mutableStateOf(InjectTextStore.loadEntries(context)) }
    var panel by remember { mutableStateOf(InjectTextStore.loadPanelSettings(context)) }
    var groupPrompt by remember { mutableStateOf<GroupPrompt?>(null) }
    // 当前选中的分组及其两层标签 / 条目：都在本页直接展示与编辑。
    var selectedGroupId by remember { mutableStateOf(groups.firstOrNull()?.id) }
    var groupTags by remember {
        mutableStateOf(
            selectedGroupId?.let { InjectTextStore.tagsOfGroup(context, it) }.orEmpty(),
        )
    }
    var groupEntries by remember {
        mutableStateOf(
            selectedGroupId?.let { InjectTextStore.entriesOf(context, it) }.orEmpty(),
        )
    }
    var selectedTag1Id by remember { mutableStateOf<String?>(null) }
    var selectedTag2Id by remember { mutableStateOf<String?>(null) }
    var tagPrompt by remember { mutableStateOf<TagPrompt?>(null) }
    var entryEditor by remember { mutableStateOf<EntryEditor?>(null) }
    // 分组、标签、条目都用芯片行 / 按钮网格（与注入文本悬浮窗一致）。
    val listState = rememberLazyListState()

    fun reloadGroupData() {
        val gid = selectedGroupId?.takeIf { id -> groups.any { it.id == id } }
            ?: groups.firstOrNull()?.id
        if (gid != selectedGroupId) {
            selectedGroupId = gid
            selectedTag1Id = null
            selectedTag2Id = null
        }
        groupTags = gid?.let { InjectTextStore.tagsOfGroup(context, it) }.orEmpty()
        groupEntries = gid?.let { InjectTextStore.entriesOf(context, it) }.orEmpty()
        val validL1 = selectedTag1Id?.takeIf { id ->
            groupTags.any { it.id == id && it.parentId == null }
        }
        if (selectedTag1Id != validL1) {
            selectedTag1Id = validL1
            if (validL1 == null) selectedTag2Id = null
        }
        val validL2 = selectedTag2Id?.takeIf { id ->
            validL1 != null && groupTags.any { it.id == id && it.parentId == validL1 }
        }
        if (selectedTag2Id != validL2) selectedTag2Id = validL2
    }

    LifecycleResumeEffect(Unit) {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.loadEntries(context)
        panel = InjectTextStore.loadPanelSettings(context)
        reloadGroupData()
        onPauseOrDispose { }
    }

    val reload = {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.loadEntries(context)
        reloadGroupData()
    }

    val sectionPreviewTitle = stringResource(R.string.inject_text_section_preview)
    val sectionPanelTitle = stringResource(R.string.inject_text_section_panel)
    val sectionLibraryTitle = stringResource(R.string.inject_text_section_library)
    val sectionMethodTitle = stringResource(R.string.inject_text_section_inject_method)
    val sectionQuickTitle = stringResource(R.string.inject_text_section_quick_input)
    val tagAllLabel = stringResource(R.string.inject_text_tag_all)
    val tagEditLabel = stringResource(R.string.inject_text_tag_edit_action)
    val tagL2Hint = stringResource(R.string.inject_text_tag_l2_hint)

    SettingsScreenScaffold(
        listState = listState,
        title = stringResource(R.string.inject_text_hub_title),
        subtitle = stringResource(R.string.inject_text_page_subtitle),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "inject_text_library_section", title = sectionLibraryTitle)
        // 整个「分组、标签与条目」放进一张卡片里，和「预览」分区一样有背景底色。
        groupedCardItems(
            keyPrefix = "inject-text-library",
            items = buildList {
                add(
                    settingsCardScopeItem("library") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val topTags = injectTextTopLevelTags(groupTags, selectedGroupId)
                            val activeTag1 = topTags.firstOrNull { it.id == selectedTag1Id }
                            val secondTags = injectTextChildTags(groupTags, activeTag1?.id)
                            val visibleEntries = injectTextEntriesForTag(
                                groupEntries,
                                groupTags,
                                selectedTag1Id,
                                selectedTag2Id,
                            )
                            // ---- 分组 ----
                            Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                                InjectTextGroupChipsRow(
                                    groups = groups,
                                    selectedGroupId = selectedGroupId,
                                    groupRows = panel.groupRows.coerceIn(
                                        InjectTextPanelLimits.MIN_GROUP_ROWS,
                                        InjectTextPanelLimits.MAX_GROUP_ROWS,
                                    ),
                                    contentColor = MiuixTheme.colorScheme.onSurface,
                                    mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    interactive = true,
                                    editLabel = tagEditLabel,
                                    onSelectGroup = { groupId ->
                                        if (groupId != selectedGroupId) {
                                            selectedGroupId = groupId
                                            selectedTag1Id = null
                                            selectedTag2Id = null
                                            reloadGroupData()
                                        }
                                    },
                                    onAddGroup = { groupPrompt = GroupPrompt(group = null, name = "", triggerWords = "", showEntryContent = true) },
                                    onEditGroup = { group ->
                                        groupPrompt = GroupPrompt(group = group, name = group.name, triggerWords = group.triggerWords, showEntryContent = group.showEntryContent)
                                    },
                                    onReorderGroups = { orderedIds ->
                                        val byId = groups.associateBy { it.id }
                                        groups = orderedIds.mapNotNull { byId[it] } +
                                            groups.filter { it.id !in orderedIds }
                                    },
                                    onReorderGroupsDone = { orderedIds ->
                                        InjectTextStore.reorderGroups(context, orderedIds)
                                        reloadGroupData()
                                    },
                                    // 设置页：分组名前的眼睛控制是否在悬浮窗显示（悬浮窗自身不显示眼睛）。
                                    showVisibilityToggle = true,
                                    onVisibilityChange = { group, visible ->
                                        InjectTextStore.setGroupVisible(context, group.id, visible)
                                        groups = InjectTextStore.loadGroups(context)
                                    },
                                )
                            }
                            if (selectedGroupId != null) {
                                // ---- 第一层标签 ----
                                Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                                    InjectTextTagRow(
                                        tags = topTags,
                                        selectedTag = activeTag1,
                                        allLabel = tagAllLabel,
                                        editLabel = tagEditLabel,
                                        contentColor = MiuixTheme.colorScheme.onSurface,
                                        mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        interactive = true,
                                        canAdd = true,
                                        onSelect = { id ->
                                            selectedTag1Id = id
                                            selectedTag2Id = null
                                        },
                                        onAdd = { tagPrompt = TagPrompt(tag = null, parentId = null, name = "", triggerWords = "", showEntryContent = true) },
                                        onEdit = { tag ->
                                            tagPrompt = TagPrompt(tag = tag, parentId = null, name = tag.name, triggerWords = tag.triggerWords, showEntryContent = tag.showEntryContent)
                                        },
                                        onReorder = { ids ->
                                            val scope = injectTextTopLevelTags(groupTags, selectedGroupId)
                                            val byId = scope.associateBy { it.id }
                                            val ordered = ids.mapNotNull { byId[it] } +
                                                scope.filter { it.id !in ids }
                                            val newById = ordered.mapIndexed { index, tag ->
                                                tag.copy(order = index)
                                            }.associateBy { it.id }
                                            groupTags = groupTags.map { newById[it.id] ?: it }
                                        },
                                        onReorderDone = { ids ->
                                            selectedGroupId?.let { gid ->
                                                InjectTextStore.reorderTags(context, gid, null, ids)
                                                reloadGroupData()
                                            }
                                        },
                                    )
                                }
                                // ---- 第二层标签 ----
                                Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                                    InjectTextTagRow(
                                        tags = secondTags,
                                        selectedTag = secondTags.firstOrNull { it.id == selectedTag2Id },
                                        allLabel = tagAllLabel,
                                        editLabel = tagEditLabel,
                                        contentColor = MiuixTheme.colorScheme.onSurface,
                                        mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        interactive = true,
                                        canAdd = activeTag1 != null,
                                        onSelect = { id -> selectedTag2Id = id },
                                        onAdd = {
                                            val parent = activeTag1
                                            if (parent == null) {
                                                Toast.makeText(
                                                    context,
                                                    tagL2Hint,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            } else {
                                                tagPrompt = TagPrompt(
                                                    tag = null,
                                                    parentId = parent.id,
                                                    name = "",
                                                    triggerWords = "",
                                                    showEntryContent = true,
                                                )
                                            }
                                        },
                                        onEdit = { tag ->
                                            tagPrompt = TagPrompt(
                                                tag = tag,
                                                parentId = tag.parentId,
                                                name = tag.name,
                                                triggerWords = tag.triggerWords,
                                                showEntryContent = tag.showEntryContent,
                                            )
                                        },
                                        onReorder = { ids ->
                                            val parentId = activeTag1?.id
                                            if (parentId != null) {
                                                val scope = injectTextChildTags(groupTags, parentId)
                                                val byId = scope.associateBy { it.id }
                                                val ordered = ids.mapNotNull { byId[it] } +
                                                    scope.filter { it.id !in ids }
                                                val newById = ordered.mapIndexed { index, tag ->
                                                    tag.copy(order = index)
                                                }.associateBy { it.id }
                                                groupTags = groupTags.map { newById[it.id] ?: it }
                                            }
                                        },
                                        onReorderDone = { ids ->
                                            val parentId = activeTag1?.id
                                            selectedGroupId?.let { gid ->
                                                if (parentId != null) {
                                                    InjectTextStore.reorderTags(
                                                        context = context,
                                                        groupId = gid,
                                                        parentId = parentId,
                                                        orderedIds = ids,
                                                    )
                                                    reloadGroupData()
                                                }
                                            }
                                        },
                                    )
                                }
                                // ---- 条目按钮网格：长按拖动排序，松手落盘 ----
                                val columns = panel.gridColumns.coerceAtLeast(1)
                                ReorderableInjectEntriesGrid(
                                    entries = visibleEntries,
                                    columns = columns,
                                    panel = panel,
                                    onOpenEntry = { entry ->
                                        entryEditor = EntryEditor(
                                            entry = entry,
                                            groupId = entry.groupId,
                                            name = entry.name,
                                            type = entry.type,
                                            content = entry.content,
                                            timeoutSeconds = entry.timeoutSeconds,
                                            streamInjection = entry.streamInjection,
                                            tagId = entry.tagId,
                                            triggerWords = entry.triggerWords,
                                            regexText = entry.regexText,
                                            regexPattern = entry.regexPattern,
                                            subItems = entry.subItems,
                                        )
                                    },
                                    onAddClick = {
                                        val gid = selectedGroupId
                                        if (gid != null) {
                                            entryEditor = EntryEditor(
                                                entry = null,
                                                groupId = gid,
                                                name = "",
                                                type = InjectTextEntryType.TEXT,
                                                content = "",
                                                timeoutSeconds = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                                                streamInjection = false,
                                                tagId = selectedTag2Id ?: selectedTag1Id,
                                            )
                                        }
                                    },
                                    onReorder = { orderedIds ->
                                        selectedGroupId?.let { gid ->
                                            InjectTextStore.reorderEntries(context, gid, orderedIds)
                                            reloadGroupData()
                                        }
                                    },
                                )
                                if (visibleEntries.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.inject_text_empty_hint),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                }
                                // 旧的分组条目页保留为「排序/管理」入口：长按拖动条目排序。
                                val manageGroupId = selectedGroupId
                                if (manageGroupId != null) {
                                    SettingNavigationRow(
                                        icon = { label ->
                                            SymbolsIcon("Edit", contentDescription = label)
                                        },
                                        title = stringResource(R.string.inject_text_section_entries),
                                        subtitle = stringResource(
                                            R.string.inject_text_group_entries_count,
                                            groupEntries.size,
                                        ),
                                        onClick = { onOpenGroup(manageGroupId) },
                                    )
                                }
                            }
                        }
                    }
                )
            },
        )
        settingsLazySmallTitle(key = "inject_text_preview_section", title = sectionPreviewTitle)
        groupedCardItems(
            keyPrefix = "inject-text-preview",
            items = buildList {
                add(
                    settingsCardScopeItem("preview") {
                        PanelPreview()
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "inject_text_panel_section", title = sectionPanelTitle)
        groupedCardItems(
            keyPrefix = "inject-text-panel",
            items = buildList {
                add(
                    settingsCardScopeItem("panel-top-margin") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_top_margin),
                            value = panel.topMarginPercent,
                            range = InjectTextPanelLimits.MIN_TOP_MARGIN_PERCENT..
                                InjectTextPanelLimits.MAX_TOP_MARGIN_PERCENT,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_percent_value,
                                    (v * 100).roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(topMarginPercent = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-width") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_width),
                            value = panel.widthPercent,
                            range = InjectTextPanelLimits.MIN_WIDTH_PERCENT..
                                InjectTextPanelLimits.MAX_WIDTH_PERCENT,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_percent_value,
                                    (v * 100).roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(widthPercent = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-max-height") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_height),
                            value = panel.maxHeightPercent,
                            range = InjectTextPanelLimits.MIN_PANEL_HEIGHT_PERCENT..
                                InjectTextPanelLimits.MAX_PANEL_HEIGHT_PERCENT,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_percent_value,
                                    (v * 100).roundToInt(),
                                )
                            },
                            steps = 14,
                            onValueChange = { value ->
                                panel = panel.copy(maxHeightPercent = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )

                add(
                    settingsCardScopeItem("panel-tint") {
                        TintRow(
                            panel = panel,
                            onPickAuto = {
                                panel = panel.copy(followSystemTheme = true)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                            onPickTint = { argb ->
                                panel = panel.copy(
                                    tintArgb = argb,
                                    followSystemTheme = false,
                                )
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-opacity") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_opacity),
                            value = panel.opacity,
                            range = InjectTextPanelLimits.MIN_OPACITY..
                                InjectTextPanelLimits.MAX_OPACITY,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_percent_value,
                                    (v * 100).roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(opacity = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-blur") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_blur),
                            value = panel.blurRadiusDp,
                            range = InjectTextPanelLimits.MIN_BLUR_DP..
                                InjectTextPanelLimits.MAX_BLUR_DP,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_blur_value,
                                    v.roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(blurRadiusDp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-blur-scope-screen") {
                        SettingRadioRow(
                            title = stringResource(R.string.inject_text_panel_blur_scope_screen),
                            subtitle = stringResource(R.string.inject_text_panel_blur_scope_screen_summary),
                            selected = panel.blurScope == InjectTextBlurScope.SCREEN,
                            enabled = true,
                            segmentKey = "panel-blur-scope-screen",
                            onClick = {
                                panel = panel.copy(blurScope = InjectTextBlurScope.SCREEN)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-blur-scope-panel") {
                        SettingRadioRow(
                            title = stringResource(R.string.inject_text_panel_blur_scope_panel),
                            subtitle = stringResource(R.string.inject_text_panel_blur_scope_panel_summary),
                            selected = panel.blurScope == InjectTextBlurScope.PANEL,
                            enabled = true,
                            segmentKey = "panel-blur-scope-panel",
                            onClick = {
                                panel = panel.copy(blurScope = InjectTextBlurScope.PANEL)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-group-rows") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_group_rows),
                            value = panel.groupRows.toFloat(),
                            range = InjectTextPanelLimits.MIN_GROUP_ROWS.toFloat()..
                                InjectTextPanelLimits.MAX_GROUP_ROWS.toFloat(),
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_group_rows_value,
                                    v.roundToInt(),
                                )
                            },
                            steps = InjectTextPanelLimits.MAX_GROUP_ROWS -
                                InjectTextPanelLimits.MIN_GROUP_ROWS - 1,
                            onValueChange = { value ->
                                panel = panel.copy(groupRows = value.toInt())
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-columns") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_panel_columns),
                            value = panel.gridColumns.toFloat(),
                            range = InjectTextPanelLimits.MIN_GRID_COLUMNS.toFloat()..
                                InjectTextPanelLimits.MAX_GRID_COLUMNS.toFloat(),
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_columns_value,
                                    v.roundToInt(),
                                )
                            },
                            steps = InjectTextPanelLimits.MAX_GRID_COLUMNS -
                                InjectTextPanelLimits.MIN_GRID_COLUMNS - 1,
                            onValueChange = { value ->
                                panel = panel.copy(gridColumns = value.toInt())
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("entry-height") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_entry_height),
                            value = panel.entryHeightDp,
                            range = InjectTextPanelLimits.MIN_ENTRY_HEIGHT_DP..
                                InjectTextPanelLimits.MAX_ENTRY_HEIGHT_DP,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_blur_value,
                                    v.roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(entryHeightDp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("entry-height-uniform") {
                        SettingSwitchRow(
                            title = stringResource(R.string.inject_text_entry_height_uniform),
                            subtitle = stringResource(R.string.inject_text_entry_height_uniform_summary),
                            checked = panel.entryHeightUniform,
                            enabled = true,
                            onCheckedChange = { checked ->
                                panel = panel.copy(entryHeightUniform = checked)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("entry-name-size") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_entry_name_size),
                            value = panel.entryNameSizeSp,
                            range = InjectTextPanelLimits.MIN_ENTRY_NAME_SIZE_SP..
                                InjectTextPanelLimits.MAX_ENTRY_NAME_SIZE_SP,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_sp_value,
                                    v.roundToInt(),
                                )
                            },
                            onValueChange = { value ->
                                panel = panel.copy(entryNameSizeSp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("panel-preview-size") {
                        InjectSliderRow(
                            title = stringResource(R.string.inject_text_preview_size),
                            value = panel.panelPreviewSizeDp,
                            range = InjectTextPanelLimits.MIN_ATTACHMENT_PREVIEW_DP..
                                InjectTextPanelLimits.MAX_ATTACHMENT_PREVIEW_DP,
                            formatLabel = { v ->
                                context.getString(
                                    R.string.inject_text_blur_value,
                                    v.roundToInt(),
                                )
                            },
                            steps = 54,
                            onValueChange = { value ->
                                panel = panel.copy(panelPreviewSizeDp = value)
                                InjectTextStore.savePanelSettings(context, panel)
                            },
                        )
                    },
                )
            },
        )

        // ---- 注入方式：每种方式独立开关，默认只开无障碍；失败兜底 / 保持面板 / 超时也放这里 ----
        settingsLazySmallTitle(key = "inject_text_method_section", title = sectionMethodTitle)
        groupedCardItems(
            keyPrefix = "inject-text-methods",
            items = buildList {
                add(settingsCardScopeItem("method-a11y") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_method_accessibility),
                        subtitle = stringResource(R.string.inject_text_method_accessibility_desc),
                        checked = panel.injectMethodAccessibility,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(injectMethodAccessibility = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("method-shell-input") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_method_shell_input),
                        subtitle = stringResource(R.string.inject_text_method_shell_input_desc),
                        checked = panel.injectMethodShellInput,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(injectMethodShellInput = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("method-key-events") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_method_key_events),
                        subtitle = stringResource(R.string.inject_text_method_key_events_desc),
                        checked = panel.injectMethodKeyEvents,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(injectMethodKeyEvents = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("method-clipboard") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_method_clipboard),
                        subtitle = stringResource(R.string.inject_text_method_clipboard_desc),
                        checked = panel.injectMethodClipboard,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(injectMethodClipboard = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("inject-fallback") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_fallback_copy),
                        subtitle = stringResource(R.string.inject_text_fallback_copy_summary),
                        checked = panel.fallbackToClipboard,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(fallbackToClipboard = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("inject-keep-open") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_keep_open),
                        subtitle = stringResource(R.string.inject_text_keep_open_summary),
                        checked = panel.keepOpenAfterInject,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(keepOpenAfterInject = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("inject-timeout") {
                    InjectSliderRow(
                        title = stringResource(R.string.inject_text_inject_timeout),
                        value = panel.injectTimeoutSeconds.toFloat(),
                        range = InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS.toFloat()..
                            InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS.toFloat(),
                        formatLabel = { v ->
                            context.getString(
                                R.string.inject_text_timeout_value,
                                v.roundToInt(),
                            )
                        },
                        steps = InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS -
                            InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS - 1,
                        onValueChange = { value ->
                            panel = panel.copy(injectTimeoutSeconds = value.toInt())
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
            },
        )

        // ---- 快速输入悬浮窗：条目名称 / 注入内容字号 ----
        settingsLazySmallTitle(key = "inject_text_quick_section", title = sectionQuickTitle)
        groupedCardItems(
            keyPrefix = "inject-text-quick",
            items = buildList {
                add(settingsCardScopeItem("quick-enabled") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_quick_enabled),
                        subtitle = stringResource(R.string.inject_text_quick_enabled_summary),
                        checked = panel.quickInputEnabled,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(quickInputEnabled = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                            if (!checked) {
                                com.slideindex.app.inject.InjectTextQuickInputWindow.dismiss()
                            }
                        },
                    )
                })
                add(settingsCardScopeItem("quick-show-content") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_quick_show_content),
                        subtitle = stringResource(R.string.inject_text_quick_show_content_summary),
                        checked = panel.quickShowEntryContent,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(quickShowEntryContent = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("quick-show-preview") {
                    SettingSwitchRow(
                        title = stringResource(R.string.inject_text_quick_show_preview),
                        subtitle = stringResource(R.string.inject_text_quick_show_preview_summary),
                        checked = panel.quickShowPreviewThumbnail,
                        enabled = true,
                        onCheckedChange = { checked ->
                            panel = panel.copy(quickShowPreviewThumbnail = checked)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("quick-name-size") {
                    InjectSliderRow(
                        title = stringResource(R.string.inject_text_quick_name_size),
                        value = panel.quickNameSizeSp,
                        range = 6f..30f,
                        formatLabel = { v ->
                            context.getString(
                                R.string.inject_text_sp_value,
                                v.roundToInt(),
                            )
                        },
                        steps = 23,
                        onValueChange = { value ->
                            panel = panel.copy(quickNameSizeSp = value)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("quick-content-size") {
                    InjectSliderRow(
                        title = stringResource(R.string.inject_text_quick_content_size),
                        value = panel.quickContentSizeSp,
                        range = 6f..26f,
                        formatLabel = { v ->
                            context.getString(
                                R.string.inject_text_sp_value,
                                v.roundToInt(),
                            )
                        },
                        steps = 19,
                        onValueChange = { value ->
                            panel = panel.copy(quickContentSizeSp = value)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("quick-preview-size") {
                    InjectSliderRow(
                        title = stringResource(R.string.inject_text_preview_size),
                        value = panel.quickPreviewSizeDp,
                        range = InjectTextPanelLimits.MIN_ATTACHMENT_PREVIEW_DP..
                            InjectTextPanelLimits.MAX_ATTACHMENT_PREVIEW_DP,
                        formatLabel = { v ->
                            context.getString(
                                R.string.inject_text_blur_value,
                                v.roundToInt(),
                            )
                        },
                        steps = 54,
                        onValueChange = { value ->
                            panel = panel.copy(quickPreviewSizeDp = value)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
                add(settingsCardScopeItem("quick-entry-height") {
                    InjectSliderRow(
                        title = stringResource(R.string.inject_text_quick_entry_height),
                        value = panel.quickEntryHeightDp,
                        range = 28f..100f,
                        formatLabel = { v ->
                            context.getString(
                                R.string.inject_text_panel_height_value,
                                v.roundToInt(),
                            )
                        },
                        steps = 71,
                        onValueChange = { value ->
                            panel = panel.copy(quickEntryHeightDp = value)
                            InjectTextStore.savePanelSettings(context, panel)
                        },
                    )
                })
            },
        )

    }

    GroupPromptDialog(
        show = groupPrompt != null,
        prompt = groupPrompt,
        onNameChange = { groupPrompt = groupPrompt?.copy(name = it) },
        onTriggerWordsChange = { words -> groupPrompt = groupPrompt?.copy(triggerWords = words) },
        onShowEntryContentChange = { show ->
            groupPrompt = groupPrompt?.copy(showEntryContent = show)
        },
        onDismiss = { groupPrompt = null },
        onSave = {
            groupPrompt?.let { prompt ->
                val name = prompt.name.trim().take(InjectTextLimits.MAX_GROUP_NAME_LENGTH)
                if (name.isNotBlank()) {
                    val target = prompt.group
                        ?: InjectTextGroup(id = InjectTextStore.newId(), name = name)
                    InjectTextStore.upsertGroup(
                        context,
                        target.copy(
                            name = name,
                            triggerWords = groupPrompt?.triggerWords.orEmpty(),
                            showEntryContent = groupPrompt?.showEntryContent ?: true,
                        ),
                    )
                    reload()
                }
            }
            groupPrompt = null
        },
        onDelete = {
            groupPrompt?.group?.let { group -> InjectTextStore.deleteGroup(context, group.id) }
            reload()
            groupPrompt = null
        },
        onDismissFinished = { groupPrompt = null },
    )

    TagPromptDialog(
        show = tagPrompt != null,
        prompt = tagPrompt,
        onNameChange = { tagPrompt = tagPrompt?.copy(name = it) },
        onTriggerWordsChange = { words -> tagPrompt = tagPrompt?.copy(triggerWords = words) },
        onShowEntryContentChange = { show ->
            tagPrompt = tagPrompt?.copy(showEntryContent = show)
        },
        onDismiss = { tagPrompt = null },
        onSave = {
            tagPrompt?.let { prompt ->
                val name = prompt.name.trim().take(InjectTextLimits.MAX_GROUP_NAME_LENGTH)
                if (name.isNotBlank()) {
                    val target = prompt.tag ?: InjectTextTag(
                        id = InjectTextStore.newId(),
                        groupId = selectedGroupId ?: "",
                        parentId = prompt.parentId,
                        name = name,
                    )
                    InjectTextStore.upsertTag(
                        context,
                        target.copy(
                            name = name,
                            triggerWords = tagPrompt?.triggerWords.orEmpty(),
                            showEntryContent = tagPrompt?.showEntryContent ?: true,
                        ),
                    )
                    if (prompt.tag == null) {
                        // 新建后自动选中：一级 → 清空二级；二级 → 选中它所属的一级。
                        if (target.parentId == null) {
                            selectedTag1Id = target.id
                            selectedTag2Id = null
                        } else {
                            selectedTag1Id = target.parentId
                            selectedTag2Id = target.id
                        }
                    }
                    reloadGroupData()
                }
            }
            tagPrompt = null
        },
        onDelete = {
            tagPrompt?.tag?.let { tag ->
                InjectTextStore.deleteTag(context, tag.id)
                if (selectedTag1Id == tag.id) {
                    selectedTag1Id = null
                    selectedTag2Id = null
                }
                if (selectedTag2Id == tag.id) selectedTag2Id = null
                reloadGroupData()
            }
            tagPrompt = null
        },
        onDismissFinished = { tagPrompt = null },
    )

    EntryEditorDialog(
        show = entryEditor != null,
        state = entryEditor,
        tags = groupTags,
        onOpenAiService = {
            entryEditor = null
            onOpenAiService()
        },
        onChange = { entryEditor = it },
        onDismiss = { entryEditor = null },
        onSave = {
            entryEditor?.let { state ->
                val entry = (state.entry ?: InjectTextEntry(
                    id = InjectTextStore.newId(),
                    groupId = state.groupId,
                    name = "",
                )).copy(
                    groupId = state.groupId,
                    name = state.name.trim().ifBlank {
                        val fallback = if (state.type.isAttachment) {
                            InjectTextAttachments.fileNameFromPath(
                            InjectTextAttachments.resolvedPathsCached(state.content).firstOrNull().orEmpty(),
                        )
                        } else {
                            state.content.trim().lineSequence().firstOrNull().orEmpty()
                        }
                        fallback.take(InjectTextLimits.MAX_NAME_LENGTH)
                    },
                    type = state.type,
                    content = state.content,
                    timeoutSeconds = state.timeoutSeconds.coerceIn(
                        InjectTextLimits.MIN_TIMEOUT_SECONDS,
                        InjectTextLimits.MAX_TIMEOUT_SECONDS,
                    ),
                    tagId = state.tagId,
                    streamInjection = state.streamInjection,
                    triggerWords = state.triggerWords,
                    regexText = state.regexText,
                    regexPattern = state.regexPattern,
                    subItems = state.subItems,
                )
                InjectTextStore.upsertEntry(context, entry)
                reloadGroupData()
            }
            entryEditor = null
        },
        onDelete = {
            entryEditor?.entry?.let { InjectTextStore.deleteEntry(context, it.id) }
            reloadGroupData()
            entryEditor = null
        },
        onCopy = {
            entryEditor?.let { state ->
                state.entry?.let { source ->
                    val copy = source.copy(
                        id = InjectTextStore.newId(),
                        groupId = state.groupId,
                        name = state.name.trim().ifBlank { source.name },
                        type = state.type,
                        content = state.content,
                        timeoutSeconds = state.timeoutSeconds.coerceIn(
                            InjectTextLimits.MIN_TIMEOUT_SECONDS,
                            InjectTextLimits.MAX_TIMEOUT_SECONDS,
                        ),
                        streamInjection = state.streamInjection,
                        tagId = state.tagId,
                        triggerWords = state.triggerWords,
                        regexText = state.regexText,
                        regexPattern = state.regexPattern,
                        subItems = state.subItems,
                    )
                    InjectTextStore.upsertEntry(context, copy)
                    reloadGroupData()
                    // 保持编辑窗口，之后继续编辑/保存的是副本。
                    entryEditor = state.copy(entry = copy)
                }
            }
        },
        onDismissFinished = { entryEditor = null },
    )
}

/** 某个分组内部的条目列表：点击编辑，长按拖动排序（旧路由保留，groupId 真正生效）。 */
@Composable
fun InjectTextGroupEntriesScreen(
    groupId: String,
    onBack: () -> Unit,
    onOpenAiService: () -> Unit = {},
) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf(InjectTextStore.loadGroups(context)) }
    var entries by remember { mutableStateOf(InjectTextStore.entriesOf(context, groupId)) }
    var entryEditor by remember { mutableStateOf<EntryEditor?>(null) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("entry-")
        val toId = (to.key as? String)?.removePrefix("entry-")
        val fromIndex = entries.indexOfFirst { it.id == fromId }
        val toIndex = entries.indexOfFirst { it.id == toId }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            entries = entries.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }

    LifecycleResumeEffect(Unit) {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.entriesOf(context, groupId)
        onPauseOrDispose { }
    }

    val reload = {
        groups = InjectTextStore.loadGroups(context)
        entries = InjectTextStore.entriesOf(context, groupId)
    }
    val groupName = groups.firstOrNull { it.id == groupId }?.name.orEmpty()

    SettingsScreenScaffold(
        listState = listState,
        title = groupName.ifBlank { stringResource(R.string.inject_text_section_entries) },
        subtitle = stringResource(R.string.inject_text_group_entries_count, entries.size),
        onBack = onBack,
    ) {
        groupedCardItems(
            keyPrefix = "inject-text-entry-add",
            items = buildList {
                add(
                    settingsCardScopeItem("entry-add") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Add", contentDescription = label) },
                            title = stringResource(R.string.inject_text_entry_new),
                            subtitle = stringResource(R.string.inject_text_entry_new_desc),
                            onClick = {
                                entryEditor = EntryEditor(
                                    entry = null,
                                    groupId = groupId,
                                    name = "",
                                    type = InjectTextEntryType.TEXT,
                                    content = "",
                                    timeoutSeconds = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                                    streamInjection = false,
                                )
                            },
                        )
                    },
                )
            },
        )
        item(key = "inject-text-entries-gap") { Spacer(modifier = Modifier.height(12.dp)) }
        entries.forEachIndexed { index, entry ->
            val itemKey = "entry-${entry.id}"
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    BasicComponent(
                        modifier = Modifier
                            .miuixGroupedCardItem(index, entries.size)
                            .longPressDraggableHandle(
                                onDragStarted = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    InjectTextStore.reorderEntries(
                                        context = context,
                                        groupId = groupId,
                                        orderedIds = entries.map { it.id },
                                    )
                                },
                            ),
                        title = InjectTextAttachments.displayName(entry),
                        summary = when (entry.type) {
                            InjectTextEntryType.SHELL -> stringResource(
                                R.string.inject_text_entry_shell_summary,
                                entry.timeoutSeconds,
                            )
                            InjectTextEntryType.AI -> stringResource(
                                if (entry.streamInjection) R.string.inject_text_ai_stream
                                else R.string.inject_text_type_ai,
                            )
                            InjectTextEntryType.IMAGE,
                            InjectTextEntryType.VIDEO,
                            InjectTextEntryType.FILE -> entry.content
                            else -> stringResource(R.string.inject_text_type_text)
                        },
                        onClick = {
                            entryEditor = EntryEditor(
                                entry = entry,
                                groupId = entry.groupId,
                                name = entry.name,
                                type = entry.type,
                                content = entry.content,
                                timeoutSeconds = entry.timeoutSeconds,
                                streamInjection = entry.streamInjection,
                                tagId = entry.tagId,
                                triggerWords = entry.triggerWords,
                                regexText = entry.regexText,
                                regexPattern = entry.regexPattern,
                                subItems = entry.subItems,
                            )
                        },
                    )
                }
            }
        }
        item(key = "inject-text-entries-gap-end") {
            Spacer(modifier = Modifier.height(12.dp))
        }
        if (entries.isEmpty()) {
            item(key = "inject-text-entries-empty") {
                Text(
                    text = stringResource(R.string.inject_text_empty_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }

    EntryEditorDialog(
        show = entryEditor != null,
        state = entryEditor,
        tags = entryEditor?.groupId?.let { InjectTextStore.tagsOfGroup(context, it) }.orEmpty(),
        onOpenAiService = {
            entryEditor = null
            onOpenAiService()
        },
        onChange = { entryEditor = it },
        onDismiss = { entryEditor = null },
        onSave = {
            entryEditor?.let { state ->
                val entry = (state.entry ?: InjectTextEntry(
                    id = InjectTextStore.newId(),
                    groupId = state.groupId,
                    name = "",
                )).copy(
                    groupId = state.groupId,
                    name = state.name.trim().ifBlank {
                        val fallback = if (state.type.isAttachment) {
                            InjectTextAttachments.fileNameFromPath(
                            InjectTextAttachments.resolvedPathsCached(state.content).firstOrNull().orEmpty(),
                        )
                        } else {
                            state.content.trim().lineSequence().firstOrNull().orEmpty()
                        }
                        fallback.take(InjectTextLimits.MAX_NAME_LENGTH)
                    },
                    type = state.type,
                    content = state.content,
                    timeoutSeconds = state.timeoutSeconds.coerceIn(
                        InjectTextLimits.MIN_TIMEOUT_SECONDS,
                        InjectTextLimits.MAX_TIMEOUT_SECONDS,
                    ),
                    tagId = state.tagId,
                    streamInjection = state.streamInjection,
                    triggerWords = state.triggerWords,
                    regexText = state.regexText,
                    regexPattern = state.regexPattern,
                    subItems = state.subItems,
                )
                InjectTextStore.upsertEntry(context, entry)
                reload()
            }
            entryEditor = null
        },
        onDelete = {
            entryEditor?.entry?.let { InjectTextStore.deleteEntry(context, it.id) }
            reload()
            entryEditor = null
        },
        onCopy = {
            entryEditor?.let { state ->
                state.entry?.let { source ->
                    val copy = source.copy(
                        id = InjectTextStore.newId(),
                        groupId = state.groupId,
                        name = state.name.trim().ifBlank { source.name },
                        type = state.type,
                        content = state.content,
                        timeoutSeconds = state.timeoutSeconds.coerceIn(
                            InjectTextLimits.MIN_TIMEOUT_SECONDS,
                            InjectTextLimits.MAX_TIMEOUT_SECONDS,
                        ),
                        streamInjection = state.streamInjection,
                        tagId = state.tagId,
                        triggerWords = state.triggerWords,
                        regexText = state.regexText,
                        regexPattern = state.regexPattern,
                        subItems = state.subItems,
                    )
                    InjectTextStore.upsertEntry(context, copy)
                    reload()
                    // 保持编辑窗口，之后继续编辑/保存的是副本。
                    entryEditor = state.copy(entry = copy)
                }
            }
        },
        onDismissFinished = { entryEditor = null },
    )
}

/** 设置页编辑标签：重命名 / 删除；新建时 parentId 决定层级。 */
private data class TagPrompt(
    val tag: InjectTextTag?,
    val parentId: String?,
    val name: String,
    val triggerWords: String = "",
    val showEntryContent: Boolean = true,
)

@Composable
private fun TagPromptDialog(
    show: Boolean,
    prompt: TagPrompt?,
    onNameChange: (String) -> Unit,
    onTriggerWordsChange: (String) -> Unit,
    onShowEntryContentChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    MiuixAdaptiveDialog(
        onDismissRequest = onDismiss,
        show = show,
        onDismissFinished = onDismissFinished,
        title = stringResource(
            when {
                prompt?.tag != null -> R.string.inject_text_tag_edit
                prompt?.parentId == null -> R.string.inject_text_tag_new_l1
                else -> R.string.inject_text_tag_new_l2
            },
        ),
        content = {
            prompt?.let { current ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiuixLabeledTextField(
                        value = current.name,
                        onValueChange = onNameChange,
                        label = stringResource(R.string.inject_text_tag_name),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MiuixLabeledTextField(
                        value = current.triggerWords,
                        onValueChange = onTriggerWordsChange,
                        label = stringResource(R.string.inject_text_trigger_words),
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.inject_text_quick_show_content),
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = current.showEntryContent,
                            onCheckedChange = onShowEntryContentChange,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    MiuixDialogActionsRow(
                        actions = buildList {
                            if (current.tag != null) {
                                add(MiuixDialogAction(stringResource(R.string.inject_text_delete), onDelete, destructive = true))
                            }
                            add(MiuixDialogAction(stringResource(R.string.inject_text_cancel), onDismiss))
                            add(MiuixDialogAction(stringResource(R.string.inject_text_save), onSave, primary = true))
                        },
                    )
                }
            }
        },
    )
}

/** 编辑弹窗里"当前光标在哪个框"，决定占位符插到哪里。 */
private enum class EditorField { NAME, CONTENT, REGEX_TEXT }

private data class GroupPrompt(
    val group: InjectTextGroup?,
    val name: String,
    val triggerWords: String = "",
    val showEntryContent: Boolean = true,
)

private data class EntryEditor(
    val entry: InjectTextEntry?,
    val groupId: String,
    val name: String,
    val type: InjectTextEntryType,
    val content: String,
    val timeoutSeconds: Int,
    /** AI 条目：模型回答是否流式写入输入框。 */
    val streamInjection: Boolean = false,
    /** 条目所属标签：null = 直接属于分组；否则为第一层/第二层标签 id。 */
    val tagId: String? = null,
    /** 触发词（每行一个正则）。 */
    val triggerWords: String = "",
    /** 正则文本提取分区。 */
    val regexText: String = "",
    val regexPattern: String = "",
    /** 子项列表。 */
    val subItems: List<InjectTextSubItem> = emptyList(),
)

@Composable
private fun InjectSliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatLabel: (Float) -> String,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    MiuixSliderRow(
        title = title,
        value = value,
        valueRange = range,
        steps = steps,
        formatLabel = formatLabel,
        onValueChange = onValueChange,
    )
}

/**
 * 面板色调选择：第一块是「自动（跟随系统亮/暗主题）」，后面是预设色。
 *
 * 布局：4 列圆角色块（选中 = 主色实线框 + 对勾），比原来 24dp 的圆点更好点、也更容易分辨。
 */
@Composable
private fun TintRow(
    panel: InjectTextPanelSettings,
    onPickAuto: () -> Unit,
    onPickTint: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.inject_text_panel_tint),
            style = MiuixTheme.textStyles.body1,
        )
        val options: List<Long?> = listOf(null) + InjectTextPanelLimits.TINTS
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.chunked(4).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowOptions.forEach { argb ->
                        if (argb == null) {
                            AutoTintSwatch(
                                selected = panel.followSystemTheme,
                                onClick = onPickAuto,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            TintSwatch(
                                argb = argb,
                                selected = !panel.followSystemTheme && argb == panel.tintArgb,
                                onClick = { onPickTint(argb) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(4 - rowOptions.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
        Text(
            text = if (panel.followSystemTheme) {
                stringResource(R.string.inject_text_panel_tint_auto_desc)
            } else {
                stringResource(R.string.inject_text_panel_tint_custom_desc)
            },
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun placeholderGroupTitle(group: InjectTextPlaceholders.PlaceholderGroup): String =
    stringResource(
        when (group) {
            InjectTextPlaceholders.PlaceholderGroup.DATE_TIME ->
                R.string.inject_text_placeholder_group_datetime
            InjectTextPlaceholders.PlaceholderGroup.INPUT ->
                R.string.inject_text_placeholder_group_input
            InjectTextPlaceholders.PlaceholderGroup.CURSOR_POSITION ->
                R.string.inject_text_placeholder_group_cursor
        },
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceholderChipsFlow(
    group: InjectTextPlaceholders.PlaceholderGroup,
    onClick: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        group.keys.forEach { key ->
            EditorPlaceholderChip(
                text = InjectTextPlaceholders.describe(key),
                onClick = { onClick(key) },
            )
        }
    }
}

@Composable
private fun EditorPlaceholderChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

@Composable
private fun TintSwatch(
    argb: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swatch = Color(argb)
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(swatch)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.outline.copy(alpha = 0.35f)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            val luminance = 0.299f * swatch.red + 0.587f * swatch.green + 0.114f * swatch.blue
            val checkColor = if (luminance > 0.55f) Color(0xFF1B1B1F) else Color.White
            MiuixSymbolIcon(
                icon = MiuixIcons.Symbol.Ok.at(430f),
                contentDescription = null,
                tint = checkColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AutoTintSwatch(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val gradient = androidx.compose.ui.graphics.Brush.horizontalGradient(
        listOf(Color(0xFF1C1C1E), Color(0xFFF4F4F7)),
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(gradient)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.outline.copy(alpha = 0.35f)
                },
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MiuixSymbolIcon(
            icon = if (selected) {
                MiuixIcons.Symbol.Ok.at(430f)
            } else {
                MiuixIcons.Symbol.Theme.at(430f)
            },
            contentDescription = stringResource(R.string.inject_text_panel_tint_auto),
            tint = if (selected) MiuixTheme.colorScheme.primary else Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun GroupPromptDialog(
    show: Boolean,
    prompt: GroupPrompt?,
    onNameChange: (String) -> Unit,
    onTriggerWordsChange: (String) -> Unit,
    onShowEntryContentChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    MiuixAdaptiveDialog(
        onDismissRequest = onDismiss,
        show = show,
        onDismissFinished = onDismissFinished,
        title = stringResource(
            if (prompt?.group == null) {
                R.string.inject_text_group_new
            } else {
                R.string.inject_text_group_edit
            },
        ),
        content = {
            prompt?.let { current ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiuixLabeledTextField(
                        value = current.name,
                        onValueChange = onNameChange,
                        label = stringResource(R.string.inject_text_group_name),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MiuixLabeledTextField(
                        value = current.triggerWords,
                        onValueChange = onTriggerWordsChange,
                        label = stringResource(R.string.inject_text_trigger_words),
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.inject_text_quick_show_content),
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = current.showEntryContent,
                            onCheckedChange = onShowEntryContentChange,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    MiuixDialogActionsRow(
                        actions = buildList {
                            if (current.group != null) {
                                add(MiuixDialogAction(stringResource(R.string.inject_text_delete), onDelete, destructive = true))
                            }
                            add(MiuixDialogAction(stringResource(R.string.inject_text_cancel), onDismiss))
                            add(MiuixDialogAction(stringResource(R.string.inject_text_save), onSave, primary = true))
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun EntryEditorDialog(
    show: Boolean,
    state: EntryEditor?,
    tags: List<InjectTextTag>,
    onOpenAiService: () -> Unit,
    onChange: (EntryEditor) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val context = LocalContext.current
    // 每次重新打开对话框都换一个 key，让 TextFieldState 重新按最新条目内容初始化，
    // 否则记住的是上次编辑时的旧文本，保存后再打开看不到最新结果。
    var editorSession by remember { mutableIntStateOf(0) }
    LaunchedEffect(show) {
        if (show) editorSession++
    }
    MiuixAdaptiveDialog(
        onDismissRequest = onDismiss,
        show = show,
        onDismissFinished = onDismissFinished,
        title = stringResource(
            if (state?.entry == null) {
                R.string.inject_text_entry_new
            } else {
                R.string.inject_text_entry_edit
            },
        ),
        content = {
            state?.let { current ->
                // 文本与选区都由 TextFieldState 持有，输入时不会被父层的重建打断。
                val fieldKey = "${current.entry?.id ?: "new-entry"}-$editorSession"
                val triggerState = key(fieldKey) {
                    rememberTextFieldState(initialText = current.triggerWords)
                }
                val nameState = key(fieldKey) {
                    rememberTextFieldState(initialText = current.name)
                }
                val contentState = key(fieldKey) {
                    rememberTextFieldState(initialText = current.content)
                }
                val regexTextState = key(fieldKey) {
                    rememberTextFieldState(initialText = current.regexText)
                }
                val regexPatternState = key(fieldKey) {
                    rememberTextFieldState(initialText = current.regexPattern)
                }
                // 占位符插到"当前有光标的那个框"：名称还是内容。
                var focusedField by remember(fieldKey) {
                    mutableStateOf(EditorField.CONTENT)
                }
                var focusedSubItem by remember(fieldKey) {
                    mutableStateOf<Int?>(null)
                }
                SyncTextFieldState(triggerState) { text ->
                    if (text != current.triggerWords) onChange(current.copy(triggerWords = text))
                }
                SyncTextFieldState(nameState) { text ->
                    if (text != current.name) onChange(current.copy(name = text))
                }
                SyncTextFieldState(contentState) { text ->
                    if (text != current.content) onChange(current.copy(content = text))
                }
                SyncTextFieldState(regexTextState) { text ->
                    if (text != current.regexText) onChange(current.copy(regexText = text))
                }
                SyncTextFieldState(regexPatternState) { text ->
                    if (text != current.regexPattern) onChange(current.copy(regexPattern = text))
                }
                val insertToken: (String) -> Unit = { token ->
                    val subIndex = focusedSubItem
                    if (subIndex != null && subIndex in current.subItems.indices) {
                        val next = current.subItems.toMutableList()
                        next[subIndex] = next[subIndex].copy(
                            content = next[subIndex].content + token,
                        )
                        onChange(current.copy(subItems = next))
                    } else {
                        val target = when (focusedField) {
                            EditorField.NAME -> nameState
                            EditorField.CONTENT -> contentState
                            EditorField.REGEX_TEXT -> regexTextState
                        }
                        target.edit {
                            val start = selection.min
                            val end = selection.max
                            replace(start, end, token)
                            selection = TextRange(start + token.length)
                        }
                        when (focusedField) {
                            EditorField.NAME -> onChange(current.copy(name = target.text.toString()))
                            EditorField.CONTENT ->
                                onChange(current.copy(content = target.text.toString()))
                            EditorField.REGEX_TEXT ->
                                onChange(current.copy(regexText = target.text.toString()))
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 窗口调高；底部按钮行固定，不跟内容一起滚动。
                        .heightIn(max = 880.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                    MiuixLabeledTextField(
                        state = triggerState,
                        label = stringResource(R.string.inject_text_trigger_words),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3,
                    )
                    MiuixLabeledTextField(
                        state = nameState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { state ->
                                if (state.isFocused) focusedField = EditorField.NAME
                            },
                        label = stringResource(R.string.inject_text_name),
                    )
                    if (current.type.isAttachment) {
                        Text(
                            text = stringResource(R.string.inject_text_attachment_name_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            InjectTextEntryType.TEXT,
                            InjectTextEntryType.SHELL,
                            InjectTextEntryType.AI,
                            InjectTextEntryType.IMAGE,
                            InjectTextEntryType.VIDEO,
                            InjectTextEntryType.FILE,
                        ).forEach { type ->
                            InjectTextGroupChip(
                                name = stringResource(type.labelRes()),
                                selected = current.type == type,
                                contentColor = MiuixTheme.colorScheme.onSurface,
                                mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                onClick = { onChange(current.copy(type = type)) },
                                onLongClick = null,
                            )
                        }
                    }
                    // 所属分组：与设置页一致的分组芯片行（只用来选，不在这里增删）。
                    val allGroups = remember(current.groupId) {
                        InjectTextStore.loadGroups(context)
                    }
                    val editorTags = remember(current.groupId) {
                        InjectTextStore.tagsOfGroup(context, current.groupId)
                    }
                    val l1Tags = injectTextTopLevelTags(editorTags, current.groupId)
                    val currentTag = editorTags.firstOrNull { it.id == current.tagId }
                    val selectedL1 = l1Tags.firstOrNull { it.id == current.tagId }
                        ?: currentTag?.parentId?.let { pid ->
                            l1Tags.firstOrNull { it.id == pid }
                        }
                    val l2Tags = injectTextChildTags(editorTags, selectedL1?.id)
                    val selectedL2 = l2Tags.firstOrNull { it.id == current.tagId }
                    Text(
                        text = stringResource(R.string.inject_text_section_groups),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    InjectTextGroupChipsRow(
                        groups = allGroups,
                        selectedGroupId = current.groupId,
                        contentColor = MiuixTheme.colorScheme.onSurface,
                        mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        interactive = true,
                        onSelectGroup = { gid ->
                            onChange(current.copy(groupId = gid, tagId = null))
                        },
                    )
                    Text(
                        text = stringResource(R.string.inject_text_tag_section_l1),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    InjectTextTagRow(
                        tags = l1Tags,
                        selectedTag = selectedL1,
                        allLabel = stringResource(R.string.inject_text_tag_all),
                        editLabel = stringResource(R.string.inject_text_tag_edit_action),
                        contentColor = MiuixTheme.colorScheme.onSurface,
                        mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        interactive = true,
                        canAdd = false,
                        onSelect = { id -> onChange(current.copy(tagId = id)) },
                        onAdd = {},
                        onEdit = {},
                        onReorder = {},
                        onReorderDone = {},
                        showAdd = false,
                        showEdit = false,
                    )
                    Text(
                        text = stringResource(R.string.inject_text_tag_section_l2),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    InjectTextTagRow(
                        tags = l2Tags,
                        selectedTag = selectedL2,
                        allLabel = stringResource(R.string.inject_text_tag_all),
                        editLabel = stringResource(R.string.inject_text_tag_edit_action),
                        contentColor = MiuixTheme.colorScheme.onSurface,
                        mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        interactive = true,
                        canAdd = false,
                        onSelect = { id ->
                            onChange(current.copy(tagId = id ?: selectedL1?.id))
                        },
                        onAdd = {},
                        onEdit = {},
                        onReorder = {},
                        onReorderDone = {},
                        showAdd = false,
                        showEdit = false,
                    )
                    if (current.type == InjectTextEntryType.AI) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.inject_text_ai_stream),
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.inject_text_ai_stream_hint),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(
                                checked = current.streamInjection,
                                onCheckedChange = { onChange(current.copy(streamInjection = it)) },
                            )
                        }
                    }
                    if (current.type == InjectTextEntryType.AI) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f))
                                .clickable(onClick = onOpenAiService)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SymbolsIcon(
                                "Key",
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ai_service_section_title),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.inject_text_ai_config_sub),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            SymbolsIcon(
                                "ArrowForward",
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(18.dp),
                                mirrored = true,
                            )
                        }
                    }
                    if (current.type.isAttachment) {
                        Text(
                            text = stringResource(R.string.inject_text_attachment_path_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        InjectTextAttachmentPathsEditor(
                            paths = InjectTextAttachments.attachmentEditorPaths(current.content),
                            onPathsChange = { paths ->
                                val next = paths.joinToString("\n")
                                onChange(current.copy(content = next))
                                if (contentState.text.toString() != next) {
                                    val oldLength = contentState.text.length
                                    contentState.edit { replace(0, oldLength, next) }
                                }
                            },
                            contentColor = MiuixTheme.colorScheme.onSurface,
                            mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            pathPlaceholder = stringResource(R.string.inject_text_content_attachment),
                            pickFileLabel = stringResource(R.string.inject_text_pick_file),
                            addPathLabel = stringResource(R.string.inject_text_add_path),
                            removePathLabel = stringResource(R.string.inject_text_remove_path),
                            onPickFile = { _, onPicked ->
                                InjectTextFilePickerTrampolineActivity.launch(context) { picked ->
                                    onPicked(picked)
                                }
                            },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.inject_text_regex_section),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        MiuixLabeledTextField(
                            state = regexTextState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    if (state.isFocused) focusedField = EditorField.REGEX_TEXT
                                },
                            label = stringResource(R.string.inject_text_regex_source),
                            singleLine = false,
                            minLines = 2,
                            maxLines = 6,
                        )
                        MiuixLabeledTextField(
                            state = regexPatternState,
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(R.string.inject_text_regex_pattern),
                            singleLine = true,
                        )
                        Text(
                            text = stringResource(R.string.inject_text_regex_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        MiuixLabeledTextField(
                            state = contentState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        focusedField = EditorField.CONTENT
                                        focusedSubItem = null
                                    }
                                },
                            label = stringResource(
                                when (current.type) {
                                    InjectTextEntryType.SHELL -> R.string.inject_text_content_shell
                                    InjectTextEntryType.AI -> R.string.inject_text_content_ai
                                    else -> R.string.inject_text_content_text
                                },
                            ),
                            singleLine = false,
                            minLines = 12,
                            maxLines = 24,
                        )
                        if (current.subItems.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                current.subItems.forEachIndexed { index, item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        // MiuixLabeledTextField 内部外层 Column 固定 fillMaxWidth，
                                        // 直接把 weight 传给它会被忽略、占满整行把右侧字段挤出可视区；
                                        // 这里用带 weight 的 Box 包一层来真正分配宽度。
                                        Box(modifier = Modifier.weight(0.4f)) {
                                            MiuixLabeledTextField(
                                                value = item.name,
                                                onValueChange = { value ->
                                                    val next = current.subItems.toMutableList()
                                                    next[index] = item.copy(name = value)
                                                    onChange(current.copy(subItems = next))
                                                },
                                                label = stringResource(R.string.inject_text_subitem_name),
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged {
                                                        if (it.isFocused) {
                                                            focusedSubItem = null
                                                        }
                                                    },
                                            )
                                        }
                                        Box(modifier = Modifier.weight(0.6f)) {
                                            MiuixLabeledTextField(
                                                value = item.content,
                                                onValueChange = { value ->
                                                    val next = current.subItems.toMutableList()
                                                    next[index] = item.copy(content = value)
                                                    onChange(current.copy(subItems = next))
                                                },
                                                label = stringResource(R.string.inject_text_subitem_content),
                                                singleLine = false,
                                                minLines = 1,
                                                maxLines = 4,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged {
                                                        if (it.isFocused) {
                                                            focusedSubItem = index
                                                        }
                                                    },
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    val next = current.subItems.toMutableList()
                                                    next.removeAt(index)
                                                    if (focusedSubItem == index) focusedSubItem = null
                                                    onChange(current.copy(subItems = next))
                                                }
                                                .padding(6.dp),
                                        ) {
                                            Text(
                                                text = "×",
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                style = MiuixTheme.textStyles.body1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onChange(
                                    current.copy(subItems = current.subItems + InjectTextSubItem()),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(
                                text = stringResource(R.string.inject_text_subitem_add),
                                style = MiuixTheme.textStyles.button,
                            )
                        }
                    }
                    // 占位符：按日期时间 / 输入内容 / 光标位置分区，组内多行紧凑铺开。
                    if (!current.type.isAttachment) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InjectTextPlaceholders.GROUPS.forEach { group ->
                                if (group == InjectTextPlaceholders.PlaceholderGroup.CURSOR_POSITION &&
                                    current.type != InjectTextEntryType.TEXT
                                ) {
                                    return@forEach
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = placeholderGroupTitle(group),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    PlaceholderChipsFlow(group) { key ->
                                        insertToken(InjectTextPlaceholders.token(key))
                                    }
                                }
                            }
                        }
                    }
                    if (current.type == InjectTextEntryType.SHELL) {
                        Text(
                            text = stringResource(
                                R.string.inject_text_timeout_value,
                                current.timeoutSeconds,
                            ),
                            style = MiuixTheme.textStyles.body2,
                        )
                        Slider(
                            value = current.timeoutSeconds.toFloat(),
                            onValueChange = {
                                onChange(current.copy(timeoutSeconds = it.toInt()))
                            },
                            valueRange = InjectTextLimits.MIN_TIMEOUT_SECONDS.toFloat()..
                                InjectTextLimits.MAX_TIMEOUT_SECONDS.toFloat(),
                            steps = InjectTextLimits.MAX_TIMEOUT_SECONDS -
                                InjectTextLimits.MIN_TIMEOUT_SECONDS - 1,
                        )
                    }
                    }
                    MiuixDialogActionsRow(
                        actions = buildList {
                            if (current.entry != null) {
                                add(MiuixDialogAction(stringResource(R.string.inject_text_delete), onDelete, destructive = true))
                                add(MiuixDialogAction(stringResource(R.string.inject_text_copy), onCopy))
                            }
                            add(MiuixDialogAction(stringResource(R.string.inject_text_cancel), onDismiss))
                            add(MiuixDialogAction(stringResource(R.string.inject_text_save), onSave, primary = true))
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun SyncTextFieldState(
    state: TextFieldState,
    onTextChange: (String) -> Unit,
) {
    val latestOnTextChange by rememberUpdatedState(onTextChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { latestOnTextChange(it) }
    }
}

/**
 * 面板外观预览：尺寸 / 色调 / 透明度 / 网格列数一起看。
 *
 * 毛玻璃没法在 Compose 里预览（真效果来自系统跨窗口模糊），所以这里只画背景，
 * 提示文字里说明这一点，免得用户以为"调了没反应"。
 */
/**
 * 面板预览：**直接复用真面板的 composable**（`InjectTextPanelContent`），
 * 只是画在页面里、关掉交互。
 *
 * 以前这里是手画的一套"示意格子"，和真面板永远对不上——参数一改，预览是预览、面板是面板。
 * 现在两者同一份 UI，尺寸 / 色调 / 透明度 / 网格列数一定一致。
 */
@Composable
private fun PanelPreview() {
    val context = LocalContext.current
    Button(
        onClick = { InjectTextOverlayWindow.show(context) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColorsPrimary(),
    ) {
        Text(
            text = stringResource(R.string.inject_text_run_now),
            style = MiuixTheme.textStyles.button,
        )
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReorderableInjectEntriesGrid(
    entries: List<InjectTextEntry>,
    columns: Int,
    panel: InjectTextPanelSettings,
    onOpenEntry: (InjectTextEntry) -> Unit,
    onAddClick: () -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentEntries by rememberUpdatedState(entries)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val entriesById = remember(entries) { entries.associateBy { it.id } }
    var orderedIds by remember { mutableStateOf(entries.map { it.id }) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragPointer by remember { mutableStateOf(Offset.Zero) }
    var dragStartOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var dragStartRects by remember { mutableStateOf<List<Rect?>>(emptyList()) }
    val slotRects = remember { mutableStateMapOf<String, Rect>() }
    val orderedState = rememberUpdatedState(orderedIds)
    LaunchedEffect(entries) {
        if (draggingId == null && orderedIds != entries.map { it.id }) {
            orderedIds = entries.map { it.id }
        }
    }
    val orderedEntries = orderedIds.mapNotNull { entriesById[it] }

    /**
     * 用拖动开始时的固定格子位置判断落点，不能读取会随重排实时变化的 slotRects：
     * 否则拖动项跨过相邻项后，同一指针坐标会立刻命中“刚让位”的格子，在两个位置间来回跳。
     */
    fun targetIndexAt(pointer: Offset): Int {
        val rects = dragStartRects
        if (rects.isEmpty()) return -1
        rects.indexOfFirst { it?.contains(pointer) == true }
            .takeIf { it >= 0 }
            ?.let { return it }
        var best = -1
        var bestDistance = Float.MAX_VALUE
        rects.forEachIndexed { index, rect ->
            if (rect == null) return@forEachIndexed
            val distance = (rect.center - pointer).getDistanceSquared()
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        // 指针在网格外时，夹到最近的边界格。
        return if (best < 0) 0 else best.coerceIn(0, rects.lastIndex)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val tileWidth = ((maxWidth - gap * (columns - 1).coerceAtLeast(0)) / columns)
            .coerceAtLeast(1.dp)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = columns.coerceAtLeast(1),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            key("entries-grid-${entries.firstOrNull()?.id.orEmpty()}-${entries.size}") {
                orderedEntries.forEach { entry ->
                    key(entry.id) {
                        val isDragging = draggingId == entry.id
                        val suppressTap = remember(entry.id) {
                            mutableStateOf(false)
                        }
                        Box(
                            modifier = Modifier
                                .width(tileWidth)
                                .onGloballyPositioned { coordinates ->
                                    slotRects[entry.id] = coordinates.boundsInWindow()
                                }
                                .pointerInput(entry.id) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val down = awaitPointerEvent(PointerEventPass.Final)
                                                .changes
                                                .firstOrNull { it.changedToDownIgnoreConsumed() }
                                                ?: continue
                                            suppressTap.value = false
                                            var moved = false
                                            var up = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Final)
                                                val change = event.changes
                                                    .firstOrNull { it.id == down.id }
                                                    ?: break
                                                if (change.positionChanged()) moved = true
                                                if (!change.pressed) {
                                                    up = true
                                                    break
                                                }
                                            }
                                            if (up && !moved && !suppressTap.value) {
                                                onOpenEntry(entry)
                                            }
                                        }
                                    }
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        if (draggingId == entry.id) {
                                            val rect = slotRects[entry.id]
                                            if (rect != null) {
                                                translationX = dragPointer.x - rect.center.x
                                                translationY = dragPointer.y - rect.center.y
                                            }
                                            scaleX = 1.03f
                                            scaleY = 1.03f
                                            alpha = 0.96f
                                        }
                                    }
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .pointerInput(entry.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { local ->
                                                val rect = slotRects[entry.id]
                                                if (rect != null) {
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.LongPress,
                                                    )
                                                    val order = orderedState.value
                                                    dragStartOrder = order
                                                    dragStartRects = order.map { slotRects[it] }
                                                    draggingId = entry.id
                                                    suppressTap.value = true
                                                    dragPointer = rect.topLeft + local
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (draggingId == entry.id) {
                                                    change.consume()
                                                    dragPointer += dragAmount
                                                    val order = orderedState.value
                                                    val from = order.indexOf(entry.id)
                                                    val target = targetIndexAt(dragPointer)
                                                        .coerceIn(0, order.lastIndex.coerceAtLeast(0))
                                                    if (from >= 0 && target != from) {
                                                        val next = order.toMutableList()
                                                        next.add(target, next.removeAt(from))
                                                        orderedIds = next
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                if (draggingId == entry.id) {
                                                    draggingId = null
                                                    dragStartRects = emptyList()
                                                    if (orderedState.value != dragStartOrder) {
                                                        currentOnReorder(orderedState.value)
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                if (draggingId == entry.id) {
                                                    orderedIds = dragStartOrder
                                                    dragStartRects = emptyList()
                                                    draggingId = null
                                                }
                                            },
                                        )
                                    },
                            ) {
                                InjectTextEntryTile(
                                    entry = entry,
                                    contentColor = MiuixTheme.colorScheme.onSurface,
                                    mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    heightDp = panel.entryHeightDp,
                                    uniformHeight = panel.entryHeightUniform,
                                    nameSizeSp = panel.entryNameSizeSp,
                                    previewSizeDp = panel.panelPreviewSizeDp,
                                    onClick = {},
                                    onLongClick = {},
                                    longClickEnabled = false,
                                    gestureEnabled = false,
                                )
                            }
                        }
                    }
                }
            }
            Box(modifier = Modifier.width(tileWidth)) {
                InjectTextAddTile(
                    contentColor = MiuixTheme.colorScheme.onSurface,
                    heightDp = panel.entryHeightDp,
                    onClick = onAddClick,
                )
            }
        }
    }
}
