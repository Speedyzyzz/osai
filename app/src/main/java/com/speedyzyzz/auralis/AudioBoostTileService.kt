package com.speedyzyzz.auralis

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlin.math.roundToInt

class AudioBoostTileService : TileService() {

    companion object {
        fun requestSync(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, AudioBoostTileService::class.java)
                )
            } catch (_: Exception) {}
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        AudioStateStore.init(this)
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        AudioStateStore.init(this)
        AudioEngineService.toggle(this)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val st = AudioStateStore.state.value
        tile.state = if (st.isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Osai"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (st.isEnabled) "+${st.boostPercent.roundToInt()}%" else "OFF"
        }
        tile.updateTile()
    }
}
