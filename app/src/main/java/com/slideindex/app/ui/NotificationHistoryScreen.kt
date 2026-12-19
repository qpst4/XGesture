package com.slideindex.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.notification.NotificationHistoryItem
import com.slideindex.app.notification.NotificationHistoryLaunchState
import com.slideindex.app.notification.NotificationHistoryUiState
import com.slideindex.app.notification.computeNotificationHistoryUiState
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixScaffoldSearchTabBottomContent
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.TopLayer
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.consumeExpandableSearchBack
import com.slideindex.app.ui.notificationhistory.NotificationFilterTab
import com.slideindex.app.ui.notificationhistory.NotificationHistoryTabRow
import com.slideindex.app.ui.notificationhistory.activeNotificationsItems
import com.slideindex.app.ui.notificationhistory.hiddenNotificationsItems
import com.slideindex.app.ui.notificationhistory.historyNotificationsItems
import com.slideindex.app.ui.notificationhistory.notificationHistoryFilterBarItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.viewmodel.NotificationHistoryViewModel
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class NotificationHistoryQuery(
    val items: List<NotificationHistoryItem>,
    val rules: List<com.slideindex.app.notification.NotificationFilterRule>,
    val listenerEnabled: Boolean,
    val searchQuery: String,
    val refreshGeneration: Int,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, FlowPreview::class)
@Composable
fun NotificationHistoryScreen(
    viewModel: NotificationHistoryViewModel,
    listenerEnabled: Boolean,
    onBack: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenToastHistory: () -> Unit,
    onRequestListenerAccess: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val refreshGeneration by viewModel.refreshGeneration.collectAsStateWithLifecycle()
    var uiState by remember { mutableStateOf(NotificationHistoryUiState()) }
    var pendingDeleteItem by remember { mutableStateOf<NotificationHistoryItem?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    val moreMenuAnchor = rememberGlassPopupAnchor()
    val filterSettings by viewModel.filterSettings.collectAsStateWithLifecycle()
    val groupByApp = filterSettings.groupHistoryByApp
    var expandedGroups by remember { mutableStateOf(setOf<String>()) }
    val replayOpenAppDialog by viewModel.replayOpenAppDialog.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(NotificationFilterTab.HISTORY.ordinal) }
    val visibleHistoryItems = uiState.classification.visibleItems
    val hiddenItems = uiState.classification.hiddenItems
    val filteredHistoryItems = uiState.filteredHistoryItems
    val filteredHiddenItems = uiState.filteredHiddenItems
    val activeNotifications = uiState.activeNotifications
    val activeKeys = uiState.activeKeys
    val classification = uiState.classification
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val context = LocalContext.current
    LaunchedEffect(selectedTab, searchQuery) {
        expandedGroups = emptySet()
    }

    val toggleGroup: (String) -> Unit = { packageName ->
        expandedGroups = if (packageName in expandedGroups) {
            expandedGroups - packageName
        } else {
            expandedGroups + packageName
        }
    }

    LaunchedEffect(Unit) {
        com.slideindex.app.util.MediaSessionHelper.ensureNotificationListenerConnected(context)
        viewModel.loadApps()
    }

    LaunchedEffect(Unit) {
        NotificationHistoryLaunchState.pendingSearchQuery.collect { pending ->
            if (pending.isNullOrEmpty()) return@collect
            selectedTab = NotificationFilterTab.HISTORY.ordinal
            searchQuery = pending
            searchExpanded = true
            NotificationHistoryLaunchState.setPendingSearchQuery(null)
        }
    }

    LaunchedEffect(Unit) {
        combine(
            viewModel.items,
            viewModel.rules,
            snapshotFlow {
                Triple(listenerEnabled, searchQuery, refreshGeneration)
            },
        ) { items, rules, (enabled, query, generation) ->
            NotificationHistoryQuery(
                items = items,
                rules = rules,
                listenerEnabled = enabled,
                searchQuery = query,
                refreshGeneration = generation,
            )
        }
            .debounce(250)
            .collectLatest { query ->
                val next = withContext(Dispatchers.Default) {
                    computeNotificationHistoryUiState(
                        items = query.items,
                        rules = query.rules,
                        listenerEnabled = query.listenerEnabled,
                        searchQuery = query.searchQuery,
                        activeNotificationsProvider = {
                            viewModel.getActiveNotifications(query.items)
                        },
                        activeKeysProvider = viewModel::getActiveNotificationKeys,
                    )
                }
                uiState = next
            }
    }

    val canClearHistory = selectedTab == NotificationFilterTab.HISTORY.ordinal &&
        visibleHistoryItems.isNotEmpty()
    val showSearchUi = selectedTab != NotificationFilterTab.ACTIVE.ordinal
    val clearAllLabel = stringResource(R.string.notification_history_clear_all)
    val rulesLabel = stringResource(R.string.notification_filter_rules_action)
    val filterSettingsLabel = stringResource(R.string.notification_filter_settings_title)
    val toastHistoryLabel = stringResource(R.string.toast_history_entry_title)
    val moreMenuEntry = DropdownEntry(
        items = buildList {
            if (canClearHistory) {
                add(
                    DropdownItem(
                        text = clearAllLabel,
                        onClick = { showClearAllConfirm = true },
                    ),
                )
            }
            add(
                DropdownItem(
                    text = rulesLabel,
                    onClick = onOpenRules,
                ),
            )
            add(
                DropdownItem(
                    text = filterSettingsLabel,
                    onClick = onOpenSettings,
                ),
            )
            add(
                DropdownItem(
                    text = toastHistoryLabel,
                    onClick = onOpenToastHistory,
                ),
            )
        },
    )

    LaunchedEffect(selectedTab) {
        if (!showSearchUi) {
            searchExpanded = false
        }
    }

    val handleBack: () -> Unit = {
        if (
            !consumeExpandableSearchBack(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it },
            )
        ) {
            onBack()
        }
    }

    fun performHide(item: NotificationHistoryItem, historyId: String? = item.id.takeIf { it.isNotBlank() }) {
        if (!listenerEnabled) {
            onRequestListenerAccess()
            return
        }
        viewModel.hideNotification(item, listenerEnabled)
    }

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.notification_history_title),
        onBack = handleBack,
        actions = {
            if (showSearchUi) {
                MiuixExpandableSearchIconAction(
                    expanded = searchExpanded,
                    query = searchQuery,
                    onExpandedChange = { searchExpanded = it },
                    onQueryChange = { searchQuery = it },
                )
            }
            val pageBackdrop = LocalMiuixPageBackdrop.current
            GlassIconButton(
                onClick = { moreMenuExpanded = true },
                modifier = Modifier.glassPopupAnchor(
                    anchor = moreMenuAnchor,
                    cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                ),
            ) {
                MiuixSymbolIcon(
                    MiuixIcons.Symbol.More.at(430f),
                    contentDescription = stringResource(R.string.notification_filter_more_menu),
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(28.dp)
                        .glassPopupAnchorContent(moreMenuAnchor),
                )
            }
            TopLayer {
                GlassIconDropdownMenu(
                    show = moreMenuExpanded,
                    onDismissRequest = { moreMenuExpanded = false },
                    anchor = moreMenuAnchor,
                    // 副本只画图标，不再回写 anchor 位置（否则副本会追着自己飞）。
                    anchorContent = {
                        MiuixSymbolIcon(
                            MiuixIcons.Symbol.More.at(430f),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(28.dp),
                        )
                    },
                    entries = listOf(moreMenuEntry),
                    backdrop = pageBackdrop,
                )
            }
        },
        bottomContent = {
            MiuixScaffoldSearchTabBottomContent(
                searchExpanded = showSearchUi && searchExpanded,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                focusRequester = searchFocusRequester,
                hintResId = R.string.notification_history_search_hint,
                tabContent = {
                    NotificationHistoryTabRow(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it },
                    )
                },
            )
        },
    ) {
        notificationHistoryFilterBarItems(
            listenerEnabled = listenerEnabled,
            onGrantListenerAccess = onRequestListenerAccess,
        )
        when (NotificationFilterTab.entries[selectedTab]) {
            NotificationFilterTab.ACTIVE -> activeNotificationsItems(
                listenerEnabled = listenerEnabled,
                activeNotifications = activeNotifications,
                groupByApp = groupByApp,
                expandedGroups = expandedGroups,
                onToggleGroup = toggleGroup,
                itemMeta = { item -> classification.metaFor(item) },
                timeFormat = timeFormat,
                viewModel = viewModel,
                onHideItem = ::performHide,
            )
            NotificationFilterTab.HISTORY -> historyNotificationsItems(
                items = visibleHistoryItems,
                filteredItems = filteredHistoryItems,
                searchQuery = searchQuery,
                groupByApp = groupByApp,
                expandedGroups = expandedGroups,
                onToggleGroup = toggleGroup,
                activeKeys = activeKeys,
                itemMeta = { item -> classification.metaFor(item) },
                timeFormat = timeFormat,
                viewModel = viewModel,
                onHideItem = ::performHide,
                onDelete = { pendingDeleteItem = it },
            )
            NotificationFilterTab.HIDDEN -> hiddenNotificationsItems(
                hiddenItems = hiddenItems,
                filteredItems = filteredHiddenItems,
                searchQuery = searchQuery,
                groupByApp = groupByApp,
                expandedGroups = expandedGroups,
                onToggleGroup = toggleGroup,
                activeKeys = activeKeys,
                itemMeta = { item -> classification.metaFor(item) },
                timeFormat = timeFormat,
                viewModel = viewModel,
                onDelete = { pendingDeleteItem = it },
            )
        }
    }

    val deleteItem = pendingDeleteItem
    MiuixConfirmDialog(
        show = deleteItem != null,
        onDismissRequest = { pendingDeleteItem = null },
        title = stringResource(R.string.notification_history_delete_confirm_title),
        message = stringResource(R.string.notification_history_delete_confirm_message),
        onConfirm = {
            deleteItem?.let { item ->
                viewModel.deleteItem(item.id)
                pendingDeleteItem = null
            }
        },
    )

    MiuixConfirmDialog(
        show = showClearAllConfirm,
        onDismissRequest = { showClearAllConfirm = false },
        title = stringResource(R.string.notification_history_clear_all_confirm_title),
        message = stringResource(R.string.notification_history_clear_all_confirm_message),
        onConfirm = {
            viewModel.clearAll()
            showClearAllConfirm = false
        },
    )

    // 常驻组合 + show 驱动（以前包在 `replayOpenAppDialog?.let {}` 里，退场动画丢失）。
    val replayFailure = replayOpenAppDialog
    val replayPackageName = replayFailure?.packageName.orEmpty()
    val replayAppLabel = viewModel.getCachedAppLabel(replayPackageName) ?: replayPackageName
    MiuixConfirmDialog(
        show = replayFailure != null,
        onDismissRequest = viewModel::dismissReplayOpenAppDialog,
        title = stringResource(R.string.notification_history_recycled_title),
        message = stringResource(R.string.notification_history_recycled_message),
        confirmText = stringResource(R.string.notification_history_open_app, replayAppLabel),
        onConfirm = { viewModel.openReplayTargetApp(replayPackageName) },
    )
}

@Composable
fun SettingsCardScope.NotificationHistoryEntryCard(
    itemCount: Int,
    listenerEnabled: Boolean,
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit,
) {
    SettingNavigationRow(
        icon = { label ->
            Icon(HubLeadingIcons.notificationHistory(outlinedLeadingIcons), contentDescription = label)
        },
        title = stringResource(R.string.notification_history_entry_title),
        subtitle = when {
            !listenerEnabled -> stringResource(R.string.notification_history_entry_permission_needed)
            itemCount > 0 -> stringResource(R.string.notification_history_entry_summary, itemCount)
            else -> stringResource(R.string.notification_history_entry_desc)
        },
        onClick = onClick,
    )
}
