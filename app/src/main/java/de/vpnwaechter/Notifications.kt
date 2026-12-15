package de.vpnwaechter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifications {
    const val CH_STATUS = "status"
    const val CH_ALERT = "alert"
    const val CH_UPDATE = "update"
    const val ID_STATUS = 1
    const val ID_PERMISSION = 2
    const val ID_UPDATE = 3

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, str(R.string.ch_status), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, str(R.string.ch_alert), NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_UPDATE, str(R.string.ch_update), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun serviceAction(ctx: Context, action: String, req: Int) = PendingIntent.getForegroundService(
        ctx, req, Intent(ctx, MonitorService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** activeName == null: getrennt */
    fun status(ctx: Context, activeName: String?, blocking: Boolean, net: NetState, rules: Boolean): Notification {
        val vpnUp = activeName != null || blocking
        val title = when {
            activeName != null -> str(R.string.n_active, activeName)
            blocking -> str(R.string.n_blocked)
            else -> str(R.string.n_off)
        }
        val text = net.describe() + if (rules) " · " + str(R.string.automation_on) else ""
        val b = Notification.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(ctx))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(ctx, CH_STATUS).setSmallIcon(R.drawable.ic_shield)
                    .setContentTitle(ctx.getString(R.string.app_name)).build()
            )
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (vpnUp) {
            b.addAction(Notification.Action.Builder(null, str(R.string.disconnect),
                serviceAction(ctx, MonitorService.ACTION_DISCONNECT, 1))
                .setAuthenticationRequired(true) // nur mit entsperrtem Handy
                .build())
        } else {
            b.addAction(Notification.Action.Builder(null, str(R.string.connect),
                serviceAction(ctx, MonitorService.ACTION_CONNECT, 2)).build())
        }
        return b.build()
    }

    fun showPermissionNeeded(ctx: Context) {
        val n = Notification.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(str(R.string.n_perm_title))
            .setContentText(str(R.string.n_perm_text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(ID_PERMISSION, n)
        } catch (_: SecurityException) { }
    }
}
