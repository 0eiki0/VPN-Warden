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

    /**
     * true, solange eine Aufgabe läuft ODER noch in der Warteschlange steht. Wird schon beim
     * Einreihen gesetzt – sonst könnte z. B. eine Sperre eingereiht werden, während ein
     * Verbindungsaufbau noch wartet, und den gerade aufgebauten Tunnel wieder ersetzen.
     */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private var pending = 0
    private val pendingLock = Any()

    /** Reiht [task] im Tunnel-Thread ein und hält [busy] aktuell. */
    private fun submit(task: () -> Unit) {
        synchronized(pendingLock) { pending++; _busy.value = true }
        executor.execute {
            try { task() } finally {
                synchronized(pendingLock) { pending--; _busy.value = pending > 0 }
            }
        }
    }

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

    private val blockKeys by lazy { KeyPair() to KeyPair() }

    /**
     * Konfiguration des Sperr-Tunnels: kein Server -> alle Pakete werden verworfen.
     * Ausgenommen sind diese App selbst und die App-Ausnahmen des Nutzers.
     */
    private fun blockConfig(): Config {
        val (iface, peer) = blockKeys
        val excluded = (listOf(appContext.packageName) + exclusions()).distinct().joinToString(", ")
        return parseConfig(
            """
            [Interface]
            PrivateKey = ${iface.privateKey.toBase64()}
            Address = 10.255.255.254/32, fd00:dead:beef::1/128
            ExcludedApplications = $excluded

            [Peer]
            PublicKey = ${peer.publicKey.toBase64()}
            AllowedIPs = 0.0.0.0/0, ::/0
            """.trimIndent()
        )
    }

    /** Die gerade im Tunnel angewendeten App-Ausnahmen. */
    private var appliedExclusions: Set<String> = emptySet()

    /**
     * App-Ausnahmen des Nutzers, nur installierte Apps: Android lehnt den ganzen Tunnel ab,
     * wenn eine ausgenommene App nicht installiert ist.
     */
    private fun exclusions(): Set<String> = Prefs(appContext).excludedApps.filter { pkg ->
        pkg != appContext.packageName && try {
            appContext.packageManager.getApplicationInfo(pkg, 0); true
        } catch (_: Exception) { false }
    }.toSortedSet()

    /**
     * Fügt die App-Ausnahmen in den [Interface]-Abschnitt ein. Nutzt die Konfiguration selbst
     * „IncludedApplications“ (nur bestimmte Apps durchs VPN), bleibt sie unverändert –
     * beides zusammen erlaubt WireGuard nicht.
     */
    internal fun withExclusions(cfg: Config, text: String, excl: Set<String>): Config {
        if (excl.isEmpty() || cfg.`interface`.includedApplications.isNotEmpty()) return cfg
        val lines = text.lines().toMutableList()
        val i = lines.indexOfFirst { it.trim().equals("[Interface]", ignoreCase = true) }
        if (i < 0) return cfg
        lines.add(i + 1, "ExcludedApplications = " + excl.joinToString(", "))
        return parseConfig(lines.joinToString("\n"))
    }

    /** App-Ausnahmen geändert: laufenden Tunnel bzw. Sperre neu aufbauen. */
    fun applyExclusions(reason: String) {
        val active = _active.value
        when {
            active != null -> up(active.id, reason)
            _blocking.value -> submit {
                try {
                    if (backend.getState(tunnel) == Tunnel.State.UP) backend.setState(tunnel, Tunnel.State.UP, blockConfig())
                } catch (e: Exception) {
                    fail(str(R.string.err_block, e.message ?: e.javaClass.simpleName))
                    syncAfterError()
                }
            }
        }
    }

    fun init(ctx: Context) {
        appContext = ctx.applicationContext
        GoBackend.setAlwaysOnCallback {
            EventLog.add(str(R.string.log_always_on_started))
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
    fun up(profileId: String?, reason: String) = submit { upNow(profileId, reason) }

    private fun upNow(profileId: String?, reason: String) {
        try {
            val profile = Prefs(appContext).resolve(profileId)
            if (profile == null) { fail(str(R.string.err_no_connection)); return }
            if (!hasVpnPermission(appContext)) {
                fail(str(R.string.err_vpn_perm))
                Notifications.showPermissionNeeded(appContext); return
            }
            val excl = exclusions()
            val cfg = withExclusions(parseConfig(profile.config), profile.config, excl)
            val realUp = _active.value != null && backend.getState(tunnel) == Tunnel.State.UP
            // Gleiche Verbindung mit gleicher Konfiguration und gleichen Ausnahmen läuft schon -> nichts tun
            if (realUp && _active.value == profile && appliedExclusions == excl) return

            // Server-Adresse VOR dem Umschalten auflösen. Klappt das nicht, bleibt der
            // bisherige Tunnel (bzw. die Sperre) bestehen und es entsteht keine Lücke.
            cfg.peers.forEach { peer ->
                peer.endpoint.ifPresent { ep ->
                    if (ep.resolved.isEmpty) throw IllegalStateException(str(R.string.err_dns, ep.host))
                }
            }

            EventLog.add(
                when {
                    realUp -> str(R.string.log_switch, profile.name, reason)
                    _blocking.value -> str(R.string.log_on_unblocked, profile.name, reason)
                    else -> str(R.string.log_on, profile.name, reason)
                }
            )
            backend.setState(tunnel, Tunnel.State.UP, cfg)
            appliedExclusions = excl
            upSince = System.currentTimeMillis()
            _blocking.value = false
            _active.value = profile
            _state.value = Tunnel.State.UP
            _lastError.value = null
        } catch (e: Exception) {
            fail(str(R.string.err_conn_failed, e.message ?: e.javaClass.simpleName))
            syncAfterError()
            if (shouldBlock()) blockNow(str(R.string.r_conn_failed))
        }
    }

    /** Seit wann die aktuelle Verbindung steht (ms seit 1970). */
    @Volatile var upSince = 0L
        private set

    /** Letzter Handshake mit irgendeinem Server der aktiven Verbindung (0 = noch keiner, null = unbekannt). */
    fun latestHandshake(): Long? = try {
        if (_active.value == null) null
        else backend.getStatistics(tunnel).let { st -> st.peers().maxOfOrNull { st.peer(it)?.latestHandshakeEpochMillis() ?: 0L } ?: 0L }
    } catch (_: Exception) { null }

    /**
     * Die aktive Verbindung neu aufbauen (z. B. weil der Server nicht mehr antwortet). Dabei wird
     * die Server-Adresse neu aufgelöst – wichtig bei DynDNS. Der Umweg über die Sperre verhindert,
     * dass zwischendurch Verkehr am VPN vorbeigeht; Android ersetzt den Tunnel nahtlos.
     */
    fun restart(reason: String) = submit {
        val profile = _active.value ?: return@submit
        try {
            if (backend.getState(tunnel) != Tunnel.State.UP) return@submit
            EventLog.add(str(R.string.log_restart, profile.name, reason))
            backend.setState(tunnel, Tunnel.State.UP, blockConfig())
            _active.value = null
            _state.value = Tunnel.State.DOWN
            _blocking.value = true
        } catch (e: Exception) {
            fail(str(R.string.err_block, e.message ?: e.javaClass.simpleName))
            syncAfterError()
            return@submit
        }
        upNow(profile.id, reason)
        // Fehlgeschlagen und kein Kill-Switch: nicht gesperrt lassen, sondern normal ins Internet
        if (_blocking.value && !shouldBlock()) downNow(reason)
    }

    /** Sperre aktivieren (falls nicht schon aktiv). */
    fun block(reason: String) = submit { blockNow(reason) }

    private fun blockNow(reason: String) {
        // Schon gesperrt – oder eine echte Verbindung steht: die nie durch die Sperre ersetzen
        if ((_blocking.value || _active.value != null) && backend.getState(tunnel) == Tunnel.State.UP) return
        if (!hasVpnPermission(appContext)) {
            fail(str(R.string.err_block_perm))
            Notifications.showPermissionNeeded(appContext)
            return
        }
        try {
            backend.setState(tunnel, Tunnel.State.UP, blockConfig())
            _active.value = null
            _state.value = Tunnel.State.DOWN
            _blocking.value = true
            EventLog.add(str(R.string.log_blocked, reason))
        } catch (e: Exception) {
            fail(str(R.string.err_block, e.message ?: e.javaClass.simpleName))
            syncAfterError()
        }
    }

    /** Trennt die Verbindung bzw. hebt die Sperre auf. */
    fun down(reason: String) = submit { downNow(reason) }

    private fun downNow(reason: String) {
        try {
            if (backend.getState(tunnel) == Tunnel.State.DOWN) {
                _state.value = Tunnel.State.DOWN; _active.value = null; _blocking.value = false
                return
            }
            EventLog.add(if (_blocking.value) str(R.string.log_unblocked, reason) else str(R.string.log_off, reason))
            backend.setState(tunnel, Tunnel.State.DOWN, null)
            _state.value = Tunnel.State.DOWN
            _active.value = null
            _blocking.value = false
            _lastError.value = null
        } catch (e: Exception) {
            fail(str(R.string.err_generic, "${e.javaClass.simpleName}: ${e.message ?: ""}".trim()))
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
