package com.slideindex.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.actionconfig.ActionConfigNavHost
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * 扩展面板槽位编辑的真实页面。
 *
 * 与其它启动器一致：页面自己持有 slotIndex，选完直接写 SettingsRepository，
 * 写入完成后再恢复扩展面板并关闭，不回调 overlay 里已经销毁的闭包。
 */
@AndroidEntryPoint
class ExpandPanelSlotEditActivity : ComponentActivity() {

    @javax.inject.Inject lateinit var deps: AppDependencies

    private var saving = false
    private var restoreScheduled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, -1)
        if (slotIndex < 0) {
            finish()
            return
        }
        val initial = intent.getStringExtra(EXTRA_CURRENT_ACTION)
            ?.let(QuickLauncherItemCodec::parseActionPayload)
            ?: GestureAction.None
        overridePendingTransition(
            R.anim.action_config_open_enter,
            R.anim.action_config_open_exit,
        )
        setContent {
            MiuixTopLayerRoot {
                var appSettings by remember { mutableStateOf(deps.settingsRepository.readSnapshot()) }
                LaunchedEffect(Unit) {
                    deps.settingsRepository.settings.collect { appSettings = it }
                }
                CompositionLocalProvider(LocalAppDependencies provides deps) {
                    ModuleTheme(settings = appSettings) {
                        MiuixPageBackdropHost {
                            ActionConfigNavHost(
                                wheels = appSettings.launcher.quickWheels,
                                panels = appSettings.quickLauncherPanels,
                            ) {
                                var subPage by remember { mutableIntStateOf(0) }
                                val current = initial
                                val save: (GestureAction) -> Unit = { action ->
                                    if (!saving) {
                                        saving = true
                                        lifecycleScope.launch {
                                            deps.settingsRepository.setExpandPanelSlotAction(slotIndex, action)
                                            finish()
                                        }
                                    }
                                }
                                when (subPage) {
                                    1 -> GestureExecuteShellCommandScreen(
                                        initialCommand = "",
                                        shellCommands = appSettings.shellCommands,
                                        onBack = { subPage = 0 },
                                        onConfirm = { command ->
                                            save(GestureAction.ExecuteShellCommand(command))
                                        },
                                    )

                                    2 -> GestureSimulateKeyEventScreen(
                                        initialAction = current as? GestureAction.SimulateKeyEvent,
                                        onBack = { subPage = 0 },
                                        onConfirm = { action -> save(action) },
                                    )

                                    3 -> MyShortcutsFolderScreen(
                                        activityShortcuts = deps.settingsRepository.readSnapshot().activityShortcuts,
                                        onBack = { subPage = 0 },
                                        onBrowseNewShortcut = { subPage = 5 },
                                        currentAction = current,
                                        onSelectRadio = { action -> save(action) },
                                        overlayMode = true,
                                    )

                                    4 -> PresetShortcutsFolderScreen(
                                        onBack = { subPage = 0 },
                                        currentAction = current,
                                        onSelectRadio = { action -> save(action) },
                                        overlayMode = true,
                                    )

                                    5 -> ActivityShortcutPickAppScreen(
                                        onBack = { subPage = 0 },
                                        onSelectApp = { app ->
                                            save(
                                                GestureAction.LaunchApp(
                                                    packageName = app.packageName,
                                                    cloneUserId = app.cloneUserId,
                                                ),
                                            )
                                        },
                                        selectedPackageName = (current as? GestureAction.LaunchApp)
                                            ?.packageName,
                                    )

                                    else -> GestureActionPickerScreen(
                                        trigger = GestureTriggerType.SHORT_SINGLE_TAP,
                                        current = current,
                                        catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.OverlayTap),
                                        onDismiss = { finish() },
                                        onSelect = { action -> save(action) },
                                        onOpenMyShortcuts = { subPage = 3 },
                                        onOpenPresetShortcuts = { subPage = 4 },
                                        onOpenPickApp = { subPage = 5 },
                                        onOpenExecuteShellCommand = { subPage = 1 },
                                        onOpenSimulateKeyEvent = { subPage = 2 },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) scheduleRestorePanel()
        super.onDestroy()
    }

    private fun scheduleRestorePanel() {
        if (restoreScheduled) return
        restoreScheduled = true
        val context = applicationContext
        val handler = Handler(Looper.getMainLooper())
        var attempts = 0
        fun attempt() {
            if (com.slideindex.app.overlay.volumepanel.VolumePanelOverlayWindow.show(context)) return
            if (++attempts < 4) handler.postDelayed({ attempt() }, 250L)
        }
        // Let the Activity close transition finish before the panel fades in.
        handler.postDelayed({ attempt() }, 500L)
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(
            R.anim.action_config_close_enter,
            R.anim.action_config_close_exit,
        )
    }

    companion object {
        private const val EXTRA_SLOT_INDEX = "slot_index"
        private const val EXTRA_CURRENT_ACTION = "current_action"

        fun createIntent(
            context: Context,
            slotIndex: Int,
            current: GestureAction?,
        ): Intent {
            val intent = Intent(context, ExpandPanelSlotEditActivity::class.java)
                .putExtra(EXTRA_SLOT_INDEX, slotIndex)
            current?.let {
                intent.putExtra(
                    EXTRA_CURRENT_ACTION,
                    QuickLauncherItemCodec.encodeActionPayload(it),
                )
            }
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }
    }
}
