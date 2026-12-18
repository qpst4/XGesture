package com.slideindex.app.widget.component

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragShareFallback
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AccentFallback = Color(0xFF4C6EF5)
private val FavoriteHeartColor = Color(0xFFE53935)

private data class HotNewsCardPalette(
    val isDark: Boolean,
    val outerContainer: Color,
    val outerBorder: Color,
    val innerCardBg: Color,
    val innerCardBorder: Color,
    val bottomBarBg: Color,
    val bottomBarBorder: Color,
    val titleColor: Color,
    val subColor: Color,
    val badgeBg: Color,
    val dividerColor: Color,
    val rankNormalBg: Color,
    val tabSelectedBg: Color,
    val tabSelectedFg: Color,
    val accentColor: Color,
)

/** 全局材质不透明度基准值（`OverlayMaterialSpec.opacityPercent` 的默认 61%）。 */
private const val HotNewsMaterialOpacityBasePercent = 61f

/** 卡片底色 alpha 相对基准值的缩放系数：调高更实、调低更透。 */
private const val HotNewsMaterialOpacityFactorMin = 0.15f
private const val HotNewsMaterialOpacityFactorMax = 1.4f

/**
 * 全局材质不透明度 → 卡片底色 alpha 缩放系数。
 *
 * 默认 61% 时 factor = 1，填充色原样输出（与改动前观感完全一致）；
 * 调高最多 1.4 倍、调低最少 0.15 倍。
 */
private fun hotNewsMaterialOpacityFactor(opacityPercent: Int): Float =
    (opacityPercent / HotNewsMaterialOpacityBasePercent)
        .coerceIn(HotNewsMaterialOpacityFactorMin, HotNewsMaterialOpacityFactorMax)

/** 只缩放 alpha（RGB 不变），按 0..255 夹取；factor = 1 时原样返回，保证默认观感不变。 */
private fun Color.withHotNewsMaterialOpacity(factor: Float): Color {
    if (factor == 1f) return this
    val scaled = (alpha * 255f * factor).roundToInt().coerceIn(0, 255)
    return copy(alpha = scaled / 255f)
}

private fun hotNewsCardPalette(
    isDark: Boolean,
    accentColor: Color,
    hasWindowBlur: Boolean = false,
    materialOpacityFactor: Float = 1f,
): HotNewsCardPalette =
    if (isDark) {
        HotNewsCardPalette(
            isDark = true,
            // 模糊不可用时卡片自己兜成不透明实色；此时不能再乘材质不透明度，否则又变回半透明。
            outerContainer = if (hasWindowBlur) {
                Color(0x521E2026).withHotNewsMaterialOpacity(materialOpacityFactor)
            } else {
                Color(0xFF1E2026)
            },
            outerBorder = Color(0x3DFFFFFF),
            innerCardBg = Color(0x9E252830).withHotNewsMaterialOpacity(materialOpacityFactor),
            innerCardBorder = Color(0x24FFFFFF),
            bottomBarBg = Color(0xB8282C34).withHotNewsMaterialOpacity(materialOpacityFactor),
            bottomBarBorder = Color(0x28FFFFFF),
            titleColor = Color(0xFFF5F6F8),
            subColor = Color(0xB3F5F6F8),
            badgeBg = Color(0x1FFFFFFF),
            dividerColor = Color(0x1AFFFFFF),
            rankNormalBg = Color(0x1AFFFFFF),
            tabSelectedBg = Color(0x2EFFFFFF),
            tabSelectedFg = Color(0xFFF5F6F8),
            accentColor = accentColor,
        )
    } else {
        HotNewsCardPalette(
            isDark = false,
            // 同上：不透明兜底不参与材质不透明度缩放。
            outerContainer = if (hasWindowBlur) {
                Color(0x48F4F6FA).withHotNewsMaterialOpacity(materialOpacityFactor)
            } else {
                Color(0xFFF4F6FA)
            },
            outerBorder = Color(0x70FFFFFF),
            innerCardBg = Color(0xDEFFFFFF).withHotNewsMaterialOpacity(materialOpacityFactor),
            innerCardBorder = Color(0x52FFFFFF),
            bottomBarBg = Color(0xEBFFFFFF).withHotNewsMaterialOpacity(materialOpacityFactor),
            bottomBarBorder = Color(0x66FFFFFF),
            titleColor = Color(0xFF1A1C20),
            subColor = Color(0x991A1C20),
            badgeBg = Color(0x12000000),
            dividerColor = Color(0x14000000),
            rankNormalBg = Color(0x12000000),
            tabSelectedBg = Color(0x14000000),
            tabSelectedFg = Color(0xFF1A1C20),
            accentColor = accentColor,
        )
    }

/**
 * 面板 / 独立悬浮窗共用的「热点资讯」卡片（一墨同款两段式结构）：
 * - 顶栏：源图标 + 名称 + 类型/排序徽标 + 副标题（相对时间 · N 条）+ 旋转刷新 & 排序菜单；
 * - 中部：独立圆角半透明卡片 + `HorizontalPager`（支持左右横滑切源），行尾独立收藏心形按钮，行长按把该行 1:1 快照拖出（系统 `DRAG_FLAG_GLOBAL`）；
 * - 底部：独立圆角胶囊数据源栏（横向可滚源 Tab + 竖线分隔固定「收藏」入口）。
 */
@Composable
fun HotNewsCard(
    componentType: String,
    modifier: Modifier = Modifier,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    hasWindowBlur: Boolean = false,
    onOpen: (String) -> Unit,
    onOpenFloat: () -> Unit = {},
    onDragStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val repo = remember { HotNewsRepository(context, HotNewsPrefs.aggregateBases(context)) }
    val enabledIds = remember { HotNewsPrefs.enabledSources(context) }
    val showHot = remember { HotNewsPrefs.showHot(context) }
    val widgetStyle = remember { HotNewsPrefs.widgetStyle(context) }
    val ttlMs = remember { HotNewsPrefs.refreshMinutes(context) * 60_000L }
    val isDark = isSystemInDarkTheme()

    val sources = remember(enabledIds) {
        enabledIds.map { HotNewsSources.byId(it) } +
            HotNewsPrefs.customSources(context).map {
                HotSource(it.id, it.name, HotSourceKind.RSS, it.url)
            }
    }
    val pageCount = sources.size + 1
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })
    val selectedIndex = pagerState.currentPage
    val bottomRowState = rememberLazyListState()
    val pageListStates = remember { mutableMapOf<Int, androidx.compose.foundation.lazy.LazyListState>() }

    var pagerBounds by remember { mutableStateOf(Rect.Zero) }
    var bottomRowBounds by remember { mutableStateOf(Rect.Zero) }

    // 与外层面板协商滑动权：命中的区域按各自的滚动边界回答，区域外 / 到边界一律交还面板。
    RegisterWidgetScrollProbe {
        RegionScrollProbe {
            listOf(
                WidgetScrollArea(
                    horizontal = true,
                    bounds = { pagerBounds },
                    canScrollBackward = { pagerState.canScrollBackward },
                    canScrollForward = { pagerState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = true,
                    bounds = { bottomRowBounds },
                    canScrollBackward = { bottomRowState.canScrollBackward },
                    canScrollForward = { bottomRowState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = false,
                    bounds = { pagerBounds },
                    canScrollBackward = {
                        pageListStates[pagerState.currentPage]?.canScrollBackward ?: false
                    },
                    canScrollForward = {
                        pageListStates[pagerState.currentPage]?.canScrollForward ?: false
                    },
                ),
            )
        }
    }

    val results = remember { mutableStateMapOf<String, HotNewsRepository.LoadResult>() }
    val fetchedAtBySource = remember { mutableStateMapOf<String, Long>() }
    val refreshingIds = remember { mutableStateMapOf<String, Boolean>() }
    var favorites by remember { mutableStateOf(HotNewsPrefs.favorites(context)) }
    var sortMode by remember { mutableIntStateOf(HotNewsPrefs.widgetSortMode(context)) }
    var showSortMenu by remember { mutableStateOf(false) }

    // 每 30s 刷新一次相对时间文案
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val currentSource = sources.getOrNull(selectedIndex)
    val isFavoriteTab = selectedIndex >= sources.size

    fun triggerLoad(source: HotSource, force: Boolean) {
        if (refreshingIds[source.id] == true) return
        scope.launch {
            refreshingIds[source.id] = true
            try {
                val res = repo.load(source, ttlMs, force = force)
                val previous = results[source.id]
                if (res.error == null || res.items.isNotEmpty() || previous == null) {
                    results[source.id] = res
                    if (res.error == null) {
                        fetchedAtBySource[source.id] = System.currentTimeMillis()
                    }
                } else if (force) {
                    Toast.makeText(context, resources.getString(R.string.hot_news_refresh_failed_cached), Toast.LENGTH_SHORT).show()
                }
            } finally {
                refreshingIds.remove(source.id)
            }
        }
    }

    LaunchedEffect(currentSource?.id) {
        val src = currentSource ?: return@LaunchedEffect
        if (results[src.id] == null) {
            triggerLoad(src, force = false)
        }
    }

    LaunchedEffect(selectedIndex) {
        favorites = HotNewsPrefs.favorites(context)
    }

    val rawAccent = currentSource?.id?.let { rememberHotSourceAccentColor(it) }
    val ambientColor by animateColorAsState(
        targetValue = if (isFavoriteTab) FavoriteHeartColor else (rawAccent ?: AccentFallback),
        animationSpec = tween(durationMillis = 320),
        label = "hotNewsAmbientColor",
    )
    // 卡片底色跟随全局材质不透明度：默认 61% 时 factor = 1，观感与改动前完全一致。
    val materialOpacityPercent = rememberOverlayMaterialSpec().opacityPercent
    val materialOpacityFactor = remember(materialOpacityPercent) {
        hotNewsMaterialOpacityFactor(materialOpacityPercent)
    }
    val palette = hotNewsCardPalette(
        isDark = isDark,
        accentColor = ambientColor,
        hasWindowBlur = hasWindowBlur,
        materialOpacityFactor = materialOpacityFactor,
    )
    val useDiffuse = widgetStyle == HotNewsPrefs.WIDGET_STYLE_DIFFUSE

    val openItem: (HotItem) -> Unit = { item ->
        if (HotNewsPrefs.openInApp(context)) {
            runCatching { context.startActivity(HotNewsDetailActivity.intent(context, item)) }
        } else {
            onOpen(item.url)
        }
    }

    val toggleFavorite: (HotItem) -> Unit = { item ->
        HotNewsPrefs.toggleFavorite(context, item)
        favorites = HotNewsPrefs.favorites(context)
    }

    val startDragOut: (HotItem, HotNewsRowSnapshot?) -> Unit = { item, snapshot ->
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val payload = "${item.title}\n${item.url}"
        val clip = ClipData.newPlainText("hot_news", payload)
        // 优先用「这一行自己的像素」做预览；快照取不到（行刚好被回收等极端情况）才退回文字胶囊。
        val shadow = snapshot
            ?.let { HotNewsRowDragShadowBuilder(view, it, palette) }
            ?: HotNewsDragShadowBuilder(view, item.title)
        view.setOnDragListener { _, event ->
            if (event.action == DragEvent.ACTION_DRAG_ENDED) {
                view.setOnDragListener(null)
                ComponentFloatOverlayWindow.restoreAfterExternalDrag(view)
                if (!event.result &&
                    !ClipboardDragShareFallback.shareToForegroundHost(context, clip)
                ) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.history_drag_unsupported),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            true
        }
        val started = view.startDragAndDrop(clip, shadow, null, View.DRAG_FLAG_GLOBAL)
        if (started) {
            ComponentFloatOverlayWindow.hideForExternalDrag(view)
            onDragStarted()
        } else {
            view.setOnDragListener(null)
            if (!ClipboardDragShareFallback.shareToForegroundHost(context, clip)) {
                Toast.makeText(context, resources.getString(R.string.hot_news_drag_start_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val favoriteIds = remember(favorites) { favorites.mapTo(HashSet()) { it.id } }

    val outerShape = RoundedCornerShape(20.dp)
    val currentRefreshing = currentSource?.let { refreshingIds[it.id] == true } ?: false
    val spinTransition = rememberInfiniteTransition(label = "hotNewsRefreshSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "hotNewsRefreshAngle",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(outerShape)
            .background(palette.outerContainer)
            .then(
                if (useDiffuse) {
                    Modifier.drawBehind {
                        if (size.width <= 0f || size.height <= 0f) return@drawBehind
                        drawRect(
                            color = ambientColor.copy(
                                alpha = when {
                                    hasWindowBlur && isDark -> 0.22f
                                    hasWindowBlur -> 0.18f
                                    isDark -> 0.28f
                                    else -> 0.24f
                                },
                            ),
                        )
                        val radius = size.width * 0.8f
                        val scaleY = if (radius > 0f) (size.height * 0.8f) / radius else 1f
                        withTransform({
                            translate(left = size.width * 0.5f, top = -size.height * 0.3f)
                            scale(scaleX = 1f, scaleY = scaleY, pivot = Offset.Zero)
                        }) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        ambientColor.copy(alpha = if (isDark) 0.38f else 0.32f),
                                        Color.Transparent,
                                    ),
                                    center = Offset.Zero,
                                    radius = radius,
                                ),
                                radius = radius,
                                center = Offset.Zero,
                            )
                        }
                    }
                } else {
                    Modifier
                },
            )
            .border(1.dp, palette.outerBorder, outerShape)
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = 9.dp + topExtraPadding,
                bottom = 9.dp + bottomExtraPadding,
            ),
    ) {
        // ---------- 1. 顶栏 ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(onLongPress = { onOpenFloat() })
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isFavoriteTab) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(FavoriteHeartColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = FavoriteHeartColor,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else if (currentSource != null) {
                    HotNewsSourceIcon(sourceId = currentSource.id, label = currentSource.name, size = 26.dp)
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isFavoriteTab) {
                                stringResource(R.string.hot_news_my_favorites)
                            } else {
                                currentSource?.name ?: stringResource(R.string.hot_news_title)
                            },
                            color = palette.titleColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val kindLabel = if (isFavoriteTab) null else currentSource?.kind?.label
                        if (!kindLabel.isNullOrBlank()) {
                            Spacer(Modifier.width(6.dp))
                            HeaderBadge(text = kindLabel, palette = palette)
                        }
                        if (!isFavoriteTab && sortMode != HotNewsPrefs.SORT_DEFAULT) {
                            Spacer(Modifier.width(4.dp))
                            HeaderBadge(
                                text = stringResource(
                                    if (sortMode == HotNewsPrefs.SORT_HOT) R.string.hot_news_badge_hot else R.string.hot_news_badge_latest,
                                ),
                                palette = palette,
                            )
                        }
                    }
                    val subtitle = if (isFavoriteTab) {
                        pluralStringResource(
                            R.plurals.hot_news_card_favorites,
                            favorites.size,
                            favorites.size,
                        )
                    } else {
                        val res = currentSource?.let { results[it.id] }
                        val loadedAt = currentSource?.let { fetchedAtBySource[it.id] } ?: nowMs
                        formatHeaderSubtitle(
                            resources = resources,
                            loading = currentRefreshing && res == null,
                            result = res,
                            loadedAt = loadedAt,
                            nowMs = nowMs,
                        )
                    }
                    Text(
                        text = subtitle,
                        color = palette.subColor,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 刷新图标按钮
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (isFavoriteTab) {
                            favorites = HotNewsPrefs.favorites(context)
                        } else if (currentSource != null) {
                            triggerLoad(currentSource, force = true)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.hot_news_detail_refresh),
                    tint = palette.titleColor.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(if (currentRefreshing) spinAngle else 0f),
                )
            }

            // 排序图标按钮 + 菜单
            Box {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { showSortMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.hot_news_sort_mode_cd),
                        tint = if (sortMode == HotNewsPrefs.SORT_DEFAULT) {
                            palette.titleColor.copy(alpha = 0.85f)
                        } else {
                            palette.accentColor
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                ) {
                    val options = listOf(
                        HotNewsPrefs.SORT_DEFAULT to stringResource(R.string.hot_news_sort_default),
                        HotNewsPrefs.SORT_HOT to stringResource(R.string.hot_news_sort_hot),
                        HotNewsPrefs.SORT_TIME to stringResource(R.string.hot_news_sort_time_short),
                    )
                    options.forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = { Text(label, fontSize = 13.sp) },
                            trailingIcon = if (sortMode == mode) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                sortMode = mode
                                HotNewsPrefs.setWidgetSortMode(context, mode)
                                showSortMenu = false
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ---------- 2. 中部独立半透明内容卡片（支持左右横滑切源） ----------
        val listCardShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(listCardShape)
                .background(palette.innerCardBg)
                .border(0.5.dp, palette.innerCardBorder, listCardShape),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { pagerBounds = it.boundsInRoot() }
                    .panelScrollBoundaryLock(
                        axis = Orientation.Horizontal,
                        canScrollBackward = { pagerState.canScrollBackward },
                        canScrollForward = { pagerState.canScrollForward },
                    ),
                beyondViewportPageCount = 1,
                pageNestedScrollConnection = PagerDefaults.pageNestedScrollConnection(
                    pagerState,
                    Orientation.Horizontal,
                ),
            ) { page ->
                if (page >= sources.size) {
                    val favListState = pageListStates.getOrPut(page) { androidx.compose.foundation.lazy.LazyListState() }
                    FavoritePage(
                        items = favorites,
                        listState = favListState,
                        palette = palette,
                        onOpen = openItem,
                        onLongPress = startDragOut,
                        onToggleFavorite = toggleFavorite,
                    )
                } else {
                    val source = sources[page]
                    val pageAccent = rememberHotSourceAccentColor(source.id)
                    val res = results[source.id]
                    val isPageLoading = refreshingIds[source.id] == true
                    val sortedItems = remember(res?.items, sortMode) {
                        applySort(res?.items.orEmpty(), sortMode)
                    }
                    when {
                        sortedItems.isEmpty() && (res == null || isPageLoading) -> {
                            CenterHint(stringResource(R.string.hot_news_fetching), palette)
                        }
                        sortedItems.isEmpty() -> {
                            CenterHint(
                                stringResource(
                                    if (res?.error != null) R.string.hot_news_fetch_failed_hint else R.string.hot_news_empty_content,
                                ),
                                palette,
                            )
                        }
                        else -> {
                            val listState = pageListStates.getOrPut(page) { androidx.compose.foundation.lazy.LazyListState() }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .panelScrollBoundaryLock(
                                        axis = Orientation.Vertical,
                                        canScrollBackward = { listState.canScrollBackward },
                                        canScrollForward = { listState.canScrollForward },
                                    ),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                itemsIndexed(sortedItems, key = { _, it -> it.id }) { idx, item ->
                                    HotNewsWidgetRow(
                                        item = item,
                                        showHot = showHot,
                                        favorite = item.id in favoriteIds,
                                        showDivider = idx != sortedItems.lastIndex,
                                        accentColor = pageAccent,
                                        palette = palette,
                                        onOpen = { openItem(item) },
                                        onLongPress = { snapshot -> startDragOut(item, snapshot) },
                                        onToggleFavorite = { toggleFavorite(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ---------- 3. 底部独立圆角数据源条 ----------
        BottomSourceBar(
            sources = sources,
            selectedIndex = selectedIndex,
            rowState = bottomRowState,
            palette = palette,
            onRowBoundsChanged = { bottomRowBounds = it },
            onSelect = { index ->
                if (index in 0 until pageCount && index != pagerState.currentPage) {
                    scope.launch { pagerState.animateScrollToPage(index) }
                }
            },
        )
    }
}

@Composable
private fun HeaderBadge(text: String, palette: HotNewsCardPalette) {
    Text(
        text = text,
        color = palette.subColor,
        fontSize = 9.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.badgeBg)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun BottomSourceBar(
    sources: List<HotSource>,
    selectedIndex: Int,
    rowState: androidx.compose.foundation.lazy.LazyListState,
    palette: HotNewsCardPalette,
    onRowBoundsChanged: (Rect) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val barShape = RoundedCornerShape(14.dp)
    LaunchedEffect(selectedIndex) {
        if (selectedIndex in sources.indices) {
            rowState.animateScrollToItem(selectedIndex)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(barShape)
            .background(palette.bottomBarBg)
            .border(0.5.dp, palette.bottomBarBorder, barShape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            state = rowState,
            modifier = Modifier
                .weight(1f)
                .onGloballyPositioned { onRowBoundsChanged(it.boundsInRoot()) }
                .panelScrollBoundaryLock(
                    axis = Orientation.Horizontal,
                    canScrollBackward = { rowState.canScrollBackward },
                    canScrollForward = { rowState.canScrollForward },
                ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(sources, key = { _, s -> s.id }) { index, source ->
                val selected = selectedIndex == index
                BottomTabChip(
                    sourceId = source.id,
                    label = shortTabLabel(source),
                    selected = selected,
                    palette = palette,
                    onClick = { onSelect(index) },
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(1.dp)
                .height(14.dp)
                .background(palette.dividerColor),
        )
        val favSelected = selectedIndex >= sources.size
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (favSelected) palette.tabSelectedBg else Color.Transparent)
                .clickable { onSelect(sources.size) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (favSelected) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = stringResource(R.string.hot_news_favorite),
                tint = if (favSelected) FavoriteHeartColor else palette.subColor,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.hot_news_favorite),
                color = if (favSelected) palette.tabSelectedFg else palette.subColor,
                fontSize = 11.sp,
                fontWeight = if (favSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BottomTabChip(
    sourceId: String,
    label: String,
    selected: Boolean,
    palette: HotNewsCardPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.tabSelectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HotNewsSourceIcon(sourceId = sourceId, label = label, size = 14.dp)
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = if (selected) palette.tabSelectedFg else palette.subColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun HotNewsWidgetRow(
    item: HotItem,
    showHot: Boolean,
    favorite: Boolean,
    showDivider: Boolean,
    accentColor: Color?,
    palette: HotNewsCardPalette,
    onOpen: () -> Unit,
    onLongPress: (HotNewsRowSnapshot?) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 这一行自己录一层 graphics layer：拖拽预览直接取它的像素，
    // 字号/行高/徽标/强调色全部原样带走，不再按 dp 手绘一套（那套会无视系统字体缩放）。
    val previewLayer = rememberGraphicsLayer()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    if (size.width > 0f && size.height > 0f) {
                        previewLayer.record(
                            size = androidx.compose.ui.unit.IntSize(
                                size.width.toInt(),
                                size.height.toInt(),
                            ),
                        ) {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(previewLayer)
                    } else {
                        drawContent()
                    }
                }
                .pointerInput(item.id) {
                    detectTapGestures(
                        onTap = { onOpen() },
                        onLongPress = { pressOffset ->
                            // 合成位图要等一帧，放协程里做；拿到后按手指落点起拖，手感与源行完全对齐。
                            scope.launch {
                                val snapshot = runCatching {
                                    HotNewsRowSnapshot(
                                        bitmap = previewLayer.toImageBitmap().asAndroidBitmap(),
                                        touchPoint = pressOffset,
                                    )
                                }.getOrNull()
                                onLongPress(snapshot)
                            }
                        },
                    )
                }
                .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HotRankBadge(
                rank = item.rank,
                accentColor = accentColor,
                isDark = palette.isDark,
                fallbackAccent = palette.accentColor,
                normalBackground = palette.rankNormalBg,
                normalContent = palette.subColor,
                size = 18.dp,
                fontSize = 10.sp,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = palette.titleColor,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    if (showHot && !item.hotText.isNullOrBlank()) {
                        append(item.hotText)
                    }
                }
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = meta,
                        color = palette.subColor,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(
                        if (favorite) R.string.hot_news_unfavorite else R.string.hot_news_favorite,
                    ),
                    tint = if (favorite) FavoriteHeartColor else palette.subColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp, end = 10.dp)
                    .height(0.5.dp)
                    .background(palette.dividerColor),
            )
        }
    }
}

@Composable
private fun FavoritePage(
    items: List<HotItem>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    palette: HotNewsCardPalette,
    onOpen: (HotItem) -> Unit,
    onLongPress: (HotItem, HotNewsRowSnapshot?) -> Unit,
    onToggleFavorite: (HotItem) -> Unit,
) {
    if (items.isEmpty()) {
        CenterHint(stringResource(R.string.hot_news_empty_favorites_hint), palette)
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .panelScrollBoundaryLock(
                axis = Orientation.Vertical,
                canScrollBackward = { listState.canScrollBackward },
                canScrollForward = { listState.canScrollForward },
            ),
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
            val sourceAccent = rememberHotSourceAccentColor(item.sourceId)
            HotNewsWidgetRow(
                item = item.copy(rank = idx + 1),
                showHot = false,
                favorite = true,
                showDivider = idx != items.lastIndex,
                accentColor = sourceAccent,
                palette = palette,
                onOpen = { onOpen(item) },
                onLongPress = { snapshot -> onLongPress(item, snapshot) },
                onToggleFavorite = { onToggleFavorite(item) },
            )
        }
    }
}

@Composable
private fun CenterHint(text: String, palette: HotNewsCardPalette) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = text, color = palette.subColor, fontSize = 11.sp)
    }
}

private fun formatHeaderSubtitle(
    resources: android.content.res.Resources,
    loading: Boolean,
    result: HotNewsRepository.LoadResult?,
    loadedAt: Long,
    nowMs: Long,
): String {
    if (loading || result == null) return resources.getString(R.string.hot_news_fetching)
    if (result.error != null && result.items.isEmpty()) return resources.getString(R.string.hot_news_refresh_failed_retry)
    if (result.error != null) return resources.getString(R.string.hot_news_refresh_failed_cached_count, result.items.size)
    val elapsedMs = (nowMs - loadedAt).coerceAtLeast(0L)
    val timeText = when {
        elapsedMs < 60_000L -> resources.getString(R.string.hot_news_update_just_now)
        elapsedMs < 3_600_000L -> {
            val minutes = (elapsedMs / 60_000L).toInt()
            resources.getQuantityString(R.plurals.hot_news_update_minutes, minutes, minutes)
        }
        elapsedMs < 86_400_000L -> {
            val hours = (elapsedMs / 3_600_000L).toInt()
            resources.getQuantityString(R.plurals.hot_news_update_hours, hours, hours)
        }
        else -> {
            val days = (elapsedMs / 86_400_000L).toInt()
            resources.getQuantityString(R.plurals.hot_news_update_days, days, days)
        }
    }
    val count = result.items.size
    return resources.getQuantityString(
        R.plurals.hot_news_card_subtitle_with_count, count, timeText, count,
    )
}

private fun applySort(items: List<HotItem>, sortMode: Int): List<HotItem> = when (sortMode) {
    HotNewsPrefs.SORT_HOT -> items.sortedByDescending { parseHotScore(it.hotText) }
    HotNewsPrefs.SORT_TIME -> items.reversed()
    else -> items
}

private fun parseHotScore(raw: String?): Double {
    if (raw.isNullOrBlank()) return -1.0
    val cleaned = raw.replace(",", "").trim()
    val match = Regex("""(\d+(?:\.\d+)?)""").find(cleaned) ?: return -1.0
    val base = match.groupValues[1].toDoubleOrNull() ?: return -1.0
    return when {
        cleaned.contains("亿") -> base * 100_000_000.0 // i18n-ignore
        cleaned.contains("万") || cleaned.contains("w", ignoreCase = true) -> base * 10_000.0 // i18n-ignore
        cleaned.contains("k", ignoreCase = true) -> base * 1_000.0
        else -> base
    }
}

private fun shortTabLabel(source: HotSource): String = when (source.id) {
    "baidu" -> "百度" // i18n-ignore
    "toutiao" -> "头条" // i18n-ignore
    "bili" -> "B站" // i18n-ignore
    "github" -> "GitHub"
    "juejin" -> "掘金" // i18n-ignore
    "weibo" -> "微博" // i18n-ignore
    "zhihu" -> "知乎" // i18n-ignore
    "douyin" -> "抖音" // i18n-ignore
    "thepaper" -> "澎湃" // i18n-ignore
    "tieba" -> "贴吧" // i18n-ignore
    "hupu" -> "虎扑" // i18n-ignore
    "v2ex" -> "V2EX"
    "xueqiu" -> "雪球" // i18n-ignore
    "ithome" -> "IT之家" // i18n-ignore
    "sspai" -> "少数派" // i18n-ignore
    "ifanr" -> "爱范儿" // i18n-ignore
    "geekpark" -> "极客" // i18n-ignore
    "leiphone" -> "雷峰" // i18n-ignore
    "solidot" -> "Solidot"
    else -> source.name.take(4)
}

/**
 * 长按行的 1:1 快照：位图里就是屏幕上那一行的像素（字号、行高、徽标、强调色都在），
 * [touchPoint] 是手指在行内的落点，用作拖拽预览的触摸点，保证「按哪儿就抓哪儿」。
 */
private class HotNewsRowSnapshot(
    val bitmap: Bitmap,
    val touchPoint: Offset,
)

/**
 * 用 [HotNewsRowSnapshot] 当拖拽预览：直接铺原始行位图，预览大小 = 行大小，
 * 系统字体调大多少它就跟着大多少，不会再出现「拖出来字变小」。
 * 行本身是透明底（底色由内容卡画），这里补一层与内容卡一致的实底 + 1dp 描边。
 */
private class HotNewsRowDragShadowBuilder(
    view: View,
    snapshot: HotNewsRowSnapshot,
    palette: HotNewsCardPalette,
) : View.DragShadowBuilder(view) {
    private val content = snapshot.bitmap
    private val shadowWidth = content.width.coerceAtLeast(1)
    private val shadowHeight = content.height.coerceAtLeast(1)
    private val density = view.resources.displayMetrics.density
    private val cornerPx = 12f * density
    private val touchX = snapshot.touchPoint.x.roundToInt().coerceIn(0, shadowWidth)
    private val touchY = snapshot.touchPoint.y.roundToInt().coerceIn(0, shadowHeight)
    private val clipPath = Path().apply {
        addRoundRect(
            0f,
            0f,
            shadowWidth.toFloat(),
            shadowHeight.toFloat(),
            cornerPx,
            cornerPx,
            Path.Direction.CW,
        )
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.dragPreviewBackground().toArgb()
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = if (palette.isDark) 0x33FFFFFF else 0x1A000000
    }

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(shadowWidth, shadowHeight)
        outShadowTouchPoint.set(touchX, touchY)
    }

    override fun onDrawShadow(canvas: Canvas) {
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(0f, 0f, shadowWidth.toFloat(), shadowHeight.toFloat(), backgroundPaint)
        canvas.drawBitmap(content, 0f, 0f, null)
        canvas.restore()
        canvas.drawRoundRect(
            RectF(0f, 0f, shadowWidth.toFloat(), shadowHeight.toFloat()),
            cornerPx,
            cornerPx,
            borderPaint,
        )
    }
}

/** 预览实底 = 内容卡半透明色叠在容器色（再叠白/黑）上，保证在任何应用背景上都看得清。 */
private fun HotNewsCardPalette.dragPreviewBackground(): Color {
    fun Color.over(bottom: Color): Color {
        val a = alpha
        return Color(
            red = red * a + bottom.red * (1f - a),
            green = green * a + bottom.green * (1f - a),
            blue = blue * a + bottom.blue * (1f - a),
            alpha = 1f,
        )
    }
    val base = if (isDark) Color.Black else Color.White
    return innerCardBg.over(outerContainer.over(base))
}

/** 兜底预览：快照取不到时用的圆角文字胶囊（尺寸固定，不跟系统字体缩放）。 */
private class HotNewsDragShadowBuilder(
    view: View,
    title: String,
) : View.DragShadowBuilder(view) {
    private val density = view.resources.displayMetrics.density
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 13f * density
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE622262E.toInt()
    }
    private val padH = 14f * density
    private val padV = 9f * density
    private val maxTextWidth = 220f * density
    private val label = TextUtils.ellipsize(title, textPaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
    private val textWidth = textPaint.measureText(label)
    private val boxWidth = (textWidth + padH * 2f).roundToInt().coerceAtLeast(1)
    private val boxHeight = (textPaint.fontSpacing + padV * 2f).roundToInt().coerceAtLeast(1)

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(boxWidth, boxHeight)
        outShadowTouchPoint.set(boxWidth / 2, boxHeight / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val radius = boxHeight / 2f
        canvas.drawRoundRect(
            RectF(0f, 0f, boxWidth.toFloat(), boxHeight.toFloat()),
            radius,
            radius,
            bgPaint,
        )
        val fm = textPaint.fontMetrics
        val baseline = boxHeight / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, padH, baseline, textPaint)
    }
}

/**
 * 与外层小组件面板协商滑动权：按主轴判定且内部在该方向未到边界时，
 * 阻止父级拦截（让内层独占）；已到边界或非该轴向则放行给外层面板切页/滚动。
 */
@Composable
private fun Modifier.panelScrollBoundaryLock(
    axis: Orientation,
    canScrollBackward: () -> Boolean,
    canScrollForward: () -> Boolean,
): Modifier {
    val hostView = LocalView.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    return this.pointerInput(axis) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var decided = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (decided) requestDisallowParents(hostView, false)
                    break
                }
                if (!decided) {
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    val absDx = kotlin.math.abs(dx)
                    val absDy = kotlin.math.abs(dy)
                    val primary = if (axis == Orientation.Horizontal) absDx else absDy
                    val secondary = if (axis == Orientation.Horizontal) absDy else absDx
                    if (primary > touchSlop && primary > secondary) {
                        val delta = if (axis == Orientation.Horizontal) dx else dy
                        // delta < 0 表示手指向左/向上滑（向后翻/向下滚 → canScrollForward）；
                        // delta > 0 表示手指向右/向下滑（向前翻/向上滚 → canScrollBackward）。
                        val allowInner = if (delta < 0f) canScrollForward() else canScrollBackward()
                        decided = true
                        if (allowInner) {
                            requestDisallowParents(hostView, true)
                        }
                    } else if (secondary > touchSlop && secondary > primary) {
                        decided = true
                    }
                }
            }
        }
    }
}

private fun requestDisallowParents(view: View, disallow: Boolean) {
    var parent = view.parent
    while (parent != null) {
        parent.requestDisallowInterceptTouchEvent(disallow)
        parent = parent.parent
    }
}
