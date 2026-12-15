package de.vpnwaechter

import android.content.Context
import android.net.VpnService
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

/**
 * Kapselt das WireGuard-Backend (offizielle WireGuard-Bibliothek).
 * Android erlaubt nur ein VPN gleichzeitig – es ist also immer höchstens eine Verbindung aktiv.
 *
 * Sperre (Kill-Switch): Statt einer echten Verbindung wird ein WireGuard-Tunnel ohne Server
 * aufgebaut, der allen Verkehr (IPv4 + IPv6) annimmt und verwirft. Nur diese App selbst ist
 * ausgenommen, damit sie weiterhin die Server-Adresse auflösen und neu verbinden kann.
 */
object TunnelManager {
    private lateinit var appContext: Context
    private val backend by lazy { GoBackend(appContext) }
    private val executor = Executors.newSingleThreadExecutor()

    /** UP nur, wenn eine echte Verbindung steht (nicht während der Sperre). */
    private val _state = MutableStateFlow(Tunnel.State.DOWN)
    val state: StateFlow<Tunnel.State> = _state

    /** Die gerade aktive Verbindung (null = getrennt oder gesperrt). */
    private val _active = MutableStateFlow<Profile?>(null)
    val active: StateFlow<Profile?> = _active

    /** true = Internet ist gesperrt, weil das VPN an sein sollte, aber nicht steht. */
    private val _blocking = MutableStateFlow(false)
    val blocking: StateFlow<Boolean> = _blocking

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError

    @Volatile var busy = false
        private set

    private val tunnel = object : Tunnel {
        override fun getName() = "vpnwaechter"
        override fun onStateChange(newState: Tunnel.State) {
            // Wird von der Bibliothek z. B. bei Entzug durch eine andere VPN-App gemeldet
            if (newState == Tunnel.State.DOWN) {
                _state.value = Tunnel.State.DOWN
                _active.value = null
                _blocking.value = false
            }
        }
    }

    /** Konfiguration des Sperr-Tunnels: kein Server -> alle Pakete werden verworfen. */
    private val blockConfig: Config by lazy {
        val iface = KeyPair()
        val peer = KeyPair()
        parseConfig(
            """
            [Interface]
            PrivateKey = ${iface.privateKey.toBase64()}
            Address = 10.255.255.254/32, fd00:dead:beef::1/128
            ExcludedApplications = ${appContext.packageName}

            [Peer]
            PublicKey = ${peer.publicKey.toBase64()}
            AllowedIPs = 0.0.0.0/0, ::/0
            """.trimIndent()
        )
    }

    fun init(ctx: Context) {
        appContext = ctx.applicationContext
        GoBackend.setAlwaysOnCallback {
            EventLog.add("Android hat das durchgehend aktive VPN gestartet")
            MonitorService.start(appContext, MonitorService.ACTION_ALWAYS_ON)
        }
    }

    fun parseConfig(text: String): Config = Config.parse(ByteArrayInputStream(text.toByteArray()))

    fun hasVpnPermission(ctx: Context) = VpnService.prepare(ctx) == null

    /** Soll bei einem Fehlschlag gesperrt werden? */
    private fun shouldBlock(): Boolean {
        val p = Prefs(appContext)
        return p.killSwitch && p.desiredOn
    }

    /** Verbindet [profileId] (null = ausgewählte Verbindung). Wechselt ggf. von einer anderen Verbindung. */
    fun up(profileId: String?, reason: String) = executor.execute {
        busy = true
        try {
            val profile = Prefs(appContext).resolve(profileId)
            if (profile == null) { fail("Keine Verbindung eingerichtet"); return@execute }
            if (!hasVpnPermission(appContext)) {
                fail("VPN-Berechtigung fehlt – bitte App öffnen")
                Notifications.showPermissionNeeded(appContext); return@execute
            }
            val cfg = parseConfig(profile.config)
            val realUp = _active.value != null && backend.getState(tunnel) == Tunnel.State.UP
            // Gleiche Verbindung mit gleicher Konfiguration läuft schon -> nichts tun
            if (realUp && _active.value == profile) return@execute

            // Server-Adresse VOR dem Umschalten auflösen. Klappt das nicht, bleibt der
            // bisherige Tunnel (bzw. die Sperre) bestehen und es entsteht keine Lücke.
            cfg.peers.forEach { peer ->
                peer.endpoint.ifPresent { ep ->
                    if (ep.resolved.isEmpty) throw IllegalStateException("Server „${ep.host}“ nicht erreichbar (DNS)")
                }
            }

            EventLog.add(
                when {
                    realUp -> "Wechsel zu „${profile.name}“ – $reason"
                    _blocking.value -> "VPN EIN „${profile.name}“ – Sperre aufgehoben – $reason"
                    else -> "VPN EIN „${profile.name}“ – $reason"
                }
            )
            backend.setState(tunnel, Tunnel.State.UP, cfg)
            _blocking.value = false
            _active.value = profile
            _state.value = Tunnel.State.UP
            _lastError.value = null
        } catch (e: Exception) {
            fail("Verbindung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
            syncAfterError()
            if (shouldBlock()) blockNow("Verbindung fehlgeschlagen")
        } finally {
            busy = false
        }
    }

    /** Sperre aktivieren (falls nicht schon aktiv). */
    fun block(reason: String) = executor.execute {
        busy = true
        try { blockNow(reason) } finally { busy = false }
    }

    private fun blockNow(reason: String) {
        if (_blocking.value && backend.getState(tunnel) == Tunnel.State.UP) return
        if (!hasVpnPermission(appContext)) {
            fail("Sperre nicht möglich: VPN-Berechtigung fehlt – bitte App öffnen")
            Notifications.showPermissionNeeded(appContext)
            return
        }
        try {
            backend.setState(tunnel, Tunnel.State.UP, blockConfig)
            _active.value = null
            _state.value = Tunnel.State.DOWN
            _blocking.value = true
            EventLog.add("Internet GESPERRT – $reason")
        } catch (e: Exception) {
            fail("Sperre fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
            syncAfterError()
        }
    }

    /** Trennt die Verbindung bzw. hebt die Sperre auf. */
    fun down(reason: String) = executor.execute {
        busy = true
        try {
            if (backend.getState(tunnel) == Tunnel.State.DOWN) {
                _state.value = Tunnel.State.DOWN; _active.value = null; _blocking.value = false
                return@execute
            }
            EventLog.add(if (_blocking.value) "Sperre aufgehoben – $reason" else "VPN AUS – $reason")
            backend.setState(tunnel, Tunnel.State.DOWN, null)
            _state.value = Tunnel.State.DOWN
            _active.value = null
            _blocking.value = false
            _lastError.value = null
        } catch (e: Exception) {
            fail("Fehler: ${e.javaClass.simpleName}: ${e.message ?: ""}".trim())
        } finally {
            busy = false
        }
    }

    /** Nach einem Fehler den tatsächlichen Zustand des Backends übernehmen. */
    private fun syncAfterError() {
        if (backend.getState(tunnel) == Tunnel.State.DOWN) {
            _state.value = Tunnel.State.DOWN; _active.value = null; _blocking.value = false
        }
    }

    private fun fail(msg: String) {
        _lastError.value = msg
        EventLog.add(msg)
    }
}
