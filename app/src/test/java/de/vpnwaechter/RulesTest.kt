package de.vpnwaechter

import de.vpnwaechter.Rules.Why
import org.junit.Assert.assertEquals
import org.junit.Test

class RulesTest {
    private val on = Target.Connect(null)
    private fun decide(s: NetState, trusted: Set<String> = setOf("Home"), untrusted: Map<String, String?> = mapOf("Cafe" to "p2")) =
        Rules.decide(s, trusted, untrusted, unknownWifi = on, mobile = Target.Connect("p3"))

    @Test fun trustedSecureWifiTurnsOff() =
        assertEquals(Target.Off to Why.TRUSTED, decide(NetState.Wifi("Home", secure = true)))

    @Test fun trustedNameButOpenWifiIsTreatedAsUnknown() =
        assertEquals(on to Why.TRUSTED_OPEN, decide(NetState.Wifi("Home", secure = false)))

    @Test fun untrustedWifiUsesItsConnection() =
        assertEquals(Target.Connect("p2") to Why.UNTRUSTED, decide(NetState.Wifi("Cafe", secure = true)))

    @Test fun unknownWifi() =
        assertEquals(on to Why.UNKNOWN, decide(NetState.Wifi("Airport", secure = true)))

    @Test fun unreadableSsidIsNeverTrusted() =
        assertEquals(on to Why.UNKNOWN, decide(NetState.Wifi(null, secure = true)))

    @Test fun mobile() = assertEquals(Target.Connect("p3") to Why.MOBILE, decide(NetState.Mobile))

    @Test fun otherAndNoneKeepState() {
        assertEquals(Target.Keep to Why.OTHER, decide(NetState.Other))
        assertEquals(Target.Keep to Why.NONE, decide(NetState.None))
    }

    @Test fun targetEncodeDecodeRoundTrip() {
        listOf(Target.Off, Target.Keep, Target.Connect(null), Target.Connect("abc")).forEach {
            assertEquals(it, Target.decode(it.encode(), Target.Keep))
        }
        assertEquals(Target.Keep, Target.decode("garbage", Target.Keep))
        assertEquals(Target.Off, Target.decode(null, Target.Off))
    }
}
