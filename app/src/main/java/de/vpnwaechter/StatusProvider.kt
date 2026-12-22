package de.vpnwaechter

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.wireguard.android.backend.Tunnel

/**
 * Schnittstelle für andere Apps (z. B. einen Launcher), die den VPN-Status anzeigen wollen.
 *
 * Nur lesend und nur mit der Berechtigung [PERMISSION], die der Nutzer der anderen App ausdrücklich
 * erlauben muss (Android fragt nach). Ohne sie gibt es nichts. Schlüssel und Server-Adressen werden
 * nie herausgegeben.
 *
 * Aufruf: `contentResolver.call(Uri.parse("content://de.vpnwaechter.status"), "status", null, null)`
 * Änderungen (außer den Datenmengen) meldet [StatusNotifier] an alle, die die Adresse beobachten.
 * Antwort: siehe [StatusProvider.Snapshot.toBundle].
 */
class StatusProvider : ContentProvider() {
    companion object {
        const val PERMISSION = "de.vpnwaechter.permission.READ_STATUS"
        const val METHOD_STATUS = "status"
        const val API_VERSION = 1
        val URI: Uri = Uri.parse("content://de.vpnwaechter.status")
    }

    enum class State(val key: String) {
        PROTECTED("protected"), PARTIAL("partial"), CONNECTING("connecting"),
        BLOCKED("blocked"), DISCONNECTED("disconnected"),
    }

    data class Snapshot(
        val state: State,
        val connection: String?,
        val network: String,
        val networkType: String,
        val automatic: Boolean,
        val upSince: Long,
        val rx: Long,
        val tx: Long,
        val handshake: Long,
        val error: String?,
    ) {
        fun toBundle() = Bundle().apply {
            putInt("version", API_VERSION)
            putString("state", state.key)
            putString("connection", connection)
            putString("network", network)
            putString("networkType", networkType)
            putBoolean("automatic", automatic)
            putLong("upSince", upSince)
            putLong("rx", rx)
            putLong("tx", tx)
            putLong("handshake", handshake)
            putString("error", error)
            // Änderungen werden über notifyChange gemeldet (siehe StatusNotifier), ständiges Nachfragen ist unnötig
            putBoolean("push", true)
            putLong("at", System.currentTimeMillis())
        }
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        if (ctx.checkCallingPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("$PERMISSION fehlt")
        }
        if (method != METHOD_STATUS) return null
        return snapshot().toBundle()
    }

    private fun snapshot(): Snapshot {
        val prefs = Prefs(App.instance)
        val up = TunnelManager.state.value == Tunnel.State.UP
        val active = TunnelManager.active.value
        val sample = if (up) TunnelManager.sample() else null
        // Das Netz kennt nur der Überwachungsdienst; läuft er nicht, bleibt es offen.
        val net = MonitorService.net.value.takeIf { MonitorService.running.value }
        val partial = up && summarize(active?.config)?.leaks?.isNotEmpty() == true
        return Snapshot(
            state = stateOf(up, partial, TunnelManager.blocking.value, TunnelManager.busy.value),
            connection = (if (up) active else prefs.profiles.let { all -> all.find { it.id == prefs.selectedProfileId } ?: all.firstOrNull() })?.name,
            network = net?.describe().orEmpty(),
            networkType = when (net) {
                is NetState.Wifi -> "wifi"; NetState.Mobile -> "mobile"; NetState.Other -> "other"; NetState.None -> "none"; null -> "unknown"
            },
            automatic = prefs.rulesEnabled,
            upSince = if (up) TunnelManager.upSince else 0L,
            rx = sample?.rx ?: 0L,
            tx = sample?.tx ?: 0L,
            handshake = sample?.handshake ?: 0L,
            error = TunnelManager.lastError.value,
        )
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}

/** Wie auf der Startseite: Teilweise geschützt > Geschützt > Internet gesperrt > Verbinde > Nicht verbunden. */
internal fun stateOf(up: Boolean, partial: Boolean, blocking: Boolean, busy: Boolean): StatusProvider.State = when {
    up && partial -> StatusProvider.State.PARTIAL
    up -> StatusProvider.State.PROTECTED
    blocking -> StatusProvider.State.BLOCKED
    busy -> StatusProvider.State.CONNECTING
    else -> StatusProvider.State.DISCONNECTED
}
