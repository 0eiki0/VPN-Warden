package de.vpnwaechter

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Lädt die neue Version von GitHub, prüft sie und übergibt sie an Androids Installer.
 *
 * Prüfungen vor der Installation:
 *  1. SHA-256 der Datei == Prüfsumme aus dem Release (.sha256)
 *  2. gleicher Paketname, höhere Versionsnummer
 *  3. gleiches Signatur-Zertifikat wie die installierte App
 * Android selbst lehnt außerdem jedes Update mit anderem Schlüssel ab.
 */
object UpdateInstaller {
    private const val MAX_APK = 64L * 1024 * 1024
    private const val ACTION_STATUS = "de.vpnwaechter.INSTALL_STATUS"

    sealed class State {
        data object Idle : State()
        /** progress 0..1, null = Größe unbekannt */
        data class Downloading(val progress: Float?) : State()
        data object Verifying : State()
        /** An Android übergeben – wartet auf Bestätigung durch den Nutzer */
        data object Installing : State()
        data class Failed(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    /** Darf die App Updates installieren? (Einstellung „Unbekannte Apps installieren“) */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun permissionIntent(ctx: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))

    private fun fail(msg: String) {
        _state.value = State.Failed(msg)
        EventLog.add(str(R.string.log_update_failed, msg))
    }

    /** Herunterladen, prüfen und installieren. Holt die Download-Links bei Bedarf neu. */
    suspend fun install(ctx: Context) = withContext(Dispatchers.IO) {
        if (_state.value is State.Downloading || _state.value is State.Verifying) return@withContext
        _state.value = State.Downloading(null)
        val app = ctx.applicationContext
        val file = File(app.cacheDir, "update.apk")
        try {
            val r = (Updater.last.value as? Updater.Result.Available)?.takeIf { it.apk != null }
                ?: Updater.check(app) as? Updater.Result.Available
                ?: run { _state.value = State.Idle; return@withContext }
            val apkUrl = r.apk ?: throw Exception(str(R.string.err_no_apk))
            val shaUrl = r.sha256 ?: throw Exception(str(R.string.err_no_checksum))

            // Erwartete Prüfsumme: erstes Wort der .sha256-Datei
            val expected = get(shaUrl).use { it.readNBytes(4096).decodeToString() }
                .trim().split(Regex("\\s+")).firstOrNull()?.lowercase()
                ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
                ?: throw Exception(str(R.string.err_no_checksum))

            // APK herunterladen und dabei die Prüfsumme berechnen
            val digest = MessageDigest.getInstance("SHA-256")
            val conn = open(apkUrl)
            try {
                val total = conn.contentLengthLong
                if (total > MAX_APK) throw Exception(str(R.string.err_apk_too_big))
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_APK) throw Exception(str(R.string.err_apk_too_big))
                            digest.update(buf, 0, n); out.write(buf, 0, n)
                            _state.value = State.Downloading(if (total > 0) done.toFloat() / total else null)
                        }
                    }
                }
            } finally { conn.disconnect() }

            _state.value = State.Verifying
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != expected) throw Exception(str(R.string.err_checksum))
            verifyPackage(app, file)

            _state.value = State.Installing
            EventLog.add(str(R.string.log_update_installing, r.version))
            commit(app, file)
        } catch (e: Exception) {
            file.delete()
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Paketname, Versionsnummer und Signatur-Zertifikat mit der installierten App vergleichen. */
    private fun verifyPackage(ctx: Context, file: File) {
        val pm = ctx.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val new = pm.getPackageArchiveInfo(file.path, flags) ?: throw Exception(str(R.string.err_apk_invalid))
        val old = pm.getPackageInfo(ctx.packageName, flags)
        if (new.packageName != ctx.packageName) throw Exception(str(R.string.err_apk_invalid))
        if (new.longVersionCode <= old.longVersionCode) throw Exception(str(R.string.err_apk_not_newer))
        fun certs(i: android.content.pm.PackageInfo) =
            i.signingInfo?.apkContentsSigners?.map { it.toByteArray().toList() }?.toSet()
        val newCerts = certs(new)
        val oldCerts = certs(old)
        // Liefert Android keine Zertifikate der Datei, entscheidet Androids eigene Prüfung beim Installieren
        if (newCerts != null && oldCerts != null && newCerts != oldCerts) throw Exception(str(R.string.err_apk_signature))
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            instanceFollowRedirects = true // GitHub leitet auf seinen Download-Server weiter
            setRequestProperty("User-Agent", "VPN-Warden")
            if (responseCode != 200) throw Exception("HTTP $responseCode")
        }

    private fun get(url: String) = open(url).inputStream

    /** Übergibt die geprüfte APK an Androids Installer. */
    private fun commit(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(file.length())
            // Ab Android 12: spätere Updates ggf. ohne Nachfrage, wenn diese App sich selbst installiert hat
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            file.inputStream().use { input ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    input.copyTo(out); session.fsync(out)
                }
            }
            file.delete()
            val status = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, InstallReceiver::class.java).setAction(ACTION_STATUS),
                // MUTABLE: Android trägt das Ergebnis in den Intent ein
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            session.commit(status.intentSender)
        }
    }

    /** Ergebnis der Installation (von Android gemeldet). */
    internal fun onStatus(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_STATUS) return
        when (val s = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            // Bei Erfolg wird die App ersetzt und neu gestartet – hier kommt man meist nicht mehr an
            PackageInstaller.STATUS_SUCCESS -> _state.value = State.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = State.Idle // vom Nutzer abgebrochen
            else -> fail(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $s")
        }
    }

    fun reset() { if (_state.value is State.Failed) _state.value = State.Idle }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = UpdateInstaller.onStatus(context, intent)
}
