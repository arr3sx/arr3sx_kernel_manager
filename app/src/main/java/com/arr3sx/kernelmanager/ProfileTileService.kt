package com.arr3sx.kernelmanager

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.arr3sx.kernelmanager.data.BootConfig
import com.arr3sx.kernelmanager.data.KernelRepository
import com.arr3sx.kernelmanager.data.PerformanceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Quick Settings tile that cycles the active arr3sx performance profile. */
class ProfileTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        CoroutineScope(Dispatchers.IO).launch {
            val status = KernelRepository.readStatus()
            updateTile(status?.profile)
        }
    }

    override fun onClick() {
        super.onClick()
        CoroutineScope(Dispatchers.IO).launch {
            val current = KernelRepository.readStatus()?.profile ?: PerformanceProfile.BALANCED
            val next = PerformanceProfile.fromId((current.id + 1) % PerformanceProfile.entries.size)
            val ok = KernelRepository.applyNode("profile", next.id.toString())
            if (ok) {
                BootConfig.update(applicationContext) { it.copy(profileId = next.id) }
                updateTile(next)
            }
        }
    }

    private fun updateTile(profile: PerformanceProfile?) {
        val tile = qsTile ?: return
        if (profile == null) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "arr3sx"
            tile.subtitle = "No hook"
        } else {
            tile.state = if (profile == PerformanceProfile.BATTERY) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            tile.label = "arr3sx"
            tile.subtitle = profile.label
        }
        tile.updateTile()
    }
}
