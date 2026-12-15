package de.vpnwaechter

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        TunnelManager.init(this)
        if (Prefs(this).serviceEnabled) Watchdog.schedule(this)
    }
}
