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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment

/** 快速输入附件条目右滑后出现的多选悬浮窗。 */
object InjectTextQuickAttachmentPickerWindow {
    private val attachment = WindowAttachment("inject-quick-attachment-picker")
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var hiddenView: View? = null
    private var savedVisibility = View.VISIBLE
    private var savedFlags = 0
    private var onHideQuickWindow: (() -> Unit)? = null
    private var onRestoreQuickWindow: (() -> Unit)? = null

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
        onHideQuickWindow: () -> Unit,
        onRestoreQuickWindow: () -> Unit,
    ) {
        dismiss()
        if (!entry.type.isAttachment) return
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
                AttachmentPickerContent(
                    entry = entry,
                    settings = settings,
                    maxWidthPx = maxWidthPx,
                    maxHeightPx = maxHeightPx,
                    panelStyle = panelStyle,
                    onSend = { paths -> send(view, entry, paths) },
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
        windowManager = wm
        layoutParams = params
        this.onHideQuickWindow = onHideQuickWindow
        this.onRestoreQuickWindow = onRestoreQuickWindow
        var lastPositionedHeight = -1
        fun positionPopup() {
            val width = view.width
            val height = view.height
            if (width <= 0 || height <= 0 || height == lastPositionedHeight) return
            lastPositionedHeight = height
            val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
            // 左边缘贴住触发它的窗口/条目；纵向中心线与触发的匹配项中心对齐，
            // 内容高度变化后重新居中，保证整组文件完整显示时仍然居中。
            params.x = params.x.coerceIn(0, (screenW - width).coerceAtLeast(0))
            val centeredTop = anchorCenterY?.let { it - height / 2f }
            val desiredTop = centeredTop ?: params.y.toFloat()
            params.y = desiredTop.toInt().coerceIn(0, (screenH - height).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(view, params) }
        }
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            positionPopup()
        }
        view.post { positionPopup() }
    }

    private fun send(view: View, entry: InjectTextEntry, paths: List<String>) {
        if (paths.isEmpty()) return
        val hideQuick = onHideQuickWindow
        val restoreQuick = onRestoreQuickWindow
        hideQuick?.invoke()
        val started = InjectTextAttachments.startDragPaths(
            view = view,
            type = entry.type,
            paths = paths,
            label = paths.firstOrNull()?.let { InjectTextAttachments.fileNameFromPath(it) }
                ?: InjectTextAttachments.displayName(entry),
            onDragStart = { setHidden(true) },
            onDragEnd = {
                post { dismiss(); restoreQuick?.invoke() }
            },
            onDropRejected = {
                post { dismiss(); restoreQuick?.invoke() }
            },
        )
        if (!started) {
            restoreQuick?.invoke()
        }
    }

    private fun setHidden(hidden: Boolean) {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        if (hidden) {
            if (hiddenView != null) return
            hiddenView = view
            savedVisibility = view.visibility
            savedFlags = params.flags
            view.visibility = View.INVISIBLE
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            val current = hiddenView ?: return
            hiddenView = null
            if (composeView !== current) return
            view.visibility = savedVisibility
            params.flags = savedFlags
        }
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun post(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }

    fun dismiss() {
        val view = composeView ?: return
        val owner = composeOwner
        composeView = null
        composeOwner = null
        hiddenView = null
        layoutParams = null
        windowManager = null
        onHideQuickWindow = null
        onRestoreQuickWindow = null
        runCatching { attachment.detach() }
        runCatching { OverlayCompose.disposeComposeView(view) }
        runCatching { owner?.destroy() }
    }
}

private const val ATTACHMENT_ROW_BOUNDS_KEY = "bounds"

@Composable
private fun AttachmentPickerContent(
    entry: InjectTextEntry,
    settings: InjectTextPanelSettings,
    maxWidthPx: Int,
    maxHeightPx: Int,
    panelStyle: Boolean,
    onSend: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val maxWidthDp = with(density) { maxWidthPx.coerceAtLeast(1).toDp() }
    val maxHeightDp = with(density) { maxHeightPx.coerceAtLeast(1).toDp() }
    val insetDp = 6.dp
    val contentMaxHeight = (maxHeightDp - insetDp * 2).coerceAtLeast(1.dp)
    val tint = Color(settings.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    val contentColor = if (tint.luminance() > 0.55f) Color(0xFF141414) else Color.White
    val mutedColor = contentColor.copy(alpha = 0.78f)
    // 多选窗背景不透明：不再绘制模糊截图，避免模糊区域与窗口错位。
    val effectiveAlpha = if (panelStyle) 1f else settings.opacity
    val cornerRadius = if (panelStyle) 22.dp else 16.dp
    val pathsState = androidx.compose.runtime.produceState(
        initialValue = InjectTextAttachments.attachmentPaths(entry.content),
        entry.content,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            InjectTextAttachments.resolvedPaths(entry.content)
        }
    }
    val paths = pathsState.value
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val rowBounds = remember { mutableMapOf<String, ClosedFloatingPointRange<Float>>() }
    val toggledInGesture = remember { mutableSetOf<String>() }

    fun toggle(path: String) {
        selected = if (path in selected) selected - path else selected + path
    }

    fun toggleAt(y: Float) {
        val path = rowBounds.entries.firstOrNull { y in it.value }?.key ?: return
        if (toggledInGesture.add(path)) toggle(path)
    }

    fun sendSelected() {
        val ordered = paths.filter { it in selected }
        if (ordered.isNotEmpty()) onSend(ordered)
    }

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
                // 从快速输入窗右侧“溶出”：左侧为原点，先窄后展开并带轻微回弹。
                scaleX = 0.72f + 0.28f * progress
                scaleY = 0.50f + 0.50f * progress
                translationX = (1f - progress.coerceIn(0f, 1.08f)) * slidePx
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .width(maxWidthDp)
            .heightIn(max = maxHeightDp),
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawPickerShadow(insetDp.toPx(), (if (panelStyle) 22.dp else 16.dp).toPx())
            }
            .padding(insetDp)
            .heightIn(max = contentMaxHeight)
            .clip(RoundedCornerShape(cornerRadius)),
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = contentMaxHeight - insetDp * 2)
            .background(tint.copy(alpha = effectiveAlpha))
            .padding(if (panelStyle) 10.dp else 8.dp)
            .pointerInput(selected) {
                detectTapGestures(onLongPress = { sendSelected() })
            },
        verticalArrangement = Arrangement.spacedBy(if (panelStyle) 6.dp else 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(
                    max = (contentMaxHeight - insetDp * 2 -
                        (if (panelStyle) 20.dp else 16.dp)).coerceAtLeast(18.dp),
                )
                .verticalScroll(rememberScrollState())
                .pointerInput(paths) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            toggledInGesture.clear()
                            toggleAt(offset.y)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            toggleAt(change.position.y)
                        },
                        onDragEnd = { toggledInGesture.clear() },
                        onDragCancel = { toggledInGesture.clear() },
                    )
                },
        ) {
            paths.forEach { path ->
                val isSelected = path in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            val top = coordinates.positionInParent().y
                            rowBounds[path] = top..(top + coordinates.size.height)
                        }
                        .clip(RoundedCornerShape(if (panelStyle) 12.dp else 8.dp))
                        .background(
                            if (isSelected) {
                                contentColor.copy(alpha = 0.20f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .combinedClickable(
                            onClick = { toggle(path) },
                            onLongClick = {
                                if (selected.isNotEmpty()) {
                                    sendSelected()
                                } else {
                                    onSend(listOf(path))
                                }
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    InjectTextAttachmentSinglePreview(
                        path = path,
                        type = entry.type,
                        sizeDp = settings.quickPreviewSizeDp.toInt().coerceAtLeast(12),
                        contentColor = contentColor,
                    )
                    Text(
                        text = InjectTextAttachments.fileNameFromPath(path).ifBlank { path },
                        color = contentColor,
                        fontSize = settings.quickNameSizeSp.sp,
                        lineHeight = (settings.quickNameSizeSp * 1.2f).sp,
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

internal fun DrawScope.drawPickerShadow(insetPx: Float, cornerRadiusPx: Float) {
    if (insetPx <= 0f) return
    val layers = 10
    for (layer in layers downTo 1) {
        val spread = insetPx * (layer / layers.toFloat())
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.026f),
            topLeft = Offset(insetPx - spread, insetPx - spread),
            size = androidx.compose.ui.geometry.Size(
                width = size.width - insetPx * 2f + spread * 2f,
                height = size.height - insetPx * 2f + spread * 2f,
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerRadiusPx + spread),
        )
    }
}
