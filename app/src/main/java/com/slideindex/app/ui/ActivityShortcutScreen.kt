package com.slideindex.app.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.Shortcut
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.activity.ActivityShortcutCatalog
import com.slideindex.app.activity.ActivityShortcutKind
import com.slideindex.app.activity.ActivityShortcutLauncher
import com.slideindex.app.activity.ActivityShortcutPinHelper
import com.slideindex.app.activity.ActivityShortcutPinResult
import com.slideindex.app.activity.ActivityShortcutPreset
import com.slideindex.app.activity.ManagedShortcutIconResolver
import com.slideindex.app.activity.ShortcutIconPackBridge
import com.slideindex.app.activity.ShortcutIconStorage
import com.slideindex.app.activity.subtitleDetail
import com.slideindex.app.iconpack.IconPackTarget
import com.slideindex.app.service.IconPackPickerTrampolineActivity
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.MiuixHintText
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.util.PackageActivityResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import com.slideindex.app.ui.miuix.MiuixGlassIconDropdown
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActivityShortcutScreen(
    settings: AppSettings,
    /** null = 作为 tab 根页使用（不显示返回箭头）。 */
    onBack: (() -> Unit)?,
    onSaveShortcuts: (List<ActivityShortcut>) -> Unit,
    onAdd: () -> Unit,
    onAddAppShortcut: () -> Unit,
    onAddShellCommand: () -> Unit,
    onAddImage: () -> Unit = {},
    onAddFile: () -> Unit = {},
    onOpenPresets: () -> Unit,
    onEdit: (ActivityShortcut) -> Unit,
    /** 覆盖顶栏标题：库 tab 里叫「应用内直达」。 */
    title: String? = null,
    /** 宿主底栏高度（不含系统导航条）；用于给列表尾部、宿主 FAB 让位。 */
    bottomContentPadding: Dp = 0.dp,
    /** 添加弹窗显隐由库容器持有：FAB 在宿主 Scaffold 里，点击只上提这个状态。 */
    showAddSheet: Boolean = false,
    onShowAddSheetChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appRepository = rememberAppRepository()
    var shortcuts by remember(settings.activityShortcuts) { mutableStateOf(settings.activityShortcuts) }
    var pendingDelete by remember { mutableStateOf<ActivityShortcut?>(null) }
    var changingIconShortcut by remember { mutableStateOf<ActivityShortcut?>(null) }

    fun persist(items: List<ActivityShortcut>) {
        shortcuts = items
        onSaveShortcuts(items)
    }

    val pickIconLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = changingIconShortcut
        changingIconShortcut = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                ShortcutIconStorage.saveIconFromUri(context, uri)
            } ?: return@launch
            withContext(Dispatchers.IO) {
                ShortcutIconStorage.deleteIconIfOwned(context, target.iconPath)
            }
            persist(
                shortcuts.map { shortcut ->
                    if (shortcut.id == target.id) shortcut.copy(iconPath = path) else shortcut
                }
            )
        }
    }

    // 「从图标包选择」：选择页回传的是全局图标目录里的 PNG，复制进 shortcut_icons 再用
    // （快捷方式的 iconPath 只认这个目录，见 ShortcutIconStorage.loadBitmap）。
    val packIconLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val target = changingIconShortcut
        changingIconShortcut = null
        if (result.resultCode != Activity.RESULT_OK || target == null) {
            return@rememberLauncherForActivityResult
        }
        val picked = result.data?.getStringExtra(IconPackPickerTrampolineActivity.EXTRA_PICKED_PATH)
            ?: return@rememberLauncherForActivityResult
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                ShortcutIconPackBridge.importPickedIcon(context, target.id, picked)
            } ?: return@launch
            withContext(Dispatchers.IO) {
                ShortcutIconStorage.deleteIconIfOwned(context, target.iconPath)
            }
            persist(
                shortcuts.map { shortcut ->
                    if (shortcut.id == target.id) shortcut.copy(iconPath = path) else shortcut
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (!appRepository.hasCachedApps()) {
            appRepository.loadApps()
        }
    }

    fun launchShortcut(shortcut: ActivityShortcut, longPressTriggered: Boolean = false) {
        ActivityShortcutLauncher.launch(context, shortcut, settings, longPressTriggered)
    }

    fun addShortcutToDesktop(shortcut: ActivityShortcut) {
        when (ActivityShortcutPinHelper.requestPinShortcut(context, shortcut)) {
            ActivityShortcutPinResult.REQUESTED -> Unit
            ActivityShortcutPinResult.UPDATED -> Toast.makeText(
                context,
                R.string.activity_shortcut_add_to_desktop_exists,
                Toast.LENGTH_SHORT,
            ).show()
            ActivityShortcutPinResult.FAILED -> Toast.makeText(
                context,
                R.string.activity_shortcut_add_to_desktop_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    ActivityShortcutDeleteDialog(
        target = pendingDelete,
        onDismiss = { pendingDelete = null },
        onConfirm = { target ->
            ShortcutIconStorage.deleteIconIfOwned(context, target.iconPath)
            persist(shortcuts.filter { it.id != target.id })
            pendingDelete = null
        }
    )

    ActivityShortcutAddBottomSheet(
        show = showAddSheet,
        onDismiss = { onShowAddSheetChange(false) },
        onOpenPresets = {
            onShowAddSheetChange(false)
            onOpenPresets()
        },
        onBrowseActivity = {
            onShowAddSheetChange(false)
            onAdd()
        },
        onAddAppShortcut = {
            onShowAddSheetChange(false)
            onAddAppShortcut()
        },
        onAddShellCommand = {
            onShowAddSheetChange(false)
            onAddShellCommand()
        },
        onAddImage = {
            onShowAddSheetChange(false)
            onAddImage()
        },
        onAddFile = {
            onShowAddSheetChange(false)
            onAddFile()
        },
    )

    val shortcutHint = stringResource(R.string.activity_shortcut_hint)

    SettingsLazyScreenScaffold(
        title = title ?: stringResource(R.string.activity_shortcut_title),
        pageHint = stringResource(R.string.activity_shortcut_entry_desc),
        onBack = onBack,
        // FAB 现在由宿主 Scaffold 渲染（与底栏同层），页面只给列表尾部预留出
        // 「宿主底栏 + 栏上方 68dp FAB」的总高度，避免最后一行被压。
        fabInset = bottomContentPadding + MiuixSettingsFabInset,
    ) {
        settingsLazyTipCard(key = "hint", text = shortcutHint)

        item(key = "mine-title") {
            SmallTitle(
                text = stringResource(R.string.activity_shortcut_mine_title),
                modifier = Modifier
                    .fillMaxWidth()
                    
            )
        }

        activityShortcutMineListItems(
            context = context,
            shortcuts = shortcuts,
            onLaunch = { launchShortcut(it) },
            onLaunchLongPress = { launchShortcut(it, longPressTriggered = true) },
            onAddToHome = ::addShortcutToDesktop,
            onEdit = onEdit,
            onChangeIcon = {
                changingIconShortcut = it
                pickIconLauncher.launch("image/*")
            },
            onChangeIconFromPack = { target ->
                changingIconShortcut = target
                packIconLauncher.launch(
                    IconPackPickerTrampolineActivity.createIntent(
                        context = context,
                        target = IconPackTarget(
                            packageName = target.packageName.trim(),
                            activityName = target.activityClassName.trim()
                                .takeIf { it.isNotBlank() },
                            label = target.label,
                        ),
                        storageKey = ShortcutIconPackBridge.storageKey(target.id),
                    ),
                )
            },
            onResetIcon = { target ->
                ShortcutIconStorage.deleteIconIfOwned(context, target.iconPath)
                persist(
                    shortcuts.map { shortcut ->
                        if (shortcut.id == target.id) shortcut.copy(iconPath = null) else shortcut
                    }
                )
            },
            onDelete = { pendingDelete = it }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActivityShortcutPresetsScreen(
    settings: AppSettings,
    shortcuts: List<ActivityShortcut>,
    onBack: () -> Unit,
    onSaveShortcuts: (List<ActivityShortcut>) -> Unit
) {
    val context = LocalContext.current
    val appRepository = rememberAppRepository()
    var localShortcuts by remember(shortcuts) { mutableStateOf(shortcuts) }
    val presets = remember { ActivityShortcutCatalog.presets() }

    LaunchedEffect(Unit) {
        if (!appRepository.hasCachedApps()) {
            appRepository.loadApps()
        }
    }

    fun persist(items: List<ActivityShortcut>) {
        localShortcuts = items
        onSaveShortcuts(items)
    }

    fun addShortcut(shortcut: ActivityShortcut) {
        if (localShortcuts.any { it.identityKey() == shortcut.identityKey() }) {
            return
        }
        persist(localShortcuts + shortcut)
    }

    fun launchShortcut(shortcut: ActivityShortcut) {
        ActivityShortcutLauncher.launch(context, shortcut, settings)
    }

    val presetsDesc = stringResource(R.string.activity_shortcut_presets_desc)

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.activity_shortcut_presets_title),
        pageHint = stringResource(R.string.activity_shortcut_presets_desc),
        onBack = onBack
    ) {
        settingsLazyTipCard(key = "presets-hint", text = presetsDesc)

        if (presets.isEmpty()) {
            item(key = "presets-empty") {
                Text(
                    text = stringResource(R.string.activity_shortcut_empty),
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                    color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
                )
            }
        } else {
            groupedCardItems(
                keyPrefix = "activity-shortcut-presets",
                items = presets.map { preset ->
                    val saved = localShortcuts.any {
                        it.identityKey() == preset.toShortcut(context).identityKey()
                    }
                    CardItem("${preset.packageName}/${preset.activityClassName}") {
                        ActivityShortcutPresetRowContent(
                            preset = preset,
                            saved = saved,
                            onLaunch = { launchShortcut(preset.toShortcut(context)) },
                            onAdd = { addShortcut(preset.toShortcut(context)) }
                        )
                    }
                }
            )
        }
    }
}

private fun LazyListScope.activityShortcutMineListItems(
    context: android.content.Context,
    shortcuts: List<ActivityShortcut>,
    onLaunch: (ActivityShortcut) -> Unit,
    onLaunchLongPress: (ActivityShortcut) -> Unit,
    onAddToHome: (ActivityShortcut) -> Unit,
    onEdit: (ActivityShortcut) -> Unit,
    onChangeIcon: (ActivityShortcut) -> Unit,
    onChangeIconFromPack: (ActivityShortcut) -> Unit,
    onResetIcon: (ActivityShortcut) -> Unit,
    onDelete: (ActivityShortcut) -> Unit
) {
    if (shortcuts.isEmpty()) {
        groupedCardItems(
            keyPrefix = "activity-shortcut-mine-empty",
            items = listOf(
                CardItem("empty") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.activity_shortcut_empty),
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        Text(
                            text = stringResource(R.string.activity_shortcut_empty_add_hint),
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            )
        )
        return
    }
    groupedCardItems(
        keyPrefix = "activity-shortcut-mine",
        items = shortcuts.map { shortcut ->
            CardItem(shortcut.id) {
                val appLabel = remember(shortcut.packageName) {
                    resolveAppLabel(context, shortcut.packageName)
                }
                val exported = remember(shortcut.packageName, shortcut.activityClassName, shortcut.kind) {
                    if (shortcut.kind != ActivityShortcutKind.COMPONENT) {
                        true
                    } else {
                        PackageActivityResolver.isActivityExported(
                            context,
                            shortcut.packageName,
                            shortcut.activityClassName
                        )
                    }
                }
                ActivityShortcutSavedRowContent(
                    shortcut = shortcut,
                    appLabel = appLabel,
                    exported = exported,
                    onLaunch = { onLaunch(shortcut) },
                    onLaunchLongPress = { onLaunchLongPress(shortcut) },
                    onAddToHome = { onAddToHome(shortcut) },
                    onEdit = { onEdit(shortcut) },
                    onChangeIcon = { onChangeIcon(shortcut) },
                    onChangeIconFromPack = { onChangeIconFromPack(shortcut) },
                    onResetIcon = { onResetIcon(shortcut) },
                    onDelete = { onDelete(shortcut) }
                )
            }
        }
    )
}

@Composable
private fun ActivityShortcutPresetRowContent(
    preset: ActivityShortcutPreset,
    saved: Boolean,
    onLaunch: () -> Unit,
    onAdd: () -> Unit
) {
    val context = LocalContext.current
    val appLabel = remember(preset.packageName) {
        resolveAppLabel(context, preset.packageName)
    }
    val presetLabel = preset.label(context)
    val title = if (appLabel.isNotBlank()) {
        "$appLabel·$presetLabel"
    } else {
        presetLabel
    }
    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        title = title,
        summary = preset.activityClassName,
        onClick = onLaunch,
        startAction = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Launch,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        endActions = {
            TextButton(onClick = onAdd, enabled = !saved) {
                Text(
                    text = stringResource(
                        if (saved) {
                            R.string.activity_shortcut_preset_added
                        } else {
                            R.string.activity_shortcut_preset_add
                        }
                    )
                )
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActivityShortcutSavedRowContent(
    shortcut: ActivityShortcut,
    appLabel: String,
    exported: Boolean,
    onLaunch: () -> Unit,
    onLaunchLongPress: () -> Unit,
    onAddToHome: () -> Unit,
    onEdit: () -> Unit,
    onChangeIcon: () -> Unit,
    onChangeIconFromPack: () -> Unit,
    onResetIcon: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val openText = stringResource(R.string.activity_shortcut_open)
    val changeIconText = stringResource(R.string.activity_shortcut_change_icon)
    val iconFromPackText = stringResource(R.string.activity_shortcut_icon_from_icon_pack)
    val resetIconText = stringResource(R.string.activity_shortcut_reset_icon)
    val addToDesktopText = stringResource(R.string.activity_shortcut_add_to_desktop)
    val deleteText = stringResource(R.string.stash_action_delete)
    val moreMenuDesc = stringResource(R.string.notification_filter_more_menu)
    val menuEntry = DropdownEntry(
        items = buildList {
            add(DropdownItem(text = changeIconText, onClick = onChangeIcon))
            add(DropdownItem(text = iconFromPackText, onClick = onChangeIconFromPack))
            if (!shortcut.iconPath.isNullOrBlank()) {
                add(DropdownItem(text = resetIconText, onClick = onResetIcon))
            }
            add(DropdownItem(text = addToDesktopText, onClick = onAddToHome))
            add(DropdownItem(text = deleteText, onClick = onDelete))
        }
    )
    val title = if (appLabel.isNotBlank()) {
        "$appLabel·${shortcut.label}"
    } else {
        shortcut.label
    }
    val subtitle = buildString {
        append(shortcut.subtitleDetail())
        if (!exported) {
            append(" · ")
            append(stringResource(R.string.activity_shortcut_not_exported))
        }
    }
    val iconBitmap = remember(
        shortcut.id,
        shortcut.iconPath,
        shortcut.identityKey(),
        // 宿主应用的全局图标覆盖变了，快捷方式回退到应用图标时要跟着换
        com.slideindex.app.ui.GlobalIconStore.revision,
    ) {
        ManagedShortcutIconResolver.drawableForManaged(context, shortcut)
            ?.toBitmap(96, 96)
    }
    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        title = title,
        summary = subtitle,
        onClick = onEdit,
        startAction = {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                MiuixIcon(
                    imageVector = when (shortcut.kind) {
                        ActivityShortcutKind.COMPONENT -> Icons.AutoMirrored.Filled.Launch
                        else -> Icons.AutoMirrored.Filled.Shortcut
                    },
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary
                )
            }
        },
        endActions = {
            // 长按播放键 = 「长按触发小窗」策略的入口；短按仍按启动策略走。
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .combinedClickable(
                        onClickLabel = openText,
                        role = Role.Button,
                        onLongClickLabel = openText,
                        onLongClick = onLaunchLongPress,
                        onClick = onLaunch,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = openText,
                    tint = MiuixTheme.colorScheme.primary
                )
            }
            MiuixGlassIconDropdown(
                entries = listOf(menuEntry),
                icon = Icons.Default.MoreVert,
                contentDescription = moreMenuDesc,
                capsule = false,
            )
        }
    )
}

@Composable
private fun ActivityShortcutAddBottomSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onOpenPresets: () -> Unit,
    onBrowseActivity: () -> Unit,
    onAddAppShortcut: () -> Unit,
    onAddShellCommand: () -> Unit,
    onAddImage: () -> Unit = {},
    onAddFile: () -> Unit = {},
) {
    MiuixBottomSheet(
        show = show,
        title = stringResource(R.string.activity_shortcut_add),
        onDismissRequest = onDismiss
    ) {
        val addOptions = listOf(
            Triple(R.string.activity_shortcut_add_from_presets, R.string.activity_shortcut_add_from_presets_sub, onOpenPresets),
            Triple(R.string.activity_shortcut_browse_custom, R.string.activity_shortcut_browse_custom_sub, onBrowseActivity),
            Triple(R.string.activity_shortcut_add_from_shortcuts, R.string.activity_shortcut_add_from_shortcuts_sub, onAddAppShortcut),
            Triple(R.string.activity_shortcut_add_from_shell, R.string.activity_shortcut_add_from_shell_sub, onAddShellCommand),
            Triple(R.string.activity_shortcut_add_image, R.string.activity_shortcut_add_image_sub, onAddImage),
            Triple(R.string.activity_shortcut_add_file, R.string.activity_shortcut_add_file_sub, onAddFile),
        )
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            addOptions.forEachIndexed { index, (titleRes, subRes, action) ->
                CardSegment(
                    isFirst = index == 0,
                    isLast = index == addOptions.lastIndex,
                    outerHorizontalPadding = 0.dp,
                ) {
                    ArrowPreference(
                        title = stringResource(titleRes),
                        summary = stringResource(subRes),
                        onClick = action,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityShortcutDeleteDialog(
    target: ActivityShortcut?,
    onDismiss: () -> Unit,
    onConfirm: (ActivityShortcut) -> Unit
) {
    MiuixConfirmDialog(
        show = target != null,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.activity_shortcut_delete_title),
        message = target?.let {
            stringResource(R.string.activity_shortcut_delete_message, it.label)
        },
        confirmText = stringResource(R.string.search_engine_delete_confirm),
        onConfirm = {
            target?.let(onConfirm)
        }
    )
}

private fun resolveAppLabel(context: android.content.Context, packageName: String): String =
    runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault("")

@Composable
fun SettingsCardScope.ActivityShortcutEntryCard(
    shortcutCount: Int,
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label ->
            Icon(HubLeadingIcons.activityShortcut(outlinedLeadingIcons), contentDescription = label)
        },
        title = stringResource(R.string.activity_shortcut_entry_title),
        subtitle = if (shortcutCount > 0) {
            stringResource(R.string.activity_shortcut_entry_desc_count, shortcutCount)
        } else {
            stringResource(R.string.activity_shortcut_entry_desc)
        },
        onClick = onClick
    )
}
