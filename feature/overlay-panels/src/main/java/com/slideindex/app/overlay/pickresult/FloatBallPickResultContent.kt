package com.slideindex.app.overlay.pickresult

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.panels.R
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.slideindex.app.barcode.BarcodeScanResult
import com.slideindex.app.overlay.PickResultContentOrigin
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.ScreenshotLayoutMeta
import com.slideindex.app.overlay.overlayPickPanelMaxHeightFraction
import com.slideindex.app.overlay.overlayPickPanelMaxWidth
import com.slideindex.app.overlay.overlayPickPanelWidth
import com.slideindex.app.overlay.overlayContainerHeightDp
import com.slideindex.app.overlay.overlayContainerWidthDp
import com.slideindex.app.overlay.overlayIsLandscape
import com.slideindex.app.overlay.rememberOverlayImeBottomHeight
import kotlin.math.roundToInt
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

@Composable
fun FloatBallPickResultContent(
    panelShowToken: Int,
    awaitingDeferredImage: Boolean,
    panelRevealed: Boolean,
    onPanelHidden: () -> Unit,
    panelNotification: PickResultPanelNotification?,
    onShowInPanelMessage: (PickResultPanelNotification?) -> Unit,
    text: String?,
    screenshot: Bitmap?,
    panelImages: List<Bitmap>,
    currentImageIndex: Int,
    contentOrigin: PickResultContentOrigin,
    activeText: String,
    textMode: PickResultTextMode,
    textSource: PickResultTextSource,
    ocrAvailable: Boolean,
    a11yAvailable: Boolean,
    ocrLoading: Boolean,
    isShareImageOcr: Boolean,
    barcodeResults: List<BarcodeScanResult>,
    showingTranslation: Boolean,
    translateLoading: Boolean,
    onBackgroundOcr: () -> Unit,
    imageSearchPickPanelTransparency: Float,
    textSizeSp: Float,
    searchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    searchEngineGridColumns: Int,
    searchEngineGridRows: Int,
    searchEngineShowLabels: Boolean,
    appSettings: AppSettings,
    onTextSourceChange: (PickResultTextSource) -> Unit,
    onActiveTextChange: (String) -> Unit,
    onTextModeChange: (PickResultTextMode) -> Unit,
    onDismiss: () -> Unit,
    onTextChange: (String) -> Unit,
    onCopy: (String, CopyTrigger) -> Unit,
    /** 「复制后清选择」请求计数，透传到选区状态所有者（PickResultInteractiveTextSection）。 */
    clearSelectionRequest: Int = 0,
    onShareText: (String) -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareText]（弹面板）。 */
    onShareTextToDefault: ((String) -> Boolean)? = null,
    /** 长按文字底栏的分享键 = 把当前这段文字拖出去。 */
    onStartTextDrag: (String) -> Unit,
    onProcessText: (String, PickResultProcessTextTarget) -> Unit,
    onTranslate: (String) -> Unit,
    /** 长按翻译键：切换目标语言；null 时不挂长按。 */
    onTranslateLongClick: (() -> Unit)? = null,
    /** 长按翻译键选择目标语言（语言码）；null 时退回 [onTranslateLongClick]。 */
    onTranslateTargetSelect: ((String) -> Unit)? = null,
    onRemoveSpaces: (String, removeAll: Boolean) -> Unit,
    onSaveScreenshot: () -> Unit,
    onSaveScreenshotLongClick: (() -> Unit)? = null,
    onShareScreenshot: () -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShareScreenshot]（弹面板）。 */
    onShareScreenshotToDefault: (() -> Boolean)? = null,
    /** 长按图片底栏的分享键 = 把当前这张图拖出去。 */
    onStartImageDrag: () -> Unit,
    onImageShareEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onImageSearch: () -> Unit,
    onSearchEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onSearchQuickLaunch: (fullscreen: Boolean) -> Unit = {},
    onPinTextToScreen: (String) -> Unit,
    onStashText: (String) -> Unit,
    onGenerateQr: (String) -> Unit,
    onPinImageToScreen: () -> Unit,
    onStashImage: () -> Unit,
    onImageClick: () -> Unit,
    onCopyImage: (() -> Unit)? = null,
    onImageIndexChange: (Int) -> Unit,
    /** 面板内全屏查看当前图片（工具栏「查看图片」按钮 / 返回键共用这一份状态）。 */
    imageViewerVisible: Boolean = false,
    onImageViewerVisibleChange: (Boolean) -> Unit = {},
    /** 图片区「编辑」动作（打开内置编辑器）；null 时不显示编辑按钮。 */
    onEditImage: (() -> Unit)? = null,
    screenRect: Rect?,
    layoutMeta: ScreenshotLayoutMeta?,
    resolveLinkAppPreview: (suspend (String) -> Pair<androidx.compose.ui.graphics.ImageBitmap?, String?>)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()


    LaunchedEffect(panelNotification) {
        if (panelNotification != null) {
            kotlinx.coroutines.delay(2000L)
            onShowInPanelMessage(null)
        }
    }

    val hasTextSection = ocrLoading || !text.isNullOrBlank() || screenshot != null ||
        panelImages.isNotEmpty() || ocrAvailable || barcodeResults.isNotEmpty() ||
        contentOrigin == PickResultContentOrigin.STASH_CLIPBOARD
    val isEditMode = textMode == PickResultTextMode.EDIT
    val showTextSection = hasTextSection || isEditMode
    val hasImageContent = panelImages.isNotEmpty() || screenshot != null ||
        (awaitingDeferredImage && screenRect?.isEmpty == false)
    val textFirstPanelEnabled = appSettings.floatBallPickTextFirstPanel
    // 屏幕取词入口（悬浮球点词/拖选、区域截图、指针悬停、触钮、通用复制）左上角保留一颗 OCR 来源芯片：
    // 识别开关没开或模型没装时置灰，而不是消失。分享图片 OCR 与剪贴板/收纳入口不适用，
    // 它们各自按可用性只显示对应那一颗。
    val forceOcrSourceChip =
        contentOrigin == PickResultContentOrigin.SCREEN_PICK && !isShareImageOcr &&
            !ocrAvailable && !ocrLoading
    val reserveImageSectionPlaceholder = textFirstPanelEnabled &&
        contentOrigin == PickResultContentOrigin.SCREEN_PICK &&
        !hasImageContent
    val showImageSection = hasImageContent || reserveImageSectionPlaceholder
    val imageSearchState = com.slideindex.app.overlay.panels.PanelRuntimeHooks.imageSearchPanelVisible
        ?.invoke()
    val imageSearchVisible = imageSearchState?.value == true
    val pickPanelAlphaTarget = if (imageSearchVisible) {
        1f - imageSearchPickPanelTransparency.coerceIn(0f, 1f)
    } else {
        1f
    }
    val pickPanelAlpha by animateFloatAsState(
        targetValue = pickPanelAlphaTarget,
        animationSpec = tween(
            durationMillis = appSettings.floatBallPickPanelEnterAnimationMs.coerceIn(64, 400)
        ),
        label = "pickPanelAlphaForImageSearch"
    )

    val density = LocalDensity.current
    val displayMetrics = LocalContext.current.applicationContext.resources.displayMetrics
    val isLandscape = overlayIsLandscape()
    val landscapeDualColumn = isLandscape &&
        showImageSection &&
        showTextSection &&
        hasImageContent &&
        !isEditMode
    val centeredPanel = appSettings.floatBallPickPanelPlacement ==
        com.slideindex.app.settings.PickResultPanelPlacement.CENTER
    // 自定义落位：面板**底边**距屏幕底部的间距（0 = 等同贴底）。
    val customBottomInsetDp = if (
        appSettings.floatBallPickPanelPlacement ==
        com.slideindex.app.settings.PickResultPanelPlacement.CUSTOM
    ) {
        appSettings.floatBallPickPanelCustomBottomInsetDp.dp
    } else {
        0.dp
    }
    // 面板高度上限 = **整块容器高度**（不再是 0.85 屏高）。
    //
    // 取词面板的落位是贴底，所以"再高也不会跑到屏幕外"——顶边最多贴到屏幕顶。定这个上限的
    // 唯一目的就是"别超出屏幕"，而容器的有效高度定义上就是屏幕内可用高度，所以直接用整高即可。
    // 0.85 那档会逼着图片按高度反推缩小宽度，这正是反复反馈的"图片还是被限高、被压窄"。
    //
    // 居中落位例外：它靠外层 `padding(bottom = ime)` 给键盘让位，先维持原比例，避免与键盘叠在一起。
    val maxPanelHeight = if (centeredPanel) {
        overlayContainerHeightDp() *
            overlayPickPanelMaxHeightFraction(appSettings.floatBallPickPanelPlacement)
    } else {
        // 贴底 = 整屏可用高度；自定义还要扣掉底部间距 —— 这正是"间距调大时面板自己变矮、
        // 顶边始终不超出屏幕顶部"的实现。
        (overlayContainerHeightDp() - customBottomInsetDp).coerceAtLeast(PANEL_MIN_TOTAL_HEIGHT)
    }
    val containerWidth = overlayContainerWidthDp()
    val panelLayoutWidth = overlayPickPanelMaxWidth(appSettings.floatBallPickPanelPlacement)
    // 竖屏大屏（平板 / 折叠内屏）上面板会被收窄并居中；手机上 panelLayoutWidth == 屏宽，观感不变。
    val panelWidthLimited = panelLayoutWidth < containerWidth
    val imageContentWidth = if (landscapeDualColumn) {
        (panelLayoutWidth * LANDSCAPE_DUAL_COLUMN_AUX_WEIGHT - 40.dp).coerceAtLeast(80.dp)
    } else {
        // 图片区按面板实际宽度收窄：面板一旦被限宽，图片就不能再按整屏宽算，否则会超出卡片被裁。
        (panelLayoutWidth - 40.dp).coerceAtLeast(80.dp)
    }

    val dismissInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val panelSearchEngines = remember(searchEngines) {
        SearchEngineStore.textPickPanelEngines(searchEngines)
    }
    val hasSearchGrid = showTextSection && panelSearchEngines.isNotEmpty()
    val effectiveSearchGridColumns = if (overlayIsLandscape()) {
        val gridWidth = if (landscapeDualColumn) {
            panelLayoutWidth * LANDSCAPE_DUAL_COLUMN_AUX_WEIGHT
        } else {
            panelLayoutWidth
        }
        effectiveSearchGridColumns(searchEngineGridColumns, gridWidth, isLandscape = true)
    } else {
        searchEngineGridColumns
    }
    val searchGridReservedHeight = if (hasSearchGrid) {
        pickResultSearchGridReservedHeight(
            searchEngineGridRows,
            searchEngineShowLabels,
            effectiveSearchGridColumns
        )
    } else {
        0.dp
    }
    val textImageDividerBaseHeight = if (showImageSection && showTextSection) {
        TEXT_IMAGE_DIVIDER_HEIGHT
    } else {
        0.dp
    }
    val textSectionChromeHeight = if (showTextSection) {
        pickResultTextSectionChromeReservedHeight()
    } else {
        0.dp
    }
    val idealTextBodyHeight = if (showTextSection) {
        pickResultTextBodyAllocatedHeight(textSizeSp)
    } else {
        0.dp
    }
    val minTextBodyHeight = if (showTextSection) {
        pickResultMinTextBodyAllocatedHeight(
            textSizeSp = textSizeSp,
            lines = pickResultMinTextBodyLines()
        )
    } else {
        0.dp
    }
    val panelVerticalPadding = PANEL_VERTICAL_PADDING * 2
    val imageSectionFixedChrome = if (showImageSection) {
        pickResultImageSectionReservedHeight(0.dp, true) // Always use true for stable max height calculation
    } else {
        0.dp
    }
    // 图片可用高度 = 面板高度 − 上下留白 − **搜索网格预留** − **文本区预留** − 图片区自身 chrome。
    //
    // 优先级是「搜索区、文本区先站住自己的自然高度 → 剩下的才给图片」：面板高度有限（不超出屏幕），
    // 装不下时就该**图片等比缩小**（宽度跟着缩、形状不变），而不是把搜索区裁掉一截或让文本区变细条。
    // 之前漏扣文本区，算出来的上限（683dp）比图片实际需要（389dp）还大，所以图片一次都没缩过。
    //
    // 也不再取 `panelMaxImageHeight`（竖屏=屏宽 / 0.8 屏高那套）：那是与宽度无关的独立上限，
    // 会在这个额度**本来够用**时把图片额外压窄。
    val panelImageHeightCeiling = (
        maxPanelHeight -
            panelVerticalPadding -
            searchGridReservedHeight -
            (if (showTextSection) {
                textSectionChromeHeight + textImageDividerBaseHeight + minTextBodyHeight
            } else {
                0.dp
            }) -
            imageSectionFixedChrome
        ).coerceAtLeast(PANEL_MIN_IMAGE_HEIGHT)
    val effectivePanelMaxImageHeight = panelImageHeightCeiling
    val panelImageDisplaySize = if (hasImageContent) {
        pickResultImageDisplaySize(
            bitmap = screenshot ?: panelImages.firstOrNull(),
            contentWidth = imageContentWidth,
            maxHeight = effectivePanelMaxImageHeight,
            density = density,
            screenRect = screenRect,
            layoutMeta = layoutMeta,
            screenWidthPx = displayMetrics.widthPixels,
            screenHeightPx = displayMetrics.heightPixels,
        )
    } else PickResultImageDisplaySize(0.dp, 0.dp)

    // 临时诊断：图片尺寸类反馈无法靠读代码判定（基准尺寸？视口？面板上限？），只有真机数值能一刀切开。
    com.slideindex.app.diagnostic.EdgeDiag.log(
        "pickImage",
        "bitmap=${screenshot?.let { "${it.width}x${it.height}" }} screenRect=$screenRect " +
            "contentWidth=$imageContentWidth viewport=${panelImageDisplaySize.width}x" +
            "${panelImageDisplaySize.height} naturalH=${panelImageDisplaySize.naturalHeight} " +
            "maxH=$effectivePanelMaxImageHeight panelCap=$maxPanelHeight grid=$searchGridReservedHeight " +
            "style=${appSettings.floatBallPickPanelStyle} textFirst=$textFirstPanelEnabled " +
            "showText=$showTextSection hasImage=$hasImageContent landscapeDual=$landscapeDualColumn " +
            "editMode=$isEditMode"
    )

    val isIntegratedBottomBar = appSettings.floatBallPickPanelStyle == com.slideindex.app.settings.PickResultPanelStyle.INTEGRATED_BOTTOM_BAR
    val collapsedImageSectionHeight = 0.dp
    val minImageSectionHeight = 0.dp
    val maxImageSectionHeight = when {
        hasImageContent -> pickResultImageSectionReservedHeight(
            imageMaxHeight = panelImageDisplaySize.height,
            isImageVisible = true,
            includeSearchBar = true
        )
        reserveImageSectionPlaceholder -> pickResultImageSectionReservedHeight(
            imageMaxHeight = 0.dp,
            isImageVisible = false,
            includeSearchBar = true
        )
        else -> 0.dp
    }
    val searchGridSectionPrefixHeight = if (showTextSection || showImageSection) {
        12.dp + 1.dp + 12.dp
    } else {
        0.dp
    }
    val expandedSearchGridContentHeight = if (hasSearchGrid) {
        searchGridContentHeight(
            searchEngineGridRows,
            searchEngineShowLabels,
            effectiveSearchGridColumns
        )
    } else {
        0.dp
    }
    val maxSearchSectionHeight = if (hasSearchGrid) {
        searchGridSectionPrefixHeight + expandedSearchGridContentHeight
    } else {
        0.dp
    }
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

    val initialSearchGridExpanded = when (appSettings.floatBallPickSearchGridDefaultState) {
        com.slideindex.app.settings.PickResultSearchGridDefaultState.ALWAYS_EXPANDED -> true
        com.slideindex.app.settings.PickResultSearchGridDefaultState.ALWAYS_COLLAPSED -> false
        com.slideindex.app.settings.PickResultSearchGridDefaultState.REMEMBER_LAST -> appSettings.floatBallPickSearchGridLastExpanded
    }
    val isImageVisible = remember(panelShowToken, textFirstPanelEnabled) {
        mutableStateOf(!textFirstPanelEnabled)
    }
    val isSearchGridVisible = remember(panelShowToken) {
        mutableStateOf(initialSearchGridExpanded)
    }
    val scopedCollapseController = remember(panelShowToken, textFirstPanelEnabled) {
        AuxiliaryCollapseController(
            initialCollapseProgress = if (textFirstPanelEnabled) 1f else 0f,
            initialSearchCollapseProgress = if (initialSearchGridExpanded) 0f else 1f
        )
    }
    SideEffect {
        scopedCollapseController.updateTotalCollapsiblePx(totalImageCollapsiblePx)
        scopedCollapseController.updateTotalSearchCollapsiblePx(totalSearchCollapsiblePx)
    }

    LaunchedEffect(isImageVisible.value, hasImageContent) {
        if (!hasImageContent || scopedCollapseController.isDragging) return@LaunchedEffect
        scopedCollapseController.setExpanded(isImageVisible.value)
    }

    LaunchedEffect(isSearchGridVisible.value, hasSearchGrid) {
        if (!hasSearchGrid || scopedCollapseController.isDragging) return@LaunchedEffect
        scopedCollapseController.setSearchExpanded(isSearchGridVisible.value)
    }

    fun applyAuxiliaryDrag(deltaPx: Float) {
        scopedCollapseController.applyDrag(deltaPx)
    }

    fun applySearchAuxiliaryDrag(deltaPx: Float) {
        scopedCollapseController.applySearchDrag(deltaPx)
    }

    fun endImageAuxiliaryDrag() {
        scopedCollapseController.endDrag { expanded ->
            isImageVisible.value = expanded
        }
    }

    fun endSearchAuxiliaryDrag() {
        scopedCollapseController.endSearchDrag { expanded ->
            isSearchGridVisible.value = expanded
        }
    }

    val overlayImeBottom = rememberOverlayImeBottomHeight()
    // 非编辑态窗口不抢焦点，底层 App 的输入法不会被面板收掉；因此这里直接使用真实 IME 高度，
    // 点词 / 图片模式也能随键盘上浮，键盘收起时自动回落。判据与取舍见 pickResultPanelImeBottom。
    val panelImeBottom = pickResultPanelImeBottom(overlayImeBottom, isEditMode)
    val overlayStatusTopPx = WindowInsets.statusBars.getTop(density)
    val overlayImeBottomPx = with(density) { overlayImeBottom.toPx() }
    val hasAuxiliaryCollapse = showImageSection || hasSearchGrid
    // 高度上限按「整屏可用高度」算，键盘让位交给下游各自让一次：
    // 居中落位由本函数外层的 `padding(bottom = ime)` 让，贴底落位由 PickResultPanelLayout 内层让。
    // 真机实测（MEIZU 21，居中落位）：键盘弹出时 containerSize 不缩（一直 851dp），ime 读到 320dp；
    // 若在这里先减一次 ime，卡片只能长到 275dp，反而填不满键盘上方那块空间。
    val panelContentHeight = maxPanelHeight
    val containerHeightForLog = overlayContainerHeightDp()

    LaunchedEffect(panelShowToken) {
        com.slideindex.app.diagnostic.EdgeDiag.log(
            "pickPanelMetrics",
            "placement=${appSettings.floatBallPickPanelPlacement} centered=$centeredPanel " +
                "containerW=$containerWidth panelW=$panelLayoutWidth widthLimited=$panelWidthLimited " +
                "containerH=$containerHeightForLog maxPanelH=$maxPanelHeight " +
                "contentH=$panelContentHeight reservedGrid=$searchGridReservedHeight " +
                "expandedGrid=$expandedSearchGridContentHeight gridVisible=${isSearchGridVisible.value} " +
                "hasGrid=$hasSearchGrid textFirst=$textFirstPanelEnabled " +
                "showText=$showTextSection showImage=$showImageSection ime=$overlayImeBottom " +
                "imeApplied=$panelImeBottom",
        )
    }

    val isTabPaged = appSettings.floatBallPickPanelStyle == com.slideindex.app.settings.PickResultPanelStyle.TAB_PAGED && !landscapeDualColumn
    val showTabBar = isTabPaged && hasImageContent && showTextSection
    // 首次分词和截图都在不可见状态下排版，避免入场中途切换占位布局。
    val waitForText = remember(panelShowToken) {
        contentOrigin == PickResultContentOrigin.SCREEN_PICK &&
            textSource == PickResultTextSource.A11Y && !text.isNullOrBlank() && !isEditMode
    }
    var initialTextReady by remember(panelShowToken) { mutableStateOf(!waitForText) }
    var entranceReady by remember(panelShowToken) { mutableStateOf(!waitForText) }
    var timedOut by remember(panelShowToken) { mutableStateOf(false) }
    var reservedBody by remember(panelShowToken, textMode, textSource) { mutableStateOf(false) }
    val readyToEnter = initialTextReady && !awaitingDeferredImage
    LaunchedEffect(panelShowToken, panelRevealed, readyToEnter) {
        if (!waitForText || entranceReady) return@LaunchedEffect
        if (!panelRevealed) {
            onPanelHidden()
            return@LaunchedEffect
        }
        if (!readyToEnter) {
            delay(450)
            timedOut = true
            reservedBody = !initialTextReady
        }
        // 让最终内容先完成一次测量，再启动位移与文字铺开。
        withFrameNanos { }
        entranceReady = true
        com.slideindex.app.diagnostic.EdgeDiag.log(
            "pickEntrance", "token=$panelShowToken ready=$initialTextReady imagePending=$awaitingDeferredImage timeout=$timedOut"
        )
    }
    val showPanel = panelRevealed && entranceReady

    LaunchedEffect(isEditMode) {
        if (!isEditMode) {
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.requestPickResultPanelFocus?.invoke()
        }
    }

    // 搜索按钮长按直搜：默认引擎未设置时长按不响应，窗口形态记住上次选择。
    // 默认引擎允许是已移入隐藏池的引擎（隐藏只表示不在网格占位）。
    val pickDefaultSearchEngine = remember(
        searchEngines,
        appSettings.floatBallPickDefaultSearchEngineId,
    ) {
        SearchEngineStore.findTextEngineById(
            searchEngines,
            appSettings.floatBallPickDefaultSearchEngineId,
        )
    }
    var lastSearchLaunchFullscreen by remember(panelShowToken) {
        mutableStateOf(PickResultSearchLaunchPrefs.resolveLastFullscreen(context))
    }
    val searchQuickLaunch = if (hasSearchGrid && pickDefaultSearchEngine != null) {
        PickResultSearchQuickLaunch(
            offerFreeWindow = appSettings.freeWindowEnabled,
            initialFullscreen = lastSearchLaunchFullscreen,
            onConfirm = { fullscreen ->
                lastSearchLaunchFullscreen = fullscreen
                PickResultSearchLaunchPrefs.rememberLastFullscreen(context, fullscreen)
                onSearchQuickLaunch(fullscreen)
            },
        )
    } else {
        null
    }

    var panelBoundsInRoot by remember { mutableStateOf(ComposeRect.Zero) }
    var translateTargetMenuVisible by remember { mutableStateOf(false) }
    val panelBoundsState = rememberUpdatedState(panelBoundsInRoot)

    CompositionLocalProvider(LocalPickImageEditAction provides onEditImage) {
    OverlayAwareModuleTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imageViewerVisible) {
                    // 查看器盖住整屏时不能再认「点面板外 = 关面板」，否则点一下图就把面板关了。
                    if (!imageViewerVisible) {
                        detectPickResultDismissOutsidePanelTap(
                            panelBoundsInRoot = { panelBoundsState.value },
                            onDismiss = onDismiss
                        )
                    }
                },
            contentAlignment = if (centeredPanel) Alignment.Center else Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .overlayPickPanelWidth(appSettings.floatBallPickPanelPlacement)
                    .then(
                        when {
                            // 居中样式：把居中区域抬到输入法之上，避免被键盘遮住（仅编辑态，见 panelImeBottom）。
                            centeredPanel -> Modifier.padding(bottom = panelImeBottom)
                            // 自定义落位：整块面板按设定值上浮（面板高度上限已在上面扣过同样的值）。
                            customBottomInsetDp > 0.dp -> Modifier.padding(bottom = customBottomInsetDp)
                            else -> Modifier
                        }
                    )
            ) {
            val selectionOffset = remember(panelShowToken) {
                screenRect?.let { rect ->
                    Offset(
                        rect.exactCenterX() - displayMetrics.widthPixels / 2f,
                        rect.exactCenterY() - displayMetrics.heightPixels / 2f
                    )
                }
            }
            val selectionSize = remember(panelShowToken) {
                screenRect?.takeIf { it.width() > 0 && it.height() > 0 }?.let { rect ->
                    androidx.compose.ui.geometry.Size(rect.width().toFloat(), rect.height().toFloat())
                }
            }
            PickResultPanelSlideHost(
                selectionOffset = selectionOffset,
                selectionSize = selectionSize,
                panelRevealed = showPanel,
                onPanelHidden = onPanelHidden,
                panelEnterAnimationMs = appSettings.floatBallPickPanelEnterAnimationMs,
                panelExitAnimationMs = appSettings.floatBallPickPanelExitAnimationMs,
                // 自定义落位（间距 > 0）时面板是"浮起来"的，用四角圆角的卡片外观，
                // 而不是贴底那种"下边两角是直角"的形状。
                // 竖屏被限宽后两侧已有留白，底部再贴边就成了"左右留白、下边直角"的怪形，同样改用卡片外观；
                // 横屏本来就限宽，保持原来的底边直角贴边，不动既有观感。
                centered = centeredPanel || customBottomInsetDp > 0.dp ||
                    (panelWidthLimited && !isLandscape),
                onPanelBoundsInRoot = { panelBoundsInRoot = it }
            ) { freezeCollapseAnimation ->
                PickResultCollapsePanelColumn(
                revealToken = panelShowToken.takeIf { contentOrigin == PickResultContentOrigin.SCREEN_PICK },
                sessionToken = panelShowToken,
                panelRevealed = showPanel,
                onInitialTextReady = if (waitForText && !initialTextReady) {
                    { initialTextReady = true }
                } else null,
                reserveLoadingHeight = reservedBody,
                controller = scopedCollapseController,
                panelContentHeight = panelContentHeight,
                overlayImeBottom = panelImeBottom,
                pickPanelAlpha = pickPanelAlpha,
                imageSearchVisible = imageSearchVisible,
                dismissInteraction = dismissInteraction,
                cardInteraction = cardInteraction,
                onDismiss = onDismiss,
                isEditMode = isEditMode,
                hasImageContent = showImageSection,
                hasSearchGrid = hasSearchGrid,
                hasAuxiliaryCollapse = hasAuxiliaryCollapse,
                showTextSection = showTextSection,
                minImageSectionHeight = minImageSectionHeight,
                maxImageSectionHeight = maxImageSectionHeight,
                textImageDividerBaseHeight = textImageDividerBaseHeight,
                searchGridSectionPrefixHeight = searchGridSectionPrefixHeight,
                expandedSearchGridContentHeight = expandedSearchGridContentHeight,
                idealTextBodyHeight = idealTextBodyHeight,
                minTextBodyHeight = minTextBodyHeight,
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
                onImageClick = {
                    // 单击图片的动作由设置决定：查看大图 / 编辑 / 保存 / 分享。
                    when (appSettings.pickImageTapAction) {
                        com.slideindex.app.settings.PickImageTapAction.EDIT -> onEditImage?.invoke()
                        com.slideindex.app.settings.PickImageTapAction.SAVE -> onSaveScreenshot()
                        com.slideindex.app.settings.PickImageTapAction.SHARE -> onShareScreenshot()
                        com.slideindex.app.settings.PickImageTapAction.OPEN -> onImageClick()
                        // 查看大图 = 面板内全屏查看器，不再走"用哪个 App 打开"的系统选择。
                        com.slideindex.app.settings.PickImageTapAction.VIEW ->
                            onImageViewerVisibleChange(true)
                    }
                },
                onViewImage = { onImageViewerVisibleChange(true) },
                onCopyImage = onCopyImage,
                onImageIndexChange = onImageIndexChange,
                onImageSectionExpandedChange = { expanded ->
                    isImageVisible.value = expanded
                    scopedCollapseController.setExpanded(expanded)
                },
                onDragEnd = ::endImageAuxiliaryDrag,
                onSearchDragEnd = ::endSearchAuxiliaryDrag,
                applyDrag = ::applyAuxiliaryDrag,
                applySearchDrag = ::applySearchAuxiliaryDrag,
                panelSearchEngines = panelSearchEngines,
                activeText = activeText,
                searchEngineGridColumns = effectiveSearchGridColumns,
                searchEngineGridRows = searchEngineGridRows,
                searchEngineShowLabels = searchEngineShowLabels,
                appSettings = appSettings,
                onSearchEngineClick = onSearchEngineClick,
                text = text,
                textMode = textMode,
                textSource = textSource,
                textSizeSp = textSizeSp,
                ocrAvailable = ocrAvailable,
                forceOcrChip = forceOcrSourceChip,
                a11yAvailable = a11yAvailable,
                ocrLoading = ocrLoading,
                isShareImageOcr = isShareImageOcr,
                barcodeResults = barcodeResults,
                showingTranslation = showingTranslation,
                translateLoading = translateLoading,
                onBackgroundOcr = onBackgroundOcr,
                onTextSourceChange = onTextSourceChange,
                onActiveTextChange = onActiveTextChange,
                onTextModeChange = onTextModeChange,
                onTextChange = onTextChange,
                onShareText = onShareText,
                onShareTextToDefault = onShareTextToDefault,
                onStartTextDrag = onStartTextDrag,
                onProcessText = onProcessText,
                onCopy = onCopy,
                clearSelectionRequest = clearSelectionRequest,
                onTranslate = onTranslate,
                onTranslateLongClick = if (onTranslateTargetSelect != null) {
                    { translateTargetMenuVisible = true }
                } else {
                    onTranslateLongClick
                },
                onRemoveSpaces = onRemoveSpaces,
                onZoomText = { expanded ->
                    val visible = !expanded
                    isImageVisible.value = visible
                    if (!textFirstPanelEnabled) {
                        isSearchGridVisible.value = visible
                    }
                },
                onPinTextToScreen = onPinTextToScreen,
                onStashText = onStashText,
                onGenerateQr = onGenerateQr,
                textFirstPanelEnabled = textFirstPanelEnabled,
                freezeCollapseAnimation = freezeCollapseAnimation,
                landscapeDualColumn = landscapeDualColumn,
                searchQuickLaunch = searchQuickLaunch,
                onToggleSearchGrid = {
                    val next = !isSearchGridVisible.value
                    isSearchGridVisible.value = next
                    scopedCollapseController.setSearchExpanded(next)
                    coroutineScope.launch {
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks
                            .setPickSearchGridExpanded?.invoke(next)
                    }
                },
                resolveLinkAppPreview = resolveLinkAppPreview
            )
            }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = panelNotification != null,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
            ) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    tonalElevation = 6.dp,
                    shadowElevation =
                        if (com.slideindex.app.overlay.rememberOverlayShadowEnabled()) 8.dp else 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 成功画勾、失败画感叹号：提示条以前只有字符串，失败也挂着绿勾。
                        val success = panelNotification?.success != false
                        androidx.compose.material3.Icon(
                            if (success) Icons.Default.Check else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (success) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                androidx.compose.ui.graphics.Color(0xFFFFB4AB)
                            }
                        )
                        Text(
                            text = panelNotification?.text ?: "",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
            if (translateTargetMenuVisible && onTranslateTargetSelect != null) {
                // 长按翻译键：面板内直接列出全部目标语言。
                // 注意：这里不能用 AlertDialog / Dialog —— 浮层是 window type 2038 的 WindowContext，
                // Dialog 默认申请 type 2，系统会直接抛 "Window type mismatch" 崩掉。
                val currentTarget = appSettings.floatBallTranslateTargetLang
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color(0x66000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .heightIn(max = 460.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.pick_result_translate_target_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 16.dp,
                                    bottom = 6.dp,
                                ),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                com.slideindex.app.translate.TranslateLanguageCatalog.options.forEach { option ->
                                    val selected = option.code == currentTarget
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                translateTargetMenuVisible = false
                                                onTranslateTargetSelect?.invoke(option.code)
                                                // 选完语言直接翻译当前选中的文字，省一次点击。
                                                android.util.Log.i(
                                                    "PickTranslate",
                                                    "target language selected code=${option.code}, auto translate",
                                                )
                                                onTranslate(activeText)
                                            }
                                            .padding(horizontal = 20.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = com.slideindex.app.translate.translateTargetAutonym(option.code),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        if (selected) {
                                            Text(
                                                text = "✓",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                            androidx.compose.material3.HorizontalDivider()
                            androidx.compose.material3.TextButton(
                                onClick = { translateTargetMenuVisible = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(stringResource(android.R.string.cancel))
                            }
                        }
                    }
                }
            }
            if (imageViewerVisible) {
                // 盖在面板之上的全屏查看器：满宽 + 纵向滚动，关闭后回到原面板状态。
                screenshot?.let { bitmap ->
                    PickResultFullscreenImage(
                        bitmap = bitmap,
                        onClose = { onImageViewerVisibleChange(false) },
                    )
                }
            }
        }
    }
    }
}
