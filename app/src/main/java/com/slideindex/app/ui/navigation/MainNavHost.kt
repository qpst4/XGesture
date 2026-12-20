@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.slideindex.app.ui.navigation

import com.slideindex.app.ui.TriggerLayoutPreviewHost
import com.slideindex.app.ui.FocusedSideTriggerLayoutPreviewHost

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Alignment
import top.yukonga.miuix.kmp.blur.layerBackdrop
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import com.slideindex.app.ui.miuix.MiuixPageBackdropBox
import com.slideindex.app.ui.miuix.rememberMiuixBlurBackdrop
import com.slideindex.app.ui.search.SettingsSearchIndex
import com.slideindex.app.ui.search.settingsSearchBackStackChain
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import com.slideindex.app.MainActivity
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.link.LinkRulePrefill
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.settings.AppRootSettings
import com.slideindex.app.settings.HomeMainSettings
import com.slideindex.app.settings.BottomNavMode
import com.slideindex.app.settings.BottomNavStyle
import com.slideindex.app.settings.OverlaySettings
import com.slideindex.app.settings.usesBottomNavHaze
import com.slideindex.app.ui.FloatingBottomNavBar
import com.slideindex.app.ui.ClassicFloatingSideNavRailOverlay
import com.slideindex.app.ui.LocalMainNavContentStartInset
import com.slideindex.app.ui.classicFloatingSideNavRailSlotWidth
import com.slideindex.app.ui.mainNavClassicOverlayContentInsets
import com.slideindex.app.ui.mainNavMiuixRailContentInsets
import com.slideindex.app.ui.mainNavRailContentClip
import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.GlassRailContentStartInset
import com.slideindex.app.ui.LocalMainNavTitleAlpha
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import com.slideindex.app.ui.MainMiuixNavigationRail
import com.slideindex.app.ui.FreeWindowLayoutEditorSession
import com.slideindex.app.ui.MainBottomNavHorizontalPadding
import com.slideindex.app.ui.MainBottomNavOuterPadding
import com.slideindex.app.ui.mainAppPrefersNavigationRail
import com.slideindex.app.ui.mainAppRootBottomContentPadding
import androidx.compose.runtime.rememberCoroutineScope
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.slideindex.app.update.UpdateHost
import com.slideindex.app.update.UpdateViewModel
import com.slideindex.app.ui.OcrEnginePackMigrationHost
import com.slideindex.app.ui.OnboardingScreen
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.feedback.UserMessageBusCollector
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.ui.miuix.theme.toModuleThemeSettings
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 底栏显隐动画时长（与 NavDisplay 默认转场大致对齐）。 */
internal const val MainNavTransitionDurationMs = 400
/** 悬浮底栏（宽度 Compact，典型竖屏手机）Tab 切换 */
private const val MAIN_TAB_SWITCH_DURATION_BOTTOM_BAR_MS = 170
/** 侧栏（宽度 ≥ Medium，典型横屏 / 平板）Tab 切换 */
private const val MAIN_TAB_SWITCH_DURATION_RAIL_MS = 220
private val MainTabSwitchSlideOffset = 28.dp
private const val MainTabSwitchInactiveScale = 0.98f
private const val MainBottomNavHostFadeDurationMs = 150

private data class ActionDetailDeepLink(
    val type: GestureActionType,
    /** 微件组件详情需要具体组件；旧链接 / 其它动作为 null。 */
    val componentType: String?,
)

/** `xgesture://open/action?type=...` 被 [MainActivity] 转成的内部导航路由。 */
private fun actionDetailFromRoute(route: String?): ActionDetailDeepLink? {
    val raw = route
        ?.takeIf { it.startsWith(MainActivity.NAV_ROUTE_ACTION_DETAIL_PREFIX) }
        ?.removePrefix(MainActivity.NAV_ROUTE_ACTION_DETAIL_PREFIX)
        ?.takeIf { it.isNotBlank() }
        ?: return null
    val separator = raw.indexOf('|')
    val typeName = if (separator >= 0) raw.substring(0, separator) else raw
    val type = runCatching { GestureActionType.valueOf(typeName) }.getOrNull() ?: return null
    val componentType = if (separator < 0) {
        null
    } else {
        raw.substring(separator + 1)
            .takeIf { it.isNotBlank() }
            ?.let { android.net.Uri.decode(it) }
    }
    return ActionDetailDeepLink(type, componentType)
}

@Composable
fun MainNavHost(
    activity: MainActivity,
    deps: AppDependencies,
    permissionStates: NavPermissionStates,
    initialIntentAction: String? = null,
    initialNavRoute: String? = null,
    /** 选择器「规则」模式带过来的预填：直接落到规则编辑页。 */
    initialRulePrefill: LinkRulePrefill? = null,
    showUpdateFromIntent: Boolean = false,
    onNavRouteConsumed: () -> Unit = {},
    onRulePrefillConsumed: () -> Unit = {},
    onShowUpdateConsumed: () -> Unit = {},
) {
    val settingsSnapshot = remember(deps) { deps.settingsRepository.readSnapshot() }
    val rootSettings by deps.settingsRepository.appRootSettings.collectAsStateWithLifecycle(
        initialValue = AppRootSettings.from(settingsSnapshot),
    )
    val overlayUiSettings by deps.settingsRepository.overlaySettings.collectAsStateWithLifecycle(
        initialValue = OverlaySettings.from(settingsSnapshot),
    )
    val homeMainSettings by deps.settingsRepository.homeMainSettings.collectAsStateWithLifecycle(
        initialValue = HomeMainSettings.from(settingsSnapshot),
    )
    val deepLinkedAppNavKey = remember(initialNavRoute) {
        initialNavRoute
            ?.takeIf { it.startsWith(MainActivity.NAV_ROUTE_APP_NAV_KEY_PREFIX) }
            ?.removePrefix(MainActivity.NAV_ROUTE_APP_NAV_KEY_PREFIX)
            ?.let(AppNavRouteCodec::decode)
    }
    var savedBottomNavTab by rememberSaveable {
        val initialTab = when {
            // 消息中心已并入扩展 tab（二级页），深链先落扩展。
            initialIntentAction == MainActivity.ACTION_OPEN_NOTIFICATION_HISTORY -> {
                MainBottomNavDestination.Extension.name
            }
            initialNavRoute == MainActivity.NAV_ROUTE_EXTENSION_FREEZER ||
                initialNavRoute == MainActivity.NAV_ROUTE_EXTENSION_FREEZER_APPS ||
                initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX) == true ||
                initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX) == true -> {
                MainBottomNavDestination.Extension.name
            }
            initialRulePrefill != null -> MainBottomNavDestination.Extension.name
            initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_ACTION_DETAIL_PREFIX) == true -> {
                MainBottomNavDestination.Library.name
            }
            initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_COMPOSITE_PRESET_PREFIX) == true ||
                initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_ACTIVITY_SHORTCUT_EDIT_PREFIX) == true ||
                initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_MACRO_EDIT_PREFIX) == true -> {
                MainBottomNavDestination.Library.name
            }
            deepLinkedAppNavKey != null -> {
                SettingsSearchIndex.byKey[deepLinkedAppNavKey]?.tab?.name
                    ?: MainBottomNavDestination.Home.name
            }
            else -> MainBottomNavDestination.Home.name
        }
        mutableStateOf(initialTab)
    }

    val homeBackStack = rememberNavBackStack<AppNavKey>(AppNavKey.HomeMain)

    val shakeBackStack = rememberNavBackStack<AppNavKey>(AppNavKey.ShakeGestures)

    val deepLinkedAction = actionDetailFromRoute(initialNavRoute)
    // 库 tab 的根是四个入口的 hub；动作深链直接压在「内置动作」页上，返回即回动作目录。
    val libraryInitial = if (deepLinkedAction != null) {
        arrayOf(
            AppNavKey.LibraryHub,
            AppNavKey.ActionCenter,
            AppNavKey.ActionDetail(deepLinkedAction.type.name, deepLinkedAction.componentType),
        )
    } else {
        arrayOf(AppNavKey.LibraryHub)
    }
    val libraryBackStack = rememberNavBackStack<AppNavKey>(*libraryInitial)

    val extensionInitial = when {
        initialIntentAction == MainActivity.ACTION_OPEN_NOTIFICATION_HISTORY -> arrayOf(
            AppNavKey.ExtensionHub,
            AppNavKey.NotificationHub,
            AppNavKey.NotificationHistory,
        )
        initialRulePrefill != null -> arrayOf(
            AppNavKey.ExtensionHub,
            AppNavKey.LinkDispatchSettings,
            AppNavKey.LinkRules,
            AppNavKey.EditLinkRule(
                prefillUrl = initialRulePrefill.url,
                prefillPackage = initialRulePrefill.targetPackage,
                prefillLabel = initialRulePrefill.label,
            ),
        )
        initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX) == true -> {
            val raw = initialNavRoute.removePrefix(MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX)
            val parts = raw.split(':')
            val pageId = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val appWidgetId = parts.getOrNull(1)?.toIntOrNull() ?: 0
            arrayOf(
                AppNavKey.ExtensionHub,
                AppNavKey.WidgetPanel,
                AppNavKey.WidgetPanelItemEdit(pageId, appWidgetId),
            )
        }
        initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX) == true -> {
            val pageId = initialNavRoute.removePrefix(MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX)
                .toLongOrNull() ?: 0L
            arrayOf(
                AppNavKey.ExtensionHub,
                AppNavKey.WidgetPanel,
                AppNavKey.WidgetPanelEdit(pageId),
            )
        }
        initialNavRoute == MainActivity.NAV_ROUTE_EXTENSION_FREEZER_APPS -> {
            arrayOf(AppNavKey.ExtensionHub, AppNavKey.ExtensionFreezer, AppNavKey.ExtensionFreezerApps)
        }
        initialNavRoute == MainActivity.NAV_ROUTE_EXTENSION_FREEZER -> {
            arrayOf(AppNavKey.ExtensionHub, AppNavKey.ExtensionFreezer)
        }
        else -> arrayOf(AppNavKey.ExtensionHub)
    }
    val extensionBackStack = rememberNavBackStack<AppNavKey>(*extensionInitial)

    val backStacks = mapOf(
        MainBottomNavDestination.Home to homeBackStack,
        MainBottomNavDestination.Shake to shakeBackStack,
        MainBottomNavDestination.Library to libraryBackStack,
        MainBottomNavDestination.Extension to extensionBackStack,
    )
    var deferredTabSelection by remember { mutableStateOf<MainBottomNavDestination?>(null) }
    // 旧版本把这格存成 Notification（消息 tab）；升级后按库恢复，不让 valueOf 直接抛。
    val currentTab = runCatching { MainBottomNavDestination.valueOf(savedBottomNavTab) }
        .getOrElse {
            if (savedBottomNavTab == "Notification") {
                MainBottomNavDestination.Library
            } else {
                MainBottomNavDestination.Home
            }
        }
    val bottomNavSelectedTab = deferredTabSelection ?: currentTab
    val activeBackStack = backStacks[currentTab]!!
    var bottomNavReselectCounts by remember {
        mutableStateOf(MainBottomNavDestination.entries.associateWith { 0 })
    }
    val visitedTabs = remember {
        mutableStateSetOf(currentTab)
    }

    /**
     * 设置搜索的跨 tab 跳页：每个 tab 的 NavDisplay 只注册自己那批路由
     * （见 registerMainTabNavEntries），所以必须先切 tab 再把目标 key 压进它的栈；
     * 直接往当前栈压别 tab 的路由会让 miuix-nav 抛 `No entry … registered for`。
     *
     * 必须在这里（`backStacks`/`visitedTabs` 就绪之后、各 tab 容器之前）定义：每个 tab
     * 的 `MainNavContext` 是在 `MainTabNavStackSingle` 里各自 new 的，参数要一路透传下去，
     * 否则页面拿到的是 `MainNavContext` 的默认空实现，点了什么都不发生。
     */
    val navigateToSettingsPage: (MainBottomNavDestination, AppNavKey) -> Unit = remember {
        { tab: MainBottomNavDestination, key: AppNavKey ->
            val stack = backStacks.getValue(tab)
            visitedTabs.add(tab)
            // 首次合成的 tab 会走 deferred 路径；这里直接落定，底栏指示器才不会停在旧 tab。
            deferredTabSelection = null
            savedBottomNavTab = tab.name
            // 目标页已在栈里时用回退定位，否则会压出一个重复条目；不在栈里才 push。
            if (key in stack) {
                stack.navigateBackTo(key)
            } else {
                // 从搜索进来：把 parent 链补进返回栈，返回才会落在父页而不是 tab 根。
                val page = SettingsSearchIndex.byKey[key]
                val chain = page
                    ?.let { settingsSearchBackStackChain(it, SettingsSearchIndex.byKey) }
                    ?: listOf(key)
                val anchor = chain.indexOfLast { it in stack }
                if (anchor >= 0) {
                    stack.navigateBackTo(chain[anchor])
                } else if (tab.toRootNavKey() in stack) {
                    stack.navigateBackTo(tab.toRootNavKey())
                }
                chain.drop(anchor + 1).forEach { keyToPush -> stack.add(keyToPush) }
            }
        }
    }

    val floatingPointerAreaPreviewEnabledState = rememberSaveable { mutableStateOf(false) }
    val floatingPointerAreaPreviewEnabled by floatingPointerAreaPreviewEnabledState
    val shellPrefersNavigationRail = mainAppPrefersNavigationRail()
    // 小窗编辑态会主动转屏，而本导航壳在宽度跨断点时会在底栏/侧栏之间切换布局。
    // 编辑期间冻结外壳布局，避免转屏时外壳整体换结构带来的跳变与重建。
    val frozenShellPrefersNavigationRail = remember { mutableStateOf(shellPrefersNavigationRail) }
    LaunchedEffect(shellPrefersNavigationRail, FreeWindowLayoutEditorSession.isOpen) {
        if (!FreeWindowLayoutEditorSession.isOpen) {
            frozenShellPrefersNavigationRail.value = shellPrefersNavigationRail
        }
    }
    val prefersNavigationRail = if (FreeWindowLayoutEditorSession.isOpen) {
        frozenShellPrefersNavigationRail.value
    } else {
        shellPrefersNavigationRail
    }
    val bottomNavStyle = BottomNavStyle.fromId(overlayUiSettings.bottomNavStyleId)
    val currentKey = activeBackStack.currentAppNavKey() ?: currentTab.toRootNavKey()
    val isRootDestination = currentKey.isRootDestination()
    val showSideNavRail = prefersNavigationRail
    // 宽屏玻璃侧栏的展开状态：放在布局分支**之外**，横竖屏切换（Activity 重建）时由
    // rememberSaveable 恢复上次的展开/收起，不会每次横屏都退回默认值（对齐 Mishka）。
    val glassRailState = rememberGlassNavigationRailState(
        initialExpanded = overlayUiSettings.bottomNavRailExpanded,
    )
    // ???????:??/????????,???????????(Mishka ? NAV_RAIL_EXPANDED)?
    LaunchedEffect(glassRailState.expanded) {
        deps.settingsRepository.setBottomNavRailExpanded(glassRailState.expanded)
    }
    val showClassicSideNavRail = showSideNavRail && bottomNavStyle == BottomNavStyle.CLASSIC
    val showMiuixSideNavRail = showSideNavRail &&
        (bottomNavStyle == BottomNavStyle.LIQUID_GLASS || bottomNavStyle == BottomNavStyle.FLOATING_NAV)
    val useLiquidGlassBottomNav = bottomNavStyle == BottomNavStyle.LIQUID_GLASS && !showSideNavRail
    val useFloatingNavBottomNav = bottomNavStyle == BottomNavStyle.FLOATING_NAV && !showSideNavRail
    val usePagerBottomNav = useLiquidGlassBottomNav || useFloatingNavBottomNav
    val effectiveBottomNavStyle = when {
        useLiquidGlassBottomNav -> BottomNavStyle.LIQUID_GLASS
        useFloatingNavBottomNav -> BottomNavStyle.FLOATING_NAV
        else -> BottomNavStyle.CLASSIC
    }
    val showBottomNavLabels = BottomNavMode.fromId(
        overlayUiSettings.bottomNavModeId,
    ).showLabels
    // pager 风格的底栏是 Scaffold.bottomBar，真实高度由它量出来再回传（见 MainTabPagerHost）：
    // miuix 玻璃底栏会随字号长高、Mishka 液态玻璃在 label 显隐时会换高度，写死常量必然有一头不对。
    // 实测值优先；未测量到（首帧 / 非 pager 样式）才退回常量表。
    var pagerBottomBarClearance by remember { mutableStateOf<Dp?>(null) }
    val fallbackBottomContentPadding = mainAppRootBottomContentPadding(
        prefersNavigationRail = showSideNavRail,
        isRootDestination = isRootDestination,
        bottomNavStyle = effectiveBottomNavStyle,
        showBottomNavLabels = showBottomNavLabels,
    )
    val rootBottomContentPadding = if (usePagerBottomNav && isRootDestination) {
        pagerBottomBarClearance ?: fallbackBottomContentPadding
    } else {
        fallbackBottomContentPadding
    }
    // 宿主 FAB 槽：当前 tab 页面写入，持有底栏的 Scaffold 渲染（miuix 的 FAB 必须与 bottomBar 同层）。
    val mainTabFab = remember { mutableStateOf<MainTabFabSpec?>(null) }

    SideEffect {
        // 选择器「规则」模式：落扩展 tab，栈压到规则编辑页（带预填），返回即回规则列表。
        if (initialRulePrefill != null) {
            val extensionTab = MainBottomNavDestination.Extension.name
            if (savedBottomNavTab != extensionTab) {
                savedBottomNavTab = extensionTab
            }
            val target = AppNavKey.EditLinkRule(
                prefillUrl = initialRulePrefill.url,
                prefillPackage = initialRulePrefill.targetPackage,
                prefillLabel = initialRulePrefill.label,
            )
            if (extensionBackStack.lastOrNull() != target) {
                extensionBackStack.clear()
                extensionBackStack.add(AppNavKey.ExtensionHub)
                extensionBackStack.add(AppNavKey.LinkDispatchSettings)
                extensionBackStack.add(AppNavKey.LinkRules)
                extensionBackStack.add(target)
            }
            onRulePrefillConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_ACTION_DETAIL_PREFIX) == true) {
            val libraryTab = MainBottomNavDestination.Library.name
            if (savedBottomNavTab != libraryTab) {
                savedBottomNavTab = libraryTab
            }
            if (deepLinkedAction != null) {
                val target = AppNavKey.ActionDetail(deepLinkedAction.type.name, deepLinkedAction.componentType)
                if (libraryBackStack.lastOrNull() != target) {
                    libraryBackStack.clear()
                    libraryBackStack.add(AppNavKey.LibraryHub)
                    libraryBackStack.add(AppNavKey.ActionCenter)
                    libraryBackStack.add(target)
                }
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_COMPONENT_DETAIL_PREFIX) == true) {
            val componentType = initialNavRoute.removePrefix(MainActivity.NAV_ROUTE_COMPONENT_DETAIL_PREFIX)
            val extensionTab = MainBottomNavDestination.Extension.name
            if (savedBottomNavTab != extensionTab) {
                savedBottomNavTab = extensionTab
            }
            val target = AppNavKey.BuiltinComponentDetail(componentType)
            if (extensionBackStack.lastOrNull() != target) {
                extensionBackStack.clear()
                extensionBackStack.add(AppNavKey.ExtensionHub)
                extensionBackStack.add(target)
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX) == true) {
            val raw = initialNavRoute.removePrefix(MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX)
            val parts = raw.split(':')
            val pageId = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val appWidgetId = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val extensionTab = MainBottomNavDestination.Extension.name
            if (savedBottomNavTab != extensionTab) {
                savedBottomNavTab = extensionTab
            }
            val target = AppNavKey.WidgetPanelItemEdit(pageId, appWidgetId)
            if (extensionBackStack.lastOrNull() != target) {
                extensionBackStack.clear()
                extensionBackStack.add(AppNavKey.ExtensionHub)
                extensionBackStack.add(AppNavKey.WidgetPanel)
                extensionBackStack.add(target)
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX) == true) {
            val pageId = initialNavRoute.removePrefix(MainActivity.NAV_ROUTE_WIDGET_PANEL_EDIT_PREFIX)
                .toLongOrNull() ?: 0L
            val extensionTab = MainBottomNavDestination.Extension.name
            if (savedBottomNavTab != extensionTab) {
                savedBottomNavTab = extensionTab
            }
            val target = AppNavKey.WidgetPanelEdit(pageId)
            if (extensionBackStack.lastOrNull() != target) {
                extensionBackStack.clear()
                extensionBackStack.add(AppNavKey.ExtensionHub)
                extensionBackStack.add(AppNavKey.WidgetPanel)
                extensionBackStack.add(target)
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_COMPOSITE_PRESET_PREFIX) == true) {
            val presetId = initialNavRoute
                .removePrefix(MainActivity.NAV_ROUTE_COMPOSITE_PRESET_PREFIX)
                .trim()
            if (presetId.isNotEmpty()) {
                val libraryTab = MainBottomNavDestination.Library.name
                if (savedBottomNavTab != libraryTab) savedBottomNavTab = libraryTab
                val target = AppNavKey.CompositePresetEditor(presetId)
                if (libraryBackStack.lastOrNull() != target) {
                    libraryBackStack.clear()
                    libraryBackStack.add(AppNavKey.LibraryHub)
                    libraryBackStack.add(AppNavKey.ExtensionCompositePresets)
                    libraryBackStack.add(target)
                }
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_ACTIVITY_SHORTCUT_EDIT_PREFIX) == true) {
            val shortcutId = initialNavRoute
                .removePrefix(MainActivity.NAV_ROUTE_ACTIVITY_SHORTCUT_EDIT_PREFIX)
                .trim()
            if (shortcutId.isNotEmpty()) {
                val libraryTab = MainBottomNavDestination.Library.name
                if (savedBottomNavTab != libraryTab) savedBottomNavTab = libraryTab
                val target = AppNavKey.ActivityShortcutEdit(shortcutId)
                if (libraryBackStack.lastOrNull() != target) {
                    libraryBackStack.clear()
                    libraryBackStack.add(AppNavKey.LibraryHub)
                    libraryBackStack.add(AppNavKey.LibraryDirectLinks)
                    libraryBackStack.add(target)
                }
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_MACRO_EDIT_PREFIX) == true) {
            val macroId = initialNavRoute
                .removePrefix(MainActivity.NAV_ROUTE_MACRO_EDIT_PREFIX)
                .trim()
            if (macroId.isNotEmpty()) {
                val libraryTab = MainBottomNavDestination.Library.name
                if (savedBottomNavTab != libraryTab) savedBottomNavTab = libraryTab
                val target = AppNavKey.MacroEdit(macroId)
                if (libraryBackStack.lastOrNull() != target) {
                    libraryBackStack.clear()
                    libraryBackStack.add(AppNavKey.LibraryHub)
                    libraryBackStack.add(AppNavKey.MacroList)
                    libraryBackStack.add(target)
                }
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        if (initialNavRoute?.startsWith(MainActivity.NAV_ROUTE_APP_NAV_KEY_PREFIX) == true) {
            val target = deepLinkedAppNavKey
            val page = target?.let { SettingsSearchIndex.byKey[it] }
            if (target != null && page != null) {
                navigateToSettingsPage(page.tab, target)
            }
            onNavRouteConsumed()
            return@SideEffect
        }
        when (initialNavRoute) {
            MainActivity.NAV_ROUTE_EXTENSION_FREEZER -> {
                val extensionTab = MainBottomNavDestination.Extension.name
                if (savedBottomNavTab != extensionTab) {
                    savedBottomNavTab = extensionTab
                }
                if (extensionBackStack.lastOrNull() != AppNavKey.ExtensionFreezer) {
                    extensionBackStack.clear()
                    extensionBackStack.add(AppNavKey.ExtensionHub)
                    extensionBackStack.add(AppNavKey.ExtensionFreezer)
                }
                onNavRouteConsumed()
            }
            MainActivity.NAV_ROUTE_EXTENSION_FREEZER_APPS -> {
                val extensionTab = MainBottomNavDestination.Extension.name
                if (savedBottomNavTab != extensionTab) {
                    savedBottomNavTab = extensionTab
                }
                if (extensionBackStack.lastOrNull() != AppNavKey.ExtensionFreezerApps) {
                    extensionBackStack.clear()
                    extensionBackStack.add(AppNavKey.ExtensionHub)
                    extensionBackStack.add(AppNavKey.ExtensionFreezer)
                    extensionBackStack.add(AppNavKey.ExtensionFreezerApps)
                }
                onNavRouteConsumed()
            }
            MainActivity.NAV_ROUTE_TODO -> {
                val extensionTab = MainBottomNavDestination.Extension.name
                if (savedBottomNavTab != extensionTab) {
                    savedBottomNavTab = extensionTab
                }
                if (extensionBackStack.lastOrNull() != AppNavKey.TodoReminders) {
                    extensionBackStack.clear()
                    extensionBackStack.add(AppNavKey.ExtensionHub)
                    extensionBackStack.add(AppNavKey.TodoReminders)
                }
                onNavRouteConsumed()
            }
        }
    }

    LaunchedEffect(initialIntentAction, initialNavRoute) {
        if (initialIntentAction == MainActivity.ACTION_OPEN_NOTIFICATION_HISTORY) {
            // 消息中心现在是扩展 tab 下的二级页：栈底必须是 ExtensionHub，返回才有落点。
            savedBottomNavTab = MainBottomNavDestination.Extension.name
            if (extensionBackStack.lastOrNull() != AppNavKey.NotificationHistory) {
                extensionBackStack.clear()
                extensionBackStack.add(AppNavKey.ExtensionHub)
                extensionBackStack.add(AppNavKey.NotificationHub)
                extensionBackStack.add(AppNavKey.NotificationHistory)
            }
        }
    }

    LaunchedEffect(rootSettings.hideFromRecents) {
        activity.applyHideFromRecents(rootSettings.hideFromRecents)
    }

    // §0.16.26：这里**不再按设置写 flag**，而且这个 flag 现在只有**设置页开关**那一处会写
    // （恒定 `true` + 重建）—— 冷启动一个字都不写，只靠 manifest 的
    // `android:enableOnBackInvokedCallback="true"`，这是通用做法（单一事实来源、没有时序竞争）。
    // 曾经按用户设置写，而默认值就是 false：那会让系统退回"兼容注入 KEYCODE_BACK"，那条注入路
    // 在魅族 21 / Android 16 上到不了 Activity 的返回分发器 → 边缘手势返回彻底失效。
    //
    // §0.16.26 残留（真机日志）：每次成功返回之后，navigationevent 会把注册在窗口上的**动画回调注销**，
    // 窗口于是退到 ViewRootImpl 的 compat 兜底（`mPriority=-1, mIsAnimationCallback=false`）—— 而那个
    // 兜底在这台 ROM 上是坏的，"空档期"内的手势既不跟手也不返回。注销的判据是 `hasEnabledHandlers`：
    // 本仓库的返回 handler 全是按页面条件挂的，根页时一个都不在 ⇒ 空档。
    //
    // 这里挂一个**永远 enabled 的兜底 handler** 占住那个判据（默认 priority = PRIORITY_OVERLAY = 0，
    // 系统的"退出 App"兜底是 PRIORITY_DEFAULT = 1，所以只要本 handler 在，系统兜底不会被直接调）。
    // ⚠️ 因此它**必须自己复刻根页的退出行为**，否则"主页按返回退不出 App"就是回归：
    //   - 当前是根页（栈深 1）→ `finish()`，与系统原本的兜底等价；
    //   - 子页 → 什么都不做，交给该页真正的返回 handler（它们同级但先注册，优先接）。
    val rootBackFallbackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = rootBackFallbackState,
        isBackEnabled = true,
        onBackCompleted = {
            if (isRootDestination) activity.finish()
        },
    )

    val permissions = permissionStates.collect()

    LaunchedEffect(currentKey, permissions.accessibilityGranted, floatingPointerAreaPreviewEnabled) {
        if (currentKey == AppNavKey.FloatingPointer &&
            permissions.accessibilityGranted &&
            floatingPointerAreaPreviewEnabled
        ) {
            // 预览窗口由无障碍服务所在的进程创建：跟手位置来自边缘触摸事件。
            activity.overlayServiceController.setFloatingPointerAreaPreview(true)
        } else {
            activity.overlayServiceController.setFloatingPointerAreaPreview(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose { activity.overlayServiceController.setFloatingPointerAreaPreview(false) }
    }

    val coroutineScope = rememberCoroutineScope()
    if (!rootSettings.onboardingCompleted) {
        CompositionLocalProvider(LocalAppDependencies provides deps) {
            ModuleTheme(settings = overlayUiSettings.toModuleThemeSettings()) {
                OnboardingScreen(
                    permissions = permissions,
                    settingsRepository = deps.settingsRepository,
                    // 引导里把"真实触钮"亮到屏幕上：只写文字，用户不知道触钮在屏幕哪一段。
                    onPreviewTriggerBar = { active ->
                        if (active) {
                            activity.overlayServiceController.startLayoutPreview(
                                com.slideindex.app.overlay.LayoutPreviewContent.TRIGGER_ONLY,
                            )
                        } else {
                            activity.overlayServiceController.stopLayoutPreview()
                        }
                    },
                    onRequestOverlay = {
                        activity.startActivity(PermissionHelper.overlaySettingsIntent(activity))
                    },
                    onRequestAccessibility = {
                        activity.startActivity(PermissionHelper.accessibilitySettingsIntent())
                    },
                    onRequestNotification = {
                        activity.requestNotificationPermission()
                    },
                    onComplete = {
                        coroutineScope.launch {
                            deps.settingsRepository.setOnboardingCompleted(true)
                            deps.applicationScope.launch(Dispatchers.IO) {
                                deps.appRepository.loadApps()
                                com.slideindex.app.widget.WidgetCatalog.preload(activity.applicationContext)
                            }
                        }
                    },
                )
            }
        }
        return
    }

    val snackbarHostState = remember { SnackbarHostState() }
    // 消息桥接只留一份，渲染位置随底栏样式换宿主（见下方 snackbarHost 分支）。
    UserMessageBusCollector(
        userMessageBus = deps.userMessageBus,
        snackbarHostState = snackbarHostState,
    )
    val updateViewModel: UpdateViewModel = hiltViewModel(activity)
    // pager 样式的 snackbar 由 Scaffold 的 snackbarHost 槽摆位（miuix 按底栏实测高度算，gap 为 0），
    // 这里的 padding 只服务 CLASSIC / 侧栏这类浮层底栏。
    val snackbarBottomPadding = when {
        showSideNavRail -> MainBottomNavOuterPadding
        isRootDestination -> rootBottomContentPadding + MainBottomNavOuterPadding
        else -> 16.dp
    }
    CompositionLocalProvider(LocalAppDependencies provides deps) {
        ModuleTheme(settings = overlayUiSettings.toModuleThemeSettings()) {
            val hazeState = remember { HazeState() }
            val bottomNavUsesHaze = overlayUiSettings.usesBottomNavHaze()
            var bottomNavBlurPreviewRadiusDp by remember { mutableStateOf<Float?>(null) }
            val bottomNavBlurRadiusDp = bottomNavBlurPreviewRadiusDp
                ?: overlayUiSettings.bottomNavBlurRadiusDp
            val onBottomNavBlurPreviewChange: (Float) -> Unit = { value ->
                bottomNavBlurPreviewRadiusDp = value
            }
            val onBottomNavBlurPreviewStop: () -> Unit = {
                bottomNavBlurPreviewRadiusDp = null
            }
            LaunchedEffect(Unit) {
                awaitFrame()
                MainBottomNavDestination.entries.forEach { destination ->
                    if (destination !in visitedTabs) {
                        visitedTabs.add(destination)
                        awaitFrame()
                    }
                }
            }
            LaunchedEffect(deferredTabSelection) {
                val tab = deferredTabSelection ?: return@LaunchedEffect
                awaitFrame()
                if (deferredTabSelection == tab) {
                    savedBottomNavTab = tab.name
                    deferredTabSelection = null
                }
            }
            val onTabSelected: (MainBottomNavDestination) -> Unit = { tab ->
                if (tab == bottomNavSelectedTab) {
                    bottomNavReselectCounts = bottomNavReselectCounts +
                        (tab to bottomNavReselectCounts.getValue(tab) + 1)
                } else {
                    val firstComposition = tab !in visitedTabs
                    visitedTabs.add(tab)
                    if (firstComposition) {
                        deferredTabSelection = tab
                    } else {
                        deferredTabSelection = null
                        savedBottomNavTab = tab.name
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                val navContentModifier = Modifier.fillMaxSize()
                var lastPagerStyle by remember { mutableStateOf(BottomNavStyle.LIQUID_GLASS) }
                val activePagerStyle = if (useFloatingNavBottomNav) {
                    BottomNavStyle.FLOATING_NAV
                } else {
                    BottomNavStyle.LIQUID_GLASS
                }
                if (usePagerBottomNav) {
                    lastPagerStyle = activePagerStyle
                }
                val pagerStyle = if (usePagerBottomNav) activePagerStyle else lastPagerStyle
                val saveableStateHolder = rememberSaveableStateHolder()
                val mainTabNavContent: @Composable () -> Unit = {
                    Crossfade(
                        targetState = usePagerBottomNav,
                        animationSpec = tween(durationMillis = MainBottomNavHostFadeDurationMs),
                        label = "bottomNavHostFade",
                    ) { usePager ->
                        if (usePager) {
                            saveableStateHolder.SaveableStateProvider("pager") {
                                MainTabPagerHost(
                                    bottomNavStyle = pagerStyle,
                                    currentTab = currentTab,
                                    mainTabFab = mainTabFab,
                                    visitedTabs = visitedTabs,
                                    backStacks = backStacks,
                                    activity = activity,
                                    deps = deps,
                                    permissionStates = permissionStates,
                                    swipeDismissEnabled = homeMainSettings.swipeDismissEnabled,
                                    pageTransitionStyleId = homeMainSettings.pageTransitionStyleId,
                                    floatingPointerAreaPreviewEnabledState = floatingPointerAreaPreviewEnabledState,
                                    onBottomBarClearanceChange = { pagerBottomBarClearance = it },
                                    snackbarHost = { SnackbarHost(state = snackbarHostState) },
                                    navigateToSettingsPage = navigateToSettingsPage,
                                    bottomNavReselectCounts = bottomNavReselectCounts,
                                    hazeState = hazeState,
                                    bottomNavUsesHaze = bottomNavUsesHaze,
                                    bottomNavBlurRadiusDp = bottomNavBlurRadiusDp,
                                    showBottomNavLabels = showBottomNavLabels,
                                    isRootDestination = isRootDestination,
                                    onBottomNavBlurPreviewChange = onBottomNavBlurPreviewChange,
                                    onBottomNavBlurPreviewStop = onBottomNavBlurPreviewStop,
                                    onTabCommitted = { tab ->
                                        deferredTabSelection = null
                                        savedBottomNavTab = tab.name
                                    },
                                    onTabReselected = { tab ->
                                        bottomNavReselectCounts = bottomNavReselectCounts +
                                            (tab to bottomNavReselectCounts.getValue(tab) + 1)
                                    },
                                )
                            }
                        } else {
                            saveableStateHolder.SaveableStateProvider("stacks") {
                                MainTabNavStacks(
                                    navigateToSettingsPage = navigateToSettingsPage,
                                    currentTab = currentTab,
                                    mainTabFab = mainTabFab,
                                    visitedTabs = visitedTabs,
                                    backStacks = backStacks,
                                    activity = activity,
                                    deps = deps,
                                    permissionStates = permissionStates,
                                    swipeDismissEnabled = homeMainSettings.swipeDismissEnabled,
                                    pageTransitionStyleId = homeMainSettings.pageTransitionStyleId,
                                    floatingPointerAreaPreviewEnabledState = floatingPointerAreaPreviewEnabledState,
                                    rootBottomContentPadding = rootBottomContentPadding,
                                    bottomNavReselectCounts = bottomNavReselectCounts,
                                    hazeState = hazeState,
                                    bottomNavUsesHaze = bottomNavUsesHaze,
                                    onBottomNavBlurPreviewChange = onBottomNavBlurPreviewChange,
                                    onBottomNavBlurPreviewStop = onBottomNavBlurPreviewStop,
                                )
                            }
                        }
                    }
                }
                if (showSideNavRail) {
                    when {
                        showClassicSideNavRail -> {
                            val classicRailInset = classicFloatingSideNavRailSlotWidth(
                                showLabels = showBottomNavLabels,
                            )
                            Box(modifier = Modifier.fillMaxSize()) {
                                CompositionLocalProvider(
                                    LocalMainNavContentStartInset provides { classicRailInset },
                                ) {
                                    Box(
                                        modifier = navContentModifier
                                            .fillMaxSize()
                                            .mainNavClassicOverlayContentInsets()
                                            .mainNavRailContentClip(),
                                    ) {
                                        mainTabNavContent()
                                    }
                                }
                                ClassicFloatingSideNavRailOverlay(
                                    hazeState = hazeState,
                                    glassEnabled = bottomNavUsesHaze,
                                    selected = bottomNavSelectedTab,
                                    blurRadiusDp = bottomNavBlurRadiusDp,
                                    showLabels = showBottomNavLabels,
                                    onDestinationSelected = onTabSelected,
                                    modifier = Modifier.align(Alignment.CenterStart),
                                )
                                if (currentKey == AppNavKey.LibraryDirectLinks) {
                                    MainTabFab(
                                        state = mainTabFab,
                                        backdrop = null,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .navigationBarsPadding()
                                            .padding(24.dp),
                                    )
                                }
                            }
                        }
                        showMiuixSideNavRail -> {
                            // 玻璃侧栏：浮在内容之上（Mishka §4.1 层级：内容 → 侧栏 → TopLayerHost）。
                            // 内容单独录进 railBackdrop 供侧栏采样，侧栏本身不进录制，避免自采样。
                            val railBackdrop = rememberMiuixBlurBackdrop()
                            // 结构对齐 miuix 官方示例 / Mishka：外层铺不透明底 + 裁剪，
                            // 内容只有一层 layerBackdrop，侧栏作为它的兄弟节点画在层外。
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MiuixTheme.colorScheme.surface)
                                    .clipToBounds(),
                            ) {
                                Box(
                                    modifier = navContentModifier
                                        .fillMaxSize()
                                        .then(railBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier),
                                ) {
                                    CompositionLocalProvider(
                                        LocalMainNavContentStartInset provides
                                            { GlassRailContentStartInset * glassRailState.progress },
                                        LocalMainNavTitleAlpha provides { glassRailState.progress },
                                        // 整页那层录制只在手机分支用；宽屏下弹层/菜单复用这层内容背板。
                                        LocalMiuixPageBackdrop provides railBackdrop,
                                    ) {
                                        mainTabNavContent()
                                    }
                                }
                                MainMiuixNavigationRail(
                                    selected = bottomNavSelectedTab,
                                    onDestinationSelected = onTabSelected,
                                    backdrop = railBackdrop,
                                    state = glassRailState,
                                    modifier = Modifier.align(Alignment.TopStart),
                                )
                                if (currentKey == AppNavKey.LibraryDirectLinks) {
                                    MainTabFab(
                                        state = mainTabFab,
                                        backdrop = railBackdrop,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .navigationBarsPadding()
                                            .padding(24.dp),
                                    )
                                }
                            }
                        }
                    }
                } else if (usePagerBottomNav) {
                    MiuixPageBackdropBox {
                        Box(modifier = navContentModifier) {
                            mainTabNavContent()
                        }
                    }
                } else {
                    // CLASSIC：底栏交给宿主 Scaffold 的 bottomBar，FAB 才会按 miuix 规则落在
                    // 栏上方 12dp。整页采样层只录内容区——底栏/FAB 在 Scaffold 槽里，不进录制，
                    // 避免玻璃 FAB 自采样。
                    val classicPageBackdrop = rememberMiuixBlurBackdrop()
                    CompositionLocalProvider(LocalMiuixPageBackdrop provides classicPageBackdrop) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            bottomBar = {
                                if (isRootDestination) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .navigationBarsPadding()
                                            .padding(horizontal = MainBottomNavHorizontalPadding)
                                            .padding(bottom = MainBottomNavOuterPadding),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        FloatingBottomNavBar(
                                            hazeState = hazeState,
                                            glassEnabled = bottomNavUsesHaze,
                                            selected = bottomNavSelectedTab,
                                            blurRadiusDp = bottomNavBlurRadiusDp,
                                            showLabels = showBottomNavLabels,
                                            onDestinationSelected = onTabSelected,
                                        )
                                    }
                                }
                            },
                            floatingActionButton = {
                                if (currentKey == AppNavKey.LibraryDirectLinks) {
                                    MainTabFab(state = mainTabFab, backdrop = classicPageBackdrop)
                                }
                            },
                        ) { _ ->
                            Box(
                                modifier = navContentModifier
                                    .then(classicPageBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier),
                            ) {
                                mainTabNavContent()
                            }
                        }
                    }
                }
                if (!usePagerBottomNav) {
                    // pager 样式的由 MainTabPagerHost 的 Scaffold.snackbarHost 槽摆放，这里只兜住
                    // CLASSIC / 侧栏：它们没有 Scaffold bottomBar，只能手算避让。
                    SnackbarHost(
                        state = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = snackbarBottomPadding),
                    )
                }
                val globalNavContext = remember(
                    activeBackStack,
                    rootBottomContentPadding,
                    bottomNavReselectCounts[currentTab],
                ) {
                    MainNavContext(
                        activity = activity,
                        deps = deps,
                        backStack = activeBackStack,
                        permissionStates = permissionStates,
                        floatingPointerAreaPreviewEnabledState = floatingPointerAreaPreviewEnabledState,
                        rootBottomContentPadding = rootBottomContentPadding,
                        mainTabFab = mainTabFab,
                        bottomNavReselectCount = bottomNavReselectCounts[currentTab] ?: 0,
                        navigateToSettingsPage = navigateToSettingsPage,
                    )
                }
                UpdateHost(
                    viewModel = updateViewModel,
                    entryIntentAction = initialIntentAction,
                    showUpdateFromIntent = showUpdateFromIntent,
                    onShowUpdateConsumed = onShowUpdateConsumed,
                )
                OcrEnginePackMigrationHost(
                    onOpenNativeEnginePacks = {
                        savedBottomNavTab = MainBottomNavDestination.Extension.name
                        visitedTabs.add(MainBottomNavDestination.Extension)
                        extensionBackStack.clear()
                        extensionBackStack.add(AppNavKey.ExtensionHub)
                        extensionBackStack.add(AppNavKey.NativeEnginePacks)
                    },
                )
            }
        }
    }
}

@Composable
private fun MainTabNavStacks(
    navigateToSettingsPage: (MainBottomNavDestination, AppNavKey) -> Unit,
    currentTab: MainBottomNavDestination,
    mainTabFab: MutableState<MainTabFabSpec?>,
    visitedTabs: SnapshotStateSet<MainBottomNavDestination>,
    backStacks: Map<MainBottomNavDestination, NavBackStack>,
    activity: MainActivity,
    deps: AppDependencies,
    permissionStates: NavPermissionStates,
    swipeDismissEnabled: Boolean,
    pageTransitionStyleId: Int,
    floatingPointerAreaPreviewEnabledState: MutableState<Boolean>,
    rootBottomContentPadding: Dp,
    bottomNavReselectCounts: Map<MainBottomNavDestination, Int>,
    hazeState: HazeState,
    bottomNavUsesHaze: Boolean,
    onBottomNavBlurPreviewChange: (Float) -> Unit,
    onBottomNavBlurPreviewStop: () -> Unit,
) {
    val slideDistancePx = with(LocalDensity.current) { MainTabSwitchSlideOffset.toPx() }
    val currentTabIndex = currentTab.ordinal
    val tabSwitchAxisVertical = mainAppPrefersNavigationRail()
    val tabSwitchAnimationSpec = remember(tabSwitchAxisVertical) {
        val durationMs = if (tabSwitchAxisVertical) {
            MAIN_TAB_SWITCH_DURATION_RAIL_MS
        } else {
            MAIN_TAB_SWITCH_DURATION_BOTTOM_BAR_MS
        }
        tween<Float>(durationMillis = durationMs, easing = FastOutSlowInEasing)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .then(
                if (bottomNavUsesHaze) {
                    Modifier.hazeSource(state = hazeState)
                } else {
                    Modifier
                },
            ),
    ) {
        MainBottomNavDestination.entries.forEach { destination ->
            if (destination !in visitedTabs) return@forEach
            val stack = backStacks[destination]!!
            val isActive = destination == currentTab
            val targetAlpha = if (isActive) 1f else 0f
            val targetTranslationX = if (tabSwitchAxisVertical || isActive) {
                0f
            } else {
                when {
                    destination.ordinal < currentTabIndex -> -slideDistancePx
                    destination.ordinal > currentTabIndex -> slideDistancePx
                    else -> 0f
                }
            }
            val targetTranslationY = if (!tabSwitchAxisVertical || isActive) {
                0f
            } else {
                when {
                    destination.ordinal < currentTabIndex -> -slideDistancePx
                    destination.ordinal > currentTabIndex -> slideDistancePx
                    else -> 0f
                }
            }
            val targetScale = if (isActive) 1f else MainTabSwitchInactiveScale
            val tabAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tabSwitchAnimationSpec,
                label = "mainTabAlpha-${destination.name}",
            )
            val tabTranslationX by animateFloatAsState(
                targetValue = targetTranslationX,
                animationSpec = tabSwitchAnimationSpec,
                label = "mainTabTranslationX-${destination.name}",
            )
            val tabTranslationY by animateFloatAsState(
                targetValue = targetTranslationY,
                animationSpec = tabSwitchAnimationSpec,
                label = "mainTabTranslationY-${destination.name}",
            )
            val tabScale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = tabSwitchAnimationSpec,
                label = "mainTabScale-${destination.name}",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isActive) 1f else 0f)
                    .graphicsLayer {
                        alpha = tabAlpha
                        translationX = tabTranslationX
                        translationY = tabTranslationY
                        scaleX = tabScale
                        scaleY = tabScale
                    },
            ) {
                MainTabNavStackSingle(
                    navigateToSettingsPage = navigateToSettingsPage,
                    destination = destination,
                    backStack = stack,
                    activity = activity,
                    deps = deps,
                    permissionStates = permissionStates,
                    swipeDismissEnabled = swipeDismissEnabled,
                    pageTransitionStyleId = pageTransitionStyleId,
                    floatingPointerAreaPreviewEnabledState = floatingPointerAreaPreviewEnabledState,
                    rootBottomContentPadding = rootBottomContentPadding,
                    mainTabFab = mainTabFab,
                    bottomNavReselectCount = bottomNavReselectCounts[destination] ?: 0,
                    hazeState = null,
                    bottomNavUsesHaze = bottomNavUsesHaze,
                    isActiveForHaze = isActive,
                    onBottomNavBlurPreviewChange = onBottomNavBlurPreviewChange,
                    onBottomNavBlurPreviewStop = onBottomNavBlurPreviewStop,
                )
            }
        }
    }
}

@Composable
internal fun MainTabNavStackSingle(
    navigateToSettingsPage: (MainBottomNavDestination, AppNavKey) -> Unit,
    destination: MainBottomNavDestination,
    backStack: NavBackStack,
    activity: MainActivity,
    deps: AppDependencies,
    permissionStates: NavPermissionStates,
    swipeDismissEnabled: Boolean,
    pageTransitionStyleId: Int,
    floatingPointerAreaPreviewEnabledState: MutableState<Boolean>,
    rootBottomContentPadding: Dp,
    mainTabFab: MutableState<MainTabFabSpec?>,
    bottomNavReselectCount: Int,
    hazeState: HazeState?,
    bottomNavUsesHaze: Boolean,
    isActiveForHaze: Boolean = true,
    onBottomNavBlurPreviewChange: (Float) -> Unit,
    onBottomNavBlurPreviewStop: () -> Unit,
) {
    val tabNavContext = remember(
        destination,
        backStack,
        rootBottomContentPadding,
        mainTabFab,
        bottomNavReselectCount,
        navigateToSettingsPage,
    ) {
        MainNavContext(
            activity = activity,
            deps = deps,
            backStack = backStack,
            permissionStates = permissionStates,
            floatingPointerAreaPreviewEnabledState = floatingPointerAreaPreviewEnabledState,
            rootBottomContentPadding = rootBottomContentPadding,
            mainTabFab = mainTabFab,
            bottomNavReselectCount = bottomNavReselectCount,
            onBottomNavBlurPreviewChange = onBottomNavBlurPreviewChange,
            onBottomNavBlurPreviewStop = onBottomNavBlurPreviewStop,
            navigateToSettingsPage = navigateToSettingsPage,
        )
    }
    val swipeBackDirection = when (LocalLayoutDirection.current) {
        LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
        else -> NavSwipeDirection.LeftToRight
    }
    val swipeDismiss = if (swipeDismissEnabled) swipeBackDirection else null
    // 转场样式随设置切换；四种底栏/侧栏形态共用同一个 NavDisplay，所以只在这里解析一次。
    val pageTransition = rememberPageTransitionSpec(pageTransitionStyleId)
    val registerEntries = remember(destination, tabNavContext, swipeDismiss) {
        mainTabNavEntryProvider(swipeDismiss, destination, tabNavContext)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .mainNavRailContentClip()
            .then(
                if (hazeState != null && bottomNavUsesHaze && isActiveForHaze) {
                    Modifier.hazeSource(state = hazeState)
                } else {
                    Modifier
                },
            ),
    ) {
        val currentRoute = backStack.currentAppNavKey()
        val triggerPreviewRoute = when (currentRoute) {
            AppNavKey.HomeTriggerCollection,
            AppNavKey.HomeTriggerCollectionLandscape,
            is AppNavKey.HomeGestureAppProfileDetail,
            is AppNavKey.HomeSideGestures,
            is AppNavKey.HomeSideGesturesAppearance,
            is AppNavKey.HomeSideGesturesDesign -> true
            else -> false
        }
        TriggerLayoutPreviewHost(enabled = isActiveForHaze && triggerPreviewRoute) {
            val previewFocus = if (isActiveForHaze) currentRoute.focusedTriggerPreviewKey() else null
            FocusedSideTriggerLayoutPreviewHost(focus = previewFocus) {
                CompositionLocalProvider(LocalMainNavContext provides tabNavContext) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { backStack.pop() },
                        transition = pageTransition.transition,
                        effects = pageTransition.effects,
                        content = registerEntries,
                    )
                }
            }
        }
    }
}

private fun mainTabNavEntryProvider(
    swipeDismiss: NavSwipeDirection?,
    destination: MainBottomNavDestination,
    tabNavContext: MainNavContext,
): NavEntryBuilder.() -> Unit = {
    NavEntrySwipeDismissScope.current = swipeDismiss
    registerMainTabNavEntries(destination, tabNavContext)
}

private fun NavEntryBuilder.registerMainTabNavEntries(
    destination: MainBottomNavDestination,
    ctx: MainNavContext,
) {
    // 动作参数配置页可能从任意 tab 的动作选择器进入，四个 tab 都注册。
    actionConfigNavEntries(ctx)
    when (destination) {
        MainBottomNavDestination.Home -> {
            homeNavEntries(ctx)
            floatBallNavEntries(ctx)
            // FooView「自定义手势」列表页（入口在 悬浮球 → 手势 页里）
            fvCustomGestureNavEntries(ctx)
            searchPanelNavEntries(ctx)
            floatingPointerNavEntries(ctx)
            dockNavEntries(ctx)
        }
        MainBottomNavDestination.Shake -> shakeNavEntries(ctx)
        // 库 hub 的四个栏目各自是正常页面；动作详情页能跳进几乎所有配置页，注册沿用扩展
        // tab 那份超集，否则「打开配置」会点到本 tab 没注册的路由。
        MainBottomNavDestination.Library -> {
            libraryNavEntries(ctx)
            extensionNavEntries(ctx)
            macroNavEntries(ctx)
            pageScrollNavEntries(ctx)
        }
        MainBottomNavDestination.Extension -> {
            extensionNavEntries(ctx)
            macroNavEntries(ctx)
            pageScrollNavEntries(ctx)
            notificationNavEntries(ctx)
        }
    }
}
