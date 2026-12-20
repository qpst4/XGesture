/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.service

import android.service.quicksettings.TileService
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.circle.CircleToSearchProtocol
import com.slideindex.app.circle.CircleToSearchTrigger
import com.slideindex.app.di.AppDependencies
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 即圈即搜快捷设置磁贴（对应 MiCTS 的 LaunchTileService）。
 *
 * 点击后读取 MiCTS 的「磁贴触发延迟」，与动作本身的默认延迟相互独立。
 */
@AndroidEntryPoint
class CircleToSearchTileService : TileService() {
    @Inject
    lateinit var deps: AppDependencies

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.gesture_action_circle_to_search)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val action = Runnable { triggerFromTile() }
        if (isLocked) unlockAndRun(action) else action.run()
    }

    private fun triggerFromTile() {
        scope.launch {
            val settings = runCatching {
                deps.settingsRepository.settings.first().circleToSearch
            }.getOrNull() ?: return@launch
            if (settings.tileTriggerDelayMs > 0L) delay(settings.tileTriggerDelayMs)
            val triggered = CircleToSearchTrigger.trigger(
                CircleToSearchProtocol.DEFAULT_ENTRY_POINT,
                applicationContext,
                settings.vibrate,
            )
            if (!triggered) {
                Toast.makeText(
                    applicationContext,
                    R.string.circle_to_search_trigger_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
