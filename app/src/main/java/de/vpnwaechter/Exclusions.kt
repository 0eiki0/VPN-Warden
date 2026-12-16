@file:OptIn(ExperimentalMaterial3Api::class)

package de.vpnwaechter

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Funktionen, die mit aktivem VPN nicht funktionieren – mit eigenem Schalter. */
object KnownExclusions {
    const val ANDROID_AUTO = "com.google.android.projection.gearhead"
}

data class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun isInstalled(ctx: Context, pkg: String) = try {
    ctx.packageManager.getApplicationInfo(pkg, 0); true
} catch (_: PackageManager.NameNotFoundException) { false }

private fun loadIcon(ctx: Context, pkg: String): ImageBitmap? = try {
    ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
} catch (_: Exception) { null }

private fun appEntry(ctx: Context, pkg: String, withIcon: Boolean = true): AppEntry? = try {
    val pm = ctx.packageManager
    val info = pm.getApplicationInfo(pkg, 0)
    AppEntry(pkg, pm.getApplicationLabel(info).toString(), if (withIcon) loadIcon(ctx, pkg) else null)
} catch (_: Exception) { null }

/**
 * Alle Apps mit Symbol im App-Menü, alphabetisch – ohne Symbole: Die lädt die Liste erst,
 * wenn eine Zeile sichtbar wird (sonst einige MB Bitmaps für Apps, die nie angezeigt werden).
 */
private fun launchableApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(main, 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != ctx.packageName }
        .mapNotNull { appEntry(ctx, it, withIcon = false) }
        .sortedBy { it.label.lowercase() }
}

/** Kurzbeschreibung für die Startseite. */
fun exclusionsSummary(ctx: Context, excluded: Set<String>): String = when (excluded.size) {
    0 -> str(R.string.none)
    1 -> appEntry(ctx, excluded.first())?.label ?: excluded.first()
    else -> str(R.string.n_apps, excluded.size)
}

@Composable
fun ExclusionsScreen(state: AppState) {
    val ctx = LocalContext.current
    var picker by remember { mutableStateOf(false) }
    val excluded = state.excludedApps
    val autoInstalled = remember { isInstalled(ctx, KnownExclusions.ANDROID_AUTO) }
    // Einträge (Name/Symbol) im Hintergrund laden
    var entries by remember { mutableStateOf<Map<String, AppEntry?>>(emptyMap()) }
    LaunchedEffect(excluded) {
        entries = withContext(Dispatchers.IO) { excluded.associateWith { appEntry(ctx, it) } }
    }

    ScreenColumn {
        InfoText(str(R.string.exclusions_info))

        Group(str(R.string.features)) {
            SwitchRow(
                str(R.string.android_auto),
                if (autoInstalled) str(R.string.android_auto_sub) else str(R.string.not_installed),
                KnownExclusions.ANDROID_AUTO in excluded
            ) { on ->
                state.excludedApps =
                    if (on) excluded + KnownExclusions.ANDROID_AUTO else excluded - KnownExclusions.ANDROID_AUTO
            }
        }

        Group(str(R.string.apps)) {
            val others = excluded.filter { it != KnownExclusions.ANDROID_AUTO }
                .sortedBy { (entries[it]?.label ?: it).lowercase() }
            if (others.isEmpty()) {
                Text(str(R.string.no_apps_excluded), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            others.forEach { pkg ->
                val e = entries[pkg]
                val loaded = pkg in entries
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { AppIcon(e?.icon) },
                    headlineContent = { Text(e?.label ?: pkg, fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(if (loaded && e == null) str(R.string.not_installed_ignored) else pkg) },
                    trailingContent = {
                        IconButton(onClick = { state.excludedApps = excluded - pkg }) {
                            Icon(Icons.Filled.Delete, str(R.string.remove))
                        }
                    }
                )
                GroupDivider()
            }
            ListItem(
                modifier = Modifier.clickable { picker = true },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { IconBubble(androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.Add)) },
                headlineContent = { Text(str(R.string.add_app), fontWeight = FontWeight.Medium) },
            )
        }
        InfoText(str(R.string.exclusions_tip))
    }

    if (picker) AppPicker(
        exclude = excluded,
        onDismiss = { picker = false },
        onPick = { pkg -> picker = false; state.excludedApps = excluded + pkg }
    )
}

@Composable
private fun AppIcon(icon: ImageBitmap?) {
    if (icon != null) Image(icon, null, Modifier.size(40.dp))
    else IconBubble(painterResource(R.drawable.ic_shield))
}

/** Symbol erst laden, wenn die Zeile angezeigt wird. */
@Composable
private fun LazyAppIcon(pkg: String) {
    val ctx = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { loadIcon(ctx, pkg) } }
    AppIcon(icon)
}

@Composable
private fun AppPicker(exclude: Set<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { launchableApps(ctx) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.add_app)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(str(R.string.search)) }
                )
                val list = apps
                if (list == null) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val shown = list.filter { it.pkg !in exclude }
                        .filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(shown, key = { it.pkg }) { a ->
                            ListItem(
                                modifier = Modifier.clickable { onPick(a.pkg) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { LazyAppIcon(a.pkg) },
                                headlineContent = { Text(a.label) },
                                supportingContent = { Text(a.pkg, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } }
    )
}
