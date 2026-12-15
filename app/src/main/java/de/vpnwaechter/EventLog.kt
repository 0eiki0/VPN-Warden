package de.vpnwaechter

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Kleines Protokoll, das in der App angezeigt wird. */
object EventLog {
    private val fmt = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY)
    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries

    fun clear() { _entries.value = emptyList() }

    fun add(msg: String) {
        Log.i("VpnWarden", msg)
        _entries.update { (listOf("${fmt.format(Date())}  $msg") + it).take(100) }
    }
}
