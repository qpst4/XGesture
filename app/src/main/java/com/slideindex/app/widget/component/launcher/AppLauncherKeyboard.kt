package com.slideindex.app.widget.component.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 内置搜索键盘（T9 九键 & 双拼 5×3）。
 *
 * 全程不调用系统 IME，键位采用裸 `pointerInput` 实现即时按下反馈、
 * 400ms 长按语义（`DEL → CLEAR`、`2 → abc`）以及防误触滑动拦截。
 */
@Composable
fun AppLauncherKeyboard(
    mode: Int,
    swipeLock: Boolean,
    enableHaptic: Boolean,
    keyBgColor: Color,
    keyPressedColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onKeyPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mode == AppLauncherPrefs.KEYBOARD_MODE_DOUBLE_PINYIN) {
        DoublePinyinKeyboard(
            swipeLock = swipeLock,
            enableHaptic = enableHaptic,
            keyBgColor = keyBgColor,
            keyPressedColor = keyPressedColor,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor,
            onKeyPress = onKeyPress,
            modifier = modifier,
        )
    } else {
        T9Keyboard(
            swipeLock = swipeLock,
            enableHaptic = enableHaptic,
            keyBgColor = keyBgColor,
            keyPressedColor = keyPressedColor,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor,
            onKeyPress = onKeyPress,
            modifier = modifier,
        )
    }
}

@Composable
private fun T9Keyboard(
    swipeLock: Boolean,
    enableHaptic: Boolean,
    keyBgColor: Color,
    keyPressedColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onKeyPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = 6.dp
    val rowHeight = 42.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        // 左侧 3×3 数字字母区
        Column(
            modifier = Modifier.weight(3f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                KeyboardKey(
                    main = "1",
                    sub = "",
                    longPressValue = "1",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = { onKeyPress("1") },
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "2",
                    sub = "ABC",
                    longPressValue = "abc",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "3",
                    sub = "DEF",
                    longPressValue = "def",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                KeyboardKey(
                    main = "4",
                    sub = "GHI",
                    longPressValue = "ghi",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "5",
                    sub = "JKL",
                    longPressValue = "jkl",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "6",
                    sub = "MNO",
                    longPressValue = "mno",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                KeyboardKey(
                    main = "7",
                    sub = "PQRS",
                    longPressValue = "pqrs",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "8",
                    sub = "TUV",
                    longPressValue = "tuv",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
                KeyboardKey(
                    main = "9",
                    sub = "WXYZ",
                    longPressValue = "wxyz",
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
        }

        // 右侧功能列：DEL（2行高）+ 0（1行高）
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            KeyboardKey(
                main = "DEL",
                sub = "",
                longPressValue = "CLEAR",
                isBackspace = true,
                swipeLock = swipeLock,
                enableHaptic = enableHaptic,
                bgColor = keyBgColor,
                pressedColor = keyPressedColor,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onKeyPress = onKeyPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight * 2 + gap),
            )
            KeyboardKey(
                main = "0",
                sub = "",
                longPressValue = "0",
                swipeLock = swipeLock,
                enableHaptic = enableHaptic,
                bgColor = keyBgColor,
                pressedColor = keyPressedColor,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onKeyPress = onKeyPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight),
            )
        }
    }
}

@Composable
private fun DoublePinyinKeyboard(
    swipeLock: Boolean,
    enableHaptic: Boolean,
    keyBgColor: Color,
    keyPressedColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onKeyPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = 6.dp
    val rowHeight = 42.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            listOf(
                Triple("QW", "1", "qw"),
                Triple("ER", "2", "er"),
                Triple("TY", "3", "ty"),
                Triple("UI", "4", "ui"),
                Triple("OP", "5", "op"),
            ).forEach { (main, sub, token) ->
                KeyboardKey(
                    main = main,
                    sub = sub,
                    tapValue = token,
                    longPressValue = sub,
                    swapSubTop = true,
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            listOf(
                Triple("AS", "6", "as"),
                Triple("DF", "7", "df"),
                Triple("GH", "8", "gh"),
                Triple("JK", "9", "jk"),
                Triple("L", "0", "l"),
            ).forEach { (main, sub, token) ->
                KeyboardKey(
                    main = main,
                    sub = sub,
                    tapValue = token,
                    longPressValue = sub,
                    swapSubTop = true,
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            listOf("ZX", "CV", "BN", "M").forEach { letters ->
                KeyboardKey(
                    main = letters,
                    sub = "",
                    tapValue = letters.lowercase(),
                    longPressValue = letters.lowercase(),
                    swipeLock = swipeLock,
                    enableHaptic = enableHaptic,
                    bgColor = keyBgColor,
                    pressedColor = keyPressedColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    onKeyPress = onKeyPress,
                    modifier = Modifier.weight(1f).height(rowHeight),
                )
            }
            KeyboardKey(
                main = "DEL",
                sub = "",
                longPressValue = "CLEAR",
                isBackspace = true,
                swipeLock = swipeLock,
                enableHaptic = enableHaptic,
                bgColor = keyBgColor,
                pressedColor = keyPressedColor,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onKeyPress = onKeyPress,
                modifier = Modifier.weight(1f).height(rowHeight),
            )
        }
    }
}

@Composable
private fun KeyboardKey(
    main: String,
    sub: String,
    tapValue: String = main,
    longPressValue: String = main,
    isBackspace: Boolean = false,
    swapSubTop: Boolean = false,
    swipeLock: Boolean,
    enableHaptic: Boolean,
    bgColor: Color,
    pressedColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onKeyPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val latestOnKeyPress by rememberUpdatedState(onKeyPress)
    val latestTapValue by rememberUpdatedState(tapValue)
    val latestLongValue by rememberUpdatedState(longPressValue)
    val latestEnableHaptic by rememberUpdatedState(enableHaptic)
    val latestSwipeLock by rememberUpdatedState(swipeLock)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) pressedColor else bgColor)
            .pointerInput(main, sub) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (latestSwipeLock) {
                        down.consume()
                    }
                    pressed = true
                    var longPressed = false
                    var movedOut = false
                    val touchSlop = viewConfig.touchSlop
                    val longPressJob = scope.launch {
                        delay(400L)
                        if (!movedOut) {
                            longPressed = true
                            if (latestEnableHaptic) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            latestOnKeyPress(latestLongValue)
                        }
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if ((change.position - down.position).getDistance() > touchSlop) {
                                movedOut = true
                                pressed = false
                                longPressJob.cancel()
                            }
                            if (latestSwipeLock) {
                                change.consume()
                            }
                            if (!change.pressed) {
                                break
                            }
                        }
                    } finally {
                        longPressJob.cancel()
                        pressed = false
                    }
                    if (!longPressed && !movedOut) {
                        if (latestEnableHaptic) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnKeyPress(latestTapValue)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isBackspace) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = stringResource(R.string.app_launcher_kb_delete),
                tint = primaryTextColor,
                modifier = Modifier.size(20.dp),
            )
        } else if (sub.isEmpty()) {
            Text(
                text = main,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = primaryTextColor,
            )
        } else if (swapSubTop) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = sub,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    color = secondaryTextColor,
                )
                Text(
                    text = main,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryTextColor,
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = main,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    color = secondaryTextColor,
                )
                Text(
                    text = sub,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryTextColor,
                )
            }
        }
    }
}
