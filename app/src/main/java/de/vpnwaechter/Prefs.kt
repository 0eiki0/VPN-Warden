package de.vpnwaechter

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Eine gespeicherte WireGuard-Verbindung. */
data class Profile(val id: String, val name: String, val config: String)

/** Was eine Regel mit dem VPN macht. */
sealed class Target {
    data object Off : Target()
    data object Keep : Target()
    /** profileId == null: die auf der Startseite ausgewählte Verbindung */
    data class Connect(val profileId: String?) : Target()

    fun encode(): String = when (this) {
        Off -> "OFF"
        Keep -> "KEEP"
        is Connect -> if (profileId == null) "ON" else "ON:$profileId"
    }

    companion object {
        fun decode(s: String?, default: Target): Target = when {
            s == null -> default
            s == "OFF" -> Off
            s == "KEEP" -> Keep
            s == "ON" -> Connect(null)
            s.startsWith("ON:") -> Connect(s.removePrefix("ON:"))
            else -> default
        }
    }
}

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    init { migrate() }

    /** Version 1.x hatte nur eine Konfiguration -> als erste Verbindung übernehmen. */
    private fun migrate() = synchronized(Prefs::class.java) {
        val old = sp.getString("config", null) ?: return
        if (sp.getString("profiles", null) == null) {
            val p = Profile(newId(), str(R.string.default_profile_name), old)
            sp.edit(commit = true) {
                putString("profiles", JSONArray().put(
                    JSONObject().put("id", p.id).put("name", p.name).put("config", p.config)).toString())
                putString("selected", p.id)
                remove("config")
            }
        } else sp.edit(commit = true) { remove("config") }
    }

    // ---------------- Verbindungen ----------------

    var profiles: List<Profile>
        get() {
            val s = sp.getString("profiles", null) ?: return emptyList()
            val a = JSONArray(s)
            return (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Profile(o.getString("id"), o.getString("name"), o.getString("config"))
            }
        }
        set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("config", it.config)) }
            sp.edit { putString("profiles", a.toString()) }
        }

    /** Die auf der Startseite ausgewählte Verbindung (für manuelles Verbinden und Regeln „Ausgewählte“). */
    var selectedProfileId: String?
        get() = sp.getString("selected", null)
        set(v) = sp.edit { putString("selected", v) }

    /** Gewünschte Ziel-Verbindung (für Neuverbindung / Wiederherstellung). */
    var desiredProfileId: String?
        get() = sp.getString("desiredProfile", null)
        set(v) = sp.edit { putString("desiredProfile", v) }

    /** Findet die Verbindung; fällt auf die ausgewählte bzw. erste zurück. */
    fun resolve(id: String?): Profile? {
        val all = profiles
        return all.find { it.id == id } ?: all.find { it.id == selectedProfileId } ?: all.firstOrNull()
    }

    // ---------------- Zustand / Dauerbetrieb ----------------

    var desiredOn: Boolean
        get() = sp.getBoolean("desiredOn", false)
        set(v) = sp.edit { putBoolean("desiredOn", v) }

    var serviceEnabled: Boolean
        get() = sp.getBoolean("serviceEnabled", true)
        set(v) = sp.edit { putBoolean("serviceEnabled", v) }

    var autostart: Boolean
        get() = sp.getBoolean("autostart", true)
        set(v) = sp.edit { putBoolean("autostart", v) }

    /** Kill-Switch: Internet sperren, solange das VPN an sein sollte, aber nicht steht. */
    var killSwitch: Boolean
        get() = sp.getBoolean("killSwitch", false)
        set(v) = sp.edit { putBoolean("killSwitch", v) }

    var keepAlive: Boolean
        get() = sp.getBoolean("keepAlive", true)
        set(v) = sp.edit { putBoolean("keepAlive", v) }

    // ---------------- Regeln ----------------

    var rulesEnabled: Boolean
        get() = sp.getBoolean("rulesEnabled", false)
        set(v) = sp.edit { putBoolean("rulesEnabled", v) }

    /** WLANs, in denen das VPN AUS sein soll. */
    var trustedSsids: Set<String>
        get() = sp.getStringSet("trusted", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("trusted", v) }

    /** WLANs, in denen eine bestimmte Verbindung EIN sein soll (SSID -> Verbindungs-ID oder null = ausgewählte). */
    var untrustedSsids: Map<String, String?>
        get() {
            sp.getString("untrustedMap", null)?.let { s ->
                val o = JSONObject(s)
                return o.keys().asSequence().associateWith { k -> o.optString(k).ifEmpty { null } }
            }
            return sp.getStringSet("untrusted", emptySet())!!.associateWith { null }
        }
        set(v) {
            val o = JSONObject()
            v.forEach { (k, p) -> o.put(k, p ?: "") }
            sp.edit { putString("untrustedMap", o.toString()) }
        }

    var unknownWifiTarget: Target
        get() = Target.decode(sp.getString("unknownWifi", null), Target.Connect(null))
        set(v) = sp.edit { putString("unknownWifi", v.encode()) }

    var mobileTarget: Target
        get() = Target.decode(sp.getString("mobile", null), Target.Connect(null))
        set(v) = sp.edit { putString("mobile", v.encode()) }

    // ---------------- Darstellung ----------------

    /** Design: "system" (wie Android), "light" oder "dark". */
    var theme: String
        get() = sp.getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM
        set(v) = sp.edit { putString("theme", v) }

    // ---------------- App-Ausnahmen ----------------

    /** Apps (Paketnamen), deren Verkehr am VPN vorbeigeht – gilt für alle Verbindungen. */
    var excludedApps: Set<String>
        get() = sp.getStringSet("excludedApps", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("excludedApps", v) }

    // ---------------- Updates ----------------

    /** Täglich auf GitHub nach neuen Versionen suchen (Standard: aus). */
    var updateCheck: Boolean
        get() = sp.getBoolean("updateCheck", false)
        set(v) = sp.edit { putBoolean("updateCheck", v) }

    var lastUpdateCheck: Long
        get() = sp.getLong("lastUpdateCheck", 0)
        set(v) = sp.edit { putLong("lastUpdateCheck", v) }

    /** Zuletzt gefundene neuere Version (null = keine). */
    var availableVersion: String?
        get() = sp.getString("availableVersion", null)
        set(v) = sp.edit { putString("availableVersion", v) }

    var availableUrl: String?
        get() = sp.getString("availableUrl", null)
        set(v) = sp.edit { putString("availableUrl", v) }

    /** Für diese Version wurde schon benachrichtigt. */
    var notifiedVersion: String?
        get() = sp.getString("notifiedVersion", null)
        set(v) = sp.edit { putString("notifiedVersion", v) }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        fun newId(): String = UUID.randomUUID().toString().take(8)
    }
}
