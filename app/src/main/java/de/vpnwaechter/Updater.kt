package de.vpnwaechter

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Sucht auf GitHub nach einer neuen Version und benachrichtigt. Heruntergeladen und installiert
 * wird erst, wenn der Nutzer es in der App auslöst (siehe [UpdateInstaller]).
 * Standardmäßig AUS: Erst wenn der Nutzer es einschaltet, wird GitHub im Hintergrund kontaktiert.
 */
object Updater {
    private const val REPO = "0eiki0/VPN-Warden"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"
    private const val WORK = "update-check"

    sealed class Result {
        /** apk/sha256: Download-Links der Release-Dateien (null = im Release nicht gefunden) */
        data class Available(val version: String, val url: String, val apk: String? = null, val sha256: String? = null) : Result()
        data object UpToDate : Result()
        data class Failed(val message: String) : Result()
    }

    /** Ergebnis der letzten Prüfung in dieser Sitzung (null = noch nicht geprüft). */
    private val _last = MutableStateFlow<Result?>(null)
    val last: StateFlow<Result?> = _last

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    fun installedVersion(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"

    /** "v1.9.0" / "1.9.0" -> [1, 9, 0]; alles andere (z. B. Vorabversionen) -> null */
    internal fun parse(v: String): List<Int>? =
        Regex("""v?(\d+)\.(\d+)\.(\d+)""").matchEntire(v.trim())?.groupValues?.drop(1)?.map { it.toInt() }

    internal fun isNewer(remote: String, installed: String): Boolean {
        val r = parse(remote) ?: return false
        val i = parse(installed) ?: return true
        for (k in 0..2) if (r[k] != i[k]) return r[k] > i[k]
        return false
    }

    /** Fragt GitHub ab. Läuft im Hintergrund-Thread; speichert das Ergebnis. */
    suspend fun check(ctx: Context): Result = withContext(Dispatchers.IO) {
        _checking.value = true
        val prefs = Prefs(ctx)
        val result = try {
            val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "VPN-Warden")
            }
            try {
                val code = conn.responseCode
                // 404: noch kein Release veröffentlicht -> nichts Neueres vorhanden
                if (code == 404) return@withContext finish(prefs, Result.UpToDate)
                if (code != 200) throw Exception("HTTP $code")
                val body = conn.inputStream.use { s ->
                    // Antwort ist wenige KB groß – mehr wird nicht gelesen
                    s.readNBytes(512 * 1024).decodeToString()
                }
                val json = JSONObject(body)
                val tag = json.getString("tag_name")
                val page = json.optString("html_url")
                    // nur Seiten dieses Projekts öffnen
                    .takeIf { it.startsWith("https://github.com/$REPO/", ignoreCase = true) } ?: RELEASES_PAGE
                // Nur Downloads aus den Releases dieses Projekts akzeptieren
                val dl = "https://github.com/$REPO/releases/download/"
                val assets = json.optJSONArray("assets")
                val urls = (0 until (assets?.length() ?: 0)).mapNotNull { k ->
                    assets!!.optJSONObject(k)?.optString("browser_download_url")
                }.filter { it.startsWith(dl, ignoreCase = true) }
                val apk = urls.firstOrNull { it.endsWith(".apk", ignoreCase = true) }
                val sha = urls.firstOrNull { it.endsWith(".apk.sha256", ignoreCase = true) }
                if (isNewer(tag, installedVersion(ctx))) Result.Available(tag.removePrefix("v"), page, apk, sha)
                else Result.UpToDate
            } finally { conn.disconnect() }
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
        finish(prefs, result)
    }

    private fun finish(prefs: Prefs, result: Result): Result {
        if (result !is Result.Failed) {
            prefs.lastUpdateCheck = System.currentTimeMillis()
            prefs.availableVersion = (result as? Result.Available)?.version
            prefs.availableUrl = (result as? Result.Available)?.url
        }
        _last.value = result
        _checking.value = false
        return result
    }

    /** Einmal täglich prüfen (nur mit Internet). */
    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        )
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(WORK)
        ctx.getSystemService(NotificationManager::class.java).cancel(Notifications.ID_UPDATE)
    }

    fun releaseIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Benachrichtigung „Update verfügbar“ – pro Version nur einmal. */
    fun notifyIfNew(ctx: Context, r: Result.Available) {
        val prefs = Prefs(ctx)
        if (prefs.notifiedVersion == r.version) return
        // Öffnet die Update-Seite in der App (dort: herunterladen und installieren)
        val open = PendingIntent.getActivity(
            ctx, 3,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, Screen.UPDATES.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, Notifications.CH_UPDATE)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(str(R.string.n_update_title, r.version))
            .setContentText(str(R.string.n_update_text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(Notifications.ID_UPDATE, n)
            prefs.notifiedVersion = r.version
        } catch (_: SecurityException) { }
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Prefs(applicationContext).updateCheck) return Result.success()
        when (val r = Updater.check(applicationContext)) {
            is Updater.Result.Available -> Updater.notifyIfNew(applicationContext, r)
            is Updater.Result.Failed -> return Result.retry()
            Updater.Result.UpToDate -> {}
        }
        return Result.success()
    }
}
