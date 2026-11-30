package com.slideindex.app.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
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
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.overlay.volumepanel.SlotPickerRequest
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.actionconfig.ActionConfigNavHost
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import dagger.hilt.android.AndroidEntryPoint

/**
 * 扩展面板槽位编辑的真实页面：直接复用共享 [GestureActionPickerScreen]。
 */
@AndroidEntryPoint
class ExpandPanelSlotEditActivity : ComponentActivity() {

    @javax.inject.Inject lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val request = pendingRequest ?: run {
            finish()
            return
        }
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
                                wheels = request.wheels,
                                panels = request.panels,
                            ) {
                                var subPage by remember { mutableIntStateOf(0) }
                                val current = request.current ?: GestureAction.None
                                val deliver: (GestureAction) -> Unit = { action ->
                                    pendingRequest = null
                                    request.onSelect(action)
                                    restorePanel()
                                    finish()
                                }
                                when (subPage) {
                                    1 -> GestureExecuteShellCommandScreen(
                                        initialCommand = "",
                                        shellCommands = appSettings.shellCommands,
                                        onBack = { subPage = 0 },
                                        onConfirm = { command ->
                                            deliver(GestureAction.ExecuteShellCommand(command))
                                        },
                                    )

                                    2 -> GestureSimulateKeyEventScreen(
                                        initialAction = current as? GestureAction.SimulateKeyEvent,
                                        onBack = { subPage = 0 },
                                        onConfirm = { action -> deliver(action) },
                                    )

                                    3 -> MyShortcutsFolderScreen(
                                        activityShortcuts = request.activityShortcuts,
                                        onBack = { subPage = 0 },
                                        onBrowseNewShortcut = { subPage = 5 },
                                        currentAction = current,
                                        onSelectRadio = { action -> deliver(action) },
                                        overlayMode = true,
                                    )

                                    4 -> PresetShortcutsFolderScreen(
                                        onBack = { subPage = 0 },
                                        currentAction = current,
                                        onSelectRadio = { action -> deliver(action) },
                                        overlayMode = true,
                                    )

                                    5 -> ActivityShortcutPickAppScreen(
                                        onBack = { subPage = 0 },
                                        onSelectApp = { app ->
                                            deliver(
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
                                        onDismiss = {
                                            pendingRequest = null
                                            request.onCancel()
                                            restorePanel()
                                            finish()
                                        },
                                        onSelect = { action -> deliver(action) },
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

    private fun restorePanel() {
        com.slideindex.app.overlay.volumepanel.VolumePanelOverlayWindow.show(applicationContext)
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(
            R.anim.action_config_close_enter,
            R.anim.action_config_close_exit,
        )
    }

    companion object {
        @Volatile
        var pendingRequest: SlotPickerRequest? = null

        fun createIntent(context: Context): Intent {
            val intent = Intent(context, ExpandPanelSlotEditActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }
    }
}
