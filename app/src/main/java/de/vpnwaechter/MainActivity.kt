package de.vpnwaechter

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

enum class Screen(private val titleRes: Int) {
    HOME(R.string.app_name),
    PROFILES(R.string.connections),
    PROFILE(R.string.connection),
    RULES(R.string.automation),
    EXCLUSIONS(R.string.exclusions),
    TRUSTED(R.string.trusted_wifis),
    UNTRUSTED(R.string.untrusted_wifis),
    PERSIST(R.string.persist),
    PERMS(R.string.permissions),
    UPDATES(R.string.updates),
    LOG(R.string.log);

    val title: String get() = str(titleRes)
}

// Wie die Standardwerte von enableEdgeToEdge (für Navigationsleisten mit drei Tasten)
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/** Ein Eintrag im Navigations-Stapel; arg z. B. die Verbindungs-ID. */
data class Route(val screen: Screen, val arg: String? = null)

class MainActivity : ComponentActivity() {
    companion object {
        /** Bildschirm, der beim Öffnen gezeigt werden soll (z. B. aus der Update-Benachrichtigung) */
        const val EXTRA_OPEN = "open"
    }

    private lateinit var state: AppState

    private fun handleOpen(intent: android.content.Intent?) {
        val name = intent?.getStringExtra(EXTRA_OPEN) ?: return
        // nur bekannte Bildschirme, die ohne Zusatzangaben funktionieren
        if (name == Screen.UPDATES.name) state.openRequest = Screen.UPDATES
        intent.removeExtra(EXTRA_OPEN)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(this)
        handleOpen(intent)
        if (Prefs(this).serviceEnabled) MonitorService.start(this)
        setContent {
            val dark = when (state.theme) {
                Prefs.THEME_LIGHT -> false
                Prefs.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            // Symbole in Status- und Navigationsleiste passend zum gewählten Design (hell/dunkel)
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
            }
            val scheme = if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = scheme) { AppRoot(state) }
        }
    }

    override fun onResume() {
        super.onResume()
        state.refreshPerms()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(state: AppState) {
    val stack = remember { mutableStateListOf(Route(Screen.HOME)) }
    var forward by remember { mutableStateOf(true) }
    val route = stack.last()
    val current = route.screen
    val open: (Screen, String?) -> Unit = { s, arg -> forward = true; stack.add(Route(s, arg)) }
    val back: () -> Unit = { forward = false; if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1, onBack = back)
    // Von außen angeforderter Bildschirm (Benachrichtigung)
    LaunchedEffect(state.openRequest) {
        state.openRequest?.let { s ->
            if (stack.last().screen != s) { forward = true; stack.add(Route(s)) }
            state.openRequest = null
        }
    }

    Scaffold(
        topBar = {
            if (current == Screen.HOME) {
                // Kompakte Titelleiste: die große Variante verschenkt oben viel Platz
                TopAppBar(title = {
                    Text(current.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                })
            } else {
                TopAppBar(
                    title = {
                        Text(if (current == Screen.PROFILE) state.profile(route.arg)?.name ?: current.title else current.title)
                    },
                    navigationIcon = {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, str(R.string.back)) }
                    },
                    actions = {
                        if (current == Screen.LOG) TextButton(onClick = { EventLog.clear() }) { Text(str(R.string.clear)) }
                    }
                )
            }
        }
    ) { pad ->
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                if (forward) (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                else (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
            },
            label = "nav"
        ) { r ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when (r.screen) {
                    Screen.HOME -> HomeScreen(state, open)
                    Screen.PROFILES -> ProfilesScreen(state, open)
                    Screen.PROFILE -> ProfileScreen(state, r.arg, back)
                    Screen.RULES -> RulesScreen(state, open)
                    Screen.EXCLUSIONS -> ExclusionsScreen(state)
                    Screen.TRUSTED -> SsidScreen(state, trusted = true)
                    Screen.UNTRUSTED -> SsidScreen(state, trusted = false)
                    Screen.PERSIST -> PersistScreen(state)
                    Screen.PERMS -> PermsScreen(state)
                    Screen.LOG -> LogScreen()
                    Screen.UPDATES -> UpdatesScreen(state)
                }
            }
        }
    }
}
