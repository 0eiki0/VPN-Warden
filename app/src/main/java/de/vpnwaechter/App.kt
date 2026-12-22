package de.vpnwaechter

import android.app.Application

/** Text aus den Sprachdateien (res/values/strings.xml, res/values-de/strings.xml) in der aktuellen Sprache. */
fun str(id: Int, vararg args: Any): String = App.instance.getString(id, *args)

class App : Application() {
    companion object {
        lateinit var instance: App
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        EventLog.init(this)
        Notifications.createChannels(this)
        TunnelManager.init(this)
        StatusNotifier.init(this)
        if (Prefs(this).serviceEnabled) Watchdog.schedule(this)
        if (Prefs(this).updateCheck) Updater.schedule(this)
    }
}
