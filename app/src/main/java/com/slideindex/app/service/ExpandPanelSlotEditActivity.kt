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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.overlay.volumepanel.ExpandPanelSlotPicker
import com.slideindex.app.overlay.volumepanel.SlotPickerRequest
import com.slideindex.app.ui.actionconfig.ActionConfigNavHost
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * 扩展面板槽位编辑的真实页面。
 *
 * 扩展面板本身是 overlay 窗口，不能承载页面级导航；编辑槽位时收起面板语义，
 * 由本 Activity 承载编辑页，结果通过 [pendingRequest] 回调回面板。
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
                                ExpandPanelSlotPicker(
                                    allApps = request.allApps,
                                    activityShortcuts = request.activityShortcuts,
                                    current = request.current,
                                    editingSubtitle = request.editingSubtitle,
                                    wheels = request.wheels,
                                    panels = request.panels,
                                    widgetPanelPages = request.widgetPanelPages,
                                    imeBottom = request.imeBottom,
                                    onSelect = { action ->
                                        pendingRequest = null
                                        request.onSelect(action)
                                        finish()
                                    },
                                    onCancel = {
                                        pendingRequest = null
                                        request.onCancel()
                                        finish()
                                    },
                                    onClearSlot = request.onClearSlot?.let { clear ->
                                        {
                                            pendingRequest = null
                                            clear()
                                            finish()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(
            R.anim.action_config_close_enter,
            R.anim.action_config_close_exit,
        )
    }

    companion object {
        /** The overlay window has no ActivityResultRegistry; deliver through this hand-off. */
        @Volatile
        var pendingRequest: SlotPickerRequest? = null

        fun createIntent(context: Context): Intent {
            val intent = Intent(context, ExpandPanelSlotEditActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }
    }
}
