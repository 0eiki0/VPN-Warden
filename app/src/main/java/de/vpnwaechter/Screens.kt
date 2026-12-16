@file:OptIn(ExperimentalMaterial3Api::class)

package de.vpnwaechter

import android.net.Uri
import android.net.VpnService
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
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
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.unit.sp
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.wireguard.android.backend.Tunnel

typealias Open = (Screen, String?) -> Unit

/** Kurzbeschreibung eines Regel-Ziels. */
private fun AppState.describe(t: Target): String = when (t) {
    Target.Off -> str(R.string.off)
    Target.Keep -> str(R.string.keep)
    is Target.Connect -> if (profiles.size > 1) profileName(t.profileId) else str(R.string.on)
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
                    Icon(painterResource(R.drawable.ic_power), str(R.string.power), tint = onCircle, modifier = Modifier.size(64.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            val partial = up && remember(active?.config) { summarize(active?.config)?.leaks?.isNotEmpty() == true }
            Text(
                when { partial -> str(R.string.st_partial); up -> str(R.string.st_protected); blocking -> str(R.string.st_blocked); else -> str(R.string.st_disconnected) },
                fontSize = 26.sp, fontWeight = FontWeight.Bold,
                color = if (blocking) MaterialTheme.colorScheme.error else Color.Unspecified
            )
            Text(
                when {
                    !hasProfiles -> str(R.string.hint_add_first)
                    up -> str(R.string.tap_disconnect)
                    blocking -> str(R.string.tap_blocking)
                    else -> str(R.string.tap_connect)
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
                    label = { Text(if (state.rulesEnabled) str(R.string.automation_on) else str(R.string.automation_off)) },
                    leadingIcon = { Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)) }
                )
            }
            val primary by TunnelManager.primary.collectAsState()
            val fallbackFor = primary?.takeIf { up && active != null && it.id != active?.id }
            fallbackFor?.let {
                Spacer(Modifier.height(4.dp))
                Text(str(R.string.fallback_active, it.name), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }

        if (!hasProfiles) {
            WarningCard(str(R.string.no_connection_yet), str(R.string.add_now)) {
                open(Screen.PROFILES, null)
            }
        }

        // ---------- Menü ----------
        Group(str(R.string.settings)) {
            MenuRow(Icons.Filled.Lock, str(R.string.connections),
                when (state.profiles.size) {
                    0 -> str(R.string.none_set_up)
                    1 -> state.profiles.first().name
                    else -> str(R.string.n_connections, state.profiles.size)
                }) { open(Screen.PROFILES, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Refresh, str(R.string.automation),
                if (state.rulesEnabled)
                    str(R.string.rules_summary, state.describe(state.unknownTarget), state.describe(state.mobileTarget))
                else str(R.string.off)) { open(Screen.RULES, null) }
            GroupDivider()
            MenuRow(Icons.AutoMirrored.Filled.ExitToApp, str(R.string.exclusions),
                remember(state.excludedApps) { exclusionsSummary(ctx, state.excludedApps) }) { open(Screen.EXCLUSIONS, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Settings, str(R.string.persist),
                listOfNotNull(
                    if (state.autostart) str(R.string.autostart) else null,
                    if (state.keepAlive) str(R.string.reconnect) else null,
                    if (state.killSwitch) str(R.string.kill_switch_short) else null,
                ).joinToString(" · ").ifEmpty { str(R.string.no_options) }) { open(Screen.PERSIST, null) }
        }

        Group(str(R.string.system)) {
            MenuRow(
                if (p.missing == 0) Icons.Filled.CheckCircle else Icons.Filled.Warning, str(R.string.permissions),
                if (p.missing == 0) str(R.string.all_granted) else str(R.string.n_missing, p.missing),
                if (p.missing == 0) Color.Unspecified else MaterialTheme.colorScheme.error
            ) { open(Screen.PERMS, null) }
            GroupDivider()
            MenuRow(Icons.AutoMirrored.Filled.List, str(R.string.log),
                log.firstOrNull()?.substringAfter("  ") ?: str(R.string.no_events)) { open(Screen.LOG, null) }
            GroupDivider()
            val update = availableUpdate(state)
            MenuRow(
                Icons.Filled.Info, str(R.string.updates),
                when {
                    update != null -> str(R.string.update_available, update.first)
                    state.updateCheck -> str(R.string.updates_on, Updater.installedVersion(ctx))
                    else -> str(R.string.updates_off, Updater.installedVersion(ctx))
                },
                if (update != null) MaterialTheme.colorScheme.primary else Color.Unspecified
            ) { open(Screen.UPDATES, null) }
            GroupDivider()
            var themeDialog by remember { mutableStateOf(false) }
            MenuRow(painterResource(R.drawable.ic_theme), str(R.string.theme), themeLabel(state.theme)) { themeDialog = true }
            if (themeDialog) ThemeDialog(state.theme, onDismiss = { themeDialog = false }) {
                themeDialog = false; state.theme = it
            }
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
        if (text == null) onError(str(R.string.err_file)) else onResult(text, name)
    }
    // QR-Scanner: ZXing (freie Software, ohne Google-Play-Dienste); fragt selbst nach der Kamera
    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { r ->
        val raw = r.contents
        when {
            raw == null ->
                // null = abgebrochen – oder Kamera-Berechtigung verweigert
                if (r.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true)
                    onError(str(R.string.err_camera))
            raw.isBlank() -> onError(str(R.string.err_qr_empty))
            else -> onResult(raw, null)
        }
    }
    return remember {
        ConfigSources(
            scanQr = {
                try {
                    qrLauncher.launch(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt(str(R.string.scan_prompt))
                            .setBeepEnabled(false)
                            .setOrientationLocked(false)
                    )
                } catch (e: Exception) {
                    onError(str(R.string.err_scan, e.message ?: e.javaClass.simpleName))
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
        // Die Konfiguration enthält den privaten Schlüssel: keine Screenshots, keine
        // Bildschirmaufnahme und kein Vorschaubild unter „Zuletzt verwendet“
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null },
                    label = { Text(str(R.string.name_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it; error = null },
                    label = { Text(str(R.string.configuration)) },
                    placeholder = { Text("[Interface]\nPrivateKey = …\nAddress = …\n\n[Peer]\n…") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 320.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(name, text) }) { Text(str(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } }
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
        onResult = { text, name -> error = null; editor = (name ?: str(R.string.connection_n, state.profiles.size + 1)) to text },
        onError = { error = it }
    )

    ScreenColumn {
        if (state.profiles.isEmpty()) {
            InfoText(str(R.string.profiles_empty))
        } else {
            Group(str(R.string.saved)) {
                state.profiles.forEachIndexed { i, pr ->
                    if (i > 0) GroupDivider()
                    val isActive = active?.id == pr.id
                    val isSelected = state.selected?.id == pr.id
                    val sum = remember(pr.config) { summarize(pr.config) }
                    MenuRow(
                        icon = if (isActive) rememberVectorPainter(Icons.Filled.CheckCircle) else rememberVectorPainter(Icons.Filled.Lock),
                        title = pr.name,
                        subtitle = listOfNotNull(
                            if (sum != null && sum.leaks.isNotEmpty()) str(R.string.not_all_protected) else null,
                            if (isActive) str(R.string.connected) else null,
                            if (isSelected && state.profiles.size > 1) str(R.string.selected_short) else null,
                            sum?.endpoint,
                        ).joinToString(" · "),
                        subtitleColor = if (isActive) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    ) { open(Screen.PROFILE, pr.id) }
                }
            }
        }

        if (state.profiles.size > 1) FallbackGroup(state)

        error?.let { WarningCard(it) }

        Group(str(R.string.add)) {
            MenuRow(painterResource(R.drawable.ic_qr), str(R.string.scan_qr), str(R.string.scan_qr_sub)) { sources.scanQr() }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_file), str(R.string.import_file), str(R.string.import_file_sub)) { sources.pickFile() }
            GroupDivider()
            MenuRow(Icons.Filled.Edit, str(R.string.paste_text), str(R.string.paste_text_sub)) {
                error = null; editor = str(R.string.connection_n, state.profiles.size + 1) to ""
            }
        }
        if (state.profiles.size > 1) {
            InfoText(str(R.string.one_vpn_only))
        }
    }

    editor?.let { (name, text) ->
        ProfileEditor(str(R.string.new_connection), name, text, onDismiss = { editor = null }) { n, t ->
            state.saveProfile(null, n, t).also {
                if (it == null) { editor = null; Toast.makeText(ctx, str(R.string.saved_toast, n.trim()), Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

/** Ausweichverbindungen: Reihenfolge und Rückkehr zur Hauptverbindung. */
@Composable
private fun FallbackGroup(state: AppState) {
    Group(str(R.string.fallback_group)) {
        SwitchRow(str(R.string.fallback_switch), str(R.string.fallback_sub), state.fallbackEnabled) {
            state.fallbackEnabled = it
        }
        if (!state.fallbackEnabled) return@Group
        GroupDivider()
        Text(
            str(R.string.fallback_order), Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary
        )
        state.profiles.forEachIndexed { i, pr ->
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${i + 1}.", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(pr.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { state.moveProfile(pr.id, -1) }, enabled = i > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, str(R.string.move_up))
                }
                IconButton(onClick = { state.moveProfile(pr.id, 1) }, enabled = i < state.profiles.lastIndex) {
                    Icon(Icons.Filled.KeyboardArrowDown, str(R.string.move_down))
                }
            }
        }
        GroupDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(str(R.string.return_title), fontWeight = FontWeight.Medium)
            val byTime = state.returnMode == Prefs.RETURN_TIME
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!byTime, { state.returnMode = Prefs.RETURN_NET_CHANGE }, SegmentedButtonDefaults.itemShape(0, 2)) {
                    Text(str(R.string.return_net))
                }
                SegmentedButton(byTime, { state.returnMode = Prefs.RETURN_TIME }, SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text(str(R.string.return_time))
                }
            }
            if (byTime) {
                val options = Prefs.RETURN_MINUTES
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, m ->
                        SegmentedButton(state.returnMinutes == m, { state.returnMinutes = m },
                            SegmentedButtonDefaults.itemShape(i, options.size)) {
                            Text(if (m < 60) str(R.string.minutes_short, m) else str(R.string.hours_short, m / 60))
                        }
                    }
                }
            }
            Text(
                if (byTime) str(R.string.return_time_sub, state.returnMinutes) else str(R.string.return_net_sub),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (state.fallbackEnabled) InfoText(str(R.string.fallback_info))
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
                    Text(if (isActive) str(R.string.connected) else str(R.string.disconnected), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (isSelected && state.profiles.size > 1) Text(str(R.string.selected_connection), fontSize = 13.sp)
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
                str(R.string.leak_warning, sum.leaks.joinToString("\n") { "• $it" })
            )
        }

        if (sum != null) {
            Group(str(R.string.details)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Detail(str(R.string.server), sum.endpoint)
                    Detail(str(R.string.own_address), sum.address)
                    Detail("DNS", sum.dns)
                    Detail(str(R.string.routed_networks), sum.allowedIps)
                }
            }
        }

        error?.let { WarningCard(it) }

        Group(str(R.string.edit)) {
            if (!isSelected) {
                MenuRow(Icons.Filled.Star, str(R.string.set_selected),
                    str(R.string.set_selected_sub)) { state.select(profile.id) }
                GroupDivider()
            }
            MenuRow(Icons.Filled.Edit, str(R.string.edit_name_config)) { error = null; editor = profile.config }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_qr), str(R.string.replace_qr)) { sources.scanQr() }
            GroupDivider()
            MenuRow(painterResource(R.drawable.ic_file), str(R.string.replace_file)) { sources.pickFile() }
        }

        OutlinedButton(
            onClick = { confirmDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Icon(Icons.Filled.Delete, null); Spacer(Modifier.width(8.dp)); Text(str(R.string.delete_connection)) }
    }

    editor?.let { text ->
        ProfileEditor(str(R.string.edit_connection), profile.name, text, onDismiss = { editor = null }) { n, t ->
            state.saveProfile(profile.id, n, t).also { if (it == null) editor = null }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(str(R.string.delete_q, profile.name)) },
            text = { Text(str(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; state.deleteProfile(profile.id); back() }) { Text(str(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(str(R.string.cancel)) } }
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
                str(R.string.rules_switch),
                str(R.string.rules_switch_sub),
                state.rulesEnabled
            ) { state.rulesEnabled = it }
        }

        if (state.rulesEnabled && !state.perms.ssidReadable) {
            WarningCard(
                str(R.string.warn_location),
                str(R.string.view_permissions)
            ) { open(Screen.PERMS, null) }
        }

        Group(str(R.string.behavior)) {
            TargetChooser(state, painterResource(R.drawable.ic_wifi), str(R.string.on_unknown_wifi),
                str(R.string.on_unknown_wifi_sub), state.unknownTarget) { state.unknownTarget = it }
            GroupDivider()
            TargetChooser(state, painterResource(R.drawable.ic_cell), str(R.string.on_mobile),
                "LTE / 5G", state.mobileTarget) { state.mobileTarget = it }
        }

        Group(str(R.string.specific_wifis)) {
            MenuRow(Icons.Filled.Home, str(R.string.trusted_wifis),
                str(R.string.n_added_off, state.trusted.size)) { open(Screen.TRUSTED, null) }
            GroupDivider()
            MenuRow(Icons.Filled.Warning, str(R.string.untrusted_wifis),
                str(R.string.n_added_on, state.untrusted.size)) { open(Screen.UNTRUSTED, null) }
        }
        InfoText(
            str(R.string.rules_info) +
                if (state.profiles.size > 1) " " + str(R.string.rules_info_selected) else ""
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
            SegmentedButton(isOn, { if (!isOn) onChange(Target.Connect(null)) }, SegmentedButtonDefaults.itemShape(0, 3)) { Text(str(R.string.on)) }
            SegmentedButton(value == Target.Off, { onChange(Target.Off) }, SegmentedButtonDefaults.itemShape(1, 3)) { Text(str(R.string.off)) }
            SegmentedButton(value == Target.Keep, { onChange(Target.Keep) }, SegmentedButtonDefaults.itemShape(2, 3)) { Text(str(R.string.keep)) }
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
    val label = state.profile(profileId)?.name ?: str(R.string.selected_paren, state.selected?.name ?: "–")
    Box(modifier) {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(str(R.string.connection_label, label), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(str(R.string.selected_connection)) },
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
            if (trusted) str(R.string.trusted_info)
            else str(R.string.untrusted_info) +
                if (state.profiles.size > 1) " " + str(R.string.untrusted_info_multi) else ""
        )

        if (current != null && current !in items) {
            Group(str(R.string.current_wifi)) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { IconBubble(painterResource(R.drawable.ic_wifi)) },
                    headlineContent = { Text(current, fontWeight = FontWeight.Medium) },
                    supportingContent = when {
                        trusted && currentOpen -> {
                            { Text(str(R.string.open_never_trusted),
                                color = MaterialTheme.colorScheme.error) }
                        }
                        current in other -> { { Text(str(R.string.in_other_list)) } }
                        else -> null
                    },
                    trailingContent = { FilledTonalButton(onClick = { add(current) }) { Text(str(R.string.add)) } }
                )
            }
        }

        Group(str(R.string.added)) {
            if (items.isEmpty()) {
                Text(str(R.string.no_wifis), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.sorted().forEachIndexed { i, ssid ->
                if (i > 0) GroupDivider()
                Column {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { IconBubble(painterResource(R.drawable.ic_wifi)) },
                        headlineContent = { Text(ssid) },
                        supportingContent = if (ssid == current) { { Text(str(R.string.connected)) } } else null,
                        trailingContent = {
                            IconButton(onClick = { remove(ssid) }) { Icon(Icons.Filled.Delete, str(R.string.remove)) }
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

        Group(str(R.string.add_manually)) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text(str(R.string.ssid_label)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.weight(1f)
                )
                FilledIconButton(onClick = {
                    input.trim().takeIf { it.isNotEmpty() }?.let { add(it); input = "" }
                }) { Icon(Icons.Filled.Add, str(R.string.add)) }
            }
        }
        InfoText(str(R.string.case_sensitive))
    }
}

/* ====================================================================== */
/*  Design (hell / dunkel)                                                */
/* ====================================================================== */

private fun themeLabel(theme: String) = when (theme) {
    Prefs.THEME_LIGHT -> str(R.string.theme_light)
    Prefs.THEME_DARK -> str(R.string.theme_dark)
    else -> str(R.string.theme_system)
}

@Composable
private fun ThemeDialog(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.theme)) },
        text = {
            Column {
                listOf(Prefs.THEME_SYSTEM, Prefs.THEME_LIGHT, Prefs.THEME_DARK).forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(t) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = t == current, onClick = { onPick(t) })
                        Spacer(Modifier.width(8.dp))
                        Text(themeLabel(t))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } }
    )
}
