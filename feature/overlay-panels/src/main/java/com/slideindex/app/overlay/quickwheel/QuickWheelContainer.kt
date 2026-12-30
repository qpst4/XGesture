package com.slideindex.app.overlay.quickwheel

import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.isCloneTarget
import com.slideindex.app.launcher.showsShellActivityShortcutBadge
import com.slideindex.app.overlay.CloneBadgeOverlay
import com.slideindex.app.overlay.IconMaskDraw
import com.slideindex.app.overlay.MacroBadgeOverlay
import com.slideindex.app.overlay.ShellCommandBadgeOverlay
import com.slideindex.app.overlay.ShortcutBadgeOverlay
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeGeometry
import com.slideindex.app.overlay.layout.QuickWheelStyleSpec
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.settings.IconPlateMode
import com.slideindex.app.settings.QuickWheelIconSource
import com.slideindex.app.settings.QuickWheelSlot
import com.slideindex.app.ui.SearchTextIcon
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import com.slideindex.app.util.IconPlatePainter
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ── 面板图标底板（只给内置图标铺）────────────────────────────────────────────
// 深色 / 浅色底板沿用面板动作图标的默认渐变；雾 / 霾走 IconPlatePainter.drawFog。
// 跟随「面板图标底板」模式，而不是只看应用主题。
private const val PlateDarkTop = 0xFF2F323A.toInt()
private const val PlateDarkBottom = 0xFF1E2026.toInt()
private const val PlateLightTop = 0xFFE6E8F0.toInt()
private const val PlateLightBottom = 0xFFE5E7F0.toInt()

/** 内置图标底板内的字形占比：与面板动作图标「有底板」时同一口径。 */
private const val PLATE_GLYPH_SCALE = 0.54f

/** 雾底板高度暗化比例：与面板的「霾」一致。 */
private const val HAZE_BACKGROUND_DARKEN = 0.60f

// ── 空白占位 / 新增容器 ────────────────────────────────────────────────
private const val PlaceholderFillDark = 0x521E2328
private const val PlaceholderFillLight = 0x66FFFFFF
private const val PlaceholderStrokeDark = 0x73FFFFFF
private const val PlaceholderStrokeLight = 0x661F2937
private const val PlaceholderFillDarkHighlighted = 0x80323940.toInt()
private const val PlaceholderFillLightHighlighted = 0xB8FFFFFF.toInt()
private const val PlaceholderStrokeDarkHighlighted = 0xE6FFFFFF.toInt()
private const val PlaceholderStrokeLightHighlighted = 0xCC0F766E.toInt()
private const val PlusDark = 0xB8FFFFFF.toInt()
private const val PlusLight = 0xB31F2937.toInt()
private const val PlusDarkHighlighted = 0xFFFFFFFF.toInt()
private const val PlusLightHighlighted = 0xFF0F766E.toInt()
private const val SELECTION_RING_STROKE_DP = 2.5f
/** 选中白圈相对槽位边界的偏移（与圆环启动器一致：外扩 1.5dp 再描 2.5dp）。 */
private const val SELECTION_RING_OFFSET_DP = 1.5f
private const val DASH_ON_DP = 3.5f
private const val DASH_OFF_DP = 2.5f

/**
 * 单个轮盘槽位。
 *
 * 现在槽位就是图标本身：
 * - 应用 / 图库 / 快捷方式图标按 [QuickWheelStyleSpec.iconShape] 裁切后直接显示（不铺容器底板）；
 * - 内置动作 / 图标库 / 字体 / 文字图标铺「面板图标底板」，底板模式由 [iconPlateMode] 决定；
 * - 不显示文字标签；选中态由圆环启动器同款白色轮廓表示。
 *
 * placeholder 是用户主动留出的空位（预览 / 配置里显示"空白阴影"，运行时由 PlacedContainer 跳过）。
 * `showEmptyGhost` 让配置 / 编辑层把尚未配置的普通槽位也显示成空白占位，避免变成"看不见的格子"。
 */
@Composable
fun QuickWheelContainer(
    slot: QuickWheelSlot,
    sizePx: Float,
    style: QuickWheelStyleSpec,
    iconPlateMode: IconPlateMode,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    scale: Float = 1f,
    showEmptyGhost: Boolean = false,
) {
    val density = LocalDensity.current
    val renderSize = with(density) { (sizePx * scale).toDp() }
    val isEmpty = !slot.isConfigured
    if (isEmpty && !slot.placeholder && !showEmptyGhost) return

    Box(
        modifier = modifier
            .size(renderSize)
            .then(
                if (highlighted) {
                    Modifier.drawWithContent {
                        drawContent()
                        drawQuickWheelSelectionRing(style.iconShape)
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isEmpty) {
            QuickWheelPlaceholderShape(
                size = renderSize,
                iconShape = style.iconShape,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            QuickWheelSlotIcon(
                slot = slot,
                size = renderSize,
                iconShape = style.iconShape,
                iconPlateMode = iconPlateMode,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 编辑层专用的「新增容器」：图标形状的虚线轮廓 + 细线加号。
 *
 * 形状 / 颜色参考圆环启动器的空槽位；`highlighted` 时轮廓和加号提亮。
 */
@Composable
fun QuickWheelAddContainer(
    sizePx: Float,
    iconShape: FvIconShape,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val density = LocalDensity.current
    val sizeDp = with(density) { sizePx.toDp() }
    val dark = LocalAppDarkTheme.current
    val plusColor = when {
        highlighted -> if (dark) Color(PlusDarkHighlighted) else Color(PlusLightHighlighted)
        else -> if (dark) Color(PlusDark) else Color(PlusLight)
    }
    Box(
        modifier = modifier
            .size(sizeDp)
            .drawBehind {
                drawPlaceholderShape(
                    shape = iconShape,
                    dark = dark,
                    highlighted = highlighted,
                    dashed = true,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        ThinPlusIcon(
            sizeDp = sizeDp * 0.34f,
            color = plusColor,
            strokeDp = 1.8f,
        )
    }
}

/**
 * 单个槽位的图标（浮层槽位 / 预览 / 配置页 / 编辑层 / HUD 复用）。
 *
 * 与槽位容器共用同一套图标解析：
 * - 应用 / 图库图标：按 [iconShape] 裁切（透明留白先裁掉，与圆环启动器同一套 `IconMaskDraw`）；
 * - 快捷方式 / 宏等动作：优先展示真实图标；
 * - 内置动作 / 图标库 / 字体 / 文字：铺「面板图标底板」（含雾 / 霾），字形按底板内边距缩小；
 * - 角标（快捷方式 / 宏 / 分身）与原来一致，画在图标本体右下角。
 */
@Composable
fun QuickWheelSlotIcon(
    slot: QuickWheelSlot,
    size: Dp,
    iconShape: FvIconShape,
    iconPlateMode: IconPlateMode,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { size.toPx() }.roundToInt().coerceAtLeast(1)
    val iconRevision = PanelRuntimeHooks.iconCacheRevision?.invoke().orEmpty()
    // 只回退到「单击动作」：容器图标必须只受单击动作影响（长按动作不得改变图标）。
    val fallbackAction = slot.tapAction.takeIf { it.type != GestureActionType.NONE }
    val libraryVector = remember(slot.iconSource, slot.iconValue) {
        if (slot.iconSource == QuickWheelIconSource.ICON_LIBRARY) {
            QuickWheelIconResolver.vectorFor(slot.iconValue)
        } else {
            null
        }
    }
    val bitmap = when (slot.iconSource) {
        QuickWheelIconSource.APP_ICON,
        QuickWheelIconSource.GALLERY,
        -> remember(slot, targetPx, iconRevision) {
            QuickWheelIconResolver.bitmapFor(context, slot, targetPx)
        }

        else -> null
    }
    val actionBitmap = if (slot.iconSource == QuickWheelIconSource.NONE && fallbackAction != null) {
        remember(fallbackAction, targetPx, iconRevision, iconShape) {
            when (fallbackAction) {
                is GestureAction.LaunchApp,
                is GestureAction.LaunchShortcut,
                is GestureAction.RunMacro,
                -> QuickWheelIconResolver.actionBitmapFor(context, fallbackAction, targetPx)

                else -> PanelRuntimeHooks.quickLauncherIconBitmap?.invoke(
                    QuickLauncherItem.action(fallbackAction),
                    emptyMap(),
                    targetPx,
                    context,
                    QuickWheelIconResolver.activityShortcuts(context),
                    emptyList(),
                    iconShape,
                )?.asImageBitmap()
            }
        }
    } else {
        null
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> QuickWheelMaskedBitmap(
                bitmap = bitmap,
                iconShape = iconShape,
                modifier = Modifier.fillMaxSize(),
            )

            libraryVector != null -> QuickWheelBuiltinPlate(
                size = size,
                iconShape = iconShape,
                iconPlateMode = iconPlateMode,
                modifier = Modifier.fillMaxSize(),
            ) { tint, glyphSize ->
                Icon(
                    imageVector = libraryVector,
                    contentDescription = slot.name.ifBlank { null },
                    tint = tint,
                    modifier = Modifier.size(glyphSize),
                )
            }

            slot.iconSource == QuickWheelIconSource.FONT_ICON && slot.iconValue.isNotBlank() ->
                QuickWheelBuiltinPlate(
                    size = size,
                    iconShape = iconShape,
                    iconPlateMode = iconPlateMode,
                    modifier = Modifier.fillMaxSize(),
                ) { tint, glyphSize ->
                    MiuixTheme(colors = MiuixTheme.colorScheme.copy(onSurface = tint)) {
                        PanelRuntimeHooks.actionIconView?.content(
                            action = GestureAction.None,
                            iconKey = slot.iconValue,
                            sizeDp = glyphSize.value.toInt().coerceAtLeast(1),
                            // 槽位自己已经铺了面板底板。
                            showBackground = false,
                        )
                    }
                }

            slot.iconSource == QuickWheelIconSource.TEXT && slot.iconValue.isNotBlank() ->
                QuickWheelBuiltinPlate(
                    size = size,
                    iconShape = iconShape,
                    iconPlateMode = iconPlateMode,
                    modifier = Modifier.fillMaxSize(),
                ) { tint, glyphSize ->
                    SearchTextIcon(
                        text = slot.iconValue,
                        iconSize = glyphSize,
                        color = slot.textColorArgb?.let { Color(it) } ?: tint,
                        modifier = Modifier.size(glyphSize),
                    )
                }

            actionBitmap != null -> QuickWheelMaskedBitmap(
                bitmap = actionBitmap,
                iconShape = iconShape,
                modifier = Modifier.fillMaxSize(),
            )

            fallbackAction != null -> QuickWheelBuiltinPlate(
                size = size,
                iconShape = iconShape,
                iconPlateMode = iconPlateMode,
                modifier = Modifier.fillMaxSize(),
            ) { tint, glyphSize ->
                MiuixTheme(colors = MiuixTheme.colorScheme.copy(onSurface = tint)) {
                    PanelRuntimeHooks.actionIconSlot?.content(
                        fallbackAction,
                        glyphSize.value.toInt().coerceAtLeast(1),
                    )
                }
            }

            slot.name.isNotBlank() -> QuickWheelBuiltinPlate(
                size = size,
                iconShape = iconShape,
                iconPlateMode = iconPlateMode,
                modifier = Modifier.fillMaxSize(),
            ) { tint, glyphSize ->
                Text(
                    text = slot.name.take(1),
                    color = tint,
                    fontSize = (glyphSize.value * 0.9f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // 角标与图标本体同尺寸叠放（快捷方式 / Shell / 宏）。
        QuickWheelIconBadge(action = slot.tapAction, iconSize = size)
        // 分身黄点：画在形状裁剪之外，避免被圆形 / 方形轮廓切掉一半。
        if (fallbackAction?.isCloneTarget(context) == true) {
            CloneBadgeOverlay(
                iconSize = size,
                circular = iconShape == FvIconShape.CIRCLE,
            )
        }
    }
}

/** 内置图标的面板底板；同时给出底板上的字形色与内边距后的字形尺寸。 */
@Composable
private fun QuickWheelBuiltinPlate(
    size: Dp,
    iconShape: FvIconShape,
    iconPlateMode: IconPlateMode,
    modifier: Modifier = Modifier,
    content: @Composable (tint: Color, glyphSize: Dp) -> Unit,
) {
    val systemDark = PanelRuntimeHooks.iconPlateCurrentDark?.invoke()
        ?: LocalAppDarkTheme.current
    val dark = when (iconPlateMode) {
        IconPlateMode.DARK -> true
        IconPlateMode.LIGHT -> false
        IconPlateMode.SYSTEM_DARK -> systemDark
        IconPlateMode.FOG, IconPlateMode.HAZE -> false
    }
    val fog = iconPlateMode == IconPlateMode.FOG || iconPlateMode == IconPlateMode.HAZE
    val tint = when {
        fog -> MaterialTheme.colorScheme.primary
        dark -> Color.White
        else -> Color.Black
    }
    val glyphSize = size * PLATE_GLYPH_SCALE
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                drawIntoCanvas { canvas ->
                    val width = this.size.width.roundToInt().coerceAtLeast(1)
                    val height = this.size.height.roundToInt().coerceAtLeast(1)
                    val androidCanvas = canvas.nativeCanvas
                    if (fog) {
                        IconPlatePainter.drawFog(
                            canvas = androidCanvas,
                            sizePx = minOf(width, height),
                            fvShape = iconShape,
                            backgroundDarken = if (iconPlateMode == IconPlateMode.HAZE) {
                                HAZE_BACKGROUND_DARKEN
                            } else {
                                0f
                            },
                        )
                    } else {
                        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
                        val path = Path()
                        IconShapeGeometry.outlinePath(iconShape, rect, path)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = LinearGradient(
                                0f,
                                0f,
                                0f,
                                height.toFloat(),
                                if (dark) PlateDarkTop else PlateLightTop,
                                if (dark) PlateDarkBottom else PlateLightBottom,
                                Shader.TileMode.CLAMP,
                            )
                        }
                        androidCanvas.drawPath(path, paint)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(tint, glyphSize)
    }
}

/** 应用 / 图库 / 真实动作图标：先裁透明留白，再按图标形状裁切（与圆环启动器同一套）。 */
@Composable
private fun QuickWheelMaskedBitmap(
    bitmap: ImageBitmap,
    iconShape: FvIconShape,
    modifier: Modifier = Modifier,
) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    Canvas(modifier = modifier) {
        val androidBitmap = bitmap.asAndroidBitmap()
        drawIntoCanvas { canvas ->
            IconMaskDraw.draw(
                canvas = canvas.nativeCanvas,
                bitmap = androidBitmap,
                bounds = RectF(0f, 0f, size.width, size.height),
                shape = iconShape,
                paint = paint,
            )
        }
    }
}

/**
 * 圆环启动器同款的选中轮廓：沿图标形状在槽位边界外扩 1.5dp 画一圈 2.5dp 白线。
 *
 * 画在 Box 边界之外（Compose 默认不裁剪），视觉上与圆环启动器选中槽位时一致。
 */
private fun DrawScope.drawQuickWheelSelectionRing(iconShape: FvIconShape) {
    val strokePx = SELECTION_RING_STROKE_DP.dp.toPx()
    val offset = SELECTION_RING_OFFSET_DP.dp.toPx()
    val rect = RectF(-offset, -offset, size.width + offset, size.height + offset)
    val path = Path()
    IconShapeGeometry.outlinePath(iconShape, rect, path)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = android.graphics.Color.WHITE
        strokeWidth = strokePx
    }
    drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) }
}

/** 配置 / 编辑层的空白占位：图标形状 + 淡色虚边。 */
@Composable
private fun QuickWheelPlaceholderShape(
    size: Dp,
    iconShape: FvIconShape,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAppDarkTheme.current
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                drawPlaceholderShape(
                    shape = iconShape,
                    dark = dark,
                    highlighted = false,
                    dashed = true,
                )
            },
    )
}

private fun DrawScope.drawPlaceholderShape(
    shape: FvIconShape,
    dark: Boolean,
    highlighted: Boolean,
    dashed: Boolean,
) {
    val inset = 0.75.dp.toPx()
    val rect = RectF(inset, inset, size.width - inset, size.height - inset)
    val path = Path()
    IconShapeGeometry.outlinePath(shape, rect, path)
    val fillColor = when {
        highlighted -> if (dark) PlaceholderFillDarkHighlighted else PlaceholderFillLightHighlighted
        else -> if (dark) PlaceholderFillDark else PlaceholderFillLight
    }
    val strokeColor = when {
        highlighted -> if (dark) PlaceholderStrokeDarkHighlighted else PlaceholderStrokeLightHighlighted
        else -> if (dark) PlaceholderStrokeDark else PlaceholderStrokeLight
    }
    drawIntoCanvas { canvas ->
        val androidCanvas = canvas.nativeCanvas
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        androidCanvas.drawPath(path, fillPaint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = (if (highlighted) 1.6f else 1.25f).dp.toPx()
            pathEffect = if (dashed && !highlighted) {
                DashPathEffect(
                    floatArrayOf(DASH_ON_DP.dp.toPx(), DASH_OFF_DP.dp.toPx()),
                    0f,
                )
            } else {
                null
            }
        }
        androidCanvas.drawPath(path, strokePaint)
    }
}

/**
 * 动作角标：与「动作选择器」列表**同一套规则与外观**
 * （[ShortcutBadgeOverlay] / [ShellCommandBadgeOverlay] 同一位置与比例）。
 *
 * - 快捷方式 → 蓝色快捷方式角标；
 * - 「应用内直达」(cebianshell) 快捷方式 → Shell 角标；
 * - 其它动作（含打开应用）→ 不画，让"有无角标"本身成为"快捷方式"的判据（与列表一致）。
 */
@Composable
fun QuickWheelIconBadge(action: GestureAction, iconSize: Dp) {
    // 「运行宏」格子显示目标 App 图标：加宏角标，和「打开应用」区分
    if (action is GestureAction.RunMacro) {
        MacroBadgeOverlay(iconSize = iconSize)
        return
    }
    val shortcut = action as? GestureAction.LaunchShortcut ?: return
    val context = LocalContext.current
    val isShell = remember(shortcut) {
        shortcut.showsShellActivityShortcutBadge(
            QuickWheelIconResolver.activityShortcuts(context),
        )
    }
    if (isShell) {
        ShellCommandBadgeOverlay(iconSize = iconSize)
    } else {
        ShortcutBadgeOverlay(iconSize = iconSize)
    }
}

/** 细线「+」：参考实现里的新增容器图标。 */
@Composable
private fun ThinPlusIcon(sizeDp: Dp, color: Color, strokeDp: Float) {
    val strokePx = with(LocalDensity.current) { strokeDp.dp.toPx() }
    Canvas(modifier = Modifier.size(sizeDp)) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val arm = size.minDimension / 2f * 0.62f
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(centerX - arm, centerY),
            end = androidx.compose.ui.geometry.Offset(centerX + arm, centerY),
            strokeWidth = strokePx,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(centerX, centerY - arm),
            end = androidx.compose.ui.geometry.Offset(centerX, centerY + arm),
            strokeWidth = strokePx,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}
