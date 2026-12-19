package com.slideindex.app.longshot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 长截图悬浮工具条：上层状态，下层操作。
 *
 * 始终绘制磨砂层，让 [LocalFrostedGlassBackdrop] 自己决定真模糊还是实色兜底；
 * 不支持跨窗模糊时仍保留玻璃高光与内描边。
 */
@Composable
fun LongScreenshotToolbar(
    isStarted: Boolean,
    isPaused: Boolean,
    frameCount: Int,
    onStart: () -> Unit,
    onPauseToggle: () -> Unit,
    onScrollUp: () -> Unit,
    onScrollDown: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    val density = LocalDensity.current
    val cornerPx = with(density) { 28.dp.toPx() }
    val controlsEnabled = isStarted && !isPaused
    val title = stringResource(R.string.long_screenshot_toolbar_title)
    val startLabel = stringResource(R.string.long_screenshot_toolbar_start)
    val cancelLabel = stringResource(R.string.long_screenshot_toolbar_cancel)
    val frameCountLabel = stringResource(R.string.long_screenshot_toolbar_frame_count, frameCount)
    val pauseLabel = stringResource(R.string.long_screenshot_toolbar_pause)
    val resumeLabel = stringResource(R.string.long_screenshot_toolbar_resume)
    val finishLabel = stringResource(R.string.long_screenshot_toolbar_finish)

    Box(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 32.dp)
            .shadow(14.dp, shape, clip = false)
            .clip(shape),
    ) {
        LocalFrostedGlassBackdrop(
            modifier = Modifier.matchParentSize(),
            enabled = true,
            cornerRadiusPx = cornerPx,
        )
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isStarted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        color = scheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onStart,
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(19.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                    ) {
                        Text(startLabel, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(8.dp))
                    ToolbarIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = cancelLabel,
                        enabled = true,
                        onClick = onCancel,
                        size = 36,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        color = scheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = frameCountLabel,
                        color = scheme.onSurfaceSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.widthIn(min = 44.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrowSegment(
                        enabled = controlsEnabled,
                        onUp = onScrollUp,
                        onDown = onScrollDown,
                    )
                    Spacer(Modifier.width(8.dp))
                    ToolbarIconButton(
                        icon = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = if (isPaused) resumeLabel else pauseLabel,
                        enabled = true,
                        onClick = onPauseToggle,
                        size = 40,
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(19.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                    ) {
                        Text(finishLabel, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(4.dp))
                    ToolbarIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = cancelLabel,
                        enabled = true,
                        onClick = onCancel,
                        size = 36,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArrowSegment(
    enabled: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val scrollUpLabel = stringResource(R.string.long_screenshot_toolbar_scroll_up)
    val scrollDownLabel = stringResource(R.string.long_screenshot_toolbar_scroll_down)
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .border(
                1.dp,
                scheme.onSurface.copy(alpha = 0.08f),
                RoundedCornerShape(20.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowButton(
            icon = Icons.Filled.KeyboardArrowUp,
            contentDescription = scrollUpLabel,
            enabled = enabled,
            onClick = onUp,
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(scheme.onSurface.copy(alpha = 0.12f)),
        )
        ArrowButton(
            icon = Icons.Filled.KeyboardArrowDown,
            contentDescription = scrollDownLabel,
            enabled = enabled,
            onClick = onDown,
        )
    }
}

@Composable
private fun ArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.width(44.dp).height(40.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MiuixTheme.colorScheme.onSurface
            else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.45f),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Int,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size.dp).clip(CircleShape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MiuixTheme.colorScheme.onSurface
            else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.45f),
            modifier = Modifier.size(24.dp),
        )
    }
}
