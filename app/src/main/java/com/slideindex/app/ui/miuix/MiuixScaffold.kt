package com.slideindex.app.ui.miuix

/**
 * Portions derived from Mishka (https://github.com/YuKongA/Mishka)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.LocalMainNavContentStartInset
import com.slideindex.app.ui.LocalMainNavTitleAlpha
import com.slideindex.app.ui.mainNavStartInset
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 侧边栏专用惯性滚动：稳定的指数衰减，松手后平滑减速滑行。 */
private class GentleSidebarFlingBehavior(
    private val decay: DecayAnimationSpec<Float>,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (kotlin.math.abs(initialVelocity) < 1f) return 0f
        var lastValue = 0f
        var carried = false
        val state = AnimationState(
            initialValue = 0f,
            initialVelocity = initialVelocity * 1.25f,
        )
        state.animateDecay(decay) {
            val delta = value - lastValue
            lastValue = value
            if (delta != 0f) {
                val consumed = scrollBy(delta)
                if (consumed != 0f) carried = true
                if (kotlin.math.abs(consumed - delta) > 0.5f) cancelAnimation()
            }
        }
        return if (carried) 0f else initialVelocity
    }
}

/** 三个脚手架共用的 Scaffold inset 配置：水平方向交给 `horizontalCutoutPadding()`，避免重复计算。 */
internal val MiuixScaffoldContentWindowInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Vertical)

/**
 * 三个脚手架共用的玻璃顶栏：标题缩进、`titleAlpha`、backdrop、actions 间距统一在这里，
 * 各页面只传内容。
 */
@Composable
internal fun MiuixGlassTopBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    bottomContent: @Composable () -> Unit = {},
    contentUnderBar: Boolean? = null,
    /** 背景带向顶栏下方延伸的距离；0 = 模糊带止于栏底。见 [AdaptiveTopAppBar]。 */
    bandOverhang: Dp = 0.dp,
    /** 顶栏前景（标题/图标/动作）的附加转场，如首页搜索态的缩放 + 模糊；不动顶栏背景。 */
    topBarContentModifier: Modifier = Modifier,
) {
    val contentStartInset = LocalMainNavContentStartInset.current
    Box(Modifier.fillMaxWidth()) {
        AdaptiveTopAppBar(
            modifier = Modifier.fillMaxWidth(),
            contentModifier = Modifier
                .mainNavStartInset(contentStartInset)
                .then(topBarContentModifier),
            backdrop = backdrop,
            title = title,
            titleAlpha = LocalMainNavTitleAlpha.current,
            scrollBehavior = scrollBehavior,
            contentUnderBar = contentUnderBar,
            bandOverhang = bandOverhang,
            navigationIcon = navigationIcon,
            actions = actions,
            bottomContent = bottomContent,
        )
    }
}

internal fun PaddingValues.withListContentPadding(
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    contentTopPadding: Dp = 0.dp,
): PaddingValues = PaddingValues(
    start = calculateStartPadding(layoutDirection),
    top = calculateTopPadding() + contentTopPadding,
    end = calculateEndPadding(layoutDirection),
    bottom = calculateBottomPadding(),
)

/** 子页列表顶部的 Mishka 式灰 Card；[subtitle] 仅在同时提供 [pageHint] 时作为 Card 后的补充纯文本。 */
fun LazyListScope.settingsPageHeaderItems(
    pageHint: String?,
    subtitle: String?,
) {
    val resolvedHint = pageHint ?: subtitle
    if (resolvedHint != null) {
        item(key = "page-hint") {
            SettingsPageHintCard(resolvedHint)
        }
    }
    if (pageHint != null && subtitle != null) {
        item(key = "subtitle") {
            MiuixHintText(subtitle)
        }
    }
}

/**
 * TabRow 置于 [TopAppBar.bottomContent] 时的标准边距，与列表内容水平对齐。
 *
 * 间距与参考项目一致（miuix 示例 `GlassPage`、Mishka `ProviderScreen` 都是 6/12）：
 * miuix 自己在标题下留 4dp，这里再补 6dp，行下方留 12dp。
 */
@Composable
fun MiuixScaffoldTabRowBottomContent(
    content: @Composable () -> Unit,
) {
    MiuixTabRowBottomContent(content = content)
}

@Composable
fun MiuixListScaffold(
    title: String,
    modifier: Modifier = Modifier,
    pageHint: String? = null,
    subtitle: String? = null,
    showPageHintCard: Boolean = false,
    navigationIcon: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    /** 背景带向顶栏下方延伸的距离；0 = 模糊带止于栏底。 */
    bandOverhang: Dp = 0.dp,
    /** 顶栏前景的附加转场（如首页搜索态缩放 + 模糊），透传给 [MiuixGlassTopBar]。 */
    topBarContentModifier: Modifier = Modifier,
    userScrollEnabled: Boolean = true,
    listState: LazyListState? = null,
    /**
     * 外部注入的顶栏滚动行为；null 时内部自建（默认，行为不变）。
     *
     * 需要「打开后用程序化滚动定位，再把顶栏折叠态同步过去」的页面传入：程序化滚动
     * 不经过 nestedScroll，`TopAppBarState.heightOffset` 不会跟着变，而玻璃顶栏的
     * 材质带 alpha 恰好等于 `collapsedFraction`，见 `GestureActionPickerScreen`。
     */
    scrollBehavior: ScrollBehavior? = null,
    bottomContentPadding: Dp = 0.dp,
    /** 悬浮按钮需要预留的底部空间，见 [MiuixSettingsFabInset]；默认 0 = 不做任何预留。 */
    fabInset: Dp = 0.dp,
    bottomBar: @Composable () -> Unit = {},
    /**
     * 顶栏与列表第一张卡之间的额外间距。默认取统一定义；首项本身是 `SmallTitle`
     * （自带 8dp）的页面传 0，避免 12 + 8 = 20。
     */
    contentTopPadding: Dp = 0.dp,
    /**
     * 自定义内容槽：非空时**不再**创建外层 LazyColumn，由 body 自己承担滚动。
     *
     * 给「HorizontalPager + 每页独立 LazyColumn」的场景用：避免外层 LazyColumn 把
     * 内层列表裁剪在顶栏底边以下（导致 barBackdrop 采不到内容、模糊失效）。
     */
    body: (@Composable (PaddingValues) -> Unit)? = null,
    content: LazyListScope.() -> Unit = {},
) {
    val resolvedListState = listState ?: rememberLazyListState()
    val resolvedScrollBehavior = scrollBehavior ?: MiuixScrollBehavior()
    val barBackdrop = rememberMiuixBlurBackdrop()
    // 独立 Activity 的页面级 host 需要同一层做 page backdrop（弹窗玻璃采样）。
    PublishPageBackdrop(barBackdrop)
    // 供顶栏内的玻璃组件（如 GlassSegmentedTabRow）决定 surfaceAlpha：内容滚到栏下才升起玻璃。
    val contentUnderBar = remember(resolvedListState) {
        derivedStateOf { resolvedListState.canScrollBackward }
    }
    // 让顶栏 actions 与列表项里的玻璃浮层都能取到页面背板（玻璃菜单采样用）。
    CompositionLocalProvider(
        LocalMiuixScreenBackdrop provides barBackdrop,
        LocalMiuixContentUnderBar provides contentUnderBar,
        LocalMiuixScrollBehavior provides resolvedScrollBehavior,
        // 独立 Activity 的页面没有 MainNavHost 的整页背板；把列表这层同时作为
        // page backdrop，确认框/自适应框才会走 GlassDialog（已有则透传，不覆盖）。
        LocalMiuixPageBackdrop provides (LocalMiuixPageBackdrop.current ?: barBackdrop),
    ) {
        Scaffold(
        contentWindowInsets = MiuixScaffoldContentWindowInsets,
            modifier = modifier
                .then(
                    if (body != null) Modifier.nestedScroll(resolvedScrollBehavior.nestedScrollConnection)
                    else Modifier,
                )
                .imePadding(),
            topBar = {
                MiuixGlassTopBar(
                    title = title,
                    scrollBehavior = resolvedScrollBehavior,
                    backdrop = barBackdrop,
                    contentUnderBar = contentUnderBar.value,
                    navigationIcon = { navigationIcon?.invoke() },
                    actions = actions,
                    bottomContent = bottomContent,
                    bandOverhang = bandOverhang,
                    topBarContentModifier = topBarContentModifier,
                )
            },
            floatingActionButton = floatingActionButton,
            bottomBar = bottomBar,
        ) { innerPadding ->
            if (body != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // layerBackdrop 必须先于 inset/padding（Mishka 迁移指南 §6.1）。
                        .then(barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                        .horizontalCutoutPadding(),
                ) {
                    body(innerPadding)
                }
            } else {
                val layoutDirection = LocalLayoutDirection.current
                LazyColumn(
                    state = resolvedListState,
                    modifier = Modifier
                        .fillMaxHeight()
                        // layerBackdrop 必须在 inset/padding 之前（Mishka 迁移指南 §6.1）：
                        // 放在 horizontalCutoutPadding 之后会把录制的图层缩窄、起点右移，
                        // 顶栏从 (0,0) 全宽采样，横竖屏/刘海切换就会出现模糊截断错位。
                        .then(barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                        .horizontalCutoutPadding()
                        .scrollEndHaptic()
                        .miuixOverScrollVertical(resolvedScrollBehavior)
                        .nestedScroll(resolvedScrollBehavior.nestedScrollConnection),
                    contentPadding = innerPadding.withListContentPadding(layoutDirection, contentTopPadding),
                    overscrollEffect = null,
                    userScrollEnabled = userScrollEnabled,
                ) {
                    if (showPageHintCard) {
                        settingsPageHeaderItems(pageHint = pageHint, subtitle = subtitle)
                    }
                    content()
                    if (bottomContentPadding > 0.dp) {
                        item(key = "list-bottom-inset") {
                            Spacer(Modifier.height(bottomContentPadding))
                        }
                    }
                    // 悬浮按钮压在内容之上（Scaffold 的 FAB 不参与布局），占满视口的列表项会被它切掉
                    // 一截。这里在列表尾部预留出按钮的高度，滚动到底时最后一行/最后一卡就落在它上面。
                    if (fabInset > 0.dp) {
                        item(key = "list-fab-inset") {
                            Spacer(Modifier.height(fabInset))
                        }
                    }
                }
            }
        }
    }
}

/** 子页设置：Miuix 顶栏 + LazyColumn（Mishka 严格虚拟化）。 */
@Composable
fun MiuixSettingsScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    pageHint: String? = null,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") enableBackHandler: Boolean = true,
    overlayMode: Boolean = false,
    scrollContent: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    /** 顶栏下方的附加内容（可展开搜索条等），与 [MiuixListScaffold] 的 `bottomContent` 一致。 */
    bottomContent: @Composable () -> Unit = {},
    bottomContentPadding: Dp = 0.dp,
    /** 悬浮按钮需要预留的底部空间，见 [MiuixSettingsFabInset]；默认 0 = 不做任何预留。 */
    fabInset: Dp = 0.dp,
    bottomBar: @Composable () -> Unit = {},
    /** 外部持有的滚动状态（可拖拽排序的卡片段需要它来定位 from/to 项）。 */
    listState: LazyListState? = null,
    contentTopPadding: Dp = 0.dp,
    containerColor: Color? = null,
    imePaddingEnabled: Boolean = true,
    hideTopBar: Boolean = false,
    /**
     * 自定义滚动内容槽：非空时**不再**创建内部 LazyColumn，由 body 自己承担滚动。
     *
     * 给「页面主体本身就是另一个 LazyColumn」的场景用（如数据源页复用
     * `HotNewsSettingsBody`）。嵌套两层滚动会让内层列表底部溢出视口、滚到底也够不到，
     * 所以按参考实现（miuix 示例 / Mishka）统一成一层滚动：body 收到 Scaffold 的
     * innerPadding，顶栏折叠仍用 [listState]（把 body 里那条列表的状态一并传进来）。
     */
    body: (@Composable (PaddingValues) -> Unit)? = null,
    content: LazyListScope.() -> Unit = {},
) {
    val scrollBehavior = MiuixScrollBehavior()
    val resolvedSidebarFlingBehavior = if (hideTopBar) {
        remember {
            GentleSidebarFlingBehavior(
                exponentialDecay(
                    frictionMultiplier = 0.7f,
                    absVelocityThreshold = 0.5f,
                ),
            )
        }
    } else {
        ScrollableDefaults.flingBehavior()
    }
    val barBackdrop = rememberMiuixBlurBackdrop(enabled = !overlayMode)
    // 同上：把列表这层交给页面级 host。
    PublishPageBackdrop(barBackdrop)
    val resolvedListState = listState ?: rememberLazyListState()
    // 供顶栏 bottomContent 里的玻璃组件（如 GlassSegmentedTabRow）决定 surfaceAlpha。
    val contentUnderBar = remember(resolvedListState) {
        derivedStateOf { resolvedListState.canScrollBackward }
    }
    CompositionLocalProvider(
        LocalMiuixScreenBackdrop provides barBackdrop,
        LocalMiuixContentUnderBar provides contentUnderBar,
        // 独立 Activity 的页面没有 MainNavHost 的整页背板；把列表这层同时作为
        // page backdrop，确认框/自适应框才会走 GlassDialog（已有则透传，不覆盖）。
        LocalMiuixPageBackdrop provides (LocalMiuixPageBackdrop.current ?: barBackdrop),
    ) {
        Scaffold(
        contentWindowInsets = if (hideTopBar) WindowInsets(0, 0, 0, 0)
        else MiuixScaffoldContentWindowInsets,
        containerColor = containerColor ?: MiuixTheme.colorScheme.surface,
            modifier = modifier
                .then(
                    if (hideTopBar) Modifier
                    else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                )
                .then(if (imePaddingEnabled) Modifier.imePadding() else Modifier),
            topBar = {
                if (!hideTopBar) {
                    MiuixGlassTopBar(
                        title = title,
                        scrollBehavior = scrollBehavior,
                        backdrop = if (overlayMode) null else barBackdrop,
                        contentUnderBar = contentUnderBar.value,
                        navigationIcon = {
                            if (onBack != null) {
                                MiuixGlassBackNavigationIcon(onBack)
                            }
                        },
                        actions = actions,
                        bottomContent = bottomContent,
                    )
                }
            },
            floatingActionButton = floatingActionButton,
            bottomBar = bottomBar,
        ) { innerPadding ->
            if (body != null) {
                // 一层滚动：body 自己就是列表，Scaffold 只提供顶栏/底栏 inset 与背板。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // 同上：layerBackdrop 必须先于 inset/padding（Mishka 迁移指南 §6.1）。
                        .then(
                            if (!overlayMode) {
                                barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier
                            } else {
                                Modifier
                            },
                        )
                        .horizontalCutoutPadding(),
                ) {
                    body(innerPadding)
                }
            } else {
                val layoutDirection = LocalLayoutDirection.current
                val listModifier = Modifier
                    .fillMaxSize()
                    // 同上：layerBackdrop 必须先于 inset/padding（Mishka 迁移指南 §6.1）。
                    .then(
                        if (!overlayMode) {
                            barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier
                        } else {
                            Modifier
                        },
                    )
                    .horizontalCutoutPadding()
                    .scrollEndHaptic()
                    .then(
                        if (hideTopBar) Modifier
                        else Modifier
                            .miuixOverScrollVertical(scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                    )
                val lazyContent: LazyListScope.() -> Unit = {
                    settingsPageHeaderItems(pageHint = pageHint, subtitle = subtitle)
                    content()
                    item(key = "settings-bottom-inset") {
                        Spacer(Modifier.height(8.dp + bottomContentPadding + fabInset))
                    }
                }
                if (overlayMode) {
                    LazyColumn(
                        state = resolvedListState,
                        modifier = listModifier,
                        contentPadding = innerPadding.withListContentPadding(layoutDirection, contentTopPadding),
                        overscrollEffect = null,
                        userScrollEnabled = scrollContent,
                        flingBehavior = resolvedSidebarFlingBehavior,
                        content = lazyContent,
                    )
                } else {
                    LazyColumn(
                        state = resolvedListState,
                        modifier = listModifier,
                        contentPadding = innerPadding.withListContentPadding(layoutDirection, contentTopPadding),
                        overscrollEffect = null,
                        userScrollEnabled = scrollContent,
                        flingBehavior = resolvedSidebarFlingBehavior,
                        content = lazyContent,
                    )
                }
            }
        }
    }
}

/** 首页 Hub：大标题顶栏 + LazyColumn 内容区（对齐 Mishka：大标题下直接进内容）。 */
@Composable
fun MiuixHubScaffold(
    title: String,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 0.dp,
    /**
     * 顶栏与列表第一张内容之间的额外间距。
     *
     * 首项是 `SmallTitle`（首页 / 扩展 hub）时不用传：它自带 8dp，加上顶栏 4dp 正好 12dp。
     * 首项直接是卡片时必须传 [MiuixTopBarContentDefaults.ContentTopPadding]，否则只有 4dp
     * （库 hub 就是这种结构）。
     */
    contentTopPadding: Dp = 0.dp,
    /**
     * 作用在页面 Scaffold（不含 [overlay]）上的 modifier。
     *
     * 搜索态整页淡出用：示例把 alpha 贴在 Scaffold 上，浮层作为兄弟节点不受影响，
     * 这样「页面先退场、搜索层再接管」；贴在 [modifier] 上会把浮层一起淡掉。
     */
    scaffoldModifier: Modifier = Modifier,
    /** 顶栏前景的附加转场（搜索态缩放 + 模糊），见 [MiuixGlassTopBar]。 */
    topBarContentModifier: Modifier = Modifier,
    /** 顶栏左侧导航槽（首页放 AI 服务入口）；其余 Hub 页面不传即保持空槽。 */
    navigationIcon: @Composable (() -> Unit)? = null,
    /** 顶栏右侧动作（首页放全局搜索入口）；其余 Hub 页面不传即保持空槽。 */
    actions: @Composable RowScope.() -> Unit = {},
    /** 盖在整页之上的浮层（首页的设置搜索层）。 */
    overlay: @Composable BoxScope.() -> Unit = {},
    /** 背景带向顶栏下方延伸的距离；0 = 模糊带止于栏底。 */
    bandOverhang: Dp = 0.dp,
    content: LazyListScope.() -> Unit,
) {
    // 浮层必须画在 Scaffold 之外、同一个 Box 里：`Scaffold` 的 topBar 是后画的，
    // 放进 content 里的浮层会被顶栏压住。
    Box(modifier = modifier) {
        MiuixListScaffold(
            title = title,
            modifier = Modifier.fillMaxSize().then(scaffoldModifier),
            listState = listState,
            navigationIcon = navigationIcon,
            actions = actions,
            bandOverhang = bandOverhang,
            topBarContentModifier = topBarContentModifier,
            bottomContentPadding = 8.dp + bottomContentPadding,
            contentTopPadding = contentTopPadding,
            content = content,
        )
        overlay()
    }
}

@Composable
fun MiuixBackNavigationIcon(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_navigate_back),
            tint = MiuixTheme.colorScheme.onBackground,
        )
    }
}

/** OS4 玻璃顶栏里的返回按钮：胶囊材质/尺寸由 [GlassIconButton] 从顶栏上下文继承。 */
@Composable
fun MiuixGlassBackNavigationIcon(onBack: () -> Unit) {
    GlassIconButton(onClick = onBack) {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.ChevronBackward.at(305f),
            contentDescription = stringResource(R.string.cd_navigate_back),
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * 分组圆角卡片行背景：每行独立 LazyColumn item，保持虚拟化。
 *
 * 玻璃浮层内自动换成 `GlassCardDefaults.color()` 的半透明填充（与 `CardSegment` 同口径），
 * 普通页面保持不透明 `surfaceContainer`。
 */
@Composable
fun Modifier.miuixGroupedCardItem(
    index: Int,
    count: Int,
    outerHorizontalPadding: Dp = 12.dp,
    outerTopPadding: Dp = 0.dp,
    outerBottomPadding: Dp = 0.dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
): Modifier {
    val r = CardDefaults.CornerRadius
    val z = 0.dp
    val top = index == 0
    val bottom = index == count - 1
    val resolvedColor = when {
        color != androidx.compose.ui.graphics.Color.Unspecified -> color
        LocalMiuixGlassSurface.current -> GlassCardDefaults.color()
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    return fillMaxWidth()
        .padding(
            start = outerHorizontalPadding,
            end = outerHorizontalPadding,
            top = if (top) outerTopPadding else 0.dp,
            bottom = if (bottom) outerBottomPadding else 0.dp,
        )
        .miuixSquircleSurface(
            color = resolvedColor,
            topStart = if (top) r else z,
            topEnd = if (top) r else z,
            bottomEnd = if (bottom) r else z,
            bottomStart = if (bottom) r else z,
        )
}
