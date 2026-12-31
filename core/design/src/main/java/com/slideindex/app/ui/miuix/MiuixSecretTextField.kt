package com.slideindex.app.ui.miuix

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SecretFieldBorderWidth = 2.dp
private const val SecretLabelNormalSp = 17f
private const val SecretLabelFloatingSp = 10f

/**
 * Miuix 风格的敏感文本输入框（API Key / Token 等）。
 *
 * 使用 [BasicSecureTextField] 而不是已废弃的 String 版 TextField：遮罩、禁止复制/剪切由系统安全输入负责；
 * 键盘固定为 ASCII 并关闭自动纠错，避免触发厂商安全键盘导致相邻输入框切换焦点时软键盘反复收起。
 * 调用方通过 [visible] 切换明文/密文，并自行提供 [trailingIcon]（通常是眼睛按钮）。
 */
@Composable
fun MiuixSecretTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
    insideMargin: DpSize? = null,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val state = rememberTextFieldState(initialText = value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        val current = state.text.toString()
        if (current != value) {
            state.edit { replace(0, length, value) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                if (text != latestValue) {
                    latestOnValueChange(text)
                }
            }
    }

    val colors = TextFieldDefaults.textFieldColors()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hasText by remember(state) { derivedStateOf { state.text.isNotEmpty() } }
    val labelFloating = label.isNotEmpty() && hasText
    val margins = insideMargin ?: TextFieldDefaults.InsideMargin
    val borderWidth by animateDpAsState(
        targetValue = if (focused) SecretFieldBorderWidth else 0.dp,
        label = "secretFieldBorderWidth",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.borderColor else colors.backgroundColor,
        label = "secretFieldBorderColor",
    )
    val labelOffset by animateDpAsState(
        targetValue = if (labelFloating) -margins.height / 2 else 0.dp,
        label = "secretFieldLabelOffset",
    )
    val labelScale by animateFloatAsState(
        targetValue = if (labelFloating) SecretLabelFloatingSp / SecretLabelNormalSp else 1f,
        label = "secretFieldLabelScale",
    )
    val boxPadding = remember(trailingIcon, margins) {
        if (trailingIcon != null) {
            Modifier.padding(start = margins.width, top = margins.height, bottom = margins.height)
        } else {
            Modifier.padding(horizontal = margins.width, vertical = margins.height)
        }
    }
    val cursorBrush = remember(colors.borderColor) { SolidColor(colors.borderColor) }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr

    BasicSecureTextField(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        enabled = enabled,
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
        ),
        textObfuscationMode = if (visible) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.Hidden
        },
        textStyle = MiuixTheme.textStyles.main.copy(color = MiuixTheme.colorScheme.onSurface),
        cursorBrush = cursorBrush,
        decorator = { inner ->
            Box(
                modifier = Modifier
                    .squircleBackground(
                        color = colors.backgroundColor,
                        cornerRadius = TextFieldDefaults.CornerRadius,
                    )
                    .squircleBorder(
                        width = { borderWidth },
                        color = { borderColor },
                        cornerRadius = TextFieldDefaults.CornerRadius,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(boxPadding),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        if (label.isNotEmpty()) {
                            Text(
                                text = label,
                                fontSize = SecretLabelNormalSp.sp,
                                color = colors.labelColor,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .offset { IntOffset(0, labelOffset.roundToPx()) }
                                    .graphicsLayer {
                                        scaleX = labelScale
                                        scaleY = labelScale
                                        transformOrigin = TransformOrigin(if (isLtr) 0f else 1f, 0f)
                                    },
                                textAlign = TextAlign.Start,
                            )
                        }
                        Box(
                            modifier = Modifier.offset(
                                y = if (labelFloating) margins.height / 2 else 0.dp,
                            ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            inner()
                        }
                    }
                    trailingIcon?.let { icon ->
                        Box(modifier = Modifier.padding(end = 6.dp)) {
                            icon()
                        }
                    }
                }
            }
        },
    )
}
