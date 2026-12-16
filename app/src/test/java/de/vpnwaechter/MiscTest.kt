package de.vpnwaechter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MiscTest {
    @Test fun versionParsing() {
        assertEquals(listOf(1, 9, 0), Updater.parse("v1.9.0"))
        assertEquals(listOf(1, 10, 2), Updater.parse("1.10.2"))
        assertNull(Updater.parse("1.9.0-beta"))
    }

    @Test fun newerVersion() {
        assertTrue(Updater.isNewer("v1.9.0", "1.8.0"))
        assertTrue(Updater.isNewer("1.10.0", "1.9.9"))
        assertFalse(Updater.isNewer("1.8.0", "1.8.0"))
        assertFalse(Updater.isNewer("1.7.9", "1.8.0"))
        assertFalse(Updater.isNewer("2.0.0-rc1", "1.8.0"))
    }

    @Test fun exclusionsAreAdded() {
        val text = config()
        val cfg = TunnelManager.withExclusions(TunnelManager.parseConfig(text), text, setOf("a.b", "c.d"))
        assertEquals(setOf("a.b", "c.d"), cfg.`interface`.excludedApplications)
    }

    @Test fun exclusionsIgnoredWithIncludedApplications() {
        val text = config(iface = "IncludedApplications = x.y")
        val orig = TunnelManager.parseConfig(text)
        assertSame(orig, TunnelManager.withExclusions(orig, text, setOf("a.b")))
    }

    @Test fun profilesRoundTrip() {
        val list = listOf(Profile("1", "Home", "[Interface]\nx = \"y\""), Profile("2", "Ümlaut", ""))
        assertEquals(list, Prefs.decodeProfiles(Prefs.encodeProfiles(list)))
        assertEquals(emptyList<Profile>(), Prefs.decodeProfiles("[]"))
    }
}
