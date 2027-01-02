package com.slideindex.app.service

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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.duallauncher.DualRingLauncherStore
import com.slideindex.app.duallauncher.DualRingRing
import com.slideindex.app.duallauncher.toDualRingSlot
import com.slideindex.app.duallauncher.toQuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixPageBackdropHost
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.ui.picker.PickerApps
import com.slideindex.app.ui.ringlauncher.RingSlotPickScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * 双环槽位的整页选择器。
 *
 * 直接复用圆环启动器的应用/动作/快捷方式选择页，只把选中的 [QuickLauncherItem] 转成
 * 双环自己的 `DualRingSlot` 存储结构；自定义图标和文件夹/微件不属于双环槽位范围。
 */
@AndroidEntryPoint
class DualRingSlotConfigActivity : ComponentActivity() {
    @Inject lateinit var deps: AppDependencies

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val ring = intent.getStringExtra(EXTRA_RING)?.let(DualRingRing::fromId)
        val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, -1)
        if (ring == null || slotIndex < 0) {
            finish()
            return
        }
        DualRingLauncherStore.reload(this)

        setContent {
            MiuixTopLayerRoot {
                var appSettings by remember { mutableStateOf(deps.settingsRepository.readSnapshot()) }
                var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
                val config by DualRingLauncherStore.state.collectAsStateWithLifecycle()

                LaunchedEffect(ring, slotIndex) {
                    appSettings = deps.settingsRepository.settings.first()
                    apps = PickerApps.fromCached(
                        this@DualRingSlotConfigActivity,
                        deps.appRepository,
                        appSettings.freezerAppPackages,
                    )
                }

                CompositionLocalProvider(LocalAppDependencies provides deps) {
                    ModuleTheme(settings = appSettings) {
                        MiuixPageBackdropHost {
                            val slots = DualRingLauncherStore.effectiveSlots(
                                config.activeSet(),
                                ring,
                            )
                            val displayIndex = if (slotIndex in slots.indices) slotIndex else slots.size
                            val slotTitle = stringResource(
                                if (ring == DualRingRing.OUTER) {
                                    R.string.dual_ring_outer_slots
                                } else {
                                    R.string.dual_ring_inner_slots
                                },
                            ) + " · " + stringResource(
                                R.string.corner_gesture_slot_title,
                                displayIndex + 1,
                            )
                            RingSlotPickScreen(
                                slotIndex = displayIndex,
                                currentItem = slots.getOrNull(slotIndex)?.toQuickLauncherItem(),
                                apps = apps,
                                settings = appSettings,
                                onBack = { finish() },
                                onSelectItem = { item ->
                                    applySelection(ring, slotIndex, item)
                                    finish()
                                },
                                onSelectNoneMode = { _ ->
                                    applySelection(ring, slotIndex, null)
                                    finish()
                                },
                                onOpenCustomIconEditor = {},
                                launchCreateShortcut = { host, onResult ->
                                    CreateShortcutTrampoline.launch(
                                        context = this@DualRingSlotConfigActivity,
                                        host = host,
                                        onPrepare = {},
                                        onResult = onResult,
                                    )
                                },
                                screenTitle = slotTitle,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applySelection(
        ring: DualRingRing,
        slotIndex: Int,
        item: QuickLauncherItem?,
    ) {
        val slots = DualRingLauncherStore.effectiveSlots(
            DualRingLauncherStore.read(this).activeSet(),
            ring,
        )
        if (item == null) {
            if (slotIndex in slots.indices) {
                DualRingLauncherStore.setSlot(this, ring, slotIndex, null)
            }
            return
        }
        val slot = item.toDualRingSlot() ?: return
        DualRingLauncherStore.setSlot(this, ring, slotIndex, slot)
    }

    companion object {
        private const val EXTRA_RING = "ring"
        private const val EXTRA_SLOT_INDEX = "slot_index"

        fun createIntent(context: Context, ring: DualRingRing, slotIndex: Int): Intent =
            Intent(context, DualRingSlotConfigActivity::class.java).apply {
                putExtra(EXTRA_RING, ring.id)
                putExtra(EXTRA_SLOT_INDEX, slotIndex)
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}
