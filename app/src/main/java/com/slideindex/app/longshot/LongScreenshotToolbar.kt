package com.slideindex.app.longshot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.canBlurInOverlay
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 长截图悬浮工具条。
 *
 * 左侧只保留“长截图 / N 帧”两级状态，右侧按组排列手动翻页、暂停、完成和关闭。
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
    val controlsEnabled = isStarted && !isPaused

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
                .height(58.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = "长截图",
                    color = scheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
                if (isStarted) {
                    Text(
                        text = "$frameCount 帧",
                        color = scheme.onSurfaceSecondary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (isStarted) {
                ToolbarIconButton(
                    icon = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "向上滚动一屏",
                    enabled = controlsEnabled,
                    onClick = onScrollUp,
                )
                Spacer(Modifier.width(4.dp))
                ToolbarIconButton(
                    icon = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "向下滚动一屏",
                    enabled = controlsEnabled,
                    onClick = onScrollDown,
                )
                Spacer(Modifier.width(8.dp))
                ToolbarIconButton(
                    icon = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (isPaused) "继续" else "暂停",
                    enabled = isStarted,
                    onClick = onPauseToggle,
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onFinish,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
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
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Text("开始", fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.width(4.dp))
            ToolbarIconButton(
                icon = Icons.Filled.Close,
                contentDescription = "取消",
                enabled = true,
                onClick = onCancel,
            )
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp).clip(CircleShape),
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
