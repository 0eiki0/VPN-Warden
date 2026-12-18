package de.vpnwaechter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.VpnService
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.wireguard.android.backend.Tunnel
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

data class PermStatus(
    val vpn: Boolean = false,
    val notifications: Boolean = false,
    val fineLocation: Boolean = false,
    val bgLocation: Boolean = false,
    val locationOn: Boolean = false,
    val batteryFree: Boolean = false,
) {
    /** Alles, was für das Erkennen des WLAN-Namens nötig ist. */
    val ssidReadable get() = fineLocation && bgLocation && locationOn
    val missing get() = listOf(vpn, notifications, fineLocation, bgLocation, locationOn, batteryFree).count { !it }
}

/** UI-Zustand: jede Änderung wird sofort gespeichert. */
class AppState(private val ctx: Context) {
    private val prefs = Prefs(ctx)

    private fun <T> stored(initial: T, save: (T) -> Unit, after: () -> Unit = ::reevaluate) =
        object : ReadWriteProperty<Any?, T> {
            val s = mutableStateOf(initial)
            override fun getValue(thisRef: Any?, property: KProperty<*>) = s.value
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                s.value = value; save(value); after()
            }
        }

    // ---------------- Verbindungen ----------------
    var profiles by stored(prefs.profiles, { prefs.profiles = it }, {})
        private set
    var selectedId by stored(prefs.selectedProfileId, { prefs.selectedProfileId = it }, {})
        private set

    /** Die auf der Startseite ausgewählte Verbindung. */
    val selected: Profile? get() = profiles.find { it.id == selectedId } ?: profiles.firstOrNull()

    fun profile(id: String?): Profile? = profiles.find { it.id == id }
    fun profileName(id: String?): String = profile(id)?.name ?: str(R.string.selected_connection)

    /** Rückgabe: Fehlermeldung oder null. */
    fun validate(name: String, text: String): String? {
        if (name.isBlank()) return str(R.string.err_name)
        return try { TunnelManager.parseConfig(text.trim()); null }
        catch (e: Exception) { str(R.string.err_config, e.message ?: e.javaClass.simpleName) }
    }

    /** Legt eine neue Verbindung an (id == null) oder ändert eine bestehende. */
    fun saveProfile(id: String?, name: String, text: String): String? {
        validate(name, text)?.let { return it }
        val clean = text.trim()
        if (id == null) {
            val p = Profile(Prefs.newId(), name.trim(), clean)
            profiles = profiles + p
            if (profiles.size == 1) selectedId = p.id
            EventLog.add(str(R.string.log_added, p.name))
        } else {
            profiles = profiles.map { if (it.id == id) it.copy(name = name.trim(), config = clean) else it }
            EventLog.add(str(R.string.log_changed, name.trim()))
            // läuft genau diese Verbindung gerade -> mit neuer Konfiguration neu aufbauen
            if (TunnelManager.active.value?.id == id) TunnelManager.reapply(str(R.string.r_config_changed))
        }
        return null
    }

    fun deleteProfile(id: String) {
        val p = profile(id) ?: return
        if (TunnelManager.active.value?.id == id) {
            prefs.desiredOn = false; TunnelManager.down(str(R.string.r_deleted, p.name))
        }
        profiles = profiles.filterNot { it.id == id }
        if (selectedId == id) selectedId = profiles.firstOrNull()?.id
        // Regeln, die auf diese Verbindung zeigen, auf „Ausgewählte“ zurücksetzen
        if ((unknownTarget as? Target.Connect)?.profileId == id) unknownTarget = Target.Connect(null)
        if ((mobileTarget as? Target.Connect)?.profileId == id) mobileTarget = Target.Connect(null)
        if (untrusted.containsValue(id)) untrusted = untrusted.mapValues { (_, v) -> if (v == id) null else v }
        EventLog.add(str(R.string.log_deleted, p.name))
    }

    /** Auf der Startseite auswählen; läuft das VPN, wird sofort gewechselt. */
    fun select(id: String) {
        selectedId = id
        if (TunnelManager.state.value == Tunnel.State.UP && TunnelManager.active.value?.id != id) connect(id)
    }

    /** Verbindung in der Liste (= Reihenfolge der Ausweichverbindungen) um [delta] Plätze verschieben. */
    fun moveProfile(id: String, delta: Int) {
        val i = profiles.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in profiles.indices) return
        profiles = profiles.toMutableList().apply { add(j, removeAt(i)) }
    }

    // ---------------- Ausweichverbindungen ----------------
    var fallbackEnabled by stored(prefs.fallbackEnabled, { prefs.fallbackEnabled = it }, {})
    var returnMode by stored(prefs.returnMode, { prefs.returnMode = it })
    var returnMinutes by stored(prefs.returnMinutes, { prefs.returnMinutes = it })

    // ---------------- Regeln ----------------
    var rulesEnabled by stored(prefs.rulesEnabled, { prefs.rulesEnabled = it })
    var trusted by stored(prefs.trustedSsids, { prefs.trustedSsids = it })
    var untrusted by stored(prefs.untrustedSsids, { prefs.untrustedSsids = it })
    var unknownTarget by stored(prefs.unknownWifiTarget, { prefs.unknownWifiTarget = it })
    var mobileTarget by stored(prefs.mobileTarget, { prefs.mobileTarget = it })

    // ---------------- Dauerbetrieb ----------------
    var autostart by stored(prefs.autostart, { prefs.autostart = it }, {})
    var keepAlive by stored(prefs.keepAlive, { prefs.keepAlive = it }, {})
    var killSwitch by stored(prefs.killSwitch, { prefs.killSwitch = it }, {
        if (!prefs.killSwitch && TunnelManager.blocking.value) TunnelManager.down(str(R.string.r_block_off))
        else reevaluate()
    })
    var serviceEnabled by stored(prefs.serviceEnabled, { prefs.serviceEnabled = it }, {
        if (prefs.serviceEnabled) { MonitorService.start(ctx); Watchdog.schedule(ctx) }
        else { MonitorService.start(ctx, MonitorService.ACTION_STOP); Watchdog.cancel(ctx) }
    })

    // ---------------- Darstellung ----------------
    var theme by stored(prefs.theme, { prefs.theme = it }, {})

    // ---------------- App-Ausnahmen ----------------
    var excludedApps by stored(prefs.excludedApps, { prefs.excludedApps = it }, {
        TunnelManager.applyExclusions(str(R.string.r_exclusions_changed))
    })

    // ---------------- Updates ----------------
    var updateCheck by stored(prefs.updateCheck, { prefs.updateCheck = it }, {
        if (prefs.updateCheck) Updater.schedule(ctx) else Updater.cancel(ctx)
    })

    fun storedUpdate(): Pair<String, String>? =
        prefs.availableVersion?.let { it to (prefs.availableUrl ?: Updater.RELEASES_PAGE) }

    fun lastUpdateCheck(): Long = prefs.lastUpdateCheck

    fun lastUpdateCheckText(): String =
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(prefs.lastUpdateCheck))

    /** Bildschirm, den die App öffnen soll (z. B. nach Antippen der Update-Benachrichtigung). */
    var openRequest by mutableStateOf<Screen?>(null)

    var perms by mutableStateOf(PermStatus())
        private set

    fun refreshPerms() {
        fun g(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        perms = PermStatus(
            vpn = VpnService.prepare(ctx) == null,
            // Erst ab Android 13 eine eigene Berechtigung
            notifications = android.os.Build.VERSION.SDK_INT < 33 || g(Manifest.permission.POST_NOTIFICATIONS),
            fineLocation = g(Manifest.permission.ACCESS_FINE_LOCATION),
            bgLocation = g(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            locationOn = ctx.getSystemService(LocationManager::class.java).isLocationEnabled,
            batteryFree = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
        )
    }

    fun reevaluate() {
        if (prefs.serviceEnabled) MonitorService.start(ctx, MonitorService.ACTION_REEVALUATE)
    }

    /** profileId == null: ausgewählte Verbindung */
    fun connect(profileId: String? = null) {
        if (prefs.serviceEnabled) MonitorService.start(ctx, MonitorService.ACTION_CONNECT, profileId)
        else {
            prefs.desiredOn = true; prefs.desiredProfileId = profileId
            TunnelManager.up(profileId, str(R.string.r_manual))
        }
    }

    fun disconnect() {
        if (prefs.serviceEnabled) MonitorService.start(ctx, MonitorService.ACTION_DISCONNECT)
        else { prefs.desiredOn = false; TunnelManager.down(str(R.string.r_manual)) }
    }
}

/** Kurze Zusammenfassung einer Konfiguration für die Anzeige. */
data class ConfigSummary(
    val address: String, val endpoint: String, val dns: String, val allowedIps: String,
    /** Hinweise, welcher Verkehr NICHT durch das VPN geht (leer = alles geschützt). */
    val leaks: List<String>,
)

fun summarize(text: String?): ConfigSummary? = text?.let {
    try {
        val c = TunnelManager.parseConfig(it)
        val peer = c.peers.firstOrNull()
        ConfigSummary(
            address = c.`interface`.addresses.joinToString().ifEmpty { "–" },
            endpoint = peer?.endpoint?.map { e -> e.toString() }?.orElse("–") ?: "–",
            dns = c.`interface`.dnsServers.joinToString { d -> d.hostAddress ?: "" }.ifEmpty { "–" },
            allowedIps = peer?.allowedIps?.joinToString().orEmpty().ifEmpty { "–" },
            leaks = leakAnalysis(c),
        )
    } catch (_: Exception) { null }
}

/**
 * Bildet das Verhalten der WireGuard-Bibliothek nach: Hat die Konfiguration genau einen Peer mit
 * einer Standardroute (/0), sperrt Android jede IP-Familie, für die es keine Adresse/Route gibt.
 * Andernfalls (Split-Tunnel oder mehrere Peers) gibt die Bibliothek IPv4 und IPv6 frei – alles,
 * was nicht in den erlaubten IPs steht, geht dann direkt am VPN vorbei.
 */
private fun leakAnalysis(c: com.wireguard.config.Config): List<String> {
    val routes = c.peers.flatMap { it.allowedIps }
    val addrs = c.`interface`.addresses
    val full4 = routes.any { it.mask == 0 && it.address is java.net.Inet4Address }
    val full6 = routes.any { it.mask == 0 && it.address is java.net.Inet6Address }
    val strict = c.peers.size == 1 && routes.any { it.mask == 0 }
    fun present(v6: Boolean) =
        addrs.any { (it.address is java.net.Inet6Address) == v6 } || routes.any { (it.address is java.net.Inet6Address) == v6 }
    val out = mutableListOf<String>()
    if (!full4 && (!strict || present(false)))
        out += str(R.string.leak_v4, routes.filter { it.address is java.net.Inet4Address }.joinToString().ifEmpty { "–" })
    if (!full6 && (!strict || present(true)))
        out += str(R.string.leak_v6)
    return out
}
