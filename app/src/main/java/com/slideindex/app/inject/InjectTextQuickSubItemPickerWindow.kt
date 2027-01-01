package com.slideindex.app.inject

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment

/** 纯文本 / Shell / AI 条目右滑后出现的单选悬浮窗：只列出子项名称，点击即注入子项内容。 */
object InjectTextQuickSubItemPickerWindow {
    private var composeView: androidx.compose.ui.platform.ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private val attachment = WindowAttachment("inject-quick-subitem-picker")

    fun dismiss() {
        val view = composeView
        composeView = null
        runCatching { attachment.detach() }
        runCatching { if (view != null) OverlayCompose.disposeComposeView(view) }
        runCatching { composeOwner?.destroy() }
        composeOwner = null
    }

    fun show(
        context: Context,
        entry: InjectTextEntry,
        anchorX: Int,
        anchorY: Int,
        anchorCenterY: Float?,
        maxWidthPx: Int,
        maxHeightPx: Int,
        settings: InjectTextPanelSettings,
        panelStyle: Boolean = false,
        onPick: (InjectTextSubItem) -> Unit,
        onLongPick: ((InjectTextSubItem) -> Unit)? = null,
    ) {
        dismiss()
        if (entry.type.isAttachment || entry.subItems.isEmpty()) return
        val app = context.applicationContext
        val host = MessageOverlayHost.resolveHostContext(app) ?: return
        val wm = host.getSystemService(WindowManager::class.java) ?: return
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner)
        view.isClickable = true
        view.isFocusable = false
        view.setContent {
            val tint = Color(settings.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
            MaterialTheme(
                colorScheme = if (tint.luminance() > 0.55f) lightColorScheme() else darkColorScheme(),
            ) {
                SubItemPickerContent(
                    subItems = entry.subItems,
                    settings = settings,
                    maxWidthPx = maxWidthPx,
                    maxHeightPx = maxHeightPx,
                    panelStyle = panelStyle,
                    onPick = { item ->
                        dismiss()
                        onPick(item)
                    },
                    onLongPick = { item ->
                        dismiss()
                        (onLongPick ?: onPick)(item)
                    },
                )
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            OverlayWindowTypes.contentPanelWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchorX
            y = anchorY
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        if (!attachment.attach(WindowAttachment.fromWindowManager(wm), view, params)) {
            OverlayCompose.disposeComposeView(view)
            owner.destroy()
            return
        }
        composeView = view
        composeOwner = owner
        var lastPositionedHeight = -1
        fun positionPopup() {
            val width = view.width
            val height = view.height
            if (width <= 0 || height <= 0 || height == lastPositionedHeight) return
            lastPositionedHeight = height
            val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
            params.x = params.x.coerceIn(0, (screenW - width).coerceAtLeast(0))
            val desiredTop = anchorCenterY?.let { it - height / 2f } ?: params.y.toFloat()
            params.y = desiredTop.toInt().coerceIn(0, (screenH - height).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(view, params) }
        }
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionPopup() }
        view.post { positionPopup() }
    }
}

@Composable
private fun SubItemPickerContent(
    subItems: List<InjectTextSubItem>,
    settings: InjectTextPanelSettings,
    maxWidthPx: Int,
    maxHeightPx: Int,
    panelStyle: Boolean,
    onPick: (InjectTextSubItem) -> Unit,
    onLongPick: (InjectTextSubItem) -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val maxWidthDp = with(density) { maxWidthPx.coerceAtLeast(1).toDp() }
    val maxHeightDp = with(density) { maxHeightPx.coerceAtLeast(1).toDp() }
    val insetDp = 6.dp
    val contentMaxHeight = (maxHeightDp - insetDp * 2).coerceAtLeast(1.dp)
    val tint = Color(settings.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    val contentColor = if (tint.luminance() > 0.55f) Color(0xFF141414) else Color.White
    // 面板内启动时与多选窗一致：背景不透明；快速输入启动时沿用快速输入窗透明度。
    val effectiveAlpha = if (panelStyle) 1f else settings.opacity
    val cornerRadius = if (panelStyle) 22.dp else 16.dp
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.58f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val slidePx = with(density) { 14.dp.toPx() }
    Box(
        modifier = Modifier
            .graphicsLayer {
                val progress = appear.value
                alpha = progress.coerceIn(0f, 1f)
                scaleX = 0.72f + 0.28f * progress
                scaleY = 0.50f + 0.50f * progress
                translationX = (1f - progress.coerceIn(0f, 1.08f)) * slidePx
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .width(maxWidthDp)
            .heightIn(max = maxHeightDp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawPickerShadow(insetDp.toPx(), cornerRadius.toPx())
                }
                .padding(insetDp)
                .heightIn(max = contentMaxHeight)
                .clip(RoundedCornerShape(cornerRadius))
                .background(tint.copy(alpha = effectiveAlpha))
                .padding(if (panelStyle) 10.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (panelStyle) 6.dp else 4.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = (contentMaxHeight - insetDp * 2 - 16.dp).coerceAtLeast(18.dp))
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (panelStyle) 6.dp else 4.dp),
            ) {
                subItems.forEach { item ->
                    val label = item.name.ifBlank { item.content.take(24) }
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    Text(
                        text = label,
                        color = contentColor,
                        fontSize = settings.quickNameSizeSp.sp,
                        lineHeight = (settings.quickNameSizeSp * 1.2f).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(if (panelStyle) 12.dp else 8.dp))
                            .combinedClickable(
                                onClick = { onPick(item) },
                                onLongClick = {
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                                    )
                                    onLongPick(item)
                                },
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
