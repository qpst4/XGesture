package com.slideindex.app.screendraw

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.rememberOverlayBlurEnabled
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import kotlin.math.roundToInt

internal enum class ScreenDrawOrientation { HORIZONTAL, VERTICAL }

internal enum class ScreenDrawFinishAction {
    EDIT,       // 进入内置图片编辑器编辑
    OCR,        // 当前屏幕绘制进入取词面板
    COPY,       // 复制到剪贴板
    SAVE,       // 保存
    SAVE_TEMP,  // 临时保存（长按）
    SHARE,      // 分享
    PIN,        // 钉住
}

private val PRESET_COLORS = intArrayOf(
    0xFFFFFFFF.toInt(), // 白
    0xFF000000.toInt(), // 黑
    0xFF8E8E93.toInt(), // 灰
    0xFFFF3B30.toInt(), // 红
    0xFFFF9500.toInt(), // 橙
    0xFFFFCC00.toInt(), // 黄
    0xFF34C759.toInt(), // 绿
    0xFF0A84FF.toInt(), // 蓝
    0xFFAF52DE.toInt(), // 紫
)

/**
 * 一墨 1:1 风格的屏幕绘制工具栏与上下文属性悬浮面板：
 * - 2 行工具栏（第一行 8 个绘制工具，第二行 7 个操作与控制按钮，共 15 个）
 * - 选中当前画笔再次点击弹出专属毛玻璃配置面板
 */
/**
 * 主工具栏（纯净胶囊，尺寸永久固定，零抖动）：
 * - 横排：316dp × 86dp，第一行 8 个工具、第二行 7 个按钮
 * - 竖排：86dp × 316dp，第一列 8 个工具、第二列 7 个按钮
 */
@Composable
internal fun ScreenDrawMainToolbarCompose(
    orientation: ScreenDrawOrientation,
    passthrough: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    currentTool: ScreenDrawTool,
    shape: ScreenDrawShape,
    isFinishActionsShowing: Boolean = false,
    onToolClick: (ScreenDrawTool) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onTogglePassthrough: () -> Unit,
    onToggleOrientation: () -> Unit,
    onMinimize: () -> Unit,
    onFinish: () -> Unit,
    onExit: () -> Unit,
    onBlurEnabled: (Boolean) -> Unit,
    onMoveBy: (Float, Float) -> Unit,
    onMoveFinished: () -> Unit,
) {
    val blurEnabled = rememberOverlayBlurEnabled()
    LaunchedEffect(blurEnabled) { onBlurEnabled(blurEnabled) }

    val scheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    // 关闭「面板毛玻璃」时，这一层是面板唯一的背景来源：不透明纯色（日间 / 深色两套）。
    // 毛玻璃开启时它不参与绘制（底色交给 backdrop 的 tint），否则两层叠加会明显发闷。
    val containerColor = if (isDark) Color(0xFF22242A) else Color(0xFFF7F8FA)
    val borderColor = scheme.outline.copy(alpha = 0.18f)
    val capsuleShadow = if (blurEnabled) 18.dp else 12.dp

    val haptic = LocalHapticFeedback.current
    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGesturesAfterLongPress(
            onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDragEnd = { onMoveFinished() },
            onDragCancel = { onMoveFinished() },
        ) { change, dragAmount ->
            change.consume()
            onMoveBy(dragAmount.x, dragAmount.y)
        }
    }

    GlassCapsule(containerColor, borderColor, blurEnabled, capsuleShadow) {
        if (orientation == ScreenDrawOrientation.VERTICAL) {
            // 竖排：86dp × 316dp，第一列 8 个工具、第二列 8 个按钮（列宽 34dp，左右 padding 各 7dp）
            // 两列 SpaceBetween 后仍是 4dp 间距，两列上下完全对称（总高不变）。
            Row(
                modifier = Modifier
                    .width(86.dp)
                    .height(316.dp)
                    .padding(horizontal = 7.dp, vertical = 8.dp)
                    .then(dragModifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ToolButton(painterResource(R.drawable.ic_iconoir_edit_pencil), currentTool == ScreenDrawTool.PEN) {
                        onToolClick(ScreenDrawTool.PEN)
                    }
                    ToolButton(painterResource(R.drawable.ic_remix_eraser), currentTool == ScreenDrawTool.ERASER) {
                        onToolClick(ScreenDrawTool.ERASER)
                    }
                    ToolButton(shapePainter(shape), currentTool == ScreenDrawTool.SHAPE) {
                        onToolClick(ScreenDrawTool.SHAPE)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_text), currentTool == ScreenDrawTool.TEXT) {
                        onToolClick(ScreenDrawTool.TEXT)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_mosaic), currentTool == ScreenDrawTool.MOSAIC) {
                        onToolClick(ScreenDrawTool.MOSAIC)
                    }
                    // 「背景」挨在马赛克右侧：整屏毛玻璃模糊 / 纯色填充，参数在浮窗里调。
                    ToolButton(painterResource(R.drawable.ic_screen_draw_background), currentTool == ScreenDrawTool.BACKGROUND) {
                        onToolClick(ScreenDrawTool.BACKGROUND)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_number), currentTool == ScreenDrawTool.NUMBER) {
                        onToolClick(ScreenDrawTool.NUMBER)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_frame), currentTool == ScreenDrawTool.BOX_SELECT) {
                        onToolClick(ScreenDrawTool.BOX_SELECT)
                    }
                }
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ToolButton(painterResource(R.drawable.ic_iconoir_trash), false) { onClear() }
                    ToolButton(painterResource(R.drawable.ic_iconoir_undo), false, enabled = canUndo) { onUndo() }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_redo), false, enabled = canRedo) { onRedo() }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_rotate_horizontal), false) {
                        onToggleOrientation()
                    }
                    ToolButton(
                        icon = painterResource(R.drawable.ic_iconoir_reduce),
                        selected = false,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleOrientation()
                        },
                        onClick = { onMinimize() },
                    )
                    ToolButton(painterResource(R.drawable.ic_iconoir_one_finger_gesture), passthrough) {
                        onTogglePassthrough()
                    }
                    ToolButton(painterResource(R.drawable.ic_iconoir_check), isFinishActionsShowing) { onFinish() }
                    ToolButton(painterResource(R.drawable.ic_iconoir_xmark), false) { onExit() }
                }
            }
        } else {
            // 横排：316dp × 86dp，第一行 8 个工具、第二行 8 个按钮（行高 34dp，上下 padding 各 7dp）
            // 两行均 8 个 34dp 按钮塞进 300dp 内容宽后 SpaceBetween 间距 4dp；宽度不能再涨，
            // 316dp + 40dp 阴影留白已经接近窄屏（360dp）上限。
            Column(
                modifier = Modifier
                    .width(316.dp)
                    .height(86.dp)
                    .padding(horizontal = 8.dp, vertical = 7.dp)
                    .then(dragModifier),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 第一行：8 个绘制工具（高 34dp；背景在马赛克右侧）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolButton(painterResource(R.drawable.ic_iconoir_edit_pencil), currentTool == ScreenDrawTool.PEN) {
                        onToolClick(ScreenDrawTool.PEN)
                    }
                    ToolButton(painterResource(R.drawable.ic_remix_eraser), currentTool == ScreenDrawTool.ERASER) {
                        onToolClick(ScreenDrawTool.ERASER)
                    }
                    ToolButton(shapePainter(shape), currentTool == ScreenDrawTool.SHAPE) {
                        onToolClick(ScreenDrawTool.SHAPE)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_text), currentTool == ScreenDrawTool.TEXT) {
                        onToolClick(ScreenDrawTool.TEXT)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_mosaic), currentTool == ScreenDrawTool.MOSAIC) {
                        onToolClick(ScreenDrawTool.MOSAIC)
                    }
                    // 「背景」挨在马赛克右侧：整屏毛玻璃模糊 / 纯色填充，参数在浮窗里调。
                    ToolButton(painterResource(R.drawable.ic_screen_draw_background), currentTool == ScreenDrawTool.BACKGROUND) {
                        onToolClick(ScreenDrawTool.BACKGROUND)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_number), currentTool == ScreenDrawTool.NUMBER) {
                        onToolClick(ScreenDrawTool.NUMBER)
                    }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_frame), currentTool == ScreenDrawTool.BOX_SELECT) {
                        onToolClick(ScreenDrawTool.BOX_SELECT)
                    }
                }

                // 第二行：8 个操作与控制按钮（高 34dp）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolButton(painterResource(R.drawable.ic_iconoir_trash), false) { onClear() }
                    ToolButton(painterResource(R.drawable.ic_iconoir_undo), false, enabled = canUndo) { onUndo() }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_redo), false, enabled = canRedo) { onRedo() }
                    ToolButton(painterResource(R.drawable.ic_screen_draw_rotate_vertical), false) {
                        onToggleOrientation()
                    }
                    ToolButton(
                        icon = painterResource(R.drawable.ic_iconoir_reduce),
                        selected = false,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleOrientation()
                        },
                        onClick = { onMinimize() },
                    )
                    ToolButton(painterResource(R.drawable.ic_iconoir_one_finger_gesture), passthrough) {
                        onTogglePassthrough()
                    }
                    ToolButton(painterResource(R.drawable.ic_iconoir_check), isFinishActionsShowing) { onFinish() }
                    ToolButton(painterResource(R.drawable.ic_iconoir_xmark), false) { onExit() }
                }
            }
        }
    }
}

/**
 * 屏幕绘制完成导出操作栏（毛玻璃单行操作行）：
 * 包含 6 个动作按钮：
 * 1. 进入内置图片编辑器编辑
 * 2. 当前屏幕绘制进入取词面板
 * 3. 复制到剪贴板
 * 4. 保存（点击保存，长按临时保存）
 * 5. 分享
 * 6. 钉住
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScreenDrawFinishActionsCard(
    orientation: ScreenDrawOrientation,
    onAction: (ScreenDrawFinishAction) -> Unit,
) {
    val blurEnabled = rememberOverlayBlurEnabled()
    val scheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    // 关闭「面板毛玻璃」时，这一层是面板唯一的背景来源：不透明纯色（日间 / 深色两套）。
    // 毛玻璃开启时它不参与绘制（底色交给 backdrop 的 tint），否则两层叠加会明显发闷。
    val containerColor = if (isDark) Color(0xFF22242A) else Color(0xFFF7F8FA)
    val borderColor = scheme.outline.copy(alpha = 0.18f)
    val capsuleShadow = if (blurEnabled) 16.dp else 10.dp
    val isVertical = orientation == ScreenDrawOrientation.VERTICAL

    val panelWidth = if (isVertical) 52.dp else 264.dp
    val panelHeight = if (isVertical) 264.dp else 52.dp

    val haptic = LocalHapticFeedback.current

    val imageEditorIcon = rememberVectorPainter(ImageEditorActionIcon)
    val ocrScanIcon = rememberVectorPainter(OcrScanActionIcon)
    val copyIcon = painterResource(R.drawable.ic_baseline_content_copy_24)
    val saveIcon = rememberVectorPainter(SaveActionIcon)
    val shareIcon = rememberVectorPainter(Icons.Outlined.Share)
    val pinIcon = rememberVectorPainter(Icons.Outlined.PushPin)
    val imageEditLabel = stringResource(R.string.screen_draw_toolbar_action_image_edit)
    val ocrLabel = stringResource(R.string.screen_draw_toolbar_action_ocr)
    val copyLabel = stringResource(R.string.screen_draw_toolbar_action_copy)
    val saveLabel = stringResource(R.string.screen_draw_toolbar_action_save)
    val shareLabel = stringResource(R.string.screen_draw_toolbar_action_share)
    val pinLabel = stringResource(R.string.screen_draw_toolbar_action_pin)

    GlassCapsule(containerColor, borderColor, blurEnabled, capsuleShadow) {
        if (isVertical) {
            Column(
                modifier = Modifier
                    .width(panelWidth)
                    .height(panelHeight)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ActionIconButton(imageEditorIcon, imageEditLabel) { onAction(ScreenDrawFinishAction.EDIT) }
                ActionIconButton(ocrScanIcon, ocrLabel) { onAction(ScreenDrawFinishAction.OCR) }
                ActionIconButton(copyIcon, copyLabel) { onAction(ScreenDrawFinishAction.COPY) }
                ActionIconButton(
                    icon = saveIcon,
                    contentDescription = saveLabel,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAction(ScreenDrawFinishAction.SAVE_TEMP)
                    },
                    onClick = { onAction(ScreenDrawFinishAction.SAVE) },
                )
                ActionIconButton(shareIcon, shareLabel) { onAction(ScreenDrawFinishAction.SHARE) }
                ActionIconButton(pinIcon, pinLabel) { onAction(ScreenDrawFinishAction.PIN) }
            }
        } else {
            Row(
                modifier = Modifier
                    .width(panelWidth)
                    .height(panelHeight)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionIconButton(imageEditorIcon, imageEditLabel) { onAction(ScreenDrawFinishAction.EDIT) }
                ActionIconButton(ocrScanIcon, ocrLabel) { onAction(ScreenDrawFinishAction.OCR) }
                ActionIconButton(copyIcon, copyLabel) { onAction(ScreenDrawFinishAction.COPY) }
                ActionIconButton(
                    icon = saveIcon,
                    contentDescription = saveLabel,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAction(ScreenDrawFinishAction.SAVE_TEMP)
                    },
                    onClick = { onAction(ScreenDrawFinishAction.SAVE) },
                )
                ActionIconButton(shareIcon, shareLabel) { onAction(ScreenDrawFinishAction.SHARE) }
                ActionIconButton(pinIcon, pinLabel) { onAction(ScreenDrawFinishAction.PIN) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionIconButton(
    icon: Painter,
    contentDescription: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = scheme.onSurface.copy(alpha = 0.88f),
        )
    }
}

private val OcrScanActionIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OcrScanAction",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 左上扫描角
            moveTo(4f, 8f); lineTo(4f, 5f); curveTo(4f, 4.45f, 4.45f, 4f, 5f, 4f); lineTo(8f, 4f)
            // 右上扫描角
            moveTo(16f, 4f); lineTo(19f, 4f); curveTo(19.55f, 4f, 20f, 4.45f, 20f, 5f); lineTo(20f, 8f)
            // 左下扫描角
            moveTo(4f, 16f); lineTo(4f, 19f); curveTo(4f, 19.55f, 4.45f, 20f, 5f, 20f); lineTo(8f, 20f)
            // 右下扫描角
            moveTo(16f, 20f); lineTo(19f, 20f); curveTo(19.55f, 20f, 20f, 19.55f, 20f, 19f); lineTo(20f, 16f)
            // 中心字母 T
            moveTo(7.5f, 8.5f); lineTo(16.5f, 8.5f)
            moveTo(12f, 8.5f); lineTo(12f, 16.5f)
        }
    }.build()
}

private val ImageEditorActionIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ImageEditorAction",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 1. 完整的外相框（闭合圆角矩形，绝不残缺）
            moveTo(5f, 4f)
            lineTo(19f, 4f)
            curveTo(19.8f, 4f, 20.5f, 4.7f, 20.5f, 5.5f)
            lineTo(20.5f, 18.5f)
            curveTo(20.5f, 19.3f, 19.8f, 20f, 19f, 20f)
            lineTo(5f, 20f)
            curveTo(4.2f, 20f, 3.5f, 19.3f, 3.5f, 18.5f)
            lineTo(3.5f, 5.5f)
            curveTo(3.5f, 4.7f, 4.2f, 4f, 5f, 4f)
            close()
            // 2. 内部山丘
            moveTo(3.5f, 15f)
            lineTo(8f, 10.5f)
            lineTo(12.5f, 15f)
            // 3. 完整的倾斜编辑画笔
            moveTo(12f, 17.5f)
            lineTo(17.5f, 12f)
            curveTo(18.2f, 11.3f, 19.3f, 11.3f, 20f, 12f)
            curveTo(20.7f, 12.7f, 20.7f, 13.8f, 20f, 14.5f)
            lineTo(14.5f, 20f)
            lineTo(11.5f, 20.5f)
            lineTo(12f, 17.5f)
        }
    }.build()
}

private val SaveActionIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SaveAction",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 下方空心托盘
            moveTo(4.5f, 14.5f)
            lineTo(4.5f, 19f)
            curveTo(4.5f, 19.55f, 4.95f, 20f, 5.5f, 20f)
            lineTo(18.5f, 20f)
            curveTo(19.05f, 20f, 19.5f, 19.55f, 19.5f, 19f)
            lineTo(19.5f, 14.5f)
            // 竖向向下箭头
            moveTo(12f, 4f)
            lineTo(12f, 14.5f)
            moveTo(8f, 10.5f)
            lineTo(12f, 14.5f)
            lineTo(16f, 10.5f)
        }
    }.build()
}

/**
 * 动态计算各工具配置面板的实际适配合适高度：
 * - 马赛克：单行滑杆，56dp
 * - 画笔/橡皮擦/激光笔：双行控件，96dp
 * - 背景：模糊强度滑杆 + 带标题的纯色填充色板，132dp
 * - 文字 / 选中文字（框选态）：三行控件（字体颜色 / 背景颜色 / 字号），142dp
 * - 序号/图形：三行控件，142dp
 * - 竖排模式：与工具栏齐高 316dp
 */
internal fun getOptionsPanelHeightDp(
    orientation: ScreenDrawOrientation,
    tool: ScreenDrawTool?,
    isFinishActions: Boolean = false,
    hasSelectedText: Boolean = false,
    /** 用户上滑拉出抽屉：给小窗多加高度（形状要能看全填充色板）。 */
    expanded: Boolean = false,
): Float {
    if (isFinishActions) {
        return if (orientation == ScreenDrawOrientation.VERTICAL) 264f else 52f
    }
    if (orientation == ScreenDrawOrientation.VERTICAL) {
        // 竖排同样允许"上滑拉出"：多给一截高度，内容本来就可滚动。
        return if (expanded) 420f else 316f
    }
    val base = when (tool) {
        ScreenDrawTool.MOSAIC -> 56f
        // 滑杆 + 「纯色填充」标题+色板（10 个圆点）。标签在小语种会折成两行，留足余量。
        ScreenDrawTool.BACKGROUND -> 132f
        ScreenDrawTool.PEN, ScreenDrawTool.ERASER, ScreenDrawTool.LASER -> 96f
        ScreenDrawTool.TEXT -> 142f
        ScreenDrawTool.NUMBER, ScreenDrawTool.SHAPE -> 142f
        // 框选态：选中了文字就把文字的三行控件摆出来，否则面板不出现（调用方已 return）。
        ScreenDrawTool.BOX_SELECT -> if (hasSelectedText) 142f else 96f
        else -> 96f
    }
    if (!expanded) return base
    // 拉出后多加的高度：形状要多看一行色板，其它工具也给一点余量。
    return base + if (tool == ScreenDrawTool.SHAPE) 108f else 72f
}

/**
 * 独立的配置面板卡片：
 * - 横排模式：尺寸根据实际工具内容高度自适应（56dp ~ 142dp）
 * - 竖排模式：尺寸为 148dp × 316dp（高度匹配竖排工具栏，内容垂直排布）
 * - 内部 Crossfade 淡入淡出切换选项
 */
@Composable
internal fun ScreenDrawOptionsPanelCompose(
    orientation: ScreenDrawOrientation,
    activeTool: ScreenDrawTool?,
    shape: ScreenDrawShape,
    color: Int,
    widthDp: Float,
    textFontSizeSp: Float,
    textBackgroundColor: Int,
    selectedText: SelectedTextStyle?,
    selectedShape: SelectedShapeStyle?,
    shapeFillColor: Int,
    onShapeFill: (Int) -> Unit,
    /** 面板是否被用户"上滑拉出"（小窗变高，填充色等更多内容可见）。 */
    panelExpanded: Boolean = false,
    onPanelExpandedChange: (Boolean) -> Unit = {},
    numberStyle: ScreenDrawNumberStyle,
    numberSizeDp: Float,
    mosaicRadiusDp: Float,
    backgroundBlurStrength: Float,
    backgroundColor: Int,
    eraserMode: ScreenDrawEraserMode,
    eraserRadiusDp: Float,
    onShape: (ScreenDrawShape) -> Unit,
    onColor: (Int) -> Unit,
    onWidth: (Float) -> Unit,
    onTextFontSize: (Float) -> Unit,
    onTextBackground: (Int) -> Unit,
    onNumberStyle: (ScreenDrawNumberStyle) -> Unit,
    onNumberSize: (Float) -> Unit,
    onMosaicRadius: (Float) -> Unit,
    onBackgroundBlur: (Float) -> Unit,
    onBackgroundColor: (Int) -> Unit,
    onEraserMode: (ScreenDrawEraserMode) -> Unit,
    onEraserRadius: (Float) -> Unit,
) {
    // 框选态平时没有可配的东西；但**选中了文字**时要把文字样式摆出来，否则用户没法改已有文字。
    if (activeTool == null) return
    if (activeTool == ScreenDrawTool.BOX_SELECT && selectedText == null) return

    val blurEnabled = rememberOverlayBlurEnabled()
    val scheme = MaterialTheme.colorScheme
    // 关闭「面板毛玻璃」时这一层是唯一底色：不透明纯色（跟随主题日间 / 深色）。
    val containerColor = scheme.surface
    val borderColor = scheme.outline.copy(alpha = 0.18f)
    val capsuleShadow = if (blurEnabled) 16.dp else 10.dp
    val isVertical = orientation == ScreenDrawOrientation.VERTICAL
    // 选中某个形状时，颜色/粗细两行显示的是**那个形状**的当前值。
    val density = LocalDensity.current.density
    val effectiveColor = selectedShape?.color ?: color
    val effectiveWidthDp = selectedShape?.let { it.widthPx / density } ?: widthDp
    // 形状选择高亮的是"选中形状的类型"；没选中才是"下一笔的类型"。
    val effectiveShape = selectedShape?.shape ?: shape
    val shapeFillLabel = stringResource(R.string.screen_draw_shape_fill)
    // 填充色默认收起（色板太高，小窗里会露到可见范围外）；点标题展开。
    var shapeFillExpanded by remember { mutableStateOf(false) }
    val widthLabel = stringResource(R.string.screen_draw_toolbar_option_width)
    val radiusLabel = stringResource(R.string.screen_draw_toolbar_option_radius)
    val fontSizeLabel = stringResource(R.string.screen_draw_toolbar_option_font_size)
    val textColorLabel = stringResource(R.string.screen_draw_toolbar_option_text_color)
    val textBackgroundLabel = stringResource(R.string.screen_draw_text_background_title)
    val sizeLabel = stringResource(R.string.screen_draw_toolbar_option_size)
    val backgroundBlurLabel = stringResource(R.string.screen_draw_background_blur)
    val backgroundFillLabel = stringResource(R.string.screen_draw_background_fill)
    val eraserStrokeLabel = stringResource(R.string.screen_draw_toolbar_eraser_stroke)
    val eraserPixelLabel = stringResource(R.string.screen_draw_toolbar_eraser_pixel)

    val panelWidth = if (isVertical) 148.dp else 316.dp
    // 上滑拉出后 Compose 卡片本身也要变高（只改外层 View 高度会多出空白、且竖排完全无效）。
    val panelHeight = getOptionsPanelHeightDp(
        orientation = orientation,
        tool = activeTool,
        isFinishActions = false,
        hasSelectedText = selectedText != null,
        expanded = panelExpanded,
    ).dp

    GlassCapsule(containerColor, borderColor, blurEnabled, capsuleShadow) {
        // 上滑拉出抽屉（小窗变高）／下滑收起：这样矮面板里够不着的控件（比如填充色）能拉出来看。
        var dragAccum by remember { mutableStateOf(0f) }
        Box(
            modifier = Modifier
                .width(panelWidth)
                .height(panelHeight)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onVerticalDrag = { _, delta -> dragAccum += delta },
                        onDragEnd = {
                            when {
                                dragAccum < -24f -> onPanelExpandedChange(true)
                                dragAccum > 24f -> onPanelExpandedChange(false)
                            }
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f },
                    )
                }
                .animateContentSize(animationSpec = tween(140))
                .padding(
                    horizontal = if (isVertical) 12.dp else 14.dp,
                    vertical = if (isVertical) 14.dp else 10.dp,
                ),
            contentAlignment = if (isVertical) Alignment.TopCenter else Alignment.Center,
        ) {
            Crossfade(targetState = activeTool, animationSpec = tween(140)) { target ->
                Column(
                    // 两种方向都可滚动：拉出面板后内容超高时能滑到下面的控件。
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (isVertical) 12.dp else 8.dp),
                ) {
                    when (target) {
                        ScreenDrawTool.PEN -> {
                            ColorPickerGroup(color, isVertical, onColor)
                            OptionSliderRow(widthLabel, widthDp, 1f..24f, isVertical, onWidth)
                        }
                        ScreenDrawTool.ERASER -> {
                            SegmentedButtonsGroup(
                                items = listOf(
                                    eraserStrokeLabel to ScreenDrawEraserMode.STROKE,
                                    eraserPixelLabel to ScreenDrawEraserMode.PIXEL,
                                ),
                                selected = eraserMode,
                                isVertical = isVertical,
                                onSelect = onEraserMode,
                            )
                            OptionSliderRow(radiusLabel, eraserRadiusDp, 6f..50f, isVertical, onEraserRadius)
                        }
                        ScreenDrawTool.SHAPE -> {
                            ShapeSelectorGroup(effectiveShape, isVertical, onShape)
                            // 选中某个形状时，这两行改的是那一个形状（overlay 侧会分派）。
                            ColorPickerGroup(effectiveColor, isVertical, onColor)
                            OptionSliderRow(
                                widthLabel,
                                effectiveWidthDp,
                                1f..20f,
                                isVertical,
                                onWidth,
                            )
                            // 填充色抽屉：收起时只占一行（带当前色预览），要用再展开。
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { shapeFillExpanded = !shapeFillExpanded },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = shapeFillLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if ((shapeFillColor ushr 24) == 0) {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            } else {
                                                Color(shapeFillColor)
                                            },
                                        )
                                        .border(
                                            0.8.dp,
                                            MaterialTheme.colorScheme.outline,
                                            CircleShape,
                                        ),
                                )
                                Icon(
                                    imageVector = if (shapeFillExpanded) {
                                        Icons.Default.KeyboardArrowUp
                                    } else {
                                        Icons.Default.KeyboardArrowDown
                                    },
                                    contentDescription = shapeFillLabel,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (shapeFillExpanded) {
                                ShapeFillGroup(
                                    label = shapeFillLabel,
                                    selectedColor = shapeFillColor,
                                    isVertical = isVertical,
                                    onSelect = onShapeFill,
                                    showLabel = false,
                                )
                            }
                        }
                        ScreenDrawTool.TEXT -> {
                            TextStyleGroup(
                                colorLabel = textColorLabel,
                                backgroundLabel = textBackgroundLabel,
                                fontSizeLabel = fontSizeLabel,
                                // 选中了已有文字就显示那一条的样式；没选中就是"下一段文字"的默认值。
                                color = selectedText?.color ?: color,
                                backgroundColor = selectedText?.backgroundColor ?: textBackgroundColor,
                                fontSizeSp = selectedText?.fontSizeSp ?: textFontSizeSp,
                                isVertical = isVertical,
                                onColor = onColor,
                                onBackground = onTextBackground,
                                onFontSize = onTextFontSize,
                            )
                        }
                        ScreenDrawTool.MOSAIC -> {
                            OptionSliderRow(radiusLabel, mosaicRadiusDp, 10f..50f, isVertical, onMosaicRadius)
                        }
                        ScreenDrawTool.BACKGROUND -> {
                            // ① 毛玻璃样模糊强度 ② 纯色填充（色板与「文字」同一套，首位是"透明"= 不填充）
                            OptionSliderRow(backgroundBlurLabel, backgroundBlurStrength, 0f..100f, isVertical, onBackgroundBlur)
                            LabeledColorRow(
                                label = backgroundFillLabel,
                                selectedColor = backgroundColor,
                                isVertical = isVertical,
                                allowTransparent = true,
                                onSelect = onBackgroundColor,
                            )
                        }
                        ScreenDrawTool.NUMBER -> {
                            NumberStyleSelectorGroup(numberStyle, isVertical, onNumberStyle)
                            ColorPickerGroup(color, isVertical, onColor)
                            OptionSliderRow(sizeLabel, numberSizeDp, 24f..72f, isVertical, onNumberSize)
                        }
                        ScreenDrawTool.LASER -> {
                            ColorPickerGroup(color, isVertical, onColor)
                            OptionSliderRow(widthLabel, widthDp, 2f..20f, isVertical, onWidth)
                        }
                        ScreenDrawTool.BOX_SELECT -> {
                            if (selectedText != null) {
                                TextStyleGroup(
                                    colorLabel = textColorLabel,
                                    backgroundLabel = textBackgroundLabel,
                                    fontSizeLabel = fontSizeLabel,
                                    color = selectedText.color,
                                    backgroundColor = selectedText.backgroundColor,
                                    fontSizeSp = selectedText.fontSizeSp,
                                    isVertical = isVertical,
                                    onColor = onColor,
                                    onBackground = onTextBackground,
                                    onFontSize = onTextFontSize,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ================= 组件子项 =================

internal val LocalScreenDrawAllowNativeBlur = compositionLocalOf { true }

@Composable
private fun GlassCapsule(
    containerColor: Color,
    borderColor: Color,
    blurEnabled: Boolean,
    shadowElevation: Dp,
    content: @Composable () -> Unit,
) {
    val allowNativeBlur = LocalScreenDrawAllowNativeBlur.current
    val useNativeBlur = blurEnabled && allowNativeBlur
    val shape = RoundedCornerShape(24.dp)
    val isDark = isSystemInDarkTheme()
    // 柔光微透双轨高光边框：暗色模式采用晶莹白光，亮色模式下沿引入深色环境折射，解决纯白背景下隐形无边框感的问题
    val softGlassBorder = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.40f),
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.90f),
                Color(0xFF8E8E93).copy(alpha = 0.22f),
                Color.Black.copy(alpha = 0.18f),
            )
        )
    }
    // 柔光表面微透反射渐变
    val softGlassSurface = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.15f),
                Color.White.copy(alpha = 0.03f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.04f),
            )
        )
    }

    Box(
        modifier = Modifier
            .then(
                if (allowNativeBlur) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.12f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.18f else 0.26f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .border(BorderStroke(1.dp, softGlassBorder), shape),
    ) {
        if (useNativeBlur) {
            // 能糊时底色由 backdrop 的 tint 负责；糊不了（系统不支持 / 软件渲染）时它自己降级成实色。
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = with(LocalDensity.current) { 24.dp.toPx() },
                solidFallbackColor = MaterialTheme.colorScheme.surface.toArgb(),
            )
        } else {
            // 退场时改铺与毛玻璃同色同透明度的半透明 tint 底色，避免从半透切到 100% 实色闪白；
            // 面板毛玻璃开关本身关闭时，才铺不透明 containerColor。
            val fallbackTint = if (blurEnabled) {
                Color(rememberOverlayMaterialSpec().tintColor(isDark))
            } else {
                containerColor
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(fallbackTint),
            )
        }
        // 柔光漫反射覆层
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(softGlassSurface)
        )
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolButton(
    icon: Painter,
    selected: Boolean,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = scheme.primary
    val contentColor = if (selected) Color.White else scheme.onSurface.copy(alpha = if (enabled) 0.88f else 0.35f)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (selected) activeColor.copy(alpha = 0.92f) else Color.Transparent)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = contentColor,
        )
    }
}

@Composable
private fun ColorCircleItem(
    color: Int,
    isSelected: Boolean,
    onSelect: (Int) -> Unit,
    diameter: Dp = 28.dp,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(diameter)
            .clip(CircleShape)
            .clickable { onSelect(color) },
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(diameter)
                    .border(2.dp, scheme.primary, CircleShape),
            )
        }
        val transparent = (color ushr 24) == 0
        Box(
            modifier = Modifier
                .size(if (isSelected) diameter * 0.72f else diameter * 0.86f)
                .clip(CircleShape)
                .background(if (transparent) scheme.surfaceVariant else Color(color))
                .border(
                    0.8.dp,
                    if (color == 0xFFFFFFFF.toInt()) scheme.onSurface.copy(alpha = 0.25f) else scheme.outline.copy(alpha = 0.15f),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // 「透明 / 无填充」画一条斜杠，避免和白色圆点混淆。
            if (transparent) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) diameter * 0.60f else diameter * 0.72f)
                        .rotate(45f)
                        .height(2.dp)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.6f)),
                )
            }
        }
    }
}

/** 形状填充色选择：最前面是"透明"（无填充），后面复用预设色板。 */
@Composable
private fun ShapeFillGroup(
    label: String,
    selectedColor: Int,
    isVertical: Boolean,
    onSelect: (Int) -> Unit,
    showLabel: Boolean = true,
) {
    val transparentSelected = (selectedColor ushr 24) == 0
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showLabel) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val render: @Composable (Int) -> Unit = { c ->
            ColorCircleItem(c, if (c == android.graphics.Color.TRANSPARENT) transparentSelected else selectedColor == c, onSelect)
        }
        val colors = listOf(android.graphics.Color.TRANSPARENT) + PRESET_COLORS.toList()
        if (isVertical) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                colors.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { render(it) }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                colors.forEach { render(it) }
            }
        }
    }
}

@Composable
private fun ColorPickerGroup(
    selectedColor: Int,
    isVertical: Boolean,
    onSelect: (Int) -> Unit,
) {
    if (!isVertical) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PRESET_COLORS.forEach { c ->
                ColorCircleItem(c, selectedColor == c, onSelect)
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PRESET_COLORS.toList().chunked(4).forEach { rowColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowColors.forEach { c ->
                        ColorCircleItem(c, selectedColor == c, onSelect)
                    }
                }
            }
        }
    }
}

/**
 * 文字样式组：**字体颜色 → 背景颜色 → 字号**（顺序即用户要求）。
 *
 * 有选中文字时显示的是那一条文字的值，改动直接落到它身上（见 ScreenDrawCanvasView 的同名 setter）；
 * 没选中时是"下一段文字"的默认值。
 */
@Composable
private fun TextStyleGroup(
    colorLabel: String,
    backgroundLabel: String,
    fontSizeLabel: String,
    color: Int,
    backgroundColor: Int,
    fontSizeSp: Float,
    isVertical: Boolean,
    onColor: (Int) -> Unit,
    onBackground: (Int) -> Unit,
    onFontSize: (Float) -> Unit,
) {
    LabeledColorRow(colorLabel, color, isVertical, allowTransparent = false, onSelect = onColor)
    LabeledColorRow(
        backgroundLabel,
        backgroundColor,
        isVertical,
        allowTransparent = true,
        onSelect = onBackground,
    )
    // 拖手柄放大没有上限，滑杆量程跟着当前字号走，否则一条 200sp 的文字在面板上只显示 72。
    OptionSliderRow(fontSizeLabel, fontSizeSp, 12f..maxOf(72f, fontSizeSp), isVertical, onFontSize)
}

/** 一行带标题的色板；[allowTransparent] 打开时首位多一个"透明"圆点（文字底色默认就是透明）。 */
@Composable
private fun LabeledColorRow(
    label: String,
    selectedColor: Int,
    isVertical: Boolean,
    allowTransparent: Boolean,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val diameter = if (isVertical) 26.dp else 24.dp
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = scheme.onSurface.copy(alpha = 0.7f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        if (isVertical) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val items = buildList {
                    if (allowTransparent) add(TRANSPARENT_SWATCH)
                    addAll(PRESET_COLORS.toList())
                }
                items.chunked(4).forEach { rowColors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rowColors.forEach { c ->
                            if (c == TRANSPARENT_SWATCH) {
                                TransparentColorCircleItem(
                                    selected = selectedColor == android.graphics.Color.TRANSPARENT,
                                    diameter = diameter,
                                    onSelect = onSelect,
                                )
                            } else {
                                ColorCircleItem(c, selectedColor == c, onSelect, diameter)
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (allowTransparent) {
                    TransparentColorCircleItem(
                        selected = selectedColor == android.graphics.Color.TRANSPARENT,
                        diameter = diameter,
                        onSelect = onSelect,
                    )
                }
                PRESET_COLORS.forEach { c ->
                    ColorCircleItem(c, selectedColor == c, onSelect, diameter)
                }
            }
        }
    }
}

/** 透明色在色板里的占位值（不是真实颜色，只在界面上代表「无底色」）。 */
private const val TRANSPARENT_SWATCH = Int.MIN_VALUE

@Composable
private fun TransparentColorCircleItem(
    selected: Boolean,
    diameter: Dp,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(diameter)
            .clip(CircleShape)
            .clickable { onSelect(android.graphics.Color.TRANSPARENT) },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(diameter)
                    .border(2.dp, scheme.primary, CircleShape),
            )
        }
        // 透明用「空心圆 + 斜杠」表示：和实色圆点一眼能分开，也不必画棋盘格。
        Box(
            modifier = Modifier
                .size(if (selected) diameter * 0.72f else diameter * 0.86f)
                .clip(CircleShape)
                .background(scheme.surface)
                .border(1.dp, scheme.outline.copy(alpha = 0.55f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(width = diameter * 0.6f, height = 1.6.dp)
                .rotate(-45f)
                .background(scheme.onSurface.copy(alpha = 0.7f)),
        )
    }
}

@Composable
private fun OptionSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isVertical: Boolean,
    onValueChange: (Float) -> Unit,
) {
    var sliderPos by remember(value) { mutableFloatStateOf(value) }
    val scheme = MaterialTheme.colorScheme

    if (isVertical) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = scheme.onSurface.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${sliderPos.roundToInt()}",
                    color = scheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Slider(
                value = sliderPos.coerceIn(range.start, range.endInclusive),
                onValueChange = {
                    sliderPos = it
                    onValueChange(it)
                },
                valueRange = range,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.sliderColors(
                    foregroundColor = scheme.primary,
                    backgroundColor = scheme.onSurface.copy(alpha = 0.14f),
                ),
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = label,
                color = scheme.onSurface.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                // 32dp 装不下「模糊强度 / Blur strength」这类标签，会把滑杆挤成两行；
                // 56dp 后其余标签（Width / Radius / Size）也不会被拉得太宽。
                modifier = Modifier.width(56.dp),
            )
            Slider(
                value = sliderPos.coerceIn(range.start, range.endInclusive),
                onValueChange = {
                    sliderPos = it
                    onValueChange(it)
                },
                valueRange = range,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.sliderColors(
                    foregroundColor = scheme.primary,
                    backgroundColor = scheme.onSurface.copy(alpha = 0.14f),
                ),
            )
            Text(
                text = sliderPos.roundToInt().toString(),
                color = scheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(28.dp),
            )
        }
    }
}

@Composable
private fun <T> SegmentedButtonsGroup(
    items: List<Pair<String, T>>,
    selected: T,
    isVertical: Boolean,
    onSelect: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    if (!isVertical) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(scheme.onSurface.copy(alpha = 0.08f))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { (title, value) ->
                val isSelected = selected == value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(shape)
                        .background(if (isSelected) scheme.primary else Color.Transparent)
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        color = if (isSelected) Color.White else scheme.onSurface.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(scheme.onSurface.copy(alpha = 0.08f))
                .padding(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { (title, value) ->
                val isSelected = selected == value
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(shape)
                        .background(if (isSelected) scheme.primary else Color.Transparent)
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        color = if (isSelected) Color.White else scheme.onSurface.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShapeItem(
    shape: ScreenDrawShape,
    icon: Painter,
    isSelected: Boolean,
    onSelect: (ScreenDrawShape) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) scheme.primary.copy(alpha = 0.85f) else scheme.onSurface.copy(alpha = 0.08f))
            .clickable { onSelect(shape) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (isSelected) Color.White else scheme.onSurface.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun ShapeSelectorGroup(
    current: ScreenDrawShape,
    isVertical: Boolean,
    onSelect: (ScreenDrawShape) -> Unit,
) {
    val list = listOf(
        ScreenDrawShape.RECTANGLE to painterResource(R.drawable.ic_iconoir_square),
        ScreenDrawShape.OVAL to rememberVectorPainter(Icons.Outlined.Circle),
        ScreenDrawShape.TRIANGLE to painterResource(R.drawable.ic_screen_draw_triangle),
        ScreenDrawShape.LINE to rememberVectorPainter(Icons.Outlined.Remove),
        ScreenDrawShape.DASHED_LINE to painterResource(R.drawable.ic_screen_draw_dashed_line),
        ScreenDrawShape.ARROW to rememberVectorPainter(Icons.AutoMirrored.Outlined.ArrowForward),
    )
    if (!isVertical) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            list.forEach { (shape, icon) ->
                ShapeItem(shape, icon, current == shape, onSelect)
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            list.chunked(3).forEach { rowShapes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowShapes.forEach { (shape, icon) ->
                        ShapeItem(shape, icon, current == shape, onSelect)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberStyleSelectorGroup(
    current: ScreenDrawNumberStyle,
    isVertical: Boolean,
    onSelect: (ScreenDrawNumberStyle) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val list = listOf(
        ScreenDrawNumberStyle.SOLID_CIRCLE to "❶",
        ScreenDrawNumberStyle.HOLLOW_CIRCLE to "①",
        ScreenDrawNumberStyle.PURE_NUMBER to "1",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isVertical) Arrangement.SpaceBetween else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        list.forEach { (style, label) ->
            val isSelected = current == style
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) scheme.primary.copy(alpha = 0.85f) else scheme.onSurface.copy(alpha = 0.08f))
                    .clickable { onSelect(style) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) Color.White else scheme.onSurface.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun shapePainter(shape: ScreenDrawShape): Painter = when (shape) {
    ScreenDrawShape.RECTANGLE -> painterResource(R.drawable.ic_iconoir_square)
    ScreenDrawShape.OVAL -> rememberVectorPainter(Icons.Outlined.Circle)
    ScreenDrawShape.TRIANGLE -> painterResource(R.drawable.ic_screen_draw_triangle)
    ScreenDrawShape.LINE -> rememberVectorPainter(Icons.Outlined.Remove)
    ScreenDrawShape.DASHED_LINE -> painterResource(R.drawable.ic_screen_draw_dashed_line)
    ScreenDrawShape.ARROW -> rememberVectorPainter(Icons.AutoMirrored.Outlined.ArrowForward)
}

/**
 * 屏幕绘制缩小后的精致小巧柔光玻璃悬浮球：
 * - 尺寸 48dp
 * - 背景柔光高斯毛玻璃，高透微光漫反射
 * - 中心根据当前工具展示对应图标
 * - 右下角带白色微描边的当前颜色指示圆点
 */
@Composable
internal fun ScreenDrawMinimizedBallCompose(
    currentTool: ScreenDrawTool,
    shape: ScreenDrawShape,
    color: Int,
    onClick: () -> Unit,
) {
    val blurEnabled = rememberOverlayBlurEnabled()
    val scheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    // 关闭「面板毛玻璃」时，这一层是面板唯一的背景来源：不透明纯色（日间 / 深色两套）。
    // 毛玻璃开启时它不参与绘制（底色交给 backdrop 的 tint），否则两层叠加会明显发闷。
    val containerColor = if (isDark) Color(0xFF22242A) else Color(0xFFF7F8FA)
    val iconPainter = when (currentTool) {
        ScreenDrawTool.PEN -> painterResource(R.drawable.ic_iconoir_edit_pencil)
        ScreenDrawTool.ERASER -> painterResource(R.drawable.ic_remix_eraser)
        ScreenDrawTool.LASER -> painterResource(R.drawable.ic_remix_magic_line)
        ScreenDrawTool.SHAPE -> shapePainter(shape)
        ScreenDrawTool.TEXT -> painterResource(R.drawable.ic_screen_draw_text)
        ScreenDrawTool.MOSAIC -> painterResource(R.drawable.ic_screen_draw_mosaic)
        ScreenDrawTool.BACKGROUND -> painterResource(R.drawable.ic_screen_draw_background)
        ScreenDrawTool.NUMBER -> painterResource(R.drawable.ic_screen_draw_number)
        ScreenDrawTool.BOX_SELECT -> painterResource(R.drawable.ic_screen_draw_frame)
    }

    val hasColorBadge = when (currentTool) {
        ScreenDrawTool.PEN, ScreenDrawTool.SHAPE, ScreenDrawTool.TEXT, ScreenDrawTool.NUMBER -> true
        else -> false
    }

    val softGlassBorder = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.45f),
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.10f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.92f),
                Color(0xFF8E8E93).copy(alpha = 0.25f),
                Color.Black.copy(alpha = 0.22f),
            )
        )
    }
    val softGlassSurface = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.04f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.06f),
            )
        )
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(
                elevation = if (blurEnabled) 16.dp else 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.12f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.20f else 0.28f),
            )
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .border(BorderStroke(1.2.dp, softGlassBorder), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (blurEnabled) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = with(LocalDensity.current) { 24.dp.toPx() },
                solidFallbackColor = MaterialTheme.colorScheme.surface.toArgb(),
            )
        } else {
            // 与 GlassCapsule 同因：毛玻璃关闭时 backdrop 不画，浮球必须自己铺不透明底色。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerColor),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(softGlassSurface)
        )

        Icon(
            painter = iconPainter,
            contentDescription = stringResource(R.string.screen_draw_toolbar_restore),
            modifier = Modifier.size(22.dp),
            tint = scheme.onSurface.copy(alpha = 0.88f),
        )

        if (hasColorBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 5.dp)
                    .size(11.dp)
                    .shadow(1.5.dp, CircleShape)
                    .background(Color.White, CircleShape)
                    .padding(1.2.dp)
                    .background(Color(color), CircleShape)
            )
        }
    }
}
