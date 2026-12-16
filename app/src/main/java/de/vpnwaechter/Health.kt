package de.vpnwaechter

/**
 * Erkennt eine "tote" Verbindung: WireGuard meldet den Tunnel als aktiv, auch wenn der Server
 * nicht (mehr) antwortet – z. B. neue IP bei DynDNS, Server aus, Port gesperrt.
 *
 * WireGuard handelt nur einen Handshake aus, wenn Daten zu senden sind (oder PersistentKeepalive
 * gesetzt ist). Ein alter Handshake allein heißt also nichts – vielleicht wurde einfach nichts
 * übertragen. Verdächtig ist erst: Es wurde gesendet, aber nichts kam zurück und es gibt keinen
 * frischen Handshake. Ein Verdacht wird nach kurzer Zeit mit einer zweiten Messung bestätigt,
 * bevor die App eingreift.
 */
object Health {
    /** Messwerte des Tunnels zu einem Zeitpunkt. handshake = 0: noch keiner. */
    data class Sample(val at: Long, val tx: Long, val rx: Long, val handshake: Long)

    enum class Verdict { OK, SUSPECT, UNKNOWN }

    /** Erste Prüfung nach dem Aufbau einer Verbindung (WireGuard versucht alle 5 s einen Handshake) */
    const val AFTER_CONNECT_MS = 25_000L
    /** Ohne jeden Handshake gilt eine Verbindung frühestens nach dieser Zeit als tot */
    internal const val NO_HANDSHAKE_MS = 20_000L
    /** Bestätigung eines Verdachts nach dieser Zeit */
    const val CONFIRM_MS = 15_000L
    /** Erste Prüfung nach einem Netzwechsel */
    const val AFTER_NET_CHANGE_MS = 60_000L
    /** Prüfabstand bei eingeschaltetem Bildschirm; wird verdoppelt, wenn alle Verbindungen ausfallen. */
    const val INTERVAL_MS = 5 * 60_000L

    /** WireGuard verwirft eine Sitzung nach 180 s ohne neuen Handshake; etwas Spielraum dazu. */
    internal const val GRACE_MS = 210_000L

    /** Ab diesem Alter gilt ein Handshake als veraltet. */
    internal fun staleLimit(keepaliveSec: Int?): Long =
        if (keepaliveSec != null && keepaliveSec > 0) maxOf(GRACE_MS, keepaliveSec * 1000L + 120_000L) else GRACE_MS

    /**
     * @param prev vorige Messung derselben Verbindung (null = keine)
     * @param upSinceMs seit wann die Verbindung steht
     * @param keepaliveSec PersistentKeepalive der Verbindung (null/0 = aus)
     */
    internal fun verdict(prev: Sample?, cur: Sample, upSinceMs: Long, keepaliveSec: Int?): Verdict {
        if (cur.handshake == 0L) {
            // Noch nie ein Handshake: Wurde gesendet und ist genug Zeit vergangen, antwortet der Server nicht
            return if (cur.at - upSinceMs >= NO_HANDSHAKE_MS && cur.tx > 0) Verdict.SUSPECT else Verdict.UNKNOWN
        }
        if (cur.at - cur.handshake <= staleLimit(keepaliveSec)) return Verdict.OK
        // Handshake veraltet. Mit Keepalive dürfte das nie passieren:
        if (keepaliveSec != null && keepaliveSec > 0) return Verdict.SUSPECT
        // Ohne Keepalive ist das normal, solange nichts gesendet wird. Verdächtig nur: gesendet, nichts empfangen
        return if (prev != null && cur.tx > prev.tx && cur.rx == prev.rx) Verdict.SUSPECT else Verdict.UNKNOWN
    }

    /** Abstand bis zur nächsten Routineprüfung: 5, 10, 20, höchstens 40 Minuten. */
    internal fun interval(exhaustedRounds: Int): Long = INTERVAL_MS shl exhaustedRounds.coerceIn(0, 3)

    /** Kürzester PersistentKeepalive aller Server der Konfiguration (null = keiner gesetzt). */
    fun keepalive(config: String): Int? = try {
        TunnelManager.parseConfig(config).peers.mapNotNull { it.persistentKeepalive.orElse(null) }
            .filter { it > 0 }.minOrNull()
    } catch (_: Exception) { null }
}
