package com.slideindex.app.overlay.searchpanel

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.core.net.toUri
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboardfloat.ClipboardPasteCoordinator
import com.slideindex.app.clipboardfloat.PasteResult
import com.slideindex.app.data.AppInfo
import com.slideindex.app.overlay.OverlayBlurGate
import com.slideindex.app.overlay.OverlaySelectionToolbarActions
import com.slideindex.app.overlay.OverlaySelectionToolbarPopup
import com.slideindex.app.overlay.OverlayToastWindow
import com.slideindex.app.overlay.TaskSwitcherMenuItem
import com.slideindex.app.overlay.TaskSwitcherMenuItemType
import com.slideindex.app.overlay.cutTextFieldValue
import com.slideindex.app.overlay.fieldModifier
import com.slideindex.app.overlay.overlayHostContext
import com.slideindex.app.overlay.overlayIsLandscape
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.overlay.pasteIntoTextFieldValue
import com.slideindex.app.overlay.pickresult.PickResultTextSearchGrid
import com.slideindex.app.overlay.pickresult.PickResultUrl
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.rememberOverlaySelectionToolbarState
import com.slideindex.app.overlay.suppressSystemTextContextMenu
import com.slideindex.app.search.calculator.CalculatorUtils
import com.slideindex.app.search.contacts.ContactSearchEntry
import com.slideindex.app.search.contacts.ContactSearchIndex
import com.slideindex.app.search.contacts.ContactSearchLauncher
import com.slideindex.app.search.files.DeviceFileEntry
import com.slideindex.app.search.files.FileSearchFilterOptions
import com.slideindex.app.search.files.FileSearchIndex
import com.slideindex.app.search.files.FileType
import com.slideindex.app.search.files.FileTypeUtils
import com.slideindex.app.search.settings.SystemSettingsSearchEntry
import com.slideindex.app.search.shortcuts.ShortcutSearchEntry
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.settings.SearchEngineType
import com.slideindex.app.settings.SearchIconType
import com.slideindex.app.settings.SearchPanelBackgroundStyle
import com.slideindex.app.settings.SearchPanelBarPosition
import com.slideindex.app.settings.SearchPanelEnterAction
import com.slideindex.app.settings.SearchPanelInputBehavior
import com.slideindex.app.settings.SearchPanelListOrder
import com.slideindex.app.settings.launchPolicyLongPressEligible
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.util.ImageDecodeGuard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Image

enum class SearchMode { TEXT, IMAGE }

private const val APP_CANDIDATE_LIMIT = 10
private const val SETTINGS_CANDIDATE_LIMIT = 6
private const val FILE_CANDIDATE_LIMIT = 8
private const val SHORTCUT_CANDIDATE_LIMIT = 6
private const val CLIPBOARD_CANDIDATE_LIMIT = 6
/** 粘贴前先收起面板并等待焦点回到目标窗口，否则会粘回自己的搜索框。 */
private const val CLIPBOARD_PASTE_AFTER_DISMISS_MS = 260L
private const val SEARCH_DEBOUNCE_MS = 200L
/** 呼出时抢输入框焦点的重试次数：窗口焦点可能早于输入框进入组合。 */
private const val SEARCH_PANEL_IME_FOCUS_ATTEMPTS = 3
/**
 * 面板呼出 / 退出的过渡时长，同时作为 [SearchPanelOverlayWindow] 退出后的收尾隐藏延迟。
 *
 * 退出保持 140ms 利落收起；底栏文本模式入场与键盘升起同步，位移完全由逐帧 IME 提供。
 */
const val SEARCH_PANEL_ANIM_MS = 140
private const val SEARCH_PANEL_ENTER_FADE_MS = 160
/** 呼出后延后再刷新应用列表与快捷方式索引，避免抢占首帧与入场动画 CPU。 */
private const val SEARCH_PANEL_POST_OPEN_REFRESH_DELAY_MS = 280L
/** 底栏文本模式等待键盘起跑的最长兜底时间（兼容外接物理键盘等不弹软键盘场景）。 */
private const val SEARCH_PANEL_IME_REVEAL_FALLBACK_MS = 280L

/** 单行搜索框粘贴多行文本时，换行符会导致 TextField 内容不可见。 */
private fun normalizeSearchPanelQuery(input: String): String =
    input.replace('\r', ' ').replace('\n', ' ')

private fun textFieldValueForInputBehavior(
    behavior: SearchPanelInputBehavior,
    lastQuery: String,
): TextFieldValue = when (behavior) {
    SearchPanelInputBehavior.KEEP -> TextFieldValue(lastQuery, TextRange(lastQuery.length))
    SearchPanelInputBehavior.CLEAR -> TextFieldValue("")
    SearchPanelInputBehavior.SELECT_ALL -> TextFieldValue(lastQuery, TextRange(0, lastQuery.length))
}

/**
 * 搜索框选区编辑工具条是否显示。
 *
 * 关闭「打开时自动全选弹出编辑胶囊」只抑制“打开面板时按输入行为自动全选”那一次；
 * 用户自己长按、拖动或手动全选后该标记已清掉，仍应显示工具条。
 */
internal fun shouldShowSearchSelectionToolbar(
    selectionCollapsed: Boolean,
    autoSelectedAllOnOpen: Boolean,
    keepAutoSelectAllToolbar: Boolean,
    manualCollapsedToolbarVisible: Boolean = false,
): Boolean = if (selectionCollapsed) {
    manualCollapsedToolbarVisible
} else {
    !autoSelectedAllOnOpen || keepAutoSelectAllToolbar
}

@Composable
fun SearchPanelScreen(
    visibilityState: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    // 面板每次呼出都是全新窗口 + 冷组合（dismiss 会销毁窗口），而 settingsFlow 是冷流：
    // 要等 DataStore 读取 + 全量快照解析走完一次 IO 往返才会发首帧值。
    // 若首帧先拿默认 AppSettings() 组帧，「打开时输入框行为」就会按默认的 KEEP 应用一次；
    // 等真实设置到达时一次性守卫已经落锁，本次打开就再也不生效（历史 bug）。
    // 因此先用同步快照（其它浮层同样走 settingsSnapshot）做首帧值，流只负责后续更新。
    val initialSettings = remember(context) {
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
    }
    val settingsHolder = remember { mutableStateOf(initialSettings ?: AppSettings()) }
    // 只认「流已经发过至少一帧设置」为权威值：同步快照可能仍是进程早期默认值。
    // 拿不到设置流时退化为当前快照，避免把打开行为永久挂住。
    var settingsReady by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        val flow = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsFlow
            ?.invoke(context)
        if (flow == null) {
            settingsReady = true
            return@LaunchedEffect
        }
        flow.collect {
            settingsHolder.value = it
            settingsReady = true
        }
    }
    val settings = settingsHolder.value
    val longPressEnabled = settings.launchPolicyLongPressEligible()
    val appRepository = remember(context) {
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.appRepository?.invoke(context)
    }

    // 呈现方式固定为全屏（原「呈现方式」设置项已移除）。
    val barAtBottom = settings.searchPanelBarPosition == SearchPanelBarPosition.BOTTOM
    val bottomUpListOrder = settings.searchPanelListOrder == SearchPanelListOrder.BOTTOM_UP
    val materialSpec = rememberOverlayMaterialSpec()

    // 外部带图进来（拖拽动作 / 系统分享）：图片可能在面板已打开后才推入，只能观察状态，不能用 remember 初值。
    val pendingImage by SearchPanelSessionState.pendingImage
    var mode by remember { mutableStateOf(SearchMode.TEXT) }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(SearchPanelSessionState.lastTextQuery))
    }
    // 仅当本次呼出按「全选输入框文本」自动设下全选时为 true；
    // 用户在输入框里自己操作（长按、拖选、输入等）后立刻清掉，手动选择不受开关影响。
    var autoSelectedAllOnOpen by remember { mutableStateOf(false) }
    val textQuery = textFieldValue.text
    var showSearchHistory by remember { mutableStateOf(false) }
    val emptySearchHistoryFlow = remember {
        kotlinx.coroutines.flow.flowOf(
            emptyList<com.slideindex.app.overlay.searchpanel.SearchHistoryItem>(),
        )
    }
    val searchHistoryEntries by (
        com.slideindex.app.overlay.searchpanel.searchPanelDeps.searchHistoryQueries?.invoke()
            ?: emptySearchHistoryFlow
        ).collectAsState(initial = emptyList())
    val searchHistoryQueries = remember(searchHistoryEntries) {
        searchHistoryEntries.map { it.query }
    }
    val searchHistoryEngineByQuery = remember(searchHistoryEntries, settings.searchEngines) {
        searchHistoryEntries.associate { item ->
            item.query to settings.searchEngines.firstOrNull { engine -> engine.id == item.engineId }
        }
    }
    var debouncedQuery by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var imageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pendingImage) {
        val bitmap = pendingImage ?: return@LaunchedEffect
        SearchPanelSessionState.consumePendingImage()
        imageUri = null
        imageBitmap = bitmap
        mode = SearchMode.IMAGE
    }
    val appsForSearch by (appRepository?.appsForSearch ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsState(initial = appRepository?.getCachedAppsForSearch().orEmpty())
    val appsForSearchRevision by (appRepository?.appsForSearchRevision ?: kotlinx.coroutines.flow.flowOf(0L))
        .collectAsState(initial = 0L)
    // 固定项：目标键解析成当前可启动的应用或动作 / 快捷方式（卸载 / 隐藏 / 分身删除的应用条目丢弃）。
    // 用 revision 当 remember key 而不是列表本身：每次重组都对比上百个 AppInfo 太贵。
    val pinnedAppTargets = settings.searchPanel.searchPanelPinnedApps
    val pinnedItems = remember(pinnedAppTargets, appsForSearchRevision, context) {
        resolvePinnedItems(appsForSearch, pinnedAppTargets) { action ->
            searchPanelDeps.pinnedActionLabel?.invoke(context, action) ?: action.type.name
        }
    }
    val showPinnedAppsDock = shouldShowPinnedItemsDock(
        mode = mode,
        query = textQuery,
        enabled = settings.searchPanelPinnedAppsEnabled,
        pinnedItems = pinnedItems,
    )
    var settingsCandidates by remember { mutableStateOf<List<SystemSettingsSearchEntry>>(emptyList()) }
    var contactCandidates by remember { mutableStateOf<List<ContactSearchEntry>>(emptyList()) }
    var fileCandidates by remember { mutableStateOf<List<DeviceFileEntry>>(emptyList()) }
    var appCandidates by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    // 「库（动作与组件）」：候选由 app 侧算好注入（动作中文名与执行入口都在 :app）。
    var libraryCandidates by remember { mutableStateOf<List<SearchPanelLibraryEntry>>(emptyList()) }
    var shortcutCandidates by remember { mutableStateOf<List<ShortcutSearchEntry>>(emptyList()) }
    var clipboardCandidates by remember { mutableStateOf<List<ClipboardEntry>>(emptyList()) }
    var webSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var contactsExpanded by remember { mutableStateOf(false) }
    var filesExpanded by remember { mutableStateOf(false) }
    var appsExpanded by remember { mutableStateOf(false) }
    var libraryExpanded by remember { mutableStateOf(false) }
    var shortcutsExpanded by remember { mutableStateOf(false) }
    var settingsExpanded by remember { mutableStateOf(false) }
    var clipboardExpanded by remember { mutableStateOf(false) }
    var historyExpanded by remember { mutableStateOf(false) }
    var manuallySwitchedToNumberKeyboard by remember { mutableStateOf(false) }
    var usesNativeWindowBlur by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<DeviceFileEntry?>(null) }
    val previewVisibilityState = remember { MutableTransitionState(false) }

    var hasContactPermission by remember(context, debouncedQuery) {
        mutableStateOf(ContactSearchIndex.hasPermission(context))
    }
    var hasFilePermission by remember(context, debouncedQuery) {
        mutableStateOf(FileSearchIndex.hasPermission(context))
    }
    var permissionRefreshKey by remember { mutableIntStateOf(0) }
    var lockedSection by remember { mutableStateOf(SearchPanelResultSection.ALL) }
    var lockedEngineId by remember { mutableStateOf<String?>(null) }
    var showSectionMenu by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun hideSearchKeyboard() {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    fun clearSearchLocks() {
        lockedSection = SearchPanelResultSection.ALL
        lockedEngineId = null
    }

    fun allowsResultSection(section: SearchPanelResultSection): Boolean =
        lockedSection == SearchPanelResultSection.ALL || lockedSection == section

    /** 该分区搜索开关是否打开（用于左侧分区菜单；关闭的分区不再列出来）。 */
    fun isSectionEnabled(section: SearchPanelResultSection): Boolean = when (section) {
        SearchPanelResultSection.APPS -> settings.searchPanelAppSearchEnabled
        SearchPanelResultSection.SHORTCUTS -> settings.searchPanelShortcutSearchEnabled
        SearchPanelResultSection.CONTACTS -> settings.searchPanelContactSearchEnabled
        SearchPanelResultSection.FILES -> settings.searchPanelFileSearchEnabled
        SearchPanelResultSection.SETTINGS -> settings.searchPanelSettingsSearchEnabled
        SearchPanelResultSection.CLIPBOARD -> settings.searchPanelClipboardSearchEnabled
        SearchPanelResultSection.LIBRARY -> settings.searchPanelLibrarySearchEnabled
        SearchPanelResultSection.ALL -> true
    }

    /** 开关只控制「全部」下的自动候选；图标/别名锁定到某类时仍主动搜索。 */
    fun shouldFetchCandidateSection(section: SearchPanelResultSection): Boolean {
        if (section == SearchPanelResultSection.ALL) return false
        if (lockedSection == section) return true
        if (lockedSection != SearchPanelResultSection.ALL) return false
        return isSectionEnabled(section)
    }

    val panelOpenCount = SearchPanelSessionState.openCount.value
    // 候选是一次快照；每次呼出（面板窗口复用）及锁定分区/开关变化都要重算，
    // 否则改完别名、隐藏项或新建宏后，用同一个查询重开仍看到旧结果。
    // 建目录、解 JSON、读偏好不是轻活，放到 IO 线程，别堵搜索面板的主线程。
    LaunchedEffect(
        debouncedQuery,
        lockedSection,
        settings.searchPanelLibrarySearchEnabled,
        panelOpenCount,
    ) {
        val query = debouncedQuery
        libraryCandidates = if (
            query.isBlank() || !shouldFetchCandidateSection(SearchPanelResultSection.LIBRARY)
        ) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                searchPanelDeps.searchLibraryEntries?.invoke(context, query).orEmpty()
            }
        }
    }

    val engines = settings.searchEngines
    val textEngines = remember(engines) { SearchEngineStore.textPickPanelEngines(engines) }
    val imageEngines = remember(engines) { SearchEngineStore.imageSharePanelEngines(engines) }

    fun resolveTextSearchEngine(): SearchEngineConfig? {
        lockedEngineId?.let { id -> textEngines.find { it.id == id } }?.let { return it }
        // 默认引擎允许是已隐藏的引擎，故按全量文本引擎解析；解析不到再回退首个可见引擎。
        return SearchEngineStore.findTextEngineById(engines, settings.searchPanelDefaultEngineId)
            ?: textEngines.firstOrNull()
    }

    fun applyTextFieldInput(updated: TextFieldValue) {
        // 只要用户动了输入框（改字/换选区/手动全选），就不再算“打开时自动全选”。
        autoSelectedAllOnOpen = false
        val normalized = normalizeSearchPanelQuery(updated.text)
        if (normalized.isNotEmpty() && normalized.all { it.isWhitespace() }) {
            textFieldValue = TextFieldValue("")
            showSearchHistory = true
            // 空格呼出历史时直接展开全部（反馈 #30）；手动收起仍可把它改回 false。
            historyExpanded = true
            return
        }
        val aliasMatch = SearchPanelAliasResolver.detectPrefixAlias(
            normalized,
            textEngines,
            settings.searchPanelSectionAliases,
        )
        when (aliasMatch) {
            is SearchPanelAliasMatch.Engine -> {
                lockedEngineId = aliasMatch.engine.id
                lockedSection = SearchPanelResultSection.ALL
                val stripped = aliasMatch.queryWithoutAlias
                if (stripped.isNotEmpty()) {
                    showSearchHistory = false
                }
                textFieldValue = TextFieldValue(
                    text = stripped,
                    selection = TextRange(stripped.length),
                )
            }
            is SearchPanelAliasMatch.Section -> {
                lockedSection = aliasMatch.section
                lockedEngineId = null
                val stripped = aliasMatch.queryWithoutAlias
                if (stripped.isNotEmpty()) {
                    showSearchHistory = false
                }
                textFieldValue = TextFieldValue(
                    text = stripped,
                    selection = TextRange(stripped.length),
                )
            }
            null -> {
                // 历史模式下继续输入用于过滤历史，不退出；退出靠空框删除键等既有路径
                textFieldValue = updated.copy(text = normalized)
            }
        }
    }

    LaunchedEffect(appRepository) {
        val repository = appRepository ?: return@LaunchedEffect
        repository.loadAppsForSearch()
        withContext(Dispatchers.IO) {
            com.slideindex.app.overlay.searchpanel.searchPanelDeps.ensureSystemSettingsIndex?.invoke(context)
        }
    }

    LaunchedEffect(appRepository, visibilityState.targetState) {
        val repository = appRepository ?: return@LaunchedEffect
        if (!visibilityState.targetState) return@LaunchedEffect
        // 首帧直接使用内存缓存；等入场与键盘动画落定后再强刷应用列表与快捷方式索引，
        // 避免在动画中途触发 appsForSearchRevision 变化造成二次重组卡顿。
        delay(SEARCH_PANEL_POST_OPEN_REFRESH_DELAY_MS)
        repository.loadAppsForSearch(force = true)
        SearchPanelCandidateCache.clear()
        // 快捷方式目录解析较慢（要读各 App 清单），在面板刚呼出、用户还没输入时先预热。
        withContext(Dispatchers.IO) {
            com.slideindex.app.overlay.searchpanel.searchPanelDeps.ensureShortcutIndex
                    ?.invoke(context, repository.getCachedAppsForSearch())
        }
    }

    val wantsBackdropBlur = materialSpec.isSearchPanelBackdropBlurEnabled
    LaunchedEffect(wantsBackdropBlur, materialSpec.backdropBlurRadiusDp, visibilityState.targetState) {
        if (!visibilityState.targetState) {
            usesNativeWindowBlur = SearchPanelOverlayWindow.updateBackgroundBlur(
                context,
                false,
                0,
            )
            return@LaunchedEffect
        }
        usesNativeWindowBlur = SearchPanelOverlayWindow.updateBackgroundBlur(
            context,
            wantsBackdropBlur,
            materialSpec.backdropBlurRadiusDp,
        )
    }

    LaunchedEffect(textQuery, showSearchHistory) {
        // 历史模式只做历史过滤，不触发普通搜索候选
        if (showSearchHistory || textQuery.isBlank()) {
            debouncedQuery = ""
            return@LaunchedEffect
        }
        delay(SEARCH_DEBOUNCE_MS)
        debouncedQuery = textQuery
    }

    LaunchedEffect(debouncedQuery) {
        contactsExpanded = false
        filesExpanded = false
        appsExpanded = false
        libraryExpanded = false
        shortcutsExpanded = false
        settingsExpanded = false
        clipboardExpanded = false
        // 进入历史模式那一下不要把刚刚设好的“默认展开”重置掉。
        if (!showSearchHistory) historyExpanded = false
    }

    LaunchedEffect(textQuery) {
        if (textQuery.any { it.isLetter() }) {
            manuallySwitchedToNumberKeyboard = false
        }
    }

    LaunchedEffect(
        debouncedQuery,
        settings.searchPanelWebSuggestionsEnabled,
        settings.searchPanelWebSuggestionsCount,
    ) {
        if (!settings.searchPanelWebSuggestionsEnabled || debouncedQuery.length < 2) {
            webSuggestions = emptyList()
            return@LaunchedEffect
        }
        val query = debouncedQuery
        val results = withContext(Dispatchers.IO) {
            (com.slideindex.app.overlay.searchpanel.searchPanelDeps.webSuggestions?.invoke(query)
                    ?: emptyList())
                .take(settings.searchPanelWebSuggestionsCount)
        }
        if (debouncedQuery == query) {
            webSuggestions = results.map { it.toString() }
        }
    }

    LaunchedEffect(
        debouncedQuery,
        lockedSection,
        appsForSearch,
        appsForSearchRevision,
        appRepository,
        settings.searchPanelContactSearchEnabled,
        settings.searchPanelFileSearchEnabled,
        settings.searchPanelAppSearchEnabled,
        settings.searchPanelSettingsSearchEnabled,
        settings.searchPanelShortcutSearchEnabled,
        settings.searchPanelClipboardSearchEnabled,
        settings.searchPanelLibrarySearchEnabled,
        settings.searchPanelFileTypesEnabled,
        settings.searchPanelFileShowFolders,
        settings.searchPanelFileShowSystemFiles,
        settings.searchPanelFileFolderWhitelist,
        settings.searchPanelFileFolderBlacklist,
        permissionRefreshKey,
    ) {
        if (debouncedQuery.isBlank()) {
            settingsCandidates = emptyList()
            contactCandidates = emptyList()
            fileCandidates = emptyList()
            appCandidates = emptyList()
            shortcutCandidates = emptyList()
            clipboardCandidates = emptyList()
            return@LaunchedEffect
        }
        val query = debouncedQuery
        val cacheKey = buildString {
            append(query)
            append('|')
            append(lockedSection.name)
            append('|')
            append(settings.searchPanelAppSearchEnabled)
            append('|')
            append(settings.searchPanelContactSearchEnabled)
            append('|')
            append(settings.searchPanelFileSearchEnabled)
            append('|')
            append(settings.searchPanelSettingsSearchEnabled)
            append('|')
            append(settings.searchPanelShortcutSearchEnabled)
            append('|')
            append(settings.searchPanelClipboardSearchEnabled)
            append('|')
            append(settings.searchPanelLibrarySearchEnabled)
            append('|')
            append(settings.searchPanelFileTypesEnabled.joinToString(","))
            append('|')
            append(settings.searchPanelFileShowFolders)
            append('|')
            append(settings.searchPanelFileShowSystemFiles)
            append('|')
            append(appsForSearchRevision)
        }
        val cached = SearchPanelCandidateCache.get(cacheKey)
        if (cached != null) {
            settingsCandidates = cached.settings
            contactCandidates = cached.contacts
            fileCandidates = cached.files
            appCandidates = cached.apps
            shortcutCandidates = cached.shortcuts
            clipboardCandidates = cached.clipboard
            return@LaunchedEffect
        }
        hasContactPermission = withContext(Dispatchers.IO) { ContactSearchIndex.hasPermission(context) }
        hasFilePermission = withContext(Dispatchers.IO) { FileSearchIndex.hasPermission(context) }
        val fetchApps = shouldFetchCandidateSection(SearchPanelResultSection.APPS)
        val fetchSettings = shouldFetchCandidateSection(SearchPanelResultSection.SETTINGS)
        val fetchContacts = shouldFetchCandidateSection(SearchPanelResultSection.CONTACTS) && hasContactPermission
        val fetchFiles = shouldFetchCandidateSection(SearchPanelResultSection.FILES) && hasFilePermission
        val fetchShortcuts = shouldFetchCandidateSection(SearchPanelResultSection.SHORTCUTS)
        val fetchClipboard = shouldFetchCandidateSection(SearchPanelResultSection.CLIPBOARD)
        coroutineScope {
            val settingsDeferred = async(Dispatchers.IO) {
                if (fetchSettings) {
                    com.slideindex.app.overlay.searchpanel.searchPanelDeps.searchSystemSettings
                        ?.invoke(context, query, SETTINGS_CANDIDATE_LIMIT)
                    ?: emptyList()
                } else {
                    emptyList()
                }
            }
            val contactsDeferred = async(Dispatchers.IO) {
                if (fetchContacts) {
                    ContactSearchIndex.search(context, query, 5)
                } else {
                    emptyList()
                }
            }
            val filesDeferred = async(Dispatchers.IO) {
                if (fetchFiles) {
                    FileSearchIndex.search(
                        context = context,
                        query = query,
                        limit = FILE_CANDIDATE_LIMIT,
                        filterOptions = FileSearchFilterOptions(
                            enabledFileTypes = FileType.fromNames(settings.searchPanelFileTypesEnabled),
                            showFolders = settings.searchPanelFileShowFolders,
                            showSystemFiles = settings.searchPanelFileShowSystemFiles,
                            folderWhitelistPatterns = settings.searchPanelFileFolderWhitelist,
                            folderBlacklistPatterns = settings.searchPanelFileFolderBlacklist,
                        ),
                    )
                } else {
                    emptyList()
                }
            }
            val appsDeferred = async(Dispatchers.Default) {
                val repository = appRepository
                if (!fetchApps || repository == null) {
                    emptyList()
                } else {
                    repository.searchApps(appsForSearch, query, APP_CANDIDATE_LIMIT)
                }
            }
            val shortcutsDeferred = async(Dispatchers.IO) {
                if (fetchShortcuts) {
                    com.slideindex.app.overlay.searchpanel.searchPanelDeps.searchShortcuts
                        ?.invoke(context, appsForSearch, query, SHORTCUT_CANDIDATE_LIMIT)
                        ?: emptyList()
                } else {
                    emptyList()
                }
            }
            val clipboardDeferred = async(Dispatchers.IO) {
                if (fetchClipboard) {
                    com.slideindex.app.overlay.searchpanel.searchPanelDeps.searchClipboardHistory
                        ?.invoke(query, CLIPBOARD_CANDIDATE_LIMIT)
                    ?: emptyList()
                } else {
                    emptyList()
                }
            }
            if (!currentCoroutineContext().isActive || debouncedQuery != query) return@coroutineScope
            val settingsResults = settingsDeferred.await()
            val contactsResults = contactsDeferred.await()
            val filesResults = filesDeferred.await()
            val appsResults = appsDeferred.await()
            if (!currentCoroutineContext().isActive || debouncedQuery != query) return@coroutineScope
            // 先落地「快」的分区，别让快捷方式/剪贴板这两路拖住首屏候选。
            settingsCandidates = settingsResults
            contactCandidates = contactsResults
            fileCandidates = filesResults
            appCandidates = appsResults
            val shortcutsResults = shortcutsDeferred.await()
            val clipboardResults = clipboardDeferred.await()
            if (!currentCoroutineContext().isActive || debouncedQuery != query) return@coroutineScope
            shortcutCandidates = shortcutsResults
            clipboardCandidates = clipboardResults
            SearchPanelCandidateCache.put(
                cacheKey,
                SearchPanelCandidateCacheEntry(
                    settings = settingsResults,
                    contacts = contactsResults,
                    files = filesResults,
                    apps = appsResults,
                    shortcuts = shortcutsResults,
                    clipboard = clipboardResults,
                ),
            )
        }
    }

    val linkUrls = remember(textQuery, showSearchHistory) {
        if (showSearchHistory) {
            emptyList()
        } else {
            PickResultUrl.extractOpenableUrls(textQuery).ifEmpty {
                PickResultUrl.normalizeOpenableUrl(textQuery.trim())?.let { listOf(it) } ?: emptyList()
            }
        }
    }
    val calculatorResult = remember(textQuery, settings.searchPanelCalculatorEnabled, showSearchHistory) {
        if (showSearchHistory ||
            !settings.searchPanelCalculatorEnabled ||
            !CalculatorUtils.isMathExpression(textQuery)
        ) {
            null
        } else {
            CalculatorUtils.evaluateExpression(textQuery)
        }
    }
    val showCalculator = calculatorResult != null
    val showContactPermissionPrompt =
        shouldFetchCandidateSection(SearchPanelResultSection.CONTACTS) &&
            !showSearchHistory &&
            !hasContactPermission &&
            textQuery.isNotBlank()
    val showFilePermissionPrompt =
        shouldFetchCandidateSection(SearchPanelResultSection.FILES) &&
            !showSearchHistory &&
            !hasFilePermission &&
            textQuery.isNotBlank()
    // Only manual pill toggles IME type. Binding to showCalculator restarts the overlay keyboard.
    val searchKeyboardType = if (manuallySwitchedToNumberKeyboard) {
        KeyboardType.Number
    } else {
        KeyboardType.Text
    }
    val keyboardSwitchText = when {
        showCalculator -> null
        manuallySwitchedToNumberKeyboard -> stringResource(R.string.keyboard_switch_back)
        textQuery.isNotEmpty() &&
            textQuery.none { it.isLetter() } &&
            linkUrls.isEmpty() -> stringResource(R.string.keyboard_switch_to_number)
        else -> null
    }
    val shouldShowPhoneCallAction = keyboardSwitchText != null && textQuery.isPhoneNumberQuery()
    val filteredSearchHistoryQueries = remember(searchHistoryQueries, textQuery, showSearchHistory) {
        if (!showSearchHistory) {
            emptyList()
        } else {
            val needle = textQuery.trim()
            if (needle.isEmpty()) {
                searchHistoryQueries
            } else {
                searchHistoryQueries.filter { it.contains(needle, ignoreCase = true) }
            }
        }
    }
    val showHistoryPanel = mode == SearchMode.TEXT &&
        showSearchHistory &&
        filteredSearchHistoryQueries.isNotEmpty()
    val hasCandidateSection = showCalculator ||
        showHistoryPanel ||
        linkUrls.isNotEmpty() ||
        webSuggestions.isNotEmpty() ||
        appCandidates.isNotEmpty() ||
        shortcutCandidates.isNotEmpty() ||
        settingsCandidates.isNotEmpty() ||
        contactCandidates.isNotEmpty() ||
        fileCandidates.isNotEmpty() ||
        clipboardCandidates.isNotEmpty() ||
        showContactPermissionPrompt ||
        showFilePermissionPrompt

    // 一次「打开」只应用一次输入框行为；隐藏时复位。
    // 必须等 settingsReady 才应用：冷组合首帧的默认值（KEEP）一旦被应用并落锁，
    // 真实设置到达后也不会再补一次（历史 bug）。拿不到设置流时 settingsReady 会立即为 true。
    var inputBehaviorApplied by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        SearchPanelSessionState.persistBeforeDismiss = {
            SearchPanelSessionState.lastTextQuery = textFieldValue.text
        }
        onDispose {
            SearchPanelSessionState.persistBeforeDismiss = null
        }
    }

    fun clearPreviewState() {
        previewVisibilityState.targetState = false
        previewFile = null
    }

    /** @return true if a visible preview was dismissed (consumes back). */
    fun dismissPreview(): Boolean {
        // Use targetState: once dismiss starts, further backs must reach the panel.
        if (previewFile == null || !previewVisibilityState.targetState) return false
        previewVisibilityState.targetState = false
        return true
    }

    LaunchedEffect(previewVisibilityState.isIdle, previewVisibilityState.currentState) {
        if (previewVisibilityState.isIdle && !previewVisibilityState.currentState) {
            previewFile = null
        }
    }

    val dismissPreviewForBack by rememberUpdatedState(newValue = { dismissPreview() })
    DisposableEffect(Unit) {
        SearchPanelSessionState.onBackPressed = { dismissPreviewForBack() }
        // 供浮层窗口在「窗口获得焦点」的第一时间抢焦点，绕开 Compose 重组延迟。
        SearchPanelSessionState.focusSearchTextField = {
            runCatching { focusRequester.requestFocus() }.isSuccess
        }
        onDispose {
            SearchPanelSessionState.onBackPressed = null
            SearchPanelSessionState.focusSearchTextField = null
        }
    }



    // 窗口壳子是「热身复用」的：hide() 只把窗口转成 passive，组合不会重建，
    // 所以 inputBehaviorApplied 会一直是 true。用呼出序号重置一次，
    // 否则「打开时输入框行为」只有第一次生效（真机表现：再次呼出还留着上次文本）。
    LaunchedEffect(panelOpenCount) {
        if (panelOpenCount == 0) return@LaunchedEffect
        inputBehaviorApplied = false
        showSearchHistory = false
        showSectionMenu = false
        manuallySwitchedToNumberKeyboard = false
        clearSearchLocks()
        contactsExpanded = false
        filesExpanded = false
        appsExpanded = false
        libraryExpanded = false
        shortcutsExpanded = false
        settingsExpanded = false
        clipboardExpanded = false
        historyExpanded = false
        autoSelectedAllOnOpen = false
        if (settingsReady && mode == SearchMode.TEXT) {
            val nextValue = textFieldValueForInputBehavior(
                behavior = settings.searchPanelInputBehavior,
                lastQuery = SearchPanelSessionState.lastTextQuery,
            )
            textFieldValue = nextValue
            autoSelectedAllOnOpen =
                settings.searchPanelInputBehavior == SearchPanelInputBehavior.SELECT_ALL &&
                    nextValue.text.isNotEmpty()
            debouncedQuery = nextValue.text
            inputBehaviorApplied = true
        }
    }

    // 新窗口首次组合时 targetState 本来就是 false，不能把它当成「显示后关闭」来清理图片：
    // pendingImage 的接收 Effect 可能已经先消费掉图片并把 mode 设为 IMAGE。只有真正经历
    // true -> false 才清掉旧图，避免刚推入的图片被这里的隐藏态清理改回文字模式。
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(visibilityState.targetState, settings.searchPanelInputBehavior, settingsReady) {
        val visible = visibilityState.targetState
        val wasVisibleBefore = wasVisible
        wasVisible = visible
        if (!visible) {
            clearPreviewState()
            inputBehaviorApplied = false
            showSearchHistory = false
            showSectionMenu = false
            manuallySwitchedToNumberKeyboard = false
            clearSearchLocks()
            contactsExpanded = false
            filesExpanded = false
            appsExpanded = false
            libraryExpanded = false
            shortcutsExpanded = false
            settingsExpanded = false
            clipboardExpanded = false
            historyExpanded = false
            autoSelectedAllOnOpen = false
            if (wasVisibleBefore && pendingImage == null && mode == SearchMode.IMAGE) {
                mode = SearchMode.TEXT
                imageUri = null
                imageBitmap = null
            }
        } else if (!inputBehaviorApplied && settingsReady && mode == SearchMode.TEXT) {
            // 同步快照 + 首帧设置都已就绪才落值：避免拿默认 KEEP 把「清空 / 全选」吃掉，
            // 也避免设置晚到时再改一次已经输入的内容。
            val nextValue = textFieldValueForInputBehavior(
                behavior = settings.searchPanelInputBehavior,
                lastQuery = SearchPanelSessionState.lastTextQuery,
            )
            textFieldValue = nextValue
            autoSelectedAllOnOpen =
                settings.searchPanelInputBehavior == SearchPanelInputBehavior.SELECT_ALL &&
                    nextValue.text.isNotEmpty()
            debouncedQuery = if (nextValue.text.isBlank()) "" else nextValue.text
            inputBehaviorApplied = true
        }
    }

    // 文本搜索时让窗口保持「获得焦点即弹键盘」（窗口隐藏时不生效），图片模式关掉。
    // 提前常驻这个标志，窗口真正获得焦点的那一刻系统就会弹键盘，不用等我们后面再请求。
    LaunchedEffect(mode) {
        SearchPanelOverlayWindow.updateSoftInputAlwaysVisible(
            visible = mode == SearchMode.TEXT,
        )
    }

    // 焦点与输入法：呼出即抢输入框焦点，并按固定节奏补发几次输入法请求（覆盖窗口焦点稍晚到的情况）。
    LaunchedEffect(visibilityState.targetState, mode) {
        if (!visibilityState.targetState || mode != SearchMode.TEXT) return@LaunchedEffect
        var focused = false
        repeat(SEARCH_PANEL_IME_FOCUS_ATTEMPTS) { attempt ->
            if (focused) return@repeat
            focused = runCatching { focusRequester.requestFocus() }.isSuccess
            if (!focused && attempt < SEARCH_PANEL_IME_FOCUS_ATTEMPTS - 1) {
                withFrameNanos { }
            }
        }
        SearchPanelOverlayWindow.requestImeShow()
    }

    fun persistTextQuery() {
        SearchPanelSessionState.lastTextQuery = textFieldValue.text
    }

    fun dismissPanel() {
        persistTextQuery()
        clearPreviewState()
        onDismiss()
    }

    /**
     * 固定项（动作 / 快捷方式）单击：先关闭搜索面板，短暂等待退出动画后再执行，
     * 与 [runLibraryEntry] 时序一致，避免需要前台焦点的动作被搜索窗挡住。
     */
    fun runPinnedActionItem(item: SearchPanelPinnedItem.Action, longPressArmed: Boolean) {
        dismissPanel()
        coroutineScope.launch {
            kotlinx.coroutines.delay(160)
            runCatching {
                searchPanelDeps.runPinnedAction?.invoke(context, item.action, longPressArmed)
            }
        }
    }

    /**
     * 库条目单击 / 回车首项共用：
     * 先走正常关闭流程（持久化查询词、通知取词面板等），等搜索窗退出后再执行或打开配置。
     */
    fun runLibraryEntry(entry: SearchPanelLibraryEntry, longPressTriggered: Boolean) {
        dismissPanel()
        coroutineScope.launch {
            kotlinx.coroutines.delay(160)
            runCatching {
                // 是否打开配置由 app 侧**当场**按偏好判断，不能信候选里的旧快照。
                val handled = !longPressTriggered &&
                    searchPanelDeps.searchLibraryOpenConfig?.invoke(context, entry.key) == true
                if (!handled) {
                    searchPanelDeps.searchLibraryRun?.invoke(context, entry.key)
                }
            }
        }
    }

    fun launchSearchEngine(
        engine: SearchEngineConfig,
        longPressTriggered: Boolean,
        queryOverride: String? = null,
    ) {
        val query = (queryOverride ?: textQuery).trim()
        if (mode == SearchMode.TEXT && query.isNotBlank()) {
            textFieldValue = TextFieldValue(
                text = query,
                selection = TextRange(query.length),
            )
            SearchPanelSessionState.lastTextQuery = query
            com.slideindex.app.overlay.searchpanel.searchPanelDeps.recordSearchHistory
                ?.invoke(context, query, engine.id)
            showSearchHistory = false
            // 统一入口：分享到 App 的引擎由 launchText 转去系统分享，别在这里再判断一次类型。
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchTextSearchWithLongPress
                ?.invoke(context, engine, query, settings, longPressTriggered)
            dismissPanel()
        } else if (mode == SearchMode.IMAGE && imageBitmap != null) {
            if (engine.id == "slideindex_aggregate_image_search") {
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.showImageSearchPanel
                    ?.invoke(context, imageBitmap!!)
            } else {
                com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchImageShareSearch
                    ?.invoke(context, engine, imageBitmap!!, settings.searchEngines, longPressTriggered)
            }
            dismissPanel()
        }
    }

    fun openUrl(url: String, longPressTriggered: Boolean) {
        persistTextQuery()
        com.slideindex.app.overlay.searchpanel.searchPanelDeps.recordSearchHistory
            ?.invoke(context, url, null)
        showSearchHistory = false
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.openUrlWithLongPress
            ?.invoke(context, url, settings, longPressTriggered)
        dismissPanel()
    }

    fun launchAppCandidate(app: AppInfo, longPressTriggered: Boolean) {
        val repository = appRepository ?: return
        val fullscreen = settings.shouldLaunchFullscreen(longPressTriggered)
        coroutineScope.launch {
            val wasInactive = com.slideindex.app.overlay.searchpanel.searchPanelDeps.freezerStateOfApp?.invoke(context, app)?.isActive != true
            if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.launchAppFromSearch
                ?.invoke(context, app, fullscreen) == true) {
                if (wasInactive) {
                    repository.loadAppsForSearch(force = true)
                    SearchPanelCandidateCache.clear()
                }
                dismissPanel()
            }
        }
    }

    fun handleAppQuickAction(app: AppInfo, action: SearchPanelAppQuickAction) {
        when (action) {
            SearchPanelAppQuickAction.FREE_WINDOW -> {
                val repository = appRepository ?: return
                coroutineScope.launch {
                    val wasInactive = com.slideindex.app.overlay.searchpanel.searchPanelDeps.freezerStateOfApp?.invoke(context, app)?.isActive != true
                    if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.launchAppFromSearch
                ?.invoke(context, app, false) == true) {
                        if (wasInactive) {
                            repository.loadAppsForSearch(force = true)
                            SearchPanelCandidateCache.clear()
                        }
                        dismissPanel()
                    }
                }
            }
            SearchPanelAppQuickAction.SHARE -> {
                coroutineScope.launch {
                    val shared = SearchPanelAppShare.shareApk(
                        context = context,
                        packageName = app.packageName,
                        // 内置面板点中目标前先收起搜索面板，否则目标 App 会被它盖住。
                        dismissSource = { dismissPanel() },
                    )
                    if (!shared) {
                        Toast.makeText(
                            context,
                            R.string.search_panel_app_share_failed,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            SearchPanelAppQuickAction.FREEZE -> {
                coroutineScope.launch {
                    val frozen = com.slideindex.app.overlay.searchpanel.searchPanelDeps.isAppFrozen?.invoke(context, app) == true
                    val ok = com.slideindex.app.overlay.searchpanel.searchPanelDeps.setAppFrozen
            ?.invoke(context, app, !frozen) == true
                    if (ok) {
                        appRepository?.loadAppsForSearch(force = true)
                        SearchPanelCandidateCache.clear()
                    }
                }
                dismissPanel()
            }
            SearchPanelAppQuickAction.PAUSE -> {
                coroutineScope.launch {
                    val paused = com.slideindex.app.overlay.searchpanel.searchPanelDeps.isAppPaused?.invoke(context, app) == true
                    val ok = com.slideindex.app.overlay.searchpanel.searchPanelDeps.setAppPaused
            ?.invoke(context, app, !paused) == true
                    if (ok) {
                        appRepository?.loadAppsForSearch(force = true)
                        SearchPanelCandidateCache.clear()
                    }
                }
                dismissPanel()
            }
            SearchPanelAppQuickAction.DETAILS -> {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = "package:${app.packageName}".toUri()
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                    )
                }
                dismissPanel()
            }
        }
    }

    fun launchSettingsCandidate(entry: SystemSettingsSearchEntry, longPressTriggered: Boolean) {
        if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.launchSystemSetting
            ?.invoke(context, entry, settings, longPressTriggered) == true
        ) {
            dismissPanel()
        }
    }

    fun launchShortcutCandidate(entry: ShortcutSearchEntry, longPressTriggered: Boolean) {
        val item = TaskSwitcherMenuItem(
            label = entry.label,
            type = TaskSwitcherMenuItemType.SHORTCUT,
            shortcutId = entry.shortcutId,
            intentUris = entry.intentUris.takeIf { it.isNotEmpty() },
            kind = entry.kind,
        )
        hideSearchKeyboard()
        com.slideindex.app.overlay.searchpanel.searchPanelDeps.launchTaskShortcut
            ?.invoke(context, entry.packageName, item, longPressTriggered)
        dismissPanel()
    }

    /** 剪贴板候选：点按 = 复制回剪贴板。 */
    fun copyClipboardCandidate(entry: ClipboardEntry) {
        hideSearchKeyboard()
        com.slideindex.app.overlay.panels.PanelStashWriteHooks.writeClipboardEntry
            ?.invoke(context, entry)
        dismissPanel()
    }

    /** 剪贴板候选：长按 = 复制并粘贴到目标输入框（面板收起后再粘，避免粘回搜索框）。 */
    fun pasteClipboardCandidate(entry: ClipboardEntry) {
        val service = com.slideindex.app.overlay.panels.PanelRuntimeHooks.overlayHostContext
            ?.invoke() as? AccessibilityService
        if (service == null) {
            copyClipboardCandidate(entry)
            return
        }
        hideSearchKeyboard()
        dismissPanel()
        coroutineScope.launch {
            delay(CLIPBOARD_PASTE_AFTER_DISMISS_MS)
            ClipboardPasteCoordinator.pasteEntry(
                service = service,
                context = context,
                entry = entry,
                writeToClipboardFirst = true,
                fvStyle = false,
            ) { result ->
                if (result is PasteResult.Failure) {
                    ClipboardPasteCoordinator.toastPasteFailure(context, result.reason)
                }
            }
        }
    }

    fun startCalculatorDrag(expression: String, result: String): Boolean {
        if (!settings.dragDropFlowEnabled) return false
        val view = SearchPanelOverlayWindow.dragHostView ?: return false
        // 截断显示会带 `…`，拖出去的是数据，不是给人看的省略号。
        val cleanResult = result.trimEnd('…').trim()
        val cleanExpression = expression.trim()
        val text = when {
            cleanExpression.isEmpty() -> cleanResult
            cleanResult.isEmpty() -> cleanExpression
            else -> "$cleanExpression = $cleanResult"
        }
        if (text.isEmpty()) return false
        hideSearchKeyboard()
        return SearchPanelDrag.text(view, text, text)
    }

    fun startContactDrag(contact: ContactSearchEntry): Boolean {
        if (!settings.dragDropFlowEnabled) return false
        val number = contact.formattedPhone.ifBlank { contact.phoneNumber }.trim()
        val text = listOf(contact.name.trim(), number)
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        if (text.isEmpty()) return false
        val view = SearchPanelOverlayWindow.dragHostView ?: return false
        hideSearchKeyboard()
        return SearchPanelDrag.text(view, text, contact.name.ifBlank { number })
    }

    fun startClipboardDrag(entry: ClipboardEntry): Boolean {
        if (!settings.dragDropFlowEnabled) return false
        val view = SearchPanelOverlayWindow.dragHostView ?: return false
        hideSearchKeyboard()
        return SearchPanelDrag.clipboard(view, context, entry)
    }

    fun startFileDrag(file: DeviceFileEntry): Boolean {
        if (!settings.dragDropFlowEnabled) return false
        if (file.isDirectory) {
            Toast.makeText(context, R.string.history_drag_unsupported, Toast.LENGTH_SHORT).show()
            return true
        }
        val view = SearchPanelOverlayWindow.dragHostView ?: return false
        hideSearchKeyboard()
        return SearchPanelDrag.file(view, context, file)
    }

    fun handleClipboardCandidate(entry: ClipboardEntry, longPressTriggered: Boolean) {
        // 点击 = 复制并粘贴：粘贴链路本身会先写回剪贴板（writeToClipboardFirst），
        // 所以"只复制"的旧路径没有丢；没有可粘贴目标时它会退回复制并提示。
        // 长按 = 拖拽；流转栏关闭 / 起拖失败时退回旧的"长按 = 粘贴"。
        if (longPressTriggered && startClipboardDrag(entry)) return
        pasteClipboardCandidate(entry)
    }

    fun launchContactCandidate(contact: ContactSearchEntry, longPressTriggered: Boolean) {
        // 长按 = 拖拽；流转栏关闭 / 起拖失败时退回原来的"打开联系人"。
        if (longPressTriggered && startContactDrag(contact)) return
        hideSearchKeyboard()
        if (ContactSearchLauncher.openContact(context, contact)) {
            dismissPanel()
        }
    }

    fun callContact(contact: ContactSearchEntry) {
        hideSearchKeyboard()
        if (ContactSearchLauncher.dial(context, contact.phoneNumber)) {
            dismissPanel()
        }
    }

    fun smsContact(contact: ContactSearchEntry) {
        hideSearchKeyboard()
        if (ContactSearchLauncher.sms(context, contact.phoneNumber)) {
            dismissPanel()
        }
    }

    fun launchFileCandidate(file: DeviceFileEntry, longPressTriggered: Boolean) {
        // 长按 = 拖拽；流转栏关闭 / 起拖失败时退回原来的"打开文件"。
        if (longPressTriggered && startFileDrag(file)) return
        hideSearchKeyboard()
        if (
            settings.searchPanelFilePreviewsEnabled &&
            (FileTypeUtils.isImage(file) || FileTypeUtils.isPdf(file))
        ) {
            previewFile = file
            previewVisibilityState.targetState = true
            return
        }
        if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.openFileEntry
            ?.invoke(context, file) == true
        ) {
            dismissPanel()
        }
    }

    fun performSearchEnterKey() {
        if (textQuery.isBlank()) return
        if (
            settings.searchPanelEnterAction == SearchPanelEnterAction.FIRST_CANDIDATE &&
            !showSearchHistory
        ) {
            val calc = calculatorResult
            if (showCalculator && calc != null) {
                coroutineScope.launch {
                    clipboard.setClipEntry(ClipData.newPlainText("calculator", calc).toClipEntry())
                }
                dismissPanel()
                return
            }
            if (appCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.APPS)) {
                launchAppCandidate(appCandidates.first(), longPressTriggered = false)
                return
            }
            if (
                libraryCandidates.isNotEmpty() &&
                allowsResultSection(SearchPanelResultSection.LIBRARY)
            ) {
                runLibraryEntry(libraryCandidates.first(), longPressTriggered = false)
                return
            }
            if (shortcutCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.SHORTCUTS)) {
                launchShortcutCandidate(shortcutCandidates.first(), longPressTriggered = false)
                return
            }
            if (linkUrls.isNotEmpty()) {
                openUrl(linkUrls.first(), longPressTriggered = false)
                return
            }
            if (fileCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.FILES)) {
                launchFileCandidate(fileCandidates.first(), longPressTriggered = false)
                return
            }
            if (contactCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.CONTACTS)) {
                launchContactCandidate(contactCandidates.first(), longPressTriggered = false)
                return
            }
            if (settingsCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.SETTINGS)) {
                launchSettingsCandidate(settingsCandidates.first(), longPressTriggered = false)
                return
            }
            if (clipboardCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.CLIPBOARD)) {
                copyClipboardCandidate(clipboardCandidates.first())
                return
            }
        }
        val engineToUse = resolveTextSearchEngine()
        if (engineToUse != null) {
            launchSearchEngine(engineToUse, longPressTriggered = false)
        }
    }

    val dismissInteraction = remember { MutableInteractionSource() }
    val isLandscape = overlayIsLandscape()
    val density = LocalDensity.current
    val landscapeImagePreviewMaxHeight = 160.dp
    val backdropDimColor = Color(materialSpec.backdropDimColor(alphaScale = 1f))
    val showDimMask = materialSpec.backdropDimPercent > 0
    val enterFadeSpec = tween<Float>(SEARCH_PANEL_ENTER_FADE_MS, easing = FastOutSlowInEasing)
    val exitFadeSpec = tween<Float>(SEARCH_PANEL_ANIM_MS, easing = FastOutSlowInEasing)
    val exitSlideSpec = tween<IntOffset>(SEARCH_PANEL_ANIM_MS, easing = FastOutSlowInEasing)
    val syncRevealWithIme = barAtBottom && mode == SearchMode.TEXT

    val trackedImeBottomPx = SearchPanelOverlayWindow.imeBottomPxState.intValue
    val trackedNavBottomPx = SearchPanelOverlayWindow.navBarBottomPxState.intValue
    val isImeAnimating = SearchPanelOverlayWindow.isImeAnimatingState.value
    val composeNavBottomPx = WindowInsets.navigationBars.getBottom(density)
    val composeImeBottomPx = WindowInsets.ime.getBottom(density)
    val liveNavBottomPx = maxOf(trackedNavBottomPx, composeNavBottomPx)
    val liveImeBottomPx = maxOf(trackedImeBottomPx, composeImeBottomPx)
    // 单一数据源逐帧 1:1 跟随键盘高度，避免双轨切换/预占位导致的下坠与回弹抖动。
    val effectiveBottomInsetDp = with(density) { maxOf(liveImeBottomPx, liveNavBottomPx).toDp() }

    // 底栏文本模式：TextField 立即进入组合以抢焦点拉起键盘，但视觉上在键盘真正从底边冒头前保持透明，
    // 随键盘升起高度（0 -> 140dp）逐帧同步淡入；一旦完全显形或兜底超时即锁死 alpha=1，
    // 避免后续用户主动收起键盘时面板跟着变透明。
    val imeLiftPx = (liveImeBottomPx - liveNavBottomPx).coerceAtLeast(0)
    val imeFadeDistancePx = with(density) { 140.dp.toPx() }.coerceAtLeast(1f)
    var revealedForCurrentOpen by remember { mutableStateOf(false) }
    var fallbackRevealTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(visibilityState.targetState, syncRevealWithIme) {
        if (!visibilityState.targetState) {
            revealedForCurrentOpen = false
            fallbackRevealTriggered = false
            return@LaunchedEffect
        }
        if (!syncRevealWithIme) {
            revealedForCurrentOpen = true
            fallbackRevealTriggered = false
            return@LaunchedEffect
        }
        delay(SEARCH_PANEL_IME_REVEAL_FALLBACK_MS)
        if (!revealedForCurrentOpen) {
            fallbackRevealTriggered = true
        }
    }
    LaunchedEffect(visibilityState.targetState, syncRevealWithIme, imeLiftPx, imeFadeDistancePx) {
        if (visibilityState.targetState && syncRevealWithIme && imeLiftPx >= imeFadeDistancePx) {
            revealedForCurrentOpen = true
        }
    }
    val fallbackRevealAlpha by animateFloatAsState(
        targetValue = if (fallbackRevealTriggered) 1f else 0f,
        animationSpec = enterFadeSpec,
        label = "SearchPanelFallbackRevealAlpha",
    )
    val contentRevealAlpha = when {
        !syncRevealWithIme || revealedForCurrentOpen -> 1f
        fallbackRevealTriggered -> maxOf((imeLiftPx / imeFadeDistancePx).coerceIn(0f, 1f), fallbackRevealAlpha)
        else -> (imeLiftPx / imeFadeDistancePx).coerceIn(0f, 1f)
    }

    val topEnterSlideOffsetPx = with(density) { (-16).dp.roundToPx() }
    val exitSlideOffsetPx = with(density) {
        (if (barAtBottom) 20.dp else (-14).dp).roundToPx()
    }
    val enterTransition = if (syncRevealWithIme) {
        // 底栏文本模式位移由键盘逐帧顶起提供，透明度由 contentRevealAlpha 同步控制。
        EnterTransition.None
    } else {
        fadeIn(enterFadeSpec) + slideInVertically(
            tween(SEARCH_PANEL_ENTER_FADE_MS, easing = FastOutSlowInEasing),
        ) { topEnterSlideOffsetPx }
    }
    val exitTransition = fadeOut(exitFadeSpec) + slideOutVertically(exitSlideSpec) { exitSlideOffsetPx }

    val rootAlignment = if (barAtBottom) {
        Alignment.BottomCenter
    } else {
        Alignment.TopCenter
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = rootAlignment,
    ) {
        AnimatedVisibility(
            visibleState = visibilityState,
            enter = fadeIn(enterFadeSpec),
            exit = fadeOut(exitFadeSpec),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (showDimMask) {
                            Modifier.background(backdropDimColor)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = dismissInteraction,
                        indication = null,
                        onClick = ::dismissPanel,
                    ),
            )
        }
        AnimatedVisibility(
            visibleState = visibilityState,
            enter = enterTransition,
            exit = exitTransition,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // 底部留白由逐帧 IME 单一数据源驱动，内容透明度在底栏文本模式下同步键盘起跑。
            val panelModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = effectiveBottomInsetDp)
                .graphicsLayer { alpha = contentRevealAlpha }
            val followSide = if (settings.searchPanelFollowTriggerSide) {
                SearchPanelSessionState.triggerSide
            } else {
                null
            }
            val panelContentAlignment = when (followSide) {
                com.slideindex.app.overlay.PanelSide.LEFT -> Alignment.TopStart
                com.slideindex.app.overlay.PanelSide.RIGHT -> Alignment.TopEnd
                else -> Alignment.TopCenter
            }
            // 关闭瞬间立刻撤掉原生 AndroidView 模糊层（Compose 的 fadeOut 无法衰减 SurfaceFlinger 模糊），
            // 仅留半透明磨砂底色随 AnimatedVisibility 一起淡出，消除关闭时残留模糊块的穿帮。
            val cardNativeBlurAlpha = if (visibilityState.targetState) contentRevealAlpha else 0f
            CompositionLocalProvider(LocalSearchPanelContentRevealAlpha provides cardNativeBlurAlpha) {
            Box(
                modifier = panelModifier,
                contentAlignment = panelContentAlignment,
            ) {
                val hasQueryCandidates = mode == SearchMode.TEXT && textQuery.isNotBlank()
                val hasCandidatePanel = hasQueryCandidates || showHistoryPanel

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::dismissPanel,
                        ),
                    // 之前这里没有 alignment：外层 TopStart/TopEnd 只作用在满屏的点击层上，
                    // 真正的 440dp 卡片永远被放在左上角，所以横屏两侧触发都看起来在左边。
                    contentAlignment = panelContentAlignment,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 440.dp)
                            .fillMaxWidth()
                            .padding(
                                horizontal = SearchPanelCardHorizontalPadding,
                                vertical = 12.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(SearchPanelCardVerticalSpacing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                            // 资源文案必须在组合期用 stringResource 读取：
                            // 在 onClick 回调里走 LocalContext.current.getString(...) 不是配置感知的，
                            // 会被 Compose lint 判成 **Error**（LocalContextGetResourceValueCall）并让 lintLiteDebug 直接失败。
                            val copiedToastText = stringResource(R.string.float_ball_text_copied)
                            val searchFieldBlock: @Composable () -> Unit = {
                                SearchPanelFrostedCard {
                                    Crossfade(targetState = mode, label = "SearchModeCrossfade") { currentMode ->
                                    when (currentMode) {
                                        SearchMode.TEXT -> {
                                            val toolbarState = rememberOverlaySelectionToolbarState()
                                            var manualCollapsedToolbarVisible by remember { mutableStateOf(false) }
                                            val latestSelectionCollapsed by androidx.compose.runtime.rememberUpdatedState(
                                                textFieldValue.selection.collapsed,
                                            )
                                            LaunchedEffect(textFieldValue.selection.collapsed) {
                                                if (!textFieldValue.selection.collapsed) {
                                                    manualCollapsedToolbarVisible = false
                                                }
                                            }
                                            val searchToolbarActions = OverlaySelectionToolbarActions(
                                                editable = true,
                                                onCopy = { copied ->
                                                    manualCollapsedToolbarVisible = false
                                                    com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                                                        context,
                                                        copied,
                                                        com.slideindex.app.clipboard.ClipboardSourceKind.SELF,
                                                    )
                                                    // 复制后必须有反馈：本面板是全屏覆盖层窗口，
                                                    // 系统 toast 会被它整个盖住（用户反馈"没有反馈"），
                                                    // 所以走挂在无障碍层的 OverlayToastWindow。
                                                    OverlayToastWindow.show(
                                                        context,
                                                        copiedToastText
                                                    )
                                                },
                                                onCut = {
                                                    autoSelectedAllOnOpen = false
                                                    manualCollapsedToolbarVisible = false
                                                    textFieldValue = cutTextFieldValue(textFieldValue) { copied ->
                                                        com.slideindex.app.overlay.panels.PanelStashWriteHooks.copyText?.invoke(
                                                            context,
                                                            copied,
                                                            com.slideindex.app.clipboard.ClipboardSourceKind.SELF,
                                                        )
                                                        OverlayToastWindow.show(
                                                            context,
                                                            copiedToastText
                                                        )
                                                    }
                                                },
                                                onPaste = {
                                                    autoSelectedAllOnOpen = false
                                                    manualCollapsedToolbarVisible = false
                                                    textFieldValue = pasteIntoTextFieldValue(context, textFieldValue)
                                                },
                                                onSelectAll = {
                                                    autoSelectedAllOnOpen = false
                                                    manualCollapsedToolbarVisible = false
                                                    textFieldValue = textFieldValue.copy(
                                                        selection = TextRange(0, textFieldValue.text.length),
                                                    )
                                                },
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .pointerInput(Unit) {
                                                        // 观察长按而不消费事件：不破坏 TextField 原生光标拖动与长按选词。
                                                        awaitEachGesture {
                                                            val down = awaitFirstDown(
                                                                requireUnconsumed = false,
                                                                pass = PointerEventPass.Initial,
                                                            )
                                                            val timeout = viewConfiguration.longPressTimeoutMillis
                                                            val touchSlop = viewConfiguration.touchSlop
                                                            var moved = false
                                                            val releasedBeforeTimeout = withTimeoutOrNull(timeout) {
                                                                while (true) {
                                                                    val event = awaitPointerEvent(
                                                                        pass = PointerEventPass.Initial,
                                                                    )
                                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                                        ?: return@withTimeoutOrNull true
                                                                    if (!change.pressed) return@withTimeoutOrNull true
                                                                    if ((change.position - down.position).getDistance() > touchSlop) {
                                                                        moved = true
                                                                        return@withTimeoutOrNull true
                                                                    }
                                                                }
                                                            }
                                                            if (releasedBeforeTimeout == null && !moved) {
                                                                if (latestSelectionCollapsed) {
                                                                    autoSelectedAllOnOpen = false
                                                                    manualCollapsedToolbarVisible = true
                                                                }
                                                            }
                                                        }
                                                    },
                                            ) {
                                                TextField(
                                                    value = textFieldValue,
                                                    onValueChange = { updated ->
                                                        if (updated.text != textFieldValue.text ||
                                                            updated.selection != textFieldValue.selection
                                                        ) {
                                                            manualCollapsedToolbarVisible = false
                                                        }
                                                        applyTextFieldInput(updated)
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp)
                                                        .focusRequester(focusRequester)
                                                        .suppressSystemTextContextMenu()
                                                        .onPreviewKeyEvent { event ->
                                                            if (
                                                                event.type != KeyEventType.KeyDown ||
                                                                (event.key != Key.Backspace && event.key != Key.Delete)
                                                            ) {
                                                                return@onPreviewKeyEvent false
                                                            }
                                                            if (textQuery.isNotEmpty()) {
                                                                return@onPreviewKeyEvent false
                                                            }
                                                            if (showSearchHistory) {
                                                                showSearchHistory = false
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            if (
                                                                lockedSection != SearchPanelResultSection.ALL ||
                                                                lockedEngineId != null
                                                            ) {
                                                                clearSearchLocks()
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            false
                                                        }
                                                        .then(Modifier.fieldModifier(toolbarState)),
                                                    leadingIcon = {
                                                        Box {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .focusProperties { canFocus = false }
                                                                    .clickable(
                                                                        interactionSource = remember {
                                                                            MutableInteractionSource()
                                                                        },
                                                                        indication = ripple(
                                                                            bounded = false,
                                                                            radius = 24.dp,
                                                                        ),
                                                                        onClick = { showSectionMenu = true },
                                                                    ),
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Icon(
                                                                    imageVector = lockedSection.icon(),
                                                                    contentDescription = stringResource(
                                                                        R.string.search_panel_section_menu,
                                                                    ),
                                                                )
                                                            }
                                                            DropdownMenu(
                                                                expanded = showSectionMenu,
                                                                onDismissRequest = { showSectionMenu = false },
                                                                properties = PopupProperties(focusable = false),
                                                            ) {
                                                                SearchPanelResultSection.entries.forEach { section ->
                                                                    if (!isSectionEnabled(section)) return@forEach
                                                                    DropdownMenuItem(
                                                                        text = {
                                                                            Text(stringResource(section.labelResId()))
                                                                        },
                                                                        onClick = {
                                                                            lockedSection = section
                                                                            if (section != SearchPanelResultSection.ALL) {
                                                                                lockedEngineId = null
                                                                            }
                                                                            showSectionMenu = false
                                                                        },
                                                                        leadingIcon = {
                                                                            Icon(
                                                                                imageVector = section.icon(),
                                                                                contentDescription = null,
                                                                            )
                                                                        },
                                                                    )
                                                                }
                                                                HorizontalDivider()
                                                                DropdownMenuItem(
                                                                    text = {
                                                                        Text(stringResource(R.string.search_panel_show_engines))
                                                                    },
                                                                    onClick = {
                                                                        val showEngines = !settings.searchPanelShowEngines
                                                                        showSectionMenu = false
                                                                        coroutineScope.launch {
                                                                            searchPanelDeps
                                                                                .setSearchPanelShowEngines
                                                                                ?.invoke(context, showEngines)
                                                                        }
                                                                    },
                                                                    leadingIcon = {
                                                                        Icon(
                                                                            imageVector = Icons.Default.Search,
                                                                            contentDescription = null,
                                                                        )
                                                                    },
                                                                    trailingIcon = if (settings.searchPanelShowEngines) {
                                                                        {
                                                                            Icon(
                                                                                imageVector = Icons.Default.Check,
                                                                                contentDescription = null,
                                                                            )
                                                                        }
                                                                    } else {
                                                                        null
                                                                    },
                                                                )
                                                            }
                                                        }
                                                    },
                                                    trailingIcon = {
                                                        Row {
                                                            if (textQuery.isNotEmpty()) {
                                                                IconButton(onClick = {
                                                                    textFieldValue = TextFieldValue("")
                                                                    clearSearchLocks()
                                                                }) {
                                                                    MiuixSymbolIcon(
                                                                        MiuixIcons.Symbol.Close1.at(430f),
                                                                        contentDescription = null,
                                                                    )
                                                                }
                                                            }
                                                            IconButton(onClick = {
                                                                SearchPanelOverlayWindow.hide()
                                                                SearchPanelImagePickerActivity.launch(context) { uri ->
                                                                    SearchPanelOverlayWindow.restore()
                                                                    if (uri != null) {
                                                                        imageUri = uri
                                                                        mode = SearchMode.IMAGE
                                                                        coroutineScope.launch {
                                                                            val bitmap = loadBitmapFromUri(context, uri)
                                                                            imageBitmap = bitmap
                                                                        }
                                                                    }
                                                                }
                                                            }) {
                                                                MiuixSymbolIcon(
                                                                    MiuixIcons.Symbol.Image.at(430f),
                                                                    contentDescription = null,
                                                                )
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(28.dp),
                                                    singleLine = true,
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = Color.Transparent,
                                                        unfocusedContainerColor = Color.Transparent,
                                                        disabledContainerColor = Color.Transparent,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent,
                                                        disabledIndicatorColor = Color.Transparent,
                                                    ),
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = searchKeyboardType,
                                                        imeAction = ImeAction.Search,
                                                    ),
                                                    keyboardActions = KeyboardActions(onSearch = {
                                                        performSearchEnterKey()
                                                    }),
                                                )
                                                OverlaySelectionToolbarPopup(
                                                    visible = shouldShowSearchSelectionToolbar(
                                                        selectionCollapsed = textFieldValue.selection.collapsed,
                                                        autoSelectedAllOnOpen = autoSelectedAllOnOpen,
                                                        keepAutoSelectAllToolbar = settings.searchPanelSelectAllToolbar,
                                                        manualCollapsedToolbarVisible = manualCollapsedToolbarVisible,
                                                    ),
                                                    selection = textFieldValue.selection,
                                                    text = textFieldValue.text,
                                                    textLayoutResult = toolbarState.textLayoutResult,
                                                    fieldCoordinates = toolbarState.fieldCoordinates,
                                                    actions = searchToolbarActions,
                                                    allowCollapsed = true,
                                                )
                                            }
                                        }
                                        SearchMode.IMAGE -> {
                                            val imagePreviewMaxHeight =
                                                if (isLandscape) landscapeImagePreviewMaxHeight else 240.dp
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                                                    .heightIn(min = 120.dp, max = imagePreviewMaxHeight)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (imageBitmap != null) {
                                                    Image(
                                                        bitmap = imageBitmap!!.asImageBitmap(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        mode = SearchMode.TEXT
                                                        imageUri = null
                                                        imageBitmap = null
                                                        focusRequester.requestFocus()
                                                    },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(8.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                                            RoundedCornerShape(50),
                                                        ),
                                                ) {
                                                    MiuixSymbolIcon(MiuixIcons.Symbol.Close1.at(430f), contentDescription = null)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            }

                            // 悬浮 chrome 的高度：胶囊 / 引擎 dock / 搜索框叠在列表之上、不占行高，
                            // 列表底部按实测高度留内边距，滚到底时最后一张卡片仍完整可见。
                            val actionPillsDensity = LocalDensity.current
                            var actionPillsHeight by remember { mutableStateOf(0.dp) }
                            var bottomChromeHeight by remember { mutableStateOf(0.dp) }

                            val candidatesContent: @Composable () -> Unit = {
                                val expandEdge = if (bottomUpListOrder) {
                                    Alignment.Bottom
                                } else {
                                    Alignment.Top
                                }
                                AnimatedVisibility(
                                    visible = hasCandidatePanel,
                                    enter = expandVertically(expandFrom = expandEdge) + fadeIn(),
                                    exit = shrinkVertically(shrinkTowards = expandEdge) + fadeOut(),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    val candidateListState = rememberLazyListState()
                                    // 滑动候选列表时自动收起键盘：键盘挡着内容时用户想滚动，就别再让
                                    // 它跟着面板一起 resize 打架；只在真正发生滚动时收一次。
                                    LaunchedEffect(candidateListState) {
                                        snapshotFlow { candidateListState.isScrollInProgress }
                                            .distinctUntilChanged()
                                            .collect { scrolling ->
                                                if (scrolling) hideSearchKeyboard()
                                            }
                                    }
                                    val candidateSectionKeys = remember(
                                        linkUrls.isNotEmpty(),
                                        showCalculator,
                                        showHistoryPanel,
                                        appCandidates.isNotEmpty(),
                                        libraryCandidates.isNotEmpty(),
                                        shortcutCandidates.isNotEmpty(),
                                        showFilePermissionPrompt,
                                        fileCandidates.isNotEmpty(),
                                        showContactPermissionPrompt,
                                        contactCandidates.isNotEmpty(),
                                        settingsCandidates.isNotEmpty(),
                                        clipboardCandidates.isNotEmpty(),
                                        webSuggestions.isNotEmpty(),
                                        lockedSection,
                                        bottomUpListOrder,
                                    ) {
                                        val list = mutableListOf<String>()
                                        if (linkUrls.isNotEmpty() && lockedSection == SearchPanelResultSection.ALL) list.add("links")
                                        if (showCalculator && lockedSection == SearchPanelResultSection.ALL) list.add("calculator")
                                        if (showHistoryPanel && lockedSection == SearchPanelResultSection.ALL) list.add("history")
                                        if (appCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.APPS)) list.add("apps")
                                        if (libraryCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.LIBRARY)) list.add("library")
                                        if (shortcutCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.SHORTCUTS)) list.add("shortcuts")
                                        if (showFilePermissionPrompt && allowsResultSection(SearchPanelResultSection.FILES)) list.add("file_permission")
                                        if (fileCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.FILES)) list.add("files")
                                        if (showContactPermissionPrompt && allowsResultSection(SearchPanelResultSection.CONTACTS)) list.add("contact_permission")
                                        if (contactCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.CONTACTS)) list.add("contacts")
                                        if (settingsCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.SETTINGS)) list.add("settings")
                                        if (clipboardCandidates.isNotEmpty() && allowsResultSection(SearchPanelResultSection.CLIPBOARD)) list.add("clipboard")
                                        if (webSuggestions.isNotEmpty() && lockedSection == SearchPanelResultSection.ALL) list.add("web_suggestions")
                                        if (bottomUpListOrder) list.asReversed() else list
                                    }
                                    // 自下而上的列表顺序要求候选**整体贴底**（第一个结果落在搜索引擎区上方）。
                                    // 原来 modifier 是 fillMaxSize()：子项撑满整块区域，外层
                                    // contentAlignment = BottomCenter 完全不起作用，条目因此贴顶、与引擎区之间空一截。
                                    // 修法（与重构版同一套、已真机验证）：
                                    //  - wrapContentHeight(Alignment.Bottom)：内容少时列表只有内容那么高、整体贴底；
                                    //    内容多时撑满并可滚动；
                                    //  - chrome 高度做成**布局留白**：让列表可视区本身止步于引擎坞/搜索框之上
                                    //    （只靠 contentPadding 不够 —— 它只在滚到最底时才让出空间，
                                    //     内容超出时底部那张卡片仍会压在浮层底下）。
                                    // 查询/分区变化时把列表锚定到该顺序下的"起点"（移植自 ec6c579e）：
                                    // - 自上而下：最顶（0）；
                                    // - 自下而上：**最底**（最后一项）—— 贴底顺序下用户看的就是贴近引擎区的分区；
                                    //   若锚到最顶，底部那些分区就被推出可视区（真机："本地应用被切掉/不贴底"）。
                                    LaunchedEffect(candidateSectionKeys) {
                                        if (candidateSectionKeys.isNotEmpty()) {
                                            val anchor = if (bottomUpListOrder) {
                                                candidateSectionKeys.size - 1
                                            } else {
                                                0
                                            }
                                            candidateListState.scrollToItem(anchor)
                                        }
                                    }

                                    val chromeReserve =
                                        if (barAtBottom) bottomChromeHeight else actionPillsHeight
                                    // 软边渐隐：只在该侧还有内容没露出时才开，
                                    // 否则只有 1~2 张卡的短列表会把最后一张淡掉一半。
                                    val canScrollForward by remember {
                                        derivedStateOf { candidateListState.canScrollForward }
                                    }
                                    val canScrollBackward by remember {
                                        derivedStateOf { candidateListState.canScrollBackward }
                                    }
                                    val edgeFadeDensity = LocalDensity.current
                                    val topFadePx = with(edgeFadeDensity) {
                                        if (canScrollBackward) SearchPanelEdgeFadeTop.toPx() else 0f
                                    }
                                    val bottomFadePx = with(edgeFadeDensity) {
                                        if (canScrollForward) SearchPanelEdgeFadeBottom.toPx() else 0f
                                    }
                                    LazyColumn(
                                        state = candidateListState,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (bottomUpListOrder) {
                                                    // 只保留"内容整体贴底"，不再用 padding 把可视区抬到
                                                    // 引擎坞之上：那样切口正好落在坞顶边，是一条硬直线。
                                                    Modifier.wrapContentHeight(Alignment.Bottom)
                                                } else {
                                                    Modifier.fillMaxSize()
                                                },
                                            )
                                            .verticalEdgeFade(topPx = topFadePx, bottomPx = bottomFadePx),
                                        contentPadding = PaddingValues(
                                            // chrome 已改成浮在列表之上，这里只负责让最后一张卡能完整滚出来。
                                            bottom = SearchPanelCardVerticalSpacing + chromeReserve,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(SearchPanelCardVerticalSpacing),
                                    ) {
                                        items(
                                            count = candidateSectionKeys.size,
                                            key = { candidateSectionKeys[it] },
                                        ) { index ->
                                            when (candidateSectionKeys[index]) {
                                                "links" -> {
                                                    SearchPanelLinkResultCards(
                                                        urls = linkUrls,
                                                        onOpenUrl = ::openUrl,
                                                        longPressEnabled = longPressEnabled,
                                                    )
                                                }
                                                "calculator" -> {
                                                    val calcResult = calculatorResult
                                                    if (calcResult != null) {
                                                        SearchPanelCalculatorCard(
                                                            expression = textQuery.trim(),
                                                            result = calcResult,
                                                            onLongPressDrag = { expression, result ->
                                                                startCalculatorDrag(expression, result)
                                                            },
                                                        )
                                                    }
                                                }
                                                "history" -> {
                                                    SearchPanelSearchHistoryCard(
                                                        queries = filteredSearchHistoryQueries,
                                                        engineForQuery = { query ->
                                                            searchHistoryEngineByQuery[query]
                                                        },
                                                        onDeleteQuery = { query ->
                                                            com.slideindex.app.overlay.searchpanel.searchPanelDeps
                                                                .deleteSearchHistory?.invoke(context, query)
                                                        },
                                                        expanded = historyExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            historyExpanded = expanded
                                                        },
                                                        onQueryClick = { query ->
                                                            textFieldValue = TextFieldValue(
                                                                text = query,
                                                                selection = TextRange(query.length),
                                                            )
                                                            debouncedQuery = query
                                                            showSearchHistory = false
                                                        },
                                                    )
                                                }
                                                "apps" -> {
                                                    SearchPanelAppResultCards(
                                                        apps = appCandidates,
                                                        style = settings.searchPanelAppDisplayStyle,
                                                        settings = settings,
                                                        onLaunchApp = ::launchAppCandidate,
                                                        onAppQuickAction = ::handleAppQuickAction,
                                                        expanded = appsExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            appsExpanded = expanded
                                                        },
                                                        longPressEnabled = longPressEnabled,
                                                    )
                                                }
                                                "library" -> {
                                                    SearchPanelLibraryResultCards(
                                                        entries = libraryCandidates,
                                                        style = settings.searchPanelLibraryDisplayStyle,
                                                        expanded = libraryExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            libraryExpanded = expanded
                                                        },
                                                        longPressEnabled = longPressEnabled,
                                                        onTap = { entry, longPress ->
                                                            runLibraryEntry(entry, longPress)
                                                        },
                                                    )
                                                }
                                                "shortcuts" -> {
                                                    SearchPanelShortcutResultCards(
                                                        shortcuts = shortcutCandidates,
                                                        expanded = shortcutsExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            shortcutsExpanded = expanded
                                                        },
                                                        onLaunchShortcut = ::launchShortcutCandidate,
                                                        longPressEnabled = longPressEnabled,
                                                        settings = settings,
                                                    )
                                                }
                                                "file_permission" -> {
                                                    SearchPanelPermissionResultCard(
                                                        label = stringResource(
                                                            R.string.search_panel_file_permission_prompt,
                                                        ),
                                                        leadingIcon = Icons.Default.Folder,
                                                        onRequestPermission = {
                                                            SearchPanelOverlayWindow.hide()
                                                            FilePermissionTrampolineActivity.launch(context) { granted ->
                                                                hasFilePermission = granted
                                                                permissionRefreshKey++
                                                                SearchPanelOverlayWindow.restore()
                                                            }
                                                        },
                                                    )
                                                }
                                                "files" -> {
                                                    SearchPanelFileResultCards(
                                                        files = fileCandidates,
                                                        expanded = filesExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            filesExpanded = expanded
                                                        },
                                                        onOpenFile = ::launchFileCandidate,
                                                        // 长按永远用于拖拽，不跟随「小窗启动策略」开关。
                                                        longPressEnabled = true,
                                                    )
                                                }
                                                "contact_permission" -> {
                                                    SearchPanelPermissionResultCard(
                                                        label = stringResource(
                                                            R.string.search_panel_contact_permission_prompt,
                                                        ),
                                                        leadingIcon = Icons.Default.Person,
                                                        onRequestPermission = {
                                                            SearchPanelOverlayWindow.hide()
                                                            ContactPermissionTrampolineActivity.launch(context) { granted ->
                                                                hasContactPermission = granted
                                                                permissionRefreshKey++
                                                                SearchPanelOverlayWindow.restore()
                                                            }
                                                        },
                                                    )
                                                }
                                                "contacts" -> {
                                                    SearchPanelContactResultCards(
                                                        contacts = contactCandidates,
                                                        expanded = contactsExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            contactsExpanded = expanded
                                                        },
                                                        onLaunchContact = ::launchContactCandidate,
                                                        onCallContact = ::callContact,
                                                        onSmsContact = ::smsContact,
                                                        // 长按永远用于拖拽，不跟随「小窗启动策略」开关。
                                                        longPressEnabled = true,
                                                    )
                                                }
                                                "settings" -> {
                                                    SearchPanelSettingsResultCards(
                                                        entries = settingsCandidates,
                                                        expanded = settingsExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            settingsExpanded = expanded
                                                        },
                                                        onLaunchEntry = ::launchSettingsCandidate,
                                                        longPressEnabled = longPressEnabled,
                                                    )
                                                }
                                                "clipboard" -> {
                                                    SearchPanelClipboardResultCards(
                                                        entries = clipboardCandidates,
                                                        expanded = clipboardExpanded,
                                                        onExpandedChange = { expanded ->
                                                            if (expanded) hideSearchKeyboard()
                                                            clipboardExpanded = expanded
                                                        },
                                                        onClipboardEntryAction = ::handleClipboardCandidate,
                                                        // 长按永远用于拖拽，不跟随「小窗启动策略」开关。
                                                        longPressEnabled = true,
                                                    )
                                                }
                                                "web_suggestions" -> {
                                                    SearchPanelWebSuggestionsCard(
                                                        suggestions = webSuggestions,
                                                        onSuggestionClick = { suggestion ->
                                                            val engineToUse = resolveTextSearchEngine()
                                                            if (engineToUse != null) {
                                                                launchSearchEngine(
                                                                    engine = engineToUse,
                                                                    longPressTriggered = false,
                                                                    queryOverride = suggestion,
                                                                )
                                                            } else {
                                                                textFieldValue = textFieldValue.copy(
                                                                    text = suggestion,
                                                                    selection = TextRange(suggestion.length),
                                                                )
                                                                debouncedQuery = suggestion
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val actionPillsBlock: @Composable () -> Unit = {
                                if (mode == SearchMode.TEXT && textQuery.isNotBlank()) {
                                    SearchPanelActionPillsRow(
                                        visible = keyboardSwitchText != null || shouldShowPhoneCallAction,
                                        keyboardSwitchText = keyboardSwitchText,
                                        showPhoneCallAction = shouldShowPhoneCallAction,
                                        phoneQuery = textQuery,
                                        onKeyboardSwitchToggle = {
                                            manuallySwitchedToNumberKeyboard = !manuallySwitchedToNumberKeyboard
                                        },
                                    )
                                }
                            }

                            val engineGridBlockContent: @Composable () -> Unit = {
                                val aggregateName = stringResource(R.string.search_panel_aggregated_image_search)
                                val aggregateIcon = stringResource(R.string.search_panel_aggregated_image_icon)
                                val aggregateSearchEngine = remember(aggregateName, aggregateIcon) {
                                    SearchEngineConfig(
                                        id = "slideindex_aggregate_image_search",
                                        name = aggregateName,
                                        engineType = SearchEngineType.SHARE_IMAGE_TO_APP,
                                        iconType = SearchIconType.TEXT,
                                        textIcon = aggregateIcon,
                                    )
                                }
                                val activeEngines = if (mode == SearchMode.TEXT) {
                                    textEngines
                                } else if (settings.searchPanelShowAggregatedImageEntry) {
                                    listOf(aggregateSearchEngine) + imageEngines
                                } else {
                                    imageEngines
                                }
                                SearchPanelEngineDockCard(
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    PickResultTextSearchGrid(
                                        engines = activeEngines,
                                        query = if (mode == SearchMode.TEXT) {
                                            textQuery
                                        } else if (imageBitmap != null) {
                                            "image"
                                        } else {
                                            ""
                                        },
                                        columns = settings.searchEngineGridColumns,
                                        rows = settings.searchEngineGridRows,
                                        showLabels = settings.searchEngineShowLabels,
                                        longPressEnabled = longPressEnabled,
                                        showPageIndicator = true,
                                        pageIndicatorTopPadding = SearchPanelPageIndicatorTopPadding,
                                        pageIndicatorBottomPadding = SearchPanelPageIndicatorBottomPadding,
                                        iconShape = settings.searchEngineIconShape,
                                        globalIconShape = settings.globalIconShape,
                                        onEngineClick = { engine, longPressTriggered ->
                                            launchSearchEngine(engine, longPressTriggered)
                                        },
                                    )
                                }
                            }

                            // 搜索框为空时把引擎区换成「固定应用」：此时引擎本来就是禁用态
                            // （`PickResultSearchEngineGridPage` 在 query 为空时不可点），
                            // 换成常用应用等于白捡一个快速启动坞，不影响任何已有功能。
                            // 列数跟随引擎，行数按应用数量自适应，高度不再锁引擎网格。
                            val engineGridBlock: @Composable () -> Unit = {
                                if (showPinnedAppsDock) {
                                    SearchPanelEngineDockCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        // 固定应用坞没有页码条：上下必须对称，否则关掉
                                        // 「显示图标名称」后就是上 10dp / 下 2dp。
                                        topPadding = SearchPanelEngineDockTopPadding,
                                        bottomPadding = SearchPanelEngineDockTopPadding,
                                    ) {
                                        SearchPanelPinnedAppsDock(
                                            items = pinnedItems,
                                            settings = settings,
                                            columns = settings.searchEngineGridColumns,
                                            onLaunchApp = ::launchAppCandidate,
                                            onAppQuickAction = ::handleAppQuickAction,
                                            onRunAction = ::runPinnedActionItem,
                                        )
                                    }
                                } else if (settings.searchPanelShowEngines) {
                                    engineGridBlockContent()
                                }
                            }

                            // 搜索框在底部时：引擎 dock 与搜索框一起做真悬浮，叠在列表之上（列表内容从它们后面滑过）。
                            // 搜索框在顶部时保持原来的布局流，只让操作胶囊悬浮。
                            val floatingBottomChrome = barAtBottom
                            val candidatesAndDockBlock: @Composable ColumnScope.() -> Unit = {
                                Column(
                                    modifier = Modifier
                                        .weight(1f, fill = true)
                                        .fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f, fill = true)
                                            .fillMaxWidth(),
                                    ) {
                                        // 候选列表：底边按卡片圆角裁切，切口被悬浮卡片盖住。
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(SearchPanelCardCorner)),
                                            contentAlignment = if (bottomUpListOrder) {
                                                Alignment.BottomCenter
                                            } else {
                                                Alignment.TopCenter
                                            },
                                        ) {
                                            candidatesContent()
                                        }
                                        if (floatingBottomChrome) {
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .onSizeChanged {
                                                        bottomChromeHeight =
                                                            with(actionPillsDensity) { it.height.toDp() }
                                                    },
                                                verticalArrangement = Arrangement.spacedBy(
                                                    SearchPanelCardVerticalSpacing,
                                                ),
                                            ) {
                                                actionPillsBlock()
                                                engineGridBlock()
                                                searchFieldBlock()
                                            }
                                        } else {
                                            // 搜索框在顶部时，只有操作胶囊悬浮在列表底边。
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .onSizeChanged {
                                                        actionPillsHeight =
                                                            with(actionPillsDensity) { it.height.toDp() }
                                                    },
                                            ) {
                                                actionPillsBlock()
                                            }
                                        }
                                    }
                                    if (!floatingBottomChrome) {
                                        engineGridBlock()
                                    }
                                }
                            }

                            if (floatingBottomChrome) {
                                candidatesAndDockBlock()
                            } else {
                                searchFieldBlock()
                                candidatesAndDockBlock()
                            }
                        }
                    }
                }
            }
            }

        previewFile?.let { previewTarget ->
            FilePreviewBottomSheet(
                deviceFile = previewTarget,
                visibleState = previewVisibilityState,
                onDismissRequest = { dismissPreview() },
                onOpen = {
                    clearPreviewState()
                    if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.openFileEntry
                        ?.invoke(context, previewTarget) == true
                    ) {
                        dismissPanel()
                    }
                },
                onShare = {
                    if (com.slideindex.app.overlay.searchpanel.searchPanelDeps.shareFileEntry
                        ?.invoke(context, previewTarget) { dismissPanel() } == true
                    ) {
                        clearPreviewState()
                    }
                },
            )
        }
    }
}

private suspend fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    ImageDecodeGuard.decodeUri(
        context = context,
        uri = uri,
        maxSidePx = ImageDecodeGuard.MAX_DISPLAY_SIDE_PX,
    )
}

private fun SearchPanelResultSection.icon(): ImageVector = when (this) {
    SearchPanelResultSection.ALL -> Icons.Default.Search
    SearchPanelResultSection.APPS -> Icons.Default.Apps
    SearchPanelResultSection.SHORTCUTS -> Icons.Default.Bolt
    SearchPanelResultSection.CONTACTS -> Icons.Default.Person
    SearchPanelResultSection.FILES -> Icons.Default.Folder
    SearchPanelResultSection.SETTINGS -> Icons.Default.Settings
    SearchPanelResultSection.CLIPBOARD -> Icons.Default.ContentPaste
    SearchPanelResultSection.LIBRARY -> Icons.Default.Bolt
}

private fun SearchPanelResultSection.labelResId(): Int = when (this) {
    SearchPanelResultSection.ALL -> R.string.search_panel_section_all
    SearchPanelResultSection.APPS -> R.string.search_panel_section_apps
    SearchPanelResultSection.SHORTCUTS -> R.string.search_panel_section_shortcuts
    SearchPanelResultSection.CONTACTS -> R.string.search_panel_section_contacts
    SearchPanelResultSection.FILES -> R.string.search_panel_section_files
    SearchPanelResultSection.SETTINGS -> R.string.search_panel_section_settings
    SearchPanelResultSection.CLIPBOARD -> R.string.search_panel_section_clipboard
    SearchPanelResultSection.LIBRARY -> R.string.search_panel_section_library
}
