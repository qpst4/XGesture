package com.slideindex.app.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.slideindex.app.R
import com.slideindex.app.cloak.MasterCloakController

/**
 * 快捷设置磁贴：一键隐身 / 恢复（避开银行、政企、风控 App 无障碍检测）。
 */
class MasterCloakTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile(MasterCloakController.isCloaked(applicationContext))
    }

    override fun onClick() {
        super.onClick()
        val action = Runnable {
            val nowCloaked = MasterCloakController.toggle(applicationContext, showToast = true)
            updateTile(nowCloaked)
        }
        if (isLocked) {
            unlockAndRun(action)
        } else {
            action.run()
        }
    }

    private fun updateTile(cloaked: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (cloaked) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(
            if (cloaked) R.string.tile_master_cloak_active else R.string.tile_master_cloak,
        )
        tile.updateTile()
    }
}
