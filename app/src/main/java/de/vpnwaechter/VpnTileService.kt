package de.vpnwaechter

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.wireguard.android.backend.Tunnel

/** Kachel in den Schnelleinstellungen zum Ein-/Ausschalten. */
class VpnTileService : TileService() {
    companion object {
        fun requestUpdate(ctx: Context) {
            try { requestListeningState(ctx, ComponentName(ctx, VpnTileService::class.java)) } catch (_: Exception) { }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val up = TunnelManager.state.value == Tunnel.State.UP
        tile.state = if (up) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            up -> TunnelManager.active.value?.name ?: str(R.string.connected)
            TunnelManager.blocking.value -> str(R.string.blocked)
            else -> str(R.string.disconnected)
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val protecting = TunnelManager.state.value == Tunnel.State.UP || TunnelManager.blocking.value
        // Abschalten nur mit entsperrtem Handy – sonst könnte jeder am Sperrbildschirm das VPN ausschalten
        if (protecting && isLocked) {
            unlockAndRun { MonitorService.start(this, MonitorService.ACTION_TOGGLE) }
            return
        }
        MonitorService.start(this, MonitorService.ACTION_TOGGLE)
        qsTile?.let {
            it.state = Tile.STATE_UNAVAILABLE
            it.subtitle = "…"
            it.updateTile()
        }
    }
}
