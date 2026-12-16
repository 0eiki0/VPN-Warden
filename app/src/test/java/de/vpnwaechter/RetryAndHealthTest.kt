package de.vpnwaechter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryAndHealthTest {
    @Test fun retryWithoutKillSwitchGrowsToFiveMinutes() {
        assertEquals(2_000L, retryDelay(0, killSwitch = false))
        assertEquals(300_000L, retryDelay(6, killSwitch = false))
        assertEquals(300_000L, retryDelay(500, killSwitch = false))
    }

    @Test fun retryWithKillSwitchOneMinuteThenTwoAfterAnHour() {
        assertEquals(2_000L, retryDelay(0, killSwitch = true))
        assertEquals(60_000L, retryDelay(4, killSwitch = true))
        assertEquals(60_000L, retryDelay(KILL_SWITCH_SLOW_AFTER - 1, killSwitch = true))
        assertEquals(120_000L, retryDelay(KILL_SWITCH_SLOW_AFTER, killSwitch = true))
        // die ersten 60 Versuche dauern zusammen gut eine Stunde
        val total = (0 until KILL_SWITCH_SLOW_AFTER).sumOf { retryDelay(it, true) }
        assertTrue(total in 55 * 60_000L..65 * 60_000L)
    }

    private val t0 = 10_000_000L
    private fun sample(at: Long, tx: Long, rx: Long, hs: Long) = Health.Sample(t0 + at, tx, rx, if (hs == 0L) 0 else t0 + hs)
    private fun verdict(prev: Health.Sample?, cur: Health.Sample, keepalive: Int? = null, upSince: Long = 0) =
        Health.verdict(prev, cur, t0 + upSince, keepalive)

    @Test fun recentHandshakeIsOk() =
        assertEquals(Health.Verdict.OK, verdict(null, sample(300_000, 100, 100, 200_000)))

    @Test fun neverHandshakeAfterSendingIsSuspect() {
        assertEquals(Health.Verdict.SUSPECT, verdict(null, sample(25_000, 500, 0, 0)))
        // zu früh oder nichts gesendet: noch kein Urteil
        assertEquals(Health.Verdict.UNKNOWN, verdict(null, sample(10_000, 500, 0, 0)))
        assertEquals(Health.Verdict.UNKNOWN, verdict(null, sample(25_000, 0, 0, 0)))
    }

    @Test fun oldHandshakeWithoutKeepaliveIsNormalWhenIdle() {
        val prev = sample(0, 1000, 800, 0)
        // nichts gesendet -> unbekannt (Handy war einfach still)
        assertEquals(Health.Verdict.UNKNOWN, verdict(prev, sample(600_000, 1000, 800, 100_000)))
        // gesendet und auch empfangen -> kein Verdacht
        assertEquals(Health.Verdict.UNKNOWN, verdict(prev, sample(600_000, 2000, 900, 100_000)))
        // gesendet, nichts empfangen -> Verdacht
        assertEquals(Health.Verdict.SUSPECT, verdict(prev, sample(600_000, 2000, 800, 100_000)))
        // ohne vorige Messung kein Urteil
        assertEquals(Health.Verdict.UNKNOWN, verdict(null, sample(600_000, 2000, 800, 100_000)))
    }

    @Test fun oldHandshakeWithKeepaliveIsSuspect() {
        assertEquals(Health.Verdict.SUSPECT, verdict(null, sample(600_000, 0, 0, 380_000), keepalive = 25))
        assertEquals(Health.Verdict.OK, verdict(null, sample(600_000, 0, 0, 400_000), keepalive = 25))
    }

    @Test fun longKeepaliveExtendsLimit() {
        // Keepalive 300 s: Handshake nur alle 5 Minuten -> Grenze 7 Minuten
        assertEquals(7 * 60_000L, Health.staleLimit(300))
        assertEquals(Health.GRACE_MS, Health.staleLimit(25))
        assertEquals(Health.GRACE_MS, Health.staleLimit(null))
    }

    @Test fun checkIntervalDoublesUpTo40Minutes() {
        assertEquals(5 * 60_000L, Health.interval(0))
        assertEquals(10 * 60_000L, Health.interval(1))
        assertEquals(40 * 60_000L, Health.interval(3))
        assertEquals(40 * 60_000L, Health.interval(10))
    }

    @Test fun fallbackChainOrder() {
        val order = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), fallbackChain("b", order, enabled = true, failed = emptySet()))
        assertEquals(listOf("b"), fallbackChain("b", order, enabled = false, failed = emptySet()))
        assertEquals(listOf("a", "c"), fallbackChain("b", order, enabled = true, failed = setOf("b")))
        assertEquals(emptyList<String>(), fallbackChain("b", order, enabled = true, failed = setOf("a", "b", "c")))
        assertEquals(emptyList<String>(), fallbackChain("b", order, enabled = false, failed = setOf("b")))
    }

    @Test fun keepaliveFromConfig() {
        assertEquals(25, Health.keepalive(config(keepalive = "PersistentKeepalive = 25")))
        assertNull(Health.keepalive(config(keepalive = "")))
        assertNull(Health.keepalive("not a config"))
    }
}

internal fun config(keepalive: String = "", iface: String = "") = """
    [Interface]
    PrivateKey = yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk=
    Address = 10.0.0.2/32
    $iface

    [Peer]
    PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
    Endpoint = 192.0.2.1:51820
    AllowedIPs = 0.0.0.0/0
    $keepalive
""".trimIndent()
