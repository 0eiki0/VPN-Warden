package de.vpnwaechter

/** Aktuelle (physische) Netzwerk-Situation, ohne das VPN selbst. */
sealed class NetState {
    /**
     * ssid == null: Name nicht lesbar (Standort-Berechtigung/Standort aus).
     * secure: mit Passwort geschützt (WPA2/WPA3 …). Offene WLANs gelten nie als vertrauenswürdig,
     * weil jeder ein offenes WLAN mit dem gleichen Namen aufstellen kann.
     */
    data class Wifi(val ssid: String?, val secure: Boolean) : NetState()
    data object Mobile : NetState()
    data object Other : NetState()
    data object None : NetState()

    fun describe(): String = when (this) {
        is Wifi -> (if (ssid != null) "WLAN „$ssid“" else "WLAN (Name unbekannt)") + if (secure) "" else " (offen)"
        Mobile -> "Mobilfunk"
        Other -> "Anderes Netz (z. B. Ethernet)"
        None -> "Kein Netz"
    }
}

object Rules {
    data class Decision(val target: Target, val reason: String)

    fun decide(p: Prefs, s: NetState): Decision = when (s) {
        is NetState.Wifi -> {
            val untrusted = p.untrustedSsids
            when {
                s.ssid != null && s.ssid in p.trustedSsids && s.secure ->
                    Decision(Target.Off, "${s.describe()} ist vertrauenswürdig")
                s.ssid != null && s.ssid in p.trustedSsids ->
                    Decision(p.unknownWifiTarget,
                        "${s.describe()} ist als vertrauenswürdig eingetragen, aber unverschlüsselt – gilt als fremd")
                s.ssid != null && s.ssid in untrusted ->
                    Decision(Target.Connect(untrusted[s.ssid]), "${s.describe()} ist als unsicher eingetragen")
                else -> Decision(p.unknownWifiTarget, "${s.describe()} ist ein fremdes WLAN")
            }
        }
        NetState.Mobile -> Decision(p.mobileTarget, "Mobilfunknetz")
        NetState.Other -> Decision(Target.Keep, "anderes Netz")
        NetState.None -> Decision(Target.Keep, "kein Netz")
    }
}
