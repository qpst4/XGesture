package com.slideindex.app.overlay.pickresult

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.PickResultImageToolbarPosition
import com.slideindex.app.settings.SearchEngineConfig

@Composable
fun PickResultImageSection(
    screenshot: Bitmap?,
    panelImages: List<Bitmap>,
    currentImageIndex: Int,
    imageDisplaySize: PickResultImageDisplaySize,
    searchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    showImageSearchBar: Boolean = true,
    /** TAB_PAGED：图片区底部铺一排全部分享目标。 */
    showImageShareGrid: Boolean = false,
    imageToolbarPosition: PickResultImageToolbarPosition = PickResultImageToolbarPosition.LEFT,
    /** 纯图标模式：图片区底栏不再画分享引擎主芯片。 */
    iconBarEnabled: Boolean = false,
    iconBarOrder: List<String> = emptyList(),
    iconBarHidden: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
    onSave: () -> Unit,
    onSaveLongClick: (() -> Unit)? = null,
    onShare: () -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShare]（弹面板）。 */
    onShareToDefault: (() -> Boolean)? = null,
    /** 长按分享键 = 把当前这张图起成系统拖拽；null 时不挂。 */
    onStartDrag: (() -> Unit)? = null,
    onImageSearch: () -> Unit,
    onShareEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onPinToScreen: () -> Unit,
    onStash: () -> Unit,
    onImageClick: () -> Unit,
    /** 工具栏「查看图片」：打开面板内全屏查看器；null 时不显示按钮。 */
    onViewImage: (() -> Unit)? = null,
    onCopyImage: (() -> Unit)? = null,
    onImageIndexChange: (Int) -> Unit,
    sectionExpanded: Boolean,
    onSectionExpandedChange: (Boolean) -> Unit
) {
    val images = panelImages.ifEmpty { listOfNotNull(screenshot) }
    Box(modifier = modifier) {
        if (images.isNotEmpty()) {
            PickResultImageSectionGallery(
                modifier = Modifier.fillMaxSize(),
                images = images,
                currentImageIndex = currentImageIndex,
                imageDisplaySize = imageDisplaySize,
                searchEngines = searchEngines,
                showImageSearchBar = showImageSearchBar,
                showImageShareGrid = showImageShareGrid,
                imageToolbarPosition = imageToolbarPosition,
                iconBarEnabled = iconBarEnabled,
                iconBarOrder = iconBarOrder,
                iconBarHidden = iconBarHidden,
                onSave = onSave,
                onSaveLongClick = onSaveLongClick,
                onShare = onShare,
                onShareToDefault = onShareToDefault,
                onStartDrag = onStartDrag,
                onImageSearch = onImageSearch,
                onShareEngineClick = onShareEngineClick,
                onPinToScreen = onPinToScreen,
                onStash = onStash,
                onImageClick = onImageClick,
                onViewImage = onViewImage,
                onCopyImage = onCopyImage,
                onImageIndexChange = onImageIndexChange,
                sectionExpanded = sectionExpanded,
                onSectionExpandedChange = onSectionExpandedChange
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PickResultImageSectionGallery(
    images: List<Bitmap>,
    currentImageIndex: Int,
    imageDisplaySize: PickResultImageDisplaySize,
    searchEngines: List<com.slideindex.app.settings.SearchEngineConfig>,
    showImageSearchBar: Boolean = true,
    /** TAB_PAGED：图片区底部铺一排全部分享目标。 */
    showImageShareGrid: Boolean = false,
    imageToolbarPosition: PickResultImageToolbarPosition = PickResultImageToolbarPosition.LEFT,
    /** 纯图标模式：图片区底栏不再画分享引擎主芯片。 */
    iconBarEnabled: Boolean = false,
    iconBarOrder: List<String> = emptyList(),
    iconBarHidden: Set<String> = emptySet(),
    onSave: () -> Unit,
    onSaveLongClick: (() -> Unit)? = null,
    onShare: () -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShare]（弹面板）。 */
    onShareToDefault: (() -> Boolean)? = null,
    /** 长按分享键 = 把当前这张图起成系统拖拽；null 时不挂。 */
    onStartDrag: (() -> Unit)? = null,
    onImageSearch: () -> Unit,
    onShareEngineClick: (com.slideindex.app.settings.SearchEngineConfig, Boolean) -> Unit,
    onPinToScreen: () -> Unit,
    onStash: () -> Unit,
    onImageClick: () -> Unit,
    /** 工具栏「查看图片」：打开面板内全屏查看器；null 时不显示按钮。 */
    onViewImage: (() -> Unit)? = null,
    onCopyImage: (() -> Unit)? = null,
    onImageIndexChange: (Int) -> Unit,
    sectionExpanded: Boolean,
    onSectionExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(
        initialPage = currentImageIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size }
    )
    LaunchedEffect(currentImageIndex) {
        if (pagerState.currentPage != currentImageIndex) {
            pagerState.scrollToPage(currentImageIndex.coerceIn(0, images.lastIndex))
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != currentImageIndex) {
            onImageIndexChange(pagerState.settledPage)
        }
    }
    val isDark = com.slideindex.app.ui.theme.LocalAppDarkTheme.current
    val cardBg = if (isDark) Color(0x10FFFFFF) else Color(0xB2FFFFFF)
    val cardBorder = if (isDark) Color(0x24FFFFFF) else Color(0x12000000)
    // 反馈 #401/#5：平铺模式下图片区不再套 16dp 卡片，直接铺满面板宽度。
    val flatSection = rememberPickResultFlatMode()

    androidx.compose.material3.Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (flatSection) 4.dp else 16.dp),
        shape = if (flatSection) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
        color = if (flatSection) Color.Transparent else cardBg,
        border = if (flatSection) null else androidx.compose.foundation.BorderStroke(0.5.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 6.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 图片本体按「原宽 × 宽高比」铺开；比视口高时**竖着滚**查看，而不是把宽度缩掉。
            // 这样面板只占一屏（不会顶出屏幕）、图片保持原宽、下面的搜索区也不被挤压 —— 三个诉求同时成立。
            val imageNaturalHeight = imageDisplaySize.naturalHeight
            val imageOverflows = imageNaturalHeight > imageDisplaySize.height
            // 超出时顶部对齐（先看上半截，滚动看下半截）；没超出时维持原来的居中。
            val scrollContentAlignment =
                if (imageOverflows) Alignment.TopCenter else Alignment.Center
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (images.size == 1) {
                    val image = images.first()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = scrollContentAlignment
                    ) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .width(imageDisplaySize.width)
                                .height(imageNaturalHeight)
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(
                                    onClick = onImageClick,
                                    onLongClick = onCopyImage,
                                ),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 0
                    ) { page ->
                        val image = images[page]
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = scrollContentAlignment
                            ) {
                                Image(
                                    bitmap = image.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .width(imageDisplaySize.width)
                                        .height(imageNaturalHeight)
                                        .clip(RoundedCornerShape(8.dp))
                                        .combinedClickable(
                                            onClick = onImageClick,
                                            onLongClick = onCopyImage,
                                        ),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                    Text(
                        text = "${pagerState.currentPage + 1}/${images.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .background(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (images.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(images.size, key = { it }) { index ->
                        val selected = index == pagerState.currentPage
                        val thumb = images[index]
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onImageIndexChange(index) },
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
            if (showImageSearchBar) {
                PickResultImageSearchBar(
                    engines = searchEngines,
                    onShareEngineClick = onShareEngineClick,
                    onShare = onShare,
                    onShareToDefault = onShareToDefault,
                    onStartImageDrag = onStartDrag,
                    onImageSearch = onImageSearch,
                    onSave = onSave,
                    onViewImage = onViewImage,
                    onSaveLongClick = onSaveLongClick,
                    onPinToScreen = onPinToScreen,
                    onStash = onStash,
                    compactEmbedded = true,
                    imageToolbarPosition = imageToolbarPosition,
                    iconBarEnabled = iconBarEnabled,
                    iconBarOrder = iconBarOrder,
                    iconBarHidden = iconBarHidden,
                )
            }
            if (showImageShareGrid) {
                val shareEngines = com.slideindex.app.settings.SearchEngineStore
                    .imageSharePanelEngines(searchEngines)
                if (shareEngines.isNotEmpty()) {
                    // 整排居中：面板在大屏/平板上被限宽前是整屏宽，靠左排会让右侧空一大片。
                    // 外层 Box 负责居中；LazyRow 不写 fillMaxWidth 时按内容宽度测量，内容超出时仍会被
                    // 约束夹住并保持横滑能力，所以这里不需要再判宽度。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(shareEngines.size, key = { shareEngines[it].id }) { index ->
                                val engine = shareEngines[index]
                                SearchEngineIcon(
                                    engine = engine,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onShareEngineClick(engine, false) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
