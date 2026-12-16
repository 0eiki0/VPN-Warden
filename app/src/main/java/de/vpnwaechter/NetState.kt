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

    /** Warum eine Regel greift (Text dazu: [reasonText]). */
    enum class Why { TRUSTED, TRUSTED_OPEN, UNTRUSTED, UNKNOWN, MOBILE, OTHER, NONE }

    fun decide(p: Prefs, s: NetState): Decision {
        val (target, why) = decide(s, p.trustedSsids, p.untrustedSsids, p.unknownWifiTarget, p.mobileTarget)
        return Decision(target, reasonText(why, s))
    }

    /** Die eigentliche Entscheidung – ohne Android, damit sie sich testen lässt. */
    internal fun decide(
        s: NetState, trusted: Set<String>, untrusted: Map<String, String?>,
        unknownWifi: Target, mobile: Target,
    ): Pair<Target, Why> = when (s) {
        is NetState.Wifi -> when {
            s.ssid != null && s.ssid in trusted && s.secure -> Target.Off to Why.TRUSTED
            // Offenes WLAN mit vertrautem Namen: kann jeder nachmachen -> wie ein unbekanntes WLAN
            s.ssid != null && s.ssid in trusted -> unknownWifi to Why.TRUSTED_OPEN
            s.ssid != null && s.ssid in untrusted -> Target.Connect(untrusted[s.ssid]) to Why.UNTRUSTED
            else -> unknownWifi to Why.UNKNOWN
        }
        NetState.Mobile -> mobile to Why.MOBILE
        NetState.Other -> Target.Keep to Why.OTHER
        NetState.None -> Target.Keep to Why.NONE
    }

    private fun reasonText(why: Why, s: NetState): String = when (why) {
        Why.TRUSTED -> str(R.string.why_trusted, s.describe())
        Why.TRUSTED_OPEN -> str(R.string.why_trusted_open, s.describe())
        Why.UNTRUSTED -> str(R.string.why_untrusted, s.describe())
        Why.UNKNOWN -> str(R.string.why_unknown, s.describe())
        Why.MOBILE -> str(R.string.why_mobile)
        Why.OTHER -> str(R.string.why_other)
        Why.NONE -> str(R.string.why_none)
    }
}
