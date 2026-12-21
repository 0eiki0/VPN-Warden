package de.vpnwaechter

import de.vpnwaechter.StatusProvider.State
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusProviderTest {
    @Test fun stateMatchesHomeScreen() {
        assertEquals(State.PROTECTED, stateOf(up = true, partial = false, blocking = false, busy = false))
        assertEquals(State.PARTIAL, stateOf(up = true, partial = true, blocking = false, busy = true))
        assertEquals(State.BLOCKED, stateOf(up = false, partial = false, blocking = true, busy = true))
        assertEquals(State.CONNECTING, stateOf(up = false, partial = false, blocking = false, busy = true))
        assertEquals(State.DISCONNECTED, stateOf(up = false, partial = false, blocking = false, busy = false))
    }
}
