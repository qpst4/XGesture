package com.slideindex.app.overlay.dock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

@Composable
internal fun DockOverlayContent(
    state: DockRenderState,
    onDismissAppMenu: () -> Unit = {},
    onAppMenuExitComplete: () -> Unit = {},
    onAppMenuAction: (DockAppMenuState, DockAppMenuAction) -> Unit = { _, _ -> },
    onAppMenuBoundsChanged: (Map<DockAppMenuAction, Rect>) -> Unit = {},
    onAppMenuShortcutBoundsChanged: (Map<String, Rect>) -> Unit = {},
    onAppMenuShortcutClick: (DockAppMenuState, String) -> Unit = { _, _ -> },
) {
    val tick = state.frameTick
    val geom = state.barGeometry ?: return
    val frame = state.layoutFrame ?: return
    val config = state.config
    val palette = state.palette
    val model = state.displayModel
    val density = geom.density
    val stageW = geom.stageRect.width().toFloat()
    val stageH = geom.stageRect.height().toFloat()

    val s = state.foldProgress.coerceIn(0f, 1.06f)
    val sClamped = s.coerceIn(0f, 1f)
    val r = state.presence.coerceIn(0f, 1.06f)
    val rClamped = r.coerceIn(0f, 1f)

    if (rClamped <= 0.002f && sClamped <= 0.002f) return

    // 统一计算当前变形栏体的真实尺寸与中心（背景、分隔线、图标共用同一基准）
    val capsuleLenPx = config.capsuleLengthDp * density
    val capsuleThickPx = config.capsuleThicknessDp * density
    val curBarLen = max(lerpF(capsuleLenPx, frame.barContentLenPx, sClamped) * (0.58f * rClamped + 0.42f), 8f * density)
    val curBarThick = max(lerpF(capsuleThickPx, geom.barThicknessPx, sClamped) * (0.40f * rClamped + 0.60f), 2.5f * density)
    val alongCenter = lerpF(geom.capsuleCenterAlongPx, frame.contentCenterAlongStagePx, sClamped)
    val retractPx = density * (0.9f * config.capsuleThicknessDp + config.capsuleEdgeMarginDp) * (1f - rClamped)
    val curNormalTopPx = lerpF(config.capsuleEdgeMarginDp, DockGeometry.BAR_EDGE_MARGIN_DP, sClamped) * density - retractPx
    val curBarCenterNormalPx = curNormalTopPx + curBarThick * 0.5f
    val statusReservePx = geom.statusStripHeightDp * density * sClamped
    val curIconCenterNormalPx = curNormalTopPx + statusReservePx + (curBarThick - statusReservePx) * 0.5f
    val repositionAlpha by animateFloatAsState(
        targetValue = if (state.edgeRepositionTarget != null) 0.32f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "repositionDockAlpha",
    )
    // 主轴收拢系数：确保图标与分隔线随栏体同比缩进胶囊内部
    val alongCollapseRatio = ((curBarLen - 2f * DockGeometry.SIDE_PADDING_DP * density * sClamped) /
        max(frame.barContentLenPx - 2f * DockGeometry.SIDE_PADDING_DP * density, 1f)).coerceIn(0f, 1f)

    // 只缩放相对展开栏中心的距离，整组元素随当前栏体中心平移。
    fun mapAlong(expandedPositionPx: Float): Float =
        alongCenter + (expandedPositionPx - frame.contentCenterAlongStagePx) * alongCollapseRatio

    val isRepositioning = state.edgeRepositionTarget != null
    val stageOffsetX = if (isRepositioning) geom.stageRect.left.toFloat() else 0f
    val stageOffsetY = if (isRepositioning) geom.stageRect.top.toFloat() else 0f
    val localDensity = androidx.compose.ui.platform.LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .then(
                    if (isRepositioning) {
                        with(localDensity) {
                            Modifier
                                .offset {
                                    androidx.compose.ui.unit.IntOffset(
                                        stageOffsetX.toInt(),
                                        stageOffsetY.toInt(),
                                    )
                                }
                                .size(stageW.toDp(), stageH.toDp())
                        }
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
                .graphicsLayer { alpha = repositionAlpha },
        ) {
        // 1. 栏体与胶囊变形背景
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (tick < 0) return@Canvas
            drawBarAndCapsuleBackground(
                config = config,
                palette = palette,
                geom = geom,
                stageW = stageW,
                stageH = stageH,
                curBarLen = curBarLen,
                curBarThick = curBarThick,
                alongCenter = alongCenter,
                curNormalTopPx = curNormalTopPx,
                s = sClamped,
                r = rClamped,
            )
        }

        // 2. 分组分隔线（跟随栏体主轴与法向中心收拢/舒展）
        val dividerCenter = frame.dividerCenterStagePx
        if (model.hasBothSections && dividerCenter != null) {
            val divAlpha = ((sClamped - 0.22f) / 0.52f).coerceIn(0f, 1f) * rClamped
            if (divAlpha > 0.005f) {
                val divScale = max(sClamped * 0.7f + 0.3f, 0.1f) * frame.fitScale
                val divLenDp = 0.62f * geom.fitIconDp
                val divWpx = (if (geom.edge.isVertical) divLenDp else 1f) * density
                val divHpx = (if (geom.edge.isVertical) 1f else divLenDp) * density
                val mappedDividerAlong = mapAlong(dividerCenter)

                val posX: Float
                val posY: Float
                when (geom.edge) {
                    DockEdge.LEFT -> {
                        posX = curIconCenterNormalPx - divWpx * 0.5f
                        posY = mappedDividerAlong - divHpx * 0.5f
                    }
                    DockEdge.RIGHT -> {
                        posX = stageW - curIconCenterNormalPx - divWpx * 0.5f
                        posY = mappedDividerAlong - divHpx * 0.5f
                    }
                    DockEdge.BOTTOM -> {
                        posX = mappedDividerAlong - divWpx * 0.5f
                        posY = stageH - curIconCenterNormalPx - divHpx * 0.5f
                    }
                    DockEdge.TOP -> {
                        posX = mappedDividerAlong - divWpx * 0.5f
                        posY = curIconCenterNormalPx - divHpx * 0.5f
                    }
                }
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = posX
                            translationY = posY
                            scaleX = divScale
                            scaleY = divScale
                            alpha = divAlpha
                        }
                        .width(if (geom.edge.isVertical) divLenDp.dp else 1.dp)
                        .height(if (geom.edge.isVertical) 1.dp else divLenDp.dp)
                        .clip(RoundedCornerShape(0.6.dp))
                        .background(palette.contentColor.copy(alpha = 0.16f)),
                )
            }
        }

        // 3. Dock 项（全程保持在变形栏体内部，随 s 聚拢/舒展）
        val itemsVisibleAlpha = ((sClamped - 0.14f) / 0.54f).coerceIn(0f, 1f) * rClamped
        if (itemsVisibleAlpha > 0.005f) {
            val foldScale = lerpF(0.28f, 1f, sClamped)
            val scales = state.itemScales
            val offsets = state.itemOffsetsPx
            val appears = state.itemAppears

            model.entries.forEachIndexed { index, entry ->
                if (index >= frame.itemCenterStagePx.size) return@forEachIndexed
                val magScale = scales.getOrElse(index) { 1f }
                val offsetPx = offsets.getOrElse(index) { 0f }
                val appear = appears.getOrElse(index) { 1f }.coerceIn(0f, 1f)
                val lift = if (state.clickLiftIndex == index) state.clickLiftProgress else 0f
                val totalScale = (magScale * frame.fitScale * foldScale * (1f + 0.03f * lift) * (0.55f + 0.45f * appear))
                    .coerceAtLeast(0.08f)
                val itemAlpha = (itemsVisibleAlpha * appear).coerceIn(0f, 1f)
                if (itemAlpha <= 0.005f) return@forEachIndexed

                // 放大镜与点击抬起在展开态下向屏幕内侧浮出栏体
                val magExtraNormalPx = (magScale * frame.fitScale - 1f).coerceAtLeast(0f) * geom.fitIconPx * 0.5f * sClamped
                val liftNormalPx = 0.22f * geom.fitIconPx * lift * sClamped
                val centerNormalFromEdgePx = curIconCenterNormalPx + magExtraNormalPx + liftNormalPx

                val slotSizePx = geom.fitIconPx
                val centerAlong = mapAlong(frame.itemCenterStagePx[index] + offsetPx)
                val tx: Float
                val ty: Float
                when (geom.edge) {
                    DockEdge.LEFT -> {
                        tx = centerNormalFromEdgePx - slotSizePx * 0.5f
                        ty = centerAlong - slotSizePx * 0.5f
                    }
                    DockEdge.RIGHT -> {
                        tx = stageW - centerNormalFromEdgePx - slotSizePx * 0.5f
                        ty = centerAlong - slotSizePx * 0.5f
                    }
                    DockEdge.BOTTOM -> {
                        tx = centerAlong - slotSizePx * 0.5f
                        ty = stageH - centerNormalFromEdgePx - slotSizePx * 0.5f
                    }
                    DockEdge.TOP -> {
                        tx = centerAlong - slotSizePx * 0.5f
                        ty = centerNormalFromEdgePx - slotSizePx * 0.5f
                    }
                }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = tx
                            translationY = ty
                            scaleX = totalScale
                            scaleY = totalScale
                            alpha = itemAlpha
                        }
                        .size(geom.fitIconDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    DockEntryGlyph(
                        entry = entry,
                        edge = geom.edge,
                        iconSizeDp = geom.fitIconDp,
                        palette = palette,
                    )
                }

                // 活动应用小圆点（3.6dp，贴近贴靠边，同样随主轴收拢）
                if (entry.isActiveApp) {
                    val dotSizePx = 3.6f * density
                    val dotEdgeDistPx = curNormalTopPx + statusReservePx + 2.4f * density * sClamped
                    val dx: Float
                    val dy: Float
                    when (geom.edge) {
                        DockEdge.LEFT -> {
                            dx = dotEdgeDistPx
                            dy = centerAlong - dotSizePx * 0.5f
                        }
                        DockEdge.RIGHT -> {
                            dx = stageW - dotEdgeDistPx - dotSizePx
                            dy = centerAlong - dotSizePx * 0.5f
                        }
                        DockEdge.BOTTOM -> {
                            dx = centerAlong - dotSizePx * 0.5f
                            dy = stageH - dotEdgeDistPx - dotSizePx
                        }
                        DockEdge.TOP -> {
                            dx = centerAlong - dotSizePx * 0.5f
                            dy = dotEdgeDistPx
                        }
                    }
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = dx
                                translationY = dy
                                scaleX = foldScale
                                scaleY = foldScale
                                alpha = itemAlpha
                            }
                            .size(3.6.dp)
                            .clip(CircleShape)
                            .background(palette.contentColor.copy(alpha = 0.88f)),
                    )
                }
            }
        }

        // 4. 文件夹弹出层
        val folderEntry = state.openFolderEntry
        val folderGeom = state.openFolderGeometry
        val folderL = state.folderOpenProgress.coerceIn(0f, 1.05f)
        if (folderEntry != null && folderGeom != null && folderL > 0.005f) {
            DockFolderPopupLayer(
                folderEntry = folderEntry,
                folderGeom = folderGeom,
                barGeom = geom,
                barFrame = frame,
                folderIndex = state.openFolderIndex,
                childHoverScales = state.folderChildHoverScales,
                childFocusAlphas = state.folderChildFocusAlphas,
                palette = palette,
                openProgress = folderL,
                isOpening = state.folderIsOpening,
                barFoldProgress = sClamped,
                presence = rClamped,
            )
        }

        // 5. 悬停/放大镜/文件夹子项/「松开取消」带尖角胶囊气泡
        DockLabelBubbleOverlay(
            state = state,
            geom = geom,
            palette = palette,
            stageW = stageW,
            stageH = stageH,
        )

        // 6. 可选：内嵌于底部 Dock 栏底部的状态信息行（共享栏体纯色/纹理）
        if (config.showStatusBar) {
            DockBottomStatusStrip(
                geom = geom,
                palette = palette,
                alongCenterPx = alongCenter,
                barLenPx = curBarLen,
                curNormalTopPx = curNormalTopPx,
                s = sClamped,
                r = rClamped,
            )
        }
        }

        // 7. 长按固定功能项拖动贴边预览（4 边 × 3 档对齐插槽）
        state.edgeRepositionTarget?.let { targetEdge ->
            DockEdgeDropPreviewOverlay(
                targetEdge = targetEdge,
                targetAlignment = state.edgeRepositionAlignment ?: config.barAlignment,
                pointerStageX = state.edgeRepositionPointerStageX,
                pointerStageY = state.edgeRepositionPointerStageY,
                geom = geom,
                palette = palette,
            )
        }

        // 8. 长按 App 图标方向快捷菜单
        state.appMenuState?.let { menu ->
            DockAppActionMenuOverlay(
                menu = menu,
                visible = state.appMenuVisible,
                geom = geom,
                palette = palette,
                onActionBoundsChanged = onAppMenuBoundsChanged,
                onShortcutBoundsChanged = onAppMenuShortcutBoundsChanged,
                onDismiss = onDismissAppMenu,
                onExitComplete = onAppMenuExitComplete,
                onAction = { action -> onAppMenuAction(menu, action) },
                onShortcutClick = { shortcutId -> onAppMenuShortcutClick(menu, shortcutId) },
            )
        }
    }
}

private fun DrawScope.drawBarAndCapsuleBackground(
    config: DockConfig,
    palette: DockPalette,
    geom: DockBarGeometry,
    stageW: Float,
    stageH: Float,
    curBarLen: Float,
    curBarThick: Float,
    alongCenter: Float,
    curNormalTopPx: Float,
    s: Float,
    r: Float,
) {
    val density = geom.density
    val x: Float
    val y: Float
    val rectW: Float
    val rectH: Float
    when (geom.edge) {
        DockEdge.LEFT -> {
            x = curNormalTopPx
            y = alongCenter - curBarLen * 0.5f
            rectW = curBarThick
            rectH = curBarLen
        }
        DockEdge.RIGHT -> {
            x = stageW - curNormalTopPx - curBarThick
            y = alongCenter - curBarLen * 0.5f
            rectW = curBarThick
            rectH = curBarLen
        }
        DockEdge.BOTTOM -> {
            x = alongCenter - curBarLen * 0.5f
            y = stageH - curNormalTopPx - curBarThick
            rectW = curBarLen
            rectH = curBarThick
        }
        DockEdge.TOP -> {
            x = alongCenter - curBarLen * 0.5f
            y = curNormalTopPx
            rectW = curBarLen
            rectH = curBarThick
        }
    }

    val expandedRadiusDp = 0.225f * geom.fitIconDp + 8.5f
    val cornerRadiusPx = min(
        density * lerpF(config.capsuleThicknessDp * 0.5f, expandedRadiusDp, s),
        min(rectW, rectH) * 0.5f,
    )

    val barMix = ((s - 0.08f) / 0.36f).coerceIn(0f, 1f)
    val barLayerAlpha = barMix * r
    val capsuleLayerAlpha = (1f - barMix) * r

    if (barLayerAlpha > 0.004f) {
        drawThemedRoundedRect(
            palette = palette,
            left = x,
            top = y,
            width = rectW,
            height = rectH,
            cornerRadiusPx = cornerRadiusPx,
            layerAlpha = barLayerAlpha,
        )
    }

    if (capsuleLayerAlpha > 0.004f) {
        drawRoundRect(
            color = palette.capsuleFillColor.copy(alpha = palette.capsuleFillColor.alpha * capsuleLayerAlpha),
            topLeft = Offset(x, y),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
        val strokePx = 0.55f * density
        drawRoundRect(
            color = palette.capsuleStrokeColor.copy(alpha = palette.capsuleStrokeColor.alpha * capsuleLayerAlpha),
            topLeft = Offset(x + strokePx * 0.5f, y + strokePx * 0.5f),
            size = Size(max(0f, rectW - strokePx), max(0f, rectH - strokePx)),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            style = Stroke(width = strokePx),
        )
    }
}

private fun DrawScope.drawThemedRoundedRect(
    palette: DockPalette,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    layerAlpha: Float,
) {
    if (width <= 1f || height <= 1f) return
    val textureId = palette.textureId
    if (textureId != null) {
        drawDockProceduralTexture(
            textureId = textureId,
            left = left,
            top = top,
            width = width,
            height = height,
            cornerRadiusPx = cornerRadiusPx,
            alpha = (palette.textureBgAlpha * layerAlpha).coerceIn(0f, 1f),
        )
    } else {
        drawRoundRect(
            color = palette.baseOpaque.copy(alpha = (palette.solidBgAlpha * layerAlpha).coerceIn(0f, 1f)),
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
    }
}

@Composable
internal fun DockEntryGlyph(
    entry: DockEntry,
    edge: DockEdge,
    iconSizeDp: Float,
    palette: DockPalette,
) {
    val cornerRadiusDp = 0.225f * iconSizeDp
    when (entry) {
        is DockEntry.PinnedAction -> {
            DockPinnedActionIcon(
                action = entry.action,
                edge = edge,
                iconSizeDp = iconSizeDp,
                tint = palette.contentColor,
                cornerRadiusDp = cornerRadiusDp,
            )
        }
        is DockEntry.RecentApp -> {
            DockAppIconImage(
                packageName = entry.packageName,
                sizeDp = (iconSizeDp * 0.88f).dp,
                cornerRadiusDp = (cornerRadiusDp * 0.88f).dp,
                isClone = entry.cloneUserId > 0,
            )
        }
        is DockEntry.FallbackSettings -> {
            DockFallbackIcon(
                tint = palette.contentColor,
                sizeDp = (iconSizeDp * 0.56f).dp,
            )
        }
        is DockEntry.Folder -> {
            val bgColor = if (palette.isLightSurface) {
                Color.Black.copy(alpha = 0.08f)
            } else {
                Color.White.copy(alpha = 0.14f)
            }
            val borderColor = if (palette.isLightSurface) {
                Color.Black.copy(alpha = 0.12f)
            } else {
                Color.White.copy(alpha = 0.20f)
            }
            val shape = RoundedCornerShape(cornerRadiusDp.dp)
            val subSizeDp = 0.34f * iconSizeDp
            val subCornerDp = 0.36f * cornerRadiusDp
            val preview = entry.children.take(4)

            Box(
                modifier = Modifier
                    .size(iconSizeDp.dp)
                    .clip(shape)
                    .background(bgColor)
                    .border(0.75.dp, borderColor, shape)
                    .padding((iconSizeDp * 0.12f).dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    for (row in 0 until 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (col in 0 until 2) {
                                val idx = row * 2 + col
                                Box(
                                    modifier = Modifier.size(subSizeDp.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    preview.getOrNull(idx)?.let { child ->
                                        DockFolderPreviewMiniGlyph(
                                            entry = child,
                                            edge = edge,
                                            subSizeDp = subSizeDp,
                                            subCornerDp = subCornerDp,
                                            palette = palette,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockFolderPreviewMiniGlyph(
    entry: DockEntry,
    edge: DockEdge,
    subSizeDp: Float,
    subCornerDp: Float,
    palette: DockPalette,
) {
    when (entry) {
        is DockEntry.RecentApp -> {
            DockAppIconImage(
                packageName = entry.packageName,
                sizeDp = subSizeDp.dp,
                cornerRadiusDp = subCornerDp.dp,
                isClone = entry.cloneUserId > 0,
            )
        }
        is DockEntry.PinnedAction -> {
            val action = entry.action
            if (action is com.slideindex.app.gesture.GestureAction.LaunchApp && action.packageName.isNotBlank()) {
                DockAppIconImage(
                    packageName = action.packageName,
                    sizeDp = subSizeDp.dp,
                    cornerRadiusDp = subCornerDp.dp,
                    isClone = action.cloneUserId > 0,
                )
            } else {
                DockPinnedActionIcon(
                    action = action,
                    edge = edge,
                    iconSizeDp = subSizeDp,
                    tint = palette.contentColor,
                    cornerRadiusDp = subCornerDp,
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun DockFolderPopupLayer(
    folderEntry: DockEntry.Folder,
    folderGeom: DockFolderGeometry,
    barGeom: DockBarGeometry,
    barFrame: DockLayoutFrame,
    folderIndex: Int,
    childHoverScales: FloatArray,
    childFocusAlphas: FloatArray,
    palette: DockPalette,
    openProgress: Float,
    isOpening: Boolean,
    barFoldProgress: Float,
    presence: Float,
) {
    val density = barGeom.density
    val stageLeft = barGeom.stageRect.left.toFloat()
    val stageTop = barGeom.stageRect.top.toFloat()
    val panelStageLeft = folderGeom.panelRectScreenPx.left - stageLeft
    val panelStageTop = folderGeom.panelRectScreenPx.top - stageTop
    val panelW = folderGeom.panelRectScreenPx.width().toFloat()
    val panelH = folderGeom.panelRectScreenPx.height().toFloat()

    val anchorAlong = barFrame.itemCenterStagePx.getOrElse(folderIndex) { barGeom.capsuleCenterAlongPx }
    val barCenterNormal = (DockGeometry.BAR_EDGE_MARGIN_DP + barGeom.barThicknessDp * 0.5f) * density
    val anchorX: Float
    val anchorY: Float
    when (barGeom.edge) {
        DockEdge.LEFT -> {
            anchorX = barCenterNormal
            anchorY = anchorAlong
        }
        DockEdge.RIGHT -> {
            anchorX = barGeom.stageRect.width() - barCenterNormal
            anchorY = anchorAlong
        }
        DockEdge.BOTTOM -> {
            anchorX = anchorAlong
            anchorY = barGeom.stageRect.height() - barCenterNormal
        }
        DockEdge.TOP -> {
            anchorX = anchorAlong
            anchorY = barCenterNormal
        }
    }

    val lClamped = openProgress.coerceIn(0f, 1f)
    // 展开时面板快速铺开，收起时先缩尺寸后淡出
    val panelAlpha = if (isOpening) {
        (lClamped / 0.42f).coerceIn(0f, 1f) * barFoldProgress * presence
    } else {
        (lClamped / 0.55f).coerceIn(0f, 1f) * barFoldProgress * presence
    }
    if (panelAlpha <= 0.004f) return

    val sizeProgress = (0.34f + 0.66f * openProgress).coerceAtLeast(0.08f)
    val curW = max(8f, panelW * sizeProgress)
    val curH = max(8f, panelH * sizeProgress)
    val targetCenterX = panelStageLeft + panelW * 0.5f
    val targetCenterY = panelStageTop + panelH * 0.5f
    val curCenterX = lerpF(anchorX, targetCenterX, openProgress)
    val curCenterY = lerpF(anchorY, targetCenterY, openProgress)
    val curLeft = curCenterX - curW * 0.5f
    val curTop = curCenterY - curH * 0.5f
    val cornerPx = min(folderGeom.cornerRadiusDp * density * sizeProgress, min(curW, curH) * 0.5f)

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawThemedRoundedRect(
            palette = palette,
            left = curLeft,
            top = curTop,
            width = curW,
            height = curH,
            cornerRadiusPx = cornerPx,
            layerAlpha = panelAlpha,
        )
    }

    val total = folderEntry.children.size.coerceAtLeast(1)
    folderEntry.children.forEachIndexed { idx, child ->
        if (idx >= folderGeom.cellCenterScreenX.size) return@forEachIndexed
        // 展开时按项序号微错峰，收起时同步快速淡出，避免挤在窄面板里
        val itemL = if (isOpening) {
            val delay = (idx.toFloat() / total) * 0.14f
            ((openProgress - delay) / (1f - delay)).coerceIn(0f, 1.06f)
        } else {
            openProgress
        }
        val itemAlpha = if (isOpening) {
            ((itemL.coerceIn(0f, 1f) - 0.14f) / 0.52f).coerceIn(0f, 1f) * barFoldProgress * presence
        } else {
            ((lClamped - 0.36f) / 0.48f).coerceIn(0f, 1f) * barFoldProgress * presence
        }
        if (itemAlpha <= 0.004f) return@forEachIndexed

        val targetX = folderGeom.cellCenterScreenX[idx] - stageLeft
        val targetY = folderGeom.cellCenterScreenY[idx] - stageTop
        val cx = lerpF(anchorX, targetX, itemL)
        val cy = lerpF(anchorY, targetY, itemL)

        val hoverScale = childHoverScales.getOrElse(idx) { 1f }
        val focusAlpha = childFocusAlphas.getOrElse(idx) { 1f }
        val baseChildScale = (0.46f + 0.54f * itemL).coerceAtLeast(0.35f)
        val scale = baseChildScale * hoverScale
        val half = folderGeom.childIconPx * 0.5f

        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = cx - half
                    translationY = cy - half
                    scaleX = scale
                    scaleY = scale
                    alpha = itemAlpha * focusAlpha
                }
                .size(folderGeom.childIconDp.dp),
            contentAlignment = Alignment.Center,
        ) {
            DockEntryGlyph(
                entry = child,
                edge = barGeom.edge,
                iconSizeDp = folderGeom.childIconDp,
                palette = palette,
            )
            if (child.isActiveApp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(3.6.dp)
                        .clip(CircleShape)
                        .background(palette.contentColor.copy(alpha = 0.88f)),
                )
            }
        }
    }
}

@Composable
private fun DockLabelBubbleOverlay(
    state: DockRenderState,
    geom: DockBarGeometry,
    palette: DockPalette,
    stageW: Float,
    stageH: Float,
) {
    val bubble = state.bubble
    val alpha = bubble.alpha.coerceIn(0f, 1f)
    if (alpha <= 0.004f || bubble.text.isBlank()) return

    val metrics = remember(geom.fitIconDp) { DockGeometry.computeBubbleMetrics(geom.fitIconDp) }
    val density = LocalDensity.current.density
    var measuredSize by remember { mutableStateOf(IntSize.Zero) }

    val isCancel = bubble.isCancel
    val bgColor = if (isCancel) DockPalette.CANCEL_BUBBLE_BG else palette.bubbleBgColor
    val borderColor = if (isCancel) DockPalette.CANCEL_BUBBLE_BORDER else palette.bubbleBorderColor
    val textColor = if (isCancel) DockPalette.CANCEL_BUBBLE_TEXT else palette.contentColor

    val bw = measuredSize.width.toFloat()
    val bh = measuredSize.height.toFloat()
    val slideOffsetDp = max(bubble.normalDp - (1f - alpha) * 7.5f, 0f)
    val scale = ((bubble.bounce + 1f) * (bubble.alpha * 0.3f + 0.7f)).coerceIn(0.45f, 1.18f)
    val rotZ = if (geom.edge == DockEdge.BOTTOM || geom.edge == DockEdge.TOP) {
        (bubble.alongVel * 0.0072f).coerceIn(-3.6f, 3.6f)
    } else {
        0f
    }

    val safePadPx = 10f * density
    val tx: Float
    val ty: Float
    var tipOffsetPx = 0f
    val pivot: TransformOrigin
    when (geom.edge) {
        DockEdge.LEFT -> {
            tx = slideOffsetDp * density
            ty = (bubble.alongStagePx - bh * 0.5f).coerceIn(safePadPx, max(safePadPx, stageH - safePadPx - bh))
            pivot = TransformOrigin(0f, 0.5f)
        }
        DockEdge.RIGHT -> {
            tx = stageW - slideOffsetDp * density - bw
            ty = (bubble.alongStagePx - bh * 0.5f).coerceIn(safePadPx, max(safePadPx, stageH - safePadPx - bh))
            pivot = TransformOrigin(1f, 0.5f)
        }
        DockEdge.BOTTOM -> {
            val rawLeft = bubble.alongStagePx - bw * 0.5f
            val clampedLeft = rawLeft.coerceIn(safePadPx, max(safePadPx, stageW - safePadPx - bw))
            tx = clampedLeft
            ty = stageH - slideOffsetDp * density - bh
            tipOffsetPx = (bubble.anchorAlongStagePx - (clampedLeft + bw * 0.5f))
            pivot = TransformOrigin(0.5f, 1f)
        }
        DockEdge.TOP -> {
            val rawLeft = bubble.alongStagePx - bw * 0.5f
            val clampedLeft = rawLeft.coerceIn(safePadPx, max(safePadPx, stageW - safePadPx - bw))
            tx = clampedLeft
            ty = slideOffsetDp * density
            tipOffsetPx = (bubble.anchorAlongStagePx - (clampedLeft + bw * 0.5f))
            pivot = TransformOrigin(0.5f, 0f)
        }
    }

    val startPad = metrics.horizontalPaddingDp + if (geom.edge == DockEdge.LEFT) metrics.tipHeightDp else 0f
    val endPad = metrics.horizontalPaddingDp + if (geom.edge == DockEdge.RIGHT) metrics.tipHeightDp else 0f
    val topPad = metrics.verticalPaddingDp + if (geom.edge == DockEdge.TOP) metrics.tipHeightDp else 0f
    val bottomPad = metrics.verticalPaddingDp + if (geom.edge == DockEdge.BOTTOM) metrics.tipHeightDp else 0f

    Box(
        modifier = Modifier
            .onSizeChanged { measuredSize = it }
            .graphicsLayer {
                translationX = tx
                translationY = ty
                scaleX = scale
                scaleY = scale
                rotationZ = rotZ
                transformOrigin = pivot
                this.alpha = alpha
            }
            .drawBehind {
                drawPointedPillBubble(
                    edge = geom.edge,
                    tipHeightPx = metrics.tipHeightDp * density,
                    tipHalfWidthPx = metrics.tipHalfWidthDp * density,
                    tipOffsetPx = tipOffsetPx,
                    strokeWidthPx = metrics.strokeWidthDp * density,
                    bgColor = bgColor,
                    borderColor = borderColor,
                    textureId = if (isCancel) null else palette.textureId,
                )
            }
            .widthIn(min = metrics.minWidthDp.dp, max = metrics.maxWidthDp.dp)
            .padding(
                start = startPad.dp,
                end = endPad.dp,
                top = topPad.dp,
                bottom = bottomPad.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = bubble.text,
            color = textColor,
            fontSize = metrics.textSizeSp.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 绘制带圆角小三角尖角的胶囊气泡背景与描边。 */
private fun DrawScope.drawPointedPillBubble(
    edge: DockEdge,
    tipHeightPx: Float,
    tipHalfWidthPx: Float,
    tipOffsetPx: Float,
    strokeWidthPx: Float,
    bgColor: Color,
    borderColor: Color,
    textureId: String?,
) {
    val w = size.width
    val h = size.height
    if (w <= 4f || h <= 4f) return

    val inset = 0.65f
    val path = Path()
    when (edge) {
        DockEdge.LEFT -> {
            val bodyLeft = tipHeightPx + inset
            val bodyRight = w - inset
            val bodyTop = inset
            val bodyBottom = h - inset
            val bodyW = max(2f, bodyRight - bodyLeft)
            val bodyH = max(2f, bodyBottom - bodyTop)
            val r = min(bodyH * 0.5f, bodyW * 0.5f)
            val cy = h * 0.5f
            val theta = asin((tipHalfWidthPx / max(r, 1f)).coerceIn(0f, 0.78f))
            val deg = (theta * 180.0 / PI).toFloat()
            val arcStartY = cy + r * sin(theta)
            val arcStartX = bodyLeft + r * (1f - cos(theta))

            path.moveTo(arcStartX, arcStartY)
            path.lineTo(1.2f, cy + 0.75f)
            path.quadraticTo(0.5f, cy, 1.2f, cy - 0.75f)
            path.arcTo(
                rect = Rect(bodyLeft, bodyTop, bodyLeft + 2f * r, bodyBottom),
                startAngleDegrees = 180f + deg,
                sweepAngleDegrees = 90f - deg,
                forceMoveTo = false,
            )
            path.lineTo(bodyRight - r, bodyTop)
            path.arcTo(
                rect = Rect(bodyRight - 2f * r, bodyTop, bodyRight, bodyBottom),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.lineTo(bodyLeft + r, bodyBottom)
            path.arcTo(
                rect = Rect(bodyLeft, bodyTop, bodyLeft + 2f * r, bodyBottom),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f - deg,
                forceMoveTo = false,
            )
            path.close()
        }
        DockEdge.RIGHT -> {
            val bodyLeft = inset
            val bodyRight = w - tipHeightPx - inset
            val bodyTop = inset
            val bodyBottom = h - inset
            val bodyW = max(2f, bodyRight - bodyLeft)
            val bodyH = max(2f, bodyBottom - bodyTop)
            val r = min(bodyH * 0.5f, bodyW * 0.5f)
            val cy = h * 0.5f
            val theta = asin((tipHalfWidthPx / max(r, 1f)).coerceIn(0f, 0.78f))
            val deg = (theta * 180.0 / PI).toFloat()
            val arcEndY = cy - r * sin(theta)
            val arcEndX = bodyRight - r * (1f - cos(theta))

            path.moveTo(arcEndX, arcEndY)
            path.lineTo(w - 1.2f, cy - 0.75f)
            path.quadraticTo(w - 0.5f, cy, w - 1.2f, cy + 0.75f)
            path.arcTo(
                rect = Rect(bodyRight - 2f * r, bodyTop, bodyRight, bodyBottom),
                startAngleDegrees = deg,
                sweepAngleDegrees = 90f - deg,
                forceMoveTo = false,
            )
            path.lineTo(bodyLeft + r, bodyBottom)
            path.arcTo(
                rect = Rect(bodyLeft, bodyTop, bodyLeft + 2f * r, bodyBottom),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.lineTo(bodyRight - r, bodyTop)
            path.arcTo(
                rect = Rect(bodyRight - 2f * r, bodyTop, bodyRight, bodyBottom),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f - deg,
                forceMoveTo = false,
            )
            path.close()
        }
        DockEdge.BOTTOM -> {
            val bodyLeft = inset
            val bodyRight = w - inset
            val bodyTop = inset
            val bodyBottom = h - tipHeightPx - inset
            val bodyW = max(2f, bodyRight - bodyLeft)
            val bodyH = max(2f, bodyBottom - bodyTop)
            val r = min(bodyH * 0.5f, bodyW * 0.5f)
            val minTipX = bodyLeft + r + tipHalfWidthPx + 0.5f
            val maxTipX = bodyRight - r - tipHalfWidthPx - 0.5f
            val tipX = if (minTipX <= maxTipX) {
                (w * 0.5f + tipOffsetPx).coerceIn(minTipX, maxTipX)
            } else {
                w * 0.5f
            }

            path.moveTo(bodyLeft + r, bodyTop)
            path.lineTo(bodyRight - r, bodyTop)
            path.arcTo(
                rect = Rect(bodyRight - 2f * r, bodyTop, bodyRight, bodyBottom),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.lineTo(tipX + tipHalfWidthPx, bodyBottom)
            path.lineTo(tipX + 0.75f, h - 1.2f)
            path.quadraticTo(tipX, h - 0.5f, tipX - 0.75f, h - 1.2f)
            path.lineTo(tipX - tipHalfWidthPx, bodyBottom)
            path.lineTo(bodyLeft + r, bodyBottom)
            path.arcTo(
                rect = Rect(bodyLeft, bodyTop, bodyLeft + 2f * r, bodyBottom),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.close()
        }
        DockEdge.TOP -> {
            val bodyLeft = inset
            val bodyRight = w - inset
            val bodyTop = tipHeightPx + inset
            val bodyBottom = h - inset
            val bodyW = max(2f, bodyRight - bodyLeft)
            val bodyH = max(2f, bodyBottom - bodyTop)
            val r = min(bodyH * 0.5f, bodyW * 0.5f)
            val minTipX = bodyLeft + r + tipHalfWidthPx + 0.5f
            val maxTipX = bodyRight - r - tipHalfWidthPx - 0.5f
            val tipX = if (minTipX <= maxTipX) {
                (w * 0.5f + tipOffsetPx).coerceIn(minTipX, maxTipX)
            } else {
                w * 0.5f
            }

            path.moveTo(bodyLeft + r, bodyTop)
            path.lineTo(tipX - tipHalfWidthPx, bodyTop)
            path.lineTo(tipX - 0.75f, 1.2f)
            path.quadraticTo(tipX, 0.5f, tipX + 0.75f, 1.2f)
            path.lineTo(tipX + tipHalfWidthPx, bodyTop)
            path.lineTo(bodyRight - r, bodyTop)
            path.arcTo(
                rect = Rect(bodyRight - 2f * r, bodyTop, bodyRight, bodyBottom),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.lineTo(bodyLeft + r, bodyBottom)
            path.arcTo(
                rect = Rect(bodyLeft, bodyTop, bodyLeft + 2f * r, bodyBottom),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            path.close()
        }
    }

    if (textureId != null) {
        clipPath(path) {
            drawDockProceduralTexture(
                textureId = textureId,
                left = 0f,
                top = 0f,
                width = w,
                height = h,
                cornerRadiusPx = 0f,
                alpha = 0.96f,
            )
        }
    } else {
        drawPath(path = path, color = bgColor)
    }
    drawPath(path = path, color = borderColor, style = Stroke(width = strokeWidthPx))
}
