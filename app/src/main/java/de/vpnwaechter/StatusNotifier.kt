package de.vpnwaechter

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * Sagt anderen Apps Bescheid, wenn sich der VPN-Status ändert, damit sie nicht ständig nachfragen müssen.
 * Die Meldung enthält keine Daten; wer sie bekommt, fragt den [StatusProvider], und dort gilt die Berechtigung.
 */
object StatusNotifier {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefsVersion = MutableStateFlow(0)

    /** Android hält Listener nur schwach, deshalb hier festhalten. */
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in Prefs.STATUS_KEYS) prefsVersion.value++
    }

    fun init(context: Context) {
        val app = context.applicationContext
        Prefs(app).observe(prefsListener)
        val sources = listOf(
            TunnelManager.state, TunnelManager.active, TunnelManager.blocking, TunnelManager.busy,
            TunnelManager.lastError, MonitorService.net, MonitorService.running, prefsVersion,
        )
        scope.launch {
            // Auch der erste Stand wird gemeldet: nach einem Neustart der App kann der alte überholt sein
            combine(sources) { }.conflate().collect {
                runCatching { app.contentResolver.notifyChange(StatusProvider.URI, null) }
            }
        }
    }
}
