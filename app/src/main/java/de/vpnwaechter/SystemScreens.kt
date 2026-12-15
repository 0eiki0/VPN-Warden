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
        Group(str(R.string.background)) {
            SwitchRow(str(R.string.bg_service), if (running) str(R.string.running) else str(R.string.stopped), state.serviceEnabled) {
                state.serviceEnabled = it
            }
            GroupDivider()
            SwitchRow(str(R.string.autostart), str(R.string.autostart_sub), state.autostart) {
                state.autostart = it
            }
            GroupDivider()
            SwitchRow(str(R.string.keep_conn), str(R.string.keep_conn_sub), state.keepAlive) {
                state.keepAlive = it
            }
        }

        Group(str(R.string.protection)) {
            SwitchRow(
                str(R.string.kill_switch),
                str(R.string.kill_switch_sub),
                state.killSwitch
            ) { state.killSwitch = it }
        }
        InfoText(
            str(R.string.kill_switch_info)
        )

        Group("Android") {
            MenuRow(
                if (state.perms.batteryFree) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                str(R.string.battery_opt),
                if (state.perms.batteryFree) str(R.string.battery_off) else str(R.string.battery_on),
                if (state.perms.batteryFree) Color.Unspecified else MaterialTheme.colorScheme.error
            ) {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                )
            }
            GroupDivider()
            MenuRow(Icons.Filled.Lock, str(R.string.always_on), str(R.string.always_on_sub)) {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
            }
        }
        InfoText(
            str(R.string.always_on_tip)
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
        Group(str(R.string.required)) {
            PermRow(str(R.string.vpn), str(R.string.perm_vpn_sub), p.vpn) {
                VpnService.prepare(ctx)?.let { vpnLauncher.launch(it) }
            }
            GroupDivider()
            PermRow(str(R.string.notifications), str(R.string.perm_notif_sub), p.notifications) {
                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        Group(str(R.string.for_wifi_rules)) {
            PermRow(str(R.string.fine_location), str(R.string.fine_location_sub), p.fineLocation) {
                permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            GroupDivider()
            PermRow(str(R.string.bg_location), str(R.string.bg_location_sub), p.bgLocation,
                enabled = p.fineLocation) {
                permLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            GroupDivider()
            PermRow(str(R.string.location_service), str(R.string.location_service_sub), p.locationOn, action = str(R.string.open)) {
                ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        }
        Group(str(R.string.for_persist)) {
            PermRow(str(R.string.no_battery_opt), str(R.string.no_battery_opt_sub), p.batteryFree) {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                )
            }
        }
        InfoText(str(R.string.no_location_sent))
    }
}

@Composable
private fun PermRow(title: String, subtitle: String, ok: Boolean, enabled: Boolean = true,
                    action: String = str(R.string.grant), onFix: () -> Unit) {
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
            InfoText(str(R.string.log_empty))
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
