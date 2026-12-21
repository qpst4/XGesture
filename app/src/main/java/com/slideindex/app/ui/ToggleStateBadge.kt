package com.slideindex.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.ToggleStateFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 开关类动作的运行时状态点：实心绿点=开，空心灰圈=关，未知不画。
 *
 * 由共享图标槽调用（快捷轮盘/HUD/动作选择等），不修改用户自定义图标本身。
 */
@Composable
internal fun ToggleStateBadge(
    action: GestureAction,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by produceState<Boolean?>(
        initialValue = null,
        action,
    ) {
        value = withContext(Dispatchers.Default) {
            ToggleStateFeedback.readState(context, action)
        }
    }
    val on = state ?: return
    Canvas(modifier = modifier.size(11.dp)) {
        val stroke = 1.5.dp.toPx()
        val radius = (size.minDimension - stroke) / 2f
        if (on) {
            drawCircle(color = Color(0xFF34A853), radius = radius, center = center)
        } else {
            drawCircle(
                color = Color(0xFF9AA0A6),
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
        }
        drawCircle(
            color = Color.White,
            radius = radius + stroke,
            center = center,
            style = Stroke(width = stroke),
        )
    }
}
