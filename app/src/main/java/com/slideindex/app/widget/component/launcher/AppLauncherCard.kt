package com.slideindex.app.widget.component.launcher

import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.RegionScrollProbe
import com.slideindex.app.widget.component.WidgetScrollArea
import com.slideindex.app.widget.component.componentFloatCardShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「应用启动器」内置微件主卡片。
 *
 * 支持在桌面小组件面板与独立悬浮窗中复用：
 * - 三 Tab 假无限横滑（应用 / 快捷 / 其他）
 * - 网格 & 字母分组列表 & 镜像行方向
 * - 下拉最近应用抽屉（按时间/按次数）
 * - 内置 T9 / 双拼键盘（无系统 IME）与分层拼音打分
 * - 长按快捷胶囊 & 底部 2×2 拖拽/点击菜单（小窗、分享 APK、冻结/解冻、详情）
 */
@Composable
fun AppLauncherCard(
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    hasWindowBlur: Boolean = false,
    onDismissHost: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()

    // 有窗口模糊时才是「压在毛玻璃上的半透明」；模糊关闭 / 系统不支持 / 面板与预览宿主
    // 里 hasWindowBlur = false，卡片必须自己兜成不透明实色（窗口层只剩一层 opacityPercent
    // 的 tint，半透明底会直接透出后面的应用）。
    val surfaceColor = when {
        hasWindowBlur && isDark -> Color(0x521E2026)
        hasWindowBlur -> Color(0x48F4F6FA)
        isDark -> Color(0xFF1E2026)
        else -> Color(0xFFF4F6FA)
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
    val dialogSurfaceColor = if (isDark) Color(0xFF282A2F) else Color(0xFFFFFFFF)
    val subSurfaceColor = if (isDark) Color(0x442B2D31) else Color(0x55FFFFFF)
    val keyBgColor = if (isDark) Color(0x4D33363C) else Color(0x73FFFFFF)
    val keyPressedColor = if (isDark) Color(0x80454952) else Color(0xB3E0E3EA)
    val primaryTextColor = if (isDark) Color(0xFFF3F4F6) else Color(0xFF1A1C1E)
    val secondaryTextColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val accentColor = Color(0xFF2B6CF6)
    val cardShape = componentFloatCardShape(20.dp)

    var config by remember { mutableStateOf(AppLauncherPrefs.readConfig(context)) }
    DisposableEffect(context) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            config = AppLauncherPrefs.readConfig(context)
        }
        AppLauncherPrefs.registerChangeListener(context, listener)
        onDispose { AppLauncherPrefs.unregisterChangeListener(context, listener) }
    }

    var allApps by remember {
        mutableStateOf(AppLauncherRepository.peekApps(context, config))
    }
    var quickShortcuts by remember {
        mutableStateOf(AppLauncherRepository.peekQuickShortcuts())
    }
    var systemShortcutGroups by remember {
        mutableStateOf(AppLauncherRepository.peekSystemShortcuts())
    }
    var refreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(config.favoriteAppsEnabled, config.favoriteApps, refreshNonce) {
        allApps = AppLauncherRepository.loadApps(context, config)
    }
    LaunchedEffect(refreshNonce) {
        quickShortcuts = AppLauncherRepository.loadQuickShortcuts(context)
        systemShortcutGroups = AppLauncherRepository.loadSystemShortcuts(context)
    }

    val tabs = remember {
        listOf(
            AppLauncherPrefs.TAB_APPS,
            AppLauncherPrefs.TAB_SHORTCUTS,
            AppLauncherPrefs.TAB_OTHER_SHORTCUTS,
        )
    }
    val initialTabIdx = remember(config.defaultTab) {
        tabs.indexOf(config.defaultTab).coerceAtLeast(0)
    }
    val basePage = tabs.size * 500
    val pagerState = rememberPagerState(
        initialPage = basePage + initialTabIdx,
        pageCount = { tabs.size * 1000 },
    )
    val currentTab = tabs[pagerState.currentPage % tabs.size]

    var searchTokens by remember {
        mutableStateOf(
            if (config.keepSearchState) AppLauncherPrefs.lastSearchQuery(context) else emptyList(),
        )
    }
    var keyboardExpanded by remember {
        mutableStateOf(
            when (config.keyboardStateMode) {
                AppLauncherPrefs.KEYBOARD_STATE_EXPANDED -> true
                AppLauncherPrefs.KEYBOARD_STATE_COLLAPSED -> false
                else -> config.lastKeyboardExpanded
            },
        )
    }
    var recentDrawerExpanded by remember {
        mutableStateOf(config.recentDrawerMode == AppLauncherPrefs.RECENT_DRAWER_DEFAULT_EXPANDED)
    }
    LaunchedEffect(config.recentDrawerMode) {
        recentDrawerExpanded = when (config.recentDrawerMode) {
            AppLauncherPrefs.RECENT_DRAWER_OFF -> false
            AppLauncherPrefs.RECENT_DRAWER_DEFAULT_EXPANDED -> true
            else -> recentDrawerExpanded
        }
    }

    val filteredApps = remember(allApps, searchTokens) {
        AppLauncherSearchEngine.filterApps(allApps, searchTokens)
    }
    val filteredQuickShortcuts = remember(quickShortcuts, searchTokens) {
        AppLauncherSearchEngine.filterShortcuts(quickShortcuts, searchTokens)
    }
    val filteredSystemGroups = remember(systemShortcutGroups, searchTokens) {
        AppLauncherSearchEngine.filterSystemShortcuts(systemShortcutGroups, searchTokens)
    }

    val recentApps = remember(allApps, config.recentSortMode) {
        val launched = allApps.filter { it.lastLaunchTime > 0L || it.clickCount > 0 }
        val sorted = if (config.recentSortMode == AppLauncherPrefs.RECENT_SORT_BY_COUNT) {
            launched.sortedWith(compareByDescending<LauncherAppEntry> { it.clickCount }.thenByDescending { it.lastLaunchTime })
        } else {
            launched.sortedByDescending { it.lastLaunchTime }
        }
        sorted.take(8)
    }

    val listStates = remember {
        mapOf(
            0 to LazyListState(),
            1 to LazyListState(),
            2 to LazyListState(),
        )
    }

    // ── 与外层面板协商滑动权（契约见 WidgetScrollProbe）──────────────────────────
    // 横向：Tab pager 是「假无限翻页」（3 × 1000 页），没有可交棒的边界；一旦认领，
    // 面板在整张卡片上就永远翻不了页。因此面板里横向一律让给面板，切 Tab 用顶部 Tab 条
    // （独立悬浮窗没有面板翻页，横滑仍然可用）。
    // 纵向：当前 Tab 的列表滚到头后，若是「下拉展开最近应用」或「上推收起」，这一下仍归卡片。
    var pagerBounds by remember { mutableStateOf(Rect.Zero) }
    val pullOpensDrawer = config.recentDrawerMode != AppLauncherPrefs.RECENT_DRAWER_OFF
    RegisterWidgetScrollProbe(pullOpensDrawer) {
        RegionScrollProbe {
            listOf(
                WidgetScrollArea(
                    horizontal = false,
                    bounds = { pagerBounds },
                    canScrollBackward = {
                        val state = listStates[pagerState.currentPage % tabs.size]
                        if (state?.canScrollBackward == true) {
                            true
                        } else {
                            // 列表已在顶部：这一下会用来下拉展开「最近应用」抽屉（仅应用 Tab、无搜索、抽屉未展开）。
                            state?.canScrollBackward == false && pullOpensDrawer &&
                                !recentDrawerExpanded &&
                                tabs[pagerState.currentPage % tabs.size] == AppLauncherPrefs.TAB_APPS &&
                                searchTokens.isEmpty()
                        }
                    },
                    canScrollForward = {
                        listStates[pagerState.currentPage % tabs.size]?.canScrollForward == true
                    },
                ),
            )
        }
    }

    var capsuleState by remember { mutableStateOf<QuickCapsuleMenuState?>(null) }
    var bottomMenuState by remember { mutableStateOf<BottomDragMenuState?>(null) }
    var freezeConfirmApp by remember { mutableStateOf<LauncherAppEntry?>(null) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var cardRootOrigin by remember { mutableStateOf(Offset.Zero) }

    fun closeAfterDelay() {
        if (onDismissHost != null) {
            scope.launch {
                delay(300L)
                onDismissHost()
            }
        }
    }

    fun updateSearch(nextTokens: List<String>) {
        searchTokens = nextTokens
        if (config.keepSearchState) {
            AppLauncherPrefs.setLastSearchQuery(context, nextTokens)
        }
    }

    fun launchAppAction(app: LauncherAppEntry, fullscreen: Boolean) {
        if (config.enableHaptic) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (config.keyboardAutoHide) {
            keyboardExpanded = false
            AppLauncherPrefs.setLastKeyboardExpanded(context, false)
        }
        scope.launch {
            AppLauncherRepository.launchApp(context, app, fullscreen)
            refreshNonce++
        }
        closeAfterDelay()
    }

    fun performFreezeOrConfirm(app: LauncherAppEntry) {
        val needConfirm = when (config.freezeDialogMode) {
            AppLauncherPrefs.FREEZE_CONFIRM_NEVER -> false
            AppLauncherPrefs.FREEZE_CONFIRM_SYSTEM_ONLY -> app.isSystem
            else -> true
        }
        if (needConfirm) {
            freezeConfirmApp = app
        } else {
            scope.launch {
                AppLauncherRepository.toggleFreeze(context, app)
                refreshNonce++
            }
        }
    }

    fun executeMenuAction(app: LauncherAppEntry, actionIndex: Int) {
        when (actionIndex) {
            0 -> launchAppAction(app, fullscreen = config.clickToOpenFreeform)
            1 -> {
                scope.launch {
                    AppLauncherRepository.shareApk(context, app, onDismissHost)
                }
            }
            2 -> performFreezeOrConfirm(app)
            3 -> {
                AppLauncherRepository.openAppDetails(context, app.packageName)
                closeAfterDelay()
            }
        }
    }

    val latestCurrentTab by rememberUpdatedState(currentTab)
    val latestSearchEmpty by rememberUpdatedState(searchTokens.isEmpty())
    val latestDrawerExpanded by rememberUpdatedState(recentDrawerExpanded)
    val latestDrawerMode by rememberUpdatedState(config.recentDrawerMode)

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            var accumPull = 0f
            var accumPushUp = 0f
            var openedInCurrentGesture = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput &&
                    latestDrawerExpanded &&
                    openedInCurrentGesture &&
                    available.y < 0f
                ) {
                    accumPushUp += -available.y
                    if (accumPushUp >= with(density) { 24.dp.toPx() }) {
                        recentDrawerExpanded = false
                        openedInCurrentGesture = false
                        accumPushUp = 0f
                        accumPull = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    return Offset(0f, available.y)
                }
                if (available.y >= 0f) {
                    accumPushUp = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (latestCurrentTab == AppLauncherPrefs.TAB_APPS &&
                    latestSearchEmpty &&
                    !latestDrawerExpanded &&
                    latestDrawerMode != AppLauncherPrefs.RECENT_DRAWER_OFF &&
                    source == NestedScrollSource.UserInput &&
                    available.y > 0f
                ) {
                    accumPull += available.y
                    if (accumPull > with(density) { 42.dp.toPx() }) {
                        recentDrawerExpanded = true
                        openedInCurrentGesture = true
                        accumPull = 0f
                        accumPushUp = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                } else if (available.y <= 0f) {
                    accumPull = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: androidx.compose.ui.unit.Velocity,
                available: androidx.compose.ui.unit.Velocity,
            ): androidx.compose.ui.unit.Velocity {
                accumPull = 0f
                accumPushUp = 0f
                openedInCurrentGesture = false
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    val currentItemCount = when (currentTab) {
        AppLauncherPrefs.TAB_SHORTCUTS -> filteredQuickShortcuts.size
        AppLauncherPrefs.TAB_OTHER_SHORTCUTS -> filteredSystemGroups.sumOf { it.shortcuts.size }
        else -> filteredApps.size
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(cardShape)
            .background(surfaceColor)
            .border(1.dp, borderColor, cardShape)
            .onGloballyPositioned { coords ->
                cardSize = coords.size
                cardRootOrigin = coords.positionInRoot()
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topExtraPadding, bottom = bottomExtraPadding),
        ) {
            // 顶部下拉「最近应用」抽屉
            AnimatedVisibility(
                visible = recentDrawerExpanded &&
                    currentTab == AppLauncherPrefs.TAB_APPS &&
                    searchTokens.isEmpty() &&
                    config.recentDrawerMode != AppLauncherPrefs.RECENT_DRAWER_OFF,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    LauncherPullDownRecentDrawer(
                        recentApps = recentApps,
                        sortMode = config.recentSortMode,
                        cols = 4,
                        showLabels = config.showLabels,
                        containerBgColor = subSurfaceColor,
                        pillBgColor = keyBgColor,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        onToggleSortMode = {
                            val next = if (config.recentSortMode == AppLauncherPrefs.RECENT_SORT_BY_COUNT) {
                                AppLauncherPrefs.RECENT_SORT_BY_TIME
                            } else {
                                AppLauncherPrefs.RECENT_SORT_BY_COUNT
                            }
                            AppLauncherPrefs.setRecentSortMode(context, next)
                        },
                        onCollapse = { recentDrawerExpanded = false },
                        onAppClick = { app ->
                            launchAppAction(app, fullscreen = !config.clickToOpenFreeform)
                        },
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                }
            }

            // 中间三 Tab Pager
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = config.horizontalSwipe,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { pagerBounds = it.boundsInRoot() }
                    .nestedScroll(nestedScrollConnection),
            ) { page ->
                val tab = tabs[page % tabs.size]
                val listState = listStates[page % tabs.size] ?: remember { LazyListState() }
                when (tab) {
                    AppLauncherPrefs.TAB_APPS -> {
                        AppsTabPage(
                            apps = filteredApps,
                            listState = listState,
                            isListMode = config.displayLayout == AppLauncherPrefs.DISPLAY_LAYOUT_LIST &&
                                searchTokens.isEmpty(),
                            mirrorLayout = config.mirrorLayout,
                            showLabels = config.showLabels,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor,
                            dividerColor = dividerColor,
                            onAppClick = { app ->
                                launchAppAction(app, fullscreen = !config.clickToOpenFreeform)
                            },
                            onAppLongPressStart = { app, rootPos ->
                                if (config.enableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                val localPos = rootPos - cardRootOrigin
                                if (config.longPressMode == AppLauncherPrefs.LONG_PRESS_MODE_CAPSULE) {
                                    capsuleState = QuickCapsuleMenuState(
                                        app = app,
                                        startPosInOverlay = localPos,
                                        currentPosInOverlay = localPos,
                                        phase = CapsulePhase.PRIMARY_HOLD,
                                        hoveredIndex = 0,
                                    )
                                } else {
                                    bottomMenuState = BottomDragMenuState(
                                        app = app,
                                        currentPosInOverlay = localPos,
                                        hoveredIndex = null,
                                        isStaticClickMode = config.autoHideDragMenu,
                                    )
                                }
                            },
                            onAppLongPressDrag = { dragDelta ->
                                capsuleState?.let { st ->
                                    val nextPos = st.currentPosInOverlay + dragDelta
                                    val w = cardSize.width.toFloat().coerceAtLeast(1f)
                                    val slot = ((nextPos.x / w) * 4f).toInt().coerceIn(0, 3)
                                    val dy = kotlin.math.abs(nextPos.y - st.startPosInOverlay.y)
                                    val cancelThreshold = with(density) { 120.dp.toPx() }
                                    val nextPhase = when {
                                        dy > cancelThreshold -> CapsulePhase.CANCELLED
                                        kotlin.math.abs(nextPos.x - st.startPosInOverlay.x) > 12f || dy > 12f ->
                                            CapsulePhase.MENU_SLIDE
                                        else -> CapsulePhase.PRIMARY_HOLD
                                    }
                                    capsuleState = st.copy(
                                        currentPosInOverlay = nextPos,
                                        hoveredIndex = slot,
                                        phase = nextPhase,
                                    )
                                }
                                bottomMenuState?.let { st ->
                                    if (!st.isStaticClickMode) {
                                        val nextPos = st.currentPosInOverlay + dragDelta
                                        val w = cardSize.width.toFloat().coerceAtLeast(1f)
                                        val h = cardSize.height.toFloat().coerceAtLeast(1f)
                                        val menuTop = h - with(density) { 124.dp.toPx() }
                                        val hovered = if (nextPos.y >= menuTop) {
                                            val col = if (nextPos.x < w / 2f) 0 else 1
                                            val row = if (nextPos.y < menuTop + with(density) { 60.dp.toPx() }) 0 else 1
                                            row * 2 + col
                                        } else {
                                            null
                                        }
                                        bottomMenuState = st.copy(
                                            currentPosInOverlay = nextPos,
                                            hoveredIndex = hovered,
                                        )
                                    }
                                }
                            },
                            onAppLongPressEnd = {
                                capsuleState?.let { st ->
                                    if (st.phase != CapsulePhase.CANCELLED) {
                                        executeMenuAction(st.app, st.hoveredIndex)
                                    }
                                    capsuleState = null
                                }
                                bottomMenuState?.let { st ->
                                    if (!st.isStaticClickMode) {
                                        val idx = st.hoveredIndex
                                        bottomMenuState = null
                                        if (idx != null) {
                                            executeMenuAction(st.app, idx)
                                        }
                                    }
                                }
                            },
                        )
                    }
                    AppLauncherPrefs.TAB_SHORTCUTS -> {
                        QuickShortcutsTabPage(
                            shortcuts = filteredQuickShortcuts,
                            listState = listState,
                            mirrorLayout = config.mirrorLayout,
                            showLabels = config.showLabels,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor,
                            dividerColor = dividerColor,
                            onShortcutClick = { entry ->
                                if (config.enableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                AppLauncherRepository.launchQuickShortcut(
                                    context = context,
                                    entry = entry,
                                    fullscreen = !config.clickToOpenFreeform,
                                )
                                closeAfterDelay()
                            },
                            onShortcutLongClick = { entry ->
                                if (config.enableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                AppLauncherRepository.launchQuickShortcut(
                                    context = context,
                                    entry = entry,
                                    fullscreen = config.clickToOpenFreeform,
                                )
                                closeAfterDelay()
                            },
                        )
                    }
                    else -> {
                        SystemShortcutsTabPage(
                            groups = filteredSystemGroups,
                            listState = listState,
                            mirrorLayout = config.mirrorLayout,
                            showLabels = config.showLabels,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor,
                            onShortcutClick = { entry ->
                                if (config.enableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                AppLauncherRepository.launchSystemShortcut(
                                    context = context,
                                    entry = entry,
                                    fullscreen = !config.clickToOpenFreeform,
                                )
                                closeAfterDelay()
                            },
                            onShortcutLongClick = { entry ->
                                if (config.enableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                AppLauncherRepository.launchSystemShortcut(
                                    context = context,
                                    entry = entry,
                                    fullscreen = config.clickToOpenFreeform,
                                )
                                closeAfterDelay()
                            },
                        )
                    }
                }
            }

            // 搜索状态栏（左侧词条 + 中间展开/折叠箭头 + 右侧计数）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(config.keyboardAutoHide) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -18f && !keyboardExpanded) {
                                keyboardExpanded = true
                                AppLauncherPrefs.setLastKeyboardExpanded(context, true)
                            } else if (dragAmount > 18f && keyboardExpanded) {
                                keyboardExpanded = false
                                AppLauncherPrefs.setLastKeyboardExpanded(context, false)
                            }
                        }
                    }
                    .clickable {
                        keyboardExpanded = !keyboardExpanded
                        AppLauncherPrefs.setLastKeyboardExpanded(context, keyboardExpanded)
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (searchTokens.isEmpty()) stringResource(R.string.app_launcher_search_placeholder) else searchTokens.joinToString("'"),
                    fontSize = 14.sp,
                    color = if (searchTokens.isEmpty()) secondaryTextColor else primaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (keyboardExpanded) {
                        Icons.Default.KeyboardArrowDown
                    } else {
                        Icons.Default.KeyboardArrowUp
                    },
                    contentDescription = stringResource(
                    if (keyboardExpanded) R.string.app_launcher_collapse_keyboard else R.string.app_launcher_expand_keyboard,
                ),
                    tint = secondaryTextColor,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = if (searchTokens.isEmpty()) {
                pluralStringResource(
                    R.plurals.app_launcher_item_count,
                    currentItemCount,
                    currentItemCount,
                )
            } else {
                stringResource(R.string.app_launcher_found_count, currentItemCount)
            },
                        fontSize = 12.sp,
                        color = secondaryTextColor,
                    )
                }
            }

            // 内置 T9 / 双拼键盘
            AnimatedVisibility(
                visible = keyboardExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                AppLauncherKeyboard(
                    mode = config.keyboardMode,
                    swipeLock = config.keyboardSwipeLock,
                    enableHaptic = config.enableKeyboardHaptic,
                    keyBgColor = keyBgColor,
                    keyPressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = { key ->
                        when (key) {
                            "CLEAR" -> updateSearch(emptyList())
                            "DEL" -> if (searchTokens.isNotEmpty()) updateSearch(searchTokens.dropLast(1))
                            else -> updateSearch(searchTokens + key)
                        }
                    },
                )
            }

            // 底部 Tab 导航栏 + 右侧快速打开首项按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tabIcons = listOf(
                    Triple(AppLauncherPrefs.TAB_APPS, painterResource(R.drawable.ic_launcher_grid_dots), stringResource(R.string.app_launcher_tab_apps)),
                    Triple(AppLauncherPrefs.TAB_SHORTCUTS, painterResource(R.drawable.ic_launcher_flash), stringResource(R.string.app_launcher_tab_shortcuts)),
                    Triple(AppLauncherPrefs.TAB_OTHER_SHORTCUTS, painterResource(R.drawable.ic_launcher_puzzle), stringResource(R.string.app_launcher_tab_other)),
                )
                tabIcons.forEachIndexed { idx, (tabId, icon, label) ->
                    val selected = currentTab == tabId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (currentTab != tabId) {
                                    if (config.enableKeyboardHaptic) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    // 切底栏标签只切筛选范围，输入词跟随用户保留（反馈 #23）。
                                    // 之前这里清空 searchTokens，T9 输入一会就“消失”，得重输。
                                    val curMod = pagerState.currentPage % tabs.size
                                    val delta = idx - curMod
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + delta)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = icon,
                            contentDescription = label,
                            tint = if (selected) accentColor else secondaryTextColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                VerticalDivider(
                    color = dividerColor,
                    thickness = 1.dp,
                    modifier = Modifier
                        .height(18.dp)
                        .padding(horizontal = 4.dp),
                )

                // 最右侧：打开候选列表第 1 项（单击全屏、长按小窗，受 clickToOpenFreeform 反转）
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .pointerInput(currentTab, filteredApps, filteredQuickShortcuts, filteredSystemGroups, config.clickToOpenFreeform) {
                            detectTapGestures(
                                onTap = {
                                    val fullscreen = !config.clickToOpenFreeform
                                    when (currentTab) {
                                        AppLauncherPrefs.TAB_APPS -> filteredApps.firstOrNull()?.let {
                                            launchAppAction(it, fullscreen)
                                        }
                                        AppLauncherPrefs.TAB_SHORTCUTS -> filteredQuickShortcuts.firstOrNull()?.let {
                                            AppLauncherRepository.launchQuickShortcut(context, it, fullscreen)
                                            closeAfterDelay()
                                        }
                                        else -> filteredSystemGroups.firstOrNull()?.shortcuts?.firstOrNull()?.let {
                                            AppLauncherRepository.launchSystemShortcut(context, it, fullscreen)
                                            closeAfterDelay()
                                        }
                                    }
                                },
                                onLongPress = {
                                    val fullscreen = config.clickToOpenFreeform
                                    when (currentTab) {
                                        AppLauncherPrefs.TAB_APPS -> filteredApps.firstOrNull()?.let {
                                            launchAppAction(it, fullscreen)
                                        }
                                        AppLauncherPrefs.TAB_SHORTCUTS -> filteredQuickShortcuts.firstOrNull()?.let {
                                            AppLauncherRepository.launchQuickShortcut(context, it, fullscreen)
                                            closeAfterDelay()
                                        }
                                        else -> filteredSystemGroups.firstOrNull()?.shortcuts?.firstOrNull()?.let {
                                            AppLauncherRepository.launchSystemShortcut(context, it, fullscreen)
                                            closeAfterDelay()
                                        }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 与一墨一致：方框走次要色、箭头单独染主色（两层叠加）
                    Box(modifier = Modifier.size(20.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_launcher_open_box),
                            contentDescription = stringResource(R.string.app_launcher_open_first),
                            tint = secondaryTextColor,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_launcher_open_arrow),
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // 长按快捷胶囊浮层
        LauncherQuickCapsuleOverlay(
            state = capsuleState,
            clickToOpenFreeform = config.clickToOpenFreeform,
            accentColor = accentColor,
            surfaceColor = dialogSurfaceColor,
            primaryTextColor = primaryTextColor,
        )

        // 长按底部 2×2 拖拽 / 静态菜单浮层
        LauncherBottomDragMenuOverlay(
            state = bottomMenuState,
            clickToOpenFreeform = config.clickToOpenFreeform,
            accentColor = accentColor,
            surfaceColor = dialogSurfaceColor,
            cardBgColor = subSurfaceColor,
            primaryTextColor = primaryTextColor,
            onActionClick = { idx ->
                val app = bottomMenuState?.app
                bottomMenuState = null
                if (app != null) executeMenuAction(app, idx)
            },
            onDismiss = { bottomMenuState = null },
        )

        // 冻结确认遮罩卡片（无 Activity Token，不可用 AlertDialog）
        LauncherFreezeConfirmDialog(
            app = freezeConfirmApp,
            surfaceColor = dialogSurfaceColor,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor,
            accentColor = accentColor,
            onConfirm = { target ->
                freezeConfirmApp = null
                scope.launch {
                    AppLauncherRepository.toggleFreeze(context, target)
                    refreshNonce++
                }
            },
            onDismiss = { freezeConfirmApp = null },
        )
    }
}

@Composable
private fun AppsTabPage(
    apps: List<LauncherAppEntry>,
    listState: LazyListState,
    isListMode: Boolean,
    mirrorLayout: Boolean,
    showLabels: Boolean,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    dividerColor: Color,
    onAppClick: (LauncherAppEntry) -> Unit,
    onAppLongPressStart: (LauncherAppEntry, Offset) -> Unit,
    onAppLongPressDrag: (Offset) -> Unit,
    onAppLongPressEnd: () -> Unit,
) {
    val cols = 4
    if (apps.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.app_launcher_empty_apps), fontSize = 13.sp, color = secondaryTextColor)
        }
        return
    }

    if (!isListMode) {
        val rows = remember(apps) { apps.chunked(cols) }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(rows, key = { row -> row.joinToString(",") { it.key } }) { row ->
                MirroredAppRow(
                    row = row,
                    cols = cols,
                    mirrorLayout = mirrorLayout,
                    showLabels = showLabels,
                    primaryTextColor = primaryTextColor,
                    onAppClick = onAppClick,
                    onAppLongPressStart = onAppLongPressStart,
                    onAppLongPressDrag = onAppLongPressDrag,
                    onAppLongPressEnd = onAppLongPressEnd,
                )
            }
        }
    } else {
        // 列表模式：常用置顶 + A-Z/# 字母分组头 + 每组 4 列网格
        val favSectionTitle = stringResource(R.string.app_launcher_section_favorites)
        val grouped = remember(apps, favSectionTitle) {
            val favs = apps.filter { it.isFavorite }
            val others = apps.filter { !it.isFavorite }.groupBy { it.letter }
            buildList<Any> {
                if (favs.isNotEmpty()) {
                    add(favSectionTitle)
                    addAll(favs.chunked(cols))
                }
                val sortedKeys = others.keys.sortedWith { a, b ->
                    if (a == '#') 1 else if (b == '#') -1 else a.compareTo(b)
                }
                for (letter in sortedKeys) {
                    add(letter.toString())
                    addAll(others[letter].orEmpty().chunked(cols))
                }
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(grouped) { item ->
                when (item) {
                    is String -> GroupHeaderLine(
                        title = item,
                        textColor = secondaryTextColor,
                        dividerColor = dividerColor,
                    )
                    is List<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val row = item as List<LauncherAppEntry>
                        MirroredAppRow(
                            row = row,
                            cols = cols,
                            mirrorLayout = mirrorLayout,
                            showLabels = showLabels,
                            primaryTextColor = primaryTextColor,
                            onAppClick = onAppClick,
                            onAppLongPressStart = onAppLongPressStart,
                            onAppLongPressDrag = onAppLongPressDrag,
                            onAppLongPressEnd = onAppLongPressEnd,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MirroredAppRow(
    row: List<LauncherAppEntry>,
    cols: Int,
    mirrorLayout: Boolean,
    showLabels: Boolean,
    primaryTextColor: Color,
    onAppClick: (LauncherAppEntry) -> Unit,
    onAppLongPressStart: (LauncherAppEntry, Offset) -> Unit,
    onAppLongPressDrag: (Offset) -> Unit,
    onAppLongPressEnd: () -> Unit,
) {
    val emptySlots = (cols - row.size).coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (mirrorLayout) {
            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
            row.asReversed().forEach { app ->
                LauncherAppGridTile(
                    app = app,
                    showLabels = showLabels,
                    primaryTextColor = primaryTextColor,
                    onClick = { onAppClick(app) },
                    onLongPressStart = { pos -> onAppLongPressStart(app, pos) },
                    onLongPressDrag = onAppLongPressDrag,
                    onLongPressEnd = onAppLongPressEnd,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            row.forEach { app ->
                LauncherAppGridTile(
                    app = app,
                    showLabels = showLabels,
                    primaryTextColor = primaryTextColor,
                    onClick = { onAppClick(app) },
                    onLongPressStart = { pos -> onAppLongPressStart(app, pos) },
                    onLongPressDrag = onAppLongPressDrag,
                    onLongPressEnd = onAppLongPressEnd,
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
fun LauncherAppGridTile(
    app: LauncherAppEntry,
    showLabels: Boolean,
    primaryTextColor: Color,
    onClick: () -> Unit,
    onLongPressStart: ((Offset) -> Unit)? = null,
    onLongPressDrag: ((Offset) -> Unit)? = null,
    onLongPressEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var tileRootOrigin by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier = modifier
            .onGloballyPositioned { coords -> tileRootOrigin = coords.positionInRoot() }
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .then(
                if (onLongPressStart != null && onLongPressDrag != null && onLongPressEnd != null) {
                    Modifier.pointerInput(app.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { localOffset ->
                                onLongPressStart(tileRootOrigin + localOffset)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onLongPressDrag(dragAmount)
                            },
                            onDragEnd = onLongPressEnd,
                            onDragCancel = onLongPressEnd,
                        )
                    }
                } else {
                    Modifier
                },
            )
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .alpha(if (app.isFrozen) 0.5f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncAppPackageIcon(
            packageName = app.packageName,
            contentDescription = app.name,
            sizeDp = 44,
            cornerRadiusDp = 11,
            isClone = app.cloneUserId > 0,
        )
        if (showLabels) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = app.name,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickShortcutsTabPage(
    shortcuts: List<LauncherShortcutEntry>,
    listState: LazyListState,
    mirrorLayout: Boolean,
    showLabels: Boolean,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    dividerColor: Color,
    onShortcutClick: (LauncherShortcutEntry) -> Unit,
    onShortcutLongClick: (LauncherShortcutEntry) -> Unit,
) {
    val context = LocalContext.current
    if (shortcuts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.app_launcher_empty_shortcuts), fontSize = 13.sp, color = secondaryTextColor)
        }
        return
    }
    val cols = 4
    val grouped = remember(shortcuts) {
        shortcuts.groupBy { it.groupName }.flatMap { (group, list) ->
            listOf<Any>(group) + list.chunked(cols)
        }
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(grouped) { item ->
            when (item) {
                is String -> GroupHeaderLine(
                    title = item,
                    textColor = secondaryTextColor,
                    dividerColor = dividerColor,
                )
                is List<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val row = item as List<LauncherShortcutEntry>
                    val emptySlots = (cols - row.size).coerceAtLeast(0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (mirrorLayout) {
                            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
                            row.asReversed().forEach { entry ->
                                val icon = remember(entry.id) {
                                    AppLauncherRepository.loadShortcutDrawable(context, entry.shortcut)
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = { onShortcutClick(entry) },
                                            onLongClick = { onShortcutLongClick(entry) },
                                        )
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    DrawableIconBox(
                                        drawable = icon,
                                        contentDescription = entry.name,
                                        sizeDp = 44,
                                        cornerRadiusDp = 11,
                                    )
                                    if (showLabels) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = entry.name,
                                            fontSize = 11.sp,
                                            color = primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            row.forEach { entry ->
                                val icon = remember(entry.id) {
                                    AppLauncherRepository.loadShortcutDrawable(context, entry.shortcut)
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = { onShortcutClick(entry) },
                                            onLongClick = { onShortcutLongClick(entry) },
                                        )
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    DrawableIconBox(
                                        drawable = icon,
                                        contentDescription = entry.name,
                                        sizeDp = 44,
                                        cornerRadiusDp = 11,
                                    )
                                    if (showLabels) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = entry.name,
                                            fontSize = 11.sp,
                                            color = primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SystemShortcutsTabPage(
    groups: List<LauncherSystemShortcutGroup>,
    listState: LazyListState,
    mirrorLayout: Boolean,
    showLabels: Boolean,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onShortcutClick: (LauncherSystemShortcutEntry) -> Unit,
    onShortcutLongClick: (LauncherSystemShortcutEntry) -> Unit,
) {
    val context = LocalContext.current
    if (groups.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.app_launcher_empty_app_shortcuts), fontSize = 13.sp, color = secondaryTextColor)
        }
        return
    }
    val cols = 3
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(groups, key = { it.packageName }) { group ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 6.dp),
                ) {
                    AsyncAppPackageIcon(
                        packageName = group.packageName,
                        contentDescription = group.appName,
                        sizeDp = 18,
                        cornerRadiusDp = 5,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = group.appName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                group.shortcuts.chunked(cols).forEach { row ->
                    val emptySlots = (cols - row.size).coerceAtLeast(0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val ordered = if (mirrorLayout) row.asReversed() else row
                        if (mirrorLayout) {
                            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                        ordered.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = { onShortcutClick(entry) },
                                        onLongClick = { onShortcutLongClick(entry) },
                                    )
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AsyncAppPackageIcon(
                                    packageName = entry.packageName,
                                    contentDescription = entry.label,
                                    sizeDp = 40,
                                    cornerRadiusDp = 20,
                                )
                                if (showLabels) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = entry.label,
                                        fontSize = 11.sp,
                                        color = primaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        if (!mirrorLayout) {
                            repeat(emptySlots) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeaderLine(
    title: String,
    textColor: Color,
    dividerColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(
            color = dividerColor,
            thickness = 0.5.dp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(
            color = dividerColor,
            thickness = 0.5.dp,
            modifier = Modifier.weight(1f),
        )
    }
}
