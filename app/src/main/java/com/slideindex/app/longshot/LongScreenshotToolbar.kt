package com.slideindex.app.longshot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.canBlurInOverlay
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.ui.gestureActionIcon
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 长截图悬浮工具条。
 *
 * 模糊优先，不能跨窗模糊时回落到实色；所有控件保持 44dp 触控区。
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
    val canBlur = canBlurInOverlay()
    val spec = rememberOverlayMaterialSpec()
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val cornerPx = with(density) { 28.dp.toPx() }

    Box(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 32.dp)
            .shadow(14.dp, shape, clip = false)
            .clip(shape)
            .then(
                if (canBlur) Modifier
                else Modifier.background(Color(spec.solidFallbackColor(isDark))),
            )
            .border(1.dp, scheme.onSurface.copy(alpha = 0.10f), shape),
    ) {
        if (canBlur) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                spec = spec,
                cornerRadiusPx = cornerPx,
                drawBorder = false,
            )
        }
        Row(
            modifier = Modifier
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ToolbarStatus(frameCount = frameCount, started = isStarted)
            Spacer(Modifier.width(4.dp))
            if (isStarted) {
                ToolbarIconButton(
                    icon = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (isPaused) "继续" else "暂停",
                    onClick = onPauseToggle,
                )
                ToolbarIconButton(
                    icon = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "向上滚动",
                    onClick = onScrollUp,
                )
                ToolbarIconButton(
                    icon = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "向下滚动",
                    onClick = onScrollDown,
                )
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onFinish,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = ButtonDefaults.ContentPadding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("完成", fontWeight = FontWeight.Medium)
                }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = ButtonDefaults.ContentPadding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Text("开始", fontWeight = FontWeight.Medium)
                }
            }
            ToolbarIconButton(
                icon = Icons.Filled.Close,
                contentDescription = "取消",
                onClick = onCancel,
            )
        }
    }
}

@Composable
private fun ToolbarStatus(frameCount: Int, started: Boolean) {
    val scheme = MiuixTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = gestureActionIcon(GestureAction.LongScreenshot),
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(20.dp),
        )
        if (started) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = frameCount.toString(),
                color = scheme.onSurface,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).clip(CircleShape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}
