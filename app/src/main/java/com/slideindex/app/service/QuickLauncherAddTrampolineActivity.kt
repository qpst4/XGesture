package com.slideindex.app.service

import com.slideindex.app.di.AppDependencies
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.ui.quicklauncher.QuickLauncherAddFlowScreen
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel

/**
 * 「向快速启动器面板添加条目」的透明 Activity 壳。
 *
 * 页面本身与设置入口共用 `QuickLauncherAddFlowScreen`（Miuix 设置页 + 同一套子页），
 * 这里只负责：读 panelId、提供主题、关闭时通知浮层恢复。
 */
@dagger.hilt.android.AndroidEntryPoint
class QuickLauncherAddTrampolineActivity : ComponentActivity() {

    @javax.inject.Inject lateinit var deps: AppDependencies

    private val viewModel: ExtensionSettingsViewModel by viewModels()

    private var dismissed = false

    /**
     * 本次流程的令牌（由 [QuickLauncherAddTrampoline.launch] 下发）。
     *
     * 一个旧实例可能在后台活很久：用户从 recents 回来再退出时，它的 onDestroy 只能结束**自己
     * 这一轮**，不能把后来新起的那一轮一起清掉。
     */
    private var flowToken: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        flowToken = intent.getLongExtra(EXTRA_FLOW_TOKEN, 0L)
        if (savedInstanceState?.getBoolean(STATE_DISMISSED, false) == true) {
            finish()
            return
        }
        val panelId = intent.getStringExtra(EXTRA_PANEL_ID).orEmpty()
        if (panelId.isBlank()) {
            finishPicker()
            return
        }

        setContent {
            MiuixTopLayerRoot {
                var appSettings by remember { mutableStateOf(deps.settingsRepository.readSnapshot()) }
                LaunchedEffect(Unit) {
                    deps.settingsRepository.settings.collect { appSettings = it }
                }
                CompositionLocalProvider(LocalAppDependencies provides deps) {
                    ModuleTheme(settings = appSettings) {
                        MiuixPageBackdropHost {
                            com.slideindex.app.ui.actionconfig.ActionConfigNavHost(
                                pageTransitionStyleId = appSettings.pageTransitionStyleId,
                                wheels = appSettings.launcher.quickWheels,
                                panels = appSettings.quickLauncherPanels,
                                shellCommands = appSettings.shellCommands,
                            ) {
                                QuickLauncherAddFlowScreen(
                                    panelId = panelId,
                                    viewModel = viewModel,
                                    onExit = { finishPicker() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 只有真的在前台才算"添加页挡着面板"：按 Home 离开后浮层要恢复正常（顶栏 / 返回键）。
        QuickLauncherAddTrampoline.onAddPageResumed(flowToken)
    }

    override fun onPause() {
        super.onPause()
        QuickLauncherAddTrampoline.onAddPagePaused(flowToken)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_DISMISSED, dismissed)
    }

    override fun onDestroy() {
        // 配置变更时这一轮流程还活着（新实例会用同一个 flowToken 续上），不能在这里提前收尾，
        // 否则会平白触发一次 onDismiss（面板在添加页背后被重开）、并把"添加页在前台"一起清掉。
        if (!dismissed && !isChangingConfigurations) {
            QuickLauncherAddTrampoline.deliverDismiss(flowToken)
        }
        super.onDestroy()
    }

    private fun finishPicker() {
        if (dismissed) return
        dismissed = true
        QuickLauncherAddTrampoline.deliverDismiss(flowToken)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val EXTRA_PANEL_ID = "panel_id"
        private const val EXTRA_PANEL_SIDE = "panel_side"
        private const val EXTRA_FLOW_TOKEN = "flow_token"
        private const val STATE_DISMISSED = "dismissed"

        fun createIntent(
            context: Context,
            panelId: String,
            panelSide: PanelSide,
            flowToken: Long,
        ): Intent =
            Intent(context, QuickLauncherAddTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_PANEL_ID, panelId)
                putExtra(EXTRA_PANEL_SIDE, panelSide.name)
                putExtra(EXTRA_FLOW_TOKEN, flowToken)
            }
    }
}
