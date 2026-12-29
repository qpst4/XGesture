package com.slideindex.app.ui

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.freezer.FreezerAppState
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.CloneAppsIndex
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.picker.AppPickerTabRow
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import com.slideindex.app.ui.miuix.MiuixGlassGroupTabRow
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixGlassCapsuleTabRow
import com.slideindex.app.ui.miuix.MiuixScaffoldSearchTabBottomContent
import com.slideindex.app.ui.miuix.consumeExpandableSearchBack
import com.slideindex.app.ui.miuix.miuixPagerListScroll
import com.slideindex.app.ui.miuix.withListContentPadding
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.picker.filterShortcutCatalog
import com.slideindex.app.ui.picker.rememberLoadedShortcutCatalog
import com.slideindex.app.ui.picker.shortcutFolderCardsSection
import com.slideindex.app.ui.picker.systemShortcutCatalogItems
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.picker.appPickerGridItems
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.PinyinHelper
import com.slideindex.app.widget.InstalledAppEntry
import com.slideindex.app.widget.ShortcutEntry
import com.slideindex.app.widget.WidgetAppGroup
import com.slideindex.app.widget.WidgetCatalog
import com.slideindex.app.widget.WidgetPreviewLoader
import com.slideindex.app.widget.WidgetProviderEntry
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.actionconfig.rememberActionConfigController
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.quicklauncher.quickLauncherAddPickerActionItems
import com.slideindex.app.ui.quicklauncher.rememberQuickLauncherFilteredActions
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton

sealed interface WidgetPickerSubScreen {
  data object Main : WidgetPickerSubScreen
  data object BuiltinComponents : WidgetPickerSubScreen
  data class WidgetAppDetail(val group: WidgetAppGroup) : WidgetPickerSubScreen
  data object MyShortcuts : WidgetPickerSubScreen
  data object PresetShortcuts : WidgetPickerSubScreen
  data object PickApp : WidgetPickerSubScreen
  data class PickActivity(val packageName: String) : WidgetPickerSubScreen
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WidgetPickerScreen(
  onBack: () -> Unit,
  onWidgetSelected: ((WidgetProviderEntry) -> Unit)? = null,
  /** 内置组件（Compose 自绘卡片）选择：参数是组件类型，例如 "hot_news"。 */
  onComponentSelected: ((String) -> Unit)? = null,
  configuredAppPackages: Set<String> = emptySet(),
  configuredShortcutKeys: Set<String> = emptySet(),
  configuredActionKeys: Set<String> = emptySet(),
  onToggleApp: ((InstalledAppEntry, Boolean) -> Unit)? = null,
  onToggleShortcut: ((ShortcutEntry, Boolean) -> Unit)? = null,
  onToggleAction: ((GestureAction, Boolean) -> Unit)? = null,
  onAppSelected: ((InstalledAppEntry) -> Unit)? = null,
  onShortcutSelected: ((ShortcutEntry) -> Unit)? = null,
  onActionSelected: ((GestureAction) -> Unit)? = null,
  /** 带名称的动作选择（Shell 命令等需要自定义显示名）。 */
  onActionSelectedWithLabel: ((GestureAction, String) -> Unit)? = null,
  launchCreateShortcut: ((AppShortcutLoader.CreateShortcutHost) -> Unit)? = null,
  enableBackHandler: Boolean = true,
  overlayMode: Boolean = false,
) {
  val context = LocalContext.current
  var selectedTab by remember { mutableIntStateOf(0) }
  val pagerState = rememberPagerState(
    initialPage = selectedTab,
    pageCount = { 4 },
  )
  val pageListStates = remember { List(4) { LazyListState() } }
  val pagerScope = rememberCoroutineScope()
  LaunchedEffect(pagerState.settledPage) {
    selectedTab = pagerState.settledPage
  }
  // 勾选态按目标（包名 + user）记：主实例与分身在面板里是两个条目，互相独立。
  var addedAppPackages by remember(configuredAppPackages) { mutableStateOf(configuredAppPackages) }
  var addedShortcutKeys by remember(configuredShortcutKeys) { mutableStateOf(configuredShortcutKeys) }
  var addedActionKeys by remember(configuredActionKeys) { mutableStateOf(configuredActionKeys) }
  val initialGroups = WidgetCatalog.cachedGroups ?: emptyList()
  val initialInstalledApps = WidgetCatalog.cachedInstalledApps ?: emptyList()
  var groups by remember { mutableStateOf(initialGroups) }
  var installedApps by remember { mutableStateOf(initialInstalledApps) }
  var allApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
  // 冰箱成员的实时状态（按目标）；挑应用时也要像冰箱 / 索引一样显示冻结 / 暂停角标。
  var appStates by remember { mutableStateOf<Map<String, FreezerAppState>>(emptyMap()) }
  var loading by remember { mutableStateOf(initialGroups.isEmpty() && initialInstalledApps.isEmpty()) }
  var searchQuery by remember { mutableStateOf("") }
  var searchExpanded by remember { mutableStateOf(false) }
  val searchFocusRequester = remember { FocusRequester() }
  var subScreen by remember { mutableStateOf<WidgetPickerSubScreen>(WidgetPickerSubScreen.Main) }
  val requestComposite = com.slideindex.app.ui.composite.rememberCompositePickRequester()
  val requestOpenLink = com.slideindex.app.ui.composite.rememberOpenLinkRequester()
  val requestInjectText = com.slideindex.app.inject.rememberInjectTextPickRequester()
  val requestXiaomiMiniWindow =
    com.slideindex.app.ui.gesturepicker.rememberXiaomiMiniWindowPickRequester()
  var pendingMacroPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
  var pendingCursorPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
  val requestCursorPick = com.slideindex.app.textediting.rememberCursorMovementPicker()
  var shellPageVisible by remember { mutableStateOf(false) }
  val submitConfiguredAction: (GestureAction, String?) -> Unit = { action, label ->
    val key = QuickLauncherItemCodec.actionKey(action)
    addedActionKeys = addedActionKeys + key
    when {
      onActionSelectedWithLabel != null && !label.isNullOrBlank() ->
        onActionSelectedWithLabel(action, label)
      onToggleAction != null -> onToggleAction(action, false)
      else -> onActionSelected?.invoke(action)
    }
  }
  val openActionConfig = rememberActionConfigController { action ->
    submitConfiguredAction(action, gestureActionLabelText(context, action))
  }
  val macroPick = pendingMacroPick
com.slideindex.app.ui.gesturepicker.MacroPickDialog(
    show = macroPick != null,
  onDismissRequest = { pendingMacroPick = null },
  onPick = { macro ->
    pendingMacroPick = null
    macroPick?.invoke(GestureAction.RunMacro(macro.id))
  },
)


  val settingsRepository = com.slideindex.app.ui.compose.rememberSettingsRepository()
  val appSettings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = com.slideindex.app.settings.AppSettings())
  if (shellPageVisible) {
    com.slideindex.app.ui.GestureExecuteShellCommandScreen(
      initialCommand = "",
      shellCommands = appSettings.shellCommands,
      onBack = { shellPageVisible = false },
      onConfirm = { command ->
        val name = appSettings.shellCommands
          .firstOrNull { it.command.trim() == command.trim() }
          ?.label
        shellPageVisible = false
        submitConfiguredAction(GestureAction.ExecuteShellCommand(command), name)
      },
    )
    return
  }

  // 「小组件弹出窗口」的动作正文是页 id：多页时要先让用户挑一页。
  // Activity 宿主弹 Dialog；浮层宿主（type 2038）弹不了平台 Dialog，改成在 Main 分支里
  // 整块画 WidgetPanelPagePickOverlay（见下方 SettingsLazyScreenScaffold 之后）。
  val widgetPanelPages = remember(appSettings.widgetPanelPages) {
    com.slideindex.app.widget.WidgetPanelDefaults.effectivePages(appSettings.widgetPanelPages)
  }
  var pendingWidgetPanelPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
  val requestWidgetPanel: (((GestureAction) -> Unit) -> Unit) = { onPicked ->
    val only = widgetPanelPages.singleOrNull()
    if (widgetPanelPages.size <= 1) {
      // 只有一页时不用多问一步，与手势选择器一致。
      onPicked(GestureAction.WidgetPopupOverlay(only?.id?.toString().orEmpty()))
    } else {
      pendingWidgetPanelPick = onPicked
    }
  }

  if (!overlayMode) {
    com.slideindex.app.ui.gesturepicker.WidgetPanelPagePickDialog(
      show = pendingWidgetPanelPick != null,
      pages = widgetPanelPages,
      selectedPageId = null,
      onDismissRequest = { pendingWidgetPanelPick = null },
      onPick = { page ->
        val callback = pendingWidgetPanelPick
        pendingWidgetPanelPick = null
        callback?.invoke(GestureAction.WidgetPopupOverlay(page.id.toString()))
      },
    )
  }

  val activityShortcuts = appSettings.activityShortcuts
  val appRepository = rememberAppRepository()

  LaunchedEffect(Unit) {
    if (groups.isEmpty() && installedApps.isEmpty()) {
      loading = true
    }
    withContext(Dispatchers.IO) {
      val loadedGroups = WidgetCatalog.loadGroups(context)
      groups = loadedGroups
      val loadedApps = WidgetCatalog.loadInstalledApps(context, force = false)
      installedApps = loadedApps
      android.util.Log.i(
        "WidgetPicker",
        "installed=${loadedApps.size} clones=${loadedApps.count { it.cloneUserId > 0 }}",
      )
    }
    loading = false
    withContext(Dispatchers.IO) {
      val loadedAll = appRepository.loadApps(force = false)
      allApps = loadedAll
    }
  }

  val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
  LaunchedEffect(installedApps, appSettings.freezerAppPackages) {
    val targets = appSettings.freezerAppPackages
    appStates = if (targets.isEmpty()) {
      emptyMap()
    } else {
      withContext(Dispatchers.IO) {
        buildMap {
          installedApps.forEach { entry ->
            val key = AppTarget.encode(entry.packageName, entry.cloneUserId)
            if (key in targets) {
              put(
                key,
                FreezerOperations.stateOf(
                  context,
                  AppTarget(entry.packageName, entry.cloneUserId),
                ),
              )
            }
          }
        }
      }
    }
  }

  var pendingCreateHost by remember { mutableStateOf<AppShortcutLoader.CreateShortcutHost?>(null) }
  val createLauncher = if (activityResultRegistryOwner != null) {
    rememberLauncherForActivityResult(
      ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      val host = pendingCreateHost
      pendingCreateHost = null
      if (result.resultCode != Activity.RESULT_OK || host == null) return@rememberLauncherForActivityResult
      val created = AppShortcutLoader.parseCreateShortcutResult(host.packageName, result.data, context)
        ?: return@rememberLauncherForActivityResult
      // 和快速启动器一致：先把回传的自定义图标抓下来（位图 extra），存盘并记进覆盖表。
      val capturedPath = com.slideindex.app.activity.ShortcutIconCapture.captureFromIntent(
        context,
        created.iconProviderIntent ?: created.shortcutIntent,
      )
      val overrideKey = created.intentUri
        ?.takeIf { it.isNotBlank() }
        ?.let { "intent:$it" }
        ?: created.componentFlat?.takeIf { it.isNotBlank() }
      com.slideindex.app.activity.ShortcutIconOverrideStore.put(context, overrideKey, capturedPath)
      val capturedBitmap = capturedPath?.let {
        com.slideindex.app.activity.ShortcutIconStorage.loadBitmap(context, it)
      }?.asImageBitmap()
      val legacyBitmap = created.iconProviderIntent?.legacyShortcutIconBitmap()
        ?: created.shortcutIntent?.legacyShortcutIconBitmap()
      val entry = ShortcutEntry(
        packageName = created.hostPackageName,
        shortcutId = "created_${created.label.hashCode()}",
        label = created.label,
        sortKey = created.label,
        initialKey = "",
        iconBitmap = capturedBitmap ?: legacyBitmap?.asImageBitmap(),
        intentUri = created.intentUri.orEmpty(),
      )
      addedShortcutKeys = addedShortcutKeys + (created.hostPackageName + "/" + created.intentUri.orEmpty())
      if (onToggleShortcut != null) {
        onToggleShortcut(entry, false)
      } else {
        onShortcutSelected?.invoke(entry)
      }
    }
  } else null

  // 子页（小组件详情 / 我的直达 / 选应用…）直接切换：整页导航由各宿主的 NavHost / 返回键负责，
  // 这里不再用动画容器冒充页面转场（AGENTS 5.4）。
  if (pendingCursorPick != null) {
    com.slideindex.app.textediting.CursorMovementInlinePicker(
      onCancel = { pendingCursorPick = null },
      onPick = { movement ->
        val callback = pendingCursorPick
        pendingCursorPick = null
        callback?.invoke(GestureAction.MoveCursor(movement))
      },
    )
    return
  }
  when (val currentSub = subScreen) {
      WidgetPickerSubScreen.BuiltinComponents -> {
        BuiltinComponentPickerDetailScreen(
          onBack = { subScreen = WidgetPickerSubScreen.Main },
          onComponentSelected = { type -> onComponentSelected?.invoke(type) },
          enableBackHandler = enableBackHandler,
          overlayMode = overlayMode,
        )
      }
      is WidgetPickerSubScreen.WidgetAppDetail -> {
        WidgetAppDetailScreen(
          group = currentSub.group,
          onBack = { subScreen = WidgetPickerSubScreen.Main },
          onWidgetSelected = onWidgetSelected,
          enableBackHandler = enableBackHandler,
          overlayMode = overlayMode,
        )
      }
      WidgetPickerSubScreen.MyShortcuts -> {
        MyShortcutsFolderScreen(
          activityShortcuts = activityShortcuts,
          onBack = { subScreen = WidgetPickerSubScreen.Main },
          onBrowseNewShortcut = { subScreen = WidgetPickerSubScreen.PickApp },
          configuredShortcutKeys = addedShortcutKeys,
          onToggle = { item, added ->
            val key = QuickLauncherItemCodec.shortcutItemKey(item).orEmpty()
            addedShortcutKeys = if (added) addedShortcutKeys - key else addedShortcutKeys + key
            // 「我的直达」/预设快捷方式：不能把编码后的 payload 当包名/intent 存，
            // 要还原成 ActivityShortcut，再用真实包名 / shortcutId / intent URI。
            val managedShortcut =
              com.slideindex.app.activity.activityShortcutFromQuickLauncherItem(item)
            val entry = ShortcutEntry(
              packageName = managedShortcut?.packageName
                ?: item.payload.substringBefore('/'),
              shortcutId = managedShortcut?.shortcutId.orEmpty(),
              label = managedShortcut?.label ?: item.label,
              sortKey = item.label,
              initialKey = "",
              iconBitmap = null,
              intentUri = managedShortcut?.intentUris?.firstOrNull().orEmpty(),
            )
            if (onToggleShortcut != null) {
              onToggleShortcut(entry, added)
            } else if (onShortcutSelected != null) {
              onShortcutSelected(entry)
            }
          },
          onSelectShortcutEntry = { entry ->
            onShortcutSelected?.invoke(entry)
          },
          enableBackHandler = enableBackHandler,
          overlayMode = overlayMode,
        )
      }
      WidgetPickerSubScreen.PresetShortcuts -> {
        PresetShortcutsFolderScreen(
          onBack = { subScreen = WidgetPickerSubScreen.Main },
          configuredShortcutKeys = addedShortcutKeys,
          onToggle = { item, added ->
            val key = QuickLauncherItemCodec.shortcutItemKey(item).orEmpty()
            addedShortcutKeys = if (added) addedShortcutKeys - key else addedShortcutKeys + key
            // 「我的直达」/预设快捷方式：不能把编码后的 payload 当包名/intent 存，
            // 要还原成 ActivityShortcut，再用真实包名 / shortcutId / intent URI。
            val managedShortcut =
              com.slideindex.app.activity.activityShortcutFromQuickLauncherItem(item)
            val entry = ShortcutEntry(
              packageName = managedShortcut?.packageName
                ?: item.payload.substringBefore('/'),
              shortcutId = managedShortcut?.shortcutId.orEmpty(),
              label = managedShortcut?.label ?: item.label,
              sortKey = item.label,
              initialKey = "",
              iconBitmap = null,
              intentUri = managedShortcut?.intentUris?.firstOrNull().orEmpty(),
            )
            if (onToggleShortcut != null) {
              onToggleShortcut(entry, added)
            } else if (onShortcutSelected != null) {
              onShortcutSelected(entry)
            }
          },
          onSelectShortcutEntry = { entry ->
            onShortcutSelected?.invoke(entry)
          },
          enableBackHandler = enableBackHandler,
          overlayMode = overlayMode,
        )
      }
      WidgetPickerSubScreen.PickApp -> {
        ActivityShortcutPickAppScreen(
          onBack = { subScreen = WidgetPickerSubScreen.MyShortcuts },
          onSelectApp = { app ->
            subScreen = WidgetPickerSubScreen.PickActivity(app.packageName)
          },
          enableBackHandler = enableBackHandler,
        )
      }
      is WidgetPickerSubScreen.PickActivity -> {
        ActivityShortcutPickActivityScreen(
          packageName = currentSub.packageName,
          onBack = { subScreen = WidgetPickerSubScreen.PickApp },
          onSelectActivity = { activity ->
            val entry = ShortcutEntry(
              packageName = activity.packageName,
              shortcutId = "${activity.packageName}/${activity.className}",
              label = activity.label,
              sortKey = activity.label,
              initialKey = "",
              iconBitmap = null,
              intentUri = "",
            )
            val key = "${activity.packageName}/${activity.className}"
            addedShortcutKeys = addedShortcutKeys + key
            if (onToggleShortcut != null) {
              onToggleShortcut(entry, false)
            } else {
              onShortcutSelected?.invoke(entry)
            }
          },
          enableBackHandler = enableBackHandler,
        )
      }
      WidgetPickerSubScreen.Main -> {

  val filteredGroups = remember(groups, searchQuery) {
    val query = searchQuery.trim().lowercase()
    if (query.isEmpty()) return@remember groups
    groups.mapNotNull { group ->
      val appMatches = group.appLabel.lowercase().contains(query) ||
        PinyinHelper.sortKey(group.appLabel).contains(query) ||
        PinyinHelper.initialKey(group.appLabel).contains(query) ||
        group.packageName.lowercase().contains(query)
      val widgets = group.widgets.filter { widget ->
        appMatches ||
          widget.widgetLabel.lowercase().contains(query) ||
          PinyinHelper.sortKey(widget.widgetLabel).contains(query) ||
          PinyinHelper.initialKey(widget.widgetLabel).contains(query) ||
          widget.packageName.lowercase().contains(query)
      }
      if (widgets.isEmpty()) null else group.copy(widgets = widgets)
    }
  }

  val filteredApps = remember(installedApps, searchQuery) {
    val query = searchQuery.trim().lowercase()
    if (query.isEmpty()) {
      installedApps
    } else {
      installedApps.filter {
        it.appLabel.lowercase().contains(query) ||
          it.sortKey.contains(query) ||
          it.initialKey.contains(query) ||
          it.packageName.lowercase().contains(query)
      }
    }
    // 不要按包名去重：主实例与分身同包名，去重会把分身整条吞掉
    // （列表 key 已经带 userId，重复 key 的问题不存在了）。
  }

  val loadedCatalog = rememberLoadedShortcutCatalog(allApps)
  val filteredCatalog = remember(loadedCatalog.catalog, searchQuery) {
    filterShortcutCatalog(loadedCatalog.catalog, searchQuery)
  }
  val filteredActions = rememberQuickLauncherFilteredActions(searchQuery)
  val groupTabs = remember(filteredActions) {
    com.slideindex.app.ui.ActionCenterTab.entries.filter { tab ->
      filteredActions.any { com.slideindex.app.ui.ActionCenterCatalog.tabFor(it.type) == tab }
    }
        .sortedBy { if (it == com.slideindex.app.ui.ActionCenterTab.ENTRY_ONLY) 0 else 1 }
  }
  var selectedGroupKey by rememberSaveable { mutableStateOf("") }
  val groupKeys = remember(groupTabs) { groupTabs.map { it.name } }
  val resolvedGroupKey = selectedGroupKey.takeIf { it in groupKeys } ?: groupKeys.firstOrNull()
  val resolvedGroupTab = groupTabs.firstOrNull { it.name == resolvedGroupKey }
  val hasGroupTabs = searchQuery.isBlank() && groupKeys.size > 1
  val actionsLibraryTab = if (hasGroupTabs) resolvedGroupTab else null
  val showGroupTabs = pagerState.targetPage == 3 && hasGroupTabs
  val groupLabels = groupTabs.map { tab ->
    stringResource(tab.labelRes)
  }

  val appsByPackage = remember(allApps) { allApps.associateBy { it.packageName } }

  val handleBack: () -> Unit = {
    if (
      !consumeExpandableSearchBack(
        expanded = searchExpanded,
        query = searchQuery,
        onExpandedChange = { searchExpanded = it },
        onQueryChange = { searchQuery = it },
      )
    ) {
      onBack()
    }
  }

  // 整页/浮层的列表内容都由本页自己画行，scaffold 只给系统 insets，
  // 所以这里必须显式给 12dp，否则分组标题与卡片会贴边（选择小部件/我的直达）。
  val listHPadding = PickerListOverlayHorizontalPadding

  Box(modifier = Modifier.fillMaxSize()) {
  SettingsLazyScreenScaffold(
    title = stringResource(R.string.widget_picker_title),
    onBack = handleBack,
    enableBackHandler = enableBackHandler,
    listState = pageListStates.getOrNull(pagerState.currentPage),
    modifier = Modifier.fillMaxSize(),
    actions = {
      MiuixExpandableSearchIconAction(
        expanded = searchExpanded,
        query = searchQuery,
        onExpandedChange = { searchExpanded = it },
        onQueryChange = { searchQuery = it },
      )
    },
    bottomContent = {
      MiuixScaffoldSearchTabBottomContent(
        searchExpanded = searchExpanded,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        focusRequester = searchFocusRequester,
        hintResId = R.string.widget_picker_search_hint,
        tabContent = {
          Column {
            val mainTabs = listOf(
              stringResource(R.string.widget_tab_widgets),
              stringResource(R.string.widget_tab_apps),
              stringResource(R.string.widget_tab_shortcuts),
              stringResource(R.string.action_picker_tab_actions),
            )
            val barBackdrop = LocalMiuixScreenBackdrop.current
            if (barBackdrop != null) {
              MiuixGlassCapsuleTabRow(
                tabs = mainTabs,
                selectedIndex = pagerState.targetPage,
                onSelect = { index ->
                  pagerScope.launch {
                    pagerState.springAnimateToPage(index)
                  }
                },
                backdrop = barBackdrop,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              )
            } else {
              AppPickerTabRow(
                tabs = mainTabs,
                selectedTabIndex = pagerState.targetPage,
                onTabSelected = { index ->
                  pagerScope.launch {
                    pagerState.springAnimateToPage(index)
                  }
                },
                scrollable = false,
                height = 40.dp,
                cornerRadius = 15.dp,
              )
            }
            if (showGroupTabs) {
              MiuixTabRowBottomContent(
                horizontalPadding = 0.dp,
                topPadding = 12.dp,
                bottomPadding = 0.dp,
              ) {
                val barBackdrop = LocalMiuixScreenBackdrop.current
                if (barBackdrop != null) {
                  MiuixGlassCapsuleTabRow(
                    tabs = groupLabels,
                    selectedIndex = groupKeys.indexOf(resolvedGroupKey),
                    onSelect = { index -> selectedGroupKey = groupKeys[index] },
                    backdrop = barBackdrop,
                    modifier = Modifier.fillMaxWidth(),
                  )
                } else {
                  MiuixGlassGroupTabRow(
                    labels = groupLabels,
                    selectedIndex = groupKeys.indexOf(resolvedGroupKey),
                    onSelect = { index -> selectedGroupKey = groupKeys[index] },
                  )
                }
              }
            }
          }
        },
      )
    },
    body = { innerPadding ->
      val layoutDirection = LocalLayoutDirection.current
      val pageContentPadding = innerPadding.withListContentPadding(layoutDirection)
      val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
      )
      HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = true,
        verticalAlignment = Alignment.Top,
        pageSpacing = 12.dp,
        flingBehavior = flingBehavior,
        key = { it },
      ) { page ->
        LazyColumn(
          state = pageListStates[page],
          modifier = Modifier
            .fillMaxSize()
            .miuixPagerListScroll(),
          contentPadding = pageContentPadding,
          overscrollEffect = null,
        ) {
          // 内置组件入口：放在「小组件」页最上方，以本 App 分组行 + 横向实时预览展示，点击进入二列网格页。
          if (page == 0 && onComponentSelected != null && searchQuery.isBlank()) {
            item(key = "builtin_components_group") {
              BuiltinComponentGroupSection(
                onOpenAll = { subScreen = WidgetPickerSubScreen.BuiltinComponents },
                onSelect = onComponentSelected,
                horizontalPadding = listHPadding,
              )
              Spacer(modifier = Modifier.height(16.dp))
            }
          }
          when {
            page == 0 && loading && groups.isEmpty() -> {
              item(key = "widget_loading_groups") {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator()
                }
              }
            }
            page == 1 && loading && installedApps.isEmpty() -> {
              item(key = "widget_loading_apps") {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator()
                }
              }
            }
            page == 0 && filteredGroups.isEmpty() -> {
              item(key = "widget_empty_groups") {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = stringResource(R.string.widget_picker_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            page == 1 && filteredApps.isEmpty() -> {
              item(key = "widget_empty_apps") {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = stringResource(R.string.widget_picker_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            page == 0 -> {
              items(filteredGroups, key = { it.packageName }) { group ->
                WidgetAppGroupSection(
                  group = group,
                  onOpenApp = { subScreen = WidgetPickerSubScreen.WidgetAppDetail(group) },
                  onSelect = onWidgetSelected,
                  horizontalPadding = listHPadding,
                )
                Spacer(modifier = Modifier.height(16.dp))
              }
            }
            page == 1 -> {
              // 注意：这里在 LazyListScope 里，不能用 remember（不是 Composable 上下文）。
              val gridApps = filteredApps.map { entry ->
                val key = AppTarget.encode(entry.packageName, entry.cloneUserId)
                val state = appStates[key]
                AppInfo(
                  packageName = entry.packageName,
                  label = if (entry.cloneUserId > 0) {
                    CloneAppsIndex.labelForUser(context, entry.cloneUserId, entry.appLabel)
                  } else {
                    entry.appLabel
                  },
                  letter = entry.initialKey.firstOrNull() ?: '#',
                  pinyinKey = entry.sortKey,
                  cloneUserId = entry.cloneUserId,
                  isFrozen = state?.isFrozen ?: false,
                  isPaused = state?.isPaused ?: false,
                )
              }
              appPickerGridItems(
                apps = gridApps,
                selectedKeys = addedAppPackages,
                onAppClick = { app ->
                  val entry = filteredApps.firstOrNull {
                    it.packageName == app.packageName && it.cloneUserId == app.cloneUserId
                  }
                  if (entry != null) {
                    val appKey = AppTarget.encode(entry.packageName, entry.cloneUserId)
                    val wasAdded = appKey in addedAppPackages
                    addedAppPackages = if (wasAdded) addedAppPackages - appKey else addedAppPackages + appKey
                    if (onToggleApp != null) {
                      onToggleApp(entry, wasAdded)
                    } else if (onAppSelected != null) {
                      onAppSelected(entry)
                    }
                  }
                },
              )
            }
            page == 2 -> {
              if (searchQuery.isBlank()) {
                shortcutFolderCardsSection(
                  activityShortcutsCount = activityShortcuts.size,
                  onOpenMyShortcuts = { subScreen = WidgetPickerSubScreen.MyShortcuts },
                  onOpenPresetShortcuts = { subScreen = WidgetPickerSubScreen.PresetShortcuts },
                  horizontalPadding = listHPadding,
                )
              }
              systemShortcutCatalogItems(
                filtered = filteredCatalog,
                appsByPackage = appsByPackage,
                loading = loadedCatalog.loading,
                scanProgress = loadedCatalog.scanProgress,
                searchQuery = searchQuery,
                loadingItemKey = "widget-shortcut-loading",
                emptyItemKey = "widget-shortcut-empty",
                onCreateHostClick = { host ->
                  if (launchCreateShortcut != null) {
                    launchCreateShortcut(host)
                  } else if (createLauncher != null) {
                    pendingCreateHost = host
                    runCatching { createLauncher.launch(host.createIntent()) }
                      .onFailure { pendingCreateHost = null }
                  } else {
                    com.slideindex.app.service.CreateShortcutTrampoline.launch(
                      context = context,
                      host = host,
                      onPrepare = {
                        onBack()
                      },
                      onResult = { created ->
                        if (created != null) {
                          val createdIcon = created.iconProviderIntent?.legacyShortcutIconBitmap()
                            ?: created.shortcutIntent?.legacyShortcutIconBitmap()
                          val overrideKey = created.intentUri
                            ?.takeIf { it.isNotBlank() }
                            ?.let { "intent:$it" }
                            ?: created.componentFlat?.takeIf { it.isNotBlank() }
                          com.slideindex.app.activity.ShortcutIconOverrideStore.put(
                            context,
                            overrideKey,
                            com.slideindex.app.activity.ShortcutIconCapture.captureFromIntent(
                              context,
                              created.iconProviderIntent ?: created.shortcutIntent,
                            ),
                          )
                          val entry = ShortcutEntry(
                            packageName = created.hostPackageName,
                            shortcutId = "created_${created.label.hashCode()}",
                            label = created.label,
                            sortKey = created.label,
                            initialKey = "",
                            iconBitmap = createdIcon?.asImageBitmap(),
                            intentUri = created.intentUri.orEmpty(),
                          )
                          val scKey = created.hostPackageName + "/" + created.intentUri.orEmpty()
                          addedShortcutKeys = addedShortcutKeys + scKey
                          if (onToggleShortcut != null) {
                            onToggleShortcut(entry, false)
                          } else {
                            onShortcutSelected?.invoke(entry)
                          }
                        }
                      },
                    )
                  }
                },
                shortcutRowContent = { group, shortcut, segmentIndex, segmentCount ->
                  val intentUri = shortcut.intentUris?.firstOrNull().orEmpty()
                  val shortcutId = shortcut.shortcutId ?: shortcut.label
                  val scKey = group.app.packageName + "/" + (shortcut.shortcutId.takeUnless { it.isNullOrBlank() } ?: intentUri)
                  val entry = ShortcutEntry(
                    packageName = group.app.packageName,
                    shortcutId = shortcutId,
                    label = shortcut.label,
                    sortKey = shortcut.label,
                    initialKey = "",
                    iconBitmap = null,
                    intentUri = intentUri,
                  )
                  val isAdded = scKey in addedShortcutKeys || addedShortcutKeys.any { it.startsWith(group.app.packageName) && (it.contains(shortcutId) || (intentUri.isNotBlank() && it.contains(intentUri))) }
                  Md3PickerListRow(
                    segmentIndex = segmentIndex,
                    segmentCount = segmentCount,
                    title = shortcut.label,
                    subtitle = shortcut.targetComponent?.takeIf { it.isNotBlank() },
                    selected = isAdded,
                    trailingMode = PickerTrailingMode.Toggle,
                    onClick = {
                      val nextAdded = !isAdded
                      addedShortcutKeys = if (nextAdded) addedShortcutKeys + scKey else addedShortcutKeys - scKey
                      if (onToggleShortcut != null) {
                        onToggleShortcut(entry, isAdded)
                      } else if (onShortcutSelected != null) {
                        onShortcutSelected(entry)
                      }
                    },
                    leadingContent = { Md3PickerAppLeading(group.app) },
                    trailingChip = shortcutKindChip(shortcut.kind),
                  )
                },
              )
            }
            page == 3 -> {
              quickLauncherAddPickerActionItems(
                filtered = filteredActions,
                libraryTab = actionsLibraryTab,
                configuredActionKeys = addedActionKeys,
                onToggleItem = { item, added ->
                  val action = QuickLauncherItemCodec.parseActionPayload(item.payload)
                  if (action != null) {
                    val key = QuickLauncherItemCodec.actionKey(action)
                    addedActionKeys = if (added) addedActionKeys - key else addedActionKeys + key
                    if (onToggleAction != null) {
                      onToggleAction(action, added)
                    } else if (onActionSelected != null) {
                      onActionSelected(action)
                    }
                  }
                },
                onOpenExecuteShellCommand = { openActionConfig(GestureAction.ExecuteShellCommand("")) },
                onOpenQuickWheel = { openActionConfig(GestureAction.QuickWheel()) },
                onOpenQuickLauncher = { openActionConfig(GestureAction.QuickLauncher()) },
                onRequestOpenLink = requestOpenLink,
                onRequestComposite = requestComposite,
                onRequestInjectText = requestInjectText,
                onRequestXiaomiMiniWindow = requestXiaomiMiniWindow,
                onRequestRunMacro = { onPicked -> pendingMacroPick = onPicked },
                onRequestWidgetPanel = requestWidgetPanel,
                onOpenSimulateKeyEvent = { openActionConfig(GestureAction.SimulateKeyEvent()) },
                onRequestMoveCursor = { callback ->
                  if (overlayMode) pendingCursorPick = callback else requestCursorPick(callback)
                },
                searchQuery = searchQuery,
              )
            }
          }
        }
      }
    },
  )

    // 浮层兜底路径（Activity 起不来时才走）：type 2038 里弹不了平台 Dialog，
    // 这里用「整块换内容」的页列表；「取消」回列表，硬件返回仍由浮层宿主关整页。
    if (overlayMode) {
      val pending = pendingWidgetPanelPick
      if (pending != null) {
        Surface(
          modifier = Modifier
            .fillMaxSize()
            // 吃掉下层页面的点击：否则页列表的空白处会穿透到下面的 tab / 列表。
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
          color = MaterialTheme.colorScheme.surface,
        ) {
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 12.dp),
          ) {
            com.slideindex.app.ui.gesturepicker.WidgetPanelPagePickOverlay(
              pages = widgetPanelPages,
              initialPageId = null,
              listHeight = maxHeight,
              onBack = { pendingWidgetPanelPick = null },
              onConfirm = { page ->
                pendingWidgetPanelPick = null
                pending(GestureAction.WidgetPopupOverlay(page.id.toString()))
              },
            )
          }
        }
      }
    }
  }
    }
  }
}

@Composable
private fun WidgetAppGroupSection(
  group: WidgetAppGroup,
  onOpenApp: () -> Unit,
  onSelect: ((WidgetProviderEntry) -> Unit)? = null,
  horizontalPadding: androidx.compose.ui.unit.Dp = PickerListHorizontalPadding,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalPadding),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenApp)
        .padding(vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (group.appIcon != null) {
        Md3PickerDrawableLeading(
          drawable = group.appIcon,
          contentDescription = group.appLabel,
          cacheKey = group.packageName,
        )
      } else {
        Md3PickerPackageLeading(
          packageName = group.packageName,
          contentDescription = group.appLabel,
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = group.appLabel,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = pluralStringResource(R.plurals.widget_group_count, group.widgets.size, group.widgets.size),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = stringResource(R.string.cd_view_all),
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(horizontal = 4.dp),
    ) {
      items(
        count = group.widgets.size,
        key = { index -> "${group.widgets[index].provider.provider.flattenToString()}_${group.widgets[index].widgetLabel}_${group.widgets[index].spanX}x${group.widgets[index].spanY}_$index" },
      ) { index ->
        val widget = group.widgets[index]
        WidgetPreviewCard(
          widget = widget,
          onClick = { onSelect?.invoke(widget) },
        )
      }
    }
  }
}

@Composable
private fun WidgetPreviewCard(
  widget: WidgetProviderEntry,
  onClick: () -> Unit,
) {
  val context = LocalContext.current
  var previewBitmap by remember(widget.provider) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(widget.provider) {
    withContext(Dispatchers.IO) {
      previewBitmap = WidgetPreviewLoader.loadPreviewBitmap(context, widget.provider, 200)
    }
  }

  Surface(
    modifier = Modifier
      .width(160.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(100.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        val b = previewBitmap
        if (b != null) {
          Image(
            bitmap = b.asImageBitmap(),
            contentDescription = widget.widgetLabel,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
          )
        } else {
          Icon(
            imageVector = Icons.Default.Widgets,
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = widget.widgetLabel,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )

      Text(
        text = "${widget.spanX}×${widget.spanY}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetAppDetailScreen(
  group: WidgetAppGroup,
  onBack: () -> Unit,
  onWidgetSelected: ((WidgetProviderEntry) -> Unit)? = null,
  enableBackHandler: Boolean = true,
  overlayMode: Boolean = false,
) {
  // 整页/浮层的列表内容都由本页自己画行，scaffold 只给系统 insets，
  // 所以这里必须显式给 12dp，否则分组标题与卡片会贴边（选择小部件/我的直达）。
  val listHPadding = PickerListOverlayHorizontalPadding
  val widgetCountLabel = pluralStringResource(
    R.plurals.widget_group_count,
    group.widgets.size,
    group.widgets.size,
  )

  SettingsScreenScaffold(
    title = group.appLabel,
    onBack = onBack,
    enableBackHandler = enableBackHandler,
    overlayMode = overlayMode,
    scrollContent = false,
    modifier = Modifier.fillMaxSize(),
    body = { innerPadding ->
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
          start = listHPadding,
          end = listHPadding,
          top = innerPadding.calculateTopPadding() + 8.dp,
          bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "app-detail-count", span = { GridItemSpan(maxLineSpan) }) {
          Text(
            text = widgetCountLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
          )
        }
        itemsIndexed(
          items = group.widgets,
          key = { index, item -> "${item.provider.provider.flattenToString()}_${item.widgetLabel}_${item.spanX}x${item.spanY}_$index" },
        ) { _, widget ->
          WidgetDetailCard(
            widget = widget,
            onClick = { onWidgetSelected?.invoke(widget) },
          )
        }
      }
    },
  )
}

@Composable
private fun WidgetDetailCard(
  widget: WidgetProviderEntry,
  onClick: () -> Unit,
) {
  val context = LocalContext.current
  var previewBitmap by remember(widget.provider) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(widget.provider) {
    withContext(Dispatchers.IO) {
      previewBitmap = WidgetPreviewLoader.loadPreviewBitmap(context, widget.provider, 300)
    }
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(110.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        val b = previewBitmap
        if (b != null) {
          Image(
            bitmap = b.asImageBitmap(),
            contentDescription = widget.widgetLabel,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
          )
        } else {
          Icon(
            imageVector = Icons.Default.Widgets,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = widget.widgetLabel,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )

      Text(
        text = "${widget.spanX}×${widget.spanY}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BuiltinComponentGroupSection(
  onOpenAll: () -> Unit,
  onSelect: (String) -> Unit,
  horizontalPadding: androidx.compose.ui.unit.Dp = PickerListHorizontalPadding,
) {
  val context = LocalContext.current
  val items = com.slideindex.app.widget.component.BuiltinComponentCatalog.ALL
  val settings = remember(context) {
    com.slideindex.app.overlay.panels.PanelRuntimeHooks
      .settingsSnapshot?.invoke(context) ?: com.slideindex.app.settings.AppSettings()
  }
  val customWidgets = remember(settings.customWidgetsJson) {
    com.slideindex.app.settings.CustomWidgetCodec.decode(settings.customWidgetsJson)
  }
  val totalCount = items.size + customWidgets.size
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalPadding),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenAll)
        .padding(vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Md3PickerPackageLeading(
        packageName = context.packageName,
        contentDescription = stringResource(R.string.builtin_component_gallery_title),
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.builtin_component_gallery_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = pluralStringResource(R.plurals.widget_group_count, totalCount, totalCount),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = stringResource(R.string.cd_view_all),
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(horizontal = 4.dp),
    ) {
      items(
        count = customWidgets.size,
        key = { index -> "custom_${customWidgets[index].id}" },
      ) { index ->
        val config = customWidgets[index]
        CustomWidgetPreviewTile(
          config = config,
          settings = settings,
          onClick = {
            onSelect(
              com.slideindex.app.widget.component.BuiltinComponentCatalog.customComponentType(config.id),
            )
          },
        )
      }
      items(
        count = items.size,
        key = { index -> items[index].type },
      ) { index ->
        val spec = items[index]
        BuiltinComponentPreviewTile(
          spec = spec,
          onClick = { onSelect(spec.type) },
        )
      }
    }
  }
}

@Composable
private fun BuiltinComponentPickerDetailScreen(
  onBack: () -> Unit,
  onComponentSelected: (String) -> Unit,
  enableBackHandler: Boolean = true,
  overlayMode: Boolean = false,
) {
  val context = LocalContext.current
  val listHPadding = PickerListOverlayHorizontalPadding
  val items = com.slideindex.app.widget.component.BuiltinComponentCatalog.ALL
  val settings = remember(context) {
    com.slideindex.app.overlay.panels.PanelRuntimeHooks
      .settingsSnapshot?.invoke(context) ?: com.slideindex.app.settings.AppSettings()
  }
  val customWidgets = remember(settings.customWidgetsJson) {
    com.slideindex.app.settings.CustomWidgetCodec.decode(settings.customWidgetsJson)
  }
  val totalCount = items.size + customWidgets.size
  val itemCountLabel = pluralStringResource(R.plurals.widget_group_count, totalCount, totalCount)
  SettingsScreenScaffold(
    title = stringResource(R.string.builtin_component_gallery_title),
    onBack = onBack,
    enableBackHandler = enableBackHandler,
    overlayMode = overlayMode,
    scrollContent = false,
    modifier = Modifier.fillMaxSize(),
    body = { innerPadding ->
      BuiltinComponentGalleryGrid(
        onSelectComponent = { spec -> onComponentSelected(spec.type) },
        customWidgets = customWidgets,
        settings = settings,
        onSelectCustomWidget = { config ->
          onComponentSelected(
            com.slideindex.app.widget.component.BuiltinComponentCatalog.customComponentType(config.id),
          )
        },
        modifier = Modifier.fillMaxSize(),
        sectionHeader = itemCountLabel,
        contentPadding = PaddingValues(
          start = listHPadding,
          end = listHPadding,
          top = innerPadding.calculateTopPadding() + 8.dp,
          bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
      )
    },
  )
}

private const val LEGACY_EXTRA_SHORTCUT_ICON = "android.intent.extra.shortcut.ICON"

private fun android.content.Intent.legacyShortcutIconBitmap(): android.graphics.Bitmap? =
  androidx.core.content.IntentCompat.getParcelableExtra(
    this,
    LEGACY_EXTRA_SHORTCUT_ICON,
    android.graphics.Bitmap::class.java,
  )
