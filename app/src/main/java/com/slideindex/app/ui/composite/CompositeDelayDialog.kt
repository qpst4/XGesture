package com.slideindex.app.ui.composite

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixSliderRow
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 组合动作的等待时长：弹窗内容直接平铺，不套卡片。
 *
 * 0–10 秒，0.1 秒步进，5 个 custom key points。
 */
@Composable
fun CompositeDelayDialog(
    show: Boolean,
    initialMs: Int = 1000,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var seconds by remember(initialMs) {
        mutableFloatStateOf((initialMs.coerceIn(0, 10_000) / 1000f))
    }

    MiuixAdaptiveDialog(
        show = show,
        title = stringResource(R.string.composite_delay_title),
        onDismissRequest = onDismiss,
    ) {
        Column {
            MiuixSliderRow(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.composite_delay_title),
                summary = stringResource(R.string.composite_delay_summary_hint),
                value = seconds,
                valueRange = 0f..10f,
                keyPoints = listOf(0f, 2.5f, 5f, 7.5f, 10f),
                label = stringResource(R.string.composite_delay_unit_seconds),
                formatLabel = { formatSeconds(it) },
                onValueChange = { seconds = it.coerceIn(0f, 10f) },
            )
            Spacer(Modifier.height(16.dp))
            MiuixDialogActionsRow(
                actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                    ),
                    MiuixDialogAction(
                        text = stringResource(R.string.confirm),
                        primary = true,
                        onClick = { onConfirm((seconds * 1000f).roundToInt()) },
                    ),
                ),
            )
        }
    }
}

private fun formatSeconds(value: Float): String =
    String.format(Locale.US, "%.1f", value.coerceIn(0f, 10f))
