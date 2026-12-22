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

    private fun migrate(): Unit = synchronized(Prefs::class.java) {
        if (migrated) return
        // Version 1.x hatte nur eine Konfiguration -> als erste Verbindung übernehmen
        sp.getString("config", null)?.let { old ->
            if (sp.getString(KEY_PLAIN, null) == null && sp.getString(KEY_ENC, null) == null) {
                val p = Profile(newId(), str(R.string.default_profile_name), old)
                sp.edit(commit = true) {
                    putString(KEY_PLAIN, encodeProfiles(listOf(p)))
                    putString("selected", p.id)
                    remove("config")
                }
            } else sp.edit(commit = true) { remove("config") }
        }
        // Bis Version 1.12 unverschlüsselt gespeichert -> jetzt verschlüsseln
        sp.getString(KEY_PLAIN, null)?.let { plain ->
            if (sp.getString(KEY_ENC, null) == null) {
                try {
                    val enc = ConfigCrypto.encrypt(plain)
                    sp.edit(commit = true) { putString(KEY_ENC, enc); remove(KEY_PLAIN) }
                    EventLog.add(str(R.string.log_profiles_encrypted))
                } catch (e: Exception) {
                    // Klappt nicht (defekter Keystore): unverschlüsselt weiterverwenden statt zu verlieren
                    EventLog.add(str(R.string.log_encrypt_failed, e.javaClass.simpleName))
                }
            } else sp.edit(commit = true) { remove(KEY_PLAIN) }
        }
        migrated = true
    }

    // ---------------- Verbindungen ----------------

    /**
     * Alle Verbindungen. Verschlüsselt gespeichert (siehe [ConfigCrypto]); entschlüsselt wird nur,
     * wenn sich die gespeicherten Daten geändert haben – sonst kommt die Liste aus dem Zwischenspeicher.
     */
    var profiles: List<Profile>
        get() {
            val enc = sp.getString(KEY_ENC, null)
            val raw = enc ?: sp.getString(KEY_PLAIN, null) ?: return emptyList()
            cache?.let { (k, v) -> if (k == raw) return v }
            val list = try {
                decodeProfiles(if (enc != null) ConfigCrypto.decrypt(enc) else raw)
            } catch (e: Exception) {
                // Nicht überschreiben: Die Daten bleiben erhalten, falls es nur ein vorübergehender Fehler ist
                if (!decryptErrorLogged) {
                    decryptErrorLogged = true
                    EventLog.add(str(R.string.log_decrypt_failed, e.javaClass.simpleName))
                }
                return emptyList()
            }
            cache = raw to list
            return list
        }
        set(v) {
            val json = encodeProfiles(v)
            val enc = try { ConfigCrypto.encrypt(json) } catch (e: Exception) {
                EventLog.add(str(R.string.log_encrypt_failed, e.javaClass.simpleName)); null
            }
            sp.edit {
                if (enc != null) { putString(KEY_ENC, enc); remove(KEY_PLAIN) }
                else { putString(KEY_PLAIN, json); remove(KEY_ENC) }
            }
            cache = (enc ?: json) to v
        }

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp.registerOnSharedPreferenceChangeListener(listener)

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

    // ---------------- Ausweichverbindungen ----------------

    /** Fällt eine Verbindung aus, die übrigen in der Reihenfolge der Verbindungsliste versuchen. */
    var fallbackEnabled: Boolean
        get() = sp.getBoolean("fallback", false)
        set(v) = sp.edit { putBoolean("fallback", v) }

    /** Wann es von einer Ausweichverbindung zurück zur Hauptverbindung geht: [RETURN_NET_CHANGE] oder [RETURN_TIME]. */
    var returnMode: String
        get() = sp.getString("returnMode", RETURN_NET_CHANGE) ?: RETURN_NET_CHANGE
        set(v) = sp.edit { putString("returnMode", v) }

    /** Bei [RETURN_TIME]: nach so vielen Minuten */
    var returnMinutes: Int
        get() = sp.getInt("returnMinutes", 30)
        set(v) = sp.edit { putInt("returnMinutes", v) }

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
        /** Verbindungen: verschlüsselt (ab 1.13) bzw. unverschlüsselt (bis 1.12, nur noch Übergang) */
        private const val KEY_ENC = "profilesEnc"
        private const val KEY_PLAIN = "profiles"

        /** Einstellungen, die im Status für andere Apps vorkommen (siehe [StatusNotifier]). */
        val STATUS_KEYS = setOf(KEY_ENC, KEY_PLAIN, "selected", "rulesEnabled")

        @Volatile private var migrated = false
        @Volatile private var decryptErrorLogged = false
        /** gespeicherter Wert -> entschlüsselte Liste */
        @Volatile private var cache: Pair<String, List<Profile>>? = null

        internal fun encodeProfiles(v: List<Profile>): String {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("config", it.config)) }
            return a.toString()
        }

        internal fun decodeProfiles(s: String): List<Profile> {
            val a = JSONArray(s)
            return (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Profile(o.getString("id"), o.getString("name"), o.getString("config"))
            }
        }

        const val RETURN_NET_CHANGE = "net"
        const val RETURN_TIME = "time"
        val RETURN_MINUTES = listOf(15, 30, 60, 120)

        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        fun newId(): String = UUID.randomUUID().toString().take(8)
    }
}
