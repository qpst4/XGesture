package com.slideindex.app.widget.component.imagesearch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.DragEvent
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragShareFallback
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow
import com.slideindex.app.widget.component.LocalComponentFloatWindowBlur
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.WidgetScrollProbe
import com.slideindex.app.widget.component.componentFloatCardShape
import kotlinx.coroutines.launch

private val BrandBlue = Color(0xFF2F6BFF)

/**
 * 以图搜图微件主组件。
 *
 * 完整覆盖待机态（三入口 + 12 张剪贴板图片 3 列网格 + 外部拖入）、加载态、
 * 结果态（2 列瀑布流 + Yandex 词条胶囊 + Google 子 tab + 网页视图切换）、
 * 图片来源菜单、结果操作菜单与双指缩放预览浮层。
 */
@Composable
fun ImageSearchCard(
    modifier: Modifier = Modifier,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    onHideHostForCapture: () -> Unit = {},
    onRestoreHostAfterCapture: () -> Unit = {},
    onDragStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val state by ImageSearchSessionBus.state.collectAsState()

    val isDark = isSystemInDarkTheme()
    val isFloatBlurred = LocalComponentFloatWindowBlur.current
    val outerShape = componentFloatCardShape(20.dp)
    // 模糊不可用时走不透明实色：窗口层只剩一层 tint，半透明底会透出后面的应用。
    val outerFill = when {
        isFloatBlurred -> Color.Transparent
        isDark -> Color(0xFF1C1D22)
        else -> Color(0xFFF3F5FA)
    }
    val outerBorder = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.65f)
    val cardBg = if (isDark) Color(0xD6252830) else Color(0xF2FFFFFF)
    val surfaceMuted = if (isDark) Color(0x22FFFFFF) else Color(0x0D000000)
    val textPrimary = if (isDark) Color(0xF2FFFFFF) else Color(0xF2000000)
    val textSecondary = if (isDark) Color(0x99FFFFFF) else Color(0x99000000)
    val textHint = if (isDark) Color(0x73FFFFFF) else Color(0x80000000)

    var showSourceMenu by remember { mutableStateOf(false) }
    var activeMenuItem by remember { mutableStateOf<ImageSearchResultItem?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val defaultPreviewTitle = stringResource(R.string.image_search_preview_title)
    var previewTitle by remember { mutableStateOf(defaultPreviewTitle) }
    var dragOver by remember { mutableStateOf(false) }
    val pendingDragClip = remember { mutableStateOf<ClipData?>(null) }

    // 绑定外部图片拖入监听
    DisposableEffect(hostView) {
        val listener = View.OnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    dragOver = true
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    dragOver = false
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    dragOver = false
                    ComponentFloatOverlayWindow.restoreAfterExternalDrag(hostView)
                    val rejectedClip = pendingDragClip.value
                    pendingDragClip.value = null
                    if (!event.result && rejectedClip != null &&
                        !ClipboardDragShareFallback.shareToForegroundHost(context, rejectedClip)
                    ) {
                        ImageSearchPlatformActions.showToast(
                            context,
                            resources.getString(R.string.history_drag_unsupported),
                        )
                    }
                    true
                }
                DragEvent.ACTION_DROP -> {
                    dragOver = false
                    val uri = ImageSearchPlatformActions.extractImageUriFromDragEvent(event)
                    if (uri != null) {
                        ImageSearchSessionBus.submitUri(context, uri)
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
        hostView.setOnDragListener(listener)
        onDispose {
            hostView.setOnDragListener(null)
        }
    }

    val startGalleryPick = {
        ImageSearchPickerActivity.start(context, state.activeProvider)
    }
    val startScreenCapture = {
        ImageSearchSessionBus.captureScreenForSearch(
            context = context,
            onBeforeCapture = onHideHostForCapture,
            onAfterCapture = onRestoreHostAfterCapture,
        )
    }
    val startClipboardPick = {
        scope.launch {
            val result = ImageSearchPlatformActions.pickLatestClipboardImage(context)
            result.onSuccess { bmp ->
                ImageSearchSessionBus.submitBitmap(bmp)
            }.onFailure { err ->
                ImageSearchPlatformActions.showToast(
                    context,
                    err.message ?: resources.getString(R.string.image_search_clipboard_empty),
                )
            }
        }
        Unit
    }

    // ── 与外层面板协商滑动权（契约见 WidgetScrollProbe）──────────────────────────
    // 待机页 / 结果卡片页：两套网格各自到边界才把纵向滚动交还面板；标签条与 Google 子 tab 条同理。
    // WEB 模式：内容是 WebView，滚动由它自己处理，面板在内容区让位（与没有 probe 时的兜底一致）。
    var contentBounds by remember { mutableStateOf(Rect.Zero) }
    val standbyGridState = rememberLazyGridState()
    var standbyGridBounds by remember { mutableStateOf(Rect.Zero) }
    val resultGridState = rememberLazyStaggeredGridState()
    var resultGridBounds by remember { mutableStateOf(Rect.Zero) }
    val tagsScrollState = rememberScrollState()
    var tagsBounds by remember { mutableStateOf(Rect.Zero) }
    val subTabScrollState = rememberScrollState()
    var subTabBounds by remember { mutableStateOf(Rect.Zero) }

    RegisterWidgetScrollProbe(state.viewMode, state.hasSourceImage) {
        object : WidgetScrollProbe {
            override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                if (delta == 0f) return false
                val point = Offset(x, y)
                if (axis != 0) {
                    if (tagsBounds.contains(point)) {
                        return if (delta < 0f) tagsScrollState.canScrollForward else tagsScrollState.canScrollBackward
                    }
                    if (subTabBounds.contains(point)) {
                        return if (delta < 0f) subTabScrollState.canScrollForward else subTabScrollState.canScrollBackward
                    }
                    // WEB：WebView 自己横向平移，面板让位。
                    return state.viewMode == ImageSearchViewMode.WEB && contentBounds.contains(point)
                }
                if (state.viewMode == ImageSearchViewMode.WEB) {
                    return contentBounds.contains(point)
                }
                if (state.hasSourceImage) {
                    if (!resultGridBounds.contains(point)) return false
                    return if (delta < 0f) resultGridState.canScrollForward else resultGridState.canScrollBackward
                }
                if (!standbyGridBounds.contains(point)) return false
                return if (delta < 0f) standbyGridState.canScrollForward else standbyGridState.canScrollBackward
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(outerShape)
            .background(outerFill)
            .then(
                if (isFloatBlurred) Modifier else Modifier.border(1.dp, outerBorder, outerShape),
            )
            .padding(top = topExtraPadding, bottom = bottomExtraPadding),
    ) {
        if (!state.hasSourceImage) {
            StandbyContent(
                cardBg = cardBg,
                surfaceMuted = surfaceMuted,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                textHint = textHint,
                gridState = standbyGridState,
                onGridBounds = { standbyGridBounds = it },
                onPickGallery = startGalleryPick,
                onCaptureScreen = startScreenCapture,
                onPickClipboard = startClipboardPick,
                onSelectThumb = { thumb ->
                    scope.launch {
                        val full = ImageSearchPlatformActions.loadFullThumbBitmap(context, thumb)
                        if (full != null) {
                            ImageSearchSessionBus.submitBitmap(full)
                        } else {
                            ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_read_failed))
                        }
                    }
                },
            )
        } else {
            val provider = state.activeProvider
            val response = state.responses[provider]
            val isLoading = provider in state.loadingProviders
            val extractedItems = state.webViewExtractedItems[provider].orEmpty()
            val apiItems = response?.items.orEmpty()
            val displayItems = if (apiItems.isNotEmpty()) apiItems else extractedItems
            val isGoogleExtracting = response?.requiresWebViewExtraction == true &&
                response.webFallbackUrl.isNotBlank() &&
                displayItems.isEmpty() &&
                response.errorMessage == null &&
                state.viewMode == ImageSearchViewMode.CARDS

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { contentBounds = it.boundsInRoot() },
                ) {
                    // 当 Google 需要 WebView DOM 抽取时，即使在 CARDS 模式也挂载一个隐身/底层 WebView 执行抽取；
                    // 在 WEB 模式则直接作为主内容全屏展示。
                    val webUrl = response?.webFallbackUrl.orEmpty()
                    if (webUrl.isNotBlank() && (state.viewMode == ImageSearchViewMode.WEB || isGoogleExtracting)) {
                        val isVisibleWeb = state.viewMode == ImageSearchViewMode.WEB
                        CompanionSearchWebView(
                            url = webUrl,
                            provider = provider,
                            cookies = response?.webViewCookies.orEmpty(),
                            enableDomExtraction = response?.requiresWebViewExtraction == true && extractedItems.isEmpty(),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .alpha(if (isVisibleWeb) 1f else 0.01f),
                        )
                    }

                    if (state.viewMode == ImageSearchViewMode.CARDS) {
                        when {
                            isLoading -> {
                                LoadingStateView(
                                    message = stringResource(
                                        R.string.image_search_searching_via,
                                        stringResource(provider.displayNameRes),
                                    ),
                                    webUrl = webUrl,
                                    cardBg = cardBg,
                                    textSecondary = textSecondary,
                                    onSwitchWeb = { ImageSearchSessionBus.setViewMode(ImageSearchViewMode.WEB) },
                                    onOpenBrowser = { ImageSearchPlatformActions.openExternalUrl(context, webUrl) },
                                )
                            }
                            isGoogleExtracting -> {
                                LoadingStateView(
                                    message = stringResource(R.string.image_search_google_extracting),
                                    webUrl = webUrl,
                                    cardBg = cardBg,
                                    textSecondary = textSecondary,
                                    onSwitchWeb = { ImageSearchSessionBus.setViewMode(ImageSearchViewMode.WEB) },
                                    onOpenBrowser = { ImageSearchPlatformActions.openExternalUrl(context, webUrl) },
                                )
                            }
                            response?.errorMessage != null -> {
                                ErrorStateView(
                                    message = response.errorMessage,
                                    textHint = textHint,
                                    cardBg = cardBg,
                                    onRetry = { ImageSearchSessionBus.retryCurrentProvider() },
                                )
                            }
                            displayItems.isEmpty() -> {
                                EmptyResultView(
                                    webUrl = webUrl,
                                    textHint = textHint,
                                    cardBg = cardBg,
                                    onSwitchWeb = { ImageSearchSessionBus.setViewMode(ImageSearchViewMode.WEB) },
                                    onRetry = { ImageSearchSessionBus.retryCurrentProvider() },
                                )
                            }
                            else -> {
                                ResultCardsGridView(
                                    items = displayItems,
                                    tags = response?.bestGuessTags.orEmpty(),
                                    cardBg = cardBg,
                                    textPrimary = textPrimary,
                                    textHint = textHint,
                                    gridState = resultGridState,
                                    onGridBounds = { resultGridBounds = it },
                                    tagsScrollState = tagsScrollState,
                                    onTagsBounds = { tagsBounds = it },
                                    onTagClick = { tag ->
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("ImageSearchTag", tag))
                                        ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_tag_copied, tag))
                                    },
                                    onItemMoreClick = { item -> activeMenuItem = item },
                                    onItemLongDrag = { item ->
                                        scope.launch {
                                            ImageSearchPlatformActions.startResultImageDrag(
                                                context = context,
                                                view = hostView,
                                                thumbUrl = item.thumbUrl,
                                                originalUrl = item.originalUrl,
                                                onStarted = { clip ->
                                                    pendingDragClip.value = clip
                                                    ComponentFloatOverlayWindow.hideForExternalDrag(hostView)
                                                    onDragStarted()
                                                },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    } else if (webUrl.isBlank()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (isLoading) R.string.image_search_uploading_web else R.string.image_search_no_web_view,
                                ),
                                color = textHint,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }

                // Google 子 tab 栏（AI 模式 / 全部 / 完全匹配 / 外观匹配）
                val tabs = provider.tabs()
                if (tabs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    GoogleSubTabBar(
                        tabs = tabs,
                        activeTabId = state.activeTabIds[provider.id] ?: provider.defaultTabId,
                        surfaceBg = cardBg,
                        textColor = textPrimary,
                        scrollState = subTabScrollState,
                        onBounds = { subTabBounds = it },
                        onSelectTab = { tab -> ImageSearchSessionBus.selectTab(provider, tab.id) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 常驻底栏
                SearchBottomBar(
                    sourceBitmap = state.sourceBitmap,
                    activeProvider = provider,
                    enabledProviders = state.sourceSettings.enabledProviders,
                    viewMode = state.viewMode,
                    canOpenWeb = response?.webFallbackUrl?.isNotBlank() == true,
                    surfaceBg = cardBg,
                    mutedBg = surfaceMuted,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onOpenSourceMenu = { showSourceMenu = !showSourceMenu },
                    onLongPressSourceThumb = {
                        state.sourceBitmap?.let { bmp ->
                            previewTitle = defaultPreviewTitle
                            previewBitmap = bmp
                        }
                    },
                    onSelectProvider = { p -> ImageSearchSessionBus.selectProvider(p) },
                    onToggleViewMode = {
                        val next = if (state.viewMode == ImageSearchViewMode.CARDS) {
                            ImageSearchViewMode.WEB
                        } else {
                            ImageSearchViewMode.CARDS
                        }
                        ImageSearchSessionBus.setViewMode(next)
                    },
                )
            }
        }

        // 外部拖入提示胶囊
        if (dragOver) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .shadow(8.dp, RoundedCornerShape(20.dp), clip = false)
                    .clip(RoundedCornerShape(20.dp))
                    .background(BrandBlue)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.image_search_drop_to_search),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 图片来源菜单（图六）
        if (showSourceMenu) {
            ImageSourceMenuOverlay(
                hasSourceImage = state.hasSourceImage,
                onDismiss = { showSourceMenu = false },
                onPreviewOriginal = {
                    state.sourceBitmap?.let { bmp ->
                        previewTitle = defaultPreviewTitle
                        previewBitmap = bmp
                    }
                },
                onPickGallery = startGalleryPick,
                onCaptureScreen = startScreenCapture,
                onPickClipboard = startClipboardPick,
            )
        }

        // 结果卡操作菜单
        val menuItem = activeMenuItem
        if (menuItem != null) {
            ImageResultActionMenuOverlay(
                item = menuItem,
                onDismiss = { activeMenuItem = null },
                onOpenSource = {
                    ImageSearchPlatformActions.openExternalUrl(context, menuItem.pageUrl)
                },
                onPinImage = {
                    scope.launch {
                        val bmp = ImageSearchSessionBus.loadNetworkBitmapCached(
                            menuItem.originalUrl.ifBlank { menuItem.thumbUrl },
                        )
                        if (bmp != null) {
                            ImageSearchPlatformActions.pinBitmapToScreen(context, bmp)
                        } else {
                            ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_load_failed))
                        }
                    }
                },
                onCopyImage = {
                    scope.launch {
                        val bmp = ImageSearchSessionBus.loadNetworkBitmapCached(
                            menuItem.originalUrl.ifBlank { menuItem.thumbUrl },
                        )
                        if (bmp != null) {
                            ImageSearchPlatformActions.copyBitmapToClipboard(context, bmp)
                        } else {
                            ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_load_failed))
                        }
                    }
                },
                onSaveImage = {
                    scope.launch {
                        val bmp = ImageSearchSessionBus.loadNetworkBitmapCached(
                            menuItem.originalUrl.ifBlank { menuItem.thumbUrl },
                        )
                        if (bmp != null) {
                            ImageSearchPlatformActions.saveBitmapToGallery(context, bmp)
                        } else {
                            ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_load_failed))
                        }
                    }
                },
                onSearchWithImage = {
                    scope.launch {
                        val bmp = ImageSearchSessionBus.loadNetworkBitmapCached(
                            menuItem.originalUrl.ifBlank { menuItem.thumbUrl },
                        )
                        if (bmp != null) {
                            ImageSearchSessionBus.submitBitmap(bmp)
                        } else {
                            ImageSearchPlatformActions.showToast(context, resources.getString(R.string.image_search_load_failed))
                        }
                    }
                },
            )
        }

        // 原图预览浮层（图七）
        val pBitmap = previewBitmap
        if (pBitmap != null) {
            ImageOriginalPreviewOverlay(
                bitmap = pBitmap,
                title = previewTitle,
                onDismiss = { previewBitmap = null },
                onPin = { ImageSearchPlatformActions.pinBitmapToScreen(context, pBitmap) },
                onCopy = {
                    scope.launch { ImageSearchPlatformActions.copyBitmapToClipboard(context, pBitmap) }
                },
                onSave = {
                    scope.launch { ImageSearchPlatformActions.saveBitmapToGallery(context, pBitmap) }
                },
            )
        }
    }
}

@Composable
private fun StandbyContent(
    cardBg: Color,
    surfaceMuted: Color,
    textPrimary: Color,
    textSecondary: Color,
    textHint: Color,
    gridState: LazyGridState,
    onGridBounds: (Rect) -> Unit,
    onPickGallery: () -> Unit,
    onCaptureScreen: () -> Unit,
    onPickClipboard: () -> Unit,
    onSelectThumb: (ImageSearchPlatformActions.RecentClipboardThumb) -> Unit,
) {
    DisposableEffect(Unit) {
        onDispose { onGridBounds(Rect.Zero) }
    }
    val context = LocalContext.current
    val recentThumbs by produceState<List<ImageSearchPlatformActions.RecentClipboardThumb>>(
        initialValue = emptyList(),
        key1 = context,
    ) {
        value = ImageSearchPlatformActions.loadRecentClipboardImages(context, limit = 12)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StandbyEntryCard(
                icon = Icons.Rounded.PhotoLibrary,
                title = stringResource(R.string.image_search_pick_gallery_title),
                subtitle = stringResource(R.string.image_search_pick_gallery_sub),
                cardBg = cardBg,
                titleColor = textPrimary,
                subtitleColor = textSecondary,
                onClick = onPickGallery,
            )
            StandbyEntryCard(
                icon = Icons.Rounded.Crop,
                title = stringResource(R.string.image_search_pick_screenshot_title),
                subtitle = stringResource(R.string.image_search_pick_screenshot_sub),
                cardBg = cardBg,
                titleColor = textPrimary,
                subtitleColor = textSecondary,
                onClick = onCaptureScreen,
            )
            StandbyEntryCard(
                icon = Icons.Rounded.ContentPaste,
                title = stringResource(R.string.image_search_pick_clipboard_title),
                subtitle = stringResource(R.string.image_search_pick_clipboard_sub),
                cardBg = cardBg,
                titleColor = textPrimary,
                subtitleColor = textSecondary,
                onClick = onPickClipboard,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.image_search_recent_clipboard),
                color = textSecondary,
                fontSize = 12.sp,
            )
            Text(
                text = stringResource(R.string.image_search_drag_supported),
                color = textHint,
                fontSize = 11.5.sp,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (recentThumbs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.image_search_empty_guide),
                    color = textHint,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { onGridBounds(it.boundsInRoot()) },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(recentThumbs, key = { it.id }) { thumb ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(surfaceMuted)
                            .clickable { onSelectThumb(thumb) },
                    ) {
                        if (!thumb.bitmap.isRecycled) {
                            Image(
                                bitmap = thumb.bitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.image_search_pick_clipboard_title),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.StandbyEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    cardBg: Color,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(BrandBlue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            color = titleColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = subtitleColor,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LoadingStateView(
    message: String,
    webUrl: String,
    cardBg: Color,
    textSecondary: Color,
    onSwitchWeb: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = BrandBlue,
            strokeWidth = 2.6.dp,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            color = textSecondary,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (webUrl.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CapsuleButton(stringResource(R.string.image_search_switch_web), cardBg, BrandBlue, onSwitchWeb)
                CapsuleButton(stringResource(R.string.clipboard_card_menu_browser), cardBg, Color(0xCC000000), onOpenBrowser)
            }
        }
    }
}

@Composable
private fun ErrorStateView(
    message: String,
    textHint: Color,
    cardBg: Color,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            color = Color(0xFFD93025),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.image_search_try_other_source),
            color = textHint,
            fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        CapsuleButton(stringResource(R.string.hot_news_retry), cardBg, BrandBlue, onRetry)
    }
}

@Composable
private fun EmptyResultView(
    webUrl: String,
    textHint: Color,
    cardBg: Color,
    onSwitchWeb: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.image_search_no_similar_found),
            color = textHint,
            fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (webUrl.isNotBlank()) {
                CapsuleButton(stringResource(R.string.image_search_web_view_short), cardBg, BrandBlue, onSwitchWeb)
            }
            CapsuleButton(stringResource(R.string.hot_news_retry), cardBg, BrandBlue, onRetry)
        }
    }
}

@Composable
private fun CapsuleButton(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ResultCardsGridView(
    items: List<ImageSearchResultItem>,
    tags: List<String>,
    cardBg: Color,
    textPrimary: Color,
    textHint: Color,
    gridState: LazyStaggeredGridState,
    onGridBounds: (Rect) -> Unit,
    tagsScrollState: ScrollState,
    onTagsBounds: (Rect) -> Unit,
    onTagClick: (String) -> Unit,
    onItemMoreClick: (ImageSearchResultItem) -> Unit,
    onItemLongDrag: (ImageSearchResultItem) -> Unit,
) {
    // 结果区换页 / 重新搜索时会整块摘除：区域作废，别让残留矩形继续拦面板手势。
    DisposableEffect(Unit) {
        onDispose {
            onGridBounds(Rect.Zero)
            onTagsBounds(Rect.Zero)
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (tags.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(tagsScrollState)
                    .onGloballyPositioned { onTagsBounds(it.boundsInRoot()) }
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFEAF1FF))
                            .clickable { onTagClick(tag) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tag,
                            color = BrandBlue,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { onGridBounds(it.boundsInRoot()) },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalItemSpacing = 8.dp,
            contentPadding = PaddingValues(bottom = 4.dp),
        ) {
            items(items, key = { it.id }) { item ->
                ResultStaggeredCard(
                    item = item,
                    cardBg = cardBg,
                    textPrimary = textPrimary,
                    textHint = textHint,
                    onClick = { onItemMoreClick(item) },
                    onLongPress = { onItemLongDrag(item) },
                )
            }
        }
    }
}

@Composable
private fun ResultStaggeredCard(
    item: ImageSearchResultItem,
    cardBg: Color,
    textPrimary: Color,
    textHint: Color,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.thumbUrl) {
        value = ImageSearchSessionBus.loadNetworkBitmapCached(item.thumbUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 110.dp, max = 240.dp)
                .aspectRatio(item.aspectRatio)
                .background(Color(0x14000000)),
        ) {
            val bmp = thumbBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // 图一、图二、图六：图片右下角 `⋮` 圆钮
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xCCFFFFFF))
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.clipboard_card_more),
                    tint = Color(0xE6000000),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = item.title.ifBlank { item.domain.ifBlank { stringResource(R.string.image_search_similar_image) } },
                color = textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                item.domain.takeIf { it.isNotBlank() },
                item.dimensionText.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = textHint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GoogleSubTabBar(
    tabs: List<WebImageSearchTab>,
    activeTabId: String,
    surfaceBg: Color,
    textColor: Color,
    scrollState: ScrollState,
    onBounds: (Rect) -> Unit,
    onSelectTab: (WebImageSearchTab) -> Unit,
) {
    DisposableEffect(Unit) {
        onDispose { onBounds(Rect.Zero) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { tab ->
            val selected = tab.id == activeTabId
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (selected) BrandBlue else surfaceBg)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    color = if (selected) Color.White else textColor,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun SearchBottomBar(
    sourceBitmap: Bitmap?,
    activeProvider: WebImageSearchProvider,
    enabledProviders: List<WebImageSearchProvider>,
    viewMode: ImageSearchViewMode,
    canOpenWeb: Boolean,
    surfaceBg: Color,
    mutedBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    onOpenSourceMenu: () -> Unit,
    onLongPressSourceThumb: () -> Unit,
    onSelectProvider: (WebImageSearchProvider) -> Unit,
    onToggleViewMode: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 左：原图缩略图 + 下拉箭头
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(surfaceBg)
                .combinedClickable(
                    onClick = onOpenSourceMenu,
                    onLongClick = onLongPressSourceThumb,
                )
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(mutedBg),
            ) {
                if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                    Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.image_search_source_image_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.image_search_source_menu_cd),
                tint = textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        // 中：搜狗 / Yandex / 谷歌 分段胶囊
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(surfaceBg)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WebImageSearchProvider.entries.forEach { provider ->
                val enabled = provider in enabledProviders
                val selected = provider == activeProvider
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(17.dp))
                        .background(if (selected) BrandBlue else Color.Transparent)
                        .alpha(if (enabled) 1f else 0.4f)
                        .clickable(enabled = enabled) { onSelectProvider(provider) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(provider.shortLabelRes),
                        color = if (selected) Color.White else textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }

        // 右：切换网页/卡片视图圆形按钮
        val isWeb = viewMode == ImageSearchViewMode.WEB
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(surfaceBg)
                .alpha(if (canOpenWeb || isWeb) 1f else 0.45f)
                .clickable(enabled = canOpenWeb || isWeb, onClick = onToggleViewMode),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isWeb) Icons.Rounded.GridView else Icons.Rounded.OpenInNew,
                contentDescription = stringResource(
                    if (isWeb) R.string.image_search_switch_card else R.string.image_search_switch_web,
                ),
                tint = if (isWeb) BrandBlue else textPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}
