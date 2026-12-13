package com.kalkan.guard

import android.content.Intent
import android.net.VpnService
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

class KalkanTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = getSharedPreferences(Prefs.FILE, MODE_PRIVATE)
        if (prefs.getBoolean(Prefs.ACTIVE, false)) {
            startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
        } else if (VpnService.prepare(this) == null) {
            ContextCompat.startForegroundService(this, Intent(this, DnsVpnService::class.java))
        } else {
            val launch = Intent(this, MainActivity::class.java)
                .setAction(MainActivity.ACTION_TILE_START)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launch)
        }
        qsTile?.state = if (prefs.getBoolean(Prefs.ACTIVE, false)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile?.label = if (prefs.getBoolean(Prefs.ACTIVE, false)) "Kalkan açık" else "Kalkan"
        qsTile?.updateTile()
    }

    private fun refreshTile() {
        val active = getSharedPreferences(Prefs.FILE, MODE_PRIVATE).getBoolean(Prefs.ACTIVE, false)
        qsTile?.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile?.label = if (active) "Kalkan açık" else "Kalkan"
        qsTile?.contentDescription = "DNS reklam koruması"
        qsTile?.updateTile()
    }
}
