package com.slideindex.app.translate.overlay

import android.content.Context
import android.view.Gravity
import android.view.WindowManager
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.translate.AiTranslationLanguage
import kotlin.math.roundToInt

/**
 * 屏幕翻译右侧 52dp×190dp 悬浮控制条 UI（对齐一墨图三样式）与贴边拖动逻辑。
 */
@Composable
internal fun ScreenTranslateControlBarContent(
    sourceLanguage: AiTranslationLanguage,
    targetLanguage: AiTranslationLanguage,
    isTranslating: Boolean,
    isResultVisible: Boolean,
    isInteractionMode: Boolean,
    hasBlurBackdrop: Boolean = false,
    onLanguageChipClick: () -> Unit,
    onToggleVisibility: () -> Unit,
    onRetranslate: () -> Unit,
    onToggleInteractionMode: () -> Unit,
    onClose: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val capsuleBg = when {
        hasBlurBackdrop -> Color.Transparent
        dark -> Color(0xD820242E)
        else -> Color(0xDCEEF2FA)
    }
    val capsuleBorder = if (dark) Color(0x33FFFFFF) else Color(0x88FFFFFF)
    val btnBg = if (dark) Color(0xFF2F3542) else Color.White
    val iconColor = if (dark) Color(0xFFF0F3FA) else Color(0xFF1F232B)
    val accentBlue = Color(0xFF1E78FF)

    val languageShort = when {
        sourceLanguage == AiTranslationLanguage.AUTO && targetLanguage == AiTranslationLanguage.AUTO ->
            stringResource(R.string.screen_translate_lang_auto)
        sourceLanguage == AiTranslationLanguage.AUTO -> stringResource(targetLanguage.shortLabelRes())
        else -> "${stringResource(sourceLanguage.shortLabelRes())}/${stringResource(targetLanguage.shortLabelRes())}"
    }

    Column(
        modifier = Modifier
            .width(52.dp)
            .height(190.dp)
            .then(if (hasBlurBackdrop) Modifier else Modifier.shadow(8.dp, RoundedCornerShape(26.dp)))
            .clip(RoundedCornerShape(26.dp))
            .background(capsuleBg)
            .border(1.dp, capsuleBorder, RoundedCornerShape(26.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                )
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // ① 顶部语言短标签胶囊（36dp × 22dp）
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(btnBg)
                .clickable(enabled = !isTranslating) { onLanguageChipClick() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = languageShort,
                color = iconColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }

        // ② 显示 / 隐藏译文（Iconoir 睁眼 / 闭眼）
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(btnBg)
                .alpha(if (isTranslating) 0.35f else 1f)
                .clickable(enabled = !isTranslating) { onToggleVisibility() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(
                    if (isResultVisible) R.drawable.ic_iconoir_eye else R.drawable.ic_iconoir_eye_closed,
                ),
                contentDescription = stringResource(
                    if (isResultVisible) R.string.screen_translate_hide_result else R.string.screen_translate_show_result,
                ),
                tint = iconColor,
                modifier = Modifier.size(18.dp),
            )
        }

        // ③ 翻译 / 重新翻译（翻译中变为黑圈转圈加载）
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(btnBg)
                .clickable(enabled = !isTranslating) { onRetranslate() },
            contentAlignment = Alignment.Center,
        ) {
            if (isTranslating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = iconColor,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = stringResource(R.string.screen_translate_action_translate),
                    tint = iconColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // ④ 进入 / 退出交互模式（Iconoir 空心指针，开启时外圈描边高亮）
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(btnBg)
                .then(
                    if (isInteractionMode) {
                        Modifier.border(1.8.dp, iconColor, CircleShape)
                    } else {
                        Modifier
                    },
                )
                .alpha(if (isTranslating) 0.35f else 1f)
                .clickable(enabled = !isTranslating) { onToggleInteractionMode() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_iconoir_cursor_pointer),
                contentDescription = stringResource(
                    if (isInteractionMode) {
                        R.string.screen_translate_exit_interaction
                    } else {
                        R.string.screen_translate_enter_interaction
                    },
                ),
                tint = iconColor,
                modifier = Modifier.size(18.dp),
            )
        }

        // ⑤ 关闭屏幕翻译
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(btnBg)
                .clickable { onClose() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.screen_translate_close),
                tint = Color(0xFFE53935),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 点击控制条顶部语言胶囊后弹出的「原文 / 目标」多语种选择面板。
 */
@Composable
internal fun ScreenTranslateLanguagePickerPanel(
    sourceLanguage: AiTranslationLanguage,
    targetLanguage: AiTranslationLanguage,
    onSelectSource: (AiTranslationLanguage) -> Unit,
    onSelectTarget: (AiTranslationLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val panelBg = if (dark) Color(0xEB222631) else Color(0xF5FFFFFF)
    val chipBg = if (dark) Color(0xFF323846) else Color(0xFFF1F3F9)
    val primaryText = if (dark) Color(0xFFF2F4F8) else Color(0xFF1C1E23)
    val accentBlue = Color(0xFF1E78FF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = panelBg,
            shadowElevation =
                if (com.slideindex.app.overlay.rememberOverlayShadowEnabled()) 10.dp else 0.dp,
            modifier = Modifier
                .width(260.dp)
                .clickable(enabled = false) {},
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.screen_translate_lang_source),
                    color = primaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiTranslationLanguage.entries.forEach { lang ->
                        val selected = lang == sourceLanguage
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accentBlue else chipBg)
                                .clickable { onSelectSource(lang) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(lang.shortLabelRes()),
                                color = if (selected) Color.White else primaryText,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.screen_translate_lang_target),
                    color = primaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiTranslationLanguage.entries.forEach { lang ->
                        val selected = lang == targetLanguage
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accentBlue else chipBg)
                                .clickable { onSelectTarget(lang) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(lang.shortLabelRes()),
                                color = if (selected) Color.White else primaryText,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun snapControlBarToEdge(
    windowManager: WindowManager,
    view: android.view.View,
    params: WindowManager.LayoutParams,
    screenWidth: Int,
    screenHeight: Int,
    barWidthPx: Int,
    barHeightPx: Int,
    marginPx: Int,
    onSnapped: (xRatio: Float, yRatio: Float) -> Unit,
) {
    val startX = params.x
    val targetX = if (startX + barWidthPx / 2 < screenWidth / 2) {
        marginPx
    } else {
        (screenWidth - barWidthPx - marginPx).coerceAtLeast(marginPx)
    }
    val clampedY = params.y.coerceIn(marginPx, (screenHeight - barHeightPx - marginPx).coerceAtLeast(marginPx))
    params.y = clampedY

    ValueAnimator.ofInt(startX, targetX).apply {
        duration = 160L
        interpolator = DecelerateInterpolator()
        addUpdateListener { anim ->
            params.x = anim.animatedValue as Int
            runCatching { windowManager.updateViewLayout(view, params) }
        }
        start()
    }

    val denomX = (screenWidth - barWidthPx).coerceAtLeast(1).toFloat()
    val denomY = (screenHeight - barHeightPx).coerceAtLeast(1).toFloat()
    onSnapped(targetX / denomX, clampedY / denomY)
}

@androidx.annotation.StringRes
internal fun AiTranslationLanguage.labelRes(): Int = when (this) {
    AiTranslationLanguage.AUTO -> R.string.screen_translate_lang_auto
    AiTranslationLanguage.ZH -> R.string.ai_lang_zh
    AiTranslationLanguage.EN -> R.string.ai_lang_en
    AiTranslationLanguage.JA -> R.string.ai_lang_ja
    AiTranslationLanguage.KO -> R.string.ai_lang_ko
    AiTranslationLanguage.AR -> R.string.ai_lang_ar
}

@androidx.annotation.StringRes
internal fun AiTranslationLanguage.shortLabelRes(): Int = when (this) {
    AiTranslationLanguage.AUTO -> R.string.screen_translate_lang_auto
    AiTranslationLanguage.ZH -> R.string.ai_lang_zh_short
    AiTranslationLanguage.EN -> R.string.ai_lang_en_short
    AiTranslationLanguage.JA -> R.string.ai_lang_ja_short
    AiTranslationLanguage.KO -> R.string.ai_lang_ko_short
    AiTranslationLanguage.AR -> R.string.ai_lang_ar_short
}

@androidx.annotation.StringRes
internal fun AiTranslationLanguage.sourceLabelRes(): Int =
    if (this == AiTranslationLanguage.AUTO) R.string.ai_lang_auto_detect else labelRes()
