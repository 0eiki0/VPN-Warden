package de.vpnwaechter

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.IBinder
import android.os.PowerManager
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Dauerhaft laufender Vordergrund-Dienst:
 *  - beobachtet WLAN/Mobilfunk und wendet die Regeln an
 *  - hält das VPN am Leben (Neuverbindung bei Abbruch)
 *  - zeigt die Status-Benachrichtigung
 */
class MonitorService : Service() {

    companion object {
        const val ACTION_REEVALUATE = "de.vpnwaechter.REEVALUATE"
        const val ACTION_CONNECT = "de.vpnwaechter.CONNECT"
        const val ACTION_DISCONNECT = "de.vpnwaechter.DISCONNECT"
        const val ACTION_TOGGLE = "de.vpnwaechter.TOGGLE"
        const val ACTION_ALWAYS_ON = "de.vpnwaechter.ALWAYS_ON"
        const val ACTION_STOP = "de.vpnwaechter.STOP"
        const val EXTRA_PROFILE = "profile"

        private val _net = MutableStateFlow<NetState>(NetState.None)
        val net: StateFlow<NetState> = _net

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(ctx: Context, action: String? = null, profileId: String? = null) {
            val i = Intent(ctx, MonitorService::class.java).setAction(action)
            if (profileId != null) i.putExtra(EXTRA_PROFILE, profileId)
            try {
                ctx.startForegroundService(i)
            } catch (e: Exception) {
                EventLog.add(str(R.string.log_service_failed, e.javaClass.simpleName))
                // Fallback: direkt schalten, falls möglich
                when (action) {
                    ACTION_CONNECT, ACTION_ALWAYS_ON -> TunnelManager.up(profileId, str(R.string.r_manual))
                    ACTION_DISCONNECT -> TunnelManager.down(str(R.string.r_manual))
                    ACTION_TOGGLE ->
                        if (TunnelManager.state.value == Tunnel.State.UP || TunnelManager.blocking.value) {
                            Prefs(ctx).desiredOn = false; TunnelManager.down(str(R.string.r_manual))
                        } else TunnelManager.up(null, str(R.string.r_manual))
                }
            }
        }
    }

    /** Die Teile eines Netzes, die für Regeln und Anzeige zählen (ohne Signalstärke & Co.). */
    private fun relevant(c: NetworkCapabilities): List<Any?> {
        val info = c.transportInfo as? WifiInfo
        return listOf(
            c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            info?.ssid, info?.currentSecurityType,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: Prefs
    private lateinit var cm: ConnectivityManager
    private val networks = ConcurrentHashMap<Network, NetworkCapabilities>()
    private var lastEvaluatedKey: String? = null
    private var evalJob: Job? = null
    private var retryJob: Job? = null
    private var retryCount = 0
    private var started = false
    private var suppressRulesOnce = false
    private var healthJob: Job? = null
    /** Neustarts wegen fehlendem Handshake, ohne dass es danach besser wurde */
    private var failedRestarts = 0
    private var restartedByHealth = false

    private val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val old = networks.put(network, caps)
            // Android meldet auch jede Änderung der Signalstärke. Nur reagieren, wenn sich
            // etwas für die Regeln Relevantes geändert hat – spart Aufwachen und Akku.
            if (old == null || relevant(old) != relevant(caps)) scheduleEvaluate(false)
        }
        override fun onLost(network: Network) {
            networks.remove(network)
            scheduleEvaluate(false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        cm = getSystemService(ConnectivityManager::class.java)
        goForeground()
        _running.value = true

        // Standard-NetworkRequest enthält NOT_VPN -> wir sehen nur die echten Netze
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(req, callback)

        scope.launch {
            combine(TunnelManager.state, TunnelManager.active, TunnelManager.blocking, _net) { s, _, _, _ -> s }
                .collect { s ->
                    updateNotification()
                    VpnTileService.requestUpdate(this@MonitorService)
                    if (s == Tunnel.State.UP) {
                        retryCount = 0; retryJob?.cancel()
                        if (healthJob?.isActive != true) scheduleHealthCheck(Health.interval(failedRestarts))
                    } else { maybeBlock(); maybeReconnect() }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (!started) {
            started = true
            // Beim (Neu-)Start: gewünschten Zustand wiederherstellen
            if (prefs.desiredOn && !prefs.rulesEnabled) TunnelManager.up(prefs.desiredProfileId, str(R.string.r_restore))
            // Bei manuellem Schalten die Regeln beim ersten Durchlauf nicht sofort anwenden
            suppressRulesOnce = intent?.action in listOf(ACTION_CONNECT, ACTION_DISCONNECT, ACTION_TOGGLE)
            scheduleEvaluate(true)
        }
        when (intent?.action) {
            ACTION_CONNECT -> connect(intent.getStringExtra(EXTRA_PROFILE), str(R.string.r_manual))
            ACTION_DISCONNECT -> { prefs.desiredOn = false; TunnelManager.down(str(R.string.r_manual)) }
            ACTION_TOGGLE -> {
                if (TunnelManager.state.value == Tunnel.State.UP || TunnelManager.blocking.value) {
                    prefs.desiredOn = false; TunnelManager.down(str(R.string.r_tile))
                } else connect(null, str(R.string.r_tile))
            }
            ACTION_ALWAYS_ON -> {
                // Android-"Durchgehend aktives VPN": einschalten, außer eine Regel sagt AUS
                val d = Rules.decide(prefs, _net.value)
                when {
                    prefs.rulesEnabled && d.target == Target.Off -> EventLog.add(str(R.string.log_always_on_ignored, d.reason))
                    prefs.rulesEnabled && d.target is Target.Connect ->
                        connect((d.target as Target.Connect).profileId, str(R.string.r_always_on))
                    else -> connect(if (prefs.desiredOn) prefs.desiredProfileId else null, str(R.string.r_always_on))
                }
            }
            ACTION_REEVALUATE -> scheduleEvaluate(true)
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _running.value = false
        try { cm.unregisterNetworkCallback(callback) } catch (_: Exception) { }
        scope.cancel()
        super.onDestroy()
    }

    /** Wird aufgerufen, wenn die App aus "Zuletzt verwendet" weggewischt wird. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (prefs.serviceEnabled) Watchdog.kickSoon(this)
    }

    private fun connect(profileId: String?, reason: String) {
        prefs.desiredOn = true
        prefs.desiredProfileId = profileId
        TunnelManager.up(profileId, reason)
    }

    private fun goForeground() {
        val n = Notifications.status(this, TunnelManager.active.value?.name, TunnelManager.blocking.value, _net.value, prefs.rulesEnabled)
        startForeground(Notifications.ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun updateNotification() {
        val n = Notifications.status(this, TunnelManager.active.value?.name, TunnelManager.blocking.value, _net.value, prefs.rulesEnabled)
        try { getSystemService(NotificationManager::class.java).notify(Notifications.ID_STATUS, n) } catch (_: SecurityException) { }
    }

    /**
     * Ermittelt das Netz, über das Android den Verkehr tatsächlich schickt.
     * Ein WLAN ohne funktionierendes Internet (nicht "validiert") nutzt Android nicht, wenn
     * Mobilfunk verfügbar ist – dann gilt die Mobilfunk-Regel, sonst bliebe der Mobilfunk-
     * Verkehr evtl. ungeschützt, weil das (vertrauenswürdige) WLAN noch verbunden ist.
     */
    private fun currentNetState(): NetState {
        val all = networks.values.toList()
        val wifis = all.filter { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
        val hasCell = all.any { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) }
        val wifi = wifis.firstOrNull { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
            ?: wifis.firstOrNull()?.takeIf { !hasCell }
        if (wifi != null) {
            val info = wifi.transportInfo as? WifiInfo
            val ssid = info?.ssid?.removePrefix("\"")?.removeSuffix("\"")
                ?.takeIf { it.isNotBlank() && it != WifiManagerUnknownSsid }
            return NetState.Wifi(ssid, isSecure(info))
        }
        if (hasCell) return NetState.Mobile
        if (all.isNotEmpty()) return NetState.Other
        return NetState.None
    }

    /** Mit Passwort geschützt? Offen, OWE ("Enhanced Open") und unbekannt zählen als unsicher. */
    private fun isSecure(info: WifiInfo?): Boolean = when (info?.currentSecurityType ?: WifiInfo.SECURITY_TYPE_UNKNOWN) {
        WifiInfo.SECURITY_TYPE_OPEN, WifiInfo.SECURITY_TYPE_OWE, WifiInfo.SECURITY_TYPE_UNKNOWN -> false
        else -> true
    }

    /** Netzwechsel kurz "entprellen", damit nicht bei jedem Zwischenschritt geschaltet wird. */
    private fun scheduleEvaluate(force: Boolean) {
        evalJob?.cancel()
        evalJob = scope.launch {
            delay(if (force) 300 else 2000)
            evaluate(force)
        }
    }

    private fun evaluate(force: Boolean) {
        val state = currentNetState()
        _net.value = state
        val key = state.toString()
        val changed = key != lastEvaluatedKey
        lastEvaluatedKey = key
        if (changed) {
            EventLog.add(str(R.string.log_net, state.describe()))
            // Neues Netz -> Wiederverbinden sofort mit kurzen Abständen neu beginnen
            retryCount = 0
            retryJob?.cancel()
            // Nach einem Netzwechsel bald prüfen, ob der Server noch antwortet
            failedRestarts = 0
            if (TunnelManager.state.value == Tunnel.State.UP) scheduleHealthCheck(Health.AFTER_NET_CHANGE_MS)
        }

        val suppress = suppressRulesOnce
        suppressRulesOnce = false
        if (prefs.rulesEnabled && (changed || force) && !suppress) {
            val d = Rules.decide(prefs, state)
            when (val t = d.target) {
                is Target.Connect -> connect(t.profileId, d.reason)
                Target.Off -> { prefs.desiredOn = false; TunnelManager.down(d.reason) }
                Target.Keep -> { maybeBlock(); maybeReconnect() }
            }
        } else {
            maybeBlock(); maybeReconnect()
        }
        if (changed || force) updateNotification()
    }

    /** "Immer aktiv halten": wenn das VPN an sein soll, aber aus ist -> neu verbinden (mit Backoff). */
    private fun maybeReconnect() {
        if (!shouldReconnect()) return
        if (retryJob?.isActive == true) return
        retryJob = scope.launch {
            while (shouldReconnect()) {
                delay(retryDelay(retryCount, prefs.killSwitch))
                // Läuft gerade ein Verbindungsaufbau (kann bis ~10 s dauern), dessen Ende abwarten
                TunnelManager.busy.first { !it }
                if (!shouldReconnect()) break
                retryCount++
                TunnelManager.up(prefs.desiredProfileId, str(R.string.r_auto_reconnect))
                TunnelManager.busy.first { !it }
            }
        }
    }

    /**
     * Prüft regelmäßig, ob der Server noch antwortet (siehe [Health]) – nur bei eingeschaltetem
     * Bildschirm, damit das Handy im Standby nicht deswegen aufwacht. Läuft nur, solange das VPN steht.
     */
    private fun scheduleHealthCheck(firstDelay: Long) {
        healthJob?.cancel()
        healthJob = scope.launch {
            var wait = firstDelay
            while (TunnelManager.state.value == Tunnel.State.UP) {
                delay(wait)
                if (getSystemService(PowerManager::class.java).isInteractive) checkHandshake()
                wait = Health.interval(failedRestarts)
            }
        }
    }

    private suspend fun checkHandshake() {
        val p = TunnelManager.active.value ?: return
        val keepalive = withContext(Dispatchers.Default) { Health.keepalive(p.config) } ?: return
        val latest = withContext(Dispatchers.IO) { TunnelManager.latestHandshake() } ?: return
        if (!Health.isStale(latest, System.currentTimeMillis(), keepalive, TunnelManager.upSince)) {
            if (restartedByHealth) { restartedByHealth = false; failedRestarts = 0 }
            return
        }
        if (restartedByHealth) failedRestarts++
        restartedByHealth = true
        TunnelManager.restart(str(R.string.r_no_handshake))
    }

    /** Kill-Switch: VPN sollte an sein, ist es aber nicht -> Internet sperren. */
    private fun maybeBlock() {
        if (prefs.killSwitch && prefs.desiredOn && TunnelManager.state.value != Tunnel.State.UP &&
            !TunnelManager.blocking.value && !TunnelManager.busy.value
        ) TunnelManager.block(str(R.string.r_should_be_up))
    }

    // Mit Kill-Switch wird immer weiter versucht (sonst bliebe das Internet dauerhaft gesperrt)
    private fun shouldReconnect() = (prefs.keepAlive || prefs.killSwitch) && prefs.desiredOn &&
        TunnelManager.state.value != Tunnel.State.UP && _net.value != NetState.None
}

private val RETRY_NORMAL = listOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L, 120_000L, 300_000L)
private val RETRY_KILL_SWITCH = listOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)

/** Nach so vielen Versuchen (gut 1 Stunde) mit Kill-Switch seltener versuchen. */
internal const val KILL_SWITCH_SLOW_AFTER = 60
private const val KILL_SWITCH_SLOW_DELAY = 120_000L

/**
 * Wartezeit vor dem Versuch Nr. [count] (ab 0). Die Abstände wachsen, damit ein nicht
 * erreichbarer Server nicht den ganzen Tag das Funkmodul weckt: ohne Kill-Switch bis 5 Minuten.
 * Mit Kill-Switch (Internet gesperrt) zunächst höchstens 1 Minute, nach gut einer Stunde ohne
 * Erfolg 2 Minuten. Ein Netzwechsel setzt die Zählung zurück.
 */
internal fun retryDelay(count: Int, killSwitch: Boolean): Long {
    if (killSwitch && count >= KILL_SWITCH_SLOW_AFTER) return KILL_SWITCH_SLOW_DELAY
    val steps = if (killSwitch) RETRY_KILL_SWITCH else RETRY_NORMAL
    return steps[count.coerceIn(0, steps.lastIndex)]
}
private const val WifiManagerUnknownSsid = "<unknown ssid>"
