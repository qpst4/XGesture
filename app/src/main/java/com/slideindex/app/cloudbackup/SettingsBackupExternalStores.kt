package com.slideindex.app.cloudbackup

import android.content.Context
import com.slideindex.app.activity.ShortcutIconOverrideStore
import com.slideindex.app.activity.ShortcutIconSnapshotStore
import com.slideindex.app.clipboard.ClipboardHistoryRepository
import com.slideindex.app.data.SearchAppPrefs
import com.slideindex.app.fvgesture.FvGesturePrefs
import com.slideindex.app.iconpack.IconPackProvenanceStore
import com.slideindex.app.iconpack.IconThemeStore
import com.slideindex.app.link.LinkDispatchHistoryRepository
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.macro.MacroStore
import com.slideindex.app.inject.InjectTextAttachments
import com.slideindex.app.inject.InjectTextStore
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.eta.data.datastore.SettingsDataStore
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.overlay.MagnifierPrefs
import com.slideindex.app.overlay.filebrowser.FileBrowserPreferences
import com.slideindex.app.overlay.floatnav.FloatNavPrefs
import com.slideindex.app.overlay.movescreen.MoveScreenPrefs
import com.slideindex.app.overlay.pickresult.PickResultFlatPrefs
import com.slideindex.app.overlay.pickresult.PickResultImageSharePrefs
import com.slideindex.app.overlay.quickmenu.QuickMenuColorPreferences
import com.slideindex.app.overlay.quickmenu.QuickMenuHistoryStore
import com.slideindex.app.overlay.quickmenu.QuickMenuPreferences
import com.slideindex.app.overlay.quickmenu.QuickMenuRecentsStore
import com.slideindex.app.overlay.quickwheel.QuickWheelHintPrefs
import com.slideindex.app.overlay.share.ShareSheetDefaults
import com.slideindex.app.overlay.share.ShareSheetPins
import com.slideindex.app.pagescroll.PageScrollPrefs
import com.slideindex.app.widget.component.collage.PinCollagePrefs
import com.slideindex.app.physicalkey.PhysicalKeySettingsStore
import com.slideindex.app.screendraw.ScreenDrawPrefs
import com.slideindex.app.screencontrol.ScreenControlPrefs
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.settings.SettingsBackupExternalStore
import com.slideindex.app.settings.DataStorePreferencesBackupCodec
import com.slideindex.app.settings.SearchLibraryPrefs
import com.slideindex.app.shortcuts.DynamicShortcutsManager
import com.slideindex.app.stash.StashMetaRepository
import com.slideindex.app.stash.StashReminderMirror
import com.slideindex.app.stash.StashReminderScheduler
import com.slideindex.app.stash.StashRepository
import com.slideindex.app.ui.ActionDisplayNameStore
import com.slideindex.app.ui.GlobalIconStore
import com.slideindex.app.ui.composite.CompositeActionPresetStore
import com.slideindex.app.ui.icon.AppIconTheme
import com.slideindex.app.update.UpdatePreferencesStore
import com.slideindex.app.util.BrightnessAdjustPanelStore
import com.slideindex.app.util.BrightnessCurveStore
import com.slideindex.app.util.InputMethodActionPrefs
import com.slideindex.app.util.VolumeAdjustPanelStore
import com.slideindex.app.util.VolumeSyncAlgorithmStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 主 DataStore 之外的独立存储：导出、恢复与恢复后的内存刷新。
 *
 * 每一项的 id/模块/敏感标记登记在 [SettingsBackupExternalStore]（`feature/settings`），
 * 这里只负责“怎么读写”。文件目录不在这里（由 `SettingsBackupPaths` 按目录打包）。
 *
 * 编码/落库都用 `when (store)` 的穷举分支：新增一个 [SettingsBackupExternalStore]
 * 而忘了接实现，会直接编译失败，不会再出现“枚举登记了、备份里却没有”的静默缺口。
 */
@Singleton
class SettingsBackupExternalStores @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clipboardHistoryRepository: ClipboardHistoryRepository,
    private val stashMetaRepository: StashMetaRepository,
    private val stashRepository: StashRepository,
    private val physicalKeySettingsStore: PhysicalKeySettingsStore,
    private val updatePreferencesStore: UpdatePreferencesStore,
    private val settingsRepository: com.slideindex.app.settings.SettingsRepository,
) {

    suspend fun export(includeSensitive: Boolean): Map<String, String> {
        val stores = linkedMapOf<String, String>()
        SettingsBackupExternalStore.entries.forEach { store ->
            if (store.sensitive && !includeSensitive) return@forEach
            val raw = encode(store) ?: return@forEach
            stores[store.id] = raw
        }
        return stores
    }

    private suspend fun encode(store: SettingsBackupExternalStore): String? = when (store) {
        SettingsBackupExternalStore.MACRO -> prefs(MacroStore.PREFS_NAME)
        SettingsBackupExternalStore.INJECT_TEXT -> {
            // 备份前回收已删除/取消编辑遗留的内置附件，避免它们继续占用备份体积。
            runCatching {
                InjectTextAttachments.cleanupUnreferencedFiles(
                    context,
                    InjectTextStore.loadEntries(context),
                )
            }
            prefs(InjectTextStore.PREFS_NAME)
        }
        SettingsBackupExternalStore.ACTION_DISPLAY_NAMES -> prefs(ActionDisplayNameStore.PREFS_NAME)
        SettingsBackupExternalStore.GLOBAL_ICON_OVERRIDES -> prefs(GlobalIconStore.PREFS)
        SettingsBackupExternalStore.PAGE_SCROLL -> prefs(PageScrollPrefs.PREFS_NAME)
        SettingsBackupExternalStore.PIN_COLLAGE -> prefs(PinCollagePrefs.PREFS_NAME)
        SettingsBackupExternalStore.SCREEN_CONTROL -> prefs(ScreenControlPrefs.PREFS_NAME)
        SettingsBackupExternalStore.PICK_RESULT -> prefs(PickResultImageSharePrefs.PREFS_NAME)
        SettingsBackupExternalStore.FV_GESTURE -> prefs(FvGesturePrefs.PREFS_NAME)
        SettingsBackupExternalStore.COMPOSITE_PRESETS -> prefs(CompositeActionPresetStore.PREFS)
        SettingsBackupExternalStore.ICON_THEME -> prefs(IconThemeStore.PREFS)
        SettingsBackupExternalStore.APP_ICON_THEME -> prefs(AppIconTheme.PREFS_NAME)
        SettingsBackupExternalStore.ICON_PACK_PROVENANCE -> prefs(IconPackProvenanceStore.PREFS)
        SettingsBackupExternalStore.SHORTCUT_ICON_OVERRIDES -> prefs(ShortcutIconOverrideStore.PREFS)
        SettingsBackupExternalStore.SHORTCUT_ICON_SNAPSHOT -> prefs(ShortcutIconSnapshotStore.PREFS)
        SettingsBackupExternalStore.PHYSICAL_KEY -> prefs(PhysicalKeySettingsStore.PREFS_NAME)
        SettingsBackupExternalStore.SEARCH_APP_PREFS -> prefs(SearchAppPrefs.PREFS_NAME)
        SettingsBackupExternalStore.SEARCH_LIBRARY_PREFS -> prefs(SearchLibraryPrefs.PREFS_NAME)
        SettingsBackupExternalStore.MAGNIFIER -> prefs(MagnifierPrefs.PREFS_NAME)
        SettingsBackupExternalStore.BRIGHTNESS_CURVE -> prefs(BrightnessCurveStore.PREFS)
        SettingsBackupExternalStore.FLOAT_NAV -> prefs(FloatNavPrefs.PREFS_NAME)
        SettingsBackupExternalStore.SCREEN_DRAW -> prefs(ScreenDrawPrefs.PREFS_NAME)
        SettingsBackupExternalStore.INPUT_METHOD_ACTIONS -> prefs(InputMethodActionPrefs.PREFS_NAME)
        SettingsBackupExternalStore.PICK_RESULT_FLAT -> prefs(PickResultFlatPrefs.PREFS_NAME)
        SettingsBackupExternalStore.SHORTCUT_SOURCE -> DynamicShortcutsManager.exportBackupJson(context)

        SettingsBackupExternalStore.LINK_DISPATCH -> LinkRuleRepository.exportBackupJson(context)
        SettingsBackupExternalStore.LINK_DISPATCH_HISTORY -> LinkDispatchHistoryRepository.exportBackupJson(context)
        SettingsBackupExternalStore.UPDATE_PREFS -> updatePreferencesStore.exportBackupJson()
        SettingsBackupExternalStore.QUICK_MENU_COLOR -> QuickMenuColorPreferences.exportRawJson(context)
        SettingsBackupExternalStore.QUICK_MENU_HISTORY -> QuickMenuHistoryStore.exportRawJson(context)
        SettingsBackupExternalStore.QUICK_MENU_RECENTS -> QuickMenuRecentsStore.exportRawJson(context)
        SettingsBackupExternalStore.MOVE_SCREEN -> prefs(MoveScreenPrefs.PREFS_NAME)
        SettingsBackupExternalStore.BRIGHTNESS_ADJUST_PANEL -> prefs(BrightnessAdjustPanelStore.PREFS)
        SettingsBackupExternalStore.VOLUME_ADJUST_PANEL -> prefs(VolumeAdjustPanelStore.PREFS)
        SettingsBackupExternalStore.VOLUME_SYNC_ALGORITHM -> prefs(VolumeSyncAlgorithmStore.PREFS)
        SettingsBackupExternalStore.QUICK_WHEEL_HINT -> prefs(QuickWheelHintPrefs.PREFS_NAME)
        SettingsBackupExternalStore.HOT_NEWS -> prefs(com.slideindex.app.widget.component.HotNewsPrefs.PREFS_NAME)
        SettingsBackupExternalStore.NOTIFICATION_CENTER ->
            prefs(com.slideindex.app.widget.component.NotificationCenterPrefs.PREFS_NAME)
        SettingsBackupExternalStore.APP_LAUNCHER ->
            prefs(com.slideindex.app.widget.component.launcher.AppLauncherPrefs.PREFS_NAME)
        SettingsBackupExternalStore.CLIPBOARD_WIDGET ->
            prefs(com.slideindex.app.widget.component.ClipboardWidgetPrefs.PREFS_NAME)
        SettingsBackupExternalStore.RUNNING_STATUS ->
            prefs(com.slideindex.app.widget.component.RunningStatusPrefs.PREFS_NAME)
        SettingsBackupExternalStore.BRIGHTNESS_VOLUME ->
            prefs(com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumePrefs.PREFS_NAME)
        SettingsBackupExternalStore.CARRIER_USAGE ->
            prefs(com.slideindex.app.widget.component.carrier.CarrierPrefs.PREFS_NAME)
        SettingsBackupExternalStore.AI_TRANSLATE ->
            com.slideindex.app.widget.component.aitranslate.AiTranslatePrefs.exportJson(context)
        SettingsBackupExternalStore.DOCK_SETTINGS ->
            prefs(DockSettingsStore.PREFS_NAME)
        SettingsBackupExternalStore.AI_SERVICE -> prefs(AiServiceStore.PREFS_NAME)
        SettingsBackupExternalStore.AI_PROVIDER_SETTINGS -> SettingsDataStore.exportBackupJson()
        SettingsBackupExternalStore.AI_PROVIDERS -> ProviderRepository.exportBackupJson()
        SettingsBackupExternalStore.TODO -> prefs(TodoStore.PREFS_NAME)
        SettingsBackupExternalStore.HOSTED_WIDGET_MANIFEST ->
            com.slideindex.app.widget.HostedWidgetBackupHelper.exportManifestJson(
                context,
                settingsRepository.readSnapshot().widgetPanelPages,
            )
        SettingsBackupExternalStore.DISPLAY_OPTICS ->
            prefs(com.slideindex.app.display.DisplayOpticsStore.PREFS_NAME)
        SettingsBackupExternalStore.PER_APP_VOLUME ->
            prefs(com.slideindex.app.audio.PerAppVolumeStore.PREFS_NAME)
        SettingsBackupExternalStore.MASTER_CLOAK ->
            prefs(com.slideindex.app.cloak.MasterCloakStore.PREFS_NAME)
        SettingsBackupExternalStore.DUAL_RING_LAUNCHER ->
            prefs(com.slideindex.app.duallauncher.DualRingLauncherStore.PREFS_NAME)

        SettingsBackupExternalStore.CLIPBOARD_HISTORY ->
            clipboardHistoryRepository.exportRawJson().takeIf { it.isNotBlank() }
        SettingsBackupExternalStore.STASH_META ->
            stashMetaRepository.exportRawJson().takeIf { it.isNotBlank() }
        SettingsBackupExternalStore.FILE_BROWSER ->
            FileBrowserPreferences.exportRawJson(context).takeIf { it.isNotBlank() }
        SettingsBackupExternalStore.SHARE_SHEET ->
            ShareSheetPins.exportRawJson(context).takeIf { it.isNotBlank() }
        SettingsBackupExternalStore.SHARE_DEFAULTS ->
            ShareSheetDefaults.exportRawJson(context).takeIf { it.isNotBlank() }
        SettingsBackupExternalStore.QUICK_MENU ->
            QuickMenuPreferences.exportRawJson(context).takeIf { it.isNotBlank() }
    }

    suspend fun import(stores: Map<String, String>) {
        if (stores.isEmpty()) return

        SettingsBackupExternalStore.entries.forEach { store ->
            val raw = stores[store.id] ?: return@forEach
            apply(store, raw)
        }
    }

    private suspend fun apply(store: SettingsBackupExternalStore, raw: String) {
        when (store) {
            SettingsBackupExternalStore.MACRO -> {
                SharedPreferencesBackupCodec.import(context, MacroStore.PREFS_NAME, raw)
                MacroStore.refreshAfterImport()
            }
            SettingsBackupExternalStore.INJECT_TEXT -> {
                SharedPreferencesBackupCodec.import(context, InjectTextStore.PREFS_NAME, raw)
                InjectTextStore.refreshAfterImport()
            }
            SettingsBackupExternalStore.ACTION_DISPLAY_NAMES ->
                SharedPreferencesBackupCodec.import(context, ActionDisplayNameStore.PREFS_NAME, raw)
            SettingsBackupExternalStore.GLOBAL_ICON_OVERRIDES ->
                SharedPreferencesBackupCodec.import(context, GlobalIconStore.PREFS, raw)
            SettingsBackupExternalStore.PAGE_SCROLL ->
                SharedPreferencesBackupCodec.import(context, PageScrollPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.PIN_COLLAGE ->
                SharedPreferencesBackupCodec.import(context, PinCollagePrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.SCREEN_CONTROL ->
                SharedPreferencesBackupCodec.import(context, ScreenControlPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.PICK_RESULT ->
                SharedPreferencesBackupCodec.import(context, PickResultImageSharePrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.HOT_NEWS ->
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.HotNewsPrefs.PREFS_NAME,
                    raw,
                )
            SettingsBackupExternalStore.NOTIFICATION_CENTER ->
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.NotificationCenterPrefs.PREFS_NAME,
                    raw,
                )
            SettingsBackupExternalStore.APP_LAUNCHER ->
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.launcher.AppLauncherPrefs.PREFS_NAME,
                    raw,
                )
            SettingsBackupExternalStore.CLIPBOARD_WIDGET ->
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.ClipboardWidgetPrefs.PREFS_NAME,
                    raw,
                )
            SettingsBackupExternalStore.RUNNING_STATUS ->
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.RunningStatusPrefs.PREFS_NAME,
                    raw,
                )
            SettingsBackupExternalStore.BRIGHTNESS_VOLUME -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumePrefs.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumePrefs.refreshAfterImport(context)
            }
            SettingsBackupExternalStore.CARRIER_USAGE -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.widget.component.carrier.CarrierPrefs.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.widget.component.carrier.CarrierPrefs.refreshAfterImport(context)
            }
            SettingsBackupExternalStore.FV_GESTURE ->
                SharedPreferencesBackupCodec.import(context, FvGesturePrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.COMPOSITE_PRESETS -> {
                SharedPreferencesBackupCodec.import(context, CompositeActionPresetStore.PREFS, raw)
                // 恢复是整份写 prefs，不经过 save()：补一次代次自增，面板上的组合名才会刷新。
                CompositeActionPresetStore.refreshAfterImport()
            }
            SettingsBackupExternalStore.ICON_THEME -> {
                SharedPreferencesBackupCodec.import(context, IconThemeStore.PREFS, raw)
                IconThemeStore.refreshAfterImport()
            }
            SettingsBackupExternalStore.APP_ICON_THEME -> {
                SharedPreferencesBackupCodec.import(context, AppIconTheme.PREFS_NAME, raw)
                // 恢复的是整份 prefs，包管理器里的组件状态不会跟着变；这里按恢复后的选择强制重放一次。
                AppIconTheme.applyIconTheme(context, AppIconTheme.getSelected(context))
            }
            SettingsBackupExternalStore.ICON_PACK_PROVENANCE ->
                SharedPreferencesBackupCodec.import(context, IconPackProvenanceStore.PREFS, raw)
            SettingsBackupExternalStore.SHORTCUT_ICON_OVERRIDES ->
                SharedPreferencesBackupCodec.import(context, ShortcutIconOverrideStore.PREFS, raw)
            SettingsBackupExternalStore.SHORTCUT_ICON_SNAPSHOT ->
                SharedPreferencesBackupCodec.import(context, ShortcutIconSnapshotStore.PREFS, raw)
            SettingsBackupExternalStore.SHORTCUT_SOURCE ->
                DynamicShortcutsManager.importBackupJson(context, raw)
            SettingsBackupExternalStore.PHYSICAL_KEY -> {
                SharedPreferencesBackupCodec.import(context, PhysicalKeySettingsStore.PREFS_NAME, raw)
                physicalKeySettingsStore.reload()
            }
            SettingsBackupExternalStore.SEARCH_APP_PREFS ->
                SharedPreferencesBackupCodec.import(context, SearchAppPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.SEARCH_LIBRARY_PREFS ->
                SharedPreferencesBackupCodec.import(context, SearchLibraryPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.MAGNIFIER ->
                SharedPreferencesBackupCodec.import(context, MagnifierPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.BRIGHTNESS_CURVE ->
                SharedPreferencesBackupCodec.import(context, BrightnessCurveStore.PREFS, raw)
            SettingsBackupExternalStore.FLOAT_NAV ->
                SharedPreferencesBackupCodec.import(context, FloatNavPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.SCREEN_DRAW ->
                SharedPreferencesBackupCodec.import(context, ScreenDrawPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.INPUT_METHOD_ACTIONS ->
                SharedPreferencesBackupCodec.import(context, InputMethodActionPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.PICK_RESULT_FLAT ->
                SharedPreferencesBackupCodec.import(context, PickResultFlatPrefs.PREFS_NAME, raw)

            SettingsBackupExternalStore.LINK_DISPATCH -> LinkRuleRepository.importBackupJson(context, raw)
            SettingsBackupExternalStore.LINK_DISPATCH_HISTORY ->
                LinkDispatchHistoryRepository.importBackupJson(context, raw)
            SettingsBackupExternalStore.UPDATE_PREFS -> updatePreferencesStore.importBackupJson(raw)
            SettingsBackupExternalStore.QUICK_MENU_COLOR ->
                QuickMenuColorPreferences.importRawJson(context, raw)
            SettingsBackupExternalStore.QUICK_MENU_HISTORY ->
                QuickMenuHistoryStore.importRawJson(context, raw)
            SettingsBackupExternalStore.QUICK_MENU_RECENTS ->
                QuickMenuRecentsStore.importRawJson(context, raw)
            SettingsBackupExternalStore.MOVE_SCREEN ->
                SharedPreferencesBackupCodec.import(context, MoveScreenPrefs.PREFS_NAME, raw)
            SettingsBackupExternalStore.BRIGHTNESS_ADJUST_PANEL ->
                SharedPreferencesBackupCodec.import(context, BrightnessAdjustPanelStore.PREFS, raw)
            SettingsBackupExternalStore.VOLUME_ADJUST_PANEL ->
                SharedPreferencesBackupCodec.import(context, VolumeAdjustPanelStore.PREFS, raw)
            SettingsBackupExternalStore.VOLUME_SYNC_ALGORITHM ->
                SharedPreferencesBackupCodec.import(context, VolumeSyncAlgorithmStore.PREFS, raw)
            SettingsBackupExternalStore.QUICK_WHEEL_HINT ->
                SharedPreferencesBackupCodec.import(context, QuickWheelHintPrefs.PREFS_NAME, raw)

            SettingsBackupExternalStore.CLIPBOARD_HISTORY ->
                clipboardHistoryRepository.importRawJson(raw)
            SettingsBackupExternalStore.STASH_META -> {
                if (stashMetaRepository.importRawJson(raw)) {
                    rescheduleStashReminders()
                }
            }
            SettingsBackupExternalStore.FILE_BROWSER -> FileBrowserPreferences.importRawJson(context, raw)
            SettingsBackupExternalStore.SHARE_SHEET -> ShareSheetPins.importRawJson(context, raw)
            SettingsBackupExternalStore.SHARE_DEFAULTS -> ShareSheetDefaults.importRawJson(context, raw)
            SettingsBackupExternalStore.QUICK_MENU -> QuickMenuPreferences.importRawJson(context, raw)
            SettingsBackupExternalStore.AI_TRANSLATE ->
                com.slideindex.app.widget.component.aitranslate.AiTranslatePrefs.importJson(context, raw)
            SettingsBackupExternalStore.DOCK_SETTINGS -> {
                SharedPreferencesBackupCodec.import(context, DockSettingsStore.PREFS_NAME, raw)
                DockSettingsStore.refreshAfterImport(context)
            }
            SettingsBackupExternalStore.AI_SERVICE ->
                SharedPreferencesBackupCodec.import(context, AiServiceStore.PREFS_NAME, raw)
            SettingsBackupExternalStore.AI_PROVIDER_SETTINGS ->
                SettingsDataStore.importBackupJson(raw)
            SettingsBackupExternalStore.AI_PROVIDERS ->
                ProviderRepository.importBackupJson(raw)
            SettingsBackupExternalStore.TODO ->
                SharedPreferencesBackupCodec.import(context, TodoStore.PREFS_NAME, raw)
            SettingsBackupExternalStore.HOSTED_WIDGET_MANIFEST -> {
                val pages = settingsRepository.readFreshSnapshot().widgetPanelPages
                val rebound = com.slideindex.app.widget.HostedWidgetBackupHelper.rebindPagesAfterImport(
                    context = context,
                    pages = pages,
                    manifestRaw = raw,
                )
                if (rebound != pages) {
                    settingsRepository.setWidgetPanelPages(rebound)
                }
            }
            SettingsBackupExternalStore.DISPLAY_OPTICS -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.display.DisplayOpticsStore.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.display.DisplayOpticsStore.reload(context)
            }
            SettingsBackupExternalStore.PER_APP_VOLUME -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.audio.PerAppVolumeStore.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.audio.PerAppVolumeStore.refreshAfterImport()
            }
            SettingsBackupExternalStore.MASTER_CLOAK -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.cloak.MasterCloakStore.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.cloak.MasterCloakStore.reload(context)
            }
            SettingsBackupExternalStore.DUAL_RING_LAUNCHER -> {
                SharedPreferencesBackupCodec.import(
                    context,
                    com.slideindex.app.duallauncher.DualRingLauncherStore.PREFS_NAME,
                    raw,
                )
                com.slideindex.app.duallauncher.DualRingLauncherStore.reload(context)
            }
        }
    }

    private fun prefs(name: String): String = SharedPreferencesBackupCodec.export(context, name)

    private fun rescheduleStashReminders() {
        // 先清掉备份里已经不存在的旧闹钟/镜像，否则恢复后旧提醒还会响一次。
        StashReminderMirror.all(context).forEach { (entryId, _, _) ->
            StashReminderScheduler.cancel(context, entryId)
        }
        val reminders = stashMetaRepository.store.value.reminders
        if (reminders.isEmpty()) return
        StashReminderScheduler.rescheduleAll(context, reminders) { entryId ->
            stashRepository.entries.value.firstOrNull { it.id == entryId }?.text.orEmpty()
        }
    }
}
