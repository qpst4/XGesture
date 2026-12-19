package com.slideindex.app.widget.component.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.CloneBadgeOverlay
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 下拉「最近应用」抽屉（横向分页，支持按时间 / 按次数排序）。
 */
@Composable
fun LauncherPullDownRecentDrawer(
    recentApps: List<LauncherAppEntry>,
    sortMode: Int,
    cols: Int,
    showLabels: Boolean,
    containerBgColor: Color,
    pillBgColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleSortMode: () -> Unit,
    onCollapse: () -> Unit,
    onAppClick: (LauncherAppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageCapacity = cols.coerceAtLeast(4)
    val pageCount = if (recentApps.isEmpty()) 1 else ceil(recentApps.size / pageCapacity.toFloat()).toInt()
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerBgColor)
            .pointerInput(Unit) {
                var accumUp = 0f
                var collapsedInGesture = false
                val thresholdPx = with(density) { 28.dp.toPx() }
                detectVerticalDragGestures(
                    onDragStart = {
                        accumUp = 0f
                        collapsedInGesture = false
                    },
                    onDragEnd = {
                        accumUp = 0f
                        collapsedInGesture = false
                    },
                    onDragCancel = {
                        accumUp = 0f
                        collapsedInGesture = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (collapsedInGesture) return@detectVerticalDragGestures
                        if (dragAmount < 0f) {
                            accumUp += -dragAmount
                            if (accumUp >= thresholdPx) {
                                accumUp = 0f
                                collapsedInGesture = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCollapse()
                            }
                        } else {
                            accumUp = 0f
                        }
                    },
                )
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_launcher_recent_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(pillBgColor)
                    .clickable(onClick = onToggleSortMode)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(
                    if (sortMode == AppLauncherPrefs.RECENT_SORT_BY_COUNT) {
                        R.string.app_launcher_recent_sort_chip_count
                    } else {
                        R.string.app_launcher_recent_sort_chip_time
                    },
                ),
                    fontSize = 11.sp,
                    color = primaryTextColor,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(pillBgColor)
                    .clickable(onClick = onCollapse),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.app_launcher_recent_collapse),
                    tint = primaryTextColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (recentApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.app_launcher_recent_empty),
                    fontSize = 12.sp,
                    color = secondaryTextColor,
                )
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val start = page * pageCapacity
                val slice = recentApps.subList(start, (start + pageCapacity).coerceAtMost(recentApps.size))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    slice.forEach { app ->
                        LauncherAppGridTile(
                            app = app,
                            showLabels = showLabels,
                            primaryTextColor = primaryTextColor,
                            onClick = { onAppClick(app) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat((pageCapacity - slice.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * 长按拖动「快捷胶囊」浮层（4 槽：小窗/全屏、分享、冻结/解冻、详情）。
 */
@Composable
fun LauncherQuickCapsuleOverlay(
    state: QuickCapsuleMenuState?,
    clickToOpenFreeform: Boolean,
    accentColor: Color,
    surfaceColor: Color,
    primaryTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val visible = state != null
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.92f),
        exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.92f),
        modifier = modifier,
    ) {
        if (state == null) return@AnimatedVisibility
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f)),
        ) {
            val density = LocalDensity.current
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()
            val topThreshold = minOf(with(density) { 100.dp.toPx() }, containerH * 0.38f)
            val placeBelow = state.startPosInOverlay.y < topThreshold

            val capsuleHeightPx = with(density) { 78.dp.toPx() }
            val marginPx = with(density) { 12.dp.toPx() }
            val offsetY = if (placeBelow) {
                (state.startPosInOverlay.y + with(density) { 36.dp.toPx() })
                    .coerceAtMost(containerH - capsuleHeightPx - marginPx)
            } else {
                (state.startPosInOverlay.y - capsuleHeightPx - with(density) { 26.dp.toPx() })
                    .coerceAtLeast(marginPx)
            }

            val isCancelled = state.phase == CapsulePhase.CANCELLED
            val altOpenLabel = stringResource(
                if (clickToOpenFreeform) R.string.running_status_click_fullscreen else R.string.running_status_click_window,
            )
            val altOpenHint = stringResource(
                if (clickToOpenFreeform) R.string.app_launcher_open_fullscreen_hint else R.string.app_launcher_open_window_hint,
            )
            val freezeLabel = stringResource(
                if (state.app.isFrozen) R.string.app_launcher_unfreeze else R.string.app_launcher_freeze,
            )
            val freezeHint = stringResource(
                if (state.app.isFrozen) R.string.app_launcher_unfreeze_hint else R.string.app_launcher_freeze_hint,
            )

            val hintText = when {
                isCancelled -> stringResource(R.string.app_launcher_release_cancel)
                state.hoveredIndex == 0 -> stringResource(R.string.app_launcher_release_action, altOpenHint)
                state.hoveredIndex == 1 -> stringResource(R.string.app_launcher_release_share_apk)
                state.hoveredIndex == 2 -> stringResource(R.string.app_launcher_release_action, freezeHint)
                else -> stringResource(R.string.app_launcher_release_app_info)
            }
            val hintIcon = when {
                isCancelled -> null
                state.hoveredIndex == 0 -> if (clickToOpenFreeform) Icons.Default.Fullscreen else Icons.AutoMirrored.Filled.OpenInNew
                state.hoveredIndex == 1 -> Icons.Default.Share
                state.hoveredIndex == 2 -> Icons.Default.AcUnit
                else -> Icons.Default.Info
            }

            val capsuleWidthDp = (maxWidth - 16.dp).coerceAtLeast(136.dp)
            val showTexts = capsuleWidthDp >= 220.dp

            Column(
                modifier = Modifier
                    .offset { IntOffset(with(density) { 8.dp.roundToPx() }, offsetY.roundToInt()) }
                    .width(capsuleWidthDp)
                    .graphicsLayer {
                        if (isCancelled) {
                            scaleX = 0.94f
                            scaleY = 0.94f
                            alpha = 0.55f
                        }
                    }
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(surfaceColor)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (hintIcon != null) {
                        Icon(
                            imageVector = hintIcon,
                            contentDescription = null,
                            tint = primaryTextColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = hintText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = primaryTextColor,
                        maxLines = 1,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val slots = listOf(
                        Triple(
                            altOpenLabel,
                            if (clickToOpenFreeform) Icons.Default.Fullscreen else Icons.AutoMirrored.Filled.OpenInNew,
                            0,
                        ),
                        Triple(stringResource(R.string.app_launcher_share), Icons.Default.Share, 1),
                        Triple(freezeLabel, Icons.Default.AcUnit, 2),
                        Triple(stringResource(R.string.running_status_click_detail), Icons.Default.Info, 3),
                    )
                    slots.forEach { (label, icon, idx) ->
                        val active = !isCancelled && state.hoveredIndex == idx
                        val tint = if (active) accentColor else primaryTextColor
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) accentColor.copy(alpha = 0.14f) else Color.Transparent,
                                )
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = tint,
                                modifier = Modifier.size(14.dp),
                            )
                            if (showTexts) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 长按「底部 2×2 拖拽 / 静态点击菜单」浮层。
 */
@Composable
fun LauncherBottomDragMenuOverlay(
    state: BottomDragMenuState?,
    clickToOpenFreeform: Boolean,
    accentColor: Color,
    surfaceColor: Color,
    cardBgColor: Color,
    primaryTextColor: Color,
    onActionClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == null) return
    val altOpenLabel = stringResource(
        if (clickToOpenFreeform) R.string.running_status_click_fullscreen else R.string.running_status_click_window,
    )
    val altOpenIcon = if (clickToOpenFreeform) Icons.Default.Fullscreen else Icons.AutoMirrored.Filled.OpenInNew
    val freezeLabel = stringResource(
        if (state.app.isFrozen) R.string.app_launcher_unfreeze else R.string.app_launcher_freeze,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.14f))
            .clickable(enabled = state.isStaticClickMode, onClick = onDismiss),
    ) {
        val density = LocalDensity.current
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(surfaceColor)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BottomMenuTile(
                    label = altOpenLabel,
                    icon = altOpenIcon,
                    active = state.hoveredIndex == 0,
                    accentColor = accentColor,
                    cardBgColor = cardBgColor,
                    primaryTextColor = primaryTextColor,
                    clickable = state.isStaticClickMode,
                    onClick = { onActionClick(0) },
                    modifier = Modifier.weight(1f),
                )
                BottomMenuTile(
                    label = stringResource(R.string.app_launcher_share),
                    icon = Icons.Default.Share,
                    active = state.hoveredIndex == 1,
                    accentColor = accentColor,
                    cardBgColor = cardBgColor,
                    primaryTextColor = primaryTextColor,
                    clickable = state.isStaticClickMode,
                    onClick = { onActionClick(1) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BottomMenuTile(
                    label = freezeLabel,
                    icon = Icons.Default.AcUnit,
                    active = state.hoveredIndex == 2,
                    accentColor = accentColor,
                    cardBgColor = cardBgColor,
                    primaryTextColor = primaryTextColor,
                    clickable = state.isStaticClickMode,
                    onClick = { onActionClick(2) },
                    modifier = Modifier.weight(1f),
                )
                BottomMenuTile(
                    label = stringResource(R.string.running_status_click_detail),
                    icon = Icons.Default.Info,
                    active = state.hoveredIndex == 3,
                    accentColor = accentColor,
                    cardBgColor = cardBgColor,
                    primaryTextColor = primaryTextColor,
                    clickable = state.isStaticClickMode,
                    onClick = { onActionClick(3) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 拖拽模式下，应用图标跟随手指悬浮
        if (!state.isStaticClickMode) {
            val iconSizePx = with(density) { 46.dp.toPx() }
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (state.currentPosInOverlay.x - iconSizePx / 2f).roundToInt(),
                            (state.currentPosInOverlay.y - iconSizePx / 2f).roundToInt(),
                        )
                    }
                    .alpha(0.9f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AsyncAppPackageIcon(
                    packageName = state.app.packageName,
                    contentDescription = state.app.name,
                    sizeDp = 46,
                    isClone = state.app.cloneUserId > 0,
                )
                Text(
                    text = state.app.name,
                    fontSize = 11.sp,
                    color = primaryTextColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BottomMenuTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    cardBgColor: Color,
    primaryTextColor: Color,
    clickable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) accentColor.copy(alpha = 0.16f) else cardBgColor
    val tint = if (active) accentColor else primaryTextColor
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (active) Modifier.border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                else Modifier,
            )
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

@Composable
fun LauncherFreezeConfirmDialog(
    app: LauncherAppEntry?,
    surfaceColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    accentColor: Color,
    onConfirm: (LauncherAppEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    if (app == null) return
    val actionWord = stringResource(
        if (app.isFrozen) R.string.app_launcher_unfreeze else R.string.app_launcher_freeze,
    )
    // 悬浮窗上下文没有 Activity Token，禁止使用系统 AlertDialog；改用容器内联遮罩卡片。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .shadow(12.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(surfaceColor)
                .clickable(enabled = false, onClick = {})
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_launcher_freeze_confirm_dialog_title, actionWord),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.app_launcher_freeze_confirm_dialog_body, actionWord, app.name),
                fontSize = 13.sp,
                color = secondaryTextColor,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.app_launcher_cancel), color = secondaryTextColor)
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = { onConfirm(app) }) {
                    Text(actionWord, color = accentColor, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun AsyncAppPackageIcon(
    packageName: String,
    contentDescription: String,
    sizeDp: Int,
    cornerRadiusDp: Int = 10,
    isClone: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var drawable by remember(packageName) {
        mutableStateOf(AppLauncherRepository.peekAppIconDrawable(context, packageName))
    }
    LaunchedEffect(packageName) {
        if (drawable == null) {
            drawable = AppLauncherRepository.loadAppIconDrawable(context, packageName)
        }
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        DrawableIconBox(
            drawable = drawable,
            contentDescription = contentDescription,
            sizeDp = sizeDp,
            cornerRadiusDp = cornerRadiusDp,
        )
        if (isClone) {
            CloneBadgeOverlay(iconSize = sizeDp.dp, circular = false)
        }
    }
}

@Composable
fun DrawableIconBox(
    drawable: Drawable?,
    contentDescription: String,
    sizeDp: Int,
    cornerRadiusDp: Int = 10,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(drawable, sizeDp) {
        drawable?.let { drawableToBitmap(it, sizeDp * 2) }
    }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(cornerRadiusDp.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Gray.copy(alpha = 0.2f)),
            )
        }
    }
}

private fun drawableToBitmap(drawable: Drawable, targetPx: Int): Bitmap? {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    return runCatching {
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetPx
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetPx
        val bmp = Bitmap.createBitmap(w.coerceAtMost(256), h.coerceAtMost(256), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp
    }.getOrNull()
}
