package com.slideindex.app.overlay.pickresult

import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.rememberOverlayShadowEnabled

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.barcode.BarcodeScanResult
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.canBlurInOverlay
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.overlayBottomPanelMaxHeightFraction
import com.slideindex.app.overlay.overlayBottomPanelMaxWidth
import com.slideindex.app.overlay.overlayBottomPanelWidth
import com.slideindex.app.overlay.overlayContainerHeightDp
import com.slideindex.app.overlay.overlayContainerWidthDp
import com.slideindex.app.overlay.overlayIsLandscape
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.settings.launchPolicyLongPressEligible
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.abs
import kotlin.math.roundToInt

val PANEL_MIN_IMAGE_HEIGHT = 48.dp

/** 面板最小总高度：自定义落位把底部间距调得很大时，仍留一块可用高度，不至于压成一条。 */
val PANEL_MIN_TOTAL_HEIGHT = 160.dp

val PANEL_VERTICAL_PADDING = 12.dp
val PANEL_ACTION_BAR_BOTTOM_GAP = 20.dp
val TEXT_IMAGE_DIVIDER_HEIGHT = 10.dp

/** 编辑态在正文高度之外额外留的高度（工具条 + 动作栏）。 */
val EDIT_MODE_EXTRA_HEIGHT = 132.dp
const val LANDSCAPE_DUAL_COLUMN_TEXT_WEIGHT = 0.52f
const val LANDSCAPE_DUAL_COLUMN_AUX_WEIGHT = 0.48f
const val AUXILIARY_COLLAPSE_ANIMATION_MS = 280
const val AUXILIARY_COLLAPSE_DRAG_THRESHOLD = 0.35f
const val EDIT_MODE_ANIMATION_MS = 280

@Stable
class AuxiliaryCollapseController(
    initialCollapseProgress: Float = 0f,
    initialSearchCollapseProgress: Float = 0f
) {
    private var totalCollapsiblePx by mutableFloatStateOf(1f)
    private var totalSearchCollapsiblePx by mutableFloatStateOf(1f)

    var collapseProgress by mutableFloatStateOf(initialCollapseProgress)
        private set
    // 保留最近一次布局采用的进度，手指在回弹途中再次按下时从当前位置接手。
    var displayedCollapseProgress = initialCollapseProgress
    var searchCollapseProgress by mutableFloatStateOf(initialSearchCollapseProgress)
        private set
    var isDragging by mutableStateOf(false)
        private set
    var isSearchDragging by mutableStateOf(false)
        private set

    fun updateTotalCollapsiblePx(px: Float) {
        totalCollapsiblePx = px.coerceAtLeast(1f)
    }

    fun updateTotalSearchCollapsiblePx(px: Float) {
        totalSearchCollapsiblePx = px.coerceAtLeast(1f)
    }

    fun applyDrag(deltaPx: Float) {
        if (!isDragging) collapseProgress = displayedCollapseProgress
        isDragging = true
        isSearchDragging = false
        collapseProgress = (collapseProgress + deltaPx / totalCollapsiblePx).coerceIn(0f, 1f)
    }

    fun applySearchDrag(deltaPx: Float) {
        isDragging = true
        isSearchDragging = true
        searchCollapseProgress =
            (searchCollapseProgress + deltaPx / totalSearchCollapsiblePx).coerceIn(0f, 1f)
    }

    fun endDrag(onSettled: (expanded: Boolean) -> Unit) {
        isDragging = false
        isSearchDragging = false
        val target = if (collapseProgress > AUXILIARY_COLLAPSE_DRAG_THRESHOLD) 1f else 0f
        collapseProgress = target
        onSettled(target < 0.5f)
    }

    fun endSearchDrag(onSettled: (expanded: Boolean) -> Unit) {
        isDragging = false
        isSearchDragging = false
        val target = if (searchCollapseProgress > AUXILIARY_COLLAPSE_DRAG_THRESHOLD) 1f else 0f
        searchCollapseProgress = target
        onSettled(target < 0.5f)
    }

    fun setExpanded(expanded: Boolean) {
        if (isDragging) return
        val target = if (expanded) 0f else 1f
        if (abs(collapseProgress - target) < 0.001f) return
        collapseProgress = target
    }

    fun setSearchExpanded(expanded: Boolean) {
        if (isDragging) return
        val target = if (expanded) 0f else 1f
        if (abs(searchCollapseProgress - target) < 0.001f) return
        searchCollapseProgress = target
    }
}

@Composable
fun PickResultAuxiliaryImageBlock(
    sectionHeight: Dp,
    alphaFactor: Float,
    sectionExpanded: Boolean,
    screenshot: Bitmap?,
    panelImages: List<Bitmap>,
    currentImageIndex: Int,
    panelImageDisplaySize: PickResultImageDisplaySize,
    searchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    onSaveScreenshot: () -> Unit,
    onSaveScreenshotLongClick: (() -> Unit)? = null,
    onShareScreenshot: () -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareScreenshot]（弹面板）。 */
    onShareScreenshotToDefault: (() -> Boolean)? = null,
    /** 长按图片底栏的分享键 = 起系统拖拽；null 时不挂。 */
    onStartImageDrag: (() -> Unit)? = null,
    onImageSearch: () -> Unit,
    onImageShareEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onPinImageToScreen: () -> Unit,
    onStashImage: () -> Unit,
    onImageClick: () -> Unit,
    /** 工具栏「查看图片」：打开面板内全屏查看器；null 时不显示按钮。 */
    onViewImage: (() -> Unit)? = null,
    onCopyImage: (() -> Unit)? = null,
    onImageIndexChange: (Int) -> Unit,
    onSectionExpandedChange: (Boolean) -> Unit,
    showImageSearchBar: Boolean = true,
    showImageShareGrid: Boolean = false,
    imageToolbarPosition: com.slideindex.app.settings.PickResultImageToolbarPosition =
        com.slideindex.app.settings.PickResultImageToolbarPosition.LEFT,
    iconBarEnabled: Boolean = false,
    iconBarOrder: List<String> = emptyList(),
    iconBarHidden: Set<String> = emptySet(),
    collapseDragActive: Boolean = false,
    auxiliaryDragEnabled: Boolean = false,
    onDragEnd: () -> Unit = {},
    applyDrag: (Float) -> Unit = {}
) {
    if (sectionHeight <= 0.dp) return

    PickResultImageSection(
        screenshot = screenshot,
        panelImages = panelImages,
        currentImageIndex = currentImageIndex,
        imageDisplaySize = panelImageDisplaySize,
        searchEngines = searchEngines,
        showImageSearchBar = showImageSearchBar,
        showImageShareGrid = showImageShareGrid,
        imageToolbarPosition = imageToolbarPosition,
        iconBarEnabled = iconBarEnabled,
        iconBarOrder = iconBarOrder,
        iconBarHidden = iconBarHidden,
        modifier = Modifier
            .fillMaxWidth()
            .height(sectionHeight)
            .graphicsLayer {
                alpha = alphaFactor
                if (collapseDragActive) {
                    clip = true
                }
            }
            .clipToBounds()
            .then(
                if (auxiliaryDragEnabled) {
                    Modifier.pickResultLinkedVerticalDrag(
                        onDragDelta = { dragAmount -> applyDrag(-dragAmount) },
                        onDragEnd = onDragEnd
                    )
                } else {
                    Modifier
                }
            ),
        onSave = onSaveScreenshot,
        onSaveLongClick = onSaveScreenshotLongClick,
        onShare = onShareScreenshot,
        onShareToDefault = onShareScreenshotToDefault,
        onStartDrag = onStartImageDrag,
        onImageSearch = onImageSearch,
        onShareEngineClick = onImageShareEngineClick,
        onPinToScreen = onPinImageToScreen,
        onStash = onStashImage,
        onImageClick = onImageClick,
        onViewImage = onViewImage,
        onCopyImage = onCopyImage,
        onImageIndexChange = onImageIndexChange,
        sectionExpanded = sectionExpanded,
        onSectionExpandedChange = onSectionExpandedChange
    )
}

@Composable
fun PickResultTextImageDividerBlock(
    dividerHeight: Dp,
    alphaFactor: Float,
    hasAuxiliaryCollapse: Boolean,
    onDragEnd: () -> Unit,
    applyDrag: (Float) -> Unit,
    /** 平铺模式：两段之间画一条细线，替代原来的卡片边界（反馈 #401）。 */
    showHairline: Boolean = false
) {
    if (dividerHeight <= 0.dp) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(dividerHeight)
            .clipToBounds()
            .then(
                if (hasAuxiliaryCollapse) {
                    Modifier.pointerInput(onDragEnd, applyDrag) {
                        detectVerticalDragGestures(
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd
                        ) { _, dragAmount ->
                            applyDrag(-dragAmount)
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (showHairline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f * alphaFactor),
                    ),
            )
        }
    }
}

@Composable
fun PickResultAuxiliarySearchBlock(
    searchDividerHeight: Dp,
    searchGridHeight: Dp,
    alphaFactor: Float,
    panelSearchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    activeText: String,
    searchEngineGridColumns: Int,
    searchEngineGridRows: Int,
    searchEngineShowLabels: Boolean,
    appSettings: AppSettings,
    onSearchEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onDragEnd: () -> Unit,
    applyDrag: (Float) -> Unit,
    collapseDragActive: Boolean = false,
    auxiliaryDragEnabled: Boolean = false
) {
    val density = LocalDensity.current
    if (searchDividerHeight > 0.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(searchDividerHeight)
                .clipToBounds()
                .pointerInput(onDragEnd, applyDrag) {
                    detectVerticalDragGestures(
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd
                    ) { _, dragAmount ->
                        applyDrag(dragAmount)
                    }
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (searchGridHeight <= 0.dp) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(searchGridHeight)
            .graphicsLayer {
                alpha = alphaFactor
                if (collapseDragActive) {
                    clip = true
                }
            }
            .clipToBounds()
            .onSizeChanged { size ->
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickSearchBlock",
                    "h=${size.height}px ${with(density) { size.height.toDp() }} " +
                        "requested=$searchGridHeight",
                )
            }
            .then(
                if (auxiliaryDragEnabled) {
                    Modifier.pickResultLinkedVerticalDrag(
                        onDragDelta = applyDrag,
                        onDragEnd = onDragEnd
                    )
                } else {
                    Modifier
                }
            )
    ) {
        PickResultTextSearchGrid(
            engines = panelSearchEngines,
            query = activeText,
            columns = searchEngineGridColumns,
            rows = searchEngineGridRows,
            showLabels = searchEngineShowLabels,
            longPressEnabled = appSettings.launchPolicyLongPressEligible(),
            onEngineClick = onSearchEngineClick,
            iconShape = appSettings.searchEngineIconShape,
            globalIconShape = appSettings.globalIconShape,
        )
    }
}

@Composable
fun PickResultPanelTextSlot(
    revealToken: Int?,
    sessionToken: Int,
    panelRevealed: Boolean,
    onInitialTextReady: (() -> Unit)?,
    reserveLoadingHeight: Boolean,
    syncBodyWithCollapse: Boolean,
    useExpandedLayout: Boolean,
    compactBodyMaxHeight: Dp,
    onBrowseBodyHeight: (Int) -> Unit,
    text: String,
    textMode: PickResultTextMode,
    textSource: PickResultTextSource,
    textSizeSp: Float,
    ocrAvailable: Boolean,
    a11yAvailable: Boolean,
    ocrLoading: Boolean,
    forceOcrChip: Boolean = false,
    barcodeResults: List<BarcodeScanResult>,
    showingTranslation: Boolean,
    translateLoading: Boolean,
    showBackgroundOcrAction: Boolean,
    auxiliaryDragEnabled: Boolean,
    activeText: String,
    /** 来源芯片外观；默认胶囊，旧调用方不改。 */
    sourceChipStyle: com.slideindex.app.settings.PickResultSourceChipStyle =
        com.slideindex.app.settings.PickResultSourceChipStyle.PILL,
    onTextModeChange: (PickResultTextMode) -> Unit,
    onTextChange: (String) -> Unit,
    onBackgroundOcr: () -> Unit,
    onTextSourceChange: (PickResultTextSource) -> Unit,
    onActiveTextChange: (String) -> Unit,
    onShareText: (String) -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareText]（弹面板）。 */
    onShareTextToDefault: ((String) -> Boolean)? = null,
    /** 长按文字底栏的分享键 = 起系统拖拽；null 时不挂。 */
    onStartTextDrag: ((String) -> Unit)? = null,
    onProcessText: (String, PickResultProcessTextTarget) -> Unit,
    onCopy: (String, CopyTrigger) -> Unit,
    /** 「复制后清选择」请求计数，透传到 [PickResultInteractiveTextSection]。 */
    clearSelectionRequest: Int = 0,
    onTranslate: (String) -> Unit,
    /** 长按翻译键：切换目标语言；null 时不挂长按。 */
    onTranslateLongClick: (() -> Unit)? = null,
    onRemoveSpaces: (String, Boolean) -> Unit,
    onZoomText: (Boolean) -> Unit,
    onToolbarDragDelta: (Float) -> Unit,
    onActionBarDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onSearchDragEnd: () -> Unit = onDragEnd,
    onPinTextToScreen: (String) -> Unit,
    onStashText: (String) -> Unit,
    onGenerateQr: (String) -> Unit,
    actionBarBottomPadding: Dp,
    actionBarDragActive: Boolean = false,
    autoSelectAll: Boolean = false,
    showSearch: Boolean = false,
    searchSelected: Boolean = false,
    searchQuickLaunch: PickResultSearchQuickLaunch? = null,
    onToggleSearchGrid: () -> Unit = {},
    hasImageContent: Boolean = false,
    onImageSearch: (() -> Unit)? = null,
    onSaveScreenshot: (() -> Unit)? = null,
    onShareScreenshot: (() -> Unit)? = null,
    onTextScrollableChange: ((Boolean) -> Unit)? = null,
    resolveLinkAppPreview: (suspend (String) -> Pair<androidx.compose.ui.graphics.ImageBitmap?, String?>)? = null,
) {
    val isDark = com.slideindex.app.ui.theme.LocalAppDarkTheme.current
    val cardBg = if (isDark) Color(0x10FFFFFF) else Color(0xB2FFFFFF)
    val cardBorder = if (isDark) Color(0x24FFFFFF) else Color(0x12000000)
    // 反馈 #401/#5：平铺只作用于「分段卡片」——去掉这两张卡的底色/描边/圆角与左右外扩，
    // 外层面板材质保持不变。
    val flatSection = rememberPickResultFlatMode()
    val sectionHorizontalPadding = if (flatSection) 4.dp else 16.dp

    androidx.compose.material3.Surface(
        modifier = if (useExpandedLayout) {
            Modifier
                .fillMaxSize()
                .padding(horizontal = sectionHorizontalPadding)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = sectionHorizontalPadding)
        },
        shape = if (flatSection) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
        color = if (flatSection) Color.Transparent else cardBg,
        border = if (flatSection) null else androidx.compose.foundation.BorderStroke(0.5.dp, cardBorder)
    ) {
        Box(
            modifier = if (useExpandedLayout) {
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            }
        ) {
            PickResultInteractiveTextSection(
                text = text,
                textMode = textMode,
                onTextModeChange = onTextModeChange,
                onTextChange = onTextChange,
                modifier = if (useExpandedLayout) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth()
                },
                textSizeSp = textSizeSp,
                textSource = textSource,
                ocrAvailable = ocrAvailable,
                forceOcrChip = forceOcrChip,
                a11yAvailable = a11yAvailable,
                ocrLoading = ocrLoading,
                barcodeResults = barcodeResults,
                showingTranslation = showingTranslation,
                translateLoading = translateLoading,
                showBackgroundOcrAction = showBackgroundOcrAction,
                onBackgroundOcr = onBackgroundOcr,
                onTextSourceChange = onTextSourceChange,
                sourceChipStyle = sourceChipStyle,
                pinActionBarOutside = true,
                revealToken = revealToken,
                sessionToken = sessionToken,
                panelRevealed = panelRevealed,
                onInitialTextReady = onInitialTextReady,
                reserveLoadingHeight = reserveLoadingHeight,
                syncBodyWithCollapse = syncBodyWithCollapse,
                expandTextBlock = useExpandedLayout,
                onBrowseBodyHeight = onBrowseBodyHeight,
                auxiliaryDragEnabled = auxiliaryDragEnabled,
                bodyMaxHeight = compactBodyMaxHeight,
                showSearch = showSearch,
                searchSelected = searchSelected,
                searchQuickLaunch = searchQuickLaunch,
                onSearch = { onToggleSearchGrid() },
                onActiveTextChange = onActiveTextChange,
                onShare = onShareText,
                onShareToDefault = onShareTextToDefault,
                onStartDrag = onStartTextDrag,
                onProcessText = onProcessText,
                onCopy = onCopy,
                clearSelectionRequest = clearSelectionRequest,
                onTranslate = onTranslate,
                onTranslateLongClick = onTranslateLongClick,
                onRemoveSpaces = onRemoveSpaces,
                onZoomText = onZoomText,
                onToolbarDragDelta = onToolbarDragDelta,
                onActionBarDragDelta = onActionBarDragDelta,
                onDragEnd = onDragEnd,
                onSearchDragEnd = onSearchDragEnd,
                onPinToScreen = { onPinTextToScreen(activeText) },
                onStash = { onStashText(activeText) },
                onGenerateQr = onGenerateQr,
                resolveLinkAppPreview = resolveLinkAppPreview,
                actionBarBottomPadding = actionBarBottomPadding,
                actionBarDragActive = actionBarDragActive,
                autoSelectAll = autoSelectAll,
                hasImageContent = hasImageContent,
                onImageSearch = onImageSearch,
                onSaveScreenshot = onSaveScreenshot,
                onShareScreenshot = onShareScreenshot,
                onTextScrollableChange = onTextScrollableChange,
            )
        }
    }
}

/**
 * ????????????????????state ????[content]??????????????
 * ?????? [onPanelBoundsInRoot] ???????????????????
 * [content] ??[freezeCollapseAnimation] ??????????true?????? snap ?? spring??
 */
@Composable
fun PickResultPanelSlideHost(
    selectionOffset: Offset?,
    /** 悬停取词控件的屏幕尺寸（px）；居中样式入退场据此从控件大小放大 / 缩回。 */
    selectionSize: androidx.compose.ui.geometry.Size? = null,
    panelRevealed: Boolean,
    onPanelHidden: () -> Unit,
    panelEnterAnimationMs: Int,
    panelExitAnimationMs: Int,
    onPanelBoundsInRoot: (ComposeRect) -> Unit,
    centered: Boolean = false,
    content: @Composable (freezeCollapseAnimation: Boolean) -> Unit
) {
    val density = LocalDensity.current
    val slideAnimationMs = if (panelRevealed) {
        panelEnterAnimationMs
    } else {
        panelExitAnimationMs
    }
    // 首个组合可能已经带着 panelRevealed=true 进来（无等待门控的入口）。先让过渡从 false 起步，
    // 下一帧再切到目标，保证入场一定从隐藏态开始而不是把整段展开吞掉。
    var motionTarget by remember { mutableStateOf(false) }
    LaunchedEffect(panelRevealed) {
        if (motionTarget != panelRevealed) motionTarget = panelRevealed
    }
    val motion = updateTransition(motionTarget, label = "pickPanelMotion")
    val travel by motion.animateFloat(
        transitionSpec = {
            if (slideAnimationMs <= 0) snap() else tween(
                slideAnimationMs,
                easing = if (targetState) FastOutSlowInEasing
                else FastOutLinearInEasing
            )
        },
        label = "pickPanelTravel"
    ) { if (it) 0f else 1f }
    val expansion by motion.animateFloat(
        transitionSpec = {
            if (slideAnimationMs <= 0) snap() else tween(
                slideAnimationMs,
                easing = FastOutSlowInEasing
            )
        },
        label = "pickPanelExpansion"
    ) { if (it) 1f else 0f }
    val visibility by motion.animateFloat(
        transitionSpec = {
            if (slideAnimationMs <= 0) snap() else tween(
                // 入场先让面板显出来，再让剩下的放大过程被看见；退场保持淡出略短于收缩。
                durationMillis = (slideAnimationMs * if (targetState) 0.30f else 0.85f).roundToInt(),
                easing = FastOutSlowInEasing
            )
        },
        label = "pickPanelAlpha"
    ) { if (it) 1f else 0f }
    val isPanelSlideAnimating = motion.isRunning || motion.currentState != motion.targetState ||
        motionTarget != panelRevealed
    val hidden = !panelRevealed && !isPanelSlideAnimating
    val view = LocalView.current
    val glass = remember(view) { LocalFrostedGlassDrawable(view) }
    val glassBounds = remember { RectF() }
    val spec = rememberOverlayMaterialSpec()
    val useGlass = spec.isPickResultCardBlurEnabled && canBlurInOverlay()
    DisposableEffect(glass) {
        onDispose { glass.clear() }
    }
    LaunchedEffect(hidden) {
        if (hidden) onPanelHidden()
    }
    val cornerPx = with(density) { PickResultPanelCardCorner.toPx() }
    val isDark = LocalAppDarkTheme.current

    // 阴影位图：Compose 的 Modifier.shadow（RenderNode elevation）在悬浮窗里不渲染，
    // 这里自己生成一张「中间透明、只在卡片外缘有模糊」的位图，画在卡片后面。
    val shadowPaddingPx = with(density) { 28.dp.toPx() }
    val shadowsEnabled = rememberOverlayShadowEnabled()
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val panelShadow by produceState<ImageBitmap?>(null, cardSize, isDark, shadowsEnabled) {
        if (!shadowsEnabled || cardSize.width <= 0 || cardSize.height <= 0) {
            value = null
            return@produceState
        }
        // 折叠/展开动画里尺寸会连续变化：等稳定 120ms 再生成，避免每帧做一次模糊。
        if (value != null) delay(120)
        value = withContext(Dispatchers.Default) {
            createPickPanelShadowBitmap(
                widthPx = cardSize.width,
                heightPx = cardSize.height,
                cornerPx = cornerPx,
                paddingPx = shadowPaddingPx,
                blurPx = with(density) { 18.dp.toPx() },
                dyPx = with(density) { 4.dp.toPx() },
                color = if (isDark) 0x8C000000.toInt() else 0x3D000000.toInt(),
            )
        }
    }

    // 面板自身（未受下面 graphicsLayer 影响）在窗口内的中心与尺寸，用来把取词控件的位置换算成位移。
    var panelRootCenter by remember { mutableStateOf(Offset.Zero) }
    var panelRootSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .onGloballyPositioned { coords ->
                val b = coords.boundsInRoot()
                panelRootCenter = b.center
                panelRootSize = IntSize(b.width.roundToInt(), b.height.roundToInt())
            }
            .graphicsLayer {
                val hasAnchor = centered && selectionOffset != null && selectionSize != null &&
                    selectionSize.width > 1f && selectionSize.height > 1f &&
                    panelRootSize.width > 0 && panelRootSize.height > 0
                if (hasAnchor) {
                    // 从悬停取词控件处放大到面板，退场反向缩回：位移与缩放共用 expansion 一个进度。
                    val dm = view.resources.displayMetrics
                    val loc = IntArray(2)
                    view.getLocationOnScreen(loc)
                    val anchorCenter = Offset(
                        selectionOffset!!.x + dm.widthPixels / 2f - loc[0],
                        selectionOffset.y + dm.heightPixels / 2f - loc[1],
                    )
                    val startX = (selectionSize!!.width / panelRootSize.width).coerceIn(0.12f, 0.96f)
                    val startY = (selectionSize.height / panelRootSize.height).coerceIn(0.12f, 0.96f)
                    val p = expansion
                    translationX = (anchorCenter.x - panelRootCenter.x) * (1f - p)
                    translationY = (anchorCenter.y - panelRootCenter.y) * (1f - p)
                    scaleX = startX + (1f - startX) * p
                    scaleY = startY + (1f - startY) * p
                } else {
                    val origin = selectionOffset ?: Offset(0f, 52.dp.toPx())
                    translationX = if (centered) {
                        travel * (origin.x * 0.24f).coerceIn(-48.dp.toPx(), 48.dp.toPx())
                    } else 0f
                    translationY = travel * if (centered) {
                        (origin.y * 0.24f).coerceIn(-72.dp.toPx(), 72.dp.toPx())
                    } else size.height
                    scaleX = 0.91f + 0.09f * expansion
                    scaleY = 0.84f + 0.16f * expansion
                }
            }
            .drawBehind {
                val shadow = panelShadow
                if (shadowsEnabled && shadow != null && visibility > 0f) {
                    val pad = shadowPaddingPx.roundToInt()
                    drawImage(
                        image = shadow,
                        dstOffset = IntOffset(-pad, -pad),
                        dstSize = IntSize(
                            size.width.roundToInt() + pad * 2,
                            size.height.roundToInt() + pad * 2,
                        ),
                        filterQuality = FilterQuality.Medium,
                        alpha = visibility,
                    )
                }
            }
            .clip(if (centered) PickResultPanelCardShape else PickResultBottomPanelShape)
            .graphicsLayer {
                alpha = visibility
                compositingStrategy = if (isPanelSlideAnimating) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .then(
                if (centered) {
                    Modifier.pickResultPanelCard()
                } else {
                    Modifier.pickResultBottomPanelCard(suppressShadow = true)
                }
            )
            .onSizeChanged { cardSize = it }
            .onGloballyPositioned { coords ->
                if (isPanelSlideAnimating || visibility == 0f) {
                    com.slideindex.app.diagnostic.EdgeDiag.log(
                        "pickCardFrame", "alpha=$visibility bounds=${coords.boundsInRoot()}"
                    )
                }
                if (visibility > 0f) {
                    onPanelBoundsInRoot(coords.boundsInRoot())
                }
            }
    ) {
        // 玻璃作为内容层里的一个铺满子层绘制（与旧版子组件同一图层/裁剪关系），
        // 但用 LocalFrostedGlassDrawable 直接传入面板的 visibility：等待时为 0，
        // 入退场同步淡入淡出，最后一帧 clear() 让系统移除模糊区域。
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val opacity = visibility
                    if (opacity <= 0.001f) {
                        glass.clear()
                    } else {
                        val tint = Color(spec.tintColor(isDark))
                        glassBounds.set(0f, 0f, size.width, size.height)
                        var drawn = false
                        if (useGlass) {
                            drawIntoCanvas { canvas ->
                                drawn = glass.draw(
                                    canvas = canvas.nativeCanvas,
                                    bounds = glassBounds,
                                    spec = spec,
                                    density = density.density,
                                    isDark = isDark,
                                    cornerRadiusPx = cornerPx,
                                    tintColor = tint.copy(alpha = tint.alpha * opacity).toArgb(),
                                    alpha = opacity
                                )
                            }
                        }
                        if (!drawn) {
                            glass.clear()
                            drawRoundRect(
                                color = Color(spec.solidFallbackColor(isDark)),
                                cornerRadius = CornerRadius(cornerPx),
                                alpha = opacity
                            )
                        }
                    }
                }
        )
        content(isPanelSlideAnimating)
    }
}

@Composable
fun PickResultCollapsePanelColumn(
    revealToken: Int?,
    sessionToken: Int,
    panelRevealed: Boolean,
    onInitialTextReady: (() -> Unit)?,
    reserveLoadingHeight: Boolean,
    controller: AuxiliaryCollapseController,
    panelContentHeight: Dp,
    overlayImeBottom: Dp,
    pickPanelAlpha: Float,
    imageSearchVisible: Boolean,
    dismissInteraction: MutableInteractionSource,
    cardInteraction: MutableInteractionSource,
    onDismiss: () -> Unit,
    isEditMode: Boolean,
    hasImageContent: Boolean,
    hasSearchGrid: Boolean,
    hasAuxiliaryCollapse: Boolean,
    showTextSection: Boolean,
    minImageSectionHeight: Dp,
    maxImageSectionHeight: Dp,
    textImageDividerBaseHeight: Dp,
    searchGridSectionPrefixHeight: Dp,
    expandedSearchGridContentHeight: Dp,
    idealTextBodyHeight: Dp,
    minTextBodyHeight: Dp,
    screenshot: Bitmap?,
    panelImages: List<Bitmap>,
    currentImageIndex: Int,
    panelImageDisplaySize: PickResultImageDisplaySize,
    searchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    onSaveScreenshot: () -> Unit,
    onSaveScreenshotLongClick: (() -> Unit)? = null,
    onShareScreenshot: () -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareScreenshot]（弹面板）。 */
    onShareScreenshotToDefault: (() -> Boolean)? = null,
    /** 长按图片底栏的分享键 = 起系统拖拽；null 时不挂。 */
    onStartImageDrag: (() -> Unit)? = null,
    onImageSearch: () -> Unit,
    onImageShareEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onPinImageToScreen: () -> Unit,
    onStashImage: () -> Unit,
    onImageClick: () -> Unit,
    /** 工具栏「查看图片」：打开面板内全屏查看器；null 时不显示按钮。 */
    onViewImage: (() -> Unit)? = null,
    onCopyImage: (() -> Unit)? = null,
    onImageIndexChange: (Int) -> Unit,
    onImageSectionExpandedChange: (Boolean) -> Unit,
    onDragEnd: () -> Unit,
    onSearchDragEnd: () -> Unit = onDragEnd,
    applyDrag: (Float) -> Unit,
    applySearchDrag: (Float) -> Unit = applyDrag,
    panelSearchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    activeText: String,
    searchEngineGridColumns: Int,
    searchEngineGridRows: Int,
    searchEngineShowLabels: Boolean,
    appSettings: AppSettings,
    onSearchEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    text: String?,
    textMode: PickResultTextMode,
    textSource: PickResultTextSource,
    textSizeSp: Float,
    ocrAvailable: Boolean,
    a11yAvailable: Boolean,
    ocrLoading: Boolean,
    forceOcrChip: Boolean = false,
    isShareImageOcr: Boolean,
    barcodeResults: List<BarcodeScanResult>,
    showingTranslation: Boolean,
    translateLoading: Boolean,
    onBackgroundOcr: () -> Unit,
    onTextSourceChange: (PickResultTextSource) -> Unit,
    onActiveTextChange: (String) -> Unit,
    onTextModeChange: (PickResultTextMode) -> Unit,
    onTextChange: (String) -> Unit,
    onShareText: (String) -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareText]（弹面板）。 */
    onShareTextToDefault: ((String) -> Boolean)? = null,
    /** 长按文字底栏的分享键 = 起系统拖拽；null 时不挂。 */
    onStartTextDrag: ((String) -> Unit)? = null,
    onProcessText: (String, PickResultProcessTextTarget) -> Unit,
    onCopy: (String, CopyTrigger) -> Unit,
    /** 「复制后清选择」请求计数，透传到 [PickResultInteractiveTextSection]。 */
    clearSelectionRequest: Int = 0,
    onTranslate: (String) -> Unit,
    /** 长按翻译键：切换目标语言；null 时不挂长按。 */
    onTranslateLongClick: (() -> Unit)? = null,
    onRemoveSpaces: (String, Boolean) -> Unit,
    onZoomText: (Boolean) -> Unit,
    onPinTextToScreen: (String) -> Unit,
    onStashText: (String) -> Unit,
    onGenerateQr: (String) -> Unit,
    textFirstPanelEnabled: Boolean = false,
    freezeCollapseAnimation: Boolean = false,
    landscapeDualColumn: Boolean = false,
    searchQuickLaunch: PickResultSearchQuickLaunch? = null,
    onToggleSearchGrid: () -> Unit = {},
    resolveLinkAppPreview: (suspend (String) -> Pair<androidx.compose.ui.graphics.ImageBitmap?, String?>)? = null,
) {
    val panelStyle = appSettings.floatBallPickPanelStyle
    val isTabPaged = panelStyle == com.slideindex.app.settings.PickResultPanelStyle.TAB_PAGED && !landscapeDualColumn
    val isIntegratedBottomBar = panelStyle == com.slideindex.app.settings.PickResultPanelStyle.INTEGRATED_BOTTOM_BAR
    val showTabBar = isTabPaged && hasImageContent && showTextSection

    val hasMeaningfulText = !text.isNullOrBlank()
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = if (hasMeaningfulText) 0 else 1,
        pageCount = { 2 }
    )
    val density = LocalDensity.current
    var textTabPageHeightPx by remember { mutableIntStateOf(0) }
    var imageTabPageHeightPx by remember { mutableIntStateOf(0) }
    val tabPagerProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
    // 分页器高度 = 两页高度按翻页进度插值（翻页跟手；**不要**改成"两页取最大值"——
    // 那样截图页会被文字页的高度撑开、下面留一大片空白，用户实测反馈过）。
    //
    // 唯一保留的收紧：结果**夹在可用空间内**。单页按"剩余空间"排出来的自然高度
    // （见 computePickResultCollapseHeights 的 rawTextBodyHeight）只是它的排版结果，
    // 真机日志里文字页报出 1375px（≈524dp）远超可用空间，直接采用会把面板撑大再缩回。
    val pagerHeightCapPx = with(density) { panelContentHeight.roundToPx() }
    val measuredTabPagerHeightPx = when {
        textTabPageHeightPx <= 0 && imageTabPageHeightPx <= 0 -> 0
        textTabPageHeightPx <= 0 -> imageTabPageHeightPx
        imageTabPageHeightPx <= 0 -> textTabPageHeightPx
        else -> (textTabPageHeightPx + (imageTabPageHeightPx - textTabPageHeightPx) * tabPagerProgress).roundToInt()
    }.coerceAtMost(pagerHeightCapPx)

    val editModeProgress by animateFloatAsState(
        targetValue = if (isEditMode) 1f else 0f,
        animationSpec = tween(
            durationMillis = EDIT_MODE_ANIMATION_MS,
            easing = FastOutSlowInEasing
        ),
        label = "editMode"
    )
    val normalLayoutFactor = 1f - editModeProgress
    val snapCollapseAnimation = controller.isDragging || freezeCollapseAnimation

    val collapseMotion = remember(controller) { Animatable(controller.collapseProgress) }
    val collapseTarget = controller.collapseProgress
    val animatedCollapseProgress = collapseMotion.value
    val shownProgress = if (snapCollapseAnimation) collapseTarget else animatedCollapseProgress
    SideEffect { controller.displayedCollapseProgress = shownProgress }
    LaunchedEffect(controller, snapCollapseAnimation, collapseTarget) {
        if (snapCollapseAnimation) {
            collapseMotion.snapTo(collapseTarget)
        } else {
            collapseMotion.snapTo(controller.displayedCollapseProgress)
            collapseMotion.animateTo(
                collapseTarget,
                animationSpec = spring(dampingRatio = 1f, stiffness = 380f)
            )
        }
    }
    val expansionFraction = 1f - shownProgress

    val animatedSearchCollapseProgress by animateFloatAsState(
        targetValue = controller.searchCollapseProgress,
        animationSpec = if (snapCollapseAnimation) {
            snap()
        } else {
            spring(
                dampingRatio = 0.92f,
                stiffness = 380f
            )
        },
        label = "searchCollapse"
    )
    val decoupleSearchFromImage = hasSearchGrid
    val searchExpansionFraction = if (decoupleSearchFromImage) {
        if (snapCollapseAnimation) {
            1f - controller.searchCollapseProgress
        } else {
            1f - animatedSearchCollapseProgress
        }
    } else {
        0f
    }
    val imageExpansionFraction = expansionFraction

    val searchPresence = if (hasSearchGrid) {
        (searchExpansionFraction * normalLayoutFactor).coerceIn(0f, 1f)
    } else {
        0f
    }
    val targetActionBarBottomInset = lerp(
        PickResultTextActionBarBottomPaddingWhenAlone,
        0.dp,
        searchPresence
    ).coerceAtLeast(0.dp)
    var frozenActionBarBottomInset by remember { mutableStateOf<Dp?>(null) }
    SideEffect {
        if (controller.isSearchDragging) {
            if (frozenActionBarBottomInset == null) {
                frozenActionBarBottomInset = targetActionBarBottomInset
            }
        } else {
            frozenActionBarBottomInset = null
        }
    }
    val insetAnimationTarget = if (controller.isSearchDragging && frozenActionBarBottomInset != null) {
        frozenActionBarBottomInset!!
    } else {
        targetActionBarBottomInset
    }
    val animatedActionBarBottomInset by animateDpAsState(
        targetValue = insetAnimationTarget,
        animationSpec = if (controller.isSearchDragging || freezeCollapseAnimation) {
            snap()
        } else {
            spring(
                dampingRatio = 0.92f,
                stiffness = 380f
            )
        },
        label = "actionBarBottomInset"
    )
    // spring ?????????padding ????
    val actionBarBottomInset = animatedActionBarBottomInset.coerceAtLeast(0.dp)
    val searchCollapseDragActive = controller.isSearchDragging
    val imageCollapseDragActive = controller.isDragging && !controller.isSearchDragging

    val stablePanelHeight = remember(
        panelContentHeight,
        hasSearchGrid,
        hasImageContent,
        minImageSectionHeight,
        maxImageSectionHeight,
        textImageDividerBaseHeight,
        searchGridSectionPrefixHeight,
        expandedSearchGridContentHeight,
        minTextBodyHeight,
        landscapeDualColumn,
        showTabBar
    ) {
        if (!hasAuxiliaryCollapse) {
            null
        } else {
            computePickResultExpandedPanelOuterHeight(
                panelContentHeight = panelContentHeight,
                hasSearchGrid = hasSearchGrid,
                hasImageContent = hasImageContent,
                minImageSectionHeight = minImageSectionHeight,
                maxImageSectionHeight = maxImageSectionHeight,
                textImageDividerBaseHeight = textImageDividerBaseHeight,
                searchGridSectionPrefixHeight = searchGridSectionPrefixHeight,
                expandedSearchGridContentHeight = expandedSearchGridContentHeight,
                minTextBodyHeight = minTextBodyHeight,
                landscapeDualColumn = landscapeDualColumn,
                showTabBar = showTabBar
            )
        }
    }

    // 过渡期间让正文占用辅助区收起或展开后剩余的空间，动作栏随外框一起移动。
    val useWeightedTextLayout = isEditMode || editModeProgress > 0f

    // 键盘让位只能让一次。居中落位时外层 [FloatBallPickResultContent] 已经用 `padding(bottom = ime)`
    // 把整块卡片抬到键盘之上（卡片底边 = 键盘顶边），内层再让一次就等于在卡片里白留一整个键盘高度：
    // 真机实测 530dp 的卡片里有 320dp 是空白，正文被挤到最小、动作栏顶到正文下面而不是贴卡片底边。
    // 贴底落位没有外层让位，这一层必须保留。
    // 传进来的 `overlayImeBottom` 已是面板按真实键盘高度算出的让位量：非编辑态窗口不再抢焦点，
    // 键盘不会被它收掉，所以这里可以直接用（居中落位仍由外层负责，避免让两次）。
    val innerImeBottom =
        if (appSettings.floatBallPickPanelPlacement ==
            com.slideindex.app.settings.PickResultPanelPlacement.CENTER
        ) {
            0.dp
        } else {
            overlayImeBottom
        }

    // 浏览态按内容测量，短文本的实际高度可能远小于屏幕上限。
    // 只记录自然布局的高度，避免把动画中间帧重新当成起点。
    var browsingHeightPx by remember { mutableIntStateOf(0) }
    var browsingBodyHeightPx by remember { mutableIntStateOf(0) }
    var exitBodyHeightPx by remember(isEditMode) { mutableIntStateOf(0) }
    val minBrowseHeight = if (landscapeDualColumn) 0.dp else minOf(190.dp, panelContentHeight)
    val editHeight = (idealTextBodyHeight + EDIT_MODE_EXTRA_HEIGHT + innerImeBottom)
        .coerceIn(minTextBodyHeight, panelContentHeight + innerImeBottom)
    val fixedPanelHeight = if (useWeightedTextLayout) {
        val browsingHeight = if (browsingHeightPx > 0) {
            // 退出时正文在固定视口内按浏览约束测量，外框只补上编辑造成的高度差。
            val bodyDelta = if (!isEditMode && exitBodyHeightPx > 0 && browsingBodyHeightPx > 0 &&
                !landscapeDualColumn && !showTabBar
            ) {
                exitBodyHeightPx - browsingBodyHeightPx
            } else {
                0
            }
            with(density) { (browsingHeightPx + bodyDelta).toDp() }
                .coerceIn(minBrowseHeight, panelContentHeight)
        } else {
            editHeight
        }
        lerp(browsingHeight, editHeight, editModeProgress)
    } else {
        null
    }

    val effectivePanelHeight = fixedPanelHeight ?: panelContentHeight
    val panelInnerHeight = effectivePanelHeight - PANEL_VERTICAL_PADDING * 2

    fun measureSections(innerHeight: Dp, layoutFactor: Float) = computePickResultCollapseHeights(
        panelInnerHeight = innerHeight,
        normalLayoutFactor = layoutFactor,
        hasImageContent = hasImageContent,
        minImageSectionHeight = minImageSectionHeight,
        maxImageSectionHeight = maxImageSectionHeight,
        textImageDividerBaseHeight = textImageDividerBaseHeight,
        searchDividerBaseHeight = searchGridSectionPrefixHeight,
        expandedSearchGridContentHeight = expandedSearchGridContentHeight,
        minTextBodyHeight = minTextBodyHeight,
        actionBarBottomPadding = actionBarBottomInset,
        imageExpansionFraction = imageExpansionFraction,
        searchExpansionFraction = searchExpansionFraction,
        landscapeDualColumn = landscapeDualColumn,
        showTabBar = showTabBar
    )

    val collapseHeights = measureSections(panelInnerHeight, normalLayoutFactor)
    val compactBodyMaxHeight = if (useWeightedTextLayout && !isEditMode) {
        measureSections(panelContentHeight - PANEL_VERTICAL_PADDING * 2, 1f).textBodyHeight
    } else {
        collapseHeights.textBodyHeight
    }

    LaunchedEffect(panelContentHeight, expandedSearchGridContentHeight) {
        com.slideindex.app.diagnostic.EdgeDiag.log(
            "pickPanelLayout",
            "panelContentH=$panelContentHeight effectiveH=$effectivePanelHeight " +
                "fixedH=$fixedPanelHeight expandedGrid=$expandedSearchGridContentHeight " +
                "gridH=${collapseHeights.searchGridHeight} " +
                "searchExpansion=$searchExpansionFraction normalFactor=$normalLayoutFactor " +
                "imageH=${collapseHeights.imageSectionHeight} textBodyH=${collapseHeights.textBodyHeight} " +
                "actionBarInset=$actionBarBottomInset",
        )
    }

    val applyDragState = rememberUpdatedState(applyDrag)
    val applySearchDragState = rememberUpdatedState(applySearchDrag)
    val wrappedApplyDrag: (Float) -> Unit = remember {
        { delta -> applyDragState.value(delta) }
    }
    val wrappedApplySearchDrag: (Float) -> Unit = remember {
        { delta -> applySearchDragState.value(delta) }
    }
    val maxSearchSectionHeight = searchGridSectionPrefixHeight + expandedSearchGridContentHeight
    // 注意：这里**不要**去覆盖 `collapseHeights.searchGridHeight`。
    // 曾经为了让搜索网格不被裁而把它直接改成自然高度，结果绕过了折叠用的
    // `searchExpansionFraction`，搜索区再也收不起来（真机 bug）。
    // 搜索区高度该由 `computePickResultCollapseHeights` 按展开进度算；
    // 「装不下」的问题由图片让位解决（见 `FloatBallPickResultContent` 的图片额度）。
    val totalImageCollapsiblePx = remember(
        maxImageSectionHeight,
        minImageSectionHeight,
        density
    ) {
        with(density) {
            (maxImageSectionHeight - minImageSectionHeight).toPx().coerceAtLeast(1f)
        }
    }
    val totalSearchCollapsiblePx = remember(
        maxSearchSectionHeight,
        density
    ) {
        with(density) {
            maxSearchSectionHeight.toPx().coerceAtLeast(1f)
        }
    }
    val totalCollapsiblePx = totalImageCollapsiblePx
    val toolbarLinkedRangePx = remember(
        hasImageContent,
        minImageSectionHeight,
        maxImageSectionHeight,
        textImageDividerBaseHeight,
        density
    ) {
        with(density) {
            if (hasImageContent) {
                (maxImageSectionHeight - minImageSectionHeight + textImageDividerBaseHeight).toPx()
            } else {
                1f
            }.coerceAtLeast(1f)
        }
    }
    val onToolbarDragDelta = remember(
        controller,
        totalCollapsiblePx,
        toolbarLinkedRangePx,
        wrappedApplyDrag
    ) {
        val scale = totalCollapsiblePx / toolbarLinkedRangePx
        { dragAmount: Float -> wrappedApplyDrag(-dragAmount * scale) }
    }
    val onActionBarDragDelta = remember(
        controller,
        totalCollapsiblePx,
        toolbarLinkedRangePx,
        wrappedApplyDrag
    ) {
        val scale = totalCollapsiblePx / toolbarLinkedRangePx
        { dragAmount: Float -> wrappedApplyDrag(dragAmount * scale) }
    }
    val onDragEndState = rememberUpdatedState(onDragEnd)
    val onSearchDragEndState = rememberUpdatedState(onSearchDragEnd)
    val onTextDragEnd = remember {
        { onDragEndState.value() }
    }
    val onActionBarDragEnd = remember {
        { onSearchDragEndState.value() }
    }

    val imageSectionExpanded = imageExpansionFraction > 0.5f
    val auxiliaryDragEnabled = hasAuxiliaryCollapse && !isEditMode

    var isTextScrollable by remember { mutableStateOf(false) }
    val isTextScrollableState = rememberUpdatedState(isTextScrollable)

    val onImageSectionExpandedChangeState = rememberUpdatedState(onImageSectionExpandedChange)
    val textNestedScrollConnection = remember(
        auxiliaryDragEnabled,
        hasImageContent,
        landscapeDualColumn,
        showTabBar,
        totalImageCollapsiblePx,
        controller
    ) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (source != NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                // 手指在文字区向上滑动查看下文时（available.y < 0），优先收起图片区以扩大文字区视口
                // 注意：分 Tab 模式下图片区已独立在另一页，文字区天然拥有最大自适应视口，不触发折叠拦截；
                // 仅当单列垂直模式且文本区有真实溢出内容（存在滚动条）时才允许折叠
                if (auxiliaryDragEnabled && hasImageContent && !landscapeDualColumn && !showTabBar &&
                    isTextScrollableState.value &&
                    available.y < 0f && controller.collapseProgress < 1f
                ) {
                    val remainingPx = (1f - controller.collapseProgress) * totalImageCollapsiblePx
                    val consumePx = minOf(-available.y, remainingPx)
                    if (consumePx > 0f) {
                        controller.applyDrag(consumePx)
                        com.slideindex.app.diagnostic.EdgeDiag.log(
                            "pickScroll", "up=$consumePx source=$source progress=${controller.collapseProgress}"
                        )
                        return androidx.compose.ui.geometry.Offset(0f, -consumePx)
                    }
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (source != NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                // 手指在文字区向下滑动且文字已处于顶部时（available.y > 0），拉下展开图片区（分 Tab 模式除外）
                if (auxiliaryDragEnabled && hasImageContent && !landscapeDualColumn && !showTabBar &&
                    available.y > 0f && controller.collapseProgress > 0f
                ) {
                    val remainingPx = controller.collapseProgress * totalImageCollapsiblePx
                    val consumePx = minOf(available.y, remainingPx)
                    if (consumePx > 0f) {
                        controller.applyDrag(-consumePx)
                        com.slideindex.app.diagnostic.EdgeDiag.log(
                            "pickScroll", "down=$consumePx source=$source progress=${controller.collapseProgress}"
                        )
                        return androidx.compose.ui.geometry.Offset(0f, consumePx)
                    }
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickScroll", "release velocity=${available.y} progress=${controller.collapseProgress}"
                )
                if (auxiliaryDragEnabled && hasImageContent && !landscapeDualColumn && !showTabBar && controller.isDragging) {
                    val partial = controller.collapseProgress > 0f && controller.collapseProgress < 1f
                    controller.endDrag { expanded ->
                        onImageSectionExpandedChangeState.value(expanded)
                    }
                    // 手势已交给图片区收展时，松手后的纵向速度不能再推动正文。
                    if (partial) return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickScroll", "flingEnd velocity=${available.y} progress=${controller.collapseProgress}"
                )
                if (auxiliaryDragEnabled && hasImageContent && !landscapeDualColumn && !showTabBar && controller.isDragging) {
                    controller.endDrag { expanded ->
                        onImageSectionExpandedChangeState.value(expanded)
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val currentHeights by rememberUpdatedState(collapseHeights)
    val currentExpansion by rememberUpdatedState(expansionFraction)
    LaunchedEffect(controller) {
        snapshotFlow {
            "drag=${controller.isDragging} target=${controller.collapseProgress} " +
                "animated=$animatedCollapseProgress shown=${1f - currentExpansion} " +
                "image=${currentHeights.imageSectionHeight} divider=${currentHeights.textImageDividerHeight} " +
                "bodyLimit=${currentHeights.textBodyHeight} body=$browsingBodyHeightPx panel=$browsingHeightPx"
        }.collect { com.slideindex.app.diagnostic.EdgeDiag.log("pickScrollFrame", it) }
    }
    val renderTextSlot: @Composable () -> Unit = {
        PickResultPanelTextSlot(
            revealToken = revealToken,
            sessionToken = sessionToken,
            panelRevealed = panelRevealed,
            onInitialTextReady = onInitialTextReady,
            reserveLoadingHeight = reserveLoadingHeight,
            syncBodyWithCollapse = controller.isDragging || collapseMotion.isRunning ||
                animatedCollapseProgress != collapseTarget || animatedSearchCollapseProgress != controller.searchCollapseProgress,
            useExpandedLayout = useWeightedTextLayout,
            compactBodyMaxHeight = compactBodyMaxHeight,
            onBrowseBodyHeight = { height ->
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickHeightInput",
                    "weighted=$useWeightedTextLayout edit=$isEditMode measured=$height " +
                        "previousBody=$browsingBodyHeightPx previousPanel=$browsingHeightPx"
                )
                if (useWeightedTextLayout) {
                    exitBodyHeightPx = height
                } else {
                    browsingBodyHeightPx = height
                }
            },
            text = text.orEmpty(),
            textMode = textMode,
            textSource = textSource,
            textSizeSp = textSizeSp,
            ocrAvailable = ocrAvailable,
            forceOcrChip = forceOcrChip,
            a11yAvailable = a11yAvailable,
            ocrLoading = ocrLoading,
            barcodeResults = barcodeResults,
            showingTranslation = showingTranslation,
            translateLoading = translateLoading,
            showBackgroundOcrAction = isShareImageOcr && ocrLoading,
            auxiliaryDragEnabled = auxiliaryDragEnabled,
            activeText = activeText,
            sourceChipStyle = appSettings.floatBallPickSourceChipStyle,
            onTextModeChange = onTextModeChange,
            onTextChange = onTextChange,
            onBackgroundOcr = onBackgroundOcr,
            onTextSourceChange = onTextSourceChange,
            onActiveTextChange = onActiveTextChange,
            onShareText = onShareText,
            onShareTextToDefault = onShareTextToDefault,
            onStartTextDrag = onStartTextDrag,
            onProcessText = onProcessText,
            onCopy = onCopy,
            clearSelectionRequest = clearSelectionRequest,
            onTranslate = onTranslate,
            onTranslateLongClick = onTranslateLongClick,
            onRemoveSpaces = onRemoveSpaces,
            onZoomText = onZoomText,
            onToolbarDragDelta = onToolbarDragDelta,
            onActionBarDragDelta = onActionBarDragDelta,
            onDragEnd = onTextDragEnd,
            onSearchDragEnd = onActionBarDragEnd,
            onPinTextToScreen = onPinTextToScreen,
            onStashText = onStashText,
            onGenerateQr = onGenerateQr,
            actionBarBottomPadding = actionBarBottomInset,
            actionBarDragActive = searchCollapseDragActive,
            autoSelectAll = appSettings.floatBallPickAutoSelectAll,
            showSearch = hasSearchGrid,
            searchSelected = searchExpansionFraction > 0.5f,
            searchQuickLaunch = searchQuickLaunch,
            onToggleSearchGrid = onToggleSearchGrid,
            hasImageContent = false,
            onImageSearch = null,
            onSaveScreenshot = null,
            onShareScreenshot = null,
            onTextScrollableChange = { isTextScrollable = it },
            resolveLinkAppPreview = resolveLinkAppPreview,
        )
    }

    val renderImageBlock: @Composable () -> Unit = {
        val displayHeight = if (showTabBar) {
            maxImageSectionHeight.coerceAtLeast(200.dp)
        } else {
            collapseHeights.imageSectionHeight
        }
        PickResultAuxiliaryImageBlock(
            sectionHeight = displayHeight,
            alphaFactor = normalLayoutFactor,
            sectionExpanded = imageSectionExpanded,
            screenshot = screenshot,
            panelImages = panelImages,
            currentImageIndex = currentImageIndex,
            panelImageDisplaySize = panelImageDisplaySize,
            searchEngines = searchEngines,
            onSaveScreenshot = onSaveScreenshot,
            onSaveScreenshotLongClick = onSaveScreenshotLongClick,
            onShareScreenshot = onShareScreenshot,
            onShareScreenshotToDefault = onShareScreenshotToDefault,
            onStartImageDrag = onStartImageDrag,
            onImageSearch = onImageSearch,
            onImageShareEngineClick = onImageShareEngineClick,
            onPinImageToScreen = onPinImageToScreen,
            onStashImage = onStashImage,
            onImageClick = onImageClick,
            onViewImage = onViewImage,
            onCopyImage = onCopyImage,
            onImageIndexChange = onImageIndexChange,
            onSectionExpandedChange = onImageSectionExpandedChange,
            showImageSearchBar = true,
            showImageShareGrid = appSettings.floatBallPickPanelStyle ==
                com.slideindex.app.settings.PickResultPanelStyle.TAB_PAGED,
            imageToolbarPosition = appSettings.floatBallPickImageToolbarPosition,
            iconBarEnabled = appSettings.floatBallPickIconBarEnabled,
            iconBarOrder = appSettings.floatBallPickImageBarOrder,
            iconBarHidden = appSettings.floatBallPickImageBarHidden,
            collapseDragActive = imageCollapseDragActive,
            auxiliaryDragEnabled = auxiliaryDragEnabled,
            onDragEnd = onDragEnd,
            applyDrag = wrappedApplyDrag
        )
    }

    val renderSearchBlock: @Composable () -> Unit = {
        if (hasSearchGrid) {
            PickResultAuxiliarySearchBlock(
                searchDividerHeight = collapseHeights.searchDividerHeight,
                searchGridHeight = collapseHeights.searchGridHeight,
                alphaFactor = normalLayoutFactor,
                panelSearchEngines = panelSearchEngines,
                activeText = activeText,
                searchEngineGridColumns = searchEngineGridColumns,
                searchEngineGridRows = searchEngineGridRows,
                searchEngineShowLabels = searchEngineShowLabels,
                appSettings = appSettings,
                onSearchEngineClick = onSearchEngineClick,
                onDragEnd = onSearchDragEnd,
                applyDrag = wrappedApplySearchDrag,
                collapseDragActive = searchCollapseDragActive,
                auxiliaryDragEnabled = false
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = innerImeBottom)
            .then(
                if (fixedPanelHeight != null) {
                    Modifier.height(fixedPanelHeight)
                } else {
                    Modifier
                        .wrapContentHeight()
                        .heightIn(
                            min = minBrowseHeight,
                            max = panelContentHeight
                        )
                }
            )
            .graphicsLayer { alpha = pickPanelAlpha }
            .then(
                if (imageSearchVisible) {
                    Modifier.clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = onDismiss
                    )
                } else {
                    Modifier
                }
            )
            .onSizeChanged { size ->
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickHeightTarget",
                    "actual=${size.height} edit=$isEditMode progress=$editModeProgress " +
                        "base=$browsingHeightPx body=$browsingBodyHeightPx exit=$exitBodyHeightPx " +
                        "limit=${with(density) { compactBodyMaxHeight.roundToPx() }} " +
                        "fixed=$fixedPanelHeight image=${collapseHeights.imageSectionHeight} " +
                        "grid=${collapseHeights.searchGridHeight} inset=$actionBarBottomInset ime=$innerImeBottom"
                )
                if (!useWeightedTextLayout) {
                    browsingHeightPx = size.height
                }
            }
            .padding(top = PANEL_VERTICAL_PADDING, bottom = PANEL_VERTICAL_PADDING)
            .onSizeChanged { size ->
                com.slideindex.app.diagnostic.EdgeDiag.log(
                    "pickPanelHeight",
                    "h=${size.height}px ${with(density) { size.height.toDp() }} " +
                        "w=${size.width}px panelContentH=$panelContentHeight " +
                        "fixed=$fixedPanelHeight searchGridH=${collapseHeights.searchGridHeight}",
                )
            },
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (landscapeDualColumn) {
            Row(
                modifier = if (useWeightedTextLayout) {
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                if (showTextSection) {
                    Box(
                        modifier = Modifier
                            .weight(LANDSCAPE_DUAL_COLUMN_TEXT_WEIGHT)
                            .fillMaxHeight()
                    ) {
                        renderTextSlot()
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(LANDSCAPE_DUAL_COLUMN_AUX_WEIGHT)
                        .fillMaxHeight()
                ) {
                    renderImageBlock()
                    renderSearchBlock()
                }
            }
        } else {
            if (showTabBar) {
                PickResultSegmentedTabHeader(
                    selectedTab = pagerState.currentPage,
                    pagerProgress = tabPagerProgress,
                    plain = appSettings.floatBallPickTabHeaderPlain,
                    onTabSelected = { page ->
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(
                                page = page,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f)
                            )
                        }
                    }
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (useWeightedTextLayout) {
                                Modifier.weight(1f)
                            } else if (measuredTabPagerHeightPx > 0) {
                                Modifier
                                    .height(with(density) { measuredTabPagerHeightPx.toDp() })
                                    .clipToBounds()
                            } else {
                                Modifier
                            }
                        ),
                    beyondViewportPageCount = 1,
                    verticalAlignment = Alignment.Top
                ) { page ->
                    if (page == 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (useWeightedTextLayout) {
                                        Modifier
                                    } else {
                                        Modifier
                                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                            .onSizeChanged { size ->
                                                if (size.height > 0 && textTabPageHeightPx != size.height) {
                                                    textTabPageHeightPx = size.height
                                                }
                                            }
                                    }
                                )
                        ) {
                            Box(
                                modifier = (if (useWeightedTextLayout) {
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth()
                                }).nestedScroll(textNestedScrollConnection)
                            ) {
                                renderTextSlot()
                            }
                            renderSearchBlock()
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (useWeightedTextLayout) {
                                        Modifier.weight(1f, fill = false)
                                    } else {
                                        Modifier
                                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                            .onSizeChanged { size ->
                                                if (size.height > 0 && imageTabPageHeightPx != size.height) {
                                                    imageTabPageHeightPx = size.height
                                                }
                                            }
                                    }
                                )
                        ) {
                            renderImageBlock()
                        }
                    }
                }
            } else {
                // 同屏堆叠样式下，图片、文本区、搜索区在同一屏里互相抢高度，而面板只有一屏高，
                // 于是总有一块被压扁（真机反馈：搜索区被挤成细条）。
                // 这里先让图片块**按自己的高度排**（不参与压缩），整列是否可滚动在下面统一处理。
                renderImageBlock()
                if (showTextSection) {
                    PickResultTextImageDividerBlock(
                        dividerHeight = collapseHeights.textImageDividerHeight,
                        alphaFactor = normalLayoutFactor,
                        hasAuxiliaryCollapse = auxiliaryDragEnabled,
                        onDragEnd = onDragEnd,
                        applyDrag = wrappedApplyDrag,
                        showHairline = PickResultFlatPrefs.isEnabled(LocalContext.current),
                    )
                    Box(
                        modifier = (if (useWeightedTextLayout) {
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        } else {
                            Modifier.fillMaxWidth()
                        }).nestedScroll(textNestedScrollConnection)
                    ) {
                        renderTextSlot()
                    }
                }
                renderSearchBlock()
            }
        }
    }
}

/**
 * 生成「只在卡片外缘有阴影、中心透明」的软阴影位图。
 *
 * 用软件 [Bitmap] + `Paint.setShadowLayer` 画：悬浮窗的 Compose 内容拿不到
 * LinkGo 那种自定义 View 的 `onDraw`，但可以离线画一张图，再在 Compose 里当背景贴。
 * 中心用 `PorterDuff.CLEAR` 挖掉，避免半透明磨砂面板被阴影压暗。
 *
 * 位图按 0.5 倍分辨率生成（阴影本身是模糊的，放大后看不出），控制内存。
 */
private fun createPickPanelShadowBitmap(
    widthPx: Int,
    heightPx: Int,
    cornerPx: Float,
    paddingPx: Float,
    blurPx: Float,
    dyPx: Float,
    color: Int,
): ImageBitmap? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val scale = 0.5f
    val outWidth = ((widthPx + paddingPx * 2f) * scale).roundToInt().coerceAtLeast(1)
    val outHeight = ((heightPx + paddingPx * 2f) * scale).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pad = paddingPx * scale
    val left = pad
    val top = pad
    val right = pad + widthPx * scale
    val bottom = pad + heightPx * scale
    val radius = cornerPx * scale

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        this.color = color
        setShadowLayer(blurPx * scale, 0f, dyPx * scale, color)
    }
    canvas.drawRoundRect(left, top, right, bottom, radius, radius, shadowPaint)

    // 中心挖空：只保留卡片外缘的阴影，面板底下不能有深色。
    val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    canvas.drawRoundRect(left, top, right, bottom, radius, radius, clearPaint)

    return bitmap.asImageBitmap()
}
