@file:OptIn(ExperimentalMaterial3Api::class)

package de.vpnwaechter

import android.net.Uri
import android.net.VpnService
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.wireguard.android.backend.Tunnel

typealias Open = (Screen, String?) -> Unit

/** Kurzbeschreibung eines Regel-Ziels. */
private fun AppState.describe(t: Target): String = when (t) {
    Target.Off -> "Aus"
    Target.Keep -> "Unverändert"
    is Target.Connect -> if (profiles.size > 1) profileName(t.profileId) else "Ein"
}

/* ====================================================================== */
/*  Startseite                                                            */
/* ====================================================================== */

@Composable
fun HomeScreen(state: AppState, open: Open) {
    val ctx = LocalContext.current
    val tunnel by TunnelManager.state.collectAsState()
    val active by TunnelManager.active.collectAsState()
    val error by TunnelManager.lastError.collectAsState()
    val blocking by TunnelManager.blocking.collectAsState()
    val net by MonitorService.net.collectAsState()
    val log by EventLog.entries.collectAsState()
    val up = tunnel == Tunnel.State.UP
    val p = state.perms
    val hasProfiles = state.profiles.isNotEmpty()

    val vpnPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state.refreshPerms()
        if (VpnService.prepare(ctx) == null) state.connect()
    }

    ScreenColumn {
        // ---------- großer Ein/Aus-Knopf ----------
        val circle by animateColorAsState(
            when {
                up -> MaterialTheme.colorScheme.primary
                blocking -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            }, label = "c"
        )
        val onCircle = when {
            up -> MaterialTheme.colorScheme.onPrimary
            blocking -> MaterialTheme.colorScheme.onError
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                onClick = {
                    when {
                        up || blocking -> state.disconnect()
                        VpnService.prepare(ctx) != null -> vpnPermLauncher.launch(VpnService.prepare(ctx))
                        else -> state.connect()
                    }
                },
                enabled = hasProfiles,
                shape = CircleShape, color = circle, shadowElevation = if (up) 8.dp else 0.dp,
                modifier = Modifier.size(168.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_power), "Ein/Aus", tint = onCircle, modifier = Modifier.size(64.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            val partial = up && remember(active?.config) { summarize(active?.config)?.leaks?.isNotEmpty() == true }
            Text(
                when { partial -> "Teilweise geschützt"; up -> "Geschützt"; blocking -> "Internet gesperrt"; else -> "Nicht verbunden" },
                fontSize = 26.sp, fontWeight = FontWeight.Bold,
                color = if (blocking) MaterialTheme.colorScheme.error else Color.Unspecified
            )
            Text(
                when {
                    !hasProfiles -> "Bitte zuerst eine Verbindung hinzufügen"
                    up -> "Tippe zum Trennen"
                    blocking -> "VPN wird aufgebaut … Tippe, um zu trennen und die Sperre aufzuheben"
                    else -> "Tippe zum Verbinden"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
            )

            // ---------- Auswahl der Verbindung ----------
            if (hasProfiles) {
                Spacer(Modifier.height(12.dp))
                var menu by remember { mutableStateOf(false) }
                val shown = if (up) active else state.selected
                Box {
                    FilledTonalButton(onClick = { menu = true }, enabled = state.profiles.size > 1) {
                        Icon(Icons.Filled.Lock, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(shown?.name ?: "–", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (state.profiles.size > 1) Icon(Icons.Filled.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        state.profiles.forEach { pr ->
                            DropdownMenuItem(
                                text = { Text(pr.name) },
                                leadingIcon = {
                                    if (pr.id == shown?.id) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp))
                                },
                                onClick = { menu = false; state.select(pr.id) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { open(Screen.RULES, null) },
                    label = { Text(net.describe()) },
                    leadingIcon = {
                        Icon(painterResource(if (net == NetState.Mobile) R.drawable.ic_cell else R.drawable.ic_wifi),
                            null, Modifier.size(18.dp))
                    }
                )
                AssistChip(
                    onClick = { open(Screen.RULES, null) },
                    label = { Text(if (state.rulesEnabled) "Automatik an" else "Automatik aus") },
                    leadingIcon = { Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)) }
                )
            }
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }

        if (!hasProfiles) {
            WarningCard("Es ist noch keine WireGuard-Verbindung eingerichtet.", "Jetzt hinzufügen") {
                open(Screen.PROFILES, null)
            }
        }

        // ---------- Menü ----------
        Group("Einstellungen") {
            MenuRow(Icons.Filled.Lock, "Verbindungen",
                when (state.profiles.size) {
                    0 -> "Keine eingerichtet"
                    1 -> state.profiles.first().name
                    else -> "${state.profiles.size} Verbindungen"
                }) { open(Screen.PROFILES, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Refresh, "Automatik",
                if (state.rulesEnabled)
                    "An · fremdes WLAN: ${state.describe(state.unknownTarget)} · Mobil: ${state.describe(state.mobileTarget)}"
                else "Aus") { open(Screen.RULES, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Settings, "Dauerbetrieb",
                listOfNotNull(
                    if (state.autostart) "Autostart" else null,
                    if (state.keepAlive) "Neuverbindung" else null,
                    if (state.killSwitch) "Sperre bei Ausfall" else null,
                ).joinToString(" · ").ifEmpty { "Keine Optionen aktiv" }) { open(Screen.PERSIST, null) }
        }

        Group("System") {
            MenuRow(
                if (p.missing == 0) Icons.Filled.CheckCircle else Icons.Filled.Warning, "Berechtigungen",
                if (p.missing == 0) "Alles erteilt" else "${p.missing} fehlen",
                if (p.missing == 0) Color.Unspecified else MaterialTheme.colorScheme.error
            ) { open(Screen.PERMS, null) }
            GroupDivider()
            MenuRow(Icons.AutoMirrored.Filled.List, "Protokoll",
                log.firstOrNull()?.substringAfter("  ") ?: "Keine Ereignisse") { open(Screen.LOG, null) }
        }
    }
}

/* ====================================================================== */
/*  Konfiguration einlesen (QR / Datei)                                   */
/* ====================================================================== */

/** Liefert eingelesene Konfigurationen samt Namensvorschlag an [onResult]. */
class ConfigSources(val scanQr: () -> Unit, val pickFile: () -> Unit)

@Composable
fun rememberConfigSources(onResult: (text: String, suggestedName: String?) -> Unit, onError: (String) -> Unit): ConfigSources {
    val ctx = LocalContext.current
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        // WireGuard-Konfigurationen sind wenige KB groß -> mehr als 64 KB ist sicher keine
        val text = try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val limit = 64 * 1024
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (out.size() <= limit) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                if (out.size() > limit) null else out.toByteArray().decodeToString()
            }
        } catch (_: Exception) { null }
        val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.removeSuffix(".conf")
        if (text == null) onError("Datei konnte nicht gelesen werden oder ist keine WireGuard-Konfiguration (zu groß)") else onResult(text, name)
    }
    return remember {
        ConfigSources(
            scanQr = {
                val scanner = GmsBarcodeScanning.getClient(
                    ctx, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
                )
                ModuleInstall.getClient(ctx).installModules(ModuleInstallRequest.newBuilder().addApi(scanner).build())
                    .addOnFailureListener { onError("QR-Scanner konnte nicht geladen werden: ${it.message}") }
                    .addOnSuccessListener {
                        scanner.startScan()
                            .addOnSuccessListener { code ->
                                val raw = code.rawValue
                                if (raw.isNullOrBlank()) onError("QR-Code enthält keinen Text") else onResult(raw, null)
                            }
                            .addOnFailureListener { onError("Scan fehlgeschlagen: ${it.message}") }
                    }
            },
            pickFile = { fileLauncher.launch(arrayOf("*/*")) }
        )
    }
}

/** Dialog zum Benennen und Prüfen einer Verbindung. */
@Composable
fun ProfileEditor(
    title: String, initialName: String, initialText: String,
    onDismiss: () -> Unit, onSave: (name: String, text: String) -> String?,
) {
    var name by remember { mutableStateOf(initialName) }
    var text by remember { mutableStateOf(initialText) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null },
                    label = { Text("Name, z. B. Zuhause") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it; error = null },
                    label = { Text("Konfiguration") },
                    placeholder = { Text("[Interface]\nPrivateKey = …\nAddress = …\n\n[Peer]\n…") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 320.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(name, text) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

/* ====================================================================== */
/*  Verbindungen (Liste)                                                  */
/* ====================================================================== */

@Composable
fun ProfilesScreen(state: AppState, open: Open) {
    val ctx = LocalContext.current
    val active by TunnelManager.active.collectAsState()
    var editor by remember { mutableStateOf<Pair<String, String>?>(null) } // Name, Text
    var error by remember { mutableStateOf<String?>(null) }
    val sources = rememberConfigSources(
        onResult = { text, name -> error = null; editor = (name ?: "Verbindung ${state.profiles.size + 1}") to text },
        onError = { error = it }
    )

    ScreenColumn {
        if (state.profiles.isEmpty()) {
            InfoText("Noch keine Verbindung. Füge eine per QR-Code, .conf-Datei oder Texteingabe hinzu – " +
                "genau wie bei der offiziellen WireGuard-App.")
        } else {
            Group("Gespeichert") {
                state.profiles.forEachIndexed { i, pr ->
                    if (i > 0) GroupDivider()
                    val isActive = active?.id == pr.id
                    val isSelected = state.selected?.id == pr.id
                    val sum = remember(pr.config) { summarize(pr.config) }
                    MenuRow(
                        icon = if (isActive) rememberVectorPainter(Icons.Filled.CheckCircle) else rememberVectorPainter(Icons.Filled.Lock),
                        title = pr.name,
                        subtitle = listOfNotNull(
                            if (sum != null && sum.leaks.isNotEmpty()) "⚠️ Nicht alles geschützt" else null,
                            if (isActive) "Verbunden" else null,
                            if (isSelected && state.profiles.size > 1) "Ausgewählt" else null,
                            sum?.endpoint,
                        ).joinToString(" · "),
                        subtitleColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    ) { open(Screen.PROFILE, pr.id) }
                }
            }
        }

        error?.let { WarningCard(it) }

        Group("Hinzufügen") {
            MenuRow(painterResource(R.drawable.ic_qr), "QR-Code scannen", "z. B. aus wg-easy oder dem Router") { sources.scanQr() }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_file), ".conf-Datei importieren", "Aus Downloads, Drive …") { sources.pickFile() }
            GroupDivider()
            MenuRow(Icons.Filled.Edit, "Text einfügen", "[Interface] und [Peer] direkt eingeben") {
                error = null; editor = "Verbindung ${state.profiles.size + 1}" to ""
            }
        }
        if (state.profiles.size > 1) {
            InfoText("Android erlaubt immer nur ein VPN gleichzeitig. Welche Verbindung wann aktiv ist, " +
                "legst du unter „Automatik“ fest – oder wählst sie auf der Startseite aus.")
        }
    }

    editor?.let { (name, text) ->
        ProfileEditor("Neue Verbindung", name, text, onDismiss = { editor = null }) { n, t ->
            state.saveProfile(null, n, t).also {
                if (it == null) { editor = null; Toast.makeText(ctx, "„${n.trim()}“ gespeichert", Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

/* ====================================================================== */
/*  Verbindung (Details)                                                  */
/* ====================================================================== */

@Composable
fun ProfileScreen(state: AppState, id: String?, back: () -> Unit) {
    val ctx = LocalContext.current
    val profile = state.profile(id)
    // Nach dem Löschen (während der Zurück-Animation) einfach nichts mehr anzeigen
    if (profile == null) return
    val active by TunnelManager.active.collectAsState()
    val isActive = active?.id == profile.id
    val isSelected = state.selected?.id == profile.id
    val sum = remember(profile.config) { summarize(profile.config) }
    var editor by remember { mutableStateOf<String?>(null) } // Text im Editor
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val sources = rememberConfigSources(onResult = { text, _ -> error = null; editor = text }, onError = { error = it })

    val vpnPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state.refreshPerms()
        if (VpnService.prepare(ctx) == null) state.connect(profile.id)
    }

    ScreenColumn {
        // ---------- Status + Schalter ----------
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (isActive) "Verbunden" else "Getrennt", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (isSelected && state.profiles.size > 1) Text("Ausgewählte Verbindung", fontSize = 13.sp)
                }
                Switch(checked = isActive, onCheckedChange = { on ->
                    when {
                        !on -> state.disconnect()
                        VpnService.prepare(ctx) != null -> vpnPermLauncher.launch(VpnService.prepare(ctx))
                        else -> state.connect(profile.id)
                    }
                })
            }
        }

        if (sum != null && sum.leaks.isNotEmpty()) {
            WarningCard(
                "Achtung – nicht der gesamte Verkehr läuft durch dieses VPN:\n" +
                    sum.leaks.joinToString("\n") { "• $it" } +
                    "\n\nWenn alles geschützt sein soll: bei den erlaubten IPs „0.0.0.0/0, ::/0“ eintragen " +
                    "(in wg-easy: Client bearbeiten → Allowed IPs) und neu einlesen."
            )
        }

        if (sum != null) {
            Group("Details") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Detail("Server", sum.endpoint)
                    Detail("Eigene Adresse", sum.address)
                    Detail("DNS", sum.dns)
                    Detail("Geroutete Netze", sum.allowedIps)
                }
            }
        }

        error?.let { WarningCard(it) }

        Group("Bearbeiten") {
            if (!isSelected) {
                MenuRow(Icons.Filled.Star, "Als ausgewählte Verbindung festlegen",
                    "Wird beim Tippen auf den Ein/Aus-Knopf verwendet") { state.select(profile.id) }
                GroupDivider()
            }
            MenuRow(Icons.Filled.Edit, "Name und Konfiguration bearbeiten") { error = null; editor = profile.config }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_qr), "Per QR-Code ersetzen") { sources.scanQr() }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_file), "Per .conf-Datei ersetzen") { sources.pickFile() }
        }

        OutlinedButton(
            onClick = { confirmDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Icon(Icons.Filled.Delete, null); Spacer(Modifier.width(8.dp)); Text("Verbindung löschen") }
    }

    editor?.let { text ->
        ProfileEditor("Verbindung bearbeiten", profile.name, text, onDismiss = { editor = null }) { n, t ->
            state.saveProfile(profile.id, n, t).also { if (it == null) editor = null }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("„${profile.name}“ löschen?") },
            text = { Text("Ist sie gerade verbunden, wird sie getrennt. Regeln, die sie verwenden, " +
                "nutzen danach die ausgewählte Verbindung.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; state.deleteProfile(profile.id); back() }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
    }
}

/* ====================================================================== */
/*  Automatik                                                             */
/* ====================================================================== */

@Composable
fun RulesScreen(state: AppState, open: Open) {
    ScreenColumn {
        Group {
            SwitchRow(
                "Automatische Regeln",
                "VPN je nach WLAN oder Mobilfunk automatisch schalten",
                state.rulesEnabled
            ) { state.rulesEnabled = it }
        }

        if (state.rulesEnabled && !state.perms.ssidReadable) {
            WarningCard(
                "Ohne Standort „Immer zulassen“ kann Android der App den WLAN-Namen nicht verraten – " +
                    "dann gilt jedes WLAN als fremd.",
                "Berechtigungen ansehen"
            ) { open(Screen.PERMS, null) }
        }

        Group("Verhalten") {
            TargetChooser(state, painterResource(R.drawable.ic_wifi), "In fremden WLANs",
                "Alle WLANs, die in keiner Liste stehen", state.unknownTarget) { state.unknownTarget = it }
            GroupDivider()
            TargetChooser(state, painterResource(R.drawable.ic_cell), "Im Mobilfunknetz",
                "LTE / 5G", state.mobileTarget) { state.mobileTarget = it }
        }

        Group("Bestimmte WLANs") {
            MenuRow(Icons.Filled.Home, "Vertrauenswürdige WLANs",
                "${state.trusted.size} eingetragen · VPN aus") { open(Screen.TRUSTED, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Warning, "Unsichere WLANs",
                "${state.untrusted.size} eingetragen · VPN ein") { open(Screen.UNTRUSTED, null) }
        }
        InfoText(
            "Die Regeln greifen bei jedem Netzwechsel. Schaltest du das VPN von Hand, gilt das bis zum " +
                "nächsten Netzwechsel." +
                if (state.profiles.size > 1) " „Ausgewählte“ bedeutet die Verbindung, die auf der Startseite gewählt ist." else ""
        )
    }
}

/** Ein / Aus / Unverändert – bei „Ein“ zusätzlich: welche Verbindung. */
@Composable
private fun TargetChooser(
    state: AppState, icon: Painter, title: String, subtitle: String,
    value: Target, onChange: (Target) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconBubble(icon)
            Column {
                Text(title, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val isOn = value is Target.Connect
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(isOn, { if (!isOn) onChange(Target.Connect(null)) }, SegmentedButtonDefaults.itemShape(0, 3)) { Text("Ein") }
            SegmentedButton(value == Target.Off, { onChange(Target.Off) }, SegmentedButtonDefaults.itemShape(1, 3)) { Text("Aus") }
            SegmentedButton(value == Target.Keep, { onChange(Target.Keep) }, SegmentedButtonDefaults.itemShape(2, 3)) { Text("Unverändert") }
        }
        if (value is Target.Connect && state.profiles.size > 1) {
            ProfilePicker(state, value.profileId, Modifier.fillMaxWidth()) { onChange(Target.Connect(it)) }
        }
    }
}

/** Auswahl einer Verbindung; null = „Ausgewählte Verbindung“. */
@Composable
private fun ProfilePicker(state: AppState, profileId: String?, modifier: Modifier = Modifier, onPick: (String?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val label = state.profile(profileId)?.name ?: "Ausgewählte (${state.selected?.name ?: "–"})"
    Box(modifier) {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Verbindung: $label", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Ausgewählte Verbindung") },
                leadingIcon = { if (state.profile(profileId) == null) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                onClick = { menu = false; onPick(null) }
            )
            HorizontalDivider()
            state.profiles.forEach { pr ->
                DropdownMenuItem(
                    text = { Text(pr.name) },
                    leadingIcon = { if (pr.id == profileId) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { menu = false; onPick(pr.id) }
                )
            }
        }
    }
}

@Composable
fun SsidScreen(state: AppState, trusted: Boolean) {
    val net by MonitorService.net.collectAsState()
    val items: Set<String> = if (trusted) state.trusted else state.untrusted.keys
    val other: Set<String> = if (trusted) state.untrusted.keys else state.trusted
    fun add(s: String) {
        // ein WLAN kann nur in einer Liste stehen
        if (trusted) {
            state.untrusted = state.untrusted - s; state.trusted = state.trusted + s
        } else {
            state.trusted = state.trusted - s; state.untrusted = state.untrusted + (s to null)
        }
    }
    fun remove(s: String) { if (trusted) state.trusted = state.trusted - s else state.untrusted = state.untrusted - s }
    var input by remember { mutableStateOf("") }
    val current = (net as? NetState.Wifi)?.ssid
    val currentOpen = (net as? NetState.Wifi)?.secure == false

    ScreenColumn {
        InfoText(
            if (trusted) "In diesen WLANs wird das VPN automatisch AUSgeschaltet – z. B. zuhause. " +
                "Nur WLANs mit Passwort zählen: Ein offenes WLAN gleichen Namens gilt immer als fremd."
            else "In diesen WLANs wird das VPN immer EINgeschaltet – z. B. Hotel, Café, Bahn." +
                if (state.profiles.size > 1) " Pro WLAN kannst du wählen, welche Verbindung verwendet wird." else ""
        )

        if (current != null && current !in items) {
            Group("Aktuelles WLAN") {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { IconBubble(painterResource(R.drawable.ic_wifi)) },
                    headlineContent = { Text(current, fontWeight = FontWeight.Medium) },
                    supportingContent = when {
                        trusted && currentOpen -> {
                            { Text("Offenes WLAN ohne Passwort – zählt trotz Eintrag nie als vertrauenswürdig",
                                color = MaterialTheme.colorScheme.error) }
                        }
                        current in other -> { { Text("Steht in der anderen Liste – wird verschoben") } }
                        else -> null
                    },
                    trailingContent = { FilledTonalButton(onClick = { add(current) }) { Text("Hinzufügen") } }
                )
            }
        }

        Group("Eingetragen") {
            if (items.isEmpty()) {
                Text("Noch keine WLANs", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.sorted().forEachIndexed { i, ssid ->
                if (i > 0) GroupDivider()
                Column {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { IconBubble(painterResource(R.drawable.ic_wifi)) },
                        headlineContent = { Text(ssid) },
                        supportingContent = if (ssid == current) { { Text("Verbunden") } } else null,
                        trailingContent = {
                            IconButton(onClick = { remove(ssid) }) { Icon(Icons.Filled.Delete, "Entfernen") }
                        }
                    )
                    if (!trusted && state.profiles.size > 1) {
                        ProfilePicker(state, state.untrusted[ssid], Modifier.padding(start = 72.dp, end = 16.dp, bottom = 12.dp)) {
                            state.untrusted = state.untrusted + (ssid to it)
                        }
                    }
                }
            }
        }

        Group("Manuell hinzufügen") {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text("WLAN-Name (SSID)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.weight(1f)
                )
                FilledIconButton(onClick = {
                    input.trim().takeIf { it.isNotEmpty() }?.let { add(it); input = "" }
                }) { Icon(Icons.Filled.Add, "Hinzufügen") }
            }
        }
        InfoText("Groß-/Kleinschreibung beachten – der Name muss exakt stimmen.")
    }
}
