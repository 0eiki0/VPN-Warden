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

    private val now = 10_000_000L

    @Test fun withoutKeepaliveNeverStale() {
        assertFalse(Health.isStale(0, now, null, 0))
        assertFalse(Health.isStale(0, now, 0, 0))
    }

    @Test fun recentHandshakeIsFine() =
        assertFalse(Health.isStale(now - 150_000, now, 25, now - 3_600_000))

    @Test fun oldHandshakeIsStale() =
        assertTrue(Health.isStale(now - 220_000, now, 25, now - 3_600_000))

    @Test fun freshConnectionGetsGraceBeforeFirstHandshake() {
        assertFalse(Health.isStale(0, now, 25, now - 60_000))
        assertTrue(Health.isStale(0, now, 25, now - 220_000))
    }

    @Test fun longKeepaliveExtendsLimit() {
        // Keepalive 300 s: Handshake nur alle 5 Minuten -> Grenze 7 Minuten
        assertFalse(Health.isStale(now - 400_000, now, 300, 0))
        assertTrue(Health.isStale(now - 430_000, now, 300, 0))
    }

    @Test fun checkIntervalDoublesUpTo40Minutes() {
        assertEquals(5 * 60_000L, Health.interval(0))
        assertEquals(10 * 60_000L, Health.interval(1))
        assertEquals(40 * 60_000L, Health.interval(3))
        assertEquals(40 * 60_000L, Health.interval(10))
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
