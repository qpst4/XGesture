package com.slideindex.app.ui.actionconfig

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.settings.PageTransitionStyle
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureQuickLauncherActionScreen
import com.slideindex.app.ui.GestureQuickWheelActionScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.navigation.rememberPageTransitionSpec
import com.slideindex.app.shell.ShellCommand
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack

@Serializable
private sealed interface ActionConfigNavRoute : NavKey {
    @Serializable
    data object Host : ActionConfigNavRoute

    @Serializable
    data class Config(val payload: String) : ActionConfigNavRoute
}

/**
 * 独立宿主的本地 Miuix 导航图：宿主页面 + 动作参数页。
 *
 * 这样进入/返回都由 NavDisplay 做，不再走 Activity 窗口动画。
 */
@Composable
fun ActionConfigNavHost(
    modifier: Modifier = Modifier,
    /** 与主窗口一致的页面转场样式；独立 Activity 传入自己的设置快照即可。 */
    pageTransitionStyleId: Int = PageTransitionStyle.MIUIX.id,
    wheels: List<com.slideindex.app.settings.QuickWheel> = emptyList(),
    panels: List<com.slideindex.app.launcher.QuickLauncherPanel> = emptyList(),
    shellCommands: List<ShellCommand> = emptyList(),
    content: @Composable () -> Unit,
) {
    val state = remember { ActionConfigHostState() }
    state.wheels = wheels
    state.panels = panels
    state.shellCommands = shellCommands
    val backStack = rememberNavBackStack<ActionConfigNavRoute>(ActionConfigNavRoute.Host)
    val pageTransition = rememberPageTransitionSpec(pageTransitionStyleId)
    val request = state.openRequest
    LaunchedEffect(request) {
        if (request != null) {
            state.openRequest = null
            backStack.add(
                ActionConfigNavRoute.Config(
                    QuickLauncherItemCodec.encodeActionPayload(request),
                ),
            )
        }
    }
    CompositionLocalProvider(LocalActionConfigHost provides state) {
        NavDisplay(
            backStack = backStack,
            onBack = {
                if (backStack.size > 1) backStack.removeLastOrNull()
            },
            modifier = modifier.fillMaxSize(),
            transition = pageTransition.transition,
            effects = pageTransition.effects,
        ) {
            entry<ActionConfigNavRoute.Host> {
                content()
            }
            entry<ActionConfigNavRoute.Config> { route ->
                val action = QuickLauncherItemCodec.parseActionPayload(route.payload)
                val back = { if (backStack.size > 1) backStack.removeLastOrNull() }
                when (action) {
                    is GestureAction.QuickWheel -> GestureQuickWheelActionScreen(
                        wheels = state.wheels,
                        initialWheelId = action.wheelId,
                        initialShape = action.shape,
                        initialSectorMask = action.manualSectorMask,
                        initialAnchorMode = action.anchorMode,
                        onBack = { back() },
                        onConfirm = { wheelId, shape, manualSectorMask, anchorMode ->
                            state.result = GestureAction.QuickWheel(
                                wheelId = wheelId,
                                shape = shape,
                                manualSectorMask = manualSectorMask,
                                anchorMode = anchorMode,
                            )
                            back()
                        },
                    )

                    is GestureAction.ExecuteShellCommand -> GestureExecuteShellCommandScreen(
                        initialCommand = action.command,
                        shellCommands = state.shellCommands,
                        onBack = { back() },
                        onConfirm = { command ->
                            state.result = GestureAction.ExecuteShellCommand(command)
                            back()
                        },
                    )

                    is GestureAction.SimulateKeyEvent -> GestureSimulateKeyEventScreen(
                        initialAction = action,
                        onBack = { back() },
                        onConfirm = { keyEvent ->
                            state.result = keyEvent
                            back()
                        },
                    )

                    is GestureAction.QuickLauncher -> GestureQuickLauncherActionScreen(
                        panels = state.panels,
                        initialPanelId = action.panelId,
                        initialPinned = action.pinned,
                        initialPinCurrentApp = action.pinCurrentApp,
                        onBack = { back() },
                        onConfirm = { panelId, pinned, pinCurrentApp ->
                            state.result = GestureAction.QuickLauncher(
                                panelId = panelId,
                                pinned = pinned,
                                pinCurrentApp = pinCurrentApp,
                            )
                            back()
                        },
                    )

                    else -> LaunchedEffect(Unit) { back() }
                }
            }
        }
    }
}

class ActionConfigHostState internal constructor() {
    internal var openRequest by mutableStateOf<GestureAction?>(null)
    internal var result by mutableStateOf<GestureAction?>(null)

    /** Filled by the host before opening the config destination. */
    var wheels: List<com.slideindex.app.settings.QuickWheel> = emptyList()
    var panels: List<com.slideindex.app.launcher.QuickLauncherPanel> = emptyList()
    var shellCommands: List<ShellCommand> = emptyList()

    fun open(action: GestureAction) {
        openRequest = action
    }

    internal fun consumeResult(): GestureAction? {
        val value = result
        result = null
        return value
    }
}

val LocalActionConfigHost = staticCompositionLocalOf<ActionConfigHostState?> { null }

/**
 * Opens the local config destination when this host has [ActionConfigNavHost];
 * otherwise falls back to [ActionConfigActivity] for hosts that have not migrated yet.
 */
@Composable
fun rememberActionConfigController(
    onResult: (GestureAction) -> Unit,
): (GestureAction) -> Unit {
    val host = LocalActionConfigHost.current
    return if (host != null) {
        rememberLocalActionConfigController(host, onResult)
    } else {
        rememberActivityActionConfigController(onResult)
    }
}

@Composable
private fun rememberLocalActionConfigController(
    host: ActionConfigHostState,
    onResult: (GestureAction) -> Unit,
): (GestureAction) -> Unit {
    val result = host.result
    LaunchedEffect(result) {
        if (result != null) {
            host.consumeResult()?.let(onResult)
        }
    }
    return { action -> host.open(action) }
}

@Composable
private fun rememberActivityActionConfigController(
    onResult: (GestureAction) -> Unit,
): (GestureAction) -> Unit {
    val context = LocalContext.current
    val activityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { activityResult ->
        if (activityResult.resultCode == android.app.Activity.RESULT_OK) {
            ActionConfigActivity.parseResult(activityResult.data)?.let(onResult)
        }
    }
    return { action ->
        activityLauncher.launch(ActionConfigActivity.createIntent(context, action))
    }
}
