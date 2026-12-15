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
        is Wifi -> (if (ssid != null) str(R.string.net_wifi, ssid) else str(R.string.net_wifi_unknown)) + if (secure) "" else " " + str(R.string.net_open)
        Mobile -> str(R.string.net_mobile)
        Other -> str(R.string.net_other)
        None -> str(R.string.net_none)
    }
}

object Rules {
    data class Decision(val target: Target, val reason: String)

    fun decide(p: Prefs, s: NetState): Decision = when (s) {
        is NetState.Wifi -> {
            val untrusted = p.untrustedSsids
            when {
                s.ssid != null && s.ssid in p.trustedSsids && s.secure ->
                    Decision(Target.Off, str(R.string.why_trusted, s.describe()))
                s.ssid != null && s.ssid in p.trustedSsids ->
                    Decision(p.unknownWifiTarget,
                        str(R.string.why_trusted_open, s.describe()))
                s.ssid != null && s.ssid in untrusted ->
                    Decision(Target.Connect(untrusted[s.ssid]), str(R.string.why_untrusted, s.describe()))
                else -> Decision(p.unknownWifiTarget, str(R.string.why_unknown, s.describe()))
            }
        }
        NetState.Mobile -> Decision(p.mobileTarget, str(R.string.why_mobile))
        NetState.Other -> Decision(Target.Keep, str(R.string.why_other))
        NetState.None -> Decision(Target.Keep, str(R.string.why_none))
    }
}
