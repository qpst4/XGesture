package com.slideindex.app.ui.duration

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.remind.RemindAlarmScheduler
import com.slideindex.app.ui.miuix.MiuixSliderRow
import kotlin.math.roundToInt

/**
 * 「N 分钟后 / 定时勿扰」共用的时长选择卡。
 *
 * 现在是**小时 + 分钟两条滑条**：单条"1..1440 分钟"的滑条在 24 小时档位下几乎没法精确选。
 * 预设按钮由调用方传入（提醒用用户在设置里改过的那份）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinutesDurationPickerCard(
    @StringRes titleRes: Int,
    @StringRes presetMinutesRes: Int,
    @StringRes minutesLabelRes: Int,
    @StringRes minutesValueRes: Int,
    @StringRes confirmRes: Int,
    @StringRes cancelRes: Int,
    pendingMinutesForSelection: (selectedMinutes: Int) -> Int?,
    formatMinutes: (Int) -> String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    presetMinutes: List<Int> = RemindAlarmScheduler.PRESET_MINUTES,
    maxMinutes: Int = RemindAlarmScheduler.MAX_MINUTES,
) {
    val safeMax = maxMinutes.coerceIn(RemindAlarmScheduler.MIN_MINUTES, RemindAlarmScheduler.MAX_MINUTES)
    val maxHours = safeMax / 60
    var selectedMinutes by remember {
        mutableIntStateOf(
            (presetMinutes.firstOrNull() ?: 5).coerceIn(RemindAlarmScheduler.MIN_MINUTES, safeMax),
        )
    }
    var hours by remember { mutableFloatStateOf((selectedMinutes / 60).toFloat()) }
    var minutes by remember { mutableFloatStateOf((selectedMinutes % 60).toFloat()) }
    val pendingMinutes = pendingMinutesForSelection(selectedMinutes)

    fun applyValue(newHours: Int, newMinutes: Int) {
        val total = (newHours * 60 + newMinutes)
            .coerceIn(RemindAlarmScheduler.MIN_MINUTES, safeMax)
        selectedMinutes = total
        hours = (total / 60).toFloat()
        minutes = (total % 60).toFloat()
    }

    Card(
        modifier = Modifier
            .padding(16.dp)
            .width(320.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetMinutes.forEach { preset ->
                    FilterChip(
                        selected = selectedMinutes == preset,
                        onClick = {
                            applyValue(preset / 60, preset % 60)
                        },
                        label = {
                            Text(stringResource(presetMinutesRes, preset))
                        }
                    )
                }
            }
            // 小时滑条：0..maxHours；分钟滑条 0..59。两条合起来才是最终时长。
            val hoursValueFormat = stringResource(R.string.gesture_remind_picker_hours_value)
            MiuixSliderRow(
                title = stringResource(R.string.gesture_remind_picker_hours_label),
                value = hours,
                valueRange = 0f..maxHours.toFloat(),
                steps = (maxHours - 1).coerceAtLeast(0),
                formatLabel = { value ->
                    hoursValueFormat.format(value.roundToInt().coerceIn(0, maxHours))
                },
                onValueChange = { value ->
                    applyValue(value.roundToInt().coerceIn(0, maxHours), minutes.roundToInt())
                }
            )
            MiuixSliderRow(
                title = stringResource(minutesLabelRes),
                value = minutes,
                valueRange = 0f..59f,
                steps = 58,
                formatLabel = { value ->
                    formatMinutes(value.roundToInt().coerceIn(0, 59))
                },
                onValueChange = { value ->
                    applyValue(hours.roundToInt(), value.roundToInt().coerceIn(0, 59))
                }
            )
            Text(
                text = formatMinutes(selectedMinutes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { onConfirm(pendingMinutes ?: selectedMinutes) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (pendingMinutes != null) {
                        stringResource(cancelRes, pendingMinutes)
                    } else {
                        stringResource(confirmRes, selectedMinutes)
                    }
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
