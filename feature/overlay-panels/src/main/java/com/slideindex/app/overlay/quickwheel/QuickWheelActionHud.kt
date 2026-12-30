package com.slideindex.app.overlay.quickwheel

import android.content.Context
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.HintRingRenderer
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.IconPlateMode
import com.slideindex.app.settings.QuickWheelIconSource
import com.slideindex.app.settings.QuickWheelSlot
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandLabelResolver

/**
 * 动作提示条（HUD）。
 *
 * 为什么需要它：操作容器时**手指会遮住容器自身**，用户看不到自己悬停/按到了什么。
 * 于是在屏幕边缘固定显示一条"此刻松手会发生什么"。
 *
 * 样式参考圆环启动器选中目标时的提示：屏幕上方一个放大的图标（带长按进度环）+
 * 名称 / 动作说明，文字用阴影保证可读，不再套深色胶囊。内容语义仍保持原方案：
 * - **未按满**：主行 = 容器外观（容器图标 + 容器名称；没名称时退化成单击动作名），
 *   副行预告长按（仅当长按动作与单击**实质不同**）；
 * - **按满后**：主行**换成长按动作**（长按动作图标 + "长按：…"），副行预告单击。
 *
 * 关键在于"长按动作的图标"这个冲突是**在时间维度上拆开的**：容器图标天生只反映单击动作
 * （见 `QuickWheelSlotIcon` 的注释），所以永远只有一个"当前动作"需要呈现，不需要在一个容器上
 * 同时表达两个图标。
 */
/** 图标中心距屏幕顶部的距离（与圆环启动器选中预览的 92dp 对齐）；外框 60dp 的一半是 30dp。 */
private const val HUD_TOP_PADDING_DP = 62

/** 提示里的大图标边长（与圆环启动器选中目标的预览图标同一档）。 */
private val HudIconSize = 54.dp

/** 图标外框（比图标大一圈，留给环形进度条）。 */
private val HudIconSlot = 60.dp

private val HudPrimaryText = Color.White
private val HudSecondaryText = Color(0xD9FFFFFF)
private const val HUD_TEXT_MAX_WIDTH_DP = 280

private val HudTextShadow = Shadow(
    color = Color(0x99000000),
    blurRadius = 8f,
    offset = Offset(0f, 2f),
)

/** 松手会执行哪一类动作（与 [QuickWheelOverlayContent] 的 `handleRelease` 判定保持一致）。 */
enum class QuickWheelHudMode {
    /** 松手执行该容器的**单击**动作。 */
    TAP,

    /** 松手执行该容器的**长按**动作（已按满；或二级展开时命中父容器）。 */
    LONG_PRESS,
}

/**
 * 决定 HUD 该呈现"单击"还是"长按"。
 *
 * 与 `handleRelease` 的语义逐条对齐：
 * - 二级展开时命中**父容器** → 松手执行的就是父容器的**长按动作**；
 * - 已按满（[armed]）→ 长按；
 * - 其余 → 单击。
 */
fun quickWheelHudModeFor(
    hitIsParentWhileExpanded: Boolean,
    armed: Boolean,
): QuickWheelHudMode =
    if (hitIsParentWhileExpanded || armed) QuickWheelHudMode.LONG_PRESS else QuickWheelHudMode.TAP

/** HUD 的纯内容描述（便于单测）。 */
data class QuickWheelHudContent(
    /** 主行是否代表长按动作（是 → 用长按动作图标 + "长按：…"）。 */
    val primaryIsLongPress: Boolean,
    val primaryText: String,
    /** 副行：另一个动作的预告；两者实质相同时为 null。 */
    val secondaryText: String?,
    /** 是否显示长按进度条（未按满、且"按满"确实有事发生：有长按动作或会展开二级）。 */
    val showProgress: Boolean,
)

/**
 * 方案 C 的内容推导（纯函数）。
 *
 * @param tapLine 已本地化的单击行文案（如 "单击：返回"；没配动作时传"未设置动作"）
 * @param longPressLine 已本地化的长按行文案（如 "长按：主屏幕"）
 */
fun quickWheelHudContent(
    slot: QuickWheelSlot,
    mode: QuickWheelHudMode,
    tapLine: String,
    longPressLine: String,
    hasSubSlots: Boolean,
): QuickWheelHudContent {
    val hasTap = slot.tapAction.type != GestureActionType.NONE
    val hasLongPress = slot.longPressAction.type != GestureActionType.NONE
    // 两个动作"实质不同"才值得预告：新建容器默认 tap == longPress，此时只显示一行。
    val distinct = hasLongPress && (!hasTap || slot.longPressAction != slot.tapAction)
    return when (mode) {
        QuickWheelHudMode.TAP -> QuickWheelHudContent(
            primaryIsLongPress = false,
            // 主行优先用容器名称（与屏幕上看到的一致），没名称才退化成动作名。
            primaryText = slot.name.ifBlank { tapLine },
            secondaryText = if (distinct) longPressLine else null,
            showProgress = hasLongPress || hasSubSlots,
        )

        QuickWheelHudMode.LONG_PRESS -> QuickWheelHudContent(
            primaryIsLongPress = true,
            primaryText = longPressLine,
            secondaryText = if (distinct && hasTap) tapLine else null,
            showProgress = false,
        )
    }
}

/**
 * HUD 专用动作文案：**打开应用 / 快捷方式只说名字**，不带"启动应用：/启动快捷方式："这种类型前缀
 * （HUD 空间小，且"松手会干嘛"由图标 + 上下文已经说清）。
 *
 * 其它动作沿用 [gestureActionLabelText]（它们本身就是裸名，如"返回 / 主屏幕 / 手电筒"）。
 */
private fun hudActionLabel(
    context: Context,
    action: GestureAction,
    shellCommands: List<ShellCommand>,
): String = when (action) {
    is GestureAction.LaunchApp -> {
        if (action.packageName.isBlank()) {
            context.getString(R.string.gesture_action_launch_app)
        } else {
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(action.packageName, 0)).toString()
            }.getOrElse { action.packageName }
        }
    }

    is GestureAction.LaunchShortcut ->
        (com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchShortcutLabel
            ?.invoke(action).orEmpty()).ifBlank {
            context.getString(R.string.gesture_action_launch_shortcut)
        }

    is GestureAction.ExecuteShellCommand ->
        ShellCommandLabelResolver.customLabelFor(action.command, shellCommands)
            ?: com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionLabel
                ?.invoke(context, action)
                .orEmpty()

    else -> com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionLabel
        ?.invoke(context, action).orEmpty()
}

/**
 * 动作提示本体：圆环启动器同款的大图标 + 文字，位置固定在屏幕上方。
 *
 * @param progressKey 变化即重启长按进度动画（传悬停 token，与长按计时同源）
 * @param iconShape 图标形状；进度环沿同一条轮廓走
 * @param iconPlateMode 当前「面板图标底板」模式；内置图标与槽位显示保持一致
 */
@Composable
fun QuickWheelActionHud(
    slot: QuickWheelSlot,
    mode: QuickWheelHudMode,
    longPressMs: Int,
    hasSubSlots: Boolean,
    progressKey: Any?,
    iconShape: FvIconShape,
    iconPlateMode: IconPlateMode,
    modifier: Modifier = Modifier,
    /** Shell 命令表：HUD 要按命令文本回查自定义名称。 */
    shellCommands: List<ShellCommand> = emptyList(),
) {
    val hasTapAction = slot.tapAction.type != GestureActionType.NONE
    val hasLongPressAction = slot.longPressAction.type != GestureActionType.NONE
    val noAction = stringResource(R.string.quick_wheel_hud_no_action)
    // ⚠️ 这里**必须**用无依赖注入的 com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionLabel?.invoke(context, …)：
    // 可组合版 gestureActionLabel(…) 会读 `LocalAppDependencies`，而浮层合成里**没有**提供它
    // （该 CompositionLocal 的默认实现直接 error(...) 抛异常）→ 手指一碰到容器、
    // HUD 首次合成就会闪退（"一点击容器就闪退"）。
    val context = LocalContext.current
    val tapLine = if (hasTapAction) {
        stringResource(
            R.string.quick_wheel_hud_tap,
            hudActionLabel(context, slot.tapAction, shellCommands),
        )
    } else {
        noAction
    }
    val longPressLine = if (hasLongPressAction) {
        stringResource(
            R.string.quick_wheel_hud_long_press,
            hudActionLabel(context, slot.longPressAction, shellCommands),
        )
    } else {
        noAction
    }
    val content = quickWheelHudContent(
        slot = slot,
        mode = mode,
        tapLine = tapLine,
        longPressLine = longPressLine,
        hasSubSlots = hasSubSlots,
    )

    // 长按进度：与内容层的 `delay(longPressMs)` 同源（key 用悬停 token，目标一变就重来）。
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progressKey, content.showProgress) {
        if (!content.showProgress) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = longPressMs.coerceAtLeast(1),
                easing = LinearEasing,
            ),
        )
    }

    // 主行图标：「按满」时换成当前（长按）动作；未按满用槽位自己的图标。
    val contentSlot = if (content.primaryIsLongPress) {
        slot.copy(
            iconSource = QuickWheelIconSource.NONE,
            iconValue = "",
            tapAction = slot.longPressAction,
        )
    } else {
        slot
    }
    // 「原始自适应」的进度环要沿图标自带轮廓走：这里取真实位图交给 HintRingRenderer 探测；
    // 其它形状直接按 mask 走，不需要位图。
    val localDensity = LocalDensity.current
    val outlinePx = with(localDensity) { HudIconSize.roundToPx() }
    val iconRevision = com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconCacheRevision?.invoke().orEmpty()
    val outlineBitmap = if (iconShape == FvIconShape.ORIGINAL) {
        remember(contentSlot, outlinePx, iconRevision) {
            when (contentSlot.iconSource) {
                QuickWheelIconSource.APP_ICON, QuickWheelIconSource.GALLERY ->
                    QuickWheelIconResolver.bitmapFor(context, contentSlot, outlinePx)?.asAndroidBitmap()

                QuickWheelIconSource.NONE -> contentSlot.tapAction
                    .takeIf { it.type != GestureActionType.NONE }
                    ?.let { QuickWheelIconResolver.actionBitmapFor(context, it, outlinePx)?.asAndroidBitmap() }

                else -> null
            }
        }
    } else {
        null
    }
    Column(
        modifier = modifier.padding(top = HUD_TOP_PADDING_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(HudIconSlot)
                .drawBehind {
                    if (!content.showProgress) return@drawBehind
                    // ⚠️ 进度在**绘制阶段**读取：动画期间只触发重绘，不重组。
                    val value = progress.value
                    val stroke = HintRingRenderer.STROKE_DP * density
                    val iconPx = HudIconSize.toPx()
                    val center = size.width / 2f
                    val half = iconPx / 2f + stroke * 0.5f + 1f * density
                    val bounds = RectF(
                        center - half,
                        center - half,
                        center + half,
                        center + half,
                    )
                    drawIntoCanvas { canvas ->
                        HintRingRenderer.draw(
                            canvas = canvas.nativeCanvas,
                            icon = outlineBitmap,
                            bounds = bounds,
                            progress = value,
                            density = density,
                            shape = iconShape,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            QuickWheelSlotIcon(
                slot = contentSlot,
                size = HudIconSize,
                iconShape = iconShape,
                iconPlateMode = iconPlateMode,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = content.primaryText,
            color = HudPrimaryText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = TextStyle(shadow = HudTextShadow),
            modifier = Modifier.widthIn(max = HUD_TEXT_MAX_WIDTH_DP.dp),
        )
        content.secondaryText?.let { secondary ->
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = secondary,
                color = HudSecondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = TextStyle(shadow = HudTextShadow),
                modifier = Modifier.widthIn(max = HUD_TEXT_MAX_WIDTH_DP.dp),
            )
        }
    }
}
