@file:OptIn(ExperimentalMaterial3Api::class)

package de.vpnwaechter

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.wireguard.android.backend.Tunnel

/* ====================================================================== */
/*  Dauerbetrieb                                                          */
/* ====================================================================== */

@Composable
fun PersistScreen(state: AppState) {
    val ctx = LocalContext.current
    val running by MonitorService.running.collectAsState()
    ScreenColumn {
        Group("Hintergrund") {
            SwitchRow("Hintergrunddienst", if (running) "Läuft" else "Gestoppt", state.serviceEnabled) {
                state.serviceEnabled = it
            }
            GroupDivider()
            SwitchRow("Autostart", "Nach Neustart des Handys automatisch starten", state.autostart) {
                state.autostart = it
            }
            GroupDivider()
            SwitchRow("Verbindung halten", "Bei Abbruch automatisch neu verbinden", state.keepAlive) {
                state.keepAlive = it
            }
        }

        Group("Schutz") {
            SwitchRow(
                "Sperre bei Ausfall (Kill-Switch)",
                "Sperrt das Internet, solange laut Regeln oder von Hand ein VPN aktiv sein soll, " +
                    "es aber nicht steht – bis die Verbindung wieder da ist",
                state.killSwitch
            ) { state.killSwitch = it }
        }
        InfoText(
            "Gilt nicht, wenn eine Regel „VPN aus“ sagt oder du selbst trennst – dann hast du normal Internet. " +
                "Ist ein Server per DNS-Name eingetragen, wird er aufgelöst, bevor die Sperre fällt, " +
                "damit beim Umschalten möglichst keine Lücke entsteht. Absolut lückenlos (auch wenn die App " +
                "beendet wird) schützt nur Androids „Verbindungen ohne VPN blockieren“."
        )

        Group("Android") {
            MenuRow(
                if (state.perms.batteryFree) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                "Akku-Optimierung",
                if (state.perms.batteryFree) "Deaktiviert – Android beendet die App nicht" else "Aktiv – bitte deaktivieren",
                if (state.perms.batteryFree) Color.Unspecified else MaterialTheme.colorScheme.error
            ) {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                )
            }
            GroupDivider()
            MenuRow(Icons.Filled.Lock, "Durchgehend aktives VPN", "In den Android-VPN-Einstellungen festlegen") {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
            }
        }
        InfoText(
            "Tipp: Bei „Durchgehend aktives VPN“ auf das Zahnrad neben VPN Warden tippen. " +
                "„Verbindungen ohne VPN blockieren“ nur einschalten, wenn du keine Regel „VPN aus“ " +
                "nutzt – sonst hast du in diesen Netzen kein Internet."
        )
    }
}

/* ====================================================================== */
/*  Berechtigungen                                                        */
/* ====================================================================== */

@Composable
fun PermsScreen(state: AppState) {
    val ctx = LocalContext.current
    val p = state.perms
    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { state.refreshPerms() }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        state.refreshPerms(); state.reevaluate()
    }

    ScreenColumn {
        Group("Erforderlich") {
            PermRow("VPN", "Damit die App eine VPN-Verbindung aufbauen darf", p.vpn) {
                VpnService.prepare(ctx)?.let { vpnLauncher.launch(it) }
            }
            GroupDivider()
            PermRow("Benachrichtigungen", "Für die dauerhafte Statusanzeige", p.notifications) {
                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        Group("Für WLAN-Regeln") {
            PermRow("Genauer Standort", "Android gibt den WLAN-Namen nur damit heraus", p.fineLocation) {
                permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            GroupDivider()
            PermRow("Standort „Immer zulassen“", "Damit es auch im Hintergrund funktioniert", p.bgLocation,
                enabled = p.fineLocation) {
                permLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            GroupDivider()
            PermRow("Standortdienst", "Muss in Android eingeschaltet sein", p.locationOn, action = "Öffnen") {
                ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        }
        Group("Für Dauerbetrieb") {
            PermRow("Keine Akku-Optimierung", "Verhindert, dass Android die App beendet", p.batteryFree) {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                )
            }
        }
        InfoText("Die App sendet keine Standortdaten irgendwohin – sie liest nur den Namen des WLANs.")
    }
}

@Composable
private fun PermRow(title: String, subtitle: String, ok: Boolean, enabled: Boolean = true,
                    action: String = "Erteilen", onFix: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            if (ok) IconBubble(rememberVectorPainter(Icons.Filled.CheckCircle),
                tint = MaterialTheme.colorScheme.onPrimaryContainer, bg = MaterialTheme.colorScheme.primaryContainer)
            else IconBubble(rememberVectorPainter(Icons.Filled.Warning),
                tint = MaterialTheme.colorScheme.onErrorContainer, bg = MaterialTheme.colorScheme.errorContainer)
        },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) },
        trailingContent = if (ok) null else { { FilledTonalButton(onClick = onFix, enabled = enabled) { Text(action) } } }
    )
}

/* ====================================================================== */
/*  Protokoll                                                             */
/* ====================================================================== */

@Composable
fun LogScreen() {
    val log by EventLog.entries.collectAsState()
    ScreenColumn {
        if (log.isEmpty()) {
            InfoText("Noch keine Ereignisse. Hier siehst du, wann und warum das VPN geschaltet wurde.")
        } else Group {
            log.forEachIndexed { i, line ->
                if (i > 0) GroupDivider()
                val time = line.substringBefore("  ")
                val msg = line.substringAfter("  ")
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    overlineContent = { Text(time) },
                    headlineContent = { Text(msg, fontSize = 14.sp) }
                )
            }
        }
    }
}
