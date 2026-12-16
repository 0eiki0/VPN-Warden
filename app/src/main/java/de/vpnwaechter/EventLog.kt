package de.vpnwaechter

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * Kleines Protokoll, das in der App angezeigt wird. Die letzten [MAX] Einträge werden in einer
 * Datei im privaten App-Speicher gesichert, damit sie einen Neustart der App überstehen
 * (z. B. um zu sehen, warum der Dienst neu gestartet wurde). Die Datei verlässt das Gerät nie
 * (keine Sicherung, siehe data_extraction_rules.xml).
 */
object EventLog {
    private const val MAX = 100

    // DateTimeFormatter ist – anders als SimpleDateFormat – thread-sicher
    private val fmt = DateTimeFormatter.ofPattern("dd.MM. HH:mm:ss")
    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries

    /** Schreibt die Datei im Hintergrund, immer in Reihenfolge. */
    private val writer = Executors.newSingleThreadExecutor()
    @Volatile private var file: AtomicFile? = null

    /** Gespeicherte Einträge laden (einmal beim App-Start). */
    fun init(ctx: Context) {
        val f = AtomicFile(File(ctx.filesDir, "eventlog.txt"))
        file = f
        writer.execute {
            val saved = try {
                f.readFully().decodeToString().lines().filter { it.isNotBlank() }
            } catch (_: Exception) { emptyList() }
            // Einträge, die schon vor dem Laden dazukamen, stehen oben
            if (saved.isNotEmpty()) _entries.update { (it + saved).take(MAX) }
        }
    }

    fun clear() {
        _entries.value = emptyList()
        save()
    }

    fun add(msg: String) {
        Log.i("VpnWarden", msg)
        // Zeilenumbrüche (z. B. aus Fehlermeldungen) würden die Datei zerlegen
        val line = "${LocalDateTime.now().format(fmt)}  ${msg.replace('\n', ' ')}"
        _entries.update { (listOf(line) + it).take(MAX) }
        save()
    }

    private fun save() {
        val f = file ?: return
        writer.execute {
            val out = try { f.startWrite() } catch (_: Exception) { return@execute }
            try {
                out.write(_entries.value.joinToString("\n").toByteArray())
                f.finishWrite(out)
            } catch (_: Exception) {
                f.failWrite(out)
            }
        }
    }
}
