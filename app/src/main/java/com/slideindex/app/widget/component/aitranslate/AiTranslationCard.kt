package com.slideindex.app.widget.component.aitranslate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragShareFallback
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.translate.AiTranslationLanguage
import com.slideindex.app.translate.TranslateDependencyAccess
import com.slideindex.app.translate.overlay.TranslateTextDragShadowBuilder
import com.slideindex.app.translate.overlay.labelRes
import com.slideindex.app.translate.overlay.sourceLabelRes
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow
import com.slideindex.app.widget.component.LocalComponentFloatWindowBlur
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.RegionScrollProbe
import com.slideindex.app.widget.component.WidgetScrollArea
import com.slideindex.app.widget.component.componentFloatCardShape
import kotlinx.coroutines.launch

private enum class LanguageMenuTarget {
    SOURCE,
    TARGET,
}

/**
 * 「AI 翻译」内置微件卡片，支持小组件面板内嵌与独立悬浮窗两种宿主形态。
 */
@Composable
fun AiTranslationCard(
    modifier: Modifier = Modifier,
    isEditMode: Boolean = false,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    onInputFocusChanged: ((Boolean) -> Unit)? = null,
    onStartExternalDrag: (() -> Unit)? = null,
    onDismissHostForScreenTranslate: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hostView = LocalView.current
    val density = LocalDensity.current.density
    val focusManager = LocalFocusManager.current
    val inputFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()
    val isFloatBlurred = LocalComponentFloatWindowBlur.current

    LaunchedEffect(Unit) {
        AiTranslatePrefs.ensureLoaded(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            onInputFocusChanged?.invoke(false)
        }
    }

    val prefsState by AiTranslatePrefs.state.collectAsState()
    val sourceLang = prefsState.sourceLanguage
    val targetLang = prefsState.targetLanguage

    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<LanguageMenuTarget?>(null) }

    val outerShape = componentFloatCardShape(18.dp)
    val outerBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
    // 模糊不可用时走不透明实色：窗口层只剩一层 tint，半透明底会透出后面的应用。
    val containerBg = when {
        isFloatBlurred -> Color.Transparent
        dark -> Color(0xFF1E222B)
        else -> Color(0xFFEEF1F8)
    }
    val boxBg = if (dark) Color(0xFF282D38) else Color(0xFFF6F7FB)
    val chipBg = if (dark) Color(0xFF313746) else Color.White
    val primaryText = if (dark) Color(0xFFF2F4F8) else Color(0xFF1C1E23)
    val secondaryText = if (dark) Color(0xFF9BA3B4) else Color(0xFF8C93A3)
    val accentBlue = Color(0xFF1E78FF)
    val errorColor = Color(0xFFE53935)

    fun clearInputFocus() {
        focusManager.clearFocus()
        onInputFocusChanged?.invoke(false)
    }

    fun doTranslate() {
        clearInputFocus()
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            errorText = resources.getString(R.string.ai_translation_input_empty)
            return
        }
        if (loading) return
        val engine = TranslateDependencyAccess.aiTranslatorEngine(context)
        if (engine == null) {
            errorText = resources.getString(R.string.screen_translate_service_not_ready)
            return
        }
        scope.launch {
            loading = true
            errorText = null
            val res = engine.translateSingle(
                text = trimmed,
                source = sourceLang,
                target = targetLang,
                preference = prefsState.preference,
            )
            loading = false
            res.onSuccess { translated ->
                result = translated
                errorText = null
            }.onFailure { err ->
                errorText = err.message ?: resources.getString(R.string.screen_translate_failed)
            }
        }
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
        } else {
            ""
        }
        if (text.isBlank()) {
            errorText = resources.getString(R.string.ai_translation_clipboard_empty)
            return
        }
        input = text
        errorText = null
    }

    fun copyResult() {
        val text = result.trim()
        if (text.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("ai_translation", text))
        Toast.makeText(context, resources.getString(R.string.clipboard_card_copied), Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(outerShape)
            .background(containerBg, outerShape)
            .then(if (isFloatBlurred) Modifier else Modifier.border(1.dp, outerBorder, outerShape))
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp + topExtraPadding,
                bottom = 10.dp + bottomExtraPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 标题行 + 语言胶囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.ai_translation_title),
                    color = primaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // 语言胶囊 [源语言 ⇄ 目标语言 ⌄]
            Box {
                val canSwap = sourceLang != AiTranslationLanguage.AUTO &&
                    targetLang != AiTranslationLanguage.AUTO
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(chipBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(sourceLang.sourceLabelRes()),
                        color = primaryText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = !isEditMode) {
                            menuTarget = LanguageMenuTarget.SOURCE
                        },
                    )
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = stringResource(R.string.ai_translation_swap_languages),
                        tint = primaryText,
                        modifier = Modifier
                            .size(15.dp)
                            .alpha(if (canSwap) 1f else 0.35f)
                            .clickable(enabled = canSwap && !isEditMode) {
                                AiTranslatePrefs.swapLanguages(context)
                                if (input.isNotBlank()) doTranslate()
                            },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(enabled = !isEditMode) {
                            menuTarget = LanguageMenuTarget.TARGET
                        },
                    ) {
                        Text(
                            text = stringResource(targetLang.labelRes()),
                            color = primaryText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = secondaryText,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuTarget != null,
                    onDismissRequest = { menuTarget = null },
                    modifier = Modifier.background(chipBg),
                ) {
                    val isSource = menuTarget == LanguageMenuTarget.SOURCE
                    val current = if (isSource) sourceLang else targetLang
                    AiTranslationLanguage.entries.forEach { lang ->
                        val selected = lang == current
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(if (isSource) lang.sourceLabelRes() else lang.labelRes()),
                                        color = if (selected) accentBlue else primaryText,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    )
                                    if (selected) {
                                        Spacer(Modifier.width(12.dp))
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = accentBlue,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            },
                            onClick = {
                                if (isSource) {
                                    AiTranslatePrefs.setSourceLanguage(context, lang)
                                } else {
                                    AiTranslatePrefs.setTargetLanguage(context, lang)
                                }
                                menuTarget = null
                                if (input.isNotBlank()) doTranslate()
                            },
                        )
                    }
                }
            }
        }

        // 输入区：原生 BasicTextField，通过宿主窗口原地切焦点弹出键盘
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(boxBg)
                .clickable(enabled = !isEditMode) {
                    inputFocusRequester.requestFocus()
                    onInputFocusChanged?.invoke(true)
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorText = null
                },
                enabled = !isEditMode,
                textStyle = TextStyle(
                    color = primaryText,
                    fontSize = 14.sp,
                ),
                cursorBrush = SolidColor(accentBlue),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 24.dp)
                    .focusRequester(inputFocusRequester)
                    .onFocusChanged { state ->
                        if (!isEditMode) {
                            onInputFocusChanged?.invoke(state.isFocused)
                        }
                    },
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (input.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ai_translation_input_hint),
                                color = secondaryText,
                                fontSize = 13.sp,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (input.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.ai_translation_clear_input),
                    tint = secondaryText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clickable {
                            input = ""
                            errorText = null
                        },
                )
            }
        }

        // 动作行：[屏幕翻译] [粘贴] [翻译]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    if (isEditMode) return@Button
                    clearInputFocus()
                    if (SlideIndexAccessibilityService.accessibilityInstance() == null) {
                        Toast.makeText(context, resources.getString(R.string.ai_translation_accessibility_needed), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onDismissHostForScreenTranslate?.invoke()
                    SlideIndexAccessibilityService.performScreenTranslate()
                },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = chipBg,
                    contentColor = primaryText,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1.1f)
                    .height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Screenshot,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(text = stringResource(R.string.ai_translation_screen_translate), fontSize = 12.sp, maxLines = 1)
            }

            Button(
                onClick = { if (!isEditMode) pasteFromClipboard() },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = chipBg,
                    contentColor = primaryText,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(text = stringResource(R.string.clipboard_card_menu_paste), fontSize = 12.sp, maxLines = 1)
            }

            Button(
                onClick = { if (!isEditMode) doTranslate() },
                enabled = !loading,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentBlue,
                    contentColor = Color.White,
                    disabledContainerColor = accentBlue.copy(alpha = 0.55f),
                    disabledContentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        if (loading) R.string.ai_translation_translating else R.string.screen_translate_action_translate,
                    ),
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }

        // 与外层面板协商滑动权（契约见 WidgetScrollProbe）：整张卡只有结果区可纵向滚动，
        // 滚到边界就把面板整页滚动交还；横向没有卡片内滚动，翻页一律归面板。
        var resultBounds by remember { mutableStateOf(Rect.Zero) }
        val resultScroll = rememberScrollState()
        RegisterWidgetScrollProbe {
            RegionScrollProbe {
                listOf(
                    WidgetScrollArea(
                        horizontal = false,
                        bounds = { resultBounds },
                        canScrollBackward = { resultScroll.canScrollBackward },
                        canScrollForward = { resultScroll.canScrollForward },
                    ),
                )
            }
        }

        // 结果区：loading → errorText → empty → result
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(boxBg)
                .onGloballyPositioned { resultBounds = it.boundsInRoot() }
                .pointerInput(result, loading, errorText) {
                    detectTapGestures(
                        onLongPress = {
                            val text = result.trim()
                            if (!loading && errorText == null && text.isNotEmpty()) {
                                clearInputFocus()
                                runCatching { hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                                val clip = ClipData.newPlainText("ai_translation", text)
                                val shadow = TranslateTextDragShadowBuilder(hostView, text, density, 0xFF1E78FF.toInt())
                                hostView.setOnDragListener { _, event ->
                                    if (event.action == DragEvent.ACTION_DRAG_ENDED) {
                                        hostView.setOnDragListener(null)
                                        ComponentFloatOverlayWindow.restoreAfterExternalDrag(hostView)
                                        if (!event.result &&
                                            !ClipboardDragShareFallback.shareToForegroundHost(context, clip)
                                        ) {
                                            Toast.makeText(
                                                context,
                                                R.string.history_drag_unsupported,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                    true
                                }
                                val started = hostView.startDragAndDrop(
                                    clip,
                                    shadow,
                                    clip,
                                    View.DRAG_FLAG_GLOBAL,
                                )
                                if (started) {
                                    ComponentFloatOverlayWindow.hideForExternalDrag(hostView)
                                    onStartExternalDrag?.invoke()
                                } else {
                                    hostView.setOnDragListener(null)
                                    if (!ClipboardDragShareFallback.shareToForegroundHost(context, clip)) {
                                        Toast.makeText(
                                            context,
                                            R.string.history_drag_unsupported,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                    )
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            when {
                loading -> {
                    Text(
                        text = stringResource(R.string.ai_translation_translating_ellipsis),
                        color = secondaryText,
                        fontSize = 13.sp,
                    )
                }
                errorText != null -> {
                    Text(
                        text = errorText.orEmpty(),
                        color = errorColor,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(resultScroll),
                    )
                }
                result.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.ai_translation_result_hint),
                        color = secondaryText,
                        fontSize = 13.sp,
                    )
                }
                else -> {
                    Text(
                        text = result,
                        color = primaryText,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 26.dp)
                            .verticalScroll(resultScroll),
                    )
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.ai_translation_copy_result),
                        tint = accentBlue,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(18.dp)
                            .clickable { copyResult() },
                    )
                }
            }
        }
    }
}
