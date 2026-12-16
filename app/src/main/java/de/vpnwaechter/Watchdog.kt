package de.vpnwaechter

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Prüft stündlich, ob der Dienst noch läuft, und startet ihn notfalls neu. Häufiger ist unnötig:
 * Der Vordergrund-Dienst startet nach einem Abbruch selbst neu (START_STICKY), und beim Wegwischen
 * der App gibt es einen Sofort-Check ([Watchdog.kickSoon]).
 */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val p = Prefs(applicationContext)
        if (p.serviceEnabled && !MonitorService.running.value) {
            EventLog.add(str(R.string.log_watchdog))
            MonitorService.start(applicationContext)
        }
        return Result.success()
    }
}

object Watchdog {
    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            // UPDATE: bestehende Planung (früher alle 15 Minuten) auf das neue Intervall umstellen
            "watchdog", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<WatchdogWorker>(1, TimeUnit.HOURS).build()
        )
    }

    fun kickSoon(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "watchdog-now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WatchdogWorker>().setInitialDelay(5, TimeUnit.SECONDS).build()
        )
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("watchdog")
    }
}
