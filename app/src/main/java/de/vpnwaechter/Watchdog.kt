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

/** Prüft regelmäßig, ob der Dienst noch läuft, und startet ihn notfalls neu. */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val p = Prefs(applicationContext)
        if (p.serviceEnabled && !MonitorService.running.value) {
            EventLog.add("Watchdog: Dienst wird neu gestartet")
            MonitorService.start(applicationContext)
        }
        return Result.success()
    }
}

object Watchdog {
    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "watchdog", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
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
