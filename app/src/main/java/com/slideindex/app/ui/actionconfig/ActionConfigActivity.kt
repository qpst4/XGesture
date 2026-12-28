package com.slideindex.app.ui.actionconfig

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.QuickWheelAnchorMode
import com.slideindex.app.gesture.QuickWheelLaunchShape
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.ui.GestureQuickLauncherActionScreen
import com.slideindex.app.ui.GestureQuickWheelActionScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * 「快捷轮盘 / 快速启动器 / 模拟按键」动作参数配置页的独立宿主。
 *
 * 没有 MainNavHost 的入口（快速启动器添加、圆环、蜂窝、小组件、浮层）通过
 * `startActivityForResult` 打开它；结果仍是编码后的 [GestureAction]。
 *
 * 有 MainNavHost 的入口继续用 `QuickWheelActionConfig` / `QuickLauncherActionConfig`
 * 路由，两边渲染的是同一套配置页面。
 */
@AndroidEntryPoint
class ActionConfigActivity : ComponentActivity() {

    @javax.inject.Inject lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val action = parseAction(intent) ?: run {
            finish()
            return
        }
        applyTransition(
            overrideType = Activity.OVERRIDE_TRANSITION_OPEN,
            enterAnim = R.anim.action_config_open_enter,
            exitAnim = R.anim.action_config_open_exit,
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
                            when (action) {
                                is GestureAction.QuickWheel -> GestureQuickWheelActionScreen(
                                    wheels = appSettings.launcher.quickWheels,
                                    initialWheelId = action.wheelId,
                                    initialShape = action.shape,
                                    initialSectorMask = action.manualSectorMask,
                                    initialAnchorMode = action.anchorMode,
                                    onBack = { finish() },
                                    onConfirm = { wheelId, shape, manualSectorMask, anchorMode ->
                                        finishWith(
                                            GestureAction.QuickWheel(
                                                wheelId = wheelId,
                                                shape = shape,
                                                manualSectorMask = manualSectorMask,
                                                anchorMode = anchorMode,
                                            ),
                                        )
                                    },
                                )

                                is GestureAction.QuickLauncher -> GestureQuickLauncherActionScreen(
                                    panels = appSettings.quickLauncherPanels,
                                    initialPanelId = action.panelId,
                                    initialPinned = action.pinned,
                                    initialPinCurrentApp = action.pinCurrentApp,
                                    onBack = { finish() },
                                    onConfirm = { panelId, pinned, pinCurrentApp ->
                                        finishWith(
                                            GestureAction.QuickLauncher(
                                                panelId = panelId,
                                                pinned = pinned,
                                                pinCurrentApp = pinCurrentApp,
                                            ),
                                        )
                                    },
                                )

                                is GestureAction.SimulateKeyEvent -> GestureSimulateKeyEventScreen(
                                    initialAction = action,
                                    onBack = { finish() },
                                    onConfirm = { keyEvent -> finishWith(keyEvent) },
                                )

                                else -> finish()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        applyTransition(
            overrideType = Activity.OVERRIDE_TRANSITION_CLOSE,
            enterAnim = R.anim.action_config_close_enter,
            exitAnim = R.anim.action_config_close_exit,
        )
    }

    private fun applyTransition(overrideType: Int, enterAnim: Int, exitAnim: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(overrideType, enterAnim, exitAnim)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(enterAnim, exitAnim)
        }
    }

    private fun finishWith(action: GestureAction) {
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(EXTRA_RESULT_ACTION, QuickLauncherItemCodec.encodeActionPayload(action)),
        )
        finish()
    }

    companion object {
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_RESULT_ACTION = "result_action"

        fun createIntent(context: Context, action: GestureAction): Intent {
            val intent = Intent(context, ActionConfigActivity::class.java)
                .putExtra(EXTRA_ACTION, QuickLauncherItemCodec.encodeActionPayload(action))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun parseResult(data: Intent?): GestureAction? {
            val payload = data?.getStringExtra(EXTRA_RESULT_ACTION) ?: return null
            return QuickLauncherItemCodec.parseActionPayload(payload)
        }

        private fun parseAction(intent: Intent?): GestureAction? {
            val payload = intent?.getStringExtra(EXTRA_ACTION) ?: return null
            return QuickLauncherItemCodec.parseActionPayload(payload)
        }
    }
}
