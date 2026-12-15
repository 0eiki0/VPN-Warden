package de.vpnwaechter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Nur echte System-Ereignisse akzeptieren (der Empfänger ist für andere Apps erreichbar)
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val p = Prefs(context)
        if (p.serviceEnabled && p.autostart) {
            EventLog.add("Autostart (${intent.action?.substringAfterLast('.')})")
            MonitorService.start(context)
            Watchdog.schedule(context)
        }
    }
}
