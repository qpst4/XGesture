package com.slideindex.app.overlay.pickresult

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithCache
import com.slideindex.app.overlay.OverlaySelectionToolbarState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.mutableStateMapOf
import com.slideindex.app.ui.theme.LocalAppDarkTheme

import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.barcode.BarcodeScanResult
import com.slideindex.app.overlay.OverlaySelectionToolbarActions
import com.slideindex.app.overlay.OverlaySelectionToolbarOverlay
import com.slideindex.app.overlay.cutTextFieldValue
import com.slideindex.app.overlay.fieldModifier
import com.slideindex.app.overlay.pasteIntoTextFieldValue
import com.slideindex.app.overlay.rememberOverlaySelectionToolbarState
import com.slideindex.app.overlay.suppressSystemTextContextMenu
import com.slideindex.app.overlay.viewportModifier
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.HapticHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pickResultTokenCache = android.util.LruCache<String, List<String>>(20)

/**
 * 自动全选的锁存键。
 *
 * 必须带分词模式：同一段文字在「分词 / 不分词」下的 token 下标完全不同，
 * 只按 (text, mode) 锁存会让字符模式沿用词模式的下标，表现为只选中前一小段。
 */
private data class PickResultAutoSelectKey(
    val text: String,
    val mode: PickResultTextMode,
    val granularity: com.slideindex.app.settings.PickResultWordTapGranularity,
    val mergeLinks: Boolean,
)

@Composable
fun PickResultInteractiveTextSection(
    text: String,
    textMode: PickResultTextMode,
    onTextModeChange: (PickResultTextMode) -> Unit,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 15f,
    textSource: PickResultTextSource = PickResultTextSource.A11Y,
    ocrAvailable: Boolean = false,
    /** 屏幕取词：OCR 不可用时也让这颗来源芯片留在左上角（置灰），而不是整颗消失。 */
    forceOcrChip: Boolean = false,
    ocrLoading: Boolean = false,
    showBackgroundOcrAction: Boolean = false,
    onBackgroundOcr: () -> Unit = {},
    onTextSourceChange: (PickResultTextSource) -> Unit = {},
    showSourceChips: Boolean = true,
    /** 来源芯片外观：胶囊（默认）/ 极简（去底板与选中填充）。 */
    sourceChipStyle: com.slideindex.app.settings.PickResultSourceChipStyle =
        com.slideindex.app.settings.PickResultSourceChipStyle.PILL,
    a11yAvailable: Boolean = true,
    barcodeResults: List<BarcodeScanResult> = emptyList(),
    showingTranslation: Boolean = false,
    translateLoading: Boolean = false,
    showEditingToolbar: Boolean = true,
    showActionBar: Boolean = true,
    sectionTitle: String? = null,
    pinActionBarOutside: Boolean = false,
    revealToken: Int? = null,
    /** 取词会话标识（与是否播放文字揭示解耦）：换一轮取词时重置 OCR 高度保持。 */
    sessionToken: Int = revealToken ?: 0,
    panelRevealed: Boolean = true,
    onInitialTextReady: (() -> Unit)? = null,
    reserveLoadingHeight: Boolean = false,
    syncBodyWithCollapse: Boolean = false,
    expandTextBlock: Boolean = false,
    onBrowseBodyHeight: (Int) -> Unit = {},
    auxiliaryDragEnabled: Boolean = false,
    bodyMaxHeight: Dp? = null,
    showSearch: Boolean = false,
    searchSelected: Boolean = false,
    searchQuickLaunch: PickResultSearchQuickLaunch? = null,
    translateEnabled: Boolean = true,
    onActiveTextChange: (String) -> Unit = {},
    onSearch: (String) -> Unit = {},
    onShare: (String) -> Unit,
    /** 点按分享键：有默认目标时直发；返回 false 回退到 [onShare]（弹面板）。 */
    onShareToDefault: ((String) -> Boolean)? = null,
    /** 长按分享键起系统拖拽（载荷与 [onShare] 一致）；null 时不挂这个长按。 */
    onStartDrag: ((String) -> Unit)? = null,
    /** 用其他应用处理；null 时动作条不显示这一项（翻译浮窗等不需要的宿主）。 */
    onProcessText: ((String, PickResultProcessTextTarget) -> Unit)? = null,
    onCopy: (String, CopyTrigger) -> Unit,
    /** 「复制后清选择」请求计数：sink 在"复制且保留面板"且开关打开时自增；按当前模式重置选区。 */
    clearSelectionRequest: Int = 0,
    onTranslate: (String) -> Unit,
    /** 长按翻译键：切换目标语言；null 时不挂长按。 */
    onTranslateLongClick: (() -> Unit)? = null,
    onRemoveSpaces: (String, removeAll: Boolean) -> Unit,
    onZoomText: ((Boolean) -> Unit)? = null,
    onToolbarDragDelta: (dragAmount: Float) -> Unit = {},
    onActionBarDragDelta: (dragAmount: Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onSearchDragEnd: () -> Unit = onDragEnd,
    onPinToScreen: (() -> Unit)? = null,
    onStash: (() -> Unit)? = null,
    /** 生成二维码；null 或没有文字时不显示这一项。 */
    onGenerateQr: ((String) -> Unit)? = null,
    actionBarBottomPadding: Dp = PickResultTextActionBarBottomPaddingWhenAlone,
    actionBarDragActive: Boolean = false,
    autoSelectAll: Boolean? = null,
    hasImageContent: Boolean = false,
    onImageSearch: (() -> Unit)? = null,
    onSaveScreenshot: (() -> Unit)? = null,
    onShareScreenshot: (() -> Unit)? = null,
    onTextScrollableChange: ((Boolean) -> Unit)? = null,
    resolveLinkAppPreview: (suspend (String) -> Pair<ImageBitmap?, String?>)? = null,
) {
    val ttsContext = LocalContext.current
    // ?? remember(text)???? onTextChange ????text?key ??????????0??
    var textFieldValue by remember { mutableStateOf(TextFieldValue(text)) }
    var selectedWordIndices by remember { mutableStateOf(setOf<Int>()) }
    var selectionStart by remember { mutableIntStateOf(0) }
    var selectionEnd by remember { mutableIntStateOf(0) }
    var selectAllRequest by remember { mutableIntStateOf(0) }
    var deselectAllRequest by remember { mutableIntStateOf(0) }
    // 「复制后清选择」：与取消全选共用各模式的重置口径；EDIT 折叠光标与 IME 回写的时序
    // 需真机确认一次（沿用 onSelectAll 的既有写法）。
    var lastClearSelectionRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(clearSelectionRequest) {
        if (clearSelectionRequest <= lastClearSelectionRequest) return@LaunchedEffect
        lastClearSelectionRequest = clearSelectionRequest
        when (textMode) {
            PickResultTextMode.WORD_TAP -> selectedWordIndices = emptySet()
            PickResultTextMode.SELECT -> {
                deselectAllRequest++
                selectionStart = 0
                selectionEnd = 0
            }
            PickResultTextMode.EDIT -> {
                textFieldValue = textFieldValue.copy(
                    selection = TextRange(textFieldValue.text.length),
                )
            }
        }
    }
    // 从点词切到选择时不立刻清掉词块选中态：旧点词层还要淡出一小段，
    // 立刻改 selectedWordIndices 会让还在屏幕上的 chip 先闪一下。
    LaunchedEffect(textMode) {
        if (textMode == PickResultTextMode.SELECT && selectedWordIndices.isNotEmpty()) {
            delay(220)
            selectedWordIndices = emptySet()
        }
    }
    val appContext = LocalContext.current.applicationContext
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var appSettings by remember { mutableStateOf(AppSettings()) }
    LaunchedEffect(appContext) {
        com.slideindex.app.settings.SettingsFlowHolder.settingsFlow(appContext)
            ?.collect { appSettings = it }
    }
    val effectiveAutoSelectAll = autoSelectAll ?: appSettings.floatBallPickAutoSelectAll
    val wordTapGranularity = appSettings.floatBallPickWordTapGranularity

    // 反馈：点词模式下长按「点词」按钮 → 在分词/按字之间切换。
    val toggleWordTapGranularity: () -> Unit = {
        val next = if (wordTapGranularity ==
            com.slideindex.app.settings.PickResultWordTapGranularity.CHARACTER
        ) {
            com.slideindex.app.settings.PickResultWordTapGranularity.WORD
        } else {
            com.slideindex.app.settings.PickResultWordTapGranularity.CHARACTER
        }
        // combinedClickable 的长按本身已触发系统触感，这里不再重复震动。
        val labelRes = if (next == com.slideindex.app.settings.PickResultWordTapGranularity.WORD) {
            R.string.pick_word_granularity_word
        } else {
            R.string.pick_word_granularity_character
        }
        android.widget.Toast.makeText(
            appContext,
            appContext.getString(labelRes),
            android.widget.Toast.LENGTH_SHORT,
        ).show()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsRepository
                ?.invoke(appContext)
                ?.setFloatBallPickWordTapGranularity(next)
        }
    }
    /** 分词时把网址收成一个词块（设置里可关）；关掉后仍按标点拆开。 */
    val wordTapMergeLinks = appSettings.floatBallPickMergeLinks
    val tokenCacheKey = "${wordTapGranularity.storageKey}:$wordTapMergeLinks:$text"
    val initialCachedTokens = remember(tokenCacheKey, text) {
        if (text.isBlank()) emptyList() else pickResultTokenCache.get(tokenCacheKey)
    }
    var wordTokens by remember(tokenCacheKey, text) {
        mutableStateOf<List<String>>(initialCachedTokens.orEmpty())
    }
    var wordTokenOverride by remember(text) { mutableStateOf<List<String>?>(null) }
    /** 当前 wordTokens 对应的（文本, 分词模式）；自动全选必须等它匹配当前模式后才能执行。 */
    var tokensReadyKey by remember(tokenCacheKey, text) {
        mutableStateOf<Pair<String, com.slideindex.app.settings.PickResultWordTapGranularity>?>(
            if (initialCachedTokens != null) text to wordTapGranularity else null,
        )
    }
    var autoSelectedKey by remember {
        mutableStateOf<PickResultAutoSelectKey?>(null)
    }
    val effectiveWordTokens = wordTokenOverride ?: wordTokens

    fun currentWordTokens(): List<String> = wordTokenOverride ?: wordTokens

    LaunchedEffect(tokenCacheKey, text, wordTapGranularity, wordTapMergeLinks) {
        wordTokenOverride = null
        if (text.isBlank()) {
            wordTokens = emptyList()
            tokensReadyKey = text to wordTapGranularity
            return@LaunchedEffect
        }
        val cached = pickResultTokenCache.get(tokenCacheKey)
        if (cached != null) {
            wordTokens = cached
            tokensReadyKey = text to wordTapGranularity
            return@LaunchedEffect
        }
        tokensReadyKey = null
        val newTokens = withContext(Dispatchers.Default) {
            if (wordTapGranularity ==
                com.slideindex.app.settings.PickResultWordTapGranularity.CHARACTER
            ) {
                PickResultWordTokenizer.tokenizeSelectableChars(text)
            } else {
                PickResultWordTokenizer.tokenizeSelectableWords(
                    text = text,
                    mergeLinks = wordTapMergeLinks,
                )
            }
        }
        pickResultTokenCache.put(tokenCacheKey, newTokens)
        wordTokens = newTokens
        tokensReadyKey = text to wordTapGranularity
    }

    LaunchedEffect(wordTapGranularity, wordTapMergeLinks) {
        // 分词/不分词、合并链接开/关之后 token 下标完全不同：清掉旧选中集，也清掉“已自动全选”的锁存。
        selectedWordIndices = emptySet()
        autoSelectedKey = null
    }

    LaunchedEffect(text, textMode, effectiveAutoSelectAll) {
        if (!effectiveAutoSelectAll) {
            if (textMode != PickResultTextMode.EDIT) {
                textFieldValue = TextFieldValue(text)
                selectedWordIndices = emptySet()
                selectionStart = 0
                selectionEnd = 0
            } else if (text != textFieldValue.text) {
                textFieldValue = TextFieldValue(text)
            }
            autoSelectedKey = null
        } else if (textMode != PickResultTextMode.EDIT && text != textFieldValue.text) {
            // 自动全选时也要把「显示副本」同步到真文字：面板先开、文字后到（扫码 / 延迟 OCR）时，
            // 正文的空判定读的还是旧副本，会一直显示「未识别到文字」（真机：点开编辑后内容才出现）。
            // WORD_TAP / SELECT 下正文不可编辑，直接重建不会覆盖用户输入；正在编辑的同步由下面的
            // EDIT 分支负责（带选区）。
            textFieldValue = TextFieldValue(text)
        }
    }

    LaunchedEffect(
        text,
        textMode,
        effectiveAutoSelectAll,
        wordTapGranularity,
        tokensReadyKey,
        effectiveWordTokens,
    ) {
        val readyForWordTap = textMode != PickResultTextMode.WORD_TAP ||
            tokensReadyKey == (text to wordTapGranularity)
        if (effectiveAutoSelectAll && text.isNotBlank() && readyForWordTap) {
            val currentKey = PickResultAutoSelectKey(
                text = text,
                mode = textMode,
                granularity = wordTapGranularity,
                mergeLinks = wordTapMergeLinks,
            )
            if (autoSelectedKey != currentKey) {
                when (textMode) {
                    PickResultTextMode.WORD_TAP -> {
                        if (effectiveWordTokens.isNotEmpty()) {
                            selectedWordIndices = effectiveWordTokens.indices.toSet()
                            autoSelectedKey = currentKey
                        }
                    }
                    PickResultTextMode.SELECT -> {
                        selectionStart = 0
                        selectionEnd = text.length
                        selectAllRequest++
                        autoSelectedKey = currentKey
                    }
                    PickResultTextMode.EDIT -> {
                        if (autoSelectedKey?.mode != PickResultTextMode.EDIT ||
                            text != textFieldValue.text
                        ) {
                            textFieldValue = TextFieldValue(
                                text = text,
                                selection = TextRange(0, text.length),
                            )
                            autoSelectedKey = currentKey
                        }
                    }
                }
            }
        }
    }

    val allSelected = when (textMode) {
        PickResultTextMode.WORD_TAP -> {
            effectiveWordTokens.isNotEmpty() && selectedWordIndices.size == effectiveWordTokens.size
        }
        PickResultTextMode.SELECT -> {
            val length = text.length
            length > 0 && selectionStart == 0 && selectionEnd == length
        }
        PickResultTextMode.EDIT -> {
            val length = textFieldValue.text.length
            length > 0 &&
                textFieldValue.selection.min == 0 &&
                textFieldValue.selection.max == length
        }
    }

    fun activeText(): String {
        // 计算搬到 [pickResultActiveText]：纯函数才测得了越界夹取（见该文件 KDoc 的事故）。
        return pickResultActiveText(
            mode = textMode,
            text = text,
            wordTokens = effectiveWordTokens,
            selectedWordIndices = selectedWordIndices,
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            fieldText = textFieldValue.text,
            fieldSelectionStart = textFieldValue.selection.min,
            fieldSelectionEnd = textFieldValue.selection.max,
            fieldSelectionCollapsed = textFieldValue.selection.collapsed,
        )
    }

    fun runOnActiveText(action: (String) -> Unit) {
        activeText().takeIf { it.isNotBlank() }?.let(action)
    }

    /** 同 [runOnActiveText]，但把"有没有真的执行"带回来（分享直发失败要回退面板）。 */
    fun runOnActiveTextResult(action: (String) -> Boolean): Boolean =
        activeText().takeIf { it.isNotBlank() }?.let(action) ?: false

    fun hasActiveSelection(): Boolean = when (textMode) {
        PickResultTextMode.WORD_TAP -> selectedWordIndices.isNotEmpty()
        PickResultTextMode.SELECT -> selectionEnd > selectionStart
        PickResultTextMode.EDIT -> !textFieldValue.selection.collapsed
    }

    LaunchedEffect(
        text,
        textMode,
        selectedWordIndices,
        selectionStart,
        selectionEnd,
        textFieldValue,
        effectiveWordTokens,
    ) {
        // 拖选时每个 MOVE 都可能换选中集，而 activeText() 要把选中的几千个词排序后拼成一整段：
        // 逐事件算等于把拼接成本塞进划选热路径。这里做 80ms 尾随防抖 —— 拖选过程中不重算，
        // 停手/松手后再更新一次；此时按钮、复制取到的仍是最终文本。
        delay(80L)
        onActiveTextChange(activeText())
    }

    fun splitWordAt(index: Int) {
        val tokens = currentWordTokens()
        val split = PickResultWordTokenizer.splitTokenAtIndex(
            tokens = tokens,
            index = index,
        )
        if (split != null) {
            HapticHelper.appTick(view, appSettings)
            wordTokenOverride = split.tokens
            selectedWordIndices = PickResultWordTokenizer.mergeSelectionAfterSplitAt(
                splitIndex = index,
                expandedTokenCount = split.tokens.size - tokens.size + 1,
                oldSelected = selectedWordIndices,
                splitCharSelected = split.selectedIndices,
            )
        }
    }

    fun exitEditMode() {
        keyboardController?.hide()
        focusManager.clearFocus()
        selectedWordIndices = emptySet()
        onTextModeChange(PickResultTextMode.WORD_TAP)
        view.post { view.requestFocus() }
    }

    val isEditMode = textMode == PickResultTextMode.EDIT
    val showTopToolbar = showSourceChips || showEditingToolbar || sectionTitle != null

    val bodyScrollState = rememberScrollState()
    var wordTapScrollable by remember { mutableStateOf(false) }
    val isCurrentTextScrollable by remember(
        textMode,
        bodyScrollState.maxValue,
        wordTapScrollable
    ) {
        derivedStateOf<Boolean> {
            if (textMode == PickResultTextMode.WORD_TAP) {
                wordTapScrollable
            } else {
                bodyScrollState.maxValue > 0
            }
        }
    }
    val currentOnTextScrollableChange by rememberUpdatedState(onTextScrollableChange)
    LaunchedEffect(isCurrentTextScrollable) {
        currentOnTextScrollableChange?.invoke(isCurrentTextScrollable)
    }
    val showOcrLoading = ocrLoading &&
        textSource == PickResultTextSource.OCR &&
        text.isBlank() &&
        !showingTranslation
    var openLinkChooserExpanded by remember { mutableStateOf(false) }
    val selectionToolbarActions = remember(
        textMode,
        showSearch,
        translateEnabled,
    ) {
        OverlaySelectionToolbarActions(
            editable = textMode == PickResultTextMode.EDIT,
            showSearch = showSearch,
            showShare = true,
            showTranslate = translateEnabled,
            onCopy = { copied -> onCopy(copied, CopyTrigger.SelectionCopy) },
            onSearch = { query -> onSearch(query) },
            onShare = { value -> onShare(value) },
            onTranslate = { value -> onTranslate(value) },
        )
    }
    val openLinkAction = remember(
        text,
        textMode,
        selectedWordIndices,
        selectionStart,
        selectionEnd,
        textFieldValue,
    ) {
        PickResultUrl.resolveOpenLinkAction(
            fullText = text,
            activeText = activeText(),
            hasSelection = hasActiveSelection(),
        )
    }
    val openLinkChoices = remember(openLinkAction) {
        when (openLinkAction) {
            is PickResultOpenLinkAction.Choose -> openLinkAction.urls
            else -> emptyList()
        }
    }
    var openLinkAppPreview by remember { mutableStateOf<Pair<ImageBitmap?, String?>?>(null) }
    val primaryTargetUrl = remember(openLinkAction) {
        when (openLinkAction) {
            is PickResultOpenLinkAction.Open -> openLinkAction.url
            is PickResultOpenLinkAction.Choose -> openLinkAction.urls.firstOrNull()
            null -> null
        }
    }
    LaunchedEffect(primaryTargetUrl) {
        val target = primaryTargetUrl
        if (target.isNullOrBlank() || resolveLinkAppPreview == null) {
            openLinkAppPreview = null
        } else {
            openLinkAppPreview = resolveLinkAppPreview(target)
        }
    }
    LaunchedEffect(openLinkAction) {
        openLinkChooserExpanded = false
    }
    val actionBar: @Composable () -> Unit = {
        if (showActionBar) {
            val actionBarContent: @Composable () -> Unit = {
                PickResultTextActionBar(
                    enabled = text.isNotBlank() || barcodeResults.isNotEmpty(),
                    speaking = PickResultTts.isSpeaking,
                    onSpeakToggle = { PickResultTts.toggle(ttsContext, text) },
                    translateEnabled = translateEnabled,
                    translateSelected = showingTranslation,
                    showSearch = showSearch,
                    searchSelected = searchSelected,
                    searchQuickLaunch = searchQuickLaunch,
                    showOpenLink = openLinkAction != null,
                    openLinkChooserExpanded = openLinkChooserExpanded,
                    openLinkChoices = openLinkChoices,
                    openLinkAppIcon = openLinkAppPreview?.first,
                    openLinkAppLabel = openLinkAppPreview?.second,
                    onSearch = { runOnActiveText(onSearch) },
                    onOpenLink = {
                        when (val action = openLinkAction) {
                            is PickResultOpenLinkAction.Open -> {
                                com.slideindex.app.overlay.panels.PanelRuntimeHooks.rememberSearchQuery?.invoke(appContext, action.url)
                                com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrl?.invoke(appContext, action.url, appSettings)
                            }
                            is PickResultOpenLinkAction.Choose -> {
                                openLinkChooserExpanded = true
                            }
                            null -> Unit
                        }
                    },
                    onOpenLinkLongClick = {
                        primaryTargetUrl?.let { url ->
                            com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrlWithLongPress?.invoke(appContext, url, appSettings, true)
                        }
                    },
                    onOpenLinkChoice = { url ->
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks.rememberSearchQuery?.invoke(appContext, url)
                        com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrl?.invoke(appContext, url, appSettings)
                    },
                    onDismissOpenLinkChooser = { openLinkChooserExpanded = false },
                    onShare = { runOnActiveText(onShare) },
                    onShareToDefault = onShareToDefault?.let { direct ->
                        { runOnActiveTextResult(direct) }
                    },
                    onStartDrag = onStartDrag?.let { drag -> { runOnActiveText(drag) } },
                    onProcessText = onProcessText?.let { action ->
                        { target -> runOnActiveText { text -> action(text, target) } }
                    },
                    copyButtonPosition = appSettings.floatBallPickCopyButtonPosition,
                    iconBarEnabled = appSettings.floatBallPickIconBarEnabled,
                    iconBarOrder = appSettings.floatBallPickTextBarOrder,
                    iconBarHidden = appSettings.floatBallPickTextBarHidden,
                    onCopyClick = { runOnActiveText { onCopy(it, CopyTrigger.Click) } },
                    onCopyLongPress = { runOnActiveText { onCopy(it, CopyTrigger.LongPress) } },
                    onTranslate = { runOnActiveText(onTranslate) },
                    onTranslateLongClick = onTranslateLongClick,
                    onPinToScreen = onPinToScreen,
                    onStash = onStash,
                    onGenerateQr = if (text.isNotBlank()) {
                        onGenerateQr?.let { action -> { runOnActiveText(action) } }
                    } else {
                        null
                    },
                    onTrimSpaces = { onRemoveSpaces(text, false) },
                    hasImageContent = hasImageContent,
                    onImageSearch = onImageSearch,
                    onSaveScreenshot = onSaveScreenshot,
                    onShareScreenshot = onShareScreenshot,
                    bottomPadding = actionBarBottomPadding,
                    lightweightDrag = actionBarDragActive,
                )
            }
            if (pinActionBarOutside) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = PickResultTextActionBarReservedHeight +
                                PickResultTextBodyActionBarSpacing,
                        )
                        .pickResultLinkedVerticalDrag(
                            onDragDelta = onActionBarDragDelta,
                            onDragEnd = onSearchDragEnd,
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    actionBarContent()
                }
            } else {
                actionBarContent()
            }
        }
    }

    val selectionScope = rememberCoroutineScope()
    val selectionMotion = remember(text, textMode, textSource) { PickSelectionMotion(selectionScope) }
    fun toggleAll() {
        if (text.isBlank() || (textMode == PickResultTextMode.WORD_TAP && effectiveWordTokens.isEmpty())) return
        selectionMotion.start(!allSelected, selectedWordIndices)
        when (textMode) {
            PickResultTextMode.WORD_TAP -> {
                selectedWordIndices = if (allSelected) {
                    emptySet()
                } else {
                    effectiveWordTokens.indices.toSet()
                }
            }
            PickResultTextMode.SELECT -> {
                val length = text.length
                if (allSelected) {
                    deselectAllRequest++
                    selectionStart = 0
                    selectionEnd = 0
                } else {
                    selectAllRequest++
                    selectionStart = 0
                    selectionEnd = length
                }
            }
            PickResultTextMode.EDIT -> {
                textFieldValue = if (allSelected) {
                    textFieldValue.copy(
                        selection = TextRange(textFieldValue.text.length),
                    )
                } else {
                    textFieldValue.copy(
                        selection = TextRange(0, textFieldValue.text.length),
                    )
                }
            }
        }
    }

    Column(
        modifier = if (expandTextBlock && pinActionBarOutside) {
            modifier.fillMaxSize()
        } else {
            modifier
        },
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (showTopToolbar) {
            if (auxiliaryDragEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = PickResultTextSectionToolbarReservedHeight +
                                PickResultTextToolbarBodySpacing,
                        )
                        .pickResultLinkedVerticalDrag(
                            onDragDelta = onToolbarDragDelta,
                            onDragEnd = onDragEnd,
                        ),
                    verticalArrangement = Arrangement.Center,
                ) {
                    PickResultTextToolbar(
                        textMode = textMode,
                        allSelected = allSelected,
                        activeSource = textSource,
                        ocrAvailable = ocrAvailable,
                        forceOcrChip = forceOcrChip,
                        ocrLoading = ocrLoading,
                        a11yAvailable = a11yAvailable,
                        barcodeResults = barcodeResults,
                        showSourceChips = showSourceChips,
                        sourceChipStyle = sourceChipStyle,
                        showEditingToolbar = showEditingToolbar,
                        sectionTitle = sectionTitle,
                        onSourceChange = onTextSourceChange,
                        onWordTapGranularityToggle = toggleWordTapGranularity,
                    onEditToggle = {
                            if (textMode == PickResultTextMode.EDIT) {
                                exitEditMode()
                            } else {
                                selectedWordIndices = emptySet()
                                onTextModeChange(PickResultTextMode.EDIT)
                            }
                        },
                        onWordSelectToggle = {
                            val next = if (textMode == PickResultTextMode.WORD_TAP) {
                                PickResultTextMode.SELECT
                            } else {
                                PickResultTextMode.WORD_TAP
                            }
                            if (next == PickResultTextMode.WORD_TAP) {
                                selectedWordIndices = emptySet()
                            }
                            onTextModeChange(next)
                        },
                        onTrimSpaces = { onRemoveSpaces(text, false) },
                        onRemoveAllSpaces = { onRemoveSpaces(text, true) },
                        onSelectAll = ::toggleAll,
                    )
                    Spacer(modifier = Modifier.height(PickResultTextToolbarBodySpacing))
                }
            } else {
                Box(
                    modifier = Modifier.padding(bottom = PickResultTextToolbarBodySpacing),
                ) {
                    PickResultTextToolbar(
                        textMode = textMode,
                        allSelected = allSelected,
                        activeSource = textSource,
                        ocrAvailable = ocrAvailable,
                        forceOcrChip = forceOcrChip,
                        ocrLoading = ocrLoading,
                        a11yAvailable = a11yAvailable,
                        barcodeResults = barcodeResults,
                        showSourceChips = showSourceChips,
                        sourceChipStyle = sourceChipStyle,
                        showEditingToolbar = showEditingToolbar,
                        sectionTitle = sectionTitle,
                        onSourceChange = onTextSourceChange,
                        onEditToggle = {
                            if (textMode == PickResultTextMode.EDIT) {
                                exitEditMode()
                            } else {
                                selectedWordIndices = emptySet()
                                onTextModeChange(PickResultTextMode.EDIT)
                            }
                        },
                        onWordSelectToggle = {
                            val next = if (textMode == PickResultTextMode.WORD_TAP) {
                                PickResultTextMode.SELECT
                            } else {
                                PickResultTextMode.WORD_TAP
                            }
                            if (next == PickResultTextMode.WORD_TAP) {
                                selectedWordIndices = emptySet()
                            }
                            onTextModeChange(next)
                        },
                        onTrimSpaces = { onRemoveSpaces(text, false) },
                        onRemoveAllSpaces = { onRemoveSpaces(text, true) },
                        onSelectAll = ::toggleAll,
                    )
                }
            }
        }
        if (pinActionBarOutside) {
            val maxBodyHeight = bodyMaxHeight ?: pickResultMaxTextHeight(textSizeSp)
            val bodyScrollEnabled = textMode != PickResultTextMode.WORD_TAP
            val fillTextBlock = expandTextBlock
            val exitingEdit = fillTextBlock && !isEditMode
            val bodyLimitPx = with(LocalDensity.current) { maxBodyHeight.roundToPx() }
            // 无障碍结果可能在首帧前已经到达，按取词会话初始化，避免切来源或编辑时重播。
            val reveal = remember(revealToken) {
                Animatable(if (revealToken != null || showOcrLoading) 0f else 1f)
            }
            var hadSpinner by remember(revealToken) { mutableStateOf(showOcrLoading) }
            val readyToReveal = text.isNotBlank() && textFieldValue.text == text &&
                (textMode != PickResultTextMode.WORD_TAP || effectiveWordTokens.isNotEmpty())
            val skipReveal = isEditMode || translateLoading || showingTranslation ||
                textSource == PickResultTextSource.BARCODE
            LaunchedEffect(reveal, readyToReveal, skipReveal, reserveLoadingHeight) {
                if (reserveLoadingHeight && !readyToReveal) hadSpinner = true
                if (readyToReveal || skipReveal) onInitialTextReady?.invoke()
            }
            LaunchedEffect(reveal, showOcrLoading, readyToReveal, skipReveal, panelRevealed) {
                when {
                    showOcrLoading -> {
                        hadSpinner = true
                        reveal.snapTo(0f)
                    }
                    skipReveal || text.isBlank() -> {
                        hadSpinner = false
                        reveal.snapTo(1f)
                    }
                    panelRevealed && readyToReveal && reveal.value < 1f -> {
                        com.slideindex.app.diagnostic.EdgeDiag.log(
                            "pickTextReveal", "start source=$textSource token=$revealToken spinner=$hadSpinner"
                        )
                        reveal.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(720, easing = CubicBezierEasing(0.22f, 0.42f, 0.32f, 1f))
                        )
                        hadSpinner = false
                        com.slideindex.app.diagnostic.EdgeDiag.log(
                            "pickTextReveal", "end source=$textSource token=$revealToken"
                        )
                    }
                }
            }
            val revealProgress = reveal.value
            val sweepColor = MaterialTheme.colorScheme.primary
            val bodyContent: @Composable (expandToFill: Boolean, constrainedHeight: Dp) -> Unit =
                { expandToFill, constrainedHeight ->
                when {
                    translateLoading -> {
                        PickResultTranslateLoadingBody()
                    }
                    else -> {
                        val sourceSnapshots = remember {
                            mutableStateMapOf<PickResultTextSource, Pair<TextFieldValue, List<String>>>()
                        }
                        if (effectiveWordTokens.isNotEmpty() || textFieldValue.text.isBlank()) {
                            sourceSnapshots[textSource] = textFieldValue to effectiveWordTokens
                        }
                        Crossfade(
                            targetState = textSource,
                            animationSpec = tween(durationMillis = 150),
                            label = "pick-text-source-fade",
                        ) { targetSource ->
                            val isActiveLayer = targetSource == textSource
                            val snapshot = sourceSnapshots[targetSource]
                            val layerFieldValue = if (isActiveLayer) {
                                textFieldValue
                            } else {
                                snapshot?.first ?: textFieldValue
                            }
                            val layerTokens = if (isActiveLayer) {
                                effectiveWordTokens
                            } else {
                                snapshot?.second ?: emptyList()
                            }
                            PickResultTextBody(
                                selectionMotion = selectionMotion.takeIf { isActiveLayer },
                                textMode = textMode,
                                textFieldValue = layerFieldValue,
                                wordTokens = layerTokens,
                                selectedWordIndices = if (isActiveLayer) selectedWordIndices else emptySet(),
                                selectAllRequest = if (isActiveLayer) selectAllRequest else 0,
                                deselectAllRequest = if (isActiveLayer) deselectAllRequest else 0,
                                textSizeSp = textSizeSp,
                                bodyMaxHeight = if (fillTextBlock && !exitingEdit) constrainedHeight else maxBodyHeight,
                                expandToFill = expandToFill,
                                useInternalScroll = true,
                                autoSelectAll = if (isActiveLayer) effectiveAutoSelectAll else false,
                                hapticEnabled = appSettings.floatBallPickHapticEnabled,
                                onTextFieldValueChange = { updated ->
                                    if (isActiveLayer) {
                                        textFieldValue = updated
                                        onTextChange(updated.text)
                                    }
                                },
                                onSelectionChanged = { start, end ->
                                    if (isActiveLayer) {
                                        selectionStart = start
                                        selectionEnd = end
                                    }
                                },
                                onWordSelectionChange = {
                                    if (isActiveLayer) {
                                        selectionMotion.cancel()
                                        selectedWordIndices = it
                                    }
                                },
                                onWordLongPress = { idx ->
                                    if (isActiveLayer) splitWordAt(idx)
                                },
                                wordTapChipFree = wordTapGranularity ==
                                    com.slideindex.app.settings.PickResultWordTapGranularity.CHARACTER,
                                onZoomText = onZoomText,
                                onExitEditMode = ::exitEditMode,
                                selectionToolbarActions = selectionToolbarActions.takeIf {
                                    isActiveLayer && textMode != PickResultTextMode.SELECT
                                },
                                onWordTapScrollableChange = {
                                    if (isActiveLayer) wordTapScrollable = it
                                },
                            )
                        }
                    }
                }
            }
            // 无障碍 → OCR 切换时正文会被清空：保持切换前的正文视口高度，面板不先缩小，结果到了再展开。
            var heldBodyHeightPx by remember(sessionToken) { mutableIntStateOf(0) }
            val heldBodyHeight = with(LocalDensity.current) {
                if (showOcrLoading && heldBodyHeightPx > 0) {
                    heldBodyHeightPx.toDp().coerceAtMost(maxBodyHeight)
                } else {
                    0.dp
                }
            }
            val reserveBody = reserveLoadingHeight && !readyToReveal
            val loadingMinHeight = when {
                reserveBody -> maxBodyHeight
                showOcrLoading -> maxOf(40.dp, heldBodyHeight)
                else -> 40.dp
            }
            val showLoadingOverlay = showOcrLoading || reserveBody ||
                (hadSpinner && revealProgress < 0.32f)
            // 模式切换时保留同一处正文和滚动状态，让内部 Crossfade 连续运行。
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (fillTextBlock) {
                            Modifier.weight(1f)
                        } else {
                            Modifier
                                .heightIn(
                                    min = if (showOcrLoading || reserveBody) loadingMinHeight else 40.dp,
                                    max = maxBodyHeight
                                )
                                .onSizeChanged {
                                    com.slideindex.app.diagnostic.EdgeDiag.log(
                                        "pickBodyMeasure", "browse viewport=${it.height} limit=$bodyLimitPx mode=$textMode"
                                    )
                                }
                                .then(
                                    if (syncBodyWithCollapse || (onInitialTextReady != null && !panelRevealed)) Modifier
                                    else Modifier.animateContentSize(animationSpec = tween(durationMillis = 200))
                                )
                                .onSizeChanged {
                                    if (!showOcrLoading) heldBodyHeightPx = it.height
                                    onBrowseBodyHeight(it.height)
                                }
                        }
                    ),
            ) {
                val availableHeight = maxHeight
                val slotHeightPx = constraints.maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            when {
                                exitingEdit -> Modifier
                                    .heightIn(min = 40.dp, max = maxBodyHeight)
                                    .clipToBounds()
                                    // 退出编辑时不能拿固定布局里被压缩的视口高度当正文自然高度；
                                    // 放开高度上限多量一次，外层仍按约束裁剪，只用于取真实高度。
                                    .wrapContentHeight(Alignment.Top, unbounded = true)
                                    .onSizeChanged {
                                        com.slideindex.app.diagnostic.EdgeDiag.log(
                                            "pickBodyMeasure",
                                            "exit viewport=${it.height} slot=$slotHeightPx limit=$bodyLimitPx mode=$textMode"
                                        )
                                        onBrowseBodyHeight(it.height)
                                    }
                                fillTextBlock -> Modifier.fillMaxHeight()
                                else -> Modifier
                            }
                        )
                        .then(
                            if (bodyScrollEnabled) {
                                Modifier.verticalScroll(bodyScrollState)
                            } else {
                                Modifier
                            },
                        )
                        .onSizeChanged {
                            com.slideindex.app.diagnostic.EdgeDiag.log(
                                "pickBodyMeasure",
                                "content=${it.height} slot=$slotHeightPx limit=$bodyLimitPx mode=$textMode exit=$exitingEdit"
                            )
                        },
                ) {
                    // 退出时外框仍按剩余空间分配视口，点词正文必须按实际内容测量。
                    // 加载占位要铺满保留下来的正文视口，才能让转圈在正文区正中而不是贴在顶部。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                when {
                                    !showLoadingOverlay -> Modifier
                                    fillTextBlock -> Modifier.fillMaxHeight()
                                    else -> Modifier.heightIn(min = loadingMinHeight)
                                }
                            )
                    ) {
                        if (!showOcrLoading) {
                            val revealModifier = if (revealProgress < 1f) {
                                Modifier.revealPickedText(revealProgress, sweepColor)
                            } else {
                                Modifier
                            }
                            Box(revealModifier.fillMaxWidth()) {
                                bodyContent(fillTextBlock && !exitingEdit && !bodyScrollEnabled, availableHeight)
                            }
                        }
                        if (showOcrLoading || (hadSpinner && revealProgress < 0.32f) ||
                            (reserveLoadingHeight && !readyToReveal)
                        ) {
                            PickResultOcrLoadingBody(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .then(
                                        if (showOcrLoading) Modifier
                                        else Modifier.graphicsLayer {
                                            alpha = (1f - revealProgress / 0.32f).coerceIn(0f, 1f)
                                        }
                                    ),
                                showBackgroundAction = showOcrLoading && showBackgroundOcrAction,
                                onBackgroundProcess = onBackgroundOcr,
                            )
                        }
                    }
                }
            }
            actionBar()
        } else {
            when {
                showOcrLoading -> {
                    PickResultOcrLoadingBody(
                        showBackgroundAction = showBackgroundOcrAction,
                        onBackgroundProcess = onBackgroundOcr,
                    )
                }
                translateLoading -> {
                    PickResultTranslateLoadingBody()
                }
                else -> {
                    PickResultTextBody(
                    selectionMotion = selectionMotion,
                    textMode = textMode,
                    textFieldValue = textFieldValue,
                    wordTokens = effectiveWordTokens,
                    selectedWordIndices = selectedWordIndices,
                    selectAllRequest = selectAllRequest,
                    deselectAllRequest = deselectAllRequest,
                    textSizeSp = textSizeSp,
                    bodyMaxHeight = bodyMaxHeight,
                    useInternalScroll = true,
                    autoSelectAll = effectiveAutoSelectAll,
                    hapticEnabled = appSettings.floatBallPickHapticEnabled,
                    onTextFieldValueChange = { updated ->
                        textFieldValue = updated
                        onTextChange(updated.text)
                    },
                    onSelectionChanged = { start, end ->
                        selectionStart = start
                        selectionEnd = end
                    },
                    onWordSelectionChange = {
                        selectionMotion.cancel()
                        selectedWordIndices = it
                    },
                    onWordLongPress = ::splitWordAt,
                    wordTapChipFree = wordTapGranularity ==
                        com.slideindex.app.settings.PickResultWordTapGranularity.CHARACTER,
                    onZoomText = onZoomText,
                    onExitEditMode = ::exitEditMode,
                    selectionToolbarActions = selectionToolbarActions.takeIf {
                        textMode != PickResultTextMode.SELECT
                    },
                    onWordTapScrollableChange = { wordTapScrollable = it },
                )
                }
            }
            actionBar()
        }
    }
}

// 文字一次排版，渐变只作用于正文图层，避免遮罩擦掉面板的玻璃背景。
private fun Modifier.revealPickedText(progress: Float, sweepColor: Color): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            if (progress <= 0f || size.height <= 0f) return@drawWithContent
            drawContent()
            val feather = minOf(52.dp.toPx(), size.height * 0.45f)
            val edge = (size.height + feather) * progress
            val start = edge - feather
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = start,
                    endY = edge,
                ),
                blendMode = BlendMode.DstIn,
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, sweepColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = start - feather,
                    endY = edge,
                ),
                blendMode = BlendMode.SrcAtop,
            )
        }

@Composable
fun PickResultTextToolbar(
    textMode: PickResultTextMode,
    allSelected: Boolean,
    activeSource: PickResultTextSource,
    ocrAvailable: Boolean,
    /** 屏幕取词：OCR 不可用时也保留这颗芯片（置灰），避免左上角空出一块。 */
    forceOcrChip: Boolean = false,
    ocrLoading: Boolean = false,
    a11yAvailable: Boolean = true,
    barcodeResults: List<BarcodeScanResult> = emptyList(),
    showSourceChips: Boolean = true,
    /** 来源芯片外观：PILL = 胶囊底 + 选中铺主色；PLAIN = 去底板、选中只换色。 */
    sourceChipStyle: com.slideindex.app.settings.PickResultSourceChipStyle =
        com.slideindex.app.settings.PickResultSourceChipStyle.PILL,
    showEditingToolbar: Boolean = true,
    sectionTitle: String? = null,
    onSourceChange: (PickResultTextSource) -> Unit,
    onEditToggle: () -> Unit,
    onWordSelectToggle: () -> Unit,
    /** 长按「点词」按钮切换点词粒度（分词 / 按字）。 */
    onWordTapGranularityToggle: () -> Unit = {},
    onTrimSpaces: () -> Unit,
    onRemoveAllSpaces: () -> Unit,
    onSelectAll: () -> Unit,
) {
    val selectAllText = if (allSelected) {
        stringResource(R.string.float_ball_action_deselect_all)
    } else {
        stringResource(R.string.float_ball_action_select_all)
    }
    val isDark = LocalAppDarkTheme.current
    val microBg = if (isDark) androidx.compose.ui.graphics.Color(0x28FFFFFF) else androidx.compose.ui.graphics.Color(0x14000000)
    val microBorder = if (isDark) androidx.compose.ui.graphics.Color(0x1EFFFFFF) else androidx.compose.ui.graphics.Color(0x10000000)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left side: Section title or Multi-source micro tags
        val showA11yChip = a11yAvailable
        // 屏幕取词（点词/截图）时 OCR 这颗常驻：识别开关没开或模型没装就置灰，而不是整颗消失。
        // 其余入口（分享图片、剪贴板/收纳等）仍按可用性出现。
        val showOcrChip = ocrAvailable || ocrLoading || forceOcrChip
        val showBarcodeChip = barcodeResults.isNotEmpty()
        val visibleSourceCount = (if (showA11yChip) 1 else 0) + (if (showOcrChip) 1 else 0) + (if (showBarcodeChip) 1 else 0)
        // 1 颗也要画：以前要求 ≥2 才画整行，导致只有无障碍（纯文本）或只有 OCR（纯图片）时左上角空着。
        val hasVisibleSources = showSourceChips && visibleSourceCount > 0

        if (sectionTitle != null) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (hasVisibleSources) {
            val isPlain = sourceChipStyle ==
                com.slideindex.app.settings.PickResultSourceChipStyle.PLAIN
            val sourceRowChrome = if (!isPlain) {
                Modifier
                    .background(color = microBg, shape = RoundedCornerShape(18.dp))
                    .border(0.5.dp, microBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 4.dp)
            } else {
                Modifier.padding(horizontal = 4.dp)
            }
            val chipBounds = remember { mutableStateMapOf<PickResultTextSource, Pair<Float, Float>>() }
            val activeBounds = chipBounds[activeSource]
            val indicatorReady = activeBounds != null
            val indicatorX by animateFloatAsState(
                targetValue = activeBounds?.first ?: 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "pick-source-indicator-x",
            )
            val indicatorW by animateFloatAsState(
                targetValue = activeBounds?.second ?: 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "pick-source-indicator-w",
            )
            val primaryColor = MaterialTheme.colorScheme.primary
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .then(sourceRowChrome)
                    .drawBehind {
                        if (indicatorReady && indicatorW > 0f) {
                            if (isPlain) {
                                val insetPx = 8.dp.toPx()
                                val uw = (indicatorW - insetPx * 2f).coerceAtLeast(10.dp.toPx())
                                val uh = 2.5.dp.toPx()
                                drawRoundRect(
                                    color = primaryColor,
                                    topLeft = Offset(
                                        indicatorX + insetPx,
                                        size.height - uh - 3.dp.toPx(),
                                    ),
                                    size = Size(uw, uh),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                                    style = Fill,
                                )
                            } else {
                                val pillH = 28.dp.toPx()
                                drawRoundRect(
                                    color = primaryColor,
                                    topLeft = Offset(indicatorX, (size.height - pillH) / 2f),
                                    size = Size(indicatorW, pillH),
                                    cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                                    style = Fill,
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (showA11yChip) {
                        PickResultSourceChip(
                            label = stringResource(R.string.float_ball_pick_source_a11y),
                            selected = activeSource == PickResultTextSource.A11Y,
                            // 以前写死 true：单颗来源时这颗不会出现所以看不出来，常驻后必须跟随可用性置灰。
                            enabled = a11yAvailable,
                            compact = true,
                            plain = isPlain,
                            drawOwnBackground = !indicatorReady,
                            modifier = Modifier.onPlaced { coords ->
                                chipBounds[PickResultTextSource.A11Y] =
                                    coords.positionInParent().x to coords.size.width.toFloat()
                            },
                            onClick = { onSourceChange(PickResultTextSource.A11Y) },
                        )
                    }
                    if (showOcrChip) {
                        PickResultSourceChip(
                            label = stringResource(R.string.float_ball_pick_source_ocr),
                            selected = activeSource == PickResultTextSource.OCR,
                            enabled = ocrAvailable || ocrLoading,
                            compact = true,
                            plain = isPlain,
                            drawOwnBackground = !indicatorReady,
                            modifier = Modifier.onPlaced { coords ->
                                chipBounds[PickResultTextSource.OCR] =
                                    coords.positionInParent().x to coords.size.width.toFloat()
                            },
                            onClick = {
                                if (ocrAvailable || ocrLoading) onSourceChange(PickResultTextSource.OCR)
                            },
                        )
                    }
                    if (showBarcodeChip) {
                        PickResultSourceChip(
                            label = stringResource(R.string.float_ball_pick_source_barcode),
                            selected = activeSource == PickResultTextSource.BARCODE,
                            enabled = true,
                            compact = true,
                            plain = isPlain,
                            drawOwnBackground = !indicatorReady,
                            modifier = Modifier.onPlaced { coords ->
                                chipBounds[PickResultTextSource.BARCODE] =
                                    coords.positionInParent().x to coords.size.width.toFloat()
                            },
                            onClick = { onSourceChange(PickResultTextSource.BARCODE) },
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.width(4.dp))
        }

        // Right side: Micro controls (Edit, SelectAll, Word-tap, TrimSpaces in pure icons)
        if (showEditingToolbar) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .background(color = microBg, shape = RoundedCornerShape(18.dp))
                    .border(0.5.dp, microBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 1. Edit mode toggle icon (✏️)
                PickResultTitleIcon(
                    icon = Icons.Outlined.Edit,
                    selected = textMode == PickResultTextMode.EDIT,
                    contentDescription = stringResource(R.string.float_ball_action_edit),
                    onClick = onEditToggle,
                )

                // 2. Select All / Deselect All icon (做法一：全选线框，全选中切取消且变亮蓝)
                PickResultTitleIcon(
                    icon = if (allSelected) Icons.Outlined.Deselect else Icons.Outlined.SelectAll,
                    animateIcon = true,
                    selected = allSelected,
                    contentDescription = selectAllText,
                    onClick = onSelectAll,
                )

                // 3. Word tap / Select mode icon (▦)
                PickResultTitleIcon(
                    icon = Icons.Outlined.ViewModule,
                    selected = textMode == PickResultTextMode.WORD_TAP,
                    contentDescription = stringResource(R.string.float_ball_action_word_select),
                    onClick = onWordSelectToggle,
                    onLongClick = onWordTapGranularityToggle,
                )

                // 4. Trim / Remove all spaces icon (><)
                PickResultTitleIcon(
                    icon = Icons.Outlined.UnfoldLess,
                    selected = false,
                    contentDescription = stringResource(R.string.float_ball_action_trim_spaces),
                    modifier = Modifier.rotate(90f),
                    onClick = onTrimSpaces,
                    onLongClick = onRemoveAllSpaces,
                )
            }
        }
    }
}

@Composable
private fun PickResultSourceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    compact: Boolean = false,
    /** 极简：不铺胶囊底，选中态只换文字颜色/字重。 */
    plain: Boolean = false,
    drawOwnBackground: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val targetBackground = when {
        !enabled || plain || !drawOwnBackground -> androidx.compose.ui.graphics.Color.Transparent
        selected -> colors.primary
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    val targetContentColor = when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
        selected -> if (plain) colors.primary else colors.onPrimary
        else -> colors.onSurfaceVariant
    }
    val background by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(durationMillis = 140),
        label = "pick-source-chip-bg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = 140),
        label = "pick-source-chip-fg",
    )
    val chipStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 13.sp,
        fontWeight = if (plain && selected) {
            androidx.compose.ui.text.font.FontWeight.SemiBold
        } else {
            androidx.compose.ui.text.font.FontWeight.Medium
        },
    )
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val chipModifier = modifier
        .height(28.dp)
        .clip(shape)
        .background(background)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
        .padding(horizontal = 11.dp)

    Box(
        modifier = chipModifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = chipStyle,
            color = contentColor,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PickResultTitleIcon(
    animateIcon: Boolean = false,
    icon: ImageVector,
    selected: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val targetTint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 140),
        label = "pick-title-icon-tint",
    )
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (animateIcon) {
            val progress by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = tween(if (selected) 240 else 180),
                label = "pick-select-all-icon",
            )
            Icon(
                imageVector = Icons.Outlined.SelectAll,
                contentDescription = if (selected) null else contentDescription,
                tint = tint,
                modifier = modifier.size(18.dp).graphicsLayer {
                    alpha = 1f - progress
                    scaleX = 1f - progress * 0.16f
                    scaleY = scaleX
                },
            )
            Icon(
                imageVector = Icons.Outlined.Deselect,
                contentDescription = if (selected) contentDescription else null,
                tint = tint,
                modifier = modifier.size(18.dp).graphicsLayer {
                    alpha = progress
                    scaleX = 0.84f + progress * 0.16f
                    scaleY = scaleX
                },
            )
        } else {
            Icon(icon, contentDescription, modifier.size(18.dp), tint = tint)
        }
    }
}

@Composable
fun PickResultOcrLoadingBody(
    modifier: Modifier = Modifier,
    showBackgroundAction: Boolean = false,
    onBackgroundProcess: () -> Unit = {},
) {
    val isDark = com.slideindex.app.ui.theme.LocalAppDarkTheme.current
    // 与链接雷达短链解析胶囊同款的 Miuix 灰色轨道加载点，居中放在正文区。
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
            modifier = Modifier.size(32.dp),
            color = if (isDark) Color(0xFFBDBDBD) else Color(0xFF6F6F6F),
            size = 32.dp,
            strokeWidth = 3.dp,
            orbitingDotSize = 3.dp,
        )
        if (showBackgroundAction) {
            TextButton(onClick = onBackgroundProcess) {
                Text(stringResource(R.string.share_image_ocr_background_action))
            }
        }
    }
}

@Composable
fun PickResultTranslateLoadingBody(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = stringResource(R.string.float_ball_translating),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 选区立即生效，整段正文只共用一个高亮进度。连续点击从当前进度反向播放。 */
internal class PickSelectionMotion(private val scope: CoroutineScope) {
    private val progress = Animatable(0f)
    private var job: Job? = null
    var active by mutableStateOf(false)
        private set
    var selecting by mutableStateOf(false)
        private set
    var previousWords by mutableStateOf(emptySet<Int>())
        private set
    val fraction: Float get() = progress.value

    fun start(select: Boolean, words: Set<Int>) {
        val reversing = active && selecting != select
        job?.cancel()
        if (!reversing) previousWords = if (select) words else emptySet()
        selecting = select
        active = true
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (!reversing) progress.snapTo(if (select) 0f else 1f)
            progress.animateTo(if (select) 1f else 0f, tween(if (select) 240 else 180))
            active = false
            previousWords = emptySet()
        }
    }

    fun cancel() {
        job?.cancel()
        active = false
        previousWords = emptySet()
    }
}

// 取消全选时原生选区已经折叠，短暂保留布局的高亮路径，手柄和光标继续由输入框管理。
@Composable
private fun AnimatedSelectionField(
    motion: PickSelectionMotion?,
    toolbar: OverlaySelectionToolbarState,
    content: @Composable (Modifier) -> Unit,
) {
    val colors = LocalTextSelectionColors.current
    val active = motion != null && motion.active
    val highlight = if (active && motion != null) Modifier.drawWithCache {
        val layout = toolbar.textLayoutResult
        val path = layout?.getPathForRange(0, layout.layoutInput.text.length)
        onDrawBehind {
            if (path != null) drawPath(path, colors.backgroundColor, alpha = motion.fraction)
        }
    } else Modifier
    CompositionLocalProvider(
        LocalTextSelectionColors provides if (active) {
            TextSelectionColors(colors.handleColor, Color.Transparent)
        } else colors
    ) {
        content(highlight)
    }
}

@Composable
internal fun PickResultTextBody(
    selectionMotion: PickSelectionMotion?,
    textMode: PickResultTextMode,
    textFieldValue: TextFieldValue,
    wordTokens: List<String>,
    selectedWordIndices: Set<Int>,
    selectAllRequest: Int,
    deselectAllRequest: Int,
    textSizeSp: Float,
    bodyMaxHeight: Dp? = null,
    expandToFill: Boolean = false,
    useInternalScroll: Boolean = true,
    autoSelectAll: Boolean = false,
    onTextFieldValueChange: (TextFieldValue) -> Unit,
    onSelectionChanged: (start: Int, end: Int) -> Unit,
    onWordSelectionChange: (Set<Int>) -> Unit,
    onWordLongPress: (Int) -> Unit,
    wordTapChipFree: Boolean = false,
    onZoomText: ((Boolean) -> Unit)? = null,
    onExitEditMode: (() -> Unit)? = null,
    selectionToolbarActions: OverlaySelectionToolbarActions? = null,
    hapticEnabled: Boolean = true,
    onWordTapScrollableChange: ((Boolean) -> Unit)? = null,
) {
    val bodyTextSize = textSizeSp.sp
    val editLineHeight = (textSizeSp * 22f / 15f).sp
    val defaultMaxHeight = pickResultMaxTextHeight(textSizeSp)
    val effectiveMaxHeight = bodyMaxHeight?.let { allocated ->
        (allocated - PickResultTextBodyVerticalPadding).coerceAtLeast(0.dp)
    } ?: defaultMaxHeight
    val scrollState = rememberScrollState()
    val currentOnZoomText by rememberUpdatedState(onZoomText)
    val currentOnExitEditMode by rememberUpdatedState(onExitEditMode)
    val appContext = LocalContext.current
    val density = LocalDensity.current
    val viewportHeightPx = with(density) { effectiveMaxHeight.roundToPx().toFloat() }
    val paddedModifier = Modifier
        .fillMaxWidth()
        .onSizeChanged {
            com.slideindex.app.diagnostic.EdgeDiag.log(
                "pickBodyMeasure", "text=${it.height} mode=$textMode max=$bodyMaxHeight fill=$expandToFill"
            )
        }
        .then(
            when {
                expandToFill -> Modifier.fillMaxHeight()
                bodyMaxHeight != null -> Modifier.heightIn(max = bodyMaxHeight)
                else -> Modifier
            },
        )
        .padding(
            start = 4.dp,
            end = 4.dp,
            top = 4.dp,
            bottom = 4.dp,
        )
        .pointerInput(textMode) {
            if (textMode == PickResultTextMode.EDIT || textMode == PickResultTextMode.SELECT) {
                return@pointerInput
            }
            var cumulativeZoom = 1f
            awaitEachGesture {
                var pastTouchSlop = false
                val touchSlop = viewConfiguration.touchSlop

                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    val canceled = event.changes.any { it.isConsumed }
                    val pressedPointers = event.changes.filter { it.pressed }
                    // 仅当至少 2 根手指按下时才判定双指缩放，单指滑动彻底放行给外层 HorizontalPager 或滚动容器
                    if (!canceled && pressedPointers.size >= 2) {
                        val zoomChange = event.calculateZoom()
                        if (!pastTouchSlop) {
                            cumulativeZoom *= zoomChange
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            val zoomMotion = kotlin.math.abs(1f - cumulativeZoom) * centroidSize
                            if (zoomMotion > touchSlop) {
                                pastTouchSlop = true
                            }
                        }
                        if (pastTouchSlop) {
                            if (zoomChange != 1f) {
                                cumulativeZoom *= zoomChange
                                when {
                                    cumulativeZoom > 1.2f -> {
                                        currentOnZoomText?.invoke(true)
                                        cumulativeZoom = 1f
                                    }
                                    cumulativeZoom < 0.8f -> {
                                        currentOnZoomText?.invoke(false)
                                        cumulativeZoom = 1f
                                    }
                                }
                            }
                            event.changes.forEach {
                                if (it.positionChanged()) {
                                    it.consume()
                                }
                            }
                        }
                    }
                } while (!canceled && event.changes.any { it.pressed })
            }
        }

    if (textFieldValue.text.isBlank() && textMode != PickResultTextMode.EDIT) {
        Text(
            text = stringResource(R.string.float_ball_text_not_found),
            modifier = paddedModifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val selectMorphGeometry = remember { SelectMorphGeometry() }
    val wordTapMorph = animateFloatAsState(
        targetValue = if (textMode == PickResultTextMode.WORD_TAP) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "wordTapMorph",
    )
    val wordTapMorphEnabled = wordTokens.size in 1..PICK_TEXT_MORPH_MAX_TOKENS

    Crossfade(
        targetState = textMode,
        animationSpec = tween(durationMillis = 220),
        label = "pick-text-mode-fade",
    ) { activeMode ->
        when (activeMode) {
            PickResultTextMode.EDIT -> {
            val editOuterModifier = when {
                expandToFill -> paddedModifier.fillMaxHeight()
                useInternalScroll -> paddedModifier.heightIn(
                    min = 40.dp,
                    max = effectiveMaxHeight,
                )
                else -> paddedModifier
            }.onPreviewKeyEvent { event ->
                if (
                    event.type == KeyEventType.KeyUp &&
                    event.key == Key.Back
                ) {
                    // 日志包：Compose 在这里把返回键标成"已处理"，`OnUnhandledKeyEventListener`
                    // 就再也收不到 —— 浮窗只剩 `setOnKeyListener`（attachKeyFallback）那条兜底路。
                    // 真机"返回没反应"要靠这行分辨是"键被 Compose 吃了"还是"键压根没到"。
                    val message = "compose consumed Key.Back（编辑态退出）→ unhandledKey 路收不到" // i18n-ignore
                    Log.i(BACK_LOG_TAG, message)
                    com.slideindex.app.overlay.OverlayBackTrace.record(message)
                    currentOnExitEditMode?.invoke()
                    true
                } else {
                    false
                }
            }
            val editScrollEnabled = expandToFill || useInternalScroll
            val placeholderStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = bodyTextSize,
                lineHeight = editLineHeight,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val toolbarState = rememberOverlaySelectionToolbarState()
            val editToolbarActions = selectionToolbarActions?.copy(
                editable = true,
                onCut = {
                    val updated = cutTextFieldValue(textFieldValue) { copied ->
                        com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                            appContext,
                            copied,
                            com.slideindex.app.clipboard.ClipboardSourceKind.PICKED,
                        )
                    }
                    onTextFieldValueChange(updated)
                },
                onPaste = {
                    val updated = pasteIntoTextFieldValue(appContext, textFieldValue)
                    onTextFieldValueChange(updated)
                },
                onSelectAll = {
                    selectionMotion?.start(true, emptySet())
                    onTextFieldValueChange(
                        textFieldValue.copy(
                            selection = TextRange(0, textFieldValue.text.length),
                        ),
                    )
                },
            )
            // 反馈 #402：编辑态面板会被撑到近乎全屏，而 BasicTextField 的高度只包住文字行，
            // 所以最后一行下面的空白没有焦点命中区 —— 点上去不出光标（必须点到文字才有）。
            // 这里在文本区容器上补一次"点空白 → 聚焦 + 光标移到末尾"，点文字本身仍由输入框处理。
            val editFocusRequester = remember { FocusRequester() }
            Box(
                modifier = editOuterModifier
                    .clip(RoundedCornerShape(0.dp))
                    .then(Modifier.viewportModifier(toolbarState))
                    // 点空白聚焦挂在**外层**容器上：内层只包住文字行，空白落在它外面，
                    // 之前挂内层所以点下方空白没反应（反馈 #402 实测仍无效）。
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        editFocusRequester.requestFocus()
                        onTextFieldValueChange(
                            textFieldValue.copy(
                                selection = TextRange(textFieldValue.text.length),
                            ),
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (editScrollEnabled) {
                                Modifier.verticalScroll(scrollState)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    val editFieldState = androidx.compose.foundation.text.input.rememberTextFieldState(
                        initialText = textFieldValue.text,
                        initialSelection = textFieldValue.selection,
                    )
                    val latestEditValue by androidx.compose.runtime.rememberUpdatedState(textFieldValue)
                    val latestOnEditChange by androidx.compose.runtime.rememberUpdatedState(onTextFieldValueChange)
                    LaunchedEffect(editFieldState) {
                        androidx.compose.runtime.snapshotFlow {
                            editFieldState.text.toString() to editFieldState.selection
                        }.collect { (text, sel) ->
                            val current = latestEditValue
                            if (text != current.text || sel != current.selection) {
                                selectionMotion?.cancel()
                                latestOnEditChange(TextFieldValue(text = text, selection = sel))
                            }
                        }
                    }
                    LaunchedEffect(textFieldValue.text, textFieldValue.selection) {
                        val targetText = textFieldValue.text
                        val targetSel = textFieldValue.selection
                        if (editFieldState.text.toString() != targetText ||
                            editFieldState.selection != targetSel
                        ) {
                            editFieldState.edit {
                                if (asCharSequence().toString() != targetText) {
                                    replace(0, length, targetText)
                                }
                                selection = TextRange(
                                    targetSel.start.coerceIn(0, length),
                                    targetSel.end.coerceIn(0, length),
                                )
                            }
                        }
                    }
                    AnimatedSelectionField(selectionMotion, toolbarState) { highlight ->
                        BasicTextField(
                            state = editFieldState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(editFocusRequester)
                                .suppressSystemTextContextMenu()
                                .then(Modifier.fieldModifier(toolbarState)),
                            onTextLayout = { getResult -> toolbarState.textLayoutResult = getResult() },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = bodyTextSize,
                                lineHeight = editLineHeight,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorator = { innerTextField ->
                                Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                    if (editFieldState.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.float_ball_text_not_found),
                                            style = placeholderStyle,
                                        )
                                    }
                                    Box(highlight) { innerTextField() }
                                }
                            },
                        )
                    }
                }
                if (editToolbarActions != null) {
                    OverlaySelectionToolbarOverlay(
                        visible = !textFieldValue.selection.collapsed,
                        selection = textFieldValue.selection,
                        text = textFieldValue.text,
                        textLayoutResult = toolbarState.textLayoutResult,
                        fieldCoordinates = toolbarState.fieldCoordinates,
                        viewportCoordinates = toolbarState.viewportCoordinates,
                        scrollOffsetYProvider = { if (editScrollEnabled) scrollState.value else 0 },
                        viewportHeightPx = viewportHeightPx,
                        actions = editToolbarActions,
                    )
                }
            }
        }
        PickResultTextMode.WORD_TAP -> {
            if (wordTokens.isEmpty() && textFieldValue.text.isNotBlank()) {
                Box(
                    modifier = paddedModifier.padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                }
            } else {
                PickResultWordTapBody(
                    selectionMotion = selectionMotion,
                    wordTokens = wordTokens,
                    selectedWordIndices = selectedWordIndices,
                    onSelectionChange = onWordSelectionChange,
                    onWordLongPress = onWordLongPress,
                    maxHeight = effectiveMaxHeight,
                    fillAvailableHeight = expandToFill,
                    textSizeSp = textSizeSp,
                    hapticEnabled = hapticEnabled,
                    modifier = paddedModifier,
                    onScrollableChange = onWordTapScrollableChange,
                    chipFree = wordTapChipFree,
                    morphGeometry = selectMorphGeometry,
                    morphProgress = { wordTapMorph.value },
                    morphEnabled = wordTapMorphEnabled,
                )
            }
        }
        PickResultTextMode.SELECT -> {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            var selection by remember(textFieldValue.text) {
                mutableStateOf(
                    if (autoSelectAll && textFieldValue.text.isNotEmpty()) {
                        TextRange(0, textFieldValue.text.length)
                    } else {
                        TextRange.Zero
                    }
                )
            }
            var lastSelectAllRequest by remember { mutableIntStateOf(0) }
            var lastDeselectAllRequest by remember { mutableIntStateOf(0) }
            LaunchedEffect(textFieldValue.text) {
                if (autoSelectAll && textFieldValue.text.isNotEmpty()) {
                    val range = TextRange(0, textFieldValue.text.length)
                    selection = range
                    onSelectionChanged(range.start, range.end)
                } else {
                    selection = TextRange.Zero
                }
            }
            LaunchedEffect(selectAllRequest) {
                if (selectAllRequest > lastSelectAllRequest) {
                    lastSelectAllRequest = selectAllRequest
                    selection = TextRange(0, textFieldValue.text.length)
                    onSelectionChanged(0, textFieldValue.text.length)
                }
            }
            LaunchedEffect(deselectAllRequest) {
                if (deselectAllRequest > lastDeselectAllRequest) {
                    lastDeselectAllRequest = deselectAllRequest
                    selection = TextRange.Zero
                    onSelectionChanged(0, 0)
                }
            }
            val selectScrollState = rememberScrollState()
            LaunchedEffect(selectScrollState.value) {
                selectMorphGeometry.scrollY = selectScrollState.value
            }
            val toolbarState = rememberOverlaySelectionToolbarState()
            // 正文区高度：**先用测量器算出真实文字高度**，不再拿一个"垫数"顶着。
            //
            // 之前这里在"还没测到"时回退到 PickResultTextBodyMinVisibleHeight（240dp），
            // 而真机日志显示这段文字实测只有 32dp —— 首帧垫 240、第二帧掉到 32，
            // 贴底 + 分页样式下就是用户看到的"面板整体抬高再掉回来"（524 → 316 那一段）。
            //
            // 现在首帧就能拿到实测值（测量器与 BasicTextField 用同一套 TextStyle：
            // 同字号、同行高、同可用宽度），所以首帧即终态，那一段跳变消失。
            val textMeasurer = rememberTextMeasurer()
            // 用真实排版宽度测量：外层宽度再扣掉 paddedModifier 的左右各 4dp。
            // 以前用容器宽 × 0.92 估算，偏宽会少算行数，首帧高度偏小后又被 onTextLayout 改写。
            val textBodyWidthPx = with(density) {
                (constraints.maxWidth - 8.dp.roundToPx()).coerceAtLeast(1)
            }
            // ⚠️ 取值必须在可组合上下文里先做好：runCatching 的 lambda 不是 @Composable，不能读 MaterialTheme。
            val measureStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = bodyTextSize,
                lineHeight = editLineHeight,
            )
            val textVerticalPaddingPx = with(density) { PickResultTextBodyTopPadding.toPx() * 2f }
            val measuredTextHeight = remember(textFieldValue.text, textSizeSp, textBodyWidthPx) {
                if (textFieldValue.text.isBlank()) {
                    Dp.Unspecified
                } else {
                    runCatching {
                        val layout = textMeasurer.measure(
                            text = textFieldValue.text,
                            style = measureStyle,
                            constraints = androidx.compose.ui.unit.Constraints(
                                maxWidth = textBodyWidthPx.coerceAtLeast(1),
                            ),
                        )
                        with(density) {
                            (layout.size.height + textVerticalPaddingPx).toDp()
                        }
                    }.getOrDefault(Dp.Unspecified)
                }
            }
            var selectContentHeightDp by remember(textFieldValue.text) {
                mutableStateOf(measuredTextHeight)
            }
            // 兜底顺序：实测值 → 首帧没测到（例如刚切换模式）时仍用下限。
            val selectBoxHeight = selectContentHeightDp
                .takeIf { it != Dp.Unspecified }
                ?.coerceAtMost(effectiveMaxHeight)
                ?: measuredTextHeight.takeIf { it != Dp.Unspecified }
                ?: PickResultTextBodyMinVisibleHeight
            val selectToolbarActions = remember(selectionToolbarActions) {
                selectionToolbarActions?.copy(
                    editable = false,
                    onSelectAll = null,
                )
            }
            Box(
                modifier = paddedModifier
                    .heightIn(min = selectBoxHeight, max = selectBoxHeight)
                    .clip(RoundedCornerShape(0.dp))
                    .then(Modifier.viewportModifier(toolbarState)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(selectScrollState),
                ) {
                    val selectFieldState = androidx.compose.foundation.text.input.rememberTextFieldState(
                        initialText = textFieldValue.text,
                        initialSelection = selection,
                    )
                    val latestSelectText by androidx.compose.runtime.rememberUpdatedState(textFieldValue.text)
                    val latestOnSelectionChanged by androidx.compose.runtime.rememberUpdatedState(onSelectionChanged)
                    LaunchedEffect(selectFieldState) {
                        androidx.compose.runtime.snapshotFlow { selectFieldState.selection }.collect { sel ->
                            if (sel != selection) {
                                selectionMotion?.cancel()
                                selection = sel
                                latestOnSelectionChanged(sel.start, sel.end)
                            }
                        }
                    }
                    LaunchedEffect(textFieldValue.text, selection) {
                        val targetText = latestSelectText
                        val targetSel = selection
                        if (selectFieldState.text.toString() != targetText ||
                            selectFieldState.selection != targetSel
                        ) {
                            selectFieldState.edit {
                                if (asCharSequence().toString() != targetText) {
                                    replace(0, length, targetText)
                                }
                                this.selection = TextRange(
                                    targetSel.start.coerceIn(0, length),
                                    targetSel.end.coerceIn(0, length),
                                )
                            }
                        }
                    }
                    AnimatedSelectionField(selectionMotion, toolbarState) { highlight ->
                        BasicTextField(
                            state = selectFieldState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(highlight)
                                .suppressSystemTextContextMenu()
                                .then(Modifier.fieldModifier(toolbarState)),
                            onTextLayout = { getResult ->
                                val layoutResult = getResult() ?: return@BasicTextField
                                toolbarState.textLayoutResult = layoutResult
                                selectMorphGeometry.update(
                                    layout = layoutResult,
                                    text = textFieldValue.text,
                                    tokens = wordTokens,
                                    scrollY = selectScrollState.value,
                                )
                                // 正文区容器高度 = 文字真实高度 + paddedModifier 的上下 4dp。
                                // ⚠️ "可用空间"那部分不能重复加：effectiveMaxHeight 已经扣过
                                // PickResultTextBodyVerticalPadding，那是给分词模式的分配量，不是这里的间距。
                                val measured = with(density) {
                                    (layoutResult.size.height +
                                        PickResultTextBodyTopPadding.toPx() * 2f).toDp()
                                }
                                if (measured != selectContentHeightDp) {
                                    // 与上面的测量器取值同一口径（都夹在可用空间内），避免两边算出不同高度又来一次跳变。
                                    selectContentHeightDp = measured.coerceAtMost(effectiveMaxHeight)
                                }
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = bodyTextSize,
                                lineHeight = editLineHeight,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            readOnly = true,
                        )
                    }
                }
                if (selectToolbarActions != null) {
                    OverlaySelectionToolbarOverlay(
                        visible = !selection.collapsed,
                        selection = selection,
                        text = textFieldValue.text,
                        textLayoutResult = toolbarState.textLayoutResult,
                        fieldCoordinates = toolbarState.fieldCoordinates,
                        viewportCoordinates = toolbarState.viewportCoordinates,
                        scrollOffsetYProvider = { selectScrollState.value },
                        viewportHeightPx = viewportHeightPx,
                        actions = selectToolbarActions.copy(
                            onSelectAll = {
                                selectionMotion?.start(true, emptySet())
                                selection = TextRange(0, textFieldValue.text.length)
                                onSelectionChanged(0, textFieldValue.text.length)
                            },
                        ),
                    )
                }
            }
            }
        }
    }
    }
}

/**
 * 日志包：沿用返回链统一的 tag（与 `OverlayViewBackHandler` 逐字一致），
 * `adb logcat -s OverlayBack` 能把"键被 Compose 吃掉"和"键没到浮窗"放进同一条时间线。
 */
private const val BACK_LOG_TAG = "OverlayBack"
