package com.slideindex.app.ui.quicklauncher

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.ringlauncher.RingSlotNoneMode
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.gesturepicker.ACTION_GRID_COLUMNS
import com.slideindex.app.ui.Md3PickerAppEntryLeading
import com.slideindex.app.ui.picker.appPickerGridItems
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.overlay.TaskSwitcherMenuItem
import com.slideindex.app.ui.AppPackageEntry
import com.slideindex.app.ui.gestureActionIcon
import com.slideindex.app.ui.gesturepicker.gestureActionDescription
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.picker.FilteredShortcutCatalog
import com.slideindex.app.ui.picker.GestureActionCatalog
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.RingerMode
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionCenterTab
import com.slideindex.app.ui.ActionModeMenu
import com.slideindex.app.ui.actionModeOptions
import com.slideindex.app.ui.toRingerMode
import com.slideindex.app.ui.picker.GestureActionCatalogScope
import com.slideindex.app.ui.picker.withNonePinnedAtTop
import com.slideindex.app.ui.picker.activityShortcutPickerToggleSection
import com.slideindex.app.ui.picker.shortcutFolderCardsSection
import com.slideindex.app.ui.picker.systemShortcutCatalogItems
import com.slideindex.app.ui.requestPermissionForAdjustAction
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.AppShortcutLoader.toQuickLauncherItem
import com.slideindex.app.util.PinyinHelper
import com.slideindex.app.util.ShortcutScanProgress
import com.slideindex.app.widget.component.BuiltinComponentCatalog

/**
 * 「添加页 · 动作」的分组：列表（[quickLauncherAddPickerActionItems]）与「定位到已绑定项」的
 * 下标计算（`ringActionScrollItemIndex`）共用这一份。
 *
 * 以前两处各写一遍分组，加分类 tab 时就容易只改一处 —— 列表按新分类画、下标还按旧分类算，
 * 表现是"打开后定位到别的分类、或者根本找不到目标"。改分组只改这里。
 *
 * @param libraryTab 非空时沿用动作库的分类与 `subGroups` 小标题（选择器第二行 tab）；
 *   null = 旧的「导航与系统 / 媒体 / …」全量分类。
 * @return (标题资源 id, 该组动作)；标题为 0 表示该组不画标题行（只有「其他」tab 会这样）。
 */
internal fun quickLauncherAddPickerActionGroups(
    filtered: List<GestureAction>,
    libraryTab: ActionCenterTab?,
): List<Pair<Int, List<GestureAction>>> {
    if (filtered.isEmpty()) return emptyList()
    if (libraryTab == null) {
        return GestureActionCatalog.groupIntoSections(filtered).map {
            it.category.titleRes to it.actions
        }
    }
    // 同一类型可以有多条：`FLOAT_COMPONENT` 已按内置组件目录展开成「每个组件一条」。
    // 不能再 associateBy(type) 折叠，否则只剩最后一条，别的组件点不到。
    val actionsByType = filtered.groupBy { it.type }
    val tabActions = filtered.filter { ActionCenterCatalog.tabFor(it.type) == libraryTab }
    if (libraryTab == ActionCenterTab.OTHER) {
        // 「其他」tab：未被任何分组覆盖的动作，一张无标题卡。
        return if (tabActions.isEmpty()) emptyList() else listOf(0 to tabActions)
    }
    return ActionCenterCatalog.subGroups(
        libraryTab,
        ActionCenterCatalog.entriesOfTypes(tabActions.map { it.type }),
        includeFallback = false,
    ).map { (titleRes, entries) ->
        titleRes to entries.flatMap { actionsByType[it.type].orEmpty() }
    }
}

fun LazyListScope.quickLauncherAddPickerActionItems(
    filtered: List<GestureAction>,
    configuredActionKeys: Set<String>,
    onToggleItem: (QuickLauncherItem, Boolean) -> Unit,
    onOpenExecuteShellCommand: () -> Unit,
    onOpenOpenLink: () -> Unit = {},
    /** 打开「快捷轮盘」参数页；null 时保留旧行为（直接加默认动作）。 */
    onOpenQuickWheel: (() -> Unit)? = null,
    /** 打开「快速启动器」参数页；null 时保留旧行为（直接加默认动作）。 */
    onOpenQuickLauncher: (() -> Unit)? = null,
    /** 宿主提供共享「打开链接」弹窗时优先走它（null = 旧行为）。 */
    onRequestOpenLink: (((GestureAction) -> Unit) -> Unit)? = null,
    onOpenSimulateKeyEvent: () -> Unit = {},
    onRequestMoveCursor: (((GestureAction) -> Unit) -> Unit)? = null,
    /**
     * 「手势宏」必须带 macroId 才有意义：这里把"挑一条宏"的动作交回给调用方（由它挂选择框），
     * 拿到结果后再落库。缺省空实现时保持旧行为（不推荐，等于存了个空动作）。
     */
    onRequestRunMacro: ((GestureAction) -> Unit) -> Unit = {},
    /** 「组合动作」：挑一条已保存的组合，再落 CompositeRef。 */
    onRequestComposite: ((GestureAction) -> Unit) -> Unit = {},
    /** 「注入文本」：挑整块面板或某一条，再落 InjectText(entryId)（null = 旧行为，落整块面板默认模板）。 */
    onRequestInjectText: (((GestureAction) -> Unit) -> Unit)? = null,
    /** 「小米私有迷你小窗」：挑挂起位置，再落 XiaomiMiniWindow(position)（null = 旧行为，默认右上）。 */
    onRequestXiaomiMiniWindow: (((GestureAction) -> Unit) -> Unit)? = null,
    /** 「小组件面板」：挑打开哪一页（null = 旧行为，直接加默认页）。 */
    onRequestWidgetPanel: (((GestureAction) -> Unit) -> Unit)? = null,
    singleSelect: Boolean = false,
    noneSelected: Boolean = false,
    onSelectNone: () -> Unit = {},
    /**
     * 圆环槽位专用：非 null 时「无」不再是一键清空，而是弹出「透明 / 自动填充」菜单。
     * 其它槽位页不传，保持原来的单击行为。
     */
    noneMode: RingSlotNoneMode? = null,
    onSelectNoneMode: ((RingSlotNoneMode) -> Unit)? = null,
    searchQuery: String = "",
    /** 定位到已选动作时的闪烁脉冲（0..1）。 */
    highlightPulse: Float = 0f,
    /**
     * 系统当前铃声模式（`AudioManager.RINGER_MODE_*`）；只影响「声音模式 · 切换」的图标。
     * `null` = 调用方没接实时状态，退回静态铃铛。
     */
    liveRingerMode: Int? = null,
    /** 网格列数：自适应计算，默认 4 列（竖屏）；横屏/平板自动扩展。 */
    columns: Int = ACTION_GRID_COLUMNS,
    /** 非空时只渲染库的该 tab（沿用库的 tab 分类与 subGroups 小标题）；null = 旧行为。 */
    libraryTab: com.slideindex.app.ui.ActionCenterTab? = null,
) {
    if (filtered.isEmpty()) {
        item(key = "actions_empty") {
            Text(
                text = stringResource(R.string.search_no_actions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            )
        }
        return
    }

    val groups = quickLauncherAddPickerActionGroups(filtered, libraryTab)
    if (groups.isEmpty()) {
        item(key = "ql-actions-empty-tab") {
            Text(
                text = stringResource(R.string.search_no_actions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            )
        }
        return
    }
    // 带「操作方式」的动作按「动作族」记已添加：一个面板里同一个开关只留一个模式。
    // 只从 configuredActionKeys 反解，避免再加一个平行参数。
    val boundByType: Map<GestureActionType, GestureAction> = configuredActionKeys.mapNotNull { raw ->
        QuickLauncherItemCodec.parseActionPayload(raw)?.let { parsed -> parsed.type to parsed }
    }.toMap()
    groups.forEachIndexed { groupIndex, (titleRes, actions) ->
        if (titleRes != 0) {
            item(key = "ql-action-cat-$groupIndex-$titleRes") {
                com.slideindex.app.ui.Md3PickerSectionHeader(stringResource(titleRes))
            }
        }
        // 整个分类封装为一张标准的 MIUIX 大卡片（CardSegment，12dp 外边距），内部整齐排布动作网格
        item(key = "ql-action-card-$groupIndex-$titleRes") {
            CardSegment(
                isFirst = true,
                isLast = true,
                outerHorizontalPadding = 12.dp,
                outerBottomPadding = com.slideindex.app.ui.miuix.MiuixCardSpacing.BetweenCards,
                insidePadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            ) {
                val rows = actions.chunked(columns)
                rows.forEachIndexed { rowIndex, rowActions ->
                    if (rowIndex > 0) {
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                rowActions.forEach { action ->
                    val context = LocalContext.current
                    val requestCursor = com.slideindex.app.textediting.rememberCursorMovementPicker()
                    val isNone = action.type == GestureActionType.NONE
                    val bound = boundByType[action.type]
                    val modeOptions = actionModeOptions(action, bound)
                    // 「声音模式 · 切换」：图标跟手机实际铃声状态走；显式档位仍画动作目标。
                    val liveIconAction = if (
                        action is GestureAction.ToggleMute &&
                        action.ringerMode == RingerMode.TOGGLE &&
                        liveRingerMode != null
                    ) {
                        GestureAction.ToggleMute(liveRingerMode.toRingerMode())
                    } else {
                        bound ?: action
                    }
                    val added = if (isNone) {
                        noneSelected
                    } else if (action.type == GestureActionType.COMPOSITE) {
                        // 组合动作的落库形态是 CompositeRef(id)，和占位动作的 key 对不上；
                        // 这里按产品要求不显示勾选（否则每次都会亮）。
                        false
                    } else if (
                        action.type == GestureActionType.WIDGET_POPUP_OVERLAY &&
                        onRequestWidgetPanel != null
                    ) {
                        // 接了选页之后落库正文是页 id，和占位动作的 key 对不上：
                        // - 单选槽位页按类型显示「已绑定」（点一下仍是重选，onToggleItem 传 false）；
                        // - 多选添加页不显示勾选，避免「再加一个跳不同页的项」被误判成取消。
                        if (singleSelect) bound != null else false
                    } else if (action is GestureAction.MoveCursor) {
                        singleSelect && bound != null
                    } else if (modeOptions != null) {
                        bound != null
                    } else {
                        QuickLauncherItemCodec.actionKey(action) in configuredActionKeys
                    }
                    val cellLabel = when {
                        action is GestureAction.MoveCursor -> if (singleSelect && bound is GestureAction.MoveCursor) gestureActionLabelText(context, bound) else stringResource(R.string.action_move_cursor)
                        isNone -> stringResource(R.string.gesture_action_none)
                        action.type == GestureActionType.RUN_MACRO ->
                            stringResource(R.string.macro_action_run_macro)
                        modeOptions != null && bound != null ->
                            gestureActionLabelText(context, bound)
                        else -> {
                            // 不能在这里用可组合版 gestureActionLabel()：这块添加区被浮层面板复用
                            //（圆环槽位编辑），浮层合成里没有 LocalAppDependencies，调用会直接抛异常。
                            gestureActionLabelText(context, action)
                        }
                    }
                    val selectNoneMode = onSelectNoneMode
                    if (modeOptions != null) {
                        if (!singleSelect && added && bound != null) {
                            // 多选页：已选中的开关再点 = 取消（与其它格子一致）。
                            PickerGridCell(
                                label = cellLabel,
                                selected = true,
                                singleSelect = false,
                                onClick = {
                                    onToggleItem(
                                        QuickLauncherItem.action(
                                            bound,
                                            gestureActionLabelText(context, bound),
                                        ),
                                        true,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                com.slideindex.app.ui.ActionIconSlot(action = liveIconAction, sizeDp = 27)
                            }
                        } else {
                            // 未选中（或单选页）：点格子先弹「操作方式」菜单。
                            ActionModeMenu(
                                options = modeOptions,
                                onPick = { picked ->
                                    requestPermissionForAdjustAction(context, picked)
                                    onToggleItem(
                                        QuickLauncherItem.action(
                                            picked,
                                            gestureActionLabelText(context, picked),
                                        ),
                                        false,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                val modeSelected = singleSelect && added
                                val modeCellPulse = if (modeSelected) highlightPulse else 0f
                                PickerGridCell(
                                    label = cellLabel,
                                    selected = modeSelected,
                                    singleSelect = singleSelect,
                                    highlightPulse = modeCellPulse,
                                    onClick = null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    com.slideindex.app.ui.ActionIconSlot(action = liveIconAction, sizeDp = 27)
                                }
                            }
                        }
                    } else if (isNone && selectNoneMode != null) {
                        // 圆环槽位：「无」展开成「透明 / 自动填充」菜单，两种状态都可见、可回退。
                        val pickNoneMode = selectNoneMode
                        val noneCellPulse = if (singleSelect && noneSelected) highlightPulse else 0f
                        RingSlotNoneMenuCell(
                            label = cellLabel,
                            selected = noneSelected,
                            currentMode = noneMode,
                            onPick = pickNoneMode,
                            highlightPulse = noneCellPulse,
                            modifier = Modifier.weight(1f),
                        ) {
                            com.slideindex.app.ui.ActionIconSlot(action = action, sizeDp = 27)
                        }
                    } else {
                        val actionSelected = if (isNone) noneSelected else added
                        val actionCellPulse = if (singleSelect && actionSelected) highlightPulse else 0f
                        PickerGridCell(
                            label = cellLabel,
                            selected = actionSelected,
                            singleSelect = singleSelect,
                            highlightPulse = actionCellPulse,
                            onClick = {
                                if (isNone) {
                                    onSelectNone()
                                } else {
                                    val addDefaultAction: () -> Unit = {
                                        if (!added) requestPermissionForAdjustAction(context, action)
                                        onToggleItem(
                                            QuickLauncherItem.action(
                                                action,
                                                gestureActionLabelText(context, action),
                                            ),
                                            if (singleSelect) false else added,
                                        )
                                    }
                                    when (action.type) {
                                        GestureActionType.OPEN_LINK -> {
                                            val request = onRequestOpenLink
                                            if (request != null) {
                                                request { picked ->
                                                    onToggleItem(
                                                        QuickLauncherItem.action(
                                                            picked,
                                                            gestureActionLabelText(context, picked),
                                                        ),
                                                        false,
                                                    )
                                                }
                                            } else {
                                                onOpenOpenLink()
                                            }
                                        }
                                        GestureActionType.EXECUTE_SHELL_COMMAND -> {
                                            requestPermissionForAdjustAction(context, action)
                                            onOpenExecuteShellCommand()
                                        }
                                        GestureActionType.MOVE_CURSOR -> {
                                            requestPermissionForAdjustAction(context, action)
                                            val request = onRequestMoveCursor ?: requestCursor
                                            request { picked ->
                                                onToggleItem(QuickLauncherItem.action(picked, gestureActionLabelText(context, picked)), false)
                                            }
                                        }
                                        GestureActionType.SIMULATE_KEY_EVENT -> {
                                            requestPermissionForAdjustAction(context, action)
                                            onOpenSimulateKeyEvent()
                                        }
                                        GestureActionType.QUICK_WHEEL -> {
                                            val open = onOpenQuickWheel
                                            if (open != null) {
                                                open()
                                            } else {
                                                addDefaultAction()
                                            }
                                        }
                                        GestureActionType.QUICK_LAUNCHER -> {
                                            val open = onOpenQuickLauncher
                                            if (open != null) {
                                                open()
                                            } else {
                                                addDefaultAction()
                                            }
                                        }
                                        GestureActionType.COMPOSITE -> onRequestComposite { picked ->
                                            if (!added) requestPermissionForAdjustAction(context, picked)
                                            onToggleItem(
                                                QuickLauncherItem.action(
                                                    picked,
                                                    gestureActionLabelText(context, picked),
                                                ),
                                                false,
                                            )
                                        }
                                        GestureActionType.WIDGET_POPUP_OVERLAY -> {
                                            val request = onRequestWidgetPanel
                                            if (request != null) {
                                                request { picked ->
                                                    if (!added) requestPermissionForAdjustAction(context, picked)
                                                    onToggleItem(
                                                        QuickLauncherItem.action(
                                                            picked,
                                                            gestureActionLabelText(context, picked),
                                                        ),
                                                        if (singleSelect) false else added,
                                                    )
                                                }
                                            } else {
                                                addDefaultAction()
                                            }
                                        }
                                        GestureActionType.RUN_MACRO -> onRequestRunMacro { picked ->
                                            if (!added) requestPermissionForAdjustAction(context, picked)
                                            onToggleItem(
                                                QuickLauncherItem.action(
                                                    picked,
                                                    gestureActionLabelText(context, picked),
                                                ),
                                                false,
                                            )
                                        }
                                        GestureActionType.INJECT_TEXT -> {
                                            val request = onRequestInjectText
                                            if (request != null) {
                                                request { picked ->
                                                    if (!added) requestPermissionForAdjustAction(context, picked)
                                                    onToggleItem(
                                                        QuickLauncherItem.action(
                                                            picked,
                                                            gestureActionLabelText(context, picked),
                                                        ),
                                                        false,
                                                    )
                                                }
                                            } else {
                                                addDefaultAction()
                                            }
                                        }
                                        GestureActionType.XIAOMI_MINI_WINDOW -> {
                                            val request = onRequestXiaomiMiniWindow
                                            if (request != null) {
                                                request { picked ->
                                                    if (!added) requestPermissionForAdjustAction(context, picked)
                                                    onToggleItem(
                                                        QuickLauncherItem.action(
                                                            picked,
                                                            gestureActionLabelText(context, picked),
                                                        ),
                                                        false,
                                                    )
                                                }
                                            } else {
                                                addDefaultAction()
                                            }
                                        }
                                        else -> addDefaultAction()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            com.slideindex.app.ui.ActionIconSlot(action = action, sizeDp = 27)
                        }
                    }
                }
                        // 最后一行不足 columns 个时补空位，保证格子等宽。
                        repeat(columns - rowActions.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.quickLauncherAddPickerAppItems(
    filtered: List<AppInfo>,
    configuredAppPackages: Set<String>,
    onToggle: (AppInfo, Boolean) -> Unit,
    singleSelect: Boolean = false,
    columns: Int = com.slideindex.app.ui.picker.APP_PICKER_GRID_COLUMNS,
) {
    appPickerGridItems(
        apps = filtered,
        selectedKeys = configuredAppPackages,
        singleSelect = singleSelect,
        columns = columns,
        onAppClick = { app ->
            val added = com.slideindex.app.launcher.AppTarget.encode(app.packageName, app.cloneUserId) in
                configuredAppPackages
            onToggle(app, if (singleSelect) false else added)
        },
    )
}
fun LazyListScope.quickLauncherAddPickerShortcutItems(
    searchQuery: String,
    activityShortcuts: List<ActivityShortcut>,
    configuredShortcutKeys: Set<String>,
    filtered: FilteredShortcutCatalog,
    appsByPackage: Map<String, AppInfo>,
    loading: Boolean,
    scanProgress: ShortcutScanProgress?,
    onCreateHostClick: (AppShortcutLoader.CreateShortcutHost) -> Unit,
    onToggle: (AppInfo, TaskSwitcherMenuItem, Boolean) -> Unit,
    onToggleActivityShortcut: (QuickLauncherItem, Boolean) -> Unit,
    onBrowseActivityShortcut: () -> Unit,
    onOpenMyShortcuts: () -> Unit = {},
    onOpenPresetShortcuts: () -> Unit = {},
    singleSelect: Boolean = false,
) {
    if (searchQuery.isBlank()) {
        shortcutFolderCardsSection(
            activityShortcutsCount = activityShortcuts.size,
            onOpenMyShortcuts = onOpenMyShortcuts,
            onOpenPresetShortcuts = onOpenPresetShortcuts,
        )
    } else if (activityShortcuts.isNotEmpty()) {
        activityShortcutPickerToggleSection(
            activityShortcuts = activityShortcuts,
            configuredShortcutKeys = configuredShortcutKeys,
            onToggle = onToggleActivityShortcut,
            onBrowse = onBrowseActivityShortcut,
            searchQuery = searchQuery,
            singleSelect = singleSelect,
        )
    }
    systemShortcutCatalogItems(
        filtered = filtered,
        appsByPackage = appsByPackage,
        loading = loading,
        scanProgress = scanProgress,
        searchQuery = searchQuery,
        onCreateHostClick = onCreateHostClick,
        shortcutRowContent = { group, shortcut, segmentIndex, segmentCount ->
            val item = shortcut.toQuickLauncherItem(group.app.packageName)
            val added = QuickLauncherItemCodec.shortcutItemKey(item) in configuredShortcutKeys
            ShortcutCatalogRow(
                shortcut = shortcut,
                segmentIndex = segmentIndex,
                segmentCount = segmentCount,
                added = added,
                singleSelect = singleSelect,
                onToggle = { onToggle(group.app, shortcut, if (singleSelect) false else added) },
            )
        },
    )
}

@Composable
fun rememberQuickLauncherFilteredActions(
    searchQuery: String,
    /** 槽位单选页传 true：目录本身不含「无」，在过滤前补进去（多选添加页不需要）。 */
    pinNoneAtTop: Boolean = false,
): List<GestureAction> {
    val context = LocalContext.current
    val actionOptions = remember {
        GestureActionCatalog.build(
            scope = GestureActionCatalogScope.QuickLauncher,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.QuickLauncher),
        )
    }
    val customWidgets = remember(context) {
        val raw = com.slideindex.app.overlay.panels.PanelRuntimeHooks
            .settingsSnapshot?.invoke(context)?.customWidgetsJson
        com.slideindex.app.settings.CustomWidgetCodec.decode(raw)
    }
    val options = remember(actionOptions, pinNoneAtTop, customWidgets) {
        val base = if (pinNoneAtTop) actionOptions.withNonePinnedAtTop() else actionOptions
        // 必须在过滤前展开：这样搜索「通知」也能命中「微件组件 · 通知聚合」，
        // 而不是只认占位动作自己的名字。
        base.expandBuiltinComponentActions(customWidgets)
    }
    return remember(options, searchQuery, context) {
        GestureActionCatalog.filter(context, options, searchQuery)
    }
}

/**
 * 把目录里的占位动作「微件组件」（[GestureAction.FloatComponent]，默认 `hot_news`）
 * 展开成 [BuiltinComponentCatalog.ALL] 的每一项。
 *
 * 目录只登记一个占位动作，直接点它只会插入默认组件，选不到「通知聚合」等其它组件。
 * 展开后每格落库的是带 `componentType` 的具体动作；`actionKey` 含正文，所以勾选状态
 * 也按组件分别计算，不会「加了一个、另一个显示已选」。
 */
private fun List<GestureAction>.expandBuiltinComponentActions(
    customWidgets: List<com.slideindex.app.settings.CustomWidgetConfig> = emptyList(),
): List<GestureAction> {
    if (none { it.type == GestureActionType.FLOAT_COMPONENT }) return this
    return flatMap { action ->
        if (action.type == GestureActionType.FLOAT_COMPONENT) {
            customWidgets.map {
                GestureAction.FloatComponent(BuiltinComponentCatalog.customComponentType(it.id))
            } + BuiltinComponentCatalog.ALL.map { GestureAction.FloatComponent(it.type) }
        } else {
            listOf(action)
        }
    }
}

@Composable
fun rememberQuickLauncherFilteredApps(
    apps: List<AppInfo>,
    searchQuery: String,
    enabled: Boolean = true,
): List<AppInfo> {
    val query = searchQuery.trim().lowercase()
    return remember(apps, query, enabled) {
        if (!enabled || apps.isEmpty()) return@remember emptyList()
        val filtered = apps.filter { app ->
            query.isEmpty() ||
                app.label.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query) ||
                app.pinyinKey.contains(query)
        }
        filtered.sortedBy { it.pinyinKey }
    }
}

/** 添加页网格列数（应用 / 动作 / 快捷方式共用）。 */
private const val PICKER_GRID_COLUMNS = 4

/**
 * 添加页网格中的单元项：排布于分类大卡片内部，平时透明与大卡片融为一体，
 * 选中时（单选）浮现主题色微透底色与微描边，多选右上角带勾选徽章，点击时有圆角水波纹。
 */
@Composable
private fun PickerGridCell(
    label: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** 单选（槽位）用高亮，多选（加入面板）才用右上角勾选徽标。 */
    singleSelect: Boolean = false,
    /** 定位到已选动作时的闪烁脉冲（0..1）。 */
    highlightPulse: Float = 0f,
    icon: @Composable () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val isSingleSelected = selected && singleSelect
    val effectiveSelected = isSingleSelected || highlightPulse > 0.05f
    val baseBackground = if (isSingleSelected) {
        accent.copy(alpha = 0.16f)
    } else {
        androidx.compose.ui.graphics.Color.Transparent
    }
    val cellBackground = if (highlightPulse > 0.05f) {
        lerp(
            baseBackground,
            accent.copy(alpha = 0.32f),
            highlightPulse,
        )
    } else {
        baseBackground
    }

    val cornerRadius = 12.dp
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .clip(shape)
            .background(cellBackground)
            .then(
                if (effectiveSelected) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = accent.copy(alpha = if (isSingleSelected) 0.65f else highlightPulse * 0.7f),
                        shape = shape,
                    )
                } else {
                    Modifier
                }
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight = if (isSingleSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSingleSelected) {
                    accent
                } else {
                    MiuixTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            )
        }
        if (selected && !singleSelect) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(16.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.Check,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

/**
 * 「无」格子的菜单形态：点格子弹出「透明（固定留空）/ 自动填充（最近应用）」。
 * 传进来的 content 不能自带 clickable，点击由菜单锚点接管。
 */
@Composable
private fun RingSlotNoneMenuCell(
    label: String,
    selected: Boolean,
    currentMode: RingSlotNoneMode?,
    onPick: (RingSlotNoneMode) -> Unit,
    highlightPulse: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val items = listOf(
        DropdownItem(
            text = stringResource(R.string.ring_slot_none_transparent),
            selected = currentMode == RingSlotNoneMode.TRANSPARENT,
            onClick = { onPick(RingSlotNoneMode.TRANSPARENT) },
        ),
        DropdownItem(
            text = stringResource(R.string.ring_slot_none_auto_fill),
            selected = currentMode == RingSlotNoneMode.AUTO_FILL,
            onClick = { onPick(RingSlotNoneMode.AUTO_FILL) },
        ),
    )
    MiuixGlassDropdownMenu(
        entry = DropdownEntry(items = items),
        modifier = modifier,
    ) {
        PickerGridCell(
            label = label,
            selected = selected,
            singleSelect = true,
            highlightPulse = highlightPulse,
            onClick = null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            content()
        }
    }
}
