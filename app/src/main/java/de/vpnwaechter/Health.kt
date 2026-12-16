package de.vpnwaechter

/**
 * Erkennt eine "tote" Verbindung: WireGuard meldet den Tunnel als aktiv, auch wenn der Server
 * längst nicht mehr antwortet (z. B. neue IP bei DynDNS, Server neu gestartet).
 *
 * Verlässlich geht das nur mit PersistentKeepalive: Nur dann sendet WireGuard auch ohne eigenen
 * Verkehr regelmäßig Pakete und erneuert spätestens alle ~2 Minuten den Handshake. Ohne Keepalive
 * ist ein alter Handshake normal (z. B. nachts, wenn nichts übertragen wird) – dann wird nie
 * eingegriffen, sonst gäbe es ständig unnötige Neuverbindungen.
 */
object Health {
    /** Prüfabstand bei eingeschaltetem Bildschirm; wird nach erfolglosen Neustarts verdoppelt. */
    const val INTERVAL_MS = 5 * 60_000L
    /** Erste Prüfung nach einem Netzwechsel */
    const val AFTER_NET_CHANGE_MS = 60_000L

    /** WireGuard verwirft eine Sitzung nach 180 s ohne neuen Handshake; etwas Spielraum dazu. */
    internal const val GRACE_MS = 210_000L

    /**
     * @param latestMs letzter Handshake (0 = noch keiner)
     * @param keepaliveSec PersistentKeepalive der Verbindung (null/0 = aus)
     * @param upSinceMs seit wann die Verbindung steht
     */
    internal fun isStale(latestMs: Long, nowMs: Long, keepaliveSec: Int?, upSinceMs: Long): Boolean {
        if (keepaliveSec == null || keepaliveSec <= 0) return false
        val limit = maxOf(GRACE_MS, keepaliveSec * 1000L + 120_000L)
        return nowMs - maxOf(latestMs, upSinceMs) > limit
    }

    /** Abstand bis zur nächsten Prüfung: 5, 10, 20, höchstens 40 Minuten. */
    internal fun interval(failedRestarts: Int): Long = INTERVAL_MS shl failedRestarts.coerceIn(0, 3)

    /** Kürzester PersistentKeepalive aller Server der Konfiguration (null = keiner gesetzt). */
    fun keepalive(config: String): Int? = try {
        TunnelManager.parseConfig(config).peers.mapNotNull { it.persistentKeepalive.orElse(null) }
            .filter { it > 0 }.minOrNull()
    } catch (_: Exception) { null }
}
