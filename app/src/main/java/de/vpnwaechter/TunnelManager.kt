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

    /**
     * Die laufende Verbindung mit geänderter Konfiguration bzw. Ausnahmen neu aufbauen. Läuft gerade
     * eine Ausweichverbindung, bleibt sie das – die Hauptverbindung ändert sich dadurch nicht.
     */
    fun reapply(reason: String) = submit {
        val active = _active.value ?: return@submit
        val fresh = Prefs(appContext).profiles.find { it.id == active.id } ?: return@submit
        if (!tryUp(fresh, reason) && shouldBlock()) blockNow(str(R.string.r_conn_failed))
    }

    /** App-Ausnahmen geändert: laufenden Tunnel bzw. Sperre neu aufbauen. */
    fun applyExclusions(reason: String) {
        when {
            _active.value != null -> reapply(reason)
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

    /**
     * Die eigentlich gewünschte Verbindung (per Regel oder Startseite). Weicht sie von [active] ab,
     * läuft gerade eine Ausweichverbindung.
     */
    private val _primary = MutableStateFlow<Profile?>(null)
    val primary: StateFlow<Profile?> = _primary

    /** Verbindungen, die in der laufenden Runde ausgefallen sind. */
    private val failed: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    /** Runden in Folge, in denen ALLE Verbindungen ausgefallen sind (für längere Prüfabstände). */
    @Volatile var exhaustedRounds = 0
        private set

    /** Die aktive Verbindung antwortet (wieder): Zählung der Ausfälle zurücksetzen. */
    fun markHealthy() { exhaustedRounds = 0 }

    /** Ein Netzwechsel: neue Chance für alle Verbindungen. */
    fun resetFailures() { failed.clear(); exhaustedRounds = 0 }

    /**
     * Verbindet [profileId] (null = ausgewählte Verbindung). Wechselt ggf. von einer anderen Verbindung.
     * Sind Ausweichverbindungen eingeschaltet, werden bei einem Fehlschlag die übrigen Verbindungen
     * in ihrer Reihenfolge versucht.
     * @param retryPrimary false: Läuft schon eine Ausweichverbindung für genau diese Verbindung,
     *   bleibt sie bestehen (statt die ausgefallene Hauptverbindung erneut zu versuchen).
     */
    fun up(profileId: String?, reason: String, retryPrimary: Boolean = true) = submit {
        val primary = Prefs(appContext).resolve(profileId)
        val active = _active.value
        if (!retryPrimary && primary != null && _primary.value?.id == primary.id &&
            active != null && active.id != primary.id && backend.getState(tunnel) == Tunnel.State.UP
        ) return@submit
        failed.clear()
        connectChain(primary, reason)
    }

    /** Erst [primary], dann (falls eingeschaltet) die Ausweichverbindungen – ohne die schon ausgefallenen. */
    private fun connectChain(primary: Profile?, reason: String) {
        if (primary == null) { fail(str(R.string.err_no_connection)); return }
        if (!hasVpnPermission(appContext)) {
            fail(str(R.string.err_vpn_perm))
            Notifications.showPermissionNeeded(appContext); return
        }
        _primary.value = primary
        val prefs = Prefs(appContext)
        val all = prefs.profiles
        for (id in fallbackChain(primary.id, all.map { it.id }, prefs.fallbackEnabled, failed)) {
            val p = all.find { it.id == id } ?: continue
            if (tryUp(p, if (p.id == primary.id) reason else str(R.string.r_fallback, primary.name))) return
            failed += p.id
        }
        if (shouldBlock()) blockNow(str(R.string.r_conn_failed))
    }

    /** Baut [profile] auf. false = fehlgeschlagen (Fehler ist protokolliert). */
    private fun tryUp(profile: Profile, reason: String): Boolean {
        try {
            val excl = exclusions()
            val cfg = withExclusions(parseConfig(profile.config), profile.config, excl)
            val realUp = _active.value != null && backend.getState(tunnel) == Tunnel.State.UP
            // Gleiche Verbindung mit gleicher Konfiguration und gleichen Ausnahmen läuft schon -> nichts tun
            if (realUp && _active.value == profile && appliedExclusions == excl) return true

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
            return true
        } catch (e: Exception) {
            fail(str(R.string.err_conn_failed_named, profile.name, e.message ?: e.javaClass.simpleName))
            syncAfterError()
            return false
        }
    }

    /** Seit wann die aktuelle Verbindung steht (ms seit 1970). */
    @Volatile var upSince = 0L
        private set

    /** Messwerte der aktiven Verbindung für die Ausfallerkennung (null = keine Verbindung / unbekannt). */
    fun sample(): Health.Sample? = try {
        if (_active.value == null) null
        else backend.getStatistics(tunnel).let { st ->
            Health.Sample(
                at = System.currentTimeMillis(), tx = st.totalTx(), rx = st.totalRx(),
                handshake = st.peers().maxOfOrNull { st.peer(it)?.latestHandshakeEpochMillis() ?: 0L } ?: 0L,
            )
        }
    } catch (_: Exception) { null }

    /**
     * Die aktive Verbindung antwortet nicht mehr: zur nächsten Ausweichverbindung wechseln bzw. –
     * ohne Ausweichverbindungen oder wenn alle ausgefallen sind – von vorn beginnen. Dabei wird die
     * Server-Adresse neu aufgelöst (wichtig bei DynDNS). Der Umweg über die Sperre verhindert, dass
     * zwischendurch Verkehr am VPN vorbeigeht; Android ersetzt den Tunnel nahtlos.
     */
    fun failover(expected: Profile) = submit {
        val dead = _active.value ?: return@submit
        // Inzwischen läuft schon eine andere Verbindung -> diese Meldung ist überholt
        if (dead.id != expected.id || backend.getState(tunnel) != Tunnel.State.UP) return@submit
        val primary = _primary.value ?: dead
        val prefs = Prefs(appContext)
        EventLog.add(str(R.string.log_dead, dead.name))
        failed += dead.id
        if (fallbackChain(primary.id, prefs.profiles.map { it.id }, prefs.fallbackEnabled, failed).isEmpty()) {
            // Alle ausgefallen: von vorn, aber mit wachsenden Prüfabständen
            failed.clear()
            exhaustedRounds++
        }
        try {
            backend.setState(tunnel, Tunnel.State.UP, blockConfig())
            _active.value = null
            _state.value = Tunnel.State.DOWN
            _blocking.value = true
        } catch (e: Exception) {
            fail(str(R.string.err_block, e.message ?: e.javaClass.simpleName))
            syncAfterError()
            return@submit
        }
        connectChain(primary, str(R.string.r_no_handshake))
        // Fehlgeschlagen und kein Kill-Switch: nicht gesperrt lassen, sondern normal ins Internet
        if (_blocking.value && !shouldBlock()) downNow(str(R.string.r_conn_failed))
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
            _primary.value = null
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

/**
 * Reihenfolge, in der Verbindungen versucht werden: zuerst die gewünschte, danach (falls
 * eingeschaltet) alle anderen in der Reihenfolge der Verbindungsliste – ohne die ausgefallenen.
 */
internal fun fallbackChain(primaryId: String, order: List<String>, enabled: Boolean, failed: Set<String>): List<String> {
    val others = if (enabled) order.filter { it != primaryId } else emptyList()
    val snapshot = synchronized(failed) { failed.toSet() }
    return (listOf(primaryId) + others).filter { it !in snapshot }
}
